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


package com.techeazyhq.kit.detect;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * AD-32 and AD-33 from one service's measurements over a window: errors burning the error budget, an outbox or consumer lagging beyond
 * its budget, a cost far above usual, and configuration that is not what was released. The caller measures; this only judges.
 */
public final class PlatformHealth {

    public record Sample(String serviceRef, long requests, long errors, Duration lag, long cost, long usualCost, String releasedConfig,
            String runningConfig, Instant at) {
    }

    private final double errorBudget;
    private final Duration lagBudget;

    public PlatformHealth(double errorBudget, Duration lagBudget) {
        this.errorBudget = errorBudget;
        this.lagBudget = lagBudget;
    }

    public List<Finding> check(Sample s) {
        List<Finding> found = new ArrayList<>();
        if (s.requests() > 0 && (double) s.errors() / s.requests() > errorBudget) {
            found.add(finding("AD-32", "error-budget-exceeded", s));
        }
        if (s.lag().compareTo(lagBudget) > 0) {
            found.add(finding("AD-32", "lag-over-budget", s));
        }
        if (s.usualCost() > 0 && s.cost() > s.usualCost() * 2) {
            found.add(finding("AD-33", "cost-spike", s));
        }
        if (!s.releasedConfig().equals(s.runningConfig())) {
            found.add(finding("AD-33", "config-drift", s));
        }
        return found;
    }

    private static Finding finding(String detector, String reason, Sample s) {
        return new Finding(detector, reason, "platform", s.serviceRef(), Finding.Advice.ALERT, s.at());
    }
}
