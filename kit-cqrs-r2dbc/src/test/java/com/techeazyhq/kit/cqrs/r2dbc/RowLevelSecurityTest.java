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

package com.techeazyhq.kit.cqrs.r2dbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.techeazyhq.kit.cqrs.AggregateKey;
import com.techeazyhq.kit.cqrs.EventRecord;
import com.techeazyhq.kit.cqrs.LoggedEvent;
import com.techeazyhq.kit.test.PgIntegrationTestBase;
import io.r2dbc.pool.ConnectionPool;
import io.r2dbc.pool.ConnectionPoolConfiguration;
import io.r2dbc.spi.ConnectionFactories;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/**
 * The adapters on tables with {@link CqrsSchema#rowLevelSecurity}, as a role that is neither superuser nor owner, over a pool of one
 * connection, so every step reuses the connection of the step before: an event is appended only in its own tenant's transaction, the
 * relay and the projections still read every tenant through the relay scope, and nothing else sees any tenant's events.
 */
class RowLevelSecurityTest extends PgIntegrationTestBase {

    private static final UUID A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");

    private ConnectionPool pool;
    private DatabaseClient db;
    private TransactionalOperator tx;
    private R2dbcEventLog log;
    private R2dbcProjectionPositions positions;

    @BeforeAll
    static void schema() throws Exception {
        try (Connection c = admin(); Statement s = c.createStatement()) {
            s.execute("CREATE SCHEMA rls");
            s.execute("SET search_path TO rls");
            s.execute(CqrsSchema.DDL);
            s.execute(CqrsSchema.rowLevelSecurity("app.tenant_id"));
            s.execute("CREATE ROLE cqrs_app LOGIN PASSWORD 'cqrs_app' NOSUPERUSER NOBYPASSRLS");
            s.execute("GRANT USAGE ON SCHEMA rls TO cqrs_app");
            s.execute("GRANT SELECT, INSERT ON rls.cqrs_event_log TO cqrs_app");
            s.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON rls.cqrs_projection_position, rls.cqrs_projection_state TO cqrs_app");
        }
    }

    private static Connection admin() throws Exception {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    @BeforeEach
    void connect() throws Exception {
        try (Connection c = admin(); Statement s = c.createStatement()) {
            s.execute("TRUNCATE rls.cqrs_event_log, rls.cqrs_projection_position, rls.cqrs_projection_state RESTART IDENTITY");
        }
        pool = new ConnectionPool(ConnectionPoolConfiguration.builder(ConnectionFactories.get("r2dbc:postgresql://cqrs_app:cqrs_app@"
                + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + POSTGRES.getDatabaseName() + "?schema=rls"))
                .initialSize(1).maxSize(1).build());
        db = DatabaseClient.create(pool);
        tx = TransactionalOperator.create(new R2dbcTransactionManager(pool));
        log = new R2dbcEventLog(db);
        positions = new R2dbcProjectionPositions(db);
    }

    @AfterEach
    void close() {
        pool.dispose();
    }

    private static EventRecord event(UUID tenant, String id, long version) {
        return new EventRecord(UUID.randomUUID(), tenant, "item", id, version, "ItemCreated", Instant.parse("2026-12-03T10:00:00Z"), "{}");
    }

    /** As the product's repository does: the tenant for this transaction only, then the change's event. */
    private Mono<Void> appendAs(UUID tenantOfTransaction, EventRecord event) {
        return db.sql("SELECT set_config('app.tenant_id', :t, true)").bind("t", tenantOfTransaction.toString()).fetch().rowsUpdated()
                .then(log.append(event)).as(tx::transactional);
    }

    private long visibleEvents() {
        return db.sql("SELECT count(*) AS n FROM cqrs_event_log").map((row, meta) -> row.get("n", Long.class)).one().block();
    }

    private int backend() {
        return db.sql("SELECT pg_backend_pid() AS pid").map((row, meta) -> row.get("pid", Integer.class)).one().block();
    }

    @Test
    void theRelayReadsEveryTenantAndNothingElseSeesAnyTenantsEventsOnTheSameConnection() {
        int connection = backend();
        appendAs(A, event(A, "a1", 1)).block();
        appendAs(B, event(B, "b1", 1)).block();

        List<LoggedEvent> read = log.read(0, 10).collectList().block();
        assertEquals(List.of(A, B), read.stream().map(e -> e.event().tenantId()).toList(), "the relay reads across tenants");
        assertEquals(2L, log.head().block());

        assertEquals(0L, visibleEvents(), "after the relay's transaction, the same connection sees no tenant's events");
        assertEquals(connection, backend(), "every step ran on the one pooled connection");
    }

    @Test
    void aTransactionOfOneTenantSeesOnlyThatTenantsEvents() {
        appendAs(A, event(A, "a1", 1)).block();
        appendAs(B, event(B, "b1", 1)).block();

        long seenByA = db.sql("SELECT set_config('app.tenant_id', :t, true)").bind("t", A.toString()).fetch().rowsUpdated()
                .then(db.sql("SELECT count(*) AS n FROM cqrs_event_log").map((row, meta) -> row.get("n", Long.class)).one())
                .as(tx::transactional).block();

        assertEquals(1L, seenByA);
        assertEquals(0L, visibleEvents(), "and the tenant does not outlive its transaction");
    }

    @Test
    void anEventIsNotAppendedInAnotherTenantsTransaction() {
        assertThrows(RuntimeException.class, () -> appendAs(A, event(B, "b1", 1)).block());

        assertEquals(List.of(), log.read(0, 10).collectList().block());
    }

    @Test
    void aTransactionThatFailedLeavesNoTenantOnTheConnection() {
        assertThrows(RuntimeException.class, () -> db.sql("SELECT set_config('app.tenant_id', :t, true)").bind("t", A.toString())
                .fetch().rowsUpdated().then(db.sql("SELECT 1 / 0").fetch().rowsUpdated()).as(tx::transactional).block());
        appendAs(A, event(A, "a1", 1)).block();

        assertEquals(0L, visibleEvents());
    }

    @Test
    void theProjectionPositionsAreRecordedAndReadAcrossTenantsAndHiddenOtherwise() {
        AggregateKey a = new AggregateKey(A, "item", "a1");
        AggregateKey b = new AggregateKey(B, "item", "b1");
        positions.record("names", 1, a, 3, 10).block();
        positions.record("names", 1, b, 5, 11).block();

        assertEquals(3L, positions.appliedVersion("names", a).block());
        assertEquals(5L, positions.appliedVersion("names", b).block());
        assertEquals(0L, db.sql("SELECT count(*) AS n FROM cqrs_projection_position").map((row, meta) -> row.get("n", Long.class))
                .one().block());

        positions.reset("names").block();
        assertEquals(0L, positions.appliedVersion("names", a).block());
    }

    @Test
    void theRowLevelSecurityNeedsAProperTenantSettingName() {
        assertThrows(IllegalArgumentException.class, () -> CqrsSchema.rowLevelSecurity("tenant'; DROP TABLE x; --"));
        assertThrows(IllegalArgumentException.class, () -> CqrsSchema.rowLevelSecurity(null));
        assertTrue(CqrsSchema.rowLevelSecurity("app.tenant_id").contains("FORCE ROW LEVEL SECURITY"));
    }
}
