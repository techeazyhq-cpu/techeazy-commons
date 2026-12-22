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

package com.techeazyhq.kit.deid;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How easily the released records can be tied back to a person by someone who knows a few facts about them (their age, their district,
 * their year of admission): records that agree on those quasi-identifiers form an equivalence class, and a class of one is a person who
 * stands out. k-anonymity is the size of the smallest class.
 */
public final class ReidentificationRisk {

    /** What the release must meet. {@code minK} is the smallest class allowed; the usual floor is 5. */
    public record Thresholds(int minK, double maxShareBelowK) {

        public Thresholds {
            if (minK < 2 || maxShareBelowK < 0 || maxShareBelowK > 1) {
                throw new IllegalArgumentException("k is at least 2 and the share is between 0 and 1");
            }
        }

        /** k of at least 5, and no record in a smaller class. */
        public static Thresholds strict() {
            return new Thresholds(5, 0);
        }
    }

    /** The measure: records, the smallest class, how many records sit in a class below k, and the share that is. */
    public record Result(int records, int smallestClass, int recordsBelowK, double shareBelowK, boolean passes) {
    }

    private ReidentificationRisk() {
    }

    public static Result measure(List<Map<String, String>> released, List<String> quasiIdentifiers, Thresholds thresholds) {
        Map<List<String>, Integer> classes = new HashMap<>();
        for (Map<String, String> record : released) {
            classes.merge(quasiIdentifiers.stream().map(q -> record.getOrDefault(q, "")).toList(), 1, Integer::sum);
        }
        int smallest = classes.values().stream().mapToInt(Integer::intValue).min().orElse(0);
        int below = classes.values().stream().filter(n -> n < thresholds.minK()).mapToInt(Integer::intValue).sum();
        double share = released.isEmpty() ? 0 : (double) below / released.size();
        return new Result(released.size(), smallest, below, share, !released.isEmpty() && share <= thresholds.maxShareBelowK());
    }
}
