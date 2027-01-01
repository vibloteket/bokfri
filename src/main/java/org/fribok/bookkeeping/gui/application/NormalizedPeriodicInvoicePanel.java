package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.PeriodicGenerationPreview;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicInvoiceStore.Pending;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Review and issue stored installments; narrowly edit reviewed migrated series without booking vouchers. */
final class NormalizedPeriodicInvoicePanel extends JPanel implements AutoCloseable {
    private record Choice(Pending installment) {
        @Override public String toString() {
            var p = installment;
            return p.scheduledDate() + " | " + p.periodicId() + " / " + p.ordinal() + " | "
                    + p.installmentNumber() + " | " + value(p.customerNumber()) + " " + value(p.customerName());
        }
    }

    private final JButton manage = new JButton(text("manage"));
    private final JButton shiftMigrated = new JButton(text("shiftmigrated"));
    private final JButton intervalMigrated = new JButton(text("intervalmigrated"));
    private final JButton editMigratedText = new JButton(text("editmigratedtext"));
    private final JTextField date = new JTextField(10);
    private final JComboBox<Choice> pending = new JComboBox<>();
    private final JButton load = new JButton(text("load"));
    private final JButton review = new JButton(text("review"));
    private final JButton create = new JButton(text("create"));
    private final JTextArea status = new JTextArea(12, 65);
    private final Consumer<Selection> onCreated;
    private Selection selection;
    private PeriodicGenerationPreview token;
    private long revision;
    private long inputs;
    private boolean changingList;
    private boolean hostAvailable = true;
    private boolean busy;
    private boolean closed;

    NormalizedPeriodicInvoicePanel(Consumer<Selection> onCreated) {
        super(new BorderLayout(8, 8));
        this.onCreated = Objects.requireNonNull(onCreated);
        setName("workspace-periodic-invoices");
        date.setName("periodic-issue-date");
        pending.setName("periodic-pending");
        load.setName("periodic-load");
        review.setName("periodic-review");
        create.setName("periodic-create");
        status.setName("periodic-status");
        status.setEditable(false);
        var dateLabel = new JLabel(text("date"));
        dateLabel.setLabelFor(date);
        var pendingLabel = new JLabel(text("pending"));
        pendingLabel.setLabelFor(pending);
        var actions = new JPanel();
        actions.add(dateLabel);
        actions.add(date);
        actions.add(load);
        actions.add(review);
        actions.add(create);
        actions.add(manage);
        actions.add(shiftMigrated);
        actions.add(intervalMigrated);
        intervalMigrated.setName("periodic-interval-migrated");
        intervalMigrated.addActionListener(event -> rescheduleMigrated(true));
        actions.add(editMigratedText);
        editMigratedText.setName("periodic-edit-migrated-text");
        editMigratedText.addActionListener(event -> editMigratedText());
        shiftMigrated.setName("periodic-shift-migrated");
        shiftMigrated.addActionListener(event -> rescheduleMigrated(false));
        var choices = new JPanel(new BorderLayout(8, 8));
        choices.add(pendingLabel, BorderLayout.WEST);
        choices.add(pending, BorderLayout.CENTER);
        var header = new JPanel(new BorderLayout(8, 8));
        header.add(actions, BorderLayout.NORTH);
        header.add(choices, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);
        add(new JScrollPane(status));
        date.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { dateChanged(); }
            @Override public void removeUpdate(DocumentEvent event) { dateChanged(); }
            @Override public void changedUpdate(DocumentEvent event) { dateChanged(); }
        });
        pending.addActionListener(event -> {
            if (!changingList) {
                inputs++;
                token = null;
                status.setText(text("instructions"));
                controls();
            }
        });
        manage.setName("periodic-manage");
        manage.addActionListener(event -> {
            if (!available()) return;
            var lease = selection;
            run(lease::periodicLifecycle, series -> {
                var operation = PeriodicSeriesEditor.review(this, lease, series);
                if (operation.isEmpty() || selection != lease || !available()) return;
                clearList();
                run(operation.orElseThrow(), done -> status.setText(text("seriessaved")), false);
            }, true);
        });
        load.addActionListener(event -> load());
        review.addActionListener(event -> review());
        create.addActionListener(event -> create());
        status.setText(text("instructions"));
        controls();
    }

    void replaceSelection(Selection lease) {
        revision++;
        selection = lease;
        date.setText("");
        dateChanged();
        setBusy(false);
        controls();
    }

    void setHostAvailable(boolean available) {
        hostAvailable = available;
        controls();
    }

    boolean isBusy() { return busy; }

    private void dateChanged() {
        inputs++;
        token = null;
        clearList();
        status.setText(text("instructions"));
        controls();
    }

    private void clearList() {
        changingList = true;
        try {
            pending.removeAllItems();
        } finally {
            changingList = false;
        }
    }

    private LocalDate issueDate() {
        try {
            var value = LocalDate.parse(date.getText().strip());
            var year = selection.year();
            if (year.from() != null && year.to() != null
                    && !value.isBefore(year.from()) && !value.isAfter(year.to())) return value;
        } catch (DateTimeParseException ignored) {
            // Do not guess a date or use the system clock.
        }
        status.setText(text("invaliddate"));
        return null;
    }

    private record MigratedChoice(Selection.PeriodicSeriesReview review) {
        @Override public String toString() {
            var item = review.value();
            return item.id() + " / " + value(item.number()) + " | " + value(item.draft().description());
        }
    }

    /** Shows each old/new date before the only write; existing template and issued rows stay intact. */
    private void rescheduleMigrated(boolean interval) {
        String title = text(interval ? "intervalmigrated" : "shiftmigrated");
        if (!available()) return;
        var lease = selection;
        run(lease::periodicLifecycle, series -> {
            var choices = series.stream().filter(item -> !item.value().managed() && !item.value().closed())
                    .map(MigratedChoice::new).toArray(MigratedChoice[]::new);
            if (choices.length == 0) { status.setText(text("shiftempty")); return; }
            var chosen = (MigratedChoice) JOptionPane.showInputDialog(this, text("shiftchoose"), title,
                    JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]);
            if (chosen == null) { status.setText(text("shiftcancelled")); return; }
            if (selection != lease || !available()) return;
            var input = JOptionPane.showInputDialog(this, text(interval ? "intervalmonths" : "shiftdays"));
            if (input == null) { status.setText(text("shiftcancelled")); return; }
            if (selection != lease || !available()) return;
            final int days;
            try { days = Integer.parseInt(input.strip()); }
            catch (NumberFormatException invalid) { status.setText(text(interval ? "intervalmonths" : "shiftinvalid")); return; }
            run(() -> interval ? lease.previewMigratedPeriodicInterval(chosen.review(), days)
                    : lease.previewMigratedPeriodicShift(chosen.review(), days), reviewed -> {
                var summary = new StringBuilder(text("shiftconfirm"));
                summary.append("\n").append(chosen);
                for (var slot : reviewed.plan().slots()) {
                    summary.append("\n").append(slot.installment()).append(" | ")
                            .append(slot.before()).append(" → ").append(slot.after())
                            .append(" | ").append(value(slot.beforeDue())).append(" → ").append(value(slot.afterDue()));
                }
                if (JOptionPane.showConfirmDialog(this, summary.toString(), title,
                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
                    status.setText(text("shiftcancelled"));
                    return;
                }
                if (selection != lease || !available()) return;
                clearList();
                run(() -> { lease.confirmMigratedPeriodicShift(reviewed); return true; },
                        ignored -> status.setText(text("shiftsaved")), false);
            }, true);
        }, true);
    }

    /** Review both the original and proposed text; never changes issued parts or financial rows. */
    private void editMigratedText() {
        if (!available()) return;
        var lease = selection;
        run(lease::periodicLifecycle, series -> {
            var choices = series.stream().filter(item -> !item.value().managed() && !item.value().closed())
                    .map(MigratedChoice::new).toArray(MigratedChoice[]::new);
            if (choices.length == 0) { status.setText(text("shiftempty")); return; }
            var chosen = (MigratedChoice) JOptionPane.showInputDialog(this, text("shiftchoose"), text("editmigratedtext"),
                    JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]);
            if (chosen == null) { status.setText(text("textcancelled")); return; }
            if (selection != lease || !available()) return;
            run(() -> lease.inspectMigratedPeriodicText(chosen.review()), inspected -> {
                var entry = new JTextArea(inspected.before() == null ? "" : inspected.before(), 8, 55);
                entry.setName("periodic-migrated-text-entry");
                var missing = new JCheckBox(text("textmissing"), inspected.before() == null);
                missing.setName("periodic-migrated-text-null");
                entry.setEnabled(!missing.isSelected());
                missing.addActionListener(event -> entry.setEnabled(!missing.isSelected()));
                var form = new JPanel(new BorderLayout(8, 8));
                form.add(new JLabel(text("textinput")), BorderLayout.NORTH);
                form.add(new JScrollPane(entry), BorderLayout.CENTER);
                form.add(missing, BorderLayout.SOUTH);
                if (JOptionPane.showConfirmDialog(this, form, text("editmigratedtext"),
                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                    status.setText(text("textcancelled")); return;
                }
                if (selection != lease || !available()) return;
                var proposed = missing.isSelected() ? null : entry.getText();
                run(() -> lease.previewMigratedPeriodicText(inspected, proposed), reviewed -> {
                    var summary = new StringBuilder(text("textconfirm"));
                    summary.append("\n").append(chosen).append("\n").append(text("textold"))
                            .append(" ").append(quotedText(reviewed.before())).append("\n")
                            .append(text("textnew")).append(" ").append(quotedText(reviewed.after()));
                    summary.append("\n").append(text("textaffected"));
                    for (var slot : reviewed.slots()) summary.append(" ").append(slot.installment());
                    var details = new JTextArea(summary.toString(), 12, 65);
                    details.setName("periodic-migrated-text-review");
                    details.setEditable(false);
                    if (JOptionPane.showConfirmDialog(this, new JScrollPane(details), text("editmigratedtext"),
                            JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
                        status.setText(text("textcancelled")); return;
                    }
                    if (selection != lease || !available()) return;
                    clearList();
                    run(() -> { lease.confirmMigratedPeriodicText(reviewed); return true; },
                            ignored -> status.setText(text("textsaved")), false);
                }, true);
            }, true);
        }, true);
    }

    /** Escape controls so the review distinguishes NULL, empty text, newlines and trailing spaces. */
    private static String quotedText(String input) {
        if (input == null) return "<NULL>";
        var out = new StringBuilder("\"");
        input.codePoints().forEach(cp -> {
            if (cp == '\\') out.append("\\\\");
            else if (cp == '"') out.append("\\\"");
            else if (Character.isISOControl(cp) || Character.getType(cp) == Character.FORMAT || cp == 0x2028 || cp == 0x2029)
                out.append(String.format("\\u%04X", cp));
            else if (cp == ' ') out.append("\\u0020");
            else out.appendCodePoint(cp);
        });
        return out.append('"').toString();
    }

    private void load() {
        if (!available()) return;
        var lease = selection;
        token = null;
        clearList();
        var through = issueDate();
        if (through == null) {
            controls();
            return;
        }
        run(() -> lease.pendingPeriodicInvoices(through), list -> {
            changingList = true;
            try {
                list.forEach(installment -> pending.addItem(new Choice(installment)));
                pending.setSelectedIndex(-1);
            } finally {
                changingList = false;
            }
            status.setText(text(list.isEmpty() ? "empty" : "choose"));
        }, true);
    }

    private void review() {
        if (!available() || !(pending.getSelectedItem() instanceof Choice choice)) return;
        var lease = selection;
        var when = issueDate();
        if (when == null) return;
        var p = choice.installment();
        run(() -> lease.previewPeriodicInvoice(p.periodicId(), p.ordinal(), when), preview -> {
            token = preview;
            var snapshot = preview.snapshot();
            var details = snapshot.details();
            var summary = new StringBuilder(text("unbooked")).append('\n')
                    .append(lease.company().id()).append(" / ").append(lease.year().id()).append('\n')
                    .append(text("date")).append(' ').append(preview.issueDate()).append('\n')
                    .append(new Choice(snapshot.installment())).append('\n')
                    .append(text("currencyrate")).append(' ').append(value(details.currency()))
                    .append(" / ").append(value(details.currencyRate())).append('\n')
                    .append(text("taxflags")).append(' ').append(details.taxFree()).append(" / ")
                    .append(details.euCommodity()).append(" / ").append(details.euThirdPartyCommodity()).append('\n')
                    .append(text("paymentterm")).append(' ').append(value(details.paymentTerm())).append('\n')
                    .append(value(details.text())).append('\n').append(text("lines")).append('\n');
            for (var line : snapshot.lines()) {
                summary.append(value(line.description())).append(" | ").append(value(line.productNumber()))
                        .append(" | ").append(value(line.quantity())).append(" | ").append(value(line.unitPrice()))
                        .append(" | ").append(value(line.discount())).append(" | ").append(value(line.taxCode()))
                        .append(" | ").append(value(line.account())).append(" | ").append(value(line.project()))
                        .append(" | ").append(value(line.resultUnit())).append('\n');
            }
            status.setText(summary.toString());
            status.setCaretPosition(0);
        }, true);
    }

    private void create() {
        if (!available() || token == null) return;
        var accepted = token;
        var lease = selection;
        clearList();
        run(() -> lease.generatePeriodicInvoice(accepted), saved -> {
            status.setText(text("created") + " " + saved.number());
            onCreated.accept(lease);
        }, false);
    }

    private <T> void run(Callable<T> action, Consumer<T> success, boolean readOnly) {
        token = null;
        var lease = selection;
        long request = ++revision;
        long capturedInputs = inputs;
        setBusy(true);
        status.setText(text("working"));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.call(); }
            @Override protected void done() {
                if (closed || request != revision) return;
                setBusy(false);
                if (closed || request != revision) return;
                try {
                    var result = get();
                    if (available() && (!readOnly || inputs == capturedInputs)) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    if (inputs == capturedInputs) status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    if (lease.isBlocked()) status.setText(text("uncertain"));
                    else if (!readOnly || inputs == capturedInputs) {
                        status.setText(text("failed") + " " + failure.getCause().getMessage());
                    }
                }
                controls();
            }
        }.execute();
    }

    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        controls();
        firePropertyChange("busy", before, value);
    }

    private boolean available() {
        return !closed && !busy && hostAvailable && selection != null
                && selection.isActive() && !selection.isBlocked();
    }

    private void controls() {
        boolean active = available();
        manage.setEnabled(active);
        shiftMigrated.setEnabled(active);
        intervalMigrated.setEnabled(active);
        editMigratedText.setEnabled(active);
        date.setEnabled(active);
        load.setEnabled(active && !date.getText().isBlank());
        pending.setEnabled(active && pending.getItemCount() > 0);
        review.setEnabled(active && pending.getSelectedItem() != null);
        create.setEnabled(active && token != null);
    }

    /** Retires the preview and suppresses late worker results without interrupting an accepted commit. */
    @Override public void close() {
        closed = true;
        revision++;
        selection = null;
        token = null;
        clearList();
        setBusy(false);
    }

    static String text(String key) {
        return SSBundle.getBundle().getString("normalized.periodic." + key);
    }

    private static String value(Object value) {
        if (value == null) return "";
        if (value instanceof BigDecimal number) return number.stripTrailingZeros().toPlainString();
        return value.toString().replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", " ");
    }
}
