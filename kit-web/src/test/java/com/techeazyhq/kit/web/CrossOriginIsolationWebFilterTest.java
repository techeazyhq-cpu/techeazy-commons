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

package com.techeazyhq.kit.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

/** Every response a service sends, its refusals included, keeps other sites' pages from loading it; a page also isolates itself. */
class CrossOriginIsolationWebFilterTest {

    private final CrossOriginIsolationWebFilter filter = new CrossOriginIsolationWebFilter();

    private HttpHeaders answer(Consumer<ServerHttpResponse> handler) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/x").build());
        filter.filter(exchange, next -> {
            handler.accept(next.getResponse());
            return next.getResponse().setComplete();
        }).block();
        return exchange.getResponse().getHeaders();
    }

    @Test
    void aJsonAnswerMayBeReadOnlyByItsOwnOriginAndCarriesNoPagePolicies() {
        HttpHeaders headers = answer(r -> r.getHeaders().setContentType(MediaType.APPLICATION_JSON));
        assertEquals("same-origin", headers.getFirst(CrossOriginIsolationWebFilter.RESOURCE_POLICY));
        assertFalse(headers.containsHeader(CrossOriginIsolationWebFilter.OPENER_POLICY));
        assertFalse(headers.containsHeader(CrossOriginIsolationWebFilter.EMBEDDER_POLICY));
    }

    @Test
    void aRefusalOrAnAnswerWithNoBodyIsCoveredToo() {
        HttpHeaders problem = answer(r -> {
            r.setStatusCode(HttpStatus.UNAUTHORIZED);
            r.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        });
        assertEquals("same-origin", problem.getFirst(CrossOriginIsolationWebFilter.RESOURCE_POLICY));
        assertEquals("same-origin", answer(r -> r.setStatusCode(HttpStatus.NO_CONTENT)).getFirst(CrossOriginIsolationWebFilter.RESOURCE_POLICY));
    }

    @Test
    void aPageAlsoGetsABrowsingContextGroupOfItsOwnAndEmbedsOnlyWhatAgreed() {
        HttpHeaders headers = answer(r -> r.getHeaders().setContentType(MediaType.parseMediaType("text/html;charset=UTF-8")));
        assertEquals("same-origin", headers.getFirst(CrossOriginIsolationWebFilter.RESOURCE_POLICY));
        assertEquals("same-origin", headers.getFirst(CrossOriginIsolationWebFilter.OPENER_POLICY));
        assertEquals("require-corp", headers.getFirst(CrossOriginIsolationWebFilter.EMBEDDER_POLICY));
    }

    @Test
    void aValueTheServiceSetItselfIsKeptAndNotDoubled() {
        HttpHeaders headers = answer(r -> {
            r.getHeaders().setContentType(MediaType.TEXT_HTML);
            r.getHeaders().set(CrossOriginIsolationWebFilter.RESOURCE_POLICY, "cross-origin");
            r.getHeaders().set(CrossOriginIsolationWebFilter.EMBEDDER_POLICY, "credentialless");
        });
        assertEquals(java.util.List.of("cross-origin"), headers.get(CrossOriginIsolationWebFilter.RESOURCE_POLICY));
        assertEquals("credentialless", headers.getFirst(CrossOriginIsolationWebFilter.EMBEDDER_POLICY));
        assertEquals("same-origin", headers.getFirst(CrossOriginIsolationWebFilter.OPENER_POLICY));
    }
}
