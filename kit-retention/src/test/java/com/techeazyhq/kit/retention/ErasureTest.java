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

package com.techeazyhq.kit.retention;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.techeazyhq.kit.fieldcrypt.InMemoryKeyEncryptionKeys;
import com.techeazyhq.kit.fieldcrypt.KeyDestroyedException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ErasureTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-05T10:00:00Z"), ZoneOffset.UTC);
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();

    private final InMemoryLegalHolds holds = new InMemoryLegalHolds(CLOCK);
    private final List<String> calls = new ArrayList<>();

    private ErasureHook hook(String name, long count) {
        return new ErasureHook() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public Mono<Long> erase(ErasureScope scope) {
                return Mono.fromSupplier(() -> {
                    calls.add(name + " " + scope);
                    return count;
                });
            }
        };
    }

    @Test
    void theHooksAreCallableAndTheOutcomeIsTheEvidence() {
        Erasure erasure = new Erasure(holds, List.of(hook("ref.item", 3), hook("ref.item-view", 2)), CLOCK);

        ErasureOutcome outcome = erasure.erase(ErasureScope.tenant(A), "operator-1").block();

        assertEquals(Map.of("ref.item", 3L, "ref.item-view", 2L), outcome.erasedByHook());
        assertEquals(List.of("ref.item tenant:" + A, "ref.item-view tenant:" + A), calls);
        assertEquals("operator-1", outcome.requestedBy());
        assertEquals(CLOCK.instant(), outcome.erasedAt());
    }

    @Test
    void aLegalHoldStopsEveryErasureItOverlapsAndNothingIsErased() {
        Erasure erasure = new Erasure(holds, List.of(hook("ref.item", 1)), CLOCK);
        LegalHold onPatient = holds.place(ErasureScope.subject(A, "patient-7"), "litigation", "dpo-1").block();

        ErasureRefusedException refused = assertThrows(ErasureRefusedException.class,
                () -> erasure.erase(ErasureScope.tenant(A), "operator-1").block());
        assertEquals(List.of(onPatient.id()), refused.holdIds());
        assertThrows(ErasureRefusedException.class, () -> erasure.erase(ErasureScope.subject(A, "patient-7"), "dpo-2").block());
        assertEquals(List.of(), calls, "nothing was erased");

        // another patient of the tenant, and another tenant, are not held
        erasure.erase(ErasureScope.subject(A, "patient-8"), "dpo-2").block();
        erasure.erase(ErasureScope.tenant(B), "operator-1").block();
        assertEquals(2, calls.size());

        // a tenant-wide hold stops every subject in it; released, the erasure goes ahead
        LegalHold onTenant = holds.place(ErasureScope.tenant(B), "regulator-inquiry", "dpo-1").block();
        assertThrows(ErasureRefusedException.class, () -> erasure.erase(ErasureScope.subject(B, "patient-1"), "dpo-2").block());
        holds.release(onTenant.id(), "dpo-1").block();
        erasure.erase(ErasureScope.subject(B, "patient-1"), "dpo-2").block();
        assertEquals(3, calls.size());
    }

    @Test
    void aRegisterThatCannotAnswerRefusesTheErasureItNeverGuessesNone() {
        Erasure notConfigured = new Erasure(LegalHolds.notConfigured(), List.of(hook("ref.item", 1)), CLOCK);
        assertThrows(LegalHoldsUnavailableException.class, () -> notConfigured.erase(ErasureScope.tenant(A), "operator-1").block());

        LegalHolds broken = new LegalHolds() {
            @Override
            public Mono<LegalHold> place(ErasureScope scope, String reasonCode, String placedBy) {
                return Mono.never();
            }

            @Override
            public Mono<Void> release(String id, String releasedBy) {
                return Mono.never();
            }

            @Override
            public Flux<LegalHold> stopping(ErasureScope scope) {
                return Flux.error(new IllegalStateException("connection refused"));
            }
        };
        StepVerifier.create(new Erasure(broken, List.of(hook("ref.item", 1)), CLOCK).erase(ErasureScope.tenant(A), "operator-1"))
                .expectError(LegalHoldsUnavailableException.class).verify();
        assertEquals(List.of(), calls);
    }

    @Test
    void cryptoShreddingRunsLastAndOnlyAfterEveryDataHookSucceeded() {
        InMemoryKeyEncryptionKeys keys = new InMemoryKeyEncryptionKeys();
        keys.create("tenant:" + A).block();
        byte[] wrapped = keys.wrap("tenant:" + A, new byte[32], new byte[0]).block();
        CryptoShredder shredder = new CryptoShredder("tenant-key", keys,
                scope -> scope instanceof ErasureScope.Tenant t ? List.of("tenant:" + t.tenantId()) : List.of());
        AtomicInteger attempts = new AtomicInteger();
        ErasureHook flaky = new ErasureHook() {
            @Override
            public String name() {
                return "ref.item";
            }

            @Override
            public Mono<Long> erase(ErasureScope scope) {
                return attempts.incrementAndGet() == 1 ? Mono.error(new IllegalStateException("database unavailable")) : Mono.just(4L);
            }
        };
        // given first, the shredder still runs last
        Erasure erasure = new Erasure(holds, List.of(shredder, flaky), CLOCK);
        assertEquals(List.of("ref.item", "tenant-key"), erasure.hookNames());

        assertThrows(IllegalStateException.class, () -> erasure.erase(ErasureScope.tenant(A), "operator-1").block());
        assertEquals(32, keys.unwrap("tenant:" + A, wrapped, new byte[0]).block().length, "a failed data hook leaves the key");

        ErasureOutcome outcome = erasure.erase(ErasureScope.tenant(A), "operator-1").block();
        assertEquals(Map.of("ref.item", 4L, "tenant-key", 1L), outcome.erasedByHook());
        assertThrows(KeyDestroyedException.class, () -> keys.unwrap("tenant:" + A, wrapped, new byte[0]).block());

        // a subject has no key of its own here: the shredder erases nothing, and says so
        assertEquals(0L, erasure.erase(ErasureScope.subject(B, "patient-1"), "dpo-1").block().erasedByHook().get("tenant-key"));
    }

    @Test
    void scopesHoldsAndRequestersAreIdsNeverFreeText() {
        assertThrows(IllegalArgumentException.class, () -> ErasureScope.subject(A, "Asha Rao"));
        assertThrows(IllegalArgumentException.class, () -> holds.place(ErasureScope.tenant(A), "a court case about x", "dpo-1").block());
        Erasure erasure = new Erasure(holds, List.of(hook("ref.item", 1)), CLOCK);
        assertThrows(IllegalArgumentException.class, () -> erasure.erase(ErasureScope.tenant(A), "dr. someone").block());
        assertThrows(IllegalArgumentException.class, () -> new Erasure(holds, List.of(hook("x", 1), hook("x", 2)), CLOCK));
        assertFalse(ErasureScope.subject(A, "p-1").overlaps(ErasureScope.subject(B, "p-1")));
        assertTrue(ErasureScope.tenant(A).overlaps(ErasureScope.subject(A, "p-1")));
        assertTrue(ErasureScope.subject(A, "p-1").overlaps(ErasureScope.tenant(A)));
        assertEquals(0, calls.size());
    }
}
