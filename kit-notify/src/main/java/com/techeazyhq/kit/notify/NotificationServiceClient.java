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


package com.techeazyhq.kit.notify;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeoutException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * The {@link NotificationPort} over notification-service's client API ({@code POST /v1/notifications}).
 *
 * <ul>
 *   <li>Every request carries the client's API key and the notification's {@code Idempotency-Key}, and, when the client has
 *       a signing secret, a signature made afresh for every attempt over the exact body bytes.</li>
 *   <li>Retried only when repeating is safe and may help: a 429, a 5xx, a timeout or a failed connection, with the same
 *       idempotency key, at most {@code maxRetries} times, waiting a doubling backoff (or the 429's {@code Retry-After}).
 *       A {@code Retry-After} longer than {@code maxBackoff} is not waited for: the send fails as unavailable at once.</li>
 *   <li>Any other answer is final: a {@link NotificationRefusedException} with the service's code.</li>
 *   <li>Cleartext {@code http} is accepted for the loopback only (a developer's machine); anything else must be https.</li>
 * </ul>
 */
public final class NotificationServiceClient implements NotificationPort {

    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]", "::1");
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() { };
    private static final String PATH = "/v1/notifications";

    /**
     * How to reach the service and how hard to try.
     *
     * @param baseUrl        the client API, such as {@code https://notify.example.in} or {@code http://localhost:18080}
     * @param apiKey         the client's API key (never logged)
     * @param signingSecret  the client's signing secret ({@code nss_...}), or null when the client has none
     * @param attemptTimeout how long one attempt may take
     * @param maxRetries     retries after the first attempt, 0 to 5
     * @param backoff        the first wait between attempts; it doubles, with jitter, up to {@code maxBackoff}
     * @param maxBackoff     the longest wait between attempts
     */
    public record Settings(String baseUrl, String apiKey, String signingSecret, Duration attemptTimeout, int maxRetries,
            Duration backoff, Duration maxBackoff) {

        public Settings {
            Objects.requireNonNull(baseUrl, "baseUrl");
            URI uri = URI.create(baseUrl);
            boolean https = "https".equalsIgnoreCase(uri.getScheme());
            boolean loopback = "http".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && LOOPBACK.contains(uri.getHost().toLowerCase());
            if (!https && !loopback) {
                throw new IllegalArgumentException("The notification service must be https, or http on the loopback only: "
                        + uri.getHost());
            }
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalArgumentException("an API key is required");
            }
            if (signingSecret != null && signingSecret.isBlank()) {
                signingSecret = null;
            }
            positive(attemptTimeout, "attemptTimeout");
            positive(backoff, "backoff");
            positive(maxBackoff, "maxBackoff");
            if (maxRetries < 0 || maxRetries > 5) {
                throw new IllegalArgumentException("maxRetries is 0 to 5");
            }
        }

        /** Five seconds an attempt, two retries, 200 ms doubling to at most 2 s. */
        public static Settings of(String baseUrl, String apiKey, String signingSecret) {
            return new Settings(baseUrl, apiKey, signingSecret, Duration.ofSeconds(5), 2, Duration.ofMillis(200),
                    Duration.ofSeconds(2));
        }

        @Override
        public String toString() {
            return "Settings[baseUrl=" + baseUrl + ", signed=" + (signingSecret != null) + ", attemptTimeout=" + attemptTimeout
                    + ", maxRetries=" + maxRetries + "]";
        }

        private static void positive(Duration d, String name) {
            if (d == null || d.isNegative() || d.isZero()) {
                throw new IllegalArgumentException(name + " must be positive");
            }
        }
    }

    /** A 429 or a 5xx: worth another attempt. */
    private static final class Retryable extends RuntimeException {
        private final String reason;
        private final Duration retryAfter;

        Retryable(String reason, Duration retryAfter) {
            super(reason, null, false, false);
            this.reason = reason;
            this.retryAfter = retryAfter;
        }
    }

    private final WebClient client;
    private final Settings settings;
    private final RequestSigner signer;
    private final String rawPath;

    public NotificationServiceClient(WebClient.Builder builder, Settings settings) {
        this(builder, settings, Clock.systemUTC());
    }

    public NotificationServiceClient(WebClient.Builder builder, Settings settings, Clock clock) {
        Objects.requireNonNull(builder, "builder");
        this.settings = Objects.requireNonNull(settings, "settings");
        String base = settings.baseUrl().endsWith("/") ? settings.baseUrl().substring(0, settings.baseUrl().length() - 1)
                : settings.baseUrl();
        this.client = builder.baseUrl(base).build();
        this.rawPath = URI.create(base + PATH).getRawPath();
        this.signer = settings.signingSecret() == null ? null : new RequestSigner(settings.signingSecret(), clock);
    }

    @Override
    public Mono<NotificationReceipt> send(Notification notification) {
        Objects.requireNonNull(notification, "notification");
        byte[] body = Json.write(notification.fields()).getBytes(StandardCharsets.UTF_8);
        return Mono.defer(() -> attempt(body, notification.idempotencyKey()))
                .retryWhen(Retry.from(signals -> signals.concatMap(signal -> {
                    Throwable failure = signal.failure();
                    if (!retryable(failure)) {
                        return Mono.error(failure);
                    }
                    if (signal.totalRetries() >= settings.maxRetries()) {
                        return Mono.error(new NotificationUnavailableException(reason(failure), failure));
                    }
                    Duration wait = backoff(signal.totalRetries());
                    if (failure instanceof Retryable r && r.retryAfter != null) {
                        if (r.retryAfter.compareTo(settings.maxBackoff()) > 0) {
                            return Mono.error(new NotificationUnavailableException(r.reason + ", Retry-After "
                                    + r.retryAfter.toSeconds() + "s", failure));
                        }
                        wait = r.retryAfter;
                    }
                    return Mono.delay(wait);
                })));
    }

    private Mono<NotificationReceipt> attempt(byte[] body, String idempotencyKey) {
        WebClient.RequestBodySpec request = client.post().uri(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-API-Key", settings.apiKey())
                .header("Idempotency-Key", idempotencyKey);
        if (signer != null) {
            signer.headers("POST", rawPath, null, body).forEach(request::header);
        }
        return request.bodyValue(body).exchangeToMono(this::answer).timeout(settings.attemptTimeout());
    }

    private Mono<NotificationReceipt> answer(ClientResponse response) {
        HttpStatusCode status = response.statusCode();
        if (status.is2xxSuccessful()) {
            return response.bodyToMono(MAP).map(NotificationServiceClient::receipt)
                    .switchIfEmpty(Mono.error(new IllegalStateException("the notification service accepted with no body")));
        }
        Mono<Map<String, Object>> error = response.bodyToMono(MAP).onErrorResume(e -> Mono.empty()).defaultIfEmpty(Map.of());
        if (status.value() == 429 || status.is5xxServerError()) {
            Duration retryAfter = retryAfter(response.headers().header("Retry-After"));
            return error.flatMap(e -> Mono.error(new Retryable(status.value() + " " + text(e.get("code"), "no code"), retryAfter)));
        }
        return error.flatMap(e -> Mono.error(new NotificationRefusedException(status.value(), text(e.get("code"), "UNKNOWN"),
                text(e.get("errorId"), null))));
    }

    private static NotificationReceipt receipt(Map<String, Object> body) {
        Object id = body.get("requestId");
        if (id == null) {
            throw new IllegalStateException("the notification service accepted with no requestId");
        }
        List<String> messages = body.get("messageIds") instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of();
        return new NotificationReceipt(String.valueOf(id), messages, Boolean.TRUE.equals(body.get("idempotentReplay")));
    }

    private static boolean retryable(Throwable t) {
        return t instanceof Retryable || t instanceof TimeoutException || t instanceof WebClientRequestException;
    }

    private static String reason(Throwable t) {
        if (t instanceof Retryable r) {
            return r.reason;
        }
        return t instanceof TimeoutException ? "timed out" : "could not connect";
    }

    private Duration backoff(long retry) {
        long base = settings.backoff().toMillis() << Math.min(retry, 10);
        long capped = Math.min(base, settings.maxBackoff().toMillis());
        return Duration.ofMillis(capped / 2 + ThreadLocalRandom.current().nextLong(capped / 2 + 1));
    }

    private static Duration retryAfter(List<String> values) {
        if (values.isEmpty()) {
            return null;
        }
        try {
            long seconds = Long.parseLong(values.get(0).trim());
            return seconds < 0 ? null : Duration.ofSeconds(seconds);
        } catch (NumberFormatException e) {
            return null; // an HTTP date: wait the usual backoff instead
        }
    }

    private static String text(Object value, String otherwise) {
        return value == null ? otherwise : String.valueOf(value);
    }
}
