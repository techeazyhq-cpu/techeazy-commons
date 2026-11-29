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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Where each part of {@link Claims} is in a token. The defaults are the plain names ({@code sub}, {@code tenant_id},
 * {@code roles}) and no attributes; a product says which attributes it reads and where ({@link #withAttribute}), and, if its
 * identity provider uses other names, or Keycloak's {@code realm_access.roles}, says so here and nowhere else.
 *
 * @param rolesPath  the keys to walk to the roles, for example {@code ["roles"]} or {@code ["realm_access", "roles"]}
 * @param attributes the product's attributes: the name it reads them by, to the claim that holds them
 * @param tenantShape how the tenant claim is shaped: one plain value, or a set that must hold exactly one
 */
public record ClaimNames(String subject, String tenantId, List<String> rolesPath, Map<String, String> attributes, TenantShape tenantShape) {

    /**
     * What the tenant claim may look like. {@link #PLAIN}: one UUID string (a claim written by an attribute mapper). {@link #EXACTLY_ONE}: the
     * claim of an identity provider that lists a user's tenants (Keycloak's {@code organization}): a string, a list with one value, or a map
     * with one key; none is "no tenant" and several is refused, because a token must be for one tenant (the service never picks one).
     */
    public enum TenantShape { PLAIN, EXACTLY_ONE }

    public ClaimNames(String subject, String tenantId, List<String> rolesPath, Map<String, String> attributes) {
        this(subject, tenantId, rolesPath, attributes, TenantShape.PLAIN);
    }

    public ClaimNames {
        Objects.requireNonNull(tenantShape, "tenantShape");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(tenantId, "tenantId");
        if (rolesPath == null || rolesPath.isEmpty()) {
            throw new IllegalArgumentException("rolesPath names at least one key");
        }
        rolesPath = List.copyOf(rolesPath);
        Objects.requireNonNull(attributes, "attributes");
        for (Map.Entry<String, String> entry : attributes.entrySet()) {
            if (!Claims.isAttributeName(entry.getKey())) {
                throw new IllegalArgumentException("an attribute name is lower case letters, digits and underscores, at most 64");
            }
            Objects.requireNonNull(entry.getValue(), "the claim of attribute " + entry.getKey());
        }
        attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    public static ClaimNames defaults() {
        return new ClaimNames("sub", "tenant_id", List.of("roles"), Map.of());
    }

    /** The same names with the roles where Keycloak puts the realm roles by default. */
    public ClaimNames keycloakRealmRoles() {
        return withRolesPath("realm_access", "roles");
    }

    public ClaimNames withRolesPath(String... path) {
        return new ClaimNames(subject, tenantId, List.of(path), attributes, tenantShape);
    }

    /**
     * The tenant is in the claim {@code claim} (Keycloak: {@code organization}), which lists the tenants of the user; the token must name
     * exactly one, and a user of several asks for one when signing in ({@code organization:<alias>}).
     */
    public ClaimNames tenantFromExactlyOne(String claim) {
        return new ClaimNames(subject, claim, rolesPath, attributes, TenantShape.EXACTLY_ONE);
    }

    /** The same names, also reading the attribute {@code name} from the claim {@code claim}. */
    public ClaimNames withAttribute(String name, String claim) {
        Map<String, String> more = new LinkedHashMap<>(attributes);
        more.put(name, claim);
        return new ClaimNames(subject, tenantId, rolesPath, more, tenantShape);
    }
}
