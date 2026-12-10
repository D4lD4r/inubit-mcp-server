package de.dadecker.inubit.mcp.security;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReader;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures.SyntheticSecret;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.application.ImportHarness;
import de.dadecker.inubit.mcp.application.ImportService;
import de.dadecker.inubit.mcp.domain.model.ImportScope;
import de.dadecker.inubit.mcp.domain.model.WriteOutcome;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

/**
 * T017 (feature 004, FR-012, SC-004, Constitution II): imports of every feature-003 fixture
 * with the target's secrets put back — no synthetic secret value reaches the workspace, the
 * history objects, the backup manifests, the audit, the results or the logs; the private
 * temporary directory of the import ZIP is gone; the values inside the captured import archive
 * are the target's.
 *
 * <p>Feature 028 T015 (US4 sc. 2-3, SC-004, contracts/protocol-missing.md §3): an import and its
 * rollback re-import whose StartCLI output has no protocol and echoes the registered password in
 * stdout and stderr, each beyond 64 KiB, leave the password in clear text in neither the result,
 * the audit, the log, {@code .reports/cli-output-*} nor {@code .reports/verify-*}; each raw-output
 * file holds the masked output cut with a truncation marker per section.
 */
@Timeout(120)
class ImportSecretLeakTest {

    @TempDir
    Path temp;

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private Level previousLevel;
    private Set<Path> temporaryBefore;

    @BeforeEach
    void captureLogs() throws IOException {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        logs.setContext(context);
        logs.start();
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(logs);
        Logger ours = context.getLogger("de.dadecker");
        previousLevel = ours.getLevel();
        ours.setLevel(Level.TRACE);
        temporaryBefore = importDirectories();
    }

    @AfterEach
    void tearDown() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(logs);
        logs.stop();
        context.getLogger("de.dadecker").setLevel(previousLevel);
    }

    @Test
    void aDiagramGroupWithSecretsLeavesNoSecretOutsideTheImportArchive() throws IOException {
        ImportHarness harness = new ImportHarness(temp, ArtifactFixtures.bytes("grp-b.zip"),
            "OWNERS", "GRP-02");
        harness.edit(harness.workflow("Workflow-0006"), "xPos=\"", "xPos=\"1");
        String module = harness.moduleDirectory("Module-0028") + "/module.xml";
        harness.edit(module, "</Properties>",
            "<Property name=\"x.added\">1</Property></Properties>");
        harness.exportGroup().importApplied("--importWorkflow --importUser 'OWNERS'"
            + " --returnProtocol").exportGroup();

        WriteOutcome outcome = run(harness, harness.group("Secret safe change"));

        assertThat(outcome.modified()).containsExactly("Workflow-0006", "Module-0028");
        assertNoLeak(harness, "grp-b.zip", outcome);
        String sent = archiveText(harness.inubit.imported.get(0));
        for (SyntheticSecret secret : secrets("grp-b.zip")) {
            if (secret.location().startsWith("workflow Workflow-0006")
                || secret.location().startsWith("module/module-0028.xml")) {
                assertThat(sent).as(secret.location()).contains(secret.value());
            }
        }
    }

    @Test
    void aFailedImportWithRollbackLeavesNoSecretInItsReportsAndRollsBackWithTheTargetsValues()
        throws IOException {
        // review m1: the verify difference and the rollback archive of a FAILED call
        ImportHarness harness = new ImportHarness(temp, ArtifactFixtures.bytes("grp-b.zip"),
            "OWNERS", "GRP-02");
        harness.edit(harness.workflow("Workflow-0006"), "xPos=\"", "xPos=\"1");
        String module = harness.moduleDirectory("Module-0028") + "/module.xml";
        harness.edit(module, "</Properties>",
            "<Property name=\"x.added\">1</Property></Properties>");
        harness.inubit.tamperNextImport = new String[] {"xPos=\"1", "xPos=\"9"};
        String options = "--importWorkflow --importUser 'OWNERS' --returnProtocol";
        harness.exportGroup().importApplied(options).exportGroup().importApplied(options)
            .exportGroup();

        ImportService.Response response = harness.service().importArtifacts(
            harness.group("Secret safe failure"));

        harness.cli.verifyComplete();
        WriteOutcome outcome = ((ImportService.Response.Completed) response).outcome();
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.FAILED);
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        assertThat(outcome.reports()).anyMatch(report -> report.startsWith(".reports/verify-"));
        assertThat(Files.readString(harness.root.resolve(outcome.reports().get(0))))
            .contains("xPos");
        assertNoLeak(harness, "grp-b.zip", outcome);
        String rollback = archiveText(harness.inubit.imported.get(1));
        for (SyntheticSecret secret : secrets("grp-b.zip")) {
            if (secret.location().startsWith("workflow Workflow-0006")
                || secret.location().startsWith("module/module-0028.xml")) {
                assertThat(rollback).as("rollback: " + secret.location())
                    .contains(secret.value());
            }
        }
    }

    @Test
    void aDiagramGroupWithoutSecretsLeavesNothing() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        harness.edit(harness.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
        harness.exportGroup().importApplied().exportGroup();

        assertNoLeak(harness, "grp-a.zip", run(harness, harness.group("No secrets")));
    }

    @Test
    void moduleImportsPutTheTargetsValuesBack() throws IOException {
        for (String fixture : List.of("module-one.zip", "module-smime.zip")) {
            Path dir = Files.createDirectories(temp.resolve(fixture));
            var raw = new ArchiveReader().read(ArtifactFixtures.bytes(fixture));
            var entry = raw.moduleIndex().get(0);
            ImportHarness harness = ImportHarness.module(dir, ArtifactFixtures.bytes(fixture),
                "OWNERS", entry.name(), entry.pluginType());
            String module = harness.moduleDirectory(entry.name()) + "/module.xml";
            harness.edit(module, "</Properties>",
                "<Property name=\"x.added\">1</Property></Properties>");
            harness.exportModule(entry.pluginType(), entry.name())
                .importApplied("--importModule --importUser 'OWNERS' --returnProtocol")
                .exportModule(entry.pluginType(), entry.name());

            WriteOutcome outcome = run(harness, new ImportService.ImportRequest("dev/node1",
                Optional.of("OWNERS"), Optional.empty(), List.of(new ImportScope.Module(
                    entry.name(), Optional.of(entry.pluginType()))), "Module secrets",
                Optional.empty(), Optional.empty()));

            assertNoLeak(harness, fixture, outcome);
            String sent = archiveText(harness.inubit.imported.get(0));
            for (SyntheticSecret secret : secrets(fixture)) {
                assertThat(sent).as(fixture + " " + secret.location()).contains(secret.value());
            }
        }
    }

    /** A line of StartCLI output that echoes the registered password (constructed, T015). */
    private static final String ECHO = "connected as jdoe with " + ImportHarness.PASSWORD + "\n";
    private static final String NO_PROTOCOL_STDOUT = "JAVA_HOME is set\nPassword: \n"
        + ECHO.repeat(70_000 / ECHO.length() + 1);
    private static final String NO_PROTOCOL_STDERR = ("echo " + ECHO).repeat(70_000
        / ECHO.length() + 1);

    @Test
    void anImportAndItsRollbackWithoutProtocolEchoingThePasswordKeepItMaskedAndCut()
        throws IOException {
        assertThat(NO_PROTOCOL_STDOUT.length()).isGreaterThan(65_536);
        assertThat(NO_PROTOCOL_STDERR.length()).isGreaterThan(65_536);
        ImportHarness harness = ImportHarness.grpA(temp);
        harness.edit(harness.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
        harness.inubit.tamperNextImport = new String[] {"xPos=\"140\"", "xPos=\"999\""};
        harness.exportGroup();
        importWithoutProtocolEchoingThePassword(harness);
        harness.exportGroup();
        importWithoutProtocolEchoingThePassword(harness);
        harness.exportGroup();

        ImportService.Response response = harness.service().importArtifacts(
            harness.group("Echoed password"));

        harness.cli.verifyComplete();
        WriteOutcome outcome = ((ImportService.Response.Completed) response).outcome();
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.FAILED);
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        String prefix = ".reports/cli-output-" + outcome.auditId();
        assertThat(outcome.warnings()).hasSize(2)
            .anyMatch(warning -> warning.endsWith("raw output in " + prefix + "-import.txt"))
            .anyMatch(warning -> warning.endsWith("raw output in " + prefix + "-rollback.txt"));
        String verify = ".reports/verify-" + outcome.auditId() + ".diff";
        assertThat(outcome.reports()).containsExactly(verify);

        for (String call : List.of("import", "rollback")) {
            String file = Files.readString(harness.root.resolve(prefix + "-" + call + ".txt"));
            assertThat(file).as(call).doesNotContain(ImportHarness.PASSWORD)
                .contains("connected as jdoe with " + SecretScrubber.MASK)
                .contains("[truncated: " + masked(NO_PROTOCOL_STDOUT) + " bytes, 32768 bytes"
                    + " kept]\n--- stderr ---\n")
                .endsWith("[truncated: " + masked(NO_PROTOCOL_STDERR) + " bytes, 32768 bytes"
                    + " kept]\n");
        }
        assertThat(Files.readString(harness.root.resolve(verify)))
            .doesNotContain(ImportHarness.PASSWORD);
        assertThat(outcome.toString()).doesNotContain(ImportHarness.PASSWORD);
        assertThat(harness.audit.toString()).doesNotContain(ImportHarness.PASSWORD);
        assertThat(logText()).doesNotContain("connected as jdoe with");
        assertNoLeak(harness, "grp-a.zip", outcome);
    }

    /**
     * The next StartCLI call is an import the fake server applies; it prints no protocol and
     * echoes the password ({@link #NO_PROTOCOL_STDOUT}, {@link #NO_PROTOCOL_STDERR}).
     */
    private static void importWithoutProtocolEchoingThePassword(ImportHarness harness) {
        harness.cli.expect("import ").then(spec -> {
            try {
                harness.inubit.importArchive(
                    Files.readAllBytes(ScriptedProcessLauncher.importFile(spec)));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).answering(spec -> new ScriptedProcessLauncher.Reply(NO_PROTOCOL_STDOUT,
            NO_PROTOCOL_STDERR, 0));
    }

    /** The UTF-8 size of {@code output} once the password is masked. */
    private static int masked(String output) {
        return output.replace(ImportHarness.PASSWORD, SecretScrubber.MASK)
            .getBytes(StandardCharsets.UTF_8).length;
    }

    private static WriteOutcome run(ImportHarness harness,
        ImportService.ImportRequest request) {
        ImportService.Response response = harness.service().importArtifacts(request);
        harness.cli.verifyComplete();
        WriteOutcome outcome = ((ImportService.Response.Completed) response).outcome();
        assertThat(outcome.outcome()).as(outcome.toString())
            .isEqualTo(WriteOutcome.Outcome.EXECUTED);
        return outcome;
    }

    private static List<SyntheticSecret> secrets(String fixture) {
        return ArtifactFixtures.syntheticSecrets().stream()
            .filter(secret -> secret.fixture().equals(fixture))
            .filter(secret -> !secret.kind().equals("savedTestMessage")).toList();
    }

    private void assertNoLeak(ImportHarness harness, String fixture, WriteOutcome outcome)
        throws IOException {
        String workspace = workspaceText(harness.root);
        String history = historyObjects(harness.root);
        String manifests = manifestText(harness.backups.root());
        String audit = harness.audit.toString();
        String result = outcome.toString();
        String log = logText();
        for (SyntheticSecret secret : ArtifactFixtures.syntheticSecrets()) {
            String value = secret.value();
            assertThat(workspace).as("workspace: " + secret.location()).doesNotContain(value);
            assertThat(history).as("history: " + secret.location()).doesNotContain(value);
            assertThat(manifests).as("backup manifest: " + secret.location())
                .doesNotContain(value);
            assertThat(audit).as("audit: " + secret.location()).doesNotContain(value);
            assertThat(result).as("result: " + secret.location()).doesNotContain(value);
            assertThat(log).as("log: " + secret.location()).doesNotContain(value);
        }
        assertThat(log).doesNotContain(ImportHarness.PASSWORD);
        assertThat(importDirectories()).as("the private import directory is gone")
            .isEqualTo(temporaryBefore);
        assertThat(fixture).isNotEmpty();
    }

    private static String archiveText(byte[] zip) {
        return ArtifactFixtures.entries(zip).values().stream()
            .map(bytes -> new String(bytes, StandardCharsets.ISO_8859_1))
            .collect(Collectors.joining("\n"));
    }

    private static String workspaceText(Path root) throws IOException {
        StringBuilder text = new StringBuilder();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path file : walk.filter(Files::isRegularFile)
                .filter(file -> !root.relativize(file).startsWith(".git")).toList()) {
                text.append(new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1));
            }
        }
        return text.toString();
    }

    private static String manifestText(Path backups) throws IOException {
        StringBuilder text = new StringBuilder();
        if (Files.isDirectory(backups)) {
            try (Stream<Path> files = Files.list(backups)) {
                for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                    text.append(Files.readString(file));
                }
            }
        }
        return text.toString();
    }

    /** Every object of the history, decompressed ({@code git cat-file --batch-all-objects}). */
    private static String historyObjects(Path root) throws IOException {
        ProcessBuilder builder = new ProcessBuilder("git", "-C", root.toString(), "cat-file",
            "--batch-all-objects", "--batch").redirectErrorStream(true);
        builder.environment().put("GIT_CONFIG_NOSYSTEM", "1");
        builder.environment().put("GIT_CONFIG_GLOBAL", "/dev/null");
        Process git = builder.start();
        git.getOutputStream().close();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = git.getInputStream()) {
            in.transferTo(out);
        }
        try {
            assertThat(git.waitFor()).isZero();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return out.toString(StandardCharsets.ISO_8859_1);
    }

    /** This JVM's import directories ({@code inubit-mcp-export-<profile>-<pid>-<random>}). */
    private static Set<Path> importDirectories() throws IOException {
        Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
        // other test JVMs running in parallel create and delete their own directories here
        String prefix = "inubit-mcp-export-acme-" + ProcessHandle.current().pid() + "-";
        try (Stream<Path> entries = Files.list(tmp)) {
            return entries.filter(p -> p.getFileName().toString().startsWith(prefix))
                .collect(Collectors.toSet());
        }
    }

    private String logText() {
        StringBuilder text = new StringBuilder();
        for (ILoggingEvent event : logs.list) {
            text.append(event.getFormattedMessage()).append('\n');
            if (event.getThrowableProxy() != null) {
                text.append(ThrowableProxyUtil.asString(event.getThrowableProxy())).append('\n');
            }
        }
        return text.toString();
    }
}
