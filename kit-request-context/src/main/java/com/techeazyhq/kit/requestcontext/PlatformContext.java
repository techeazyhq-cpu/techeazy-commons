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

import com.techeazyhq.kit.claims.PlatformClaims;
import java.util.Objects;
import reactor.core.publisher.Mono;

/**
 * A platform caller (an operator or administrator of the product, who belongs to no tenant) for the life of one request, in the
 * Reactor context under its own key. It is the counterpart of {@link RequestContext}, never a {@code RequestContext} without a
 * tenant: {@link RequestContext#current()} still fails for a platform caller, so code that works inside a tenant cannot run for one
 * by mistake. Only a service that registers {@link PlatformContextWebFilter} has platform callers at all.
 *
 * @param correlationId the id of this call across services; may be null when no correlation filter ran
 * @param bearerToken   the verified token as it came in; {@link #toString()} never prints it
 * @param claims        the caller's subject and platform roles
 */
public record PlatformContext(String correlationId, String bearerToken, PlatformClaims claims) {

    /** The key in the Reactor context. */
    public static final String KEY = "techeazy.platformContext";

    public PlatformContext {
        Objects.requireNonNull(bearerToken, "bearerToken");
        Objects.requireNonNull(claims, "claims");
    }

    /** The platform caller of this request. Fails loudly if there is none: a tenant's caller is never taken for one. */
    public static Mono<PlatformContext> current() {
        return Mono.deferContextual(ctx -> ctx.<PlatformContext>getOrEmpty(KEY)
                .map(Mono::just)
                .orElseGet(() -> Mono.error(new IllegalStateException("No platform context: the call is not a platform caller's"))));
    }

    /** Never prints the token. */
    @Override
    public String toString() {
        return "PlatformContext[correlationId=" + correlationId + ", " + claims + "]";
    }
}
