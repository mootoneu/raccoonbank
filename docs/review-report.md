# RaccoonBank – Project Review

- **Date:** 2026-11-24
- **Scope:** whole repository (Java backend, static frontend, docs, build and launcher scripts)
- **Method:** static reading of every backend source file and every frontend module, cross-checked against the README, `docs/frontend.md`, the tests and the last Surefire report. No source file was modified.
- **Not done:** the application was not started and the test suite was not re-run. The working tree has 8 uncommitted files (+647 / −12 lines, transaction-edit work in progress); they were reviewed as they are on disk.

---

## 1. Executive summary

RaccoonBank is a small, single-user Spring Boot + vanilla ES-module app with CSV storage. For a learning project it is in good shape: the domain is clear, the layering is respected, the CSV and OFX engines are well tested, and the frontend follows a documented module graph that the code actually obeys.

The main problems are:

1. **One correctness bug in the work in progress**: changing a transaction's category from the edit UI reports success but is not saved (F-01).
2. **Data-integrity risk in multi-file operations**: the category-groups migration and category id changes rewrite several CSV files one after another without a commit point (F-02, F-03).
3. **Maintainability**: heavy copy-paste in the CSV repository and migrators, a 1,671-line spending view that also contains the whole Planned feature and an expression parser, and a 3,589-line CSS file with dead rules (F-04 to F-07).
4. **Coherence drift**: the README and in-app copy disagree with the code in several places, and the same concept has several names (F-08 to F-11).
5. **UI redundancy**: three separate ways to edit one transaction, repeated icons and markup, and inconsistent copy and capitalisation (F-16 to F-20).

### Scorecard

| Area | Score (1–5) | Reason |
| --- | :---: | --- |
| Code quality | 3.5 | Clean, readable services and records. Undermined by duplicated persistence logic and one WIP bug. |
| Implementation coherence | 3.0 | Layering is sound. Docs drift from behaviour, identifiers are title/position-based, and exception and validation styles differ by layer. |
| Coding guidelines and standards | 2.5 | No linter, formatter, `.editorconfig` or `.gitattributes`; mixed line endings; no JS tests; inconsistent naming (`reccuring`) and style. |
| UI quality and redundancy | 3.0 | Polished look, thoughtful contrast and keyboard work. Redundant edit paths, repeated SVG markup, dead CSS, inconsistent copy. |
| File size and modularity | 2.5 | `view-spending.js` (1,671 lines), `app.css` (3,589 lines), `AbstractCsvRepository` (620 lines) are too large. Feature code sits in the wrong module. |

---

## 2. What is working well

- **Clear architecture and docs.** README, `docs/frontend.md` and the `ia/` prompts explain the design and its history. The documented frontend dependency rules hold: `state.js` imports nothing, `utils.js` only imports `state.js`, views never import `app.js`, and the only view-to-view import is the documented one.
- **Backend layering.** Controllers are thin, services hold the rules, repositories own the files. Requests and responses are records. Errors go through `ProblemDetail`.
- **Safe file writes.** Rewrites go through a temp file and `Files.move(...)`. Snapshots are taken before destructive operations, and startup stops if a backup fails.
- **Dependency-free CSV and tolerant OFX parsing**, with tests for quoting, BOMs, SGML and XML, encodings and legacy formats.
- **Migrations are isolated** (one class per legacy format) and each has its own test.
- **Security hygiene in the UI.** `esc()` is applied consistently, colours go through `safeColor()` (hex only), and `categoryPalette()` enforces WCAG-style contrast. The inline arithmetic parser avoids `eval`.
- **Tests exist where they matter.** 15 test classes and 92 test cases passed in the last Surefire report, including an HTTP integration test.

---

## 3. Findings – summary

Severity: **High** = wrong or lost data, or a broken user flow. **Medium** = real maintenance or design risk. **Low** = polish or hygiene.

| ID | Severity | Area | Finding |
| --- | --- | --- | --- |
| F-01 | High | Correctness (WIP) | Category change from the transaction edit UI is not persisted |
| F-02 | High | Data integrity | Category-groups migration rewrites three files non-atomically; a crash leaves ids half-remapped and the migration does not re-run |
| F-03 | Medium | Data integrity | Category id change and delete rewrite up to 5 files with no commit point and no concurrency guard across services |
| F-04 | High | Modularity / duplication | `AbstractCsvRepository` repeats the same read-modify-write scaffold 7 times (~300 lines) |
| F-05 | Medium | Duplication | Migrators copy the same helpers and atomic-write code 4 times |
| F-06 | High | Modularity | `view-spending.js` is 1,671 lines and contains the Planned feature, an expression parser and the histogram |
| F-07 | Medium | Modularity / CSS | `app.css` is a 3,589-line monolith with 13 unused classes and 12 `!important` overrides |
| F-08 | Medium | Coherence (docs) | README and in-app text disagree with the code (launcher name, "four CSV files", recurring/To-spend semantics, test count, incomplete REST table) |
| F-09 | Medium | Coherence (design) | Recurring costs are keyed by title and planned items by list position; neither is a stable identifier |
| F-10 | Medium | Correctness | Split in the transaction editor does not check that the two parts add up to the original amount, and writes the new row before updating the original |
| F-11 | Low | Correctness | A bill id typed as `0` is blanked on the next load |
| F-12 | Medium | Coherence (errors) | Exception types and HTTP mapping are inconsistent between layers (`IllegalStateException` → "Import failed", `ResponseStatusException` in a service) |
| F-13 | Medium | Concurrency | Locks are per service instance and some services lock each other from outside; cross-service writes are not coordinated |
| F-14 | Medium | Test gap | Production update path (7-arg, used by the controller) is not covered for the category field; the tests exercise the old overloads |
| F-15 | Low | Dead code | `CategoryService.findById`, 3- and 4-arg `updateTransaction` (test-only), duplicated `backupBeforeChange`, duplicated file-name lists |
| F-16 | Medium | UI redundancy | Three different edit UIs for a transaction; two edit buttons in the same table row |
| F-17 | Low | UI redundancy | Repeated inline SVG icons, repeated markup, repeated pluralisation, duplicated split-balancing logic |
| F-18 | Medium | State management | Module-level `let` variables in views sit beside a shared `state.js`, contrary to the documented convention |
| F-19 | Medium | UX | The Planned "+" button writes a record with the placeholder title "New planned spending" and amount 0 before the user confirms |
| F-20 | Low | UI copy | Inconsistent terminology (Name/Title/Transaction, Ref./Reference/Bill), heading case and punctuation, hard-coded EUR and `en-GB` |
| F-21 | Medium | Accessibility | Modal dialogs have no focus trap and do not restore focus on close |
| F-22 | Low | Standards | No lint, format or JS test tooling; mixed CRLF/LF line endings; launcher scripts hard-code a path and a placeholder PID |
| F-23 | Low | Performance | Whole-file reads on every request and repeated O(rows × transactions) scans in the UI (acceptable at personal scale) |
| F-24 | Low | Security / privacy | No authentication (documented); CSV formula injection when files are opened in spreadsheets; the project folder contains real financial data |

---

## 4. Detailed findings and recommendations

### F-01 – Category change is not saved from the transaction editor (High, WIP)

**Where:** `TransactionService.updateTransaction(long, long, String, String, String, BigDecimal, SplitValues)` lines 166–231, update map at 216–220; `TransactionController.update` lines 53–63; `utils.js` `saveTransactionEdit` lines 423–448; `view-transactions.js` and `view-spending.js` inline editors.

**Problem:** the editor sends `categoryId` to `PUT /api/transactions/{id}`. The 7-arg service method validates the category and returns a `Transaction` with the new `categoryId`, but the `updateRow` call only writes `Title`, `Description`, `Bill_Id` and `Amount`. `Category_Id` is never written. The user sees "Transaction updated." and the old category returns on the next load.

The existing `TransactionUpdateTest` case for the 7-arg path (`splitsATransactionIntoTwoRows`, `updatesTheTitleAndAmount`) keeps the category at 10, so it cannot detect the omission.

**Recommendation:**
1. Add `"Category_Id", Long.toString(categoryId)` to the map at line 216.
2. Add a test that changes the category through the 7-arg overload and reloads the repository.
3. Make the update path a single method (see F-14) so the 3-arg and 4-arg overloads stop drifting from production.

### F-02 – Category-groups migration can leave ids half-remapped (High)

**Where:** `LegacyCategoryGroupsMigrator.migrate` lines 103–109. The three `writeAtomically` calls run one after another.

**Problem:** `categories.csv` is rewritten first. If the process stops before `transactions.csv` and `defaultcategories.csv` are written, the next start sees a current-format categories file, skips the migration, and the transactions keep the old ids. The remap is not idempotent, so re-running it would also be wrong. The rolling backup makes recovery possible, but it is a manual procedure and the app does not say so.

**Recommendation:**
- Stage all three rewritten files in temp files first, then move them into place in a fixed order.
- Write a marker file (for example `.migration-category-groups-v1`) after the moves, and check it at startup, so a partial state is detected and reported instead of silently accepted.
- At minimum, log a clear error at startup if the categories file is in the new format but a transaction references an unknown id.

### F-03 – Multi-file operations have no commit point (Medium)

**Where:** `CategoryService.rewriteId` lines 104–145 and `removeCategory` lines 160–183, which update transactions, default rules, recurring costs, planned spending and categories one after another. `changeId` and `delete` lock only `transactionService` and `defaultCategoryService`, not `ReccuringCostsService` or `PlannedSpendingService`.

**Problem:** a failure in the middle leaves references pointing at ids that no longer exist. Recurring and planned writes can interleave with an id change.

**Recommendation:**
- Document the failure mode in `docs/`, and add a "restore from snapshot" step to the error message.
- Introduce one `LedgerLock` (or a single service that owns all category-referencing writes) so id changes and category deletes exclude every writer.
- Longer term, a small write-ahead manifest would make these operations recoverable without the snapshot.

### F-04 – `AbstractCsvRepository` duplicates the read-modify-write scaffold (High)

**Where:** `replaceLongValue` (110), `updateRows` (162), `updateRowsByText` (209), `deleteRowsByText` (255), `deleteLongValue` (293), `updateRowAt` (333), `deleteRowAt` (386). Each one re-implements: lock, `ensureExists`, `readRows`, `checkHeader`, copy the header, walk the rows, skip blanks, `pad`, copy and set columns, count, `writeRows`, and the same `IOException` mapping. That is about 300 of the file's 620 lines.

**Recommendation:** introduce one private template method, for example:

```java
private int rewrite(RowPredicate match, RowEdit edit, boolean remove)
```

Each public method then becomes a few lines. Keep the public API unchanged so no service has to move. Add a unit test per public method before refactoring, which the existing `CsvUtilsTest` and repository coverage only partly provide.

### F-05 – Migrators copy each other (Medium)

**Where:** `isBlank` (`LegacyCategoryGroupsMigrator` 192, `LegacyTransactionsMigrator` 145, `LegacyDefaultCategoriesMigrator` 89, `PlannedSpendingMigrator` 108); `writeAtomically` (201, 97, 98, 117); `matchesLegacyHeader` (163, 72, 95); `pad` (184, 137); `read` (157, 57, 43, 49).

**Recommendation:** extract a package-private `CsvFiles` helper with `read`, `writeAtomically`, `isBlankRow`, `padTo` and `headerMatches(ignoreCase)`. Note the inconsistency to resolve while doing so: `LegacyTransactionsMigrator` compares headers case-sensitively with `List.equals`, while the others ignore case.

### F-06 – `view-spending.js` is a 1,671-line module doing four jobs (High)

**Where:** histogram and period model (lines 255–824), detail panel (992–1115), Planned section (1171–1534), and the arithmetic expression parser (1252–1348, nested inside the Planned area).

**Recommendation:** split into:

| New module | Contents |
| --- | --- |
| `view-spending.js` | Period model, histogram, legend, filter and period navigation |
| `spending-detail.js` (or inside the view) | Transaction detail panel (about 130 lines) |
| `view-planned.js` | Planned cards, totals, editor modal and draft storage |
| `expression.js` (in `utils`) | `evaluateArithmeticExpression`, with its own unit tests |

`view-planned.js` needs its own `init`/`render` pair, following the convention in `docs/frontend.md`, and should be called from `app.js`. The spending view then stops owning planned data and the spending summary cards no longer depend on planned internals.

Also consider splitting `renderHistogram` (about 230 lines) into axis, bars, earnings line and overspend markers, each a small function.

### F-07 – `app.css` is a 3,589-line monolith (Medium)

**Findings:**
- 13 classes appear in the CSS but nowhere in the markup or JS: `donut-category`, `eyebrow-dot`, `hero-line`, `hero-lines`, `hero-panel`, `hero-panel-foot`, `hero-panel-top`, `hero-text`, `mock-amount`, `mock-chip`, `panel-badge`, `panel-label`, `pulse-dot`. These look like leftovers from an earlier hero design.
- 12 `!important` declarations, including hard-coded `#C0392B` where the file otherwise uses `var(--…)` tokens.
- 69 literal hex colours in the stylesheet, and 28 more in JS (`#152621`, `#5F6D68`, `#EFEAE0`, `#E6E0D3`, `#A8A29E`, …) that duplicate design tokens.
- Section comments are present, so the structure is intended but not enforced by files.

**Recommendation:**
- Delete the 13 dead rules after a visual check.
- Split by layer without a build step, using several `<link>` tags or `@import`: `tokens.css`, `base.css`, `components.css` (buttons, fields, chips, modals, tables), `layout.css`, and one file per view or chart.
- Move the chart colours used in D3 into a single `CHART` constant in JS or read them from CSS custom properties with `getComputedStyle`, so the palette has one source.
- Replace the `!important` overrides with more specific selectors, or document why each is needed.

### F-08 – Documentation and copy disagree with the code (Medium)

| Location | Claim | Reality |
| --- | --- | --- |
| `README.md` line 100 | "double-click `start-server.cmd`" | The file is `raccoonbank.cmd`. Line 404 repeats the wrong name. |
| `README.md` line 242 | "90 tests" | The last Surefire report sums to 92 test cases. |
| `README.md` lines 137–140 | "Recurring costs is the sum of the expected costs; To spend is that sum minus what has been spent; positive entries are excluded from both" | The card shows the *remaining* amount with the subtitle "remaining of €X". To spend is `gains − spent + remaining` (`view-spending.js` line 469), so gains are included. |
| `index.html` line 59 | "just four CSV files" | There are five data files, including `planned_spending.csv`. |
| `README.md` API table (335–346) | Lists 8 endpoints | The API also has `/api/categories` (POST, PATCH, DELETE), `/api/planned-spending` (GET, POST, PUT, DELETE), `PUT /api/transactions/{id}` (with split), `PUT /api/transactions/category` and `PUT`/`DELETE /api/reccuring-costs?title=`. |
| `docs/frontend.md` `utils.js` row | "formatting, escaping, colors, dates, localStorage, toasts and small shared DOM/HTML helpers" | `utils.js` also contains the transaction editor markup and save logic (`renderDetailEditRow`, `saveTransactionEdit`), which are view code. |
| `raccoonbank.cmd` | Prints "kill the server with `taskkill.exe /PID 12345 /F`" | `12345` is a literal placeholder shown to the user as if it were a real PID. |

**Recommendation:** fix these in one pass, then add a short "docs checklist" to `docs/` for future changes. Generate the REST table from the controllers or at least check it against them.

### F-09 – Identifiers are not stable (Medium)

- **Recurring costs** are keyed by `Title` (`PUT /api/reccuring-costs?title=…`, `DELETE …?title=…`). Renaming a cost is an update by title, and titles containing `/` needed a separate query-string endpoint. Two entries cannot share a title (correctly enforced), but the key is free text the user can edit.
- **Planned spending** is keyed by its position in the sorted list (`PUT /api/planned-spending?index=n`). The frontend resolves the index from the last loaded list. A second browser tab or a change in due date can make the index point to another item. `PlannedSpendingService.update` also re-sorts on every call.
- **Transactions** have an `Id` column, which is the right model.

**Recommendation:** add an `Id` column to `reccuringcosts.csv` and `planned_spending.csv` through a versioned migration in the same style as the existing ones, and key the API by that id. Then remove the query-string twins of the title endpoints and the index parameter. Until then, document the limitation.

### F-10 – Split can produce inconsistent totals (Medium)

**Where:** `TransactionService` 7-arg method, the `split` branch at lines 192–214. The new row is appended before the original is updated (line 204 before 216), and the two amounts are never checked against the original total. The frontend keeps them in sync (`syncModalAmounts`), but the API does not enforce it.

**Recommendation:**
- Validate on the server that the two amounts sum to the original amount, with a clear error message, and test it.
- Compute the new row and the updated original in memory, then write both in one rewrite (or use the same `rewrite` helper from F-04) so a failure cannot leave a split without its original change.

### F-11 – Bill id `0` is erased (Low)

**Where:** `TransactionRepository.billId` lines 55–58. The comment says the old integer sentinel `0` meant "no bill". Bill ids are now free text, and the import explicitly accepts any text ("Bill ids may contain any text"), so a user who types `0` as a reference loses it on the next load.

**Recommendation:** run the sentinel conversion once in a migration (the `Bill_Id` column of the legacy ledger) and read the value as-is afterwards. Add a test that saves `0` and reads it back.

### F-12 – Error handling is inconsistent (Medium)

- `ApiExceptionHandler.handleServerError` maps **every** `IllegalStateException` to "Import failed" (line 31–34), wherever it comes from. `OfxImportService` is the only source today, but the title is misleading for any future use.
- `DefaultCategoryService.create` throws `ResponseStatusException(CONFLICT)` from the service layer (line 61), while all other services throw `IllegalArgumentException` (400). Services should not know about HTTP.
- `ApiExceptionHandler` hard-codes "10 MB" (line 22), duplicating `application.properties` and `MAX_FILE_SIZE` in `view-import.js`.
- `ReccuringCostsController` exposes the same operation twice (path and query variants of `PUT` and `DELETE`); see F-09.

**Recommendation:** define one domain exception hierarchy (for example `NotFoundException`, `ConflictException`, `ValidationException`) and map it once in the handler. Read the size limit from `spring.servlet.multipart.max-file-size` or document it as the single constant. Remove the duplicate endpoints once F-09 is done.

### F-13 – Concurrency model is fragile (Medium)

- Each repository has its own `ReentrantLock`, so reads and writes of the same file are serialised only inside one repository instance.
- Services use `synchronized` on `this`, and `CategoryService` locks other services from outside (`synchronized (transactionService)`). This works, but the rule is implicit and easy to break.
- `ReccuringCostsService` and `PlannedSpendingService` have no lock that `CategoryService` takes.
- `PlannedSpendingService.create` computes `rowIndex = repository.findAll().size()` and appends in two steps; a concurrent append between them makes the returned entry wrong.

For a single-user app the practical risk is low, but the code suggests more guarantees than it gives.

**Recommendation:** put all writes behind one application-level lock (or a small `LedgerWriter` service), and document the rule in `docs/`. Make `create` return the row it wrote from inside the locked section.

### F-14 – Tests cover the wrong path (Medium)

`TransactionUpdateTest` exercises the 3-arg and 4-arg overloads (lines 49, 62, 66, 71), which the controller never calls. The production path (7-arg) is tested only with the category unchanged (10 → 10). That is why F-01 is not caught.

**Recommendation:** test through the controller (MockMvc or the existing HTTP integration test), with a category change on every editable endpoint. Remove the test-only overloads (F-15) so tests and production share one path.

### F-15 – Dead code and duplicated sources of truth (Low)

- `CategoryService.findById()` (line 67) has no caller.
- `TransactionService.updateTransaction` 3-arg (line 113) and 4-arg (line 122) are used only by tests.
- `DataBackupService.backupOnStartup` and `backupBeforeChange` (lines 49 and 56) have identical bodies.
- The data-file list exists in three places: `DataBackupService.DATA_FILES`, `DataInitializer.FILES`, and the file-name literals in each repository.
- The default category colour `#78909C` appears in `CategoryService.DEFAULT_COLOR` (line 26), `CategoryRepository` (line 29), `index.html` (line 694) and `CategoryService` again by convention.
- `normalize`, `normalizeName`, `normalizeTitle`, `trimToEmpty` and `normalizeRuleText` implement the same whitespace rule in five services and two JS modules.
- `OfxImportService` uses fully qualified names inline (`java.util.stream.Collectors` at line 59, `java.time.LocalDate.of` at lines 143–144) while other classes import them.

**Recommendation:** delete the dead methods, keep one `DataFiles` constant class (or an enum), one `TextNorm.collapseSpaces` helper and one colour constant.

### F-16 – Three edit UIs for one transaction (Medium)

A transaction can be edited in three ways:

1. The **Transactions** table, "Edit" text button, which opens the modal (`tx-modal-edit-btn`).
2. The **Transactions** table, pencil icon, which expands an inline row (`tx-edit-btn`).
3. The **Spending detail panel**, pencil icon, which expands an inline row (`detail-edit-btn`).

Options 2 and 3 share `renderDetailEditRow`, but the modal has its own fields, split support and amount syncing. The Transactions row also shows two adjacent edit controls with the same purpose.

**Recommendation:** keep one editor (the modal, which also supports split) and open it from every place that now shows an inline editor. Remove the inline row and the duplicate button. This also removes the `state.editingTransactionId` coupling between views.

### F-17 – Repeated markup, icons and logic (Low)

- The pencil icon path appears 3 times, the "back" chevron 7 times, the "Import OFX" icon 3 times, and the empty-pig illustration twice in `index.html`. Each is 200–400 characters.
- Pluralisation (`count + (count === 1 ? ' transaction' : ' transactions')`) appears more than 14 times across the views.
- The split-balancing algorithm exists twice: `syncModalAmounts` (`view-transactions.js` 343–361) and `syncSplitAmounts` (`view-import.js` 294–326).
- The tooltip clamping code (`Math.min(Math.max(event.clientX, 90), window.innerWidth - 90)`) is copied three times in `view-spending.js`.
- The "transaction table row" template appears in three views with small variations.
- The two modals in `index.html` repeat the same head and close button markup.

**Recommendation:**
- Move the icons to one SVG sprite file (`<svg><use href="#i-pencil"/></svg>`). This works without a build step.
- Add `plural(count, 'transaction')` in `utils.js`.
- Share one `balanceAmounts(group)` function between the modal and the import table.
- Render transaction rows from one function in `utils.js` or a small `transaction-rows.js`.

### F-18 – State management is split (Medium)

`docs/frontend.md` says shared state lives in `state.js`, and that views keep their own data only when it is not shared. In practice:

- `view-transactions.js` keeps `transactionPage`, `editingModalId`, `editingModalTransaction` and `splitTotal` at module level (lines 17, 269–271).
- `view-spending.js` keeps `editingPlannedIndex` (line 1175).
- `view-import.js` keeps `splitGroupSeq` (line 14).
- `view-admin.js`, `view-transactions.js` and `view-spending.js` each store their callback in a module-level `let` with a default no-op (lines 284, 579, 1540).

This works, but it is inconsistent with the documented convention and makes the views harder to reset (for example `resetImportState` cannot reset the module-level counter).

**Recommendation:** move view-scoped state into an explicit object per view (`const txView = { page: 1, … }`) so it is visible and resettable, and keep callbacks in one `options` object passed to `init`.

### F-19 – "+" creates a record before the user has typed anything (Medium)

`addPlannedSpending()` (`view-spending.js` ~1437) POSTs a record with the title "New planned spending" and amount 0, then opens the editor on it. The README documents this as intended ("creates a new entry immediately"), but a user who cancels leaves a placeholder in `planned_spending.csv`, and the Planned totals change immediately.

**Recommendation:** open the editor with the remembered draft and create the record on Save. If an immediate record is kept for some reason, delete it when the dialog is cancelled without changes. Either way, make the README and the UI agree.

### F-20 – Copy, terminology and formatting (Low)

- **Terminology:** the same field is "Name" (transactions table), "Title" (editor, import), "Transaction" (recent table), "Ref." (table), "Reference" (editor), "Bill" and "Bill identifier" (import), and "Bill id" (README). Pick one set: *Title*, *Description*, *Reference* (`Bill_Id` in the CSV).
- **Recurring vs reccuring:** the UI says "Recurring", the code, API, CSV file and DOM ids say `reccuring`. Keep the wire format if needed, but add a note in the README and use the correct spelling in new code.
- **Heading case and punctuation:** "Expected Day", "Expected Amount", "Total Expected" are Title Case; "Bank date", "Total spent" are sentence case. Page titles mix "Transactions.", "Administration.", "Review your import".
- **Hard-coded locale and currency:** `money` uses `en-GB` and `EUR`, and `toLocaleDateString('en-GB')` is repeated in many places. Acceptable for a personal app, but centralise it in `utils.js`.
- **Inconsistent amount inputs:** the transaction editor uses `type="number"`, the Planned editor uses a text field that accepts expressions. Pick one behaviour and document it.
- **Manual cache-busting:** `index.html` uses `app.css?v=27` and `app.js?v=35` while the server already sends `Cache-Control: no-cache`. Remove the query strings or keep one mechanism.
- **Indentation** inside the Planned header and the histogram section of `index.html` is irregular.

### F-21 – Modal accessibility (Medium)

The transaction and Planned dialogs use `role="dialog" aria-modal="true"`, and Escape closes them, which is good. But focus is not trapped inside the dialog (Tab can reach the page behind it), and focus is not returned to the button that opened it on close. The chart segments are keyboard-accessible, which is good.

**Recommendation:** add a small focus-trap helper for `.modal-backdrop`, restore focus on close, and add an automated check (for example axe) to a later test pass.

### F-22 – Tooling and standards (Low)

- **No lint, format or type checks** for JS (no ESLint, Prettier or `jsconfig.json`), and no tests for the JS modules. Pure functions such as `categoryPalette`, `importRowKey`, `evaluateArithmeticExpression` and `splitTitleAndDate` are good candidates for Node's built-in test runner.
- **Line endings:** 61 source files are LF-only and 5 are CRLF. Git reports "LF will be replaced by CRLF" for the modified files. Add a `.gitattributes` and an `.editorconfig` and normalise once.
- **`raccoonbank-update.cmd`** hard-codes `d:\Projects\raccoonbank\pom.xml`, calls the system `mvn` instead of the included `mvnw.cmd` (which the README says is the only requirement), and is currently modified.
- **`scripts/mlgrate_transactions_split_title.py`**: the file name looks like a typo for "migrate".
- **Java style:** consistent with a common style, but there is no Checkstyle or Spotless. Add one if the code keeps growing.
- **CI:** none. A workflow running `mvnw verify` and the JS tests would catch F-01 on the next push.

### F-23 – Performance (Low)

At personal scale this is fine, but the patterns will hurt as the ledger grows:

- Every request reads and parses the full CSV file (`findAll`). `TransactionService.updateTransaction` calls `findAll` on two repositories several times per call.
- `reccuringSpent(title)` scans all transactions and is called once per row and again in the summary (`view-reccuring.js`, `view-spending.js`).
- `updateImportSummary()` rebuilds the set of saved transaction keys on every keystroke in the import table.
- `OfxParser.field()` and `decodeEntities()` compile a regex on every call.

**Recommendation:** cache the parsed ledger in the repositories with invalidation on write, compute `reccuringSpent` per render once with a map, cache the saved-key set after each load, and hoist the regexes to constants.

### F-24 – Security and privacy notes (Low)

- The app has no authentication. This is documented and acceptable for a localhost tool, but the README should say that binding to `0.0.0.0` would expose it, and the server should bind to `127.0.0.1` by default.
- Bank titles are written into CSV without neutralising leading `=`, `+`, `-` or `@`. Opened in a spreadsheet, such a cell can run a formula. Prefix such values with an apostrophe on export, or document the risk.
- The project folder contains real financial data: `data/` (ignored by git) holds the ledger, several backup snapshots and older copies such as `transactionsold.csv` and `restored-real-…`. Do not zip or share the project folder as-is.

---

## 5. Modularity and file size

Line counts from the working tree.

### 5.1 Largest files

| File | Lines | Verdict | Action |
| --- | ---: | --- | --- |
| `static/css/app.css` | 3,589 | Too large | Split by layer and view; delete dead rules (F-07) |
| `static/js/view-spending.js` | 1,671 | Too large | Extract Planned, detail panel and expression parser (F-06) |
| `static/index.html` | 1,009 | Large but static | Move icons to a sprite; deduplicate modals and empty states (F-17) |
| `static/js/view-import.js` | 693 | Large | Extract split logic and draft reading |
| `static/js/view-transactions.js` | 667 | Large | Extract the modal editor (F-16) |
| `csv/AbstractCsvRepository.java` | 620 | Too large for its role | Template method for read-modify-write (F-04) |
| `static/js/view-home.js` | 506 | Acceptable | Optionally split donut and cash-flow charts |
| `static/js/utils.js` | 449 | Mixed responsibilities | Split `colors.js`, `expression.js`, and move transaction-editor code into a view-level module |
| `service/TransactionService.java` | 266 | Acceptable | Simplify after F-01 and F-10 |
| `service/CategoryService.java` | 249 | Acceptable | Coordinate writes (F-03) |

### 5.2 Modularity observations

- **Backend packages are well chosen** (`config`, `csv`, `domain`, `ofx`, `repository`, `service`, `web`). The problem is inside `csv` and `config`, not the package split.
- **Frontend modules follow the documented graph**, but the boundary "views own their feature" breaks for Planned, which lives in the spending view, and for transaction editing, which lives in `utils.js`.
- **Controllers are small and consistent**, which is good. The planned and recurring controllers each define their own request/response records inline, which is fine at this size.
- **Test files** are reasonable in size. `RaccoonbankIntegrationTest` (378 lines) is the largest and is the right place for end-to-end behaviour.

---

## 6. Prioritised action plan

### P0 – now (correctness)
1. Fix F-01 (one line) and add the category-change regression test (F-14).
2. Add the server-side split-sum check (F-10).

### P1 – next (data integrity and docs)
3. Make the category-groups migration staged with a marker file (F-02).
4. Put all category-referencing writes behind one lock (F-03, F-13).
5. Fix the bill id `0` behaviour (F-11).
6. Correct the README and in-app copy (F-08), including `raccoonbank.cmd`, the test count, the REST table and the To-spend description.
7. Remove the dead code listed in F-15.

### P2 – maintainability (backend)
8. Template method for the CSV repository (F-04).
9. Shared `CsvFiles` helper for the migrators (F-05).
10. One domain exception hierarchy and one handler (F-12).
11. Single source for file names, colours and whitespace normalisation (F-15).

### P3 – maintainability (frontend)
12. Extract `view-planned.js`, `expression.js` and the detail panel from `view-spending.js` (F-06).
13. Split and clean `app.css` and delete the 13 dead classes (F-07).
14. Move transaction-editor code out of `utils.js` and make the modal the only editor (F-16).
15. Icon sprite, `plural()` helper and one split-balancing function (F-17).
16. Move view-scoped state into explicit objects (F-18).

### P4 – UX and accessibility
17. Create Planned items on Save instead of on "+" (F-19).
18. Unify terminology, heading case and amount input behaviour (F-20).
19. Add focus trap and focus restore to the dialogs (F-21).

### P5 – tooling
20. Add `.editorconfig`, `.gitattributes` (normalise to LF) and a launcher that uses `mvnw.cmd` with a relative path (F-22).
21. Add ESLint + Prettier (or at least `node --check`) and unit tests for the pure JS helpers (F-22).
22. Add a CI workflow running `mvnw verify` and the JS tests (F-22).
23. Bind to `127.0.0.1` by default and neutralise spreadsheet formulas on export (F-24).

### P6 – longer term
24. Add stable `Id` columns to `reccuringcosts.csv` and `planned_spending.csv` through a versioned migration, and key the API by id (F-09).
25. Cache the parsed ledger and simplify per-keystroke work in the import view (F-23).

---

## 7. Limits of this review

- The application was not started and the test suite was not re-run. Findings marked as bugs come from reading the code paths; F-01 in particular should be confirmed with a test before it is fixed.
- The last Surefire report pre-dates some of the uncommitted test changes; the test count is therefore approximate.
- Visual design and contrast were assessed from the code (CSS tokens and `categoryPalette`), not from rendered screenshots.
- No dependency audit was run (`pom.xml` uses the Spring Boot 4.1.2 parent; the frontend vendors jQuery 3.7.1 and D3 7.9.0).
