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

import org.springframework.r2dbc.core.DatabaseClient;

/**
 * Inside a {@link TenantScope}: the client of the tenant's database, in a transaction that is the tenant's (its row-level security
 * setting is set) and whose search path starts at the tenant's schema. Statements name tables without a schema, so the same statement
 * reaches the shared table on tier 1 and the tenant's own on tier 2.
 *
 * @param db        the client, joined to the scope's transaction
 * @param placement where the tenant's rows are
 */
public record TenantSession(DatabaseClient db, TenantPlacement placement) {
}
