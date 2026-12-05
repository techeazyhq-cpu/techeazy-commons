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

package com.techeazyhq.kit.leakcheck;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ThinPayloadTest {

    private static Map<String, Object> thin() {
        Map<String, Object> m = new HashMap<>();
        m.put("itemId", "0b7e7c55-7a4e-4e0a-9c55-1f2d3c4b5a69");
        m.put("tenantId", "11111111-1111-4111-8111-111111111111");
        m.put("occurredAt", "2026-12-05T10:15:30.123456+05:30");
        m.put("kind", "GST_REGISTRATION");
        m.put("version", 3);
        m.put("archived", false);
        m.put("parentId", null);
        m.put("facilityIds", List.of("f1", "f2"));
        m.put("party", Map.of("tenantId", "t-1", "type", "HOSPITAL"));
        return m;
    }

    private static List<String> with(String key, Object value) {
        Map<String, Object> m = thin();
        m.put(key, value);
        return ThinPayload.problems(m);
    }

    @Test
    void idsCodesAndTimesAreThin() {
        assertEquals(List.of(), ThinPayload.problems(thin()));
    }

    @Test
    void anEventWithAClinicalValueIsRefusedAndTheValueIsNeverRepeated() {
        String diagnosis = "Type 2 diabetes mellitus with nephropathy";
        List<String> found = with("label", diagnosis);
        assertEquals(1, found.size(), found.toString());
        assertTrue(found.get(0).startsWith("$.label: not an id, a code or a time") && found.get(0).contains("with spaces"), found.get(0));
        assertFalse(String.join("", found).contains("diabetes"), "a problem never repeats the value");
    }

    @Test
    void aFieldNamedForPersonalOrClinicalContentIsRefusedUnlessItIsAReference() {
        assertTrue(with("diagnosisCode", "E11.2").get(0).contains("named for 'diagnosis'"));
        assertTrue(with("patient_name", "x").get(0).contains("named for 'name'"));
        assertTrue(with("Mobile", "9876543210").get(0).contains("named for 'mobile'"));
        assertEquals(List.of(), with("diagnosisId", "d-1"));
        assertEquals(List.of(), with("prescriptionRefs", List.of("p-1")));
    }

    @Test
    void textOfAnyShapeIsRefusedAtAnyDepth() {
        assertTrue(with("ref", "x".repeat(ThinPayload.MAX_TOKEN + 1)).get(0).contains("129 characters"));
        assertTrue(with("ref", "a/b").get(0).startsWith("$.ref:"));
        assertTrue(with("ref", "").get(0).startsWith("$.ref:"));
        assertTrue(with("ref", "two\nlines").get(0).contains("with spaces"));
        assertEquals("$.party.code: not an id, a code or a time (9 characters, with spaces)",
                with("party", Map.of("code", "free text")).get(0));
        assertTrue(with("refs", List.of("ok", "not ok")).get(0).startsWith("$.refs[1]:"));
        assertTrue(with("when", new Object()).get(0).contains("not a JSON value"));
        assertEquals(List.of("$: no payload"), ThinPayload.problems(null));
    }

    @Test
    void aProductNamesItsOwnWords() {
        Map<String, Object> m = thin();
        m.put("ward", "W-7");
        assertEquals(List.of(), ThinPayload.problems(m));
        assertTrue(ThinPayload.problems(m, Set.of("ward")).get(0).contains("named for 'ward'"));
    }

    @Test
    void assertThinNamesEachEventAndPathAndFails() {
        ThinPayload.assertThin("outbox", List.of(thin(), thin()));
        Map<String, Object> bad = thin();
        bad.put("note", "seen today");
        AssertionError e = assertThrows(AssertionError.class, () -> ThinPayload.assertThin("outbox", List.of(thin(), bad)));
        assertTrue(e.getMessage().contains("outbox #1: $.note: named for 'note'"), e.getMessage());
        assertTrue(e.getMessage().contains("outbox #1: $.note: not an id"), e.getMessage());
        assertFalse(e.getMessage().contains("seen today"));
    }

    @Test
    void theDeniedWordsAreTheSchemaChecksWords() throws Exception {
        Path tool = Path.of("..", "tools", "contract", "thin-events.mjs");
        Matcher m = Pattern.compile("DENIED_WORDS = \\[(.*?)\\];", Pattern.DOTALL).matcher(Files.readString(tool));
        assertTrue(m.find(), "the schema check's word list");
        Set<String> js = new TreeSet<>(Arrays.stream(m.group(1).split(",")).map(w -> w.strip().replace("'", "")).filter(w -> !w.isEmpty()).toList());
        assertEquals(js, new TreeSet<>(ThinPayload.DENIED_WORDS));
    }
}
