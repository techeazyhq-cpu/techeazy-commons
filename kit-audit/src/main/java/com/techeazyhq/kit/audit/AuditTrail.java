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

import reactor.core.publisher.Mono;

/**
 * Where audit records are kept: an audit service, a write-once store. Keeping is <b>idempotent by the record's id</b>: the same
 * record again (a retry) is kept once and answers as the first time did; another record with a used id is refused with
 * {@link AuditRecordConflictException}, never stored over the first. A trail that cannot be reached fails with
 * {@link AuditUnavailableException}, and the access that needed the record does not proceed.
 */
public interface AuditTrail {

    /** Keeps {@code record}, completing only once it is kept. */
    Mono<Void> record(AuditRecord record);
}
