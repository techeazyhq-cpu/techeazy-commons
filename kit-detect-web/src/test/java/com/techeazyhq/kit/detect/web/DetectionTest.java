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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.techeazyhq.kit.access.Decision;
import com.techeazyhq.kit.access.PolicyDecisionPoint;
import com.techeazyhq.kit.alert.Severity;
import com.techeazyhq.kit.alert.Signal;
import com.techeazyhq.kit.claims.Claims;
import com.techeazyhq.kit.detect.ApiCall;
import com.techeazyhq.kit.detect.EdgeDetector;
import com.techeazyhq.kit.detect.Finding;
import com.techeazyhq.kit.detect.PhiAccessDetector;
import com.techeazyhq.kit.detect.RecordAccess;
import com.techeazyhq.kit.notify.Channel;
import com.techeazyhq.kit.notify.Notification;
import com.techeazyhq.kit.notify.NotificationRefusedException;
import com.techeazyhq.kit.requestcontext.RequestContext;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

class DetectionTest {

    private final List<Signal> raised = new ArrayList<>();
    private final SignalSink sink = signal -> Mono.fromRunnable(() -> raised.add(signal));
    private final BlockList blockList = new BlockList(Duration.ofMinutes(5));
    private final DetectionRuntime runtime = new DetectionRuntime(sink, blockList);
    private final DetectionWebFilter filter = new DetectionWebFilter(runtime, 300, Clock.systemUTC());

    private HttpStatus call(String path, HttpStatus answer) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path));
        WebFilterChain chain = e -> {
            e.getResponse().setStatusCode(answer);
            return e.getResponse().setComplete();
        };
        filter.filter(exchange, chain).contextWrite(ctx -> ctx.put(RequestContext.KEY, context())).block();
        return HttpStatus.valueOf(exchange.getResponse().getStatusCode().value());
    }

    private static final UUID TENANT = UUID.randomUUID();

    private static RequestContext context() {
        return new RequestContext("c-1", "token", claims());
    }

    private static Claims claims() {
        return new Claims("user-1", TENANT, java.util.Set.of(), Map.of(), null);
    }

    @Test
    void aRuleCanRefuseARequestBeforeItIsServed() {
        runtime.rule(request -> request.path().startsWith("/api/blocked")
                ? Optional.of(new Finding("T-1", "test", request.tenantRef(), request.clientRef(), Finding.Advice.BLOCK, request.at()))
                : Optional.empty());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, call("/api/blocked", HttpStatus.OK));
        assertEquals(HttpStatus.OK, call("/api/other", HttpStatus.OK));
    }

    @Test
    void aClientEnumeratingIdsIsThrottledAndACaseIsSignalled() {
        EdgeDetector edge = new EdgeDetector(new EdgeDetector.Limits(Duration.ofMinutes(1), 3, 1000, Long.MAX_VALUE, Long.MAX_VALUE));
        runtime.on(ApiCall.class, edge::observe);
        for (int i = 0; i < 4; i++) {
            assertEquals(HttpStatus.NOT_FOUND, call("/api/things/" + i, HttpStatus.NOT_FOUND));
        }
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, call("/api/things/5", HttpStatus.OK));
        assertEquals("AD-06:enumeration", raised.get(0).detector());
        assertEquals(Severity.P2, raised.get(0).severity());
    }

    private static Map<String, Object> read(String patient) {
        return Map.of("subject", Map.of("id", "nurse-1", "tenant", "a"), "resource", Map.of("tenant", "a", "patient", patient));
    }

    @Test
    void lookingAtPatientsWithoutACareRelationshipIsFlaggedWithItsReason() {
        runtime.on(RecordAccess.class,
                new PhiAccessDetector(new PhiAccessDetector.Limits(Duration.ofHours(1), 2, 2))::observe);
        AccessWatch watch = new AccessWatch(input -> Mono.just(Decision.deny("no-care-relationship")), runtime,
                "no-care-relationship", Clock.systemUTC());
        for (String patient : List.of("p1", "p2", "p3")) {
            watch.decide(read(patient)).block();
        }
        List<String> codes = raised.stream().map(Signal::detector).distinct().toList();
        assertEquals(List.of("AD-04:no-care-relationship", "AD-04:many-patients-without-relationship"), codes);
        raised.clear();
        AccessWatch other = new AccessWatch(input -> Mono.just(Decision.deny("role-not-permitted")), runtime, "no-care-relationship",
                Clock.systemUTC());
        other.decide(read("p4")).block();
        assertEquals(0, raised.size());
    }

    @Test
    void aMessageThatHoldsAnIdentifierIsNotSent() {
        List<Notification> sent = new ArrayList<>();
        NotificationWatch watch = new NotificationWatch(n -> Mono.fromRunnable(() -> sent.add(n)), runtime, Clock.systemUTC());
        Notification leak = Notification.template(Channel.SMS, "9800000000", "t", Map.of("facility", "call 9876543210"), "k-1");
        assertThrows(NotificationRefusedException.class, () -> watch.send(leak).block());
        assertEquals("AD-12:identifier-in-message", raised.get(0).detector());
        watch.send(Notification.template(Channel.SMS, "9800000000", "t", Map.of("code", "123456"), "k-2")).block();
        assertEquals(1, sent.size());
    }

    @Test
    void anAttemptOnAnotherTenantsResourceRaisesP1WhateverIsDecided() {
        PolicyDecisionPoint deny = input -> Mono.just(Decision.deny("tenant"));
        TenancyWatch watch = new TenancyWatch(deny, sink, Clock.systemUTC());
        watch.decide(Map.of("subject", Map.of("id", "u1", "tenant", "a"), "resource", Map.of("tenant", "a"))).block();
        assertEquals(0, raised.size());
        watch.decide(Map.of("subject", Map.of("id", "u1", "tenant", "a"), "resource", Map.of("tenant", "b"))).block();
        assertEquals("AD-07", raised.get(0).detector());
        assertEquals(Severity.P1, raised.get(0).severity());
        assertEquals("a", raised.get(0).tenantRef());
    }
}
