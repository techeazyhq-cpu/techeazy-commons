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

package com.techeazyhq.kit.audit;

import java.util.UUID;

/**
 * What a product's access-policy input says about one access, for its audit record: the tenant (null for a platform access), the
 * actor's opaque id, the action, the kind of resource and, when named, its id, the purpose of use and the correlation id. The same
 * rules as {@link AuditRecord}: ids and codes only, checked when the record is made.
 */
public record AuditFacts(UUID tenantId, String actor, String action, String resourceType, String resourceId, String purpose,
                         String correlationId) {
}
