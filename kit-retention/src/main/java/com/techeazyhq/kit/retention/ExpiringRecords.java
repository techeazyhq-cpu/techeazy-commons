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

import java.time.LocalDate;
import java.util.UUID;
import reactor.core.publisher.Flux;

/**
 * Where a product finds the records whose period is over: one source per record class. It answers ids only.
 */
public interface ExpiringRecords {

    /** A record's owner, named by reference: the scope an erasure of it would take. */
    record Expired(UUID tenantId, String subjectRef) {
    }

    /**
     * Up to {@code limit} data subjects who have records of {@code recordClass} anchored on or before {@code anchoredOnOrBefore}. A
     * subject with other records of the class that have not expired must not be named: the erasure takes the whole scope.
     */
    Flux<Expired> expired(RecordClass recordClass, LocalDate anchoredOnOrBefore, int limit);
}
