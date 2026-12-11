package de.dadecker.inubit.mcp.adapter.cli;

import static de.dadecker.inubit.mcp.adapter.TestNodeConfig.storeLabels;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.dadecker.inubit.mcp.adapter.CredentialGuard;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.config.CliPaths;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ImportOutcome;
import de.dadecker.inubit.mcp.domain.model.ImportProtocol;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import de.dadecker.inubit.mcp.domain.port.ImportPort.Mode;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestPermits;
import de.dadecker.inubit.mcp.testing.WindowsAcl;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * T013 (feature 004, research D-8): the StartCLI import with the recorded protocols — the exact
 * command line, the archive in a private temporary directory that is gone afterwards on every
 * path, the parsed protocol, NOK and timeout. Feature 028 (T006, research D-2, D-3): exit code 0
 * without a readable protocol is a missing protocol with the masked raw output.
 */
@Timeout(30)
class CliImportRunnerTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final WritePermit PERMIT = TestPermits.of(DEV, Capability.DEVELOPMENT_WRITE);
    private static final String PASSWORD = "S3cr3t-import-pw";
    private static final byte[] ARCHIVE = {'P', 'K', 3, 4, 'i', 'm', 'p'};
    private static final Pattern IMPORT_FILE = Pattern.compile("--importFile '([^']+)'");
    /** Owner-only permissions on POSIX; the Windows access list is checked on Windows (T019). */
    private static final boolean POSIX =
        FileSystems.getDefault().supportedFileAttributeViews().contains("posix");

    @TempDir
    Path cliHome;
    @TempDir
    Path tempRoot;

    private final CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT",
        DEV), new MutableClock(Instant.parse("2026-10-07T08:00:00Z")));

    @BeforeEach
    void installFakeCli() throws IOException {
        FakeStartCli.install(cliHome);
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

    private CliImportRunner runner(ScriptedProcessLauncher cli) {
        return runner(cli, PrivateFiles.forHost());
    }

    private CliImportRunner runner(ScriptedProcessLauncher cli, PrivateFileSystem files) {
        // the node's scrubber holds its credentials, as in production (V81PortSet.classifier)
        SecretScrubber scrubber = new SecretScrubber();
        NodeCredentials credentials = new NodeCredentials(DEV,
            Optional.of(new SourcedValue<>("jdoe", "INUBIT_DEV_USERNAME")),
            Optional.of(new SourcedValue<>(scrubber.register(PASSWORD), "INUBIT_DEV_PASSWORD")),
            Optional.empty(), Optional.empty());
        return new CliImportRunner(TestNodeConfig.node().cliHome(cliHome)
            .cliJavaHome(Path.of("/opt/jdk-17")).cliExportTimeout(Duration.ofMillis(500)).build(),
            credentials, guard, TestCliRunners.forHost(cli, Map.of("PATH", Platform.searchPath()),
                new CliResources("acme", files)), new CliOutputClassifier(scrubber),
            tempRoot);
    }

    private List<Path> leftovers() throws IOException {
        try (Stream<Path> files = Files.list(tempRoot)) {
            return files.toList();
        }
    }

    private static ImportProtocol read(ImportOutcome outcome) {
        assertThat(outcome).isInstanceOf(ImportOutcome.Read.class);
        return ((ImportOutcome.Read) outcome).protocol();
    }

    private ImportOutcome.ProtocolMissing missing(ScriptedProcessLauncher cli) {
        ImportOutcome outcome = runner(cli).importArchive(ARCHIVE, Mode.WORKFLOW, "jdoe", PERMIT);
        assertThat(outcome).isInstanceOf(ImportOutcome.ProtocolMissing.class);
        return (ImportOutcome.ProtocolMissing) outcome;
    }

    private static Path importFile(String commandLine) {
        Matcher matcher = IMPORT_FILE.matcher(commandLine);
        assertThat(matcher.find()).as(commandLine).isTrue();
        return Path.of(matcher.group(1));
    }

    @Test
    void aWorkflowImportForAUserRunsTheExactCommandAndParsesTheProtocol() throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher()
            .expect(Pattern.compile("^import --importFile '[^']+/import\\.zip' --importWorkflow"
                + " --importUser 'jdoe' --returnProtocol$"))
            .replying("import_created").capturingImportFile();

        ImportProtocol protocol = read(runner(cli).importArchive(ARCHIVE, Mode.WORKFLOW, "jdoe",
            PERMIT));

        assertThat(protocol.total()).isEqualTo(5);
        assertThat(protocol.created()).hasSize(5);
        assertThat(cli.launches().get(0).importFile()).isEqualTo(ARCHIVE);
        Path file = importFile(cli.execCommands().get(0));
        // on Windows the runner expands 8.3 names such as RUNNER~1 of the runner's %TEMP% (R-3)
        assertThat(file.getParent().getParent())
            .isEqualTo(CliPaths.forCommand(tempRoot, Platform.windows()));
        assertThat(file).doesNotExist();
        assertThat(leftovers()).isEmpty();
        cli.verifyComplete();
    }

    @Test
    void theArchiveIsOwnerOnlyWhileStartCliRuns() {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher().expect("import ")
            .replying("import_workflow_only").then(spec -> {
                Path file = importFile(ScriptedProcessLauncher.execCommand(spec));
                if (POSIX) {
                    try {
                        assertThat(java.nio.file.attribute.PosixFilePermissions.toString(
                            Files.getPosixFilePermissions(file.getParent())))
                            .isEqualTo("rwx------");
                        assertThat(java.nio.file.attribute.PosixFilePermissions.toString(
                            Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }
                if (Platform.windows()) {
                    // feature 013 (T019, FR-007): only this account and SYSTEM, the archive with
                    // a protected list of its own
                    try {
                        WindowsAcl.assertPrivate(file.getParent(),
                            WindowsAcl.DIRECTORY_INHERITANCE);
                        WindowsAcl.assertPrivate(file, "None");
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(e);
                    }
                }
            });

        runner(cli).importArchive(ARCHIVE, Mode.WORKFLOW, "jdoe", PERMIT);

        cli.verifyComplete();
    }

    @Test
    void aDirectoryWhoseAccessCannotBeRestrictedFailsTheImportBeforeAnythingIsSent()
        throws IOException {
        // feature 013 (T019, FR-007): the next step names the directory and the access
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();

        assertThatThrownBy(() -> runner(cli, PrivateFiles.failing())
            .importArchive(ARCHIVE, Mode.WORKFLOW, "jdoe", PERMIT))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.INTERNAL);
                assertThat(e.error().node()).contains(DEV);
                assertThat(e.error().message()).contains("nothing was sent");
                assertThat(e.error().nextStep())
                    .contains(CliPaths.forCommand(tempRoot, Platform.windows()).toString())
                    .contains(Platform.windows() ? "only to this account and SYSTEM"
                        : "rwx------");
            });

        assertThat(cli.launches()).isEmpty();
        assertThat(leftovers()).isEmpty();
    }

    @Test
    void anArchiveWhoseAccessCannotBeRestrictedFailsTheImportAndLeavesNothing()
        throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();

        assertThatThrownBy(() -> runner(cli, PrivateFiles.failingFiles())
            .importArchive(ARCHIVE, Mode.WORKFLOW, "jdoe", PERMIT))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.INTERNAL);
                assertThat(e.error().message()).contains("nothing was sent");
                assertThat(e.error().nextStep())
                    .contains(CliPaths.forCommand(tempRoot, Platform.windows()).toString())
                    .contains(Platform.windows() ? "only to this account and SYSTEM"
                        : "rw-------");
            });

        assertThat(cli.launches()).isEmpty();
        assertThat(leftovers()).isEmpty();
    }

    @Test
    void modesSelectTheOptionsAndEveryOwnerIsAnImportUser() {
        // research D-26: a user-group owner is imported with --importUser as well
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher()
            .expect(Pattern.compile("^import --importFile '[^']+' --importWorkflow"
                + " --importWorkflowActive --importUser 'jdoe' --returnProtocol$"))
            .replying("import_workflow_only")
            .expect(Pattern.compile("^import --importFile '[^']+' --importWorkflow"
                + " --importWorkflowInactive --importUser 'jdoe' --returnProtocol$"))
            .replying("import_workflow_only")
            .expect(Pattern.compile("^import --importFile '[^']+' --importModule"
                + " --importUser 'OWNERS' --returnProtocol$"))
            .replying("import_module_only");
        CliImportRunner runner = runner(cli);

        runner.importArchive(ARCHIVE, Mode.WORKFLOW_ACTIVE, "jdoe", PERMIT);
        runner.importArchive(ARCHIVE, Mode.WORKFLOW_INACTIVE, "jdoe", PERMIT);
        ImportProtocol module = read(runner.importArchive(ARCHIVE, Mode.MODULE, "OWNERS", PERMIT));

        assertThat(module.modified()).containsExactly("SPIKE_C_XSLT-Converter-01");
        cli.verifyComplete();
    }

    @Test
    void anNokResultIsAnImportFailureAndTheDirectoryIsGone() throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher().expect("import ")
            .replying("import_nok");

        assertThatThrownBy(() -> runner(cli).importArchive(ARCHIVE, Mode.WORKFLOW, "jdoe", PERMIT)).isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.IMPORT_FAILED);
                assertThat(e.error().message()).contains("Import failed.");
                assertThat(e.error().node()).contains(DEV);
                assertThat(e.error().toString()).doesNotContain(PASSWORD);
            });
        assertThat(leftovers()).isEmpty();
    }

    @Test
    void aTimeoutNamesCliExportTimeoutAndTheDirectoryIsGone() throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher().expect("import ")
            .replying("import_timeout").hanging();

        assertThatThrownBy(() -> runner(cli).importArchive(ARCHIVE, Mode.WORKFLOW, "jdoe", PERMIT)).isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.TIMEOUT);
                assertThat(e.error().nextStep()).contains("cliExportTimeout");
            });
        assertThat(leftovers()).isEmpty();
    }

    // --- feature 028 (T006, research D-2, D-3): a missing protocol is an outcome, not a failure --

    @Test
    void aPreambleWithoutAProtocolTableIsAMissingProtocolWithTheRawOutput() throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher().expect("import ")
            .replying("import_no_protocol");

        ImportOutcome.ProtocolMissing missing = missing(cli);

        assertThat(missing.reason()).isEqualTo("StartCLI printed no import protocol");
        assertThat(missing.output().stdout())
            .isEqualTo(hostStdout("import_no_protocol"));
        assertThat(missing.output().stderr())
            .isEqualTo(FakeProcessLauncher.fixtureText("import_no_protocol.stderr"));
        assertThat(leftovers()).isEmpty();
        cli.verifyComplete();
    }

    @Test
    void aProtocolWithoutTotalIsAMissingProtocolWithTheRawOutput() throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher().expect("import ")
            .replying("import_no_total");

        ImportOutcome.ProtocolMissing missing = missing(cli);

        assertThat(missing.reason()).isEqualTo("The import protocol has no Total line");
        assertThat(missing.output().stdout())
            .isEqualTo(hostStdout("import_no_total"));
        assertThat(missing.output().stderr())
            .isEqualTo(FakeProcessLauncher.fixtureText("import_no_total.stderr"));
        assertThat(leftovers()).isEmpty();
    }

    @Test
    void aTotalThatDiffersFromTheRowsIsAMissingProtocolWithTheRawOutput() throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher().expect("import ")
            .replying("import_total_differs");

        ImportOutcome.ProtocolMissing missing = missing(cli);

        assertThat(missing.reason()).isEqualTo("The import protocol lists 5 rows but Total: 7");
        assertThat(missing.output().stdout())
            .isEqualTo(hostStdout("import_total_differs"));
        assertThat(missing.output().stderr())
            .isEqualTo(FakeProcessLauncher.fixtureText("import_total_differs.stderr"));
        assertThat(leftovers()).isEmpty();
    }

    @Test
    void emptyOutputWithExitCodeZeroIsAMissingProtocol() throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher().expect("import ")
            .replying("", "", 0);

        ImportOutcome.ProtocolMissing missing = missing(cli);

        assertThat(missing.reason()).isEqualTo("StartCLI printed no import protocol");
        assertThat(missing.output().stdout()).isEmpty();
        assertThat(missing.output().stderr()).isEmpty();
        assertThat(leftovers()).isEmpty();
    }

    @Test
    void theRawOutputOfAMissingProtocolHasTheRegisteredPasswordMasked() {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher().expect("import ")
            .replying("JAVA_HOME is set\nPassword: \nconnected as jdoe with " + PASSWORD + "\n",
                "echo " + PASSWORD + "\n", 0);

        ImportOutcome.ProtocolMissing missing = missing(cli);

        assertThat(missing.reason()).isEqualTo("StartCLI printed no import protocol");
        assertThat(missing.output().stdout()).doesNotContain(PASSWORD)
            .contains("connected as jdoe with " + SecretScrubber.MASK);
        assertThat(missing.output().stderr()).doesNotContain(PASSWORD)
            .contains("echo " + SecretScrubber.MASK);
    }

    @Test
    void anOwnerStartCliQuotingCannotCarryIsRefusedBeforeAnythingIsWritten()
        throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();

        assertThatThrownBy(() -> runner(cli).importArchive(ARCHIVE, Mode.WORKFLOW, "o'brien", PERMIT)).isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error().code()).isEqualTo(ErrorCode.INVALID_INPUT));
        assertThat(cli.launches()).isEmpty();
        assertThat(leftovers()).isEmpty();
    }

    // --- feature 017 (T045, FR-018, research D-24) ----------------------------------------------

    @Test
    void aPermitForAnotherNodeIsAProgrammingErrorBeforeAnythingIsWritten() throws IOException {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();
        CliImportRunner runner = runner(cli);
        WritePermit other = TestPermits.of("dev/node2", Capability.DEVELOPMENT_WRITE);

        assertThatThrownBy(() -> runner.importArchive(ARCHIVE, Mode.WORKFLOW, "jdoe", other))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("dev/node2");
        assertThatThrownBy(() -> runner.importRepository(ARCHIVE, "jdoe", other))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("dev/node2");
        assertThat(cli.launches()).isEmpty();
        assertThat(leftovers()).isEmpty();
    }
}
