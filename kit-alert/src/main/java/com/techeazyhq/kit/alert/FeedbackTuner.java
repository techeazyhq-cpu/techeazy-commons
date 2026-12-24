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

import java.util.List;

/**
 * Lets analysts' closing reasons move a detector's threshold, inside bounds a person set. Too many false positives raise it, very few
 * lower it, and too few closed cases change nothing. A confirmed incident among the cases never lets it go up past what it was, so
 * noise cannot tune away a detector that is finding real trouble.
 */
public final class FeedbackTuner {

    /** The share of false positives a detector may have, the limits of its threshold, the step, and the fewest closed cases to judge by. */
    public record Budget(double falsePositives, double lowest, double highest, double step, int minimumCases) {
    }

    /** What the dashboard shows for a detector, and the threshold to use next. */
    public record Review(String detector, int closed, double falsePositiveRate, boolean overBudget, double threshold) {
    }

    private FeedbackTuner() {
    }

    public static Review review(String detector, List<Case> cases, double threshold, Budget budget) {
        List<Case> closed = cases.stream().filter(c -> c.detector().equals(detector) && c.status() == Case.Status.CLOSED).toList();
        long wrong = closed.stream().filter(c -> c.resolution().orElseThrow().reason() == Case.Reason.FALSE_POSITIVE).count();
        boolean real = closed.stream().anyMatch(c -> c.resolution().orElseThrow().reason() == Case.Reason.CONFIRMED_INCIDENT);
        double rate = closed.isEmpty() ? 0 : (double) wrong / closed.size();
        boolean over = rate > budget.falsePositives();
        double next = threshold;
        if (closed.size() >= budget.minimumCases()) {
            if (over && !real) {
                next = Math.min(budget.highest(), threshold + budget.step());
            } else if (rate < budget.falsePositives() / 2) {
                next = Math.max(budget.lowest(), threshold - budget.step());
            }
        }
        return new Review(detector, closed.size(), rate, over, next);
    }
}
