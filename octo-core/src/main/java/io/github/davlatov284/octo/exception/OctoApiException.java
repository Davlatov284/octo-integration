package io.github.davlatov284.octo.exception;

/**
 * Thrown when the OCTO API answers with a non-zero {@code error} code.
 */
public final class OctoApiException extends OctoException {

    private final int errorCode;
    private final String errMessage;
    private final String apiMessageForDevelopers;

    public OctoApiException(int errorCode, String errMessage, String apiMessageForDevelopers) {
        super("OCTO API error " + errorCode + (errMessage != null ? ": " + errMessage : ""));
        this.errorCode = errorCode;
        this.errMessage = errMessage;
        this.apiMessageForDevelopers = apiMessageForDevelopers;
    }

    /** Raw numeric error code from the API response. */
    public int errorCode() {
        return errorCode;
    }

    /** Typed error, {@link OctoError#UNKNOWN} for undocumented codes. */
    public OctoError error() {
        return OctoError.fromCode(errorCode);
    }

    /** Human-readable error text from the API ({@code errMessage}, falling back to deprecated {@code errorMessage}). */
    public String errMessage() {
        return errMessage;
    }

    /** Informational hint OCTO sends to integrators; may be empty. */
    public String apiMessageForDevelopers() {
        return apiMessageForDevelopers;
    }
}
