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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class GstTest {

    private static final BigDecimal EIGHTEEN = new BigDecimal("18");

    @Test
    void aSupplyInsideTheSuppliersStateCarriesCgstAndSgstEachHalfTheRate() {
        Gst.Breakdown b = Gst.calculate(Money.of("1000.00", "INR"), EIGHTEEN, "29", "29");
        assertEquals(Money.of("90.00", "INR"), b.cgst());
        assertEquals(Money.of("90.00", "INR"), b.sgst());
        assertTrue(b.igst().isZero());
        assertEquals(Money.of("180.00", "INR"), b.total());
    }

    @Test
    void aSupplyToAnotherStateCarriesIgstAtTheWholeRate() {
        Gst.Breakdown b = Gst.calculate(Money.of("1000.00", "INR"), EIGHTEEN, "29", "27");
        assertTrue(b.cgst().isZero());
        assertTrue(b.sgst().isZero());
        assertEquals(Money.of("180.00", "INR"), b.igst());
        assertEquals(Money.of("180.00", "INR"), b.total());
    }

    @Test
    void eachPartIsRoundedHalfUpOnItsOwn() {
        // 0.50 at 18%: IGST 0.09; CGST and SGST each 0.045, which is 0.05 half up, so 0.10 in all
        assertEquals(Money.of("0.09", "INR"), Gst.calculate(Money.of("0.50", "INR"), EIGHTEEN, "29", "27").igst());
        Gst.Breakdown intra = Gst.calculate(Money.of("0.50", "INR"), EIGHTEEN, "29", "29");
        assertEquals(Money.of("0.05", "INR"), intra.cgst());
        assertEquals(Money.of("0.10", "INR"), intra.total());
    }

    @Test
    void aZeroValueOrZeroRateIsNoTax() {
        assertTrue(Gst.calculate(Money.zero("INR"), EIGHTEEN, "29", "29").total().isZero());
        assertTrue(Gst.calculate(Money.of("100", "INR"), BigDecimal.ZERO, "29", "27").total().isZero());
    }

    @Test
    void badInputIsRefused() {
        Money m = Money.of("100", "INR");
        assertThrows(IllegalArgumentException.class, () -> Gst.calculate(m, new BigDecimal("-1"), "29", "29"));
        assertThrows(IllegalArgumentException.class, () -> Gst.calculate(m, new BigDecimal("41"), "29", "29"));
        assertThrows(IllegalArgumentException.class, () -> Gst.calculate(Money.of("-1", "INR"), EIGHTEEN, "29", "29"));
        assertThrows(IllegalArgumentException.class, () -> Gst.calculate(m, EIGHTEEN, "00", "29"));
        assertThrows(IllegalArgumentException.class, () -> Gst.calculate(m, EIGHTEEN, "29", "KA"));
        assertThrows(IllegalArgumentException.class, () -> Gst.calculate(m, EIGHTEEN, "29", null));
    }

    @Test
    void stateCodes() {
        for (String ok : new String[] {"01", "09", "10", "29", "37", "38", "97", "99"}) {
            assertTrue(Gst.isStateCode(ok), ok);
        }
        for (String bad : new String[] {"00", "39", "40", "96", "98", "1", "029", "KA", "", null}) {
            assertFalse(Gst.isStateCode(bad), String.valueOf(bad));
        }
    }

    @Test
    void aGstinIsCheckedForShapeStateAndCheckCharacter() {
        String first14 = "27AAPFU0939F1Z";
        String valid = first14 + Gstin.checkCharacter(first14);
        assertEquals("27AAPFU0939F1ZV", valid, "the widely quoted example GSTIN");
        assertTrue(Gstin.isValid(valid));
        assertEquals("27", Gstin.stateCode(valid));
        assertFalse(Gstin.isValid("27AAPFU0939F1ZX"), "wrong check character");
        assertFalse(Gstin.isValid("27AAPFU0939F1Z"), "too short");
        assertFalse(Gstin.isValid("27aapfu0939f1zv"), "lower case");
        assertFalse(Gstin.isValid("00AAPFU0939F1Z" + Gstin.checkCharacter("00AAPFU0939F1Z")), "no such state");
        assertFalse(Gstin.isValid(null));
        assertThrows(IllegalArgumentException.class, () -> Gstin.stateCode("nonsense"));
    }
}
