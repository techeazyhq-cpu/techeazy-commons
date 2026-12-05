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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * The front door of erasure: the one way to run a service's hooks. Not the retention engine (which decides <em>when</em> something
 * is erased: periods per record class, the end of a purpose, a data principal's request); only <em>how</em>, safely:
 *
 * <ol>
 *   <li>the legal holds are asked first. A hold that overlaps the scope refuses the erasure ({@link ErasureRefusedException}), and a
 *       register that cannot answer refuses it too ({@link LegalHoldsUnavailableException}): it never erases on "probably not held";</li>
 *   <li>the data hooks run one after the other, in the order given; the first that fails stops the erasure, and since every hook is
 *       idempotent the whole erasure is run again;</li>
 *   <li>crypto-shredding hooks run last, once the data hooks succeeded, because a destroyed key cannot be brought back.</li>
 * </ol>
 *
 * The outcome is the erasure's evidence: counts per hook, who asked, when. The product records it in its audit trail.
 */
public final class Erasure {

    private static final Pattern REQUESTER = ErasureScope.REFERENCE;

    private final LegalHolds holds;
    private final List<ErasureHook> hooks;
    private final Clock clock;

    public Erasure(LegalHolds holds, List<? extends ErasureHook> hooks, Clock clock) {
        this.holds = Objects.requireNonNull(holds, "holds");
        this.clock = Objects.requireNonNull(clock, "clock");
        List<ErasureHook> data = hooks.stream().filter(h -> !(h instanceof CryptoShredder)).map(ErasureHook.class::cast).toList();
        List<ErasureHook> shred = hooks.stream().filter(CryptoShredder.class::isInstance).map(ErasureHook.class::cast).toList();
        this.hooks = java.util.stream.Stream.concat(data.stream(), shred.stream()).toList();
        if (this.hooks.stream().map(ErasureHook::name).distinct().count() != this.hooks.size()) {
            throw new IllegalArgumentException("two erasure hooks share a name");
        }
    }

    /** The hooks in the order they run. */
    public List<String> hookNames() {
        return hooks.stream().map(ErasureHook::name).toList();
    }

    /** Erases {@code scope}, unless it is held; {@code requestedBy} is the opaque id of who asked. */
    public Mono<ErasureOutcome> erase(ErasureScope scope, String requestedBy) {
        Objects.requireNonNull(scope, "scope");
        if (requestedBy == null || !REQUESTER.matcher(requestedBy).matches()) {
            return Mono.error(new IllegalArgumentException("requestedBy is an id, never free text"));
        }
        return holds.stopping(scope).map(LegalHold::id).collectList()
                .onErrorMap(e -> !(e instanceof LegalHoldsUnavailableException),
                        e -> new LegalHoldsUnavailableException("the legal-hold register did not answer", e))
                .flatMap(held -> held.isEmpty() ? run(scope, requestedBy)
                        : Mono.error(new ErasureRefusedException(scope, held.stream().sorted().toList())));
    }

    private Mono<ErasureOutcome> run(ErasureScope scope, String requestedBy) {
        Map<String, Long> counts = new LinkedHashMap<>();
        return Flux.fromIterable(hooks)
                .concatMap(hook -> hook.erase(scope).defaultIfEmpty(0L).doOnNext(n -> counts.put(hook.name(), n)))
                .then(Mono.fromSupplier(() -> new ErasureOutcome(scope, requestedBy, clock.instant(), counts)));
    }
}
