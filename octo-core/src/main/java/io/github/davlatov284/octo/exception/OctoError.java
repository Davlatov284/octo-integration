package io.github.davlatov284.octo.exception;

/**
 * Documented OCTO API error codes (see docs/api/octo-api-spec.md §8).
 * Codes not in this list map to {@link #UNKNOWN}; the numeric code is always
 * available via {@link OctoApiException#errorCode()}.
 */
public enum OctoError {
    /** 1 — data format error. */
    DATA_FORMAT(1),
    /** 2 — authorization error / wrong secret. */
    WRONG_SECRET(2),
    /** 4 — internal OCTO service error. */
    INTERNAL(4),
    /** 5 — card token not found. */
    TOKEN_NOT_FOUND(5),
    /** 6 — card token is not in active status. */
    TOKEN_NOT_ACTIVE(6),
    /** 17 — maximum number of SMS resend attempts reached. */
    SMS_RESEND_LIMIT(17),
    /** 20 — an active or pending token already exists for this card. */
    TOKEN_EXISTS(20),
    /** 22 — wrong amount to refund. */
    WRONG_REFUND_AMOUNT(22),
    /** Any code not documented above. */
    UNKNOWN(-1);

    private final int code;

    OctoError(int code) {
        this.code = code;
    }

    /** The numeric API error code, or -1 for {@link #UNKNOWN}. */
    public int code() {
        return code;
    }

    /** Maps a numeric API error code to the enum, falling back to {@link #UNKNOWN}. */
    public static OctoError fromCode(int code) {
        for (OctoError e : values()) {
            if (e != UNKNOWN && e.code == code) {
                return e;
            }
        }
        return UNKNOWN;
    }
}
