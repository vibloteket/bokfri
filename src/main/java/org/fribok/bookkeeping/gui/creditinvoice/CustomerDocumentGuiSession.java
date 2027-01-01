package org.fribok.bookkeeping.gui.creditinvoice;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable GUI company/year binding with explicit dedicated-session ownership and a shared writer gate.
 * Replacing/closing the binding invalidates future leases; accepted in-flight work remains bound to
 * its original identities. No legacy selected company/year or table-row identity is consulted.
 */
public final class CustomerDocumentGuiSession implements AutoCloseable {
    private final CustomerCreditDialogAdapter.Connections connections;
    private final Object gate;
    private final Clock clock;
    private final int company, year;
    private final CustomerDocumentTransactions copyTransactions;
    private volatile boolean active = true;

    /** Creates a selection binding without opening a database or changing application startup. */
    public CustomerDocumentGuiSession(CustomerCreditDialogAdapter.Connections connections, Object gate,
            int company, int year, Clock clock) {
        this.connections = Objects.requireNonNull(connections, "connections");
        this.gate = Objects.requireNonNull(gate, "shared transaction gate");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.company = company; this.year = year;
        copyTransactions = new CustomerDocumentTransactions(this::open, gate, company, year, clock);
    }

    /** Explicit selected company migration identity. */
    public int companyId() { return company; }
    /** Explicit selected accounting-year migration identity. */
    public int yearId() { return year; }
    /** Whether this selection can start another database action. */
    public boolean isActive() { return active; }

    /** Stable source identity and immutable presentation values; never a legacy table-row object. */
    public record Source(long id, int legacyId, int number, String customer, LocalDate date) { }
    /** Freshly validated selection and booked-source list, suitable for a background GUI load. */
    public record Sources(int companyId, String companyName, int yearId, LocalDate from, LocalDate to,
                          List<Source> invoices) {
        public Sources { invoices = List.copyOf(invoices); }
    }

    /**
     * Loads unambiguously numbered booked non-cash sources in the selected company using a read-only
     * transaction. Available balance and complete source validity are rechecked by credit preview.
     */
    public Sources sources() throws SQLException {
        synchronized (gate) {
            try (Connection connection = open()) {
                if (!connection.getAutoCommit())
                    throw new SQLException("GUI factory must supply a fresh session");
                connection.setAutoCommit(false);
                try {
                    CustomerCreditDialogAdapter.validateNormalizedConnection(connection, clock);
                    var accounting = new NormalizedAccountingStore(connection, clock);
                    var selectedCompany =
                            accounting.getCompanies().stream()
                                    .filter(c -> c.getId() == company)
                                    .findFirst()
                                    .orElseThrow(
                                            () ->
                                                    new SQLException(
                                                            "Selected company no longer exists"));
                    accounting.setCurrentCompany(selectedCompany);
                    var selectedYear =
                            accounting.getYears().stream()
                                    .filter(y -> y.getId() == year)
                                    .findFirst()
                                    .orElseThrow(
                                            () ->
                                                    new SQLException(
                                                            "Selected year does not belong to"
                                                                + " company"));
                    var stored = new NormalizedInvoiceStore(connection).listInvoices(company);
                    Map<Integer, Integer> counts = new HashMap<>();
                    for (var item : stored) counts.merge(item.document().getNumber(), 1, Integer::sum);
                    List<Source> invoices = stored.stream()
                            .filter(item -> item.document().isEntered() && item.document().getNumber() != null)
                            .filter(item -> counts.get(item.document().getNumber()) == 1)
                            .filter(item -> item.document().getType() != SSInvoiceType.CASH)
                            .map(item -> new Source(item.id(), item.legacyId(), item.document().getNumber(),
                                    item.document().getCustomerName(), item.document().getLocalDate())).toList();
                    requireActive(); connection.rollback();
                    return new Sources(company, selectedCompany.getName(), year,
                            selectedYear.getLocalFrom(), selectedYear.getLocalTo(), invoices);
                } catch (SQLException | RuntimeException | Error failure) {
                    try { connection.rollback(); }
                    catch (SQLException rollback) { failure.addSuppressed(rollback); }
                    throw failure;
                }
            }
        }
    }

    /** Immutable table values; no hydrated mutable domain objects escape the session. */
    public record Document(long id, Integer number, LocalDate date, String customer, String currency,
                           java.math.BigDecimal total, java.math.BigDecimal balance,
                           boolean entered, Integer creditingNumber) { }
    public record Documents(int companyId, int yearId, String companyName, LocalDate from, LocalDate to,
                            List<Document> invoices, List<Document> credits) {
        public Documents { invoices = List.copyOf(invoices); credits = List.copyOf(credits); }
    }

    /**
     * Both company-wide document tables in one gated read transaction. The selected year supplies
     * posting context, not a document date filter. Ambiguous/null numbers have no invoice balance:
     * payments and credits cannot safely be assigned to one such document.
     */
    public Documents documents() throws SQLException {
        synchronized (gate) {
            try (Connection connection = open()) {
                if (!connection.getAutoCommit())
                    throw new SQLException("GUI factory must supply a fresh session");
                connection.setAutoCommit(false);
                try {
                    CustomerCreditDialogAdapter.validateNormalizedConnection(connection, clock);
                    var accounting = new NormalizedAccountingStore(connection, clock);
                    var selectedCompany =
                            accounting.getCompanies().stream()
                                    .filter(c -> c.getId() == company)
                                    .findFirst()
                                    .orElseThrow(
                                            () ->
                                                    new SQLException(
                                                            "Selected company no longer exists"));
                    accounting.setCurrentCompany(selectedCompany);
                    var selectedYear =
                            accounting.getYears().stream()
                                    .filter(y -> y.getId() == year)
                                    .findFirst()
                                    .orElseThrow(
                                            () ->
                                                    new SQLException(
                                                            "Selected year does not belong to"
                                                                + " company"));
                    var store = new NormalizedInvoiceStore(connection);
                    var stored = store.listInvoices(company);
                    Map<Integer, Integer> counts = new HashMap<>();
                    for (var item : stored) counts.merge(item.document().getNumber(), 1, Integer::sum);
                    List<Document> invoices = new java.util.ArrayList<>(), credits = new java.util.ArrayList<>();
                    boolean rounding = selectedCompany.isRoundingOff();
                    for (var item : stored) {
                        var invoice = item.document();
                        var total = se.swedsoft.bookkeeping.calc.math.SSSaleMath.getTotalSum(invoice, rounding);
                        java.math.BigDecimal balance = null;
                        if (invoice.getType() == SSInvoiceType.CASH) balance = java.math.BigDecimal.ZERO;
                        else if (invoice.getNumber() != null && counts.get(invoice.getNumber()) == 1)
                            balance = total.subtract(store.creditInvoiceSum(company, invoice.getNumber(), rounding))
                                    .subtract(store.inpaymentSum(company, invoice.getNumber()))
                                    .setScale(2, java.math.RoundingMode.HALF_UP);
                        invoices.add(document(item.id(), invoice, total, balance, null));
                    }
                    for (var item : store.listCreditInvoices(company)) {
                        var credit = item.document();
                        credits.add(document(item.id(), credit,
                                se.swedsoft.bookkeeping.calc.math.SSSaleMath.getTotalSum(credit, rounding),
                                null, credit.getCreditingNr()));
                    }
                    requireActive(); connection.rollback();
                    return new Documents(company, year, selectedCompany.getName(), selectedYear.getLocalFrom(),
                            selectedYear.getLocalTo(), invoices, credits);
                } catch (SQLException | RuntimeException | Error failure) {
                    try { connection.rollback(); }
                    catch (SQLException rollback) { failure.addSuppressed(rollback); }
                    throw failure;
                }
            }
        }
    }

    private static Document document(long id, se.swedsoft.bookkeeping.data.SSInvoice invoice,
                                     java.math.BigDecimal total, java.math.BigDecimal balance, Integer crediting) {
        return new Document(id, invoice.getNumber(), invoice.getLocalDate(), invoice.getCustomerName(),
                invoice.getCurrency() == null ? null : invoice.getCurrency().getName(), total, balance,
                invoice.isEntered(), crediting);
    }

    /**
     * Binds bounded unbooked editing to this exact selection and stable identity.
     *
     * @param kind invoice or credit family
     * @param id stable SQL document identity
     * @return a fresh selection-bound draft adapter
     * @throws SQLException if the selection was closed or replaced
     */
    public CustomerFinancialEditAdapter financialEdit(
            org.fribok.bookkeeping.service.invoice.NormalizedCustomerFinancialEditService.Kind kind,
            long id)
            throws SQLException {
        requireActive();
        return new CustomerFinancialEditAdapter(this::open, gate, company, year, kind, id, clock);
    }

    /** Binds narrow reference editing to this selected company/year and stable document ID. */
    public CustomerReferenceEditAdapter referenceEdit(
            org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind kind, long id)
            throws SQLException {
        requireActive();
        return new CustomerReferenceEditAdapter(this::open, gate, company, year, kind, id, clock);
    }

    /** Explicit whole-journal planning/posting for this exact company/year selection. */
    public CustomerJournalAdapter journal(CustomerJournalAdapter.Kind kind) throws SQLException {
        requireActive();
        return new CustomerJournalAdapter(this::open, gate, company, year, kind, clock);
    }

    /** Preview/confirm deletion bound to this exact selection and stable document identity. */
    public CustomerDocumentDeletionAdapter deletion(org.fribok.bookkeeping.service.invoice.NormalizedCustomerDocumentDeletionService.Kind kind, long id)
            throws SQLException {
        requireActive();
        return new CustomerDocumentDeletionAdapter(this::open, gate, company, year, kind, id, clock);
    }

    /** Metadata-only adapter bound to this exact selection and stable document identity. */
    public CustomerDocumentMetadataAdapter metadata(CustomerDocumentMetadataAdapter.Kind kind, long id) throws SQLException {
        requireActive();
        return new CustomerDocumentMetadataAdapter(this::open, gate, company, year, kind, id, clock);
    }

    /** Binds a request adapter to a chosen SQL identity; preview still validates ownership and staleness. */
    public CustomerCreditDialogAdapter credit(long sourceId) throws SQLException {
        requireActive();
        return new CustomerCreditDialogAdapter(this::open, gate, company, year, sourceId, clock);
    }

    /** Captures PDF inputs under a consistent read, then renders without writing document metadata. */
    public java.nio.file.Path exportDocumentPdf(boolean credit, long id, java.nio.file.Path destination)
            throws SQLException, java.io.IOException, net.sf.jasperreports.engine.JRException {
        var snapshot = copyTransactions.run(false, true, sql ->
                org.fribok.bookkeeping.service.report.NormalizedCustomerDocumentPdf.capture(sql, company, credit, id));
        return snapshot.export(destination);
    }

    /** Submits the detached document and marks it printed only on a successful submission. */
    public boolean printDocument(boolean credit, long id) throws SQLException, net.sf.jasperreports.engine.JRException {
        return printDocument(credit, id, new se.swedsoft.bookkeeping.print.ReportService()::print);
    }

    @FunctionalInterface
    interface PrintSubmission {
        boolean submit(se.swedsoft.bookkeeping.print.RenderedReport report)
                throws net.sf.jasperreports.engine.JRException;
    }

    private record PrintSource(List<Object> document, Integer creditingNumber, NormalizedInvoiceStore.Metadata metadata) {}

    boolean printDocument(boolean credit, long id, PrintSubmission submission)
            throws SQLException, net.sf.jasperreports.engine.JRException {
        var capture = copyTransactions.run(false, true, sql -> Map.entry(printSource(sql, credit, id),
                org.fribok.bookkeeping.service.report.NormalizedCustomerDocumentPdf.capture(sql, company, credit, id)));
        var report = capture.getValue().render();
        requireActive();
        if (!submission.submit(report)) return false;
        if (capture.getKey().metadata().printed()) return true;
        try {
            copyTransactions.run(true, true, sql -> {
                var expected = capture.getKey();
                if (!expected.equals(printSource(sql, credit, id))) throw new SQLException("Dokumentet har ändrats.");
                var existing = expected.metadata();
                var printed = new NormalizedInvoiceStore.Metadata(true, existing.ocrNumber(), existing.reminderCount(), existing.interestInvoiced());
                var store = new NormalizedInvoiceStore(sql);
                if (credit) store.updateCreditInvoiceMetadata(company, id, existing, printed);
                else store.updateInvoiceMetadata(company, id, existing, printed);
                return null;
            });
        } catch (SQLException failure) {
            throw new SQLException("Utskriftsjobbet skickades, men utskriftsstatus kunde inte bekräftas. Kontrollera innan du skriver ut igen.", failure);
        }
        return true;
    }

    private PrintSource printSource(Connection sql, boolean credit, long id) throws SQLException {
        var store = new NormalizedInvoiceStore(sql);
        var document = (credit ? store.findCreditInvoice(company, id) : store.findInvoice(company, id))
                .orElseThrow(() -> new SQLException("Dokumentet finns inte i valt företag.")).document();
        var metadata = (credit ? store.findCreditInvoiceMetadata(company, id) : store.findInvoiceMetadata(company, id))
                .orElseThrow(() -> new SQLException("Dokumentets utskriftsstatus saknas."));
        return new PrintSource(org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore.saleSnapshot(document),
                document instanceof se.swedsoft.bookkeeping.data.SSCreditInvoice invoice ? invoice.getCreditingNr() : null, metadata);
    }

    /** Reads a detached document row order in the active company/year. */
    org.fribok.bookkeeping.service.invoice.NormalizedCustomerRowOrder.Review rowOrder(boolean credit, long id) throws SQLException {
        var kind = credit ? org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind.CREDIT
                : org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind.INVOICE;
        return copyTransactions.run(false, true, sql -> new org.fribok.bookkeeping.service.invoice.NormalizedCustomerRowOrder(sql)
                .load(company, year, kind, id));
    }

    /** Saves the confirmed order only in this selection. */
    void saveRowOrder(org.fribok.bookkeeping.service.invoice.NormalizedCustomerRowOrder.Review review,
            List<Integer> order) throws SQLException {
        if (review.company() != company || review.year() != year) throw new SQLException("Företagsvalet har ändrats.");
        copyTransactions.run(true, true, sql -> {
            new org.fribok.bookkeeping.service.invoice.NormalizedCustomerRowOrder(sql).save(review, List.copyOf(order));
            return null;
        });
    }

    /** Holds a single-use interest invoice review for this exact selection. */
    public final class InterestReview {
        private final org.fribok.bookkeeping.service.invoice.NormalizedInterestInvoice.Review details;
        private boolean used;
        private InterestReview(org.fribok.bookkeeping.service.invoice.NormalizedInterestInvoice.Review details) {
            this.details = details;
        }
        /** Returns the immutable amounts and dates shown before confirmation. */
        public org.fribok.bookkeeping.service.invoice.NormalizedInterestInvoice.Review details() { return details; }
        private CustomerDocumentGuiSession session() { return CustomerDocumentGuiSession.this; }
    }

    /** Reads the proposed interest invoice without changing the source or reserving a number. */
    public InterestReview previewInterest(long id, LocalDate date) throws SQLException {
        return copyTransactions.run(false, true, sql -> new InterestReview(
                new org.fribok.bookkeeping.service.invoice.NormalizedInterestInvoice(sql).preview(company, year, id, date)));
    }

    /** Creates the draft and marks the source in the same commit, once per review. */
    public int confirmInterest(InterestReview review) throws SQLException {
        requireActive();
        if (review.session() != this) throw new IllegalArgumentException("Företagsvalet har ändrats.");
        return copyTransactions.run(true, true, sql -> {
            if (review.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
            review.used = true;
            return new org.fribok.bookkeeping.service.invoice.NormalizedInterestInvoice(sql).confirm(review.details());
        });
    }

    /** Selection-bound approval of a detached, stock-neutral invoice copy. */
    public final class InvoiceCopyReview {
        private final long id;
        private final LocalDate date;
        private final List<Object> snapshot;
        private final Integer sourceNumber;
        private final String customer;
        private final int rows;
        private boolean used;

        private InvoiceCopyReview(long id, LocalDate date, se.swedsoft.bookkeeping.data.SSInvoice source) {
            this.id = id;
            this.date = date;
            snapshot = org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore.saleSnapshot(source);
            sourceNumber = source.getNumber();
            customer = source.getCustomerName();
            rows = source.getRows().size();
        }
        public Integer sourceNumber() { return sourceNumber; }
        public String customer() { return customer; }
        public int rows() { return rows; }
        private CustomerDocumentGuiSession session() { return CustomerDocumentGuiSession.this; }
    }

    public InvoiceCopyReview previewInvoiceCopy(long id, LocalDate date) throws SQLException {
        return copyTransactions.run(false, true, sql -> new InvoiceCopyReview(id, date, invoiceCopySource(sql, id, date)));
    }

    public int confirmInvoiceCopy(InvoiceCopyReview expected) throws SQLException {
        requireActive();
        if (expected.session() != this) throw new IllegalArgumentException("Företagsvalet har ändrats.");
        return copyTransactions.run(true, true, sql -> {
            if (expected.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
            expected.used = true;
            var source = invoiceCopySource(sql, expected.id, expected.date);
            if (!expected.snapshot.equals(org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore.saleSnapshot(source))) {
                throw new IllegalArgumentException("Originalfakturan har ändrats. Granska den igen.");
            }
            var store = new NormalizedInvoiceStore(sql);
            int number = store.nextInvoiceNumber(company);
            if (number <= 0) throw new SQLException("Inga fler fakturanummer kan tilldelas.");
            source.setNumber(number);
            source.setLocalDate(expected.date);
            source.setDueDate();
            source.setVoucher(null);
            source.setEntered(false);
            source.setPrinted(false);
            source.setStockInfluencing(false);
            source.setOrderNumbers(null);
            source.setYourOrderNumber(null);
            source.setOCRNumber(null);
            source.setNumRemainders(0);
            source.setInterestInvoiced(false);
            store.addInvoice(company, source);
            return number;
        });
    }

    private se.swedsoft.bookkeeping.data.SSInvoice invoiceCopySource(Connection sql, long id, LocalDate date)
            throws SQLException {
        var reader = new org.fribok.bookkeeping.dataformat.NormalizedAccountingReader();
        var selected = reader.years(sql, company).stream().filter(y -> y.getId() == year).findFirst().orElseThrow();
        if (date == null || date.isBefore(selected.getLocalFrom()) || date.isAfter(selected.getLocalTo())) {
            throw new IllegalArgumentException("Fakturadatum måste ligga inom valt räkenskapsår.");
        }
        var source = new NormalizedInvoiceStore(sql).findInvoice(company, id)
                .orElseThrow(() -> new IllegalArgumentException("Fakturan finns inte i valt företag.")).document();
        if (source.getType() != SSInvoiceType.NORMAL) throw new IllegalArgumentException("Endast vanliga fakturor kan kopieras.");
        return source;
    }

    private record CreditCopyInput(se.swedsoft.bookkeeping.data.SSCreditInvoice credit,
            se.swedsoft.bookkeeping.data.SSInvoice invoice, java.math.BigDecimal balance,
            java.math.BigDecimal amount, boolean rounding) {}

    /** An exact credit and original invoice, with the reviewed available balance. */
    public final class CreditCopyReview {
        private final long id;
        private final LocalDate date;
        private final List<Object> creditSnapshot;
        private final List<Object> invoiceSnapshot;
        private final Integer sourceNumber, invoiceNumber;
        private final String customer;
        private final int rows;
        private final java.math.BigDecimal balance, amount;
        private final boolean rounding;
        private boolean used;
        private CreditCopyReview(long id, LocalDate date, CreditCopyInput input) {
            this.id = id;
            this.date = date;
            creditSnapshot = org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore.saleSnapshot(input.credit());
            invoiceSnapshot = org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore.saleSnapshot(input.invoice());
            sourceNumber = input.credit().getNumber();
            invoiceNumber = input.credit().getCreditingNr();
            customer = input.credit().getCustomerName();
            rows = input.credit().getRows().size();
            balance = input.balance();
            amount = input.amount();
            rounding = input.rounding();
        }
        public Integer sourceNumber() { return sourceNumber; }
        public Integer invoiceNumber() { return invoiceNumber; }
        public String customer() { return customer; }
        public int rows() { return rows; }
        public java.math.BigDecimal amount() { return amount; }
        public java.math.BigDecimal balance() { return balance; }
        private CustomerDocumentGuiSession session() { return CustomerDocumentGuiSession.this; }
    }

    public CreditCopyReview previewCreditCopy(long id, LocalDate date) throws SQLException {
        return copyTransactions.run(false, true, sql -> new CreditCopyReview(id, date, creditCopySource(sql, id, date)));
    }

    public int confirmCreditCopy(CreditCopyReview expected) throws SQLException {
        requireActive();
        if (expected == null || expected.session() != this) throw new IllegalArgumentException("Företagsvalet har ändrats.");
        return copyTransactions.run(true, true, sql -> {
            if (expected.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
            expected.used = true;
            var fresh = creditCopySource(sql, expected.id, expected.date);
            if (!java.util.Objects.equals(expected.invoiceNumber, fresh.credit().getCreditingNr())
                    || !expected.creditSnapshot.equals(org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore.saleSnapshot(fresh.credit()))
                    || !expected.invoiceSnapshot.equals(org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore.saleSnapshot(fresh.invoice()))
                    || expected.rounding != fresh.rounding() || expected.balance.compareTo(fresh.balance()) != 0
                    || expected.amount.compareTo(fresh.amount()) != 0) {
                throw new IllegalArgumentException("Kreditfakturan eller fordran har ändrats. Granska igen.");
            }
            var store = new NormalizedInvoiceStore(sql);
            int number = store.nextCreditInvoiceNumber(company);
            if (number <= 0) throw new SQLException("Inga fler kreditfakturanummer kan tilldelas.");
            var copy = fresh.credit();
            copy.setNumber(number);
            copy.setLocalDate(expected.date);
            copy.setDueDate();
            copy.setVoucher(null);
            copy.setEntered(false);
            copy.setPrinted(false);
            copy.setStockInfluencing(false);
            copy.setOrderNumbers(null);
            copy.setYourOrderNumber(null);
            copy.setOCRNumber(null);
            copy.setNumRemainders(0);
            copy.setInterestInvoiced(false);
            store.addCreditInvoice(company, copy);
            return number;
        });
    }

    private CreditCopyInput creditCopySource(Connection sql, long id, LocalDate date) throws SQLException {
        var accounting = new NormalizedAccountingStore(sql, clock);
        var selectedCompany = accounting.getCompanies().stream().filter(c -> c.getId() == company).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Företaget finns inte."));
        accounting.setCurrentCompany(selectedCompany);
        var selectedYear = accounting.getYears().stream().filter(y -> y.getId() == year).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Året finns inte i företaget."));
        if (date == null || selectedYear.getLocalFrom() == null || selectedYear.getLocalTo() == null
                || date.isBefore(selectedYear.getLocalFrom()) || date.isAfter(selectedYear.getLocalTo())) {
            throw new IllegalArgumentException("Kreditfakturans datum måste ligga inom valt räkenskapsår.");
        }
        var store = new NormalizedInvoiceStore(sql);
        var source = store.findCreditInvoice(company, id)
                .orElseThrow(() -> new IllegalArgumentException("Kreditfakturan finns inte i valt företag.")).document();
        Integer originalNumber = source.getCreditingNr();
        if (originalNumber == null) throw new IllegalArgumentException("Kreditfakturan saknar ursprungsfaktura.");
        var matches = store.listInvoices(company).stream()
                .filter(item -> java.util.Objects.equals(item.document().getNumber(), originalNumber)).toList();
        if (matches.size() != 1) throw new IllegalArgumentException("Ursprungsfakturan saknas eller är tvetydig.");
        var original = matches.getFirst().document();
        if (!original.isEntered() || original.getType() == SSInvoiceType.CASH || original.getLocalDate() == null
                || date.isBefore(original.getLocalDate())) {
            throw new IllegalArgumentException("Ursprungsfakturan måste vara bokförd och kreditdatumet får inte föregå fakturan.");
        }
        var originalCurrency = original.getCurrency() == null ? null : original.getCurrency().getName();
        var creditCurrency = source.getCurrency() == null ? null : source.getCurrency().getName();
        if (!java.util.Objects.equals(original.getCustomerNr(), source.getCustomerNr())
                || !java.util.Objects.equals(originalCurrency, creditCurrency)
                || !sameDecimal(original.getCurrencyRate(), source.getCurrencyRate())) {
            throw new IllegalArgumentException("Kreditfakturans kund eller valuta stämmer inte med ursprungsfakturan.");
        }
        boolean rounding = selectedCompany.isRoundingOff();
        var amount = money(se.swedsoft.bookkeeping.calc.math.SSSaleMath.getTotalSum(source, rounding));
        var total = se.swedsoft.bookkeeping.calc.math.SSSaleMath.getTotalSum(original, rounding);
        var balance = money(total.subtract(store.creditInvoiceSum(company, originalNumber, rounding))
                .subtract(store.inpaymentSum(company, originalNumber)));
        if (amount.signum() <= 0 || total.signum() <= 0 || amount.compareTo(balance) > 0) {
            throw new IllegalArgumentException("Kreditbeloppet överstiger fakturans återstående fordran.");
        }
        return new CreditCopyInput(source, original, balance, amount, rounding);
    }

    private static java.math.BigDecimal money(java.math.BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private static boolean sameDecimal(java.math.BigDecimal left, java.math.BigDecimal right) {
        return left == null ? right == null : right != null && left.compareTo(right) == 0;
    }

    private Connection open() throws SQLException {
        requireActive();
        Connection connection = connections.open();
        if (!active) {
            connection.close();
            throw new SQLException("GUI selection was replaced or closed");
        }
        return connection;
    }

    private void requireActive() throws SQLException {
        if (!active) throw new SQLException("GUI selection was replaced or closed");
    }

    /** Invalidates future requests only; never closes someone else's connection or shuts down the database. */
    @Override public void close() { active = false; }
}
