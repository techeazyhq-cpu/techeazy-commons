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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * One audited access: who ({@code actor}, an opaque subject id), in which tenant ({@code tenantId}; null for a platform access with
 * no tenant), did what ({@code action}) to which kind of resource ({@code resourceType}, and {@code resourceId} when one is named),
 * for what purpose, with what outcome, as seen by which service ({@code source}), under which correlation id.
 *
 * <p><b>Ids and codes only.</b> Every text value is a token of 1 to 128 letters, digits and {@code _ . : -}, starting with a letter or
 * digit: a space, an {@code @} or any other character is refused, so a name, a note, a free-text reason or an e-mail address cannot
 * reach the trail. The time is kept to the microsecond (finer digits are dropped), as every store can keep it, so a record read back
 * from a store has the same hash. The record is the same in every store and is what the hash chain covers ({@link AuditChain#canonical}).
 */
public record AuditRecord(UUID id, Instant occurredAt, UUID tenantId, String actor, String action, String resourceType,
                          String resourceId, String purpose, String outcome, String source, String correlationId) {

    /** The chain a record without a tenant belongs to. */
    public static final String PLATFORM_CHAIN = "platform";

    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:-]{0,127}");

    public AuditRecord {
        Objects.requireNonNull(id, "id");
        occurredAt = Objects.requireNonNull(occurredAt, "occurredAt").truncatedTo(ChronoUnit.MICROS);
        required("actor", actor);
        required("action", action);
        required("resourceType", resourceType);
        optional("resourceId", resourceId);
        optional("purpose", purpose);
        required("outcome", outcome);
        required("source", source);
        optional("correlationId", correlationId);
    }

    /** The chain this record is kept in: its tenant's, or {@link #PLATFORM_CHAIN}. One chain never holds another tenant's records. */
    public String chain() {
        return tenantId == null ? PLATFORM_CHAIN : tenantId.toString();
    }

    /** Whether {@code value} may be a text value of a record. */
    public static boolean isToken(String value) {
        return value != null && TOKEN.matcher(value).matches();
    }

    private static void required(String name, String value) {
        if (!isToken(value)) {
            throw new IllegalArgumentException(name + " is an id or a code: 1 to 128 letters, digits and _ . : -");
        }
    }

    private static void optional(String name, String value) {
        if (value != null) {
            required(name, value);
        }
    }
}
