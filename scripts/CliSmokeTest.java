import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cross-platform black-box smoke test for the assembled Bokfri CLI JAR. */
public final class CliSmokeTest {
    private static Path launcher;
    private static boolean jarLauncher;
    private static Path aotCache;
    private static Path config;
    private static Path data;

    private CliSmokeTest() {}

    public static void main(String[] arguments) throws Exception {
        if (arguments.length != 1) {
            throw new IllegalArgumentException(
                    "Usage: java scripts/CliSmokeTest.java <fat-jar-or-packaged-launcher>");
        }
        launcher = Path.of(arguments[0]).toAbsolutePath().normalize();
        require(Files.isRegularFile(launcher) && Files.size(launcher) > 0,
                "Launcher does not exist: " + launcher);
        jarLauncher = launcher.getFileName().toString().endsWith(".jar");

        Path temporary = Files.createTempDirectory("bokfri-cli-smoke-");
        config = temporary.resolve("config/database.config");
        data = temporary.resolve("data");
        Files.createDirectories(data);

        try {
            if (jarLauncher && Boolean.getBoolean("bokfri.smoke.aot")) {
                aotCache = trainCache(temporary);
            }
            runReadOnlyAndSelectionFlow();
            runCompanyAndYearCreationFlow(temporary);
            runOpeningBalanceFlow(temporary);
            runReferenceDataFlow(temporary);
            runProductFlow(temporary);
            runInvoiceFlow(temporary);
            runCreditInvoiceFlow(temporary);
            runInpaymentFlow(temporary);
            runSupplierFlow(temporary);
            runSupplierInvoiceFlow(temporary);
            runSupplierCreditInvoiceFlow(temporary);
            runOutpaymentFlow(temporary);
            runVatFlow(temporary);
            runVoucherFlow(temporary);
            runFinancialReportFlow();
            runNextYearFlow(temporary);
            runSieExportFlow(temporary);
            runSieImportFlow(temporary);
            runBackupFlow(temporary);
            runErrorFlow(temporary);
            runNormalizedFinancialPdfFlow(temporary);
            runNormalizedDemoFlow(temporary);
            System.out.println("Bokfri CLI black-box smoke test passed: " + launcher.getFileName());
        } finally {
            deleteRecursively(temporary);
        }
    }

    private static void runNormalizedDemoFlow(Path temporary) throws Exception {
        String company = Files.readString(temporary.resolve("created-company.txt"));
        String year = Files.readString(temporary.resolve("created-year.txt"));
        Result original = cli("--company-id", company, "--year-id", year, "--format", "text", "trial-balance");
        original.success();
        Result catalogue = cli("--format", "text", "account-plan", "list");
        catalogue.success();
        byte[] selection = Files.readAllBytes(config);
        Result preview = cli("--company-id", company, "--format", "json", "demo", "recreate");
        preview.success();
        require(preview.stdout.contains("\"commit\":false"), "normalized demo preview wrote data");
        for (int attempt = 0; attempt < 2; attempt++) {
            Result recreated = cli("--company-id", company, "--format", "json", "demo", "recreate", "--commit");
            recreated.success();
            recreated.jsonObject();
            require(recreated.stdout.contains("\"vouchers\":10") && recreated.stdout.contains("\"invoices\":2"),
                    "normalized demo has incorrect accounting/register counts");
            String demo = Integer.toString(firstInt(recreated.stdout, "companyId"));
            Result years = cli("--company-id", demo, "--format", "json", "year", "list");
            years.success();
            require(allInts(years.stdout, "id").size() == 2, "normalized demo must have two years");
            Result invoices = cli("--company-id", demo, "--format", "json", "invoice", "list");
            invoices.success();
            require(firstInt(invoices.stdout, "count") == 2, "normalized demo must have two invoices");
            Result unchanged = cli("--company-id", company, "--year-id", year, "--format", "text", "trial-balance");
            unchanged.success();
            require(original.stdout.equals(unchanged.stdout), "demo replacement changed unrelated accounting");
        }
        Result unchangedCatalogue = cli("--format", "text", "account-plan", "list");
        unchangedCatalogue.success();
        require(catalogue.stdout.equals(unchangedCatalogue.stdout), "demo replacement changed global templates");
        require(java.util.Arrays.equals(selection, Files.readAllBytes(config)),
                "explicit demo recreation changed saved company/year configuration");
    }

    private static void runNormalizedFinancialPdfFlow(Path temporary) throws Exception {
        String company = Files.readString(temporary.resolve("created-company.txt"));
        String year = Files.readString(temporary.resolve("created-year.txt"));
        Result normalization = cli("--format", "json", "database", "normalize");
        normalization.success();
        normalization.jsonObject();
        require(normalization.stdout.contains("\"accountPlanCatalog\"")
                        && firstInt(normalization.stdout, "plans") > 0
                        && firstInt(normalization.stdout, "accounts") > 0,
                "normalization did not verify the reusable account-plan catalogue");
        Result status = cli("--format", "json", "database", "status");
        status.success();
        require(status.stdout.contains("\"format\":3"), "database was not normalized");
        Result ownReports = cli("--company-id", company, "--format", "json", "own-report", "list");
        ownReports.success();
        ownReports.jsonObject();
        require(firstInt(ownReports.stdout, "count") == 0, "new company unexpectedly has own reports");
        Result recoveryWithoutCommit = cli("--format", "json", "database", "recover-account-plans",
                "--trusted-legacy-backup", temporary.resolve("untrusted.zip").toString(),
                "--sha256", "0".repeat(64));
        require(recoveryWithoutCommit.exitCode == 1 && recoveryWithoutCommit.stderr.contains("COMMIT_REQUIRED"),
                "catalogue recovery did not require explicit confirmation");
        recoveryWithoutCommit.stderrJsonObject();
        Result periodicRecoveryWithoutCommit = cli("--format", "json", "database", "recover-periodic-invoices",
                "--trusted-legacy-backup", temporary.resolve("untrusted-periodic.zip").toString(),
                "--sha256", "0".repeat(64));
        require(periodicRecoveryWithoutCommit.exitCode == 1
                        && periodicRecoveryWithoutCommit.stderr.contains("COMMIT_REQUIRED"),
                "periodic recovery did not require explicit confirmation");
        periodicRecoveryWithoutCommit.stderrJsonObject();
        Result catalogue = cli("--format", "json", "account-plan", "list");
        catalogue.success();
        catalogue.jsonObject();
        Result catalogueText = cli("--format", "text", "account-plan", "list");
        catalogueText.success();
        String template = Integer.toString(firstInt(catalogue.stdout, "id"));
        Path templateXlsx = temporary.resolve("normalized-template.xlsx");
        Result templateExport = cli("--format", "json", "account-plan", "export", "--id", template,
                "--output", templateXlsx.toString());
        templateExport.success();
        templateExport.jsonObject();
        Result templatePreview = cli("--format", "json", "account-plan", "import", "--file", templateXlsx.toString());
        templatePreview.success();
        templatePreview.jsonObject();
        require(templatePreview.stdout.contains("\"duplicate\":true")
                        && templatePreview.stdout.contains("\"applied\":false"),
                "normalized template import preview lacks duplicate/no-write metadata");
        Result templateDuplicate = cli("--format", "json", "account-plan", "import", "--file",
                templateXlsx.toString(), "--apply");
        require(templateDuplicate.exitCode != 0 && templateDuplicate.stderr.contains("ACCOUNT_PLAN_EXISTS"),
                "normalized template import did not reject a duplicate name");
        Path newCompany = temporary.resolve("normalized-new-company.json");
        Files.writeString(newCompany, """
                {"schemaVersion":1,"name":"Normalized smoke company","email":"smoke@example.test",
                 "currency":"SEK","paymentTerms":"30","standardUnit":"st","vatPeriod":3}
                """);
        Result companyCreated = cli("--format", "json", "company", "create", "--file", newCompany.toString());
        companyCreated.success();
        companyCreated.jsonObject();
        Result companyList = cli("--format", "json", "company", "list");
        companyList.success();
        require(companyList.stdout.contains("Normalized smoke company"),
                "created normalized company was not retained after reopening");
        String newCompanyId = Integer.toString(firstInt(companyCreated.stdout, "id"));
        Path newYear = temporary.resolve("normalized-new-year.json");
        Files.writeString(newYear, "{\"from\":\"2035-04-01\",\"to\":\"2036-03-31\",\"accountPlanId\":"
                + template + "}");
        Result yearCreated = cli("--company-id", newCompanyId, "--format", "json", "year", "create",
                "--file", newYear.toString());
        yearCreated.success();
        yearCreated.jsonObject();
        String newYearId = Integer.toString(firstInt(yearCreated.stdout, "id"));
        Result yearList = cli("--company-id", newCompanyId, "--format", "json", "year", "list");
        yearList.success();
        require(yearList.stdout.contains("2035-04-01") && yearList.stdout.contains("2036-03-31"),
                "created normalized year was not retained after reopening");
        Result yearAccounts = cli("--company-id", newCompanyId, "--year-id", newYearId,
                "--format", "json", "account", "list");
        yearAccounts.success();
        require(firstInt(yearAccounts.stdout, "number") > 0,
                "normalized year did not copy the global template accounts");
        // JSON object key order can vary between CLI JVMs (Map.of uses randomized iteration order).
        // The table includes the same template IDs, names, assessment years and account counts.
        Result unchangedCatalogue = cli("--format", "text", "account-plan", "list");
        unchangedCatalogue.success();
        require(unchangedCatalogue.stdout.equals(catalogueText.stdout), "year creation changed the global templates");
        Result accounts = cli("--company-id", company, "--year-id", year,
                "--format", "json", "account", "list");
        accounts.success();
        String account = Integer.toString(firstInt(accounts.stdout, "number"));
        Path planPdf = temporary.resolve("normalized-account-plan.pdf");
        Result planExport = cli("--company-id", company, "--year-id", year, "--format", "json",
                "account-plan", "pdf", "--output", planPdf.toString());
        planExport.success();
        planExport.jsonObject();
        byte[] planBytes = Files.readAllBytes(planPdf);
        require(planBytes.length > 5 && new String(planBytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                "account plan did not produce a normalized PDF");
        Result vouchers = cli("--company-id", company, "--year-id", year,
                "--format", "json", "voucher", "list");
        vouchers.success();
        String voucher = Integer.toString(firstInt(vouchers.stdout, "number"));
        Result shownVoucher = cli("--company-id", company, "--year-id", year, "--format", "json",
                "voucher", "show", voucher);
        shownVoucher.success();
        shownVoucher.jsonObject();
        Path voucherPdf = temporary.resolve("normalized-voucher.pdf");
        Result voucherExport = cli("--company-id", company, "--year-id", year, "--format", "json",
                "voucher", "show", voucher, "--output", voucherPdf.toString());
        voucherExport.success();
        voucherExport.jsonObject();
        byte[] voucherBytes = Files.readAllBytes(voucherPdf);
        require(voucherBytes.length > 5
                        && new String(voucherBytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                "voucher show did not produce a normalized PDF");
        for (String report : List.of("balance-sheet", "general-ledger", "income-statement")) {
            Path pdf = temporary.resolve("normalized-" + report + ".pdf");
            List<String> args = new ArrayList<>(List.of("--company-id", company, "--year-id", year,
                    "--format", "json", report, "--output", pdf.toString()));
            if (report.equals("general-ledger")) {
                args.addAll(List.of("--account", account));
            }
            Result exported = cli(args.toArray(String[]::new));
            exported.success();
            exported.jsonObject();
            byte[] bytes = Files.readAllBytes(pdf);
            require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                    report + " did not produce a PDF on normalized storage");
        }
        for (String report : List.of("report", "control")) {
            Path pdf = temporary.resolve("normalized-vat-" + report + ".pdf");
            Result exported = cli("--company-id", company, "--year-id", year,
                    "--format", "json", "vat", report, "--output", pdf.toString());
            exported.success();
            exported.jsonObject();
            byte[] bytes = Files.readAllBytes(pdf);
            require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                    "VAT " + report + " did not produce a normalized PDF");
        }
        for (String register : List.of("customer", "supplier", "product", "invoice", "credit-invoice",
                "supplier-invoice", "supplier-credit-invoice")) {
            Path pdf = temporary.resolve("normalized-" + register + "-list.pdf");
            Result exported = cli("--company-id", company, "--format", "json", register, "list",
                    "--output", pdf.toString());
            exported.success();
            exported.jsonObject();
            byte[] bytes = Files.readAllBytes(pdf);
            require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                    register + " list did not produce a normalized PDF");
        }
        for (String kind : List.of("inpayment", "outpayment")) {
            Path pdf = temporary.resolve("normalized-" + kind + "-list.pdf");
            Result exported = cli("--company-id", company, "--year-id", year, "--format", "json",
                    kind, "pdf-list", "--output", pdf.toString());
            exported.success();
            exported.jsonObject();
            byte[] bytes = Files.readAllBytes(pdf);
            require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                    kind + " list did not produce a normalized PDF");
        }
        Path productsXlsx = temporary.resolve("normalized-product-stock.xlsx");
        Result productExport = cli("--company-id", company, "--year-id", year, "--format", "json",
                "product", "export", "--output", productsXlsx.toString());
        productExport.success();
        productExport.jsonObject();
        byte[] xlsxBytes = Files.readAllBytes(productsXlsx);
        require(xlsxBytes.length > 4 && xlsxBytes[0] == 0x50 && xlsxBytes[1] == 0x4b,
                "product export did not produce normalized XLSX");
        String yearJson = Files.readString(temporary.resolve("year-2026.json"));
        for (String report : List.of("accounts-receivable", "customer-claims", "accounts-payable", "supplier-debts")) {
            Path pdf = temporary.resolve("normalized-" + report + ".pdf");
            Result exported = cli("--company-id", company, "--year-id", year, "--format", "json", report,
                    "--date", firstString(yearJson, "to"), "--output", pdf.toString());
            exported.success();
            exported.jsonObject();
            byte[] bytes = Files.readAllBytes(pdf);
            require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                    report + " did not produce a normalized PDF");
        }
        for (String report : List.of("customer-revenue", "supplier-revenue", "product-revenue", "sales-report", "sale-values")) {
            Path pdf = temporary.resolve("normalized-" + report + ".pdf");
            Result exported = cli("--company-id", company, "--year-id", year, "--format", "json", report,
                    "--from", firstString(yearJson, "from"), "--to", firstString(yearJson, "to"),
                    "--output", pdf.toString());
            exported.success();
            exported.jsonObject();
            byte[] bytes = Files.readAllBytes(pdf);
            require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                    report + " did not produce a normalized PDF");
        }
        Result invoices = cli("--company-id", company, "--format", "json", "invoice", "list");
        invoices.success();
        String invoice = Integer.toString(firstInt(invoices.stdout, "number"));
        for (String variant : List.of("standard", "ocr", "background")) {
            Path pdf = temporary.resolve("normalized-invoice-" + variant + ".pdf");
            List<String> args = new ArrayList<>(List.of("--company-id", company, "--format", "json",
                    "invoice", "pdf", invoice, "--output", pdf.toString()));
            if (!variant.equals("standard")) args.add("--ocr");
            if (variant.equals("background")) args.add("--ocr-background");
            Result exported = cli(args.toArray(String[]::new));
            exported.success();
            exported.jsonObject();
            byte[] bytes = Files.readAllBytes(pdf);
            require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                    "invoice " + variant + " did not produce a normalized PDF");
        }
        for (String variant : List.of("delivery-note", "hidden", "picking-list")) {
            Path pdf = temporary.resolve("normalized-invoice-" + variant + ".pdf");
            String operation = variant.equals("hidden") ? "delivery-note" : variant;
            List<String> args = new ArrayList<>(List.of("--company-id", company, "--format", "json",
                    "invoice", operation, invoice, "--output", pdf.toString()));
            if (variant.equals("hidden")) args.add("--hide-unit-price");
            Result exported = cli(args.toArray(String[]::new));
            exported.success();
            exported.jsonObject();
            byte[] bytes = Files.readAllBytes(pdf);
            require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                    "invoice " + variant + " did not produce a normalized PDF");
        }
        runNormalizedPaymentJournalPdfFlow(temporary, company, year);
        runNormalizedInvoiceJournalPdfFlow(temporary, company, year);
        runNormalizedReminderPdfFlow(temporary, company, year);
        cli("company", "use", company).success();
        cli("year", "use", year).success();
        runSupplierInvoiceFlow(temporary);
        runSupplierCreditInvoiceFlow(temporary);
        String supplierDate = firstString(cli("--format", "json", "supplier-invoice", "show",
                Files.readString(temporary.resolve("supplier-invoice-number.txt"))).stdout, "date");
        for (String family : List.of("supplier-invoice", "supplier-credit-invoice")) {
            Result empty = cli("--format", "json", family, "journal", "--from", supplierDate, "--to", supplierDate);
            require(empty.exitCode != 0 && empty.stderr.contains(family.equals("supplier-invoice")
                    ? "SUPPLIER_INVOICE_JOURNAL_EMPTY" : "SUPPLIER_CREDIT_INVOICE_JOURNAL_EMPTY"),
                    "normalized supplier journal lacks stable empty-selection error");
        }
    }

    private static void runNormalizedInvoiceJournalPdfFlow(Path temporary, String company, String year)
            throws Exception {
        for (String invoiceKind : List.of("invoice", "supplier-invoice")) {
            boolean supplier = invoiceKind.equals("supplier-invoice");
            String creditKind = supplier ? "supplier-credit-invoice" : "credit-invoice";
            Result created = cli("--company-id", company, "--year-id", year, "--format", "json",
                    invoiceKind, "create", "--file", temporary.resolve(invoiceKind + ".json").toString());
            created.success();
            int invoiceNumber = firstInt(created.stdout, "number");
            String date = firstString(created.stdout, "date");
            for (String kind : List.of(invoiceKind, creditKind)) {
                if (kind.equals(creditKind)) {
                    Path input = temporary.resolve("normalized-" + creditKind + "-journal.json");
                    String reference = supplier ? "supplierInvoiceNumber" : "invoiceNumber";
                    Files.writeString(input, """
                            {"%s":%d,"date":"%s","amount":10}
                            """.formatted(reference, invoiceNumber, date), StandardCharsets.UTF_8);
                    cli("--company-id", company, "--year-id", year, "--format", "json", kind,
                            "create", "--file", input.toString()).success();
                }
                for (boolean commit : List.of(false, true)) {
                    Path pdf = temporary.resolve("normalized-" + kind + "-journal-" + commit + ".pdf");
                    List<String> args = new ArrayList<>(List.of("--company-id", company, "--year-id", year,
                            "--format", "json", kind, "journal", "--from", date, "--to", date,
                            "--output", pdf.toString()));
                    if (commit) args.add("--commit");
                    Result exported = cli(args.toArray(String[]::new));
                    exported.success();
                    require(exported.stdout.contains("\"committed\":" + commit), "invoice journal commit mismatch");
                    byte[] bytes = Files.readAllBytes(pdf);
                    require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                            kind + " journal did not produce a normalized PDF");
                }
            }
        }
    }

    private static void runNormalizedReminderPdfFlow(Path temporary, String company, String year) throws Exception {
        Result created = cli("--company-id", company, "--year-id", year, "--format", "json",
                "invoice", "create", "--file", temporary.resolve("invoice.json").toString());
        created.success();
        String number = Integer.toString(firstInt(created.stdout, "number"));
        String date = firstString(created.stdout, "date");
        cli("--company-id", company, "--year-id", year, "--format", "json", "invoice", "journal",
                "--from", date, "--to", date, "--commit").success();
        Result shown = cli("--company-id", company, "--year-id", year, "--format", "json",
                "invoice", "show", number);
        shown.success();
        String reminderDate = java.time.LocalDate.parse(firstString(shown.stdout, "dueDate")).plusDays(15).toString();
        Path pdf = temporary.resolve("normalized-invoice-reminder.pdf");
        Result exported = cli("--company-id", company, "--year-id", year, "--format", "json",
                "invoice", "reminder", number, "--date", reminderDate, "--output", pdf.toString());
        exported.success();
        exported.jsonObject();
        byte[] bytes = Files.readAllBytes(pdf);
        require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                "reminder did not produce a normalized PDF");
    }

    private static void runNormalizedPaymentJournalPdfFlow(Path temporary, String company, String year)
            throws Exception {
        for (String payment : List.of("inpayment", "outpayment")) {
            String invoice = payment.equals("inpayment") ? "invoice" : "supplier-invoice";
            Result created = cli("--company-id", company, "--year-id", year, "--format", "json",
                    invoice, "create", "--file", temporary.resolve(invoice + ".json").toString());
            created.success();
            int number = firstInt(created.stdout, "number");
            Result shown = cli("--company-id", company, "--year-id", year, "--format", "json",
                    invoice, "show", Integer.toString(number));
            shown.success();
            String date = firstString(shown.stdout, "date");
            cli("--company-id", company, "--year-id", year, "--format", "json", invoice, "journal",
                    "--from", date, "--to", date, "--commit").success();
            Path input = temporary.resolve("normalized-" + payment + "-journal.json");
            Files.writeString(input, """
                    {"date":"%s","text":"Normalized journal PDF","rows":[{"invoiceNumber":%d,"amount":"%s"}]}
                    """.formatted(date, number, firstString(shown.stdout, "balance")), StandardCharsets.UTF_8);
            cli("--company-id", company, "--year-id", year, "--format", "json", payment,
                    "create", "--file", input.toString()).success();
            for (boolean commit : List.of(false, true)) {
                Path pdf = temporary.resolve("normalized-" + payment + "-journal-" + commit + ".pdf");
                List<String> args = new ArrayList<>(List.of("--company-id", company, "--year-id", year,
                        "--format", "json", payment, "journal", "--from", date, "--to", date,
                        "--output", pdf.toString()));
                if (commit) args.add("--commit");
                Result exported = cli(args.toArray(String[]::new));
                exported.success();
                require(exported.stdout.contains("\"committed\":" + commit), "journal commit state mismatch");
                byte[] bytes = Files.readAllBytes(pdf);
                require(bytes.length > 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                        payment + " journal did not produce a normalized PDF");
            }
        }
    }

    private static void runReadOnlyAndSelectionFlow() throws Exception {
        Result version = cli("--format", "json", "version");
        version.success();
        version.jsonObject();
        require(version.stdout.contains("\"title\":\"Bokfri\""), "version output lacks title");

        Result nestedHelp = cli("voucher", "create", "--help");
        nestedHelp.success();
        require(nestedHelp.stdout.startsWith("Usage:"), "nested command help lacks usage");
        require(nestedHelp.stderr.isEmpty(), "nested command help wrote an error");

        Result voucherSchema = cli("voucher", "schema");
        voucherSchema.success();
        voucherSchema.jsonObject();
        require(voucherSchema.stdout.contains("https://json-schema.org/draft/2020-12/schema"),
                "voucher schema does not use Draft 2020-12");
        require(voucherSchema.stdout.contains("voucher-v1.schema.json"),
                "voucher schema lacks its stable id");

        Result database = cli("--format", "json", "database", "status");
        database.success();
        require(database.stdout.contains("\"format\":2"), "database status lacks current format");
        require(database.stdout.contains("\"migrationRequired\":false"),
                "new database unexpectedly requires migration");

        Result companies = cli("--format", "json", "company", "list");
        companies.success();
        companies.jsonObject();
        int companyId = firstInt(companies.stdout, "id");

        Result years = cli("--company-id", Integer.toString(companyId),
                "--format", "json", "year", "list");
        years.success();
        years.jsonObject();
        int yearId = firstInt(years.stdout, "id");

        cli("company", "use", Integer.toString(companyId)).success();
        cli("year", "use", Integer.toString(yearId)).success();
        Result status = cli("--format", "json", "status");
        status.success();
        require(status.stdout.contains("\"companyId\":" + companyId),
                "current company was not selected");
        require(status.stdout.contains("\"yearId\":" + yearId),
                "current accounting year was not selected");
    }

    private static void runCompanyAndYearCreationFlow(Path temporary) throws Exception {
        Result plans = cli("--format", "json", "account-plan", "list");
        plans.success();
        int planId = firstInt(plans.stdout, "id");
        Path company = temporary.resolve("company.json");
        Files.writeString(company, "{\"name\":\"CLI isolated full-year company\",\"bankgiro\":\"123-4567\"}",
                StandardCharsets.UTF_8);
        Result created = cli("--format", "json", "company", "create", "--file", company.toString());
        created.success();
        int companyId = firstInt(created.stdout, "id");
        Path year = temporary.resolve("year-2026.json");
        Files.writeString(year, "{\"from\":\"2026-01-01\",\"to\":\"2026-12-31\",\"accountPlanId\":"
                + planId + "}", StandardCharsets.UTF_8);
        Result createdYear = cli("--company-id", Integer.toString(companyId), "--format", "json",
                "year", "create", "--file", year.toString());
        createdYear.success();
        int yearId = firstInt(createdYear.stdout, "id");
        require(createdYear.stdout.contains("\"from\":\"2026-01-01\""),
                "accounting year was not created");

        cli("company", "use", Integer.toString(companyId)).success();
        cli("year", "use", Integer.toString(yearId)).success();
        Result status = cli("--format", "json", "status");
        status.success();
        require(status.stdout.contains("\"companyId\":" + companyId),
                "created company was not selected");
        require(status.stdout.contains("\"yearId\":" + yearId),
                "created accounting year was not selected");

        Files.writeString(temporary.resolve("created-company.txt"), Integer.toString(companyId));
        Files.writeString(temporary.resolve("created-year.txt"), Integer.toString(yearId));
        Files.writeString(temporary.resolve("account-plan.txt"), Integer.toString(planId));
    }

    private static void runOpeningBalanceFlow(Path temporary) throws Exception {
        Result accounts = cli("--format", "json", "account", "list");
        accounts.success();
        List<Integer> numbers = accountNumbersByFlag(accounts.stdout, "balanceAccount", true);
        require(numbers.size() >= 2, "new year lacks balance accounts");
        Path input = temporary.resolve("opening-balance.json");
        Files.writeString(input, "{\"balances\":[{\"account\":" + numbers.get(0)
                + ",\"amount\":\"100.00\"},{\"account\":" + numbers.get(1)
                + ",\"amount\":\"-100.00\"}]}", StandardCharsets.UTF_8);
        Result validate = cli("--format", "json", "opening-balance", "validate",
                "--file", input.toString());
        validate.success();
        require(validate.stdout.contains("\"difference\":\"0.00\""),
                "opening balance validation is not balanced");
        Result set = cli("--format", "json", "opening-balance", "set", "--file", input.toString());
        set.success();
        require(set.stdout.contains("\"written\":true"), "opening balance was not written");
        Result show = cli("--format", "json", "opening-balance", "show");
        show.success();
        require(show.stdout.contains("\"debitTotal\":\"100.00\""),
                "opening balance was not persisted in the isolated year");
    }

    private static void runReferenceDataFlow(Path temporary) throws Exception {
        Path customerInput = temporary.resolve("customer.json");
        Files.writeString(customerInput, """
                {
                  "number": "CLI-SMOKE-CUSTOMER",
                  "name": "CLI smoke customer",
                  "email": "cli-smoke@example.invalid",
                  "invoiceAddress": {
                    "address1": "Test street 1",
                    "postalCode": "123 45",
                    "city": "Test city"
                  }
                }
                """, StandardCharsets.UTF_8);
        Result customerValidation = cli("--format", "json", "customer", "validate",
                "--file", customerInput.toString());
        customerValidation.success();
        require(customerValidation.stdout.contains("\"valid\":true"),
                "customer validation did not succeed");
        Result customerDryRun = cli("--format", "json", "customer", "create", "--dry-run",
                "--file", customerInput.toString());
        customerDryRun.success();
        require(!customerDryRun.stdout.contains("\"created\":true"),
                "customer dry run unexpectedly created data");
        Result customerCreate = cli("--format", "json", "customer", "create",
                "--file", customerInput.toString());
        customerCreate.success();
        require(customerCreate.stdout.contains("\"created\":true"),
                "customer create lacks created=true");

        Result customers = cli("--format", "json", "customer", "list");
        customers.success();
        customers.jsonObject();
        require(customers.stdout.contains("\"number\":\"CLI-SMOKE-CUSTOMER\""),
                "created customer is absent from list");
        Result customer = cli("--format", "json", "customer", "show", "CLI-SMOKE-CUSTOMER");
        customer.success();
        require(customer.stdout.contains("\"name\":\"CLI smoke customer\""),
                "customer show returned the wrong customer");

        Result products = cli("--format", "json", "product", "list");
        products.success();
        products.jsonObject();
        if (!products.stdout.contains("\"products\":[]")) {
            String productNumber = firstString(products.stdout, "number");
            Result product = cli("--format", "json", "product", "show", productNumber);
            product.success();
            require(product.stdout.contains("\"number\":\"" + productNumber + "\""),
                    "product show returned the wrong product");
        }

        Result invoices = cli("--format", "json", "invoice", "list");
        invoices.success();
        invoices.jsonObject();
        if (!invoices.stdout.contains("\"invoices\":[]")) {
            int invoiceNumber = firstIntAfter(invoices.stdout, "invoices", "number");
            Result invoice = cli("--format", "json", "invoice", "show", Integer.toString(invoiceNumber));
            invoice.success();
            require(firstInt(invoice.stdout, "number") == invoiceNumber,
                    "invoice show returned the wrong invoice");
            require(invoice.stdout.contains("\"rows\":"), "invoice show lacks rows");
        }
    }

    private static void runProductFlow(Path temporary) throws Exception {
        Result accounts = cli("--format", "json", "account", "list");
        accounts.success();
        List<Integer> resultAccounts = accountNumbersByFlag(accounts.stdout, "balanceAccount", false);
        require(!resultAccounts.isEmpty(), "new year lacks result accounts");
        int salesAccount = resultAccounts.get(0);
        Path productInput = temporary.resolve("product.json");
        Files.writeString(productInput, """
                {
                  "number": "CLI-SMOKE-PRODUCT",
                  "description": "CLI smoke product",
                  "sellingPrice": "100.00",
                  "vatRate": "25",
                  "salesAccount": %d
                }
                """.formatted(salesAccount), StandardCharsets.UTF_8);
        cli("--format", "json", "product", "validate", "--file", productInput.toString()).success();
        Result dryRun = cli("--format", "json", "product", "create", "--dry-run",
                "--file", productInput.toString());
        dryRun.success();
        require(!dryRun.stdout.contains("\"created\":true"),
                "product dry run unexpectedly created data");
        Result create = cli("--format", "json", "product", "create",
                "--file", productInput.toString());
        create.success();
        require(create.stdout.contains("\"created\":true"), "product create lacks created=true");
        Result show = cli("--format", "json", "product", "show", "CLI-SMOKE-PRODUCT");
        show.success();
        require(show.stdout.contains("\"description\":\"CLI smoke product\""),
                "product show returned the wrong product");
    }

    private static void runSupplierFlow(Path temporary) throws Exception {
        Path input = temporary.resolve("supplier.json");
        Files.writeString(input, """
                {
                  "number": "CLI-SMOKE-SUPPLIER",
                  "name": "CLI smoke supplier",
                  "email": "supplier@example.invalid",
                  "address": {"city": "Test city"}
                }
                """, StandardCharsets.UTF_8);
        cli("--format", "json", "supplier", "validate", "--file", input.toString()).success();
        Result dryRun = cli("--format", "json", "supplier", "create", "--dry-run",
                "--file", input.toString());
        dryRun.success();
        require(!dryRun.stdout.contains("\"created\":true"),
                "supplier dry run unexpectedly created data");
        Result create = cli("--format", "json", "supplier", "create", "--file", input.toString());
        create.success();
        require(create.stdout.contains("\"created\":true"), "supplier create lacks created=true");
        Result list = cli("--format", "json", "supplier", "list");
        list.success();
        require(list.stdout.contains("\"number\":\"CLI-SMOKE-SUPPLIER\""),
                "created supplier is absent from list");
        Result show = cli("--format", "json", "supplier", "show", "CLI-SMOKE-SUPPLIER");
        show.success();
        require(show.stdout.contains("\"name\":\"CLI smoke supplier\""),
                "supplier show returned the wrong supplier");
    }

    private static void runSupplierInvoiceFlow(Path temporary) throws Exception {
        Result accounts=cli("--format","json","account","list");accounts.success();List<Integer> resultAccounts=accountNumbersByFlag(accounts.stdout,"balanceAccount",false);require(!resultAccounts.isEmpty(),"new year lacks purchase accounts");int account=resultAccounts.get(0);
        // The newest listed year can differ from the selected year after the rollover smoke.
        Result status = cli("--format", "json", "status");
        status.success();
        String date = firstString(status.stdout, "from");
        Path input=temporary.resolve("supplier-invoice.json");Files.writeString(input,"""
                {"supplierNumber":"CLI-SMOKE-SUPPLIER","date":"%s","vat":"0","rows":[{"description":"CLI smoke purchase","quantity":1,"unitPrice":"200.00","account":%d}]}
                """.formatted(date,account),StandardCharsets.UTF_8);
        cli("--format","json","supplier-invoice","validate","--file",input.toString()).success();
        Result dry=cli("--format","json","supplier-invoice","create","--dry-run","--file",input.toString());dry.success();int number=firstInt(dry.stdout,"number");
        Result create=cli("--format","json","supplier-invoice","create","--file",input.toString());create.success();require(firstInt(create.stdout,"number")==number,"supplier invoice number differs from dry run");
        cli("--format","json","supplier-invoice","show",Integer.toString(number)).success();
        Result preview=cli("--format","json","supplier-invoice","journal","--from",date,"--to",date);preview.success();require(preview.stdout.contains("\"committed\":false"),"supplier invoice journal preview committed");
        Result afterPreview=cli("--format","json","supplier-invoice","show",Integer.toString(number));afterPreview.success();require(afterPreview.stdout.contains("\"entered\":false"),"supplier invoice journal preview changed the invoice");
        Result commit=cli("--format","json","supplier-invoice","journal","--from",date,"--to",date,"--commit");commit.success();require(commit.stdout.contains("\"committed\":true"),"supplier invoice journal did not commit");
        Result shown=cli("--format","json","supplier-invoice","show",Integer.toString(number));shown.success();require(shown.stdout.contains("\"entered\":true"),"supplier invoice was not marked entered");
        Files.writeString(temporary.resolve("supplier-invoice-number.txt"),Integer.toString(number));
    }

    private static void runSupplierCreditInvoiceFlow(Path temporary) throws Exception {
        int invoice = Integer.parseInt(Files.readString(
                temporary.resolve("supplier-invoice-number.txt")));
        Result original = cli("--format", "json", "supplier-invoice", "show",
                Integer.toString(invoice));
        original.success();
        String date = firstString(original.stdout, "date");

        Path excessive = temporary.resolve("supplier-credit-excessive.json");
        Files.writeString(excessive, "{\"supplierInvoiceNumber\":" + invoice
                + ",\"date\":\"" + date + "\",\"amount\":\"999999.00\"}",
                StandardCharsets.UTF_8);
        Result rejected = cli("--format", "json", "supplier-credit-invoice", "create",
                "--file", excessive.toString());
        require(rejected.exitCode != 0, "excessive supplier credit unexpectedly succeeded");
        require(rejected.stderr.contains("\"code\":\"SUPPLIER_CREDIT_INVOICE_INVALID\""),
                "excessive supplier credit lacks stable error code");

        Path input = temporary.resolve("supplier-credit-invoice.json");
        Files.writeString(input, "{\"supplierInvoiceNumber\":" + invoice
                + ",\"date\":\"" + date + "\",\"amount\":\"50.00\"}",
                StandardCharsets.UTF_8);
        cli("--format", "json", "supplier-credit-invoice", "validate", "--file",
                input.toString()).success();
        Result beforeDryRun = cli("--format", "json", "supplier-credit-invoice", "list");
        beforeDryRun.success();
        Result dryRun = cli("--format", "json", "supplier-credit-invoice", "create",
                "--dry-run", "--file", input.toString());
        dryRun.success();
        int number = firstInt(dryRun.stdout, "number");
        Result afterDryRun = cli("--format", "json", "supplier-credit-invoice", "list");
        afterDryRun.success();
        require(Pattern.compile("\\\"number\\\"\\s*:").matcher(afterDryRun.stdout).results().count()
                        == Pattern.compile("\\\"number\\\"\\s*:").matcher(beforeDryRun.stdout).results().count(),
                "supplier credit dry run persisted data");
        Result create = cli("--format", "json", "supplier-credit-invoice", "create",
                "--file", input.toString());
        create.success();
        require(firstInt(create.stdout, "number") == number,
                "supplier credit number differs from dry run");
        Result show = cli("--format", "json", "supplier-credit-invoice", "show",
                Integer.toString(number));
        show.success();
        require(show.stdout.contains("\"creditingSupplierInvoiceNumber\":" + invoice),
                "supplier credit lacks original invoice reference");
        Result preview = cli("--format", "json", "supplier-credit-invoice", "journal",
                "--from", date, "--to", date);
        preview.success();
        require(preview.stdout.contains("\"committed\":false"),
                "supplier credit journal preview committed");
        Result afterPreview = cli("--format", "json", "supplier-credit-invoice", "show",
                Integer.toString(number));
        afterPreview.success();
        require(afterPreview.stdout.contains("\"entered\":false"),
                "supplier credit journal preview changed the invoice");
        Result commit = cli("--format", "json", "supplier-credit-invoice", "journal",
                "--from", date, "--to", date, "--commit");
        commit.success();
        require(commit.stdout.contains("\"committed\":true"),
                "supplier credit journal did not commit");
        Result afterCommit = cli("--format", "json", "supplier-credit-invoice", "show", Integer.toString(number));
        afterCommit.success();
        require(afterCommit.stdout.contains("\"entered\":true"), "supplier credit was not marked entered");
    }

    private static void runOutpaymentFlow(Path temporary) throws Exception {
        int invoice=Integer.parseInt(Files.readString(temporary.resolve("supplier-invoice-number.txt")));
        Result shown=cli("--format","json","supplier-invoice","show",Integer.toString(invoice));shown.success();String date=firstString(shown.stdout,"date");String balance=firstString(shown.stdout,"balance");
        Path input=temporary.resolve("outpayment.json");Files.writeString(input,"""
                {"date":"%s","text":"CLI smoke outpayment","rows":[{"invoiceNumber":%d,"amount":"%s"}]}
                """.formatted(date,invoice,balance),StandardCharsets.UTF_8);
        cli("--format","json","outpayment","validate","--file",input.toString()).success();Result dry=cli("--format","json","outpayment","create","--dry-run","--file",input.toString());dry.success();int number=firstInt(dry.stdout,"number");
        Result create=cli("--format","json","outpayment","create","--file",input.toString());create.success();require(firstInt(create.stdout,"number")==number,"outpayment number differs from dry run");
        cli("--format","json","outpayment","show",Integer.toString(number)).success();Result invoiceBeforePreview=cli("--format","json","supplier-invoice","show",Integer.toString(invoice));invoiceBeforePreview.success();String balanceBeforePreview=firstString(invoiceBeforePreview.stdout,"balance");
        Result preview=cli("--format","json","outpayment","journal","--from",date,"--to",date);preview.success();require(preview.stdout.contains("\"committed\":false"),"outpayment journal preview committed");
        Result invoiceAfterPreview=cli("--format","json","supplier-invoice","show",Integer.toString(invoice));invoiceAfterPreview.success();require(firstString(invoiceAfterPreview.stdout,"balance").equals(balanceBeforePreview),"outpayment preview changed supplier invoice balance");
        Result commit=cli("--format","json","outpayment","journal","--from",date,"--to",date,"--commit");commit.success();
        shown=cli("--format","json","supplier-invoice","show",Integer.toString(invoice));shown.success();require(shown.stdout.contains("\"balance\":\"0"),"supplier invoice balance is not zero");
    }

    private static void runInvoiceFlow(Path temporary) throws Exception {
        String productNumber = "CLI-SMOKE-PRODUCT";

        Result years = cli("--format", "json", "year", "list");
        years.success();
        String date = firstString(years.stdout, "from");

        Path invoiceInput = temporary.resolve("invoice.json");
        Files.writeString(invoiceInput, """
                {
                  "customerNumber": "CLI-SMOKE-CUSTOMER",
                  "date": "%s",
                  "rows": [
                    {"productNumber": "%s", "quantity": 2}
                  ]
                }
                """.formatted(date, productNumber), StandardCharsets.UTF_8);

        Result validation = cli("--format", "json", "invoice", "validate",
                "--file", invoiceInput.toString());
        validation.success();

        Path missingAccountInput = temporary.resolve("invoice-without-account.json");
        Files.writeString(missingAccountInput, """
                {
                  "customerNumber": "CLI-SMOKE-CUSTOMER",
                  "date": "%s",
                  "rows": [
                    {"description": "Missing account", "quantity": 1,
                     "unitPrice": "100.00", "vatRate": "25"}
                  ]
                }
                """.formatted(date), StandardCharsets.UTF_8);
        Result missingAccount = cli("--format", "json", "invoice", "create",
                "--file", missingAccountInput.toString());
        require(missingAccount.exitCode != 0,
                "invoice without a sales account unexpectedly succeeded");
        missingAccount.stderrJsonObject();
        require(missingAccount.stderr.contains("\"code\":\"INVOICE_INVALID\""),
                "invoice without a sales account lacks stable error code");
        require(missingAccount.stderr.contains("\"code\":\"INVOICE_ROW_ACCOUNT_REQUIRED\""),
                "invoice without a sales account lacks row validation issue");

        Result invoicesAfterFailure = cli("--format", "json", "invoice", "list");
        invoicesAfterFailure.success();
        require(invoicesAfterFailure.stdout.contains("\"invoices\":[]"),
                "rejected invoice was persisted");

        Result dryRun = cli("--format", "json", "invoice", "create", "--dry-run",
                "--file", invoiceInput.toString());
        dryRun.success();
        int expectedNumber = firstInt(dryRun.stdout, "number");
        require(!dryRun.stdout.contains("\"created\":true"),
                "invoice dry run unexpectedly created data");

        Result create = cli("--format", "json", "invoice", "create",
                "--file", invoiceInput.toString());
        create.success();
        require(firstInt(create.stdout, "number") == expectedNumber,
                "created invoice number differs from dry run");
        require(create.stdout.contains("\"created\":true"),
                "invoice create lacks created=true");

        Result list = cli("--format", "json", "invoice", "list");
        list.success();
        require(list.stdout.contains("\"number\":" + expectedNumber),
                "created invoice is absent from list");
        Result show = cli("--format", "json", "invoice", "show", Integer.toString(expectedNumber));
        show.success();
        require(show.stdout.contains("\"customerNumber\":\"CLI-SMOKE-CUSTOMER\""),
                "invoice show returned the wrong customer");

        Path pdf = temporary.resolve("invoice-" + expectedNumber + ".pdf");
        Result pdfResult = cli("--format", "json", "invoice", "pdf",
                Integer.toString(expectedNumber), "--output", pdf.toString());
        pdfResult.success();
        require(Files.size(pdf) > 1_000, "invoice PDF is unexpectedly small");
        byte[] signature = Files.readAllBytes(pdf);
        require(signature.length >= 5 && signature[0] == '%' && signature[1] == 'P'
                        && signature[2] == 'D' && signature[3] == 'F' && signature[4] == '-',
                "invoice output does not have a PDF signature");
        Result duplicate = cli("--format", "json", "invoice", "pdf",
                Integer.toString(expectedNumber), "--output", pdf.toString());
        require(duplicate.exitCode != 0, "invoice PDF unexpectedly overwrote an existing file");
        require(duplicate.stderr.contains("\"code\":\"OUTPUT_EXISTS\""),
                "duplicate PDF output lacks stable error code");

        Result journalPreview = cli("--format", "json", "invoice", "journal",
                "--from", date, "--to", date);
        journalPreview.success();
        require(journalPreview.stdout.contains("\"invoiceNumbers\":[" + expectedNumber + "]"),
                "invoice journal preview lacks the created invoice");
        require(journalPreview.stdout.contains("\"committed\":false"),
                "invoice journal preview unexpectedly committed");
        Result invoiceAfterPreview = cli("--format", "json", "invoice", "show",
                Integer.toString(expectedNumber));
        invoiceAfterPreview.success();
        require(invoiceAfterPreview.stdout.contains("\"entered\":false"),
                "invoice journal preview changed the invoice");

        Result journalCommit = cli("--format", "json", "invoice", "journal",
                "--from", date, "--to", date, "--commit");
        journalCommit.success();
        int voucherNumber = firstInt(journalCommit.stdout, "voucherNumber");
        require(journalCommit.stdout.contains("\"committed\":true"),
                "invoice journal commit lacks committed=true");
        Result bookedInvoice = cli("--format", "json", "invoice", "show",
                Integer.toString(expectedNumber));
        bookedInvoice.success();
        require(bookedInvoice.stdout.contains("\"entered\":true"),
                "journal did not mark invoice as entered");
        Result voucher = cli("--format", "json", "voucher", "show", Integer.toString(voucherNumber));
        voucher.success();
        require(voucher.stdout.contains("Fakturajournal"),
                "journal voucher was not persisted");
    }

    private static void runCreditInvoiceFlow(Path temporary) throws Exception {
        Result invoices = cli("--format", "json", "invoice", "list");
        invoices.success();
        int invoiceNumber = invoiceNumberForCustomer(invoices.stdout, "CLI-SMOKE-CUSTOMER");
        Result shown = cli("--format", "json", "invoice", "show", Integer.toString(invoiceNumber));
        shown.success();
        String date = firstString(shown.stdout, "date");
        Path excessive = temporary.resolve("credit-invoice-excessive.json");
        Files.writeString(excessive, "{\"invoiceNumber\":" + invoiceNumber + ",\"date\":\""
                + date + "\",\"amount\":\"999999.00\"}", StandardCharsets.UTF_8);
        Result excessiveCredit = cli("--format", "json", "credit-invoice", "create", "--file",
                excessive.toString());
        require(excessiveCredit.exitCode != 0, "excessive credit unexpectedly succeeded");
        excessiveCredit.stderrJsonObject();
        require(excessiveCredit.stderr.contains("\"code\":\"CREDIT_INVOICE_INVALID\""),
                "excessive credit lacks stable error code");
        Result creditsAfterFailure = cli("--format", "json", "credit-invoice", "list");
        creditsAfterFailure.success();
        require(creditsAfterFailure.stdout.contains("\"creditInvoices\":[]"),
                "rejected credit invoice was persisted");

        Path input = temporary.resolve("credit-invoice.json");
        Files.writeString(input, "{\"invoiceNumber\":" + invoiceNumber + ",\"date\":\"" + date
                + "\",\"amount\":\"50.00\"}", StandardCharsets.UTF_8);
        cli("--format", "json", "credit-invoice", "validate", "--file", input.toString()).success();
        Result dry = cli("--format", "json", "credit-invoice", "create", "--dry-run",
                "--file", input.toString());
        dry.success();
        require(dry.stdout.contains("\"created\":false"), "credit invoice dry run created data");
        Result creditsAfterDryRun = cli("--format", "json", "credit-invoice", "list");
        creditsAfterDryRun.success();
        require(creditsAfterDryRun.stdout.contains("\"creditInvoices\":[]"),
                "credit invoice dry run persisted data");
        int number = firstInt(dry.stdout, "number");
        Result create = cli("--format", "json", "credit-invoice", "create", "--file",
                input.toString());
        create.success();
        require(firstInt(create.stdout, "number") == number,
                "credit invoice number differs from dry run");
        Result show = cli("--format", "json", "credit-invoice", "show", Integer.toString(number));
        show.success();
        require(show.stdout.contains("\"creditingInvoiceNumber\":" + invoiceNumber),
                "credit invoice lacks original invoice reference");
        Result preview = cli("--format", "json", "credit-invoice", "journal", "--from", date,
                "--to", date);
        preview.success();
        require(preview.stdout.contains("\"committed\":false"),
                "credit invoice journal preview committed");
        Result creditAfterPreview = cli("--format", "json", "credit-invoice", "show",
                Integer.toString(number));
        creditAfterPreview.success();
        require(creditAfterPreview.stdout.contains("\"entered\":false"),
                "credit invoice journal preview changed the credit invoice");
        Result commit = cli("--format", "json", "credit-invoice", "journal", "--from", date,
                "--to", date, "--commit");
        commit.success();
        require(commit.stdout.contains("\"committed\":true"),
                "credit invoice journal did not commit");
    }

    private static void runInpaymentFlow(Path temporary) throws Exception {
        Result invoices = cli("--format", "json", "invoice", "list");
        invoices.success();
        int invoiceNumber = invoiceNumberForCustomer(invoices.stdout, "CLI-SMOKE-CUSTOMER");
        Result invoice = cli("--format", "json", "invoice", "show", Integer.toString(invoiceNumber));
        invoice.success();
        String date = firstString(invoice.stdout, "date");
        String balance = firstString(invoice.stdout, "balance");
        Path input = temporary.resolve("inpayment.json");
        Files.writeString(input, """
                {
                  "date": "%s",
                  "text": "CLI smoke inpayment",
                  "rows": [{"invoiceNumber": %d, "amount": "%s"}]
                }
                """.formatted(date, invoiceNumber, balance), StandardCharsets.UTF_8);
        cli("--format", "json", "inpayment", "validate", "--file", input.toString()).success();
        Result dryRun = cli("--format", "json", "inpayment", "create", "--dry-run",
                "--file", input.toString());
        dryRun.success();
        int expectedNumber = firstInt(dryRun.stdout, "number");
        Result create = cli("--format", "json", "inpayment", "create", "--file", input.toString());
        create.success();
        require(firstInt(create.stdout, "number") == expectedNumber,
                "created inpayment number differs from dry run");
        cli("--format", "json", "inpayment", "show", Integer.toString(expectedNumber)).success();
        Result invoiceBeforePreview = cli("--format", "json", "invoice", "show",
                Integer.toString(invoiceNumber));
        invoiceBeforePreview.success();
        String balanceBeforePreview = firstString(invoiceBeforePreview.stdout, "balance");
        Result preview = cli("--format", "json", "inpayment", "journal",
                "--from", date, "--to", date);
        preview.success();
        require(preview.stdout.contains("\"committed\":false"),
                "inpayment journal preview unexpectedly committed");
        Result invoiceAfterPreview = cli("--format", "json", "invoice", "show",
                Integer.toString(invoiceNumber));
        invoiceAfterPreview.success();
        require(firstString(invoiceAfterPreview.stdout, "balance").equals(balanceBeforePreview),
                "inpayment preview changed invoice balance");
        Result commit = cli("--format", "json", "inpayment", "journal",
                "--from", date, "--to", date, "--commit");
        commit.success();
        require(commit.stdout.contains("\"committed\":true"),
                "inpayment journal did not commit");
        Result paidInvoice = cli("--format", "json", "invoice", "show", Integer.toString(invoiceNumber));
        paidInvoice.success();
        require(paidInvoice.stdout.contains("\"balance\":\"0"),
                "paid invoice balance is not zero");
        Path duplicateCredit = temporary.resolve("credit-paid-invoice.json");
        Files.writeString(duplicateCredit, "{\"invoiceNumber\":" + invoiceNumber
                + ",\"date\":\"" + date + "\",\"amount\":\"1.00\"}",
                StandardCharsets.UTF_8);
        Result rejectedCredit = cli("--format", "json", "credit-invoice", "create", "--file",
                duplicateCredit.toString());
        require(rejectedCredit.exitCode != 0, "credit of a settled invoice unexpectedly succeeded");
        require(rejectedCredit.stderr.contains("\"code\":\"CREDIT_INVOICE_INVALID\""),
                "credit of a settled invoice lacks stable error code");
    }

    private static void runVatFlow(Path temporary) throws Exception {
        Result years=cli("--format","json","year","list");years.success();String from=firstString(years.stdout,"from");String to=firstString(years.stdout,"to");
        int companyId = Integer.parseInt(Files.readString(temporary.resolve("created-company.txt")));
        int yearId = Integer.parseInt(Files.readString(temporary.resolve("created-year.txt")));
        Result report=cli("vat","report","--company-id="+companyId,"--year-id="+yearId,"--format=json");report.success();require(report.stdout.contains("\"boxes\":"),"VAT report lacks boxes");require(report.stdout.contains("\"from\":\""+from+"\""),"VAT report does not default from to accounting year");require(report.stdout.contains("\"to\":\""+to+"\""),"VAT report does not default to accounting year");
        Result explicitReport=cli("--format","json","vat","report","--from",from,"--to",to);explicitReport.success();require(explicitReport.stdout.contains("\"boxes\":"),"explicit VAT report lacks boxes");
        Result vouchersBefore=cli("--format","json","voucher","list");vouchersBefore.success();
        Result preview=cli("--format","json","vat","settle","--from",from,"--to",to);preview.success();require(preview.stdout.contains("\"committed\":false"),"VAT preview committed");
        Result vouchersAfter=cli("--format","json","voucher","list");vouchersAfter.success();require(vouchersAfter.stdout.equals(vouchersBefore.stdout),"VAT settlement preview changed vouchers");
        Result commit=cli("--format","json","vat","settle","--from",from,"--to",to,"--commit");commit.success();require(commit.stdout.contains("\"committed\":true"),"VAT settlement did not commit");int voucher=firstInt(commit.stdout,"voucherNumber");cli("--format","json","voucher","show",Integer.toString(voucher)).success();
    }

    private static void runVoucherFlow(Path temporary) throws Exception {
        Result years = cli("--format", "json", "year", "list");
        years.success();
        String date = firstString(years.stdout, "from");

        Result accounts = cli("--format", "json", "account", "list");
        accounts.success();
        List<Integer> numbers = allInts(accounts.stdout, "number");
        require(numbers.size() >= 2, "account list returned fewer than two accounts");

        Path voucher = temporary.resolve("voucher.json");
        String description = "Pipeline CLI smoke test";
        Files.writeString(voucher, """
                {
                  "schemaVersion": 1,
                  "date": "%s",
                  "description": "%s",
                  "rows": [
                    {"account": %d, "debit": "12.34"},
                    {"account": %d, "credit": "12.34"}
                  ]
                }
                """.formatted(date, description, numbers.get(0), numbers.get(1)), StandardCharsets.UTF_8);

        Result validate = cli("--format", "json", "voucher", "validate", "--file", voucher.toString());
        validate.success();
        require(validate.stdout.contains("\"valid\":true"), "voucher validation did not succeed");

        Result dryRun = cli("--format", "json", "voucher", "create", "--dry-run",
                "--file", voucher.toString());
        dryRun.success();
        int expectedNumber = firstInt(dryRun.stdout, "number");
        require(!dryRun.stdout.contains("\"created\":true"), "dry run unexpectedly created a voucher");
        Result vouchersAfterDryRun = cli("--format", "json", "voucher", "list");
        vouchersAfterDryRun.success();
        require(!vouchersAfterDryRun.stdout.contains("\"description\":\"" + description + "\""),
                "voucher dry run persisted data");

        Result create = cli("--format", "json", "voucher", "create", "--file", voucher.toString());
        create.success();
        require(firstInt(create.stdout, "number") == expectedNumber, "created number differs from dry run");
        require(create.stdout.contains("\"created\":true"), "create output lacks created=true");

        Result list = cli("--format", "json", "voucher", "list");
        list.success();
        require(list.stdout.contains("\"description\":\"" + description + "\""),
                "created voucher is absent from list");

        Result show = cli("--format", "json", "voucher", "show", Integer.toString(expectedNumber));
        show.success();
        require(show.stdout.contains("\"description\":\"" + description + "\""),
                "show returned the wrong voucher");
        require(count(show.stdout, "\"account\":") == 2, "show did not return two posting rows");
    }

    private static void runFinancialReportFlow() throws Exception {
        Result years = cli("--format", "json", "year", "list");
        years.success();
        String from = firstString(years.stdout, "from");
        String to = firstString(years.stdout, "to");

        Result trial = cli("--format", "json", "trial-balance");
        trial.success();
        require(trial.stdout.contains("\"from\":\"" + from + "\""),
                "trial balance does not default from to accounting year");
        require(trial.stdout.contains("\"to\":\"" + to + "\""),
                "trial balance does not default to accounting year");
        require(new java.math.BigDecimal(firstString(trial.stdout, "difference")).signum() == 0,
                "trial balance debit and credit differ");
        require(trial.stdout.contains("\"rows\":["), "trial balance lacks rows");

        Result balance = cli("--format", "json", "balance-sheet");
        balance.success();
        require(balance.stdout.contains("\"date\":\"" + to + "\""),
                "balance sheet does not default to accounting-year end");
        require(new java.math.BigDecimal(firstString(balance.stdout, "difference")).signum() == 0,
                "balance sheet does not balance");
        require(balance.stdout.contains("\"currentResult\":"),
                "balance sheet lacks current result");

        Result income = cli("--format", "json", "income-statement");
        income.success();
        require(income.stdout.contains("\"from\":\"" + from + "\""),
                "income statement does not default from to accounting year");
        require(income.stdout.contains("\"to\":\"" + to + "\""),
                "income statement does not default to accounting year");
        require(income.stdout.contains("\"result\":"), "income statement lacks result");

        Result accounts = cli("--format", "json", "account", "list");
        accounts.success();
        int account = firstInt(accounts.stdout, "number");
        Result ledger = cli("--format", "json", "general-ledger", "--account",
                Integer.toString(account));
        ledger.success();
        require(ledger.stdout.contains("\"from\":\"" + from + "\""),
                "general ledger does not default from to accounting year");
        require(ledger.stdout.contains("\"to\":\"" + to + "\""),
                "general ledger does not default to accounting year");
        require(ledger.stdout.contains("\"opening\":"), "general ledger lacks opening balance");
        require(ledger.stdout.contains("\"closing\":"), "general ledger lacks closing balance");
        Result accountBalance = cli("--format", "json", "account", "balance",
                Integer.toString(account));
        accountBalance.success();
        require(accountBalance.stdout.contains("\"date\":\"" + to + "\""),
                "account balance does not default to accounting-year end");
        require(accountBalance.stdout.contains("\"balance\":"), "account balance lacks balance");

        Result incomplete = cli("--format", "json", "income-statement", "--from", from);
        require(incomplete.exitCode != 0, "incomplete report period unexpectedly succeeded");
        require(incomplete.stderr.contains("REPORT_INVALID"),
                "incomplete report period lacks stable error code");
    }

    private static void runNextYearFlow(Path temporary) throws Exception {
        int companyId = Integer.parseInt(Files.readString(temporary.resolve("created-company.txt")));
        int fromYearId = Integer.parseInt(Files.readString(temporary.resolve("created-year.txt")));
        int planId = Integer.parseInt(Files.readString(temporary.resolve("account-plan.txt")));
        Path year = temporary.resolve("year-2027.json");
        Files.writeString(year, "{\"from\":\"2027-01-01\",\"to\":\"2027-12-31\",\"accountPlanId\":"
                + planId + "}", StandardCharsets.UTF_8);
        Result created = cli("--company-id", Integer.toString(companyId), "--format", "json",
                "year", "create", "--file", year.toString());
        created.success();
        int toYearId = firstInt(created.stdout, "id");

        cli("--company-id", Integer.toString(companyId),
                "year", "use", Integer.toString(toYearId)).success();
        Result status = cli("--format", "json", "status");
        status.success();
        require(status.stdout.contains("\"yearId\":" + toYearId),
                "next accounting year was not selected");

        Result preview = cli("--format", "json", "opening-balance", "carry-forward",
                "--from-year-id", Integer.toString(fromYearId));
        preview.success();
        require(preview.stdout.contains("\"committed\":false"),
                "carry-forward preview unexpectedly committed");
        require(!preview.stdout.contains("\"balances\":[]"),
                "carry-forward preview contains no balances");
        Result beforeCommit = cli("--format", "json", "opening-balance", "show");
        beforeCommit.success();
        require(beforeCommit.stdout.contains("\"balances\":[]"),
                "carry-forward preview changed opening balances");
        Result commit = cli("--format", "json", "opening-balance", "carry-forward",
                "--from-year-id", Integer.toString(fromYearId), "--commit");
        commit.success();
        require(commit.stdout.contains("\"committed\":true"), "carry-forward did not commit");
        Result show = cli("--format", "json", "opening-balance", "show");
        show.success();
        require(new java.math.BigDecimal(firstString(show.stdout, "difference")).signum() == 0,
                "2027 opening balance is not balanced: " + show.stdout);
        require(!show.stdout.contains("\"balances\":[]"),
                "2027 opening balance was not persisted");
    }

    private static void runSieExportFlow(Path temporary) throws Exception {
        int companyId = Integer.parseInt(Files.readString(temporary.resolve("created-company.txt")));
        int yearId = Integer.parseInt(Files.readString(temporary.resolve("created-year.txt")));
        cli("company", "use", Integer.toString(companyId)).success();
        cli("year", "use", Integer.toString(yearId)).success();
        Path output = temporary.resolve("company-2026.se");
        Result export = cli("--format", "json", "sie", "export", "--output", output.toString());
        export.success();
        require(Files.size(output) > 100, "SIE export is unexpectedly small");
        String content = Files.readString(output, java.nio.charset.Charset.forName("IBM-437"));
        require(content.contains("#SIETYP 4"), "SIE export lacks type declaration");
        require(content.contains("#FNAMN"), "SIE export lacks company name");
        require(content.contains("#RAR"), "SIE export lacks accounting year");
        Result duplicate = cli("--format", "json", "sie", "export", "--output", output.toString());
        require(duplicate.exitCode != 0, "SIE export unexpectedly overwrote an existing file");
        require(duplicate.stderr.contains("\"code\":\"OUTPUT_EXISTS\""),
                "duplicate SIE output lacks stable error code");
    }

    private static void runSieImportFlow(Path temporary) throws Exception {
        Path source = temporary.resolve("company-2026.se");
        Path imported = temporary.resolve("company-2026-import.se");
        byte[] content = Files.readAllBytes(source);
        Files.write(imported, content);

        Result preview = cli("--format", "json", "sie", "import", "--file", imported.toString(),
                "--vouchers-only");
        preview.success();
        require(preview.stdout.contains("\"committed\":false"),
                "SIE import preview unexpectedly committed");
        require(preview.stdout.contains("\"type\":\"4\""), "SIE import preview lacks type");
        require(preview.stdout.contains("\"vouchers\":"), "SIE import preview lacks voucher count");
        require(preview.stdout.contains("\"sourceMarkedImported\":false"),
                "fresh SIE source is unexpectedly marked imported");
        require(preview.stdout.contains("\"previouslyImported\":false"),
                "fresh SIE content unexpectedly exists in import history");
        require(preview.stdout.contains("\"sha256\":"), "SIE import preview lacks SHA-256");
        Result historyBeforeCommit = cli("--format", "json", "sie", "import", "--file",
                imported.toString(), "--vouchers-only");
        historyBeforeCommit.success();
        require(historyBeforeCommit.stdout.contains("\"previouslyImported\":false"),
                "SIE preview wrote import history");

        Result commit = cli("--format", "json", "sie", "import", "--file", imported.toString(),
                "--vouchers-only", "--commit");
        commit.success();
        require(commit.stdout.contains("\"committed\":true"), "SIE import did not commit");
        require(java.util.Arrays.equals(content, Files.readAllBytes(imported)),
                "committed SIE import modified the source file");
        Result importedPreview = cli("--format", "json", "sie", "import", "--file",
                imported.toString(), "--vouchers-only", "--allow-already-imported");
        importedPreview.success();
        require(importedPreview.stdout.contains("\"previouslyImported\":true"),
                "committed SIE content is absent from import history");
        Result repeated = cli("--format", "json", "sie", "import", "--file", imported.toString(),
                "--vouchers-only", "--commit");
        require(repeated.exitCode != 0, "already imported SIE file unexpectedly succeeded");
        require(repeated.stderr.contains("\"code\":\"SIE_ALREADY_IMPORTED\""),
                "already imported SIE file lacks stable error code");
    }

    private static void runBackupFlow(Path temporary) throws Exception {
        Path output = temporary.resolve("bokfri-backup.zip");
        Result create = cli("--format", "json", "backup", "create", "--output", output.toString());
        create.success();
        require(Files.size(output) > 1_000, "backup archive is unexpectedly small");
        Result verify = cli("--format", "json", "backup", "verify", "--file", output.toString());
        verify.success();
        require(verify.stdout.contains("\"valid\":true"), "backup verification did not succeed");
        require(verify.stdout.contains("JFSDB.properties"), "backup lacks database properties");
        require(verify.stdout.contains("JFSDB.script"), "backup lacks database script");
        require(verify.stdout.contains("backup.info"), "backup lacks metadata");
        Result list = cli("--format", "json", "backup", "list");
        list.success();
        require(list.stdout.contains(output.toAbsolutePath().toString().replace("\\", "\\\\")),
                "created backup is absent from backup list");
        Result duplicate = cli("--format", "json", "backup", "create", "--output", output.toString());
        require(duplicate.exitCode != 0, "backup unexpectedly overwrote an existing file");
        require(duplicate.stderr.contains("\"code\":\"OUTPUT_EXISTS\""),
                "duplicate backup output lacks stable error code");

        Path restored = temporary.resolve("restored-data");
        Result preview = cli("--format", "json", "backup", "restore", "--file",
                output.toString(), "--target-data-dir", restored.toString());
        preview.success();
        require(preview.stdout.contains("\"committed\":false"),
                "backup restore preview unexpectedly committed");
        require(!Files.exists(restored), "backup restore preview created the target directory");

        Result restore = cli("--format", "json", "backup", "restore", "--file",
                output.toString(), "--target-data-dir", restored.toString(), "--commit");
        restore.success();
        require(restore.stdout.contains("\"committed\":true"), "backup restore did not commit");
        require(Files.isRegularFile(restored.resolve("db/JFSDB.properties")),
                "restored database lacks properties");
        require(Files.isRegularFile(restored.resolve("db/JFSDB.script")),
                "restored database lacks script");
        Result restoredCompanies = cli("--data-dir", restored.toString(), "--format", "json",
                "company", "list");
        restoredCompanies.success();
        require(restoredCompanies.stdout.contains("CLI isolated full-year company"),
                "restored database cannot be read through the CLI");

        Result protectedRestore = cli("--format", "json", "backup", "restore", "--file",
                output.toString(), "--target-data-dir", restored.toString(), "--commit");
        require(protectedRestore.exitCode != 0,
                "backup restore unexpectedly replaced an existing database");
        require(protectedRestore.stderr.contains(
                        "\"code\":\"BACKUP_RESTORE_TARGET_EXISTS\""),
                "protected restore lacks stable error code");

        Result overwriteRestore = cli("--format", "json", "backup", "restore", "--file",
                output.toString(), "--target-data-dir", restored.toString(), "--overwrite",
                "--commit");
        overwriteRestore.success();
        require(overwriteRestore.stdout.contains("\"replacesExistingDatabase\":true"),
                "overwrite restore did not report replacement");
    }

    private static void runErrorFlow(Path temporary) throws Exception {
        Result missingCompany = cli("--company-id", "2147483647",
                "--format", "json", "year", "list");
        require(missingCompany.exitCode != 0, "missing company unexpectedly succeeded");
        missingCompany.stderrJsonObject();
        require(missingCompany.stderr.contains("\"code\":\"COMPANY_NOT_FOUND\""),
                "missing company lacks stable error code");

        int companyId = Integer.parseInt(Files.readString(temporary.resolve("created-company.txt")));
        Result missingYear = cli("--company-id",
                Integer.toString(companyId), "--year-id", "2147483647", "--format", "json",
                "account", "list");
        require(missingYear.exitCode != 0, "missing accounting year unexpectedly succeeded");
        missingYear.stderrJsonObject();
        require(missingYear.stderr.contains("\"code\":\"YEAR_NOT_FOUND\""),
                "missing accounting year lacks stable error code");

        Result reportOutsideYear = cli("--format", "json", "balance-sheet", "--date", "2000-01-01");
        require(reportOutsideYear.exitCode != 0, "out-of-year report unexpectedly succeeded");
        reportOutsideYear.stderrJsonObject();
        require(reportOutsideYear.stderr.contains("\"code\":\"REPORT_INVALID\""),
                "out-of-year report lacks stable error code");

        Result accounts = cli("--format", "json", "account", "list");
        accounts.success();
        int account = firstInt(accounts.stdout, "number");
        Result years = cli("--format", "json", "year", "list");
        years.success();
        String date = firstString(years.stdout, "from");
        Path unbalanced = temporary.resolve("unbalanced-voucher.json");
        Files.writeString(unbalanced, "{\"date\":\"" + date
                + "\",\"description\":\"Unbalanced\",\"rows\":[{\"account\":"
                + account + ",\"debit\":\"10.00\"}]}", StandardCharsets.UTF_8);
        Result unbalancedResult = cli("--format", "json", "voucher", "create", "--file",
                unbalanced.toString());
        require(unbalancedResult.exitCode != 0, "unbalanced voucher unexpectedly succeeded");
        unbalancedResult.stderrJsonObject();
        require(unbalancedResult.stderr.contains("\"code\":\"VOUCHER_INVALID\""),
                "unbalanced voucher lacks stable top-level error code");
        require(unbalancedResult.stderr.contains("\"code\":\"VOUCHER_NOT_BALANCED\""),
                "unbalanced voucher lacks balance validation issue");
        Result vouchersAfterFailure = cli("--format", "json", "voucher", "list");
        vouchersAfterFailure.success();
        require(!vouchersAfterFailure.stdout.contains("\"description\":\"Unbalanced\""),
                "rejected unbalanced voucher was persisted");

        Path invalid = temporary.resolve("invalid-voucher.json");
        Files.writeString(invalid, """
                {"schemaVersion":1,"date":"2000-01-01","description":"Invalid","rows":[]}
                """, StandardCharsets.UTF_8);
        Result validation = cli("--format", "json", "voucher", "validate", "--file", invalid.toString());
        require(validation.exitCode != 0, "invalid voucher unexpectedly succeeded");
        validation.stderrJsonObject();
        require(validation.stderr.contains("\"code\":\"INPUT_INVALID\""),
                "structurally invalid voucher lacks stable error code");

        Result missing = cli("--format", "json", "voucher", "show", "2147483647");
        require(missing.exitCode != 0, "missing voucher unexpectedly succeeded");
        missing.stderrJsonObject();
        require(missing.stderr.contains("\"code\":\"VOUCHER_NOT_FOUND\""),
                "missing voucher lacks stable error code");
    }

    private static String javaExecutable() {
        return Path.of(System.getProperty("java.home"), "bin", executable("java")).toString();
    }

    private static Path trainCache(Path temporary) throws Exception {
        // Exercise database and PDF startup on a separate demo, leaving the smoke test's data empty.
        Path training = Files.createDirectory(temporary.resolve("training"));
        Path cache = training.resolve("cli.aot");
        Process process = new ProcessBuilder(javaExecutable(), "-XX:AOTCacheOutput=" + cache,
                "-jar", launcher.toString(), "--config", training.resolve("database.config").toString(),
                "--data-dir", Files.createDirectory(training.resolve("data")).toString(),
                "--company-id", "0", "--year-id", "1", "--format", "json", "balance-sheet",
                "--output", training.resolve("report.pdf").toString()).inheritIO().start();
        require(process.waitFor() == 0 && Files.isRegularFile(cache) && Files.size(cache) > 0,
                "CLI AOT cache training failed");
        return cache;
    }

    private static Result cli(String... arguments) throws Exception {
        List<String> command = new ArrayList<>();
        if (jarLauncher) {
            command.add(javaExecutable());
            if (aotCache != null) {
                command.add("-XX:TieredStopAtLevel=1");
                command.add("-XX:AOTMode=on");
                command.add("-XX:AOTCache=" + aotCache);
            }
            command.add("-jar");
        }
        command.add(launcher.toString());
        if (!jarLauncher && Boolean.getBoolean("bokfri.native")) {
            command.add("-Djava.home=" + launcher.getParent());
        }
        int argumentStart = command.size();
        command.add("--config");
        command.add(config.toString());
        boolean overridesDataDirectory = java.util.Arrays.stream(arguments)
                .anyMatch(argument -> argument.equals("--data-dir") || argument.startsWith("--data-dir="));
        if (!overridesDataDirectory) {
            command.add("--data-dir");
            command.add(data.toString());
        }
        command.addAll(List.of(arguments));
        // Training only. Verification still launches a fresh executable for every command.
        if (jarLauncher && Boolean.getBoolean("bokfri.traceInProcess")) {
            var out = new java.io.StringWriter();
            var err = new java.io.StringWriter();
            int code = (int) Class.forName("org.fribok.bookkeeping.cli.BokfriCli")
                    .getMethod("execute", String[].class, java.io.PrintWriter.class, java.io.PrintWriter.class)
                    .invoke(null, command.subList(argumentStart, command.size()).toArray(String[]::new),
                            new java.io.PrintWriter(out, true), new java.io.PrintWriter(err, true));
            Result traced = new Result(code, out.toString().trim(), err.toString().trim(), command);
            return traced;
        }
        Process process = new ProcessBuilder(command).start();
        String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        int exitCode = process.waitFor();
        return new Result(exitCode, stdout, stderr, command);
    }

    private static String executable(String name) {
        return System.getProperty("os.name").startsWith("Windows") ? name + ".exe" : name;
    }

    private static int firstInt(String json, String key) {
        Matcher matcher = Pattern.compile("\\\"" + key + "\\\"\\s*:\\s*(\\d+)").matcher(json);
        require(matcher.find(), "JSON lacks numeric key " + key + ": " + json);
        return Integer.parseInt(matcher.group(1));
    }

    private static List<Integer> accountNumbersByFlag(String json, String flag, boolean value) {
        Matcher matcher = Pattern.compile("\\{\\\"number\\\":(\\d+).*?\\\"" + flag
                + "\\\":" + value).matcher(json);
        List<Integer> numbers = new ArrayList<>();
        while (matcher.find()) numbers.add(Integer.parseInt(matcher.group(1)));
        return numbers;
    }

    private static int supplierInvoiceNumberForSupplier(String json, String supplierNumber) {
        Matcher matcher = Pattern.compile("\\{\\\"number\\\":(\\d+).*?\\\"supplierNumber\\\":\\\""
                + Pattern.quote(supplierNumber) + "\\\"").matcher(json);
        require(matcher.find(), "Supplier invoice list lacks supplier " + supplierNumber);
        return Integer.parseInt(matcher.group(1));
    }

    private static int invoiceNumberForCustomer(String json, String customerNumber) {
        Matcher matcher = Pattern.compile("\\{\\\"number\\\":(\\d+).*?\\\"customerNumber\\\":\\\""
                + Pattern.quote(customerNumber) + "\\\"").matcher(json);
        require(matcher.find(), "Invoice list lacks customer " + customerNumber);
        return Integer.parseInt(matcher.group(1));
    }

    private static int firstIntAfter(String json, String section, String key) {
        int sectionStart = json.indexOf("\"" + section + "\"");
        require(sectionStart >= 0, "JSON lacks section " + section);
        return firstInt(json.substring(sectionStart), key);
    }

    private static List<Integer> allInts(String json, String key) {
        Matcher matcher = Pattern.compile("\\\"" + key + "\\\"\\s*:\\s*(\\d+)").matcher(json);
        List<Integer> values = new ArrayList<>();
        while (matcher.find()) {
            values.add(Integer.parseInt(matcher.group(1)));
        }
        return values;
    }

    private static String firstString(String json, String key) {
        Matcher matcher = Pattern.compile("\\\"" + key + "\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").matcher(json);
        require(matcher.find(), "JSON lacks string key " + key + ": " + json);
        return matcher.group(1);
    }

    private static int count(String value, String fragment) {
        int count = 0;
        for (int start = 0; (start = value.indexOf(fragment, start)) >= 0; start += fragment.length()) {
            count++;
        }
        return count;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void deleteRecursively(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return;
        }
        try (var paths = Files.walk(directory)) {
            paths.sorted((left, right) -> right.compareTo(left)).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException exception) {
                    throw new RuntimeException(exception);
                }
            });
        }
    }

    private record Result(int exitCode, String stdout, String stderr, List<String> command) {
        void success() {
            require(exitCode == 0, "Command failed (" + exitCode + "): " + command
                    + "\nstdout: " + stdout + "\nstderr: " + stderr);
        }

        void jsonObject() {
            require(stdout.startsWith("{") && stdout.endsWith("}"),
                    "stdout is not a clean JSON object: " + stdout);
        }

        void stderrJsonObject() {
            String lastLine = stderr.lines().reduce((first, second) -> second).orElse("");
            require(lastLine.startsWith("{") && lastLine.endsWith("}"),
                    "stderr does not end in a JSON error: " + stderr);
        }
    }
}
