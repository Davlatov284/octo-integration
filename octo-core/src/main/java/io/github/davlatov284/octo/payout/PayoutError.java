package io.github.davlatov284.octo.payout;

/**
 * OCT Payout API error codes (payouts spec §5). Codes not listed map to
 * {@link #UNKNOWN}; the numeric code is always available via
 * {@code OctoApiException.errorCode()}.
 */
public enum PayoutError {
    // 100–199 authentication & access
    IP_NOT_ALLOWED(101),
    BAD_REQUEST(102),
    TOO_MANY_REQUESTS(103),
    INVALID_MERCHANT_SECRET(104),
    MERCHANT_PAYOUTS_DISABLED(105),
    // 200–299 data validation
    INVALID_AMOUNT(201),
    INVALID_CARD_DATA(202),
    INVALID_EXP(203),
    INVALID_UUID(204),
    INVALID_PAYOUT_STATUS(206),
    INVALID_PAYOUT_METHOD(207),
    INVALID_CURRENCY_FORMAT(208),
    INVALID_NATIONALITY_FORMAT(209),
    DETAIL_SENDER_DATA_REQUIRED(210),
    MERCHANT_CURRENCY_NOT_ALLOWED(211),
    UNSUPPORTED_CURRENCY(212),
    PAYOUT_NOT_FOUND(213),
    PAYOUT_TTL_EXPIRED(214),
    FIELD_VALIDATION_FAILED(220),
    // 300–399 external validation
    EXTERNAL_VALIDATION_FAILED(301),
    // 600–699 limit service
    LIMIT_VALIDATION_FAILED(601),
    // 900–999 system
    SYSTEM_ERROR(900),
    /** Any code not documented above. */
    UNKNOWN(-1);

    private final int code;

    PayoutError(int code) {
        this.code = code;
    }

    /** Numeric API error code, or -1 for {@link #UNKNOWN}. */
    public int code() {
        return code;
    }

    /** Maps a numeric API error code to the enum, falling back to {@link #UNKNOWN}. */
    public static PayoutError fromCode(int code) {
        for (PayoutError e : values()) {
            if (e != UNKNOWN && e.code == code) {
                return e;
            }
        }
        return UNKNOWN;
    }
}
