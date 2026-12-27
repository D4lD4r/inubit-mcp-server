package de.dadecker.inubit.mcp.mcp.tools;

import de.dadecker.inubit.mcp.application.RuntimeTransferService;
import de.dadecker.inubit.mcp.application.RuntimeTransferService.BlockedList;
import de.dadecker.inubit.mcp.application.RuntimeTransferService.Request;
import de.dadecker.inubit.mcp.application.RuntimeTransferService.Response;
import de.dadecker.inubit.mcp.mcp.CallContext;
import de.dadecker.inubit.mcp.mcp.ToolHandler;
import de.dadecker.inubit.mcp.mcp.ToolHints;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;

/**
 * {@code transfer_runtime_data} (feature 022, US5, contracts/mcp-tools-delta.md
 * "transfer_runtime_data"): exports the run-time data of one server, and lists, resumes and deletes
 * the blocked processes of an operation id. {@code listBlocked} is the read
 * ({@code RuntimeTransferService::listBlocked}); the other actions are changes
 * ({@code RuntimeTransferService::execute}). The arguments, validated by the SDK against the input
 * schema, go to the service with the MCP client's {@code name/version} for the audit; the service
 * repeats every input check. The output is the service's {@link BlockedList} or {@link Response}:
 * {@code {"preview": ChangePreview}} or
 * {@code {"result": ChangeResult, "runtimeExport"?: RuntimeExport, "warnings": […]}}. Refusals are
 * tool errors; a {@code CONFLICT} carries the fresh preview as {@code error.details.preview}.
 *
 * <p>The input schema does not require {@code conditions} and {@code excludeModel} for an export:
 * the service refuses a missing one with its reason (US5 AS11, AS12) and audits the refusal.
 *
 * <p>Announced if some group has {@code administration.runtimeData}.
 */
public final class TransferRuntimeDataTool implements ToolHandler {

    /** The read of the blocked processes, {@code RuntimeTransferService::listBlocked}. */
    @FunctionalInterface
    public interface BlockedProcesses {
        BlockedList list(String node, String operationId, int offset, OptionalInt limit,
            Optional<String> mcpClient);
    }

    private static final String ACTIONS = "Move the run-time data of running processes and repair"
        + " what that leaves blocked, on ONE INUBIT {node} (`node`: `<{group}>/<{node}>`), with one"
        + " `action`: export (`fileName`, `conditions`, `excludeModel`, all three required) writes"
        + " the run-time data of the processes that meet all conditions into a .zip archive in the"
        + " backup folder of the INUBIT host and blocks those processes; listBlocked"
        + " (`operationId`, `offset`, `limit`) lists the blocked processes; resume and"
        + " deleteBlocked (`operationId`) resume or delete them. `operationId` is the id of an"
        + " export here, or of an import the operator ran here by hand.";
    private static final String ORDER = " Order of steps: export on the source {node}; the"
        + " operator moves the archive and imports it by hand on the target; resume on the target;"
        + " deleteBlocked on the source. If the transfer is given up, resume on the source"
        + " instead. The MCP server does not move, validate or import the archive; the operator"
        + " does that by hand (`process validateExport`, `process import`). The MCP server sees"
        + " only the {node} a call names.";
    private static final String ARCHIVE = " An archive of the same name in the backup folder is"
        + " overwritten without a notice. The archive can hold workflows, tags, user and"
        + " configuration data and must be treated as confidential.";
    private static final String LOST_ID = " If the answer to an export is lost, do not repeat the"
        + " call before it is clarified; the operation id is in INUBIT's trace log (INFO,"
        + " 'Starting export of runtime data. Operation ID: ...') and in `archive.properties` in"
        + " the archive.";
    private static final String CONFIRMATION = " export, resume and deleteBlocked need a"
        + " `reason` (stored in the audit log), write access (production only with"
        + " write.productionOptIn) and two calls, also with `confirmationMode` `CLIENT`: the first"
        + " only returns a preview and a confirmation code; call again with the same inputs and"
        + " `confirmationCode` to execute. If the blocked processes changed meanwhile, the"
        + " CONFLICT error carries a new preview in its details. listBlocked is a read without"
        + " reason or code and needs no write access. Every action needs"
        + " `administration.runtimeData` on the {group}.";

    /** The inputs of every change action; the other arguments are the fields of the action. */
    private static final Set<String> COMMON_INPUTS = Set.of("node", "action", "reason",
        "confirmationCode");

    static final String DESCRIPTION = ACTIONS + ORDER + ARCHIVE + LOST_ID + CONFIRMATION;

    private final Function<Request, Response> execute;
    private final BlockedProcesses listBlocked;

    /**
     * @param execute     the changes ({@code RuntimeTransferService::execute})
     * @param listBlocked the read ({@code RuntimeTransferService::listBlocked})
     */
    public TransferRuntimeDataTool(Function<Request, Response> execute,
        BlockedProcesses listBlocked) {
        this.execute = Objects.requireNonNull(execute, "execute");
        this.listBlocked = Objects.requireNonNull(listBlocked, "listBlocked");
    }

    @Override
    public String name() {
        return RuntimeTransferService.TOOL;
    }

    @Override
    public String descriptionText() {
        return DESCRIPTION;
    }

    /** Destructive, non-idempotent, open world (contracts "Annotations"). */
    @Override
    public ToolHints annotations() {
        return ToolHints.destructive("Transfer run-time data of an INUBIT {node}");
    }

    @Override
    public Object handle(Map<String, Object> arguments) {
        return handle(arguments, CallContext.NONE);
    }

    @Override
    public Object handle(Map<String, Object> arguments, CallContext context) {
        ToolArguments args = new ToolArguments(arguments);
        String action = args.string("action");
        if (action.equals(RuntimeTransferService.LIST_BLOCKED.action())) {
            return listBlocked.list(args.string("node"), args.string("operationId"),
                args.integer("offset", 0),
                args.optionalInteger("limit").map(OptionalInt::of).orElseGet(OptionalInt::empty),
                context.client());
        }
        Map<String, Object> fields = new LinkedHashMap<>(arguments);
        fields.keySet().removeAll(COMMON_INPUTS);
        return execute.apply(new Request(args.string("node"), action, fields,
            args.string("reason"), args.optionalString("confirmationCode"), context.client()));
    }
}
