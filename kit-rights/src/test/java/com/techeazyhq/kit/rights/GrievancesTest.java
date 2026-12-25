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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GrievancesTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    private static Grievances.Grievance raise(String ref, String tenant) {
        return Grievances.Grievance.raise(ref, tenant, "ACCESS", Duration.ofDays(7), NOW);
    }

    @Test
    void theReportCountsOneTenantsGrievancesAgainstTheirDueDates() {
        List<Grievances.Grievance> all = List.of(raise("g1", "t").resolve("FIXED", NOW.plus(Duration.ofDays(2))),
                raise("g2", "t").escalate(), raise("g3", "other"));

        assertEquals(Map.of("ACCESS", new Grievances.Report(2, 1, 1, 1)),
                Grievances.report(all, "t", NOW, NOW.plus(Duration.ofDays(30))));
    }

    @Test
    void aGrievanceIsResolvedOnce() {
        Grievances.Grievance resolved = raise("g1", "t").resolve("FIXED", NOW);

        assertThrows(IllegalStateException.class, () -> resolved.resolve("FIXED", NOW));
        assertThrows(IllegalStateException.class, resolved::escalate);
    }
}
