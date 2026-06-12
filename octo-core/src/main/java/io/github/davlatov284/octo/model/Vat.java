package io.github.davlatov284.octo.model;

/** VAT flag for a fiscalization basket item ({@code nds} field). */
public enum Vat {
    /** 0 — price contains no VAT. */
    NONE(0),
    /** 1 — VAT included in the price. */
    INCLUDED(1);

    private final int code;

    Vat(int code) {
        this.code = code;
    }

    /** Numeric value the OCTO API expects in the {@code nds} field. */
    public int code() {
        return code;
    }
}
