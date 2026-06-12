package io.github.davlatov284.octo.model;

import java.util.Optional;

/**
 * Processor decline codes from the OCTO documentation (Humo 100–130, Uzcard).
 * OCTO surfaces these inside error/processing messages; this enum is a
 * developer-facing decoder: {@code DeclineReason.fromCode(CardVendor.HUMO, 116)}.
 */
public enum DeclineReason {
    HUMO_GENERAL(CardVendor.HUMO, 100, "Decline: General, no comments"),
    HUMO_EXPIRED_CARD(CardVendor.HUMO, 101, "Decline: Expired card"),
    HUMO_SUSPECTED_FRAUD(CardVendor.HUMO, 102, "Decline: Suspected fraud"),
    HUMO_CONTACT_ACQUIRER(CardVendor.HUMO, 103, "Decline: Card acceptor contact acquirer"),
    HUMO_RESTRICTED_CARD(CardVendor.HUMO, 104, "Decline: Restricted card"),
    HUMO_CALL_ACQUIRER_SECURITY(CardVendor.HUMO, 105, "Decline: Card acceptor call acquirer's security department"),
    HUMO_PIN_TRIES_EXCEEDED(CardVendor.HUMO, 106, "Decline: Allowable PIN tries exceeded"),
    HUMO_REFER_TO_ISSUER(CardVendor.HUMO, 107, "Decline: Refer to card issuer"),
    HUMO_REFER_TO_ISSUER_SPECIAL(CardVendor.HUMO, 108, "Decline: Refer to card issuer's special conditions"),
    HUMO_INVALID_MERCHANT(CardVendor.HUMO, 109, "Decline: Invalid merchant"),
    HUMO_INVALID_AMOUNT(CardVendor.HUMO, 110, "Decline: Invalid amount"),
    HUMO_INVALID_CARD_NUMBER(CardVendor.HUMO, 111, "Decline: Invalid card number"),
    HUMO_PIN_REQUIRED(CardVendor.HUMO, 112, "Decline: PIN data required"),
    HUMO_UNACCEPTABLE_FEE(CardVendor.HUMO, 113, "Decline: Unacceptable fee"),
    HUMO_NO_ACCOUNT_TYPE(CardVendor.HUMO, 114, "Decline: No account of type requested"),
    HUMO_FUNCTION_NOT_SUPPORTED(CardVendor.HUMO, 115, "Decline: Requested function not supported"),
    HUMO_INSUFFICIENT_FUNDS(CardVendor.HUMO, 116, "Decline: Not sufficient funds"),
    HUMO_INCORRECT_PIN(CardVendor.HUMO, 117, "Decline: Incorrect PIN"),
    HUMO_NO_CARD_RECORD(CardVendor.HUMO, 118, "Decline: No card record"),
    HUMO_NOT_PERMITTED_CARDHOLDER(CardVendor.HUMO, 119, "Decline: Transaction not permitted to cardholder"),
    HUMO_NOT_PERMITTED_TERMINAL(CardVendor.HUMO, 120, "Decline: Transaction not permitted to terminal"),
    HUMO_AMOUNT_LIMIT(CardVendor.HUMO, 121, "Decline: Exceeds withdrawal amount limit"),
    HUMO_SECURITY_VIOLATION(CardVendor.HUMO, 122, "Decline: Security violation"),
    HUMO_FREQUENCY_LIMIT(CardVendor.HUMO, 123, "Decline: Exceeds withdrawal frequency limit"),
    HUMO_LAW_VIOLATION(CardVendor.HUMO, 124, "Decline: Violation of law"),
    HUMO_CARD_NOT_EFFECTIVE(CardVendor.HUMO, 125, "Decline: Card not effective"),
    HUMO_INVALID_PIN_BLOCK(CardVendor.HUMO, 126, "Decline: Invalid PIN block"),
    HUMO_PIN_LENGTH_ERROR(CardVendor.HUMO, 127, "Decline: PIN length error"),
    HUMO_PIN_KEY_SYNC(CardVendor.HUMO, 128, "Decline: PIN key sync error"),
    HUMO_COUNTERFEIT_CARD(CardVendor.HUMO, 129, "Decline: Suspected counterfeit card"),
    HUMO_CARDHOLDER_WISH(CardVendor.HUMO, 130, "Decline: By cardholder's wish"),

    UZCARD_WRONG_PAN(CardVendor.UZCARD, 9, "Wrong pan"),
    UZCARD_WRONG_EXPIRY(CardVendor.UZCARD, 10, "Wrong card expired date"),
    UZCARD_UNAVAILABLE(CardVendor.UZCARD, 11, "Uzcard unavailable"),
    UZCARD_NOT_FOUND_OR_EXPIRED(CardVendor.UZCARD, 12, "Uzcard card not found / Card expired"),
    UZCARD_CARD_BLOCKED(CardVendor.UZCARD, 15, "Card is blocked"),
    UZCARD_VERIFICATION_NOT_FOUND(CardVendor.UZCARD, 500, "Verification record not found"),
    UZCARD_UNIRED_NOT_ALLOWED(CardVendor.UZCARD, 702, "Unired card not allowed");

    private final CardVendor vendor;
    private final int code;
    private final String description;

    DeclineReason(CardVendor vendor, int code, String description) {
        this.vendor = vendor;
        this.code = code;
        this.description = description;
    }

    public CardVendor vendor() {
        return vendor;
    }

    public int code() {
        return code;
    }

    public String description() {
        return description;
    }

    /** Looks up a decline reason by vendor and numeric code. */
    public static Optional<DeclineReason> fromCode(CardVendor vendor, int code) {
        for (DeclineReason d : values()) {
            if (d.vendor == vendor && d.code == code) {
                return Optional.of(d);
            }
        }
        return Optional.empty();
    }
}
