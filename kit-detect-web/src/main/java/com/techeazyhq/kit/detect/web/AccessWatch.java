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

package com.techeazyhq.kit.detect.web;

import com.techeazyhq.kit.access.Decision;
import com.techeazyhq.kit.access.PolicyDecisionPoint;
import com.techeazyhq.kit.detect.RecordAccess;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import reactor.core.publisher.Mono;

/**
 * AD-04 and AD-05 at the policy decision: an access to a patient's record that was denied for want of a care relationship, or that was
 * let through by breaking the glass, is given to the detectors as a {@link RecordAccess}. Ordinary allowed accesses are not: the
 * policy has already found their relationship. The decision is the delegate's and never waits for the detectors.
 */
public final class AccessWatch implements PolicyDecisionPoint {

    private static final System.Logger LOG = System.getLogger(AccessWatch.class.getName());

    private final PolicyDecisionPoint delegate;
    private final DetectionRuntime runtime;
    private final String noRelationship;
    private final Clock clock;

    /** {@code noRelationship} is the reason code the product's policy gives for a denial for want of a care relationship. */
    public AccessWatch(PolicyDecisionPoint delegate, DetectionRuntime runtime, String noRelationship, Clock clock) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.noRelationship = Objects.requireNonNull(noRelationship, "noRelationship");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Mono<Decision> decide(Map<String, Object> input) {
        return delegate.decide(input).doOnNext(decision -> watch(input, decision));
    }

    private void watch(Map<String, Object> input, Decision decision) {
        boolean refused = !decision.allow() && decision.reasons().contains(noRelationship);
        if (!refused && !(decision.allow() && decision.breakGlass())) {
            return;
        }
        if (!(input.get("subject") instanceof Map<?, ?> subject && input.get("resource") instanceof Map<?, ?> resource
                && subject.get("tenant") instanceof String tenant && subject.get("id") instanceof String actor
                && resource.get("patient") instanceof String patient)) {
            return;
        }
        // breaking the glass needs a stated reason, which the policy has checked before it allows
        RecordAccess access = new RecordAccess(tenant, actor, patient, false, false, !refused, refused ? null : "stated",
                clock.instant());
        runtime.observe(access).subscribe(null,
                e -> LOG.log(System.Logger.Level.ERROR, "an access was not observed: {0}", e.getClass().getSimpleName()));
    }
}
