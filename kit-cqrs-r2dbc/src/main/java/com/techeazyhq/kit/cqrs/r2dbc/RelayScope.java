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

import java.util.Objects;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * The scope in which the log's own machinery (the relay, the projection runner) reads and records across tenants, when the tables
 * have row-level security ({@link CqrsSchema#rowLevelSecurity}): a transaction that sets {@link CqrsSchema#RELAY_SCOPE_SETTING} to
 * {@link CqrsSchema#RELAY_SCOPE} with {@code set_config(..., true)}, so the setting ends with the transaction and a pooled connection
 * never keeps it. Joins a transaction that is already open on the same connection factory (the projection runner's
 * {@code atomically}); the scope then lasts until that transaction ends. Without row-level security the setting changes nothing.
 */
final class RelayScope {

    private final DatabaseClient db;
    private final TransactionalOperator tx;

    RelayScope(DatabaseClient db) {
        this.db = Objects.requireNonNull(db, "db");
        this.tx = TransactionalOperator.create(new R2dbcTransactionManager(db.getConnectionFactory()));
    }

    <T> Flux<T> many(Flux<T> work) {
        return tx.transactional(enter().thenMany(work));
    }

    <T> Mono<T> one(Mono<T> work) {
        return tx.transactional(enter().then(work));
    }

    private Mono<Void> enter() {
        return db.sql("SELECT set_config('" + CqrsSchema.RELAY_SCOPE_SETTING + "', '" + CqrsSchema.RELAY_SCOPE + "', true)")
                .fetch().rowsUpdated().then();
    }
}
