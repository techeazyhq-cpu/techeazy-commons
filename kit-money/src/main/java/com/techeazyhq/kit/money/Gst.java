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

import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Goods and Services Tax on a taxable value, as the Indian GST laws split it: a supply inside the supplier's state carries CGST and SGST
 * (each half the rate), a supply to another state carries IGST (the whole rate). The place of supply, not the recipient's office, decides
 * it. Every part is rounded half up to paise on its own, so the invoice shows what it adds up to. Only the calculation is here: which rate
 * and which place apply is the caller's to establish.
 */
public final class Gst {

    private static final Pattern STATE_CODE = Pattern.compile("0[1-9]|[12][0-9]|3[0-8]|97|99");
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private Gst() {
    }

    /** The tax on a taxable value: CGST and SGST for a supply inside the supplier's state, or IGST. The unused parts are zero. */
    public record Breakdown(Money cgst, Money sgst, Money igst) {

        /** All the tax together. */
        public Money total() {
            return cgst.plus(sgst).plus(igst);
        }
    }

    /** Whether {@code code} is a GST state code: two digits, 01 to 38, 97 (other territory) or 99 (centre). */
    public static boolean isStateCode(String code) {
        return code != null && STATE_CODE.matcher(code).matches();
    }

    /**
     * The tax on {@code taxable} at {@code ratePercent} (0 to 40) for a supplier in {@code supplierState} and a place of supply in
     * {@code placeOfSupplyState}, both GST state codes.
     */
    public static Breakdown calculate(Money taxable, BigDecimal ratePercent, String supplierState, String placeOfSupplyState) {
        Objects.requireNonNull(taxable, "taxable");
        Objects.requireNonNull(ratePercent, "ratePercent");
        if (ratePercent.signum() < 0 || ratePercent.compareTo(BigDecimal.valueOf(40)) > 0) {
            throw new IllegalArgumentException("The rate is a percentage from 0 to 40");
        }
        if (taxable.signum() < 0) {
            throw new IllegalArgumentException("The taxable value is not negative");
        }
        if (!isStateCode(supplierState) || !isStateCode(placeOfSupplyState)) {
            throw new IllegalArgumentException("A state is a GST state code, as 29");
        }
        Money zero = Money.zero(taxable.currency());
        if (supplierState.equals(placeOfSupplyState)) {
            Money half = taxable.percent(ratePercent.divide(TWO));
            return new Breakdown(half, half, zero);
        }
        return new Breakdown(zero, zero, taxable.percent(ratePercent));
    }
}
