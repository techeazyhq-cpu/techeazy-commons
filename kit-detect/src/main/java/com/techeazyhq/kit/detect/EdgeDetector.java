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

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AD-06 enumeration and scraping, and AD-11 large outbound data, per client over a sliding window. It advises; the edge does the
 * throttling. Calls arrive in the order they happened; the window is in memory.
 */
public final class EdgeDetector {

    /** The most objects not found, distinct objects, records and bytes a client may reach in one window. */
    public record Limits(Duration window, int misses, int objects, long records, long bytes) {
    }

    private final Limits limits;
    private final Map<String, Deque<ApiCall>> recent = new HashMap<>();

    public EdgeDetector(Limits limits) {
        this.limits = limits;
    }

    public synchronized List<Finding> observe(ApiCall call) {
        Deque<ApiCall> seen = recent.computeIfAbsent(call.tenantRef() + "|" + call.clientRef(), k -> new ArrayDeque<>());
        Instant from = call.at().minus(limits.window());
        while (!seen.isEmpty() && seen.peekFirst().at().isBefore(from)) {
            seen.removeFirst();
        }
        seen.addLast(call);
        long misses = 0;
        long records = 0;
        long bytes = 0;
        for (ApiCall c : seen) {
            misses += c.found() ? 0 : 1;
            records += c.records();
            bytes += c.bytes();
        }
        List<Finding> found = new ArrayList<>();
        if (misses > limits.misses()) {
            found.add(finding("AD-06", "enumeration", call, Finding.Advice.BLOCK));
        }
        if (seen.stream().map(ApiCall::objectRef).distinct().count() > limits.objects()) {
            found.add(finding("AD-06", "scraping", call, Finding.Advice.BLOCK));
        }
        if (records > limits.records() || bytes > limits.bytes()) {
            found.add(finding("AD-11", "large-outbound-data", call, Finding.Advice.REVOKE_SESSION));
        }
        return found;
    }

    private static Finding finding(String detector, String reason, ApiCall c, Finding.Advice advice) {
        return new Finding(detector, reason, c.tenantRef(), c.clientRef(), advice, c.at());
    }
}
