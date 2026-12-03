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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.techeazyhq.kit.claims.ClaimNames;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/** A platform caller gets a platform context and never a tenant's; a tenant's caller never gets a platform context. */
class PlatformContextWebFilterTest {

    private static final ClaimNames NAMES = ClaimNames.defaults().tenantFromExactlyOne("organization").keycloakRealmRoles();
    private static final String TENANT = "11111111-1111-4111-8111-111111111111";

    private final AtomicReference<PlatformContext> platform = new AtomicReference<>();
    private final AtomicReference<Boolean> hadTenantContext = new AtomicReference<>();

    /** The rest of the chain: looks for both contexts, the way a handler would. */
    private final WebFilterChain chain = exchange -> PlatformContext.current()
            .doOnNext(platform::set)
            .onErrorResume(IllegalStateException.class, e -> Mono.empty())
            .then(RequestContext.current().map(c -> true).onErrorReturn(IllegalStateException.class, false).doOnNext(hadTenantContext::set))
            .then();

    private static Map<String, Object> operator() {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("sub", "op-1");
        c.put("realm_access", Map.of("roles", List.of("platform_admin")));
        return c;
    }

    private static JwtAuthenticationToken token(Map<String, Object> claims) {
        Jwt jwt = Jwt.withTokenValue("the.signed.token").header("alg", "RS256").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600)).claims(c -> c.putAll(claims)).build();
        return new JwtAuthenticationToken(jwt);
    }

    private void run(Authentication auth) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/x").header("X-Correlation-Id", "corr-1"));
        exchange.getResponse().getHeaders().set("X-Correlation-Id", "corr-1");
        Mono<Void> call = new PlatformContextWebFilter(NAMES).filter(exchange, chain);
        if (auth != null) {
            call = call.contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth));
        }
        call.block();
    }

    @Test
    void aPlatformCallerGetsItsSubjectRolesTokenAndCorrelationIdAndNoTenantContext() {
        run(token(operator()));

        assertEquals("op-1", platform.get().claims().subject());
        assertEquals(Set.of("platform_admin"), platform.get().claims().roles());
        assertEquals("the.signed.token", platform.get().bearerToken());
        assertEquals("corr-1", platform.get().correlationId());
        assertFalse(hadTenantContext.get(), "a platform caller is never a tenant's caller");
    }

    @Test
    void aTokenThatNamesATenantGetsNoPlatformContext() {
        Map<String, Object> staff = operator();
        staff.put("organization", List.of(TENANT));
        run(token(staff));

        assertNull(platform.get());
    }

    @Test
    void anAnonymousCallOrAnotherKindOfAuthenticationGetsNone() {
        run(null);
        assertNull(platform.get());
        run(new UsernamePasswordAuthenticationToken("op-1", "pw", List.of()));
        assertNull(platform.get());
    }

    @Test
    void outsideARequestThereIsNoPlatformContextAndTheTokenIsNeverPrinted() {
        assertTrue(PlatformContext.current().map(c -> true).onErrorReturn(IllegalStateException.class, false).block() == Boolean.FALSE);
        PlatformContext ctx = new PlatformContext("c", "secret.token", new com.techeazyhq.kit.claims.PlatformClaims("op", Set.of()));
        assertFalse(ctx.toString().contains("secret.token"));
    }
}
