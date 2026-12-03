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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClaimsParserTest {

    private static final String TENANT = "11111111-1111-4111-8111-111111111111";

    private static Map<String, Object> full() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sub", "user-1");
        m.put("tenant_id", TENANT);
        m.put("facility_ids", List.of("f1", "f2"));
        m.put("roles", List.of("physician", "nurse"));
        m.put("practitioner_id", "p-77");
        m.put("hpr_id", "hpr@example.in");
        m.put("iss", "https://idp.example/realms/x");
        m.put("exp", 4102444800L);
        return m;
    }

    private static Map<String, Object> with(String key, Object value) {
        Map<String, Object> m = full();
        m.put(key, value);
        return m;
    }

    private static Map<String, Object> without(String key) {
        Map<String, Object> m = full();
        m.remove(key);
        return m;
    }

    /** A hospital product's names: it reads a person's facilities, practitioner id and registry id as attributes. */
    private static final ClaimNames HOSPITAL = ClaimNames.defaults().withAttribute("facility_ids", "facility_ids")
            .withAttribute("practitioner_id", "practitioner_id").withAttribute("registry_id", "hpr_id");

    private static String invalid(Map<String, ?> claims) {
        return assertInstanceOf(ClaimsParser.Invalid.class, ClaimsParser.parse(claims, HOSPITAL)).code();
    }

    private static Claims valid(Map<String, ?> claims) {
        return assertInstanceOf(ClaimsParser.Valid.class, ClaimsParser.parse(claims, HOSPITAL)).claims();
    }

    // ---- what a good token gives -----------------------------------------------------------------------------------------

    @Test
    void aFullTokenGivesEveryPartAndIgnoresWhatItDoesNotKnow() {
        Claims c = valid(full());

        assertEquals("user-1", c.subject());
        assertEquals(UUID.fromString(TENANT), c.tenantId());
        assertEquals(Set.of("f1", "f2"), c.attribute("facility_ids"));
        assertEquals(Set.of("physician", "nurse"), c.roles());
        assertEquals("p-77", c.attributeValue("practitioner_id").orElseThrow());
        assertEquals("hpr@example.in", c.attributeValue("registry_id").orElseThrow());
        assertNull(c.purpose(), "the purpose is a statement of the request, never in the token");
        assertTrue(c.hasRole("nurse") && c.hasAttribute("facility_ids", "f2"));
        assertEquals(Optional.empty(), c.attributeValue("facility_ids"), "two values are not one");
    }

    @Test
    void aMinimalTokenIsAPersonOfATenantWhoIsAllowedNothingYet() {
        Claims c = valid(Map.of("sub", "user-2", "tenant_id", TENANT));

        assertEquals(Set.of(), c.attribute("facility_ids"));
        assertEquals(Set.of(), c.roles());
        assertEquals(Optional.empty(), c.attributeValue("practitioner_id"));
        assertEquals(Map.of(), c.attributes());
    }

    @Test
    void aSingleStringIsASetOfOneForAnAttributeAndForRoles() {
        Map<String, Object> single = with("roles", "physician");
        single.put("facility_ids", "f9");
        Claims c = valid(single);

        assertEquals(Set.of("physician"), c.roles());
        assertEquals(Set.of("f9"), c.attribute("facility_ids"));
    }

    @Test
    void theTenantIsAUuidInItsFullFormInAnyCase() {
        assertEquals(UUID.fromString(TENANT), valid(with("tenant_id", TENANT.toUpperCase())).tenantId());
    }

    @Test
    void theParsedSetsAreImmutableAndKeepTheirOrder() {
        Claims c = valid(full());

        assertEquals(List.of("f1", "f2"), new ArrayList<>(c.attribute("facility_ids")));
        assertThrows(UnsupportedOperationException.class, () -> c.attributes().put("x", Set.of()));
        assertThrows(UnsupportedOperationException.class, () -> c.roles().add("admin"));
    }

    // ---- the tenant is mandatory and exact ---------------------------------------------------------------------------------

    @Test
    void noTenantIsNotADefaultTenant() {
        assertEquals("no-tenant", invalid(without("tenant_id")));
        assertEquals("no-tenant", invalid(with("tenant_id", null)));
    }

    @Test
    void aTenantThatIsNotAFullUuidIsRefused() {
        for (Object bad : new Object[] {"", " ", "tenant-a", "1-1-1-1-1", TENANT + "x", " " + TENANT, 42, List.of(TENANT),
                Map.of("id", TENANT), "11111111111141118111111111111111"}) {
            assertEquals("bad-tenant", invalid(with("tenant_id", bad)), String.valueOf(bad));
        }
    }

    // ---- a token is for exactly one tenant (a claim that lists the user's tenants, such as Keycloak's organization) -----------

    private static final String OTHER = "22222222-2222-4222-8222-222222222222";
    private static final ClaimNames ORG = ClaimNames.defaults().tenantFromExactlyOne("organization");

    private static Map<String, Object> orgToken(Object organization) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sub", "user-1");
        m.put("organization", organization);
        return m;
    }

    private static String orgInvalid(Object organization) {
        return assertInstanceOf(ClaimsParser.Invalid.class, ClaimsParser.parse(orgToken(organization), ORG)).code();
    }

    @Test
    void aClaimThatListsOneTenantIsThatTenantInEveryShapeAnIdentityProviderUses() {
        for (Object one : new Object[] {List.of(TENANT), Set.of(TENANT), TENANT, Map.of(TENANT, Map.of("id", "x"))}) {
            assertEquals(UUID.fromString(TENANT),
                    assertInstanceOf(ClaimsParser.Valid.class, ClaimsParser.parse(orgToken(one), ORG)).claims().tenantId(), String.valueOf(one));
        }
    }

    @Test
    void aClaimThatListsSeveralTenantsIsRefusedAndNeverPicked() {
        assertEquals("several-tenants", orgInvalid(List.of(TENANT, OTHER)));
        assertEquals("several-tenants", orgInvalid(Map.of(TENANT, Map.of(), OTHER, Map.of())));
        assertEquals("several-tenants", orgInvalid(List.of(TENANT, TENANT + "x")));
    }

    @Test
    void aClaimThatListsNoTenantOrABadOneIsRefused() {
        assertEquals("no-tenant", orgInvalid(List.of()));
        assertEquals("no-tenant", orgInvalid(Map.of()));
        assertEquals("no-tenant", ClaimsParser.parse(Map.of("sub", "user-1"), ORG) instanceof ClaimsParser.Invalid i ? i.code() : "valid");
        assertEquals("bad-tenant", orgInvalid(List.of("tenant-a")));
        assertEquals("bad-tenant", orgInvalid(List.of(42)));
        assertEquals("bad-tenant", orgInvalid(List.of(List.of(TENANT))));
        assertEquals("bad-tenant", orgInvalid(42));
    }

    @Test
    void thePlainShapeStillRefusesAListSoAnAttributeClaimIsNotMisread() {
        assertEquals("bad-tenant", invalid(with("tenant_id", List.of(TENANT))));
    }

    @Test
    void aSubjectIsMandatoryAndAPlainToken() {
        assertEquals("no-subject", invalid(without("sub")));
        for (Object bad : new Object[] {"", "  ", 7, "has space", "line\nbreak", "a".repeat(129), List.of("u")}) {
            assertEquals("no-subject", invalid(with("sub", bad)), String.valueOf(bad));
        }
    }

    // ---- attributes and roles ----------------------------------------------------------------------------------------------

    @Test
    void anAttributeAndRolesMustBePlainTokensOfTheRightType() {
        for (Object bad : new Object[] {List.of("ok", "has space"), List.of("ok", 5), List.of("a\nb"), 5, Map.of("a", "b"),
                List.of(""), List.of(List.of("nested")), "two words"}) {
            assertEquals("bad-attribute", invalid(with("facility_ids", bad)), String.valueOf(bad));
            assertEquals("bad-roles", invalid(with("roles", bad)), String.valueOf(bad));
        }
    }

    @Test
    void thereAreLimitsOnHowManyValuesAndRolesAToken() {
        List<String> manyFacilities = new ArrayList<>();
        for (int i = 0; i <= Claims.MAX_VALUES; i++) {
            manyFacilities.add("f" + i);
        }
        List<String> manyRoles = new ArrayList<>();
        for (int i = 0; i <= Claims.MAX_ROLES; i++) {
            manyRoles.add("r" + i);
        }

        assertEquals("bad-attribute", invalid(with("facility_ids", manyFacilities)));
        assertEquals("bad-roles", invalid(with("roles", manyRoles)));
        assertEquals(Claims.MAX_VALUES, valid(with("facility_ids", manyFacilities.subList(0, Claims.MAX_VALUES))).attribute("facility_ids").size());
    }

    @Test
    void rolesCanBeAtAnotherPathSuchAsKeycloaksRealmAccess() {
        Map<String, Object> kc = without("roles");
        kc.put("realm_access", Map.of("roles", List.of("physician")));

        assertEquals(Set.of("physician"), assertInstanceOf(ClaimsParser.Valid.class,
                ClaimsParser.parse(kc, HOSPITAL.keycloakRealmRoles())).claims().roles());
        assertEquals(Set.of(), valid(kc).roles(), "with the default names there is no such claim");
        assertEquals("bad-roles", assertInstanceOf(ClaimsParser.Invalid.class, ClaimsParser.parse(
                with("realm_access", Map.of("roles", "two words")), HOSPITAL.keycloakRealmRoles())).code());
    }

    @Test
    void aProductCanNameTheClaimsItsIdentityProviderUses() {
        ClaimNames names = new ClaimNames("uid", "org", List.of("groups"), Map.of("sites", "sites", "doctor", "doc", "registry", "reg"));
        Map<String, Object> token = Map.of("uid", "u1", "org", TENANT, "sites", List.of("s1"), "groups", List.of("g1"), "doc", "d1",
                "reg", "r1");

        Claims c = assertInstanceOf(ClaimsParser.Valid.class, ClaimsParser.parse(token, names)).claims();

        assertEquals("u1", c.subject());
        assertEquals(Set.of("s1"), c.attribute("sites"));
        assertEquals(Set.of("g1"), c.roles());
        assertEquals("d1", c.attributeValue("doctor").orElseThrow());
        assertEquals("r1", c.attributeValue("registry").orElseThrow());
    }

    // ---- single-valued attributes -------------------------------------------------------------------------

    @Test
    void anAttributeIsOptionalButMustBePlainTokensWhenPresent() {
        assertEquals(Optional.empty(), valid(without("practitioner_id")).attributeValue("practitioner_id"));
        assertEquals(Optional.empty(), valid(with("hpr_id", null)).attributeValue("registry_id"));
        for (Object bad : new Object[] {"", "a b", 3, "x".repeat(129)}) {
            assertEquals("bad-attribute", invalid(with("practitioner_id", bad)), String.valueOf(bad));
            assertEquals("bad-attribute", invalid(with("hpr_id", bad)), String.valueOf(bad));
        }
    }

    @Test
    void aProductThatDeclaresNoAttributesIgnoresEveryClaimItDoesNotKnow() {
        Claims c = assertInstanceOf(ClaimsParser.Valid.class, ClaimsParser.parse(full())).claims();

        assertEquals(Map.of(), c.attributes());
        assertEquals(Set.of("physician", "nurse"), c.roles());
    }

    // ---- it never throws, and never repeats what it was given ---------------------------------------------------------------

    @Test
    void nothingIsClaimsAtAll() {
        assertEquals("no-claims", invalid(null));
        assertEquals("no-claims", invalid(Map.of()));
    }

    @Test
    void whateverItIsGivenTheAnswerIsAResultAndNeverAnExceptionOrTheHostileText() {
        Random random = new Random(1);
        Object[] pool = {null, "", " ", "x", TENANT, "line\nbreak", 1, 2.5, true, List.of(), List.of("a"), List.of(1, 2),
                Map.of(), Map.of("k", "v"), new int[] {1}, "\u0000", "a".repeat(10_000)};
        String[] keys = {"sub", "tenant_id", "facility_ids", "roles", "practitioner_id", "hpr_id", "realm_access"};
        for (int i = 0; i < 5_000; i++) {
            Map<String, Object> m = new HashMap<>();
            for (String key : keys) {
                if (random.nextInt(3) > 0) {
                    m.put(key, pool[random.nextInt(pool.length)]);
                }
            }
            ClaimsParser.Result result = ClaimsParser.parse(m, HOSPITAL);

            if (result instanceof ClaimsParser.Invalid invalid) {
                assertTrue(invalid.code().matches("[a-z-]+"), "a code, never the value");
            } else {
                assertEquals(UUID.fromString(TENANT), ((ClaimsParser.Valid) result).claims().tenantId());
            }
        }
    }

    // ---- the value itself --------------------------------------------------------------------------------------------------

    @Test
    void theValueRefusesWhatTheParserWouldRefuse() {
        UUID t = UUID.randomUUID();

        assertThrows(IllegalArgumentException.class, () -> new Claims("a b", t, Set.of()));
        assertThrows(NullPointerException.class, () -> new Claims("u", null, Set.of()));
        assertThrows(NullPointerException.class, () -> new Claims("u", t, null));
        assertThrows(IllegalArgumentException.class, () -> new Claims("u", t, Set.of("a\nb")));
        assertThrows(IllegalArgumentException.class, () -> new Claims("u", t, Set.of(), Map.of("ok", Set.of("p q")), null));
        assertThrows(IllegalArgumentException.class, () -> new Claims("u", t, Set.of(), Map.of("Bad Name", Set.of("p")), null));
        assertThrows(NullPointerException.class, () -> new Claims("u", t, Set.of(), null, null));
    }

    @Test
    void thePurposeIsACodeAndCanBeAddedForARequest() {
        Claims c = valid(full()).withPurpose("CARE_RECORD");

        assertEquals("CARE_RECORD", c.purpose());
        assertNull(valid(full()).purpose(), "the original is unchanged");
        for (String bad : new String[] {"care_record", "Care Record", "AB", "X".repeat(65), "", "CARE-RECORD"}) {
            assertThrows(IllegalArgumentException.class, () -> valid(full()).withPurpose(bad), bad);
        }
        assertNull(valid(full()).withPurpose(null).purpose());
    }

    @Test
    void toStringShowsIdsAndCountsAndNeverAnAttributeValue() {
        String text = valid(full()).withPurpose("CARE_RECORD").toString();

        assertTrue(text.contains("user-1") && text.contains(TENANT) && text.contains("CARE_RECORD") && text.contains("facility_ids=2"));
        assertFalse(text.contains("hpr@example.in") || text.contains("p-77") || text.contains("f1"));
    }

    @Test
    void claimsAreEqualWhenTheirPartsAre() {
        assertEquals(valid(full()), valid(full()));
        assertFalse(valid(full()).equals(valid(with("roles", List.of("nurse")))));
    }

    // ---- platform callers: no tenant, by construction ----------------------------------------------------------------------

    private static final ClaimNames PLATFORM = ClaimNames.defaults().tenantFromExactlyOne("organization").keycloakRealmRoles();

    private static Map<String, Object> operator() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sub", "op-1");
        m.put("realm_access", Map.of("roles", List.of("platform_admin", "default-roles-ogh-admin")));
        m.put("iss", "https://idp.example/realms/admin");
        return m;
    }

    private static String platformInvalid(Map<String, Object> token) {
        return assertInstanceOf(ClaimsParser.Invalid.class, ClaimsParser.parsePlatform(token, PLATFORM)).code();
    }

    @Test
    void aTokenWithNoTenantIsAPlatformCallerWithItsRoles() {
        PlatformClaims claims = assertInstanceOf(ClaimsParser.PlatformValid.class, ClaimsParser.parsePlatform(operator(), PLATFORM)).claims();

        assertEquals("op-1", claims.subject());
        assertTrue(claims.hasRole("platform_admin"));
        assertEquals(Set.of("platform_admin", "default-roles-ogh-admin"), claims.roles());
    }

    @Test
    void aTokenThatNamesATenantInAnyShapeIsNotAPlatformCaller() {
        for (Object tenant : new Object[] {TENANT, List.of(TENANT), Map.of(TENANT, Map.of()), "", List.of(), Map.of(), 7}) {
            Map<String, Object> token = operator();
            token.put("organization", tenant);
            assertEquals(ClaimsParser.CODE_HAS_TENANT, platformInvalid(token), String.valueOf(tenant));
        }
        Map<String, Object> nullTenant = operator();
        nullTenant.put("organization", null);
        assertEquals(ClaimsParser.CODE_HAS_TENANT, platformInvalid(nullTenant), "present but null is still present");
        Map<String, Object> defaultClaim = operator();
        defaultClaim.put("tenant_id", TENANT);
        assertEquals(ClaimsParser.CODE_HAS_TENANT, platformInvalid(defaultClaim), "the library's default tenant claim, whatever the product names");
    }

    @Test
    void aPlatformTokenIsStillCheckedForShape() {
        Map<String, Object> noSubject = operator();
        noSubject.remove("sub");
        assertEquals("no-subject", platformInvalid(noSubject));
        Map<String, Object> badRoles = operator();
        badRoles.put("realm_access", Map.of("roles", List.of("two words")));
        assertEquals("bad-roles", platformInvalid(badRoles));
        assertEquals("no-claims", platformInvalid(new LinkedHashMap<>()));
        assertEquals("no-claims", platformInvalid(null));
    }

    @Test
    void aPlatformTokenIsNeverATenantCallerEither() {
        // the tenant parser keeps refusing it: code written for a tenant's caller never receives an operator
        assertEquals("no-tenant", assertInstanceOf(ClaimsParser.Invalid.class, ClaimsParser.parse(operator(), PLATFORM)).code());
    }

    @Test
    void platformClaimsHoldPlainTokensOnlyAndPrintNothingElse() {
        assertThrows(IllegalArgumentException.class, () -> new PlatformClaims("two words", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new PlatformClaims("op", Set.of("bad role")));
        assertThrows(NullPointerException.class, () -> new PlatformClaims("op", null));
        assertEquals("PlatformClaims[subject=op, roles=[platform_operator]]", new PlatformClaims("op", Set.of("platform_operator")).toString());
    }
}
