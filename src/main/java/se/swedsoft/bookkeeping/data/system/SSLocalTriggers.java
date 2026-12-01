package se.swedsoft.bookkeeping.data.system;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Installs the embedded database's Java triggers as individual HSQLDB statements. */
final class SSLocalTriggers {
    private SSLocalTriggers() {}

    static void create(Connection connection) throws SQLException {
        Set<String> existing = existingNames(connection);
        try (Statement statement = connection.createStatement()) {
            for (String definition : definitions()) {
                if (!existing.contains(name(definition))) {
                    statement.executeUpdate(definition);
                }
            }
        }
    }

    static void drop(Connection connection) throws SQLException {
        Set<String> existing = existingNames(connection);
        try (Statement statement = connection.createStatement()) {
            for (String definition : definitions()) {
                String name = name(definition);
                if (existing.contains(name)) {
                    statement.executeUpdate("DROP TRIGGER PUBLIC." + name);
                }
            }
        }
    }

    private static Set<String> existingNames(Connection connection) throws SQLException {
        Set<String> names = new HashSet<>();
        try (Statement statement = connection.createStatement();
                var rows = statement.executeQuery(
                        "SELECT TRIGGER_NAME FROM INFORMATION_SCHEMA.TRIGGERS WHERE TRIGGER_SCHEMA='PUBLIC'")) {
            while (rows.next()) {
                names.add(rows.getString(1));
            }
        }
        return names;
    }

    private static String name(String definition) {
        return definition.split("\\s+", 4)[2];
    }

    static List<String> definitions() {
        // Keep every callback on the writing thread. Background callbacks can re-enter JDBC
        // while holding its Connection monitor and deadlock against the writer holding the
        // HSQLDB Session monitor. QUEUE 0 also preserves access to the uncommitted row.
        return List.of(
                "CREATE TRIGGER NEWPROJECT  AFTER INSERT ON tbl_project "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITPROJECT  AFTER UPDATE ON tbl_project "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEPROJECT  AFTER DELETE ON tbl_project "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWRESULTUNIT  AFTER INSERT ON tbl_resultunit "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITRESULTUNIT  AFTER UPDATE ON tbl_resultunit "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETERESULTUNIT  AFTER DELETE ON tbl_resultunit "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWPRODUCT  AFTER INSERT ON tbl_product "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITPRODUCT  AFTER UPDATE ON tbl_product "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEPRODUCT  AFTER DELETE ON tbl_product "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWCUSTOMER  AFTER INSERT ON tbl_customer "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITCUSTOMER  AFTER UPDATE ON tbl_customer "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETECUSTOMER  AFTER DELETE ON tbl_customer "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWSUPPLIER  AFTER INSERT ON tbl_supplier "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITSUPPLIER  AFTER UPDATE ON tbl_supplier "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETESUPPLIER  AFTER DELETE ON tbl_supplier "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWVOUCHERTEMPLATE  AFTER INSERT ON tbl_vouchertemplate "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEVOUCHERTEMPLATE  AFTER DELETE ON tbl_vouchertemplate "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWAUTODIST  AFTER INSERT ON tbl_autodist "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITAUTODIST  AFTER UPDATE ON tbl_autodist "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEAUTODIST  AFTER DELETE ON tbl_autodist "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWINPAYMENT  AFTER INSERT ON tbl_inpayment "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITINPAYMENT  AFTER UPDATE ON tbl_inpayment "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEINPAYMENT  AFTER DELETE ON tbl_inpayment "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWTENDER  AFTER INSERT ON tbl_tender "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITTENDER  AFTER UPDATE ON tbl_tender "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETETENDER  AFTER DELETE ON tbl_tender "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWORDER  AFTER INSERT ON tbl_order "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITORDER  AFTER UPDATE ON tbl_order "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEORDER  AFTER DELETE ON tbl_order "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWINVOICE  AFTER INSERT ON tbl_invoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITINVOICE  AFTER UPDATE ON tbl_invoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEINVOICE  AFTER DELETE ON tbl_invoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWCREDITINVOICE  AFTER INSERT ON tbl_creditinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITCREDITINVOICE  AFTER UPDATE ON tbl_creditinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETECREDITINVOICE  AFTER DELETE ON tbl_creditinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWPERIODICINVOICE  AFTER INSERT ON tbl_periodicinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITPERIODICINVOICE  AFTER UPDATE ON tbl_periodicinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEPERIODICINVOICE  AFTER DELETE ON tbl_periodicinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWOUTPAYMENT  AFTER INSERT ON tbl_outpayment "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITOUTPAYMENT  AFTER UPDATE ON tbl_outpayment "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEOUTPAYMENT  AFTER DELETE ON tbl_outpayment "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWPURCHASEORDER  AFTER INSERT ON tbl_purchaseorder "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITPURCHASEORDER  AFTER UPDATE ON tbl_purchaseorder "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEPURCHASEORDER  AFTER DELETE ON tbl_purchaseorder "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWSUPPLIERINVOICE  AFTER INSERT ON tbl_supplierinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITSUPPLIERINVOICE  AFTER UPDATE ON tbl_supplierinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETESUPPLIERINVOICE  AFTER DELETE ON tbl_supplierinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWSUPPLIERCREDITINVOICE  AFTER INSERT ON tbl_suppliercreditinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITSUPPLIERCREDITINVOICE  AFTER UPDATE ON tbl_suppliercreditinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETESUPPLIERCREDITINVOICE  AFTER DELETE ON tbl_suppliercreditinvoice "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWINVENTORY  AFTER INSERT ON tbl_inventory "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITINVENTORY  AFTER UPDATE ON tbl_inventory "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEINVENTORY  AFTER DELETE ON tbl_inventory "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWINDELIVERY  AFTER INSERT ON tbl_indelivery "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITINDELIVERY  AFTER UPDATE ON tbl_indelivery "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEINDELIVERY  AFTER DELETE ON tbl_indelivery "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWOUTDELIVERY  AFTER INSERT ON tbl_outdelivery "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITOUTDELIVERY  AFTER UPDATE ON tbl_outdelivery "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEOUTDELIVERY  AFTER DELETE ON tbl_outdelivery "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWVOUCHER  AFTER INSERT ON tbl_voucher "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITVOUCHER  AFTER UPDATE ON tbl_voucher "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEVOUCHER  AFTER DELETE ON tbl_voucher "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER NEWOWNREPORT  AFTER INSERT ON tbl_ownreport "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER EDITOWNREPORT  AFTER UPDATE ON tbl_ownreport "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"",
                "CREATE TRIGGER DELETEOWNREPORT  AFTER DELETE ON tbl_ownreport "
                        + "FOR EACH ROW QUEUE 0 CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"");
    }
}
