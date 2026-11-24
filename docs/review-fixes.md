# Review fixes

This file records the changes made for the findings in [`review-report.md`](review-report.md).
Each finding is tested, documented here and committed separately.

## F-01 — Category change is not saved from the transaction editor (High)

`TransactionService.updateTransaction(...)` (the 7-argument path used by
`PUT /api/transactions/{id}`) validated and returned the new category but never
wrote `Category_Id` to `transactions.csv`. Added the column to the row update and a
regression test that changes the category through that path and reloads the
repository.
