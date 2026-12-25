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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SubjectExportTest {

    private static SubjectExport.Source source(String name, boolean fails) {
        return new SubjectExport.Source() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public List<String> recordsOf(String tenantRef, String subjectRef) {
                if (fails) {
                    throw new IllegalStateException("down");
                }
                return List.of(name + ":" + subjectRef);
            }
        };
    }

    @Test
    void theExportIsCompleteOnlyWhenEveryServiceAnswered() {
        assertTrue(new SubjectExport(List.of(source("reg", false), source("lab", false))).assemble("t", "s").complete());

        SubjectExport.Export partial = new SubjectExport(List.of(source("reg", false), source("lab", true))).assemble("t", "s");
        assertFalse(partial.complete());
        assertEquals(List.of("lab"), partial.missing());
        assertEquals(List.of("reg:s"), partial.parts().get("reg"));
    }
}
