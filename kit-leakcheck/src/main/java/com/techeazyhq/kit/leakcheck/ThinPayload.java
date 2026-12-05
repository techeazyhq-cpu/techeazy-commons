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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A thin event, checked as it was written: ids, codes and times only. The schema check ({@code tools/contract/thin-events.mjs})
 * holds the event's declared shape; this holds what a service actually put in its outbox or on its topic, so an event that carries
 * a value the schema does not say it may (a name, a note, a diagnosis) fails the service's tests.
 *
 * <p>Give it the event's payload as parsed JSON (maps, lists, strings, numbers, booleans, nulls): this kit reads no JSON itself. A
 * value is thin when it is null, a boolean, a number, or a token: one word of letters, digits and {@code _ . : + -}, at most
 * {@value #MAX_TOKEN} characters, as an id, a code or an ISO time is. Text with a space, a line break or any other character is
 * refused, and so is a field named for personal or clinical content unless it is a reference (its name ends in Id, Ids, Ref or
 * Refs): the same words as the schema check. A problem names the field's path and why, never its value, so a failing test does
 * not leak what it caught.
 */
public final class ThinPayload {

    /** The longest token: an id, a code or a time fits; a sentence does not. */
    public static final int MAX_TOKEN = 128;

    /** Words a field may not be named for unless it is a reference. Kept in step with DENIED_WORDS in tools/contract/thin-events.mjs. */
    public static final Set<String> DENIED_WORDS = Set.of(
            "name", "names", "firstname", "surname", "nickname", "note", "notes", "comment", "comments", "remark", "remarks", "text",
            "message", "narrative", "summary", "address", "street", "pincode", "zip", "postcode", "phone", "mobile", "email", "contact",
            "dob", "birth", "birthdate", "age", "gender", "sex", "aadhaar", "pan", "passport",
            "diagnosis", "diagnoses", "condition", "conditions", "problem", "problems", "symptom", "symptoms", "complaint", "complaints",
            "allergy", "allergies", "medication", "medications", "medicine", "medicines", "drug", "drugs", "dose", "dosage",
            "prescription", "prescriptions", "result", "results", "observation", "observations", "vital", "vitals", "finding",
            "findings", "reason", "specialty", "speciality", "procedure", "procedures", "history", "pregnancy", "disability",
            "treatment", "therapy", "icd", "snomed", "loinc");

    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:+-]{0," + (MAX_TOKEN - 1) + "}");
    private static final Pattern REFERENCE = Pattern.compile(".*(Id|Ids|Ref|Refs)$");
    private static final Pattern WORD_BREAK = Pattern.compile("(?<=[a-z0-9])(?=[A-Z])|[^A-Za-z0-9]+");

    private ThinPayload() {
    }

    /** The problems with one event's payload, with the built-in words; empty when it is thin. */
    public static List<String> problems(Map<String, ?> payload) {
        return problems(payload, DENIED_WORDS);
    }

    /** The problems with one event's payload, with a product's own words to deny; empty when it is thin. */
    public static List<String> problems(Map<String, ?> payload, Set<String> denied) {
        List<String> out = new ArrayList<>();
        if (payload == null) {
            out.add("$: no payload");
            return out;
        }
        object(payload, "$", denied, out);
        return out;
    }

    /** Fails with every problem of every payload, each under {@code surface} and the payload's position. */
    public static void assertThin(String surface, List<? extends Map<String, ?>> payloads) {
        List<String> all = new ArrayList<>();
        for (int i = 0; i < payloads.size(); i++) {
            for (String p : problems(payloads.get(i))) {
                all.add(surface + " #" + i + ": " + p);
            }
        }
        if (!all.isEmpty()) {
            throw new AssertionError(all.size() + " value(s) that must not be in an event (ids, codes and times only):\n  "
                    + String.join("\n  ", all));
        }
    }

    private static void object(Map<String, ?> map, String path, Set<String> denied, List<String> out) {
        for (Map.Entry<String, ?> e : map.entrySet()) {
            String name = String.valueOf(e.getKey());
            String at = path + "." + name;
            if (!REFERENCE.matcher(name).matches()) {
                for (String word : WORD_BREAK.split(name)) {
                    String w = word.toLowerCase(Locale.ROOT);
                    if (!w.isEmpty() && denied.contains(w)) {
                        out.add(at + ": named for '" + w + "', which is personal or clinical content; an event carries a reference (...Id)");
                        break;
                    }
                }
            }
            value(e.getValue(), at, denied, out);
        }
    }

    @SuppressWarnings("unchecked")
    private static void value(Object v, String path, Set<String> denied, List<String> out) {
        if (v == null || v instanceof Boolean || v instanceof Number) {
            return;
        }
        if (v instanceof CharSequence s) {
            if (!TOKEN.matcher(s).matches()) {
                out.add(path + ": not an id, a code or a time (" + s.length() + " characters"
                        + (s.chars().anyMatch(Character::isWhitespace) ? ", with spaces" : "") + ")");
            }
            return;
        }
        if (v instanceof Map<?, ?> m) {
            object((Map<String, ?>) m, path, denied, out);
            return;
        }
        if (v instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                value(list.get(i), path + "[" + i + "]", denied, out);
            }
            return;
        }
        out.add(path + ": a " + v.getClass().getSimpleName() + ", not a JSON value");
    }
}
