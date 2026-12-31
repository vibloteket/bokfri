package org.fribok.bookkeeping.gui.creditinvoice;

import java.sql.SQLException;
import java.time.Clock;
import java.util.Objects;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.State;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Values;

/** Explicit selection-bound reference review and one-time confirmation. */
public final class CustomerReferenceEditAdapter {
    public static final class Loaded {
        private final CustomerReferenceEditAdapter owner;
        private final State state;
        private Loaded(CustomerReferenceEditAdapter owner, State state) { this.owner = owner; this.state = state; }
        public State state() { return state; }
    }
    public static final class Preview {
        private final CustomerReferenceEditAdapter owner;
        private final NormalizedCustomerReferenceEdit.Plan plan;
        private State saved;
        private Preview(CustomerReferenceEditAdapter owner, NormalizedCustomerReferenceEdit.Plan plan) {
            this.owner = owner; this.plan = plan;
        }
        public State before() { return plan.before(); }
        public Values after() { return plan.after(); }
    }
    private final CustomerDocumentTransactions transactions;
    private final Object gate;
    private final int company, year;
    private final Kind kind;
    private final long id;
    CustomerReferenceEditAdapter(CustomerCreditDialogAdapter.Connections connections, Object gate,
            int company, int year, Kind kind, long id, Clock clock) {
        this.transactions = new CustomerDocumentTransactions(connections, gate, company, year, clock);
        this.gate = Objects.requireNonNull(gate); this.company = company; this.year = year;
        this.kind = Objects.requireNonNull(kind); this.id = id;
    }
    public boolean isBlocked() { return transactions.isBlocked(); }
    public Loaded load() throws SQLException {
        synchronized (gate) {
            return transactions.run(false, true, c -> new Loaded(this,
                    new NormalizedCustomerReferenceEdit(c).load(company, year, kind, id)));
        }
    }
    public Preview preview(Loaded loaded, Values values) throws SQLException {
        synchronized (gate) {
            if (loaded == null || loaded.owner != this) throw new SQLException("Foreign reference snapshot");
            return transactions.run(false, true, c -> new Preview(this,
                    new NormalizedCustomerReferenceEdit(c).preview(loaded.state, values)));
        }
    }
    public State save(Preview preview) throws SQLException {
        synchronized (gate) {
            if (preview == null || preview.owner != this) throw new SQLException("Foreign reference preview");
            if (preview.saved != null) return preview.saved;
            var saved = transactions.run(true, true, c -> new NormalizedCustomerReferenceEdit(c).save(preview.plan));
            preview.saved = saved;
            return saved;
        }
    }
}
