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

package com.techeazyhq.kit.refund;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One refund of one payment. {@code key} is the caller's idempotency key: the same refund asked again carries the same key. Money is in
 * minor units (paise).
 */
public record Refund(String key, String paymentRef, long amountMinor, Status status, String providerRef) {

    public enum Status {
        /** Recorded; the provider has not been asked, or was never reached. */
        REQUESTED,
        /** The provider may or may not have done it; only reconciliation settles it. */
        UNKNOWN,
        SUCCEEDED,
        FAILED
    }

    private static final Pattern REFERENCE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:-]{0,127}");

    public Refund {
        Objects.requireNonNull(status, "status");
        if (key == null || !REFERENCE.matcher(key).matches() || paymentRef == null || !REFERENCE.matcher(paymentRef).matches()) {
            throw new IllegalArgumentException("a refund is named by references");
        }
        if (amountMinor <= 0) {
            throw new IllegalArgumentException("a refund is of a positive amount");
        }
    }

    Refund with(Status next, String provider) {
        return new Refund(key, paymentRef, amountMinor, next, provider);
    }
}
