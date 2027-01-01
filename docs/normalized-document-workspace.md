# Explicit normalized document workspace

After explicit company/year Apply, a third [Manual voucher](normalized-manual-voucher.md) tab
supports new cent-balanced vouchers using active accounts and explicit company-scoped projects
and result units, including required-dimension and project closure checks. Its previews,
posting, stale checks and lifecycle share the owner and busy/uncertainty boundary; it never
changes the selected document context or supplies dimension defaults. Dimension catalogue
editing, general correction editing and full voucher-frame parity remain outside this restricted host.

A fourth [Voucher register](normalized-voucher-register.md) tab now reads stored journals in
explicit 100-header pages, then opens a selected SQL identity. It shows raw rows and separate
current catalogue labels without writes, inferred totals or automatic selection/refresh after
posting. Reads share the lease/gate and host busy/uncertainty boundary.

A separate fifth [Voucher reversal](normalized-voucher-reversal.md) tab adds exact standalone
reversals with explicit source SQL identity/date/description, preview and atomic reciprocal
correction links. Original rows stay unchanged; linked/ambiguous or already-corrected journals
are refused. This is not document unbooking or general correction editing.

A sixth [Financial reports](normalized-financial-reports.md) tab adds read-only trial balance
and account ledger with explicit inclusive dates and account selection. It combines stored
opening balances with prior/period entries, including both original and reversal journals,
without ambient row resolution, SQL writes, inferred balancing rows or PDF export. Generate
again explicitly after changes; pending reads share the same host/gate/uncertainty interlocks.

The selected company/year also exposes guarded [empty accounting-year creation](normalized-year-creation.md): explicit dates/template, preview and confirmation, with no automatic carry-forward or selection change. An existing company with zero years can use [first-year creation](normalized-first-year-creation.md) directly from its company choice, independently of any active document context. A separate [guarded empty-company command](normalized-company-creation.md) now provides explicit identity/currency/VAT/rounding preview and confirmation, followed by the separate first-year flow. It creates no accounting defaults or automatic document selection; full company-settings parity remains separate.

`org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace` hosts the restricted
customer and supplier views behind the production format-3 guard. This is an opt-in,
dedicated-window integration surface, **not normal `Bookkeeping` startup or full GUI parity**.
New databases created by ordinary startup still use format 2; ordinary startup still rejects format 3.

## Explicit desktop launch

To open an already initialized or normalized format-3 catalog explicitly:

```sh
java -jar bokfri-jar-with-dependencies.jar --normalized-desktop /path/to/data
```

Pass the directory containing `db/`, not the database filename. The launcher
uses the same normalized application owner as the guarded workspace tests. It
refuses missing catalogs, unfinished migrations, and catalogs without the current
format-3 schema. It does not initialize, migrate, or fall back to legacy startup.
Launching without arguments still takes the existing format-2 desktop path.

## Ownership and explicit selection

Construct the panel on the EDT with a dedicated caller-owned `JFrame` and an exclusively
adopted `NormalizedApplicationOwner`. The caller owns frame sizing/layout and disposal;
the workspace owns the application owner and its view/menu lifecycle. Do not retrofit this
panel into an already active legacy application window or share its application owner with
another selection controller. For an already explicitly migrated database, an opt-in caller can
create the host as follows (the factory must return fresh owned connections):

```java
SwingUtilities.invokeLater(() -> {
    var frame = new JFrame("Normalized document workspace");
    var application = new NormalizedApplicationOwner(connections, clock); // lazy; no JDBC here
    frame.setContentPane(new NormalizedDocumentWorkspace(frame, application));
    frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
    frame.setSize(1450, 900);
    frame.setVisible(true);
});
```

This example is not installed in normal application startup and performs no migration.

Catalogue loading and company/year validation run in background workers. No JDBC is opened
on the EDT. Both selectors are noneditable, carry typed identities rather than parsed labels,
and begin with explicit empty choices. Choosing a company resets the year to empty even if
only one year exists. No first entry is silently selected, and no persisted/legacy global
company/year selection is changed. Company names are displayed literally with quoted and
escaped controls, not interpreted as Swing HTML.

Only an explicit Apply starts selection. The old context remains visible while validation or
an accepted original-context write is pending. A failed choice keeps the old lease and views;
reload discards selector drafts, not the active context. Successful validation installs or
replaces **both** document view sessions from one owner lease. Their existing owner-scoped
menu bindings, local committed refresh callbacks and dialog fencing are reused, not replaced
with legacy cache operations. Stable document SQL IDs remain the action targets.

The panel exposes its immutable `selection()` and EDT-only `isBusy()` for explicit host
coordination. This does not introduce an application-wide cache/event bus or claim command
ownership for other domains.

## Uncertainty, replacement and close

A 100 ms Swing timer reads only the owner's in-memory uncertainty flag; it performs no JDBC,
DDL or migration. A failed commit from either family retires both view/menu families, clears
and disables their controls, disables both selectors and Apply/Reload, and presents a permanent
external-reconciliation warning. Retired installed menu routes remain consumed rather than
falling back to legacy storage. A pending load/selection failure cannot overwrite that stronger
warning. Neither reload nor reselect clears the application-level block.

The views and existing menu bindings already qualify committed callbacks by their active
selection; replacement retires old leases and dialogs. An accepted write keeps its original
company/year and can finish before a pending selection replacement. No write is retargeted
by changing selector drafts. A host-installation exception closes the owner rather than
leaving a partially active workspace.

`close()` must run on the EDT. It invalidates late background callbacks, stops the state timer,
retires both view/menu families and closes the adopted application owner. It does not dispose
the caller's frame, shut down HSQLDB or close accepted write connections. Disposing the frame
also closes the workspace via its window listener. The caller must close a panel removed
without disposing its window.

## Validation and scope

`NormalizedApplicationWorkspaceGuiTest` covers both real views, explicit/no-default choices,
literal names, scoped replacement, stale-year refusal with last-good context, reload-discarded
selector drafts, both families and both durability outcomes of unknown commit, consumed menu
routing and unbound-owner isolation, close during initial loading, accepted old-context writes,
late-failure warning precedence and legacy-format refusal without mutation. These are display
tests: headless skips are not evidence of GUI validation.

The three-platform CI display selector now includes `NormalizedApplication*Test`, covering the
shared owner tests, paired-view tests and workspace tests on the existing Linux Xvfb and
Windows/macOS display jobs. This closes the previous selector gap; actual platform run results
must still be checked rather than inferred from local display tests.

Still separate: production application bootstrap/menus for normal opening, company/year
creation and editing, register/voucher and remaining document-family workflows, broader cache
notifications, complete GUI backup/restore and end-to-end parity, default cutover and legacy
serialization retirement. G1–G4 and #75's technical definition of done remain unfinished.


## Guarded initial opening balances (2026-11-23)

The seventh opt-in workspace tab supports explicit initial balances for an empty selected
year only: active balance accounts, signed cent-exact amounts, balanced preview and separate
atomic confirmation. Any existing balance or journal blocks insertion. A separate
preliminary carry-forward action previews balances and any rounding adjustment from the
immediately preceding year without closing it; it never replaces existing balances.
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

## Guarded periodic invoice generation

In **Periodic invoices**, enter an explicit issue date within the selected accounting
calendar and load due installments. Nothing is selected automatically. Choose an installment
by its series SQL ID and stored ordinal, then review the stored customer, scheduled date,
terms and rows. **Create unbooked invoice** confirms only that review. Date or selection changes
invalidate it. After creation the customer invoice list refreshes; posting remains separate.

The owner compares the stored snapshot again, assigns the next invoice number, and commits
one invoice and both added flags together. A stale preview requires a fresh review. If the
commit outcome is unknown, the workspace is blocked; reopen and check before retrying.
This tab does not edit schedules/templates, regenerate installments or change normal startup.

## Draft customer reference service (#458)

The selection-bound reference adapter can review and atomically update only `our_contact_person`,
`customer_contact_person`, `customer_order_number` and `invoice_text` on an unbooked, unprinted
customer invoice or credit with a date inside the selected accounting year. It compares document
identity, customer, year bounds, date, number, original credit link and all four reference values both during review and
inside a serializable confirmation transaction. A changed, printed, booked, foreign or out-of-year
document is rejected. Number, credit link, line amounts, accounting, stock, vouchers and print
metadata are never rewritten. Null and empty values remain distinct. An unknown commit outcome
blocks the owner; do not retry without checking the database.

The guarded customer-document view exposes the reference editor for a selected unbooked invoice
or credit. The form shows the document, customer and year identity, distinguishes NULL from empty
text and displays old and proposed values before the operator explicitly confirms that the document
is still an unissued draft. Editing an input invalidates the preview; changing the active company/year
invalidates the dialog. Saving refreshes only the still-active document context.

An unset printed flag cannot prove that a document has not been exported, sent or otherwise issued;
the operator must establish that before editing. Preview and confirmation do not provide legal
issuance or period-lock guarantees. Other #458 document actions remain separate.

## Delete a truly empty company (#463)

The workspace company selector offers an explicit review and confirmation for a company with no
accounting years. The service is deliberately narrower: **any** row in a table with a `COMPANY_ID`,
including saved company addresses, defaults, counters, registers, dimensions and unknown future
company-owned tables, blocks deletion. It deletes only the company row and relies on database
foreign keys as an additional guard; it never runs the general cascading company-deletion writer.

The review shows the company identity and notes that its profile/settings will be deleted. Its
private fingerprint binds all stored company fields without displaying sensitive mail settings.
Confirmation repeats the complete check in one serializable transaction, and stale changes or
foreign reviews are refused. An unknown commit outcome blocks the owner; do not retry without
checking durable state. An independently active company/year remains selected. External files,
including any logo file referenced by path, and global lookup values are never removed. Normal
startup and the release process are unchanged. Deletion of companies with any retained data and
the remaining company/year lifecycle are outside this narrow action.
