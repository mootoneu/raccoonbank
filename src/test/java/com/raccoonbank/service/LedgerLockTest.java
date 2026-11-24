package com.raccoonbank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class LedgerLockTest {

    @Test
    void isReentrant() {
        LedgerLock lock = new LedgerLock();

        assertEquals(2, lock.call(() -> lock.call(() -> 2)));
    }

    @Test
    void releasesTheLockWhenTheWorkFails() {
        LedgerLock lock = new LedgerLock();

        assertThrows(IllegalStateException.class,
                () -> lock.run(() -> {
                    throw new IllegalStateException("failed");
                }));

        assertEquals("ok", lock.call(() -> "ok"));
    }
}
