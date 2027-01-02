# Normalized persistence: completion audit and cutover checklist

Audit baseline: `0a2c79a1` (PR #196 merged, 2026-11-10); runtime progress below
includes the subsequent customer invoice/credit editing slice. This is the remaining-work
ledger for issue #75, not a claim that format 3 is ready for normal GUI use.
The [design and migration notes](normalized-persistence.md) describe implemented
slices; this ledger distinguishes migration preservation from runtime completion.

## Finding

The normalized migration/repository foundation is substantial, but **normal
application cutover has not happened**. New databases still initialize as format 2;
GUI startup rejects format 3. A successful converter or CLI command is not evidence
that the corresponding GUI editing workflow works without legacy object storage.
There is no defensible completion percentage or fixed remaining PR count yet.

Source evidence:

- `dataformat/DataFormatManager.java`: the current desktop default is still
  `SERIALIZED_DATA_FORMAT_VERSION` (2), distinct from `NORMALIZED_DATA_FORMAT_VERSION`
  (3). `checkAndInitialize` is the legacy guard and only initializes format 2.
  Legacy migration, source validation and default legacy backup metadata refer
  explicitly to format 2, so a future default change cannot relabel them as format 3.
- `Bookkeeping.java`: `startupDatabase` calls that check and then
  `SSDB.startupLocal`, not the normalized CLI runtime.
- `cli/BokfriRuntime.java`: `open` dispatches format 3 to plain JDBC and normalized
  stores; `database()` deliberately rejects normalized storage. This is a useful
  boundary to preserve, not a reason to remove the GUI's format guard prematurely.
- `se/swedsoft/bookkeeping/data/system/SSDB.java`: `startupLocal` creates legacy
  tables/triggers and loads selected company/year using JDBC object values. Its
  numerous domain operations still persist objects.

Paths above starting with `dataformat/`, `cli/` or `Bookkeeping.java` are relative
to `src/main/java/org/fribok/bookkeeping/`; the `se/` path is relative to
`src/main/java/`.

## Domain coverage at the audit baseline

All rows below have explicit staging schema/conversion support, subject to the
known compatibility restrictions below. The runtime column inventories public
`Normalized*Store` APIs, **not** complete GUI support. Add/list is not full CRUD;
private conversion helpers and demo-only inserts do not establish editing support.

| Domain | Normalized runtime evidence | Remaining cutover work |
|---|---|---|
| Company and accounting year | `NormalizedAccountingStore`: reads, selection, company/year add and update; company deletion; company/year creation CLI | Route GUI lifecycle, selection, edits and transaction ownership through normalized services; verify every GUI action |
| Accounts, opening balances, budgets, vouchers | Accounting store/writer: reads, account/voucher writes and deletes, opening-balance replacement; budget reads; explicit voucher calculation contexts | Inventory budget editing and account-plan mutation workflows; correction-link/numbering parity; wire GUI posting and rollback |
| Global account-plan catalogue | `NormalizedAccountPlanCatalogStore`, spreadsheet import/export, PDF, year creation | Wire GUI catalogue workflows without legacy startup seeding |
| Customer, supplier, product registers | `NormalizedRegisterStore`: read/add/delete, pure hydration and stored references | Complete edit semantics, reference/deletion rules and GUI integration; do not infer update support from insert helpers |
| Shared lookups, projects, result units | Register store: lookup/dimension reads and dimension-set replacement | Complete GUI-required edit/delete/create operations and reference validation |
| Voucher templates and automatic distributions | Accounting store: template read/add; schema/converters preserve both domains | Template edit/delete and automatic-distribution runtime operations; calculation/GUI parity |
| Customer invoices and credits | Stable-ID unbooked CRUD; booked metadata; atomic order detachment/deletion, journal posting and booked-invoice credit creation services; CLI/PDF workflows | Unsupported direct booked/correction graphs, complete interest/copy/convert operations and GUI adapters |
| Supplier invoices and credits | Stable-ID CRUD and exact snapshots/V21 nanos; atomic journals; explicit session/view/menu and guarded editors for name/reference, existing-row descriptions, account/project/result-unit allocations and quantity/price/freight, dates, supplier-number links (unique company register; stored name/defaults unchanged), payment-term links (no date recalculation), VAT/rounding, rate and currency code. Complete-source/reference guards, fresh confirmation, field-only SQL and shared uncertain blocking. Untouched raw history and all non-edited fields preserved; description edits keep money/stock unchanged and survive journal posting. Currency changes reinterpret, never convert numeric amounts or apply catalogue rates | Whole-supplier/default application, row insertion/removal; linked workflows/order detachment, booked/bank-exported corrections, creation/production bootstrap. Explicit bindings do not establish full workflow parity |
| Inpayments and outpayments | Respective stores: read/add, numbering and entered-state marking; explicit voucher calculations | General edit/delete, payment differences, correction and GUI posting transactions |
| Periodic invoices | V20 complete snapshots/fingerprints for supported graphs; V19 recovery | Typed load/edit/delete/generation service and GUI integration; unsupported graphs below |
| Orders and quotations | `NormalizedSaleDocumentStore`: list/find/add/update/delete with stable SQL identities and savepoints | GUI adapters, numbering/copy/conversion-to-invoice behavior and transaction tests |
| Purchase orders | `NormalizedPurchaseOrderStore`: list/find/add/update/delete with savepoints | GUI adapters, numbering, copy and conversion workflows |
| Inventory and in/out deliveries | `NormalizedStockDocumentStore`: list/find/add/update/delete; `NormalizedStockStore`: totals projection | GUI adapters, numbering and stock effects across complete workflows |
| Own reports | V18 schema/converter/fingerprint; scoped definitions and CLI list/show with budget, actual and deviation by stable SQL identity | Typed create/edit/delete, PDF rendering and GUI integration; `SSOwnReportDialog` and `SSOwnReportFrame` still call `SSDB` |

The store inventory is in `src/main/java/org/fribok/bookkeeping/dataformat/`.
`NormalizedSaleValuesStore` and `NormalizedStockStore` are projections, not editable
document repositories. Public APIs are only the starting inventory: each row must
be checked against actual GUI commands, model setters, copy methods and triggers.

## Known compatibility decisions (not silent repair)

- [x] V18-to-V19 account-plan catalogue recovery preserves the current normalized
  database and uses an operator-trusted, SHA-verified legacy source.
- [x] V19-to-V20 periodic snapshot recovery does likewise (PR #196). Matching is by
  surviving legacy identity and full projection, not displayed document number.
- [x] Define the [periodic supported-source policy](historical-backup-restore.md#om-periodiska-fakturor-stoppar-normaliseringen).
  Invoice subtypes and nested correction-linked vouchers are not supported.
  `NormalizedMigrationServiceTest` proves both refusals happen before normalized
  activation, and the original object graphs still reopen. This is not support
  for migrating these graphs.
- [x] Define refusal and manual assessment for incomplete or manually modified
  V20+ catalogues. On a reopened file with current schema and an inconsistent
  template marker, periodic reads refuse and the V19-only recovery command
  leaves the database files and trusted backup unchanged. No backfill is inferred.
- [ ] Extend the historical source matrix below with correction graphs, nullable/duplicate
  historical values, decimal precision and old class variants listed in the design's open points.

| Source | Evidence and scope |
|---|---|
| Released v1.0.1 database, HSQLDB 1.8, unmarked format 1 | `NormalizedMigrationServiceTest` exercises staged engine upgrade, normalization and file reopen on the frozen public fixture. |
| Explicit format 2, HSQLDB 2.5 | A separate copy of the same fixture is upgraded and marked with the legacy migrator before normalization. The durable accounting-core and account-plan fingerprints match direct normalization of the format-1 copy. This is not a native format-2 release fixture. |
| v1.0.1 full backup with serialized `backup.info` | #342 verified isolated restore and normalization against the direct fixture on Linux, Windows and macOS. This does not claim support for backups from other releases. |
| Released v1.3.0 native format-2 database and separate full backup | `NativeV130NormalizationTest` (#353) verifies both routes against the complete release-captured ledger, balance sheet and income statement. The fixture contains one posted voucher; this does not establish parity for other document types. |
| Periodic invoice with a credit subtype as its template | Full migration of an augmented fixture refuses activation with `PERIODIC_SNAPSHOT_UNSUPPORTED`; the reopened legacy record retains its subtype. A second full-path test refuses a nested correction-linked voucher and verifies both links and the original voucher description after reopening the source. |
| Older normalized V18/V19 | The dedicated catalog/snapshot recovery commands above are narrower than a fresh migration. Existing or partial V20 catalogues are not silently repaired. |

Linux: 20 focused tests passed with the interrupted-startup guard (#349) integrated:
7 migration tests, 2 native v1.3.0 tests, 6 recovery-inspector tests and 5 activation
service tests. This includes format-2 parity, full-path subtype refusal and release
of the source file lock on refusal. A portable #74 archive is not required for these
physical backup and recovery paths. After merging current main (`a9dd2777`) into #364,
19 Linux tests passed (9 periodic snapshot, 8 full migration, 2 native v1.3.0).
After Ubuntu CI failed in the opening-balances GUI test, the test now injects the
lost acknowledgement on commit rather than on connection open. It explicitly
checks that a read-only session leaves the fault armed and the balance is saved
before the owner blocks further writes. 31 focused tests passed on Linux/Xvfb
(8 year creation, 8 full migration, 9 opening-balances GUI, 6 year-creation GUI).

These are compatibility gates. They are not permission to overwrite accounting
entered after normalization, invent missing snapshots or migrate automatically
from an arbitrary old backup.

### Verified historical sources (not a general support claim)

| Source fixture | Verified path |
|---|---|
| Bokfri v1.0.1 closed HSQLDB 1.8 catalog | Engine upgrade and normalization in staging, then reopen and compare fingerprints. |
| Bokfri v1.0.1 full backup with legacy `backup.info` | Restore to a new directory, verify the extracted files match the catalog fixture, normalize, and compare the reopened accounting fingerprint. The source archive is unchanged. |

`NormalizedMigrationServiceTest` also verifies that explicit CLI and service normalization
refuse an interrupted staging attempt before upgrading the HSQLDB 1.8 source; original
catalog file checksums and the staging marker remain unchanged. Twelve focused tests
passed locally. This is a simulated interrupted staging state, not proof of recovery at
every activation boundary. Other historical versions and graph variants remain unverified.
Issue #74's portable archive is not required for this physical backup/migration path;
verified rollback and historical restore remain required for #75.

## Ordered completion gates

A gate is complete only with the evidence named below. Each implementation PR
must identify its gate and the checklist items it closes. Splitting a gate across
PRs is acceptable; adding a new prerequisite requires updating this ledger with
source/fixture evidence and an acceptance test.

### G1 — Close the runtime operation inventory

- [ ] Expand each matrix row into its GUI actions and required repository/service
  operations; explicitly list missing operations rather than assuming CLI parity.
#### Priority action audit: registers, purchasing and corrections

This audit separates the ordinary desktop from the guarded workspace and the
format-3 CLI. It records reachable actions on `main` after #426 and #434, not
capabilities of open PRs or proof of end-to-end parity.

| Action | Ordinary desktop path | Guarded format 3 / CLI | Evidence still needed before cutover |
| --- | --- | --- | --- |
| Open an existing company or initialize a new catalogue | `Bookkeeping.startupDatabase` uses `DataFormatManager.checkAndInitialize` and then `SSDB.startupLocal`; the legacy opener rejects format 3 and new catalogues use format 2 | `BokfriRuntime.open` detects and opens existing format 3 without starting the legacy store; `Launcher --normalized-desktop <data-directory>` opens an existing current format-3 catalogue in the guarded workspace | Install a production format-3 owner without falling through to legacy startup; verify packaged first run and migration separately |
| Register maintenance and spreadsheets | `SSCustomerFrame`, `SSSupplierFrame` and `SSProductFrame` still read and delete through `SSDB`; `SSSpreadsheetExchange` reads and applies register imports through the same singleton | Guarded customer profile CRUD with document-reference restrictions, supplier creation and selected supplier fields; article base description only. CLI customer/supplier/product commands list, show, create and exchange spreadsheets via `BokfriRuntime` and the normalized register store when opened on format 3 | Port desktop create/edit/delete and spreadsheet flows not covered by the guarded panels. Verify duplicate and historical keys, numbering, field preservation and failed imports before claiming parity |
| Purchase order, receipt and stock | `SSPurchaseOrderFrame` and `SSIndeliveryFrame` still use legacy order/delivery queries and deletes; `SSInventoryDialog` writes through `SSDB` | Guarded tracked multi-line orders, partial/full receipt, remainder cancellation, receipt history and read-only invoice basis. The stock projection is per article; this is not a general inventory editor | Exercise migrated orders and supported corrections without guessing allocations for older receipts. Port inventory and outbound delivery workflows and compare ordered/on-hand quantities after restart |
| Accounting corrections | Ordinary screens still run on the legacy bootstrap | `NormalizedVoucherReversalPanel` explicitly reverses eligible standalone vouchers. Guarded document workspaces provide supplier/customer credit workflows; CLI `voucher` has no general reversal command | Keep direct booked edits distinct from a new reversal or credit. Verify journal/VAT, dimensions, totals and rollback against equivalent legacy cases across restarts |
| Periodic series and own reports | `SSPeriodicInvoiceDialog` and `SSOwnReportDialog` still write through `SSDB` | Guarded installment generation and report title editing; own-report CLI reads and exports PDF | Port full series lifecycle and report definition editing; confirm the generated documents, totals and output after reopen |
| Backup and recovery | Ordinary desktop still opens only legacy storage | Guarded `NormalizedBackupDialog` backs up or restores to a copy; CLI `backup verify/restore --normalized-only` rejects legacy metadata, and restore requires a new target directory | Keep restore-to-copy distinct from activating a recovered catalogue. Prove normal desktop backup, recovery and subsequent restart using packaged builds |

Next implementation candidate: a guarded spreadsheet import for one register,
with an explicit company-scoped preview, stale and duplicate checks, and an
all-or-nothing transaction. Reuse parsing where possible, not the legacy Swing
import callback. Keep the remaining G1–G4 items open.

- [x] Read supplier contacts by stable SQL identity and update only the two phone
  fields and email after an exact scoped snapshot check in a caller-owned serializable
  transaction. A file test verifies duplicate numbers, IDs above 32 bits, null/blank
  values, stale trailing-space refusal, rollback, and preserved address, bankgiro and
  second-company contacts after reopening. GUI, imports and other fields remain separate.
- [x] Customer invoice/credit unbooked graph edit/delete by stable SQL identity;
  local rollback/retry, null/default-account preservation, reference protection
  and disk reopen tests. This is repository coverage, not GUI or booked-edit parity.
- [x] Explicit customer invoice/credit non-posting metadata updates (printed, OCR,
  reminder count and interest-invoiced flags), including on booked documents, with
  compare-and-set protection and no financial graph replacement. Reminder recording
  guards overflow. This does not complete interest-invoice generation or GUI printing.
- [x] Atomic unbooked invoice deletion with explicit company-scoped order detachment;
  no guessed duplicate-number ownership, payment/credit rewriting or ledger deletion.
- [x] Explicit booked customer-invoice correction by credit creation: stable source
  identity, source/balance/number revalidation, available-balance reservation and
  atomic credit graph insertion without rewriting the booked original or ledger.
  Credit posting remains a separate explicit customer journal transaction.
- [x] Supplier credit creation from a booked source uses stable SQL identity, reserves
  the balance net of payments and credits, and revalidates the source before saving.
  A file-backed test posts a 125.00 invoice, a 25.00 payment and a 100.00 credit;
  on reopen the allocation and credit link are intact, VAT and cost movements match,
  both invoice balance and account 2440 net to zero, and the other company is unchanged.
  20 focused Linux tests passed, including stale preview rejection and rollback/retry
  after a credit row insert failure. The supplier workspace now previews and saves
  credits from a selected booked invoice and posts them through the credit journal.
  32 Linux/Xvfb tests passed (15 supplier journal/service, 17 GUI), including preview
  invalidation after edits, zero outstanding balance on workspace reopen and company
  isolation. The GUI test starts with a booked invoice and does not restart the database;
  the separate restart tests below cover the combined desktop flow. After Ubuntu native GUI CI
  timed out waiting for hover in `CompanyRoundingGuiTest`, the shared test-helper fix
  from #370 was applied here too. At font scale 2, all 18 focused Linux/Xvfb tests passed
  (4 rounding GUI, 11 workspace GUI, 3 native helper). After retargeting #372 to
  `main` and merging #370, both GUI flows and their resource strings were retained.
  The combined Linux/Xvfb suite passed at font scale 2 (31 unit and 29 integration
  tests), including invoice creation, supplier credit posting, rounding and native SRU input.
- [x] Normalized CLI supplier-credit validation and creation use the same service as
  the guarded GUI. The CLI resolves a unique company-scoped source number to a stable
  SQL ID, uses a serializable transaction, and inserts no booked voucher. On a migrated
  fixture validation leaves the credit list unchanged, an out-of-year write is refused,
  and the valid write and later journal retain the exact 225.00 residual credit and
  reopened payable reconciliation. The legacy command path is unchanged.
- [x] In the opt-in workspace, create and journal a 125.00 supplier invoice, register
  and journal a 25.00 outpayment, and issue and journal the remaining 100.00 credit.
  Close the workspace, execute HSQLDB `SHUTDOWN`, verify the file lock is gone and
  reopen the existing file with the legacy singleton JDBC trapped. The reopened GUI
  shows the booked source and credit link and zero invoice balance. The selected
  year's three vouchers have exact 2440/1930/4010/2641 movements; the payment allocation,
  journal counters and empty second-company registers/ledger are verified. The focused
  Linux/Xvfb suite passed (14 integration and 13 unit tests) against the combined
  invoice and supplier-credit GUI branches. This uses a fresh format-3 fixture; it is
  not packaged-build evidence.
- [x] The same restart test now covers the customer GUI: book a 125.00 invoice, a
  25.00 inpayment and a 100.00 credit. Reopen after explicit HSQLDB shutdown and
  verify zero customer balance, booked credit and payment links, journal counters,
  company isolation and exact 1510/1930/3010/2611 movements. The credit voucher also
  preserves a zero-value row without an account. Both directions now seed a prior year
  in the same company and verify its only voucher, including date and account movements,
  survives unchanged. The suite on `a2c7bfd2` plus these tests passed under Linux/Xvfb
  (16 integration and 13 unit tests), including the separate v1.0.1 migration test.
- [x] Add bounded supplier invoice/credit stable-ID snapshot replacement and deletion, with
  atomic inserts, updates, deletes and booking primitives. Require caller-owned transactions;
  preserve header identities/legacy IDs, raw nullable accounts/totals, ordered rows, main/manual
  vouchers, dimensions, flags and counters. Booked/bank-exported graph edits, referenced
  supplier invoice mutation/deletion and credit-source retargeting remain refused. Purchase
  orders/payments/credits are not silently detached or rewritten. Booking replaces only the
  main voucher, preserving the existing manual correction snapshot. V21 widens only supplier
  voucher timestamps to nine fractional digits; upgrade-value preservation, nanosecond
  round-trip, rollback/retry, stock effects and two real file reopens are tested. This is G1
  repository coverage, not supplier GUI integration or whole-journal transaction ownership.
- [x] Read due periodic installments from complete V20+ snapshots using company scope
  and stable series/row identities. Only uniquely numbered installments explicitly
  marked as not added qualify. Missing or null dates/state and duplicate numbers
  are not treated as authorization to generate invoices. A converted file fixture
  retains its fingerprint after reopening and listing both companies; incomplete
  snapshots still require recovery. All 22 focused Linux periodic tests passed.
  This due-date projection does not authorize generation.
- [x] List series by stable SQL ID and update only the description using an exact,
  company-scoped compare-and-set. A migrated file test verifies duplicate numbers,
  null and trailing-space semantics, rollback, and unchanged snapshots after reopening;
  incomplete catalogs still require recovery. 24 focused Linux tests passed.
  Schedule/template editing, generation and GUI integration are separate.
- [x] Read a due installment's stored invoice header, ordered sale lines, addresses,
  default accounts and optional voucher with edit metadata by company, series SQL ID
  and installment ordinal. One caller-owned serializable transaction covers the graph.
  A migrated HSQLDB file fixture verifies exact 30-place decimals, absent and null
  data, nanosecond voucher metadata, company isolation and unchanged fingerprints
  with legacy JDBC trapped. All 25 focused Linux periodic tests passed. The snapshot
  is detached and does not authorize or perform generation.
- [x] Generate one unbooked customer invoice from an approved periodic installment
  in a caller-owned serializable write transaction. Revalidate the stored graph and
  year scope; use the issue date and stored payment-term code to calculate the due
  date. Insert the invoice and mark both added flags under one savepoint. A migrated
  file fixture exercises stale-source refusal, a late failure after invoice insertion,
  rollback/retry, exact reopened data and company isolation. Existing invoice validation
  applies (including refusal of text-only rows). No series editor, owner or GUI wiring.
- [x] Bind series and due-installment reads to the active application selection.
  The shared transaction gate and a rollback-only serializable read preserve company
  scope. Tests verify stable IDs above 32 bits, refusal of retired leases and incomplete
  snapshots, unchanged data and no legacy JDBC. This does not authorize generation.
- [x] Bind description-only series edits to the active selection and serializable writer
  gate. Compare the scoped series header before updating; refuse stale descriptions
  or schedule headers. Tests verify unchanged installment data and owner fencing on
  either side of durability. The GUI editor and schedule/template writes remain separate.
- [x] Bind periodic invoice confirmation to the selected company/year lease. Capture
  the immutable source in a rollback-only read; confirm once through the same writer
  gate and revalidate the source before issuing the invoice. Test both sides of an
  unknown commit: the owner stops accepting actions and invoice and flags stay atomic.
  This is application-boundary evidence, not a cutover.
- [x] Generate one pending installment in the guarded workspace: an explicit issue date,
  company-scoped choice and review precede confirmation. GUI tests reject a changed source,
  clear confirmation on date/selection changes and fence an uncertain commit. After SQL
  shutdown and file reopen, the unbooked invoice and both added flags persist and the other
  company's installment remains pending. Schedule and template editing are not covered.
- [ ] Implement remaining typed operations, including unsupported direct booked
  financial/correction graphs, payment/register edit/delete, periodic series editing,
  own reports and helper/lookup/budget workflows from the action inventory.
- [x] Typed creation of unbooked supplier invoices with manual rows. A file-backed
  service test traps legacy JDBC, rejects a foreign year and unknown cost account,
  rolls back a failed row insert, then posts and verifies the supplier, reference and
  exact payable, cost and VAT entries after reopening. 20 focused Linux tests passed.
  This service test does not cover the combined desktop payment/credit flow.
- [x] List and load own-report definitions without legacy JDBC. A file-backed test
  shuts down HSQLDB, reopens the existing catalog and checks company isolation, stable
  identities despite duplicate/null numbers, ordered headings, detached account
  snapshots and exact monthly budgets (including null and zero). The fingerprint is
  unchanged. Seven focused Linux tests passed (store, staging and schema). This is
  read-only definition coverage, not editing or GUI parity.
- [x] Calculate own-report budget, actual and deviation on a caller-owned normalized
  transaction. Compare the three maps to the legacy calculator on a serialized fixture,
  then migrate and reopen the file with legacy JDBC trapped. Preserve selected-year
  account eligibility, same-company cross-year vouchers, inclusive voucher dates,
  project precedence and closing-date semantics, and legacy budget month boundaries.
  Null or duplicate included monthly budgets fail without modifying the report.
  Eight focused Linux tests passed for this calculation layer.
- [x] List and show own reports through the read-only CLI on an existing normalized
  catalog with valid schema history (V18+). A file-backed test checks 64-bit report IDs,
  company/year isolation, exact amounts in JSON and text, and unchanged selection/files
  with legacy JDBC trapped. Older schema, legacy and future formats are refused without
  automatic upgrade. This CLI does not edit report definitions.
- [x] Create, replace and delete typed own-report definitions in a caller-owned
  serializable transaction. Replacement and deletion compare the full scoped snapshot
  and retain existing report identities on edits. File reopen verifies company isolation,
  ordered snapshots, nullable fields and exact budgets. Late child insert and parent
  delete failures roll back only the attempted operation; retry is verified.
  GUI/CLI editing and write ownership remain open.
- [ ] For each write prove company/year isolation, identity/counter semantics,
  late-failure rollback, retry, detached/null snapshot preservation and reopen.
- [x] Shared normalized customer invoice/credit journal planning and posting:
  regenerate from stable identities, reject stale financial previews, and change
  snapshots, entered flags, ledger rows and the journal counter under one savepoint.
  Both CLI customer journals now use this service and commit once on success.
- [x] Typed creation of ordinary customer invoices with manual rows. A file-backed
  service test creates and journals an invoice without legacy JDBC, rejects a foreign
  accounting year, retries after a forced row insert failure, and verifies the selected
  customer and exact receivable, sales and rounding entries after reopen. 32 focused
  Linux tests passed across customer document, journal and credit services.
- [x] The guarded workspace creates unbooked customer and supplier invoices with manual
  rows. A real-display test saves both, reopens the workspace, checks amounts and party
  identities, and verifies that the other company has neither invoice. On main
  `c40a2e2b` plus the GUI change, 46 Linux/Xvfb tests passed (25 journal service,
  21 GUI). Ubuntu native GUI CI timed out waiting for a hover event in `Ink2ReviewGuiTest`
  despite a focused button and correct pointer location. The test helper now checks the
  pointer and hit target directly, still requiring a single native press on the exact button.
  The affected native tests and workspace GUI tests passed on Linux/Xvfb at font scales
  1, 1.5 and 2 (22 integration and 3 unit tests per scale). A later Ubuntu CI run
  reached the hit target but did not deliver the press; its screenshot showed the
  modal chooser without its main window. The factory GUI test now shows the owner
  before opening the chooser. The same 25 tests passed locally at each scale again;
  Later, #375 passed CI on Linux, Windows and macOS and verified both guarded flows
  from invoice creation and posting through partial payment and credit after a full
  file shutdown/reopen. This does not cover standard GUI startup.
- [x] Payment stores expose company-scoped SQL identities for booking. Both directions
  reject ambiguous business numbers, cross-company identities and already-booked rows;
  a late failure writing the difference snapshot rolls back the main snapshot and entered
  flag. Six focused Linux tests passed, including both existing CLI payment/credit flows.
  This is a repository primitive, not a complete GUI or payment-journal transaction.
- [x] Shared normalized payment journal service for incoming and outgoing payments: plans
  by company, year and stable payment ID, rejects stale allocations, and writes payment
  snapshots, journal counter and ledger under one caller-owned savepoint. Reopened file
  tests verify both directions, company/year isolation, rollback after a ledger failure,
  retry and exclusion of crossed rows. Five focused service/store tests passed on Linux.
  Both normalized CLI journal commands now use this service and commit once. Four focused
  Linux tests passed: both migrated payment/credit workflows (including late ledger failure),
  the shared service test, and PDF parity with legacy output and refusal to commit on export
  failure.
- [x] The guarded workspace can preview and post journals for existing normalized payments
  in both directions. 20 Linux/Xvfb tests passed, including a real-display test that checks
  preview invalidation on date edits, rollback after a ledger insert failure, successful retry,
  and reopened 1510/2440/1930 movements, invoice allocation numbers and journal counters in two
  companies. This does not yet verify desktop payment creation, credit and reconciliation as
  one end-to-end workflow.
  After merging `main` (`fb2c95af`), 23 focused Linux/Xvfb tests passed, including
  the journal GUI, payment registration, opening balances and workspace tests.
- [ ] Establish corresponding posting services for remaining document families;
  connect the GUI workflows. Repository-local savepoints alone do not prove
  whole-workflow atomicity.

**Next implementation slices:** general document creation, compound-product expansion/row reordering,
remaining tax flags and linked-reference workflows, remaining document-family workflows, and explicit production ownership/bootstrap
only once the cutover gates are met. The restricted normalized view supports credit requests,
metadata editing, bounded unbooked financial/header/dimension editing, manual/product row insertion/removal,
guarded unreferenced currency-code changes, confirmed unbooked deletion and explicit customer journal posting,
with headless and real-display tests. Production application menus remain legacy;
only the explicit owner-scoped credit actions and restricted view use these adapters. Do not
remove the format-3 startup guard merely to reach them. General booked graph/correction-link editing remains rejected;
this is not complete legacy GUI parity, and G1–G4 remain unfinished.

Customer invoice/credit action inventory (active menu callers remain legacy):

| Action / current caller | Repository evidence | Still required |
|---|---|---|
| Create / `SSInvoiceDialog` via `InvoiceService.create`; legacy credit dialogs via `SSDB.addCreditInvoice` | Explicit invoice factory/credit service plus `CustomerCreditDialogAdapter` and `SSCreditInvoiceDialog.normalizedDialog`: restricted date/amount preview/create, dedicated sessions, commit-confirmed callback | Production owner/bootstrap integration and general invoice creation adapter; explicit normalized source selection, credit routing and list refresh exist, but the legacy row editor is not the normalized request form |
| Edit / `SSInvoiceDialog` via `InvoiceService.update`; `SSCreditInvoiceDialog` via `SSDB.updateCreditInvoice` | Unbooked graph replacement, booked metadata and explicit booked-invoice credit creation | Compound expansion/row reordering, remaining tax flags, linked-reference workflows and production integration; restricted metadata, unbooked financial/tax/dimension editing, manual/product insertion/removal and guarded unreferenced currency changes exist. Unsupported direct booked graph/correction-link editing stays refused |
| Delete / both document frames | `NormalizedCustomerDocumentService` detaches scoped orders and deletes the unbooked invoice graph atomically; payment/credit guards and ambiguous-link protection remain | Restricted preview/confirmation adapter and current-view refresh exist; production legacy screen/cache replacement remains. Booked invoices require financial correction rather than deletion |
| Journal / `InvoiceService.planJournal` and `commitJournal` | `NormalizedCustomerJournalService` provides whole invoice/credit journal atomicity, stable-ID posting, stale-financial-plan rejection and caller-owned commit; created credits post through the same explicit service | Restricted explicit preview/confirmation adapter and current-view refresh exist; production integration and other document-family posting adapters remain. Unsupported voucher correction graphs stay a compatibility boundary |
| Print/remind/copy/convert | Explicit metadata compare-and-set and reminder-count service; existing CLI PDF generation remains read-only | GUI print success callbacks, full interest-invoice generation and generated-document/copy actions; SQL metadata writes do not establish exactly-once external printing |

Renumbering protects both the old and proposed invoice number from payment,
credit or order references, including dangling historical references. Inserting a
new invoice cannot silently adopt such a reference. Null and duplicate historical
numbers remain readable; edits target SQL identity, not number. These guards are
fail-closed repository boundaries, not a new claim of complete business validation.

### G2 — Introduce a shared normalized application boundary

- [x] Bind supplier-contact reads and compare-and-set writes to the active selection.
  The shared gate serializes these operations; writes change only phone and email,
  and an unknown commit outcome fences other operations as well. Focused tests
  verify retired and foreign scope, stale snapshots, and failure before and after
  durability with legacy JDBC trapped. This is not register-wide CRUD.
- [x] In the guarded workspace, explicitly load and select a supplier by stable SQL
  identity, then edit the two phone fields and email separately. Missing and empty values
  are distinct. A stale save requires a fresh read; a company change clears the form;
  an uncertain save blocks the workspace without re-enabling Reload. Real-display
  tests verify these boundaries with legacy JDBC trapped. No normal startup or imports.
- [x] In **Leverantörsregister → Ny leverantör**, create a supplier for the active
  company with a number, name and optional contact fields. The serializable write
  rejects numbers used by the register, supplier invoices/credits, purchase orders
  or products in that company (including dangling references), and allocates its
  next positive outpayment number. Existing duplicates stay readable by SQL ID.
  File reopen and unknown-commit tests cover durability, company isolation and
  the workspace write fence. The postal address has only the supplier name;
  bank details and company defaults are not set. Full editing, deletion, import
  and normal startup remain out of scope.
- [x] In **Leverantörsregister → Redigera namn och adress**, review a selected
  supplier by SQL ID and update its name, contact person and postal address in
  one transaction. Refuse stale profiles, including exact address changes;
  preserve absent addresses on name-only saves, distinguish null and empty
  fields, and leave numbering, payment settings and document snapshots alone.
  This does not enable full register CRUD, imports or normal startup.
- [x] In **Leverantörsregister → Betalningsuppgifter och förval**, review old and
  new bankgiro, plusgiro, outpayment number, currency and payment/delivery
  defaults before confirming a company-scoped write. Existing invoices and other
  documents retain their stored values. A changed outpayment number must be a
  positive integer unused by another supplier in the same company. Separately
  confirmed deletion rechecks the reviewed supplier and refuses references from
  supplier invoices/credits, purchase orders and products, including ambiguous
  migrated supplier numbers. Spreadsheet import and normal startup are unchanged.
- [x] In **Kundregister**, select a company-scoped customer by SQL ID and
  edit the two phone fields and email. Exact comparisons reject stale edits,
  including changes in trailing spaces. Missing and empty values remain distinct;
  addresses, payment settings and invoice snapshots stay untouched. An uncertain
  commit fences the workspace. No schema or normal startup changes.
- [x] In **Kundregister**, create and edit the customer profile, invoice/delivery
  addresses, and payment, delivery and invoice settings. The guarded workspace
  compares the whole reviewed profile by stable SQL ID before changing it.
  Deletion needs explicit confirmation and (like renumbering) is refused if the
  current number occurs in a company invoice, credit invoice, order, tender or
  periodic template/instance. New and changed numbers must be unused in both
  register and document history, even if a historical customer row is missing.
  Migrated duplicates can still be edited without renumbering. Historical
  document snapshots, normal startup and spreadsheet flows are unchanged.
- [x] **Inköp och inleverans** creates a purchase order with one or more active
  non-parcel stock article lines and receives the full reviewed order once.
  V23 links the order and delivery within one company. The transaction verifies
  the increase in on-hand stock and matching decrease in ordered stock per article.
  Repeated article numbers are summed for stock checks without merging document rows. Existing
  orders have no receipt tracking and stay untouched. There is no invoice posting,
  editing, import, or normal startup integration.
  The workspace and normalized restore require the current schema; opening does
  not upgrade older catalogs.
- [x] V24 adds partial receipts to the guarded purchasing tab. The review shows
  ordered, previously received and remaining quantities per order row. Explicit
  positive receipts write delivery rows and their scoped allocations atomically;
  stale reviews and over-receipts are refused. Ordered stock falls by the quantity
  delivered and the order closes only when all rows are complete. Existing V23
  completed orders stay closed; no allocation history is inferred. Pre-V24 stock
  reads keep their old behavior. Normal startup and invoice conversion are unchanged.
- [x] **Inleveranshistorik** displays stored receipt numbers, dates and received
  quantities per tracked order, including finished orders. V24 shows its stored
  allocations. V23's linked delivery is shown as stored, without inventing order
  row associations. The read uses the active company lease and does not change stock.
- [x] In **Artikelregister**, edit only the base article description by stable
  SQL ID and active company. Distinguish missing and empty descriptions, and
  reject stale edits. Prices, stock, translations and stored documents remain
  untouched. No schema or normal-startup changes.
- [x] **Artikelregister** also creates ordinary articles and edits prices and warehouse
  settings without rewriting documents or stock movements. Numbers are immutable and
  scoped to a company; numbers still referenced by documents or packages cannot be
  reused. Changing the stock flag or deleting an article requires an unambiguous
  number without document, stock or package references. Package composition is unchanged.
- [x] **Register-Excel** previews numbered rows from the first customer or article XLSX
  worksheet, rejects invalid rows and duplicate or referenced numbers, and applies
  the reviewed additions atomically under the same company/year selection. Exports
  only that company's data to a new file without overwriting. The existing workbook
  formats are register extracts, not backups: article stock counts are export-only;
  imports create ordinary stock articles, not packages or inventory movements.
- [x] **Kundorder** lists and opens orders by stable ID in the selected company.
  Confirmed multi-row drafts receive the next company order number; updates recheck
  the stored snapshot and leave invoice-linked orders read-only. Open orders reserve
  stock through the existing projection; copying and conversion remain separate.
- [x] **Offerter** lists and opens quotations by stable ID in the selected company.
  Create and copy assign a new number that is not reused after deletion. Editing
  and deletion reject stale or order-linked quotations; a confirmed copy retains
  saved values but drops the print flag and order link. No stock or accounting writes.
  Order conversion is separate.
- [x] Cancel the reviewed outstanding quantities of a tracked purchase order after
  explicit confirmation. No delivery, allocation or accounting rows change. The
  closed order stays in receipt history with its remainder marked cancelled. Uses
  the existing tracked-order state; no schema update or legacy-order changes.
- [x] Preview a selected delivery from receipt history using recorded V24 row
  allocations and stored order prices. Refuse missing or inconsistent links and
  already invoice-linked orders. Show an exact subtotal in the stored order
  currency (or explicitly unspecified). No VAT, invoice, or stock writes.
- [x] V25 provides a selection-scoped service to create an unbooked supplier
  invoice from a reviewed V24 delivery. Re-read the exact receipt and order
  prices/rate in the save transaction, require explicit invoice inputs, and
  persist a unique company-scoped delivery-to-invoice link. Neither ordered
  stock nor on-hand stock changes, and later deliveries on the same order remain
  independent. The linked invoice cannot be deleted through the generic route.
- [x] In receipt history, fetch the verified basis, enter invoice details,
  review the exact total and explicitly confirm the unbooked draft. Changing
  the inputs or the selected delivery invalidates confirmation. A successful
  save refreshes the supplier invoice list. Receipt history shows the linked
  invoice number (or its SQL ID if the number is absent), and disables the draft
  entry point for linked deliveries. No posting or unlink/reversal UI.
- [x] The guarded selection supports a write-free supplier XLSX preview and
  atomic creation of the reviewed batch. Invalid rows, reused numbers (including
  historical references), and stale payment numbering prevent the entire import.
  The GUI and existing CLI imports are unchanged.
- [x] **Lageröversikt** uses the existing all-time stock projection in a
  read-only company selection, listing physical, reserved, available and ordered
  quantities for stock articles including expired ones. Missing or duplicate
  article numbers show no counts; no inventory adjustment is available here.
- [x] **Ny inventering** previews one physical count document with distinct
  active stock articles. Confirmation rechecks all balances and numbering, then
  saves each prior balance and difference atomically. Edits or a selection
  change clear the review. Reservations, purchase orders and accounting are unchanged.
- [x] **Lagerhistorik** lists saved inventories and deliveries by company, type
  and SQL ID. A separate confirmation can reverse the net physical effect of a
  count or standalone delivery against current stock. V26 links the adjustment
  to its unchanged source in both directions. The review requires a reason and
  a date in the active accounting year, rejects known order receipts and repeat
  reversals, and never reconstructs missing historical allocations.
- [x] The guarded selection previews a standalone outbound delivery and saves
  it only after rechecking stock and numbering in a serializable transaction.
  Repeated article rows count together against physical and available stock, but
  remain separate in the stored document. Orders, reservations and accounting
  rows are unchanged. In **Ny utleverans**, review the numbered draft and stock
  before explicitly confirming. Edits and selection changes invalidate the review.

The opt-in host also exposes [manual-voucher creation](normalized-manual-voucher.md)
for its explicitly selected year: active accounts, explicit company-scoped projects/result units,
required-dimension and project closure checks, exact cent-balanced rows, preview with current
labels/numbering and atomic single-use posting. It creates no dimension defaults or catalogue
records. This shares the owner and cross-family uncertainty boundary, but is not dimension
catalogue editing, correction/import/template parity or production voucher-frame integration;
G2 remains incomplete.

The [read-only voucher register](normalized-voucher-register.md) now provides explicit
100-header pages and SQL-identity-scoped opening in the same lease. Raw nullable values,
ordered rows, corrections and edit flags remain visible, with current catalogue labels
separately identified. Reads use the shared gate, background JDBC and host interlocks; no
writes, inferred totals, corrections or automatic post-selection are introduced. This is
stored-journal inspection, not complete voucher-frame or accounting-report parity.

The separate [standalone reversal](normalized-voucher-reversal.md) command now adds explicit
source/date/description preview and atomic new reversed rows plus reciprocal header links.
Original rows are preserved. Sources with document snapshots, ambiguous same-company numbers,
existing correction graphs or unsupported historical edits are refused. All seven document
snapshot families are guarded, including periodic templates/generated snapshots. This is one
bounded correction operation, not general row editing, document unbooking or full correction parity.

The [financial-report views](normalized-financial-reports.md) now provide read-only trial balance
and account ledger with explicit periods/accounts, stored opening balances and original/reversal
entries. They reuse the shared formulas with explicit year-plan account resolution rather than
ambient row getters. Normalized CLI financial reports use that boundary too, with legacy/normalized
JSON/PDF parity checks. SQL is rolled back, pending reads interlock the host, and no report defaults,
balancing entries or export UI are added. These bounded views do not complete legacy report parity,
production integration, accounting gates or G2/G3.

- [x] Bind own-report listing and capture to the existing company/year report lease.
  The same rollback-only read boundary checks current year bounds and scopes stable
  report IDs to the selected company. The date interval can still span that company's
  years. Tests verify exact figures, selection replacement, refusal after an uncertain
  commit, and rendering the detached snapshot after close with legacy JDBC trapped.
- [x] In the [guarded financial-report tab](normalized-financial-reports.md#guarded-own-report-figures),
  explicitly load and choose a company-scoped own-report ID and both dates. Show
  exact budget, actual and deviation. A real-display test verifies that changing
  dates during a pending read discards its result, replacing the company clears
  old choices, and the database is unchanged with legacy JDBC trapped.
  The table can use the existing displayed-snapshot PDF export.
- [x] Export the original own-report layout from the guarded tab using the same
  detached inputs. The GUI test changes the saved definition after capture and
  verifies that the PDF uses the captured title, export opens no JDBC connection,
  repeating the export leaves the first file byte-identical, and changing dates
  disables export. Editing and normal startup remain separate.
- [x] Load, create, replace and delete own-report definitions through the selected
  company/year lease. Writes use the shared gate and a serializable transaction;
  replace/delete recheck the full definition. Focused Linux tests cover foreign and
  retired leases, changed year bounds, stale definitions and lost commit acknowledgements
  on both sides of durability.
- [x] Rename a selected own report in the guarded GUI. The name-only SQL update
  compares the full definition under the active company/year lease. Display tests
  verify stale-child refusal, preserved exact budgets and other company data, title
  refresh, selection replacement and host fencing after a lost commit acknowledgement.
  Editing report contents, creating/deleting definitions and CLI editing remain open.

The opt-in workspace also supports [explicit empty-year creation](normalized-year-creation.md)
for an existing selected company/year, with preview/confirmation and shared uncertainty
blocking. An existing company with zero years can also use the guarded
[first-year command](normalized-first-year-creation.md) without an active document lease.
The separate [empty-company command](normalized-company-creation.md) now adds explicit
identity/currency/VAT-period/rounding preview and confirmation, followed by separate first-year
creation and explicit Apply; it seeds no accounting defaults and preserves active context.
These are restricted G2 commands, not full company-settings parity, carry-forward,
production bootstrap or completion of G2.

- [x] Host the restricted customer/supplier views together in an explicit
  [normalized document workspace](normalized-document-workspace.md): background catalogue and
  company/year validation, explicit no-default choices, paired selection replacement, existing
  owner-scoped menu bindings, last-good context on invalid choices, close/late-callback fencing,
  and state-only observation that retires both families after an uncertain commit without legacy
  fallback. Three-platform display CI now selects the owner/workspace test classes. This is a
  dedicated opt-in host, not production opening, a legacy-frame retrofit or complete GUI parity.

- [x] Add an explicit [shared application owner](normalized-application-owner.md) for the
  restricted customer/supplier document sessions: immutable scoped company/year choices,
  validated replacement and closure, one writer gate, full current-schema validation on every
  connection and cross-family uncertain-commit blocking. Both real document views are tested
  against the same owner. No legacy/global selection or startup seeding is used. This is an
  opt-in ownership boundary, not production host/menu installation, automatic cache/UI
  notifications or complete command ownership for all domains; the broader items below remain open.

- [x] Explicit normalized credit-request adapter and dialog entry point with no
  legacy JDBC: dedicated per-action sessions, read-only format/history validation,
  shared application transaction gate, off-EDT backend work and commit-confirmed
  EDT notification. Confirmed saves are replay-safe within the dialog; uncertain
  commits block further requests pending external refresh.
- [x] Add explicit owner-scoped customer-document sessions and route invoice Credit /
  credit-invoice New through an installed binding before legacy row lookup. Select
  booked sources by stable SQL ID off-EDT; qualify commit notifications and invalidate
  old selections/dialogs on replacement or owner close. Unbound owners retain legacy behavior.
- [x] Provide an explicit read-only normalized customer-document panel: immutable
  invoice/credit snapshots, explicit totals/balances, stable-ID sorted selection, background
  loading and confirmed-commit refresh of both tables. Replace/close discards stale loads;
  failures retain the last good snapshot. No legacy frame models/caches are used.
- [x] Add stable-ID invoice/credit metadata actions and a restricted normalized dialog:
  printed/OCR/reminder/interest flags only, four-field stale-value protection, dedicated
  gated sessions, off-EDT work, rollback/retry and uncertain-commit blocking. Confirmed
  saves refresh only the current view; selection replacement invalidates pending dialogs.
  This does not enable financial editing or make legacy document editors normalized-safe.
- [x] Add preview/confirm deletion for unbooked invoices and credits from the explicit
  view: source-graph/order-set stale tokens, booked/payment/credit guards, atomic invoice
  order detachment, dedicated sessions and commit-confirmed current-context refresh.
  Destructive confirmation is explicit; late failures roll back and unknown commits block
  blind retry. No legacy caches or booked financial edits are introduced.
- [x] Add explicit invoice/credit journal actions to the restricted normalized view:
  immutable stable-ID document/voucher previews, allocated journal/voucher numbers,
  inclusive range input and explicit confirmation, shared dedicated transaction gate,
  whole-journal atomic posting and current-context commit refresh. Changed dates/financial
  inputs or numbering require a new preview; uncertain commits block blind reposting.
- [x] Add bounded unbooked invoice/credit date/due-date and existing-line quantity/price
  editing: immutable source/patch values, full source-graph + rounding stale token, exact
  decimal representability, stable stored row keys, fresh totals preview/confirmation and
  narrow SQL updates preserving all other columns/snapshots/references. Booked edits remain
  refused; subsequent entries extend the supported draft fields without graph replacement.
- [x] Extend the bounded unbooked editor with existing-line descriptions and nullable discounts:
  fresh preview/confirmation, exact decimal storage and changed percentage bounds 0–100,
  narrow atomic updates, stale-source protection and null/empty/historical-value preservation.
  Booked edits stay refused; subsequent entries add bounded account and tax controls.
- [x] Add selected-year existing-line account and stored-document VAT-code editing:
  active 3xxx accounts for new non-null assignments, persisted VAT-code
  names and present bounded stored rates for new nonzero selections, immutable context and
  account-plan/source stale tokens, narrow atomic updates and real-display confirmation tests.
  Existing historical/null accounting values can be preserved or explicitly cleared in drafts;
  posting remains separately validated. Later entries add required-dimension, header-tax and
  exchange controls; currency-code/reference workflows stay separate.
- [x] Add bounded document tax-exemption and stored-rate editing: exact changed non-null
  rates within 0–100, explicit non-null exemption flag, nullable raw rate preservation,
  complete used-rate validation for changed taxable headers, simultaneous row-code/rate
  previews, narrow atomic updates, stale-source guards and real-display confirmation.
  Missing used rates are not silently replaced by defaults. EU/other tax flags, currency codes,
  row structure and general creation remain separate work; booked edits stay refused.
- [x] Add stored exchange-rate editing without changing document/company currency codes:
  exact positive changed rates, explicit currency context and same-code rate-1 guard,
  unrounded converted-total preview with separate journal-rounding warning, source/base-code
  stale tokens, one-column atomic update and real-display confirmation. Nullable/historical
  stored rates remain preservable when unchanged; catalogue rates/defaults are not used.
  Guarded unreferenced code changes are covered below; linked-reference workflows, row reordering
  and general creation remain separate work.
- [x] Add company-scoped project/result-unit editing on existing unbooked rows and allow
  required sales accounts when the proposed row supplies valid required dimensions. New
  projects must not be marked concluded; new result units must belong to the company.
  Unchanged historical/null/empty/closed values are preserved without repair. Source tokens
  include dimension catalogues; narrow updates, rollback/retry, real-display confirmation and
  separate dimension-preserving invoice/credit posting are tested. Row structure stays separate.
- [x] Add explicit existing-row removal from the unbooked invoice/credit draft editor:
  stable removed-key/totals preview, fresh confirmation, surviving-key preservation without
  renumbering, stale-source protection and atomic rollback/retry after a late delete failure.
  Reload discards local removals. The final row requires the existing explicit document-delete
  workflow rather than silently creating an empty document (unless explicitly replaced below).
- [x] Add explicit manual-row insertion to that financial form. New rows require description,
  positive exact quantity, nonnegative price, optional 0..100 discount, active selected-year
  3xxx account, stored document VAT code/rate and company-scoped required dimensions.
  New keys exceed the original maximum; surviving keys and raw snapshots are not rewritten.
  Added keys and totals require fresh preview/confirmation; reload discards local additions.
  Removing a local addition does not delete SQL data. A replacement row permits removing the
  final existing row, but an empty result is refused. Savepoint rollback covers earlier edits
  and partial inserts; source/catalogue checks and uncertain-commit blocking still apply.
  Both invoice/credit view routes and separate journal dimension groups are tested.
  Product-linked insertion is bounded below; row reordering and creation remain separate.
- [x] Add explicit company-product selection for new rows, snapshotting the selected number/unit
  and an editable description while keeping price/account/VAT/dimensions explicit. No catalogue
  price, currency conversion or legacy accounting defaults are used. Missing, foreign, expired,
  duplicate-number and compound products are refused; existing product/unit snapshots are
  read-only and preserved. Product catalogue context participates in stale checks; preview lists
  new product references and the unchanged document stock flag. Stock-bearing inserted rows and
  changed existing stock quantities require exact 32-bit integers; unchanged historical values
  are preserved. Store-level scope checks, atomic partial-insert rollback, uncertain-commit
  blocking, both GUI routes and separate dimension-preserving posting are tested.
  Compound expansion, row reordering, general creation and production bootstrap remain open.
- [x] Add guarded document currency-code changes with explicit positive stored rate, same-code
  rate-1 guard and read-only company currency. The combo retains the raw current code (including
  null/blank history) and never selects a default; choosing another code clears the rate for fresh
  entry. Preview labels both old/new document units, unrounded base equivalent and no repricing.
  Only uniquely numbered, unreferenced documents can change code: payments, credit/order links,
  source-linked credit corrections and unresolved order-number snapshots are refused. Null/blank
  order snapshots and the exact legacy no-orders marker are recognized as empty, not parsed.
  Reference guards run at preview and save; catalogue-code/base changes invalidate previews,
  while unused catalogue rates are never read. Narrow code/rate writes, late-failure rollback,
  unknown commits, foreign reference isolation and both real-display refresh routes are tested.
  This does not implement broader linked-reference changes or production cutover.
- [x] Install the guarded workspace through the explicit production format-3 launcher.
  It neither initializes nor migrates the catalogue and never falls back to legacy startup.
  Ordinary desktop startup still rejects format 3.
- [ ] Verify remaining document editor and desktop parity paths before cutover.
- [ ] Complete transaction/connection ownership and selection/cache notifications
  usable by both GUI and CLI. The explicit owner above covers company/year catalogue reads and
  the two restricted document session families, not all commands or host notifications.
  Do not reuse legacy `startupLocal` on format 3.
- [ ] Route model defaults, calculators, import/export, numbering and trigger-driven
  operations through explicit context or an audited application facade.
- [ ] Port GUI actions domain by domain behind the format-3 guard; preserve existing
  legacy behavior until cutover. Keeping a compatibility facade is acceptable;
  allowing it to issue legacy object SQL on normalized storage is not.
- [x] Exercise production entry points with legacy JDBC and JVM deserialization traps.
  `NormalizedApplicationMigratedAccountingGuiTest` covers selected migrated accounting
  and all five revenue/sales PDF CLI commands. This is path evidence, not proof for
  untested actions.

Coupling signal at baseline: 142 GUI Java files, 40 data Java files and 21 calc
Java files contain the literal `SSDB.getInstance()`. These counts include safe
selection calls and legacy-only overloads; they are **not** 203 proven defects or
203 separate tasks. Reproduce by recursively searching those three directories
under `src/main/java/se/swedsoft/bookkeeping/`, counting matching files, not lines.

### G3 — End-to-end parity and backup/restore
See the [source, parity and recovery evidence matrix](normalized-parity-matrix.md) for exact fixture scope and a reproducible test selection.

- [x] Capture the own-report figures and company, dimension and last-voucher headers
  in one caller-owned read transaction. Render the detached snapshot after closing
  the reopened file with legacy JDBC trapped. The migrated fixture's complete PDF
  text matches the legacy printer, including headings, detached account text and
  amounts. Nine focused Linux tests passed for the renderer.
- [x] Export an own report from `own-report show --output` after closing the read
  transaction. The CLI test reopens a file catalog and checks that the PDF and JSON
  show the selected company's amounts, foreign scope cannot create output, and a
  repeat export leaves the existing PDF and database unchanged. GUI export and
  editing remain separate.

- [x] `NormalizedPaymentRegistrationServiceTest` registers incoming and outgoing partial
  payments by company-scoped SQL invoice identity. The persisted allocation retains the
  existing invoice-number representation, so ambiguous historical numbers are rejected.
  The file-backed tests verify selected year/date, stale previews after credit reservations,
  allocation-insert rollback and retry, and remaining balances and links after reopen.
  26 focused Linux tests passed (2 registration, 11 customer credit, 13 supplier journal).
  Application-owner registration commands bind confirmation to a single selection lease.
  16 focused Linux tests passed, including both directions with retired and reused tokens,
  a lost commit acknowledgement, write fencing and verification of the committed reservations
  after reopening. The guarded workspace can now preview and register a single-invoice
  partial payment, then post it from the journal tab. 14 focused Linux/Xvfb tests passed,
  including both directions from seeded booked invoices, confirmation invalidation, retry
  after a ledger failure, and exact reopened ledger movements. Invoice creation, credit and
  reconciliation are not yet covered together in one desktop test. After integrating
  the updated #360 base, all 14 focused tests passed again. The native GUI test helper
  now retries pointer motion without repeating the click when Swing misses a hover
  event. `CompanyRoundingGuiTest`, `Ink2ReviewGuiTest` and `NativeGuiTestSupportTest`
  passed on Linux/Xvfb at font scales 1, 1.5 and 2 (14 tests per scale).

- [x] Normalize a native format-2 database created from an empty directory by the
  released v1.3.0 code, and separately restore and normalize its full backup.
  `NativeV130NormalizationTest` compares complete ledger, balance sheet and income
  statement JSON with the original release outputs before and after the migration,
  verifies company/year selection and confirms the input backup is unchanged.
  Both integration tests passed on Linux; this fixture covers one manually posted
  voucher, not all format-2 document types or GUI restore.

- [x] On the migrated v1.0.1 fixture, CLI regression tests reopen the selected company/year for
  each command and check stored ledger postings after customer invoice, partial inpayment,
  and credit journals. The customer receivable is cleared by the payment and credit together.
  The supplier invoice/partial outpayment test checks the persisted payment link, payable and
  bank postings, and remaining invoice balance. Both payment creation paths use the selected
  company's account defaults without legacy singleton defaults. All 51 CLI tests passed locally.
  This is not GUI payment parity or recovery of previously booked journal entries.
- [x] Reconcile customer and supplier control accounts after reopening the migrated catalog:
  the selected company/year, opening and closing balances, and all pre-existing ledger rows
  remain unchanged after each complete invoice–partial payment–credit sequence. Exactly one
  row per new journal matches the expected net movement on 1510 or 2440. Both CLI regression
  tests passed on Linux. GUI posting and reconciliation remain unverified.

- [x] `NormalizedApplicationMigratedAccountingGuiTest`: activate a normalized copy of the
  v1.0.1 database fixture, select company/year and post a manual voucher via the guarded
  workspace. Close the workspace, shut down the file database and reopen both. Compare
  complete ledger, balance sheet and income statement results before and after the posting
  against an independent copy using legacy storage. Reject legacy singleton JDBC access and
  check that the active normalized catalogue contains neither legacy tables nor object columns.
  Linux/Xvfb: 19 focused tests passed, including the fixture and workspace regressions.
  The existing `NormalizedApplication*Test` display CI selection includes this test.
  This covers one migrated manual-voucher workflow, not production startup or all of G3.

- [x] On the same migrated fixture, the supplier CLI workflow also posts the credit for
  the outstanding balance after partial payment. After reopening it checks the saved source
  invoice link, the payable, expense and VAT entries, zero outstanding balance and a return
  to the original payable ledger balance. Both customer and supplier workflows passed locally.
  This does not establish normalized GUI payment parity.

- [x] Reopen populated customer, supplier and product registers after explicit file HSQLDB
  shutdown with legacy singleton JDBC trapped. The same keys in two companies retain
  distinct addresses, project/result-unit links and product components; lookups, translations,
  null defaults and stored prices are checked. Linux: 39 focused store tests passed,
  including existing file-reopen coverage for orders, quotations, purchase orders and
  stock documents. This is repository coverage, not register editing or GUI parity.
- [ ] Run normalized GUI workflows for company/year selection, register editing,
  voucher posting/correction, invoices/credits/payments, periodic generation,
  purchasing, stock and custom reports. Cover copy/convert/import/export actions.
- [x] Normalized CLI payment journals reject unresolved accounts on nonzero postings
  before compression can net those rows together. On the migrated fixture, both preview
  and commit reject a missing account for each payment direction without changing the
  ledger, entered flag or journal counter. Restoring the account permits normal posting.
  Five focused CLI and payment-store tests passed locally.
- [x] Both normalized CLI payment commands reject journal periods crossing the selected
  accounting year, in preview and commit mode. Two migrated-fixture CLI tests passed on
  Linux, comparing the voucher list, payment state and valid journal preview before and
  after rejection. This carries forward the regression coverage from #355 without
  duplicating the year guard now owned by the shared journal service.
- [x] Force the final ledger insert to fail after normalized CLI payment journal writes.
  In both directions, reopening shows the same payment snapshot, voucher list and journal
  preview/counter as before the attempt. Removing the test constraint permits posting and
  the rest of the invoice/credit flow. Both Linux CLI regression tests passed; this does not
  cover GUI transaction ownership or an uncertain commit result.
- [ ] Verify accounting journals, taxes, balances, dimensions and stock against
  equivalent legacy fixtures, including failure and restart midway through writes.
- [x] Normalized CLI backup uses the detected data format and JSON-only metadata. Restore
  checks the staged database's format and installed schema before replacing the target.
  The v1.0.1 migration fixture test posts a voucher, backs up, restores into a new directory,
  reopens and compares ledger rows. A mislabeled overwrite is rejected without changing the
  restored ledger. Linux: 20 focused CLI, backup and legacy-compatibility tests passed.
  Format-3 CLI creation now uses the same blocking HSQLDB snapshot as the guarded GUI,
  instead of copying the source after releasing the engine lock. The round-trip test
  also checks CLI history, no overwrite by default and refusal of output under `db`.
- [x] Reopen the physical activation rollback ZIP from the v1.0.1 fixture in an isolated
  data directory. Extracted catalog files match the retained source; the reopened legacy
  accounting-core fingerprint matches the migration source. The active catalog, retained
  source and ZIP remain unchanged. Linux: all 4 migration-service tests passed. This is
  offline validation of a rollback copy, not an in-place replacement or GUI restore.
- [x] Engine-coordinated live snapshots use the catalog's actual format rather than
  the desktop default. A format-3 snapshot has a JSON manifest and no serialized
  `backup.info`; staged restore and reopen preserve committed rows and binary data.
  Format 2 still emits legacy metadata, and refusal of a newer format leaves an
  existing archive untouched. All 19 focused Linux backup tests passed.
- [x] Add a format-3-only restore-to-copy operation for the future GUI path. It
  refuses historical ZIPs before reading serialized metadata, stages and validates
  the schema before installing the database, and never replaces an existing data
  directory. Linux: 21 backup tests passed, including reopening a restored copy with
  committed rows and binary data intact while the source stays open, and rejecting
  an incomplete catalog without creating the destination.
- [x] The opt-in normalized workspace creates a live ZIP and restores it into a new
  data directory without replacing the active catalog or an existing archive or target.
  A real-display test on a migrated v1.0.1 fixture reopens the copy in a separate
  workspace and compares its complete ledger, balance sheet and income statement with
  the pre-backup state. It verifies the active source retains a later posting and the
  archive is byte-identical after refusal to overwrite. The same dialog refuses the real
  v1.0.1 backup, points to migration, and leaves the archive, target and active selection
  unchanged. Legacy singleton JDBC is trapped. This does not wire production startup
  or historical restoration; `SSBackup`/`SSBackupDatabase` still use object streams.
- [x] Document the [separate-directory historical restore](historical-backup-restore.md)
  through the explicit CLI migration boundary. On Linux, an assembled JAR verified,
  previewed, restored and normalized the v1.0.1 and v1.3.0 full backups without changing
  either archive. The reopened v1.3.0 copy matched the release's ledger, balance sheet
  and income statement. This covers the named fixtures, not all historical archives.
- [x] Add an explicit format-3-only CLI restore to a new directory using the same
  staged restore as the guarded GUI. The CLI test previews without creating files,
  reopens the copy and compares ledger rows from a migrated v1.0.1 database, and
  verifies that the archive and source ledger are unchanged. Historical archives are
  refused before deserialization and even an empty existing destination is rejected.
- [x] `backup verify --normalized-only` checks the archive and format-3 metadata
  without opening JDBC or deserializing legacy metadata. The CLI test compares the
  result on a JSON-only archive, rejects historical metadata without opening an
  object stream, and verifies that the archive and data directory are untouched.
  Schema validation still happens on staged restore; the CLI default is unchanged.
- [ ] Verify the normal GUI and CLI restore paths for normalized backups without
  legacy domain deserialization at cutover.
- [ ] Pass full headless and GUI-enabled tests, assembled-JAR smoke, fresh-install,
  upgrade, rollback/interruption and reopen checks on Linux, Windows and macOS.
  Current headless success with GUI skips does not satisfy this gate.

### G4 — Default cutover and legacy retirement

- [x] Exercise every packaged normalized schema prefix (V1–V22) in a separate
  HSQLDB file catalog. Close and reopen before upgrading, validate the installed
  history and checksums, and apply only the missing scripts. After a second reopen,
  verify scoped account and voucher links, row order, null amounts and exact
  30-decimal ledger/opening balances. All 32 focused Linux schema tests passed.
  This covers the SQL runner, not historical Java migration or production upgrades.

- [x] Prepare an explicitly requested new format-3 staging directory with the
  complete packaged schema history, six BAS 2026 templates and typed shared
  lookups. The service reopens the file database and verifies core/lookup and
  template fingerprints before marking it format 3. File tests verify the marker,
  exact ordered templates and lookups, no legacy tables, triggers or object columns,
  and refusal to modify an existing destination. No demo company is created here.
- [x] Install a verified fresh catalog for an exclusive, explicit caller. The move
  refuses an existing `db` directory and leaves other data-directory files alone.
  Reopen at the installed path and recheck the marker, schema history and fingerprints
  before allowing startup. An injected post-move change leaves the recovery marker
  and blocks ordinary opening. This is a service only, not a startup change.
- [x] Open a file catalog produced by the real fresh initializer in the guarded workspace.
  Create the first company with the bundled SEK lookup and the first year from the bundled
  BAS Aktiebolag plan, explicitly apply the context, and post voucher 1 through its owner.
  Reopen the catalog and verify both 125.50 voucher rows and the exact ledger balance with
  legacy JDBC trapped. This is not packaged first-run or normal-startup coverage.
- [ ] Use the verified fresh-catalog initializer in normal startup at the coordinated
  cutover. Packaged new-install and first-run workflows still need evidence.
- [x] Reject future application data formats in CLI dispatch before selecting either
  persistence implementation. A file-backed format-4 fixture retains its marker,
  schema and data after refusal. Format-2 initialization and migrated format-3 reads
  remain unchanged; seven focused Linux format and runtime tests passed.
- [ ] Enable GUI format-3 opening only after G1–G3 evidence, with explicit supported
  schema/version handling and actionable recovery messages.
- [x] Record the normalized format marker on the verified staging catalog before activation.
  The v1.0.1 integration test reopens staging, verifies the source still reports the legacy
  format, then activates directly and reads the marker without any post-activation writes.
  Linux: all 27 focused migration, activation, recovery and CLI tests passed.
- [x] Refuse ordinary desktop and CLI startup when normalized staging remains, or the active
  database is missing and a retained source exists. Check before JDBC/engine upgrade so a CLI
  open cannot create a fresh database over the interrupted state. A completed swap with a
  retained source and no staging is still openable by the CLI. The desktop format guard stays
  in force. Linux: 12 focused recovery, activation and normalized payment-flow tests passed.
  After integrating #342 and sharing the recovery check with `database normalize`, 27 focused
  tests passed under Xvfb. Swing test component lookup now runs on the event dispatch thread
  to address a Windows test failure caused by traversing the live component tree off-thread.
- [x] Exercise failed activation swaps with a filesystem fault after moving the source aside.
  Successful rollback restores the original catalog bytes; a failed rollback preserves both
  errors, the retained source, staging and the byte-identical physical rollback ZIP. Both
  states block a migration retry until recovery. On the v1.0.1 fixture a subprocess also
  halts immediately after each directory move. A fresh process state detects abandoned
  activation, refuses retry and reopens the retained legacy and staged/active normalized
  catalogs with matching accounting-core fingerprints. Linux: 11 activation/recovery tests passed.
- [ ] Make supported legacy activation an explicit verified staging operation;
  preserve original sources and rollback archives, including failure recovery.
  Operator recovery and the production integration still require verification.
- [ ] Remove legacy domain persistence from normal GUI/CLI runtime; retain the
  historical reader only in the migration/restore compatibility boundary.
- [x] Keep the staging recovery signal until the reopened active catalog passes verification.
  An injected post-swap verification failure preserves the active files, retained source and
  rollback ZIP, reports their paths and blocks migration retry. The successful v1.0.1 path
  still removes staging. The reopened active catalog must now also pass the packaged
  schema-history check and match every domain fingerprint already verified in staging.
  On the real v1.0.1 fixture an injected post-swap company-detail change blocks opening
  and leaves the retained source and extracted rollback ZIP contents byte-identical.
- [ ] Audit packaged resources and normal runtime paths for domain object SQL and
  serialized domain payloads; keep `bookkeeping.config` GUI preferences out of
  scope as specified by the design, not as an accidental blocker.
- [ ] Update user/operator documentation and verify the original #75 definition
  of done before declaring the transition complete.

## Status and scope control

Issue #75 was closed on GitHub before this audit, but its documented definition of
done is not met. GitHub closure is not completion evidence. This checklist records
the remaining work regardless of that issue's tracker state.

This audit changes no runtime behavior, enables no migration or GUI feature, and
adds no blanket upgrade/repair command. Report progress by completed operations,
verified end-to-end workflows and gates, not accumulated PRs or total test count.
Update this ledger with each cutover PR; avoid treating every optional recovery
feature as a prerequisite for normal application cutover.


## Guarded initial opening balances (2026-11-23)

The seventh opt-in workspace tab supports explicit initial balances for an empty selected
year only: active balance accounts, signed cent-exact amounts, balanced preview and separate
atomic confirmation. Any existing balance or journal blocks insertion; there is no
replacement, carry-forward, rounding, year-setting change or inferred balancing account.
Owner-bound single-use previews, stale-input checks, rollback and shared uncertain-commit
blocking apply. See [normalized-initial-opening-balances.md](normalized-initial-opening-balances.md)
for the workflow and boundaries. Format-3 normal startup stays guarded and format-2
creation remains unchanged. This does not complete G2/G3 or issue #75.


## Guarded balance-sheet and income-statement views (2026-11-23)

The existing financial-report tab also offers two explicit, read-only report kinds:

- **Balance sheet:** enter the inclusive **To** date; **From** is disabled and unused.
  Rows show signed debit-minus-credit balances from stored year opening and eligible
  entries through that date. Totals expose assets, liabilities/equity, current-year
  result and difference. Current result excludes opening amounts; the visible difference
  is assets minus liabilities/equity minus current result, not an accounting certification.
  No rounding or adjustment is applied to force a zero difference.
- **Income statement:** enter explicit inclusive **From/To** dates. Only period result-account
  movement is included, credit minus debit. Opening amounts and earlier entries are excluded.
  The period result is shown; there is no inferred comparison period or balancing adjustment.

Zero rows are omitted by the existing shared calculator. Current catalogue labels, inactive
accounts and eligible historical rows follow the same explicit-account resolution as trial
balance/ledger. Generate is explicit; changing inputs clears results without automatically
reading storage. Both kinds use the same owner lease, serializable read/rollback transaction,
background worker, stale-callback fencing, host interlock and uncertain-commit block.

No new tab, PDF/export UI, write command, legacy-frame integration, schema migration,
dimension filtering, backup/restore or default cutover is introduced. Format-3 normal
startup remains guarded and format-2 creation is unchanged. These views do not complete
G2/G3 or the technical definition of done for issue #75.


## Guarded displayed-report snapshot PDF (2026-11-23)

The financial-report tab can export its successfully generated immutable display snapshot
as a new PDF, with explicit destination selection and atomic no-overwrite publication.
No SQL re-read, recalculation, rounding or accounting write occurs during export.
Input/context changes disable export until Generate succeeds again. Accepted exports may
finish against their original snapshot after retirement; late UI callbacks are fenced.
See [normalized-report-snapshot-pdf.md](normalized-report-snapshot-pdf.md) for file safety,
hard-link filesystem requirements, snapshot/legacy-layout boundaries and regression tests.
This does not activate normal format-3 startup or establish full G2/G3/#75 completion.


## Guarded read-only VAT report (2026-11-24)

The existing financial-report tab now supports explicit inclusive-period VAT boxes and
VAT snapshot PDF export, with current account-code mappings and the existing per-account
whole-unit truncation rules. The lease-owned read rolls back and never commits; normalized
VAT aggregation uses explicit row account numbers, not legacy account/validity getters.
No settlement, filing, currency conversion, new tab, schema/CLI command or default cutover.
See [normalized-vat-report-view.md](normalized-vat-report-view.md) for exact rules and bounds.
This does not complete G2/G3 or issue #75 technical requirements; startup guard stays enabled.


## VAT settlement planning isolation (2026-11-24)

The existing hydrated-year/explicit-input VAT planner now resolves only supplied account
numbers and creates an unnumbered voucher, leaving numbering to its explicit writer.
The legacy SSDB overload retains its existing lookup/numbering path; amounts and rounding
are unchanged. See [normalized-vat-settlement-isolation.md](normalized-vat-settlement-isolation.md).
This is a backend prerequisite, not settlement UI activation, a new posting command,
period locking/filing, or G2/G3/#75 completion. The guarded VAT view remains read-only.


## VAT rounding policy audit (2026-11-24)

The [rounding audit](vat-rounding-policy-audit.md) identifies two distinct blockers:
report truncation before account aggregation, and settlement truncation of the raw net
instead of deriving control from declared tax fields. Six executable examples cover
positive/negative corrections, cross-field fractions, payable/refund and mixed signs.
The audit cites whole-krona legislation and Skatteverket's field-49 formula, separates
the field-total interpretation from complete filing compliance, and changes no production
behavior. The guarded view/PDF still use legacy calculations and are not validated filing
or settlement previews. Do not activate settlement on the strength of planner isolation
or balanced vouchers alone; policy agreement and existing workflow safety gates remain.


## Opt-in explicit VAT declaration policy (2026-11-24)

Hydrated-year `VatService.declarationReport`/`declarationPlan` now implement an explicitly
named field-total whole-krona policy and derive control from the same declared tax fields.
Exact clearing includes every supported VAT tax-field code; settlement roles must be
explicitly coded R1/R2/A. See [explicit-vat-declaration-policy.md](explicit-vat-declaration-policy.md).
Existing compatibility `report`/`plan`, guarded VAT view/PDF and CLI do not select this policy.
This backend prerequisite does not add an owner entry point, new posting command, period
lock, stale/duplicate-source checks or uncertain-commit handling. Those safety gates and
explicit future report/preview/PDF policy selection remain required before activation.
Startup guard stays enabled; no default cutover, G2/G3 or issue #75 technical completion.


## Guarded explicit VAT field-total report choice (2026-11-25)

The financial-report tab now exposes the declaration report as a separately selected,
read-only choice with policy-labelled displayed-snapshot PDF export. The existing
per-account compatibility choice retains its amounts and is explicitly labelled.
The lease-owned `vatDeclarationReport` validates selected-year periods, shares the
SERIALIZABLE rollback-only read lifecycle and never invokes a planner or writer.
Input revisions fence late results after policy edits. See
[normalized-vat-declaration-report-view.md](normalized-vat-declaration-report-view.md).
No settlement workflow, filing, default cutover, guard removal or G2/G3/#75 completion.


## Guarded immutable VAT settlement preview (2026-11-25)

A separately selected read-only proposal now shows exact clearing/control/rounding
rows and the declared total, captured in one lease-owned SERIALIZABLE read. The
adapter copies immutable scalar DTOs and exposes no mutable voucher, writer, number
assignment or posting token. Display/PDF warnings say NOT POSTED and explicitly
exclude bookability/dimension/source-freshness/duplicate-period approval. See
[normalized-vat-settlement-preview.md](normalized-vat-settlement-preview.md).
Posting still needs owner transactions, source revalidation, bookability/dimension
validation, duplicate/overlap policy, period restrictions and uncertain-commit
handling. Balanced previews alone do not satisfy those gates. No settlement posting,
filing, default cutover, guard removal or G2/G3/#75 technical completion.


## Read-only VAT account/dimension observations (2026-11-25)

The frozen settlement preview includes non-exhaustive observations of inactive
proposed accounts and missing required dimensions. Initially, source observations
reported dimensions omitted by account-level planning. With the dimension grouping
below, they report missing or mismatched exact group reversals, even on net-zero
accounts. Observations remain captured in the same read and displayed/exported
without mutating proposal arithmetic.
An empty list explicitly does NOT approve posting. No readiness flag, posting token,
UI/API activation or validation of all remaining gates is added. See
[normalized-vat-settlement-diagnostics.md](normalized-vat-settlement-diagnostics.md).
Owner posting transactions, complete bookability/dimension/source validation,
duplicate/overlap and lock policy, numbering and uncertain-commit handling remain
unfinished. Guard stays enabled; no default cutover or G2/G3/#75 technical completion.

### Explicit VAT settlement dimension preservation

The explicit field-total planner preserves exact raw account/project/result-unit groups,
including zero-net accounts. Preview rows/PDF freeze those keys, and diagnostics compare
exact group reversals. Control/rounding do not infer dimensions. Compatibility report/plan
amounts and startup guard are unchanged. No posting authorization or G2/G3 completion.
See [dimension preservation](normalized-vat-settlement-dimensions.md).

### Read-only VAT dimension catalogue observations

The settlement preview additionally captures exact proposed-key membership in the
selected company catalogues and project closure at proposal date, in the same
rollback-only read. Blank/unknown keys and closed/unknown-date projects are findings,
not repairs or posting approval. Other reports do not add catalogue SQL. Planner
amounts, CLI/defaults/guard and remaining posting gates are unchanged. See
[dimension catalogue diagnostics](normalized-vat-dimension-catalogue-diagnostics.md).

## Backend-only VAT settlement source reviews

A separate owner-bound read-only review captures the existing immutable preview and
private conservative source state in one rollback-only read. Rechecking compares
full scoped inputs, not only displayed totals/max voucher; it does not refresh the
old preview, authorize posting, lock sources or reserve a number. Current equality
is not transaction history and cannot guarantee a later write. Existing preview/UI/
PDF amounts/resources/defaults/guard remain unchanged. See
[source review boundaries](normalized-vat-settlement-source-review.md).

## Guarded explicit source recheck

Settlement Generate now uses the owner-bound read-only review capture. The separate
Recheck sources control reports current equality/difference in status only, without
refreshing the old table/header/PDF or approving posting. PDFs explicitly exclude
mutable check outcomes and remain frozen/exported without SQL. Edits, replacement,
closure and read failures clear review/export capability; pending/host/uncertainty
fences remain. Other report choices, amounts/defaults/guard and remaining posting
gates are unchanged. See [source recheck](normalized-vat-settlement-source-recheck.md).

## Frozen proposed row/amount observations

The settlement preview also captures [limited exact row/amount findings](normalized-vat-settlement-amount-diagnostics.md)
in the same read, without new SQL or amount changes. Proposed-row and total positions
are distinct from source references; fractional cents and storage/manual-entry
range observations do not round, repair or authorize posting. Source checks remain
status-only; old warnings/PDF stay frozen/exported without SQL. Empty findings, a
source match and balance do not approve posting or the remaining gates.


## G2 — Selected-year VAT history reads

- [x] Read [recorded VAT evidence](vat-settlement-history-policy.md) through the active report
  lease and compare it alongside accounting inputs in settlement reviews and rechecks. Invalid
  evidence fails closed. No coverage is accepted, even when the source check matches.
- [ ] Define review authority, bind acceptance and corrections to accounting sources, and
  enforce period overlap and posting atomically. No posting or format-3 startup change here.
