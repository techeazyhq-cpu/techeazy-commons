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

import java.util.Objects;

/**
 * Where one tenant's rows live: its {@link IsolationTier}, and for tier 2 its schema, for tier 3 the key of its database (the name a
 * service gives the connection to it in its configuration, never a URL). Written in configuration as {@code shared},
 * {@code schema:<name>} or {@code database:<key>} ({@link #parse}).
 *
 * @param tier     the isolation tier
 * @param schema   tier 2 only: the tenant's schema, a lower-case PostgreSQL identifier
 * @param database tier 3 only: the key of the tenant's database
 */
public record TenantPlacement(IsolationTier tier, String schema, String database) {

    private static final String NAME = "[a-z][a-z0-9_]{0,62}";

    public TenantPlacement {
        Objects.requireNonNull(tier, "tier");
        switch (tier) {
            case SHARED -> require(schema == null && database == null, "a shared placement names no schema and no database");
            case SCHEMA -> require(database == null && schema != null && schema.matches(NAME)
                    && !schema.startsWith("pg_"), "a schema placement names one schema: lower case, letters, digits and _");
            case DATABASE -> require(schema == null && database != null && database.matches(NAME),
                    "a database placement names one database key: lower case, letters, digits and _");
        }
    }

    /** Tier 1. */
    public static TenantPlacement shared() {
        return new TenantPlacement(IsolationTier.SHARED, null, null);
    }

    /** Tier 2, in {@code schema}. */
    public static TenantPlacement schema(String schema) {
        return new TenantPlacement(IsolationTier.SCHEMA, schema, null);
    }

    /** Tier 3, in the database the service knows as {@code key}. */
    public static TenantPlacement database(String key) {
        return new TenantPlacement(IsolationTier.DATABASE, null, key);
    }

    /** {@code shared}, {@code schema:<name>} or {@code database:<key>}; anything else is refused, never read as shared. */
    public static TenantPlacement parse(String text) {
        String value = text == null ? "" : text.strip();
        if (value.equals("shared")) {
            return shared();
        }
        if (value.startsWith("schema:")) {
            return schema(value.substring("schema:".length()));
        }
        if (value.startsWith("database:")) {
            return database(value.substring("database:".length()));
        }
        throw new IllegalArgumentException("a placement is shared, schema:<name> or database:<key>");
    }

    @Override
    public String toString() {
        return switch (tier) {
            case SHARED -> "shared";
            case SCHEMA -> "schema:" + schema;
            case DATABASE -> "database:" + database;
        };
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
