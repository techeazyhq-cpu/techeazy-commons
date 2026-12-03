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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NotificationTest {

    private static Notification sms() {
        return Notification.template(Channel.SMS, "+919800000001", "otp-sms", Map.of("code", "482913"), "otp-1");
    }

    @Test
    void aTemplateSendIsWrittenAsTheClientApiExpects() {
        String json = Json.write(sms().withCategory(Category.OTP).withValiditySeconds(120).withClientReference("ref-1").fields());
        assertEquals("{\"channel\":\"SMS\",\"recipient\":\"+919800000001\",\"templateName\":\"otp-sms\",\"variables\":{\"code\":\"482913\"},"
                + "\"category\":\"OTP\",\"validitySeconds\":120,\"clientReference\":\"ref-1\"}", json);
    }

    @Test
    void anIdempotencyKeyIsAlwaysRequired() {
        assertThrows(IllegalArgumentException.class, () -> Notification.template(Channel.SMS, "+91", "t", Map.of(), null));
        assertThrows(IllegalArgumentException.class, () -> Notification.template(Channel.SMS, "+91", "t", Map.of(), "has space"));
        assertThrows(IllegalArgumentException.class, () -> Notification.template(Channel.SMS, "+91", "t", Map.of(), "x".repeat(129)));
    }

    @Test
    void aTemplateOrABodyNotBothAndNotNeither() {
        assertThrows(IllegalArgumentException.class, () -> new Notification(Channel.SMS, "+91", "t", null, null, "text", null, null,
                null, null, null, "k"));
        assertThrows(IllegalArgumentException.class, () -> new Notification(Channel.SMS, "+91", null, null, null, null, null, null,
                null, null, null, "k"));
        assertThrows(IllegalArgumentException.class, () -> new Notification(Channel.EMAIL, "a@example.test", null, null, null, "text",
                null, null, null, null, null, "k"), "an e-mail with text needs a subject");
    }

    @Test
    void theServiceRulesAreCheckedBeforeSending() {
        assertThrows(IllegalArgumentException.class, () -> sms().withData(Map.of("id", "1")), "data is for a push only");
        assertThrows(IllegalArgumentException.class, () -> sms().withValiditySeconds(120), "validity needs the OTP category");
        assertThrows(IllegalArgumentException.class, () -> sms().withCategory(Category.OTP).withValiditySeconds(30));
        assertThrows(IllegalArgumentException.class, () -> sms().withClientReference("r".repeat(121)));
        Notification push = Notification.template(Channel.PUSH, "token", "appointment-push", Map.of(), "p-1");
        assertThrows(IllegalArgumentException.class, () -> push.withData(Map.of("messageId", "x")), "reserved key");
        assertThrows(IllegalArgumentException.class, () -> push.withData(Map.of("1bad", "x")));
        assertThrows(IllegalArgumentException.class, () -> push.withData(Map.of("id", "v".repeat(257))));
        Map<String, String> eleven = new HashMap<>();
        for (int i = 0; i < 11; i++) {
            eleven.put("k" + i, "v");
        }
        assertThrows(IllegalArgumentException.class, () -> push.withData(eleven));
        assertEquals(Map.of("appointmentId", "a-1"), push.withData(Map.of("appointmentId", "a-1")).data());
    }

    @Test
    void toStringNeverHoldsTheRecipientOrTheContent() {
        String text = sms().toString();
        assertFalse(text.contains("9800000001"));
        assertFalse(text.contains("482913"));
        assertTrue(text.contains("otp-sms") && text.contains("otp-1"));
    }

    @Test
    void jsonEscapesWhatCouldBreakTheBody() {
        assertEquals("\"a\\\"b\\\\c\\nd\\u0001\"", Json.write("a\"b\\c\nd\u0001"));
    }
}
