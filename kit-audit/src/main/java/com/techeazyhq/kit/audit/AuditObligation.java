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

import com.techeazyhq.kit.access.Decision;
import com.techeazyhq.kit.access.ObligationHandler;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import reactor.core.publisher.Mono;

/**
 * Meets the access policy's {@code audit} obligation: after an allow, and before the caller proceeds, one {@link AuditRecord} for
 * the access is kept in the trail. The Policy Enforcement Point (kit-access) stops the access if this fails, so <b>an access whose
 * record was not kept does not happen</b>: a trail that cannot be reached, or facts that make no valid record (free text where an id
 * belongs), both stop it.
 *
 * <p>The product says how its policy input maps to the record ({@code facts}); the outcome is {@code allowed}, or {@code break_glass}
 * when the decision was a break-glass override. Each record gets a fresh id, so a trail that retries the same record keeps it once.
 */
public final class AuditObligation implements ObligationHandler {

    /** The obligation's key in the policy's answer. */
    public static final String KEY = "audit";

    private final AuditTrail trail;
    private final String source;
    private final Clock clock;
    private final Function<Map<String, Object>, AuditFacts> facts;

    /**
     * @param trail  where the records go
     * @param source the service that saw the access (a token, such as {@code ogh-ref-svc})
     * @param clock  the time of the access
     * @param facts  the product's mapping of its policy input to the record's facts
     */
    public AuditObligation(AuditTrail trail, String source, Clock clock, Function<Map<String, Object>, AuditFacts> facts) {
        if (!AuditRecord.isToken(source)) {
            throw new IllegalArgumentException("source is a service name: letters, digits and _ . : -");
        }
        this.trail = Objects.requireNonNull(trail, "trail");
        this.source = source;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.facts = Objects.requireNonNull(facts, "facts");
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public Mono<Void> fulfil(Decision decision, Map<String, Object> input) {
        return Mono.defer(() -> trail.record(record(decision, input)));
    }

    /** The record this obligation keeps for an allowed access. */
    public AuditRecord record(Decision decision, Map<String, Object> input) {
        AuditFacts f = Objects.requireNonNull(facts.apply(input), "the facts of an access");
        return new AuditRecord(UUID.randomUUID(), clock.instant(), f.tenantId(), f.actor(), f.action(), f.resourceType(), f.resourceId(),
                f.purpose(), decision.breakGlass() ? "break_glass" : "allowed", source, f.correlationId());
    }
}
