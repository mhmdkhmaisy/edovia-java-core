package com.edovia.core;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * An amount of money, as Edovia stores it: an integer in the currency's smallest unit.
 *
 * @param currency the ISO 4217 code, such as {@code USD}
 * @param amount the amount in the smallest unit, such as cents: {@code 2499} is $24.99
 * @param formatted the amount ready to show, such as {@code $24.99}
 */
public record Money(String currency, long amount, String formatted) {

    /**
     * Checks the values.
     *
     * @param currency the currency code
     * @param amount the amount in the smallest unit
     * @param formatted the amount ready to show
     */
    public Money {
        Objects.requireNonNull(currency, "currency");
        if (formatted == null) {
            formatted = currency + " " + amount;
        }
    }

    /**
     * Returns the amount in whole units, for example {@code 24.99}. Uses 2 decimals, or none for
     * currencies without cents (JPY, KRW and others the JDK knows).
     *
     * @return the amount as a decimal
     */
    public BigDecimal toDecimal() {
        int digits = 2;
        try {
            digits = Math.max(0, java.util.Currency.getInstance(currency).getDefaultFractionDigits());
        } catch (IllegalArgumentException ignored) {
            // Unknown code: assume cents.
        }
        return BigDecimal.valueOf(amount, digits);
    }

    /**
     * Returns whether this is zero.
     *
     * @return {@code true} if the amount is 0
     */
    public boolean isZero() {
        return amount == 0;
    }

    @Override
    public String toString() {
        return formatted;
    }
}
