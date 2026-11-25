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

## F-03 — Multi-file operations have no commit point (Medium)

Added a single application-wide `LedgerLock` and routed every mutating service method through
it, so an id change or category deletion excludes recurring-cost, planned-spending, transaction
and default-rule writes as well. `CategoryService` no longer locks individual services from
outside. Failures during its five-file rewrites now say to restore the latest snapshot, and the
failure mode is documented in the README. Added `LedgerLockTest` for reentrancy and lock release.

## F-04 — `AbstractCsvRepository` duplicates the read-modify-write scaffold (High)

All seven public rewrite methods now delegate to one private `rewrite(matcher, edit)` template
(`replaceLongValue`, `updateRow`/`updateRows`, `updateRowsByText`, `deleteRowsByText`,
`deleteLongValue`, `updateRowAt`, `deleteRowAt`). A protected `rewriteAll` handles operations that
replace and append rows in a single locked pass. Public APIs are unchanged. Added
`AbstractCsvRepositoryTest` with 10 tests covering every rewrite method, blank-row handling,
padding, no-op writes, error mapping and `rewriteAll`; the file shrank from 620 to 444 lines.

## F-05 — Migrators copy each other (Medium)

Added `com.raccoonbank.csv.CsvFiles` with shared `read`, `write`, `writeAtomically`,
`moveAtomically`, `isBlankRow`, `padTo` and `headerMatches` helpers. All four migrators now use
it instead of private copies. Header comparison is case-insensitive everywhere; the legacy
transactions migrator no longer uses a case-sensitive `List.equals`. Added `CsvFilesTest` and a
case-insensitive migration test, and documented the shared convention in the README.

## F-06 — `view-spending.js` does four jobs (High)

Extracted the arithmetic parser to `expression.js`, the Planned section to `view-planned.js`
(with its own `initPlannedView`/`renderPlannedSpending`), and the category grouping plus detail
panel to `spending-detail.js`. `app.js` now wires the Planned view and renders it when the
spending screen opens; Planned edits re-render the spending summary through a callback, so no new
view-to-view import was introduced. Added Node tests for the expression parser. The spending view
dropped from 1,671 to 1,010 lines and the module map in `docs/frontend.md` was updated. A browser
smoke test opened the Spending screen, added and saved a planned item, and evaluated `10 + 5*2` to
`20` in the amount field with no console errors.

## F-07 — `app.css` is a monolith with dead rules (Medium)

Verified all 13 listed classes were absent from the markup and JS and removed their rules,
including the responsive overrides. Added `--danger` and `--danger-ring` tokens and removed the
hard-coded `#C0392B` duplicates. Dropped three `!important` declarations by qualifying the
selectors or relying on cascade order; commented the nine that are genuinely needed (hidden
attributes, screen-reader text, validation states and reduced motion). Split the 3,589-line file
into 15 ordered layer files loaded by `@import` from `app.css`, and moved the 26 D3 colour
literals into `chart-colors.js` (`CHART`), with `utils.js` re-exporting the shared earned and
overspend values. Re-checked JS syntax, the module graph and the browser rendering after the
split.

## F-08 — Documentation and copy disagree with the code (Medium)

Corrected the launcher name in both README locations and in the project layout, the test count,
the Recurring/To-spend card semantics, and the number of CSV files in `index.html`. Completed the
REST table from the controllers (transaction edits, bulk category update, category CRUD, planned
spending and the query-string recurring endpoints), removed the fake PID from `raccoonbank.cmd`,
and noted the shared editor code in the `utils.js` module row. Added `docs/checklist.md` and
linked it from the README. (The REST table was updated again in F-09 when the recurring and
planned endpoints changed.)

## F-09 — Recurring and planned rows are not keyed by stable ids (Medium)

Added an `Id` column to `reccuringcosts.csv` and `planned_spending.csv` through startup migrations
(`ReccuringCostsIdMigrator` and an extended `PlannedSpendingMigrator`) and updated the seed headers.
Services allocate ids on create and key `update`/`delete` by id; the controllers now expose
`PUT`/`DELETE /api/reccuring-costs/{id}` and `/api/planned-spending/{id}`, and the duplicate
query-string title endpoints are gone. The frontend uses ids for both editors while the planned
list still returns its sorted display index. Added migrator tests and updated the service,
category and HTTP integration tests. A browser smoke test created, renamed and deleted a
recurring cost and a planned item; the ids stayed stable and no console errors occurred.

## F-10 — Split amounts were not validated and were written in two steps (Medium)

The 7-argument update path now checks that the edited amount plus the split amount equals the
original amount and rejects the request with a clear message before writing anything. A new
`TransactionRepository.splitAndUpdate()` uses the shared `rewriteAll` scaffold to update the
original row and append the split row in a single locked rewrite. Added tests for an inconsistent
split (with a "writes nothing" assertion) and for the split row inheriting the edited category;
documented the rule in the README.

## Regression — missing `isSpendingSelected` export (after F-06)

The F-06 extraction left `isSpendingSelected` private in `spending-detail.js` while the histogram
still called it, so rendering with data threw `ReferenceError: isSpendingSelected is not defined`
and, indirectly, the earnings-line toggle appeared to do nothing. Exported the helper and
imported it in the spending view. Verified in a browser with a seeded ledger: segments render,
clicking a segment selects it and opens the detail panel, and the earnings toggle switches
`aria-pressed` and adds/removes the line without console errors. Added a Node test that checks
every named ES-module import resolves to an actual export.

## F-11 — Bill id `0` was erased on load (Low)

The repository no longer rewrites `0` to an empty string. The old integer sentinel is converted
once by `LegacyTransactionsMigrator` when a legacy ledger is migrated, after which `0` is valid
free-form text. Added tests for both behaviours and clarified the README.

## F-12 — Error handling was inconsistent across layers (Medium)

Introduced a small domain exception hierarchy (`ValidationException`, `NotFoundException`,
`ConflictException`, `ImportException`) and a single `ProblemDetail` mapping in
`ApiExceptionHandler`; the misleading blanket `IllegalStateException` → "Import failed" handler is
gone. `DefaultCategoryService` now throws `ConflictException` instead of a Spring
`ResponseStatusException`, and `OfxImportService` throws `ImportException`. The upload error reads
the limit from `spring.servlet.multipart.max-file-size` instead of hard-coding "10 MB". Added
`ApiExceptionHandlerTest` and documented the mapping.

## F-13 — Concurrency rules were implicit (Medium)

All mutating service methods already share `service.LedgerLock` from F-03; the rule is now written
down in `docs/concurrency.md` and linked from the README and the documentation checklist.
`PlannedSpendingService.create` now derives and returns the created entry from the rows it already
read inside the locked section instead of calling `findAll()` a second time. Added a Mockito test
that asserts a single repository read for a create.

## F-14 — Tests exercised the wrong update path (Medium)

All `TransactionUpdateTest` cases now call the 7-argument production method. Added
`TransactionEditIntegrationTest`, which saves a transaction through `POST /api/transactions`,
edits every editable field (including the category) through `PUT /api/transactions/{id}`, and
reloads it to confirm persistence. It uses its own data directory so it cannot disturb the
counting assertions in the main integration test.

## F-15 — Dead code and duplicated sources of truth (Low)

Removed `CategoryService.findById()` and the test-only 3-/4-argument `updateTransaction`
overloads; tests and production now use the same method. The five-file list lives once in
`config.DataFiles`, the startup and pre-change snapshots share one `DataBackupService` method, and
the default category colour is `Category.DEFAULT_COLOR` on the Java side and
`DEFAULT_CATEGORY_COLOR` in `utils.js` on the frontend. Added `util.Text.collapseSpaces` and the
matching `utils.js` `collapseSpaces()` and replaced the five Java and four JS copies of the
whitespace rule. Cleaned up the fully qualified names in `OfxImportService`.

## F-16 — Three editors for one transaction (Medium)

The dialog in `transaction-editor.js` is now the only editor for a saved transaction. The
transactions table has one pencil button that opens it (the text Edit button and the inline row are
gone), and the spending detail panel opens the same dialog. The editor owns its split state and
receives `afterChange` from `app.js`; `state.editingTransactionId` and the inline-editor helpers in
`utils.js` were removed along with their CSS. Updated the module map, callback table and README.
A browser check confirmed the dialog opens from both the transactions table pencil and the
spending detail pencil with no console errors.

## F-17 — Repeated markup and logic (Low)

Added an SVG sprite in `index.html` for the pencil, back/forward, import and close icons and
replaced the 16 duplicated inline paths with `<use href="#...">`. `plural()` now handles the 21
singular/plural ternaries, `balanceAmounts()` is shared by the modal split and the import table,
`tooltipX()` replaces the histogram clamp, and `transaction-cells.js` provides the common table
cells. Added Node tests for `plural()` and `balanceAmounts()`; a browser check confirmed the icons
and detail-panel copy still render correctly.

## F-18 — View state scattered across module-level variables (Medium)

Replaced the remaining module-level `let` variables with explicit per-view objects: `txView`,
`plannedView`, `importView`, `adminView` and `editor` (the shared transaction dialog). Callbacks
live in those objects too. `resetImportState()` now also resets the split-group counter, which was
previously impossible. Updated the shared-state section of `docs/frontend.md`. A browser check
of the transactions, spending/Planned and admin screens found no console errors.

## F-19 — Planned "+" wrote a placeholder record immediately (Medium)

The **+** button now opens the editor in create mode with the remembered draft and writes nothing.
`savePlannedSpending()` POSTs only when the dialog was opened by **+**, otherwise it PUTs the
existing item; the delete button is hidden for a new item and cancelling leaves the list untouched.
Updated the README description and verified the add/save flow in a browser.

## F-20 — Copy and formatting inconsistencies (Low)

Adopted **Title** / **Description** / **Reference** in tables and filters, made page headings
sentence case without trailing periods, changed the recurring summary labels to sentence case,
and removed the manual `?v=` cache-busting query strings (the server already sends `no-cache`).
Centralised the locale and currency in `utils.js` (`LOCALE`, `CURRENCY`, `formatLocaleDate`) and
replaced the repeated literal `en-GB` calls; documented the two amount-input behaviours.

## F-21 — Dialogs did not trap or restore focus (Medium)

Added `rememberModalFocus`, `restoreModalFocus` and `trapModalFocus` to `utils.js`. The transaction
and Planned dialogs now remember their opener, keep Tab/Shift+Tab inside the dialog while it is
open, and return focus to the opener when closed (including Escape and backdrop close). Documented
the convention in `docs/frontend.md`. A browser check confirmed Tab stays inside the transaction
dialog and Escape returns focus to the pencil button that opened it.

## F-22 — Tooling and standards (Low)

Added `.editorconfig` and `.gitattributes` (LF by default, CRLF for `.cmd`/`.bat`), a root
`package.json` with `check`/`test` scripts, a `node --check` runner for all 15 frontend modules,
and a GitHub Actions workflow running `mvnw verify` plus the npm scripts. `raccoonbank-update.cmd`
now calls the included `mvnw.cmd` relative to the script directory, and the misspelled Python
script was renamed to `migrate_transactions_split_title.py`. The Node helper tests written during
F-17 are included here. A Java formatter/checkstyle was deliberately not introduced: it would
reformat the whole existing codebase rather than just the findings.
