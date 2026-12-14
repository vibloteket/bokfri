# INK2 räkenskapsschema: reviewed accounting underlay (#268)

## Scope

First declaration type in the SRU work: INK2, selected explicitly under company
settings. The existing Räkenskapsschema menu opens its review dialog. Company
form alone does not choose a declaration. Other declaration types retain their
legacy path and are **not fixed by this change**. SIE export is explicitly a
later step: it still uses the stored account SRU properties, not report decisions.
Issue #268 must remain open for other types, SIE and remaining rule-policy work.

This produces an auditable accounting underlay, not a tax return, fiscal
adjustments, tax calculation, declaration-year certification, currency conversion
or declaration rounding. Monetary decimals and accounting currency are retained
and disclosed. No account properties, chart, vouchers or year balances are changed.

## Source/version, not a guessed declaration year

BAS's public SRU page still linked the 2024-11-19 INK2 workbook when checked on
2026-12-03. It is headed **Konton i BAS 2023**. The report therefore identifies
`bas-ink2-2024-11-19`, the actual selected accounting-year dates, source URL and
SHA256; it does not rename that source to “INK2 2026”. Applicability must be
reviewed explicitly for each generated underlay. No network request is made at
runtime. All 84 field rows are checked against the pinned original workbook.
See `src/test/resources/sru/README.md` for sources and reproduction rules.

The legacy printer has fixed three-digit SRU groups. Filling blanks with modern
four-digit codes alone cannot repair it. The INK2 route uses its own versioned
catalogue and reviewed printer; the legacy printer is not repurposed for other
forms before their rules have been implemented and verified.

## Calculation and review

- Inputs are immutable debit-minus-credit account balances from one explicit
  accounting year and its captured vouchers, not global account caches.
- Opening balances apply to 1000–2999 only. Result opening balances, invalid dates,
  out-of-year vouchers, missing accounts and unbalanced vouchers stop the flow
  with an explanation. Crossed rows are excluded. Activity that nets to zero
  remains visible; unused accounts are not manufactured as missing mappings.
- Entydiga source mappings are automatic. A stored code that agrees with an
  unconditional candidate is retained, including an explicit 7511/7512 choice.
- 40xx–47xx can represent raw materials/supplies (7511) or goods (7512). Missing
  choices stay unresolved, rather than receiving an arbitrary default.
- Financial/operating sign pairs use the net of the whole exact source account
  set, not the signs of individual accounts. A zero group selects neither field.
- A partly conditional expression is kept separate: 8810 is sign-dependent;
  fixed 8819 belongs to 7420 independently of 8810's net.
- Closing result 899x uses **debit-positive profit**, unlike credit-positive
  financial income netting: debit 8999 / credit 2099 books profit, selecting 7450;
  the inverse books loss, selecting 7550. The evidence records the actual basis.
- Asymmetric source conditions (886x–889x versus 884x plus 886x–889x) remain
  unresolved until explicitly reviewed; the implementation invents no missing
  symmetric rule.
- A stored manual/unknown conflict is shown without changing its original value.
  An unreviewed stored code blocks the entire conditional group's allocation.
  “Använd BAS-regeln” explicitly keeps that account in source-group netting while
  leaving its stored code untouched. Choosing a specific field explicitly removes
  that account from automatic netting and records the exclusion. The remaining
  group's net and every individual allocation are visible in the evidence.

Unresolved mappings, unknown same-edition suggestions, or unreconciled annual
result **disable creation**. The operating result, booked 899x closing result,
mapped income/expense lines and 7450-minus-7550 must agree. Users must book/check
the annual result before obtaining this final INK2 underlay; the feature neither
posts a closing voucher nor fabricates a result. Interim/draft tax-form output
with an unbooked result is not implemented here.

## Explicit acceptance and saved suggestions

Creating the report explicitly accepts the current review. Unresolved mappings and
a mismatched annual result still block creation. The active table editor must
commit before acceptance. The printer receives the exact accepted immutable snapshot;
it does not reread balances after review. Reopen after new bookkeeping.

Saving suggestions is separate, explicit and unchecked by default. Suggestions
are per company, declaration and source edition, keyed by account number. They
are reusable proposals, **not historic approval**: opening any old or new year
still requires a fresh review and explicit creation. No saved accounting year or prior PDF is
rewritten. The underlay includes the actual rules, codes and balances used.

Other-edition/unknown keys are preserved. Unknown same-edition values stay visible
and block acceptance until explicitly resolved. Cancel/close neither saves nor
prints. On requested save, the factory reloads the company, rejects concurrently
changed suggestions, updates only report metadata and verifies SQL readback
because the legacy updater can log an SQL failure rather than throwing one.

The compatible serialized company blob keeps UID 1. Old blobs have no suggestions.
Defensive-copy and real SQL/backup-restore tests cover known and unknown values.
The normalized-database project remains paused: its existing loss-prevention guard
also rejects report suggestions before writing. There is no migration or schema
activation and no claim that the paused representation can store these fields.

## Output and verification

The PDF contains all 84 modern INK2 fields, including zeros, followed by account
allocations and source-group net evidence. The report header shows the accounting
year in ISO date format and the accounting currency. The BAS edition, source URL
and checksum appear at the end. Keeping zeros is not a completeness certification.

Verification must cover the real Jasper PDF, actual factory Save/Cancel and SQL
readback, fresh review after changes, unchanged account SRU/voucher/invoice data,
unknown/legacy storage, annual closing sign and reconciliation, group offsets,
zero net, source exclusions and manual decisions. Native tests run on Windows,
Linux and macOS with fonts 1 / 1.5 / 2, using the existing single-click/actual-event
handshake, not injected application actions or test-only resizing.

### Final verification (2026-12-03)

- Full clean Linux Xvfb Java 21 build passed: **1,995 tests** (1,577 unit and
  418 integration), zero failures, errors or skips; fat JAR assembled/installed.
- Fat-JAR CLI black-box and packaged GUI smoke tests passed.
- Checkstyle target passed with 9,721 existing non-blocking findings, not lint-clean.
- Native run **47084095249** passed Windows, macOS and Linux at font scales
  1 / 1.5 / 2. Each platform's logs show three successful executions with
  23 integration tests per scale, including the actual review/factory flows and
  PDF rendering, with zero failures/errors/skips. This is native font-scale
  verification, not manual testing of every Windows DPI configuration.
- The 899x sign-basis mutation test fails when closing profit is incorrectly
  treated as credit-positive financial income; restoring the debit-positive
  closing basis passes. This is a mutation test, not a released-version claim.
- The first full run caught a missing documentation entry in the report-template
  inventory. That entry was generated and registered, the inventory test passed,
  and the complete final clean build above passed. No tests were removed/relaxed.

Final application/test source: `497bf27e7a90081ee9f2fe20e48bc8d9dbcc09b2`.
Subsequent commits only register/report verification documentation; no application
or test changes follow the native run. No merge or release was performed.
