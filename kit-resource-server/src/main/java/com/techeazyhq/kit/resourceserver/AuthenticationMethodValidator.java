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

package com.techeazyhq.kit.resourceserver;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidationException;

/**
 * The person signed in the way the service requires: the token's {@code amr} claim (RFC 8176, the authentication methods used, a string
 * or a list) names every required method, for example {@code otp} for a second factor. The identity provider enforces the sign-in;
 * this is the service's own check, so a token from a flow that was loosened, or from a client that skips the second factor, is refused.
 *
 * <p>A token without the methods is refused with {@link #ERROR_CODE} ({@code insufficient_user_authentication}, RFC 9470): the token
 * itself is good, the sign-in behind it was not strong enough, and the client signs the person in again (with {@code prompt=login}).
 */
public final class AuthenticationMethodValidator implements OAuth2TokenValidator<Jwt> {

    /** The error of RFC 9470: the authentication event behind the token does not meet the service's requirements. */
    public static final String ERROR_CODE = "insufficient_user_authentication";
    /** The claim of RFC 8176 (as in OpenID Connect): the methods used to authenticate. */
    public static final String CLAIM = "amr";

    private static final OAuth2Error INSUFFICIENT = new OAuth2Error(ERROR_CODE, "The sign-in behind the token is not strong enough for this service", null);

    private final Set<String> required;

    public AuthenticationMethodValidator(Set<String> required) {
        Objects.requireNonNull(required, "required");
        if (required.isEmpty() || required.stream().anyMatch(m -> m == null || m.isBlank())) {
            throw new IllegalArgumentException("Name at least one authentication method, none blank");
        }
        this.required = Set.copyOf(required);
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        Object amr = jwt.getClaims().get(CLAIM);
        Collection<?> methods = amr instanceof Collection<?> list ? list : amr instanceof String one ? List.of(one) : List.of();
        return methods.containsAll(required) ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(INSUFFICIENT);
    }

    /**
     * Whether a refused bearer token was refused for this reason alone (and not also for a bad signature, time, issuer or audience), so
     * the service can answer RFC 9470's challenge instead of {@code invalid_token}. Looks through the causes of the exception that
     * Spring Security raises for a token that fails validation.
     */
    public static boolean isInsufficient(Throwable refusal) {
        for (Throwable t = refusal; t != null; t = t.getCause()) {
            if (t instanceof JwtValidationException invalid) {
                return !invalid.getErrors().isEmpty() && invalid.getErrors().stream().allMatch(e -> ERROR_CODE.equals(e.getErrorCode()));
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }
}
