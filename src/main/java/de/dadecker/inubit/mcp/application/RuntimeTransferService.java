package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.Channel;
import de.dadecker.inubit.mcp.domain.model.CoverageKey;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Page;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.GatewayFactory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The run-time data of {@code transfer_runtime_data} (feature 022, US5, research D-4). Its read,
 * {@code listBlocked}, is admitted by the {@link RuntimeReadGuard} and audited: {@code PENDING}
 * before the call, then {@code EXECUTED} or {@code FAILED}.
 */
public final class RuntimeTransferService {

    public static final String TOOL = "transfer_runtime_data";

    public static final int MAX_LIMIT = 100;
    public static final int DEFAULT_LIMIT = 100;

    /** The answer for an unknown operation id and for one without blocked processes (AS10). */
    static final String NO_BLOCKED_PROCESSES =
        "this server reports no blocked processes for that id";

    private static final Set<CoverageKey> LIST_ENTRIES =
        Set.of(new CoverageKey(Channel.CLI, "process listBlocked"));

    public static final ActionSpec LIST_BLOCKED = new ActionSpec(TOOL, "listBlocked",
        Capability.RUNTIME_TRANSFER, ActionSpec.Area.RUNTIME_DATA, ActionSpec.Kind.RUNTIME_READ,
        LIST_ENTRIES, input -> LIST_ENTRIES, Set.of(), false, Optional.empty(),
        ActionSpec.RestartNotice.NONE);

    private static final Logger LOG = LoggerFactory.getLogger(RuntimeTransferService.class);

    /**
     * One page of the blocked processes of an operation on one server.
     *
     * @param warnings the version gate's warnings, {@value #NO_BLOCKED_PROCESSES}, an audit record
     *                 that could not be written
     */
    public record BlockedList(NodeId node, String operationId, Page<BlockedProcess> page,
        Channel source, List<String> warnings) {

        public BlockedList {
            Objects.requireNonNull(node, "node");
            Objects.requireNonNull(operationId, "operationId");
            Objects.requireNonNull(page, "page");
            Objects.requireNonNull(source, "source");
            warnings = List.copyOf(warnings);
        }
    }

    private final RuntimeReadGuard reads;
    private final ChangeAudit audit;
    private final GatewayFactory gateways;

    public RuntimeTransferService(RuntimeReadGuard reads, ChangeAudit audit,
        GatewayFactory gateways) {
        this.reads = Objects.requireNonNull(reads, "reads");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.gateways = Objects.requireNonNull(gateways, "gateways");
    }

    /**
     * A page of the processes that the export, or the import run by hand, with the id
     * {@code operationId} keeps blocked on the server {@code node} (AS5, AS10).
     *
     * @param offset    the position of the first process of the page, from 0
     * @param limit     1–{@value #MAX_LIMIT}; absent: {@value #DEFAULT_LIMIT}
     * @param mcpClient the MCP client's {@code name/version}, if sent
     * @throws ToolErrorException {@code INVALID_INPUT} (offset, limit), the codes of
     *     {@link RuntimeReadGuard#admit}, or the error of the read
     */
    public BlockedList listBlocked(String node, String operationId, int offset, OptionalInt limit,
        Optional<String> mcpClient) {
        Objects.requireNonNull(operationId, "operationId");
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put("operationId", operationId);
        inputs.put("offset", offset);
        limit.ifPresent(size -> inputs.put("limit", size));
        ChangeAudit.Call call = audit.call(TOOL, String.valueOf(node), LIST_BLOCKED.action(),
            inputs, mcpClient);
        int size = limit.orElse(DEFAULT_LIMIT);
        if (offset < 0 || size < 1 || size > MAX_LIMIT) {
            throw call.refused(AuditRecord.Step.EXECUTE, invalidPage(offset, size));
        }
        RuntimeReadGuard.Admission admission = reads.admit(call, node, LIST_BLOCKED);
        NodeId server = admission.node();
        call.pending("About to list the blocked processes of " + operationId + " on " + server);
        List<BlockedProcess> processes = read(call, server, operationId);

        List<String> warnings = new ArrayList<>(admission.warnings());
        if (processes.isEmpty()) {
            warnings.add(NO_BLOCKED_PROCESSES);
        }
        call.executed(LIST_BLOCKED.action() + " on " + server + ": " + processes.size()
            + " blocked processes").ifPresent(warnings::add);
        LOG.info("{} {} on {}: EXECUTED (audit id {})", TOOL, LIST_BLOCKED.action(), server,
            call.auditId());
        return new BlockedList(server, operationId, page(processes, offset, size), Channel.CLI,
            warnings);
    }

    /** All blocked processes; a failed read closes the audit record as {@code FAILED}. */
    private List<BlockedProcess> read(ChangeAudit.Call call, NodeId node, String operationId) {
        try {
            return gateways.runtimeTransfer(node).listBlocked(operationId);
        } catch (InubitRefusal noneBlocked) {
            // the port's only refusal of this read, for unknown ids too
            return List.of();
        } catch (ToolErrorException e) {
            throw call.failed(e.error().code() + ": " + e.error().message())
                .map(warning -> e.withWarnings(List.of(warning)))
                .orElse(e);
        } catch (RuntimeException e) {
            call.failed(ErrorCode.INTERNAL + ": " + LIST_BLOCKED.action()
                + " failed unexpectedly (" + e.getClass().getSimpleName() + ")");
            throw e;
        }
    }

    private static ToolError invalidPage(int offset, int limit) {
        return ToolError.of(ErrorCode.INVALID_INPUT,
            "Invalid offset " + offset + " or limit " + limit + ": expected offset 0 or more and"
                + " limit 1–" + MAX_LIMIT,
            "offset is the position of the first process of the page, limit their number",
            "Use the nextOffset of the last page, and a limit from 1 to " + MAX_LIMIT
                + " or none");
    }

    private static Page<BlockedProcess> page(List<BlockedProcess> all, int offset, int limit) {
        int from = Math.min(offset, all.size());
        int to = from + Math.min(limit, all.size() - from);
        return new Page<>(all.subList(from, to), offset, limit, OptionalLong.of(all.size()), false,
            false, to < all.size() ? OptionalInt.of(to) : OptionalInt.empty());
    }
}
