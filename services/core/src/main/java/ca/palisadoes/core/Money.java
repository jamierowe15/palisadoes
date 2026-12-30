// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.math.BigDecimal;
import java.util.Currency;

/** An exact amount in minor units (cents). Floating point never touches money here. */
public record Money(long minor, String currency) implements Comparable<Money> {

    public Money {
        Currency.getInstance(currency);
    }

    public static Money cad(long cents) {
        return new Money(cents, "CAD");
    }

    /** Parses "125.50". Rejects more decimals than the currency has, instead of rounding quietly. */
    public static Money parse(String amount, String currency) {
        int digits = Currency.getInstance(currency).getDefaultFractionDigits();
        return new Money(new BigDecimal(amount).movePointRight(digits).longValueExact(), currency);
    }

    public Money plus(Money other) {
        requireSame(other);
        return new Money(Math.addExact(minor, other.minor), currency);
    }

    public Money negate() {
        return new Money(Math.negateExact(minor), currency);
    }

    public boolean isPositive() {
        return minor > 0;
    }

    public String toDecimal() {
        return BigDecimal.valueOf(minor, Currency.getInstance(currency).getDefaultFractionDigits()).toPlainString();
    }

    @Override
    public int compareTo(Money other) {
        requireSame(other);
        return Long.compare(minor, other.minor);
    }

    private void requireSame(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Cannot mix " + currency + " and " + other.currency);
        }
    }
}
