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
import com.techeazyhq.kit.detect.TenancyDetector;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import reactor.core.publisher.Mono;

/**
 * AD-07 at the policy decision: when a decision is asked about a resource of another tenant than the subject's, a P1 signal is raised,
 * whatever is then decided. The decision is the delegate's and never waits for the signal.
 */
public final class TenancyWatch implements PolicyDecisionPoint {

    private static final System.Logger LOG = System.getLogger(TenancyWatch.class.getName());

    private final PolicyDecisionPoint delegate;
    private final SignalSink sink;
    private final Clock clock;
    private final TenancyDetector detector = new TenancyDetector();

    public TenancyWatch(PolicyDecisionPoint delegate, SignalSink sink, Clock clock) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.sink = Objects.requireNonNull(sink, "sink");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Mono<Decision> decide(Map<String, Object> input) {
        return Mono.defer(() -> {
            watch(input);
            return delegate.decide(input);
        });
    }

    private void watch(Map<String, Object> input) {
        if (!(input.get("subject") instanceof Map<?, ?> subject && input.get("resource") instanceof Map<?, ?> resource
                && subject.get("tenant") instanceof String actorTenant && resource.get("tenant") instanceof String resourceTenant
                && subject.get("id") instanceof String actor)) {
            return;
        }
        try {
            detector.observe(actorTenant, actor, resourceTenant, clock.instant())
                    .ifPresent(signal -> sink.raise(signal).subscribe(null,
                            e -> LOG.log(System.Logger.Level.ERROR, "an AD-07 signal was not raised: {0}", e.getClass().getSimpleName())));
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.ERROR, "the tenancy watch failed: {0}", e.getClass().getSimpleName());
        }
    }
}
