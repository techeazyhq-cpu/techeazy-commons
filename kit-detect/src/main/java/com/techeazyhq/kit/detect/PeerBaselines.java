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
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * What is usual for each peer group, for detectors to compare one member against: the median and the median distance from it, which one
 * extreme value cannot drag about. A group too small to say anything, or to hide its members, has no baseline.
 */
public final class PeerBaselines {

    public static final int MINIMUM = 10;

    public record Observation(String group, double value) {
    }

    public record Baseline(double median, double spread, int count) {
    }

    /** The baselines as of {@code computedAt}; they are to be computed again once {@code stale}. */
    public record Snapshot(Instant computedAt, Map<String, Baseline> groups) {
        public Snapshot {
            groups = Map.copyOf(groups);
        }

        public boolean stale(Instant now) {
            return !now.isBefore(computedAt.plus(Duration.ofDays(1)));
        }
    }

    private PeerBaselines() {
    }

    public static Snapshot compute(List<Observation> observations, Instant at) {
        Map<String, List<Double>> groups = observations.stream().collect(Collectors.groupingBy(Observation::group, TreeMap::new,
                Collectors.mapping(Observation::value, Collectors.toList())));
        Map<String, Baseline> baselines = new TreeMap<>();
        groups.forEach((group, values) -> {
            if (values.size() >= MINIMUM) {
                double median = median(values);
                double spread = median(values.stream().map(v -> Math.abs(v - median)).toList());
                baselines.put(group, new Baseline(median, spread, values.size()));
            }
        });
        return new Snapshot(at, baselines);
    }

    private static double median(List<Double> values) {
        List<Double> sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
    }
}
