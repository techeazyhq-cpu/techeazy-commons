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

package com.techeazyhq.kit.detect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhrDetectorTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final PhrDetector detector = new PhrDetector(
            new PhrDetector.Limits(Duration.ofMinutes(10), 3, 2, 3, Duration.ofHours(1), 2, 2));

    private static List<String> reasons(List<Finding> found) {
        return found.stream().map(Finding::reason).toList();
    }

    private List<String> view(String place, boolean expired, int minute) {
        return reasons(detector.observe(new PhrDetector.ShareView("t", "s1", place, expired, NOW.plusSeconds(minute * 60L))));
    }

    private List<String> act(PhrDetector.AccountAction action, int minute) {
        return reasons(detector.observe(new PhrDetector.AccountEvent("t", "a1", action, NOW.plusSeconds(minute * 60L))));
    }

    private List<String> delegate(String subject, boolean verified, int minute) {
        return reasons(detector.observe(new PhrDetector.Delegation("t", "g1", subject, verified, NOW.plusSeconds(minute * 60L))));
    }

    @Test
    void aForwardedOrExpiredShareLinkIsFlagged() {
        assertEquals(List.of(), view("p1", false, 0));
        assertEquals(List.of(), view("p2", false, 1));
        assertEquals(List.of("link-forwarded"), view("p3", false, 2));
        assertEquals(List.of("access-after-expiry", "link-forwarded", "unusual-volume"), view("p1", true, 3));
    }

    @Test
    void manyOtpRequestsAreBlocked() {
        for (int i = 0; i < 3; i++) {
            assertEquals(List.of(), act(PhrDetector.AccountAction.OTP_REQUEST, i));
        }
        assertEquals(List.of("otp-velocity"), act(PhrDetector.AccountAction.OTP_REQUEST, 3));
    }

    @Test
    void anExportSoonAfterANewDeviceNeedsStepUp() {
        act(PhrDetector.AccountAction.NEW_DEVICE, 0);

        assertEquals(List.of("possible-takeover"), act(PhrDetector.AccountAction.EXPORT, 30));
        assertEquals(List.of(), act(PhrDetector.AccountAction.EXPORT, 120));
    }

    @Test
    void oddFamilyProfileActivityIsHeldForReview() {
        assertEquals(List.of("unverified-guardian"), delegate("k1", false, 0));
        assertEquals(List.of(), delegate("k2", true, 1));
        assertEquals(List.of("many-proxies", "rapid-delegation"), delegate("k3", true, 2));
        assertEquals(List.of("many-proxies"), delegate("k3", true, 60));
    }
}
