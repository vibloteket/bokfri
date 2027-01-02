package org.fribok.bookkeeping.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.fribok.bookkeeping.DatabaseFixtures;
import org.fribok.bookkeeping.service.spreadsheet.AccountPlanSpreadsheetService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import org.fribok.bookkeeping.service.sie.SieImportService;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.data.SSNewResultUnit;
import se.swedsoft.bookkeeping.data.SSMonth;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.importexport.sie.util.SIEFile;
import java.sql.DriverManager;
import java.time.LocalDate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests for the headless CLI and context configuration. */
class BokfriCliTest {
    @TempDir
    Path temporaryDirectory;

    @TempDir static Path demoTemplate;

    @BeforeAll
    static void prepareDemo() throws Exception {
        DatabaseFixtures.prepareDemo(demoTemplate);
    }

    @Test
    void companyAndYearUseShareTheGraphicalInterfaceSelection() throws Exception {
        Path config = temporaryDirectory.resolve("database.config");
        Path data = temporaryDirectory.resolve("data");
        Result companies = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout()).path("years").get(0).path("id").asInt();

        Result companyUse = execute("--config", config.toString(), "--data-dir", data.toString(),
                "company", "use", Integer.toString(companyId));
        Result yearUse = execute("--config", config.toString(), "--data-dir", data.toString(),
                "year", "use", Integer.toString(yearId));
        Result status = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "status");

        assertThat(companyUse.exitCode()).isZero();
        assertThat(yearUse.exitCode()).isZero();
        JsonNode statusJson = new ObjectMapper().readTree(status.stdout());
        assertThat(statusJson.at("/selection/company/id").asInt()).isEqualTo(companyId);
        assertThat(statusJson.at("/selection/year/id").asInt()).isEqualTo(yearId);
        assertThat(statusJson.path("status").asText()).isEqualTo("ready");
        assertThat(statusJson.at("/paths/cliLog").asText())
                .isEqualTo(data.resolve("logs/bokfri-cli.log").toAbsolutePath().normalize().toString());
        assertThat(Files.readString(config)).contains("company=\"" + companyId + "\"")
                .contains("year=\"" + yearId + "\"")
                .contains("yearid=\"" + yearId + "\"");
    }

    @Test
    void selectingCompanyRestoresItsLastAccountingYear() throws Exception {
        Path config = temporaryDirectory.resolve("database.config");
        Path data = temporaryDirectory.resolve("data");
        Result companies = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout()).path("years").get(0).path("id").asInt();
        execute("--config", config.toString(), "--data-dir", data.toString(),
                "company", "use", Integer.toString(companyId));
        execute("--config", config.toString(), "--data-dir", data.toString(),
                "year", "use", Integer.toString(yearId));

        Result selected = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "use", Integer.toString(companyId));

        assertThat(selected.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(selected.stdout()).path("yearId").asInt()).isEqualTo(yearId);
    }

    @Test
    void commandLineOverridesDoNotChangeSharedSelection() throws Exception {
        Path config = temporaryDirectory.resolve("database.config");
        Path data = temporaryDirectory.resolve("data");
        Result companies = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        execute("--config", config.toString(), "--data-dir", data.toString(),
                "company", "use", Integer.toString(companyId));
        String before = Files.readString(config);

        Result status = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--year-id", "999",
                "--format", "json", "status");

        assertThat(status.exitCode()).isEqualTo(1);
        JsonNode statusJson = new ObjectMapper().readTree(status.stdout());
        assertThat(statusJson.at("/selection/yearId").asInt()).isEqualTo(999);
        assertThat(statusJson.path("status").asText()).isEqualTo("broken");
        assertThat(statusJson.path("problem").asText()).contains("no accounting year with id 999");
        assertThat(Files.readString(config)).isEqualTo(before);
    }

    @Test
    void statusReportsWhenNoCompanyIsSelected() throws Exception {
        Path config = temporaryDirectory.resolve("database.config");
        Path data = temporaryDirectory.resolve("data");
        execute("--config", config.toString(), "--data-dir", data.toString(), "company", "list");
        Result result = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "status");

        assertThat(result.exitCode()).isEqualTo(1);
        JsonNode status = new ObjectMapper().readTree(result.stdout());
        assertThat(status.path("status").asText()).isEqualTo("incomplete");
        assertThat(status.path("problem").asText()).isEqualTo("No company is selected");
    }

    @Test
    void recreatingSelectedDemoUpdatesSharedSelection() throws Exception {
        Path config = temporaryDirectory.resolve("database.config");
        Path data = temporaryDirectory.resolve("data");
        Result initial = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "demo", "recreate", "--commit");
        int oldDemoId = new ObjectMapper().readTree(initial.stdout()).path("companyId").asInt();
        assertThat(initial.exitCode()).isZero();
        assertThat(oldDemoId).isPositive();
        execute("--config", config.toString(), "--data-dir", data.toString(),
                "company", "use", Integer.toString(oldDemoId));

        Result recreated = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "demo", "recreate", "--commit");
        Result status = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "status");

        JsonNode recreatedJson = new ObjectMapper().readTree(recreated.stdout());
        JsonNode statusJson = new ObjectMapper().readTree(status.stdout());
        assertThat(recreated.exitCode()).isZero();
        assertThat(recreatedJson.path("selectionUpdated").asBoolean()).isTrue();
        assertThat(recreatedJson.path("companyId").asInt()).isNotEqualTo(oldDemoId);
        assertThat(status.exitCode()).isZero();
        assertThat(statusJson.at("/selection/company/id").asInt())
                .isEqualTo(recreatedJson.path("companyId").asInt());
        assertThat(statusJson.at("/selection/year/id").asInt())
                .isEqualTo(recreatedJson.path("yearId").asInt());
    }

    @Test
    void statusReportsMissingSelectedCompany() throws Exception {
        Path data = temporaryDirectory.resolve("data");
        execute("--data-dir", data.toString(), "company", "list");

        Result status = execute("--data-dir", data.toString(), "--company-id", "999",
                "--format", "json", "status");

        assertThat(status.exitCode()).isEqualTo(1);
        JsonNode json = new ObjectMapper().readTree(status.stdout());
        assertThat(json.path("status").asText()).isEqualTo("broken");
        assertThat(json.at("/selection/companyId").asInt()).isEqualTo(999);
        assertThat(json.path("problem").asText()).contains("No company has id 999");
    }

    @Test
    void removedOverviewCommandsAreNoLongerAvailable() {
        CliCommandTree command = CliCommandTree.root();

        assertThat(command.getSubcommands()).doesNotContainKeys("paths", "doctor");
        assertThat(command.getSubcommands().get("company").getSubcommands()).doesNotContainKey("current");
        assertThat(command.getSubcommands().get("year").getSubcommands()).doesNotContainKey("current");
    }

    @Test
    void everyCommandSupportsLongAndShortHelp() {
        List<List<String>> paths = new ArrayList<>();
        collectCommandPaths(CliCommandTree.root(), List.of(), paths);

        assertThat(paths).hasSize(160).contains(List.of("company", "default-account"), List.of("company", "identity"), List.of("company", "measurement-units"), List.of("company", "payment-defaults"), List.of("company", "rounding"), List.of("company", "vat-rates"), List.of("company", "payment-details"), List.of("company", "document-defaults"), List.of("company", "registration"), List.of("voucher", "correct"), List.of("company", "input-vat"),
                List.of("year", "posting-lock"), List.of("company", "vat-period"),
                List.of("database", "recover-account-plans"),
                List.of("database", "recover-periodic-invoices"), List.of("own-report"),
                List.of("own-report", "list"), List.of("own-report", "show"));
        for (List<String> path : paths) {
            for (String helpOption : List.of("--help", "-h")) {
                List<String> arguments = new ArrayList<>(path);
                arguments.add(helpOption);
                Result result = execute(arguments.toArray(String[]::new));
                String command = path.isEmpty() ? "bokfri" : "bokfri " + String.join(" ", path);
                assertThat(result.exitCode()).as(command + " " + helpOption).isZero();
                assertThat(result.stderr()).as(command + " " + helpOption).isEmpty();
                assertThat(result.stdout()).as(command + " " + helpOption).startsWith("Usage:");
            }
        }
    }

    @Test
    void generatesVoucherSchemaWithoutOpeningDatabase() throws Exception {
        Result schema = execute("voucher", "schema");

        assertThat(schema.exitCode()).isZero();
        assertThat(schema.stderr()).isEmpty();
        JsonNode result = new ObjectMapper().readTree(schema.stdout());
        assertThat(result.path("$schema").asText())
                .isEqualTo("https://json-schema.org/draft/2020-12/schema");
        assertThat(result.path("$id").asText())
                .isEqualTo("https://bokfri.viblo.se/schemas/cli/voucher-v1.schema.json");
        assertThat(result.path("additionalProperties").asBoolean()).isFalse();
        assertThat(result.path("required")).extracting(JsonNode::asText)
                .contains("date", "description", "rows");
        assertThat(result.at("/properties/rows/minItems").asInt()).isEqualTo(1);
        assertThat(result.at("/properties/rows/items/required")).extracting(JsonNode::asText)
                .contains("account");
        assertThat(result.at("/properties/schemaVersion/const").asInt()).isEqualTo(1);
        assertThat(result.at("/properties/schemaVersion/default").asInt()).isEqualTo(1);
    }

    @Test
    void companySchemaIncludesOptionalLogotypePath() throws Exception {
        Result schema = execute("company", "schema");

        assertThat(schema.exitCode()).isZero();
        JsonNode result = new ObjectMapper().readTree(schema.stdout());
        assertThat(result.at("/properties/logotype/type").asText()).isEqualTo("string");
        assertThat(result.path("required")).extracting(JsonNode::asText).doesNotContain("logotype");
    }

    @Test
    void everyJsonInputCommandGeneratesDraft202012Schema() throws Exception {
        String[] commands = {"company", "year", "opening-balance", "customer", "product",
                "supplier", "supplier-invoice", "supplier-credit-invoice", "invoice",
                "credit-invoice", "inpayment", "outpayment", "voucher"};

        for (String command : commands) {
            Result schema = execute(command, "schema");
            assertThat(schema.exitCode()).as(command).isZero();
            JsonNode result = new ObjectMapper().readTree(schema.stdout());
            assertThat(result.path("$schema").asText()).as(command)
                    .isEqualTo("https://json-schema.org/draft/2020-12/schema");
            assertThat(result.path("$id").asText()).as(command).endsWith(command + "-v1.schema.json");
            assertThat(result.path("additionalProperties").asBoolean()).as(command).isFalse();
        }
    }

    @Test
    void structuralAnnotationsDriveInputValidation() throws Exception {
        Path invalid = temporaryDirectory.resolve("invalid-voucher.json");
        Files.writeString(invalid, "{\"rows\":[]}");

        Result result = execute("--format", "json", "--company-id", "1", "--year-id", "1",
                "voucher", "validate", "--file", invalid.toString());

        assertThat(result.exitCode()).isEqualTo(1);
        JsonNode error = new ObjectMapper().readTree(result.stderr()).path("error");
        assertThat(error.path("code").asText()).isEqualTo("INPUT_INVALID");
        assertThat(error.path("message").asText()).contains("$.date is required");
    }

    @Test
    void accountListFiltersByNumberAndDescription() throws Exception {
        Path data = temporaryDirectory.resolve("data");
        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout()).path("years").get(0).path("id").asInt();

        Result byNumber = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json", "account", "list", "--filter", "193");
        Result byDescription = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json", "account", "list", "--filter", "BANK");
        Result noMatches = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json", "account", "list", "--filter", "no-such-account");

        JsonNode numberJson = new ObjectMapper().readTree(byNumber.stdout());
        JsonNode descriptionJson = new ObjectMapper().readTree(byDescription.stdout());
        JsonNode noMatchesJson = new ObjectMapper().readTree(noMatches.stdout());
        assertThat(byNumber.exitCode()).isZero();
        assertThat(numberJson.path("filter").asText()).isEqualTo("193");
        assertThat(numberJson.path("accounts")).isNotEmpty();
        assertThat(numberJson.path("accounts")).allMatch(account ->
                Integer.toString(account.path("number").asInt()).contains("193"));
        assertThat(byDescription.exitCode()).isZero();
        assertThat(descriptionJson.path("accounts")).isNotEmpty();
        assertThat(descriptionJson.path("accounts")).allMatch(account ->
                account.path("description").asText().toLowerCase(java.util.Locale.ROOT).contains("bank"));
        assertThat(noMatches.exitCode()).isZero();
        assertThat(noMatchesJson.path("accounts")).isEmpty();
    }

    @Test
    void databaseStatusReportsCurrentFormat() throws Exception {
        Path data = temporaryDirectory.resolve("current-data");
        execute("--data-dir", data.toString(), "company", "list");

        Result status = execute("--data-dir", data.toString(), "--format", "json",
                "database", "status");

        assertThat(status.exitCode()).isZero();
        JsonNode result = new ObjectMapper().readTree(status.stdout());
        assertThat(result.path("exists").asBoolean()).isTrue();
        assertThat(result.path("format").asInt()).isEqualTo(2);
        assertThat(result.path("supportedFormat").asInt()).isEqualTo(2);
        assertThat(result.path("migrationRequired").asBoolean()).isFalse();
    }

    @Test
    void databaseMigrateCreatesVerifiedBackupAndEnablesNormalCommands() throws Exception {
        Path data = temporaryDirectory.resolve("legacy-data");
        extractLegacyDatabase(data.resolve("db"));

        Result blocked = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        Result status = execute("--data-dir", data.toString(), "--format", "json",
                "database", "status");
        Result migrated = execute("--data-dir", data.toString(), "--format", "json",
                "database", "migrate");
        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");

        assertThat(blocked.exitCode()).isEqualTo(1);
        assertThat(new ObjectMapper().readTree(blocked.stderr()).at("/error/code").asText())
                .isEqualTo("DATABASE_MIGRATION_REQUIRED");
        assertThat(blocked.stderr()).contains("bokfri database migrate");
        assertThat(new ObjectMapper().readTree(status.stdout()).path("migrationRequired").asBoolean()).isTrue();
        JsonNode result = new ObjectMapper().readTree(migrated.stdout());
        assertThat(result.path("migrated").asBoolean()).isTrue();
        assertThat(result.path("fromFormat").asInt()).isEqualTo(1);
        assertThat(result.path("toFormat").asInt()).isEqualTo(2);
        assertThat(Path.of(result.path("backup").asText())).exists();
        assertThat(companies.exitCode()).isZero();
        assertThat(companies.stdout()).contains("Exempelföretag");
    }

    @Test
    void databaseNormalizeConvertsLegacyFixtureToFormat3() throws Exception {
        Path data = temporaryDirectory.resolve("normalize-data");
        extractLegacyDatabase(data.resolve("db"));

        Result normalized = execute("--data-dir", data.toString(), "--format", "json",
                "database", "normalize");
        Result status = execute("--data-dir", data.toString(), "--format", "json",
                "database", "status");

        assertThat(normalized.exitCode()).isZero();
        JsonNode result = new ObjectMapper().readTree(normalized.stdout());
        assertThat(result.path("normalized").asBoolean()).isTrue();
        assertThat(result.path("toFormat").asInt()).isEqualTo(3);
        assertThat(Path.of(result.path("backup").asText())).exists();
        assertThat(Path.of(result.path("retainedSource").asText())).isDirectory();
        JsonNode after = new ObjectMapper().readTree(status.stdout());
        assertThat(after.path("format").asInt()).isEqualTo(3);

        Result again = execute("--data-dir", data.toString(), "--format", "json",
                "database", "normalize");
        assertThat(again.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(again.stdout()).path("normalized").asBoolean())
                .isFalse();
    }

    @Test
    void restoresNormalizedBackupWithoutSerializedMetadataAndRejectsMislabeledCatalog() throws Exception {
        var mapper = new ObjectMapper();
        Path source = temporaryDirectory.resolve("normalized-source");
        Path target = temporaryDirectory.resolve("normalized-restored");
        Path backup = temporaryDirectory.resolve("normalized.zip");
        extractLegacyDatabase(source.resolve("db"));
        String[] ctx = {"--data-dir", source.toString(), "--format", "json"};
        Result conversion = execute(concat(ctx, "database", "normalize"));
        assertThat(conversion.exitCode()).as(conversion.stderr()).isZero();
        String[] selection = {"--company-id", "40", "--year-id", "47"};
        Path voucher = Files.writeString(temporaryDirectory.resolve("backup-voucher.json"), """
                {"date":"2008-06-15","description":"Backup round trip","rows":[
                  {"account":1930,"debit":125.50},{"account":3011,"credit":125.50}]}
                """);
        Result posted = execute(concat(concat(ctx, selection), "voucher", "create", "--file", voucher.toString()));
        assertThat(posted.exitCode()).as(posted.stderr()).isZero();
        String[] ledger = {"general-ledger", "--account", "1930"};
        Result before = execute(concat(concat(ctx, selection), ledger));
        assertThat(before.exitCode()).as(before.stderr()).isZero();
        assertThat(before.stdout()).contains("Backup round trip");
        var inCatalog = execute(concat(ctx, "backup", "create", "--overwrite", "--output",
                source.resolve("db/JFSDB.script").toString()));
        assertThat(inCatalog.exitCode()).isEqualTo(1);
        assertThat(inCatalog.stderr()).contains("BACKUP_CREATE_FAILED", "outside the active database directory");
        assertThat(execute(concat(concat(ctx, selection), ledger)).stdout()).isEqualTo(before.stdout());
        assertThat(checkedJson(ctx, "backup", "list").required("count").asInt()).isZero();
        Result created = execute(concat(ctx, "backup", "create", "--output", backup.toString()));
        assertThat(created.exitCode()).as(created.stderr()).isZero();
        var history = checkedJson(ctx, "backup", "list").required("backups");
        assertThat(history.size()).isEqualTo(1);
        assertThat(history.get(0).required("path").asText()).isEqualTo(backup.toString());
        byte[] firstArchive = Files.readAllBytes(backup);
        var occupiedOutput = execute(concat(ctx, "backup", "create", "--output", backup.toString()));
        assertThat(occupiedOutput.exitCode()).isEqualTo(1);
        assertThat(occupiedOutput.stderr()).contains("OUTPUT_EXISTS");
        assertThat(Files.readAllBytes(backup)).isEqualTo(firstArchive);
        assertThat(checkedJson(ctx, "backup", "list").required("backups")).isEqualTo(history);
        Result verify = execute(concat(ctx, "backup", "verify", "--file", backup.toString()));
        assertThat(verify.exitCode()).as(verify.stderr()).isZero();
        JsonNode metadata = mapper.readTree(verify.stdout());
        assertThat(metadata.required("dataFormatVersion").intValue()).isEqualTo(3);
        assertThat(metadata.required("entries").toString()).doesNotContain("backup.info");
        byte[] verifiedArchive = Files.readAllBytes(backup);
        Path unused = temporaryDirectory.resolve("verify-does-not-open-database");
        Result strict = execute("--data-dir", unused.toString(), "--format", "json", "backup", "verify",
                "--normalized-only", "--file", backup.toString());
        assertThat(strict.exitCode()).as(strict.stderr()).isZero();
        assertThat(mapper.readTree(strict.stdout())).isEqualTo(metadata);
        assertThat(unused).doesNotExist();
        assertThat(Files.readAllBytes(backup)).isEqualTo(verifiedArchive);

        String[] restore = concat(ctx, "backup", "restore", "--file", backup.toString(),
                "--target-data-dir", target.toString());
        assertThat(execute(restore).exitCode()).isZero();
        assertThat(target).doesNotExist();
        Result restored = execute(concat(restore, "--commit"));
        assertThat(restored.exitCode()).as(restored.stderr()).isZero();
        String[] restoredContext = {"--data-dir", target.toString(), "--format", "json"};
        assertThat(mapper.readTree(execute(concat(restoredContext, "database", "status")).stdout())
                .required("format").intValue()).isEqualTo(3);
        Result sourceCompanies = execute(concat(ctx, "company", "list"));
        Result restoredCompanies = execute(concat(restoredContext, "company", "list"));
        assertThat(restoredCompanies.exitCode()).as(restoredCompanies.stderr()).isZero();
        assertThat(mapper.readTree(restoredCompanies.stdout()).required("companies"))
                .isEqualTo(mapper.readTree(sourceCompanies.stdout()).required("companies"));

        Result after = execute(concat(concat(restoredContext, selection), ledger));
        assertThat(after.exitCode()).as(after.stderr()).isZero();
        assertThat(mapper.readTree(after.stdout()).required("rows"))
                .isEqualTo(mapper.readTree(before.stdout()).required("rows"));

        byte[] archiveBytes = Files.readAllBytes(backup);
        Path copy = temporaryDirectory.resolve("normalized-copy-only");
        String[] copyCommand = concat(ctx, "backup", "restore", "--normalized-only", "--file", backup.toString(),
                "--target-data-dir", copy.toString());
        Result preview = execute(copyCommand);
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(mapper.readTree(preview.stdout()).required("committed").booleanValue()).isFalse();
        assertThat(copy).doesNotExist();
        Result incompatible = execute(concat(copyCommand, "--overwrite", "--commit"));
        assertThat(incompatible.exitCode()).isEqualTo(1);
        assertThat(incompatible.stderr()).contains("--normalized-only cannot be combined with --overwrite");
        assertThat(copy).doesNotExist();
        Files.createDirectory(copy);
        Result occupied = execute(concat(copyCommand, "--commit"));
        assertThat(occupied.exitCode()).isEqualTo(1);
        assertThat(mapper.readTree(occupied.stderr()).at("/error/code").asText())
                .isEqualTo("BACKUP_RESTORE_TARGET_EXISTS");
        Files.delete(copy); // The refusal left the existing directory empty.
        Result committed = execute(concat(copyCommand, "--commit"));
        assertThat(committed.exitCode()).as(committed.stderr()).isZero();
        assertThat(mapper.readTree(committed.stdout()).required("committed").booleanValue()).isTrue();
        assertThat(execute(concat(copyCommand, "--commit")).exitCode()).isEqualTo(1);
        String[] copyContext = {"--data-dir", copy.toString(), "--format", "json"};
        Result copiedLedger = execute(concat(concat(copyContext, selection), ledger));
        assertThat(copiedLedger.exitCode()).as(copiedLedger.stderr()).isZero();
        assertThat(mapper.readTree(copiedLedger.stdout()).required("rows"))
                .isEqualTo(mapper.readTree(before.stdout()).required("rows"));
        assertThat(execute(concat(concat(ctx, selection), ledger)).stdout()).isEqualTo(before.stdout());
        assertThat(Files.readAllBytes(backup)).isEqualTo(archiveBytes);

        Path legacy = temporaryDirectory.resolve("legacy-source");
        Path mislabeled = temporaryDirectory.resolve("mislabeled.zip");
        assertThat(execute("--data-dir", legacy.toString(), "company", "list").exitCode()).isZero();
        new org.fribok.bookkeeping.service.backup.BackupService(legacy).create(mislabeled, false, 3);
        Result rejected = execute(concat(ctx, "backup", "restore", "--file", mislabeled.toString(),
                "--target-data-dir", target.toString(), "--overwrite", "--commit"));
        assertThat(rejected.exitCode()).isEqualTo(1);
        assertThat(rejected.stderr()).contains("Backup manifest does not match the database format");
        Result afterRejection = execute(concat(restoredContext, "company", "list"));
        assertThat(afterRejection.exitCode()).as(afterRejection.stderr()).isZero();
        assertThat(mapper.readTree(afterRejection.stdout())).isEqualTo(mapper.readTree(restoredCompanies.stdout()));
        assertThat(execute(concat(concat(restoredContext, selection), ledger)).stdout()).isEqualTo(after.stdout());
    }

    @Test
    void normalizedOnlyBackupCommandsRefuseHistoricalMetadataWithoutReadingAnObjectStream() throws Exception {
        Path archive = temporaryDirectory.resolve("historical.zip");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))) {
            for (String name : List.of("JFSDB.properties", "JFSDB.script", "backup.info")) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[] {1, 2, 3}); // In particular, not a valid serialization header.
                zip.closeEntry();
            }
        }
        byte[] bytes = Files.readAllBytes(archive);
        var target = temporaryDirectory.resolve("not-created");
        Result verify = execute("--data-dir", target.toString(), "--format", "json", "backup", "verify",
                "--normalized-only", "--file", archive.toString());
        assertThat(verify.exitCode()).isEqualTo(1);
        var error = new ObjectMapper().readTree(verify.stderr()).required("error");
        assertThat(error.required("code").asText()).isEqualTo("BACKUP_INVALID");
        assertThat(error.required("message").asText())
                .contains("A format-3 backup is required; restore historical backups through migration");
        assertThat(target).doesNotExist();
        String[] args = {"--data-dir", target.toString(), "--format", "json", "backup", "restore",
                "--normalized-only", "--file", archive.toString(), "--target-data-dir", target.toString()};
        for (String[] invocation : List.of(args, concat(args, "--commit"))) {
            Result refused = execute(invocation);
            assertThat(refused.exitCode()).isEqualTo(1);
            assertThat(refused.stderr()).contains("A format-3 backup is required; restore historical backups through migration");
            assertThat(target).doesNotExist();
        }
        assertThat(Files.readAllBytes(archive)).isEqualTo(bytes);
    }

    @Test
    void databaseNormalizeRejectsMissingDatabase() throws Exception {
        Path data = temporaryDirectory.resolve("normalize-empty");

        Result normalized = execute("--data-dir", data.toString(), "--format", "json",
                "database", "normalize");

        assertThat(normalized.exitCode()).isEqualTo(1);
        assertThat(new ObjectMapper().readTree(normalized.stderr()).at("/error/code").asText())
                .isEqualTo("DATABASE_NOT_FOUND");
    }

    @Test
    void portedCommandsWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-cli-data");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        assertThat(companies.exitCode()).isZero();
        JsonNode companyList = new ObjectMapper().readTree(companies.stdout()).path("companies");
        assertThat(companyList).isNotEmpty();
        int companyId = companyList.get(0).path("id").asInt();

        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        assertThat(years.exitCode()).isZero();
        JsonNode yearList = new ObjectMapper().readTree(years.stdout()).path("years");
        assertThat(yearList).isNotEmpty();
        int yearId = yearList.get(0).path("id").asInt();

        Result accounts = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json", "account", "list");
        assertThat(accounts.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(accounts.stdout()).path("accounts")).isNotEmpty();

        Result status = execute("--data-dir", data.toString(), "status");
        assertThat(status.stdout()).contains("format 3");
    }

    @Test
    void saleValuesPdfWorksOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-sale-values");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");
        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout())
                .path("years").get(0).path("id").asInt();

        JsonNode yearInfo = new ObjectMapper().readTree(execute("--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json", "year", "list")
                .stdout()).path("years").get(0);
        Result report = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json", "sale-values", "--from", yearInfo.path("from").asText(),
                "--to", yearInfo.path("to").asText(), "--output",
                temporaryDirectory.resolve("sale-values.pdf").toString());

        assertThat(report.exitCode()).as(report.stderr()).isZero();
        assertThat(Files.readAllBytes(temporaryDirectory.resolve("sale-values.pdf")))
                .startsWith("%PDF-".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    @Test
    void voucherCreateAndRegisterListsWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-voucher-data");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode yearNode = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        int yearId = yearNode.path("id").asInt();
        String yearFrom = yearNode.path("from").asText();

        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        Result accounts = execute(concat(context, "account", "list"));
        JsonNode accountList = new ObjectMapper().readTree(accounts.stdout()).path("accounts");
        int firstAccount = accountList.get(0).path("number").asInt();
        int secondAccount = accountList.get(1).path("number").asInt();

        try (var db = DriverManager.getConnection("jdbc:hsqldb:file:" + data.resolve("db/JFSDB")
                + ";ifexists=true;shutdown=true", "sa", ""); var sql = db.createStatement()) {
            sql.executeUpdate("UPDATE account SET project_required=TRUE WHERE number=" + firstAccount
                    + " AND accounting_year_id=(SELECT id FROM accounting_year WHERE legacy_id=" + yearId + ")");
            sql.executeUpdate("INSERT INTO project(company_id,number,name,concluded) "
                    + "SELECT id,'CLI-TEST','Local project',FALSE FROM company WHERE legacy_id=" + companyId);
        }
        Path voucherFile = temporaryDirectory.resolve("normalized-voucher.json");
        var voucherJson = """
                {"date":"%s","description":"Normalized voucher","rows":[
                  {"account":%d,"debit":100.00,"project":"%s"},{"account":%d,"credit":100.00}]}
                """;
        Files.writeString(voucherFile, voucherJson.formatted(yearFrom, firstAccount, "UNKNOWN", secondAccount));
        Result invalid = execute(concat(context, "voucher", "validate", "--file", voucherFile.toString()));
        assertThat(invalid.exitCode()).isNotZero();
        assertThat(invalid.stderr()).contains("PROJECT_REQUIRED");
        Files.writeString(voucherFile, voucherJson.formatted(yearFrom, firstAccount, "CLI-TEST", secondAccount));

        Result created = execute(concat(context, "voucher", "create", "--file",
                voucherFile.toString()));
        assertThat(created.exitCode()).as(created.stderr()).isZero();
        JsonNode createdJson = new ObjectMapper().readTree(created.stdout());
        assertThat(createdJson.path("created").asBoolean()).isTrue();
        int number = createdJson.path("number").asInt();
        assertThat(number).isPositive();

        Result listed = execute(concat(context, "voucher", "list"));
        assertThat(listed.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(listed.stdout()).path("vouchers"))
                .anySatisfy(voucher -> {
                    assertThat(voucher.path("number").asInt()).isEqualTo(number);
                    assertThat(voucher.path("description").asText()).isEqualTo("Normalized voucher");
                });

        assertThat(execute(concat(context, "customer", "list")).exitCode()).isZero();
        assertThat(execute(concat(context, "supplier", "list")).exitCode()).isZero();
        assertThat(execute(concat(context, "product", "list")).exitCode()).isZero();
    }

    @Test
    void registerCreateWorksOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-register-data");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout())
                .path("years").get(0).path("id").asInt();
        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        Result accounts = execute(concat(context, "account", "list"));
        int salesAccount = new ObjectMapper().readTree(accounts.stdout())
                .path("accounts").get(0).path("number").asInt();

        Path customerFile = temporaryDirectory.resolve("normalized-customer.json");
        Files.writeString(customerFile, "{\"number\":\"K100\",\"name\":\"Testkund AB\","
                + "\"invoiceAddress\":{\"name\":\"Testkund AB\",\"address1\":\"Box 1\","
                + "\"city\":\"Stockholm\"}}");
        Result customer = execute(concat(context, "customer", "create", "--file",
                customerFile.toString()));
        assertThat(customer.exitCode()).as(customer.stderr()).isZero();

        Path supplierFile = temporaryDirectory.resolve("normalized-supplier.json");
        Files.writeString(supplierFile, "{\"number\":\"L100\",\"name\":\"Testlev AB\"}");
        Result supplier = execute(concat(context, "supplier", "create", "--file",
                supplierFile.toString()));
        assertThat(supplier.exitCode()).as(supplier.stderr()).isZero();

        Path productFile = temporaryDirectory.resolve("normalized-product.json");
        Files.writeString(productFile, String.format(
                "{\"number\":\"A100\",\"description\":\"Testartikel\",\"sellingPrice\":12.50,"
                        + "\"vatRate\":25,\"salesAccount\":%d}", salesAccount));
        Result product = execute(concat(context, "product", "create", "--file",
                productFile.toString()));
        assertThat(product.exitCode()).as(product.stderr()).isZero();

        Result customers = execute(concat(context, "customer", "list"));
        assertThat(customers.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(customers.stdout()).path("customers"))
                .anySatisfy(item -> assertThat(item.path("number").asText()).isEqualTo("K100"));
        Result suppliers = execute(concat(context, "supplier", "list"));
        assertThat(suppliers.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(suppliers.stdout()).path("suppliers"))
                .anySatisfy(item -> assertThat(item.path("number").asText()).isEqualTo("L100"));
        Result products = execute(concat(context, "product", "list"));
        assertThat(products.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(products.stdout()).path("products"))
                .anySatisfy(item -> assertThat(item.path("number").asText()).isEqualTo("A100"));
    }

    @Test
    void registerLookupAndSpreadsheetCommandsWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-register-lookup-data");
        extractLegacyDatabase(data.resolve("db"));

        // The v1.0.1 fixture is data format 1; migrate the engine before legacy access.
        Result migrated = execute("--data-dir", data.toString(), "--format", "json",
                "database", "migrate");
        assertThat(migrated.exitCode()).as(migrated.stderr()).isZero();

        // Create one register entry per domain in legacy mode, so the normalized database
        // contains migrated customers, suppliers and products to look up and round-trip.
        Result legacyCompanies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int legacyCompanyId = new ObjectMapper().readTree(legacyCompanies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result legacyYears = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(legacyCompanyId), "--format", "json", "year", "list");
        int legacyYearId = new ObjectMapper().readTree(legacyYears.stdout())
                .path("years").get(0).path("id").asInt();
        String[] legacyContext = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(legacyCompanyId), "--year-id", Integer.toString(legacyYearId),
                "--format", "json"};
        Result legacyAccounts = execute(concat(legacyContext, "account", "list"));
        int legacySalesAccount = new ObjectMapper().readTree(legacyAccounts.stdout())
                .path("accounts").get(0).path("number").asInt();

        Path legacyCustomerFile = temporaryDirectory.resolve("legacy-customer.json");
        Files.writeString(legacyCustomerFile,
                "{\"number\":\"K400\",\"name\":\"Registertest AB\"}");
        assertThat(execute(concat(legacyContext, "customer", "create", "--file",
                legacyCustomerFile.toString())).exitCode()).isZero();
        Path legacySupplierFile = temporaryDirectory.resolve("legacy-supplier.json");
        Files.writeString(legacySupplierFile,
                "{\"number\":\"L400\",\"name\":\"Registerlev AB\"}");
        assertThat(execute(concat(legacyContext, "supplier", "create", "--file",
                legacySupplierFile.toString())).exitCode()).isZero();
        Path legacyProductFile = temporaryDirectory.resolve("legacy-product.json");
        Files.writeString(legacyProductFile, String.format(
                "{\"number\":\"A400\",\"description\":\"Registerartikel\","
                        + "\"sellingPrice\":25.00,\"vatRate\":25,\"salesAccount\":%d}",
                legacySalesAccount));
        assertThat(execute(concat(legacyContext, "product", "create", "--file",
                legacyProductFile.toString())).exitCode()).isZero();

        int customerCount = new ObjectMapper().readTree(
                execute(concat(legacyContext, "customer", "list")).stdout()).path("count").asInt();
        int supplierCount = new ObjectMapper().readTree(
                execute(concat(legacyContext, "supplier", "list")).stdout()).path("count").asInt();
        int productCount = new ObjectMapper().readTree(
                execute(concat(legacyContext, "product", "list")).stdout()).path("count").asInt();

        // Export the register spreadsheets from the legacy database before normalizing,
        // so the import previews can be checked for duplicate detection across formats.
        // (The spreadsheet writer skips rows without a register number, so the sheet row
        // count can differ from the register size; the import preview reports both.)
        Path legacyCustomers = temporaryDirectory.resolve("legacy-customers.xlsx");
        Path legacySuppliers = temporaryDirectory.resolve("legacy-suppliers.xlsx");
        Path legacyProducts = temporaryDirectory.resolve("legacy-products.xlsx");
        assertThat(execute(concat(legacyContext, "customer", "export", "--output",
                legacyCustomers.toString())).exitCode()).isZero();
        assertThat(execute(concat(legacyContext, "supplier", "export", "--output",
                legacySuppliers.toString())).exitCode()).isZero();
        assertThat(execute(concat(legacyContext, "product", "export", "--output",
                legacyProducts.toString())).exitCode()).isZero();

        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout())
                .path("years").get(0).path("id").asInt();
        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};

        // show reads a single migrated register entry in normalized mode.
        Result customerShown = execute(concat(context, "customer", "show", "K400"));
        assertThat(customerShown.exitCode()).as(customerShown.stderr()).isZero();
        JsonNode customerDetails = new ObjectMapper().readTree(customerShown.stdout());
        assertThat(customerDetails.path("number").asText()).isEqualTo("K400");
        assertThat(customerDetails.path("name").asText()).isEqualTo("Registertest AB");
        Result supplierShown = execute(concat(context, "supplier", "show", "L400"));
        assertThat(supplierShown.exitCode()).as(supplierShown.stderr()).isZero();
        JsonNode supplierDetails = new ObjectMapper().readTree(supplierShown.stdout());
        assertThat(supplierDetails.path("number").asText()).isEqualTo("L400");
        assertThat(supplierDetails.path("name").asText()).isEqualTo("Registerlev AB");
        Result productShown = execute(concat(context, "product", "show", "A400"));
        assertThat(productShown.exitCode()).as(productShown.stderr()).isZero();
        JsonNode productDetails = new ObjectMapper().readTree(productShown.stdout());
        assertThat(productDetails.path("number").asText()).isEqualTo("A400");
        assertThat(productDetails.path("description").asText()).isEqualTo("Registerartikel");

        // Spreadsheet export runs on normalized storage for customers and suppliers.
        Path exportedCustomers = temporaryDirectory.resolve("normalized-customers.xlsx");
        Result customerExport = execute(concat(context, "customer", "export", "--output",
                exportedCustomers.toString()));
        assertThat(customerExport.exitCode()).as(customerExport.stderr()).isZero();
        assertThat(Files.readAllBytes(exportedCustomers))
                .startsWith((byte) 0x50, (byte) 0x4b, (byte) 0x03, (byte) 0x04);
        assertThat(new ObjectMapper().readTree(customerExport.stdout()).path("count").asInt())
                .isEqualTo(customerCount);
        Path exportedSuppliers = temporaryDirectory.resolve("normalized-suppliers.xlsx");
        Result supplierExport = execute(concat(context, "supplier", "export", "--output",
                exportedSuppliers.toString()));
        assertThat(supplierExport.exitCode()).as(supplierExport.stderr()).isZero();
        assertThat(Files.readAllBytes(exportedSuppliers))
                .startsWith((byte) 0x50, (byte) 0x4b, (byte) 0x03, (byte) 0x04);
        assertThat(new ObjectMapper().readTree(supplierExport.stdout()).path("count").asInt())
                .isEqualTo(supplierCount);

        // Importing the legacy spreadsheets previews every sheet row as a duplicate: the
        // migration moved the legacy register into the normalized database unchanged.
        Result customerImport = execute(concat(context, "customer", "import", "--file",
                legacyCustomers.toString()));
        assertThat(customerImport.exitCode()).as(customerImport.stderr()).isZero();
        JsonNode customerImportJson = new ObjectMapper().readTree(customerImport.stdout());
        assertThat(customerImportJson.path("applied").asBoolean()).isFalse();
        assertThat(customerImportJson.path("newCount").asInt()).isZero();
        assertThat(customerImportJson.path("duplicateCount").asInt())
                .isEqualTo(customerImportJson.path("count").asInt());
        Result supplierImport = execute(concat(context, "supplier", "import", "--file",
                legacySuppliers.toString()));
        assertThat(supplierImport.exitCode()).as(supplierImport.stderr()).isZero();
        JsonNode supplierImportJson = new ObjectMapper().readTree(supplierImport.stdout());
        assertThat(supplierImportJson.path("applied").asBoolean()).isFalse();
        assertThat(supplierImportJson.path("newCount").asInt()).isZero();
        assertThat(supplierImportJson.path("duplicateCount").asInt())
                .isEqualTo(supplierImportJson.path("count").asInt());
        Result productImport = execute(concat(context, "product", "import", "--file",
                legacyProducts.toString()));
        assertThat(productImport.exitCode()).as(productImport.stderr()).isZero();
        JsonNode productImportJson = new ObjectMapper().readTree(productImport.stdout());
        assertThat(productImportJson.path("applied").asBoolean()).isFalse();
        assertThat(productImportJson.path("newCount").asInt()).isZero();
        assertThat(productImportJson.path("duplicateCount").asInt())
                .isEqualTo(productImportJson.path("count").asInt());

        // Applying the normalized-mode export is a no-op: everything is already present.
        Result applyCustomers = execute(concat(context, "customer", "import", "--file",
                exportedCustomers.toString(), "--apply"));
        assertThat(applyCustomers.exitCode()).as(applyCustomers.stderr()).isZero();
        JsonNode appliedJson = new ObjectMapper().readTree(applyCustomers.stdout());
        assertThat(appliedJson.path("applied").asBoolean()).isTrue();
        assertThat(appliedJson.path("newCount").asInt()).isZero();
        Result customersAfter = execute(concat(context, "customer", "list"));
        assertThat(new ObjectMapper().readTree(customersAfter.stdout()).path("count").asInt())
                .isEqualTo(customerCount);
    }

    @Test
    void unpostedLossCannotBeRoundedAwayAndSieWarnsAboutOldTransfers() throws Exception {
        for (boolean normalized : List.of(false, true)) {
            Path data = temporaryDirectory.resolve("loss-" + normalized);
            extractLegacyDatabase(data.resolve("db"));
            String[] base = {"--data-dir", data.toString(), "--format", "json"};
            assertThat(execute(concat(base, "database", "migrate")).exitCode()).isZero();
            String[] from;
            String[] to;
            String sourceId;
            LocalDate date;
            try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
                var company = runtime.getCompanies().get(0);
                runtime.selectCompany(company.getId());
                var year = runtime.getYears(company).get(0);
                runtime.selectYear(company, year.getId());
                date = year.getLocalFrom();
                var next = new SSNewAccountingYear();
                next.setLocalFrom(year.getLocalTo().plusDays(1));
                next.setLocalTo(next.getLocalFrom().plusYears(1).minusDays(1));
                next.setAccountPlan(new SSAccountPlan(year.getAccountPlan()));
                runtime.database().addAccountingYear(next);
                sourceId = Integer.toString(year.getId());
                String[] context = concat(base, "--company-id", Integer.toString(company.getId()), "--year-id");
                from = concat(context, sourceId);
                to = concat(context, Integer.toString(next.getId()));
            }
            if (normalized) {
                assertThat(execute(concat(base, "database", "normalize")).exitCode()).isZero();
            }
            ObjectMapper mapper = new ObjectMapper();
            Path input = data.resolve("input.json");
            // Recreate the incorrect opening balances previously produced by carry-forward.
            Files.writeString(input, mapper.writeValueAsString(Map.of("balances", List.of(
                    Map.of("account", 1310, "amount", 25149), Map.of("account", 1930, "amount", 9851),
                    Map.of("account", 2081, "amount", -25000), Map.of("account", 2093, "amount", -10000)))));
            Result set = execute(concat(to, "opening-balance", "set", "--file", input.toString()));
            assertThat(set.exitCode()).as(set.stderr()).isZero();
            String[] carry = concat(to, "opening-balance", "carry-forward", "--from-year-id", sourceId);
            String[] export = concat(to, "sie", "export", "--overwrite", "--output", data.resolve("test.se").toString());
            for (int[] entry : new int[][]{{1930, 2081, 25000}, {1930, 2093, 10000},
                    {1310, 1930, 25000}, {6570, 1930, 149}, {2099, 8999, 149}}) {
                Files.writeString(input, mapper.writeValueAsString(Map.of("date", date.toString(),
                        "description", "Test", "rows", List.of(Map.of("account", entry[0], "debit", entry[2]),
                                Map.of("account", entry[1], "credit", entry[2])))));
                Result voucher = execute(concat(from, "voucher", "create", "--file", input.toString()));
                assertThat(voucher.exitCode()).as(voucher.stderr()).isZero();
                if (entry[0] == 6570) {
                    for (String[] command : List.of(carry, concat(carry, "--commit"))) {
                        Result rejected = execute(command);
                        assertThat(rejected.exitCode()).isEqualTo(1);
                        assertThat(rejected.stderr()).contains("OPENING_BALANCE_INVALID", "149");
                    }
                    Result warning = execute(export);
                    assertThat(warning.exitCode()).as(warning.stderr()).isZero();
                    JsonNode rows = mapper.readTree(warning.stdout()).get("balanceMismatches");
                    assertThat(rows.size()).isOne();
                    assertThat(rows.get(0).get("account").asInt()).isEqualTo(1310);
                    assertThat(rows.get(0).get("previousClosing").asText()).isEqualTo("25000.00");
                    assertThat(rows.get(0).get("opening").asText()).isEqualTo("25149.00");
                }
            }
            Result balanced = execute(concat(carry, "--commit"));
            assertThat(balanced.exitCode()).as(balanced.stderr()).isZero();
            assertThat(mapper.readTree(balanced.stdout()).path("adjustment").isNull()).isTrue();
            Result clean = execute(export);
            assertThat(clean.exitCode()).as(clean.stderr()).isZero();
            assertThat(mapper.readTree(clean.stdout()).get("balanceMismatches").size()).isZero();
        }
    }

    @Test
    void openingBalanceCommandsWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-opening-balance-data");
        extractLegacyDatabase(data.resolve("db"));

        // The v1.0.1 fixture is data format 1; migrate the engine before legacy access.
        assertThat(execute("--data-dir", data.toString(), "--format", "json",
                "database", "migrate").exitCode()).isZero();

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode firstYear = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        int yearId = firstYear.path("id").asInt();
        String yearFrom = firstYear.path("from").asText();
        java.time.LocalDate secondFrom = java.time.LocalDate.parse(firstYear.path("to").asText())
                .plusDays(1);
        String[] legacyContext = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};

        // Two balance accounts (BAS 1xxx/2xxx) of the fixture plan.
        Result accounts = execute(concat(legacyContext, "account", "list"));
        java.util.List<Integer> balanceAccounts = new java.util.ArrayList<>();
        for (JsonNode account : new ObjectMapper().readTree(accounts.stdout()).path("accounts")) {
            int number = account.path("number").asInt();
            if (number >= 1000 && number <= 2999 && balanceAccounts.size() < 2) {
                balanceAccounts.add(number);
            }
        }
        assertThat(balanceAccounts).hasSize(2);
        int debitAccount = balanceAccounts.get(0);
        int creditAccount = balanceAccounts.get(1);

        // Legacy opening balance + one voucher on the balance accounts of the first year.
        Path openingFile = temporaryDirectory.resolve("legacy-opening-balance.json");
        Files.writeString(openingFile, String.format(
                "{\"balances\":[{\"account\":%d,\"amount\":100.00},"
                        + "{\"account\":%d,\"amount\":-100.00}]}", debitAccount, creditAccount));
        Result legacySet = execute(concat(legacyContext, "opening-balance", "set", "--file",
                openingFile.toString()));
        assertThat(legacySet.exitCode()).as(legacySet.stderr()).isZero();
        Path voucherFile = temporaryDirectory.resolve("legacy-voucher.json");
        Files.writeString(voucherFile, String.format(
                "{\"date\":\"%s\",\"description\":\"Legacy voucher\",\"rows\":["
                        + "{\"account\":%d,\"debit\":25.00},"
                        + "{\"account\":%d,\"credit\":25.00}]}",
                yearFrom, debitAccount, creditAccount));
        assertThat(execute(concat(legacyContext, "voucher", "create", "--file",
                voucherFile.toString())).exitCode()).isZero();

        // A second year in legacy mode; its opening balances are carried forward later.
        Result plans = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "account-plan", "list");
        String planName = new ObjectMapper().readTree(plans.stdout())
                .path("accountPlans").get(0).path("name").asText();
        Path yearFile = temporaryDirectory.resolve("legacy-year.json");
        Files.writeString(yearFile, String.format(
                "{\"from\":\"%s\",\"to\":\"%s\",\"accountPlanName\":\"%s\"}",
                secondFrom, secondFrom.plusYears(1).minusDays(1), planName));
        Result secondYear = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "create", "--file",
                yearFile.toString());
        assertThat(secondYear.exitCode()).as(secondYear.stderr()).isZero();
        int secondYearId = new ObjectMapper().readTree(secondYear.stdout()).path("id").asInt();

        Result normalized = execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");
        assertThat(normalized.exitCode()).as(normalized.stderr()).isZero();

        String[] firstContext = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        String[] secondContext = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(secondYearId),
                "--format", "json"};

        // show reads the migrated opening balances of the first year in normalized mode.
        Result shown = execute(concat(firstContext, "opening-balance", "show"));
        assertThat(shown.exitCode()).as(shown.stderr()).isZero();
        JsonNode shownJson = new ObjectMapper().readTree(shown.stdout());
        assertThat(shownJson.path("debitTotal").asText()).isEqualTo("100.00");
        assertThat(shownJson.path("creditTotal").asText()).isEqualTo("100.00");

        // validate/set reject an unbalanced proposal in normalized mode.
        Path unbalanced = temporaryDirectory.resolve("unbalanced-opening-balance.json");
        Files.writeString(unbalanced, String.format(
                "{\"balances\":[{\"account\":%d,\"amount\":100.00}]}", debitAccount));
        Result rejected = execute(concat(secondContext, "opening-balance", "set", "--file",
                unbalanced.toString(), "--dry-run"));
        assertThat(rejected.exitCode()).isEqualTo(1);
        assertThat(new ObjectMapper().readTree(rejected.stderr()).at("/error/code").asText())
                .isEqualTo("OPENING_BALANCE_INVALID");

        Files.writeString(unbalanced, String.format(
                "{\"balances\":[{\"account\":%d,\"amount\":100.004},{\"account\":%d,\"amount\":-100.00}]}",
                debitAccount, creditAccount));
        Result fractionalDifference = execute(concat(secondContext, "opening-balance", "set",
                "--file", unbalanced.toString()));
        assertThat(fractionalDifference.exitCode()).isEqualTo(1);
        assertThat(fractionalDifference.stderr()).contains("OPENING_BALANCE_INVALID", "balance exactly");
        Result bookedYear = execute(concat(firstContext, "opening-balance", "set",
                "--file", openingFile.toString()));
        assertThat(bookedYear.exitCode()).isEqualTo(1);
        assertThat(bookedYear.stderr()).contains("OPENING_BALANCE_INVALID", "without journals");
        assertThat(execute(concat(firstContext, "opening-balance", "show")).stdout()).isEqualTo(shown.stdout());

        Result wrongSource = execute(concat(secondContext, "opening-balance", "carry-forward",
                "--from-year-id", Integer.toString(secondYearId), "--commit"));
        assertThat(wrongSource.exitCode()).isEqualTo(1);
        assertThat(wrongSource.stderr()).contains("OPENING_BALANCE_INVALID", "adjacent predecessor");

        // carry-forward preview writes nothing; commit stores rounded balance totals.
        Result preview = execute(concat(secondContext, "opening-balance", "carry-forward",
                "--from-year-id", Integer.toString(yearId)));
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        JsonNode previewJson = new ObjectMapper().readTree(preview.stdout());
        assertThat(previewJson.path("committed").asBoolean()).isFalse();
        Result notYet = execute(concat(secondContext, "opening-balance", "show"));
        assertThat(new ObjectMapper().readTree(notYet.stdout()).path("debitTotal").asText())
                .isEqualTo("0.00");
        Result carried = execute(concat(secondContext, "opening-balance", "carry-forward",
                "--from-year-id", Integer.toString(yearId), "--commit"));
        assertThat(carried.exitCode()).as(carried.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(carried.stdout()).path("committed").asBoolean())
                .isTrue();

        // The carried opening balances equal the first year's closing balances: 100 + 25.
        Result after = execute(concat(secondContext, "opening-balance", "show"));
        assertThat(after.exitCode()).as(after.stderr()).isZero();
        JsonNode afterJson = new ObjectMapper().readTree(after.stdout());
        assertThat(afterJson.path("debitTotal").asText()).isEqualTo("125.00");
        assertThat(afterJson.path("creditTotal").asText()).isEqualTo("125.00");

        Files.writeString(voucherFile, String.format(
                "{\"date\":\"%s\",\"description\":\"Target voucher\",\"rows\":["
                        + "{\"account\":%d,\"debit\":25.00},{\"account\":%d,\"credit\":25.00}]}",
                secondFrom, debitAccount, creditAccount));
        Result posted = execute(concat(secondContext, "voucher", "create", "--file", voucherFile.toString()));
        assertThat(posted.exitCode()).as(posted.stderr()).isZero();
        Result blocked = execute(concat(secondContext, "opening-balance", "carry-forward",
                "--from-year-id", Integer.toString(yearId), "--commit"));
        assertThat(blocked.exitCode()).isEqualTo(1);
        assertThat(blocked.stderr()).contains("OPENING_BALANCE_INVALID", "without journals");
        assertThat(execute(concat(secondContext, "opening-balance", "show")).stdout()).isEqualTo(after.stdout());
    }

    @Test
    void voucherSpreadsheetAndTemplateCommandsWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-voucher-xlsx-data");
        extractLegacyDatabase(data.resolve("db"));

        // The v1.0.1 fixture is data format 1; migrate the engine before legacy access.
        assertThat(execute("--data-dir", data.toString(), "--format", "json",
                "database", "migrate").exitCode()).isZero();

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode firstYear = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        int yearId = firstYear.path("id").asInt();
        String yearFrom = firstYear.path("from").asText();
        String[] legacyContext = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};

        // One voucher in legacy mode, exported before normalizing.
        Result accounts = execute(concat(legacyContext, "account", "list"));
        JsonNode accountList = new ObjectMapper().readTree(accounts.stdout()).path("accounts");
        int firstAccount = accountList.get(0).path("number").asInt();
        int secondAccount = accountList.get(1).path("number").asInt();
        Path voucherFile = temporaryDirectory.resolve("legacy-voucher.json");
        Files.writeString(voucherFile, String.format(
                "{\"date\":\"%s\",\"description\":\"Legacy voucher\",\"rows\":["
                        + "{\"account\":%d,\"debit\":100.00},"
                        + "{\"account\":%d,\"credit\":100.00}]}",
                yearFrom, firstAccount, secondAccount));
        assertThat(execute(concat(legacyContext, "voucher", "create", "--file",
                voucherFile.toString())).exitCode()).isZero();
        int voucherCount = new ObjectMapper().readTree(
                execute(concat(legacyContext, "voucher", "list")).stdout()).path("count").asInt();
        Path legacyVouchers = temporaryDirectory.resolve("legacy-vouchers.xlsx");
        assertThat(execute(concat(legacyContext, "voucher", "export", "--output",
                legacyVouchers.toString())).exitCode()).isZero();

        // One voucher template in legacy mode through a hand-built sheet.
        Path templateFile = temporaryDirectory.resolve("legacy-templates.xlsx");
        se.swedsoft.bookkeeping.data.SSVoucherTemplate template =
                new se.swedsoft.bookkeeping.data.SSVoucherTemplate();
        template.setDescription("CLI-mall normalized");
        var templateRow = new se.swedsoft.bookkeeping.data.SSVoucherTemplate.SSVoucherTemplateRow();
        templateRow.setAccountNr(firstAccount);
        templateRow.setDebet(java.math.BigDecimal.ZERO);
        template.getRows().add(templateRow);
        new org.fribok.bookkeeping.service.spreadsheet.VoucherTemplateSpreadsheetService()
                .write(java.util.List.of(template), templateFile, false);
        Result templateImport = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "voucher-template", "import",
                "--file", templateFile.toString(), "--apply");
        assertThat(templateImport.exitCode()).as(templateImport.stderr()).isZero();

        var normalized = execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");
        assertThat(normalized.exitCode()).as(normalized.stderr()).isZero();

        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};

        // Voucher export runs on normalized storage with the migrated vouchers.
        Path exportedVouchers = temporaryDirectory.resolve("normalized-vouchers.xlsx");
        Result voucherExport = execute(concat(context, "voucher", "export", "--output",
                exportedVouchers.toString()));
        assertThat(voucherExport.exitCode()).as(voucherExport.stderr()).isZero();
        assertThat(Files.readAllBytes(exportedVouchers))
                .startsWith((byte) 0x50, (byte) 0x4b, (byte) 0x03, (byte) 0x04);
        assertThat(new ObjectMapper().readTree(voucherExport.stdout()).path("count").asInt())
                .isEqualTo(voucherCount);

        // The legacy voucher sheet previews as all-duplicate against the migrated vouchers.
        Result voucherImport = execute(concat(context, "voucher", "import", "--file",
                legacyVouchers.toString()));
        assertThat(voucherImport.exitCode()).as(voucherImport.stderr()).isZero();
        JsonNode voucherImportJson = new ObjectMapper().readTree(voucherImport.stdout());
        assertThat(voucherImportJson.path("applied").asBoolean()).isFalse();
        assertThat(voucherImportJson.path("newCount").asInt()).isZero();
        assertThat(voucherImportJson.path("duplicateCount").asInt()).isEqualTo(voucherCount);

        // Applying the normalized export imports nothing new.
        Result applyVouchers = execute(concat(context, "voucher", "import", "--file",
                exportedVouchers.toString(), "--apply"));
        assertThat(applyVouchers.exitCode()).as(applyVouchers.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(applyVouchers.stdout()).path("newCount").asInt())
                .isZero();

        // The migrated template exports and re-imports as a duplicate in normalized mode.
        Path exportedTemplates = temporaryDirectory.resolve("normalized-templates.xlsx");
        Result templateExport = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "voucher-template", "export",
                "--output", exportedTemplates.toString());
        assertThat(templateExport.exitCode()).as(templateExport.stderr()).isZero();
        assertThat(Files.readAllBytes(exportedTemplates))
                .startsWith((byte) 0x50, (byte) 0x4b, (byte) 0x03, (byte) 0x04);
        assertThat(new ObjectMapper().readTree(templateExport.stdout()).path("count").asInt())
                .isEqualTo(1);
        Result templateReimport = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "voucher-template", "import",
                "--file", exportedTemplates.toString(), "--apply");
        assertThat(templateReimport.exitCode()).as(templateReimport.stderr()).isZero();
        JsonNode templateReimportJson = new ObjectMapper().readTree(templateReimport.stdout());
        assertThat(templateReimportJson.path("applied").asBoolean()).isTrue();
        assertThat(templateReimportJson.path("newCount").asInt()).isZero();

    }

    @Test
    void normalizedVoucherTemplateBatchRollsBackOnLateFailure() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-template-batch");
        extractLegacyDatabase(data.resolve("db"));
        var normalized = execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");
        assertThat(normalized.exitCode()).as(normalized.stderr()).isZero();
        var companies = checkedJson(new String[]{"--data-dir", data.toString(), "--format", "json"}, "company", "list");
        int companyId = companies.required("companies").get(0).required("id").asInt();
        var template = new se.swedsoft.bookkeeping.data.SSVoucherTemplate();
        var templateRow = new se.swedsoft.bookkeeping.data.SSVoucherTemplate.SSVoucherTemplateRow();
        templateRow.setAccountNr(1930);
        templateRow.setDebet(BigDecimal.ZERO);
        template.getRows().add(templateRow);
        String[] companyContext = {"--data-dir", data.toString(), "--company-id", Integer.toString(companyId),
                "--format", "json"};
        var workbook = new org.fribok.bookkeeping.service.spreadsheet.VoucherTemplateSpreadsheetService();
        template.setDescription("CLI batch first");
        var second = new se.swedsoft.bookkeeping.data.SSVoucherTemplate();
        second.setDescription("CLI batch second");
        second.getRows().add(templateRow);
        var batch = workbook.write(List.of(template, second), temporaryDirectory.resolve("template-batch.xlsx"), false);
        assertThat(checkedJson(companyContext, "voucher-template", "import", "--file", batch.toString())
                .required("newCount").asInt()).isEqualTo(2);
        var dbUrl = "jdbc:hsqldb:file:" + data.resolve("db/JFSDB") + ";ifexists=true;shutdown=true";
        try (var db = java.sql.DriverManager.getConnection(dbUrl, "sa", ""); var sql = db.createStatement()) {
            sql.execute("ALTER TABLE voucher_template_row ADD CONSTRAINT late_template CHECK(template_name <> 'CLI batch second')");
        }
        assertThat(execute(concat(companyContext, "voucher-template", "import", "--file", batch.toString(), "--apply"))
                .exitCode()).isNotZero();
        assertThat(checkedJson(companyContext, "voucher-template", "import", "--file", batch.toString())
                .required("newCount").asInt()).isEqualTo(2);
        try (var db = java.sql.DriverManager.getConnection(dbUrl, "sa", ""); var sql = db.createStatement()) {
            sql.execute("ALTER TABLE voucher_template_row DROP CONSTRAINT late_template");
        }
        assertThat(checkedJson(companyContext, "voucher-template", "import", "--file", batch.toString(), "--apply")
                .required("newCount").asInt()).isEqualTo(2);
        assertThat(checkedJson(companyContext, "voucher-template", "import", "--file", batch.toString())
                .required("duplicateCount").asInt()).isEqualTo(2);
    }

    @Test
    void fullSieReplacementRollsBackOnReferencedDimensionsAndKeepsRetainedKeys() throws Exception {
        Path data = temporaryDirectory.resolve("sie-replacement-rollback");
        extractLegacyDatabase(data.resolve("db"));
        assertThat(execute("--data-dir", data.toString(), "--format", "json", "database", "migrate").exitCode()).isZero();
        int companyId;
        int yearId;
        int previousId;
        try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
            var company = runtime.getCompanies().get(0);
            runtime.selectCompany(company.getId());
            var year = runtime.getYears(company).get(0);
            runtime.selectYear(company, year.getId());
            companyId = company.getId();
            yearId = year.getId();
            year.getAccountPlan().setType("BAS95");
            runtime.database().updateAccountingYear(year);
            runtime.database().addProject(new SSNewProject("KEEP", "Original", "Referenced"));
            var previous = new SSNewAccountingYear();
            previous.setLocalFrom(year.getLocalFrom().minusYears(1));
            previous.setLocalTo(year.getLocalFrom().minusDays(1));
            previous.setAccountPlan(new SSAccountPlan(year.getAccountPlan()));
            runtime.database().addAccountingYear(previous);
            previousId = previous.getId();
        }
        assertThat(execute("--data-dir", data.toString(), "--format", "json", "database", "normalize").exitCode()).isZero();
        String[] context = {"--data-dir", data.toString(), "--company-id", Integer.toString(companyId),
                "--year-id", Integer.toString(yearId), "--format", "json"};
        Path input = temporaryDirectory.resolve("replacement-rollback.se");
        String base = """
                #SIETYP 4
                #RAR 0 20260101 20261231
                #KPTYP BAS95
                #KONTO 1930 "Replacement cash"
                #KONTO 2440 "Replacement payable"
                #IB 0 1930 200.00
                #IB 0 2440 -200.00
                #VER A 50 20260110 "Replacement"
                {
                #TRANS 1930 {} 10.00
                #TRANS 2440 {} -10.00
                }
                """;
        for (int scenario = 0; scenario < 7; scenario++) {
            if (scenario == 5) {
                try (BokfriRuntime runtime = BokfriRuntime.open(data);
                     var connection = DriverManager.getConnection(
                             "jdbc:hsqldb:file:" + data.resolve("db/JFSDB"), "sa", "")) {
                    try (var insert = connection.prepareStatement(
                            "INSERT INTO tender(legacy_id,number,company_id,tax_free,eu_sale_commodity,"
                                    + "eu_sale_third_party_commodity,printed) "
                                    + "SELECT 99,99,id,FALSE,FALSE,FALSE,FALSE FROM company WHERE legacy_id=?")) {
                        insert.setInt(1, companyId);
                        insert.executeUpdate();
                    }
                    try (var insert = connection.createStatement()) {
                        insert.executeUpdate("INSERT INTO tender_row(tender_id,company_id,row_number,project_number) "
                                + "SELECT id,company_id,0,'KEEP' FROM tender WHERE legacy_id=99");
                    }
                }
            } else if (scenario == 6) {
                try (BokfriRuntime runtime = BokfriRuntime.open(data);
                     var connection = DriverManager.getConnection(
                             "jdbc:hsqldb:file:" + data.resolve("db/JFSDB"), "sa", "")) {
                    try (var delete = connection.createStatement()) {
                        delete.executeUpdate("DELETE FROM tender_row WHERE tender_id IN "
                                + "(SELECT id FROM tender WHERE legacy_id=99)");
                        delete.executeUpdate("DELETE FROM tender WHERE legacy_id=99");
                    }
                    var company = runtime.selectCompany(companyId);
                    var previous = runtime.selectYear(company, previousId);
                    var accounts = runtime.getAccounts();
                    var project = runtime.getProjects().get(0);
                    var voucher = new SSVoucher();
                    voucher.setLocalDate(previous.getLocalFrom());
                    voucher.setDescription("Protected previous-year voucher");
                    var debit = new SSVoucherRow();
                    debit.setAccount(accounts.stream().filter(account -> account.getNumber() == 1930)
                            .findFirst().orElseThrow());
                    debit.setProject(project);
                    debit.setDebet(new BigDecimal("10.00"));
                    var credit = new SSVoucherRow();
                    credit.setAccount(accounts.stream()
                            .filter(account -> account.getNumber() >= 3000 && account.getNumber() < 4000)
                            .findFirst().orElseThrow());
                    credit.setCredit(new BigDecimal("10.00"));
                    voucher.addVoucherRow(debit);
                    voucher.addVoucherRow(credit);
                    runtime.addVoucher(voucher);
                }
            }
            Path snapshot = temporaryDirectory.resolve("before-replacement.se");
            Result before = execute(concat(context, "sie", "export", "--output", snapshot.toString(), "--overwrite"));
            assertThat(before.exitCode()).as(before.stderr()).isZero();
            List<String> linesBefore = SIEFile.readFile(snapshot.toFile())
                    .stream().sorted().toList();
            if (scenario == 6) {
                assertThat(linesBefore).anyMatch(line -> line.startsWith("#RES -1 ") && line.contains("-10.00"));
            }
            String content = switch (scenario) {
                case 0 -> base + "#IB 0 999999 1.00\n";
                case 1 -> base + "#VER A 51 20260111 \"Unclosed\"\n{\n#TRANS 1930 {} 1.00\n";
                case 2 -> base.replace("20260101 20261231", "20261231 20260101");
                case 3 -> base + "#PBUDGET 0 202501 1930 {} -100.00\n";
                case 4 -> base + "#SRU 999999 701\n";
                default -> base;
            };
            SIEFile.writeFile(input.toFile(), content.lines().toList());
            byte[] source = Files.readAllBytes(input);
            Result failed = execute(concat(context, "sie", "import", "--file", input.toString(), "--commit"));
            assertThat(failed.exitCode()).isEqualTo(1);
            JsonNode error = new ObjectMapper().readTree(failed.stderr()).path("error");
            assertThat(error.path("code").asText()).isEqualTo("SIE_IMPORT_FAILED");
            if (scenario == 0) assertThat(error.path("message").asText()).contains("undefined account");
            if (scenario == 5) assertThat(error.path("message").asText()).contains("foreign key");
            if (scenario == 6) assertThat(error.path("message").asText()).contains("another accounting year");
            assertThat(Files.readAllBytes(input)).containsExactly(source);
            assertThat(data.resolve("sie-import.history")).doesNotExist();
            Result after = execute(concat(context, "sie", "export", "--output", snapshot.toString(), "--overwrite"));
            assertThat(after.exitCode()).as(after.stderr()).isZero();
            assertThat(SIEFile.readFile(snapshot.toFile())
                    .stream().sorted().toList()).isEqualTo(linesBefore);
        }
        // Keeping the referenced key updates its metadata without breaking prior-year references.
        String retained = base.replace("#VER", "#OBJEKT 6 KEEP \"Updated retained project\"\n#VER");
        SIEFile.writeFile(input.toFile(), retained.lines().toList());
        try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
            var company = runtime.selectCompany(companyId);
            var current = runtime.selectYear(company, yearId);
            new SieImportService(data).importReplacement(input, false,
                    runtime.sieImportContext(current), runtime::replaceSieYear);
            assertThat(runtime.normalizedStore().getCurrentYear().getLocalFrom())
                    .isEqualTo(LocalDate.of(2026, 1, 1));
            runtime.selectYear(company, previousId);
            var project = runtime.getProjects().get(0);
            assertThat(project.getNumber()).isEqualTo("KEEP");
            assertThat(project.getName()).isEqualTo("Updated retained project");
            assertThat(runtime.getVouchers()).hasSize(1);
            assertThat(runtime.getVouchers().get(0).getRows().get(0).getProject(runtime.getProjects()).getNumber())
                    .isEqualTo("KEEP");
        }
    }

    @Test
    void fullSieReplacementWorksForAllTypesAndPreservesOtherYears() throws Exception {
        for (String type : List.of("1", "2", "3", "4")) {
            Path input = temporaryDirectory.resolve("replacement-" + type + ".se");
            String content = """
                    #FLAGGA 1
                    #SIETYP %s
                    #FNAMN "Ignored company rename"
                    #RAR -1 20250101 20251231
                    #RAR 0 20260101 20261231
                    #KPTYP BAS95
                    #KONTO 1930 "Cash replacement"
                    #KONTO 2440 "Payable replacement"
                    #KONTO 3010 "Sales replacement"
                    #KONTO 3740 "Rounding"
                    #SRU 3010 701
                    #IB 0 1930 100.00
                    #IB 0 2440 -100.00
                    #DIM 1 "Result units"
                    #DIM 6 "Projects"
                    #OBJEKT 1 NEW-U "New unit"
                    #OBJEKT 6 NEW-P "New project"
                    """.formatted(type);
            if (!type.equals("1")) content += "#PBUDGET 0 202601 3010 {} -1200.00\n";
            if (type.equals("4")) content += """
                    #VER A 42 20260115 "Replacement voucher"
                    {
                    #TRANS 1930 {1 NEW-U 6 NEW-P} 125.00
                    #TRANS 3010 {} -125.00
                    }
                    """;
            SIEFile.writeFile(input.toFile(), content.lines().toList());
            byte[] source = Files.readAllBytes(input);
            Path data = temporaryDirectory.resolve("replacement-" + type);
            extractLegacyDatabase(data.resolve("db"));
            assertThat(execute("--data-dir", data.toString(), "--format", "json",
                    "database", "migrate").exitCode()).isZero();
            int companyId;
            int yearId;
            int previousId;
            LocalDate previousFrom;
            try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
                var company = runtime.getCompanies().get(0);
                runtime.selectCompany(company.getId());
                var year = runtime.getYears(company).get(0);
                runtime.selectYear(company, year.getId());
                companyId = company.getId();
                yearId = year.getId();
                runtime.database().addProject(new SSNewProject(
                        "OLD-P", "Old project", "Remove me"));
                runtime.database().addResultUnit(new SSNewResultUnit("OLD-U", "Old unit"));
                var account = runtime.getAccounts().get(0);
                var month = SSMonth.splitYearIntoMonths(year).get(0);
                year.getBudget().getBudget().get(month).put(account, new BigDecimal("999.00"));
                runtime.database().updateAccountingYear(year);
                var previous = new SSNewAccountingYear();
                previous.setLocalFrom(year.getLocalFrom().minusYears(1));
                previous.setLocalTo(year.getLocalFrom().minusDays(1));
                previous.setAccountPlan(new SSAccountPlan(year.getAccountPlan()));
                var priorAccount = previous.getAccountPlan().getAccounts().get(0);
                previous.getInBalance().put(priorAccount, new BigDecimal("50.00"));
                var priorMonth = SSMonth.splitYearIntoMonths(previous).get(0);
                previous.getBudget().getBudget().get(priorMonth).put(priorAccount, new BigDecimal("75.00"));
                runtime.database().addAccountingYear(previous);
                previousId = previous.getId();
                previousFrom = previous.getLocalFrom();
            }
            assertThat(execute("--data-dir", data.toString(), "--format", "json",
                    "database", "normalize").exitCode()).isZero();
            String[] context = {"--data-dir", data.toString(), "--company-id", Integer.toString(companyId),
                    "--year-id", Integer.toString(yearId), "--format", "json"};
            String[] priorContext = context.clone();
            priorContext[5] = Integer.toString(previousId);
            Path priorOutput = temporaryDirectory.resolve("prior-" + type + ".se");
            Result priorExport = execute(concat(priorContext, "sie", "export", "--output", priorOutput.toString()));
            assertThat(priorExport.exitCode()).as(priorExport.stderr()).isZero();
            // Object registers are company-scoped and intentionally change for every year.
            List<String> priorLines = SIEFile.readFile(priorOutput.toFile())
                    .stream().filter(line -> !line.startsWith("#OBJEKT")).sorted().toList();
            JsonNode before = new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout());
            Result preview = execute(concat(context, "sie", "import", "--file", input.toString()));
            assertThat(preview.exitCode()).as(preview.stderr()).isZero();
            assertThat(new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout())).isEqualTo(before);
            assertThat(data.resolve("sie-import.history")).doesNotExist();
            Result imported = execute(concat(context, "sie", "import", "--file", input.toString(), "--commit"));
            assertThat(imported.exitCode()).as(imported.stderr()).isZero();
            JsonNode result = new ObjectMapper().readTree(imported.stdout());
            assertThat(result.path("accountCountAfter").asInt()).isEqualTo(4);
            assertThat(result.path("voucherCountAfter").asInt()).isEqualTo(type.equals("4") ? 1 : 0);
            assertThat(Files.readAllBytes(input)).containsExactly(source);
            Path exported = temporaryDirectory.resolve("replacement-export-" + type + ".se");
            Result export = execute(concat(context, "sie", "export", "--output", exported.toString()));
            assertThat(export.exitCode()).as(export.stderr()).isZero();
            List<String> lines = SIEFile.readFile(exported.toFile())
                    .stream().sorted().toList();
            assertThat(lines).anyMatch(line -> line.startsWith("#RAR 0 20260101 20261231"));
            assertThat(lines).anyMatch(line -> line.startsWith("#IB 0 1930 100.00"));
            assertThat(lines).anyMatch(line -> line.startsWith("#IB 0 2440 -100.00"));
            assertThat(lines).noneMatch(line -> line.contains("OLD-P") || line.contains("OLD-U"));
            assertThat(lines).noneMatch(line -> line.contains("999.00"));
            if (type.equals("4")) {
                assertThat(lines).anyMatch(line -> line.startsWith("#VER A 42"));
                assertThat(lines).anyMatch(line -> line.startsWith("#UB 0 1930 225.00"));
                assertThat(lines).anyMatch(line -> line.startsWith("#RES 0 3010 -125.00"));
            } else {
                assertThat(lines).noneMatch(line -> line.startsWith("#VER"));
                assertThat(lines).anyMatch(line -> line.startsWith("#UB 0 1930 100.00"));
            }
            if (!type.equals("1")) {
                assertThat(lines).anyMatch(line -> line.startsWith("#PBUDGET 0 202601 3010 {} -1200.00"));
            }
            try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
                var company = runtime.selectCompany(companyId);
                var year = runtime.selectYear(company, yearId);
                assertThat(year.getLocalFrom()).isEqualTo(LocalDate.of(2026, 1, 1));
                assertThat(year.getLocalTo()).isEqualTo(LocalDate.of(2026, 12, 31));
                assertThat(company.getName()).isNotEqualTo("Ignored company rename");
                assertThat(runtime.getAccounts()).extracting(SSAccount::getNumber)
                        .containsExactly(1930, 2440, 3010, 3740);
                assertThat(runtime.getProjects()).extracting(SSNewProject::getNumber)
                        .containsExactly("NEW-P");
                assertThat(runtime.getResultUnits()).extracting(SSNewResultUnit::getNumber)
                        .containsExactly("NEW-U");
                assertThat(runtime.getYears(company)).filteredOn(y -> y.getId() == previousId)
                        .singleElement().extracting(SSNewAccountingYear::getLocalFrom)
                        .isEqualTo(previousFrom);
            }
            priorExport = execute(concat(priorContext, "sie", "export", "--output", priorOutput.toString(), "--overwrite"));
            assertThat(priorExport.exitCode()).as(priorExport.stderr()).isZero();
            assertThat(SIEFile.readFile(priorOutput.toFile())
                    .stream().filter(line -> !line.startsWith("#OBJEKT")).sorted().toList()).isEqualTo(priorLines);
            assertThat(Files.readString(data.resolve("sie-import.history")))
                    .contains("\t" + type + "\tfalse");
            byte[] history = Files.readAllBytes(data.resolve("sie-import.history"));
            Result duplicate = execute(concat(context, "sie", "import", "--file", input.toString(), "--commit"));
            assertThat(duplicate.exitCode()).isEqualTo(1);
            assertThat(new ObjectMapper().readTree(duplicate.stderr()).path("error").path("code").asText())
                    .isEqualTo("SIE_ALREADY_IMPORTED");
            assertThat(Files.readAllBytes(data.resolve("sie-import.history"))).containsExactly(history);
            Result allowed = execute(concat(context, "sie", "import", "--file", input.toString(),
                    "--commit", "--allow-already-imported"));
            if (type.equals("4")) {
                assertThat(allowed.exitCode()).isEqualTo(1);
                assertThat(allowed.stderr()).contains("containing posted vouchers");
                assertThat(Files.readAllBytes(data.resolve("sie-import.history"))).containsExactly(history);
                Result after = execute(concat(context, "sie", "export", "--output", exported.toString(), "--overwrite"));
                assertThat(after.exitCode()).as(after.stderr()).isZero();
                assertThat(SIEFile.readFile(exported.toFile()).stream().sorted().toList()).isEqualTo(lines);
            } else {
                assertThat(allowed.exitCode()).as(allowed.stderr()).isZero();
            }
            assertThat(Files.readAllBytes(input)).containsExactly(source);
        }
    }

    @Test
    void voucherOnlySieImportsMatchLegacyAndAreAtomicOnNormalizedStorage() throws Exception {
        Path input = temporaryDirectory.resolve("voucher-import.se");
        List<String> expectedExport = null;
        byte[] sourceBytes = null;
        for (boolean normalized : List.of(false, true)) {
            Path data = temporaryDirectory.resolve(normalized ? "sie-import-normalized" : "sie-import-legacy");
            extractLegacyDatabase(data.resolve("db"));
            assertThat(execute("--data-dir", data.toString(), "--format", "json",
                    "database", "migrate").exitCode()).isZero();
            int companyId;
            int yearId;
            int otherNumber;
            String date;
            try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
                var company = runtime.getCompanies().get(0);
                runtime.selectCompany(company.getId());
                var year = runtime.getYears(company).get(0);
                runtime.selectYear(company, year.getId());
                companyId = company.getId();
                yearId = year.getId();
                date = year.getLocalFrom().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
                year.getAccountPlan().setType("BAS95");
                runtime.database().updateAccountingYear(year);
                var project = new se.swedsoft.bookkeeping.data.SSNewProject("IMPORT-P", "Project", "Import");
                var unit = new se.swedsoft.bookkeeping.data.SSNewResultUnit("IMPORT-U", "Unit");
                runtime.database().addProject(project);
                runtime.database().addResultUnit(unit);
                var cash = runtime.getAccounts().stream().filter(account -> account.getNumber() == 1930)
                        .findFirst().orElseThrow();
                var other = runtime.getAccounts().stream().filter(account -> account.getNumber() != 1930)
                        .findFirst().orElseThrow();
                otherNumber = other.getNumber();
                var seed = new se.swedsoft.bookkeeping.data.SSVoucher();
                seed.setNumber(7);
                seed.setLocalDate(year.getLocalFrom());
                seed.setDescription("Existing voucher");
                var debit = new se.swedsoft.bookkeeping.data.SSVoucherRow();
                debit.setAccount(cash);
                debit.setDebet(new java.math.BigDecimal("1.00"));
                var credit = new se.swedsoft.bookkeeping.data.SSVoucherRow();
                credit.setAccount(other);
                credit.setCredit(new java.math.BigDecimal("1.00"));
                seed.addVoucherRow(debit);
                seed.addVoucherRow(credit);
                runtime.database().addVoucher(seed, true);
                assertThat(se.swedsoft.bookkeeping.calc.math.SSVoucherMath.hasVoucher(7)).isTrue();
                assertThat(se.swedsoft.bookkeeping.calc.math.SSVoucherMath.hasVoucher(1010002)).isFalse();
            }
            if (sourceBytes == null) {
                String content = """
                        #FLAGGA 1
                        #SIETYP 4
                        #KONTO 999999 "Ignored by voucher-only import"
                        #VER A 7 %s "Duplicate existing"
                        {
                        #TRANS 1930 {1 IMPORT-U 6 IMPORT-P} 10.25
                        #TRANS %d {} -10.25
                        }
                        #VER A 7 %s "Duplicate within file"
                        {
                        #TRANS 1930 {} 20.00
                        #TRANS %d {} -20.00
                        }
                        #VER B 2 %s "Mapped series"
                        {
                        #TRANS 1930 {} 30.00
                        #TRANS %d {} -30.00
                        }
                        #VER B "" %s "Missing number"
                        {
                        #TRANS 1930 {} 40.00
                        #TRANS %d {} -40.00
                        }
                        """.formatted(date, otherNumber, date, otherNumber, date, otherNumber, date, otherNumber);
                se.swedsoft.bookkeeping.importexport.sie.util.SIEFile.writeFile(input.toFile(), content.lines().toList());
                sourceBytes = Files.readAllBytes(input);
            }
            if (normalized) {
                assertThat(execute("--data-dir", data.toString(), "--format", "json",
                        "database", "normalize").exitCode()).isZero();
            }
            String[] context = {"--data-dir", data.toString(), "--company-id", Integer.toString(companyId),
                    "--year-id", Integer.toString(yearId), "--format", "json"};
            JsonNode before = new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout());
            Result preview = execute(concat(context, "sie", "import", "--file", input.toString(), "--vouchers-only"));
            assertThat(preview.exitCode()).as(preview.stderr()).isZero();
            assertThat(new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout())).isEqualTo(before);
            assertThat(data.resolve("sie-import.history")).doesNotExist();
            Result imported = execute(concat(context, "sie", "import", "--file", input.toString(),
                    "--vouchers-only", "--commit"));
            assertThat(imported.exitCode()).as(imported.stderr()).isZero();
            // Legacy immediate counts use the asynchronous trigger cache; compare durable exports below.
            if (normalized) {
                assertThat(new ObjectMapper().readTree(imported.stdout()).path("voucherCountAfter").asInt()).isEqualTo(5);
            }
            assertThat(Files.readAllBytes(input)).containsExactly(sourceBytes);
            Path output = temporaryDirectory.resolve(normalized ? "import-normalized.se" : "import-legacy.se");
            Result exported = execute(concat(context, "sie", "export", "--output", output.toString()));
            assertThat(exported.exitCode()).as(exported.stderr()).isZero();
            List<String> lines = se.swedsoft.bookkeeping.importexport.sie.util.SIEFile.readFile(output.toFile())
                    .stream().sorted().toList();
            if (!normalized) {
                expectedExport = lines;
                continue;
            }
            assertThat(lines).isEqualTo(expectedExport);
            try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
                var company = runtime.selectCompany(companyId);
                runtime.selectYear(company, yearId);
                assertThat(runtime.getVouchers()).extracting(se.swedsoft.bookkeeping.data.SSVoucher::getNumber)
                        .containsExactly(7, 8, 9, 1010002, 1010003);
                var row = runtime.getVouchers().stream().filter(v -> v.getNumber() == 8)
                        .findFirst().orElseThrow().getRows().get(0);
                assertThat(row.getProject(runtime.getProjects()).getNumber()).isEqualTo("IMPORT-P");
                assertThat(row.getResultUnit(runtime.getResultUnits()).getNumber()).isEqualTo("IMPORT-U");
            }
            JsonNode stored = new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout());
            byte[] history = Files.readAllBytes(data.resolve("sie-import.history"));
            Result duplicate = execute(concat(context, "sie", "import", "--file", input.toString(),
                    "--vouchers-only", "--commit"));
            assertThat(duplicate.exitCode()).isEqualTo(1);
            assertThat(new ObjectMapper().readTree(duplicate.stderr()).path("error").path("code").asText())
                    .isEqualTo("SIE_ALREADY_IMPORTED");
            for (String invalid : List.of(
                    "#VER A 41 " + date + " \"First valid\"\n{\n#TRANS 1930 {} 1.00\n#TRANS "
                            + otherNumber + " {} -1.00\n}\n#VER A 42 " + date
                            + " \"Invalid later\"\n{\n#TRANS 999999 {} 1.00\n}\n",
                    "#VER A 43 " + date + " \"Unclosed\"\n{\n#TRANS 1930 {} 1.00\n")) {
                Path malformed = temporaryDirectory.resolve("invalid-vouchers.se");
                se.swedsoft.bookkeeping.importexport.sie.util.SIEFile.writeFile(malformed.toFile(),
                        ("#SIETYP 4\n" + invalid).lines().toList());
                Result failed = execute(concat(context, "sie", "import", "--file", malformed.toString(),
                        "--vouchers-only", "--commit"));
                assertThat(failed.exitCode()).as(failed.stdout()).isEqualTo(1);
                assertThat(new ObjectMapper().readTree(failed.stderr()).path("error").path("code").asText())
                        .isEqualTo("SIE_IMPORT_FAILED");
                assertThat(new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout()))
                        .isEqualTo(stored);
                assertThat(Files.readAllBytes(data.resolve("sie-import.history"))).containsExactly(history);
            }
            // A replacement referring to undefined accounts must not clear existing data.
            Result replacement = execute(concat(context, "sie", "import", "--file", input.toString(),
                    "--commit", "--allow-already-imported"));
            assertThat(replacement.exitCode()).isEqualTo(1);
            assertThat(new ObjectMapper().readTree(replacement.stderr()).path("error").path("code").asText())
                    .isEqualTo("SIE_IMPORT_FAILED");
            assertThat(new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout())).isEqualTo(stored);
            assertThat(Files.readAllBytes(data.resolve("sie-import.history"))).containsExactly(history);
            // Force a database failure after the first write to prove the whole transaction rolls back.
            try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
                var company = runtime.selectCompany(companyId);
                var year = runtime.selectYear(company, yearId);
                var cash = runtime.getAccounts().stream().filter(account -> account.getNumber() == 1930)
                        .findFirst().orElseThrow();
                var batchVoucher = new se.swedsoft.bookkeeping.data.SSVoucher();
                batchVoucher.setNumber(1010004);
                batchVoucher.setLocalDate(year.getLocalFrom());
                var row = new se.swedsoft.bookkeeping.data.SSVoucherRow();
                row.setAccount(cash);
                row.setDebet(new java.math.BigDecimal("1.00"));
                batchVoucher.addVoucherRow(row);
                org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> runtime.addSieVouchers(List.of(batchVoucher, batchVoucher)))
                        .isInstanceOf(java.sql.SQLException.class);
            }
            assertThat(new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout())).isEqualTo(stored);
            Result allowed = execute(concat(context, "sie", "import", "--file", input.toString(),
                    "--vouchers-only", "--commit", "--allow-already-imported"));
            assertThat(allowed.exitCode()).as(allowed.stderr()).isZero();
            assertThat(new ObjectMapper().readTree(allowed.stdout()).path("voucherCountAfter").asInt()).isEqualTo(9);
            assertThat(Files.readAllBytes(input)).containsExactly(sourceBytes);
        }
    }

    @Test
    void emptyNormalizedSieExportUsesYearStartWithoutPreviousYear() throws Exception {
        Path data = temporaryDirectory.resolve("empty-normalized-sie-data");
        extractLegacyDatabase(data.resolve("db"));
        assertThat(execute("--data-dir", data.toString(), "--format", "json",
                "database", "normalize").exitCode()).isZero();
        try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
            var company = runtime.getCompanies().get(0);
            runtime.selectCompany(company.getId());
            var year = runtime.getYears(company).get(0);
            runtime.selectYear(company, year.getId());
            var context = runtime.sieExportContext(company, year);
            assertThat(context.previousYear()).isNull();
            assertThat(context.year().getVouchers()).isEmpty();
            var exporter = new se.swedsoft.bookkeeping.importexport.sie.SSSIEExporter(
                    se.swedsoft.bookkeeping.importexport.sie.util.SIEType.SIE_2);
            exporter.setContext(context);
            assertThat(exporter.getCoverageDate()).isEqualTo(year.getLocalFrom());
            Path output = temporaryDirectory.resolve("empty-normalized.se");
            exporter.exportSIE(output.toFile());
            List<String> lines = se.swedsoft.bookkeeping.importexport.sie.util.SIEFile.readFile(output.toFile());
            assertThat(lines).anyMatch(line -> line.startsWith("#OMFATTN"));
            assertThat(lines).noneMatch(line -> line.startsWith("#RAR -1"));
        }
    }

    @Test
    void allSieExportTypesMatchLegacyOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-sie-data");
        extractLegacyDatabase(data.resolve("db"));
        assertThat(execute("--data-dir", data.toString(), "--format", "json",
                "database", "migrate").exitCode()).isZero();
        int companyId;
        int yearId;
        try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
            var company = runtime.getCompanies().get(0);
            runtime.selectCompany(company.getId());
            var year = runtime.getYears(company).get(0);
            runtime.selectYear(company, year.getId());
            companyId = company.getId();
            yearId = year.getId();
            var address = new se.swedsoft.bookkeeping.data.SSAddress();
            address.setName("SIE Contact");
            address.setAddress1("Export street 42");
            address.setZipCode("12345");
            address.setCity("Export City");
            company.setAddress(address);
            company.setPhone("123-456");
            // Non-default rounding account proves the normalized company mapping is loaded.
            company.getDefaultAccounts().put(
                    se.swedsoft.bookkeeping.data.common.SSDefaultAccount.Rounding, 1930);
            runtime.database().updateCompany(company);
            var project = new se.swedsoft.bookkeeping.data.SSNewProject("SIE-P", "SIE project", "Export");
            var unit = new se.swedsoft.bookkeeping.data.SSNewResultUnit("SIE-U", "SIE unit");
            runtime.database().addProject(project);
            runtime.database().addResultUnit(unit);
            // Old serialized type objects may have an unnamed schema; use a valid named chart.
            year.getAccountPlan().setType("BAS95");
            var accounts = runtime.getAccounts();
            var cash = accounts.stream().filter(a -> a.getNumber() == 1930).findFirst().orElseThrow();
            var other = accounts.stream().filter(a -> a.getNumber() != 1930).findFirst().orElseThrow();
            year.setInBalance(new java.util.HashMap<>(Map.of(cash, new java.math.BigDecimal("100.00"),
                    other, new java.math.BigDecimal("-100.00"))));
            var month = se.swedsoft.bookkeeping.data.SSMonth.splitYearIntoMonths(year).get(0);
            year.getBudget().getBudget().get(month).put(other, new java.math.BigDecimal("123.45"));
            runtime.database().updateAccountingYear(year);
            var voucher = new se.swedsoft.bookkeeping.data.SSVoucher();
            voucher.setLocalDate(year.getLocalFrom());
            voucher.setDescription("SIE export rounding");
            var debit = new se.swedsoft.bookkeeping.data.SSVoucherRow();
            debit.setAccount(cash);
            debit.setDebet(new java.math.BigDecimal("10.005"));
            debit.setProject(project);
            debit.setResultUnit(unit);
            voucher.addVoucherRow(debit);
            for (int i = 0; i < 2; i++) {
                var credit = new se.swedsoft.bookkeeping.data.SSVoucherRow();
                credit.setAccount(other);
                credit.setCredit(new java.math.BigDecimal("5.0025"));
                voucher.addVoucherRow(credit);
            }
            runtime.addVoucher(voucher);
            // Add an adjacent prior year with its own opening balances and budget.
            var previous = new se.swedsoft.bookkeeping.data.SSNewAccountingYear();
            previous.setLocalTo(year.getLocalFrom().minusDays(1));
            previous.setLocalFrom(year.getLocalFrom().minusYears(1));
            previous.setAccountPlan(new se.swedsoft.bookkeeping.data.SSAccountPlan(year.getAccountPlan()));
            previous.setInBalance(new java.util.HashMap<>(Map.of(cash, new java.math.BigDecimal("200.00"),
                    other, new java.math.BigDecimal("-200.00"))));
            var previousMonth = se.swedsoft.bookkeeping.data.SSMonth.splitYearIntoMonths(previous).get(0);
            previous.getBudget().getBudget().get(previousMonth).put(other, new java.math.BigDecimal("456.78"));
            runtime.database().addAccountingYear(previous);
        }
        String[] context = {"--data-dir", data.toString(), "--company-id", Integer.toString(companyId),
                "--year-id", Integer.toString(yearId), "--format", "json"};
        Map<String, List<String>> expected = new java.util.LinkedHashMap<>();
        for (String type : List.of("1", "2", "3", "4E")) {
            Path output = temporaryDirectory.resolve("legacy-" + type + ".se");
            Result exported = execute(concat(context, "sie", "export", "--type", type,
                    "--output", output.toString(), "--allow-rounding-adjustments"));
            assertThat(exported.exitCode()).as(exported.stderr()).isZero();
            expected.put(type, se.swedsoft.bookkeeping.importexport.sie.util.SIEFile.readFile(output.toFile())
                    .stream().sorted().toList());
        }
        assertThat(execute("--data-dir", data.toString(), "--format", "json",
                "database", "normalize").exitCode()).isZero();
        JsonNode before = new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout());
        for (String type : expected.keySet()) {
            Path output = temporaryDirectory.resolve("normalized-" + type + ".se");
            Result exported = execute(concat(context, "sie", "export", "--type", type,
                    "--output", output.toString(), "--allow-rounding-adjustments"));
            assertThat(exported.exitCode()).as(exported.stderr()).isZero();
            List<String> lines = se.swedsoft.bookkeeping.importexport.sie.util.SIEFile.readFile(output.toFile());
            // Map iteration order is unspecified; compare the complete multiset of exported lines.
            assertThat(lines.stream().sorted().toList()).as("SIE type %s", type).isEqualTo(expected.get(type));
            if (type.equals("4E")) {
                assertThat(lines).anyMatch(line -> line.startsWith("#ADRESS") && line.contains("Export street"));
                assertThat(lines).anyMatch(line -> line.startsWith("#RAR -1"));
                assertThat(lines).anyMatch(line -> line.startsWith("#PBUDGET -1") && line.contains("456.78"));
                assertThat(lines).anyMatch(line -> line.startsWith("#PBUDGET 0") && line.contains("123.45"));
                assertThat(lines).anyMatch(line -> line.startsWith("#TRANS") && line.contains("SIE-P"));
                assertThat(new ObjectMapper().readTree(exported.stdout()).path("roundingAdjustments").size())
                        .isEqualTo(1);
            }
        }
        Path rejected = temporaryDirectory.resolve("unapproved-sie.se");
        Result unapproved = execute(concat(context, "sie", "export", "--output", rejected.toString()));
        assertThat(unapproved.exitCode()).isEqualTo(1);
        assertThat(rejected).doesNotExist();
        assertThat(new ObjectMapper().readTree(execute(concat(context, "voucher", "list")).stdout()))
                .isEqualTo(before);
        Result existing = execute(concat(context, "sie", "export", "--output",
                temporaryDirectory.resolve("normalized-4E.se").toString(), "--allow-rounding-adjustments"));
        assertThat(existing.exitCode()).isEqualTo(1);
        assertThat(new ObjectMapper().readTree(existing.stderr()).path("error").path("code").asText())
                .isEqualTo("OUTPUT_EXISTS");
    }

    @Test
    void vatReportAndSettlementWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-vat-data");
        extractLegacyDatabase(data.resolve("db"));
        assertThat(execute("--data-dir", data.toString(), "--format", "json",
                "database", "migrate").exitCode()).isZero();
        Result companies = execute("--data-dir", data.toString(), "--format", "json", "company", "list");
        String companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asText();
        Result years = execute("--data-dir", data.toString(), "--company-id", companyId,
                "--format", "json", "year", "list");
        JsonNode year = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        String yearId = year.path("id").asText();
        String from = year.path("from").asText();
        String to = year.path("to").asText();
        String[] context = {"--data-dir", data.toString(), "--company-id", companyId,
                "--year-id", yearId, "--format", "json"};
        int salesAccount;
        int inputVatAccount;
        int outputVatAccount;
        try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
            var company = runtime.selectCompany(Integer.parseInt(companyId));
            runtime.selectYear(company, Integer.parseInt(yearId));
            salesAccount = runtime.getAccounts().stream().filter(a -> "MP1".equals(a.getVATCode()))
                    .findFirst().orElseThrow().getNumber();
            inputVatAccount = runtime.getAccounts().stream().filter(a -> "I".equals(a.getVATCode()))
                    .findFirst().orElseThrow().getNumber();
            outputVatAccount = runtime.getAccounts().stream().filter(a -> "U1".equals(a.getVATCode()))
                    .findFirst().orElseThrow().getNumber();
        }
        Path voucher = temporaryDirectory.resolve("vat-voucher.json");
        Files.writeString(voucher, """
                {"date":"%s","description":"VAT migration regression",
                 "rows":[{"account":1930,"debit":125.75},{"account":%d,"credit":100.00},
                         {"account":%d,"credit":25.75},
                         {"account":%d,"debit":10.25},{"account":1930,"credit":10.25}]}
                """.formatted(from, salesAccount, outputVatAccount, inputVatAccount));
        Result created = execute(concat(context, "voucher", "create", "--file", voucher.toString()));
        assertThat(created.exitCode()).as(created.stderr()).isZero();
        Result second = execute(concat(context, "voucher", "create", "--file", voucher.toString()));
        assertThat(second.exitCode()).as(second.stderr()).isZero();
        Result legacyReport = execute(concat(context, "vat", "report"));
        Result legacyPlan = execute(concat(context, "vat", "settle", "--from", from, "--to", to));
        assertThat(legacyReport.exitCode()).as(legacyReport.stderr()).isZero();
        assertThat(legacyPlan.exitCode()).as(legacyPlan.stderr()).isZero();
        java.util.Map<String, String> legacyPdfs = new java.util.LinkedHashMap<>();
        for (String command : List.of("report", "control")) {
            for (int start : command.equals("report") ? List.of(1) : List.of(1, 2, 0, 999)) {
                String key = command + "-" + start;
                Path pdf = temporaryDirectory.resolve("legacy-vat-" + key + ".pdf");
                String[] arguments = vatPdfArguments(context, command, start, pdf);
                Result exported = execute(arguments);
                assertThat(exported.exitCode()).as(exported.stderr()).isZero();
                legacyPdfs.put(key, pdfText(pdf));
            }
        }
        assertThat(execute("--data-dir", data.toString(), "--format", "json",
                "database", "normalize").exitCode()).isZero();
        Result report = execute(concat(context, "vat", "report"));
        assertThat(report.exitCode()).as(report.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(report.stdout()))
                .isEqualTo(new ObjectMapper().readTree(legacyReport.stdout()));
        for (String command : List.of("report", "control")) {
            for (int start : command.equals("report") ? List.of(1) : List.of(1, 2, 0, 999)) {
                String key = command + "-" + start;
                Path pdf = temporaryDirectory.resolve("normalized-vat-" + key + ".pdf");
                String[] arguments = vatPdfArguments(context, command, start, pdf);
                Result exported = execute(arguments);
                assertThat(exported.exitCode()).as(exported.stderr()).isZero();
                assertThat(pdfText(pdf)).isEqualTo(legacyPdfs.get(key));
                byte[] original = Files.readAllBytes(pdf);
                assertThat(execute(arguments).exitCode()).isEqualTo(1);
                assertThat(Files.readAllBytes(pdf)).isEqualTo(original);
                Result overwritten = execute(concat(arguments, "--overwrite"));
                assertThat(overwritten.exitCode()).as(overwritten.stderr()).isZero();
                assertThat(SSDB.getInstance().getCurrentCompany()).isNull();
                assertThat(SSDB.getInstance().getCurrentYear()).isNull();
            }
        }
        JsonNode before = new ObjectMapper().readTree(execute(concat(context, "voucher", "list"))
                .stdout()).path("vouchers");
        int count = before.size();
        Result preview = execute(concat(context, "vat", "settle", "--from", from, "--to", to));
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(preview.stdout()))
                .isEqualTo(new ObjectMapper().readTree(legacyPlan.stdout()));
        assertThat(new ObjectMapper().readTree(execute(concat(context, "voucher", "list"))
                .stdout()).path("vouchers").size()).isEqualTo(count);
        for (int attempt = 0; attempt < 2; attempt++) {
            Result refused = execute(concat(context, "vat", "settle", "--from", from, "--to", to, "--commit"));
            assertThat(refused.exitCode()).isEqualTo(1);
            assertThat(new ObjectMapper().readTree(refused.stderr()).at("/error/code").asText())
                    .isEqualTo("VAT_SETTLEMENT_APPROVAL_REQUIRED");
            assertThat(new ObjectMapper().readTree(execute(concat(context, "voucher", "list"))
                    .stdout()).path("vouchers")).isEqualTo(before);
        }
        Result afterRefusal = execute(concat(context, "vat", "settle", "--from", from, "--to", to));
        assertThat(afterRefusal.exitCode()).as(afterRefusal.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(afterRefusal.stdout()))
                .isEqualTo(new ObjectMapper().readTree(preview.stdout()));
        for (String command : List.of("report", "control")) {
            Path output = temporaryDirectory.resolve("vat-" + command + ".pdf");
            Result pdf = execute(concat(context, "vat", command, "--output", output.toString()));
            assertThat(pdf.exitCode()).as(pdf.stderr()).isZero();
            assertThat(Files.size(output)).isPositive();
        }
    }

    @Test
    void financialReportsWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-reports-data");
        extractLegacyDatabase(data.resolve("db"));

        // The v1.0.1 fixture is data format 1; migrate the engine before legacy access.
        assertThat(execute("--data-dir", data.toString(), "--format", "json",
                "database", "migrate").exitCode()).isZero();

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode firstYear = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        int yearId = firstYear.path("id").asInt();
        String yearFrom = firstYear.path("from").asText();
        String[] legacyContext = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};

        // One balanced voucher in legacy mode so the reports have period activity.
        Result accounts = execute(concat(legacyContext, "account", "list"));
        JsonNode accountList = new ObjectMapper().readTree(accounts.stdout()).path("accounts");
        int firstAccount = accountList.get(0).path("number").asInt();
        int secondAccount = accountList.get(1).path("number").asInt();
        Path voucherFile = temporaryDirectory.resolve("report-voucher.json");
        Files.writeString(voucherFile, String.format(
                "{\"date\":\"%s\",\"description\":\"Report voucher\",\"rows\":["
                        + "{\"account\":%d,\"debit\":100.00},"
                        + "{\"account\":%d,\"credit\":100.00}]}",
                yearFrom, firstAccount, secondAccount));
        assertThat(execute(concat(legacyContext, "voucher", "create", "--file",
                voucherFile.toString())).exitCode()).isZero();

        // Legacy report outputs as the reference.
        JsonNode legacyTrialBalance = new ObjectMapper().readTree(
                execute(concat(legacyContext, "trial-balance")).stdout());
        JsonNode legacyBalanceSheet = new ObjectMapper().readTree(
                execute(concat(legacyContext, "balance-sheet")).stdout());
        JsonNode legacyIncomeStatement = new ObjectMapper().readTree(
                execute(concat(legacyContext, "income-statement")).stdout());
        JsonNode legacyLedger = new ObjectMapper().readTree(execute(concat(legacyContext,
                "general-ledger", "--account", Integer.toString(firstAccount))).stdout());
        JsonNode legacyBalance = new ObjectMapper().readTree(execute(concat(legacyContext,
                "account", "balance", Integer.toString(firstAccount))).stdout());

        java.util.Map<String, String> legacyPdfText = new java.util.LinkedHashMap<>();
        for (String report : java.util.List.of("balance-sheet", "general-ledger", "income-statement")) {
            Path pdf = temporaryDirectory.resolve("legacy-" + report + ".pdf");
            Result exported = report.equals("general-ledger")
                    ? execute(concat(legacyContext, report, "--account", Integer.toString(firstAccount),
                            "--from", yearFrom, "--to", yearFrom, "--output", pdf.toString()))
                    : report.equals("balance-sheet")
                            ? execute(concat(legacyContext, report, "--date", yearFrom, "--output", pdf.toString()))
                            : execute(concat(legacyContext, report, "--from", yearFrom, "--to", yearFrom,
                                    "--output", pdf.toString()));
            assertThat(exported.exitCode()).as(exported.stderr()).isZero();
            legacyPdfText.put(report, pdfText(pdf));
        }
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};

        Result trialBalance = execute(concat(context, "trial-balance"));
        assertThat(trialBalance.exitCode()).as(trialBalance.stderr()).isZero();
        JsonNode trialBalanceJson = new ObjectMapper().readTree(trialBalance.stdout());
        assertThat(trialBalanceJson).isEqualTo(legacyTrialBalance);
        assertThat(trialBalanceJson.path("debitTotal").decimalValue())
                .isEqualByComparingTo(trialBalanceJson.path("creditTotal").decimalValue());

        Result balanceSheet = execute(concat(context, "balance-sheet"));
        assertThat(balanceSheet.exitCode()).as(balanceSheet.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(balanceSheet.stdout())).isEqualTo(legacyBalanceSheet);

        Result incomeStatement = execute(concat(context, "income-statement"));
        assertThat(incomeStatement.exitCode()).as(incomeStatement.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(incomeStatement.stdout()))
                .isEqualTo(legacyIncomeStatement);

        Result ledger = execute(concat(context, "general-ledger", "--account",
                Integer.toString(firstAccount)));
        assertThat(ledger.exitCode()).as(ledger.stderr()).isZero();
        JsonNode ledgerJson = new ObjectMapper().readTree(ledger.stdout());
        assertThat(ledgerJson).isEqualTo(legacyLedger);
        assertThat(ledgerJson.path("rows").toString()).contains("Report voucher");

        Result balance = execute(concat(context, "account", "balance",
                Integer.toString(firstAccount)));
        assertThat(balance.exitCode()).as(balance.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(balance.stdout())).isEqualTo(legacyBalance);

        // Text output works on normalized storage too.
        Result trialBalanceText = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "trial-balance");
        assertThat(trialBalanceText.exitCode()).as(trialBalanceText.stderr()).isZero();
        assertThat(trialBalanceText.stdout()).contains("TOTAL");

        for (String report : legacyPdfText.keySet()) {
            Path pdf = temporaryDirectory.resolve("normalized-" + report + ".pdf");
            Result exported = report.equals("general-ledger")
                    ? execute(concat(context, report, "--account", Integer.toString(firstAccount),
                            "--from", yearFrom, "--to", yearFrom, "--output", pdf.toString()))
                    : report.equals("balance-sheet")
                            ? execute(concat(context, report, "--date", yearFrom, "--output", pdf.toString()))
                            : execute(concat(context, report, "--from", yearFrom, "--to", yearFrom,
                                    "--output", pdf.toString()));
            assertThat(exported.exitCode()).as(exported.stderr()).isZero();
            assertThat(pdfText(pdf)).isEqualTo(legacyPdfText.get(report));
            byte[] original = Files.readAllBytes(pdf);
            assertThat(original).startsWith("%PDF-".getBytes(StandardCharsets.US_ASCII));
            String[] arguments = report.equals("general-ledger")
                    ? concat(context, report, "--account", Integer.toString(firstAccount),
                            "--output", pdf.toString())
                    : concat(context, report, "--output", pdf.toString());
            assertThat(execute(arguments).exitCode()).isEqualTo(1);
            assertThat(Files.readAllBytes(pdf)).isEqualTo(original);
            Result overwritten = execute(concat(arguments, "--overwrite"));
            assertThat(overwritten.exitCode()).as(overwritten.stderr()).isZero();
            assertThat(SSDB.getInstance().getCurrentCompany()).isNull();
            assertThat(SSDB.getInstance().getCurrentYear()).isNull();
        }
    }

    @Test
    void invoiceCreateListAndShowWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-invoice-data");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode yearNode = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        int yearId = yearNode.path("id").asInt();
        String yearFrom = yearNode.path("from").asText();
        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        Result accounts = execute(concat(context, "account", "list"));
        int salesAccount = new ObjectMapper().readTree(accounts.stdout())
                .path("accounts").get(0).path("number").asInt();

        Path customerFile = temporaryDirectory.resolve("invoice-customer.json");
        Files.writeString(customerFile, "{\"number\":\"K100\",\"name\":\"Fakturakund AB\"}");
        assertThat(execute(concat(context, "customer", "create", "--file",
                customerFile.toString())).exitCode()).isZero();

        Path invoiceFile = temporaryDirectory.resolve("normalized-invoice.json");
        Files.writeString(invoiceFile, String.format(
                "{\"customerNumber\":\"K100\",\"date\":\"%s\",\"rows\":["
                        + "{\"description\":\"Konsultarbete\",\"quantity\":2,\"unitPrice\":500,"
                        + "\"vatRate\":25,\"salesAccount\":%d}]}", yearFrom, salesAccount));
        var preview = checkedJson(context, "invoice", "validate", "--file", invoiceFile.toString());
        Path outsideYear = Files.writeString(temporaryDirectory.resolve("outside-year-invoice.json"),
                Files.readString(invoiceFile).replace(yearFrom, LocalDate.parse(yearFrom).minusDays(1).toString()));
        var refused = execute(concat(context, "invoice", "create", "--file", outsideYear.toString()));
        assertThat(refused.exitCode()).isNotZero();
        assertThat(new ObjectMapper().readTree(refused.stderr()).at("/error/code").asText()).isEqualTo("INVOICE_INVALID");
        Result created = execute(concat(context, "invoice", "create", "--file",
                invoiceFile.toString()));
        assertThat(created.exitCode()).as(created.stderr()).isZero();
        JsonNode createdJson = new ObjectMapper().readTree(created.stdout());
        int invoiceNumber = createdJson.path("number").asInt();
        assertThat(invoiceNumber).isPositive().isEqualTo(preview.required("number").asInt());
        assertThat(createdJson.path("total").asText()).isEqualTo("1250.00");
        // Details are built before the number is assigned, matching legacy create output.
        assertThat(createdJson.path("balance").isNull()).isTrue();

        Result listed = execute(concat(context, "invoice", "list"));
        assertThat(listed.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(listed.stdout()).path("invoices"))
                .anySatisfy(invoice -> {
                    assertThat(invoice.path("number").asInt()).isEqualTo(invoiceNumber);
                    assertThat(invoice.path("customerName").asText()).isEqualTo("Fakturakund AB");
                    assertThat(invoice.path("total").asText()).isEqualTo("1250.00");
                });

        Result shown = execute(concat(context, "invoice", "show",
                Integer.toString(invoiceNumber)));
        assertThat(shown.exitCode()).as(shown.stderr()).isZero();
        JsonNode details = new ObjectMapper().readTree(shown.stdout());
        assertThat(details.path("rowCount").asInt()).isEqualTo(1);
        assertThat(details.path("rows").get(0).path("description").asText())
                .isEqualTo("Konsultarbete");
        assertThat(details.path("rows").get(0).path("account").asInt()).isEqualTo(salesAccount);
    }

    @Test
    void creditInvoiceAndInpaymentReadsWorkOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-credit-data");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout())
                .path("years").get(0).path("id").asInt();
        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};

        Result credits = execute(concat(context, "credit-invoice", "list"));
        assertThat(credits.exitCode()).as(credits.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(credits.stdout()).has("creditInvoices")).isTrue();

        Result inpayments = execute(concat(context, "inpayment", "list"));
        assertThat(inpayments.exitCode()).as(inpayments.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(inpayments.stdout()).has("inpayments")).isTrue();

        // Crediting an unbooked invoice must fail validation through the ported path, not
        // with a storage error.
        Path customerFile = temporaryDirectory.resolve("credit-customer.json");
        Files.writeString(customerFile, "{\"number\":\"K200\",\"name\":\"Kreditkund AB\"}");
        execute(concat(context, "customer", "create", "--file", customerFile.toString()));
        Result accounts = execute(concat(context, "account", "list"));
        int salesAccount = new ObjectMapper().readTree(accounts.stdout())
                .path("accounts").get(0).path("number").asInt();
        Result yearInfo = execute(concat(context, "year", "list"));
        String yearFrom = new ObjectMapper().readTree(yearInfo.stdout())
                .path("years").get(0).path("from").asText();
        Path invoiceFile = temporaryDirectory.resolve("credit-invoice.json");
        Files.writeString(invoiceFile, String.format(
                "{\"customerNumber\":\"K200\",\"date\":\"%s\",\"rows\":["
                        + "{\"description\":\"Rad\",\"quantity\":1,\"unitPrice\":100,"
                        + "\"vatRate\":25,\"salesAccount\":%d}]}", yearFrom, salesAccount));
        Result invoice = execute(concat(context, "invoice", "create", "--file",
                invoiceFile.toString()));
        int invoiceNumber = new ObjectMapper().readTree(invoice.stdout()).path("number").asInt();

        Path creditFile = temporaryDirectory.resolve("credit-input.json");
        Files.writeString(creditFile, String.format("{\"invoiceNumber\":%d,\"date\":\"%s\",\"amount\":100}",
                invoiceNumber, yearFrom));
        Result credit = execute(concat(context, "credit-invoice", "create", "--file",
                creditFile.toString()));
        assertThat(credit.exitCode()).isEqualTo(1);
        assertThat(new ObjectMapper().readTree(credit.stderr()).at("/error/code").asText())
                .isEqualTo("CREDIT_INVOICE_INVALID");
        assertThat(credit.stderr()).doesNotContain("NORMALIZED_STORAGE_UNSUPPORTED");
    }

    @Test
    void normalizedCreditCorrectionReservesRemainingBalanceAndPostsSeparately() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-credit-workflow");
        extractLegacyDatabase(data.resolve("db"));
        Result normalized = execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");
        assertThat(normalized.exitCode()).as(normalized.stderr()).isZero();
        ObjectMapper mapper = new ObjectMapper();
        int company = mapper.readTree(execute("--data-dir", data.toString(), "--format", "json",
                "company", "list").stdout()).path("companies").get(0).path("id").asInt();
        JsonNode year = mapper.readTree(execute("--data-dir", data.toString(), "--company-id", Integer.toString(company),
                "--format", "json", "year", "list").stdout()).path("years").get(0);
        String date = year.path("from").asText();
        String[] context = {"--data-dir", data.toString(), "--company-id", Integer.toString(company),
                "--year-id", year.path("id").asText(), "--format", "json"};
        int sales = 3011;
        String[] receivableLedger = {"general-ledger", "--account", "1510", "--from", date, "--to", date};
        JsonNode receivableBefore = checkedJson(context, receivableLedger);
        Path customer = temporaryDirectory.resolve("correction-customer.json");
        Files.writeString(customer, "{\"number\":\"CORRECTION\",\"name\":\"Correction customer\"}");
        assertThat(execute(concat(context, "customer", "create", "--file", customer.toString())).exitCode()).isZero();
        Path invoice = temporaryDirectory.resolve("correction-invoice.json");
        Files.writeString(invoice, String.format("{\"customerNumber\":\"CORRECTION\",\"date\":\"%s\",\"rows\":["
                + "{\"description\":\"Service\",\"quantity\":1,\"unitPrice\":100,\"vatRate\":0,\"salesAccount\":%d}]}", date, sales));
        Result created = execute(concat(context, "invoice", "create", "--file", invoice.toString()));
        assertThat(created.exitCode()).as(created.stderr()).isZero();
        int number = mapper.readTree(created.stdout()).path("number").asInt();
        Result booked = execute(concat(context, "invoice", "journal", "--from", date, "--to", date, "--commit"));
        assertThat(booked.exitCode()).as(booked.stderr()).isZero();
        Path payment = temporaryDirectory.resolve("correction-payment.json");
        Files.writeString(payment, String.format("{\"date\":\"%s\",\"text\":\"Partial payment\","
                + "\"rows\":[{\"invoiceNumber\":%d,\"amount\":25}]}", date, number));
        JsonNode paymentPreview = checkedJson(context, "inpayment", "validate", "--file", payment.toString());
        assertThat(paymentPreview.required("dryRun").asBoolean()).isTrue();
        assertThat(paymentPreview.required("created").asBoolean()).isFalse();
        assertThat(checkedJson(context, "invoice", "show", Integer.toString(number))
                .required("balance").asText()).isEqualTo("100.00");
        Path outsideYear = Files.writeString(temporaryDirectory.resolve("outside-year-payment.json"),
                Files.readString(payment).replace(date, LocalDate.parse(date).minusDays(1).toString()));
        Result refused = execute(concat(context, "inpayment", "create", "--file", outsideYear.toString()));
        assertThat(refused.exitCode()).isNotZero();
        assertThat(mapper.readTree(refused.stderr()).at("/error/code").asText()).isEqualTo("OUTPAYMENT_INVALID");
        assertThat(refused.stderr()).contains("within the selected accounting year");
        Result paid = execute(concat(context, "inpayment", "create", "--file", payment.toString()));
        assertThat(paid.exitCode()).as(paid.stderr()).isZero();
        int paymentNumber = mapper.readTree(paid.stdout()).required("number").asInt();
        assertThat(paymentNumber).isEqualTo(paymentPreview.required("number").asInt());
        JsonNode pending = checkedJson(context, "inpayment", "show", Integer.toString(paymentNumber));
        assertThat(pending.required("entered").asBoolean()).isFalse();
        assertThat(pending.at("/rows/0/invoiceNumber").asInt()).isEqualTo(number);
        assertThat(pending.at("/rows/0/amount").asText()).isEqualTo("25.00");
        assertThat(checkedJson(context, "invoice", "show", Integer.toString(number))
                .required("balance").asText()).isEqualTo("75.00");
        assertPaymentJournalRejectsCrossYearPeriod(context, "inpayment", paymentNumber, date);
        assertPaymentJournalRejectsMissingAccounts(data, context, "inpayment", paymentNumber, date, "CustomerClaim");
        assertPaymentJournalRollsBackOnLedgerFailure(data, context, "inpayment", paymentNumber, date);
        JsonNode paymentJournal = checkedJson(context, "inpayment", "journal", "--from", date, "--to", date, "--commit");
        assertThat(paymentJournal.required("inpaymentNumbers").get(0).asInt()).isEqualTo(paymentNumber);
        assertThat(checkedJson(context, "inpayment", "show", Integer.toString(paymentNumber))
                .required("entered").asBoolean()).isTrue();
        assertJournalPosting(context, paymentJournal, 1930, 1510, "25.00");
        int ledgerCount = mapper.readTree(execute(concat(context, "voucher", "list")).stdout()).path("vouchers").size();
        int creditCount = mapper.readTree(execute(concat(context, "credit-invoice", "list")).stdout()).path("count").asInt();
        Path correction = temporaryDirectory.resolve("correction-credit.json");
        Files.writeString(correction, String.format("{\"invoiceNumber\":%d,\"date\":\"%s\",\"amount\":75}", number, date));
        Result preview = execute(concat(context, "credit-invoice", "validate", "--file", correction.toString()));
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(mapper.readTree(preview.stdout()).path("created").asBoolean()).isFalse();
        assertThat(mapper.readTree(execute(concat(context, "credit-invoice", "list")).stdout()).path("count").asInt())
                .isEqualTo(creditCount);
        Result credit = execute(concat(context, "credit-invoice", "create", "--file", correction.toString()));
        assertThat(credit.exitCode()).as(credit.stderr()).isZero();
        JsonNode result = mapper.readTree(credit.stdout());
        assertThat(result.path("entered").asBoolean()).isFalse();
        assertThat(result.path("creditingInvoiceNumber").asInt()).isEqualTo(number);
        assertThat(new java.math.BigDecimal(result.path("total").asText())).isEqualByComparingTo("75");
        assertThat(result.path("voucher").size()).isZero(); // no implicit legacy voucher generation
        assertThat(mapper.readTree(execute(concat(context, "voucher", "list")).stdout()).path("vouchers").size())
                .isEqualTo(ledgerCount);
        Result duplicate = execute(concat(context, "credit-invoice", "create", "--file", correction.toString()));
        assertThat(duplicate.exitCode()).isEqualTo(1);
        assertThat(mapper.readTree(duplicate.stderr()).at("/error/code").asText()).isEqualTo("CREDIT_INVOICE_INVALID");
        Result journal = execute(concat(context, "credit-invoice", "journal", "--from", date, "--to", date, "--commit"));
        assertThat(journal.exitCode()).as(journal.stderr()).isZero();
        assertJournalPosting(context, mapper.readTree(booked.stdout()), 1510, sales, "100.00");
        JsonNode creditJournal = mapper.readTree(journal.stdout());
        assertThat(creditJournal.required("debitTotal").asText()).isEqualTo("75.00");
        assertThat(creditJournal.required("creditTotal").asText()).isEqualTo("75.00");
        assertJournalPosting(context, creditJournal, sales, 1510, "75.00");
        JsonNode source = mapper.readTree(execute(concat(context, "invoice", "show", Integer.toString(number))).stdout());
        assertThat(source.path("entered").asBoolean()).isTrue();
        assertThat(new java.math.BigDecimal(source.path("total").asText())).isEqualByComparingTo("100");
        assertThat(new java.math.BigDecimal(source.path("balance").asText())).isEqualByComparingTo("0");
        assertLedgerReconciles(context, receivableLedger, receivableBefore, Map.of(
                mapper.readTree(booked.stdout()).required("voucherNumber").asInt(), new BigDecimal("100.00"),
                paymentJournal.required("voucherNumber").asInt(), new BigDecimal("-25.00"),
                mapper.readTree(journal.stdout()).required("voucherNumber").asInt(), new BigDecimal("-75.00")));
    }

    private void assertPaymentJournalRejectsCrossYearPeriod(String[] context, String kind,
            int paymentNumber, String firstDay) throws Exception {
        JsonNode vouchers = checkedJson(context, "voucher", "list").required("vouchers");
        JsonNode payment = checkedJson(context, kind, "show", Integer.toString(paymentNumber));
        String[] period = {kind, "journal", "--from", firstDay, "--to", firstDay};
        JsonNode preview = checkedJson(context, period);
        String[] crossYear = concat(context, kind, "journal", "--from",
                LocalDate.parse(firstDay).minusDays(1).toString(), "--to", firstDay);
        for (String[] args : List.of(crossYear, concat(crossYear, "--commit"))) {
            Result rejected = execute(args);
            assertThat(rejected.exitCode()).as(rejected.stdout()).isEqualTo(1);
            assertThat(rejected.stderr()).contains("Payment journal period must be within the selected accounting year");
        }
        assertThat(checkedJson(context, "voucher", "list").required("vouchers")).isEqualTo(vouchers);
        assertThat(checkedJson(context, kind, "show", Integer.toString(paymentNumber))).isEqualTo(payment);
        assertThat(checkedJson(context, period)).isEqualTo(preview);
    }

    private void assertPaymentJournalRejectsMissingAccounts(Path data, String[] context, String kind,
            int paymentNumber, String date, String accountType) throws Exception {
        JsonNode before = checkedJson(context, "voucher", "list").required("vouchers");
        int journalNumber = checkedJson(context, kind, "journal", "--from", date, "--to", date)
                .required("journalNumber").asInt();
        String url = "jdbc:hsqldb:file:" + data.resolve("db/JFSDB") + ";ifexists=true;shutdown=true";
        String key = kind + "_id=(SELECT id FROM " + kind + " WHERE number=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)) AND account_type=?";
        int company = Integer.parseInt(context[3]);
        int oldAccount;
        try (var db = DriverManager.getConnection(url, "sa", "");
                var query = db.prepareStatement("SELECT account_number FROM " + kind + "_default_account WHERE " + key)) {
            query.setInt(1, paymentNumber);
            query.setInt(2, company);
            query.setString(3, accountType);
            try (var rows = query.executeQuery()) {
                assertThat(rows.next()).isTrue();
                oldAccount = rows.getInt(1);
                assertThat(oldAccount).isPositive();
            }
        }
        try {
            setPaymentAccount(url, kind, key, company, paymentNumber, accountType, null);
            String[] journal = concat(context, kind, "journal", "--from", date, "--to", date);
            for (String[] args : List.of(journal, concat(journal, "--commit"))) {
                Result rejected = execute(args);
                assertThat(rejected.exitCode()).as(rejected.stdout()).isEqualTo(1);
                assertThat(rejected.stderr()).contains("posting without an account in the selected year");
            }
            assertThat(checkedJson(context, "voucher", "list").required("vouchers")).isEqualTo(before);
            assertThat(checkedJson(context, kind, "show", Integer.toString(paymentNumber))
                    .required("entered").asBoolean()).isFalse();
        } finally {
            setPaymentAccount(url, kind, key, company, paymentNumber, accountType, oldAccount);
        }
        assertThat(checkedJson(context, kind, "journal", "--from", date, "--to", date)
                .required("journalNumber").asInt()).isEqualTo(journalNumber);
    }

    private void assertPaymentJournalRollsBackOnLedgerFailure(Path data, String[] context,
            String kind, int paymentNumber, String date) throws Exception {
        String[] period = {kind, "journal", "--from", date, "--to", date};
        JsonNode preview = checkedJson(context, period);
        JsonNode vouchers = checkedJson(context, "voucher", "list").required("vouchers");
        JsonNode payment = checkedJson(context, kind, "show", Integer.toString(paymentNumber));
        assertThat(payment.required("entered").asBoolean()).isFalse();
        String url = "jdbc:hsqldb:file:" + data.resolve("db/JFSDB") + ";ifexists=true;shutdown=true";
        // Force failure at the final ledger INSERT, after the payment snapshots and counter writes.
        try (var db = DriverManager.getConnection(url, "sa", ""); var ddl = db.createStatement()) {
            ddl.execute("ALTER TABLE voucher ADD CONSTRAINT test_reject_payment_journal CHECK "
                    + "(description <> 'Inbetalningsjournal nr " + preview.required("journalNumber").intValue() + "')");
        }
        try {
            Result failure = execute(concat(concat(context, period), "--commit"));
            assertThat(failure.exitCode()).as(failure.stdout()).isEqualTo(1);
            assertThat(failure.stderr()).containsIgnoringCase("test_reject_payment_journal");
            assertThat(checkedJson(context, "voucher", "list").required("vouchers")).isEqualTo(vouchers);
            assertThat(checkedJson(context, kind, "show", Integer.toString(paymentNumber))).isEqualTo(payment);
            assertThat(checkedJson(context, period)).isEqualTo(preview);
        } finally {
            try (var db = DriverManager.getConnection(url, "sa", ""); var ddl = db.createStatement()) {
                ddl.execute("ALTER TABLE voucher DROP CONSTRAINT test_reject_payment_journal");
            }
        }
    }

    private static void setPaymentAccount(String url, String kind, String key, int company,
            int paymentNumber, String accountType, Integer account) throws Exception {
        try (var db = DriverManager.getConnection(url, "sa", "");
                var update = db.prepareStatement("UPDATE " + kind + "_default_account SET account_number=? WHERE " + key)) {
            update.setObject(1, account, java.sql.Types.INTEGER);
            update.setInt(2, paymentNumber);
            update.setInt(3, company);
            update.setString(4, accountType);
            assertThat(update.executeUpdate()).isEqualTo(1);
        }
    }

    private void assertLedgerReconciles(String[] context, String[] command, JsonNode before,
            Map<Integer, BigDecimal> expectedMovements) throws Exception {
        JsonNode after = checkedJson(context, command);
        assertThat(after.required("selection")).isEqualTo(before.required("selection"));
        assertThat(after.required("opening")).isEqualTo(before.required("opening"));
        assertThat(after.required("closing")).isEqualTo(before.required("closing"));
        var movements = new java.util.HashMap<Integer, BigDecimal>();
        var unchanged = new ArrayList<JsonNode>();
        for (JsonNode row : after.required("rows")) {
            int voucher = row.required("voucherNumber").intValue();
            if (expectedMovements.containsKey(voucher)) {
                BigDecimal net = new BigDecimal(row.required("debit").asText())
                        .subtract(new BigDecimal(row.required("credit").asText()));
                assertThat(movements.put(voucher, net)).as("one control-account row per journal").isNull();
            } else {
                unchanged.add(row);
            }
        }
        assertThat(movements).containsExactlyInAnyOrderEntriesOf(expectedMovements);
        assertThat(unchanged).containsExactlyElementsOf(before.required("rows"));
    }

    private JsonNode checkedJson(String[] context, String... command) throws Exception {
        Result result = execute(concat(context, command));
        assertThat(result.exitCode()).as(result.stderr()).isZero();
        return new ObjectMapper().readTree(result.stdout());
    }

    private void assertJournalPosting(String[] context, JsonNode journal, int debit, int credit,
            String amount) throws Exception {
        JsonNode stored = checkedJson(context, "voucher", "show", journal.required("voucherNumber").asText());
        List<JsonNode> rows = new java.util.ArrayList<>();
        for (JsonNode row : stored.required("rows")) {
            if (new BigDecimal(row.path("debit").asText("0")).signum() != 0
                    || new BigDecimal(row.path("credit").asText("0")).signum() != 0) rows.add(row);
        }
        assertThat(rows).hasSize(2);
        assertThat(rows).anySatisfy(row -> {
            assertThat(row.required("account").asInt()).isEqualTo(debit);
            assertThat(row.required("debit").asText()).isEqualTo(amount);
        });
        assertThat(rows).anySatisfy(row -> {
            assertThat(row.required("account").asInt()).isEqualTo(credit);
            assertThat(row.required("credit").asText()).isEqualTo(amount);
        });
    }

    @Test
    void supplierSideWorksOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-supplier-data");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode yearNode = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        int yearId = yearNode.path("id").asInt();
        String yearFrom = yearNode.path("from").asText();
        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        int expenseAccount = 4010;
        String[] payableLedger = {"general-ledger", "--account", "2440", "--from", yearFrom, "--to", yearFrom};
        JsonNode payableBefore = checkedJson(context, payableLedger);

        Path supplierFile = temporaryDirectory.resolve("si-supplier.json");
        Files.writeString(supplierFile, "{\"number\":\"L100\",\"name\":\"Leverantör AB\"}");
        assertThat(execute(concat(context, "supplier", "create", "--file",
                supplierFile.toString())).exitCode()).isZero();

        Path invoiceFile = temporaryDirectory.resolve("supplier-invoice.json");
        Files.writeString(invoiceFile, String.format(
                "{\"supplierNumber\":\"L100\",\"date\":\"%s\",\"vat\":50,\"rows\":["
                        + "{\"description\":\"Inköp\",\"quantity\":2,\"unitPrice\":100,"
                        + "\"account\":%d}]}", yearFrom, expenseAccount));
        var invoicePreview = checkedJson(context, "supplier-invoice", "validate", "--file", invoiceFile.toString());
        var outsideYear = Files.writeString(temporaryDirectory.resolve("outside-year-supplier-invoice.json"),
                Files.readString(invoiceFile).replace(yearFrom, LocalDate.parse(yearFrom).minusDays(1).toString()));
        var outsideYearRefusal = execute(concat(context, "supplier-invoice", "create", "--file", outsideYear.toString()));
        assertThat(outsideYearRefusal.exitCode()).isNotZero();
        assertThat(new ObjectMapper().readTree(outsideYearRefusal.stderr()).at("/error/code").asText())
                .isEqualTo("SUPPLIER_INVOICE_INVALID");
        Result created = execute(concat(context, "supplier-invoice", "create", "--file",
                invoiceFile.toString()));
        assertThat(created.exitCode()).as(created.stderr()).isZero();
        int invoiceNumber = new ObjectMapper().readTree(created.stdout()).path("number").asInt();
        assertThat(invoiceNumber).isPositive().isEqualTo(invoicePreview.required("number").asInt());

        Result listed = execute(concat(context, "supplier-invoice", "list"));
        assertThat(listed.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(listed.stdout()).path("supplierInvoices"))
                .anySatisfy(invoice -> {
                    assertThat(invoice.path("number").asInt()).isEqualTo(invoiceNumber);
                    assertThat(invoice.path("supplierName").asText()).isEqualTo("Leverantör AB");
                });

        Result shown = execute(concat(context, "supplier-invoice", "show",
                Integer.toString(invoiceNumber)));
        assertThat(shown.exitCode()).as(shown.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(shown.stdout()).path("supplierNumber").asText())
                .isEqualTo("L100");

        JsonNode invoiceJournal = checkedJson(context, "supplier-invoice", "journal",
                "--from", yearFrom, "--to", yearFrom, "--commit");
        assertThat(invoiceJournal.required("debitTotal").asText()).isEqualTo("250.00");
        assertThat(invoiceJournal.required("creditTotal").asText()).isEqualTo("250.00");
        Path payment = Files.writeString(temporaryDirectory.resolve("supplier-payment.json"), """
                {"date":"%s","text":"Partial payment","rows":[{"invoiceNumber":%d,"amount":25}]}
                """.formatted(yearFrom, invoiceNumber));
        int paymentNumber = checkedJson(context, "outpayment", "create", "--file", payment.toString())
                .required("number").asInt();
        assertPaymentJournalRejectsCrossYearPeriod(context, "outpayment", paymentNumber, yearFrom);
        assertPaymentJournalRejectsMissingAccounts(data, context, "outpayment", paymentNumber, yearFrom, "OutPayment");
        assertPaymentJournalRollsBackOnLedgerFailure(data, context, "outpayment", paymentNumber, yearFrom);
        JsonNode journal = checkedJson(context, "outpayment", "journal", "--from", yearFrom, "--to", yearFrom, "--commit");
        assertThat(journal.required("outpaymentNumbers").get(0).asInt()).isEqualTo(paymentNumber);
        assertJournalPosting(context, journal, 2440, 1930, "25.00");
        JsonNode stored = checkedJson(context, "outpayment", "show", Integer.toString(paymentNumber));
        assertThat(stored.required("entered").asBoolean()).isTrue();
        assertThat(stored.at("/rows/0/invoiceNumber").asInt()).isEqualTo(invoiceNumber);
        assertThat(checkedJson(context, "supplier-invoice", "show", Integer.toString(invoiceNumber))
                .required("balance").asText()).isEqualTo("225.00");

        Path creditInput = Files.writeString(temporaryDirectory.resolve("supplier-credit.json"), """
                {"supplierInvoiceNumber":%d,"date":"%s","amount":225}
                """.formatted(invoiceNumber, yearFrom));
        JsonNode beforeCredit = checkedJson(context, "supplier-credit-invoice", "list");
        var preview = checkedJson(context, "supplier-credit-invoice", "validate", "--file", creditInput.toString());
        assertThat(preview.required("dryRun").asBoolean()).isTrue();
        assertThat(preview.required("total").asText()).isEqualTo("225.00");
        assertThat(checkedJson(context, "supplier-credit-invoice", "create", "--dry-run", "--file",
                creditInput.toString())).isEqualTo(preview);
        assertThat(checkedJson(context, "supplier-credit-invoice", "list")).isEqualTo(beforeCredit);
        var rejectedInput = Files.writeString(temporaryDirectory.resolve("supplier-credit-outside-year.json"), """
                {"supplierInvoiceNumber":%d,"date":"%s","amount":225}
                """.formatted(invoiceNumber, LocalDate.parse(yearNode.required("to").asText()).plusDays(1)));
        var refused = execute(concat(context, "supplier-credit-invoice", "create", "--file", rejectedInput.toString()));
        assertThat(refused.exitCode()).isEqualTo(1);
        assertThat(refused.stderr()).contains("SUPPLIER_CREDIT_INVOICE_INVALID", "within the selected accounting year");
        assertThat(checkedJson(context, "supplier-credit-invoice", "list")).isEqualTo(beforeCredit);
        String url = "jdbc:hsqldb:file:" + data.resolve("db/JFSDB") + ";ifexists=true;shutdown=true";
        // Historical business numbers are not necessarily unique. Do not select the first hit.
        try (var db = DriverManager.getConnection(url, "sa", ""); var sql = db.prepareStatement("""
                INSERT INTO supplier_invoice (legacy_id,company_id,number,entered,bgc_entered,stock_influencing)
                SELECT -1,id,?,TRUE,FALSE,FALSE FROM company WHERE legacy_id=?
                """)) {
            sql.setInt(1, invoiceNumber);
            sql.setInt(2, companyId);
            assertThat(sql.executeUpdate()).isEqualTo(1);
        }
        var ambiguous = execute(concat(context, "supplier-credit-invoice", "create", "--file", creditInput.toString()));
        assertThat(ambiguous.exitCode()).isEqualTo(1);
        assertThat(ambiguous.stderr()).contains("SUPPLIER_CREDIT_INVOICE_INVALID", "ambiguous");
        assertThat(checkedJson(context, "supplier-credit-invoice", "list")).isEqualTo(beforeCredit);
        try (var db = DriverManager.getConnection(url, "sa", ""); var sql = db.createStatement()) {
            assertThat(sql.executeUpdate("DELETE FROM supplier_invoice WHERE legacy_id=-1")).isEqualTo(1);
        }
        JsonNode credit = checkedJson(context, "supplier-credit-invoice", "create", "--file", creditInput.toString());
        assertThat(credit.required("entered").asBoolean()).isFalse();
        assertThat(credit.required("number")).isEqualTo(preview.required("number"));
        assertThat(credit.required("rows")).isEqualTo(preview.required("rows"));
        int creditNumber = credit.required("number").asInt();
        var duplicate = execute(concat(context, "supplier-credit-invoice", "create", "--file", creditInput.toString()));
        assertThat(duplicate.exitCode()).isEqualTo(1);
        assertThat(duplicate.stderr()).contains("SUPPLIER_CREDIT_INVOICE_INVALID", "remaining invoice balance");
        JsonNode creditJournal = checkedJson(context, "supplier-credit-invoice", "journal",
                "--from", yearFrom, "--to", yearFrom, "--commit");
        assertThat(creditJournal.required("debitTotal").asText()).isEqualTo("225.00");
        assertThat(creditJournal.required("creditTotal").asText()).isEqualTo("225.00");
        assertThat(creditJournal.required("supplierCreditInvoiceNumbers").get(0).asInt()).isEqualTo(creditNumber);
        JsonNode persistedCredit = checkedJson(context, "supplier-credit-invoice", "show", Integer.toString(creditNumber));
        assertThat(persistedCredit.required("entered").asBoolean()).isTrue();
        assertThat(persistedCredit.required("creditingSupplierInvoiceNumber").asInt()).isEqualTo(invoiceNumber);
        JsonNode posting = checkedJson(context, "voucher", "show", creditJournal.required("voucherNumber").asText());
        Map<Integer, BigDecimal> amounts = new java.util.HashMap<>();
        for (JsonNode row : posting.required("rows")) {
            BigDecimal net = new BigDecimal(row.path("debit").asText("0"))
                    .subtract(new BigDecimal(row.path("credit").asText("0")));
            if (net.signum() != 0) amounts.merge(row.required("account").intValue(), net, BigDecimal::add);
        }
        assertThat(amounts).containsExactlyInAnyOrderEntriesOf(Map.of(
                2440, new BigDecimal("225.00"), 2640, new BigDecimal("-45.00"),
                expenseAccount, new BigDecimal("-180.00")));
        assertLedgerReconciles(context, payableLedger, payableBefore, Map.of(
                invoiceJournal.required("voucherNumber").asInt(), new BigDecimal("-250.00"),
                journal.required("voucherNumber").asInt(), new BigDecimal("25.00"),
                creditJournal.required("voucherNumber").asInt(), new BigDecimal("225.00")));
        assertThat(checkedJson(context, "supplier-invoice", "show", Integer.toString(invoiceNumber))
                .required("balance").asText()).isEqualTo("0.00");

        assertThat(execute(concat(context, "supplier-credit-invoice", "list")).exitCode())
                .isZero();
        assertThat(execute(concat(context, "outpayment", "list")).exitCode()).isZero();
    }

    @Test
    void invoiceJournalBooksInvoicesOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-journal-data");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode yearNode = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        int yearId = yearNode.path("id").asInt();
        String yearFrom = yearNode.path("from").asText();
        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        Result accounts = execute(concat(context, "account", "list"));
        int salesAccount = new ObjectMapper().readTree(accounts.stdout())
                .path("accounts").get(0).path("number").asInt();

        Path customerFile = temporaryDirectory.resolve("journal-customer.json");
        Files.writeString(customerFile, "{\"number\":\"K300\",\"name\":\"Journalkund AB\"}");
        execute(concat(context, "customer", "create", "--file", customerFile.toString()));
        Path invoiceFile = temporaryDirectory.resolve("journal-invoice.json");
        Files.writeString(invoiceFile, String.format(
                "{\"customerNumber\":\"K300\",\"date\":\"%s\",\"rows\":["
                        + "{\"description\":\"Uppdrag\",\"quantity\":1,\"unitPrice\":1000,"
                        + "\"vatRate\":25,\"salesAccount\":%d}]}", yearFrom, salesAccount));
        Result invoice = execute(concat(context, "invoice", "create", "--file",
                invoiceFile.toString()));
        int invoiceNumber = new ObjectMapper().readTree(invoice.stdout()).path("number").asInt();

        Result preview = execute(concat(context, "invoice", "journal", "--from", yearFrom,
                "--to", yearNode.path("to").asText()));
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        JsonNode previewJson = new ObjectMapper().readTree(preview.stdout());
        assertThat(previewJson.path("committed").asBoolean()).isFalse();
        assertThat(new java.math.BigDecimal(previewJson.path("debitTotal").asText()))
                .isEqualByComparingTo(new java.math.BigDecimal(previewJson.path("creditTotal").asText()))
                .isGreaterThanOrEqualTo(new BigDecimal("1250.00"));
        // The fixture can contain its own unbooked invoices in the period.
        assertThat(previewJson.path("invoiceCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(previewJson.path("invoiceNumbers").toString())
                .contains(String.valueOf(invoiceNumber));

        Result committed = execute(concat(context, "invoice", "journal", "--from", yearFrom,
                "--to", yearNode.path("to").asText(), "--commit"));
        assertThat(committed.exitCode()).as(committed.stderr()).isZero();
        JsonNode committedJson = new ObjectMapper().readTree(committed.stdout());
        assertThat(committedJson.path("committed").asBoolean()).isTrue();
        assertThat(committedJson.path("voucherNumber").asInt()).isPositive();
        var ledgerVoucher = checkedJson(context, "voucher", "show", committedJson.required("voucherNumber").asText());
        for (String field : List.of("debitTotal", "creditTotal")) {
            assertThat(committedJson.required(field)).isEqualTo(previewJson.required(field));
            assertThat(committedJson.required(field)).isEqualTo(ledgerVoucher.required(field));
        }

        Result shown = execute(concat(context, "invoice", "show",
                Integer.toString(invoiceNumber)));
        JsonNode shownJson = new ObjectMapper().readTree(shown.stdout());
        assertThat(shownJson.path("entered").asBoolean()).isTrue();

        // The booked voucher is listed in the accounting year.
        Result vouchers = execute(concat(context, "voucher", "list"));
        assertThat(vouchers.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(vouchers.stdout()).path("vouchers"))
                .anySatisfy(voucher -> assertThat(voucher.path("description").asText())
                        .startsWith("Fakturajournal nr"));
    }

    @Test
    void fullInvoiceToPaymentCycleWorksOnNormalizedStorage() throws Exception {
        Path data = temporaryDirectory.resolve("normalized-cycle-data");
        extractLegacyDatabase(data.resolve("db"));
        execute("--data-dir", data.toString(), "--format", "json", "database", "normalize");

        Result companies = execute("--data-dir", data.toString(), "--format", "json",
                "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode yearNode = new ObjectMapper().readTree(years.stdout()).path("years").get(0);
        int yearId = yearNode.path("id").asInt();
        String yearFrom = yearNode.path("from").asText();
        String yearTo = yearNode.path("to").asText();
        String[] context = {"--data-dir", data.toString(), "--company-id",
                Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        Result accounts = execute(concat(context, "account", "list"));
        int salesAccount = new ObjectMapper().readTree(accounts.stdout())
                .path("accounts").get(0).path("number").asInt();

        Path customerFile = temporaryDirectory.resolve("cycle-customer.json");
        Files.writeString(customerFile, "{\"number\":\"K400\",\"name\":\"Cykelkund AB\"}");
        execute(concat(context, "customer", "create", "--file", customerFile.toString()));
        Path invoiceFile = temporaryDirectory.resolve("cycle-invoice.json");
        Files.writeString(invoiceFile, String.format(
                "{\"customerNumber\":\"K400\",\"date\":\"%s\",\"rows\":["
                        + "{\"description\":\"Uppdrag\",\"quantity\":1,\"unitPrice\":1000,"
                        + "\"vatRate\":25,\"salesAccount\":%d}]}", yearFrom, salesAccount));
        Result invoice = execute(concat(context, "invoice", "create", "--file",
                invoiceFile.toString()));
        int invoiceNumber = new ObjectMapper().readTree(invoice.stdout()).path("number").asInt();

        // Book the invoice.
        Result booked = execute(concat(context, "invoice", "journal", "--from", yearFrom,
                "--to", yearTo, "--commit"));
        assertThat(booked.exitCode()).as(booked.stderr()).isZero();

        // Pay it in full.
        Path inpaymentFile = temporaryDirectory.resolve("cycle-inpayment.json");
        Files.writeString(inpaymentFile, String.format(
                "{\"date\":\"%s\",\"text\":\"Betalning\",\"rows\":["
                        + "{\"invoiceNumber\":%d,\"amount\":1250}]}", yearFrom, invoiceNumber));
        Result inpayment = execute(concat(context, "inpayment", "create", "--file",
                inpaymentFile.toString()));
        assertThat(inpayment.exitCode()).as(inpayment.stderr()).isZero();

        // Book the inpayment.
        Result paymentBooked = execute(concat(context, "inpayment", "journal", "--from",
                yearFrom, "--to", yearTo, "--commit"));
        assertThat(paymentBooked.exitCode()).as(paymentBooked.stderr()).isZero();

        // The invoice is fully paid: balance zero.
        Result shown = execute(concat(context, "invoice", "show",
                Integer.toString(invoiceNumber)));
        JsonNode details = new ObjectMapper().readTree(shown.stdout());
        assertThat(details.path("entered").asBoolean()).isTrue();
        assertThat(details.path("balance").asText()).isEqualTo("0.00");
    }

    @Test
    void databaseMigrateIsIdempotentForCurrentFormat() throws Exception {
        Path data = temporaryDirectory.resolve("current-data");
        execute("--data-dir", data.toString(), "company", "list");

        Result migrated = execute("--data-dir", data.toString(), "--format", "json",
                "database", "migrate");

        assertThat(migrated.exitCode()).isZero();
        assertThat(new ObjectMapper().readTree(migrated.stdout()).path("migrated").asBoolean()).isFalse();
        assertThat(data.resolve("backups")).doesNotExist();
    }

    @Test
    void formatsMoneyWithTwoDecimalsAndOtherDecimalsAtTheirActualPrecision() {
        BigDecimal binaryNoise = new BigDecimal(0.18d);

        assertThat(BokfriCli.money(binaryNoise)).isEqualTo("0.18");
        assertThat(BokfriCli.money(new BigDecimal("12"))).isEqualTo("12.00");
        assertThat(BokfriCli.decimal(new BigDecimal("10.543210"))).isEqualTo("10.543210");
        assertThat(BokfriCli.money(null)).isNull();
        assertThat(BokfriCli.decimal(null)).isNull();
    }

    @Test
    void companyListMarksTheSelectedCompanyCompactly() throws Exception {
        Path config = temporaryDirectory.resolve("company-list.config");
        Path data = temporaryDirectory.resolve("company-list-data");
        Result demo = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "demo", "recreate", "--commit");
        int selectedCompanyId = new ObjectMapper().readTree(demo.stdout()).path("companyId").asInt();
        execute("--config", config.toString(), "--data-dir", data.toString(),
                "company", "use", Integer.toString(selectedCompanyId));

        Result jsonList = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "list");
        Result textList = execute("--config", config.toString(), "--data-dir", data.toString(),
                "company", "list");

        JsonNode companies = new ObjectMapper().readTree(jsonList.stdout()).path("companies");
        assertThat(companies).anySatisfy(company -> {
            assertThat(company.path("id").asInt()).isEqualTo(selectedCompanyId);
            assertThat(company.path("selected").asBoolean()).isTrue();
            assertThat(company.has("marker")).isFalse();
        });
        // The test harness trims captured output; selectionTable has a focused test for
        // the two leading header spaces that align it with the unselected rows.
        assertThat(textList.stdout()).startsWith("Id  Name")
                .contains("* " + selectedCompanyId + "   Bokfri Demo AB");
    }

    @Test
    void yearListShowsNewestFirstAndMarksTheSelectedYear() throws Exception {
        Path config = temporaryDirectory.resolve("year-list.config");
        Path data = temporaryDirectory.resolve("year-list-data");
        Result demo = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "demo", "recreate", "--commit");
        int companyId = new ObjectMapper().readTree(demo.stdout()).path("companyId").asInt();
        Result initialList = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode initialYears = new ObjectMapper().readTree(initialList.stdout()).path("years");
        int selectedYearId = initialYears.get(1).path("id").asInt();
        execute("--config", config.toString(), "--data-dir", data.toString(),
                "company", "use", Integer.toString(companyId));
        execute("--config", config.toString(), "--data-dir", data.toString(),
                "year", "use", Integer.toString(selectedYearId));

        Result jsonList = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "year", "list");
        Result textList = execute("--config", config.toString(), "--data-dir", data.toString(),
                "year", "list");

        JsonNode years = new ObjectMapper().readTree(jsonList.stdout()).path("years");
        assertThat(years).hasSize(2);
        assertThat(years.get(0).path("from").asText()).isEqualTo("2026-07-01");
        assertThat(years.get(1).path("from").asText()).isEqualTo("2025-07-01");
        assertThat(years.get(0).path("selected").asBoolean()).isFalse();
        assertThat(years.get(1).path("selected").asBoolean()).isTrue();
        assertThat(years.get(0).has("marker")).isFalse();
        // The test harness trims captured output; selectionTable has a focused test for
        // the two leading header spaces that align it with the unselected rows.
        assertThat(textList.stdout()).startsWith("Id  From        To")
                .contains("* " + selectedYearId + "   2025-07-01  2026-06-30",
                        "2026-07-01");
    }

    @Test
    void accountPlanSpreadsheetCommandsPreviewImportBeforeApplying() throws Exception {
        Path config = temporaryDirectory.resolve("account-plan-cli.yaml");
        Path data = DatabaseFixtures.copy(demoTemplate, temporaryDirectory.resolve("account-plan-data"));
        Result initial = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "account-plan", "list");
        JsonNode initialPlans = new ObjectMapper().readTree(initial.stdout()).path("accountPlans");
        int sourceId = initialPlans.get(0).path("id").asInt();
        int initialCount = initialPlans.size();
        Path exported = temporaryDirectory.resolve("account-plan.xlsx");

        Result export = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "account-plan", "export", "--id",
                Integer.toString(sourceId), "--output", exported.toString());
        assertThat(export.exitCode()).as(export.stderr()).isZero();
        assertThat(Files.readAllBytes(exported)).startsWith((byte) 0x50, (byte) 0x4b, (byte) 0x03, (byte) 0x04);

        Result duplicatePreview = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "account-plan", "import", "--file", exported.toString());
        assertThat(duplicatePreview.exitCode()).as(duplicatePreview.stderr()).isZero();
        JsonNode duplicateJson = new ObjectMapper().readTree(duplicatePreview.stdout());
        assertThat(duplicateJson.path("duplicate").asBoolean()).isTrue();
        assertThat(duplicateJson.path("applied").asBoolean()).isFalse();

        Path unique = temporaryDirectory.resolve("unique.xlsx");
        AccountPlanSpreadsheetService spreadsheetService = new AccountPlanSpreadsheetService();
        SSAccountPlan uniquePlan = spreadsheetService.read(Path.of(
                "src/main/resources/account/default/BAS-2026---Aktiebolag.xlsx"));
        uniquePlan.setName("CLI Testplan");
        spreadsheetService.write(uniquePlan, unique, false);
        Result preview = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "account-plan", "import", "--file", unique.toString());
        JsonNode previewJson = new ObjectMapper().readTree(preview.stdout());
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(previewJson.path("applied").asBoolean()).isFalse();
        assertThat(previewJson.path("name").asText()).isEqualTo("CLI Testplan");

        Result afterPreview = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "account-plan", "list");
        assertThat(new ObjectMapper().readTree(afterPreview.stdout()).path("count").asInt())
                .isEqualTo(initialCount);

        Result applied = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "account-plan", "import", "--file", unique.toString(), "--apply");
        assertThat(applied.exitCode()).as(applied.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(applied.stdout()).path("applied").asBoolean()).isTrue();
        Result afterApply = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "account-plan", "list");
        assertThat(new ObjectMapper().readTree(afterApply.stdout()).path("count").asInt())
                .isEqualTo(initialCount + 1);
    }

    @Test
    void customerSpreadsheetCommandsExportAndPreviewWithoutWriting() throws Exception {
        Path config = temporaryDirectory.resolve("customer-xlsx-cli.yaml");
        Path data = DatabaseFixtures.copy(demoTemplate, temporaryDirectory.resolve("customer-xlsx-data"));
        Result companies = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        String[] context = {"--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json"};
        Result before = execute(concat(context, "customer", "list"));
        int countBefore = new ObjectMapper().readTree(before.stdout()).path("count").asInt();
        Path exported = temporaryDirectory.resolve("customers.xlsx");

        Result export = execute(concat(context, "customer", "export", "--output", exported.toString()));
        assertThat(export.exitCode()).as(export.stderr()).isZero();
        Result preview = execute(concat(context, "customer", "import", "--file", exported.toString()));
        JsonNode previewJson = new ObjectMapper().readTree(preview.stdout());
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(previewJson.path("applied").asBoolean()).isFalse();
        assertThat(previewJson.path("duplicateCount").asInt()).isEqualTo(countBefore);
        Result after = execute(concat(context, "customer", "list"));
        assertThat(new ObjectMapper().readTree(after.stdout()).path("count").asInt())
                .isEqualTo(countBefore);
    }

    @Test
    void productSpreadsheetCommandsExportAndPreviewWithoutWriting() throws Exception {
        Path config = temporaryDirectory.resolve("product-xlsx-cli.yaml");
        Path data = DatabaseFixtures.copy(demoTemplate, temporaryDirectory.resolve("product-xlsx-data"));
        Result demo = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "demo", "recreate", "--commit");
        int companyId = new ObjectMapper().readTree(demo.stdout()).path("companyId").asInt();
        Result years = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout()).path("years").get(0).path("id").asInt();
        String[] context = {"--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        Result before = execute(concat(context, "product", "list"));
        int countBefore = new ObjectMapper().readTree(before.stdout()).path("count").asInt();
        Path exported = temporaryDirectory.resolve("products.xlsx");

        Result export = execute(concat(context, "product", "export", "--output", exported.toString()));
        assertThat(export.exitCode()).as(export.stderr()).isZero();
        Result preview = execute(concat(context, "product", "import", "--file", exported.toString()));
        JsonNode previewJson = new ObjectMapper().readTree(preview.stdout());
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(previewJson.path("applied").asBoolean()).isFalse();
        assertThat(previewJson.path("duplicateCount").asInt()).isEqualTo(countBefore);
        Result after = execute(concat(context, "product", "list"));
        assertThat(new ObjectMapper().readTree(after.stdout()).path("count").asInt())
                .isEqualTo(countBefore);
    }

    @Test
    void supplierSpreadsheetCommandsExportAndPreviewWithoutWriting() throws Exception {
        Path config = temporaryDirectory.resolve("supplier-xlsx-cli.yaml");
        Path data = DatabaseFixtures.copy(demoTemplate, temporaryDirectory.resolve("supplier-xlsx-data"));
        Result companies = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        String[] context = {"--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json"};
        Result before = execute(concat(context, "supplier", "list"));
        int countBefore = new ObjectMapper().readTree(before.stdout()).path("count").asInt();
        Path exported = temporaryDirectory.resolve("suppliers.xlsx");

        Result export = execute(concat(context, "supplier", "export", "--output",
                exported.toString()));
        assertThat(export.exitCode()).as(export.stderr()).isZero();
        assertThat(Files.readAllBytes(exported)).startsWith((byte) 0x50, (byte) 0x4b, (byte) 0x03, (byte) 0x04);
        Result preview = execute(concat(context, "supplier", "import", "--file",
                exported.toString()));
        JsonNode previewJson = new ObjectMapper().readTree(preview.stdout());
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(previewJson.path("applied").asBoolean()).isFalse();
        assertThat(previewJson.path("duplicateCount").asInt()).isEqualTo(countBefore);
        Result after = execute(concat(context, "supplier", "list"));
        assertThat(new ObjectMapper().readTree(after.stdout()).path("count").asInt())
                .isEqualTo(countBefore);
    }

    @Test
    void voucherSpreadsheetCommandsExportAndPreviewWithoutWriting() throws Exception {
        Path config = temporaryDirectory.resolve("voucher-xlsx-cli.yaml");
        Path data = DatabaseFixtures.copy(demoTemplate, temporaryDirectory.resolve("voucher-xlsx-data"));
        Result demo = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "demo", "recreate", "--commit");
        int companyId = new ObjectMapper().readTree(demo.stdout()).path("companyId").asInt();
        Result years = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json", "year", "list");
        int yearId = new ObjectMapper().readTree(years.stdout()).path("years").get(0).path("id").asInt();
        String[] context = {"--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        Result before = execute(concat(context, "voucher", "list"));
        int countBefore = new ObjectMapper().readTree(before.stdout()).path("count").asInt();
        Path exported = temporaryDirectory.resolve("vouchers.xlsx");

        Result export = execute(concat(context, "voucher", "export", "--output",
                exported.toString()));
        assertThat(export.exitCode()).as(export.stderr()).isZero();
        assertThat(Files.readAllBytes(exported)).startsWith((byte) 0x50, (byte) 0x4b, (byte) 0x03, (byte) 0x04);
        Result preview = execute(concat(context, "voucher", "import", "--file",
                exported.toString()));
        JsonNode previewJson = new ObjectMapper().readTree(preview.stdout());
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(previewJson.path("applied").asBoolean()).isFalse();
        assertThat(previewJson.path("duplicateCount").asInt()).isEqualTo(countBefore);
        Result after = execute(concat(context, "voucher", "list"));
        assertThat(new ObjectMapper().readTree(after.stdout()).path("count").asInt())
                .isEqualTo(countBefore);
    }

    @Test
    void voucherTemplateSpreadsheetCommandsAreSafeByDefault() throws Exception {
        Path config = temporaryDirectory.resolve("template-cli.yaml");
        Path data = DatabaseFixtures.copy(demoTemplate, temporaryDirectory.resolve("template-data"));
        Result companies = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Path fixture = temporaryDirectory.resolve("templates.xlsx");
        se.swedsoft.bookkeeping.data.SSVoucherTemplate template =
                new se.swedsoft.bookkeeping.data.SSVoucherTemplate();
        template.setDescription("CLI mall åäö");
        var row = new se.swedsoft.bookkeeping.data.SSVoucherTemplate.SSVoucherTemplateRow();
        row.setAccountNr(1930);
        row.setDebet(BigDecimal.ZERO);
        template.getRows().add(row);
        new org.fribok.bookkeeping.service.spreadsheet.VoucherTemplateSpreadsheetService()
                .write(List.of(template), fixture, false);
        String[] context = {"--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json"};

        Result preview = execute(concat(context, "voucher-template", "import", "--file",
                fixture.toString()));
        JsonNode previewJson = new ObjectMapper().readTree(preview.stdout());
        assertThat(preview.exitCode()).as(preview.stderr()).isZero();
        assertThat(previewJson.path("applied").asBoolean()).isFalse();
        assertThat(previewJson.path("newCount").asInt()).isEqualTo(1);

        Result applied = execute(concat(context, "voucher-template", "import", "--file",
                fixture.toString(), "--apply"));
        assertThat(applied.exitCode()).as(applied.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(applied.stdout()).path("applied").asBoolean()).isTrue();

        Path exported = temporaryDirectory.resolve("templates-export.xlsx");
        Result export = execute(concat(context, "voucher-template", "export", "--output",
                exported.toString()));
        assertThat(export.exitCode()).as(export.stderr()).isZero();
        assertThat(new ObjectMapper().readTree(export.stdout()).path("count").asInt())
                .isGreaterThanOrEqualTo(1);
        assertThat(Files.readAllBytes(exported)).startsWith((byte) 0x50, (byte) 0x4b, (byte) 0x03, (byte) 0x04);
    }

    @Test
    void guiReportsCanBeExportedAsPdfWithoutChangingJsonOutputMode() throws Exception {
        Path config = temporaryDirectory.resolve("pdf-cli.yaml");
        Path data = temporaryDirectory.resolve("pdf-data");
        Result demo = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "demo", "recreate", "--commit");
        int companyId = new ObjectMapper().readTree(demo.stdout()).path("companyId").asInt();
        Result years = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode yearRows = new ObjectMapper().readTree(years.stdout()).path("years");
        int yearId = 0;
        for (JsonNode year : yearRows) {
            if ("2026-07-01".equals(year.path("from").asText())) {
                yearId = year.path("id").asInt();
            }
        }
        assertThat(yearId).isPositive();
        String[] context = {"--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--year-id", Integer.toString(yearId),
                "--format", "json"};
        Path balance = temporaryDirectory.resolve("balance.pdf");
        Path resultPdf = temporaryDirectory.resolve("result.pdf");
        Path ledger = temporaryDirectory.resolve("ledger.pdf");
        Path vouchers = temporaryDirectory.resolve("vouchers.pdf");
        Path voucher = temporaryDirectory.resolve("voucher.pdf");
        Path customers = temporaryDirectory.resolve("customers.pdf");

        Result balanceResult = execute(concat(context, "balance-sheet", "--output", balance.toString()));
        Result incomeResult = execute(concat(context, "income-statement", "--output", resultPdf.toString()));
        Result ledgerResult = execute(concat(context, "general-ledger", "--account", "1930",
                "--output", ledger.toString()));
        Result vouchersResult = execute(concat(context, "voucher", "list", "--limit", "1",
                "--output", vouchers.toString()));
        assertThat(vouchersResult.exitCode()).as(vouchersResult.stderr()).isZero();
        int voucherNumber = new ObjectMapper().readTree(vouchersResult.stdout())
                .path("vouchers").get(0).path("number").asInt();
        Result voucherResult = execute(concat(context, "voucher", "show",
                Integer.toString(voucherNumber), "--output", voucher.toString()));
        Result customerResult = execute(concat(context, "customer", "list",
                "--output", customers.toString()));

        for (Result cliResult : List.of(balanceResult, incomeResult, ledgerResult,
                vouchersResult, voucherResult, customerResult)) {
            assertThat(cliResult.exitCode()).isZero();
            JsonNode json = new ObjectMapper().readTree(cliResult.stdout());
            assertThat(json.path("output").asText()).endsWith(".pdf");
            assertThat(json.path("bytes").asLong()).isGreaterThan(1_000);
        }
        for (Path pdf : List.of(balance, resultPdf, ledger, vouchers, voucher, customers)) {
            assertThat(Files.readAllBytes(pdf)).startsWith((byte) '%', (byte) 'P', (byte) 'D',
                    (byte) 'F', (byte) '-');
        }
        Result duplicate = execute(concat(context, "balance-sheet", "--output", balance.toString()));
        assertThat(duplicate.exitCode()).isEqualTo(1);
        assertThat(new ObjectMapper().readTree(duplicate.stderr()).at("/error/code").asText())
                .isEqualTo("OUTPUT_EXISTS");
    }

    @Test
    void financialReportsRenderUsefulText() throws Exception {
        Path config = temporaryDirectory.resolve("reports-cli.yaml");
        Path data = temporaryDirectory.resolve("reports-data");
        Result companies = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--format", "json", "company", "list");
        int companyId = new ObjectMapper().readTree(companies.stdout())
                .path("companies").get(0).path("id").asInt();
        Result years = execute("--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--format", "json", "year", "list");
        JsonNode yearRows = new ObjectMapper().readTree(years.stdout()).path("years");
        int yearId = 0;
        for (JsonNode year : yearRows) {
            if ("2026-07-01".equals(year.path("from").asText())) {
                yearId = year.path("id").asInt();
            }
        }
        String[] context = {"--config", config.toString(), "--data-dir", data.toString(),
                "--company-id", Integer.toString(companyId), "--year-id", Integer.toString(yearId)};

        Result trial = execute(concat(context, "trial-balance"));
        Result balanceSheet = execute(concat(context, "balance-sheet"));
        Result income = execute(concat(context, "income-statement"));
        Result ledger = execute(concat(context, "general-ledger", "--account", "1930"));
        Result balance = execute(concat(context, "account", "balance", "1930"));

        assertThat(trial.stdout()).contains("Account  Description", "Opening", "Debit", "Credit",
                        "Closing", "TOTAL")
                .doesNotContain("generated", "\t");
        assertThat(balanceSheet.stdout()).contains("Account  Description", "Balance", "Assets:",
                        "Difference:")
                .doesNotContain("generated", "\t");
        assertThat(income.stdout()).contains("Account  Description", "Amount", "Result:")
                .doesNotContain("generated", "\t");
        assertThat(ledger.stdout()).contains("Voucher  Date", "Description", "Debit", "Credit",
                        "Balance", "Closing:")
                .doesNotContain("generated", "\t");
        assertThat(balance.stdout()).contains("Account  Description", "1930", "Företagskonto",
                        "2027-06-30")
                .doesNotContain("generated", "\t");
    }

    private static void collectCommandPaths(CliCommandTree command, List<String> prefix,
                                            List<List<String>> paths) {
        paths.add(List.copyOf(prefix));
        command.getSubcommands().forEach((name, subcommand) -> {
            List<String> path = new ArrayList<>(prefix);
            path.add(name);
            collectCommandPaths(subcommand, path, paths);
        });
    }

    private void extractLegacyDatabase(Path destination) throws Exception {
        Files.createDirectories(destination);
        try (var input = getClass().getResourceAsStream("/compat/v1.0.1/database-v1.0.1.zip");
             ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory() && !entry.getName().startsWith("META-INF/")) {
                    Path target = destination.resolve(entry.getName()).normalize();
                    Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static String[] concat(String[] prefix, String... suffix) {
        String[] result = java.util.Arrays.copyOf(prefix, prefix.length + suffix.length);
        System.arraycopy(suffix, 0, result, prefix.length, suffix.length);
        return result;
    }

    @Test
    void textStatusShowsEffectiveCliLogPath() {
        Path data = temporaryDirectory.resolve("custom-data");

        Result status = execute("--data-dir", data.toString(), "status");

        assertThat(status.stdout()).contains("CLI log: "
                + data.resolve("logs/bokfri-cli.log").toAbsolutePath().normalize());
    }

    private static String[] vatPdfArguments(String[] context, String command, int start, Path pdf) {
        String[] arguments = concat(context, "vat", command, "--output", pdf.toString());
        return command.equals("control") ? concat(arguments, "--start-voucher", Integer.toString(start)) : arguments;
    }

    private static String pdfText(Path pdf) throws IOException {
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf.toFile())) {
            return new org.apache.pdfbox.text.PDFTextStripper().getText(document);
        }
    }

    private Result execute(String... arguments) {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        int exitCode = BokfriCli.execute(arguments,
                new PrintWriter(stdout, true, StandardCharsets.UTF_8),
                new PrintWriter(stderr, true, StandardCharsets.UTF_8));
        return new Result(exitCode, stdout.toString(StandardCharsets.UTF_8).trim(),
                stderr.toString(StandardCharsets.UTF_8).trim());
    }

    private record Result(int exitCode, String stdout, String stderr) {}
}
