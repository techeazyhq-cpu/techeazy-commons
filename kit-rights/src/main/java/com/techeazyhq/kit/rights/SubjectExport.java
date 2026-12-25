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

package com.techeazyhq.kit.rights;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Gathers one person's data from every service that holds some. The export says it is complete only when each of them answered; one that
 * fails is named as missing and never passed over in silence.
 */
public final class SubjectExport {

    /** One service's part: its name, and the person's records as that service writes them. */
    public interface Source {
        String name();

        List<String> recordsOf(String tenantRef, String subjectRef);
    }

    public record Export(Map<String, List<String>> parts, List<String> missing) {
        public boolean complete() {
            return missing.isEmpty();
        }
    }

    private final List<Source> sources;

    public SubjectExport(List<Source> sources) {
        this.sources = List.copyOf(sources);
        if (this.sources.isEmpty() || this.sources.stream().map(Source::name).distinct().count() != this.sources.size()) {
            throw new IllegalArgumentException("an export needs sources, each with its own name");
        }
    }

    public Export assemble(String tenantRef, String subjectRef) {
        Map<String, List<String>> parts = new TreeMap<>();
        List<String> missing = new ArrayList<>();
        for (Source source : sources) {
            try {
                parts.put(source.name(), List.copyOf(source.recordsOf(tenantRef, subjectRef)));
            } catch (RuntimeException e) {
                missing.add(source.name());
            }
        }
        return new Export(parts, missing.stream().sorted().toList());
    }
}
