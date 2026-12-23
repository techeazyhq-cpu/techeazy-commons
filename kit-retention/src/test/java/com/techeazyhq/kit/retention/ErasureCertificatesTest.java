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

package com.techeazyhq.kit.retention;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ErasureCertificatesTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID TENANT = UUID.randomUUID();

    private final InMemoryCertificateRegister register = new InMemoryCertificateRegister();
    private final ErasureCertificates certificates = new ErasureCertificates(register, new byte[32], Clock.fixed(NOW, ZoneOffset.UTC));

    private static ErasureOutcome outcome(ErasureScope scope) {
        return new ErasureOutcome(scope, "admin-1", NOW.minusSeconds(60), Map.of("b.hook", 2L, "a.hook", 5L));
    }

    @Test
    void anErasureGetsOneCertificateThatVerifies() {
        ErasureCertificate c = certificates.issue(outcome(ErasureScope.subject(TENANT, "p-1")), Map.of("billing.bill", "gst-tax-records"))
                .block();

        assertEquals("tenant:" + TENANT + "/subject:p-1", c.scope());
        assertEquals(java.util.List.of("a.hook", "b.hook"), java.util.List.copyOf(c.erasedByHook().keySet()));
        assertEquals("gst-tax-records", c.retained().get("billing.bill"));
        assertTrue(certificates.verify(c));
        assertEquals(c, register.byId(c.id()).block());
    }

    @Test
    void theSameErasureAgainAnswersTheFirstCertificate() {
        ErasureOutcome o = outcome(ErasureScope.tenant(TENANT));
        ErasureCertificate first = certificates.issue(o, Map.of()).block();

        assertEquals(first, certificates.issue(o, Map.of()).block());
        assertEquals(1, register.ofTenant(TENANT).count().block());
    }

    @Test
    void anAlteredCertificateOrAnotherKeyDoesNotVerify() {
        ErasureCertificate c = certificates.issue(outcome(ErasureScope.tenant(TENANT)), Map.of()).block();
        SortedMap<String, Long> fewer = new TreeMap<>(c.erasedByHook());
        fewer.put("a.hook", 1L);
        ErasureCertificate altered = new ErasureCertificate(c.id(), c.scope(), c.tenantId(), c.requestedBy(), c.erasedAt(),
                c.issuedAt(), fewer, c.retained(), c.seal());
        byte[] other = new byte[32];
        other[0] = 1;

        assertFalse(certificates.verify(altered));
        assertNotEquals(c.fingerprint(), altered.fingerprint());
        assertFalse(new ErasureCertificates(register, other, Clock.systemUTC()).verify(c));
    }

    @Test
    void freeTextAndShortKeysAreRefused() {
        ErasureOutcome o = outcome(ErasureScope.tenant(TENANT));
        assertThrows(IllegalArgumentException.class, () -> certificates.issue(o, Map.of("bill of Asha Rao", "law")).block());
        assertThrows(IllegalArgumentException.class, () -> new ErasureCertificates(register, new byte[8], Clock.systemUTC()));
    }
}
