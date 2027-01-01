# VAT settlement history policy (#75)

## Fail closed for unknown history

Existing vouchers have no authoritative structured VAT-settlement-period history. A newly empty
registry would mean **unknown**, not **unsettled**. Descriptions, VAT account balances, zero totals,
and matching source snapshots must not silently establish a reviewed baseline.

The agreed policy is that future posting must be blocked unless explicit reviewed history covers
**every date** of the requested period, and no known settlement overlaps that period. Reviewed
coverage may include known settlements; coverage is not itself a claim that all those dates are
unsettled. Known overlapping settlements always block, even within fully reviewed coverage.

## First slice: pure policy only

`VatSettlementHistory` evaluates explicit immutable inputs without SQL, ambient selection, clock,
locale, voucher inspection, numbering or writes:

- `Scope`: explicit legacy company/year selection identifiers and inclusive fiscal-year bounds.
  These identifiers are opaque integers (including zero), not SQL BIGINT row identities.
- `Period`: valid inclusive `LocalDate` endpoints, including a single day.
- `Snapshot`: copied lists of reviewed coverage and known settlement periods for that exact scope.
- `inspect`: copied findings for every unreviewed gap and every known overlapping settlement.

Intervals may be adjacent, unordered, nested or duplicated. Reviewed coverage is considered as a
union without modifying the original lists. A one-day gap remains unknown. Known settlements sharing
an endpoint with the request overlap; immediately adjacent ones do not. Duplicate known facts are
retained, never treated as cancellations or reversals. Gap findings are in calendar order, followed
by full conflicting known periods in input order. Nothing infers a voucher reference.

Missing inputs, malformed periods, scope mismatches (including fiscal bounds), and dates outside the
specified fiscal year are rejected. Out-of-year facts are not silently clipped or ignored. Both
unreviewed coverage and known overlaps are reported when both apply. Leap days, non-calendar fiscal
years and extreme `LocalDate` endpoints are supported. Sorting coverage costs O(n log n); the scan
and known-settlement checks are linear, not per-calendar-day work.

## Trust boundary of the pure policy

The pure policy has no application dependencies; its inputs alone do not authorize a write.
A caller can construct these plain data records. A `Snapshot` is consequently not proof of an
authorized review, an owner-bound capability, or persisted provenance. Empty findings mean only
that the supplied facts contain no history-policy conflict. They do not certify those facts, approve
posting, reserve a number, guarantee later write safety, or validate amounts/accounts/dimensions.

A later slice must establish persisted, company/year-bound reviewed provenance, explicit review
semantics and a safe correction path. No automatic or one-click certification has been added. Any
future writer must obtain authoritative history itself and enforce overlap protection atomically
with voucher creation, including concurrent writers and rollback. This pure assessment alone must
never be used as a reusable posting token. New-year creation must not silently manufacture reviewed
coverage either.

Existing report and settlement preview behavior is unchanged. Posting remains unavailable;
format-3 startup remains guarded and issue #75 remains open.

## Recorded evidence storage (V22)

V22 adds three initially empty tables: `vat_history_evidence`, `vat_history_coverage` and
`vat_history_known_settlement`. It adds no rows and changes no existing accounting tables. Header
records carry exact company/year SQL foreign keys, recorded fiscal bounds, nanosecond-capable UTC
instants, claimed reviewer text and an opaque evidence reference. Ordered child periods retain
separate coverage and known-settlement claims, including duplicates. Required attribution, date
shape, position and foreign-key constraints are enforced in SQL. Year/company deletion cascades to
its evidence and children; unrelated scopes survive. Evidence is not an independent archive.

`NormalizedVatHistoryReader.read` resolves explicit legacy selection identifiers to SQL BIGINT keys
without narrowing or conflating them. It requires the caller's serializable transaction and never
changes connection state, commits, rolls back or closes that connection. It reads only that exact
company/year and preserves each evidence record separately; it does not union different records
into a baseline or return an accepted policy `Snapshot`. Empty tables yield an empty evidence list,
not reviewed coverage. A missing V22 schema is a read failure, never empty history.

Changed/missing fiscal bounds, out-of-year periods, nonconsecutive child positions and missing/blank
attribution fail closed. SQL cannot enforce all cross-table date relationships; the reader checks
them before returning any history. Header order is database identity order, child order is recorded
position order; neither implies authority or acceptance. Reading costs two scope/header SELECTs
plus two child SELECTs per evidence record. Callers must keep the serializable read transaction
short and own its rollback/close lifecycle.

This storage records **claims**, not authenticated identities, reviewer permissions, immutable audit
proof, voucher links, accepted baselines or posting history. Attribution/reference text is not
verified evidence; records are not append-only or tamper-proof. There is deliberately no
review-acceptance command, automatic import/backfill, owner write integration, UI/PDF/CLI evidence display, correction
workflow or baseline generation. Initial reader tests use explicit SQL fixture inserts; these are
not an application review shortcut. Existing migration machinery installs V22 only where it already installs catalogue
migrations; no new startup upgrade or legacy import path was added. Safe review/correction semantics,
source binding, authority and atomic overlap enforcement remain prerequisites for future posting.

## Explicit evidence recording (no review acceptance)

`NormalizedVatHistoryWriter` appends one explicit claim record to the existing V22 tables. Its
immutable `Target` specifies both SQL row identities and the legacy company/year/fiscal scope;
`Draft` contains only caller-supplied attribution and period claims. These are plain data records,
not owner-bound review capabilities. Actor/reference text must be nonblank and fit SQL limits;
periods must lie inside the specified fiscal year. Lists are copied before any SQL. Values are
preserved, never trimmed, rounded, inferred, merged or deduplicated. Empty and overlapping claims
are permitted precisely because recording is **not acceptance** of reviewed history.

The caller must supply an existing SERIALIZABLE transaction with autocommit off. The writer uses
the reader to revalidate actual SQL identities, legacy scope, fiscal dates and existing evidence,
then stamps one instant from an explicit clock. A removed/replaced year cannot silently inherit an
old target even if its legacy identifiers and dates are reused. This protects scope identity, not
source-voucher equality, reviewer authority or evidence authenticity.

An unnamed savepoint surrounds header/ordered-child insertion and exact read-back verification.
Missing keys, unexpected row counts, read failures/mismatches and late child failures reject the
append. A failed append attempts rollback to its own savepoint without discarding earlier caller
work or replacing caller savepoints. Failed rollback/release is exposed as suppressed cleanup
failure, never reported as success. On **any exception**, the caller must fully roll back its
transaction before reuse; it must not automatically retry. The method does not commit, fully roll
back, close the connection, or change connection settings. A returned record remains uncommitted
until the caller commits; rolling back afterwards removes it. This API provides no durable commit
acknowledgement. Separate attempts can record duplicate claims; it is not an idempotent command or
concurrent settlement-overlap gate.

The API has no update/delete/accept methods, but direct SQL can still alter the underlying tables.
It is not an append-only audit guarantee. No voucher, number reservation, accepted baseline or
posting status is created. Recorded coverage is still only a claim: neither an empty record nor a
full-year claim establishes accepted review coverage. The low-level writer only records claims. Approval and posting are separate owner operations,
described below.

## Owner-scoped reads and settlement source comparison (G2)

`NormalizedFinancialReports.vatHistoryEvidence()` returns the immutable V22 claims for the
active legacy company/year identifiers and checks the selected fiscal bounds. It uses the
shared gate and rollback-only SERIALIZABLE transaction without loading vouchers. The SQL IDs
identify the rows found at read time; a lease is not proof of their continuity. No reader
certifies provenance, applies the pure policy or constructs a writer target automatically.

Settlement Generate and Recheck also read that history **in their own existing transaction**
(two scope/header queries plus two per record). An addition, deletion or edit can therefore
change the check even if the accounting proposal is identical. Exact restoration can compare
equal. The review handle remains opaque except for its original preview. Invalid evidence
fails these reads; ordinary preview, VAT reports and frozen PDF export do not read evidence.

`NormalizedApplicationVatSettlementSourceReviewTest` checks isolation, changes to both period
lists and attribution, malformed positions, rollback-only reads, selection and uncertainty fences.

## Reviewed format-3 CLI posting

After approving the applicable evidence, run `vat settle --reviewed --from YYYY-MM-DD
--to YYYY-MM-DD` for the selected company and year. Review the proposed voucher rows and
history findings. To post, repeat the same command with `--commit --actor NAME --review-id ID`,
using the ID from the preview. The ID detects changed sources; it does not approve evidence
or grant permission to post. A changed review requires a new preview and confirmation.

Without `--reviewed`, the compatibility preview is unchanged and format-3 posting remains
blocked with `VAT_SETTLEMENT_APPROVAL_REQUIRED`. Format-2 posting is unchanged.

## Posting in the explicit format-3 desktop

Recording a claim, approving that exact claim, and posting are three separate actions. In the VAT
settlement view, generate a fresh proposal after approving evidence. Review the displayed rows and
confirm posting with the operator's name. Approval covers only the dates in the approved claim;
known overlaps block even when the claim reporting them has not been approved.

The owner rechecks sources and verified approvals in the posting transaction. It rejects unknown
coverage, overlaps, locked dates and unresolved diagnostics. The voucher and attributed settlement
receipt commit together, or neither does. Settled dates are protected from later voucher writes;
there is no automatic reopening or generic reversal of the settlement voucher. If the commit outcome
is unknown, stop and inspect the reopened catalog rather than retrying. No evidence or settlements are
inferred at migration. Both desktop and the reviewed CLI use the same posting operation.

The separate company-wide lock can be reviewed with `year posting-lock --through YYYY-MM-DD` and
advanced with `--commit --actor NAME` on an explicit company and year. The boundary is inclusive and
can only advance. A correction can post in an open period without rewriting the original voucher.

## Verification

`VatSettlementHistoryTest` covers unknown history, full/partial/adjacent coverage, one-day and edge
gaps, inclusive overlap, independent blockers, duplicate facts, immutable lists, wrong scope,
invalid/null/out-of-year inputs, leap days, non-calendar fiscal years and date extremes. A fixed-seed
500-case comparison checks interval findings against an independent day-by-day coverage/overlap
oracle. Those pure policy tests require no database or graphical display.

`NormalizedVatHistoryReaderTest` verifies V21-to-V22 upgrade/idempotence without voucher inference,
scoped BIGINT/zero-legacy identities, exact attribution/time/order, independent evidence records,
SQL constraints, malformed and stale reads, transaction ownership, rollback, file-database reopen
and deletion isolation. The core schema contract explicitly includes V22 and its three tables.
`NormalizedVatHistoryWriterTest` adds exact claim round trips, BIGINT/legacy identity checks,
replacement rejection, input immutability, scoped isolation, SQL constraint and late-write failures,
missing keys/row-count checks, failed or mismatched read-back, unchecked driver failures, savepoint
rollback/release uncertainty, caller transaction ownership and committed file-database reopen.
