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


package com.techeazyhq.kit.kms.openbao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.techeazyhq.kit.fieldcrypt.KeyAdministration;
import com.techeazyhq.kit.fieldcrypt.KeyDestroyedException;
import com.techeazyhq.kit.fieldcrypt.KeyEncryptionKeys;
import com.techeazyhq.kit.fieldcrypt.KeyServiceUnavailableException;
import com.techeazyhq.kit.fieldcrypt.KeyVersions;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import reactor.core.publisher.Mono;

/**
 * Per-tenant keys in OpenBao's Transit engine, the open-source KMS (the same API as HashiCorp Vault's Transit). A tenant's key never
 * leaves OpenBao: data keys are sent to it to be wrapped, unwrapped and rewrapped, and OpenBao answers with the result.
 *
 * <p>Each key id (such as {@code tenant:3f2...}) is two Transit keys, named with {@code :} turned into {@code _}:
 * <ul>
 *   <li>{@code tenant_3f2...}, an AES-256-GCM key with key derivation: the context of each wrap (the field's tenant, column and row)
 *       is given as Transit's derivation context, so a data key opens only for its own context. Rotated by {@link #rotate}; a wrapped
 *       data key names its version ({@code vault:v2:...}); {@link #rewrap} moves it to the current version inside OpenBao; and
 *       {@link #retireBefore} sets the oldest version that still opens.</li>
 *   <li>{@code tenant_3f2....index}, an HMAC key for blind indexes, never rotated, so a stored blind index keeps matching after the
 *       tenant key is rotated. {@link #derive} is its HMAC of the label, version 1.</li>
 * </ul>
 * {@link #destroy} deletes both: every value sealed under the key, and every backup of it, is erased.
 *
 * <p>Give the two sides two tokens: a service that seals fields holds the {@link #FIELD_ENCRYPTION_POLICY} (no create, no rotate, no
 * delete), and only the key service holds the {@link #KEY_ADMINISTRATION_POLICY} (no encrypt, no decrypt). A sealing service never
 * creates a key: OpenBao's encrypt would create a missing one for a token that may, which would give a destroyed tenant a new key.
 *
 * <p>Failures: a missing or destroyed key is {@link KeyDestroyedException}; an altered, foreign or retired wrapped key is an
 * {@link IllegalArgumentException}; OpenBao down, sealed or slow is {@link KeyServiceUnavailableException} (try later); a token that
 * may not do what was asked is an {@link IllegalStateException}, a platform fault. No message carries a token, a key or OpenBao's
 * answer.
 */
public final class OpenBaoTransitKeys implements KeyEncryptionKeys, KeyAdministration {

    /** The classpath resource of the sealing service's policy; {@code {{mount}}} stands for the Transit mount. */
    public static final String FIELD_ENCRYPTION_POLICY = "com/techeazyhq/kit/kms/openbao/field-encryption.hcl";

    /** The classpath resource of the key service's policy; {@code {{mount}}} stands for the Transit mount. */
    public static final String KEY_ADMINISTRATION_POLICY = "com/techeazyhq/kit/kms/openbao/key-administration.hcl";

    private static final Pattern KEY_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9:.-]{0,99}");
    private static final Pattern MOUNT = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}(/[a-z0-9][a-z0-9_-]{0,63})*");
    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Base64.Encoder B64 = Base64.getEncoder();
    private static final Base64.Decoder B64D = Base64.getDecoder();

    private final URI base;
    private final String mount;
    private final Supplier<String> token;
    private final Duration timeout;
    private final HttpClient http;

    /**
     * @param address the OpenBao server: https, or http on the loopback for a developer
     * @param mount   the path the Transit engine is mounted at, such as {@code transit}
     * @param token   the token to call with (read on each call, so it can be renewed); a secret, never logged
     * @param timeout how long one call may take before the key service counts as unavailable
     */
    public OpenBaoTransitKeys(URI address, String mount, Supplier<String> token, Duration timeout) {
        Objects.requireNonNull(address, "address");
        boolean https = "https".equalsIgnoreCase(address.getScheme());
        boolean loopback = "http".equalsIgnoreCase(address.getScheme()) && address.getHost() != null
                && LOOPBACK.contains(address.getHost().toLowerCase(Locale.ROOT));
        if (!https && !loopback) {
            throw new IllegalArgumentException("the key service is https, or http on the loopback for a developer");
        }
        if (mount == null || !MOUNT.matcher(mount).matches()) {
            throw new IllegalArgumentException("the mount is a path such as transit");
        }
        this.base = URI.create(address.toString().replaceAll("/+$", "") + "/v1/" + mount + "/");
        this.mount = mount;
        this.token = Objects.requireNonNull(token, "token");
        this.timeout = Objects.requireNonNull(timeout, "timeout");
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("the timeout is positive");
        }
        this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    /** A shipped policy, with the mount filled in, to install in OpenBao ({@code bao policy write}). */
    public static String policy(String resource, String mount) {
        if (!FIELD_ENCRYPTION_POLICY.equals(resource) && !KEY_ADMINISTRATION_POLICY.equals(resource)) {
            throw new IllegalArgumentException("not a policy of this module");
        }
        if (mount == null || !MOUNT.matcher(mount).matches()) {
            throw new IllegalArgumentException("the mount is a path such as transit");
        }
        try (InputStream in = OpenBaoTransitKeys.class.getClassLoader().getResourceAsStream(resource)) {
            return new String(Objects.requireNonNull(in, resource).readAllBytes(), StandardCharsets.UTF_8).replace("{{mount}}", mount);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Mono<byte[]> wrap(String keyId, byte[] dataKey, byte[] context) {
        String name = name(keyId);
        ObjectNode body = JSON.createObjectNode().put("plaintext", B64.encodeToString(dataKey)).put("context", B64.encodeToString(context));
        return call("POST", "encrypt/" + name, body)
                .map(answer -> text(answer, "ciphertext").getBytes(StandardCharsets.UTF_8))
                // a token that may not create keys cannot seal under a missing one: say whether it is missing or the token is wrong
                .onErrorResume(Refused.class, refused -> exists(name).flatMap(present -> Mono.error(present
                        ? new IllegalStateException("the key service refused this service's token: check its policy")
                        : new KeyDestroyedException(keyId))))
                .onErrorMap(e -> plain(e, keyId));
    }

    @Override
    public Mono<byte[]> unwrap(String keyId, byte[] wrapped, byte[] context) {
        ObjectNode body = JSON.createObjectNode().put("ciphertext", ciphertext(wrapped)).put("context", B64.encodeToString(context));
        return call("POST", "decrypt/" + name(keyId), body).map(answer -> B64D.decode(text(answer, "plaintext")))
                .onErrorMap(Missing.class, e -> new KeyDestroyedException(keyId))
                .onErrorMap(Rejected.class, e -> new IllegalArgumentException("bad wrapped key"))
                .onErrorMap(e -> plain(e, keyId));
    }

    @Override
    public Mono<byte[]> rewrap(String keyId, byte[] wrapped, byte[] context) {
        ObjectNode body = JSON.createObjectNode().put("ciphertext", ciphertext(wrapped)).put("context", B64.encodeToString(context));
        return call("POST", "rewrap/" + name(keyId), body).map(answer -> text(answer, "ciphertext").getBytes(StandardCharsets.UTF_8))
                .onErrorMap(Missing.class, e -> new KeyDestroyedException(keyId))
                .onErrorMap(Rejected.class, e -> new IllegalArgumentException("bad wrapped key"))
                .onErrorMap(e -> plain(e, keyId));
    }

    @Override
    public Mono<byte[]> derive(String keyId, String label) {
        Objects.requireNonNull(label, "label");
        ObjectNode body = JSON.createObjectNode().put("input", B64.encodeToString(("derive:" + label).getBytes(StandardCharsets.UTF_8)))
                .put("key_version", 1).put("algorithm", "sha2-256");
        return call("POST", "hmac/" + name(keyId) + ".index", body).map(answer -> {
            String hmac = text(answer, "hmac");
            if (!hmac.startsWith("vault:v1:")) {
                throw new IllegalStateException("the key service answered an unexpected HMAC");
            }
            return B64D.decode(hmac.substring("vault:v1:".length()));
        }).onErrorMap(Missing.class, e -> new KeyDestroyedException(keyId)).onErrorMap(Rejected.class, e -> new KeyDestroyedException(keyId))
                .onErrorMap(e -> plain(e, keyId));
    }

    @Override
    public Mono<Void> create(String keyId) {
        String name = name(keyId);
        return call("POST", "keys/" + name, JSON.createObjectNode().put("type", "aes256-gcm96").put("derived", true))
                .then(call("POST", "keys/" + name + ".index", JSON.createObjectNode().put("type", "hmac").put("key_size", 32)))
                // an existing key is left as it is: make sure it is the kind this adapter needs, not one made some other way
                .then(call("GET", "keys/" + name, null)).doOnNext(key -> {
                    if (!key.path("derived").asBoolean(false) || !"aes256-gcm96".equals(key.path("type").asText())) {
                        throw new IllegalStateException("the key service holds a key of that name that is not a derived AES-256-GCM key");
                    }
                })
                .then(call("GET", "keys/" + name + ".index", null)).doOnNext(key -> {
                    if (!"hmac".equals(key.path("type").asText())) {
                        throw new IllegalStateException("the key service holds an index key of that name that is not an HMAC key");
                    }
                }).then()
                .onErrorMap(Refused.class, e -> new IllegalStateException("the key service refused this token: it needs the key administration policy"))
                .onErrorMap(e -> plain(e, keyId));
    }

    @Override
    public Mono<Integer> rotate(String keyId) {
        String name = name(keyId);
        return call("POST", "keys/" + name + "/rotate", JSON.createObjectNode())
                .then(call("GET", "keys/" + name, null)).map(key -> key.path("latest_version").asInt())
                .onErrorMap(Missing.class, e -> new KeyDestroyedException(keyId))
                .onErrorMap(Refused.class, e -> new IllegalStateException("the key service refused this token: it needs the key administration policy"))
                .onErrorMap(e -> plain(e, keyId));
    }

    @Override
    public Mono<KeyVersions> versions(String keyId) {
        return call("GET", "keys/" + name(keyId), null)
                .map(key -> new KeyVersions(key.path("latest_version").asInt(), Math.max(1, key.path("min_decryption_version").asInt())))
                .onErrorMap(Missing.class, e -> new KeyDestroyedException(keyId))
                .onErrorMap(Refused.class, e -> new IllegalStateException("the key service refused this service's token: check its policy"))
                .onErrorMap(e -> plain(e, keyId));
    }

    @Override
    public Mono<Void> retireBefore(String keyId, int version) {
        String name = name(keyId);
        return versions(keyId).flatMap(now -> {
            if (version < 1 || version > now.current()) {
                return Mono.error(new IllegalArgumentException("a key retires versions below one it has"));
            }
            // never lower it: a retired version stays retired
            int oldest = Math.max(now.oldestReadable(), version);
            return call("POST", "keys/" + name + "/config", JSON.createObjectNode().put("min_decryption_version", oldest)).then();
        }).onErrorMap(Refused.class, e -> new IllegalStateException("the key service refused this token: it needs the key administration policy"))
                .onErrorMap(e -> plain(e, keyId));
    }

    @Override
    public Mono<Void> destroy(String keyId) {
        String name = name(keyId);
        return delete(name).then(delete(name + ".index"))
                .onErrorMap(Refused.class, e -> new IllegalStateException("the key service refused this token: it needs the key administration policy"))
                .onErrorMap(e -> plain(e, keyId));
    }

    /** The last word on any failure: the private kinds become the ones the ports promise. */
    private static Throwable plain(Throwable e, String keyId) {
        if (e instanceof Missing) {
            return new KeyDestroyedException(keyId);
        }
        if (e instanceof Refused) {
            return new IllegalStateException("the key service refused this token: check its policy");
        }
        if (e instanceof Rejected) {
            return new IllegalArgumentException("the key service refused the request");
        }
        return e;
    }

    private Mono<Void> delete(String name) {
        return call("POST", "keys/" + name + "/config", JSON.createObjectNode().put("deletion_allowed", true))
                .then(call("DELETE", "keys/" + name, null)).then()
                .onErrorResume(Missing.class, e -> Mono.empty()); // already gone: destroying is done
    }

    private Mono<Boolean> exists(String name) {
        return call("GET", "keys/" + name, null).map(key -> true).onErrorResume(Missing.class, e -> Mono.just(false));
    }

    /** The Transit key's name: the key id with {@code :} as {@code _}, so it is a plain path segment. */
    static String name(String keyId) {
        if (keyId == null || !KEY_ID.matcher(keyId).matches()) {
            throw new IllegalArgumentException("a key id is letters, digits and : . - (at most 100), such as tenant:<uuid>");
        }
        return keyId.replace(':', '_');
    }

    private static String ciphertext(byte[] wrapped) {
        String text = new String(wrapped, StandardCharsets.UTF_8);
        if (!text.matches("vault:v[0-9]{1,9}:[A-Za-z0-9+/=]{1,8192}")) {
            throw new IllegalArgumentException("bad wrapped key");
        }
        return text;
    }

    private static String text(JsonNode data, String field) {
        JsonNode value = data.get(field);
        if (value == null || !value.isTextual() || value.asText().isEmpty()) {
            throw new IllegalStateException("the key service answered without " + field);
        }
        return value.asText();
    }

    /** One call; answers the response's {@code data}, or an empty object for an answer with no body. */
    private Mono<JsonNode> call(String method, String path, JsonNode body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(base.resolve(path)).timeout(timeout)
                .header("X-Vault-Token", Objects.requireNonNull(token.get(), "token")).header("Accept", "application/json");
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body.toString()));
        }
        return Mono.fromFuture(() -> http.sendAsync(request.build(), HttpResponse.BodyHandlers.ofByteArray()))
                .onErrorMap(e -> !(e instanceof RuntimeException) || e instanceof UncheckedIOException,
                        e -> new KeyServiceUnavailableException("the key service did not answer", null))
                .onErrorMap(java.util.concurrent.CompletionException.class,
                        e -> new KeyServiceUnavailableException("the key service did not answer", null))
                .map(this::answer);
    }

    private JsonNode answer(HttpResponse<byte[]> response) {
        int status = response.statusCode();
        if (status >= 200 && status < 300) {
            if (response.body().length == 0) {
                return JSON.createObjectNode();
            }
            try {
                JsonNode data = JSON.readTree(response.body()).path("data");
                return data.isMissingNode() || data.isNull() ? JSON.createObjectNode() : data;
            } catch (IOException e) {
                throw new IllegalStateException("the key service answered something that is not JSON");
            }
        }
        if (status == 403) {
            throw new Refused();
        }
        if (status == 404 || status == 400 && missing(errors(response))) {
            throw new Missing();
        }
        if (status == 400) {
            throw new Rejected();
        }
        // 429, 5xx (sealed, standby, failing): nothing is known about the value; try later
        throw new KeyServiceUnavailableException("the key service could not answer (" + status + ")", null);
    }

    /** OpenBao says a key is missing in two ways: "encryption key not found" and "no existing key named ... could be found". */
    private static boolean missing(String errors) {
        return errors.contains("not found") || errors.contains("no existing key");
    }

    /** OpenBao's error texts, lower case, read only to tell the cases apart and never passed on. */
    private static String errors(HttpResponse<byte[]> response) {
        try {
            return JSON.readTree(response.body()).path("errors").toString().toLowerCase(Locale.ROOT);
        } catch (IOException e) {
            return "";
        }
    }

    @Override
    public String toString() {
        return "OpenBaoTransitKeys[" + base.getHost() + ", mount " + mount + "]";
    }

    /** The token may not do this (403). */
    private static final class Refused extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Refused() {
            super("refused", null, false, false);
        }
    }

    /** No such key (404, or 400 "not found"): never created, or destroyed. */
    private static final class Missing extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Missing() {
            super("missing", null, false, false);
        }
    }

    /** The request was refused as it stands (400): an altered, foreign or retired wrapped key, or a bad request. */
    private static final class Rejected extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Rejected() {
            super("rejected", null, false, false);
        }
    }
}
