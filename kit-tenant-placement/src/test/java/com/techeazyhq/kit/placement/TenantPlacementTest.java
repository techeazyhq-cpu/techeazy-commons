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

package com.techeazyhq.kit.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TenantPlacementTest {

    private static final UUID A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");

    @Test
    void aPlacementIsReadFromConfigurationAndWrittenBackTheSame() {
        for (String text : new String[] {"shared", "schema:tenant_b", "database:hospital_group"}) {
            assertEquals(text, TenantPlacement.parse(text).toString());
        }
        assertEquals(IsolationTier.SCHEMA, TenantPlacement.parse(" schema:tenant_b ").tier());
    }

    @Test
    void anythingElseIsRefusedNeverReadAsShared() {
        for (String text : new String[] {null, "", "SHARED", "schema:", "schema:Tenant", "schema:a;drop", "schema:pg_catalog",
                "database:", "database:a b", "tier2"}) {
            assertThrows(IllegalArgumentException.class, () -> TenantPlacement.parse(text), String.valueOf(text));
        }
        assertThrows(IllegalArgumentException.class, () -> new TenantPlacement(IsolationTier.SHARED, "x", null));
        assertThrows(IllegalArgumentException.class, () -> new TenantPlacement(IsolationTier.SCHEMA, "x", "y"));
    }

    @Test
    void aTenantNotNamedHasTheDefault() {
        TenantPlacements placements = ConfiguredTenantPlacements.parse("shared", Map.of(B.toString(), "schema:tenant_b"));

        assertEquals(TenantPlacement.shared(), placements.of(A));
        assertEquals(TenantPlacement.schema("tenant_b"), placements.of(B));
        assertEquals(1, placements.named().size());
        assertEquals(TenantPlacement.shared(), ConfiguredTenantPlacements.parse("", Map.of()).of(A));
    }

    @Test
    void aSchemaOrADatabaseIsOneTenantsOwn() {
        assertThrows(IllegalArgumentException.class, () -> ConfiguredTenantPlacements.parse("shared",
                Map.of(A.toString(), "schema:same", B.toString(), "schema:same")));
        assertThrows(IllegalArgumentException.class, () -> ConfiguredTenantPlacements.parse("shared",
                Map.of(A.toString(), "database:same", B.toString(), "database:same")));
        assertThrows(IllegalArgumentException.class, () -> ConfiguredTenantPlacements.parse("schema:everyone", Map.of()));
    }
}
