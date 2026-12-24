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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * AD-35: a site's edge node drifting from the cloud. A check compares a digest per stream on both sides, the edge clock with the
 * cloud's, and how long the edge was away. Findings name the stream, never its content.
 */
public final class EdgeSyncDetector {

    public record Limits(Duration clockSkew, Duration offline) {
    }

    /** What the edge reported when it came to sync; {@code edgeClock} and {@code at} are read at the same moment. */
    public record SyncReport(String tenantRef, String edgeRef, Instant edgeClock, Instant at, Instant lastSyncAt,
            Map<String, String> edgeDigests, Map<String, String> cloudDigests) {
    }

    private final Limits limits;

    public EdgeSyncDetector(Limits limits) {
        this.limits = limits;
    }

    public List<Finding> check(SyncReport report) {
        List<Finding> found = new ArrayList<>();
        TreeSet<String> streams = new TreeSet<>(report.edgeDigests().keySet());
        streams.addAll(report.cloudDigests().keySet());
        for (String stream : streams) {
            if (!Objects.equals(report.edgeDigests().get(stream), report.cloudDigests().get(stream))) {
                found.add(finding("divergence:" + stream, report));
            }
        }
        if (Duration.between(report.edgeClock(), report.at()).abs().compareTo(limits.clockSkew()) > 0) {
            found.add(finding("clock-skew", report));
        }
        if (Duration.between(report.lastSyncAt(), report.at()).compareTo(limits.offline()) > 0) {
            found.add(finding("offline-too-long", report));
        }
        return found;
    }

    private static Finding finding(String reason, SyncReport r) {
        return new Finding("AD-35", reason, r.tenantRef(), r.edgeRef(), Finding.Advice.ALERT, r.at());
    }
}
