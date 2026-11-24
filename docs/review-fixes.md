# Review fixes

This file records the changes made for the findings in [`review-report.md`](review-report.md).
Each finding is tested, documented here and committed separately.

## F-01 — Category change is not saved from the transaction editor (High)

`TransactionService.updateTransaction(...)` (the 7-argument path used by
`PUT /api/transactions/{id}`) validated and returned the new category but never
wrote `Category_Id` to `transactions.csv`. Added the column to the row update and a
regression test that changes the category through that path and reloads the
repository.

## F-02 — Category-groups migration can leave ids half-remapped (High)

The migrator now stages all three rewritten files in temporary files, moves them in a fixed
order and only then marks `.migration-category-groups-v1` as `complete`. `verify()` runs at
startup: an `in-progress` marker or a category reference that no longer resolves stops startup
with instructions to restore the latest snapshot. Added tests for the marker, the interrupted
migration and dangling references; documented the recovery procedure in the README.
