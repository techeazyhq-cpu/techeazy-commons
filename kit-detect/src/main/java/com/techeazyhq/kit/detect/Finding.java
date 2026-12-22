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

import java.time.Instant;

/** What a detector found: its code, who, how bad, and the action it advises. Codes and ids only. */
public record Finding(String detector, String reason, String tenantRef, String subjectRef, Advice advice, Instant at) {

    /** What the finding asks of the platform; the platform decides whether to do it. */
    public enum Advice {
        ALERT, STEP_UP, BLOCK, REVOKE_SESSION
    }
}
