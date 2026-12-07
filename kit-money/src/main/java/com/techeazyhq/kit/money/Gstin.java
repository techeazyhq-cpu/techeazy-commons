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


package com.techeazyhq.kit.money;

import java.util.regex.Pattern;

/**
 * The 15-character GST identification number of a registered person: the state code, the PAN of the holder, an entity number, a Z and a
 * check character. {@link #isValid} checks the shape, the state code and the check character, so a mistyped number is found before it is
 * printed on an invoice. It cannot say that the number is registered.
 */
public final class Gstin {

    private static final Pattern SHAPE = Pattern.compile("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]");
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private Gstin() {
    }

    public static boolean isValid(String gstin) {
        return gstin != null && SHAPE.matcher(gstin).matches() && Gst.isStateCode(gstin.substring(0, 2))
                && gstin.charAt(14) == checkCharacter(gstin.substring(0, 14));
    }

    /** The state code a valid GSTIN begins with. */
    public static String stateCode(String gstin) {
        if (!isValid(gstin)) {
            throw new IllegalArgumentException("Not a valid GSTIN");
        }
        return gstin.substring(0, 2);
    }

    /** The check character of the first 14 characters: weights 1 and 2 in turn, each product's base-36 digits added, taken from 36. */
    static char checkCharacter(String first14) {
        int sum = 0;
        for (int i = 0; i < 14; i++) {
            int product = ALPHABET.indexOf(first14.charAt(i)) * (i % 2 == 0 ? 1 : 2);
            sum += product / 36 + product % 36;
        }
        return ALPHABET.charAt((36 - sum % 36) % 36);
    }
}
