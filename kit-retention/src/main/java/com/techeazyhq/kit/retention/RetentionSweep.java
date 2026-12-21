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

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * The retention engine's run: for each class with a rule, finds the records whose period is over and, for a rule that says erase, erases
 * them through {@link Erasure} (so every legal hold is asked first, and a hold that applies leaves the record where it is); for a rule
 * that says review, only counts them. A subject that cannot be erased now (held, or a hook failed) is counted and left for the next run;
 * the sweep never stops for one subject, and never erases what a rule does not name.
 */
public final class RetentionSweep {

    /** The most subjects one class gives one run; the next run takes the rest. */
    public static final int BATCH = 500;

    /** What happened to one class. */
    public record ClassReport(int erased, int held, int failed, int forReview) {
    }

    private final RetentionPolicy policy;
    private final Map<RecordClass, ExpiringRecords> sources;
    private final Erasure erasure;
    private final Clock clock;

    public RetentionSweep(RetentionPolicy policy, Map<RecordClass, ExpiringRecords> sources, Erasure erasure, Clock clock) {
        this.policy = Objects.requireNonNull(policy, "policy");
        this.sources = Map.copyOf(sources);
        this.erasure = Objects.requireNonNull(erasure, "erasure");
        this.clock = Objects.requireNonNull(clock, "clock");
        for (RetentionRule rule : policy.rules()) {
            if (!this.sources.containsKey(rule.recordClass())) {
                throw new IllegalArgumentException("no source of expired records for " + rule.recordClass().id());
            }
        }
    }

    /** Runs the sweep as of today, in the name of {@code requestedBy} (the engine's own id); one report per class, in class order. */
    public Mono<Map<String, ClassReport>> run(String requestedBy) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        Map<String, ClassReport> reports = new LinkedHashMap<>();
        return Flux.fromIterable(policy.rules())
                .concatMap(rule -> sweep(rule, today, requestedBy).doOnNext(r -> reports.put(rule.recordClass().id(), r)))
                .then(Mono.fromSupplier(() -> reports));
    }

    private Mono<ClassReport> sweep(RetentionRule rule, LocalDate today, String requestedBy) {
        Flux<ExpiringRecords.Expired> due = sources.get(rule.recordClass())
                .expired(rule.recordClass(), rule.latestExpiredAnchor(today), BATCH);
        if (rule.disposal() == RetentionRule.Disposal.REVIEW) {
            return due.count().map(n -> new ClassReport(0, 0, 0, n.intValue()));
        }
        int[] tally = new int[3];
        return due.concatMap(e -> erasure.erase(ErasureScope.subject(e.tenantId(), e.subjectRef()), requestedBy)
                        .doOnNext(o -> tally[0]++)
                        .onErrorResume(ErasureRefusedException.class, held -> {
                            tally[1]++;
                            return Mono.empty();
                        })
                        .onErrorResume(failure -> {
                            tally[2]++;
                            return Mono.empty();
                        }))
                .then(Mono.fromSupplier(() -> new ClassReport(tally[0], tally[1], tally[2], 0)));
    }
}
