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

/**
 * One read of a patient's record, in ids. {@code relationship} is whether the actor had a care relationship with the patient when they
 * read it; {@code breakGlass} is whether they read it by breaking the glass, and {@code justification} the code they gave for it.
 */
public record RecordAccess(String tenantRef, String actorRef, String patientRef, boolean ownRecord, boolean relationship,
        boolean breakGlass, String justification, Instant at) {
}
