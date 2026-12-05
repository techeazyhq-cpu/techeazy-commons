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

package com.techeazyhq.kit.resourceserver;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKMatcher;
import com.nimbusds.jose.jwk.JWKSelector;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.springframework.security.oauth2.jwt.JwtException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * The identity provider's signing keys, as a service holds them: fetched on the first token, then fetched again
 * <ul>
 *   <li>when a token names a key the service does not hold (a planned rollover: the provider signs with a new key at once), and</li>
 *   <li>when the keys it holds are older than {@code refresh}, so a key the provider has taken away (an emergency removal after a leak)
 *       stops being trusted within {@code refresh}, with no restart.</li>
 * </ul>
 * A flood of tokens naming unknown keys cannot hammer the provider: fetches are at least {@code minimumInterval} apart (a fetch asked for
 * sooner waits for it, it is not refused), and every token waiting shares one fetch. If a fetch fails, the keys already held are kept
 * (the provider being down does not lock everyone out) and a token after {@code minimumInterval} tries again; tokens in between are
 * checked against the keys held, without waiting.
 */
public final class RefreshingJwkSet implements Function<SignedJWT, Flux<JWK>> {

    /** How long a service trusts the keys it fetched before it fetches them again. */
    public static final Duration DEFAULT_REFRESH = Duration.ofMinutes(5);
    /** The least time between two fetches. */
    public static final Duration DEFAULT_MINIMUM_INTERVAL = Duration.ofSeconds(1);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final long MAX_BYTES = 512 * 1024;

    private record Held(JWKSet keys, Instant fetchedAt) {
    }

    private final URI uri;
    private final Duration refresh;
    private final Duration minimumInterval;
    private final Clock clock;
    private final HttpClient http;
    private final AtomicReference<Held> held = new AtomicReference<>();
    private final AtomicReference<Instant> lastAttempt = new AtomicReference<>(Instant.MIN);
    private final AtomicReference<Mono<JWKSet>> inFlight = new AtomicReference<>();

    public RefreshingJwkSet(String jwkSetUri) {
        this(jwkSetUri, DEFAULT_REFRESH, DEFAULT_MINIMUM_INTERVAL, Clock.systemUTC());
    }

    public RefreshingJwkSet(String jwkSetUri, Duration refresh, Duration minimumInterval, Clock clock) {
        this.uri = URI.create(Objects.requireNonNull(jwkSetUri, "jwkSetUri").strip());
        this.refresh = Objects.requireNonNull(refresh, "refresh");
        this.minimumInterval = Objects.requireNonNull(minimumInterval, "minimumInterval");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (refresh.isNegative() || refresh.isZero() || minimumInterval.isNegative() || minimumInterval.compareTo(refresh) > 0) {
            throw new IllegalArgumentException("the key set refresh must be positive and at least the minimum interval between fetches");
        }
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Override
    public Flux<JWK> apply(SignedJWT jwt) {
        JWKSelector selector = new JWKSelector(JWKMatcher.forJWSHeader(jwt.getHeader()));
        return Mono.defer(() -> {
            Held now = held.get();
            if (now != null && isOld(now) && triedRecently()) {
                return Mono.just(selector.select(now.keys())); // the provider was just tried and did not answer: keep what is held
            }
            if (now == null || isOld(now)) {
                return fetch(now).map(selector::select);
            }
            List<JWK> found = selector.select(now.keys());
            return found.isEmpty() ? fetch(now).map(selector::select) : Mono.just(found);
        }).flatMapMany(Flux::fromIterable);
    }

    private boolean triedRecently() {
        return clock.instant().isBefore(lastAttemptPlusInterval());
    }

    private boolean isOld(Held h) {
        return !clock.instant().isBefore(h.fetchedAt().plus(refresh));
    }

    /** One fetch at a time, shared by every token waiting for it; the keys held stay if it fails. */
    private Mono<JWKSet> fetch(Held before) {
        Mono<JWKSet> running = inFlight.get();
        if (running != null) {
            return running;
        }
        Duration wait = Duration.between(clock.instant(), lastAttemptPlusInterval());
        Mono<JWKSet> next = (wait.isNegative() || wait.isZero() ? Mono.<Long>empty() : Mono.delay(wait))
                .then(Mono.defer(this::download))
                .doOnNext(keys -> held.set(new Held(keys, clock.instant())))
                .onErrorResume(e -> before != null ? Mono.just(before.keys()) : Mono.error(e))
                .doFinally(signal -> inFlight.set(null))
                .cache();
        return inFlight.compareAndSet(null, next) ? next : Objects.requireNonNullElse(inFlight.get(), next);
    }

    private Instant lastAttemptPlusInterval() {
        Instant last = lastAttempt.get();
        return last.equals(Instant.MIN) ? Instant.MIN : last.plus(minimumInterval);
    }

    private Mono<JWKSet> download() {
        lastAttempt.set(clock.instant());
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("Accept", "application/json").GET().build();
        return Mono.fromFuture(() -> http.sendAsync(request, HttpResponse.BodyHandlers.ofString()))
                .map(response -> {
                    if (response.statusCode() != 200) {
                        throw new JwtException("the identity provider's key set answered " + response.statusCode());
                    }
                    if (response.body().length() > MAX_BYTES) {
                        throw new JwtException("the identity provider's key set is larger than expected");
                    }
                    try {
                        return JWKSet.parse(response.body());
                    } catch (Exception e) {
                        throw new JwtException("the identity provider's key set could not be read", e);
                    }
                });
    }
}
