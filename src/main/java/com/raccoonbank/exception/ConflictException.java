package com.raccoonbank.exception;

/** The request conflicts with a record that is already stored. */
public class ConflictException extends LedgerException {

    public ConflictException(String message) {
        super(message);
    }
}
