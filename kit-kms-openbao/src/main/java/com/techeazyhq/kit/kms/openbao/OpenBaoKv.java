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
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import reactor.core.publisher.Mono;

/**
 * Secrets in OpenBao's KV engine, version 2 (the same API as HashiCorp Vault's KV): a small set of named string values at a path, such
 * as a tenant's API key and signing secret. Two sides, two tokens, as for the keys: a service that <b>registers</b> a secret holds the
 * {@link #REGISTRATION_POLICY} (create, update, destroy and ask whether one exists; it cannot read what it wrote), and a service that <b>uses</b> it holds the
 * {@link #READING_POLICY} (read only).
 *
 * <p>Failures: a path that is not allowed is an {@link IllegalArgumentException}; a token that may not do what was asked is an
 * {@link IllegalStateException}, a platform fault; OpenBao down, sealed or slow is {@link SecretStoreUnavailableException}. No message
 * carries a token, a value or OpenBao's answer. {@link #destroy} removes every version of the secret and its metadata for good.
 */
public final class OpenBaoKv {

    /** The classpath resource of the registering service's policy; {@code {{mount}}} stands for the KV mount. */
    public static final String REGISTRATION_POLICY = "com/techeazyhq/kit/kms/openbao/secret-registration.hcl";

    /** The classpath resource of the using service's policy; {@code {{mount}}} stands for the KV mount. */
    public static final String READING_POLICY = "com/techeazyhq/kit/kms/openbao/secret-reading.hcl";

    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,99}");
    private static final Pattern MOUNT = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}(/[a-z0-9][a-z0-9_-]{0,63})*");
    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]");
    private static final int MAX_VALUES = 20;
    private static final int MAX_VALUE = 8192;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String address;
    private final String mount;
    private final Supplier<String> token;
    private final Duration timeout;
    private final HttpClient http;

    /**
     * @param address the OpenBao server: https, or http on the loopback for a developer
     * @param mount   the path the KV version 2 engine is mounted at, such as {@code ogh-kv}
     * @param token   the token to call with (read on each call, so it can be renewed); a secret, never logged
     * @param timeout how long one call may take before the store counts as unavailable
     */
    public OpenBaoKv(URI address, String mount, Supplier<String> token, Duration timeout) {
        Objects.requireNonNull(address, "address");
        boolean https = "https".equalsIgnoreCase(address.getScheme());
        boolean loopback = "http".equalsIgnoreCase(address.getScheme()) && address.getHost() != null
                && LOOPBACK.contains(address.getHost().toLowerCase(Locale.ROOT));
        if (!https && !loopback) {
            throw new IllegalArgumentException("the secret store is https, or http on the loopback for a developer");
        }
        if (mount == null || !MOUNT.matcher(mount).matches()) {
            throw new IllegalArgumentException("the mount is a path such as ogh-kv");
        }
        this.address = address.toString().replaceAll("/+$", "");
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
        if (!REGISTRATION_POLICY.equals(resource) && !READING_POLICY.equals(resource)) {
            throw new IllegalArgumentException("not a policy of this module");
        }
        if (mount == null || !MOUNT.matcher(mount).matches()) {
            throw new IllegalArgumentException("the mount is a path such as ogh-kv");
        }
        try (InputStream in = OpenBaoKv.class.getClassLoader().getResourceAsStream(resource)) {
            return new String(Objects.requireNonNull(in, resource).readAllBytes(), StandardCharsets.UTF_8).replace("{{mount}}", mount);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Writes the values as the secret's next version. */
    public Mono<Void> put(String path, Map<String, String> values) {
        String clean = path(path);
        if (values == null || values.isEmpty() || values.size() > MAX_VALUES) {
            return Mono.error(new IllegalArgumentException("a secret holds 1 to " + MAX_VALUES + " values"));
        }
        ObjectNode data = JSON.createObjectNode();
        for (Map.Entry<String, String> e : values.entrySet()) {
            if (e.getKey() == null || !SEGMENT.matcher(e.getKey()).matches() || e.getValue() == null || e.getValue().length() > MAX_VALUE) {
                return Mono.error(new IllegalArgumentException("a value is named by a short word and holds at most " + MAX_VALUE + " characters"));
            }
            data.put(e.getKey(), e.getValue());
        }
        return call("POST", "data/" + clean, JSON.createObjectNode().set("data", data)).then();
    }

    /** The current version's values, or empty when there is no such secret (or it was destroyed). */
    public Mono<Optional<Map<String, String>>> get(String path) {
        String clean = path(path);
        return call("GET", "data/" + clean, null).map(answer -> {
            Map<String, String> values = new LinkedHashMap<>();
            if (answer == null) {
                return Optional.<Map<String, String>>empty();
            }
            JsonNode data = answer.path("data").path("data");
            for (Iterator<Map.Entry<String, JsonNode>> it = data.fields(); it.hasNext();) {
                Map.Entry<String, JsonNode> field = it.next();
                values.put(field.getKey(), field.getValue().asText());
            }
            return values.isEmpty() ? Optional.<Map<String, String>>empty() : Optional.of(values);
        }).defaultIfEmpty(Optional.empty());
    }

    /** Whether a secret is there, by its metadata: no value is read, so the registering token may ask. */
    public Mono<Boolean> exists(String path) {
        return call("GET", "metadata/" + path(path), null).map(answer -> answer.path("data").path("current_version").asInt(0) > 0
                && answer.path("data").path("versions").path(answer.path("data").path("current_version").asText()).path("deletion_time")
                        .asText("").isEmpty()).defaultIfEmpty(false);
    }

    /** Removes the secret with every version, for good. A secret that is not there is done. */
    public Mono<Void> destroy(String path) {
        return call("DELETE", "metadata/" + path(path), null).then();
    }

    private String path(String path) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("a secret has a path");
        }
        for (String segment : path.split("/", -1)) {
            if (!SEGMENT.matcher(segment).matches() || segment.contains("..")) {
                throw new IllegalArgumentException("a secret's path is words joined by /");
            }
        }
        return path;
    }

    private Mono<JsonNode> call(String method, String path, JsonNode body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(address + "/v1/" + mount + "/" + path)).timeout(timeout)
                .header("X-Vault-Token", Objects.requireNonNull(token.get(), "token")).header("Accept", "application/json");
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body.toString()));
        }
        return Mono.fromFuture(() -> http.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)))
                .onErrorMap(e -> !(e instanceof IllegalArgumentException),
                        e -> new SecretStoreUnavailableException("the secret store did not answer", null))
                .flatMap(response -> answer(response));
    }

    private Mono<JsonNode> answer(HttpResponse<String> response) {
        int status = response.statusCode();
        if (status == 404) {
            return Mono.empty();
        }
        if (status == 204) {
            return Mono.empty();
        }
        if (status >= 200 && status < 300) {
            try {
                return Mono.just(JSON.readTree(response.body()));
            } catch (IOException e) {
                return Mono.error(new SecretStoreUnavailableException("the secret store's answer could not be read", null));
            }
        }
        if (status == 403 || status == 401) {
            return Mono.error(new IllegalStateException("the token may not do this to the secret store (" + status + ")"));
        }
        if (status == 400) {
            return Mono.error(new IllegalArgumentException("the secret store refused the request"));
        }
        return Mono.error(new SecretStoreUnavailableException("the secret store could not answer (" + status + ")", null));
    }
}
