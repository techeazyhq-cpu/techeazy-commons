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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * An audit trail in memory, chained as a store chains it: for tests (to see which records an access left) and local runs. It
 * loses everything when the process ends, so it never stands in for a real trail.
 */
public final class InMemoryAuditTrail implements AuditTrail {

    private final Map<String, List<ChainedRecord>> chains = new LinkedHashMap<>();
    private final Map<UUID, AuditRecord> byId = new HashMap<>();
    private final List<AuditRecord> all = new ArrayList<>();
    private RuntimeException failure;

    @Override
    public Mono<Void> record(AuditRecord record) {
        return Mono.fromRunnable(() -> keep(record));
    }

    private synchronized void keep(AuditRecord record) {
        if (failure != null) {
            throw failure;
        }
        AuditRecord kept = byId.get(record.id());
        if (kept != null) {
            if (!kept.equals(record)) {
                throw new AuditRecordConflictException(record.id());
            }
            return;
        }
        List<ChainedRecord> chain = chains.computeIfAbsent(record.chain(), c -> new ArrayList<>());
        chain.add(AuditChain.next(chain.isEmpty() ? null : chain.getLast(), record));
        byId.put(record.id(), record);
        all.add(record);
    }

    /** A chain as kept, in order ({@link AuditRecord#chain()}); empty if it has no record. */
    public synchronized List<ChainedRecord> chain(String chain) {
        return List.copyOf(chains.getOrDefault(chain, List.of()));
    }

    /** Every record kept, in the order it was kept. */
    public synchronized List<AuditRecord> records() {
        return List.copyOf(all);
    }

    /** Forgets everything. */
    public synchronized void clear() {
        chains.clear();
        byId.clear();
        all.clear();
    }

    /** Makes every later record fail with {@code failure} (null to stop), as a trail that cannot be reached would. */
    public synchronized void failWith(RuntimeException failure) {
        this.failure = failure;
    }
}
