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
 * Health-exchange gateway detectors. AD-10: unsigned, stale or replayed callbacks, decrypt failures and abnormal fetch volume. AD-09: a
 * spike in the requests one information user sends. It advises; the adapter rejects or rate-limits. The windows are in memory.
 */
public final class AbdmDetector {

    /** {@code maxAge} is how far a callback's own time may be from arrival; a spike is over both the floor and factor x baseline. */
    public record Limits(Duration window, Duration maxAge, int decryptFailures, int fetches, int spikeFloor, double spikeFactor) {
    }

    /** A callback as it arrived: {@code sentAt} and {@code nonce} come from inside the signed part. */
    public record Callback(String tenantRef, String peerRef, String nonce, Instant sentAt, Instant at, boolean signatureValid,
            boolean decrypted) {
    }

    private record Seen(String nonce, Instant at) {
    }

    private final Limits limits;
    private final Map<String, Deque<Seen>> nonces = new HashMap<>();
    private final Map<String, Deque<Instant>> failures = new HashMap<>();
    private final Map<String, Deque<Instant>> fetches = new HashMap<>();
    private final Map<String, Deque<Instant>> requests = new HashMap<>();

    public AbdmDetector(Limits limits) {
        this.limits = limits;
    }

    public synchronized List<Finding> observe(Callback c) {
        if (!c.signatureValid()) {
            // an unsigned callback proves nothing about its sender: its nonce is not remembered, so it cannot poison a real one
            return List.of(finding("AD-10", "unsigned-callback", c.tenantRef(), c.peerRef(), Finding.Advice.BLOCK, c.at()));
        }
        List<Finding> found = new ArrayList<>();
        String peer = c.tenantRef() + "|" + c.peerRef();
        if (Duration.between(c.sentAt(), c.at()).abs().compareTo(limits.maxAge()) > 0) {
            found.add(finding("AD-10", "stale-callback", c.tenantRef(), c.peerRef(), Finding.Advice.BLOCK, c.at()));
        }
        Deque<Seen> seen = nonces.computeIfAbsent(peer, k -> new ArrayDeque<>());
        // a nonce is kept as long as its callback could still pass the age check
        Instant oldest = c.at().minus(limits.maxAge().multipliedBy(2));
        while (!seen.isEmpty() && seen.peekFirst().at().isBefore(oldest)) {
            seen.removeFirst();
        }
        if (seen.stream().anyMatch(s -> s.nonce().equals(c.nonce()))) {
            found.add(finding("AD-10", "replay", c.tenantRef(), c.peerRef(), Finding.Advice.BLOCK, c.at()));
        } else {
            seen.addLast(new Seen(c.nonce(), c.at()));
        }
        if (!c.decrypted() && count(failures, peer, c.at()) > limits.decryptFailures()) {
            found.add(finding("AD-10", "decrypt-failures", c.tenantRef(), c.peerRef(), Finding.Advice.ALERT, c.at()));
        }
        return found;
    }

    /** One record fetch from the exchange. */
    public synchronized List<Finding> fetched(String tenantRef, String peerRef, Instant at) {
        return count(fetches, tenantRef + "|" + peerRef, at) > limits.fetches()
                ? List.of(finding("AD-10", "abnormal-fetch-volume", tenantRef, peerRef, Finding.Advice.ALERT, at))
                : List.of();
    }

    /** One request from an information user; {@code baseline} is what it usually sends in a window. */
    public synchronized List<Finding> requested(String tenantRef, String userRef, double baseline, Instant at) {
        int now = count(requests, tenantRef + "|" + userRef, at);
        return now > limits.spikeFloor() && now > baseline * limits.spikeFactor()
                ? List.of(finding("AD-09", "request-spike", tenantRef, userRef, Finding.Advice.ALERT, at))
                : List.of();
    }

    private int count(Map<String, Deque<Instant>> all, String key, Instant at) {
        Deque<Instant> seen = all.computeIfAbsent(key, k -> new ArrayDeque<>());
        Instant from = at.minus(limits.window());
        while (!seen.isEmpty() && seen.peekFirst().isBefore(from)) {
            seen.removeFirst();
        }
        seen.addLast(at);
        return seen.size();
    }

    private static Finding finding(String detector, String reason, String tenant, String subject, Finding.Advice advice, Instant at) {
        return new Finding(detector, reason, tenant, subject, advice, at);
    }
}
