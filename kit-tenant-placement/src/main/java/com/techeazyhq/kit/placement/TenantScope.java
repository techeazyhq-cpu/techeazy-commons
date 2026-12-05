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

import io.r2dbc.spi.ConnectionFactory;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Runs work as one tenant, wherever its rows are. Each call opens a transaction on the tenant's database (the service's own on tiers 1
 * and 2, the tenant's on tier 3) and, before the work, sets for that transaction only ({@code set_config(..., true)}, so a pooled
 * connection keeps neither):
 * <ul>
 *   <li>the row-level security setting (such as {@code app.tenant_id}) to the tenant, on every tier;</li>
 *   <li>the search path: the service's schema on tiers 1 and 3; the tenant's schema and then the service's on tier 2.</li>
 * </ul>
 * So a repository that names its tables without a schema runs unchanged on every tier: on tier 2 a table the tenant has its own copy of
 * is the tenant's, and a table only the service has (the event log) is the service's. The tenant's schema must have every tenant table
 * before it is used, or a statement reaches the service's table instead, still under row-level security: a service migrates each
 * placed schema at start. Work that joins this transaction (an event log on the same connection factory) commits with it.
 */
public final class TenantScope {

    private static final String NAME = "[a-z][a-z0-9_]{0,62}";

    private final String tenantSetting;
    private final String sharedSchema;
    private final TenantPlacements placements;
    private final Route shared;
    private final Map<String, Route> databases;

    /**
     * @param tenantSetting the custom setting the row-level security policies read, such as {@code app.tenant_id}
     * @param sharedSchema  the service's own schema
     * @param shared        the connections to the service's database
     * @param databases     tier 3: the tenants' databases by key (empty when no tenant has one)
     * @param placements    where each tenant's rows are; every database it names must be in {@code databases}
     */
    public TenantScope(String tenantSetting, String sharedSchema, ConnectionFactory shared, Map<String, ConnectionFactory> databases,
                       TenantPlacements placements) {
        if (tenantSetting == null || !tenantSetting.matches("[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]*")) {
            throw new IllegalArgumentException("tenantSetting is a custom setting such as app.tenant_id");
        }
        if (sharedSchema == null || !sharedSchema.matches(NAME)) {
            throw new IllegalArgumentException("sharedSchema is a lower-case schema name");
        }
        this.tenantSetting = tenantSetting;
        this.sharedSchema = sharedSchema;
        this.placements = Objects.requireNonNull(placements, "placements");
        this.shared = new Route(Objects.requireNonNull(shared, "shared"));
        Map<ConnectionFactory, Route> routes = new IdentityHashMap<>();
        routes.put(shared, this.shared);
        this.databases = new HashMap<>();
        databases.forEach((key, factory) -> this.databases.put(key, routes.computeIfAbsent(factory, Route::new)));
        for (TenantPlacement placement : placements.named()) {
            if (placement.tier() == IsolationTier.SCHEMA && placement.schema().equals(sharedSchema)) {
                throw new IllegalArgumentException("a tenant's schema is its own, never the service's schema");
            }
            if (placement.tier() == IsolationTier.DATABASE && !this.databases.containsKey(placement.database())) {
                throw new IllegalArgumentException("a tenant is placed in database " + placement.database() + ", which is not configured");
            }
        }
    }

    /** Runs {@code work} as {@code tenantId}, in one transaction on the tenant's database. */
    public <T> Mono<T> one(UUID tenantId, Function<TenantSession, Mono<T>> work) {
        return Mono.defer(() -> {
            TenantPlacement placement = placements.of(Objects.requireNonNull(tenantId, "tenantId"));
            Route route = route(placement);
            return route.tx.transactional(enter(route, tenantId, placement).then(Mono.defer(() -> work.apply(
                    new TenantSession(route.db, placement)))));
        });
    }

    /** As {@link #one}, for work that answers many rows. */
    public <T> Flux<T> many(UUID tenantId, Function<TenantSession, Flux<T>> work) {
        return Flux.defer(() -> {
            TenantPlacement placement = placements.of(Objects.requireNonNull(tenantId, "tenantId"));
            Route route = route(placement);
            return route.tx.transactional(enter(route, tenantId, placement).thenMany(Flux.defer(() -> work.apply(
                    new TenantSession(route.db, placement)))));
        });
    }

    /** The search path a tenant's transaction gets: its schema first on tier 2, then the service's. */
    String searchPath(TenantPlacement placement) {
        return placement.tier() == IsolationTier.SCHEMA ? placement.schema() + ", " + sharedSchema : sharedSchema;
    }

    private Route route(TenantPlacement placement) {
        if (placement.tier() != IsolationTier.DATABASE) {
            return shared;
        }
        Route route = databases.get(placement.database());
        if (route == null) {
            throw new IllegalStateException("a tenant is placed in database " + placement.database() + ", which is not configured");
        }
        return route;
    }

    private Mono<Void> enter(Route route, UUID tenantId, TenantPlacement placement) {
        return route.db.sql("SELECT set_config(:setting, :tenant, true), set_config('search_path', :path, true)")
                .bind("setting", tenantSetting)
                .bind("tenant", tenantId.toString())
                .bind("path", searchPath(placement))
                .map((row, meta) -> 1)
                .one()
                .then();
    }

    private static final class Route {

        private final DatabaseClient db;
        private final TransactionalOperator tx;

        private Route(ConnectionFactory factory) {
            this.db = DatabaseClient.create(factory);
            this.tx = TransactionalOperator.create(new R2dbcTransactionManager(factory));
        }
    }
}
