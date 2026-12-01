# 1.2.1 merge-back verification

Date: 2026-12-01

Merge inputs: main `e95f2e1c` and release/1.2.1 `d5773ff4` (published v1.2.1).

The merge preserves main's normalized accounting features and resources, its GUI-form compiler configuration and `awt.headless` test property, and brings back the release backup and voucher-refresh changes. New GUI regressions run alongside existing GUI CI coverage. The legacy properties-file encoding is preserved.

## Initial blocker and bounded fix

The repaired trigger installation exposed a lock inversion in `BokfriCliCompanyCreateTest.failedWriteRollsBackNewLookupsAndCompanyAndAllowsRetry`: the writer holds an HSQLDB Session monitor and waits for JDBCConnection, while an asynchronous supplier callback holds JDBCConnection and waits for Session through `SSDB.triggerAction` / `SSSupplier` / `getCurrentCompany` / `getCompany`. A JVM thread dump confirmed one Java-level deadlock. Baseline main passed all three company tests; the initial merge's full build timed out after 20 minutes.

On maintainer approval, all 65 local trigger definitions now use `QUEUE 0`, keeping callbacks on the writing thread rather than redesigning the trigger system during the database migration. Existing databases drop and recreate these triggers on open. Swing voucher refresh still marshals work to the EDT.

A forked-process regression reruns company rollback and retry with a 60-second deadline; it forcibly terminates the child on failure so a lock regression cannot hang the test runner. It failed against the original merge and passed with the synchronous definitions. A definition-contract test requires all 65 callbacks to remain synchronous.

The packaged CLI smoke test additionally exposed customer/supplier callbacks dereferencing unloaded invoice maps. Their cache updates now run only when those optional maps are loaded. A real-database regression covers warm customer/supplier lists with cold invoice caches. No posting logic, database schema, or migration policy changes are introduced.

## Verification

- Original hotfix regression suite under Linux Xvfb: 19 passed.
- Company + hotfix suite after the synchronous change: 24 passed.
- New forked-process regression before fix: expected FAIL after 60 seconds; child terminated.
- First full Linux/Java 21 Xvfb clean coverage build after synchronous change: PASS, 1,909 tests (1,520 unit +389 integration), no failures/errors/skips.
- Packaged CLI smoke after synchronous change: initially FAIL on cold invoice cache; diagnosed and fixed, not ignored.
- Company, trigger and cache suites after cache guard: PASS, 12 tests (9 unit +3 integration).
- Packaged fat-JAR CLI black-box smoke after cache guard: PASS.
- Checkstyle after synchronous change: PASS under the existing non-failing legacy policy, 9,721 findings; not a zero-warning result.
- Final clean coverage build and platform CI: pending at this commit; see PR checks and follow-up verification record before merging.

The first draft merge commit deliberately skipped CI while deadlocked. The fix commit does not skip CI. Published v1.2.1 tag and assets are unchanged; these are main-branch integration fixes, not a replacement release.
