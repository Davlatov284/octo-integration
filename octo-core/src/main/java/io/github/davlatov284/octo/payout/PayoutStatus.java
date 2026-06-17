package io.github.davlatov284.octo.payout;

import java.util.Locale;

/**
 * OCT Payout transaction status (payouts spec §4). Parsing is lenient and never
 * throws; unrecognized values map to {@link #UNKNOWN}, the raw string is kept on
 * the response object.
 */
public enum PayoutStatus {
    /** Initiated, not yet validated. */
    INIT,
    /** Validation passed (init success). */
    CHECKED,
    /** Sent to processing, awaiting response. */
    PENDING,
    /** Payout completed. */
    SUCCEEDED,
    /** Payout canceled/failed. */
    FAILED,
    /** Final result temporarily undetermined; OCTO will later update it. */
    UNRESOLVED,
    /** Any status value this library version does not know. */
    UNKNOWN;

    /** Lenient mapping from the raw API value; never throws. */
    public static PayoutStatus fromApi(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "INIT" -> INIT;
            case "CHECKED" -> CHECKED;
            case "PENDING" -> PENDING;
            case "SUCCEEDED" -> SUCCEEDED;
            case "FAILED" -> FAILED;
            case "UNRESOLVED" -> UNRESOLVED;
            default -> UNKNOWN;
        };
    }
}
