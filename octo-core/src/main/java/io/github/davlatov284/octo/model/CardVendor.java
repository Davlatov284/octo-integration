package io.github.davlatov284.octo.model;

/** Card processor vendor. */
public enum CardVendor {
    HUMO,
    UZCARD,
    /** International schemes (Visa/MasterCard) — not supported for OCT payouts. */
    BANK_CARD
}
