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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RequestSignerTest {

    private final RequestSigner signer = new RequestSigner("nss_test", Clock.fixed(Instant.ofEpochSecond(1767225600), ZoneOffset.UTC));

    @Test
    void matchesTheExampleInNotificationServicesClientGuide() {
        assertEquals("2295ae2e9e31c56816963cbcc04632396fa6471d25a8cb667f9003711e053503",
                signer.sign("1767225600", "0123456789abcdef", "POST", "/v1/notifications", null,
                        "{\"channel\":\"SMS\"}".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void everyAttemptHasANewNonce() {
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        Map<String, String> first = signer.headers("POST", "/v1/notifications", null, body);
        Map<String, String> second = signer.headers("POST", "/v1/notifications", null, body);
        assertEquals("1767225600", first.get("X-Signature-Timestamp"));
        assertNotEquals(first.get("X-Signature-Nonce"), second.get("X-Signature-Nonce"));
        assertNotEquals(first.get("X-Signature"), second.get("X-Signature"));
    }
}
