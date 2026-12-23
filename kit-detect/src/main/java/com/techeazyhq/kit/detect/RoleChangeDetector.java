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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * AD-02: a privileged role granted outside the change process, or granted by someone to themselves. Revoking a role is not a finding.
 */
public final class RoleChangeDetector {

    private final Set<String> privileged;

    public RoleChangeDetector(Set<String> privilegedRoles) {
        this.privileged = Set.copyOf(privilegedRoles);
    }

    public List<Finding> observe(RoleChange c) {
        List<Finding> found = new ArrayList<>();
        if (!c.granted() || !privileged.contains(c.role())) {
            return found;
        }
        if (c.actorRef().equals(c.targetRef())) {
            found.add(new Finding("AD-02", "granted-to-self", c.tenantRef(), c.actorRef(), Finding.Advice.BLOCK, c.at()));
        }
        if (c.changeRef() == null || c.changeRef().isBlank()) {
            found.add(new Finding("AD-02", "outside-change-process", c.tenantRef(), c.actorRef(), Finding.Advice.ALERT, c.at()));
        }
        return found;
    }
}
