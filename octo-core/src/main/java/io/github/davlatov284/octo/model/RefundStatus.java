package io.github.davlatov284.octo.model;

import java.util.Locale;

/** Result status of a refund operation. */
public enum RefundStatus {
    /** Refund completed successfully. */
    SUCCEEDED,
    /** Refund failed. */
    FAILED,
    /** Refund still being processed. */
    PENDING,
    /** Any status value this library version does not know. */
    UNKNOWN;

    /** Lenient mapping from the raw API value; never throws. */
    public static RefundStatus fromApi(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "succeeded" -> SUCCEEDED;
            case "failed" -> FAILED;
            case "pending" -> PENDING;
            default -> UNKNOWN;
        };
    }
}
