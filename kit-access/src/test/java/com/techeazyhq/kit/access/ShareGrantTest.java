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

package com.techeazyhq.kit.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShareGrantTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final String SECRET = "s".repeat(24);

    private final ShareGrant grant = new ShareGrant("sh1", "p1", Set.of("report-1"), SECRET, Duration.ofDays(1), NOW);

    @Test
    void anExpiredOrRevokedLinkRefusesAccessAndEveryAttemptIsLogged() {
        assertEquals(ShareGrant.Answer.ALLOWED, grant.open(SECRET, "report-1", "v", NOW));
        assertEquals(ShareGrant.Answer.OUT_OF_SCOPE, grant.open(SECRET, "report-2", "v", NOW));
        assertEquals(ShareGrant.Answer.WRONG_SECRET, grant.open("x".repeat(24), "report-1", "v", NOW));
        assertEquals(ShareGrant.Answer.EXPIRED, grant.open(SECRET, "report-1", "v", NOW.plus(Duration.ofDays(1))));
        grant.revoke(NOW);
        assertEquals(ShareGrant.Answer.REVOKED, grant.open(SECRET, "report-1", "v", NOW));
        assertEquals(5, grant.log().size());
    }

    @Test
    void aShareIsBoundedAndItsSecretIsStrong() {
        assertThrows(IllegalArgumentException.class,
                () -> new ShareGrant("s", "p", Set.of("r"), SECRET, Duration.ofDays(31), NOW));
        assertThrows(IllegalArgumentException.class, () -> new ShareGrant("s", "p", Set.of("r"), "short", Duration.ofDays(1), NOW));
        assertThrows(IllegalArgumentException.class, () -> new ShareGrant("s", "p", Set.of(), SECRET, Duration.ofDays(1), NOW));
    }
}
