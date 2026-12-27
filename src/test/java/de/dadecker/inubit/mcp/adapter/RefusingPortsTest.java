package de.dadecker.inubit.mcp.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.EntryPart;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ExportCondition;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.QueueEntryRef;
import de.dadecker.inubit.mcp.domain.model.ServerLogKind;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.TraceLevel;
import de.dadecker.inubit.mcp.domain.model.UnavailablePart;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.model.node.IoMessageRef;
import de.dadecker.inubit.mcp.domain.model.node.LoggerName;
import de.dadecker.inubit.mcp.domain.model.node.NodeConfigName;
import de.dadecker.inubit.mcp.domain.model.node.TemporaryLevel;
import de.dadecker.inubit.mcp.domain.port.RuntimeTransferPort;
import de.dadecker.inubit.mcp.domain.port.ServerOperationPort;
import de.dadecker.inubit.mcp.domain.port.TagAdministrationPort;
import de.dadecker.inubit.mcp.testing.TestPermits;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Feature 012 T025: the ports INUBIT 6.1 does not offer refuse with {@code UNSUPPORTED_VERSION}
 * without contact (research D-4, second line of defence behind the version gate).
 */
class RefusingPortsTest {

    private static final NodeId NODE = NodeId.parse("dev/node1");

    private static final QueueEntryRef REF = new QueueEntryRef(NODE, "Workflow-0001",
        "Order-0001.xml", 772);
    private static final InubitVersion V61 = InubitVersion.parse("6.1.0").orElseThrow();

    private final RefusingPorts refusing = new RefusingPorts(NODE);

    /** Every abstract method of every port a {@link PortSet} holds. */
    static Stream<Method> portMethods() {
        return Stream.of(PortSet.class.getRecordComponents()).map(RecordComponent::getType)
            .flatMap(type -> Stream.of(type.getMethods()))
            .filter(method -> !method.isDefault() && !Modifier.isStatic(method.getModifiers()));
    }

    @ParameterizedTest
    @MethodSource("portMethods")
    void everyPortMethodRefusesWithUnsupportedVersion(Method method) {
        assertThat(method.getDeclaringClass()).isAssignableFrom(RefusingPorts.class);

        Object[] args = Stream.of(method.getParameterTypes())
            .map(type -> type == long.class ? (Object) 0L : type == int.class ? (Object) 0
                : type == boolean.class ? (Object) false : null)
            .toArray();
        Throwable thrown = catchThrowable(() -> method.invoke(refusing, args));

        assertThat(thrown).isInstanceOf(InvocationTargetException.class);
        assertThat(thrown.getCause()).isInstanceOfSatisfying(ToolErrorException.class, e -> {
            assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
            assertThat(e.error().node()).contains(NODE);
        });
    }

    @Test
    void theSixOneRefusalTextsAreUnchanged() {
        // feature 025 T008 (research D-5): the release and likely cause are now parameters
        assertThat(refusing.refusal().error()).isEqualTo(ToolError.of(
            ErrorCode.UNSUPPORTED_VERSION,
            "This operation is not available on dev/node1 (INUBIT 6.1, StartCLI only);"
                + " nothing was sent",
            "INUBIT 6.1 is supported read-only through StartCLI, for a few reads only",
            "Call list_nodes for what this node supports, or use the INUBIT Workbench")
            .withNode(NODE));
    }

    @Test
    void queueEntriesRefusesWithTheSixOneRefusalWithoutContact() {
        // feature 020 T012 (research D-9): overridden, not the adapter-line default
        assertThatThrownBy(() -> refusing.queueEntries("4711"))
            .isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
    }

    @Test
    void theHistoryExportRefusesWithTheSixOneRefusalWithoutContact() {
        // feature 022 T081 (research D-15): overridden, not the adapter-line default
        assertThatThrownBy(() -> refusing.exportWorkflowGroupWithHistory("jdoe", "GRP-01"))
            .isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
    }

    @Test
    void queueEntryContentRefusesWithTheSixOneRefusalWithoutContact() {
        // feature 020 T022 (research D-17): not the adapter-line default
        assertThatThrownBy(() -> refusing.read(REF, V61, Set.of(EntryPart.DATA)))
            .isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
    }

    @Test
    void thePortSetCompatibilityConstructorFillsInThisRefusalForTheEntrysNode() {
        // feature 020 T022 (research D-17): port sets built with the previous eight ports
        PortSet ports = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);

        NodeId other = NodeId.parse("int/b");
        QueueEntryRef ref = new QueueEntryRef(other, "Workflow-0001", "Order-0001.xml", 772);

        assertThatThrownBy(() -> ports.queueEntryContent().read(ref, V61,
            Set.of(EntryPart.VARIABLES)))
            .isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(new RefusingPorts(other).refusal().error()));
    }

    @Test
    void serverLogsRefuseWithTheSixOneRefusalWithoutContact() {
        // feature 021 T011 (research D-19): not the CLI_UNAVAILABLE of a port set without adapter
        assertThatThrownBy(() -> refusing.download(ServerLogKind.TRACE, V61, System.nanoTime()))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error()).isEqualTo(refusing.refusal().error());
                assertThat(e.error().message()).contains("dev/node1", "INUBIT 6.1",
                    "nothing was sent");
            });
    }

    @Test
    void thePortSetCompatibilityConstructorsFillInAnUnavailableServerLogPort() {
        // feature 021 T011 (research D-19): port sets built with the previous eight or nine ports
        PortSet eight = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);
        PortSet nine = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing);

        for (PortSet ports : List.of(eight, nine)) {
            assertThatThrownBy(() -> ports.serverLogs().download(ServerLogKind.WEBSERVICE, V61,
                System.nanoTime()))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.CLI_UNAVAILABLE);
                    assertThat(e.error().message()).contains("Server log downloads");
                });
        }
    }

    /** One call of every method of the node-tool ports of feature 024 on {@code ports}. */
    private static List<ThrowingCallable> nodeToolCalls(PortSet ports) {
        long deadline = System.nanoTime();
        Duration timeout = Duration.ofSeconds(30);
        return List.of(
            () -> ports.clusterNodes().nodes(Optional.empty(), V61, deadline),
            () -> ports.ioLog().list("4711", "Workflow-0001", V61, deadline),
            () -> ports.ioLog().read("4711", "Workflow-0001",
                IoMessageRef.of("4711@@@Orders(acme)(Module-0003)@@@Input.1"), V61, deadline),
            () -> ports.nodeConfig().values(List.of(NodeConfigName.CLUSTER_NAME), V61, deadline),
            () -> ports.logLevel().answeringNode(V61, deadline),
            () -> ports.logLevel().raise(TemporaryLevel.DEBUG,
                new LoggerName("com.inubit.ibis.acme.Orders"), V61, timeout),
            () -> ports.logLevel().resetAll(V61, timeout));
    }

    @Test
    void theNodeToolPortsRefuseWithTheSixOneRefusalWithoutContact() {
        // feature 024 T015 (research D-24): not the CLI_UNAVAILABLE of a port set without adapter
        PortSet ports = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing);

        for (ThrowingCallable call : nodeToolCalls(ports)) {
            assertThatThrownBy(call)
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error()).isEqualTo(refusing.refusal().error());
                    assertThat(e.error().message()).contains("dev/node1", "INUBIT 6.1",
                        "nothing was sent");
                });
        }
    }

    @Test
    void thePortSetCompatibilityConstructorsFillInUnavailableNodeToolPorts() {
        // feature 024 T015 (research D-24): port sets built with the previous eight to ten ports
        PortSet eight = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);
        PortSet nine = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing);
        PortSet ten = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing);

        for (PortSet ports : List.of(eight, nine, ten)) {
            for (ThrowingCallable call : nodeToolCalls(ports)) {
                assertThatThrownBy(call)
                    .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                        assertThat(e.error().code()).isEqualTo(ErrorCode.CLI_UNAVAILABLE);
                        assertThat(e.error().message()).contains("not available");
                    });
            }
        }
    }

    @Test
    void serverSettingsRefuseWithTheSixOneRefusalWithoutContact() {
        // feature 022 T020: no settings reads on 6.1 (spec edge case "INUBIT 6.1")
        for (Runnable call : List.<Runnable>of(refusing::license,
            () -> refusing.configuration(Optional.empty(), 100, 50_000),
            () -> refusing.cliSettings(Set.of(UnavailablePart.THREADS)))) {
            assertThatThrownBy(call::run).isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
        }
    }

    @Test
    void thePortSetCompatibilityConstructorsFillInARefusingServerSettingsPort() {
        // feature 022 T020: port sets built with the previous eight, nine or ten ports
        PortSet eight = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);
        PortSet nine = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing);
        PortSet ten = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing);

        for (PortSet ports : List.of(eight, nine, ten)) {
            for (Runnable call : List.<Runnable>of(() -> ports.serverSettings().license(),
                () -> ports.serverSettings().configuration(Optional.empty(), 100, 50_000),
                () -> ports.serverSettings().cliSettings(Set.of()))) {
                assertThatThrownBy(call::run).isInstanceOfSatisfying(ToolErrorException.class,
                    e -> {
                        assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                        assertThat(e.error().message()).contains("Server settings");
                    });
            }
        }
    }

    @Test
    void userReadsRefuseWithTheSixOneRefusalWithoutContact() {
        // feature 022 T033: no user reads on 6.1 (spec edge case "INUBIT 6.1")
        for (Runnable call : List.<Runnable>of(refusing::listUsers,
            () -> refusing.readUsers(List.of("jdoe")), refusing::loggedIn)) {
            assertThatThrownBy(call::run).isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
        }
    }

    @Test
    void thePortSetCompatibilityConstructorsFillInARefusingUserDirectoryPort() {
        // feature 022 T033: port sets built with the previous eight or eleven ports
        PortSet eight = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);
        PortSet eleven = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing);

        for (PortSet ports : List.of(eight, eleven)) {
            for (Runnable call : List.<Runnable>of(() -> ports.userDirectory().listUsers(),
                () -> ports.userDirectory().readUsers(List.of()),
                () -> ports.userDirectory().loggedIn())) {
                assertThatThrownBy(call::run).isInstanceOfSatisfying(ToolErrorException.class,
                    e -> {
                        assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                        assertThat(e.error().message()).contains("User reads");
                    });
            }
        }
    }

    @Test
    void modelDetailReadsRefuseWithTheSixOneRefusalWithoutContact() {
        // feature 022 T042: no model detail reads on 6.1 (spec edge case "INUBIT 6.1")
        for (Runnable call : List.<Runnable>of(() -> refusing.module("Workflow-0301", "100"),
            () -> refusing.libraries("driver"))) {
            assertThatThrownBy(call::run).isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
        }
    }

    @Test
    void thePortSetCompatibilityConstructorsFillInARefusingModelDetailPort() {
        // feature 022 T042: port sets built with the previous eight, eleven or twelve ports
        PortSet eight = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);
        PortSet eleven = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing);
        PortSet twelve = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing, refusing);

        for (PortSet ports : List.of(eight, eleven, twelve)) {
            for (Runnable call : List.<Runnable>of(
                () -> ports.modelDetails().module("Workflow-0301", "100"),
                () -> ports.modelDetails().libraries("driver"))) {
                assertThatThrownBy(call::run).isInstanceOfSatisfying(ToolErrorException.class,
                    e -> {
                        assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                        assertThat(e.error().message()).contains("Model details");
                    });
            }
        }
    }

    /** One call of every method of the server operation port of feature 022 (US4). */
    private static List<ThrowingCallable> serverOperationCalls(ServerOperationPort port) {
        WritePermit permit = TestPermits.of(NODE, Capability.SERVER_OPERATION);
        return List.of(port::maintenanceState,
            () -> port.switchMaintenance(true, Optional.of(false), permit),
            () -> port.switchReadiness(false, permit), () -> port.switchTrace(true, permit),
            () -> port.setTraceLevel(TraceLevel.DEBUG, permit),
            () -> port.triggerMidnightTask(permit),
            () -> port.errorProcesses(Instant.parse("2026-11-17T08:00:00Z")),
            () -> port.deleteErrorProcesses(permit));
    }

    @Test
    void serverOperationsRefuseWithTheSixOneRefusalWithoutContact() {
        // feature 022 T058: no server operation on 6.1 (spec edge case "INUBIT 6.1")
        for (ThrowingCallable call : serverOperationCalls(refusing)) {
            assertThatThrownBy(call).isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
        }
    }

    @Test
    void thePortSetCompatibilityConstructorsFillInARefusingServerOperationPort() {
        // feature 022 T058: port sets built with the previous eight or seventeen ports
        PortSet eight = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);
        PortSet seventeen = new PortSet(refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing);

        for (PortSet ports : List.of(eight, seventeen)) {
            for (ThrowingCallable call : serverOperationCalls(ports.serverOperation())) {
                assertThatThrownBy(call).isInstanceOfSatisfying(ToolErrorException.class,
                    e -> {
                        assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                        assertThat(e.error().message()).contains("Server operations");
                    });
            }
        }
    }

    /** One call of every method of the tag administration port of feature 022 (US4). */
    private static List<ThrowingCallable> tagAdministrationCalls(TagAdministrationPort port) {
        WritePermit permit = TestPermits.of(NODE, Capability.TAG_ADMINISTRATION);
        return List.of(() -> port.activeTag("jdoe"),
            () -> port.setActiveTag("jdoe", "REL-1", permit),
            () -> port.removeActiveTag("jdoe", permit));
    }

    @Test
    void tagAdministrationRefusesWithTheSixOneRefusalWithoutContact() {
        // feature 022 T063: no tag administration on 6.1 (spec edge case "INUBIT 6.1")
        for (ThrowingCallable call : tagAdministrationCalls(refusing)) {
            assertThatThrownBy(call).isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
        }
    }

    @Test
    void thePortSetCompatibilityConstructorsFillInARefusingTagAdministrationPort() {
        // feature 022 T063: port sets built with the previous eight, seventeen or eighteen ports
        PortSet eight = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);
        PortSet seventeen = new PortSet(refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing);
        PortSet eighteen = new PortSet(refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing);

        for (PortSet ports : List.of(eight, seventeen, eighteen)) {
            for (ThrowingCallable call : tagAdministrationCalls(ports.tagAdministration())) {
                assertThatThrownBy(call).isInstanceOfSatisfying(ToolErrorException.class,
                    e -> {
                        assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                        assertThat(e.error().message()).contains("Tag administration");
                    });
            }
        }
    }

    private static List<ThrowingCallable> runtimeTransferCalls(RuntimeTransferPort port) {
        WritePermit permit = TestPermits.of(NODE, Capability.RUNTIME_TRANSFER);
        ExportFilter filter = new ExportFilter(List.of(
            new ExportCondition("column", Optional.of("value"), Optional.empty())));
        return List.of(() -> port.export("a.zip", true, filter, permit),
            () -> port.listBlocked("11111111-2222-4333-8444-555555555501"),
            () -> port.resume("11111111-2222-4333-8444-555555555501", permit),
            () -> port.deleteBlocked("11111111-2222-4333-8444-555555555501", permit));
    }

    @Test
    void runtimeTransferRefusesWithTheSixOneRefusalWithoutContact() {
        // feature 022 T071: no run-time data transfer on 6.1
        for (ThrowingCallable call : runtimeTransferCalls(refusing)) {
            assertThatThrownBy(call).isInstanceOfSatisfying(ToolErrorException.class, e ->
                assertThat(e.error()).isEqualTo(refusing.refusal().error()));
        }
    }

    @Test
    void thePortSetCompatibilityConstructorsFillInARefusingRuntimeTransferPort() {
        // feature 022 T071: port sets built with the previous eight or nineteen ports
        PortSet eight = new PortSet(refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing);
        PortSet nineteen = new PortSet(refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing, refusing, refusing, refusing,
            refusing, refusing, refusing, refusing, refusing, refusing);

        for (PortSet ports : List.of(eight, nineteen)) {
            for (ThrowingCallable call : runtimeTransferCalls(ports.runtimeTransfer())) {
                assertThatThrownBy(call).isInstanceOfSatisfying(ToolErrorException.class,
                    e -> {
                        assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                        assertThat(e.error().message()).contains("Run-time data transfer");
                    });
            }
        }
    }

    @Test
    void theRefusalNamesTheNodeAndThatNothingWasSent() {
        assertThatThrownBy(() -> refusing.query(null))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().message()).contains("dev/node1", "INUBIT 6.1",
                    "nothing was sent");
                assertThat(e.error().nextStep()).contains("list_nodes");
            });
    }
}
