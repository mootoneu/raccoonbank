# Concurrency and write ordering

RaccoonBank is a single-user, localhost app, but all cross-file writes follow one rule so that a
new service cannot quietly break it.

## The rule

`service.LedgerLock` is the single application-wide lock. **Every mutating service method runs
inside `ledgerLock.call(...)` or `ledgerLock.run(...)`.** The lock is reentrant, so locked methods
may call other locked methods safely.

This includes:

- transaction saves, edits, bulk category changes and splits;
- category creation, id changes and deletions;
- default-rule, recurring-cost and planned-spending creation, updates and deletions.

Read methods (`findAll`) do not hold the lock; they read a consistent snapshot of one file because
each repository serialises its own file access with a `ReentrantLock`.

## Why services, not repositories, own the lock

A category id change touches five CSV files and calls several repositories. Per-repository locks
cannot order that sequence, so coordination happens above them. `CategoryService` used to lock
individual services from the outside; it now relies only on `LedgerLock`, and no service takes a
lock belonging to another service.

A repository lock is still useful as a second, per-file guard: it keeps a `findAll` from reading a
file halfway through a rewrite. It is not the correctness boundary for multi-file operations.

## Creating rows

When a service creates a row it must derive the new id, append the row and build the value it
returns inside the same locked section. `PlannedSpendingService.create` deliberately builds the
returned entry from the rows it already read instead of calling `findAll()` again, so another
writer cannot change the list between the append and the response.

## Limits

There is no commit point across files. A disk failure between two rewrites can still leave a
partially applied operation; `CategoryService` and the category-groups migration take a snapshot
first and their error messages say how to restore it. See `docs/review-fixes.md` (F-02, F-03) and
the "Startup backups" section of the README.
