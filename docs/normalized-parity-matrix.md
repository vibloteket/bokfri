# Format 3 migration and recovery evidence (#467)

These results apply to the named fixtures, not to every historical Bokfri/Fribok archive.
See [supported sources](normalized-cutover-checklist.md#verified-historical-sources-not-a-general-support-claim)
for source limitations and [the restore procedure](historical-backup-restore.md) for operator steps.

| Fixture and path | Compared after reopen | Executable evidence |
|---|---|---|
| Released v1.0.1 HSQLDB 1.8 catalog; separately restored full backup; separately upgraded and marked as format 2 | Accounting fingerprints, typed dimensions, payment and stock projections, account-plan catalog. The marked copy is not an independent release fixture. | `FullFixtureMigrationTest`, `NormalizedMigrationServiceTest` |
| Released v1.3.0 native format-2 catalog and full backup | Ledger for account 1930, balance sheet and income statement against the release-captured JSON. The fixture has one posted voucher. | `NativeV130NormalizationTest` |
| Augmented v1.0.1 fixture with VAT vouchers | Exact VAT report JSON and extracted VAT/control PDF text compared with format 2. This does not certify the approval workflow in #465. | `BokfriCliTest#vatReportAndSettlementWorkOnNormalizedStorage` |
| Migrated v1.0.1 fixture with customer and supplier workflows | Invoice/payment/credit links, exact ledger movements and remaining control-account balances; forced ledger-insert failure leaves journal and payment state unchanged before retry. These runs exercise new postings on the migrated catalog. | `BokfriCliTest#normalizedCreditCorrectionReservesRemainingBalanceAndPostsSeparately`, `BokfriCliTest#supplierSideWorksOnNormalizedStorage` |
| Populated format-2 stock fixture with two companies | Legacy and normalized quantities for article A: 25 on hand, 10 reserved, 10 ordered, 15 available. Product PDF text and spreadsheet cells also match. Fractional input refuses in both formats. | `BokfriCliProductStockTest` |
| Abrupt process termination after either activation move | Retained source and extracted rollback ZIP contents match pre-swap catalog hashes; the isolated copy reopens with matching legacy accounting fingerprint; reading the ZIP does not modify it. Staging or active format 3 independently retains its expected fingerprint. | `NormalizedActivationIntegrationTest` |
| Format-3 backup created through the explicit format-3 desktop launcher or CLI | Separate restore and reopen compare the ledger, and in the GUI case also balance sheet and income statement. Existing targets and original archives remain unchanged; strict restore refuses serialized legacy metadata. | `NormalizedApplicationMigratedAccountingGuiTest`, `BokfriCliTest#restoresNormalizedBackupWithoutSerializedMetadataAndRejectsMislabeledCatalog`, `BokfriCliTest#normalizedOnlyBackupCommandsRefuseHistoricalMetadataWithoutReadingAnObjectStream` |

## Reproduce on Linux with JDK 25

```sh
xvfb-run -a mvn -B test -Dawt.headless=false \
  -Dtest='FullFixtureMigrationTest,NormalizedMigrationServiceTest,NormalizedActivationIntegrationTest,NativeV130NormalizationTest,NormalizedApplicationMigratedAccountingGuiTest,LiveDatabaseBackupServiceTest,BokfriCliProductStockTest,NormalizedApplicationVatReportsTest,AccountingDimensionsStagingConverterTest,BokfriCliTest#vatReportAndSettlementWorkOnNormalizedStorage+fullInvoiceToPaymentCycleWorksOnNormalizedStorage+normalizedCreditCorrectionReservesRemainingBalanceAndPostsSeparately+supplierSideWorksOnNormalizedStorage+restoresNormalizedBackupWithoutSerializedMetadataAndRejectsMislabeledCatalog+normalizedOnlyBackupCommandsRefuseHistoricalMetadataWithoutReadingAnObjectStream'
```

The GUI tests use `--normalized-desktop` for the migrated source and restored copy,
and verify startup refusal when activation staging remains. This matrix does not cover
the unchanged no-argument desktop path, packaged installs and upgrades
on all three platforms (#468), or a new format-3 default (#469). Legacy formats should be tested
on copies, and unsupported or interrupted migrations should be handled without overwriting the source.
