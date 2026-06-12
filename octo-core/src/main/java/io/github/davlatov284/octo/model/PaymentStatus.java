package io.github.davlatov284.octo.model;

import java.util.Locale;

/**
 * OCTO transaction status (docs §7). Parsing is lenient: documented spelling
 * variants are normalized and anything else maps to {@link #UNKNOWN} — the raw
 * string stays available on response objects.
 */
public enum PaymentStatus {
    /** Payment registered, nothing happened yet. */
    CREATED,
    /** Waiting for the customer (e.g. entering the OTP code). */
    WAIT_USER_ACTION,
    /** Two-stage payment: funds are held, waiting for merchant capture/cancel. */
    WAITING_FOR_CAPTURE,
    /** Payment completed successfully. */
    SUCCEEDED,
    /** Payment canceled. */
    CANCELED,
    /** Any status value this library version does not know. */
    UNKNOWN;

    /** Lenient mapping from the raw API value; never throws. */
    public static PaymentStatus fromApi(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "created" -> CREATED;
            case "wait_user_action", "waiting_user_action" -> WAIT_USER_ACTION;
            case "waiting_for_capture" -> WAITING_FOR_CAPTURE;
            case "succeeded" -> SUCCEEDED;
            case "canceled", "cancelled" -> CANCELED;
            default -> UNKNOWN;
        };
    }
}
