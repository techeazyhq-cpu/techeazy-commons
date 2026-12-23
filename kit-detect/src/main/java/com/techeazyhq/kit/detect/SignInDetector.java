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
import java.util.Objects;

/**
 * AD-01: impossible travel (two successful sign-ins too far apart to have travelled between) and credential stuffing (many failures in a
 * short time); AD-03: one session used from two devices (a replayed token). State is in memory, per actor; events are given in time order.
 */
public final class SignInDetector {

    /** The thresholds; {@link #standard()} is a starting point to tune from the false-positive rate. */
    public record Thresholds(double maxKmPerHour, double minKm, int failures, Duration window) {

        public Thresholds {
            if (maxKmPerHour <= 0 || minKm < 0 || failures < 1 || window.isNegative() || window.isZero()) {
                throw new IllegalArgumentException("thresholds are positive");
            }
        }

        public static Thresholds standard() {
            return new Thresholds(900, 100, 5, Duration.ofMinutes(5));
        }
    }

    private final Thresholds limits;
    private final Map<String, SignIn> lastSuccess = new HashMap<>();
    private final Map<String, Deque<Instant>> failures = new HashMap<>();
    private final Map<String, String> sessionDevice = new HashMap<>();

    public SignInDetector(Thresholds limits) {
        this.limits = Objects.requireNonNull(limits, "limits");
    }

    public synchronized List<Finding> observe(SignIn e) {
        List<Finding> found = new ArrayList<>();
        String actor = e.tenantRef() + "|" + e.actorRef();
        if (!e.success()) {
            Deque<Instant> recent = failures.computeIfAbsent(actor, k -> new ArrayDeque<>());
            recent.addLast(e.at());
            while (!recent.isEmpty() && recent.peekFirst().isBefore(e.at().minus(limits.window()))) {
                recent.removeFirst();
            }
            if (recent.size() == limits.failures()) { // once, when the line is crossed
                found.add(finding("AD-01", "credential-stuffing", e, Finding.Advice.STEP_UP));
            }
            return found;
        }
        SignIn before = lastSuccess.put(actor, e);
        if (before != null) {
            double km = km(before, e);
            double hours = Math.max(Duration.between(before.at(), e.at()).toSeconds(), 1) / 3600.0;
            if (km >= limits.minKm() && km / hours > limits.maxKmPerHour()) {
                found.add(finding("AD-01", "impossible-travel", e, Finding.Advice.STEP_UP));
            }
        }
        if (e.sessionRef() != null) {
            String device = sessionDevice.putIfAbsent(e.tenantRef() + "|" + e.sessionRef(), e.deviceRef());
            if (device != null && !device.equals(e.deviceRef())) {
                found.add(finding("AD-03", "session-on-another-device", e, Finding.Advice.REVOKE_SESSION));
            }
        }
        return found;
    }

    private static Finding finding(String detector, String reason, SignIn e, Finding.Advice advice) {
        return new Finding(detector, reason, e.tenantRef(), e.actorRef(), advice, e.at());
    }

    private static double km(SignIn a, SignIn b) {
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLon = Math.toRadians(b.lon() - a.lon());
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a.lat())) * Math.cos(Math.toRadians(b.lat())) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * 6371 * Math.asin(Math.sqrt(h));
    }
}
