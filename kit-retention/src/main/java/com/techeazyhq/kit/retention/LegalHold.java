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

import java.time.Instant;
import java.util.Objects;

/**
 * A legal hold: data that must be kept, whatever its retention says and whoever asks for it to be erased, because a court, a regulator
 * or an investigation needs it (DPDPA s.8(7) erases "unless retention is necessary for compliance with any law"). While a hold overlaps
 * a scope, nothing in that scope is erased: a hold on one patient stops the erasure of the whole tenant too.
 *
 * <p>Ids and codes only: {@code reasonCode} is a code (a case number's reference, {@code litigation}, {@code regulator-inquiry}), never
 * the story; {@code placedBy} is the opaque id of who placed it.
 */
public record LegalHold(String id, ErasureScope scope, String reasonCode, String placedBy, Instant placedAt) {

    public LegalHold {
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(placedAt, "placedAt");
        for (String[] f : new String[][] {{"id", id}, {"reasonCode", reasonCode}, {"placedBy", placedBy}}) {
            if (f[1] == null || !ErasureScope.REFERENCE.matcher(f[1]).matches()) {
                throw new IllegalArgumentException(f[0] + " is an id or a code, never free text");
            }
        }
    }
}
