package io.github.davlatov284.octo.model;

/** Language of the hosted OCTO payment page. */
public enum Language {
    /** English. */
    EN("en"),
    /** Uzbek. */
    UZ("uz"),
    /** Russian. */
    RU("ru");

    private final String apiValue;

    Language(String apiValue) {
        this.apiValue = apiValue;
    }

    /** Exact string the OCTO API expects. */
    public String apiValue() {
        return apiValue;
    }
}
