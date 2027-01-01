package org.fribok.bookkeeping.service.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import org.fribok.bookkeeping.dataformat.CanonicalFingerprintWriter;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingReader;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import se.swedsoft.bookkeeping.calc.math.SSInvoiceMath;
import se.swedsoft.bookkeeping.calc.math.SSSaleMath;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;

/** Reviews and creates an unposted, stock-neutral interest invoice for a fully paid late invoice. */
public final class NormalizedInterestInvoice {
    /** Immutable amounts and identities reviewed before creating the draft. */
    public record Review(int company, int year, long sourceId, int sourceNumber, LocalDate issueDate,
            LocalDate dueDate, LocalDate paidDate, BigDecimal principal, BigDecimal rate, BigDecimal interest,
            int account, int number, String currency, String sourceSignature) {}

    private final Connection sql;
    private final NormalizedInvoiceStore invoices;

    /** Uses only the supplied transaction. */
    public NormalizedInterestInvoice(Connection sql) {
        this.sql = Objects.requireNonNull(sql);
        invoices = new NormalizedInvoiceStore(sql);
    }

    /** Reviews explicitly posted, positive inbound allocations; ambiguous sources are refused. */
    public Review preview(int company, int year, long id, LocalDate issue) throws SQLException {
        var reader = new NormalizedAccountingReader();
        var owner = reader.companies(sql).stream().filter(c -> c.getId() == company).findFirst().orElseThrow();
        var period = reader.years(sql, company).stream().filter(y -> y.getId() == year).findFirst().orElseThrow();
        if (issue == null || issue.isBefore(period.getLocalFrom()) || issue.isAfter(period.getLocalTo()))
            throw new IllegalArgumentException("Fakturadatum måste ligga inom valt räkenskapsår.");
        var invoice = source(company, id);
        var number = invoice.getNumber();
        var due = invoice.getLocalDueDate();
        var rate = invoice.getStoredDelayInterest();
        if (number == null || due == null || rate == null || rate.signum() <= 0 || !invoice.isEntered()
                || invoice.getType() != SSInvoiceType.NORMAL || invoice.isInterestInvoiced()
                || invoices.listInvoices(company).stream().filter(d -> Objects.equals(d.document().getNumber(), number)).count() != 1)
            throw new IllegalArgumentException("Fakturan är inte en entydig bokförd faktura med ofakturerad dröjsmålsränta.");
        if (!invoices.getCreditInvoices(company, number).isEmpty())
            throw new IllegalArgumentException("Räntefakturering av krediterade fakturor stöds inte här.");
        var principal = SSSaleMath.getTotalSum(invoice, owner.isRoundingOff());
        var signature = new CanonicalFingerprintWriter();
        CustomerDocumentFingerprint.write(signature, sql, false, id);
        var paid = BigDecimal.ZERO;
        LocalDate last = null;
        try (var query = sql.prepareStatement("""
                SELECT p.id,r.row_number,p.payment_date,p.entered,r.value FROM inpayment_row r
                JOIN inpayment p ON p.id=r.inpayment_id JOIN company c ON c.id=p.company_id
                WHERE c.legacy_id=? AND r.invoice_number=? ORDER BY p.id,r.row_number
                """)) {
            query.setInt(1, company);
            query.setInt(2, number);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    var date = rows.getObject(3, LocalDate.class);
                    var value = rows.getBigDecimal(5);
                    if (!rows.getBoolean(4) || date == null || value == null || value.signum() <= 0)
                        throw new IllegalArgumentException("Betalningshistoriken är ofullständig eller obokförd.");
                    signature.writeLong(rows.getLong(1)).writeInteger(rows.getInt(2)).writeDate(date).writeDecimal(value);
                    paid = paid.add(value);
                    if (last == null || last.isBefore(date)) last = date;
                }
            }
        }
        if (principal.signum() <= 0 || paid.compareTo(principal) != 0 || last == null || !last.isAfter(due) || issue.isBefore(last))
            throw new IllegalArgumentException("Fakturan måste vara helt betald efter förfallodagen före räntefakturering.");
        var account = owner.getDefaultAccounts().get(SSDefaultAccount.InterestProfit);
        if (account == null || reader.accounts(sql, year).stream().noneMatch(a -> Objects.equals(a.getNumber(), account) && a.isActive()
                && !a.isProjectRequired() && !a.isResultUnitRequired()))
            throw new IllegalArgumentException("Konto för ränteintäkt måste vara aktivt och får inte kräva projekt eller resultatenhet.");
        var amount = SSInvoiceMath.getInterestSum(invoice, principal, Math.toIntExact(ChronoUnit.DAYS.between(due, last)))
                .setScale(owner.isRoundingOff() ? 2 : 0, RoundingMode.HALF_UP);
        if (amount.signum() <= 0 || amount.precision() - amount.scale() > 70)
            throw new IllegalArgumentException("Räntebeloppet kan inte faktureras.");
        int next = invoices.nextInvoiceNumber(company);
        if (next <= 0) throw new SQLException("Inga fler fakturanummer kan tilldelas.");
        return new Review(company, year, id, number, issue, due, last, principal, rate, amount, account, next,
                invoice.getCurrency() == null ? null : invoice.getCurrency().getName(), signature.finish());
    }

    /** Revalidates, saves the new draft, and marks the original in a single transaction. */
    public int confirm(Review expected) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE)
            throw new SQLException("Interest invoices require a caller-owned serializable transaction");
        if (!expected.equals(preview(expected.company(), expected.year(), expected.sourceId(), expected.issueDate())))
            throw new IllegalArgumentException("Underlaget har ändrats. Granska igen.");
        var savepoint = sql.setSavepoint();
        try {
            var draft = source(expected.company(), expected.sourceId());
            draft.setNumber(expected.number());
            draft.setLocalDate(expected.issueDate());
            draft.setDueDate();
            draft.setEntered(false);
            draft.setPrinted(false);
            draft.setStockInfluencing(false);
            draft.setOrderNumbers(null);
            draft.setYourOrderNumber(null);
            draft.setOCRNumber(null);
            draft.setVoucher(null);
            draft.setNumRemainders(0);
            draft.setInterestInvoiced(false);
            draft.setDelayInterest(BigDecimal.ZERO);
            draft.setEuSaleCommodity(false);
            draft.setEuSaleYhirdPartCommodity(false);
            draft.setText(null);
            var row = new SSSaleRow();
            row.setDescription("Dröjsmålsränta för faktura " + expected.sourceNumber());
            row.setAccountNr(expected.account());
            row.setTaxCode(SSTaxCode.TAXRATE_0);
            row.setQuantity(1);
            row.setUnitprice(expected.interest());
            draft.setRows(row);
            invoices.addInvoice(expected.company(), draft);
            var metadata = invoices.findInvoiceMetadata(expected.company(), expected.sourceId()).orElseThrow();
            invoices.updateInvoiceMetadata(expected.company(), expected.sourceId(), metadata,
                    new NormalizedInvoiceStore.Metadata(metadata.printed(), metadata.ocrNumber(), metadata.reminderCount(), true));
            sql.releaseSavepoint(savepoint);
            return expected.number();
        } catch (SQLException | RuntimeException | Error failure) {
            try { sql.rollback(savepoint); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private SSInvoice source(int company, long id) throws SQLException {
        return invoices.findInvoice(company, id).orElseThrow(() -> new IllegalArgumentException("Fakturan finns inte.")).document();
    }
}
