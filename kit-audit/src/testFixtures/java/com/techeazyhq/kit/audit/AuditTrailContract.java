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

package com.techeazyhq.kit.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

/**
 * The test every {@link AuditTrail} passes: records are kept in their own tenant's chain (or the platform's), the chain holds, a
 * retry is kept once, a used id is never written over, and records written at the same time still form one unbroken chain. Each test
 * uses tenants of its own, so a store that keeps data between tests passes too.
 */
public abstract class AuditTrailContract {

    /** The trail under test. */
    protected abstract AuditTrail trail();

    /** The chain {@code chain} as the store keeps it, in sequence order. */
    protected abstract List<ChainedRecord> chain(String chain);

    /** A record of {@code tenant} (null for the platform). */
    protected static AuditRecord record(UUID tenant, String action) {
        return new AuditRecord(UUID.randomUUID(), Instant.now().truncatedTo(ChronoUnit.MICROS), tenant, UUID.randomUUID().toString(),
                action, "clinical_note", UUID.randomUUID().toString(), "TREATMENT", "allowed", "contract-test", "corr-" + action);
    }

    @Test
    void aRecordIsKeptInItsTenantsChainAndTheChainHolds() {
        UUID tenant = UUID.randomUUID();
        AuditRecord first = record(tenant, "read");
        AuditRecord second = record(tenant, "write");

        trail().record(first).block();
        trail().record(second).block();

        List<ChainedRecord> chain = chain(tenant.toString());
        assertEquals(List.of(first, second), chain.stream().map(ChainedRecord::record).toList());
        assertEquals(List.of(1L, 2L), chain.stream().map(ChainedRecord::sequence).toList());
        assertEquals(AuditChain.GENESIS, chain.getFirst().previousHash());
        assertTrue(AuditChain.verify(chain).isEmpty(), "the chain holds");
    }

    @Test
    void tenantsAndThePlatformEachHaveTheirOwnChain() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        AuditRecord ofA = record(a, "read");
        AuditRecord ofB = record(b, "read");
        AuditRecord ofPlatform = record(null, "read");

        trail().record(ofA).block();
        trail().record(ofB).block();
        trail().record(ofPlatform).block();

        assertEquals(List.of(ofA), chain(a.toString()).stream().map(ChainedRecord::record).toList());
        assertEquals(List.of(ofB), chain(b.toString()).stream().map(ChainedRecord::record).toList());
        assertTrue(chain(AuditRecord.PLATFORM_CHAIN).stream().anyMatch(c -> c.record().equals(ofPlatform)));
        assertTrue(new AuditChain.Verifier(a.toString()).accept(chain(a.toString()).getFirst()).isEmpty());
        assertTrue(AuditChain.verify(chain(AuditRecord.PLATFORM_CHAIN)).isEmpty());
    }

    @Test
    void theSameRecordAgainIsKeptOnce() {
        UUID tenant = UUID.randomUUID();
        AuditRecord r = record(tenant, "read");

        trail().record(r).block();
        trail().record(r).block();

        assertEquals(1, chain(tenant.toString()).size());
    }

    @Test
    void anotherRecordWithAUsedIdIsRefusedAndTheFirstIsKept() {
        UUID tenant = UUID.randomUUID();
        AuditRecord r = record(tenant, "read");
        AuditRecord forged = new AuditRecord(r.id(), r.occurredAt(), r.tenantId(), r.actor(), "delete", r.resourceType(), r.resourceId(),
                r.purpose(), r.outcome(), r.source(), r.correlationId());

        trail().record(r).block();
        assertThrows(AuditRecordConflictException.class, () -> trail().record(forged).block());

        assertEquals(List.of(r), chain(tenant.toString()).stream().map(ChainedRecord::record).toList());
    }

    @Test
    void recordsWrittenAtTheSameTimeFormOneUnbrokenChain() {
        UUID tenant = UUID.randomUUID();
        List<AuditRecord> records = IntStream.range(0, 32).mapToObj(i -> record(tenant, "read" + i)).toList();

        Flux.fromIterable(records).flatMap(r -> trail().record(r).subscribeOn(Schedulers.parallel()), 16).blockLast();

        List<ChainedRecord> chain = chain(tenant.toString());
        assertEquals(32, chain.size());
        assertEquals(java.util.Set.copyOf(records), java.util.Set.copyOf(chain.stream().map(ChainedRecord::record).toList()));
        assertTrue(AuditChain.verify(chain).isEmpty(), "no record lost a link to a concurrent one");
    }
}
