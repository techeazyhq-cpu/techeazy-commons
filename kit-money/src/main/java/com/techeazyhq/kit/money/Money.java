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
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * An amount of money in one currency, always exact at the currency's own number of decimals (two for the rupee). Nothing is rounded behind
 * the caller's back: {@link #of} refuses an amount with more decimals than the currency has, and {@link #rounded} is the one place that
 * rounds, half up. Adding or subtracting two currencies is refused.
 */
public final class Money implements Comparable<Money> {

    private final BigDecimal amount;
    private final Currency currency;

    private Money(BigDecimal amount, Currency currency) {
        this.amount = amount;
        this.currency = currency;
    }

    /** {@code amount} in {@code currencyCode} (an ISO 4217 code), refused when it has more decimals than the currency. */
    public static Money of(BigDecimal amount, String currencyCode) {
        Currency currency = currency(currencyCode);
        Objects.requireNonNull(amount, "amount");
        if (amount.stripTrailingZeros().scale() > currency.getDefaultFractionDigits()) {
            throw new IllegalArgumentException("The amount has more decimals than " + currencyCode + " has; round it first");
        }
        return new Money(amount.setScale(currency.getDefaultFractionDigits(), RoundingMode.UNNECESSARY), currency);
    }

    /** {@code amount} written as text, such as {@code "12.50"}. */
    public static Money of(String amount, String currencyCode) {
        return of(new BigDecimal(amount), currencyCode);
    }

    /** {@code exact}, however many decimals it has, rounded half up to the currency's decimals: the one place money is rounded. */
    public static Money rounded(BigDecimal exact, String currencyCode) {
        Currency currency = currency(currencyCode);
        return new Money(Objects.requireNonNull(exact, "exact").setScale(currency.getDefaultFractionDigits(), RoundingMode.HALF_UP), currency);
    }

    public static Money zero(String currencyCode) {
        return of(BigDecimal.ZERO, currencyCode);
    }

    private static Currency currency(String code) {
        try {
            return Currency.getInstance(Objects.requireNonNull(code, "currency"));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Not an ISO 4217 currency code");
        }
    }

    public Money plus(Money other) {
        same(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money minus(Money other) {
        same(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    /** This amount times a whole number: exact. */
    public Money times(long factor) {
        return new Money(amount.multiply(BigDecimal.valueOf(factor)), currency);
    }

    /** {@code percent} per cent of this amount, rounded half up. */
    public Money percent(BigDecimal percent) {
        return rounded(amount.multiply(Objects.requireNonNull(percent, "percent")).divide(BigDecimal.valueOf(100)), currency.getCurrencyCode());
    }

    public BigDecimal amount() {
        return amount;
    }

    public String currency() {
        return currency.getCurrencyCode();
    }

    public int signum() {
        return amount.signum();
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    /** The amount as text at the currency's decimals, such as {@code 12.50}. */
    public String toPlainString() {
        return amount.toPlainString();
    }

    private void same(Money other) {
        if (!currency.equals(Objects.requireNonNull(other, "other").currency)) {
            throw new IllegalArgumentException("Two currencies cannot be added or subtracted");
        }
    }

    @Override
    public int compareTo(Money other) {
        same(other);
        return amount.compareTo(other.amount);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Money m && m.currency.equals(currency) && m.amount.equals(amount);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount, currency);
    }

    @Override
    public String toString() {
        return currency.getCurrencyCode() + " " + amount.toPlainString();
    }
}
