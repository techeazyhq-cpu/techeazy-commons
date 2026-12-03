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

import com.techeazyhq.kit.test.PgIntegrationTestBase;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The checks against a real PostgreSQL: a schema done right passes, and each way of getting it wrong is named. */
class PostgresRowLevelSecurityTest extends PgIntegrationTestBase {

    private static final UUID A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final String POLICY = "tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid";

    @BeforeAll
    static void schemas() throws Exception {
        try (Connection c = admin(); Statement s = c.createStatement()) {
            s.execute("CREATE ROLE app LOGIN PASSWORD 'app' NOSUPERUSER NOBYPASSRLS");
            s.execute("CREATE ROLE bypassing LOGIN PASSWORD 'bypassing' NOSUPERUSER BYPASSRLS");
            // done right
            s.execute("CREATE SCHEMA good");
            s.execute("CREATE TABLE good.item (id uuid PRIMARY KEY, tenant_id uuid NOT NULL)");
            s.execute("CREATE TABLE good.lookup (code text PRIMARY KEY)");
            s.execute("ALTER TABLE good.item ENABLE ROW LEVEL SECURITY");
            s.execute("ALTER TABLE good.item FORCE ROW LEVEL SECURITY");
            s.execute("CREATE POLICY isolation ON good.item USING (" + POLICY + ") WITH CHECK (" + POLICY + ")");
            s.execute("GRANT USAGE ON SCHEMA good TO app, bypassing");
            s.execute("GRANT SELECT, INSERT ON good.item TO app, bypassing");
            s.execute("INSERT INTO good.item VALUES ('" + UUID.randomUUID() + "', '" + A + "')");
            // every way wrong
            s.execute("CREATE SCHEMA bad");
            s.execute("CREATE TABLE bad.open (id uuid PRIMARY KEY, tenant_id uuid NOT NULL)");
            s.execute("CREATE TABLE bad.unforced (id uuid PRIMARY KEY, tenant_id uuid NOT NULL)");
            s.execute("ALTER TABLE bad.unforced ENABLE ROW LEVEL SECURITY");
            s.execute("CREATE POLICY isolation ON bad.unforced USING (" + POLICY + ")");
            s.execute("CREATE TABLE bad.owned (id uuid PRIMARY KEY, tenant_id uuid NOT NULL)");
            s.execute("ALTER TABLE bad.owned ENABLE ROW LEVEL SECURITY");
            s.execute("ALTER TABLE bad.owned FORCE ROW LEVEL SECURITY");
            s.execute("ALTER TABLE bad.owned OWNER TO app");
            s.execute("GRANT USAGE ON SCHEMA bad TO app");
            s.execute("GRANT SELECT ON bad.open TO app");
            s.execute("INSERT INTO bad.open VALUES ('" + UUID.randomUUID() + "', '" + A + "')");
            s.execute("CREATE SCHEMA empty");
        }
    }

    private static Connection admin() throws Exception {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static Connection as(String role) throws Exception {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), role, role);
    }

    @Test
    void aSchemaDoneRightHasNoGapsAndATableWithoutATenantIsNotAsked() throws Exception {
        try (Connection c = admin()) {
            assertEquals(List.of(), PostgresRowLevelSecurity.gaps(c, "good", "app"));
        }
    }

    @Test
    void everyWayOfGettingItWrongIsNamed() throws Exception {
        try (Connection c = admin()) {
            List<String> gaps = PostgresRowLevelSecurity.gaps(c, "bad", "app");

            assertTrue(gaps.contains("bad.open has a tenant_id and no row-level security"), gaps.toString());
            assertTrue(gaps.contains("bad.unforced does not FORCE row-level security, so its owner is not subject to it"), gaps.toString());
            assertTrue(gaps.contains("bad.owned has no policy"), gaps.toString());
            assertTrue(gaps.contains("bad.owned is owned by the application role app"), gaps.toString());
            assertTrue(PostgresRowLevelSecurity.gaps(c, "good", POSTGRES.getUsername()).stream().anyMatch(g -> g.contains("superuser")));
            assertTrue(PostgresRowLevelSecurity.gaps(c, "good", "bypassing").stream().anyMatch(g -> g.contains("bypasses")));
            assertEquals(List.of("schema empty has no table with a tenant_id: the check would pass on nothing"),
                    PostgresRowLevelSecurity.gaps(c, "empty", "app"));
        }
    }

    @Test
    void aReusedConnectionNeverCarriesATenantIntoTheNextTransaction() throws Exception {
        try (Connection c = as("app")) {
            assertEquals(List.of(), PostgresRowLevelSecurity.sessionReuseLeaks(c, "app.tenant_id", "good.item", A, B));
            assertTrue(c.getAutoCommit(), "the connection is handed back as it was given");
        }
    }

    @Test
    void aSessionLevelTenantIsCaughtAsALeak() throws Exception {
        try (Connection c = as("app"); Statement s = c.createStatement()) {
            s.execute("SELECT set_config('app.tenant_id', '" + A + "', false)"); // what a careless adapter does

            List<String> leaks = PostgresRowLevelSecurity.sessionReuseLeaks(c, "app.tenant_id", "good.item", A, B);

            assertTrue(leaks.stream().anyMatch(l -> l.contains("a transaction that set no tenant sees 1 row(s)")), leaks.toString());
        }
    }

    @Test
    void aTableWithoutRowLevelSecurityIsCaughtAsALeak() throws Exception {
        try (Connection c = as("app")) {
            List<String> leaks = PostgresRowLevelSecurity.sessionReuseLeaks(c, "app.tenant_id", "bad.open", A, B);

            assertTrue(leaks.stream().anyMatch(l -> l.contains("another tenant's transaction sees 1 row(s)")), leaks.toString());
        }
    }
}
