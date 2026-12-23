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

package com.techeazyhq.kit.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class CaseBoardTest {

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");

    private final CaseBoard board = new CaseBoard(SlaPolicy.standard(), Duration.ofHours(24));

    private static Signal signal(Severity severity, Instant at) {
        return new Signal("AD-07", "tenant-a", "actor-1", severity, at);
    }

    @Test
    void repeatedSignalsMakeOneCaseThatTakesTheWorstSeverityAndTheShorterTimes() {
        Case first = board.raise(signal(Severity.P3, T0));
        Case second = board.raise(signal(Severity.P1, T0.plusSeconds(60)));
        Case third = board.raise(signal(Severity.P4, T0.plusSeconds(120)));

        assertEquals(first.number(), third.number());
        assertEquals(3, third.signals());
        assertEquals(Severity.P1, third.severity());
        assertEquals(T0.plusSeconds(60).plus(Duration.ofMinutes(15)), second.acknowledgeBy());
        assertEquals(second.acknowledgeBy(), third.acknowledgeBy());
    }

    @Test
    void anotherSubjectIsAnotherCase() {
        Case one = board.raise(signal(Severity.P2, T0));
        Case other = board.raise(new Signal("AD-07", "tenant-a", "actor-2", Severity.P2, T0));
        assertNotEquals(one.number(), other.number());
    }

    @Test
    void timersRunOutUntilTheCaseIsTakenAndThenUntilItIsClosed() {
        Case c = board.raise(signal(Severity.P1, T0));
        assertFalse(c.acknowledgementOverdue(T0.plus(Duration.ofMinutes(15))));
        assertEquals(List.of(c), board.overdue(T0.plus(Duration.ofMinutes(16))));

        Case taken = board.acknowledge(c.number(), "analyst-1", T0.plusSeconds(30));
        assertTrue(board.overdue(T0.plus(Duration.ofHours(1))).isEmpty());
        assertTrue(taken.resolutionOverdue(T0.plus(Duration.ofHours(5))));
        assertThrows(IllegalStateException.class, () -> board.acknowledge(c.number(), "analyst-2", T0));

        board.close(c.number(), Case.Reason.CONFIRMED_INCIDENT, "analyst-1", T0.plus(Duration.ofHours(1)));
        assertTrue(board.overdue(T0.plus(Duration.ofDays(30))).isEmpty());
        assertThrows(IllegalStateException.class,
                () -> board.close(c.number(), Case.Reason.DUPLICATE, "analyst-1", T0.plus(Duration.ofHours(2))));
    }

    @Test
    void aClosedFalsePositiveStaysQuietButAConfirmedIncidentOpensAgain() {
        Case fp = board.raise(signal(Severity.P2, T0));
        board.close(fp.number(), Case.Reason.FALSE_POSITIVE, "analyst-1", T0.plusSeconds(10));
        assertEquals(fp.number(), board.raise(signal(Severity.P2, T0.plus(Duration.ofHours(23)))).number());

        Case later = board.raise(signal(Severity.P2, T0.plus(Duration.ofHours(30))));
        assertNotEquals(fp.number(), later.number());
        board.close(later.number(), Case.Reason.CONFIRMED_INCIDENT, "analyst-1", T0.plus(Duration.ofHours(31)));
        assertNotEquals(later.number(), board.raise(signal(Severity.P2, T0.plus(Duration.ofHours(32)))).number());
        assertEquals(0.5, board.falsePositiveRate("AD-07").orElseThrow());
    }

    @Test
    void namesAndValuesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Signal("AD-07", "tenant-a", "Asha Rao", Severity.P2, T0));
    }
}
