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
import java.util.function.Function;

/**
 * Patient-app detectors: AD-36 share-link misuse, AD-37 OTP abuse and account takeover, AD-38 abnormal family-profile activity. It
 * advises; the app revokes, steps up or holds. Events arrive in the order they happened; the windows are in memory.
 */
public final class PhrDetector {

    /** The most of each within one window; {@code takeover} is how soon after a new device or SIM an export or share is suspect. */
    public record Limits(Duration window, int shareViews, int sharePlaces, int otpRequests, Duration takeover, int proxies,
            int delegations) {
    }

    /** One opening of a share link. {@code placeRef} is a coarse location code, never an address. */
    public record ShareView(String tenantRef, String shareRef, String placeRef, boolean expired, Instant at) {
    }

    public enum AccountAction {
        OTP_REQUEST, NEW_DEVICE, SIM_CHANGE, EXPORT, SHARE
    }

    public record AccountEvent(String tenantRef, String accountRef, AccountAction action, Instant at) {
    }

    /** A guardian being given access to another person's profile; {@code verified} says the relationship was checked. */
    public record Delegation(String tenantRef, String guardianRef, String subjectRef, boolean verified, Instant at) {
    }

    private final Limits limits;
    private final Map<String, Deque<ShareView>> views = new HashMap<>();
    private final Map<String, Deque<AccountEvent>> account = new HashMap<>();
    private final Map<String, Deque<Delegation>> delegations = new HashMap<>();
    private final Map<String, java.util.Set<String>> proxies = new HashMap<>();

    public PhrDetector(Limits limits) {
        this.limits = limits;
    }

    public synchronized List<Finding> observe(ShareView view) {
        Deque<ShareView> seen = window(views, view.tenantRef() + "|" + view.shareRef(), view, ShareView::at, limits.window());
        List<Finding> found = new ArrayList<>();
        if (view.expired()) {
            found.add(new Finding("AD-36", "access-after-expiry", view.tenantRef(), view.shareRef(), Finding.Advice.BLOCK, view.at()));
        }
        if (seen.stream().map(ShareView::placeRef).distinct().count() > limits.sharePlaces()) {
            found.add(new Finding("AD-36", "link-forwarded", view.tenantRef(), view.shareRef(), Finding.Advice.BLOCK, view.at()));
        }
        if (seen.size() > limits.shareViews()) {
            found.add(new Finding("AD-36", "unusual-volume", view.tenantRef(), view.shareRef(), Finding.Advice.ALERT, view.at()));
        }
        return found;
    }

    public synchronized List<Finding> observe(AccountEvent event) {
        Duration keep = limits.window().compareTo(limits.takeover()) > 0 ? limits.window() : limits.takeover();
        Deque<AccountEvent> seen = window(account, event.tenantRef() + "|" + event.accountRef(), event, AccountEvent::at, keep);
        List<Finding> found = new ArrayList<>();
        if (event.action() == AccountAction.OTP_REQUEST && seen.stream().filter(e -> e.action() == AccountAction.OTP_REQUEST
                && !e.at().isBefore(event.at().minus(limits.window()))).count() > limits.otpRequests()) {
            found.add(new Finding("AD-37", "otp-velocity", event.tenantRef(), event.accountRef(), Finding.Advice.BLOCK, event.at()));
        }
        if ((event.action() == AccountAction.EXPORT || event.action() == AccountAction.SHARE)
                && seen.stream().anyMatch(e -> (e.action() == AccountAction.NEW_DEVICE || e.action() == AccountAction.SIM_CHANGE)
                        && !e.at().isBefore(event.at().minus(limits.takeover())))) {
            found.add(new Finding("AD-37", "possible-takeover", event.tenantRef(), event.accountRef(), Finding.Advice.STEP_UP,
                    event.at()));
        }
        return found;
    }

    public synchronized List<Finding> observe(Delegation delegation) {
        String guardian = delegation.tenantRef() + "|" + delegation.guardianRef();
        Deque<Delegation> recent = window(delegations, guardian, delegation, Delegation::at, limits.window());
        java.util.Set<String> held = proxies.computeIfAbsent(guardian, k -> new java.util.HashSet<>());
        held.add(delegation.subjectRef());
        List<String> reasons = new ArrayList<>();
        if (!delegation.verified()) {
            reasons.add("unverified-guardian");
        }
        if (held.size() > limits.proxies()) {
            reasons.add("many-proxies");
        }
        if (recent.size() > limits.delegations()) {
            reasons.add("rapid-delegation");
        }
        return reasons.stream().map(reason -> new Finding("AD-38", reason, delegation.tenantRef(), delegation.guardianRef(),
                Finding.Advice.ALERT, delegation.at())).toList();
    }

    private static <E> Deque<E> window(Map<String, Deque<E>> all, String key, E event, Function<E, Instant> at, Duration window) {
        Deque<E> seen = all.computeIfAbsent(key, k -> new ArrayDeque<>());
        Instant from = at.apply(event).minus(window);
        while (!seen.isEmpty() && at.apply(seen.peekFirst()).isBefore(from)) {
            seen.removeFirst();
        }
        seen.addLast(event);
        return seen;
    }
}
