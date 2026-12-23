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
import java.util.Objects;

/**
 * One authentication attempt. {@code lat} and {@code lon} are the coarse place of the network it came from; {@code deviceRef} and
 * {@code sessionRef} are opaque ids.
 */
public record SignIn(String tenantRef, String actorRef, boolean success, Instant at, double lat, double lon, String deviceRef,
        String sessionRef) {

    public SignIn {
        Objects.requireNonNull(tenantRef, "tenantRef");
        Objects.requireNonNull(actorRef, "actorRef");
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(deviceRef, "deviceRef");
        if (Math.abs(lat) > 90 || Math.abs(lon) > 180) {
            throw new IllegalArgumentException("not a place");
        }
    }
}
