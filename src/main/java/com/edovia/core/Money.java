package com.edovia.core;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * An amount of money, as Edovia stores it: an integer in the currency's smallest unit.
 */
public final class Money {

    private final String currency;
    private final long amount;
    private final String formatted;

    /**
     * Checks the values.
     *
     * @param currency the currency code
     * @param amount the amount in the smallest unit
     * @param formatted the amount ready to show
     */
    public Money(String currency, long amount, String formatted) {
        Objects.requireNonNull(currency, "currency");
        if (formatted == null) {
            formatted = currency + " " + amount;
        }
        this.currency = currency;
        this.amount = amount;
        this.formatted = formatted;
    }

    /**
     * Returns the ISO 4217 code, such as {@code USD}.
     *
     * @return the currency code
     */
    public String currency() {
        return currency;
    }

    /**
     * Returns the amount in the smallest unit, such as cents: {@code 2499} is $24.99.
     *
     * @return the amount in the smallest unit
     */
    public long amount() {
        return amount;
    }

    /**
     * Returns the amount ready to show, such as {@code $24.99}.
     *
     * @return the amount ready to show
     */
    public String formatted() {
        return formatted;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Money)) {
            return false;
        }
        Money other = (Money) o;
        return Objects.equals(currency, other.currency)
                && amount == other.amount
                && Objects.equals(formatted, other.formatted);
    }

    @Override
    public int hashCode() {
        return Objects.hash(currency, amount, formatted);
    }
}
