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

package com.techeazyhq.kit.deid;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * What is done to one field of a record on its way to analytics. A field with no rule is dropped (deny by default): nothing leaves that
 * somebody did not decide could leave. A rule answers the new value, or nothing when the value cannot be made safe (then the record is
 * not released).
 */
public sealed interface Rule {

    /** The value as it is released, or empty when it cannot be released safely. */
    Optional<String> apply(String value);

    /** Keeps the value: for a field that identifies nobody and is not a quasi-identifier (a diagnosis code, a result). */
    record Keep() implements Rule {
        @Override
        public Optional<String> apply(String value) {
            return Optional.ofNullable(value);
        }
    }

    /**
     * Replaces the value by a keyed hash: the same value gives the same token (records can be joined), and the token cannot be turned
     * back into the value without the key. The key is the analytics platform's own, never stored with the data.
     */
    record Pseudonymise(byte[] key, String purpose) implements Rule {

        public Pseudonymise {
            if (key == null || key.length < 32) {
                throw new IllegalArgumentException("a pseudonymisation key is at least 32 bytes");
            }
            Objects.requireNonNull(purpose, "purpose");
            key = key.clone();
        }

        @Override
        public Optional<String> apply(String value) {
            if (value == null) {
                return Optional.empty();
            }
            try {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(key, "HmacSHA256"));
                // the purpose keeps tokens made for one use from being joined with tokens made for another
                mac.update(purpose.getBytes(StandardCharsets.UTF_8));
                mac.update((byte) 0);
                return Optional.of(HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)), 0, 16));
            } catch (java.security.GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** An age in years, as a band of {@code width} years, with everyone from {@code topCode} up in one band (the very old are rare). */
    record AgeBand(int width, int topCode) implements Rule {

        public AgeBand {
            if (width < 1 || topCode < width) {
                throw new IllegalArgumentException("a band is at least a year and the top code is above it");
            }
        }

        @Override
        public Optional<String> apply(String value) {
            try {
                int age = Integer.parseInt(value.strip());
                if (age < 0 || age > 150) {
                    return Optional.empty();
                }
                if (age >= topCode) {
                    return Optional.of(topCode + "+");
                }
                int low = age / width * width;
                return Optional.of(low + "-" + (low + width - 1));
            } catch (NumberFormatException | NullPointerException e) {
                return Optional.empty();
            }
        }
    }

    /** An ISO date as its year, or its year and month. */
    record DatePart(boolean monthToo) implements Rule {
        @Override
        public Optional<String> apply(String value) {
            try {
                LocalDate d = LocalDate.parse(value.strip());
                return Optional.of(monthToo ? String.format("%04d-%02d", d.getYear(), d.getMonthValue()) : String.format("%04d", d.getYear()));
            } catch (DateTimeParseException | NullPointerException e) {
                return Optional.empty();
            }
        }
    }

    /** A six-digit Indian PIN code as its first {@code digits} digits (3: the sorting district), the rest hidden. */
    record PinPrefix(int digits) implements Rule {

        public PinPrefix {
            if (digits < 1 || digits > 3) {
                throw new IllegalArgumentException("a PIN code is kept to 1 to 3 digits");
            }
        }

        @Override
        public Optional<String> apply(String value) {
            if (value == null || !value.strip().matches("[1-9][0-9]{5}")) {
                return Optional.empty();
            }
            return Optional.of(value.strip().substring(0, digits));
        }
    }
}
