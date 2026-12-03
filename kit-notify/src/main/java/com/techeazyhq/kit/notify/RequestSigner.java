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


package com.techeazyhq.kit.notify;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs a client-API request as notification-service's ADR-036 says ({@code NS1-HMAC-SHA256}): an HMAC-SHA256, keyed by
 * the client's signing secret, over the timestamp, a fresh nonce, the method, the raw path, the raw query and the SHA-256
 * of the exact body bytes. Every attempt is signed afresh (a new timestamp and nonce), or the service refuses it as a replay.
 */
public final class RequestSigner {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private final byte[] secret;
    private final Clock clock;

    public RequestSigner(String signingSecret, Clock clock) {
        if (signingSecret == null || signingSecret.isBlank()) {
            throw new IllegalArgumentException("a signing secret is required to sign");
        }
        this.secret = signingSecret.getBytes(StandardCharsets.UTF_8);
        this.clock = clock;
    }

    /** The three signature headers for one attempt. */
    public Map<String, String> headers(String method, String rawPath, String rawQuery, byte[] body) {
        String timestamp = Long.toString(clock.instant().getEpochSecond());
        byte[] random = new byte[16];
        RANDOM.nextBytes(random);
        String nonce = HEX.formatHex(random);
        return Map.of("X-Signature-Timestamp", timestamp, "X-Signature-Nonce", nonce,
                "X-Signature", sign(timestamp, nonce, method, rawPath, rawQuery, body));
    }

    String sign(String timestamp, String nonce, String method, String rawPath, String rawQuery, byte[] body) {
        try {
            String canonical = String.join("\n", "NS1-HMAC-SHA256", timestamp, nonce, method.toUpperCase(Locale.ROOT), rawPath,
                    rawQuery == null ? "" : rawQuery, HEX.formatHex(MessageDigest.getInstance("SHA-256").digest(body)));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HEX.formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }
}
