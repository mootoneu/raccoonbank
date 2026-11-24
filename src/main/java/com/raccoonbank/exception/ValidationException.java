package com.raccoonbank.exception;

/** Invalid user input that can be corrected without changing the data files. */
public class ValidationException extends LedgerException {

    public ValidationException(String message) {
        super(message);
    }
}
