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

package com.techeazyhq.kit.retention;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * What an erasure or a legal hold is about: a whole tenant, or one data subject (a patient, a practitioner) of a tenant. A subject is
 * named by a reference (an id, never a name), so a scope can be logged, audited and put in an event.
 */
public sealed interface ErasureScope {

    /** A reference: an id or a code, one token of at most 128 characters, never free text. */
    Pattern REFERENCE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:-]{0,127}");

    UUID tenantId();

    /** Whether erasing this scope would erase anything of {@code other}: a tenant overlaps every subject in it. */
    boolean overlaps(ErasureScope other);

    static ErasureScope tenant(UUID tenantId) {
        return new Tenant(tenantId);
    }

    static ErasureScope subject(UUID tenantId, String subjectRef) {
        return new Subject(tenantId, subjectRef);
    }

    /** Everything of one tenant. */
    record Tenant(UUID tenantId) implements ErasureScope {
        public Tenant {
            Objects.requireNonNull(tenantId, "tenantId");
        }

        @Override
        public boolean overlaps(ErasureScope other) {
            return tenantId.equals(other.tenantId());
        }

        @Override
        public String toString() {
            return "tenant:" + tenantId;
        }
    }

    /** Everything of one data subject in one tenant. */
    record Subject(UUID tenantId, String subjectRef) implements ErasureScope {
        public Subject {
            Objects.requireNonNull(tenantId, "tenantId");
            if (subjectRef == null || !REFERENCE.matcher(subjectRef).matches()) {
                throw new IllegalArgumentException("a subject is named by a reference (an id), never free text");
            }
        }

        @Override
        public boolean overlaps(ErasureScope other) {
            return other instanceof Tenant t ? t.tenantId().equals(tenantId)
                    : other instanceof Subject s && s.tenantId().equals(tenantId) && s.subjectRef().equals(subjectRef);
        }

        @Override
        public String toString() {
            return "tenant:" + tenantId + "/subject:" + subjectRef;
        }
    }
}
