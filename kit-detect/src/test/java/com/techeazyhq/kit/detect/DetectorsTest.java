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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DetectorsTest {

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");

    private final SignInDetector signIns = new SignInDetector(SignInDetector.Thresholds.standard());

    private static SignIn at(boolean ok, long seconds, double lat, double lon, String device, String session) {
        return new SignIn("tenant-a", "actor-1", ok, T0.plusSeconds(seconds), lat, lon, device, session);
    }

    private static List<String> reasons(List<Finding> found) {
        return found.stream().map(Finding::reason).toList();
    }

    @Test
    void twoPlacesTooFarApartForTheTimeAreImpossibleTravel() {
        signIns.observe(at(true, 0, 13.0, 77.6, "d1", null)); // Bengaluru
        assertEquals(List.of("impossible-travel"), reasons(signIns.observe(at(true, 600, 28.6, 77.2, "d2", null)))); // Delhi
    }

    @Test
    void aFlightThatCouldHaveBeenTakenAndASmallMoveAreNot() {
        signIns.observe(at(true, 0, 13.0, 77.6, "d1", null));
        assertTrue(signIns.observe(at(true, 4 * 3600, 28.6, 77.2, "d1", null)).isEmpty());
        assertTrue(signIns.observe(at(true, 4 * 3600 + 10, 28.7, 77.3, "d1", null)).isEmpty());
    }

    @Test
    void manyFailuresInAShortTimeAreReportedOnceButSpreadOutOnesAreNot() {
        for (int i = 0; i < 4; i++) {
            assertTrue(signIns.observe(at(false, i, 13, 77, "d1", null)).isEmpty());
        }
        assertEquals(List.of("credential-stuffing"), reasons(signIns.observe(at(false, 4, 13, 77, "d1", null))));
        assertTrue(signIns.observe(at(false, 5, 13, 77, "d1", null)).isEmpty());
        for (int i = 0; i < 8; i++) {
            assertTrue(signIns.observe(at(false, 1000 + i * 400, 13, 77, "d1", null)).isEmpty());
        }
    }

    @Test
    void aSessionSeenOnASecondDeviceAsksForItToBeRevoked() {
        signIns.observe(at(true, 0, 13, 77, "d1", "s1"));
        List<Finding> found = signIns.observe(at(true, 30, 13, 77, "d2", "s1"));
        assertEquals("AD-03", found.get(0).detector());
        assertEquals(Finding.Advice.REVOKE_SESSION, found.get(0).advice());
    }

    @Test
    void aPrivilegedRoleGrantedToSelfOrOutsideTheProcessIsFound() {
        RoleChangeDetector roles = new RoleChangeDetector(Set.of("platform_admin"));

        assertEquals(List.of("granted-to-self", "outside-change-process"),
                reasons(roles.observe(new RoleChange("t", "u1", "u1", "platform_admin", true, null, T0))));
        assertTrue(roles.observe(new RoleChange("t", "u1", "u2", "platform_admin", true, "CHG-1", T0)).isEmpty());
        assertTrue(roles.observe(new RoleChange("t", "u1", "u1", "platform_admin", false, null, T0)).isEmpty());
        assertTrue(roles.observe(new RoleChange("t", "u1", "u1", "front_desk", true, null, T0)).isEmpty());
    }
}
