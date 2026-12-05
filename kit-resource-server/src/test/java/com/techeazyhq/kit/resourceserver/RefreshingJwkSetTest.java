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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import reactor.core.publisher.Flux;

/**
 * A service's hold on the identity provider's signing keys: a rollover is picked up at once, a key the provider takes away stops
 * being trusted within the refresh period with no restart, a flood of unknown keys does not hammer the provider, and the provider
 * being down does not lock everyone out.
 */
class RefreshingJwkSetTest {

    private static final String ISSUER = "https://idp.example/realms/acme";
    private static final String AUDIENCE = "acme-orders-svc";
    private static final Duration REFRESH = Duration.ofMinutes(5);

    private final RSAKey oldKey = generate("k1");
    private final RSAKey newKey = generate("k2");
    private final AtomicReference<JWKSet> published = new AtomicReference<>();
    private final AtomicBoolean down = new AtomicBoolean();
    private final AtomicInteger fetches = new AtomicInteger();
    private final MovableClock clock = new MovableClock(Instant.parse("2026-12-06T10:00:00Z"));
    private HttpServer provider;
    private String certs;

    @BeforeEach
    void startTheProvidersKeyEndpoint() throws Exception {
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/certs", exchange -> {
            fetches.incrementAndGet();
            if (down.get()) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            byte[] body = published.get().toString(true).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        provider.start();
        certs = "http://127.0.0.1:" + provider.getAddress().getPort() + "/certs";
    }

    @AfterEach
    void stop() {
        provider.stop(0);
    }

    @Test
    void theKeysAreFetchedOnTheFirstTokenAndHeldUntilTheyAreOld() {
        publish(oldKey);
        ReactiveJwtDecoder service = service();
        accepted(service, token(oldKey));
        accepted(service, token(oldKey));
        clock.move(REFRESH.minusSeconds(1));
        accepted(service, token(oldKey));
        assertEquals(1, fetches.get());

        clock.move(Duration.ofSeconds(1));
        accepted(service, token(oldKey));
        assertEquals(2, fetches.get(), "keys as old as the refresh period are fetched again");
    }

    @Test
    void aRolloverIsPickedUpAtTheFirstTokenUnderTheNewKey() {
        publish(oldKey);
        ReactiveJwtDecoder service = service();
        String before = token(oldKey);
        accepted(service, before);

        publish(newKey, oldKey);
        clock.move(Duration.ofSeconds(2));
        accepted(service, token(newKey));
        accepted(service, before);
        assertEquals(2, fetches.get());
    }

    @Test
    void aRolloverJustAfterAFetchWaitsForTheMinimumIntervalAndIsNotRefused() {
        publish(oldKey);
        RefreshingJwkSet keys = new RefreshingJwkSet(certs, REFRESH, Duration.ofMillis(300), Clock.systemUTC());
        ReactiveJwtDecoder service = TokenValidation.decoder(keys, ISSUER, AUDIENCE, Set.of());
        accepted(service, token(oldKey));

        publish(newKey, oldKey);
        long started = System.nanoTime();
        accepted(service, token(newKey));
        assertTrue(Duration.ofNanos(System.nanoTime() - started).toMillis() >= 200, "the second fetch waited for the minimum interval");
    }

    @Test
    void aKeyTheProviderTakesAwayStopsBeingTrustedWithinTheRefreshPeriodWithNoRestart() {
        publish(oldKey);
        ReactiveJwtDecoder service = service();
        String stolen = token(oldKey);
        accepted(service, stolen);

        publish(newKey); // removed after a leak, with no overlap
        accepted(service, stolen); // until the keys held are old, or a token under the new key arrives

        clock.move(REFRESH);
        refused(service, stolen);
        accepted(service, token(newKey));
    }

    @Test
    void aFloodOfTokensNamingUnknownKeysSharesOneFetch() {
        publish(oldKey);
        ReactiveJwtDecoder service = service();
        accepted(service, token(oldKey));
        clock.move(Duration.ofSeconds(2));

        List<String> unknown = java.util.stream.IntStream.range(0, 50).mapToObj(i -> token(generate("unknown-" + i))).toList();
        List<Throwable> results = Flux.fromIterable(unknown)
                .flatMap(t -> service.decode(t).<Throwable>map(jwt -> new AssertionError("accepted"))
                        .onErrorResume(e -> reactor.core.publisher.Mono.just(e)), 50)
                .collectList().block(Duration.ofSeconds(30));
        assertEquals(50, results.size());
        assertTrue(results.stream().allMatch(JwtException.class::isInstance), "every token under an unknown key is refused");
        assertTrue(fetches.get() <= 3, "the provider was asked " + fetches.get() + " times for 50 unknown keys");
    }

    @Test
    void theProviderBeingDownKeepsTheKeysHeldAndTheyAreFetchedWhenItIsBack() {
        publish(oldKey);
        ReactiveJwtDecoder service = service();
        accepted(service, token(oldKey));

        down.set(true);
        clock.move(REFRESH);
        accepted(service, token(oldKey));
        accepted(service, token(oldKey)); // just tried: checked against the keys held, without asking again
        assertEquals(2, fetches.get());

        down.set(false);
        publish(newKey);
        clock.move(Duration.ofSeconds(2));
        refused(service, token(oldKey));
        accepted(service, token(newKey));
    }

    @Test
    void withNoKeysHeldAndTheProviderDownATokenIsRefused() {
        down.set(true);
        // Spring's decoder reports a key source that failed as "Could not obtain the keys", not as a bad token: an outage, as before
        IllegalStateException outage = assertThrows(IllegalStateException.class, () -> service().decode(token(oldKey)).block(Duration.ofSeconds(15)));
        assertTrue(outage.getCause() instanceof JwtException, "the cause says what the provider answered");
    }

    @Test
    void theRefreshMustBePositiveAndNoShorterThanTheMinimumInterval() {
        assertThrows(IllegalArgumentException.class, () -> new RefreshingJwkSet(certs, Duration.ZERO, Duration.ZERO, clock));
        assertThrows(IllegalArgumentException.class, () -> new RefreshingJwkSet(certs, Duration.ofSeconds(1), Duration.ofSeconds(2), clock));
        assertThrows(IllegalArgumentException.class,
                () -> TokenValidation.decoder(certs, ISSUER, AUDIENCE, Set.of(), Duration.ofSeconds(-1)));
    }

    private ReactiveJwtDecoder service() {
        return TokenValidation.decoder(new RefreshingJwkSet(certs, REFRESH, Duration.ofSeconds(1), clock), ISSUER, AUDIENCE, Set.of());
    }

    private void publish(RSAKey... keys) {
        published.set(new JWKSet(List.of(keys)));
    }

    private static void accepted(ReactiveJwtDecoder service, String token) {
        assertEquals("u1", service.decode(token).block(Duration.ofSeconds(15)).getSubject());
    }

    private static void refused(ReactiveJwtDecoder service, String token) {
        assertThrows(JwtException.class, () -> service.decode(token).block(Duration.ofSeconds(15)));
    }

    private static String token(RSAKey signer) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder().subject("u1").issuer(ISSUER).audience(AUDIENCE)
                    .expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signer.getKeyID()).build(), claims);
            jwt.sign(new RSASSASigner(signer));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey generate(String id) {
        try {
            return new RSAKeyGenerator(2048).keyID(id).generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** The service's clock, moved by the test: the token lifetimes are checked by the decoder's own clock, not this one. */
    private static final class MovableClock extends Clock {
        private final AtomicReference<Instant> now;

        MovableClock(Instant start) {
            now = new AtomicReference<>(start);
        }

        void move(Duration by) {
            now.updateAndGet(i -> i.plus(by));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }
}
