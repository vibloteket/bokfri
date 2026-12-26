# Native Bokfri v1.3.0 format-2 fixtures

These synthetic fixtures were generated with Java 21 and a JAR built from the unmodified
release tag `v1.3.0` (commit `3b209fb70d421449270e20f80bbaed061862332a`). No
older database was used to initialize the source.

Starting from an empty `--data-dir`, the release CLI ran `company create` for
`Synthetic v1.3.0 Migration Fixture` (ID 1), then `year create` with
`{"from":"2026-01-01","to":"2026-12-31","accountPlanId":0}` (ID 2).
`voucher create` posted voucher 1, dated 2026-02-14 and described as
`Synthetic native format 2 sale`, with debit 125.50 on 1930 and credit 125.50 on 3001.

- `database-v1.3.0.zip`: the three closed `JFSDB.*` files directly from the data directory.
- `backup-v1.3.0.zip`: the original archive from the release's `backup create`, including
  `backup.info` and the manifest recording data format 2.
- The JSON files are the three report outputs captured using the same release CLI,
  after removing the `selection` envelope (which contains the temporary path).

Tests extract or restore copies into temporary directories and do not write to these fixtures.
`sha256sum -c SHA256SUMS` verifies the frozen artifacts.
