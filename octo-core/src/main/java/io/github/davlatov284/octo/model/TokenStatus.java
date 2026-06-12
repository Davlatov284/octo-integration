package io.github.davlatov284.octo.model;

import java.util.Locale;

/** Card token status (tokenization flow). */
public enum TokenStatus {
    /** Token usable for payments. */
    ACTIVE,
    /** Token revoked via block_card_token. */
    BLOCKED,
    /** Binding/authorization still in progress. */
    INIT,
    /** Binding failed. */
    FAILED,
    /** Any status value this library version does not know. */
    UNKNOWN;

    /** Lenient mapping from the raw API value; never throws. */
    public static TokenStatus fromApi(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "active" -> ACTIVE;
            case "blocked" -> BLOCKED;
            case "init" -> INIT;
            case "failed" -> FAILED;
            default -> UNKNOWN;
        };
    }
}
