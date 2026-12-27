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

package com.techeazyhq.kit.detect.web;

import com.techeazyhq.kit.detect.Finding;
import java.time.Instant;
import java.util.Optional;

/** A rule asked before a request is served. A finding refuses the request, so a rule answers from memory and quickly. */
public interface InlineRule {

    /** A request as a rule sees it: who, what and when, in ids. */
    record Request(String tenantRef, String clientRef, String method, String path, Instant at) {
    }

    /** Empty to let the request through. */
    Optional<Finding> check(Request request);
}
