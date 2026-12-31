package org.fribok.bookkeeping.gui.application;

import java.text.MessageFormat;

import org.fribok.bookkeeping.service.order.NormalizedSaleConversion.Preview;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Formats the exact saved-source conversion preview for the confirmation dialog. */
final class SaleConversionText {
    private SaleConversionText() {}

    static String describe(int company, Preview preview) {
        var text = new StringBuilder(line("header", company, preview.sourceNumber(), preview.sourceId(),
                preview.number(), preview.customer(), preview.date()));
        if (preview.dueDate() != null) text.append(line("invoice", preview.dueDate(), preview.total().toPlainString()));
        for (var row : preview.rows()) {
            text.append(line("row", row.article() == null ? "—" : row.article(), row.description(),
                    row.quantity().toPlainString(), row.price().toPlainString(),
                    row.discount() == null ? "0" : row.discount().toPlainString()));
        }
        for (var stock : preview.stock()) {
            text.append(line("stock", stock.article(), stock.before(), stock.after(), stock.reservedBefore(),
                    stock.reservedAfter(), stock.ordered()));
        }
        return text.toString();
    }

    private static String line(String key, Object... args) {
        return MessageFormat.format(SSBundle.getBundle().getString("normalized.saleconversion." + key), args) + "\n";
    }
}
