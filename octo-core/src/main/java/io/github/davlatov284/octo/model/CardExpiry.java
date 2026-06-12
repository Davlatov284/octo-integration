package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;

/**
 * Card expiry date. OCTO doc pages contradict each other on the wire format
 * (YYMM vs MMYY); every example in the docs is YYMM ("2602" = Feb 2026), so this
 * type always serializes YYMM and shields callers from the ambiguity.
 *
 * @param yearTwoDigits last two digits of the year (0–99)
 * @param month         calendar month (1–12)
 */
public record CardExpiry(int yearTwoDigits, int month) {

    public CardExpiry {
        if (yearTwoDigits < 0 || yearTwoDigits > 99) {
            throw new OctoValidationException("expiry year must be 0..99 (two digits), got " + yearTwoDigits);
        }
        if (month < 1 || month > 12) {
            throw new OctoValidationException("expiry month must be 1..12, got " + month);
        }
    }

    /**
     * Creates an expiry. Accepts either a two-digit year (26) or a four-digit
     * year (2026).
     */
    public static CardExpiry of(int year, int month) {
        int y = year >= 100 ? year % 100 : year;
        if (year >= 100 && (year < 2000 || year > 2099)) {
            throw new OctoValidationException("four-digit expiry year must be 2000..2099, got " + year);
        }
        return new CardExpiry(y, month);
    }

    /** The YYMM string the OCTO API expects, e.g. {@code "2602"}. */
    public String toApiValue() {
        return String.format(java.util.Locale.ROOT, "%02d%02d", yearTwoDigits, month);
    }
}
