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

package com.techeazyhq.kit.claims;

import java.util.Set;

/**
 * A caller who runs the platform itself rather than working inside a tenant: an operator or administrator of the product, signed in
 * through the product's administration realm. Such a caller belongs to <b>no</b> tenant, so this is a different type from
 * {@link Claims}, never {@code Claims} with a missing tenant: code written for a tenant's caller cannot be handed one by mistake,
 * and a service accepts platform callers only where it asks for them ({@link ClaimsParser#parsePlatform}).
 *
 * <p>Like {@link Claims}, every part comes from the verified token, and every identifier is a short plain token.
 *
 * @param subject the person (the token's {@code sub})
 * @param roles   their platform roles (may be empty: signed in, allowed nothing)
 */
public record PlatformClaims(String subject, Set<String> roles) {

    public PlatformClaims {
        Claims.require(subject, "subject");
        roles = Claims.copyOf(roles, Claims.MAX_ROLES, "roles");
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    /** What is safe to log: the id and the role names. */
    @Override
    public String toString() {
        return "PlatformClaims[subject=" + subject + ", roles=" + roles + "]";
    }
}
