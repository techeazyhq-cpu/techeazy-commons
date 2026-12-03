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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * What every persistence adapter of a tenant-scoped port does, whatever the database: a record stored for one tenant is seen
 * by that tenant and by no other, and a call with no tenant is refused. Extend it in each vendor adapter's test, for each
 * port that holds tenant data.
 *
 * <p><b>Run it with the database's own safeguards out of the way</b> (for PostgreSQL: connected as a role that bypasses
 * row-level security, such as the container's superuser), so the test proves the <i>adapter</i> isolates tenants. A database
 * safeguard such as row-level security stays as a second wall where the vendor has one; isolation must not depend on it,
 * or a move to a vendor without it would silently lose it.
 */
public abstract class TenantIsolationContract {

    /** Stores one new record for the tenant through the adapter and returns its id. */
    protected abstract UUID store(UUID tenantId);

    /** Whether the tenant reads the record through the adapter. */
    protected abstract boolean readable(UUID tenantId, UUID id);

    @Test
    void theTenantThatStoredARecordReadsIt() {
        UUID tenant = UUID.randomUUID();
        assertTrue(readable(tenant, store(tenant)));
    }

    @Test
    void anotherTenantDoesNotSeeIt() {
        UUID owner = UUID.randomUUID();
        UUID id = store(owner);
        assertFalse(readable(UUID.randomUUID(), id), "a record must never be visible to another tenant");
    }

    @Test
    void aCallWithNoTenantIsRefused() {
        UUID id = store(UUID.randomUUID());
        assertThrows(RuntimeException.class, () -> readable(null, id), "no tenant is a refusal, never every tenant");
        assertThrows(RuntimeException.class, () -> store(null));
    }
}
