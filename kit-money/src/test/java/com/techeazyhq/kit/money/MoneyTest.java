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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void anAmountIsExactAtTheCurrencysDecimals() {
        assertEquals("12.50", Money.of("12.5", "INR").toPlainString());
        assertEquals("12.00", Money.of("12", "INR").toPlainString());
        assertEquals(Money.of("1.10", "INR"), Money.of("1.1", "INR"));
        assertThrows(IllegalArgumentException.class, () -> Money.of("0.001", "INR"), "no silent rounding");
        assertEquals("1.10", Money.of("1.100", "INR").toPlainString(), "trailing zeros are not decimals");
        assertEquals("100", Money.of("100", "JPY").toPlainString(), "yen have none");
    }

    @Test
    void roundingIsHalfUpAndOnlyWhereTheCallerAsksForIt() {
        assertEquals("0.01", Money.rounded(new BigDecimal("0.005"), "INR").toPlainString());
        assertEquals("0.00", Money.rounded(new BigDecimal("0.0049999"), "INR").toPlainString());
        assertEquals("-0.01", Money.rounded(new BigDecimal("-0.005"), "INR").toPlainString(), "half up is away from zero");
        assertEquals("2.35", Money.rounded(new BigDecimal("2.345"), "INR").toPlainString());
    }

    @Test
    void currenciesDoNotMix() {
        assertThrows(IllegalArgumentException.class, () -> Money.of("1", "INR").plus(Money.of("1", "USD")));
        assertThrows(IllegalArgumentException.class, () -> Money.of("1", "INR").minus(Money.of("1", "USD")));
        assertThrows(IllegalArgumentException.class, () -> Money.of("1", "INR").compareTo(Money.of("1", "USD")));
        assertThrows(IllegalArgumentException.class, () -> Money.of("1", "RUPEE"));
        assertThrows(NullPointerException.class, () -> Money.of("1", null));
    }

    @Test
    void sumsDifferencesAndMultiples() {
        assertEquals(Money.of("3.75", "INR"), Money.of("1.25", "INR").plus(Money.of("2.50", "INR")));
        assertEquals(Money.of("-1.25", "INR"), Money.of("1.25", "INR").minus(Money.of("2.50", "INR")));
        assertEquals(Money.of("3.75", "INR"), Money.of("1.25", "INR").times(3));
        assertTrue(Money.zero("INR").isZero());
        assertTrue(Money.of("1", "INR").compareTo(Money.of("2", "INR")) < 0);
    }

    @Test
    void aPercentageIsRoundedOnceHalfUp() {
        assertEquals(Money.of("18.00", "INR"), Money.of("100", "INR").percent(new BigDecimal("18")));
        assertEquals(Money.of("0.09", "INR"), Money.of("0.50", "INR").percent(new BigDecimal("18")), "0.09 exactly");
        assertEquals(Money.of("0.01", "INR"), Money.of("0.05", "INR").percent(new BigDecimal("10")), "0.005 up");
        assertEquals(Money.of("0.01", "INR"), Money.of("0.01", "INR").percent(new BigDecimal("50")), "0.005 up");
    }
}
