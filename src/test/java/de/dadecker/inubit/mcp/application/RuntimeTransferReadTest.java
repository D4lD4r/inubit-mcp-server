package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.dadecker.inubit.mcp.domain.model.AuditOutcome;
import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.Channel;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.RecordingAuditPort;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.StringReader;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Feature 022 (T072, US5 AS5 and AS10, FR-016a): listing the blocked processes of an operation.
 * Write enablement is no input of the read path, so no server here has it.
 */
class RuntimeTransferReadTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final NodeId CLOSED = NodeId.parse("test/node1");
    private static final String ID = "7f3a2c10-1111-2222-3333-444455556666";

    private static final String LIST = """
        # delivered-stories:
        channel\tentry\tkind\tarea\tstory\tv8_1\tv9_0\twaits
        CLI\tprocess listBlocked\tREAD\tD\tUS5\treachable:transfer_runtime_data/listBlocked\tplanned\t-
        """;

    private final FakeRuntimeTransfer server = new FakeRuntimeTransfer();
    private final RecordingAuditPort records = new RecordingAuditPort();

    private RuntimeTransferService service() {
        NodeVersions versions = new NodeVersions(Clock.systemUTC(), node -> VersionSetting.V8_1,
            node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), new CapabilityMatrix(List.of(),
                Map.of(Capability.RUNTIME_TRANSFER, SupportState.SUPPORTED)),
            InterfaceCoverage.load(new StringReader(LIST)));
        RuntimeReadGuard guard = new RuntimeReadGuard(new TargetResolver(List.of(DEV, CLOSED)),
            node -> Optional.of("jdoe"), (node, area) -> node.equals(DEV), server, gate);
        ChangeAudit audit = new ChangeAudit(records, Clock.systemUTC(), "acme", UUID::randomUUID);
        ChangeGuard changes = new ChangeGuard(new TargetResolver(List.of(DEV, CLOSED)),
            node -> null, (node, area) -> false, server, gate, audit);
        return new RuntimeTransferService(guard, changes, new ChangeLocks(),
            new ChangeChallenges(new WriteChallengeRegistry(Clock.systemUTC())), audit, server);
    }

    private RuntimeTransferService.BlockedList list(int offset, OptionalInt limit) {
        return service().listBlocked(DEV.value(), ID, offset, limit, Optional.of("client/1.0"));
    }

    private RuntimeTransferService.BlockedList list() {
        return list(0, OptionalInt.empty());
    }

    private ToolError refusal(String node, int offset, OptionalInt limit) {
        return catchThrowableOfType(ToolErrorException.class,
            () -> service().listBlocked(node, ID, offset, limit, Optional.empty())).error();
    }

    private void blocked(int count) {
        server.blocked.put(ID, IntStream.range(0, count)
            .mapToObj(i -> BlockedProcess.of("process-" + i)).toList());
    }

    private List<AuditOutcome> outcomes() {
        return records.records.stream().map(AuditRecord::outcome).toList();
    }

    @Test
    void as5TheBlockedProcessesOfAnOperationIdAreABoundedPage() {
        blocked(101);

        RuntimeTransferService.BlockedList result = list();

        assertThat(result.node()).isEqualTo(DEV);
        assertThat(result.operationId()).isEqualTo(ID);
        assertThat(result.source()).isEqualTo(Channel.CLI);
        assertThat(result.page().items()).hasSize(100).startsWith(BlockedProcess.of("process-0"));
        assertThat(result.page().total()).isEqualTo(OptionalLong.of(101));
        assertThat(result.page().nextOffset()).isEqualTo(OptionalInt.of(100));
        assertThat(result.warnings()).isEmpty();
        assertThat(server.calls).containsExactly("check dev/node1", "listBlocked " + ID);
    }

    @Test
    void theReadIsAuditedBeforeAndAfterTheCall() {
        blocked(2);

        list();

        assertThat(outcomes()).containsExactly(AuditOutcome.PENDING, AuditOutcome.EXECUTED);
        assertThat(records.records).allSatisfy(record -> {
            assertThat(record.capability()).isEqualTo("transfer_runtime_data");
            assertThat(record.node()).isEqualTo("dev/node1");
            assertThat(record.inputs()).containsEntry("action", "listBlocked")
                .containsEntry("operationId", ID);
            assertThat(record.account()).contains("jdoe");
            assertThat(record.mcpClient()).contains("client/1.0");
        });
    }

    @Test
    void aLaterPageEndsTheList() {
        blocked(3);

        RuntimeTransferService.BlockedList result = list(2, OptionalInt.of(2));

        assertThat(result.page().items()).containsExactly(BlockedProcess.of("process-2"));
        assertThat(result.page().nextOffset()).isEmpty();
    }

    @Test
    void anOffsetBehindTheLastProcessDoesNotSayThatNoneIsBlocked() {
        blocked(1);

        RuntimeTransferService.BlockedList result = list(5, OptionalInt.empty());

        assertThat(result.page().items()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void as10AnUnknownIdReportsNoBlockedProcesses() {
        RuntimeTransferService.BlockedList result = list();

        assertThat(result.page().items()).isEmpty();
        assertThat(result.page().total()).isEqualTo(OptionalLong.of(0));
        assertThat(result.warnings())
            .containsExactly("this server reports no blocked processes for that id");
        assertThat(outcomes()).containsExactly(AuditOutcome.PENDING, AuditOutcome.EXECUTED);
    }

    @Test
    void as10AnEmptyListReportsNoBlockedProcesses() {
        blocked(0);

        assertThat(list().warnings())
            .containsExactly("this server reports no blocked processes for that id");
    }

    @Test
    void withoutTheOptInTheListingIsRefused() {
        ToolError error = refusal(CLOSED.value(), 0, OptionalInt.empty());

        assertThat(error.code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
        assertThat(server.calls).isEmpty();
        assertThat(outcomes()).containsExactly(AuditOutcome.REFUSED);
    }

    @ParameterizedTest
    @CsvSource({"-1, 10", "0, 0", "0, 101"})
    void anOffsetOrLimitOutOfRangeIsRefused(int offset, int limit) {
        ToolError error = refusal(DEV.value(), offset, OptionalInt.of(limit));

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(server.calls).isEmpty();
        assertThat(outcomes()).containsExactly(AuditOutcome.REFUSED);
    }

    @Test
    void anOperationIdThatIsNoUuidIsRefusedBeforeThePendingRecord() {
        ToolError error = catchThrowableOfType(ToolErrorException.class, () -> service()
            .listBlocked(DEV.value(), "1234; drop", 0, OptionalInt.empty(), Optional.empty()))
            .error();

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(server.calls).isEmpty();
        assertThat(outcomes()).containsExactly(AuditOutcome.REFUSED);
    }

    @Test
    void aFailedReadIsAuditedAsFailed() {
        server.failure = new ToolErrorException(
            ToolError.of(ErrorCode.TIMEOUT, "StartCLI timed out", "c", "s"));

        assertThat(refusal(DEV.value(), 0, OptionalInt.empty()).code())
            .isEqualTo(ErrorCode.TIMEOUT);
        assertThat(outcomes()).containsExactly(AuditOutcome.PENDING, AuditOutcome.FAILED);
    }

    @Test
    void anUnexpectedFailureClosesTheAuditRecord() {
        server.failure = new IllegalStateException("boom");

        assertThat(catchThrowableOfType(IllegalStateException.class, this::list)).isNotNull();
        assertThat(outcomes()).containsExactly(AuditOutcome.PENDING, AuditOutcome.FAILED);
    }

    @Test
    void withoutAnAuditRecordNothingIsRead() {
        records.failing.add(AuditOutcome.PENDING);

        assertThat(refusal(DEV.value(), 0, OptionalInt.empty()).code())
            .isEqualTo(ErrorCode.INTERNAL);
        assertThat(server.calls).containsExactly("check dev/node1");
    }

    @Test
    void theTextOfARefusalByInubitReachesNeitherTheResultNorTheAudit() {
        server.failure = new InubitRefusal(ToolError.of(ErrorCode.UNEXPECTED_RESPONSE,
            "StartCLI: " + TestSecrets.FREE_TEXT_SECRETS, "c", "s"));

        RuntimeTransferService.BlockedList result = list();

        TestSecrets.assertNoLeak(result.toString());
        TestSecrets.assertNoLeak(records.records.toString());
    }
}
