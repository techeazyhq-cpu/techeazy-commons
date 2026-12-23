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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FeedbackTunerTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final FeedbackTuner.Budget BUDGET = new FeedbackTuner.Budget(0.4, 1, 10, 1, 3);

    private static Case closed(Case.Reason reason) {
        return new Case(1, "D", "t1", "s", Severity.P3, Case.Status.CLOSED, 1, NOW, NOW, NOW.plus(Duration.ofHours(1)),
                NOW.plus(Duration.ofHours(2)), Optional.empty(), Optional.empty(), Optional.of(new Case.Resolution(reason, "a", NOW)));
    }

    private static double next(double threshold, Case.Reason... reasons) {
        List<Case> cases = new ArrayList<>();
        for (Case.Reason r : reasons) {
            cases.add(closed(r));
        }
        return FeedbackTuner.review("D", cases, threshold, BUDGET).threshold();
    }

    @Test
    void feedbackChangesTheThreshold() {
        var noise = Case.Reason.FALSE_POSITIVE;
        var real = Case.Reason.CONFIRMED_INCIDENT;

        assertEquals(6, next(5, noise, noise, noise));
        assertEquals(10, next(10, noise, noise, noise));
        assertEquals(5, next(5, noise, noise, real));
        assertEquals(4, next(5, real, real, real));
        assertEquals(5, next(5, noise, noise));
    }

    @Test
    void theReviewShowsWhetherTheBudgetIsBroken() {
        assertTrue(FeedbackTuner.review("D", List.of(closed(Case.Reason.FALSE_POSITIVE)), 5, BUDGET).overBudget());
    }
}
