package se.swedsoft.bookkeeping.print.dialog;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.Collections;
import java.util.EventObject;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultCellEditor;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import org.fribok.bookkeeping.service.sru.SruMappingReview;
import org.fribok.bookkeeping.service.sru.SruReviewModel;
import org.fribok.bookkeeping.service.sru.SruRuleCatalogue;
import org.fribok.bookkeeping.service.sru.SruYearSnapshot;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/**
 * Explicit review gate for a versioned SRU declaration; closing/cancelling never saves suggestions or changes
 * accounts.
 */
public final class SSSruReviewDialog extends JDialog {
    private final SruReviewModel model;
    private final String resultMismatchKey;
    private final JTable table;
    private final JCheckBox saveSuggestions = new JCheckBox(text("save_suggestions"));
    private final JButton create = new JButton(text("create"));
    private final JButton cancel = new JButton(text("cancel"));
    private final JTextArea status = new JTextArea(2, 1);
    private final Map<String, String> originalSuggestions;
    private final boolean mappingOnly;
    private Accepted accepted;
    private Map<String, String> savedMappings;

    /** Opens the same table in edit-only mode; no report is produced. */
    public static SSSruReviewDialog forMapping(Window owner, SruRuleCatalogue catalogue, SruYearSnapshot snapshot,
        Map<String, String> savedSuggestions) {
        return new SSSruReviewDialog(owner, catalogue, snapshot, savedSuggestions, true);
    }

    /** Immutable reviewed input; printing must not recalculate against a changed ledger. */
    public record Accepted(SruYearSnapshot snapshot, SruMappingReview.Result result,
        Map<String, String> originalSuggestions, Map<String, String> suggestions, boolean saveSuggestions) {
        public Accepted {
            if (result.requiresReview() || !snapshot.annualResultReconciles(result)
                || !snapshot.accounts().equals(
                    result.assignments().stream().map(SruMappingReview.Assignment::account).toList())) {
                throw new IllegalArgumentException("Unresolved or mismatched SRU review snapshot");
            }
            originalSuggestions = Collections.unmodifiableMap(new LinkedHashMap<>(originalSuggestions));
            suggestions = Collections.unmodifiableMap(new LinkedHashMap<>(suggestions));
        }
    }

    public SSSruReviewDialog(
        Window owner, SruRuleCatalogue catalogue, SruYearSnapshot snapshot, Map<String, String> savedSuggestions) {
        this(owner, catalogue, snapshot, savedSuggestions, false);
    }

    private SSSruReviewDialog(Window owner, SruRuleCatalogue catalogue, SruYearSnapshot snapshot,
        Map<String, String> savedSuggestions, boolean mappingOnly) {
        super(owner, String.format(text(mappingOnly ? "mapping.title" : "title"), catalogue.displayName()),
            ModalityType.APPLICATION_MODAL);
        this.mappingOnly = mappingOnly;
        if (mappingOnly) {
            create.setText(text("mapping.save"));
        }
        resultMismatchKey = "ink4".equals(catalogue.declaration()) ? "status.ink4_result_mismatch"
                                                                 : "status.result_mismatch";
        originalSuggestions = Collections.unmodifiableMap(new LinkedHashMap<>(savedSuggestions));
        model = new SruReviewModel(catalogue, snapshot, savedSuggestions);
        table = new JTable(model) {
            @Override
            public boolean editCellAt(int row, int column, EventObject event) {
                boolean started = super.editCellAt(row, column, event);
                if (started && (event == null || event instanceof MouseEvent)) {
                    var editor = (JComboBox<?>) getEditorComponent();
                    SwingUtilities.invokeLater(() -> {
                        if (getEditorComponent() == editor && editor.isShowing()) {
                            editor.requestFocusInWindow();
                            editor.setPopupVisible(true);
                        }
                    });
                }
                return started;
            }

            @Override
            public String getToolTipText(MouseEvent event) {
                int row = rowAtPoint(event.getPoint());
                int column = columnAtPoint(event.getPoint());
                if (row < 0 || column < 0) {
                    return null;
                }
                Object value = getValueAt(row, column);
                if (value == null) {
                    return null;
                }
                String escaped = value.toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
                return "<html><div style='width:450px'>" + escaped + "</div></html>";
            }
        };
        table.setToolTipText("");
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setRowHeight(table.getFontMetrics(table.getFont()).getHeight() + 10);
        table.setSurrendersFocusOnKeystroke(true);
        var options = model.choices();
        var choices = new JComboBox<SruReviewModel.Choice>();
        choices.setMaximumRowCount(15);
        choices.getAccessibleContext().setAccessibleName(text("column.5"));
        var choiceColumn = table.getColumnModel().getColumn(SruReviewModel.CHOICE_COLUMN);
        var editor = new DefaultCellEditor(choices) {
            @Override
            public Component getTableCellEditorComponent(JTable source, Object value, boolean selected,
                    int row, int column) {
                choices.setModel(new DefaultComboBoxModel<>(options.toArray(SruReviewModel.Choice[]::new)));
                var current = (SruReviewModel.Choice) value;
                if (!options.contains(current)) {
                    choices.addItem(current); // Keep an unknown saved value unless explicitly replaced.
                }
                return super.getTableCellEditorComponent(source, current, selected, row, column);
            }
        };
        editor.setClickCountToStart(1);
        choiceColumn.setCellEditor(editor);
        var picker = new JComboBox<String>();
        choiceColumn.setCellRenderer((source, value, selected, focused, row, column) -> {
            picker.setFont(source.getFont());
            picker.setModel(new DefaultComboBoxModel<>(new String[] {
                model.needsChoice(source.convertRowIndexToModel(row)) ? text("choice.required") : value.toString()
            }));
            picker.setBackground(selected ? source.getSelectionBackground() : source.getBackground());
            picker.setForeground(selected ? source.getSelectionForeground() : source.getForeground());
            return picker;
        });
        table.moveColumn(SruReviewModel.CHOICE_COLUMN, 2);
        table.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0), "editSruChoice");
        table.getActionMap().put("editSruChoice", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                int row = table.getSelectedRow();
                int column = table.getSelectedColumn();
                if (row >= 0 && column >= 0 && table.isCellEditable(row, column)) {
                    table.editCellAt(row, column);
                }
            }
        });
        int[] widths = {65, 170, 110, 100, 140, 280, 100, 340};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(table.convertColumnIndexToView(column)).setPreferredWidth(widths[column]);
        }
        var panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        var introduction = new JTextArea(String.format(text(mappingOnly ? "mapping.introduction" : "introduction"),
                                             snapshot.from(), snapshot.to(),
                                             catalogue.version(), catalogue.publishedFor(), catalogue.sourceUrl())
            + switch (catalogue.declaration()) {
                case "ink3" -> "\n" + text("ink3_company_fields");
                case "ink4" -> "\n" + text("ink4_partner_fields");
                case "ne" -> "\n" + text("ne.fields");
                default -> "";
            } + "\n" + text("choice.hint"));
        introduction.setEditable(false);
        introduction.setLineWrap(true);
        introduction.setWrapStyleWord(true);
        introduction.setRows(5);
        introduction.setBackground(panel.getBackground());
        introduction.setFocusable(false);
        introduction.setCaretPosition(0);
        var introductionScroll = new JScrollPane(introduction);
        introductionScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        panel.add(introductionScroll, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        var bottom = new JPanel(new BorderLayout(8, 8));
        var confirmations = new JPanel(new GridLayout(0, 1, 0, 4));
        status.setEditable(false);
        status.setFocusable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        status.setBackground(panel.getBackground());
        confirmations.add(status);
        if (!mappingOnly) {
            confirmations.add(saveSuggestions);
        }
        bottom.add(confirmations, BorderLayout.CENTER);
        var buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancel);
        buttons.add(create);
        bottom.add(buttons, BorderLayout.SOUTH);
        panel.add(bottom, BorderLayout.SOUTH);
        setContentPane(panel);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        getRootPane().setDefaultButton(create);
        model.addTableModelListener(event -> refresh());
        cancel.addActionListener(event -> dispose());
        create.addActionListener(event -> {
            if (table.isEditing() && !table.getCellEditor().stopCellEditing()) {
                return;
            }
            if (mappingOnly) {
                var changes = model.mergeSuggestions(originalSuggestions);
                if (!changes.equals(originalSuggestions)) {
                    savedMappings = changes;
                    dispose();
                }
                return;
            }
            if (!model.canAccept()) {
                return;
            }
            accepted = new Accepted(model.snapshot(), model.result(), originalSuggestions,
                model.mergeSuggestions(originalSuggestions), saveSuggestions.isSelected());
            dispose();
        });
        var configuration = getGraphicsConfiguration();
        Rectangle available = new Rectangle(configuration.getBounds());
        var insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        available.x += insets.left + 12;
        available.y += insets.top + 12;
        available.width -= insets.left + insets.right + 24;
        available.height -= insets.top + insets.bottom + 24;
        panel.setPreferredSize(
            new Dimension(Math.min(1100, available.width - 32), Math.min(650, available.height - 64)));
        pack();
        setSize(Math.min(getWidth(), available.width), Math.min(getHeight(), available.height));
        setLocationRelativeTo(owner);
        setLocation(Math.max(available.x, Math.min(getX(), available.x + available.width - getWidth())),
            Math.max(available.y, Math.min(getY(), available.y + available.height - getHeight())));
        refresh();
    }

    /** Shows the review; an empty result means no permission to print or persist anything. */
    public Optional<Accepted> review() {
        setVisible(true);
        return Optional.ofNullable(accepted);
    }

    /** Returns explicitly saved suggestions only; this does not accept a report. */
    public Optional<Map<String, String>> editMappings() {
        setVisible(true);
        return Optional.ofNullable(savedMappings);
    }

    private void refresh() {
        if (mappingOnly) {
            status.setText(text("mapping.status"));
            create.setEnabled(!model.mergeSuggestions(originalSuggestions).equals(originalSuggestions));
            return;
        }
        status.setText(text(!model.mappingsResolved() ? "status.unresolved"
                : model.canAccept()                   ? "status.ready"
                                                      : resultMismatchKey));
        create.setEnabled(model.canAccept());
    }

    private static String text(String key) {
        return SSBundle.getBundle().getString("ink2review." + key);
    }
}
