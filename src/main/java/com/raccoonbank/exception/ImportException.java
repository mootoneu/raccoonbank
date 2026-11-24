package com.raccoonbank.exception;

/** An uploaded statement could not be read or imported. */
public class ImportException extends LedgerException {

    public ImportException(String message) {
        super(message);
    }

    public ImportException(String message, Throwable cause) {
        super(message, cause);
    }
}
