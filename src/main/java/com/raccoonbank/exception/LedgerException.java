package com.raccoonbank.exception;

/**
 * Base class for expected application errors. The web layer maps the subtypes
 * to ProblemDetail responses in one place; services never need to know about
 * HTTP status codes.
 */
public abstract class LedgerException extends RuntimeException {

    protected LedgerException(String message) {
        super(message);
    }

    protected LedgerException(String message, Throwable cause) {
        super(message, cause);
    }
}
