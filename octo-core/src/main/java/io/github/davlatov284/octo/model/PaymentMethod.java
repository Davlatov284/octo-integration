package io.github.davlatov284.octo.model;

/** Payment instrument accepted by OCTO. */
public enum PaymentMethod {
    /** International cards (Visa / MasterCard). */
    BANK_CARD("bank_card"),
    /** Uzcard local cards. */
    UZCARD("uzcard"),
    /** Humo local cards. */
    HUMO("humo");

    private final String apiValue;

    PaymentMethod(String apiValue) {
        this.apiValue = apiValue;
    }

    /** Exact string the OCTO API expects. */
    public String apiValue() {
        return apiValue;
    }
}
