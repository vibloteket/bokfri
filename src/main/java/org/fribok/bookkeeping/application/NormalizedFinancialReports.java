package org.fribok.bookkeeping.application;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore;
import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryApprovals;
import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryReader;
import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryReader.History;
import org.fribok.bookkeeping.service.report.FinancialReportService;
import org.fribok.bookkeeping.service.report.NormalizedOwnReportPdf;
import org.fribok.bookkeeping.service.report.NormalizedOwnReportCalculation;
import org.fribok.bookkeeping.service.vat.VatSettlementAmounts;
import org.fribok.bookkeeping.service.vat.VatSettlementDiagnostics;
import org.fribok.bookkeeping.service.vat.VatSettlementDimensionDiagnostics;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory;

import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Lease-owned financial calculations and scoped commands for own-report definitions. */
public final class NormalizedFinancialReports implements AutoCloseable {
    public record Account(int number, String description) {}

    /** Context of one SQL read snapshot; maximum is not a promise that data never changes later. */
    public record Scope(int company, int year, String companyName, Integer maximumVoucher) {}

    public record Trial(Scope scope, FinancialReportService.TrialBalance report) {}

    public record Ledger(Scope scope, FinancialReportService.AccountLedger report) {}

    public record Balance(Scope scope, FinancialReportService.BalanceSheet report) {}

    public record Income(Scope scope, FinancialReportService.IncomeStatement report) {}

    public record Vat(Scope scope, org.fribok.bookkeeping.service.vat.VatReport report) {}

    /** One frozen proposal row; absent debit/credit stays absent, not an invented amount. */
    public record VatSettlementRow(
            int account,
            String description,
            BigDecimal debit,
            BigDecimal credit,
            String project,
            String resultUnit) {}

    /**
     * Read-only settlement proposal. Contains no mutable voucher, writer or posting token. Balanced
     * arithmetic is not a bookability, stale-source or duplicate-period guarantee.
     */
    public record VatSettlementPreview(
            Scope scope,
            org.fribok.bookkeeping.service.vat.VatReport report,
            LocalDate date,
            String description,
            List<VatSettlementRow> rows,
            BigDecimal debitTotal,
            BigDecimal creditTotal,
            List<VatSettlementDiagnostics.Finding> findings,
            List<VatSettlementAmounts.Finding> amountFindings) {
        public VatSettlementPreview {
            rows = List.copyOf(rows);
            findings = List.copyOf(findings);
            amountFindings = List.copyOf(amountFindings);
        }
    }

    /**
     * Explicit selected-year VAT boxes only; no settlement writer or filing operation is exposed.
     */
    public Vat vatReport(LocalDate from, LocalDate to) throws SQLException {
        return vatReport(from, to, false);
    }

    /**
     * Read-only opt-in field-total whole-krona policy; no settlement plan or writer is exposed.
     *
     * @param from explicit inclusive selected-year start
     * @param to explicit inclusive selected-year end
     * @return one immutable report with its SQL read scope
     * @throws SQLException if the selection is retired, blocked or the read fails
     */
    public Vat vatDeclarationReport(LocalDate from, LocalDate to) throws SQLException {
        return vatReport(from, to, true);
    }

    private Vat vatReport(LocalDate from, LocalDate to, boolean declaration) throws SQLException {
        Objects.requireNonNull(from, "VAT period start");
        Objects.requireNonNull(to, "VAT period end");
        return read(
                context -> {
                    var service = vatService(context, from, to);
                    return new Vat(
                            context.scope(),
                            declaration
                                    ? service.declarationReport(from, to)
                                    : service.report(from, to));
                });
    }

    /**
     * Captures a frozen field-total settlement proposal in one rollback-only read. Requires
     * explicit R1/R2/A roles. No voucher number, posting command or mutable plan escapes.
     *
     * @param from explicit inclusive selected-year start
     * @param to explicit inclusive selected-year end and proposal date
     * @return immutable rows and the declaration report calculated from the same read scope
     * @throws SQLException if the selection is blocked/retired or the read fails
     */
    public VatSettlementPreview vatSettlementPreview(LocalDate from, LocalDate to)
            throws SQLException {
        Objects.requireNonNull(from, "VAT period start");
        Objects.requireNonNull(to, "VAT period end");
        return read(context -> settlementPreview(context, from, to), true);
    }

    /**
     * Reads recorded claims for this selection without loading vouchers. Empty means unknown. No
     * claim is accepted as reviewed coverage or authorization to post. Run off EDT.
     *
     * @return immutable evidence with its current SQL identities and fiscal scope
     * @throws SQLException if the selection is unavailable, bounds changed or evidence is invalid
     */
    public History vatHistoryEvidence() throws SQLException {
        return transaction(this::history);
    }

    private History history(Connection connection) throws SQLException {
        var history =
                new NormalizedVatHistoryReader()
                        .read(connection, selection.company().id(), selection.year().id());
        var fiscal = history.scope().fiscalYear();
        if (!fiscal.first().equals(selection.year().from())
                || !fiscal.last().equals(selection.year().to())) {
            throw new SQLException("Selected year bounds changed since selection");
        }
        return history;
    }

    private record SettlementSources(
            NormalizedVatSettlementSourceSnapshot accounting, History history,
            List<NormalizedVatHistoryApprovals.Approval> approvals) {}

    /** Source comparison only; neither value approves posting or locks a source. */
    public enum VatSettlementSourceState {
        UNCHANGED,
        CHANGED
    }

    /**
     * Owner-bound, read-only review. Not a posting token, durable receipt or number reservation.
     * Its original preview remains frozen even when a later check reports changed sources.
     */
    public static final class VatSettlementReview {
        private final NormalizedFinancialReports issuer;
        private final VatSettlementPreview preview;
        private final SettlementSources sources;
        private boolean used;

        private VatSettlementReview(
                NormalizedFinancialReports issuer,
                VatSettlementPreview preview,
                SettlementSources sources) {
            this.issuer = issuer;
            this.preview = preview;
            this.sources = sources;
        }

        /** Comparison identifier for a separately reviewed CLI preview; not authorization. */
        public String reviewId() {
            var digest = new org.fribok.bookkeeping.dataformat.CanonicalFingerprintWriter()
                    .writeBoundary("VAT posting review v1").writeDate(preview.report().from()).writeDate(preview.report().to());
            digest.writeBoundary("proposal").writeDate(preview.date()).writeString(preview.description())
                    .writeDecimal(preview.report().vatToPayOrRefund());
            for (var box : preview.report().boxes()) {
                digest.writeBoundary("box").writeInteger(box.number()).writeString(box.vatCodes()).writeDecimal(box.amount());
            }
            for (var row : preview.rows()) {
                digest.writeBoundary("voucher row").writeInteger(row.account()).writeString(row.description())
                        .writeDecimal(row.debit()).writeDecimal(row.credit()).writeString(row.project()).writeString(row.resultUnit());
            }
            for (var row : sources.accounting().rows()) {
                digest.writeBoundary("accounting");
                row.forEach(digest::writeString);
            }
            for (var evidence : sources.history().evidence()) {
                digest.writeBoundary("evidence").writeLong(evidence.id()).writeInstant(evidence.recordedAt())
                        .writeString(evidence.recordedBy()).writeString(evidence.reference());
                digest.writeBoundary("coverage");
                evidence.claimedCoverage().forEach(p -> digest.writeDate(p.first()).writeDate(p.last()));
                digest.writeBoundary("known");
                evidence.knownSettlements().forEach(p -> digest.writeDate(p.first()).writeDate(p.last()));
            }
            for (var approval : sources.approvals()) {
                digest.writeBoundary("approval").writeLong(approval.evidenceId()).writeInstant(approval.at()).writeString(approval.actor());
            }
            return digest.finish();
        }

        /** Returns the original immutable proposal, never a refreshed or authorized plan. */
        public VatSettlementPreview preview() {
            return preview;
        }
    }

    /**
     * Captures a proposal and conservative source state in ONE rollback-only selected-year read.
     * Additional source queries are used only for this review, not the existing preview API.
     *
     * @param from inclusive selected-year period start
     * @param to inclusive period end and proposal date
     * @return owner-bound read-only review, not authorization to post
     * @throws SQLException if the selection is unavailable or any read fails
     */
    public VatSettlementReview vatSettlementReview(LocalDate from, LocalDate to)
            throws SQLException {
        Objects.requireNonNull(from, "VAT period start");
        Objects.requireNonNull(to, "VAT period end");
        return read(
                context ->
                        new VatSettlementReview(
                                this, settlementPreview(context, from, to), context.sources()),
                true,
                true);
    }

    /**
     * Compares current source inputs without refreshing the old preview or performing any write.
     * UNCHANGED is NOT posting approval: another change may occur immediately after this read. Full
     * source correctness, period/duplicate policy and atomic posting are not checked.
     *
     * @param review review issued by this exact report instance
     * @return source equality only; no confirmation capability is created or consumed
     * @throws SQLException if the selection is retired/blocked or the read fails
     * @throws IllegalArgumentException if the review belongs to another report instance
     */
    public VatSettlementSourceState checkVatSettlementSources(VatSettlementReview review)
            throws SQLException {
        Objects.requireNonNull(review, "explicit read-only review");
        requireAvailable();
        if (review.issuer != this) {
            throw new IllegalArgumentException(
                    "VAT source review belongs to another report context");
        }
        return read(
                context ->
                        review.sources.equals(context.sources())
                                ? VatSettlementSourceState.UNCHANGED
                                : VatSettlementSourceState.CHANGED,
                false,
                true);
    }

    /** Frozen scenario only: recorded claims are not accepted coverage or permission to post. */
    public record VatHistoryScenario(
            List<Long> assumedEvidenceIds, List<VatSettlementHistory.Finding> findings) {
        public VatHistoryScenario {
            assumedEvidenceIds = List.copyOf(assumedEvidenceIds);
            findings = List.copyOf(findings);
        }
    }

    /** The evidence captured with this exact frozen proposal; no storage read or acceptance occurs. */
    public History capturedVatHistory(VatSettlementReview review) throws SQLException {
        Objects.requireNonNull(review, "explicit read-only review");
        requireAvailable();
        if (review.issuer != this) {
            throw new IllegalArgumentException("VAT review belongs to another report context");
        }
        return review.sources.history();
    }

    /**
     * Calculates a hypothetical coverage/overlap scenario from explicitly selected captured claims.
     * All recorded known-settlement claims remain potential overlaps even when not selected for
     * coverage. No claim is accepted, authenticated, persisted, refreshed or authorized by this.
     */
    public VatHistoryScenario inspectVatHistoryScenario(
            VatSettlementReview review, List<Long> assumedEvidenceIds) throws SQLException {
        var history = capturedVatHistory(review);
        Objects.requireNonNull(assumedEvidenceIds, "explicit evidence selection");
        var chosen = new java.util.LinkedHashSet<Long>(assumedEvidenceIds);
        if (chosen.size() != assumedEvidenceIds.size()
                || chosen.contains(null)
                || !history.evidence().stream()
                        .map(NormalizedVatHistoryReader.Evidence::id)
                        .toList()
                        .containsAll(chosen)) {
            throw new IllegalArgumentException(
                    "Evidence selection is duplicate or not in this captured review");
        }
        return inspectVatHistory(review, history, chosen);
    }

    /** Verified approvals captured with the proposal; not a posting decision. */
    public VatHistoryScenario inspectApprovedVatHistory(VatSettlementReview review) throws SQLException {
        var history = capturedVatHistory(review);
        var approved = new java.util.LinkedHashSet<Long>();
        review.sources.approvals().forEach(approval -> approved.add(approval.evidenceId()));
        return inspectVatHistory(review, history, approved);
    }

    private static VatHistoryScenario inspectVatHistory(VatSettlementReview review, History history,
            java.util.Set<Long> chosen) {
        var coverage = new java.util.ArrayList<VatSettlementHistory.Period>();
        var known = new java.util.ArrayList<VatSettlementHistory.Period>();
        for (var evidence : history.evidence()) {
            if (chosen.contains(evidence.id())) coverage.addAll(evidence.claimedCoverage());
            known.addAll(evidence.knownSettlements());
        }
        var requested = new VatSettlementHistory.Period(
                review.preview.report().from(), review.preview.report().to());
        var assumptions = new VatSettlementHistory.Snapshot(history.scope(), coverage, known);
        return new VatHistoryScenario(
                List.copyOf(chosen),
                VatSettlementHistory.inspect(history.scope(), requested, assumptions));
    }

    /** Called only through the selection's atomic write path after explicit confirmation. */
    int postVatSettlement(Connection connection, VatSettlementReview review, String actor) throws SQLException {
        var history = capturedVatHistory(review);
        if (actor == null || actor.isBlank() || actor.length() > 255) {
            throw new IllegalArgumentException("Enter the posting operator's name");
        }
        if (review.used) throw new SQLException("VAT settlement review was already used");
        review.used = true;
        var from = review.preview.report().from();
        var to = review.preview.report().to();
        org.fribok.bookkeeping.dataformat.NormalizedPostingPeriods.requireOpen(connection, history.yearRow(), from, to);
        try (var query = connection.prepareStatement("""
                SELECT 1 FROM vat_settlement_posting WHERE accounting_year_id=?
                AND period_first<=? AND period_last>=? FETCH FIRST 1 ROWS ONLY
                """)) {
            query.setLong(1, history.yearRow());
            query.setObject(2, to);
            query.setObject(3, from);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new SQLException("VAT period overlaps an existing settlement");
            }
        }
        var fresh = load(connection, true, true);
        if (!review.sources.equals(fresh.sources()) || !review.preview.equals(settlementPreview(fresh, from, to))) {
            throw new SQLException("VAT settlement sources changed; review again");
        }
        if (!inspectApprovedVatHistory(review).findings().isEmpty()) {
            throw new SQLException("VAT period has unknown coverage or known settlement overlap");
        }
        if (review.preview.rows().isEmpty() || !review.preview.findings().isEmpty() || !review.preview.amountFindings().isEmpty()) {
            throw new SQLException("VAT settlement has no rows or has unresolved diagnostics");
        }
        var voucher = vatService(fresh, from, to).declarationPlan(from, to).voucher();
        int number = Math.addExact(Math.max(0, Objects.requireNonNullElse(fresh.scope().maximumVoucher(), 0)), 1);
        voucher.setNumber(number);
        long id = new org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter(clock)
                .addVoucher(connection, selection.year().id(), voucher);
        try (var insert = connection.prepareStatement("""
                INSERT INTO vat_settlement_posting(accounting_year_id,voucher_id,period_first,period_last,posted_at,posted_by)
                VALUES(?,?,?,?,?,?)
                """)) {
            insert.setLong(1, history.yearRow());
            insert.setLong(2, id);
            insert.setObject(3, from);
            insert.setObject(4, to);
            insert.setObject(5, java.time.OffsetDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC));
            insert.setString(6, actor);
            if (insert.executeUpdate() != 1) throw new SQLException("VAT settlement receipt not saved");
        }
        return number;
    }

    private static VatSettlementPreview settlementPreview(
            Context context, LocalDate from, LocalDate to) {
        var plan = vatService(context, from, to).declarationPlan(from, to);
        var descriptions = new java.util.HashMap<Integer, String>();
        for (var account : context.year().getAccountPlan().getAccounts()) {
            descriptions.put(account.getNumber(), account.getDescription());
        }
        var rows = new java.util.ArrayList<VatSettlementRow>();
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;
        for (var row : plan.voucher().getRows()) {
            rows.add(
                    new VatSettlementRow(
                            row.getAccountNr(),
                            descriptions.get(row.getAccountNr()),
                            row.getDebet(),
                            row.getCredit(),
                            row.getProjectNr(),
                            row.getResultUnitNr()));
            if (row.getDebet() != null) debit = debit.add(row.getDebet());
            if (row.getCredit() != null) credit = credit.add(row.getCredit());
        }
        if (plan.voucher().getNumber() != 0
                || !to.equals(plan.voucher().getLocalDate())
                || debit.compareTo(credit) != 0) {
            throw new IllegalStateException("Invalid read-only VAT settlement proposal");
        }
        var findings =
                new java.util.ArrayList<>(
                        VatSettlementDiagnostics.inspect(
                                plan.report(),
                                context.year().getAccountPlan().getAccounts(),
                                context.year().getVouchers(),
                                plan.voucher()));
        findings.addAll(
                VatSettlementDimensionDiagnostics.inspect(plan.voucher(), context.dimensions()));
        return new VatSettlementPreview(
                context.scope(),
                plan.report(),
                to,
                plan.voucher().getDescription(),
                rows,
                debit,
                credit,
                findings,
                VatSettlementAmounts.inspect(plan.voucher()));
    }

    private static org.fribok.bookkeeping.service.vat.VatService vatService(
            Context context, LocalDate from, LocalDate to) {
        if (to.isBefore(from)
                || from.isBefore(context.year().getLocalFrom())
                || to.isAfter(context.year().getLocalTo())) {
            throw new IllegalArgumentException(
                    "VAT period must be ordered and inside selected year");
        }
        return new org.fribok.bookkeeping.service.vat.VatService(
                context.year(),
                voucher -> {
                    throw new SQLException("Read-only VAT report has no settlement writer");
                });
    }

    /** Read-only balance sheet from stored year opening through an explicit inclusive date. */
    public Balance balanceSheet(LocalDate date) throws SQLException {
        Objects.requireNonNull(date, "balance-sheet date");
        return read(
                context ->
                        new Balance(
                                context.scope(),
                                FinancialReportService.withExplicitAccounts(context.year())
                                        .balanceSheet(date)));
    }

    /** Read-only income statement for an explicit inclusive period, without opening amounts. */
    public Income incomeStatement(LocalDate from, LocalDate to) throws SQLException {
        Objects.requireNonNull(from, "income-statement from");
        Objects.requireNonNull(to, "income-statement to");
        return read(
                context ->
                        new Income(
                                context.scope(),
                                FinancialReportService.withExplicitAccounts(context.year())
                                        .incomeStatement(from, to)));
    }

    private record Context(
            Scope scope,
            SSNewAccountingYear year,
            VatSettlementDimensionDiagnostics.Catalogue dimensions,
            SettlementSources sources) {}

    @FunctionalInterface
    private interface Read<T> {
        T run(Context context) throws SQLException;
    }

    private final NormalizedApplicationOwner.Connections connections;
    private final Object gate;
    private final Clock clock;
    private final NormalizedApplicationOwner.Selection selection;
    private volatile boolean active = true;

    NormalizedFinancialReports(
            NormalizedApplicationOwner.Connections connections,
            Object gate,
            Clock clock,
            NormalizedApplicationOwner.Selection selection) {
        this.connections = connections;
        this.gate = gate;
        this.clock = clock;
        this.selection = selection;
    }

    /** Lists immutable own-report summaries for the selected company. Run off EDT. */
    public List<NormalizedOwnReportStore.Summary> ownReports() throws SQLException {
        return transaction(connection -> {
            requireOwnReportYear(connection);
            return new NormalizedOwnReportStore(connection).list(selection.company().id());
        });
    }

    /** Calculates exact figures without reading PDF headers or rendering. */
    public Optional<NormalizedOwnReportCalculation.Figures> ownReportFigures(long id, LocalDate from, LocalDate to)
            throws SQLException {
        return transaction(connection -> {
            requireOwnReportYear(connection);
            return new NormalizedOwnReportCalculation(connection)
                    .calculate(selection.company().id(), selection.year().id(), id, from, to);
        });
    }

    /**
     * Captures a detached own report for a stable SQL ID in the selected company. Account
     * eligibility uses the selected year; the explicit date interval may span years of that
     * company. Returns empty for a missing or foreign ID. Run off EDT and render after return.
     */
    public Optional<NormalizedOwnReportPdf.Snapshot> ownReport(long id, LocalDate from, LocalDate to)
            throws SQLException {
        return transaction(connection -> {
            requireOwnReportYear(connection);
            return NormalizedOwnReportPdf.capture(
                    connection, selection.company().id(), selection.year().id(), id, from, to);
        });
    }

    /** Loads the immutable definition for editing, scoped to this lease. Run off EDT. */
    public Optional<NormalizedOwnReportStore.Definition> ownReportDefinition(long id) throws SQLException {
        return transaction(connection -> {
            requireOwnReportYear(connection);
            return new NormalizedOwnReportStore(connection).find(selection.company().id(), id);
        });
    }

    /** Creates a company-owned definition without editing accounts, budgets of the year or ledger. */
    public NormalizedOwnReportStore.Definition createOwnReport(NormalizedOwnReportStore.Draft draft)
            throws SQLException {
        return writeOwnReport(store -> store.create(selection.company().id(), draft));
    }

    /** Creates a copy only while the reviewed company-owned source still matches. */
    public NormalizedOwnReportStore.Definition copyOwnReport(NormalizedOwnReportStore.Definition expected,
            NormalizedOwnReportStore.Draft draft) throws SQLException {
        return writeOwnReport(store -> {
            int company = selection.company().id();
            if (store.find(company, expected.summary().id()).filter(expected::equals).isEmpty()) {
                throw new SQLException("Rapportdefinitionen har ändrats. Läs in den igen.");
            }
            return store.create(company, draft);
        });
    }

    /** Replaces a definition only if its full persisted graph still matches. */
    public NormalizedOwnReportStore.Definition replaceOwnReport(NormalizedOwnReportStore.Definition expected,
            NormalizedOwnReportStore.Draft draft) throws SQLException {
        return writeOwnReport(store -> store.replace(selection.company().id(), expected, draft));
    }

    /** Renames a definition without touching its dimensions, accounts or budget rows. Run off EDT. */
    public NormalizedOwnReportStore.Definition renameOwnReport(NormalizedOwnReportStore.Definition expected,
            String name) throws SQLException {
        return writeOwnReport(store -> store.rename(selection.company().id(), expected, name));
    }

    /** Deletes a definition only if its full persisted graph still matches. */
    public void deleteOwnReport(NormalizedOwnReportStore.Definition expected) throws SQLException {
        writeOwnReport(store -> {
            store.delete(selection.company().id(), expected);
            return null;
        });
    }

    @FunctionalInterface
    private interface OwnReportWrite<T> {
        T run(NormalizedOwnReportStore store) throws SQLException;
    }

    private <T> T writeOwnReport(OwnReportWrite<T> work) throws SQLException {
        requireAvailable();
        synchronized (gate) {
            requireAvailable();
            boolean committed = false;
            try (var connection = connections.open()) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    requireOwnReportYear(connection);
                    T result = work.run(new NormalizedOwnReportStore(connection));
                    // The lease connection fences the entire owner if commit throws.
                    connection.commit();
                    committed = true;
                    return result;
                } catch (SQLException | RuntimeException | Error failure) {
                    try {
                        connection.rollback();
                    } catch (SQLException rollback) {
                        failure.addSuppressed(rollback);
                    }
                    throw failure;
                }
            } catch (SQLException failure) {
                if (committed) throw new SQLException("Own-report change committed but connection close failed; do not retry", failure);
                throw failure;
            }
        }
    }

    private void requireOwnReportYear(Connection connection) throws SQLException {
        var year = selection.year();
        try (var query = connection.prepareStatement("""
                SELECT y.starts_on,y.ends_on FROM accounting_year y
                JOIN company c ON c.id=y.company_id WHERE c.legacy_id=? AND y.legacy_id=?
                """)) {
            query.setInt(1, selection.company().id());
            query.setInt(2, year.id());
            try (var row = query.executeQuery()) {
                if (!row.next()
                        || !Objects.equals(year.from(), row.getObject(1, LocalDate.class))
                        || !Objects.equals(year.to(), row.getObject(2, LocalDate.class))) {
                    throw new SQLException("Selected own-report year changed or no longer belongs to company");
                }
            }
        }
    }

    /** Explicit account catalogue read; inactive accounts remain reportable. Run off EDT. */
    public List<Account> accounts() throws SQLException {
        return read(
                context ->
                        context.year().getAccounts().stream()
                                .sorted(java.util.Comparator.comparing(SSAccount::getNumber))
                                .map(a -> new Account(a.getNumber(), a.getDescription()))
                                .toList());
    }

    /**
     * Opening at from + period debit - period credit = closing, using the shared report formulas.
     */
    public Trial trialBalance(LocalDate from, LocalDate to) throws SQLException {
        return read(
                context ->
                        new Trial(
                                context.scope(),
                                FinancialReportService.withExplicitAccounts(context.year())
                                        .trialBalance(from, to)));
    }

    /** Explicit selected-year account, inclusive dates, chronological rows and running balance. */
    public Ledger accountLedger(int account, LocalDate from, LocalDate to) throws SQLException {
        return read(
                context ->
                        new Ledger(
                                context.scope(),
                                FinancialReportService.withExplicitAccounts(context.year())
                                        .accountLedger(account, from, to)));
    }

    private Context load(Connection connection, boolean dimensions, boolean sources)
            throws SQLException {
        var store = new NormalizedAccountingStore(connection, clock);
        var company =
                store.getCompanies().stream()
                        .filter(c -> c.getId() == selection.company().id())
                        .findFirst()
                        .orElseThrow(() -> new SQLException("Selected company no longer exists"));
        store.setCurrentCompany(company);
        var year =
                store.getYears().stream()
                        .filter(
                                y ->
                                        y.getId() == selection.year().id()
                                                && Objects.equals(
                                                        y.getLocalFrom(), selection.year().from())
                                                && Objects.equals(
                                                        y.getLocalTo(), selection.year().to()))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new SQLException(
                                                "Selected year changed or no longer belongs to"
                                                        + " company"));
        hydrateAccountingYear(store, year);
        var vouchers = year.getVouchers();
        Integer maximum =
                vouchers.stream()
                        .map(v -> v.getNumber())
                        .filter(Objects::nonNull)
                        .max(Integer::compareTo)
                        .orElse(null);
        VatSettlementDimensionDiagnostics.Catalogue catalogue = null;
        if (dimensions) {
            var registers =
                    new org.fribok.bookkeeping.dataformat.NormalizedRegisterStore(connection);
            catalogue =
                    new VatSettlementDimensionDiagnostics.Catalogue(
                            registers.getProjects(selection.company().id()).stream()
                                    .map(
                                            p ->
                                                    new VatSettlementDimensionDiagnostics.Project(
                                                            p.getNumber(),
                                                            p.getConcluded(),
                                                            p.getLocalConcludedDate()))
                                    .toList(),
                            registers.getResultUnits(selection.company().id()).stream()
                                    .map(u -> u.getNumber())
                                    .toList());
        }
        var history = sources ? history(connection) : null;
        return new Context(
                new Scope(
                        selection.company().id(),
                        selection.year().id(),
                        company.getName(),
                        maximum),
                year,
                catalogue,
                sources
                        ? new SettlementSources(
                                NormalizedVatSettlementSourceSnapshot.capture(
                                        connection,
                                        selection.company().id(),
                                        selection.year().id()),
                                history, NormalizedVatHistoryApprovals.read(connection, history))
                        : null);
    }

    private static void hydrateAccountingYear(NormalizedAccountingStore store, SSNewAccountingYear year)
            throws SQLException {
        if (year.getLocalFrom() == null
                || year.getLocalTo() == null
                || year.getLocalTo().isBefore(year.getLocalFrom())
                || year.getAccountPlan() == null) {
            throw new SQLException(
                    "Known year bounds and account plan required for financial reports");
        }
        var accounts = store.getAccounts(year);
        year.getAccountPlan().setAccounts(accounts);
        var byNumber = new LinkedHashMap<Integer, SSAccount>();
        for (var a : accounts) byNumber.put(a.getNumber(), a);
        var opening = new LinkedHashMap<SSAccount, BigDecimal>();
        for (var entry : store.getOpeningBalances(year).entrySet()) {
            var account = byNumber.get(entry.getKey());
            if (account == null || entry.getValue() == null) {
                throw new SQLException("Opening balance missing its selected-year account/value");
            }
            opening.put(account, entry.getValue());
        }
        year.setInBalance(opening);
        var vouchers = store.getVouchers(year);
        year.setVouchers(vouchers); // Even an empty list must never fall back to SSDB.
    }

    public record OpeningDifference(int account, BigDecimal previousClosing, BigDecimal opening) {}

    /** Compares the selected year's stored opening balances with its adjacent predecessor. */
    public Optional<List<OpeningDifference>> openingDifferences() throws SQLException {
        return transaction(connection -> {
            requireOwnReportYear(connection);
            var reader = new org.fribok.bookkeeping.dataformat.NormalizedAccountingReader();
            var years = reader.years(connection, selection.company().id());
            var year = years.stream().filter(y -> y.getId() == selection.year().id()).findFirst().orElseThrow();
            if (year.getLocalFrom() == null) return Optional.empty();
            var adjacent = years.stream().filter(y -> !y.getId().equals(year.getId())
                    && y.getLocalFrom() != null && y.getLocalTo() != null
                    && !y.getLocalFrom().isAfter(y.getLocalTo())
                    && y.getLocalTo().equals(year.getLocalFrom().minusDays(1))).toList();
            if (adjacent.size() != 1) return Optional.empty();
            var previous = adjacent.getFirst();
            return Optional.of(compareOpeningBalances(connection, reader, previous, year, false));
        });
    }

    /** Requires exactly one adjacent successor for the reconciled year-end lock. */
    List<OpeningDifference> successorOpeningDifferences(Connection connection) throws SQLException {
        requireOwnReportYear(connection);
        var reader = new org.fribok.bookkeeping.dataformat.NormalizedAccountingReader();
        var years = reader.years(connection, selection.company().id());
        var year = years.stream().filter(y -> y.getId() == selection.year().id()).findFirst().orElseThrow();
        var successors = years.stream().filter(y -> !y.getId().equals(year.getId())
                && y.getLocalFrom() != null && y.getLocalTo() != null
                && !y.getLocalFrom().isAfter(y.getLocalTo())
                && year.getLocalTo().equals(y.getLocalFrom().minusDays(1))).toList();
        if (successors.size() != 1) throw new SQLException("Year-end reconciliation requires one adjacent successor year");
        return compareOpeningBalances(connection, reader, year, successors.getFirst(), true);
    }

    private List<OpeningDifference> compareOpeningBalances(Connection connection,
            org.fribok.bookkeeping.dataformat.NormalizedAccountingReader reader,
            SSNewAccountingYear previous, SSNewAccountingYear next, boolean requireBalanced) throws SQLException {
        hydrateAccountingYear(new NormalizedAccountingStore(connection, clock), previous);
        var closing = new java.util.TreeMap<Integer, BigDecimal>();
        se.swedsoft.bookkeeping.calc.SSBalanceCalculator.getOutBalance(previous,
                previous.getVouchers(), previous.getAccountPlan().getAccounts())
                .forEach((account, amount) -> closing.put(account.getNumber(), amount));
        var opening = reader.openingBalances(connection, next.getId());
        var numbers = new java.util.TreeSet<>(closing.keySet());
        numbers.addAll(opening.keySet());
        var differences = numbers.stream().map(number -> new OpeningDifference(number,
                closing.getOrDefault(number, BigDecimal.ZERO), opening.getOrDefault(number, BigDecimal.ZERO)))
                .filter(row -> row.previousClosing().compareTo(row.opening()) != 0).toList();
        if (requireBalanced && differences.isEmpty()
                && closing.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).signum() != 0) {
            throw new SQLException("Matching closing and opening balances do not balance; check that the annual result is posted");
        }
        return differences;
    }

    private <T> T read(Read<T> work) throws SQLException {
        return read(work, false);
    }

    private <T> T read(Read<T> work, boolean dimensions) throws SQLException {
        return read(work, dimensions, false);
    }

    private <T> T read(Read<T> work, boolean dimensions, boolean sources) throws SQLException {
        return transaction(connection -> work.run(load(connection, dimensions, sources)));
    }

    @FunctionalInterface
    private interface TransactionRead<T> {
        T run(Connection connection) throws SQLException;
    }

    private <T> T transaction(TransactionRead<T> work) throws SQLException {
        requireAvailable();
        synchronized (gate) {
            requireAvailable();
            try (var connection = connections.open()) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    T result = work.run(connection);
                    requireAvailable();
                    connection.rollback();
                    return result;
                } catch (SQLException | RuntimeException | Error failure) {
                    try {
                        connection.rollback();
                    } catch (SQLException rollback) {
                        failure.addSuppressed(rollback);
                    }
                    throw failure;
                }
            }
        }
    }

    private void requireAvailable() throws SQLException {
        if (!active || !selection.isActive() || selection.isBlocked()) {
            throw new SQLException("Financial report context is closed, replaced or blocked");
        }
    }

    /** Retires this context; does not own the database or cancel an accepted write. */
    @Override
    public void close() {
        active = false;
    }
}
