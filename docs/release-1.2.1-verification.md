# 1.2.1 backup hotfix verification

## Scope

Based on the released `v1.2.0` (`7b624637`), not current main. Fixes #264 without
bringing the normalized persistence work or changing the database format.

The GUI now asks HSQLDB 2.5.0 for a blocking file snapshot, then uses the existing
backup service to write a closed ZIP to a sibling temporary file before replacing
the destination. The snapshot includes engine-selected files rather than requiring
optional `.backup`, `.log`, `.data` and `.lobs` files unconditionally. The source
connection stays open. Existing legacy GUI extraction can read the new archive;
the extra JSON manifest is already supported by the CLI and ignored by the GUI.
Failures propagate to an error dialog and do not add a successful history entry.

HSQLDB's BACKUP command implicitly commits the issuing session. A regression test
initially demonstrated that an unfinished write would be committed. The hotfix
therefore checks the issuing session's transaction size and refuses backup while
there are uncommitted writes, leaving those writes available for rollback. It
must not silently commit accounting changes merely to make a backup.

## Automated coverage

`LiveDatabaseBackupServiceTest` uses genuine HSQLDB file databases:

- Reproduction of #264: no optional `.backup` file, valid ZIP and restored data.
- Committed updates since CHECKPOINT, CACHED and MEMORY tables, Unicode and a
  256 KiB binary LOB; byte-for-byte restored content and entry CRC checks.
- MEMORY-only database without optional data files.
- Repeated snapshots and replacement of an existing archive.
- Continued writes to the original database after backup.
- Uncommitted transaction rejection without implicit commit or publication.
- Closed connection with and without an existing backup; old bytes preserved.
- Invalid output locations; no partial output, original database still usable.
- Actual GUI factory metadata and round trip using the legacy GUI ZIP extractor.

`SSBackupDialogIntegrationTest` runs with a display and exercises the real chooser
orchestration, factory and history: successful restorable backup, visible failure
with false return/no success history/unchanged previous file, and cancellation.
CI explicitly runs these three tests on Linux/Xvfb, Windows and macOS PR jobs.

## Local verification (Linux / Java 21)

- `mvn clean install`: PASS before adding the three display integration tests.
- `xvfb-run -a mvn clean install -Djava.awt.headless=false`: PASS with all changes.
- Targeted backup tests: 11 new service/factory tests, 3 new GUI integration tests,
  plus 4 existing backup service and 2 serialization compatibility tests: PASS.
- `java scripts/CliSmokeTest.java target/bokfri-1.2.1-jar-with-dependencies.jar`: PASS.
- `mvn checkstyle:check -q`: PASS under existing project policy (legacy findings
  are not treated as build failures).
- `git diff --check`: PASS.

An initial combined build/smoke command exceeded its outer tool timeout after the
build had passed. The standalone CLI smoke was subsequently run and passed.
Native Windows/macOS execution and installer qualification depend on CI; local
Linux checks alone are not a claim that those platforms have passed.

## CI build-tool follow-up

The first PR run (`46381963948`) failed on macOS before tests at the inherited
`ideauidesigner-maven-plugin`: its bundled IntelliJ 7.0.3 compiler conflicted with
212.x dependencies (`NoSuchMethodError` in `Utils.getRootContainer`). Linux and
Windows were cancelled by matrix fail-fast, not independently confirmed failures.

Backported only the pinned JetBrains Ant forms-instrumentation configuration from
main (original fix `07e6ba93`), without accounting/persistence changes. The old
plugin is removed, and the existing Ant plugin runs the matching 212.x compiler
at `process-classes`. Disabled PR matrix fail-fast so every platform reports its
own result. A fresh, initially empty Maven repository full Linux/Xvfb clean
install passes all 607 tests; assembled CLI smoke also passes again. Native
platform results still require the new CI run.

No release tag or published release is created by this change. Keep a private,
cleanly closed copy of the original database before restoring any backup. This
hotfix prevents new broken backups; it does not reconstruct missing log data in
previously incomplete archives or redesign the destructive legacy GUI restore.
