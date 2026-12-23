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

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import reactor.core.publisher.Mono;

/**
 * Issues and checks erasure certificates: one to each {@link ErasureOutcome}. Issuing the same outcome again answers the certificate that
 * was issued, so a retried erasure run does not give two.
 */
public final class ErasureCertificates {

    private final CertificateRegister register;
    private final SecretKeySpec key;
    private final Clock clock;

    /** {@code sealingKey} is the issuer's own secret, at least 32 bytes, kept apart from the certificates. */
    public ErasureCertificates(CertificateRegister register, byte[] sealingKey, Clock clock) {
        this.register = Objects.requireNonNull(register, "register");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (sealingKey == null || sealingKey.length < 32) {
            throw new IllegalArgumentException("a sealing key is at least 32 bytes");
        }
        this.key = new SecretKeySpec(sealingKey.clone(), "HmacSHA256");
    }

    /** Certifies the erasure; {@code retained} names what was kept and the ground, both as codes (empty: nothing). */
    public Mono<ErasureCertificate> issue(ErasureOutcome outcome, Map<String, String> retained) {
        return Mono.defer(() -> {
            UUID id = UUID.nameUUIDFromBytes((outcome.scope() + "\n" + outcome.erasedAt()).getBytes(StandardCharsets.UTF_8));
            ErasureCertificate unsealed = new ErasureCertificate(id, outcome.scope().toString(), outcome.scope().tenantId(),
                    outcome.requestedBy(), outcome.erasedAt(), clock.instant().truncatedTo(ChronoUnit.MILLIS),
                    new TreeMap<>(outcome.erasedByHook()), new TreeMap<>(ErasureCertificate.checked(retained)), "");
            return register.keep(new ErasureCertificate(id, unsealed.scope(), unsealed.tenantId(), unsealed.requestedBy(),
                    unsealed.erasedAt(), unsealed.issuedAt(), unsealed.erasedByHook(), unsealed.retained(), seal(unsealed)));
        });
    }

    /** Whether the certificate is as this issuer sealed it. */
    public boolean verify(ErasureCertificate certificate) {
        return MessageDigest.isEqual(seal(certificate).getBytes(StandardCharsets.US_ASCII),
                certificate.seal().getBytes(StandardCharsets.US_ASCII));
    }

    private String seal(ErasureCertificate certificate) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(certificate.canonical().getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
