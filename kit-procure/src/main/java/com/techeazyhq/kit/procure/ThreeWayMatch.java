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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Matches what was ordered, what arrived and what the supplier billed, product by product. Every difference is flagged, so an invoice
 * is paid only when there is none, or when someone has looked at each. Several lines of one product are added up; several receipts and
 * invoices against one order are given together.
 */
public final class ThreeWayMatch {

    /** A line of a document: a product, how many, and the price of one (null on a goods receipt, which has no price). */
    public record Line(String productCode, BigDecimal quantity, BigDecimal unitPrice) {
        public Line {
            Objects.requireNonNull(productCode, "productCode");
            if (quantity == null || quantity.signum() <= 0 || unitPrice != null && unitPrice.signum() < 0) {
                throw new IllegalArgumentException("a line has a positive quantity and no negative price");
            }
        }
    }

    public enum Mismatch {
        /** Received or billed, but never ordered. */
        NOT_ORDERED,
        /** More arrived than was ordered. */
        OVER_DELIVERED,
        /** Less arrived than was ordered; the rest is still due. */
        SHORT_DELIVERED,
        /** More is billed than arrived. */
        BILLED_NOT_RECEIVED,
        /** Arrived and not yet billed. */
        RECEIVED_NOT_BILLED,
        /** A billed price differs from the ordered price by more than the tolerance. */
        PRICE_DIFFERS
    }

    public record Flag(String productCode, Mismatch mismatch) {
    }

    public record Result(List<Flag> flags) {
        public boolean matched() {
            return flags.isEmpty();
        }

        /** Whether the invoice may be paid as it stands: nothing is billed that did not arrive, at a price or for a product not agreed. */
        public boolean payable() {
            return flags.stream().allMatch(f -> f.mismatch() == Mismatch.SHORT_DELIVERED || f.mismatch() == Mismatch.RECEIVED_NOT_BILLED);
        }
    }

    private final BigDecimal priceTolerance;

    /** {@code priceTolerance} is the fraction a billed price may differ from the ordered one, such as 0.01 for one percent. */
    public ThreeWayMatch(BigDecimal priceTolerance) {
        if (priceTolerance == null || priceTolerance.signum() < 0) {
            throw new IllegalArgumentException("the tolerance is not negative");
        }
        this.priceTolerance = priceTolerance;
    }

    public Result match(List<Line> ordered, List<Line> received, List<Line> billed) {
        Map<String, BigDecimal> order = quantities(ordered);
        Map<String, BigDecimal> arrived = quantities(received);
        Map<String, BigDecimal> invoiced = quantities(billed);
        Set<String> products = new LinkedHashSet<>(order.keySet());
        products.addAll(arrived.keySet());
        products.addAll(invoiced.keySet());
        List<Flag> flags = new ArrayList<>();
        for (String product : products) {
            BigDecimal wanted = order.getOrDefault(product, BigDecimal.ZERO);
            BigDecimal got = arrived.getOrDefault(product, BigDecimal.ZERO);
            BigDecimal charged = invoiced.getOrDefault(product, BigDecimal.ZERO);
            if (wanted.signum() == 0) {
                flags.add(new Flag(product, Mismatch.NOT_ORDERED));
            } else if (got.compareTo(wanted) > 0) {
                flags.add(new Flag(product, Mismatch.OVER_DELIVERED));
            } else if (got.compareTo(wanted) < 0) {
                flags.add(new Flag(product, Mismatch.SHORT_DELIVERED));
            }
            if (charged.compareTo(got) > 0) {
                flags.add(new Flag(product, Mismatch.BILLED_NOT_RECEIVED));
            } else if (charged.compareTo(got) < 0) {
                flags.add(new Flag(product, Mismatch.RECEIVED_NOT_BILLED));
            }
            if (priceDiffers(product, ordered, billed)) {
                flags.add(new Flag(product, Mismatch.PRICE_DIFFERS));
            }
        }
        return new Result(List.copyOf(flags));
    }

    /** Whether any billed line of the product is priced outside the tolerance of every ordered line of it. */
    private boolean priceDiffers(String product, List<Line> ordered, List<Line> billed) {
        List<BigDecimal> agreed = ordered.stream().filter(l -> l.productCode().equals(product) && l.unitPrice() != null)
                .map(Line::unitPrice).toList();
        return !agreed.isEmpty() && billed.stream().filter(l -> l.productCode().equals(product) && l.unitPrice() != null)
                .anyMatch(l -> agreed.stream()
                        .noneMatch(p -> l.unitPrice().subtract(p).abs().compareTo(p.multiply(priceTolerance)) <= 0));
    }

    private static Map<String, BigDecimal> quantities(List<Line> lines) {
        Map<String, BigDecimal> total = new LinkedHashMap<>();
        lines.forEach(l -> total.merge(l.productCode(), l.quantity(), BigDecimal::add));
        return total;
    }
}
