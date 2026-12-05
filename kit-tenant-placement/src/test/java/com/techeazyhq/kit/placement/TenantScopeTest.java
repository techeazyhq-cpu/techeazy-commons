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

import com.techeazyhq.kit.test.PgIntegrationTestBase;
import io.r2dbc.pool.ConnectionPool;
import io.r2dbc.pool.ConnectionPoolConfiguration;
import io.r2dbc.spi.ConnectionFactories;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Mono;

/**
 * One repository's statements, unchanged, for a tenant on each tier, as a role that is neither superuser nor owner, over pools of one
 * connection so each call reuses the connection of the call before: each tenant's rows land where it is placed, each reads only its
 * own, and a connection goes back to the pool with neither the tenant nor the search path.
 */
class TenantScopeTest extends PgIntegrationTestBase {

    private static final UUID A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"); // tier 1
    private static final UUID B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"); // tier 2
    private static final UUID C = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc"); // tier 3

    private static final TenantPlacements PLACEMENTS = ConfiguredTenantPlacements.parse("shared",
            Map.of(B.toString(), "schema:tenant_b", C.toString(), "database:group_c"));

    private ConnectionPool service;
    private ConnectionPool groupC;
    private TenantScope scope;

    /** The tenant table, as a service's migration writes it: the tenant on every row, under FORCEd row-level security. */
    private static String table(String schema) {
        return """
                CREATE SCHEMA %1$s;
                CREATE TABLE %1$s.item (id uuid PRIMARY KEY, tenant_id uuid NOT NULL, name text NOT NULL);
                ALTER TABLE %1$s.item ENABLE ROW LEVEL SECURITY;
                ALTER TABLE %1$s.item FORCE ROW LEVEL SECURITY;
                CREATE POLICY item_isolation ON %1$s.item
                    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
                    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
                GRANT USAGE ON SCHEMA %1$s TO placement_app;
                GRANT SELECT, INSERT ON %1$s.item TO placement_app;
                """.formatted(schema);
    }

    @BeforeAll
    static void databases() throws Exception {
        try (Connection c = admin(POSTGRES.getDatabaseName()); Statement s = c.createStatement()) {
            s.execute("CREATE ROLE placement_app LOGIN PASSWORD 'placement_app' NOSUPERUSER NOBYPASSRLS");
            s.execute(table("svc"));
            s.execute(table("tenant_b"));
            s.execute("CREATE DATABASE group_c");
        }
        try (Connection c = admin("group_c"); Statement s = c.createStatement()) {
            s.execute(table("svc"));
        }
    }

    private static Connection admin(String database) throws Exception {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + database),
                POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static ConnectionPool pool(String database) {
        return new ConnectionPool(ConnectionPoolConfiguration.builder(ConnectionFactories.get("r2dbc:postgresql://placement_app:placement_app@"
                + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + database + "?schema=svc")).initialSize(1).maxSize(1).build());
    }

    @BeforeEach
    void connect() throws Exception {
        for (String[] t : new String[][] {{POSTGRES.getDatabaseName(), "svc"}, {POSTGRES.getDatabaseName(), "tenant_b"}, {"group_c", "svc"}}) {
            try (Connection c = admin(t[0]); Statement s = c.createStatement()) {
                s.execute("TRUNCATE " + t[1] + ".item");
            }
        }
        service = pool(POSTGRES.getDatabaseName());
        groupC = pool("group_c");
        scope = new TenantScope("app.tenant_id", "svc", service, Map.of("group_c", groupC), PLACEMENTS);
    }

    @AfterEach
    void close() {
        service.dispose();
        groupC.dispose();
    }

    // --- the repository: the same statements for every tenant, tables named without a schema ---

    private Mono<Void> save(UUID tenant, String name) {
        return scope.one(tenant, s -> s.db().sql("INSERT INTO item (id, tenant_id, name) VALUES (:id, :tenant, :name)")
                .bind("id", UUID.randomUUID()).bind("tenant", tenant).bind("name", name).then());
    }

    /** Every row the transaction can see, with no tenant in the query: only row-level security and the placement decide. */
    private List<String> everything(UUID tenant) {
        return scope.many(tenant, s -> s.db().sql("SELECT name FROM item ORDER BY name").map((row, meta) -> row.get("name", String.class))
                .all()).collectList().block();
    }

    @Test
    void eachTenantsRowsLandWhereItIsPlacedAndItReadsOnlyThem() throws Exception {
        save(A, "a1").block();
        save(B, "b1").block();
        save(C, "c1").block();
        save(A, "a2").block();

        assertEquals(List.of("a1", "a2"), everything(A));
        assertEquals(List.of("b1"), everything(B));
        assertEquals(List.of("c1"), everything(C));

        assertEquals(List.of("a1", "a2"), rows(POSTGRES.getDatabaseName(), "svc.item"));
        assertEquals(List.of("b1"), rows(POSTGRES.getDatabaseName(), "tenant_b.item"));
        assertEquals(List.of("c1"), rows("group_c", "svc.item"));
    }

    @Test
    void aTenantOfAnotherTierStillSeesNothingOfAnotherTenant() {
        save(A, "a1").block();
        // a tenant placed in the shared schema by mistake (as B is not) would meet A's rows: row-level security still hides them
        TenantScope wrong = new TenantScope("app.tenant_id", "svc", service, Map.of(), ConfiguredTenantPlacements.parse("shared", Map.of()));

        assertEquals(List.of(), wrong.many(B, s -> s.db().sql("SELECT name FROM item").map((row, meta) -> row.get("name", String.class))
                .all()).collectList().block());
    }

    @Test
    void aConnectionGoesBackWithNeitherTheTenantNorTheSearchPath() {
        save(B, "b1").block();
        DatabaseClient raw = DatabaseClient.create(service);

        // the pool has one connection: this is the one B's transaction used
        Map<String, Object> after = raw.sql("SELECT current_setting('app.tenant_id', true) AS tenant, current_setting('search_path') AS path")
                .fetch().one().block();
        assertEquals("", String.valueOf(after.get("tenant")));
        assertEquals("svc", String.valueOf(after.get("path")).replace("\"", ""));

        assertThrows(RuntimeException.class, () -> scope.one(B, s -> s.db().sql("INSERT INTO item (id, tenant_id, name) VALUES (:id, :t, 'x')")
                .bind("id", UUID.randomUUID()).bind("t", A).then()).block(), "a row of another tenant is refused");
        assertEquals("", String.valueOf(raw.sql("SELECT current_setting('app.tenant_id', true) AS tenant").fetch().one().block().get("tenant")));
    }

    @Test
    void aPlacementTheServiceCannotServeIsRefusedAtStart() {
        assertThrows(IllegalArgumentException.class, () -> new TenantScope("app.tenant_id", "svc", service, Map.of(), PLACEMENTS));
        assertThrows(IllegalArgumentException.class, () -> new TenantScope("app.tenant_id", "svc", service, Map.of(),
                ConfiguredTenantPlacements.parse("shared", Map.of(B.toString(), "schema:svc"))));
        assertThrows(IllegalArgumentException.class, () -> new TenantScope("tenant", "svc", service, Map.of(),
                ConfiguredTenantPlacements.parse("shared", Map.of())));
        assertThrows(IllegalArgumentException.class, () -> new TenantScope("app.tenant_id", "Svc", service, Map.of(),
                ConfiguredTenantPlacements.parse("shared", Map.of())));
    }

    private static List<String> rows(String database, String table) throws Exception {
        List<String> names = new ArrayList<>();
        try (Connection c = admin(database); Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT name FROM " + table + " ORDER BY name")) {
            while (r.next()) {
                names.add(r.getString(1));
            }
        }
        return names;
    }
}
