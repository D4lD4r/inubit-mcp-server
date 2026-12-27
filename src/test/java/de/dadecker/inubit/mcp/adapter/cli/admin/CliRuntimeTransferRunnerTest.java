package de.dadecker.inubit.mcp.adapter.cli.admin;

import static de.dadecker.inubit.mcp.adapter.TestNodeConfig.storeLabels;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.dadecker.inubit.mcp.adapter.CredentialGuard;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliCommand;
import de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifier;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.StartCliPinProbe;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ExportCondition;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.NotConnectedException;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.infra.Secret;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestPermits;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.regex.Pattern;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T071 (feature 022, US5, research D-4, D-29): each run-time data action is one script-mode run,
 * replayed from the 8.1.17 recordings `admin-runtime-*` of T069 or from fixed texts for the
 * cases that have none.
 */
@Timeout(30)
class CliRuntimeTransferRunnerTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final WritePermit PERMIT = TestPermits.of(DEV, Capability.RUNTIME_TRANSFER);
    private static final String PREAMBLE = "JAVA_HOME is set\nPassword: \n";
    private static final String FIRST = "11111111-2222-4333-8444-555555555501";
    private static final String SECOND = "11111111-2222-4333-8444-555555555502";
    private static final String UNKNOWN_ID = "11111111-2222-4333-8444-555555555599";
    private static final String EXPORT = "process export l22a.zip --excludeModel"
        + " --filterExpression 'l22Key=l22test'";
    private static final ExportFilter FILTER = new ExportFilter(
        List.of(new ExportCondition("l22Key", Optional.of("l22test"), Optional.empty())));

    @TempDir
    Path cliHome;

    private final CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT", DEV),
        new MutableClock(Instant.parse("2026-12-27T08:00:00Z")));

    @BeforeEach
    void installFakeCli() throws IOException {
        FakeStartCli.install(cliHome);
    }

    // --- the recorded actions -------------------------------------------------------------------

    @Test
    void theExportIsOneRunAndNamesTheOperationId() {
        ScriptedProcessLauncher cli = recorded(EXPORT, "admin-runtime-export");

        RuntimeExport export = runner(cli).export("l22a.zip", true, FILTER, PERMIT);

        assertThat(export.operationId()).contains(FIRST);
        assertThat(export.host()).contains("inubit-dev-1");
        cli.verifyComplete();
    }

    @Test
    void anExportAnswerWithoutAReadableIdIsNotAnError() {
        ScriptedProcessLauncher cli = answering(EXPORT,
            "Runtime data export was successful!\n" + TestSecrets.FREE_TEXT_SECRETS + "\n", 0);

        RuntimeExport export = runner(cli).export("l22a.zip", true, FILTER, PERMIT);

        assertThat(export.operationId()).isEmpty();
        TestSecrets.assertNoLeak(export.toString());
    }

    @Test
    void theBlockedProcessesAreRead() {
        ScriptedProcessLauncher cli = recorded("process listBlocked " + FIRST,
            "admin-runtime-list-blocked");

        assertThat(runner(cli).listBlocked(FIRST))
            .extracting(process -> process.processId())
            .containsExactly("100000002", "100000001");
    }

    @Test
    void anIdWithoutBlockedProcessesIsInubitsRefusal() {
        ScriptedProcessLauncher cli = recorded("process listBlocked " + UNKNOWN_ID,
            "admin-runtime-list-blocked-unknown");

        InubitRefusal refusal = catchThrowableOfType(InubitRefusal.class,
            () -> runner(cli).listBlocked(UNKNOWN_ID));

        assertThat(refusal.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(refusal.error().node()).contains(DEV);
        assertThat(refusal.error().message()).isEqualTo(
            "StartCLI: There are no blocked processes for operation ID " + UNKNOWN_ID + ".");
        TestSecrets.assertNoLeak(refusal.error().toString());
    }

    /** The refusal text was recorded for `listBlocked` only (research D-29). */
    @Test
    void theSameTextForAChangeIsNoRecordedRefusal() {
        ScriptedProcessLauncher cli = recorded("process resume " + UNKNOWN_ID,
            "admin-runtime-list-blocked-unknown");

        ToolErrorException error = failureOf(() -> runner(cli).resume(UNKNOWN_ID, PERMIT));

        assertThat(error).isExactlyInstanceOf(ToolErrorException.class);
        assertThat(error.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
    }

    /**
     * Texts the shared classifier knows from other commands were never recorded for a change, so
     * they say nothing about what INUBIT did (research D-29).
     */
    @ParameterizedTest
    @ValueSource(strings = {"No process found with id 100000001",
        "Path not found //ibis:Root/jdoe", "2-NOK: Workflow group not found: orders",
        "Invalid filter expression!", "Command not found."})
    void aTextOfAnotherCommandIsNoRefusalOfAChange(String text) {
        Map<String, Consumer<ScriptedProcessLauncher>> changes = Map.of(
            EXPORT, cli -> runner(cli).export("l22a.zip", true, FILTER, PERMIT),
            "process resume " + FIRST, cli -> runner(cli).resume(FIRST, PERMIT),
            "process deleteBlocked " + FIRST,
            cli -> runner(cli).deleteBlocked(FIRST, PERMIT));

        changes.forEach((command, change) -> {
            ScriptedProcessLauncher cli =
                answering(command, text + "\n" + TestSecrets.FREE_TEXT_SECRETS + "\n", 1);

            ToolErrorException error = failureOf(() -> change.accept(cli));

            assertThat(error).as(command).isExactlyInstanceOf(ToolErrorException.class);
            assertThat(error.error().code()).as(command)
                .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            assertThat(error.error().node()).contains(DEV);
            assertThat(error.error().excerpt())
                .hasValueSatisfying(excerpt -> assertThat(excerpt).contains(text));
        });
    }

    /** A long command line in the message would push INUBIT's excerpt out of the result. */
    @Test
    void theErrorOfAnExportWithALongFilterNamesOnlyTheCommand() {
        ExportFilter longFilter = new ExportFilter(List.of(new ExportCondition("l22Key",
            Optional.empty(), Optional.of(IntStream.range(0, 50)
                .mapToObj("value%04d"::formatted).toList()))));
        ScriptedProcessLauncher cli = answering(CliCommand.processExport("l22a.zip", true,
            longFilter).commandLine(), "Command not found.\n", 1);

        ToolError error = failureOf(() -> runner(cli).export("l22a.zip", true, longFilter,
            PERMIT)).error();

        assertThat(error.message())
            .isEqualTo("StartCLI answered process export in an unknown format");
        assertThat(error.excerpt())
            .hasValueSatisfying(excerpt -> assertThat(excerpt).contains("Command not found."));
    }

    @Test
    void aMissingCliRightStaysForbiddenForAChange() {
        ScriptedProcessLauncher cli = answering("process resume " + FIRST,
            "@Start@CLI login access@@@denied@End@\n", 1);

        assertThat(failureOf(() -> runner(cli).resume(FIRST, PERMIT)).error().code())
            .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void resumeAndDeleteBlockedReturnInubitsAnswer() {
        assertThat(runner(recorded("process resume " + FIRST, "admin-runtime-resume"))
            .resume(FIRST, PERMIT)).isEqualTo("Resume of processes successful");
        assertThat(runner(recorded("process deleteBlocked " + SECOND,
            "admin-runtime-delete-blocked")).deleteBlocked(SECOND, PERMIT))
            .isEqualTo("Deleting blocked processes successful for operation id: " + SECOND);
    }

    @Test
    void anUnknownAnswerOfAChangeIsUnexpectedAndMasked() {
        ScriptedProcessLauncher cli = answering("process resume " + FIRST,
            "Resumed " + TestSecrets.FREE_TEXT_SECRETS + "\n", 0);

        ToolError error = failureOf(() -> runner(cli).resume(FIRST, PERMIT)).error();

        assertThat(error.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(error.node()).contains(DEV);
        assertThat(error.message())
            .isEqualTo("StartCLI answered process resume in an unknown format");
        TestSecrets.assertNoLeak(error.toString());
    }

    @Test
    void theDeletionAnswerForAnotherIdIsNotConfirmed() {
        ScriptedProcessLauncher cli = recorded("process deleteBlocked " + FIRST,
            "admin-runtime-delete-blocked");

        assertThat(failureOf(() -> runner(cli).deleteBlocked(FIRST, PERMIT)).error().code())
            .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
    }

    @Test
    void aPermitForAnotherNodeLaunchesNothing() {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();
        WritePermit other = TestPermits.of(NodeId.parse("dev/node2"),
            Capability.RUNTIME_TRANSFER);

        assertThat(catchThrowableOfType(IllegalArgumentException.class,
            () -> runner(cli).resume(FIRST, other))).isNotNull();
        assertThat(cli.launches()).isEmpty();
    }

    // --- what tells SendFailure whether INUBIT was reached (research D-29) ----------------------

    @Test
    void anExportWithoutAnAnswerInTimeIsATimeoutAfterContact() {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();
        cli.expect(Pattern.compile(Pattern.quote(EXPORT))).hanging();
        EffectiveNodeConfig server = node().cliExportTimeout(Duration.ofMillis(200)).build();

        ToolErrorException error =
            failureOf(() -> runner(server, cli).export("l22a.zip", true, FILTER, PERMIT));

        assertThat(error).isExactlyInstanceOf(ToolErrorException.class);
        assertThat(error.error().code()).isEqualTo(ErrorCode.TIMEOUT);
        assertThat(error.error().nextStep()).contains("cliExportTimeout");
    }

    @Test
    void aLoginThatCannotReachInubitWasNotConnected() {
        ScriptedProcessLauncher cli = recorded("process resume " + FIRST, "unreachable");

        ToolErrorException error = failureOf(() -> runner(cli).resume(FIRST, PERMIT));

        assertThat(error).isInstanceOf(NotConnectedException.class);
        assertThat(error.error().code()).isEqualTo(ErrorCode.UNREACHABLE);
        assertThat(error.error().node()).contains(DEV);
    }

    @Test
    void aRejectedLoginIsAuthFailed() {
        ScriptedProcessLauncher cli = recorded("process resume " + FIRST, "login_failed");

        assertThat(failureOf(() -> runner(cli).resume(FIRST, PERMIT)).error().code())
            .isEqualTo(ErrorCode.AUTH_FAILED);
    }

    @Test
    void aRefusedPinStartsNothingAndWasNotConnected() {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();
        StartCliPinProbe refusing = server -> {
            throw new ToolErrorException(ToolError.of(ErrorCode.TLS_ERROR, "pin refused",
                "another certificate", "check the pin").withNode(server.id()));
        };
        CliRunner cliRunner = TestCliRunners.forHost(cli, Map.of("PATH", Platform.searchPath()),
            new CliResources("acme", PrivateFiles.forHost()), refusing);

        ToolErrorException error = failureOf(() -> runner(node().pinPerServer().build(),
            cliRunner).export("l22a.zip", true, FILTER, PERMIT));

        assertThat(error).isInstanceOf(NotConnectedException.class);
        assertThat(error.error().code()).isEqualTo(ErrorCode.TLS_ERROR);
        assertThat(cli.launches()).isEmpty();
    }

    // --- helpers --------------------------------------------------------------------------------

    private TestNodeConfig node() {
        return TestNodeConfig.node().baseUrl("https://inubit-dev-1.example.test:8443")
            .cliHome(cliHome).cliJavaHome(Path.of("/opt/jdk-17"));
    }

    private CliRuntimeTransferRunner runner(ScriptedProcessLauncher cli) {
        return runner(node().build(), cli);
    }

    private CliRuntimeTransferRunner runner(EffectiveNodeConfig server,
        ScriptedProcessLauncher cli) {
        return runner(server, TestCliRunners.forHost(cli, Map.of("PATH", Platform.searchPath()),
            new CliResources("acme", PrivateFiles.forHost())));
    }

    private CliRuntimeTransferRunner runner(EffectiveNodeConfig server, CliRunner cliRunner) {
        NodeCredentials credentials = new NodeCredentials(DEV,
            Optional.of(new SourcedValue<>("jdoe", "INUBIT_DEV_USERNAME")),
            Optional.of(new SourcedValue<>(Secret.of(TestSecrets.CONFIGURED_PASSWORD),
                "INUBIT_DEV_PASSWORD")),
            Optional.empty(), Optional.empty());
        return new CliRuntimeTransferRunner(server, credentials, guard, cliRunner,
            new CliOutputClassifier(new SecretScrubber(), storeLabels("INUBIT", DEV), false));
    }

    private static ScriptedProcessLauncher recorded(String command, String fixtureCase) {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();
        cli.expect(Pattern.compile(Pattern.quote(command))).replying(fixtureCase);
        return cli;
    }

    private static ScriptedProcessLauncher answering(String command, String answer,
        int exitCode) {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();
        cli.expect(Pattern.compile(Pattern.quote(command)))
            .replying(PREAMBLE + answer, "", exitCode);
        return cli;
    }

    private static ToolErrorException failureOf(ThrowingCallable call) {
        ToolErrorException error = catchThrowableOfType(ToolErrorException.class, call);
        TestSecrets.assertNoLeak(error.error().toString());
        return error;
    }
}
