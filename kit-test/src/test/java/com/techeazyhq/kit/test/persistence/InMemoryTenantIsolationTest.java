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

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The contract on the simplest adapter that keeps it: the tenant is part of every key. */
class InMemoryTenantIsolationTest extends TenantIsolationContract {

    private final Map<String, String> rows = new ConcurrentHashMap<>();

    @Override
    protected UUID store(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenant");
        UUID id = UUID.randomUUID();
        rows.put(tenantId + "/" + id, "row");
        return id;
    }

    @Override
    protected boolean readable(UUID tenantId, UUID id) {
        Objects.requireNonNull(tenantId, "tenant");
        return rows.containsKey(tenantId + "/" + id);
    }
}
