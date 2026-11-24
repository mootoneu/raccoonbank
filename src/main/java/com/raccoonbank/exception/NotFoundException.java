package com.raccoonbank.exception;

/** A referenced record does not exist. */
public class NotFoundException extends LedgerException {

    public NotFoundException(String message) {
        super(message);
    }
}
