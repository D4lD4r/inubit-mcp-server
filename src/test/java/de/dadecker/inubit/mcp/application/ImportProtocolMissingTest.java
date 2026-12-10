package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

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
import de.dadecker.inubit.mcp.domain.model.WriteOutcome;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
 */
@Timeout(60)
class ImportProtocolMissingTest {

    @TempDir
    Path temp;

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private Level previousLevel;
    private ImportHarness harness;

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
    void tearDown() {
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

        String stdout = FakeProcessLauncher.fixtureText(fixture + ".stdout");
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
