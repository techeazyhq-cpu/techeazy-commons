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

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * PostgreSQL's second wall between tenants, checked: row-level security as the database applies it, not as a migration says it.
 * Plain JDBC, so it runs in any service's test against its migrated schema.
 *
 * <ul>
 *   <li>{@link #gaps}: every table of the schema that has a {@code tenant_id} column has row-level security enabled and FORCEd and at
 *       least one policy, and the application role is not a superuser, does not bypass row-level security and owns no table there.</li>
 *   <li>{@link #sessionReuseLeaks}: one physical connection, as a pool hands it from one request to the next. After a transaction of
 *       one tenant ends, committed, rolled back or failed, the next transaction on that connection sees none of that tenant's rows
 *       unless it sets that tenant itself.</li>
 * </ul>
 *
 * Both return what is wrong, as sentences naming tables and settings (never a row's content); empty means isolated.
 */
public final class PostgresRowLevelSecurity {

    private PostgresRowLevelSecurity() {
    }

    /**
     * What is missing for tenant isolation in {@code schema}, read from the catalogue through {@code admin} (any role that can read it).
     * {@code applicationRole} is the role the service connects as.
     */
    public static List<String> gaps(Connection admin, String schema, String applicationRole) throws SQLException {
        Objects.requireNonNull(admin, "admin");
        List<String> gaps = new ArrayList<>();
        try (PreparedStatement tables = admin.prepareStatement("""
                SELECT c.relname, c.relrowsecurity, c.relforcerowsecurity, pg_get_userbyid(c.relowner) AS owner,
                       (SELECT count(*) FROM pg_policy p WHERE p.polrelid = c.oid) AS policies
                FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = ? AND c.relkind IN ('r', 'p')
                  AND EXISTS (SELECT 1 FROM pg_attribute a WHERE a.attrelid = c.oid AND a.attname = 'tenant_id' AND NOT a.attisdropped)
                ORDER BY c.relname""")) {
            tables.setString(1, schema);
            int found = 0;
            try (ResultSet rs = tables.executeQuery()) {
                while (rs.next()) {
                    found++;
                    String table = schema + "." + rs.getString("relname");
                    if (!rs.getBoolean("relrowsecurity")) {
                        gaps.add(table + " has a tenant_id and no row-level security");
                    }
                    if (!rs.getBoolean("relforcerowsecurity")) {
                        gaps.add(table + " does not FORCE row-level security, so its owner is not subject to it");
                    }
                    if (rs.getLong("policies") == 0) {
                        gaps.add(table + " has no policy");
                    }
                    if (applicationRole.equals(rs.getString("owner"))) {
                        gaps.add(table + " is owned by the application role " + applicationRole);
                    }
                }
            }
            if (found == 0) {
                gaps.add("schema " + schema + " has no table with a tenant_id: the check would pass on nothing");
            }
        }
        try (PreparedStatement role = admin.prepareStatement("SELECT rolsuper, rolbypassrls FROM pg_roles WHERE rolname = ?")) {
            role.setString(1, applicationRole);
            try (ResultSet rs = role.executeQuery()) {
                if (!rs.next()) {
                    gaps.add("the application role " + applicationRole + " does not exist");
                } else {
                    if (rs.getBoolean("rolsuper")) {
                        gaps.add("the application role " + applicationRole + " is a superuser, which row-level security does not apply to");
                    }
                    if (rs.getBoolean("rolbypassrls")) {
                        gaps.add("the application role " + applicationRole + " bypasses row-level security");
                    }
                }
            }
        }
        return gaps;
    }

    /**
     * Runs one tenant's transactions on {@code connection} (connected as the application role) and checks what the next transaction on
     * the same connection sees in {@code table}. {@code owner} must already have rows in the table and {@code other} none.
     * {@code tenantSetting} is the setting the service sets per transaction, such as {@code app.tenant_id}. The connection's auto-commit
     * is turned off and restored.
     */
    public static List<String> sessionReuseLeaks(Connection connection, String tenantSetting, String table, UUID owner, UUID other)
            throws SQLException {
        if (!tenantSetting.matches("[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]*") || !table.matches("[a-z_][a-z0-9_]*(\\.[a-z_][a-z0-9_]*)?")) {
            throw new IllegalArgumentException("a custom setting such as app.tenant_id and a table name such as schema.table");
        }
        List<String> leaks = new ArrayList<>();
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            if (visible(connection, tenantSetting, table, owner) == 0) {
                leaks.add(table + ": the owner tenant sees none of its own rows, so the check would pass on nothing");
            }
            connection.commit();
            check(connection, tenantSetting, table, other, "after a committed transaction of the tenant", leaks);

            visible(connection, tenantSetting, table, owner);
            connection.rollback();
            check(connection, tenantSetting, table, other, "after a rolled-back transaction of the tenant", leaks);

            try (Statement s = connection.createStatement()) {
                setTenant(connection, tenantSetting, owner);
                s.execute("SELECT 1 / 0");
            } catch (SQLException expected) {
                // the transaction failed, as a request's can; what follows must not inherit its tenant
            }
            connection.rollback();
            check(connection, tenantSetting, table, other, "after a failed transaction of the tenant", leaks);
        } finally {
            connection.rollback();
            connection.setAutoCommit(autoCommit);
        }
        return leaks;
    }

    private static void check(Connection c, String tenantSetting, String table, UUID other, String when, List<String> leaks)
            throws SQLException {
        long withNone = count(c, table);
        c.commit();
        if (withNone != 0) {
            leaks.add(table + ": " + when + ", a transaction that set no tenant sees " + withNone + " row(s)");
        }
        long asOther = visible(c, tenantSetting, table, other);
        c.commit();
        if (asOther != 0) {
            leaks.add(table + ": " + when + ", another tenant's transaction sees " + asOther + " row(s)");
        }
    }

    /** Sets the tenant for the current transaction only, as a service must, and counts the rows of the table it sees. */
    private static long visible(Connection c, String tenantSetting, String table, UUID tenant) throws SQLException {
        setTenant(c, tenantSetting, tenant);
        return count(c, table);
    }

    private static void setTenant(Connection c, String tenantSetting, UUID tenant) throws SQLException {
        try (PreparedStatement set = c.prepareStatement("SELECT set_config(?, ?, true)")) {
            set.setString(1, tenantSetting);
            set.setString(2, tenant.toString());
            set.execute();
        }
    }

    private static long count(Connection c, String table) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT count(*) FROM " + table)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
