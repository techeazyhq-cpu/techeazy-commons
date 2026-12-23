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

package com.techeazyhq.kit.alert;

import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * What a detector saw: codes and ids only, never a name or a value. {@code subjectRef} is who or what it is about (an actor, a patient
 * reference, a service); signals with the same detector, tenant and subject are one matter.
 */
public record Signal(String detector, String tenantRef, String subjectRef, Severity severity, Instant at) {

    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:-]{0,127}");

    public Signal {
        for (String code : new String[] {detector, tenantRef, subjectRef}) {
            if (code == null || !CODE.matcher(code).matches()) {
                throw new IllegalArgumentException("a signal is made of codes and ids");
            }
        }
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(at, "at");
    }

    String key() {
        return detector + "|" + tenantRef + "|" + subjectRef;
    }
}
