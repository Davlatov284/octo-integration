package io.github.davlatov284.octo.exception;

/**
 * Thrown client-side, before any HTTP call, when a request is missing required
 * fields or contains values OCTO would reject.
 */
public final class OctoValidationException extends OctoException {

    public OctoValidationException(String message) {
        super(message);
    }

    public OctoValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
