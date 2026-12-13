package se.swedsoft.bookkeeping.gui.accountplans;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.ResourceBundle;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;

import org.fribok.bookkeeping.service.sru.NeRuleCatalogue;
import org.fribok.bookkeeping.service.sru.SruRuleCatalogue;
import org.fribok.bookkeeping.service.sru.SruYearSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSProgressDialog;
import se.swedsoft.bookkeeping.print.dialog.SSSruReviewDialog;
import se.swedsoft.bookkeeping.print.report.SSSruAccountDiagramPrinter;

/** Shared desktop entry points for managing suggestions and producing an annual SRU underlay. */
public final class SSSruWorkflow {
    private static final Logger LOG = LoggerFactory.getLogger(SSSruWorkflow.class);

    private SSSruWorkflow() {
    }

    /** Opens the editor for an explicit year without printing or accepting an annual result. */
    public static void editMappings(SSMainFrame owner, ResourceBundle bundle, SSNewAccountingYear year,
        SSNewCompany company) {
        run(owner, bundle, year, company, true);
    }

    /** Returns false for declarations still using the legacy report. Cancellation is handled here. */
    public static boolean createReport(SSMainFrame owner, ResourceBundle bundle, SSNewAccountingYear year,
        SSNewCompany company) {
        return run(owner, bundle, year, company, false);
    }

    private static boolean run(SSMainFrame owner, ResourceBundle bundle, SSNewAccountingYear year,
        SSNewCompany company, boolean mappingOnly) {
        String declaration = company == null ? null : company.getDeclarationType();
        boolean ne = "ne".equals(declaration);
        String display = declaration == null ? "SRU" : declaration.toUpperCase(java.util.Locale.ROOT);
        try {
            var selected = ne ? chooseNeCatalogue(owner, bundle) : SruRuleCatalogue.forDeclaration(declaration);
            if (selected.isEmpty()) {
                if (mappingOnly && !ne) {
                    JOptionPane.showMessageDialog(owner, text(bundle, "mapping.unsupported"));
                }
                return mappingOnly || ne;
            }
            var catalogue = selected.orElseThrow();
            var original = company.getSruReportChoices();
            var vouchers = year.getVouchers();
            if (mappingOnly) {
                var snapshot = SruYearSnapshot.captureForMapping(year, vouchers);
                var dialog = SSSruReviewDialog.forMapping(owner, catalogue, snapshot, original);
                try {
                    dialog.editMappings().ifPresent(
                        choices -> persist(bundle, company, declaration, original, choices));
                } finally {
                    dialog.dispose();
                }
            } else {
                var snapshot = SruYearSnapshot.capture(year, vouchers);
                var dialog = new SSSruReviewDialog(owner, catalogue, snapshot, original);
                Optional<SSSruReviewDialog.Accepted> result;
                try {
                    result = dialog.review();
                } finally {
                    dialog.dispose();
                }
                result.ifPresent(accepted -> {
                    if (accepted.saveSuggestions()) {
                        persist(bundle, company, declaration, accepted.originalSuggestions(), accepted.suggestions());
                    }
                    var printer = new SSSruAccountDiagramPrinter(company, accepted);
                    printer.setBundle(bundle);
                    SSProgressDialog.runProgress(owner, () -> printer.preview(owner));
                });
            }
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException failure) {
            LOG.warn("{} workflow failed", display, failure);
            String detail = failure instanceof SruYearSnapshot.InputError invalid
                ? text(bundle, "input." + invalid.issue().name()) + " " + invalid.detail()
                : failure instanceof IllegalStateException ? failure.getMessage() : text(bundle, "input.INVALID");
            String message = mappingOnly ? text(bundle, "mapping.failed")
                                         : String.format(text(bundle, "cannot_build"), display);
            String title = String.format(text(bundle, mappingOnly ? "mapping.title" : "title"), display);
            JOptionPane.showMessageDialog(owner, message + "\n" + detail, title, JOptionPane.ERROR_MESSAGE);
        }
        return true;
    }

    private static Optional<SruRuleCatalogue> chooseNeCatalogue(SSMainFrame owner, ResourceBundle bundle) {
        SSDialog dialog = new SSDialog(owner, text(bundle, "ne.title"));
        int choice;
        try {
            JPanel content = new JPanel(new BorderLayout(0, 12));
            content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
            JTextArea prompt = new JTextArea(text(bundle, "ne.prompt"), 3, 28);
            prompt.setLineWrap(true);
            prompt.setWrapStyleWord(true);
            prompt.setFont(new JLabel().getFont());
            prompt.setOpaque(false);
            prompt.setEditable(false);
            prompt.setFocusable(false);
            content.add(prompt, BorderLayout.NORTH);

            // Stack the choices so enlarged native fonts do not force the dialog off screen.
            JPanel actions = new JPanel(new GridLayout(0, 1, 0, 6));
            JButton k1 = new JButton(text(bundle, "ne.k1"));
            k1.addActionListener(event -> dialog.closeDialog(0));
            actions.add(k1);
            JButton ordinary = new JButton(text(bundle, "ne.ordinary"));
            ordinary.addActionListener(event -> dialog.closeDialog(1));
            actions.add(ordinary);
            JButton cancel = new JButton(text(bundle, "cancel"));
            cancel.addActionListener(event -> dialog.closeDialog());
            actions.add(cancel);
            content.add(actions, BorderLayout.CENTER);

            dialog.setPanel(content);
            dialog.getRootPane().setDefaultButton(cancel);
            choice = dialog.showDialog(owner);
        } finally {
            dialog.dispose();
        }
        return switch (choice) {
            case 0 -> Optional.of(NeRuleCatalogue.load(true));
            case 1 -> Optional.of(NeRuleCatalogue.load(false));
            default -> Optional.empty();
        };
    }

    private static void persist(ResourceBundle bundle, SSNewCompany company, String declaration,
        Map<String, String> original, Map<String, String> choices) {
        if (choices.equals(original)) {
            return;
        }
        var db = SSDB.getInstance();
        var fresh = db.getCompany(company).orElseThrow();
        if (!declaration.equals(fresh.getDeclarationType()) || !fresh.getSruReportChoices().equals(original)) {
            throw new IllegalStateException(text(bundle, "changed_suggestions"));
        }
        fresh.setSruReportChoices(choices);
        db.updateCompany(fresh);
        // The legacy updater logs SQL failures; verify actual persistence.
        if (!db.getCompany(fresh).orElseThrow().getSruReportChoices().equals(choices)) {
            throw new IllegalStateException(text(bundle, "save_failed"));
        }
    }

    private static String text(ResourceBundle bundle, String key) {
        return bundle.getString("ink2review." + key);
    }
}
