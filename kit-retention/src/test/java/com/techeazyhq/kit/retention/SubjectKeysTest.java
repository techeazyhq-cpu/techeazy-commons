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
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.techeazyhq.kit.fieldcrypt.FieldCipher;
import com.techeazyhq.kit.fieldcrypt.FieldContext;
import com.techeazyhq.kit.fieldcrypt.InMemoryKeyEncryptionKeys;
import com.techeazyhq.kit.fieldcrypt.KeyDestroyedException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SubjectKeysTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T10:00:00Z"), ZoneOffset.UTC);
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID OTHER_TENANT = UUID.randomUUID();

    private final InMemoryKeyEncryptionKeys keys = new InMemoryKeyEncryptionKeys();
    private final InMemorySubjectKeyRegister register = new InMemorySubjectKeyRegister();
    private final SubjectKeys subjectKeys = new SubjectKeys(keys, register);
    private final FieldCipher cipher = new FieldCipher(keys);
    private final InMemoryLegalHolds holds = new InMemoryLegalHolds(CLOCK);
    private final Erasure erasure = new Erasure(holds, List.of(subjectKeys.shredder("subject-keys")), CLOCK);

    private String seal(UUID tenant, String subject, String value) {
        String keyId = subjectKeys.provision(tenant, subject).block();
        return cipher.encrypt(value, new FieldContext(keyId, "note.text", subject)).block();
    }

    private String open(UUID tenant, String subject, String sealed) {
        return cipher.decrypt(sealed, new FieldContext(SubjectKeys.keyId(tenant, subject), "note.text", subject)).block();
    }

    @Test
    void erasingOnePatientMakesOnlyTheirValuesUnreadable() {
        String a = seal(TENANT, "patient-a", "diagnosis A");
        String b = seal(TENANT, "patient-b", "diagnosis B");
        String c = seal(OTHER_TENANT, "patient-a", "diagnosis of the same ref in another tenant");

        assertEquals(1L, erasure.erase(ErasureScope.subject(TENANT, "patient-a"), "engine").block().erasedByHook().get("subject-keys"));

        assertThrows(KeyDestroyedException.class, () -> open(TENANT, "patient-a", a));
        assertEquals("diagnosis B", open(TENANT, "patient-b", b));
        assertEquals("diagnosis of the same ref in another tenant", open(OTHER_TENANT, "patient-a", c));
    }

    @Test
    void erasingATenantDestroysEverySubjectKeyItHoldsAndNoOtherTenants() {
        String a = seal(TENANT, "patient-a", "A");
        String b = seal(TENANT, "patient-b", "B");
        String c = seal(OTHER_TENANT, "patient-c", "C");

        assertEquals(2L, erasure.erase(ErasureScope.tenant(TENANT), "engine").block().erasedByHook().get("subject-keys"));

        assertThrows(KeyDestroyedException.class, () -> open(TENANT, "patient-a", a));
        assertThrows(KeyDestroyedException.class, () -> open(TENANT, "patient-b", b));
        assertEquals("C", open(OTHER_TENANT, "patient-c", c));
    }

    @Test
    void aRepeatedErasureDoesNotFailAndAHeldSubjectKeepsTheirKey() {
        String a = seal(TENANT, "patient-a", "A");
        holds.place(ErasureScope.subject(TENANT, "patient-a"), "litigation", "counsel-1").block();

        assertThrows(ErasureRefusedException.class, () -> erasure.erase(ErasureScope.subject(TENANT, "patient-a"), "engine").block());
        assertEquals("A", open(TENANT, "patient-a", a));

        String b = seal(TENANT, "patient-b", "B");
        erasure.erase(ErasureScope.subject(TENANT, "patient-b"), "engine").block();
        erasure.erase(ErasureScope.subject(TENANT, "patient-b"), "engine").block();
        assertThrows(KeyDestroyedException.class, () -> open(TENANT, "patient-b", b));
    }

    @Test
    void aSubjectKeyIsNamedByAnIdNeverFreeText() {
        assertEquals("subject:" + TENANT + ":p-1", SubjectKeys.keyId(TENANT, "p-1"));
        assertThrows(IllegalArgumentException.class, () -> SubjectKeys.keyId(TENANT, "Asha Rao"));
    }
}
