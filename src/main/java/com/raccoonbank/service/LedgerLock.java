package com.raccoonbank.service;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

/**
 * One application-wide lock for writes to the CSV ledger.
 *
 * <p>Services still serialize their own methods, but an operation that spans
 * several files (a category id change or deletion, for example) must exclude
 * every other writer, not just the two services it happens to know about.
 * All mutating service methods therefore run inside this lock. The lock is
 * reentrant, so a locked method may call another locked method safely.</p>
 */
@Component
public class LedgerLock {

    private final ReentrantLock lock = new ReentrantLock();

    public void run(Runnable work) {
        lock.lock();
        try {
            work.run();
        } finally {
            lock.unlock();
        }
    }

    public <T> T call(Supplier<T> work) {
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }
}
