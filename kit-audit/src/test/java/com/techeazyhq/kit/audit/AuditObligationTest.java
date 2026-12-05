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

import com.techeazyhq.kit.access.AccessUnavailableException;
import com.techeazyhq.kit.access.Decision;
import com.techeazyhq.kit.access.PolicyEnforcementPoint;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class AuditObligationTest {

    private static final UUID TENANT = UUID.randomUUID();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T10:00:00Z"), ZoneOffset.UTC);
    private final InMemoryAuditTrail trail = new InMemoryAuditTrail();

    /** A product's mapping: its policy input has the subject, the action and the resource. */
    @SuppressWarnings("unchecked")
    private static AuditFacts facts(Map<String, Object> input) {
        Map<String, Object> subject = (Map<String, Object>) input.get("subject");
        Map<String, Object> resource = (Map<String, Object>) input.get("resource");
        return new AuditFacts(TENANT, (String) subject.get("id"), (String) input.get("action"), (String) resource.get("type"),
                (String) resource.get("id"), (String) input.get("purpose"), "corr-1");
    }

    private final AuditObligation obligation = new AuditObligation(trail, "ogh-ref-svc", clock, AuditObligationTest::facts);

    private static Map<String, Object> input(String subject) {
        return Map.of("subject", Map.of("id", subject), "action", "read", "resource", Map.of("type", "clinical_note", "id", "note-7"),
                "purpose", "TREATMENT");
    }

    private static PolicyEnforcementPoint pep(Decision decision, AuditObligation obligation) {
        return new PolicyEnforcementPoint(input -> Mono.just(decision), List.of(obligation));
    }

    private static Decision allowAudited(boolean breakGlass) {
        return new Decision(true, false, List.of(), breakGlass, Map.of("audit", true));
    }

    @Test
    void anAllowedAccessLeavesOneRecordOfIdsAndCodes() {
        pep(allowAudited(false), obligation).enforce(input("subject-1")).block();

        AuditRecord r = trail.records().getFirst();
        assertEquals(1, trail.records().size());
        assertEquals(TENANT, r.tenantId());
        assertEquals("subject-1", r.actor());
        assertEquals("read", r.action());
        assertEquals("clinical_note", r.resourceType());
        assertEquals("note-7", r.resourceId());
        assertEquals("TREATMENT", r.purpose());
        assertEquals("allowed", r.outcome());
        assertEquals("ogh-ref-svc", r.source());
        assertEquals("corr-1", r.correlationId());
        assertEquals(clock.instant(), r.occurredAt());
        assertEquals("audit", obligation.key());
    }

    @Test
    void aBreakGlassAccessIsRecordedAsSuch() {
        pep(allowAudited(true), obligation).enforce(input("subject-1")).block();

        assertEquals("break_glass", trail.records().getFirst().outcome());
    }

    @Test
    void anAccessWhoseRecordCannotBeKeptDoesNotHappen() {
        trail.failWith(new AuditUnavailableException("audit service down", null));

        assertThrows(AccessUnavailableException.class, () -> pep(allowAudited(false), obligation).enforce(input("subject-1")).block());
    }

    @Test
    void factsThatMakeNoValidRecordStopTheAccessAndKeepNothing() {
        assertThrows(AccessUnavailableException.class,
                () -> pep(allowAudited(false), obligation).enforce(input("Asha Rao <asha@example.in>")).block());
        assertTrue(trail.records().isEmpty());
    }

    @Test
    void aDenyLeavesNoRecordHere() {
        assertThrows(RuntimeException.class, () -> pep(Decision.deny("no_role"), obligation).enforce(input("subject-1")).block());
        assertTrue(trail.records().isEmpty());
    }

    @Test
    void theSourceIsAServiceName() {
        assertThrows(IllegalArgumentException.class, () -> new AuditObligation(trail, "ref svc", clock, AuditObligationTest::facts));
    }
}
