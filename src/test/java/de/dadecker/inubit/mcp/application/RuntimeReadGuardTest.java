package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.dadecker.inubit.mcp.domain.model.AuditOutcome;
import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.RecordingAuditPort;
import java.io.StringReader;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Feature 022 (T072, research D-12, FR-016a): the admission of a run-time data read: one server,
 * the {@code runtimeData} opt-in, the version gate and the StartCLI client, no write checks, and
 * the {@code REFUSED} audit record of every refusal.
 */
class RuntimeReadGuardTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    /** Pinned to 9.0, where the entry of the test list is {@code planned}. */
    private static final NodeId NEW = NodeId.parse("dev/node2");

    private static final String LIST = """
        # delivered-stories:
        channel\tentry\tkind\tarea\tstory\tv8_1\tv9_0\twaits
        CLI\tprocess listBlocked\tREAD\tD\tUS5\treachable:transfer_runtime_data/listBlocked\tplanned\t-
        """;

    private final FakeRuntimeTransfer server = new FakeRuntimeTransfer();
    private final RecordingAuditPort records = new RecordingAuditPort();
    private Set<NodeId> optedIn = Set.of(DEV, NEW);

    private final ChangeAudit audit = new ChangeAudit(records, Clock.systemUTC(), "acme",
        UUID::randomUUID);

    private RuntimeReadGuard guard() {
        NodeVersions versions = new NodeVersions(Clock.systemUTC(),
            node -> node.equals(NEW) ? VersionSetting.V9_0 : VersionSetting.V8_1,
            node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), new CapabilityMatrix(List.of(),
                Map.of(Capability.RUNTIME_TRANSFER, SupportState.SUPPORTED)),
            InterfaceCoverage.load(new StringReader(LIST)));
        return new RuntimeReadGuard(new TargetResolver(List.of(DEV, NEW)),
            node -> Optional.of("jdoe"),
            (node, area) -> area == ActionSpec.Area.RUNTIME_DATA && optedIn.contains(node),
            server, gate);
    }

    private RuntimeReadGuard.Admission admit(String node) {
        return guard().admit(audit.call(RuntimeTransferService.TOOL, node, "listBlocked",
            Map.of(), Optional.empty()), node, RuntimeTransferService.LIST_BLOCKED);
    }

    private ToolError refusal(String node) {
        ToolErrorException exception = catchThrowableOfType(ToolErrorException.class,
            () -> admit(node));
        assertThat(exception).as("expected a refusal for " + node).isNotNull();
        ToolError error = exception.error();
        assertThat(records.records).singleElement().satisfies(record -> {
            assertThat(record.outcome()).isEqualTo(AuditOutcome.REFUSED);
            assertThat(record.step()).isEqualTo(AuditRecord.Step.EXECUTE);
            assertThat(record.reason()).hasValueSatisfying(reason ->
                assertThat(reason).startsWith(error.code() + ": "));
        });
        return error;
    }

    @Test
    void anOptedInServerWithAClientIsAdmittedAndNotYetAudited() {
        assertThat(admit("dev/node1").node()).isEqualTo(DEV);
        assertThat(server.calls).containsExactly("check dev/node1");
        assertThat(records.records).isEmpty();
    }

    @Test
    void aGroupIdIsInvalidInput() {
        assertThat(refusal("dev").code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(server.calls).isEmpty();
    }

    @Test
    void anUnknownServerIsTargetUnknown() {
        assertThat(refusal("dev/node9").code()).isEqualTo(ErrorCode.TARGET_UNKNOWN);
        assertThat(server.calls).isEmpty();
    }

    @Test
    void withoutTheOptInItIsNotConfiguredAndNothingIsContacted() {
        optedIn = Set.of();

        ToolError error = refusal("dev/node1");

        assertThat(error.code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
        assertThat(error.nextStep()).contains("administration.runtimeData: true");
        assertThat(records.records.get(0).account()).contains("jdoe");
        assertThat(server.calls).isEmpty();
    }

    @Test
    void theOptInIsRuntimeDataWhateverAreaTheSpecNames() {
        ActionSpec other = new ActionSpec(RuntimeTransferService.TOOL, "listBlocked",
            Capability.RUNTIME_TRANSFER, ActionSpec.Area.OBJECTS, ActionSpec.Kind.RUNTIME_READ,
            RuntimeTransferService.LIST_BLOCKED.callEntries(),
            RuntimeTransferService.LIST_BLOCKED.variant(), Set.of(), false, Optional.empty(),
            ActionSpec.RestartNotice.NONE);

        assertThat(guard().admit(audit.call(RuntimeTransferService.TOOL, "dev/node1",
            "listBlocked", Map.of(), Optional.empty()), "dev/node1", other).node())
            .isEqualTo(DEV);
    }

    @Test
    void aVersionWithoutTheCoverageEntryIsRefused() {
        assertThat(refusal("dev/node2").code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
        assertThat(server.calls).isEmpty();
    }

    @Test
    void aServerWithoutAUsableClientIsRefused() {
        server.checkFailure = new ToolErrorException(
            ToolError.of(ErrorCode.CLI_UNAVAILABLE, "no StartCLI", "c", "s"));

        assertThat(refusal("dev/node1").code()).isEqualTo(ErrorCode.CLI_UNAVAILABLE);
    }
}
