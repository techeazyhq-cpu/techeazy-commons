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

package com.techeazyhq.kit.test.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionSettingRuleTest {

    @TempDir
    Path root;

    @Test
    void aTransactionLocalSettingPasses() throws Exception {
        Files.writeString(root.resolve("Good.java"), """
                class Good {
                    String a = "SELECT set_config('app.tenant_id', :tenant, true)";
                    String b = "SELECT set_config(:name, :value, TRUE)";
                    String c = "SELECT set_config('app.scope', '" + SCOPE + "', true)";
                    String d = "SET LOCAL app.tenant_id = 'x'";
                    String e = "UPDATE t SET version = :v";
                }
                """);

        assertEquals(List.of(), SessionSettingRule.violations(root));
    }

    @Test
    void aSessionLevelSettingIsFoundWithItsLine() throws Exception {
        Files.writeString(root.resolve("Bad.java"), """
                class Bad {
                    String a = "SELECT set_config('app.tenant_id', :tenant, false)";
                    String b = "SELECT set_config('app.tenant_id', :tenant)";
                    String c = "SET app.tenant_id = 'x'";
                }
                """);
        Files.writeString(root.resolve("V9__bad.sql"), "SET SESSION app.scope = 'platform';\n");

        List<String> found = SessionSettingRule.violations(root);

        assertEquals(4, found.size(), found.toString());
        assertTrue(found.get(0).endsWith("Bad.java:2 set_config without true (a session-level setting)"), found.get(0));
        assertTrue(found.stream().anyMatch(f -> f.contains("V9__bad.sql:1 SET app.scope without LOCAL")), found.toString());
    }

    @Test
    void commentsAreNotCodeAndTheLineOfAFindingAfterThemIsKept() throws Exception {
        Files.writeString(root.resolve("Commented.java"), """
                /**
                 * Lasts for the transaction only: {@code set_config(..., true)}, so when a request set app.tenant_id it ends with it.
                 */
                class Commented {
                    // the old code did set_config('app.tenant_id', :t, false); never again
                    String a = "SELECT set_config('app.tenant_id', :tenant, false)";
                }
                """);
        Files.writeString(root.resolve("V2__commented.sql"), """
                -- a transaction sees a tenant's rows when it set app.tenant_id to that tenant
                /* or when it set app.scope to 'relay' */
                SELECT 1;
                """);

        List<String> found = SessionSettingRule.violations(root);

        assertEquals(1, found.size(), found.toString());
        assertTrue(found.get(0).endsWith("Commented.java:6 set_config without true (a session-level setting)"), found.get(0));
    }

    @Test
    void aMissingRootIsNothingToCheck() {
        assertEquals(List.of(), SessionSettingRule.violations(root.resolve("absent")));
    }
}
