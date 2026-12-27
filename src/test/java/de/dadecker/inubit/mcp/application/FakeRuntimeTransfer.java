package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.adapter.cli.admin.CliRuntimeTransferRunner;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.port.Gateway;
import de.dadecker.inubit.mcp.domain.port.GatewayFactory;
import de.dadecker.inubit.mcp.domain.port.InventoryPort;
import de.dadecker.inubit.mcp.domain.port.LogPort;
import de.dadecker.inubit.mcp.domain.port.MonitoringPort;
import de.dadecker.inubit.mcp.domain.port.ProcessControlPort;
import de.dadecker.inubit.mcp.domain.port.ProcessQueryPort;
import de.dadecker.inubit.mcp.domain.port.RuntimeTransferPort;
import de.dadecker.inubit.mcp.domain.port.WriteLock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test double for {@code transfer_runtime_data} (feature 022, US5): one INUBIT server whose
 * blocked processes per operation id are a field, which resume and delete change.
 */
final class FakeRuntimeTransfer implements GatewayFactory {

    /** Every call of the port and client check, in order, e.g. {@code listBlocked <id>}. */
    final List<String> calls = new CopyOnWriteArrayList<>();
    /** The permits of the changes, in order. */
    final List<WritePermit> permits = new CopyOnWriteArrayList<>();
    /** The blocked processes by operation id. */
    final Map<String, List<BlockedProcess>> blocked = new ConcurrentHashMap<>();
    /** The id the next export answers. */
    volatile Optional<String> exportedId = Optional.of("7f3a2c10-1111-2222-3333-444455556666");
    /** Thrown by the client check, if set. */
    volatile ToolErrorException checkFailure;
    /** Thrown by every call of the port, if set. */
    volatile RuntimeException failure;
    /** Thrown by every change of the port, after its call is recorded, if set. */
    volatile RuntimeException changeFailure;
    /**
     * If set, resume and delete are handed off under this lock like the StartCLI adapter does; a
     * refused hand-off records the permit but no call.
     */
    volatile WriteLock lock;
    /**
     * If set, the changes are run by this StartCLI runner; the blocked processes stay as they are.
     */
    volatile CliRuntimeTransferRunner startCli;
    /** Run inside every change of the port, as something that happens while it is sent. */
    volatile Runnable duringChange = () -> { };

    private void called(String call) {
        calls.add(call);
        if (failure != null) {
            throw failure;
        }
    }

    private void changing(String call) {
        called(call);
        duringChange.run();
        if (changeFailure != null) {
            throw changeFailure;
        }
    }

    /** As the StartCLI adapter: INUBIT refuses an id without blocked processes, also unknown. */
    private List<BlockedProcess> known(NodeId node, String operationId) {
        List<BlockedProcess> processes = blocked.get(operationId);
        if (processes == null) {
            throw new InubitRefusal(ToolError.of(ErrorCode.UNEXPECTED_RESPONSE,
                "StartCLI: no blocked processes", "unknown operation id",
                "Check the operation id").withNode(node));
        }
        return processes;
    }

    @Override
    public RuntimeTransferPort runtimeTransfer(NodeId node) {
        return new RuntimeTransferPort() {
            @Override
            public RuntimeExport export(String fileName, boolean excludeModel,
                ExportFilter filter, WritePermit permit) {
                permits.add(permit);
                if (startCli != null) {
                    return startCli.export(fileName, excludeModel, filter, permit);
                }
                changing("export " + fileName + (excludeModel ? " --excludeModel " : " ")
                    + filter.render());
                return new RuntimeExport(exportedId, Optional.of("inubit.example.test"), fileName,
                    Optional.of("/opt/inubit/backup/" + fileName));
            }

            @Override
            public List<BlockedProcess> listBlocked(String operationId) {
                called("listBlocked " + operationId);
                return known(node, operationId);
            }

            @Override
            public String resume(String operationId, WritePermit permit) {
                return startCli != null ? startCli.resume(operationId, permit)
                    : release("resume", operationId, permit);
            }

            @Override
            public String deleteBlocked(String operationId, WritePermit permit) {
                return startCli != null ? startCli.deleteBlocked(operationId, permit)
                    : release("deleteBlocked", operationId, permit);
            }

            private String release(String action, String operationId, WritePermit permit) {
                permits.add(permit);
                WriteLock current = lock;
                return current == null ? released(action, operationId)
                    : current.handOff(permit, version -> released(action, operationId));
            }

            private String released(String action, String operationId) {
                changing(action + " " + operationId);
                known(node, operationId);
                blocked.remove(operationId);
                return action + " done";
            }
        };
    }

    @Override
    public ProcessControlPort processControl(NodeId node) {
        return new ProcessControlPort() {
            @Override
            public void checkAvailable() {
                calls.add("check " + node);
                if (checkFailure != null) {
                    throw checkFailure;
                }
            }

            @Override
            public String restart(String processId, WritePermit permit) {
                throw new AssertionError("not used by transfer_runtime_data");
            }

            @Override
            public String kill(String processId, WritePermit permit) {
                throw new AssertionError("not used by transfer_runtime_data");
            }
        };
    }

    @Override
    public Gateway forServer(NodeId node) {
        throw new AssertionError("transfer_runtime_data takes its port from the factory");
    }

    @Override
    public InubitVersion detect(NodeId node) {
        throw new AssertionError("the versions are pinned");
    }

    @Override
    public MonitoringPort monitoring(NodeId node) {
        throw new AssertionError("not used by transfer_runtime_data");
    }

    @Override
    public ProcessQueryPort processes(NodeId node) {
        throw new AssertionError("not used by transfer_runtime_data");
    }

    @Override
    public LogPort logs(NodeId node) {
        throw new AssertionError("not used by transfer_runtime_data");
    }

    @Override
    public InventoryPort inventory(NodeId node) {
        throw new AssertionError("not used by transfer_runtime_data");
    }

    @Override
    public Optional<Gateway> knownGateway(NodeId node) {
        throw new AssertionError("not used by transfer_runtime_data");
    }
}
