package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.domain.model.AuditOutcome;
import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.WriteOutcome;
import de.dadecker.inubit.mcp.domain.port.ImportArchivePort;
import de.dadecker.inubit.mcp.domain.port.ReportMask;
import de.dadecker.inubit.mcp.testing.Platform;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Optional;
import java.util.SortedMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;

/**
 * Feature 028 T010 (US1 sc. 1-2, US4 sc. 4, FR-004, FR-009, research D-5 steps 1, 2, 4,
 * contracts/protocol-missing.md §1, §3, §4, §5): an import whose StartCLI output has no readable
 * protocol is judged by the verify re-export. With an equal re-export it is a success with the
 * FR-004 warning, the raw output is kept in {@code .reports/cli-output-<auditId>-import.txt}, the
 * audit record carries the warning as {@code protocolWarning.1}, and the log has one WARN line and
 * no stdout or stderr text. Each constructed fixture of T002 once.
 *
 * <p>T011 (US1 sc. 3-4, SC-002, FR-005, research D-5 steps 3, 5, 6, contracts §1, §2): with a
 * differing or failed re-export the import is {@code IMPORT_FAILED} at {@code import} with the
 * contracts §2 message, the "not verified" warning names the raw-output file, the audit record
 * carries it as {@code protocolWarning.1}, and the rollback runs. A differing re-export also writes
 * and lists {@code verify-<auditId>.diff}. An unexpected failure after the import (T010 review)
 * reports the "not verified" warning, never the "verified" one.
 *
 * <p>T012 (m3, research D-5 last paragraph, contracts §1 rollback row, §3, §4): a rollback
 * re-import without a readable protocol keeps its raw output in
 * {@code .reports/cli-output-<auditId>-rollback.txt}, logs one WARN line, and the FAILED result
 * and its audit record carry the rollback warning. The rollback state is still decided by the
 * re-export after it.
 *
 * <p>T014 (FR-010, contracts §1, §4): when the {@code .reports} folder is not writable, the raw
 * output cannot be kept. The result is the same as with a kept file except that the warning (and
 * its {@code protocolWarning.1}) has the FR-010 form, and the log has exactly one WARN line in the
 * FR-010 form instead of the normal one.
 */
@Timeout(60)
class ImportProtocolMissingTest {

    @TempDir
    Path temp;

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private Level previousLevel;
    private ImportHarness harness;
    private Path readOnlyReports;

    @BeforeEach
    void setUp() throws IOException {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        logs.setContext(context);
        logs.start();
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(logs);
        Logger ours = context.getLogger("de.dadecker");
        previousLevel = ours.getLevel();
        ours.setLevel(Level.TRACE);
        harness = ImportHarness.grpA(temp);
        harness.edit(harness.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
    }

    @AfterEach
    void tearDown() throws IOException {
        if (readOnlyReports != null) {
            Files.setPosixFilePermissions(readOnlyReports,
                PosixFilePermissions.fromString("rwxr-xr-x"));
        }
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(logs);
        logs.stop();
        context.getLogger("de.dadecker").setLevel(previousLevel);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "import_no_protocol   | StartCLI printed no import protocol",
        "import_no_total      | The import protocol has no Total line",
        "import_total_differs | The import protocol lists 5 rows but Total: 7"})
    void anImportWithoutReadableProtocolAndAnEqualReExportIsASuccessWithAWarning(String fixture,
        String reason) throws IOException {
        harness.exportGroup();
        harness.cli.expect("import ").then(spec -> harness.inubit.importArchive(
            ImportHarness.read(ScriptedProcessLauncher.importFile(spec)))).replying(fixture);
        harness.exportGroup();

        ImportService.Response response = harness.service().importArtifacts(
            harness.group("Change without protocol"));

        harness.cli.verifyComplete();
        WriteOutcome outcome = ((ImportService.Response.Completed) response).outcome();
        String file = ".reports/cli-output-" + outcome.auditId() + "-import.txt";
        String warning = "StartCLI printed no readable import protocol (" + reason + "); the"
            + " import was verified by re-export; raw output in " + file;
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.failure()).isEmpty();
        assertThat(outcome.rollback()).as("no rollback").isEmpty();
        assertThat(harness.inubit.imported).hasSize(1);
        assertThat(outcome.warnings()).containsExactly(warning);
        assertThat(outcome.reports()).as("the raw-output file is named by the warning only")
            .isEmpty();

        String stdout = hostStdout(fixture);
        String stderr = FakeProcessLauncher.fixtureText(fixture + ".stderr");
        assertThat(Files.readString(harness.root.resolve(file))).isEqualTo(
            "StartCLI printed no readable import protocol: " + reason + "\n--- stdout ---\n"
                + stdout + "--- stderr ---\n" + stderr);

        AuditRecord record = harness.audit("import_artifacts").getLast();
        assertThat(record.outcome()).isEqualTo(AuditOutcome.EXECUTED);
        assertThat(record.details()).containsExactly(entry("protocolWarning.1", warning));

        List<ILoggingEvent> missing = logs.list.stream()
            .filter(event -> event.getFormattedMessage().contains("no readable import protocol"))
            .toList();
        assertThat(missing).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).isEqualTo("StartCLI printed no readable"
                + " import protocol on " + ImportHarness.DEV.value() + " (" + reason + "); raw"
                + " output in " + file);
        });
        List<String> logged = logs.list.stream().map(ImportProtocolMissingTest::text).toList();
        outputLines(stdout, stderr, reason).forEach(line -> assertThat(logged)
            .as("no log line contains the output line %s", line)
            .noneMatch(text -> text.contains(line)));

        // leak check (Constitution II, SC-004)
        assertThat(String.join("\n", outcome.warnings())).doesNotContain(ImportHarness.PASSWORD);
        assertThat(Files.readString(harness.root.resolve(file)))
            .doesNotContain(ImportHarness.PASSWORD);
        assertThat(harness.audit.toString()).doesNotContain(ImportHarness.PASSWORD);
        assertThat(logged).noneMatch(text -> text.contains(ImportHarness.PASSWORD));
    }

    private static final String REASON = "StartCLI printed no import protocol";

    /** The next StartCLI call is an import the fake server applies, without a readable protocol. */
    private void importWithoutProtocol() {
        harness.cli.expect("import ").then(spec -> harness.inubit.importArchive(
            ImportHarness.read(ScriptedProcessLauncher.importFile(spec))))
            .replying("import_no_protocol");
    }

    private WriteOutcome failedImport() {
        ImportService.Response response = harness.service().importArtifacts(
            harness.group("Change without protocol"));
        harness.cli.verifyComplete();
        WriteOutcome outcome = ((ImportService.Response.Completed) response).outcome();
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.FAILED);
        assertThat(outcome.commit()).isEmpty();
        return outcome;
    }

    /** The contracts §1 warning of a failed import without protocol; asserts the file exists. */
    private String notVerified(WriteOutcome outcome) {
        String file = ".reports/cli-output-" + outcome.auditId() + "-import.txt";
        assertThat(harness.root.resolve(file)).isRegularFile();
        return "StartCLI printed no readable import protocol (" + REASON + "); the import was"
            + " not verified; raw output in " + file;
    }

    private void auditedAsFailedWith(String warning) {
        AuditRecord record = harness.audit("import_artifacts").getLast();
        assertThat(record.outcome()).isEqualTo(AuditOutcome.FAILED);
        assertThat(record.details()).containsExactly(entry("protocolWarning.1", warning));
    }

    /**
     * Leak check (Constitution II, SC-004) of a failed import: the password is in neither the
     * result (failure message, warnings), a {@code .reports} file, the audit nor the log.
     */
    private void leaksNoPassword(WriteOutcome outcome) throws IOException {
        assertThat(outcome.toString()).doesNotContain(ImportHarness.PASSWORD);
        try (Stream<Path> files = Files.list(harness.root.resolve(".reports"))) {
            for (Path file : files.toList()) {
                assertThat(Files.readString(file)).as(file.getFileName().toString())
                    .doesNotContain(ImportHarness.PASSWORD);
            }
        }
        assertThat(harness.audit.toString()).doesNotContain(ImportHarness.PASSWORD);
        assertThat(logs.list.stream().map(ImportProtocolMissingTest::text))
            .noneMatch(text -> text.contains(ImportHarness.PASSWORD));
    }

    @Test
    void anImportWithoutProtocolAndADifferingReExportFailsAtImportWithAVerifyReport()
        throws IOException {
        harness.inubit.tamperNextImport = new String[] {"xPos=\"140\"", "xPos=\"999\""};
        harness.exportGroup();
        importWithoutProtocol();
        harness.exportGroup().importApplied().exportGroup();

        WriteOutcome outcome = failedImport();

        assertThat(outcome.failure()).contains(new WriteOutcome.Failure(ErrorCode.IMPORT_FAILED,
            "import", "StartCLI printed no readable import protocol (" + REASON + ") and the"
                + " re-export differs from the sent artifacts; see the verify report"));
        String report = ".reports/verify-" + outcome.auditId() + ".diff";
        assertThat(outcome.reports()).containsExactly(report);
        assertThat(Files.readString(harness.root.resolve(report))).contains("xPos=\"999\"");
        String warning = notVerified(outcome);
        assertThat(outcome.warnings()).containsExactly(warning);
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        assertThat(harness.inubit.imported).as("the import and its rollback").hasSize(2);
        assertThat(harness.inubit.workflowXml()).doesNotContain("xPos=\"999\"");
        auditedAsFailedWith(warning);
        leaksNoPassword(outcome);
    }

    @Test
    void anImportWithoutProtocolAndAFailedReExportFailsAtImport() throws IOException {
        harness.exportGroup();
        importWithoutProtocol();
        harness.exportFails().exportGroup().importApplied().exportGroup();

        WriteOutcome outcome = failedImport();

        assertThat(outcome.failure()).hasValueSatisfying(failure -> {
            assertThat(failure.code()).isEqualTo(ErrorCode.IMPORT_FAILED);
            assertThat(failure.step()).isEqualTo("import");
            assertThat(failure.message()).startsWith("StartCLI printed no readable import"
                + " protocol (" + REASON + ") and the re-export failed: ")
                .contains("Workflow group not found");
        });
        assertThat(outcome.reports()).isEmpty();
        try (Stream<Path> files = Files.list(harness.root.resolve(".reports"))) {
            assertThat(files).noneMatch(file -> file.getFileName().toString()
                .startsWith("verify-"));
        }
        String warning = notVerified(outcome);
        assertThat(outcome.warnings()).containsExactly(warning);
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        assertThat(harness.inubit.imported).as("the import and its rollback").hasSize(2);
        auditedAsFailedWith(warning);
        leaksNoPassword(outcome);
    }

    /** The next StartCLI call is the rollback re-import: no readable protocol, applied or not. */
    private void rollbackWithoutProtocol(boolean applied) {
        if (applied) {
            importWithoutProtocol();
        } else {
            harness.cli.expect("import ").replying("import_no_protocol");
        }
    }

    /** The contracts §1 rollback warning; asserts the content of its raw-output file (§3). */
    private String rollbackWarning(WriteOutcome outcome) throws IOException {
        String file = ".reports/cli-output-" + outcome.auditId() + "-rollback.txt";
        assertThat(Files.readString(harness.root.resolve(file))).isEqualTo(
            "StartCLI printed no readable import protocol: " + REASON + "\n--- stdout ---\n"
                + FakeProcessLauncher.fixtureText("import_no_protocol.stdout")
                + "--- stderr ---\n"
                + FakeProcessLauncher.fixtureText("import_no_protocol.stderr"));
        return "The rollback re-import printed no readable StartCLI protocol (" + REASON + ");"
            + " the rollback was decided by re-export; raw output in " + file;
    }

    /** The contracts §4 WARN line of a missing protocol whose raw output is {@code file}. */
    private static String missingProtocolLine(String file) {
        return "StartCLI printed no readable import protocol on " + ImportHarness.DEV.value()
            + " (" + REASON + "); raw output in " + file;
    }

    /** Asserts that the log has exactly these missing-protocol lines, each WARN, and no output. */
    private void loggedMissingProtocol(String... lines) throws IOException {
        List<ILoggingEvent> missing = logs.list.stream()
            .filter(event -> event.getFormattedMessage().contains("no readable import protocol"))
            .toList();
        assertThat(missing).extracting(ILoggingEvent::getLevel).containsOnly(Level.WARN);
        assertThat(missing).extracting(ILoggingEvent::getFormattedMessage)
            .containsExactly(lines);
        List<String> logged = logs.list.stream().map(ImportProtocolMissingTest::text).toList();
        outputLines(FakeProcessLauncher.fixtureText("import_no_protocol.stdout"),
            FakeProcessLauncher.fixtureText("import_no_protocol.stderr"), REASON)
            .forEach(line -> assertThat(logged)
                .as("no log line contains the output line %s", line)
                .noneMatch(text -> text.contains(line)));
    }

    @Test
    void aRollbackReImportWithoutProtocolAfterAProtocolMismatchIsDecidedByTheReExport()
        throws IOException {
        harness.inubit.extraProtocolRow = "Module-0777";
        harness.exportGroup().importApplied().exportGroup();
        rollbackWithoutProtocol(true);
        harness.exportGroup();

        WriteOutcome outcome = failedImport();

        assertThat(outcome.failure()).hasValueSatisfying(failure -> {
            assertThat(failure.code()).isEqualTo(ErrorCode.IMPORT_FAILED);
            assertThat(failure.step()).isEqualTo("protocol");
            assertThat(failure.message()).contains("Module-0777");
        });
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        assertThat(harness.inubit.imported).as("the import and its rollback").hasSize(2);
        assertThat(harness.inubit.workflowXml()).contains("xPos=\"120\"")
            .doesNotContain("xPos=\"140\"");
        String warning = rollbackWarning(outcome);
        assertThat(outcome.warnings()).containsExactly(warning);
        assertThat(outcome.reports()).isEmpty();
        assertThat(harness.root.resolve(".reports/cli-output-" + outcome.auditId()
            + "-import.txt")).as("the import had a protocol").doesNotExist();
        auditedAsFailedWith(warning);
        loggedMissingProtocol(missingProtocolLine(".reports/cli-output-" + outcome.auditId()
            + "-rollback.txt"));
        leaksNoPassword(outcome);
    }

    @Test
    void anImportAndItsRollbackWithoutProtocolCarryBothWarnings() throws IOException {
        harness.inubit.tamperNextImport = new String[] {"xPos=\"140\"", "xPos=\"999\""};
        harness.exportGroup();
        importWithoutProtocol();
        harness.exportGroup();
        rollbackWithoutProtocol(true);
        harness.exportGroup();

        WriteOutcome outcome = failedImport();

        assertThat(outcome.failure()).hasValueSatisfying(failure -> {
            assertThat(failure.code()).isEqualTo(ErrorCode.IMPORT_FAILED);
            assertThat(failure.step()).isEqualTo("import");
        });
        assertThat(outcome.reports()).containsExactly(".reports/verify-" + outcome.auditId()
            + ".diff");
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        String imported = notVerified(outcome);
        String rolledBack = rollbackWarning(outcome);
        assertThat(outcome.warnings()).containsExactly(imported, rolledBack);
        AuditRecord record = harness.audit("import_artifacts").getLast();
        assertThat(record.outcome()).isEqualTo(AuditOutcome.FAILED);
        assertThat(record.details()).containsExactly(entry("protocolWarning.1", imported),
            entry("protocolWarning.2", rolledBack));
        loggedMissingProtocol(
            missingProtocolLine(".reports/cli-output-" + outcome.auditId() + "-import.txt"),
            missingProtocolLine(".reports/cli-output-" + outcome.auditId() + "-rollback.txt"));
        leaksNoPassword(outcome);
    }

    @Test
    void aRollbackReImportWithoutProtocolThatRestoredNothingFailed() throws IOException {
        harness.inubit.extraProtocolRow = "Module-0777";
        harness.exportGroup().importApplied().exportGroup();
        rollbackWithoutProtocol(false);
        harness.exportGroup();

        WriteOutcome outcome = failedImport();

        assertThat(outcome.rollback()).as("decided by the re-export")
            .contains(WriteOutcome.Rollback.FAILED);
        assertThat(outcome.failure().orElseThrow().message())
            .contains("the rollback failed: the backup " + outcome.auditId() + " is kept");
        String warning = rollbackWarning(outcome);
        assertThat(outcome.warnings()).containsExactly(warning);
        auditedAsFailedWith(warning);
        loggedMissingProtocol(missingProtocolLine(".reports/cli-output-" + outcome.auditId()
            + "-rollback.txt"));
        leaksNoPassword(outcome);
    }

    /**
     * T010 review: the import was verified by re-export, then the write-back failed unexpectedly;
     * the FAILED result and its audit record name the raw-output file as "not verified".
     */
    @Test
    void anUnexpectedFailureAfterAVerifiedImportWithoutProtocolIsNotVerified() throws IOException {
        harness.archives = port -> new FailingWriteBack(port);
        harness.exportGroup();
        importWithoutProtocol();
        harness.exportGroup().exportGroup().importApplied().exportGroup();

        WriteOutcome outcome = failedImport();

        assertThat(outcome.failure()).hasValueSatisfying(failure -> {
            assertThat(failure.code()).isEqualTo(ErrorCode.IMPORT_FAILED);
            assertThat(failure.step()).isEqualTo("commit");
            assertThat(failure.message()).contains("unexpected", "IllegalStateException");
        });
        String warning = notVerified(outcome);
        assertThat(outcome.warnings()).containsExactly(warning);
        auditedAsFailedWith(warning);
        leaksNoPassword(outcome);
    }

    /** Delegates; throws in the write-back once something was imported (T010 review). */
    private final class FailingWriteBack implements ImportArchivePort {

        private final ImportArchivePort port;

        FailingWriteBack(ImportArchivePort port) {
            this.port = port;
        }

        @Override
        public Archive assemble(Build build) {
            return port.assemble(build);
        }

        @Override
        public boolean equivalent(String path, byte[] expected, byte[] actual) {
            return port.equivalent(path, expected, actual);
        }

        @Override
        public boolean importedAs(String path, byte[] sent, byte[] server) {
            return port.importedAs(path, sent, server);
        }

        @Override
        public ReportMask reportMask(SortedMap<String, byte[]> sent,
            SortedMap<String, byte[]> server, List<byte[]> archives) {
            return port.reportMask(sent, server, archives);
        }

        @Override
        public byte[] connectionOrdered(String path, byte[] file) {
            return port.connectionOrdered(path, file);
        }

        @Override
        public boolean differsOnlyInConnectionOrder(String path, byte[] existing,
            byte[] rendered) {
            if (!harness.inubit.imported.isEmpty()) {
                throw new IllegalStateException("boom");
            }
            return port.differsOnlyInConnectionOrder(path, existing, rendered);
        }

        @Override
        public Optional<String> checkinComment(byte[] file) {
            return port.checkinComment(file);
        }

        @Override
        public Optional<Boolean> active(byte[] file) {
            return port.active(file);
        }

        @Override
        public byte[] withActive(byte[] file, boolean active) {
            return port.withActive(file, active);
        }
    }

    /** Makes {@code .reports} a read-only folder (FR-010); {@link #tearDown} makes it writable. */
    private void reportsNotWritable() throws IOException {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
        readOnlyReports = Files.createDirectories(harness.root.resolve(".reports"));
        Files.setPosixFilePermissions(readOnlyReports,
            PosixFilePermissions.fromString("r-xr-xr-x"));
    }

    /**
     * Asserts that the log has exactly one line about the missing protocol, the WARN line of
     * contracts §4 in its FR-010 form, and no output text; returns its {@code <why>}.
     */
    private String loggedNotKept() {
        String head = "The raw StartCLI output of import on " + ImportHarness.DEV.value()
            + " could not be kept: ";
        List<ILoggingEvent> lines = logs.list.stream()
            .filter(event -> event.getFormattedMessage().contains("no readable import protocol")
                || event.getFormattedMessage().contains("could not be kept"))
            .toList();
        assertThat(lines).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).startsWith(head);
        });
        List<String> logged = logs.list.stream().map(ImportProtocolMissingTest::text).toList();
        outputLines(FakeProcessLauncher.fixtureText("import_no_protocol.stdout"),
            FakeProcessLauncher.fixtureText("import_no_protocol.stderr"), REASON)
            .forEach(line -> assertThat(logged)
                .as("no log line contains the output line %s", line)
                .noneMatch(text -> text.contains(line)));
        assertThat(logged).noneMatch(text -> text.contains(ImportHarness.PASSWORD));
        String why = lines.getFirst().getFormattedMessage().substring(head.length());
        assertThat(why).isNotBlank();
        return why;
    }

    @Test
    void anImportWhoseRawOutputCannotBeKeptIsStillASuccessWithTheFr010Warning()
        throws IOException {
        reportsNotWritable();
        harness.exportGroup();
        importWithoutProtocol();
        harness.exportGroup();

        ImportService.Response response = harness.service().importArtifacts(
            harness.group("Change without protocol"));

        harness.cli.verifyComplete();
        WriteOutcome outcome = ((ImportService.Response.Completed) response).outcome();
        String why = loggedNotKept();
        String warning = "StartCLI printed no readable import protocol (" + REASON + "); the"
            + " import was verified by re-export; the raw StartCLI output could not be kept ("
            + why + ")";
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.failure()).isEmpty();
        assertThat(outcome.rollback()).as("no rollback").isEmpty();
        assertThat(outcome.commit()).isPresent();
        assertThat(harness.inubit.imported).hasSize(1);
        assertThat(outcome.warnings()).containsExactly(warning);
        assertThat(outcome.reports()).isEmpty();
        assertThat(harness.root.resolve(".reports/cli-output-" + outcome.auditId()
            + "-import.txt")).doesNotExist();
        AuditRecord record = harness.audit("import_artifacts").getLast();
        assertThat(record.outcome()).isEqualTo(AuditOutcome.EXECUTED);
        assertThat(record.details()).containsExactly(entry("protocolWarning.1", warning));
        assertThat(String.join("\n", outcome.warnings())).doesNotContain(ImportHarness.PASSWORD);
        assertThat(harness.audit.toString()).doesNotContain(ImportHarness.PASSWORD);
    }

    @Test
    void anImportWhoseRawOutputCannotBeKeptAndWhoseReExportFailedStillFailsAtImport()
        throws IOException {
        reportsNotWritable();
        harness.exportGroup();
        importWithoutProtocol();
        harness.exportFails().exportGroup().importApplied().exportGroup();

        WriteOutcome outcome = failedImport();

        String why = loggedNotKept();
        assertThat(outcome.failure()).hasValueSatisfying(failure -> {
            assertThat(failure.code()).isEqualTo(ErrorCode.IMPORT_FAILED);
            assertThat(failure.step()).isEqualTo("import");
            assertThat(failure.message()).startsWith("StartCLI printed no readable import"
                + " protocol (" + REASON + ") and the re-export failed: ")
                .contains("Workflow group not found");
        });
        String warning = "StartCLI printed no readable import protocol (" + REASON + "); the"
            + " import was not verified; the raw StartCLI output could not be kept (" + why + ")";
        assertThat(outcome.warnings()).containsExactly(warning);
        assertThat(outcome.reports()).isEmpty();
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        assertThat(harness.inubit.imported).as("the import and its rollback").hasSize(2);
        auditedAsFailedWith(warning);
    }

    /**
     * The fixture's stdout as {@code CliRunner} reads it on this host: unchanged on macOS and
     * Linux; on Windows {@code OutputDecoder} turns CRLF into LF (feature 013, FR-006), and the
     * constructed protocol fixtures keep INUBIT's CRLF row ends.
     */
    private static String hostStdout(String fixture) {
        String stdout = FakeProcessLauncher.fixtureText(fixture + ".stdout");
        return Platform.windows() ? stdout.replace("\r\n", "\n") : stdout;
    }

    /**
     * The non-blank lines of the raw output, except those the parser's reason quotes
     * ({@code Total: 7}), which the WARN line names by design.
     */
    private static Stream<String> outputLines(String stdout, String stderr, String reason) {
        return Stream.concat(stdout.lines(), stderr.lines()).map(String::strip)
            .filter(line -> !line.isEmpty() && !reason.contains(line));
    }

    private static String text(ILoggingEvent event) {
        return event.getFormattedMessage() + (event.getThrowableProxy() == null ? ""
            : ThrowableProxyUtil.asString(event.getThrowableProxy()));
    }
}
