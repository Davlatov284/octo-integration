package io.github.davlatov284.octo.payout;

/** Sender identity-document type for {@code detailSenderData.docType} (payouts spec §6). */
public enum DocType {
    /** Passport. */
    PASSPORT("PASSPORT"),
    /** Driver's licence. */
    DRIV_LIC("DRIV_LIC"),
    /** Insurance policy. */
    INS_POL("INS_POL"),
    /** ID card / national passport. */
    ID_CARD("ID_CARD");

    private final String apiValue;

    DocType(String apiValue) {
        this.apiValue = apiValue;
    }

    /** Exact string the OCT Payouts API expects. */
    public String apiValue() {
        return apiValue;
    }
}
