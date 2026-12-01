# 1.2.1 merge-back verification (blocked)

Date: 2026-12-01

Merge inputs: main `e95f2e1c` and release/1.2.1 `d5773ff4` (published v1.2.1).

The release hotfixes are not in main. This draft merge preserves main's normalized accounting features and resources, its existing GUI-form compiler configuration and `awt.headless` test property, and brings back the release backup and voucher-refresh changes. The new GUI regressions are added alongside main's existing GUI CI coverage. The legacy properties-file encoding is preserved.

## Verification

- `git diff --check`: PASS.
- Linux/Java 21: `xvfb-run -a mvn -B test -Dawt.headless=false -Dtest=LiveDatabaseBackupServiceTest,SSLocalTriggersTest,SSBackupDialogIntegrationTest,SSVoucherGuiRefreshIntegrationTest`: PASS, 19 tests, no failures/errors/skips (15 unit and 4 integration).
- Unmodified main `e95f2e1c`: `mvn -B test -Dtest=BokfriCliCompanyCreateTest`: PASS, 3 tests.
- Merged tree: `mvn -B clean install`: BLOCKED, stopped after the 20-minute command timeout while running `BokfriCliCompanyCreateTest`; no successful full-suite result is claimed.
- Merged tree: focused `mvn -B test -Dtest=BokfriCliCompanyCreateTest` also hangs; JVM thread dump confirms one Java-level deadlock.

## Merge blocker

The repaired trigger installation activates callbacks that interact unsafely with main's company-creation/rollback path. In `BokfriCliCompanyCreateTest.failedWriteRollsBackNewLookupsAndCompanyAndAllowsRetry`, the main thread holds an HSQLDB Session monitor while entering a trigger callback through `SSDB.deleteCompany` / `deleteAccountingYear` and waits for a JDBCConnection monitor. An asynchronous supplier callback holds that JDBCConnection monitor (and SSDB) while waiting for the same Session monitor through `SSDB.triggerAction` / `SSSupplier` / `getCurrentCompany` / `getCompany`.

The release deliberately makes only voucher callbacks synchronous (`QUEUE 0`); changing every other trigger's execution policy would be an additional behavioral fix, not a conflict-only merge. Do not merge this draft until the lock inversion has a reviewed fix and the focused company test plus the full build pass. No release tag or installer is changed by this draft.

CI is deliberately skipped on this known-blocked draft commit to avoid leaving three platform jobs hanging. Remove the skip directive in a follow-up tested commit when the blocker is fixed.
