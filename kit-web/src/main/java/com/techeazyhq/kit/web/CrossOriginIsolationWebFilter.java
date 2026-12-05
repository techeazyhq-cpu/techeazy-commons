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

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Site isolation (Spectre) on every response a service sends, its errors and refusals included:
 * <ul>
 *   <li>{@code Cross-Origin-Resource-Policy: same-origin}: a page of another site cannot load the response into its own process (as an
 *       image, a script or any other no-cors load). A cross-origin {@code fetch} with CORS, as a front end calls an API, is not affected.</li>
 *   <li>on a page (an HTML response) also {@code Cross-Origin-Opener-Policy: same-origin} and
 *       {@code Cross-Origin-Embedder-Policy: require-corp}: the page gets a browsing context group of its own and loads nothing
 *       cross-origin that has not agreed to it.</li>
 * </ul>
 * A value the service set itself (a route meant to be embedded elsewhere, or a gateway relaying a service's answer) is kept.
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class CrossOriginIsolationWebFilter implements WebFilter {

    public static final String RESOURCE_POLICY = "Cross-Origin-Resource-Policy";
    public static final String OPENER_POLICY = "Cross-Origin-Opener-Policy";
    public static final String EMBEDDER_POLICY = "Cross-Origin-Embedder-Policy";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        exchange.getResponse().beforeCommit(() -> {
            HttpHeaders headers = exchange.getResponse().getHeaders();
            setIfAbsent(headers, RESOURCE_POLICY, "same-origin");
            MediaType type = headers.getContentType();
            if (type != null && MediaType.TEXT_HTML.isCompatibleWith(type)) {
                setIfAbsent(headers, OPENER_POLICY, "same-origin");
                setIfAbsent(headers, EMBEDDER_POLICY, "require-corp");
            }
            return Mono.empty();
        });
        return chain.filter(exchange);
    }

    private static void setIfAbsent(HttpHeaders headers, String name, String value) {
        if (!headers.containsHeader(name)) {
            headers.set(name, value);
        }
    }
}
