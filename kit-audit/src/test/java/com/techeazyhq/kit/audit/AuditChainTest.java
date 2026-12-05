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
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.techeazyhq.kit.audit.AuditChain.Break;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuditChainTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-4111-8111-111111111111");

    private static AuditRecord record(String action) {
        return new AuditRecord(UUID.randomUUID(), Instant.parse("2026-12-05T10:00:00Z"), TENANT, "actor-1", action, "clinical_note", null,
                null, "allowed", "ogh-ref-svc", null);
    }

    private static List<ChainedRecord> chain(int n) {
        List<ChainedRecord> chain = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            chain.add(AuditChain.next(chain.isEmpty() ? null : chain.getLast(), record("read" + i)));
        }
        return chain;
    }

    @Test
    void theHashIsPinnedSoAnyLanguageCanCheckAChain() {
        // computed independently: sha256("0"*64 + "\n" + canonical) in Python
        AuditRecord r = new AuditRecord(UUID.fromString("00000000-0000-4000-8000-000000000001"), Instant.parse("2026-12-05T10:00:00Z"),
                TENANT, "f2b6c9d0-0000-4000-8000-0000000000aa", "read", "clinical_note", "r-42", "TREATMENT", "allowed", "ogh-ref-svc",
                "c-1");
        assertEquals("82924e8171a93613a67f8e9ec51d2329ae9ef83a22b2c388777d1d7d68ffd0c5", AuditChain.link(AuditChain.GENESIS, r));
    }

    @Test
    void anIntactChainHolds() {
        List<ChainedRecord> chain = chain(5);
        assertEquals(Optional.empty(), AuditChain.verify(chain));
        assertEquals(Optional.empty(), AuditChain.verify(List.of()));
        AuditChain.Verifier verifier = new AuditChain.Verifier(TENANT.toString());
        chain.forEach(verifier::accept);
        assertEquals(5, verifier.sequence());
    }

    @Test
    void aChangedRecordBreaksTheChainAtThatRecord() {
        List<ChainedRecord> chain = chain(4);
        ChainedRecord c = chain.get(2);
        AuditRecord r = c.record();
        chain.set(2, new ChainedRecord(c.sequence(), new AuditRecord(r.id(), r.occurredAt(), r.tenantId(), "someone-else", r.action(),
                r.resourceType(), r.resourceId(), r.purpose(), r.outcome(), r.source(), r.correlationId()), c.previousHash(), c.hash()));

        assertEquals(Optional.of(new Break(3, Break.Kind.ALTERED)), AuditChain.verify(chain));
    }

    @Test
    void aChangedRecordWithItsHashRecomputedBreaksTheLinkOfTheNext() {
        List<ChainedRecord> chain = chain(4);
        ChainedRecord c = chain.get(1);
        AuditRecord r = c.record();
        AuditRecord changed = new AuditRecord(r.id(), r.occurredAt(), r.tenantId(), r.actor(), "nothing-to-see", r.resourceType(),
                r.resourceId(), r.purpose(), r.outcome(), r.source(), r.correlationId());
        chain.set(1, new ChainedRecord(2, changed, c.previousHash(), AuditChain.link(c.previousHash(), changed)));

        assertEquals(Optional.of(new Break(3, Break.Kind.BROKEN_LINK)), AuditChain.verify(chain));
    }

    @Test
    void aRemovedRecordIsAGapAndRenumberingStillBreaksTheLink() {
        List<ChainedRecord> chain = chain(4);
        chain.remove(1);
        assertEquals(Optional.of(new Break(2, Break.Kind.GAP)), AuditChain.verify(chain));

        ChainedRecord third = chain.get(1);
        chain.set(1, new ChainedRecord(2, third.record(), third.previousHash(), third.hash()));
        chain.set(2, new ChainedRecord(3, chain.get(2).record(), chain.get(2).previousHash(), chain.get(2).hash()));
        assertEquals(Optional.of(new Break(2, Break.Kind.BROKEN_LINK)), AuditChain.verify(chain));
    }

    @Test
    void reorderedRecordsAreAGap() {
        List<ChainedRecord> chain = chain(3);
        ChainedRecord first = chain.get(0);
        chain.set(0, chain.get(1));
        chain.set(1, first);
        assertEquals(Optional.of(new Break(1, Break.Kind.GAP)), AuditChain.verify(chain));
    }

    @Test
    void aRecordOfAnotherChainIsRefused() {
        List<ChainedRecord> chain = chain(2);
        AuditChain.Verifier verifier = new AuditChain.Verifier(UUID.randomUUID().toString());
        assertEquals(Optional.of(new Break(1, Break.Kind.WRONG_CHAIN)), verifier.accept(chain.getFirst()));
        assertEquals(0, verifier.sequence());
        assertTrue(verifier.accept(chain.get(1)).isPresent(), "a broken chain stays broken");
    }
}
