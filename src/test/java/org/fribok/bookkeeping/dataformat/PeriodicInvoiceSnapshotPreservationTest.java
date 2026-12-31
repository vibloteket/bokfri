package org.fribok.bookkeeping.dataformat;

import org.fribok.bookkeeping.service.invoice.NormalizedPeriodicInvoiceGeneration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSAddress;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSPeriodicInvoice;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.data.system.SSDB;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PeriodicInvoiceSnapshotPreservationTest {
    @TempDir Path directory;

    @Test
    void preservesAllNestedSnapshotsRawAddedEntriesAndNanosecondEditMetadataAfterReopen() throws Exception {
        String url = "jdbc:hsqldb:file:" + directory.resolve("periodic");
        SemanticFingerprint expected;
        try (Connection legacy = legacy(); Connection normalized = DriverManager.getConnection(url, "sa", "");
                LegacyState ignored = new LegacyState()) {
            initialize(normalized, 20);
            seed(legacy, 11, 71, fixture(true));
            seed(legacy, 12, 72, fixture(false));
            var result = new PeriodicInvoiceStagingConverter().convert(legacy, normalized);
            expected = result.sourceFingerprint();
            assertThat(expected.differences(result.destinationFingerprint())).isEmpty();
            assertThat(expected.domains()).containsKeys("periodic-nested-periodic_invoice_address",
                    "periodic-nested-periodic_invoice_default_account", "periodic-nested-periodic_invoice_voucher_row",
                    "periodic-nested-periodic_invoice_added_state", "periodic-nested-periodic_invoice_snapshot");
            assertThat(count(normalized, "periodic_invoice_snapshot")).isEqualTo(6);
            assertThat(count(normalized, "periodic_invoice_added_state")).isEqualTo(8);
            assertThat(count(normalized, "periodic_invoice_voucher")).isEqualTo(3);
            try (var statement = normalized.createStatement(); var rows = statement.executeQuery(
                    "SELECT edited_at,crossed,added FROM periodic_invoice_voucher_row WHERE edited_at IS NOT NULL")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getObject(1, OffsetDateTime.class).toInstant()).isEqualTo(
                        LegacySwedishTimeResolver.resolve(edited()).instant());
                assertThat(rows.getBoolean(2)).isTrue();
                assertThat(rows.getBoolean(3)).isTrue();
            }
            try (var statement = normalized.createStatement(); var rows = statement.executeQuery(
                    "SELECT account_number FROM periodic_invoice_default_account WHERE account_type='CustomerClaim'")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getObject(1)).isNull();
            }
            try (var statement = normalized.createStatement()) { statement.execute("SHUTDOWN"); }
        }
        try (Connection normalized = DriverManager.getConnection(url, "sa", "")) {
            assertThat(expected.differences(new PeriodicInvoiceStagingConverter()
                    .fingerprintNormalized(normalized))).isEmpty();
            try (var statement = normalized.createStatement()) { statement.execute("SHUTDOWN"); }
        }
    }

    @Test
    void listsOnlyUnambiguousDueInstallmentsForTheSelectedCompanyAfterReopen() throws Exception {
        String url = "jdbc:hsqldb:file:" + directory.resolve("pending") + ";shutdown=true";
        LocalDate cutoff = LocalDate.of(2026, 4, 1);
        SemanticFingerprint expected;
        try (var legacy = legacy(); var normalized = DriverManager.getConnection(url, "sa", "");
                var ignored = new LegacyState()) {
            initialize(normalized, 20);
            var series = periodic();
            addInstallment(series, 1, cutoff, false);
            addInstallment(series, 2, cutoff.plusDays(1), false);
            addInstallment(series, 3, cutoff.minusDays(1), true);
            addInstallment(series, 4, cutoff, null);
            addInstallment(series, 5, cutoff, false);
            addInstallment(series, 5, cutoff, false);
            addInstallment(series, null, cutoff, false);
            addInstallment(series, 6, null, false);
            addInstallment(series, 7, cutoff, false);
            series.getStoredAdded().remove(7);
            seed(legacy, 11, 71, series);
            var other = periodic();
            addInstallment(other, 1, cutoff, false);
            seed(legacy, 12, 72, other);
            expected = new PeriodicInvoiceStagingConverter().convert(legacy, normalized).sourceFingerprint();
        }
        try (var normalized = DriverManager.getConnection(url + ";ifexists=true", "sa", "");
                var ignored = new LegacyState()) {
            var store = new NormalizedPeriodicInvoiceStore(normalized);
            var pending = store.pending(71, cutoff);
            assertThat(pending).hasSize(1);
            var row = pending.getFirst();
            assertThat(row.ordinal()).isZero();
            assertThat(row.installmentNumber()).isEqualTo(1);
            assertThat(row.seriesNumber()).isEqualTo(1);
            assertThat(row.scheduledDate()).isEqualTo(cutoff);
            assertThat(row.customerNumber()).isEqualTo("C1");
            assertThat(row.customerName()).isEqualTo("Stored customer");
            assertThat(store.pending(71, cutoff.plusDays(1)))
                    .extracting(NormalizedPeriodicInvoiceStore.Pending::installmentNumber)
                    .containsExactly(1, 2);
            assertThat(store.pending(72, cutoff)).hasSize(1);
            assertThat(store.pending(72, cutoff).getFirst().periodicId()).isNotEqualTo(row.periodicId());
            assertThat(store.pending(99, cutoff)).isEmpty();
            assertThat(new PeriodicInvoiceStagingConverter().fingerprintNormalized(normalized))
                    .isEqualTo(expected);
        }
    }

    @Test
    void readsDetachedPendingInvoiceGraphAfterFileReopenWithoutApplyingDefaults() throws Exception {
        String url = "jdbc:hsqldb:file:" + directory.resolve("pending-graph") + ";shutdown=true";
        LocalDate scheduled = LocalDate.of(2026, 4, 1);
        BigDecimal exact = new BigDecimal("123.456789012345678901234567890123");
        var converter = new PeriodicInvoiceStagingConverter();
        SemanticFingerprint original;
        try (var legacy = legacy(); var normalized = DriverManager.getConnection(url, "sa", "");
                var ignored = new LegacyState()) {
            initialize(normalized, 20);
            var series = fixture(true);
            addInstallment(series, 6, scheduled, false);
            var invoice = series.getInvoices().getLast();
            invoice.setText("Stored installment text ");
            invoice.setLocalDueDate(scheduled.plusDays(29));
            invoice.setDelayInterest(exact);
            invoice.setOrderNumbers("44,45");
            var row = new SSSaleRow();
            row.setDescription("First line");
            row.setUnitprice(exact);
            row.setQuantity(new BigDecimal("2.5"));
            row.setProjectNr("STORED");
            invoice.getRows().add(row);
            var secondRow = new SSSaleRow();
            secondRow.setDescription("Second line");
            invoice.getRows().add(secondRow);
            var address = new SSAddress();
            address.setName("Stored delivery");
            invoice.setDeliveryAddress(address);
            invoice.getDefaultAccounts().put(SSDefaultAccount.Sales, 3020);
            invoice.getDefaultAccounts().put(SSDefaultAccount.CustomerClaim, null);
            var voucher = series.getStoredTemplate().getStoredVoucher();
            invoice.setVoucher(voucher);
            addInstallment(series, 7, scheduled, false);
            seed(legacy, 11, 71, series);
            seed(legacy, 12, 72, series);
            original = converter.convert(legacy, normalized).sourceFingerprint();
        }
        NormalizedPeriodicInvoiceStore.PendingSnapshot captured;
        try (var normalized = DriverManager.getConnection(url + ";ifexists=true", "sa", "");
                var ignored = new LegacyState()) {
            var store = new NormalizedPeriodicInvoiceStore(normalized);
            long id = store.list(71).getFirst().id();
            assertThatThrownBy(() -> store.pendingSnapshot(71, id, 2, scheduled))
                    .isInstanceOf(SQLException.class).hasMessageContaining("caller-owned serializable");
            normalized.setAutoCommit(false);
            assertThatThrownBy(() -> store.pendingSnapshot(71, id, 2, scheduled))
                    .isInstanceOf(SQLException.class).hasMessageContaining("caller-owned serializable");
            normalized.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            assertThat(store.pendingSnapshot(72, id, 2, scheduled)).isEmpty();
            assertThat(store.pendingSnapshot(71, id, 2, scheduled.minusDays(1))).isEmpty();
            assertThat(store.pendingSnapshot(71, id, 0, scheduled)).isEmpty();
            assertThat(store.pendingSnapshot(71, id, -1, scheduled)).isEmpty();
            var bare = store.pendingSnapshot(71, id, 3, scheduled).orElseThrow();
            assertThat(bare.voucher()).isEmpty();
            assertThat(bare.addresses()).isEmpty();
            assertThat(bare.defaultAccounts()).isEmpty();
            captured = store.pendingSnapshot(71, id, 2, scheduled).orElseThrow();
            assertThat(converter.fingerprintNormalized(normalized)).isEqualTo(original);
            try (var update = normalized.prepareStatement("""
                    UPDATE periodic_invoice_added_state SET added=NULL WHERE periodic_invoice_id=? AND invoice_number=6
                    """)) {
                update.setLong(1, id);
                assertThat(update.executeUpdate()).isEqualTo(1);
            }
            assertThat(store.pendingSnapshot(71, id, 2, scheduled)).isEmpty();
            normalized.rollback();
        }
        assertThat(captured.installment().installmentNumber()).isEqualTo(6);
        assertThat(captured.installment().scheduledDate()).isEqualTo(scheduled);
        assertThat(captured.details().dueDate()).isEqualTo(scheduled.plusDays(29));
        assertThat(captured.details().text()).isEqualTo("Stored installment text ");
        assertThat(captured.details().delayInterest()).isEqualByComparingTo(exact);
        assertThat(captured.details().orderNumbers()).isEqualTo("44,45");
        assertThat(captured.lines()).extracting(NormalizedPeriodicInvoiceStore.Line::description)
                .containsExactly("First line", "Second line");
        assertThat(captured.lines().getFirst().unitPrice()).isEqualByComparingTo(exact);
        assertThat(captured.lines().getFirst().project()).isEqualTo("STORED");
        assertThat(captured.lines().getLast().unitPrice()).isNull();
        assertThat(captured.addresses()).containsExactly(new NormalizedPeriodicInvoiceStore.Address(
                "delivery", "Stored delivery", "", "", "", "", ""));
        assertThat(captured.defaultAccounts()).containsExactly(
                new NormalizedPeriodicInvoiceStore.DefaultAccount("CustomerClaim", null),
                new NormalizedPeriodicInvoiceStore.DefaultAccount("Sales", 3020));
        var voucher = captured.voucher().orElseThrow();
        assertThat(voucher.number()).isEqualTo(41);
        assertThat(voucher.lines()).hasSize(2);
        assertThat(voucher.lines().getFirst().debit()).isEqualByComparingTo("123.4567");
        assertThat(voucher.lines().getFirst().editedAt().getNano()).isEqualTo(123456789);
        assertThat(voucher.lines().getLast().debit()).isNull();
        assertThatThrownBy(() -> captured.lines().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void issuesOnlyApprovedInstallmentAndRollsBackOnLateAddedStateFailure() throws Exception {
        String url = "jdbc:hsqldb:file:" + directory.resolve("generated") + ";shutdown=true";
        LocalDate scheduled = LocalDate.of(2026, 4, 1);
        LocalDate issueDate = scheduled.plusDays(2);
        BigDecimal exact = new BigDecimal("100.123456789012345678901234567890");
        long seriesId;
        long invoiceId;
        try (var legacy = legacy(); var normalized = DriverManager.getConnection(url, "sa", "");
                var ignored = new LegacyState()) {
            initialize(normalized, 22);
            try (var sql = normalized.createStatement()) {
                sql.executeUpdate("""
                        INSERT INTO accounting_year(legacy_id,company_id,starts_on,ends_on)
                        SELECT legacy_id,id,DATE '2026-01-01',DATE '2026-12-31' FROM company
                        """);
                sql.executeUpdate("""
                        INSERT INTO account(accounting_year_id,number,active,project_required,result_unit_required)
                        SELECT id,3010,TRUE,FALSE,FALSE FROM accounting_year
                        """);
                sql.executeUpdate("INSERT INTO company_auto_increment SELECT id,'invoice',40 FROM company");
                sql.executeUpdate("INSERT INTO payment_term(name) VALUES ('30')");
            }
            normalized.commit();
            var series = periodic();
            addInstallment(series, 0, scheduled, false);
            var installment = series.getInvoices().getFirst();
            installment.setLocalDueDate(scheduled.plusDays(30));
            installment.setPaymentTerm(new SSPaymentTerm("30", null));
            installment.setText("Stored, not today's template");
            var address = new SSAddress();
            address.setName("Stored billing address");
            installment.setInvoiceAddress(address);
            installment.getDefaultAccounts().put(SSDefaultAccount.Sales, 3010);
            installment.getDefaultAccounts().put(SSDefaultAccount.CustomerClaim, null);
            var row = new SSSaleRow();
            row.setDescription("Service");
            row.setQuantity(new BigDecimal("2.5"));
            row.setUnitprice(exact);
            row.setAccountNr(3010);
            row.setTaxCode(SSTaxCode.TAXRATE_0);
            installment.getRows().add(row);
            seed(legacy, 11, 71, series);
            seed(legacy, 12, 72, series);
            new PeriodicInvoiceStagingConverter().convert(legacy, normalized);
            try (var sql = normalized.createStatement()) {
                sql.executeUpdate("ALTER TABLE periodic_invoice_added_state ADD CONSTRAINT force_late_failure CHECK (added=FALSE)");
            }
            normalized.commit();
            normalized.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            var periodic = new NormalizedPeriodicInvoiceStore(normalized);
            seriesId = periodic.list(71).getFirst().id();
            var approved = periodic.pendingSnapshot(71, seriesId, 0, issueDate).orElseThrow();
            var generation = new NormalizedPeriodicInvoiceGeneration(normalized);
            assertThatThrownBy(() -> generation.generate(72, 72, issueDate, approved))
                    .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_INSTALLMENT_STALE");
            assertThatThrownBy(() -> generation.generate(71, 72, issueDate, approved))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("does not belong");
            assertThatThrownBy(() -> generation.generate(71, 71, issueDate.plusYears(1), approved))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("within the selected accounting year");
            try (var sql = normalized.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice_instance SET entered=TRUE");
            }
            var booked = periodic.pendingSnapshot(71, seriesId, 0, issueDate).orElseThrow();
            assertThatThrownBy(() -> generation.generate(71, 71, issueDate, booked))
                    .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_SNAPSHOT_UNSUPPORTED");
            assertThat(count(normalized, "customer_invoice")).isZero();
            normalized.rollback();
            try (var sql = normalized.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice_instance_row SET description='Changed line'");
            }
            assertThatThrownBy(() -> generation.generate(71, 71, issueDate, approved))
                    .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_INSTALLMENT_STALE");
            normalized.rollback();
            assertThat(periodic.updateDescription(71, seriesId, null, "Caller edit")).isTrue();
            assertThatThrownBy(() -> generation.generate(71, 71, issueDate, approved))
                    .isInstanceOf(SQLException.class).hasMessageContaining("FORCE_LATE_FAILURE");
            assertThat(count(normalized, "customer_invoice")).isZero();
            assertThat(count(normalized, "customer_invoice_row")).isZero();
            assertThat(periodic.pendingSnapshot(71, seriesId, 0, issueDate)).contains(approved);
            assertThat(periodic.list(71).getFirst().description()).isEqualTo("Caller edit");
            try (var sql = normalized.createStatement()) {
                sql.executeUpdate("ALTER TABLE periodic_invoice_added_state DROP CONSTRAINT force_late_failure");
            }
            normalized.commit();
            var first = generation.generate(71, 71, issueDate, approved);
            assertThat(first.number()).isEqualTo(41);
            assertThat(periodic.pending(71, issueDate)).isEmpty();
            normalized.rollback();
            assertThat(periodic.pendingSnapshot(71, seriesId, 0, issueDate)).contains(approved);
            var created = generation.generate(71, 71, issueDate, approved);
            assertThat(created.number()).isEqualTo(41);
            invoiceId = created.id();
            normalized.commit();
            assertThatThrownBy(() -> generation.generate(71, 71, issueDate, approved))
                    .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_INSTALLMENT_STALE");
            assertThat(count(normalized, "customer_invoice")).isEqualTo(1);
            normalized.rollback();
            try (var sql = normalized.createStatement()) { sql.execute("SHUTDOWN"); }
        }
        try (var normalized = DriverManager.getConnection(url + ";ifexists=true", "sa", "");
                var ignored = new LegacyState()) {
            var invoices = new NormalizedInvoiceStore(normalized);
            var invoice = invoices.findInvoice(71, invoiceId).orElseThrow().document();
            assertThat(invoice.getNumber()).isEqualTo(41);
            assertThat(invoice.getLocalDate()).isEqualTo(issueDate);
            assertThat(invoice.getLocalDueDate()).isEqualTo(issueDate.plusDays(30));
            assertThat(invoice.getText()).isEqualTo("Stored, not today's template");
            assertThat(invoice.getInvoiceAddress().getName()).isEqualTo("Stored billing address");
            assertThat(invoice.getDefaultAccounts()).containsEntry(SSDefaultAccount.CustomerClaim, null);
            assertThat(invoice.getRows().getFirst().getUnitprice()).isEqualByComparingTo(exact);
            assertThat(invoice.isEntered()).isFalse();
            assertThat(invoices.listInvoices(72)).isEmpty();
            assertThat(count(normalized, "voucher")).isZero();
            assertThat(invoices.nextInvoiceNumber(71)).isEqualTo(42);
            assertThat(invoices.nextInvoiceNumber(72)).isEqualTo(41);
            var periodic = new NormalizedPeriodicInvoiceStore(normalized);
            assertThat(periodic.pending(71, issueDate)).isEmpty();
            assertThat(periodic.pending(72, issueDate)).hasSize(1);
            try (var sql = normalized.prepareStatement("""
                    SELECT i.added,s.added,i.invoice_date,i.due_date
                    FROM periodic_invoice_instance i JOIN periodic_invoice_added_state s
                    ON s.periodic_invoice_id=i.periodic_invoice_id AND s.invoice_number=i.invoice_number
                    WHERE i.periodic_invoice_id=?
                    """)) {
                sql.setLong(1, seriesId);
                try (var flags = sql.executeQuery()) {
                    assertThat(flags.next()).isTrue();
                    assertThat(flags.getBoolean(1)).isTrue();
                    assertThat(flags.getBoolean(2)).isTrue();
                    assertThat(flags.getObject(3, LocalDate.class)).isEqualTo(scheduled);
                    assertThat(flags.getObject(4, LocalDate.class)).isEqualTo(scheduled.plusDays(30));
                    assertThat(flags.next()).isFalse();
                }
            }
        }
    }

    @Test
    void editsOnlyOneSeriesDescriptionWithRollbackAndReopen() throws Exception {
        String url = "jdbc:hsqldb:file:" + directory.resolve("series") + ";shutdown=true";
        var converter = new PeriodicInvoiceStagingConverter();
        SemanticFingerprint original;
        long id;
        try (var legacy = legacy(); var normalized = DriverManager.getConnection(url, "sa", "");
                var ignored = new LegacyState()) {
            initialize(normalized, 20);
            seed(legacy, 11, 71, fixture(true));
            seed(legacy, 12, 71, fixture(false));
            seed(legacy, 13, 72, fixture(true));
            original = converter.convert(legacy, normalized).destinationFingerprint();
            var store = new NormalizedPeriodicInvoiceStore(normalized);
            var summaries = store.list(71);
            assertThat(summaries).extracting(NormalizedPeriodicInvoiceStore.Series::number).containsExactly(1, 1);
            assertThat(summaries).extracting(NormalizedPeriodicInvoiceStore.Series::templatePresent)
                    .containsExactly(true, false);
            assertThat(store.list(72)).hasSize(1);
            id = summaries.getFirst().id();
            assertThat(store.updateDescription(72, id, null, "Foreign edit")).isFalse();
            assertThat(store.updateDescription(71, id, null, "Uncommitted")).isTrue();
            normalized.rollback();
            assertThat(converter.fingerprintNormalized(normalized)).isEqualTo(original);
            assertThatThrownBy(() -> store.updateDescription(71, id, null, "x".repeat(4097)))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(store.updateDescription(71, id, null, "Ny beskrivning ")).isTrue();
            assertThat(store.updateDescription(71, id, "Ny beskrivning", "Stale edit")).isFalse();
            assertThat(store.updateDescription(71, id, null, "Stale edit")).isFalse();
            normalized.commit();
        }
        assertThat(Path.of(directory.resolve("series") + ".lck")).doesNotExist();
        try (var normalized = DriverManager.getConnection(url + ";ifexists=true", "sa", "");
                var ignored = new LegacyState()) {
            normalized.setAutoCommit(false);
            var store = new NormalizedPeriodicInvoiceStore(normalized);
            assertThat(store.list(71)).extracting(NormalizedPeriodicInvoiceStore.Series::description)
                    .containsExactly("Ny beskrivning ", null);
            assertThat(store.list(72).getFirst().description()).isNull();
            var actual = converter.fingerprintNormalized(normalized);
            assertThat(actual.domains()).containsAllEntriesOf(original.domains().entrySet().stream()
                    .filter(entry -> !entry.getKey().equals("periodic-invoices"))
                    .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
            // Reversing just this column must recover the entire original snapshot, including the headers.
            assertThat(store.updateDescription(71, id, "Ny beskrivning ", null)).isTrue();
            assertThat(converter.fingerprintNormalized(normalized)).isEqualTo(original);
            normalized.rollback();
        }
    }

    @Test
    void migratedPendingDatesMoveWithoutRegeneratingTemplateOrIssuedSnapshots() throws Exception {
        String url = "jdbc:hsqldb:file:" + directory.resolve("migrated-shift") + ";shutdown=true";
        long id;
        try (var legacy = legacy(); var normalized = DriverManager.getConnection(url, "sa", "");
                var ignored = new LegacyState()) {
            initialize(normalized, 27);
            var series = periodic();
            var template = SSInvoice.forPersistence();
            var templateAddress = new SSAddress(); templateAddress.setName("Original template address");
            template.setInvoiceAddress(templateAddress);
            var templateRow = new SSSaleRow(); templateRow.setDescription("Template snapshot");
            templateRow.setUnitprice(new BigDecimal("45.67")); template.getRows().add(templateRow);
            series.setTemplate(template);
            addInstallment(series, 30, LocalDate.of(2026, 2, 1), true);
            addInstallment(series, 10, LocalDate.of(2026, 3, 1), false);
            addInstallment(series, 20, LocalDate.of(2026, 4, 1), false);
            series.getInvoices().get(1).setLocalDueDate(LocalDate.of(2026, 3, 15));
            var line = new SSSaleRow(); line.setDescription("Exact pending detail");
            line.setUnitprice(new BigDecimal("12.345")); line.setDiscount(new BigDecimal("3"));
            series.getInvoices().get(1).getRows().add(line);
            seed(legacy, 11, 71, series);
            new PeriodicInvoiceStagingConverter().convert(legacy, normalized);
            normalized.commit();
            normalized.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            var lifecycle = new NormalizedPeriodicLifecycle(normalized, 71, 11);
            var source = lifecycle.list().getFirst();
            assertThat(source.managed()).isFalse();
            id = source.id();
            var shift = new NormalizedMigratedPeriodicShift(normalized, 71, 11);
            var review = shift.preview(source, 30);
            assertThat(review.slots()).hasSize(2);
            assertThat(review.slots().getFirst().after()).isEqualTo(LocalDate.of(2026, 3, 31));
            assertThat(review.slots().getFirst().afterDue()).isEqualTo(LocalDate.of(2026, 4, 14));
            assertThat(lifecycle.list().getFirst()).isEqualTo(source);
            shift.confirm(review);
            var updated = lifecycle.list().getFirst();
            var preservedBefore = source.snapshot().stream().filter(row -> !row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice_instance WHERE")).toList();
            var preservedAfter = updated.snapshot().stream().filter(row -> !row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice_instance WHERE")).toList();
            assertThat(preservedAfter).isEqualTo(preservedBefore);
            var issuedBefore = source.snapshot().stream().filter(row -> row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice_instance WHERE") && Integer.valueOf(0).equals(row.get(2))).findFirst().orElseThrow();
            var issuedAfter = updated.snapshot().stream().filter(row -> row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice_instance WHERE") && Integer.valueOf(0).equals(row.get(2))).findFirst().orElseThrow();
            assertThat(issuedAfter).isEqualTo(issuedBefore);
            normalized.commit();
        }
        try (var normalized = DriverManager.getConnection(url + ";ifexists=true", "sa", "")) {
            var pending = new NormalizedPeriodicInvoiceStore(normalized).pending(71, LocalDate.of(2026, 3, 31));
            assertThat(pending).hasSize(1);
            assertThat(pending.getFirst().periodicId()).isEqualTo(id);
            assertThat(pending.getFirst().installmentNumber()).isEqualTo(10);
            assertThat(pending.getFirst().scheduledDate()).isEqualTo(LocalDate.of(2026, 3, 31));
        }
    }

    @Test
    void migratedTemplateAndPendingTextChangeWithoutTouchingIssuedSnapshotsAfterReopen() throws Exception {
        String url = "jdbc:hsqldb:file:" + directory.resolve("migrated-text") + ";shutdown=true";
        long id;
        try (var legacy = legacy(); var normalized = DriverManager.getConnection(url, "sa", "");
                var ignored = new LegacyState()) {
            initialize(normalized, 27);
            var series = periodic();
            var template = SSInvoice.forPersistence();
            template.setText("Original ");
            series.setTemplate(template);
            addInstallment(series, 30, LocalDate.of(2026, 2, 1), true);
            addInstallment(series, 10, LocalDate.of(2026, 3, 1), false);
            addInstallment(series, 20, LocalDate.of(2026, 4, 1), false);
            series.getInvoices().get(0).setText("Issued");
            series.getInvoices().get(1).setText("Original ");
            series.getInvoices().get(2).setText("Original ");
            seed(legacy, 11, 71, series);
            new PeriodicInvoiceStagingConverter().convert(legacy, normalized);
            normalized.commit();
            normalized.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            var lifecycle = new NormalizedPeriodicLifecycle(normalized, 71, 11);
            var source = lifecycle.list().getFirst();
            id = source.id();
            var service = new NormalizedMigratedPeriodicText(normalized, 71, 11);
            var inspected = service.inspect(source);
            assertThat(inspected.before()).isEqualTo("Original ");
            assertThat(inspected.slots()).hasSize(2);
            var plan = service.preview(inspected, "New text");
            assertThat(lifecycle.list().getFirst()).isEqualTo(source);
            service.confirm(plan);
            var updated = lifecycle.list().getFirst();
            var preservedBefore = source.snapshot().stream().filter(row -> !row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice WHERE") && !row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice_instance WHERE")).toList();
            var preservedAfter = updated.snapshot().stream().filter(row -> !row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice WHERE") && !row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice_instance WHERE")).toList();
            assertThat(preservedAfter).isEqualTo(preservedBefore);
            var issuedBefore = source.snapshot().stream().filter(row -> row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice_instance WHERE") && Integer.valueOf(0).equals(row.get(2))).findFirst().orElseThrow();
            var issuedAfter = updated.snapshot().stream().filter(row -> row.getFirst().toString()
                    .startsWith("SELECT * FROM periodic_invoice_instance WHERE") && Integer.valueOf(0).equals(row.get(2))).findFirst().orElseThrow();
            assertThat(issuedAfter).isEqualTo(issuedBefore);
            normalized.commit();
        }
        try (var normalized = DriverManager.getConnection(url + ";ifexists=true", "sa", "")) {
            try (var statement = normalized.createStatement(); var rows = statement.executeQuery(
                    "SELECT row_number,invoice_text FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " ORDER BY row_number")) {
                assertThat(rows.next()).isTrue(); assertThat(rows.getString(2)).isEqualTo("Issued");
                assertThat(rows.next()).isTrue(); assertThat(rows.getString(2)).isEqualTo("New text");
                assertThat(rows.next()).isTrue(); assertThat(rows.getString(2)).isEqualTo("New text");
                assertThat(rows.next()).isFalse();
            }
            try (var statement = normalized.createStatement(); var rows = statement.executeQuery(
                    "SELECT template_invoice_text FROM periodic_invoice WHERE id=" + id)) {
                assertThat(rows.next()).isTrue(); assertThat(rows.getString(1)).isEqualTo("New text");
            }
        }
    }

    private static void addInstallment(SSPeriodicInvoice series, Integer number, LocalDate date, Boolean added) {
        var invoice = SSInvoice.forPersistence();
        invoice.setNumber(number);
        invoice.setLocalDate(date);
        invoice.setCustomerNr("C1");
        invoice.setCustomerName("Stored customer");
        series.getInvoices().add(invoice);
        series.getStoredAdded().put(number, added);
    }

    @Test
    void everyNewDomainDetectsTamperingBeyondTheOldFlatProjection() throws Exception {
        Map<String, String> changes = new LinkedHashMap<>();
        changes.put("address", "UPDATE periodic_invoice_address SET name='Changed'");
        changes.put("account", "UPDATE periodic_invoice_default_account SET account_number=9999");
        changes.put("voucher", "UPDATE periodic_invoice_voucher SET description='Changed'");
        changes.put("row", "UPDATE periodic_invoice_voucher_row SET edited_signature='Changed'");
        changes.put("added", "UPDATE periodic_invoice_added_state SET added=FALSE WHERE invoice_number=999");
        changes.put("presence", "UPDATE periodic_invoice_snapshot SET present=TRUE WHERE present=FALSE");
        for (var change : changes.entrySet()) {
            try (Connection legacy = legacy(); Connection normalized = database(20);
                    LegacyState ignored = new LegacyState()) {
                seed(legacy, 11, 71, fixture(true));
                seed(legacy, 12, 72, fixture(false));
                var converter = new PeriodicInvoiceStagingConverter();
                var expected = converter.convert(legacy, normalized).sourceFingerprint();
                try (var statement = normalized.createStatement()) { statement.executeUpdate(change.getValue()); }
                assertThat(expected.differences(converter.fingerprintNormalized(normalized)))
                        .as(change.getKey()).isNotEmpty();
            }
        }
    }

    @Test
    void nullAndEmptyTemplatesAndVouchersRemainDistinctWithoutBusinessDefaults() throws Exception {
        try (Connection legacy = legacy(); Connection normalized = database(20);
                LegacyState ignored = new LegacyState()) {
            SSPeriodicInvoice absent = periodic();
            SSPeriodicInvoice empty = periodic();
            empty.setTemplate(SSInvoice.forPersistence());
            SSPeriodicInvoice voucher = periodic();
            SSInvoice invoice = SSInvoice.forPersistence();
            invoice.setVoucher(new SSVoucher(0, null));
            voucher.setTemplate(invoice);
            seed(legacy, 11, 71, absent);
            seed(legacy, 12, 71, empty);
            seed(legacy, 13, 71, voucher);
            new PeriodicInvoiceStagingConverter().convert(legacy, normalized);
            assertThat(count(normalized, "periodic_invoice_snapshot")).isEqualTo(3);
            assertThat(count(normalized, "periodic_invoice_address")).isZero();
            assertThat(count(normalized, "periodic_invoice_default_account")).isZero();
            assertThat(count(normalized, "periodic_invoice_voucher")).isEqualTo(1);
            try (var statement = normalized.createStatement(); var rows = statement.executeQuery(
                    "SELECT p.legacy_id,s.present FROM periodic_invoice_snapshot s"
                            + " JOIN periodic_invoice p ON p.id=s.periodic_invoice_id ORDER BY p.legacy_id")) {
                rows.next(); assertThat(rows.getBoolean(2)).isFalse();
                rows.next(); assertThat(rows.getBoolean(2)).isTrue();
                rows.next(); assertThat(rows.getBoolean(2)).isTrue();
            }
            assertThat(absent.getStoredTemplate()).isNull();
            assertThat(empty.getStoredTemplate().getStoredVoucher()).isNull();
        }
    }

    @Test
    void lateNestedFailureRollsBackBothFlatAndNestedMigrationWithoutTouchingLegacySource() throws Exception {
        try (Connection legacy = legacy(); Connection normalized = database(20);
                LegacyState ignored = new LegacyState()) {
            SSPeriodicInvoice periodic = fixture(true);
            periodic.getStoredTemplate().getStoredVoucher().getRows().get(0).setEditedSignature("X".repeat(256));
            seed(legacy, 11, 71, periodic);
            assertThatThrownBy(() -> new PeriodicInvoiceStagingConverter().convert(legacy, normalized))
                    .isInstanceOf(SQLException.class);
            for (String table : List.of("periodic_invoice", "periodic_invoice_instance",
                    "periodic_invoice_template_row",
                    "periodic_invoice_instance_row")) assertThat(count(normalized, table)).as(table).isZero();
            for (var table : PeriodicInvoiceSnapshots.Table.values()) {
                assertThat(count(normalized, table.name)).isZero();
            }
            assertThat(count(legacy, "tbl_periodicinvoice")).isEqualTo(1);
            assertThat(count(normalized, "company")).isEqualTo(2);
        }
    }

    @Test
    void oldV19ProjectionsFailClosedAndV20DoesNotInventOrBackfillMissingSnapshots() throws Exception {
        try (Connection normalized = database(19)) {
            try (var statement = normalized.createStatement()) {
                statement.executeUpdate("INSERT INTO periodic_invoice (legacy_id,company_id,append_period,"
                        + "append_information,template_tax_free,template_eu_sale_commodity,"
                        + "template_eu_sale_third_party_commodity,template_printed,template_entered,"
                        + "template_reminder_count,template_interest_invoiced,template_stock_influencing)"
                        + " SELECT 11,id,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,0,FALSE,FALSE"
                        + " FROM company WHERE legacy_id=71");
            }
            normalized.commit();
            assertRecoveryRequired(normalized);
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(normalized, NormalizedSchemaMigrations.load());
            assertThat(count(normalized, "periodic_invoice_snapshot")).isZero();
            assertThat(count(normalized, "periodic_invoice")).isEqualTo(1);
            assertRecoveryRequired(normalized);
        }
    }

    @Test
    void missingMarkersPartialSchemaAndMissingHistoryCannotMasqueradeAsComplete() throws Exception {
        try (Connection legacy = legacy(); Connection normalized = database(20);
                LegacyState ignored = new LegacyState()) {
            seed(legacy, 11, 71, fixture(true));
            new PeriodicInvoiceStagingConverter().convert(legacy, normalized);
            try (var statement = normalized.createStatement()) {
                statement.executeUpdate("DELETE FROM periodic_invoice_snapshot WHERE invoice_index=1");
            }
            assertRecoveryRequired(normalized);
        }
        try (Connection normalized = database(20)) {
            try (var statement = normalized.createStatement()) {
                statement.execute("DROP TABLE periodic_invoice_added_state");
            }
            assertRecoveryRequired(normalized);
        }
        try (Connection normalized = database(20)) {
            try (var statement = normalized.createStatement()) {
                statement.executeUpdate("DELETE FROM bokfri_schema_history WHERE version>=20");
            }
            assertRecoveryRequired(normalized);
        }
    }

    @Test
    void foreignKeysAndPresenceConstraintsRejectInvalidSnapshotGraphs() throws Exception {
        try (Connection legacy = legacy(); Connection normalized = database(20);
                LegacyState ignored = new LegacyState()) {
            seed(legacy, 11, 71, fixture(true));
            new PeriodicInvoiceStagingConverter().convert(legacy, normalized);
            try (var statement = normalized.createStatement()) {
                assertThatThrownBy(() -> statement.executeUpdate(
                        "INSERT INTO periodic_invoice_snapshot VALUES (999,-1,TRUE)"))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> statement.executeUpdate(
                        "UPDATE periodic_invoice_snapshot SET present=FALSE WHERE invoice_index=0"))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> statement.executeUpdate(
                        "UPDATE periodic_invoice_snapshot SET invoice_index=-2 WHERE invoice_index=1"))
                        .isInstanceOf(SQLException.class);
            }
        }
    }

    @Test
    void unsupportedCorrectionGraphsAndInvoiceSubtypesAreRejectedRatherThanFlattened() throws Exception {
        for (boolean correction : List.of(false, true)) {
            try (Connection legacy = legacy(); Connection normalized = database(20);
                    LegacyState ignored = new LegacyState()) {
                SSPeriodicInvoice value = fixture(true);
                if (correction) value.getStoredTemplate().getStoredVoucher().setCorrects(new SSVoucher(42, null));
                else value.setTemplate(SSCreditInvoice.forPersistence());
                seed(legacy, 11, 71, value);
                assertThatThrownBy(() -> new PeriodicInvoiceStagingConverter().convert(legacy, normalized))
                        .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_SNAPSHOT_UNSUPPORTED");
                assertThat(count(normalized, "periodic_invoice")).isZero();
                assertThat(count(legacy, "tbl_periodicinvoice")).isEqualTo(1);
            }
        }
    }

    @Test
    void combinedFingerprintUsesTheSameAggregateEncodingAsTheStandardBuilder() {
        SemanticFingerprintBuilder first = new SemanticFingerprintBuilder();
        first.domain("a").startRecord("1").writeString("one").finish();
        SemanticFingerprintBuilder second = new SemanticFingerprintBuilder();
        second.domain("b").startRecord("2").writeString("two").finish();
        SemanticFingerprintBuilder both = new SemanticFingerprintBuilder();
        both.domain("b").startRecord("2").writeString("two").finish();
        both.domain("a").startRecord("1").writeString("one").finish();
        assertThat(PeriodicInvoiceSnapshots.combine(first.finish(), second.finish())).isEqualTo(both.finish());
    }

    private static LocalDateTime edited() {
        return LocalDateTime.of(2026, 3, 29, 2, 30, 0, 123456789);
    }

    private static SSPeriodicInvoice periodic() {
        SSPeriodicInvoice periodic = new SSPeriodicInvoice();
        periodic.setNumber(1);
        periodic.setLocalDate(null);
        periodic.setLocalPeriodStart(null);
        periodic.setLocalPeriodEnd(null);
        return periodic;
    }

    private static SSPeriodicInvoice fixture(boolean template) {
        SSPeriodicInvoice periodic = periodic();
        if (template) {
            SSInvoice invoice = SSInvoice.forPersistence();
            SSAddress address = new SSAddress(); address.setName("Stored invoice address");
            invoice.setInvoiceAddress(address);
            invoice.setDeliveryAddress(new SSAddress());
            invoice.getDefaultAccounts().put(SSDefaultAccount.Sales, 3010);
            invoice.getDefaultAccounts().put(SSDefaultAccount.CustomerClaim, null);
            SSVoucher voucher = new SSVoucher(41, LocalDate.of(2026, 3, 29));
            voucher.setDescription("Stored periodic voucher");
            SSVoucherRow row = new SSVoucherRow();
            row.setAccountNr(1930); row.setProjectNr("P1"); row.setResultUnitNr("U1");
            row.setDebet(new BigDecimal("123.4567")); row.setLocalEditedDate(edited());
            row.setEditedSignature("Author"); row.setCrossed(true); row.setAdded(true);
            voucher.getRows().add(row);
            voucher.getRows().add(new SSVoucherRow());
            invoice.setVoucher(voucher);
            periodic.setTemplate(invoice);
        }
        SSInvoice first = SSInvoice.forPersistence();
        first.setNumber(5);
        SSAddress address = new SSAddress(); address.setName("Instance address"); first.setInvoiceAddress(address);
        first.getDefaultAccounts().put(SSDefaultAccount.Sales, 3020);
        first.setVoucher(new SSVoucher(0, null));
        SSInvoice duplicate = SSInvoice.forPersistence(); duplicate.setNumber(5);
        periodic.getInvoices().add(first);
        periodic.getInvoices().add(duplicate);
        periodic.getStoredAdded().put(null, null);
        periodic.getStoredAdded().put(5, null);
        periodic.getStoredAdded().put(999, true);
        periodic.getStoredAdded().put(-3, false);
        return periodic;
    }

    private static Connection memory() throws SQLException {
        return DriverManager.getConnection("jdbc:hsqldb:mem:periodic_preservation_" + UUID.randomUUID(), "sa", "");
    }

    private static Connection legacy() throws Exception {
        Connection connection = memory();
        try (var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE tbl_periodicinvoice"
                    + " (id INTEGER,companyid INTEGER,number INTEGER,periodicinvoice OTHER)");
        }
        return connection;
    }

    private static Connection database(int version) throws Exception {
        Connection connection = memory(); initialize(connection, version); return connection;
    }

    private static void initialize(Connection connection, int version) throws Exception {
        connection.setAutoCommit(false);
        new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection,
                NormalizedSchemaMigrations.load().subList(0, version));
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO company (legacy_id,name,rounding_off) VALUES (71,'Selected',FALSE)");
            statement.executeUpdate("INSERT INTO company (legacy_id,name,rounding_off) VALUES (72,'Other',FALSE)");
        }
        connection.commit();
    }

    private static void seed(Connection legacy, int id, int company, SSPeriodicInvoice value) throws SQLException {
        try (var insert = legacy.prepareStatement("INSERT INTO tbl_periodicinvoice VALUES (?,?,?,?)")) {
            insert.setInt(1, id); insert.setInt(2, company); insert.setInt(3, value.getNumber());
            insert.setObject(4, value); insert.executeUpdate();
        }
    }

    private static long count(Connection connection, String table) throws SQLException {
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next(); return rows.getLong(1);
        }
    }

    private static void assertRecoveryRequired(Connection connection) {
        assertThatThrownBy(() -> new PeriodicInvoiceStagingConverter().fingerprintNormalized(connection))
                .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_SNAPSHOT_RECOVERY_REQUIRED");
        var store = new NormalizedPeriodicInvoiceStore(connection);
        assertThatThrownBy(() -> store.pending(71, LocalDate.of(2026, 4, 1)))
                .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_SNAPSHOT_RECOVERY_REQUIRED");
        assertThatThrownBy(() -> store.list(71))
                .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_SNAPSHOT_RECOVERY_REQUIRED");
        assertThatThrownBy(() -> store.updateDescription(71, 1, null, "Refused"))
                .isInstanceOf(SQLException.class).hasMessageContaining("PERIODIC_SNAPSHOT_RECOVERY_REQUIRED");
    }

    private static final class LegacyState implements AutoCloseable {
        private final SSDB db = SSDB.getInstance();
        private final Map<Field, Object> saved = new LinkedHashMap<>();

        LegacyState() throws Exception {
            for (String name : List.of("iConnection", "iCurrentCompany", "iCurrentYear", "iPeriodicInvoices")) {
                Field field = SSDB.class.getDeclaredField(name);
                field.setAccessible(true);
                saved.put(field, field.get(db));
            }
            set("iPeriodicInvoices", List.of());
            set("iConnection", Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                        throw new AssertionError("Unexpected legacy JDBC: " + method.getName());
                    }));
        }

        private void set(String name, Object value) throws Exception {
            Field field = SSDB.class.getDeclaredField(name); field.setAccessible(true); field.set(db, value);
        }

        @Override public void close() throws Exception {
            for (var entry : saved.entrySet()) entry.getKey().set(db, entry.getValue());
        }
    }
}
