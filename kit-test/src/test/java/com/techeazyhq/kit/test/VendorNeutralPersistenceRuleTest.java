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


package com.techeazyhq.kit.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.util.List;
import org.junit.jupiter.api.Test;

class VendorNeutralPersistenceRuleTest {

    private static List<String> check(String base) {
        return VendorNeutralPersistenceRule.violations(new ClassFileImporter().importPackages(base), base);
    }

    @Test
    void databaseCodeInAVendorAdapterOrTheCompositionRootPasses() {
        assertEquals(List.of(), check("com.techeazyhq.kit.test.vfix.good"));
    }

    @Test
    void databaseCodeAnywhereElseAndAdaptersThatReachIntoEachOtherFail() {
        List<String> found = check("com.techeazyhq.kit.test.vfix.bad");
        assertEquals(4, found.size(), String.join("\n", found));
        assertTrue(found.stream().anyMatch(v -> v.startsWith("com.techeazyhq.kit.test.vfix.bad.app.LeakyQuery uses java.sql outside a vendor adapter")));
        assertTrue(found.stream().anyMatch(v -> v.startsWith("com.techeazyhq.kit.test.vfix.bad.infra.UnnamedAdapter uses java.sql")));
        assertTrue(found.stream().anyMatch(v -> v.contains("CrossVendor (the mongo adapter) depends on postgres")));
        assertTrue(found.stream().anyMatch(v -> v.contains("MixedStores (the mongo adapter) depends on another kind of database (java.sql)")));
    }

    @Test
    void anAdapterPackageIsNamedForAKnownVendor() {
        assertEquals("postgres", VendorNeutralPersistenceRule.vendorOf("a.b.infra.postgres.rows", "a.b"));
        assertNull(VendorNeutralPersistenceRule.vendorOf("a.b.infra.sql", "a.b"));
        assertNull(VendorNeutralPersistenceRule.vendorOf("a.b.app.postgres", "a.b"));
    }
}
