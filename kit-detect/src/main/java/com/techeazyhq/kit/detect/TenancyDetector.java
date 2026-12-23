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

import com.techeazyhq.kit.alert.Severity;
import com.techeazyhq.kit.alert.Signal;
import java.time.Instant;
import java.util.Optional;

/**
 * AD-07: any attempt by one tenant at another tenant's resource is a P1 incident, whether or not it was refused. The signal is about the
 * actor in the actor's own tenant; it names no resource of the other.
 */
public final class TenancyDetector {

    public Optional<Signal> observe(String actorTenantRef, String actorRef, String resourceTenantRef, Instant at) {
        if (actorTenantRef.equals(resourceTenantRef)) {
            return Optional.empty();
        }
        return Optional.of(new Signal("AD-07", actorTenantRef, actorRef, Severity.P1, at));
    }
}
