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

package com.techeazyhq.kit.requestcontext;

import com.techeazyhq.kit.claims.ClaimNames;
import com.techeazyhq.kit.claims.ClaimsParser;
import com.techeazyhq.kit.web.Problems;
import java.util.Objects;
import java.util.Optional;
import org.springframework.core.Ordered;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Puts the {@link PlatformContext} in the Reactor context of a request signed in by a platform caller: a verified token with a
 * subject, roles and <b>no tenant</b> ({@link ClaimsParser#parsePlatform}). A token that names a tenant, or is not well formed, gets
 * no context, and anything that needs one fails loudly. It is for a service that platform operators call (a tenant registry, an
 * approval queue), which verifies tokens of the administration realm only; a service for a tenant's users registers
 * {@link RequestContextWebFilter} instead. The two never fill each other's context.
 *
 * <p>Register it as a bean; it is ordered at 0, after Spring Security's chain.
 */
public final class PlatformContextWebFilter implements WebFilter, Ordered {

    private final ClaimNames names;

    /**
     * @param names where the subject and roles are in a token, and where a tenant would be: a token that has that claim is refused
     */
    public PlatformContextWebFilter(ClaimNames names) {
        this.names = Objects.requireNonNull(names, "names");
    }

    @Override
    public int getOrder() {
        return 0;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(JwtAuthenticationToken.class::cast)
                .flatMap(token -> Mono.justOrEmpty(contextOf(token, Problems.correlationId(exchange))))
                .map(context -> chain.filter(exchange).contextWrite(ctx -> ctx.put(PlatformContext.KEY, context)))
                .defaultIfEmpty(chain.filter(exchange))
                .flatMap(next -> next);
    }

    private Optional<PlatformContext> contextOf(JwtAuthenticationToken token, String correlationId) {
        return switch (ClaimsParser.parsePlatform(token.getToken().getClaims(), names)) {
            case ClaimsParser.PlatformValid valid -> Optional.of(new PlatformContext(correlationId, token.getToken().getTokenValue(), valid.claims()));
            case ClaimsParser.Invalid invalid -> Optional.empty();
        };
    }
}
