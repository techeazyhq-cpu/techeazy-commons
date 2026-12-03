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

/**
 * The tables the adapters use. A product puts this in its own migration, in its own schema, next to its aggregates, and adds
 * what its standards require: row-level security on {@code tenant_id} ({@link #rowLevelSecurity}), column tags, grants. The library
 * creates nothing by itself.
 */
public final class CqrsSchema {

    /**
     * The setting the adapters set, for the transaction only, when they read or record across tenants: the relay reading the log, the
     * projection runner reading it and recording its positions ({@code RelayScope}). The row-level security of
     * {@link #rowLevelSecurity} lets such a transaction see every tenant's rows of the log; nothing else does.
     */
    public static final String RELAY_SCOPE_SETTING = "app.scope";
    public static final String RELAY_SCOPE = "relay";

    public static final String DDL = """
            CREATE TABLE cqrs_event_log (
                sequence       bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                id             uuid        NOT NULL UNIQUE,
                tenant_id      uuid        NOT NULL,
                aggregate_type text        NOT NULL,
                aggregate_id   text        NOT NULL,
                version        bigint      NOT NULL CHECK (version >= 1),
                type           text        NOT NULL,
                occurred_at    timestamptz NOT NULL,
                payload        text        NOT NULL,
                appended_at    timestamptz NOT NULL DEFAULT clock_timestamp(),
                UNIQUE (tenant_id, aggregate_type, aggregate_id, version)
            );
            CREATE TABLE cqrs_publish_cursor (
                relay    text   PRIMARY KEY,
                position bigint NOT NULL
            );
            CREATE TABLE cqrs_projection_state (
                projection    text   PRIMARY KEY,
                last_sequence bigint NOT NULL,
                built_with    int    NOT NULL
            );
            CREATE TABLE cqrs_projection_position (
                projection     text   NOT NULL,
                tenant_id      uuid   NOT NULL,
                aggregate_type text   NOT NULL,
                aggregate_id   text   NOT NULL,
                version        bigint NOT NULL,
                PRIMARY KEY (projection, tenant_id, aggregate_type, aggregate_id)
            );
            """;

    /**
     * For a log created before {@code appended_at} existed (it lets a reader tell a gap that may still be filled from one that
     * never will: {@link R2dbcEventLog#concurrent}). Existing rows get the time of the migration, old enough for any tolerance by
     * the time the concurrent mode is used.
     */
    public static final String ADD_APPENDED_AT =
            "ALTER TABLE cqrs_event_log ADD COLUMN IF NOT EXISTS appended_at timestamptz NOT NULL DEFAULT clock_timestamp()";

    /**
     * Row-level security for the two tables that carry a tenant, FORCEd so that even the owner is subject to it. A transaction sees a
     * tenant's rows of the log when it set {@code tenantSetting} (the product's own, such as {@code app.tenant_id}) to that tenant, and
     * every tenant's when it is in the relay scope. An event is appended only in its own tenant's transaction (the change and its event
     * commit together, so the tenant is always set). The projection runner records positions in the relay scope. With neither setting a
     * transaction sees nothing.
     */
    public static String rowLevelSecurity(String tenantSetting) {
        if (tenantSetting == null || !tenantSetting.matches("[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]*")) {
            throw new IllegalArgumentException("tenantSetting is a custom setting such as app.tenant_id");
        }
        String tenant = "tenant_id = NULLIF(current_setting('" + tenantSetting + "', true), '')::uuid";
        String relay = "current_setting('" + RELAY_SCOPE_SETTING + "', true) = '" + RELAY_SCOPE + "'";
        return """
                ALTER TABLE cqrs_event_log ENABLE ROW LEVEL SECURITY;
                ALTER TABLE cqrs_event_log FORCE ROW LEVEL SECURITY;
                CREATE POLICY cqrs_event_log_isolation ON cqrs_event_log
                    USING (%1$s OR %2$s)
                    WITH CHECK (%1$s);
                ALTER TABLE cqrs_projection_position ENABLE ROW LEVEL SECURITY;
                ALTER TABLE cqrs_projection_position FORCE ROW LEVEL SECURITY;
                CREATE POLICY cqrs_projection_position_isolation ON cqrs_projection_position
                    USING (%1$s OR %2$s)
                    WITH CHECK (%1$s OR %2$s);
                """.formatted(tenant, relay);
    }

    private CqrsSchema() {
    }
}
