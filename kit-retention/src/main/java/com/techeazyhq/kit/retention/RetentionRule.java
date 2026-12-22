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

package com.techeazyhq.kit.retention;

import java.time.LocalDate;
import java.time.Period;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * How long one class of records is kept, from when, on what ground, and what happens at the end. The period is the law's or the
 * counsel's; the engine only applies it.
 *
 * @param period   kept this long after the anchor; at least a day
 * @param anchor   what the period counts from
 * @param basis    why it is kept this long: a code ({@code dpdpa-purpose-ended}, {@code gst-tax-records}, a statute reference)
 * @param disposal what is done when the period is over
 */
public record RetentionRule(RecordClass recordClass, Period period, Anchor anchor, String basis, Disposal disposal) {

    private static final Pattern BASIS = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:-]{0,63}");

    /** What the period counts from. */
    public enum Anchor {
        /** The record was created. */
        CREATED,
        /** The purpose it was kept for ended (a discharge, a closed account): the product says the date. */
        PURPOSE_ENDED
    }

    /** What happens when the period is over. */
    public enum Disposal {
        /** The record is erased by the erasure hooks, after the legal holds. */
        ERASE,
        /** A person decides: it is listed, never erased by the engine. */
        REVIEW
    }

    public RetentionRule {
        Objects.requireNonNull(recordClass, "recordClass");
        Objects.requireNonNull(period, "period");
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(disposal, "disposal");
        if (period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("a retention period is at least a day");
        }
        if (basis == null || !BASIS.matcher(basis).matches()) {
            throw new IllegalArgumentException("the basis is a code");
        }
    }

    /** The last day the record may be kept: the anchor and the period on. */
    public LocalDate expiresOn(LocalDate anchorDate) {
        return anchorDate.plus(period);
    }

    /** Whether a record anchored on {@code anchorDate} may no longer be kept on {@code today}. */
    public boolean isExpired(LocalDate anchorDate, LocalDate today) {
        return today.isAfter(expiresOn(anchorDate));
    }

    /** The latest anchor of a record that has expired on {@code today}: anchored on or before it. */
    public LocalDate latestExpiredAnchor(LocalDate today) {
        return today.minus(period).minusDays(1);
    }
}
