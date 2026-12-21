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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The release of a dataset to analytics: de-identify every record, set aside the ones that could not be made safe, drop the records in
 * classes smaller than k (suppression), and then <em>measure</em> what is left. The release is {@code released} only when the measure
 * passes; otherwise nothing is released, and the report says why in counts.
 */
public final class DeidentificationPipeline {

    /** What happened: counts only, never a value. */
    public record Report(int received, int unsafe, int suppressed, int released, ReidentificationRisk.Result risk, boolean approved) {
    }

    /** The release and its report; {@code records} is empty when it is not approved. */
    public record Release(List<Map<String, String>> records, Report report) {
    }

    private final Deidentifier deidentifier;
    private final List<String> quasiIdentifiers;
    private final ReidentificationRisk.Thresholds thresholds;

    public DeidentificationPipeline(Deidentifier deidentifier, List<String> quasiIdentifiers, ReidentificationRisk.Thresholds thresholds) {
        this.deidentifier = Objects.requireNonNull(deidentifier, "deidentifier");
        this.quasiIdentifiers = List.copyOf(quasiIdentifiers);
        this.thresholds = Objects.requireNonNull(thresholds, "thresholds");
        if (quasiIdentifiers.isEmpty()) {
            throw new IllegalArgumentException("name the quasi-identifiers: a risk test with none tests nothing");
        }
    }

    public Release run(List<Map<String, String>> records) {
        List<Map<String, String>> safe = new ArrayList<>();
        int unsafe = 0;
        for (Map<String, String> record : records) {
            deidentifier.apply(record).ifPresentOrElse(safe::add, () -> { });
        }
        unsafe = records.size() - safe.size();

        Map<List<String>, Integer> sizes = new HashMap<>();
        safe.forEach(r -> sizes.merge(key(r), 1, Integer::sum));
        List<Map<String, String>> kept = safe.stream().filter(r -> sizes.get(key(r)) >= thresholds.minK()).toList();
        int suppressed = safe.size() - kept.size();

        ReidentificationRisk.Result risk = ReidentificationRisk.measure(kept, quasiIdentifiers, thresholds);
        Report report = new Report(records.size(), unsafe, suppressed, risk.passes() ? kept.size() : 0, risk, risk.passes());
        return new Release(risk.passes() ? kept : List.of(), report);
    }

    private List<String> key(Map<String, String> record) {
        return quasiIdentifiers.stream().map(q -> record.getOrDefault(q, "")).toList();
    }
}
