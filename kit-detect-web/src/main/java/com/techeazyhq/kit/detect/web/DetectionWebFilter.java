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

import com.techeazyhq.kit.detect.ApiCall;
import com.techeazyhq.kit.requestcontext.RequestContext;
import com.techeazyhq.kit.web.Problems;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * The edge of a service for the {@link DetectionRuntime}: a signed-in request is checked against the inline rules before it is served
 * (refused: 429 with Retry-After), and observed as an {@link ApiCall} after it is answered. The object of a call is its path, so
 * enumeration of ids shows as many paths not found. A request with no tenant context is passed on untouched.
 */
public final class DetectionWebFilter implements WebFilter, Ordered {

    /** After the request context and the rate limit. */
    public static final int ORDER = 11;

    private final DetectionRuntime runtime;
    private final long retryAfterSeconds;
    private final Clock clock;

    public DetectionWebFilter(DetectionRuntime runtime, long retryAfterSeconds, Clock clock) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return RequestContext.current().map(Optional::of).onErrorResume(IllegalStateException.class, e -> Mono.just(Optional.empty()))
                .flatMap(context -> context.map(c -> watched(exchange, chain, c)).orElseGet(() -> chain.filter(exchange)));
    }

    private Mono<Void> watched(ServerWebExchange exchange, WebFilterChain chain, RequestContext context) {
        String tenant = String.valueOf(context.claims().tenantId());
        String client = context.claims().subject();
        String path = exchange.getRequest().getPath().value();
        InlineRule.Request request = new InlineRule.Request(tenant, client, exchange.getRequest().getMethod().name(), path,
                clock.instant());
        if (runtime.refuses(request).isPresent()) {
            return refuse(exchange);
        }
        return chain.filter(exchange).materialize().flatMap(done -> {
            boolean found = !HttpStatus.NOT_FOUND.equals(exchange.getResponse().getStatusCode())
                    && !(done.getThrowable() instanceof org.springframework.web.server.ResponseStatusException status
                            && status.getStatusCode().value() == 404);
            Mono<Void> observed = runtime.observe(new ApiCall(tenant, client, path, found, 0, 0, request.at()));
            return observed.then(done.isOnError() ? Mono.error(done.getThrowable()) : Mono.empty());
        });
    }

    private Mono<Void> refuse(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        exchange.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        DataBuffer body = exchange.getResponse().bufferFactory().wrap(Problems.json("rate-limit-exceeded", 429,
                "Too many requests. Wait and try again.", Problems.correlationId(exchange)));
        return exchange.getResponse().writeWith(Mono.just(body));
    }
}
