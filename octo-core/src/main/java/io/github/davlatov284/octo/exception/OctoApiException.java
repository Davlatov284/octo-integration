package io.github.davlatov284.octo.exception;

/**
 * Thrown when the OCTO API answers with a non-zero {@code error} code.
 */
public final class OctoApiException extends OctoException {

    private final int errorCode;
    private final String errMessage;
    private final String apiMessageForDevelopers;
    private final String errDescription;

    public OctoApiException(int errorCode, String errMessage, String apiMessageForDevelopers) {
        this(errorCode, errMessage, apiMessageForDevelopers, null);
    }

    public OctoApiException(int errorCode, String errMessage, String apiMessageForDevelopers, String errDescription) {
        super("OCTO API error " + errorCode + (errMessage != null ? ": " + errMessage : ""));
        this.errorCode = errorCode;
        this.errMessage = errMessage;
        this.apiMessageForDevelopers = apiMessageForDevelopers;
        this.errDescription = errDescription;
    }

    /** Raw numeric error code from the API response. */
    public int errorCode() {
        return errorCode;
    }

    /** Typed error, {@link OctoError#UNKNOWN} for undocumented codes. */
    public OctoError error() {
        return OctoError.fromCode(errorCode);
    }

    /** Human-readable error text from the API ({@code errMessage}). May be null. */
    public String errMessage() {
        return errMessage;
    }

    /** Informational hint OCTO sends to integrators; may be empty or null. */
    public String apiMessageForDevelopers() {
        return apiMessageForDevelopers;
    }

    /**
     * Extra error detail, populated by the OCT Payouts API for Limit Service
     * (600-series) errors via the {@code errDescription} envelope field.
     * Null for the payment-acceptance API, which does not send it.
     */
    public String errDescription() {
        return errDescription;
    }
}
