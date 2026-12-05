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
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuditRecordTest {

    private static AuditRecord with(String actor, String resourceId) {
        return new AuditRecord(UUID.randomUUID(), Instant.EPOCH, null, actor, "read", "clinical_note", resourceId, null, "allowed",
                "ogh-ref-svc", null);
    }

    @Test
    void idsAndCodesAreAccepted() {
        AuditRecord r = with("f2b6c9d0-0000-4000-8000-0000000000aa", "tenant:42/x".replace("/", "."));
        assertEquals(AuditRecord.PLATFORM_CHAIN, r.chain());
        UUID tenant = UUID.randomUUID();
        assertEquals(tenant.toString(), new AuditRecord(UUID.randomUUID(), Instant.EPOCH, tenant, "a", "read", "t", null, null, "allowed",
                "s", null).chain());
    }

    @Test
    void freeTextIsRefusedSoNoNameNoteOrAddressReachesTheTrail() {
        for (String bad : new String[] {"Asha Rao", "asha@example.in", "", " leading", "line\nbreak", "a=b", "x".repeat(129), "émile",
                "-starts-with-dash"}) {
            assertThrows(IllegalArgumentException.class, () -> with(bad, null), bad);
            assertThrows(IllegalArgumentException.class, () -> with("actor", bad), bad);
        }
        assertThrows(IllegalArgumentException.class, () -> with(null, null), "an actor is required");
        assertTrue(AuditRecord.isToken("x".repeat(128)));
    }

    @Test
    void theRefusalNeverRepeatsTheValue() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> with("asha@example.in", null));
        assertTrue(!e.getMessage().contains("asha"), e.getMessage());
    }

    @Test
    void theTimeIsKeptToTheMicrosecondAsAStoreKeepsIt() {
        Instant nanos = Instant.parse("2026-12-05T10:00:00.123456789Z");
        AuditRecord r = new AuditRecord(UUID.randomUUID(), nanos, null, "a", "read", "t", null, null, "allowed", "s", null);
        assertEquals(Instant.parse("2026-12-05T10:00:00.123456Z"), r.occurredAt());
    }
}
