package de.dadecker.inubit.mcp.adapter;

import static de.dadecker.inubit.mcp.adapter.TestNodeConfig.storeLabels;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifier;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.admin.CliRuntimeTransferRunner;
import de.dadecker.inubit.mcp.application.ActionSpec;
import de.dadecker.inubit.mcp.application.NodeVersions;
import de.dadecker.inubit.mcp.application.RuntimeTransferService;
import de.dadecker.inubit.mcp.application.VersionGate;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.Channel;
import de.dadecker.inubit.mcp.domain.model.CoverageEntry;
import de.dadecker.inubit.mcp.domain.model.CoverageState;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ExportCondition;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.MajorMinor;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.port.RuntimeTransferPort;
import de.dadecker.inubit.mcp.infra.Secret;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestPermits;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * T074 (feature 022, US5, research D-4): `transfer_runtime_data` against what T069 recorded on an
 * 8.1.17 server (fixtures `admin-runtime-*`), through {@link V81RuntimeTransferAdapter} with a
 * {@link CliRuntimeTransferRunner} as wired in production, and the delivery of US5: the recorded
 * rows are reachable on 8.1 only, the validation and the import of an archive are excluded on
 * both lines (IMC-64).
 */
@Timeout(30)
class RuntimeTransferV81ContractTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final NodeId DEV_90 = NodeId.parse("dev/node2");
    private static final String PASSWORD = "S3cr3t-transfer-contract-pw";
    private static final MajorMinor V8_1 = new MajorMinor(8, 1);
    private static final MajorMinor V9_0 = new MajorMinor(9, 0);
    private static final String FIRST = "11111111-2222-4333-8444-555555555501";
    private static final String SECOND = "11111111-2222-4333-8444-555555555502";
    private static final String UNKNOWN_ID = "11111111-2222-4333-8444-555555555599";
    private static final WritePermit PERMIT = TestPermits.of(DEV, Capability.RUNTIME_TRANSFER);
    private static final ExportFilter FILTER = new ExportFilter(
        List.of(new ExportCondition("l22Key", Optional.of("l22test"), Optional.empty())));

    @TempDir
    Path cliHome;

    @BeforeEach
    void installFakeCli() throws IOException {
        FakeStartCli.install(cliHome);
    }

    private RuntimeTransferPort adapter(ScriptedProcessLauncher cli) {
        NodeCredentials credentials = new NodeCredentials(DEV,
            Optional.of(new SourcedValue<>("jdoe", "INUBIT_DEV_USERNAME")),
            Optional.of(new SourcedValue<>(Secret.of(PASSWORD), "INUBIT_DEV_PASSWORD")),
            Optional.empty(), Optional.empty());
        CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT", DEV),
            new MutableClock(Instant.parse("2026-12-27T08:00:00Z")));
        return new V81RuntimeTransferAdapter(new CliRuntimeTransferRunner(TestNodeConfig.node()
            .baseUrl("https://inubit-dev-1.example.test:8443").cliHome(cliHome)
            .cliJavaHome(Path.of("/opt/jdk-17")).build(), credentials, guard,
            TestCliRunners.forHost(cli, Map.of("PATH", Platform.searchPath()),
                new CliResources("acme", PrivateFiles.forHost())),
            new CliOutputClassifier(new SecretScrubber(), storeLabels("INUBIT", DEV), false)));
    }

    private static ScriptedProcessLauncher recorded(String command, String fixtureCase) {
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();
        cli.expect(Pattern.compile(Pattern.quote(command))).replying(fixtureCase);
        return cli;
    }

    /** The second recording had an existing archive of that name: same form, no notice (L-23). */
    @Test
    void theRecordedExportsNameTheOperationIdTheHostAndTheArchive() {
        for (Map.Entry<String, String> recording : Map.of("admin-runtime-export", FIRST,
            "admin-runtime-export-existing-name", SECOND).entrySet()) {
            ScriptedProcessLauncher cli = recorded("process export l22a.zip --excludeModel"
                + " --filterExpression 'l22Key=l22test'", recording.getKey());

            RuntimeExport export = adapter(cli).export("l22a.zip", true, FILTER, PERMIT);

            assertThat(export.operationId()).as(recording.getKey())
                .contains(recording.getValue());
            assertThat(export.host()).hasValueSatisfying(
                host -> assertThat(host).contains("inubit-dev-1"));
            assertThat(export.archivePath()).hasValueSatisfying(
                path -> assertThat(path).endsWith("l22a.zip"));
            cli.verifyComplete();
        }
    }

    @Test
    void theRecordedBlockedProcessesAreRead() {
        ScriptedProcessLauncher cli =
            recorded("process listBlocked " + FIRST, "admin-runtime-list-blocked");

        assertThat(adapter(cli).listBlocked(FIRST))
            .extracting(BlockedProcess::processId)
            .containsExactly("100000002", "100000001");
        cli.verifyComplete();
    }

    @Test
    void theRecordedAnswerForAnUnknownIdIsInubitsRefusal() {
        ScriptedProcessLauncher cli = recorded("process listBlocked " + UNKNOWN_ID,
            "admin-runtime-list-blocked-unknown");

        assertThatThrownBy(() -> adapter(cli).listBlocked(UNKNOWN_ID))
            .isInstanceOfSatisfying(InubitRefusal.class, refusal -> {
                assertThat(refusal.error().node()).contains(DEV);
                assertThat(refusal.error().message()).contains("no blocked processes");
            });
    }

    @Test
    void theRecordedResumeAndDeletionAreConfirmed() {
        ScriptedProcessLauncher resume =
            recorded("process resume " + FIRST, "admin-runtime-resume");
        ScriptedProcessLauncher delete =
            recorded("process deleteBlocked " + SECOND, "admin-runtime-delete-blocked");

        assertThat(adapter(resume).resume(FIRST, PERMIT))
            .isEqualTo("Resume of processes successful");
        assertThat(adapter(delete).deleteBlocked(SECOND, PERMIT))
            .isEqualTo("Deleting blocked processes successful for operation id: " + SECOND);

        resume.verifyComplete();
        delete.verifyComplete();
    }

    @Test
    void theRecordedRowsAreReachableOn81AndWaitForThe90FollowUp() {
        InterfaceCoverage coverage = InterfaceCoverage.production();
        Map<String, String> actions = Map.of("process listBlocked", "listBlocked",
            "process export", "export", "process export --excludeModel", "export",
            "process export --filterExpression", "export", "process resume", "resume",
            "process deleteBlocked", "deleteBlocked");

        actions.forEach((entry, action) -> {
            CoverageEntry row = row(coverage, entry);
            assertThat(row.states()).as(entry)
                .containsEntry(V8_1,
                    new CoverageState.Reachable(RuntimeTransferService.TOOL, action))
                .containsEntry(V9_0, new CoverageState.Planned());
            assertThat(row.waits()).as(entry).containsExactly("9.0-followup");
        });
        assertThat(coverage.deliveredStories()).contains("US5");
    }

    /** Owner decision IMC-64: the operator validates and imports an archive by hand. */
    @Test
    void theValidationAndTheImportAreExcludedOnBothLines() {
        InterfaceCoverage coverage = InterfaceCoverage.production();
        Map<String, String> reasons = Map.of(
            "process validateExport", "reads the archive on the StartCLI computer, not on the"
                + " INUBIT host; run by hand (IMC-64)",
            "process import", "not known what else of the archive it writes; run by hand"
                + " (IMC-64)");

        reasons.forEach((entry, reason) -> assertThat(row(coverage, entry).states()).as(entry)
            .containsEntry(V8_1, new CoverageState.Excluded(reason))
            .containsEntry(V9_0, new CoverageState.Excluded(reason)));
    }

    @Test
    void theProductionGateAdmitsEveryActionOn81AndRefusesItOn90() {
        NodeVersions versions = new NodeVersions(new MutableClock(Instant.parse(
            "2026-12-27T08:00:00Z")), Map.of(DEV, VersionSetting.V8_1, DEV_90,
            VersionSetting.V9_0)::get, node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), CapabilityMatrix.production(),
            InterfaceCoverage.production());

        for (ActionSpec spec : List.of(RuntimeTransferService.LIST_BLOCKED,
            RuntimeTransferService.EXPORT_SPEC, RuntimeTransferService.RESUME_SPEC,
            RuntimeTransferService.DELETE_BLOCKED_SPEC)) {
            gate.admitCall(RuntimeTransferService.TOOL, DEV, spec, spec.callEntries());
            assertThatThrownBy(() -> gate.admitCall(RuntimeTransferService.TOOL, DEV_90, spec,
                spec.callEntries()))
                .as(spec.action())
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                    assertThat(e.error().message()).contains("not yet verified");
                });
        }
    }

    private static CoverageEntry row(InterfaceCoverage coverage, String entry) {
        return coverage.entries().stream()
            .filter(row -> row.channel() == Channel.CLI && row.entry().equals(entry))
            .findFirst().orElseThrow();
    }
}
