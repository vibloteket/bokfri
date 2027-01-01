package org.fribok.bookkeeping.gui.application;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.PaymentJournalPreview;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.PaymentRegistrationPreview;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Direction;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.util.List;
import java.time.format.DateTimeParseException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Explicit preview and posting for existing payments in the normalized workspace. */
final class NormalizedPaymentJournalPanel extends JPanel implements AutoCloseable {
    private record Choice(Direction direction) {
        @Override public String toString() { return text(direction == Direction.IN ? "incoming" : "outgoing"); }
    }

    private final JComboBox<Choice> direction = new JComboBox<>(new Choice[] {
        new Choice(Direction.IN), new Choice(Direction.OUT)
    });
    private final JTextField from = new JTextField();
    private final JTextField to = new JTextField();
    private final JButton preview = new JButton(text("preview"));
    private final JButton post = new JButton(text("post"));
    private final JTextArea status = new JTextArea(14, 70);
    private final JTextField invoice = new JTextField();
    private final JTextField amount = new JTextField();
    private final DefaultListModel<NormalizedPaymentRegistrationService.Allocation> allocations = new DefaultListModel<>();
    private final JList<NormalizedPaymentRegistrationService.Allocation> allocationList = new JList<>(allocations);
    private final JButton addAllocation = new JButton(text("registration.add"));
    private final JButton removeAllocation = new JButton(text("registration.remove"));
    private final JTextField paymentDate = new JTextField();
    private final JTextField paymentText = new JTextField();
    private final JButton reviewPayment = new JButton(text("reviewpayment"));
    private final JButton deletePayment = new JButton(text("deletepayment"));
    private final JButton editPayment = new JButton(text("editpayment"));
    private final JButton reverseJournal = new JButton(text("reverse"));
    private final JButton bankFee = new JButton(text("bankfee"));
    private final JButton savePayment = new JButton(text("savepayment"));
    private PaymentRegistrationPreview paymentToken;
    private Selection selection;
    private PaymentJournalPreview token;
    private boolean busy;
    private boolean closed;
    private boolean hostAvailable = true;
    private long revision;

    NormalizedPaymentJournalPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-payment-journals");
        direction.setName("payment-journal-direction");
        from.setName("payment-journal-from");
        to.setName("payment-journal-to");
        preview.setName("payment-journal-preview");
        post.setName("payment-journal-post");
        status.setName("payment-journal-status");
        status.setEditable(false);
        var fields = new JPanel(new GridLayout(2, 3, 8, 8));
        fields.add(new JLabel(text("direction")));
        fields.add(new JLabel(text("from")));
        fields.add(new JLabel(text("to")));
        fields.add(direction);
        fields.add(from);
        fields.add(to);
        var actions = new JPanel();
        actions.add(preview);
        actions.add(post);
        add(fields, BorderLayout.NORTH);
        add(new JScrollPane(status));
        var registration = new JPanel(new GridLayout(2, 4, 8, 8));
        registration.setBorder(BorderFactory.createTitledBorder(text("registration")));
        var names = List.of("invoice", "amount", "date", "text");
        var inputs = List.of(invoice, amount, paymentDate, paymentText);
        names.forEach(name -> registration.add(new JLabel(text("registration." + name))));
        for (int i = 0; i < inputs.size(); i++) {
            inputs.get(i).setName("payment-registration-" + names.get(i));
            registration.add(inputs.get(i));
        }
        reviewPayment.setName("payment-registration-preview");
        savePayment.setName("payment-registration-save");
        actions.add(reviewPayment);
        actions.add(savePayment);
        actions.add(deletePayment);
        actions.add(editPayment);
        actions.add(bankFee);
        actions.add(reverseJournal);
        reverseJournal.setName("payment-journal-reverse");
        reverseJournal.addActionListener(event -> reverseJournal());
        bankFee.setName("payment-registration-bank-fee");
        bankFee.addActionListener(event -> bankFee());
        editPayment.setName("payment-registration-edit");
        editPayment.addActionListener(event -> editPayment());
        deletePayment.setName("payment-registration-delete");
        deletePayment.addActionListener(event -> deletePayment());
        var footer = new JPanel(new BorderLayout());
        allocationList.setName("payment-registration-allocations");
        allocationList.setVisibleRowCount(2);
        allocationList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        allocationList.setCellRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                var line = (NormalizedPaymentRegistrationService.Allocation) value;
                return super.getListCellRendererComponent(list, line.invoiceId() + " — " + GuiNumbers.display(line.amount()),
                        index, selected, focus);
            }
        });
        addAllocation.setName("payment-registration-add");
        removeAllocation.setName("payment-registration-remove");
        var basket = new JPanel(new BorderLayout());
        var basketActions = new JPanel();
        basketActions.add(addAllocation);
        basketActions.add(removeAllocation);
        basket.add(new JScrollPane(allocationList));
        basket.add(basketActions, BorderLayout.EAST);
        footer.add(registration, BorderLayout.NORTH);
        footer.add(basket, BorderLayout.CENTER);
        footer.add(actions, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);
        status.setText(text("instructions"));
        var edits = new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { invalidatePreview(); }
            public void removeUpdate(DocumentEvent event) { invalidatePreview(); }
            public void changedUpdate(DocumentEvent event) { invalidatePreview(); }
        };
        from.getDocument().addDocumentListener(edits);
        to.getDocument().addDocumentListener(edits);
        inputs.forEach(input -> input.getDocument().addDocumentListener(edits));
        reviewPayment.addActionListener(event -> reviewPayment());
        savePayment.addActionListener(event -> savePayment());
        allocationList.addListSelectionListener(event -> controls());
        addAllocation.addActionListener(event -> {
            if (!available()) return;
            try {
                allocations.addElement(allocation());
                invoice.setText("");
                amount.setText("");
                invalidatePreview();
            } catch (NumberFormatException failure) { status.setText(text("registration.invalid")); }
        });
        removeAllocation.addActionListener(event -> {
            if (!available() || allocationList.getSelectedIndex() < 0) return;
            allocations.remove(allocationList.getSelectedIndex());
            invalidatePreview();
        });
        direction.addActionListener(event -> {
            // An invoice ID belongs to one document family only.
            allocations.clear();
            invoice.setText("");
            amount.setText("");
            invalidatePreview();
        });
        preview.addActionListener(event -> preview());
        post.addActionListener(event -> post());
        controls();
    }

    void replaceSelection(Selection value) {
        revision++;
        selection = value;
        token = null;
        paymentToken = null;
        allocations.clear();
        invoice.setText("");
        amount.setText("");
        paymentDate.setText("");
        paymentText.setText("");
        from.setText("");
        to.setText("");
        setBusy(false);
        status.setText(text("instructions"));
        controls();
    }

    boolean isBusy() { return busy; }

    void setHostAvailable(boolean value) {
        hostAvailable = value;
        controls();
    }

    private void invalidatePreview() {
        if (token != null || paymentToken != null) status.setText(text("instructions"));
        token = null;
        paymentToken = null;
        controls();
    }

    private void reviewPayment() {
        if (!available()) return;
        try {
            var lines = new java.util.ArrayList<>(java.util.Collections.list(allocations.elements()));
            if (!invoice.getText().isBlank() || !amount.getText().isBlank()) lines.add(allocation());
            var draft = new NormalizedPaymentRegistrationService.Draft(
                    ((Choice) direction.getSelectedItem()).direction() == Direction.IN
                            ? NormalizedPaymentRegistrationService.Direction.IN
                            : NormalizedPaymentRegistrationService.Direction.OUT,
                    LocalDate.parse(paymentDate.getText().strip()), paymentText.getText().strip(),
                    lines);
            var lease = selection;
            run(() -> lease.previewPayment(draft), value -> {
                paymentToken = value;
                var payment = value.payment();
                var summary = new StringBuilder(text("paymentpreview")).append(' ').append(payment.paymentNumber())
                        .append('\n').append(payment.company()).append(" / ").append(payment.year())
                        .append(" | ").append(payment.date());
                for (var line : payment.lines()) {
                    summary.append('\n').append(text("registration.invoice")).append(' ')
                            .append(line.invoice().id()).append(" / ").append(line.invoice().number()).append('\n')
                            .append(GuiNumbers.display(line.amount())).append(' ').append(oneLine(line.invoice().currency()))
                            .append(" | ").append(text("remaining")).append(' ')
                            .append(GuiNumbers.display(line.invoice().outstanding().subtract(line.amount())));
                }
                status.setText(summary.toString());
            });
        } catch (NumberFormatException | DateTimeParseException failure) {
            invalidatePreview();
            status.setText(text("registration.invalid"));
        }
    }

    private NormalizedPaymentRegistrationService.Allocation allocation() {
        return new NormalizedPaymentRegistrationService.Allocation(Long.parseLong(invoice.getText().strip()),
                GuiNumbers.parse(amount.getText()), null);
    }

    private record PaymentChoice(org.fribok.bookkeeping.service.payment.NormalizedUnbookedPaymentDeletion.Payment value) {
        @Override public String toString() { return value.number() + " | " + value.date() + " | " + oneLine(value.text()); }
    }

    private record BankFeeChoice(org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee.Entry value) {
        @Override public String toString() {
            var payment = value.payment();
            return payment.number() + " | " + payment.date() + " | " + oneLine(payment.text())
                    + (value.fee() == null ? "" : " | " + text("bankfeeexisting") + " " + GuiNumbers.display(value.fee().amount()));
        }
    }

    private void reverseJournal() {
        if (!available()) return;
        var lease = selection;
        var family = (Choice) direction.getSelectedItem();
        run(() -> lease.paymentReversalSources(family.direction()), sources -> {
            if (sources.isEmpty()) { status.setText(text("reverseempty")); return; }
            var chosen = (org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalReversal.Source)
                    JOptionPane.showInputDialog(this, text("reversechoose"), text("reverse"),
                            JOptionPane.PLAIN_MESSAGE, null, sources.toArray(), sources.getFirst());
            if (chosen == null || !available() || selection != lease || direction.getSelectedItem() != family) return;
            var date = new JTextField(chosen.date().toString());
            var reason = new JTextField();
            var form = new JPanel(new GridLayout(2, 2));
            form.add(new JLabel(text("reversedate"))); form.add(date);
            form.add(new JLabel(text("reversereason"))); form.add(reason);
            if (JOptionPane.showConfirmDialog(this, form, text("reverse"), JOptionPane.OK_CANCEL_OPTION)
                    != JOptionPane.OK_OPTION || !available() || selection != lease || direction.getSelectedItem() != family) return;
            final LocalDate postingDate;
            try { postingDate = LocalDate.parse(date.getText().strip()); }
            catch (DateTimeParseException invalid) { status.setText(text("reversedate")); return; }
            String explanation = reason.getText().strip();
            run(() -> lease.previewPaymentReversal(family.direction(), chosen.id(), postingDate, explanation), reviewed -> {
                var posting = reviewed.details().posting();
                var summary = new StringBuilder(text("reverseconfirm")).append('\n').append(chosen)
                        .append(" → ").append(posting.journalNumber()).append(" / ").append(posting.voucherNumber())
                        .append(" | ").append(posting.to()).append('\n').append(oneLine(reviewed.details().reason())).append('\n');
                for (var payment : posting.payments()) summary.append(payment.number()).append(" | ")
                        .append(payment.date()).append(" | ").append(oneLine(payment.text())).append('\n');
                summary.append('\n').append(text("columns")).append('\n');
                for (var row : posting.rows()) summary.append(row.account()).append(" | ").append(oneLine(row.project()))
                        .append(" | ").append(oneLine(row.resultUnit())).append(" | ")
                        .append(row.debit() == null ? "" : row.debit().stripTrailingZeros().toPlainString()).append(" | ")
                        .append(row.credit() == null ? "" : row.credit().stripTrailingZeros().toPlainString()).append('\n');
                var details = new JTextArea(summary.toString(), 16, 62);
                details.setEditable(false);
                if (JOptionPane.showConfirmDialog(this, new JScrollPane(details), text("reverse"),
                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION
                        || !available() || selection != lease || direction.getSelectedItem() != family) return;
                run(() -> lease.confirmPaymentReversal(reviewed), number -> voucherPosted(lease, number));
            });
        });
    }

    private void bankFee() {
        if (!available()) return;
        var lease = selection;
        var family = (Choice) direction.getSelectedItem();
        var chosenDirection = NormalizedPaymentRegistrationService.Direction.valueOf(family.direction().name());
        run(() -> lease.unbookedBankFees(chosenDirection), list -> {
            if (list.entries().isEmpty()) { status.setText(text("bankfeeempty")); return; }
            var choices = list.entries().stream().map(BankFeeChoice::new).toArray(BankFeeChoice[]::new);
            var selected = (BankFeeChoice) JOptionPane.showInputDialog(this, text("bankfeechoose"), text("bankfee"),
                    JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]);
            if (selected == null || !available() || selection != lease || direction.getSelectedItem() != family) return;
            var previous = selected.value().fee();
            var account = new JTextField(previous == null ? "" : Integer.toString(previous.expenseAccount()));
            var amount = new JTextField(previous == null ? "" : GuiNumbers.display(previous.amount()));
            var remove = new JCheckBox(text("bankfeeremove"));
            account.setName("bankfee-account");
            amount.setName("bankfee-amount");
            remove.setName("bankfee-remove");
            remove.setEnabled(previous != null);
            var form = new JPanel(new java.awt.GridLayout(3, 2));
            form.add(new JLabel(text("bankfeeaccount"))); form.add(account);
            form.add(new JLabel(text("bankfeeamount"))); form.add(amount);
            form.add(new JLabel(text("bankfeeremove"))); form.add(remove);
            if (JOptionPane.showConfirmDialog(this, new Object[] {text("bankfeenotice"), form}, text("bankfee"),
                    JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION || !available()
                    || selection != lease || direction.getSelectedItem() != family) return;
            final Integer expense;
            final java.math.BigDecimal fee;
            try {
                expense = remove.isSelected() ? null : Integer.valueOf(account.getText().strip());
                fee = remove.isSelected() ? null : GuiNumbers.parse(amount.getText().strip());
            } catch (IllegalArgumentException invalid) {
                status.setText(text("bankfeeinvalid"));
                return;
            }
            run(() -> lease.previewBankFee(list, selected.value(), expense, fee), reviewed -> {
                var proposal = reviewed.proposal();
                var change = proposal.replacement();
                var payment = proposal.source().payment();
                String details = payment.number() + " | " + payment.date() + " | " + oneLine(payment.text());
                if (change == null) details += "\n" + text("bankfeeremove");
                else details += "\n" + text("bankfeeaccount") + " " + change.expenseAccount()
                        + " / " + change.bankAccount() + " | " + GuiNumbers.display(change.amount());
                if (JOptionPane.showConfirmDialog(this, text("bankfeeconfirm") + "\n" + details, text("bankfee"),
                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION
                        || !available() || selection != lease || direction.getSelectedItem() != family) return;
                run(() -> { lease.confirmBankFee(reviewed); return true; }, saved -> status.setText(text("bankfeesaved")));
            });
        });
    }

    private void deletePayment() {
        if (!available()) return;
        var lease = selection;
        var family = (Choice) direction.getSelectedItem();
        var chosenDirection = NormalizedPaymentRegistrationService.Direction.valueOf(family.direction().name());
        run(() -> lease.unbookedPayments(chosenDirection), review -> {
            if (review.payments().isEmpty()) {
                status.setText(text("deleteempty"));
                return;
            }
            var choices = review.payments().stream().map(PaymentChoice::new).toArray(PaymentChoice[]::new);
            var chosen = (PaymentChoice) JOptionPane.showInputDialog(this, text("deletechoose"), text("deletepayment"),
                    JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]);
            if (chosen == null || selection != lease || !available() || direction.getSelectedItem() != family) return;
            var summary = new StringBuilder(text("deleteconfirm")).append('\n').append(chosen);
            for (var row : chosen.value().rows()) summary.append('\n').append(row.invoice()).append(" | ")
                    .append(row.amount()).append(' ').append(oneLine(row.currency()));
            var area = new JTextArea(summary.toString(), 10, 52);
            area.setEditable(false);
            if (JOptionPane.showConfirmDialog(this, new JScrollPane(area), text("deletepayment"),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION
                    || selection != lease || !available() || direction.getSelectedItem() != family) return;
            run(() -> { lease.deleteUnbookedPayment(review, chosen.value()); return true; },
                    deleted -> status.setText(text("deletesaved")));
        });
    }

    private void editPayment() {
        if (!available()) return;
        var lease = selection;
        var family = (Choice) direction.getSelectedItem();
        var selectedDirection = NormalizedPaymentRegistrationService.Direction.valueOf(family.direction().name());
        run(() -> lease.unbookedPayments(selectedDirection), reviewed -> {
            if (reviewed.payments().isEmpty()) {
                status.setText(text("deleteempty"));
                return;
            }
            var choices = reviewed.payments().stream().map(PaymentChoice::new).toArray(PaymentChoice[]::new);
            var chosen = (PaymentChoice) JOptionPane.showInputDialog(this, text("editchoose"), text("editpayment"),
                    JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]);
            if (chosen == null || selection != lease || !available() || direction.getSelectedItem() != family) return;
            run(() -> lease.unbookedPaymentInput(reviewed, chosen.value()), initial -> {
                var input = UnbookedPaymentEditor.edit(this, initial);
                if (input.isEmpty() || selection != lease || !available() || direction.getSelectedItem() != family) return;
                run(() -> lease.previewUnbookedPaymentEdit(reviewed, chosen.value(), input.orElseThrow()), proposal -> {
                    var summary = new StringBuilder(text("editconfirm")).append(' ').append(chosen.value().number())
                            .append("\n").append(proposal.payment().date());
                    for (var line : proposal.payment().lines()) {
                        summary.append("\n").append(line.invoice().number()).append(" / ID ").append(line.invoice().id())
                                .append(" | ").append(GuiNumbers.display(line.amount())).append(' ')
                                .append(oneLine(line.invoice().currency())).append(" | ").append(text("remaining"))
                                .append(' ').append(GuiNumbers.display(line.invoice().outstanding().subtract(line.amount())))
                                .append(" | ").append(text("editrates")).append(' ')
                                .append(GuiNumbers.display(line.invoice().invoiceRate())).append(" / ")
                                .append(GuiNumbers.display(line.paymentRate()));
                    }
                    var area = new JTextArea(summary.toString(), 10, 52);
                    area.setEditable(false);
                    if (JOptionPane.showConfirmDialog(this, new JScrollPane(area), text("editpayment"),
                            JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION
                            || selection != lease || !available() || direction.getSelectedItem() != family) return;
                    run(() -> { lease.confirmUnbookedPaymentEdit(proposal); return true; },
                            saved -> status.setText(text("editsaved")));
                });
            });
        });
    }

    private void savePayment() {
        if (!available() || paymentToken == null) return;
        var accepted = paymentToken;
        var lease = selection;
        run(() -> lease.registerPayment(accepted), saved -> {
            allocations.clear();
            invoice.setText("");
            amount.setText("");
            paymentDate.setText("");
            paymentText.setText("");
            status.setText(text("registered") + " " + saved.paymentNumber());
        });
    }

    private void preview() {
        if (!available()) return;
        try {
            var start = LocalDate.parse(from.getText().strip());
            var end = LocalDate.parse(to.getText().strip());
            var choice = (Choice) direction.getSelectedItem();
            var lease = selection;
            run(() -> lease.previewPaymentJournal(choice.direction(), start, end), value -> {
                token = value;
                var journal = value.journal();
                var summary = new StringBuilder(text("summary")).append(' ').append(journal.journalNumber())
                        .append('\n').append(journal.company()).append(" / ").append(journal.year())
                        .append(" | ").append(journal.from()).append(" – ").append(journal.to()).append('\n');
                for (var payment : journal.payments()) {
                    summary.append(payment.number()).append(" | ").append(payment.date()).append(" | ")
                            .append(oneLine(payment.text())).append('\n');
                }
                summary.append('\n').append(text("columns")).append('\n');
                for (var row : journal.rows()) {
                    summary.append(row.account()).append(" | ").append(oneLine(row.project())).append(" | ")
                            .append(oneLine(row.resultUnit())).append(" | ")
                            .append(row.debit() == null ? "" : GuiNumbers.format(2, Math.max(2, row.debit().scale())).format(row.debit())).append(" | ")
                            .append(row.credit() == null ? "" : GuiNumbers.format(2, Math.max(2, row.credit().scale())).format(row.credit())).append('\n');
                }
                status.setText(summary.toString());
            });
        } catch (DateTimeParseException failure) {
            invalidatePreview();
            status.setText(text("instructions"));
        }
    }

    private void post() {
        if (!available() || token == null) return;
        var accepted = token;
        var lease = selection;
        run(() -> lease.postPaymentJournal(accepted), posted -> voucherPosted(lease, posted.voucherNumber()));
    }

    private void voucherPosted(Selection lease, int number) {
        status.setText(text("posted") + " " + number);
        firePropertyChange("voucherPosted", null, lease);
    }

    private <T> void run(Callable<T> action, Consumer<T> success) {
        token = null;
        paymentToken = null;
        long request = ++revision;
        setBusy(true);
        status.setText(text("working"));
        controls();
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.call(); }
            @Override protected void done() {
                if (closed || request != revision) return;
                setBusy(false);
                try {
                    var result = get();
                    if (available()) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    status.setText(text("failed") + " " + failure.getCause().getMessage());
                }
                controls();
            }
        }.execute();
    }

    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        firePropertyChange("busy", before, value);
    }

    private boolean available() {
        return !closed && !busy && hostAvailable && selection != null
                && selection.isActive() && !selection.isBlocked();
    }

    private void controls() {
        boolean active = available();
        direction.setEnabled(active);
        from.setEnabled(active);
        to.setEnabled(active);
        preview.setEnabled(active && !from.getText().isBlank() && !to.getText().isBlank());
        post.setEnabled(active && token != null);
        List.of(invoice, amount, paymentDate, paymentText).forEach(field -> field.setEnabled(active));
        boolean enteredLine = !invoice.getText().isBlank() && !amount.getText().isBlank();
        addAllocation.setEnabled(active && enteredLine);
        removeAllocation.setEnabled(active && allocationList.getSelectedIndex() >= 0);
        allocationList.setEnabled(active);
        reviewPayment.setEnabled(active && !paymentDate.getText().isBlank() && !paymentText.getText().isBlank()
                && (enteredLine || !allocations.isEmpty() && invoice.getText().isBlank() && amount.getText().isBlank()));
        savePayment.setEnabled(active && paymentToken != null);
        deletePayment.setEnabled(active);
        editPayment.setEnabled(active);
        bankFee.setEnabled(active);
        reverseJournal.setEnabled(active);
    }

    @Override public void close() {
        closed = true;
        revision++;
        token = null;
        paymentToken = null;
        selection = null;
        setBusy(false);
        controls();
    }

    private static String text(String key) { return SSBundle.getBundle().getString("normalized.paymentjournal." + key); }

    private static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", " ");
    }
}
