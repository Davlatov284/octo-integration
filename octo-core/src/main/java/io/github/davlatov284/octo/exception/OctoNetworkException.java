package io.github.davlatov284.octo.exception;

/**
 * Thrown when the OCTO API cannot be reached (connect/read failure, timeout, interrupt).
 * <p>The library never retries mutating calls automatically — a payment must not be
 * double-fired. After this exception the caller should verify state with
 * {@code payments().status(shopTransactionId)} before retrying.
 */
public final class OctoNetworkException extends OctoException {

    public OctoNetworkException(String message, Throwable cause) {
        super(message, cause);
    }
}
