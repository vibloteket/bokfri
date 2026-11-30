# Bokfri 1.2.1 — voucher-list refresh verification (#266)

This hotfix is based on `release/1.2.1` after backup PR #265 (merge `99662060`).
It does not include normalized-storage development from `main`.

## Reproduction and cause

The original 1.2.0 GUI saves a voucher but leaves the already-loaded voucher list unchanged until restart.
The maintainer reproduced this on Windows; Linux/Xvfb reproduction used the actual new-voucher dialog
and its save button, both for an exercise company and the bundled demo.

`SSDB.createLocalTriggers()` prepared a concatenation of 65 `CREATE TRIGGER` statements. HSQLDB 2.5.0
rejects that prepared statement with SQLState `42581` (`unexpected token: CREATE`). The catch block
silenced the failure, so no trigger refreshed the cached voucher list. The former drop operation used
the same unsupported multi-statement pattern.

## Change

- Install/remove each application trigger with a separate HSQLDB statement, checking existing names
  to support repeated calls and partially installed trigger sets. Unrelated triggers are preserved.
- Log and propagate unexpected trigger-registration/removal failures; startup/import/demo refresh
  must not silently continue with absent updates.
- Run the three voucher triggers with `QUEUE 0`, so callbacks use the writing thread/connection rather
  than racing commit, year changes or database shutdown on a background trigger thread.
- Dispatch voucher-frame updates to Swing's EDT when the writer is not already on that thread.
- Keep the other trigger definitions unchanged. This is not a redesign of every entity cache or #151.

## Automated checks

`SSLocalTriggersTest` covers all 65 definitions, repeated creation, repair of a partially installed set,
repeatable drop/recreate, preservation of unrelated triggers, registration failure propagation and the
three synchronous voucher definitions.

`SSVoucherGuiRefreshIntegrationTest` uses a temporary file database with seeded demo data, the actual
`SSMainFrame`/`SSVoucherFrame`, and `SSVoucherDialog.newDialog`. It fills `SSVoucherPanel` and activates
the actual save button. It is not a physical keyboard/Robot test.

The test asserts SQL/cache/GUI counts after saving **without resetting the cache or reselecting the
accounting year**. It covers the demo, a new company with multiple vouchers, fresh connection/singleton
reopen, another save, and update/delete from a non-EDT writer. Table events must remain on the EDT.
The generated test data contain no reporter database or personal data.

A negative-control run substituted the original release-branch `SSDB.java`: the GUI regression failed
at the first save, with SQL containing the new voucher while the cache still had 4 entries instead of 5.
The fixed implementation passes that same test.

### Commands

```sh
# Full build with all GUI tests enabled on Linux:
xvfb-run -a mvn clean install -Pcoverage -Dbokfri.tests.headless=false

# Focused tests:
xvfb-run -a mvn test -Dbokfri.tests.headless=false \
  -Dtest=SSLocalTriggersTest,SSVoucherGuiRefreshIntegrationTest,SSBackupDialogIntegrationTest

mvn checkstyle:check
java scripts/CliSmokeTest.java target/bokfri-1.2.1-jar-with-dependencies.jar
```

The default `bokfri.tests.headless=true` preserves headless builds; display-dependent tests skip there.
The PR matrix explicitly runs both backup and voucher GUI regression classes with headless mode disabled
on Linux/Xvfb, Windows and macOS.

## Release qualification

Linux test results and CI status are recorded in the PR. Native Windows/macOS GUI and installer results
must not be inferred from Linux/Xvfb. Before release, the maintainer should repeat the original Windows
scenario and confirm that the new voucher appears immediately without restarting Bokfri.

No tag, published release, installer deployment, or forward-port to `main` is performed by this PR.

### Local verification results

- Linux/Xvfb `clean install -Pcoverage -Dbokfri.tests.headless=false`: **612 tests passed**
  (532 unit + 80 integration), zero failures/errors/skips.
- Original-code negative control: GUI regression **failed as expected**, cache size 4 instead of 5
  immediately after the real demo save action. Fixed targeted tests passed.
- Assembled fat-JAR CLI black-box smoke: **passed**. An initial shell budget of 120 seconds interrupted
  the combined style/smoke command; rerunning the CLI smoke with a sufficient timeout completed normally.
- Actual dialog save using the assembled fat JAR and a private disposable copy of the reporter's clean
  database: **SQL/cache/GUI 1 → 2**, with no cache reset or restart. Private data are not committed.
- Checkstyle goal: **passed with 4,437 existing/legacy findings** (`failOnViolation=false`), no findings
  attributed to the new trigger helper. `git diff --check` is clean.
- Preliminary test-harness mistakes (singleton field names, boxed-ID comparison and assuming SQL row
  order) were corrected; they did not require production workarounds.

## Release decision — 2026-11-30

PRs #265 and #267 are merged into `release/1.2.1`. The maintainer tested the isolated
1.2.1 Preview AppImage on Linux and confirmed both immediate new-voucher visibility
and a successful full backup/restore cycle. The maintainer authorized releasing 1.2.1.

The preview's Windows and Linux packaging jobs passed, including their launcher/installer
checks; its macOS packaging job was cancelled, so it is not evidence of a passing macOS
package. All three operating-system PR checks for #267 had passed. A manual repeat of
the original Windows bookkeeping scenario has not been claimed.

The official `v1.2.1` tag uses the production app name, profile and installer identity,
not the isolated Preview identity. The tag workflow must build and check all three official
packages before publishing assets and `SHA256SUMS`. Do not reuse Preview installers as
release assets or bypass a failed packaging gate. The earlier no-tag statements describe
what the hotfix PR itself did, not this subsequent authorized release operation.
