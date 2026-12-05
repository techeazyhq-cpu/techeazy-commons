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

/**
 * How far one tenant's rows are kept from another's. Each tier keeps the controls of the tier before it: a tenant's rows carry the
 * tenant and are under row-level security on every tier, so a placement that is wrong, or a query that forgets the tenant, still
 * shows no other tenant's rows.
 */
public enum IsolationTier {

    /** Tier 1: every tenant in the service's own schema, kept apart by FORCEd row-level security on the tenant. */
    SHARED,

    /** Tier 2: the tenant's own schema in the service's database, with the same tables (and the same row-level security). */
    SCHEMA,

    /** Tier 3: the tenant's own database, with the same schema as the service's. */
    DATABASE
}
