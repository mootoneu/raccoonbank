# Documentation checklist

Use this when a change touches behaviour, an API endpoint or a data file. Keeping the docs in
sync is part of the change, not a separate task.

- [ ] **README features and semantics** — does the description still match what the UI shows?
  Check the summary cards, recurring/To-spend wording and localStorage drafts in particular.
- [ ] **Data files** — if a column was added or renamed, update the file's section in the README,
      the seed file and the migration notes.
- [ ] **REST API table** — compare every method/path with the controllers in
      `src/main/java/com/raccoonbank/web/`. Generate the table from the mappings or check it by
      hand; add/remove rows in the same commit as the endpoint.
- [ ] **Launcher and build instructions** — launcher file name, `mvnw` commands and test counts.
      Run both `mvnw.cmd test` and `node --test src/test/js/*.test.mjs` before quoting numbers.
- [ ] **Concurrency** — a new mutating service method must run inside `LedgerLock`; update
      `docs/concurrency.md` if a method writes several files.
- [ ] **Frontend module map** — `docs/frontend.md` lists every module, its exports, the callback
      wiring and the stylesheet layers. New modules and callbacks go in the same commit.
- [ ] **In-app copy** — `index.html` headings, aria labels and explanatory text (including the
      number of CSV files) must agree with the README.
- [ ] **Review fixes** — add a short entry to `review-fixes.md` when a review finding is closed.

A quick way to check the API table is to grep the mappings:

```bash
grep -R "@\(Get\|Post\|Put\|Patch\|Delete\)Mapping" src/main/java/com/raccoonbank/web
```
