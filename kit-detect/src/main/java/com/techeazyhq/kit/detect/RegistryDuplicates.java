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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * AD-14 over one tenant's registry: one ABHA on more than one record, and one phone on more patients than a family plausibly has.
 * Values are compared as hashes the caller makes, so no identifier comes here. Every finding is for a review queue; nothing is merged.
 */
public final class RegistryDuplicates {

    public record Entry(String patientRef, String abhaHash, String phoneHash) {
    }

    private final int patientsPerPhone;

    public RegistryDuplicates(int patientsPerPhone) {
        this.patientsPerPhone = patientsPerPhone;
    }

    public List<Finding> check(String tenantRef, List<Entry> entries, Instant at) {
        List<Finding> found = new ArrayList<>();
        shared(entries, Entry::abhaHash, 1).forEach(
                ref -> found.add(new Finding("AD-14", "abha-on-several-records", tenantRef, ref, Finding.Advice.ALERT, at)));
        shared(entries, Entry::phoneHash, patientsPerPhone).forEach(
                ref -> found.add(new Finding("AD-14", "one-phone-many-patients", tenantRef, ref, Finding.Advice.ALERT, at)));
        return found;
    }

    /** The first patient of each group that shares a value beyond {@code allowed} records. */
    private static List<String> shared(List<Entry> entries, Function<Entry, String> value, int allowed) {
        Map<String, List<Entry>> groups = entries.stream().filter(e -> value.apply(e) != null)
                .collect(Collectors.groupingBy(value, TreeMap::new, Collectors.toList()));
        return groups.values().stream().filter(g -> g.stream().map(Entry::patientRef).distinct().count() > allowed)
                .map(g -> g.stream().map(Entry::patientRef).sorted().findFirst().orElseThrow()).toList();
    }
}
