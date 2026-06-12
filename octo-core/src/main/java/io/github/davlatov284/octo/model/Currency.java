package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;

import java.util.Locale;

/**
 * ISO 4217 currency code value type. OCTO documents UZS, USD, RUB as
 * non-exhaustive examples, so any code passes through {@link #of(String)}.
 */
public final class Currency {

    /** Uzbekistani som (UZS). */
    public static final Currency UZS = new Currency("UZS");
    /** United States dollar (USD). */
    public static final Currency USD = new Currency("USD");
    /** Russian ruble (RUB). */
    public static final Currency RUB = new Currency("RUB");

    private final String code;

    private Currency(String code) {
        this.code = code;
    }

    /** Creates a currency from any non-blank code (normalized to upper case). */
    public static Currency of(String code) {
        if (code == null || code.isBlank()) {
            throw new OctoValidationException("currency code must not be blank");
        }
        return new Currency(code.trim().toUpperCase(Locale.ROOT));
    }

    /** The upper-case currency code sent to the API. */
    public String code() {
        return code;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Currency c && code.equals(c.code);
    }

    @Override
    public int hashCode() {
        return code.hashCode();
    }

    @Override
    public String toString() {
        return code;
    }
}
