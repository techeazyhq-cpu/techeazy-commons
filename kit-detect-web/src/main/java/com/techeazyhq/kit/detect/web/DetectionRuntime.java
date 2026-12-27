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

import com.techeazyhq.kit.alert.Severity;
import com.techeazyhq.kit.alert.Signal;
import com.techeazyhq.kit.detect.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * A signal's detector is the finding's detector and reason, such as {@code AD-06:enumeration}.
 *
 * <p>Runs detectors on events and rules on requests. A detector is a function from one kind of event to findings; each finding is raised
 * to the sink, and one that advises blocking also goes on the block list. A detector or a sink that fails never fails the event's
 * producer: the failure is logged by kind.
 */
public final class DetectionRuntime {

    private static final System.Logger LOG = System.getLogger(DetectionRuntime.class.getName());

    private record Detector<E>(Class<E> type, Function<E, List<Finding>> detect) {
        List<Finding> on(Object event) {
            return type.isInstance(event) ? detect.apply(type.cast(event)) : List.of();
        }
    }

    private final SignalSink sink;
    private final BlockList blockList;
    private final List<InlineRule> rules = new ArrayList<>();
    private final List<Detector<?>> detectors = new ArrayList<>();

    public DetectionRuntime(SignalSink sink, BlockList blockList) {
        this.sink = Objects.requireNonNull(sink, "sink");
        this.blockList = Objects.requireNonNull(blockList, "blockList");
        rules.add(blockList);
    }

    /** Set up before the first event: registration is not safe while events arrive. */
    public <E> DetectionRuntime on(Class<E> type, Function<E, List<Finding>> detect) {
        detectors.add(new Detector<>(type, detect));
        return this;
    }

    public DetectionRuntime rule(InlineRule rule) {
        rules.add(rule);
        return this;
    }

    /** The first rule's finding against the request, or empty to serve it. A rule that fails lets the request through. */
    public Optional<Finding> refuses(InlineRule.Request request) {
        for (InlineRule rule : rules) {
            try {
                Optional<Finding> finding = rule.check(request);
                if (finding.isPresent()) {
                    return finding;
                }
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.ERROR, "an inline rule failed: {0}", e.getClass().getSimpleName());
            }
        }
        return Optional.empty();
    }

    /** Gives the event to every detector of its kind and raises what they find. */
    public Mono<Void> observe(Object event) {
        return Flux.fromIterable(detectors)
                .concatMap(d -> Mono.fromSupplier(() -> d.on(event))
                        .onErrorResume(e -> {
                            LOG.log(System.Logger.Level.ERROR, "a detector failed: {0}", e.getClass().getSimpleName());
                            return Mono.just(List.of());
                        }))
                .concatMapIterable(found -> found)
                .concatMap(this::raise)
                .then();
    }

    /** Observes every event of a stream, until it ends. */
    public Mono<Void> consume(Flux<?> events) {
        return events.concatMap(this::observe).then();
    }

    /** Raises findings a product's own check made, as {@link #observe} raises a detector's. */
    public Mono<Void> raise(List<Finding> found) {
        return Flux.fromIterable(found).concatMap(this::raise).then();
    }

    private Mono<Void> raise(Finding f) {
        if (f.advice() == Finding.Advice.BLOCK) {
            blockList.block(f);
        }
        Severity severity = f.advice() == Finding.Advice.ALERT ? Severity.P3 : Severity.P2;
        return Mono.defer(() -> sink.raise(new Signal(f.detector() + ":" + f.reason(), f.tenantRef(), f.subjectRef(), severity, f.at())))
                .onErrorResume(e -> {
                    LOG.log(System.Logger.Level.ERROR, "a {0} signal was not raised: {1}", f.detector(), e.getClass().getSimpleName());
                    return Mono.empty();
                });
    }
}
