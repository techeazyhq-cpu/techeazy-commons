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

package com.techeazyhq.kit.procure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.techeazyhq.kit.procure.ThreeWayMatch.Line;
import com.techeazyhq.kit.procure.ThreeWayMatch.Mismatch;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ThreeWayMatchTest {

    private final ThreeWayMatch match = new ThreeWayMatch(new BigDecimal("0.01"));

    private static Line line(String code, String quantity, String price) {
        return new Line(code, new BigDecimal(quantity), price == null ? null : new BigDecimal(price));
    }

    private static List<Mismatch> mismatches(ThreeWayMatch.Result r) {
        return r.flags().stream().map(ThreeWayMatch.Flag::mismatch).toList();
    }

    @Test
    void whatWasOrderedArrivedAndBilledAlikeMatches() {
        ThreeWayMatch.Result r = match.match(List.of(line("A", "100", "2.00")), List.of(line("A", "60", null), line("A", "40", null)),
                List.of(line("A", "100.0", "2.01")));
        assertTrue(r.matched());
    }

    @Test
    void aBillForMoreThanArrivedOrAtAnotherPriceIsNotPayable() {
        ThreeWayMatch.Result r = match.match(List.of(line("A", "100", "2.00")), List.of(line("A", "90", null)),
                List.of(line("A", "100", "2.50")));
        assertEquals(List.of(Mismatch.SHORT_DELIVERED, Mismatch.BILLED_NOT_RECEIVED, Mismatch.PRICE_DIFFERS), mismatches(r));
        assertFalse(r.payable());
    }

    @Test
    void aShortDeliveryBilledAsDeliveredIsFlaggedButPayable() {
        ThreeWayMatch.Result r = match.match(List.of(line("A", "100", "2.00")), List.of(line("A", "90", null)),
                List.of(line("A", "90", "2.00")));
        assertEquals(List.of(Mismatch.SHORT_DELIVERED), mismatches(r));
        assertTrue(r.payable());
    }

    @Test
    void anythingNeverOrderedIsFlagged() {
        ThreeWayMatch.Result r = match.match(List.of(line("A", "1", "2")), List.of(line("A", "1", null), line("B", "1", null)),
                List.of(line("A", "1", "2"), line("B", "1", "9")));
        assertEquals(List.of(Mismatch.NOT_ORDERED), mismatches(r));
        assertFalse(r.payable());
    }

    @Test
    void emptyOrNegativeLinesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> line("A", "0", null));
        assertThrows(IllegalArgumentException.class, () -> line("A", "1", "-1"));
    }
}
