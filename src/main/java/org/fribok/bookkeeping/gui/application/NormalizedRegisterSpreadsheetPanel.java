package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.RegisterImportPreview;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterSpreadsheet.Register;

import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.importexport.util.SSImportException;

/** XLSX exchange for the active selection, with a separate confirmation step. */
final class NormalizedRegisterSpreadsheetPanel extends JPanel {
    private final JComboBox<String> register = new JComboBox<>(new String[] { text("customers"), text("articles") });
    private final JButton read = new JButton(text("preview"));
    private final JButton apply = new JButton(text("apply"));
    private final JButton export = new JButton(text("export"));
    private final JTextArea output = new JTextArea(14, 58);
    private Selection lease;
    private RegisterImportPreview preview;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedRegisterSpreadsheetPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-register-xlsx");
        register.setName("register-xlsx-type");
        read.setName("register-xlsx-preview");
        apply.setName("register-xlsx-apply");
        export.setName("register-xlsx-export");
        output.setName("register-xlsx-output");
        output.setEditable(false);
        var actions = new JPanel();
        actions.add(register);
        actions.add(read);
        actions.add(apply);
        actions.add(export);
        add(actions, BorderLayout.NORTH);
        add(new JScrollPane(output), BorderLayout.CENTER);
        register.addActionListener(event -> resetPreview());
        read.addActionListener(event -> {
            if (!available()) return;
            var current = lease;
            var kind = kind();
            Path input = choose(false);
            if (input == null || current != lease || kind != kind() || !available()) return;
            resetPreview();
            run(() -> current.previewRegisterImport(kind, input), review -> {
                preview = review;
                var result = new StringBuilder(MessageFormat.format(text("review"), current.company().id(),
                        input.getFileName())).append('\n');
                if (kind == Register.ARTICLES) result.append(text("stocknote")).append('\n');
                for (var row : review.rows()) {
                    result.append(row.line()).append(": ").append(row.number()).append(" – ").append(row.label())
                            .append(" — ").append(row.error() == null ? text("valid") : row.error()).append('\n');
                }
                output.setText(result.toString());
                output.setCaretPosition(0);
            });
        });
        apply.addActionListener(event -> {
            if (!available() || !canApply()) return;
            var current = lease;
            var expected = preview;
            String prompt = MessageFormat.format(text("confirm"), expected.rows().size(), current.company().id());
            if (JOptionPane.showConfirmDialog(this, prompt, text("apply"), JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION
                    || preview != expected || lease != current || !available()) return;
            preview = null;
            run(() -> current.applyRegisterImport(expected), count -> output.setText(
                    MessageFormat.format(text("imported"), count)));
        });
        export.addActionListener(event -> {
            if (!available()) return;
            var current = lease;
            var kind = kind();
            Path destination = choose(true);
            if (destination == null || current != lease || kind != kind() || !available()) return;
            resetPreview();
            run(() -> current.exportRegister(kind, destination), path -> output.setText(
                    MessageFormat.format(text("exported"), path.toString())));
        });
        resetPreview();
    }

    private Path choose(boolean save) {
        var chooser = new JFileChooser();
        chooser.setName("register-xlsx-file");
        chooser.setFileFilter(new FileNameExtensionFilter(text("file"), "xlsx"));
        chooser.setAcceptAllFileFilterUsed(false);
        int result = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) return null;
        Path selected = chooser.getSelectedFile().toPath();
        if (save && !selected.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            selected = selected.resolveSibling(selected.getFileName() + ".xlsx");
        }
        return selected;
    }

    private Register kind() { return register.getSelectedIndex() == 0 ? Register.CUSTOMERS : Register.ARTICLES; }

    void replaceSelection(Selection selection) {
        revision++;
        lease = selection;
        setBusy(false);
        resetPreview();
    }

    void setHostAvailable(boolean available) { hostAvailable = available; controls(); }

    boolean isBusy() { return busy; }

    private void resetPreview() {
        preview = null;
        output.setText(lease == null ? "" : text("instructions"));
        controls();
    }

    private boolean available() {
        return hostAvailable && !busy && lease != null && lease.isActive() && !lease.isBlocked();
    }

    private boolean canApply() {
        return preview != null && !preview.rows().isEmpty() && preview.rows().stream().noneMatch(r -> r.error() != null);
    }

    private void controls() {
        boolean enabled = available();
        register.setEnabled(enabled);
        read.setEnabled(enabled);
        export.setEnabled(enabled);
        apply.setEnabled(enabled && canApply());
    }

    private void setBusy(boolean value) {
        boolean previous = busy;
        busy = value;
        firePropertyChange("busy", previous, value);
        controls();
    }

    private <T> void run(Callable<T> work, Consumer<T> success) {
        var current = lease;
        long request = ++revision;
        setBusy(true);
        output.setText(text("working"));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }

            @Override protected void done() {
                if (request != revision || current != lease) return;
                try {
                    var result = get();
                    if (current.isActive() && !current.isBlocked()) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    output.setText(text("failed"));
                } catch (ExecutionException failure) {
                    var cause = failure.getCause();
                    if (cause instanceof FileAlreadyExistsException) output.setText(text("exists"));
                    else if (cause instanceof SSImportException || cause instanceof IllegalArgumentException) {
                        output.setText(cause.getMessage());
                    } else output.setText(text("failed"));
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.registerxlsx." + key); }
}
