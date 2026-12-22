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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DeidentificationTest {

    private static final byte[] KEY = new byte[32];
    private static final byte[] OTHER_KEY = new byte[32];

    static {
        java.util.Arrays.fill(KEY, (byte) 7);
        java.util.Arrays.fill(OTHER_KEY, (byte) 9);
    }

    private static Map<String, String> patient(String id, String name, String age, String dob, String pin, String dx) {
        Map<String, String> r = new LinkedHashMap<>();
        r.put("patientId", id);
        r.put("name", name);
        r.put("age", age);
        r.put("admitted", dob);
        r.put("pin", pin);
        r.put("diagnosis", dx);
        return r;
    }

    private static Deidentifier deidentifier() {
        Map<String, Rule> rules = new LinkedHashMap<>();
        rules.put("patientId", new Rule.Pseudonymise(KEY, "analytics-2026"));
        rules.put("age", new Rule.AgeBand(10, 90));
        rules.put("admitted", new Rule.DatePart(false));
        rules.put("pin", new Rule.PinPrefix(3));
        rules.put("diagnosis", new Rule.Keep());
        return new Deidentifier(rules);
    }

    @Test
    void aFieldWithNoRuleIsDroppedAndTheOthersAreGeneralised() {
        Map<String, String> out = deidentifier().apply(patient("P-1", "Asha Rao", "47", "2026-03-14", "560034", "E11")).orElseThrow();

        assertFalse(out.containsKey("name"), "no rule, no release");
        assertEquals("40-49", out.get("age"));
        assertEquals("2026", out.get("admitted"));
        assertEquals("560", out.get("pin"));
        assertEquals("E11", out.get("diagnosis"));
        assertFalse(out.values().stream().anyMatch(v -> v.contains("Asha") || v.contains("P-1")));
    }

    @Test
    void thePseudonymJoinsRecordsOfOnePersonButNotAcrossPurposesOrKeys() {
        String a = new Rule.Pseudonymise(KEY, "analytics-2026").apply("P-1").orElseThrow();
        assertEquals(a, new Rule.Pseudonymise(KEY, "analytics-2026").apply("P-1").orElseThrow());
        assertNotEquals(a, new Rule.Pseudonymise(KEY, "research-2026").apply("P-1").orElseThrow());
        assertNotEquals(a, new Rule.Pseudonymise(OTHER_KEY, "analytics-2026").apply("P-1").orElseThrow());
        assertNotEquals(a, new Rule.Pseudonymise(KEY, "analytics-2026").apply("P-2").orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> new Rule.Pseudonymise(new byte[8], "p"));
    }

    @Test
    void theVeryOldAreTopCodedAndWhatCannotBeMadeSafeIsNotReleased() {
        assertEquals("90+", new Rule.AgeBand(10, 90).apply("97").orElseThrow());
        assertTrue(new Rule.AgeBand(10, 90).apply("400").isEmpty());
        assertTrue(new Rule.DatePart(true).apply("14/03/2026").isEmpty());
        assertTrue(new Rule.PinPrefix(3).apply("56 0034").isEmpty());
        assertTrue(deidentifier().apply(patient("P-1", "x", "400", "2026-03-14", "560034", "E11")).isEmpty());
    }

    private static List<Map<String, String>> cohort(int perClass, int classes) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (int c = 0; c < classes; c++) {
            for (int i = 0; i < perClass; i++) {
                rows.add(patient("P-" + c + "-" + i, "n", String.valueOf(20 + c * 10), "2026-01-0" + (1 + i % 9), "5600" + (10 + c), "E11"));
            }
        }
        return rows;
    }

    @Test
    void aCohortWhoseClassesAreBigEnoughIsReleasedAndMeasured() {
        var pipeline = new DeidentificationPipeline(deidentifier(), List.of("age", "admitted", "pin"), ReidentificationRisk.Thresholds.strict());

        var release = pipeline.run(cohort(6, 3));

        assertTrue(release.report().approved());
        assertEquals(18, release.records().size());
        assertEquals(6, release.report().risk().smallestClass());
        assertEquals(0, release.report().suppressed());
    }

    @Test
    void aPersonWhoStandsOutIsSuppressedBeforeTheReleaseAndTheRiskIsMeasuredOnWhatIsLeft() {
        List<Map<String, String>> rows = cohort(6, 2);
        rows.add(patient("P-odd", "n", "88", "2019-05-05", "700001", "Z00")); // alone in their class

        var release = new DeidentificationPipeline(deidentifier(), List.of("age", "admitted", "pin"),
                ReidentificationRisk.Thresholds.strict()).run(rows);

        assertTrue(release.report().approved());
        assertEquals(1, release.report().suppressed());
        assertEquals(12, release.records().size());
        assertTrue(release.records().stream().noneMatch(r -> "700".equals(r.get("pin"))));
    }

    @Test
    void nothingIsReleasedWhenTheMeasureFailsOrThereIsNothingToRelease() {
        // every class is below k, so all are suppressed and nothing is left
        var release = new DeidentificationPipeline(deidentifier(), List.of("age", "admitted", "pin"),
                ReidentificationRisk.Thresholds.strict()).run(cohort(2, 4));

        assertFalse(release.report().approved());
        assertTrue(release.records().isEmpty());
        assertEquals(8, release.report().suppressed());
        assertEquals(0, release.report().released());

        var measured = ReidentificationRisk.measure(cohort(2, 3).stream().map(r -> deidentifier().apply(r).orElseThrow()).toList(),
                List.of("age", "admitted", "pin"), ReidentificationRisk.Thresholds.strict());
        assertFalse(measured.passes());
        assertEquals(2, measured.smallestClass());
        assertEquals(1.0, measured.shareBelowK());
    }

    @Test
    void aRiskTestWithNoQuasiIdentifiersIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new DeidentificationPipeline(deidentifier(), List.of(), ReidentificationRisk.Thresholds.strict()));
        assertThrows(IllegalArgumentException.class, () -> new ReidentificationRisk.Thresholds(1, 0));
    }
}
