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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class RetentionSweepTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);
    private static final RecordClass CLINICAL = RecordClass.of("clinical-record");
    private static final RecordClass SESSIONS = RecordClass.of("login-session");
    private static final RecordClass NOTES = RecordClass.of("free-note");
    private static final UUID T = UUID.randomUUID();

    private final List<String> erased = new ArrayList<>();
    private final InMemoryLegalHolds holds = new InMemoryLegalHolds(CLOCK);

    private static RetentionRule rule(RecordClass c, Period p, RetentionRule.Disposal d) {
        return new RetentionRule(c, p, RetentionRule.Anchor.CREATED, "test-basis", d);
    }

    private Erasure erasure() {
        return new Erasure(holds, List.of(new ErasureHook() {
            @Override
            public String name() {
                return "test";
            }

            @Override
            public Mono<Long> erase(ErasureScope scope) {
                return Mono.fromSupplier(() -> {
                    erased.add(scope.toString());
                    return 1L;
                });
            }
        }), CLOCK);
    }

    /** A source that holds the given subjects with their anchors, and answers those anchored on or before the cutoff. */
    private static ExpiringRecords source(Map<String, LocalDate> anchors, List<LocalDate> asked) {
        return (c, cutoff, limit) -> {
            asked.add(cutoff);
            return Flux.fromIterable(anchors.entrySet()).filter(e -> !e.getValue().isAfter(cutoff))
                    .map(e -> new ExpiringRecords.Expired(T, e.getKey())).take(limit);
        };
    }

    @Test
    void aRecordExpiresOnlyAfterItsPeriodHasPassed() {
        RetentionRule r = rule(CLINICAL, Period.ofYears(3), RetentionRule.Disposal.ERASE);
        LocalDate created = LocalDate.of(2023, 12, 21);
        assertEquals(LocalDate.of(2026, 12, 21), r.expiresOn(created));
        assertFalse(r.isExpired(created, LocalDate.of(2026, 12, 21)), "the last day it may be kept");
        assertTrue(r.isExpired(created, LocalDate.of(2026, 12, 22)));
    }

    @Test
    void theCutoffNeverNamesARecordThatHasNotExpiredEvenAtMonthEnds() {
        RetentionRule r = rule(CLINICAL, Period.ofMonths(1), RetentionRule.Disposal.ERASE);
        for (LocalDate day = LocalDate.of(2026, 1, 1); day.isBefore(LocalDate.of(2028, 3, 1)); day = day.plusDays(1)) {
            LocalDate cutoff = r.latestExpiredAnchor(day);
            assertTrue(r.isExpired(cutoff, day), "anchored on the cutoff, expired on " + day);
        }
    }

    @Test
    void theSweepErasesWhatHasExpiredAndOnlyThat() {
        List<LocalDate> asked = new ArrayList<>();
        Map<String, LocalDate> anchors = Map.of("old-1", LocalDate.of(2020, 1, 1), "old-2", LocalDate.of(2023, 12, 20),
                "recent", LocalDate.of(2025, 6, 1));
        RetentionSweep sweep = new RetentionSweep(RetentionPolicy.of(List.of(rule(CLINICAL, Period.ofYears(3), RetentionRule.Disposal.ERASE))),
                Map.of(CLINICAL, source(anchors, asked)), erasure(), CLOCK);

        Map<String, RetentionSweep.ClassReport> report = sweep.run("retention-engine").block();

        assertEquals(new RetentionSweep.ClassReport(2, 0, 0, 0), report.get("clinical-record"));
        assertEquals(2, erased.size());
        assertTrue(erased.stream().noneMatch(s -> s.contains("recent")));
        assertEquals(List.of(LocalDate.of(2023, 12, 20)), asked);
    }

    @Test
    void aLegalHoldLeavesTheRecordAndTheSweepGoesOn() {
        holds.place(ErasureScope.subject(T, "held-1"), "litigation", "counsel-1").block();
        Map<String, LocalDate> anchors = Map.of("held-1", LocalDate.of(2019, 1, 1), "free-1", LocalDate.of(2019, 1, 1));
        RetentionSweep sweep = new RetentionSweep(RetentionPolicy.of(List.of(rule(CLINICAL, Period.ofYears(3), RetentionRule.Disposal.ERASE))),
                Map.of(CLINICAL, source(anchors, new ArrayList<>())), erasure(), CLOCK);

        RetentionSweep.ClassReport r = sweep.run("retention-engine").block().get("clinical-record");

        assertEquals(1, r.erased());
        assertEquals(1, r.held());
        assertEquals(1, erased.size());
        assertTrue(erased.get(0).contains("free-1"));
    }

    @Test
    void aReviewRuleListsAndNeverErases() {
        Map<String, LocalDate> anchors = Map.of("a", LocalDate.of(2015, 1, 1), "b", LocalDate.of(2016, 1, 1));
        RetentionSweep sweep = new RetentionSweep(RetentionPolicy.of(List.of(rule(NOTES, Period.ofYears(5), RetentionRule.Disposal.REVIEW))),
                Map.of(NOTES, source(anchors, new ArrayList<>())), erasure(), CLOCK);

        assertEquals(new RetentionSweep.ClassReport(0, 0, 0, 2), sweep.run("retention-engine").block().get("free-note"));
        assertTrue(erased.isEmpty());
    }

    @Test
    void aFailureOfOneSubjectIsCountedAndTheNextRunTriesAgain() {
        ErasureHook failing = new ErasureHook() {
            @Override
            public String name() {
                return "failing";
            }

            @Override
            public Mono<Long> erase(ErasureScope scope) {
                return scope.toString().contains("bad") ? Mono.error(new IllegalStateException("down")) : Mono.just(1L);
            }
        };
        Map<String, LocalDate> anchors = Map.of("bad", LocalDate.of(2019, 1, 1), "good", LocalDate.of(2019, 1, 1));
        RetentionSweep sweep = new RetentionSweep(RetentionPolicy.of(List.of(rule(SESSIONS, Period.ofDays(30), RetentionRule.Disposal.ERASE))),
                Map.of(SESSIONS, source(anchors, new ArrayList<>())), new Erasure(holds, List.of(failing), CLOCK), CLOCK);

        assertEquals(new RetentionSweep.ClassReport(1, 0, 1, 0), sweep.run("retention-engine").block().get("login-session"));
    }

    @Test
    void aRuleWithoutASourceOrTwoRulesForOneClassAreRefusedAtStart() {
        RetentionPolicy policy = RetentionPolicy.of(List.of(rule(CLINICAL, Period.ofYears(3), RetentionRule.Disposal.ERASE)));
        assertThrows(IllegalArgumentException.class, () -> new RetentionSweep(policy, Map.of(), erasure(), CLOCK));
        assertThrows(IllegalArgumentException.class, () -> RetentionPolicy.of(List.of(rule(CLINICAL, Period.ofYears(3), RetentionRule.Disposal.ERASE),
                rule(CLINICAL, Period.ofYears(4), RetentionRule.Disposal.REVIEW))));
        assertThrows(IllegalArgumentException.class, () -> RecordClass.of("Not A Code"));
        assertThrows(IllegalArgumentException.class, () -> rule(CLINICAL, Period.ZERO, RetentionRule.Disposal.ERASE));
        assertTrue(RetentionPolicy.of(List.of()).rule(CLINICAL).isEmpty(), "a class with no rule is never disposed of");
    }
}
