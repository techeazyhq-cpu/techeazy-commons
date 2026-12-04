/*
 * Copyright 2026 Vasantha Kumar
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * @author Vasantha Kumar <vasantha.kumar@hotmail.com>
 */

package com.techeazyhq.kit.objectstore;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletionException;
import reactor.core.publisher.Mono;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * The {@link ObjectStore} on an S3 API: a cloud's object storage, or Versity Gateway on a laptop and in the tests. One bucket holds
 * every tenant's objects, each under its tenant's prefix ({@link ObjectKey#storageKey()}).
 *
 * <p>A write is checked here first ({@link ObjectWrites}), then sent with its SHA-256 ({@code x-amz-checksum-sha256}), so the server
 * also refuses content damaged on the way. The digest is also kept in the object's own metadata ({@code x-amz-meta-sha256}): a read
 * checks the content against it, whatever the server supports.
 *
 * <p>Written once: the key is looked at before the write, and the write is sent with {@code If-None-Match: *}. A server with
 * conditional writes (AWS S3 and the other clouds' S3 APIs) then refuses a write over an object even when two writes to one key
 * race. Versity Gateway 1.0.16 ignores the condition, so on a laptop only the look protects, which leaves the race: harmless where
 * keys are fresh ids, as they should be.
 *
 * <p>The S3 API is reached over TLS; cleartext only on the loopback ({@link #client}). Errors name keys, never content.
 */
public final class S3ObjectStore implements ObjectStore {

    /** The user metadata the SHA-256 is kept in, as {@code x-amz-meta-sha256}. */
    static final String SHA256_METADATA = "sha256";

    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "::1", "[::1]");

    private final S3AsyncClient s3;
    private final String bucket;

    public S3ObjectStore(S3AsyncClient s3, String bucket) {
        this.s3 = Objects.requireNonNull(s3, "s3");
        this.bucket = Objects.requireNonNull(bucket, "bucket");
    }

    /**
     * A client for the S3 API at {@code endpoint}, with path-style addressing (which every S3 API answers) and a time budget per
     * call. A cloud deployment with workload credentials builds its own client and passes it to the constructor instead.
     *
     * @throws IllegalArgumentException when the endpoint is not https and not on the loopback
     */
    public static S3AsyncClient client(URI endpoint, String region, String accessKeyId, String secretAccessKey) {
        checkTransport(endpoint);
        return S3AsyncClient.builder()
                .endpointOverride(endpoint)
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                .forcePathStyle(true)
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(60)).apiCallAttemptTimeout(Duration.ofSeconds(20)))
                .build();
    }

    /** https anywhere; http only to this machine. The message never repeats the endpoint, which may carry a secret. */
    static void checkTransport(URI endpoint) {
        Objects.requireNonNull(endpoint, "endpoint");
        String scheme = endpoint.getScheme() == null ? "" : endpoint.getScheme().toLowerCase(Locale.ROOT);
        String host = endpoint.getHost() == null ? "" : endpoint.getHost().toLowerCase(Locale.ROOT);
        if (scheme.equals("https") || (scheme.equals("http") && LOOPBACK.contains(host))) {
            return;
        }
        throw new IllegalArgumentException("The object store endpoint must be https; cleartext http is allowed on the loopback only");
    }

    /** Creates the bucket when it does not exist yet: for a laptop and the tests. A real environment's bucket is provisioned. */
    public Mono<Void> ensureBucket() {
        return Mono.fromFuture(() -> s3.headBucket(b -> b.bucket(bucket))).then()
                .onErrorResume(e -> status(e) == 404,
                        e -> Mono.fromFuture(() -> s3.createBucket(b -> b.bucket(bucket))).then())
                .onErrorMap(e -> !isOurs(e), e -> translate(e, "bucket check"));
    }

    @Override
    public Mono<StoredObject> put(ObjectKey key, String contentType, Sha256 expected, byte[] content) {
        return Mono.defer(() -> {
            String type = ObjectWrites.check(key, contentType, expected, content);
            byte[] copy = content.clone();
            StoredObject stored = new StoredObject(key, copy.length, expected, type);
            return stat(key)
                    .flatMap(existing -> sameAs(existing, stored))
                    .switchIfEmpty(Mono.defer(() -> write(stored, copy)));
        });
    }

    private Mono<StoredObject> write(StoredObject stored, byte[] content) {
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(stored.key().storageKey())
                .contentType(stored.contentType())
                .contentLength(stored.size())
                .checksumSHA256(stored.sha256().base64())
                .metadata(Map.of(SHA256_METADATA, stored.sha256().hex()))
                .ifNoneMatch("*")
                .build();
        return Mono.fromFuture(() -> s3.putObject(request, AsyncRequestBody.fromBytes(content)))
                .thenReturn(stored)
                .onErrorResume(e -> {
                    int status = status(e);
                    if (status == 412 || status == 409) {
                        // written by another call between the look and the write
                        return stat(stored.key()).flatMap(existing -> sameAs(existing, stored))
                                .switchIfEmpty(Mono.error(new ObjectStoreUnavailableException("the object changed during the write", null)));
                    }
                    if (unwrap(e) instanceof S3Exception s3e && "BadDigest".equals(errorCode(s3e))) {
                        return Mono.error(new ChecksumMismatchException(ChecksumMismatchException.Stage.WRITE, stored.key()));
                    }
                    return Mono.error(translate(e, "write"));
                });
    }

    /** The same write again is answered as the first was; anything else at that key is refused. */
    private static Mono<StoredObject> sameAs(StoredObject existing, StoredObject wanted) {
        return existing.sha256().equals(wanted.sha256()) && existing.size() == wanted.size()
                ? Mono.just(existing)
                : Mono.error(new ObjectExistsException(wanted.key()));
    }

    @Override
    public Mono<StoredContent> get(ObjectKey key) {
        Objects.requireNonNull(key, "key");
        return Mono.fromFuture(() -> s3.getObject(b -> b.bucket(bucket).key(key.storageKey()), AsyncResponseTransformer.toBytes()))
                .map(answer -> {
                    byte[] content = answer.asByteArray();
                    Sha256 written = writtenWith(key, answer.response().metadata());
                    if (!written.matches(content)) {
                        throw new ChecksumMismatchException(ChecksumMismatchException.Stage.READ, key);
                    }
                    return new StoredContent(new StoredObject(key, content.length, written, type(answer.response().contentType())), content);
                })
                .onErrorResume(e -> status(e) == 404, e -> Mono.empty())
                .onErrorMap(e -> !isOurs(e), e -> translate(e, "read"));
    }

    @Override
    public Mono<StoredObject> stat(ObjectKey key) {
        Objects.requireNonNull(key, "key");
        return Mono.fromFuture(() -> s3.headObject(b -> b.bucket(bucket).key(key.storageKey())))
                .map(head -> described(key, head))
                .onErrorResume(e -> status(e) == 404, e -> Mono.empty())
                .onErrorMap(e -> !isOurs(e), e -> translate(e, "look-up"));
    }

    @Override
    public Mono<Void> delete(ObjectKey key) {
        Objects.requireNonNull(key, "key");
        return Mono.fromFuture(() -> s3.deleteObject(b -> b.bucket(bucket).key(key.storageKey()))).then()
                .onErrorResume(e -> status(e) == 404, e -> Mono.empty())
                .onErrorMap(e -> translate(e, "delete"));
    }

    private static StoredObject described(ObjectKey key, HeadObjectResponse head) {
        return new StoredObject(key, head.contentLength(), writtenWith(key, head.metadata()), type(head.contentType()));
    }

    /** The SHA-256 the object was written with. An object without one was not written through this store: not trusted. */
    private static Sha256 writtenWith(ObjectKey key, Map<String, String> metadata) {
        String hex = metadata == null ? null : metadata.get(SHA256_METADATA);
        try {
            return Sha256.parse(Objects.requireNonNull(hex));
        } catch (RuntimeException e) {
            throw new ChecksumMismatchException(ChecksumMismatchException.Stage.READ, key);
        }
    }

    private static String type(String contentType) {
        return contentType == null ? "application/octet-stream" : contentType;
    }

    private static boolean isOurs(Throwable e) {
        return e instanceof ChecksumMismatchException || e instanceof ObjectExistsException || e instanceof ObjectStoreUnavailableException;
    }

    private static Throwable unwrap(Throwable e) {
        Throwable t = e;
        while (t instanceof CompletionException && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    private static int status(Throwable e) {
        return unwrap(e) instanceof S3Exception s3e ? s3e.statusCode() : -1;
    }

    private static String errorCode(S3Exception e) {
        return e.awsErrorDetails() == null ? null : e.awsErrorDetails().errorCode();
    }

    /**
     * Unreachable, slow, overloaded or failing is {@link ObjectStoreUnavailableException} (try again later); any other refusal (a
     * 403, a missing bucket) is a fault of configuration, which repeating will not cure.
     */
    private static Throwable translate(Throwable e, String what) {
        Throwable cause = unwrap(e);
        if (isOurs(cause)) {
            return cause;
        }
        int status = status(cause);
        if (cause instanceof SdkClientException || status == 429 || status >= 500) {
            return new ObjectStoreUnavailableException("the " + what + " did not complete" + (status > 0 ? " (" + status + ")" : ""), cause);
        }
        return new IllegalStateException("The object store refused the " + what + (status > 0 ? " (" + status + ")" : ""), cause);
    }
}
