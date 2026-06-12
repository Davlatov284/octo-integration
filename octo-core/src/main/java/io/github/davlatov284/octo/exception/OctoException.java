package io.github.davlatov284.octo.exception;

/**
 * Base unchecked exception for all errors raised by the OCTO client library.
 */
public class OctoException extends RuntimeException {

    public OctoException(String message) {
        super(message);
    }

    public OctoException(String message, Throwable cause) {
        super(message, cause);
    }
}
