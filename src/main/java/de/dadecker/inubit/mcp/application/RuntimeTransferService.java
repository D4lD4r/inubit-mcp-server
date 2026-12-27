package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.ChangeOutcome;
import de.dadecker.inubit.mcp.domain.model.ChangePreview;
import de.dadecker.inubit.mcp.domain.model.ChangeResult;
import de.dadecker.inubit.mcp.domain.model.Channel;
import de.dadecker.inubit.mcp.domain.model.CoverageKey;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ExportCondition;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Page;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.model.WritePolicy;
import de.dadecker.inubit.mcp.domain.port.GatewayFactory;
import de.dadecker.inubit.mcp.domain.port.RuntimeTransferPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The run-time data of {@code transfer_runtime_data} (feature 022, US5, research D-4). Its read,
 * {@code listBlocked}, is admitted by the {@link RuntimeReadGuard} and audited: {@code PENDING}
 * before the call, then {@code EXECUTED} or {@code FAILED}.
 *
 * <p>Its changes, {@code export}, {@code resume} and {@code deleteBlocked}, run in this order:
 *
 * <ol>
 *   <li>the inputs are checked, before anything is read ({@code INVALID_INPUT}; US5 AS11, AS12);
 *   <li>{@link ChangeGuard#admit} with the area {@code RUNTIME_DATA};
 *   <li>the key {@code node|RUNTIME_DATA|<operationId>} or {@code …|export:<fileName>} is taken
 *       ({@link ChangeLocks}, D-17);
 *   <li>{@code resume} and {@code deleteBlocked} read the blocked processes; none ends the call
 *       with {@code NOTHING_TO_DO};
 *   <li>the first call returns the {@link ChangePreview} with a code, whatever
 *       {@code write.confirmation} says; the call with the code compares the blocked processes read
 *       now with those of the preview ({@code CONFLICT}, D-14);
 *   <li>{@code PENDING} is audited, the change is sent once, the blocked processes are read again,
 *       and {@code EXECUTED}, {@code FAILED} or {@code UNKNOWN} is audited (D-29).
 * </ol>
 */
public final class RuntimeTransferService {

    public static final String TOOL = "transfer_runtime_data";

    public static final int MAX_LIMIT = 100;
    public static final int DEFAULT_LIMIT = 100;

    /** The answer for an unknown operation id and for one without blocked processes (AS10). */
    static final String NO_BLOCKED_PROCESSES =
        "this server reports no blocked processes for that id";

    static final String EXPORT = "export";
    static final String RESUME = "resume";
    static final String DELETE_BLOCKED = "deleteBlocked";

    static final String FILE_NAME = "fileName";
    static final String EXCLUDE_MODEL = "excludeModel";
    static final String CONDITIONS = "conditions";
    static final String OPERATION_ID = "operationId";

    /** Above this many blocked processes only their number is shown and compared (FR-017). */
    static final int MAX_COMPARED_IDS = 10_000;

    private static final Pattern UUID_PATTERN = Pattern.compile(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern ARCHIVE_NAME =
        Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,99}\\.zip");
    private static final Pattern REASON = Pattern.compile("[^\\r\\n]{1,500}");

    /** Why the outcome of an export is unclear (AS13), with the way to the id (research L-22). */
    private static final String EXPORT_UNCLEAR = "Outcome and operation id are unknown, processes"
        + " may be blocked on this server, and the archive may be missing or incomplete. Do not"
        + " repeat the call before this is clarified. The id is in INUBIT's trace log (INFO,"
        + " 'Starting export of runtime data. Operation ID: ...') and in archive.properties in the"
        + " archive; with it, use listBlocked, resume or deleteBlocked.";
    private static final String CHANGE_UNCLEAR = "The outcome is unknown: INUBIT may have changed"
        + " the blocked processes. The call is not sent again; check listBlocked before another"
        + " call.";
    private static final String COUNT_UNKNOWN = "number of matching processes: unknown (INUBIT"
        + " does not report it before the export)";

    private static final List<String> EXPORT_EFFECTS = List.of(
        "Every process matching the conditions is blocked on this server until it is resumed or"
            + " deleted.",
        "An archive of the same name in the backup folder of the INUBIT host is overwritten"
            + " without a notice.",
        "If the answer is lost or names no readable operation id: " + EXPORT_UNCLEAR,
        "The archive can hold workflows, tags, user and configuration data of the whole user group"
            + " and must be treated as confidential.");
    private static final String EXCLUDE_MODEL_EFFECT = "INUBIT is asked to leave model data out;"
        + " the archive can hold the data named above all the same, and the target must already"
        + " have the matching diagrams and modules.";
    private static final List<String> RESUME_EFFECTS = List.of(
        "The blocked processes go on on this server.",
        "The processes run twice if they are also resumed on the other system of the transfer,"
            + " which this server cannot check.");
    private static final List<String> DELETE_EFFECTS = List.of(
        "The blocked processes are removed from this server only.",
        "This server cannot check whether an import of the archive on the target succeeded.");
    private static final String COUNT_ONLY_EFFECT = "With more than " + MAX_COMPARED_IDS
        + " blocked processes no process ids are listed, and only their number is compared.";

    private static final Set<CoverageKey> LIST_ENTRIES = Set.of(cli("process listBlocked"));

    public static final ActionSpec LIST_BLOCKED = new ActionSpec(TOOL, "listBlocked",
        Capability.RUNTIME_TRANSFER, ActionSpec.Area.RUNTIME_DATA, ActionSpec.Kind.RUNTIME_READ,
        LIST_ENTRIES, input -> LIST_ENTRIES, Set.of(), false, Optional.empty(),
        ActionSpec.RestartNotice.NONE);
    private static final Set<CoverageKey> EXPORT_ENTRIES = Set.of(cli("process export"),
        cli("process export --filterExpression"), cli("process listBlocked"));
    private static final Set<CoverageKey> EXPORT_WITHOUT_MODEL_ENTRIES = Set.of(
        cli("process export"), cli("process export --filterExpression"),
        cli("process export --excludeModel"), cli("process listBlocked"));
    public static final ActionSpec EXPORT_SPEC = change(EXPORT, EXPORT_WITHOUT_MODEL_ENTRIES,
        input -> Boolean.TRUE.equals(input.get(EXCLUDE_MODEL))
            ? EXPORT_WITHOUT_MODEL_ENTRIES : EXPORT_ENTRIES);
    public static final ActionSpec RESUME_SPEC = change(RESUME, "process resume");
    public static final ActionSpec DELETE_BLOCKED_SPEC =
        change(DELETE_BLOCKED, "process deleteBlocked");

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

    /**
     * One call of a change action.
     *
     * @param node             the server id as requested
     * @param action           {@code export}, {@code resume} or {@code deleteBlocked}
     * @param fields           the action's inputs: {@code fileName}, {@code excludeModel} and
     *                         {@code conditions} (maps of {@code column} and {@code equals} or
     *                         {@code in}), or {@code operationId}
     * @param reason           why the caller makes the change (audited)
     * @param confirmationCode the code of the preview, for the second call
     * @param mcpClient        the MCP client's {@code name/version}, if sent
     */
    public record Request(String node, String action, Map<String, Object> fields, String reason,
        Optional<String> confirmationCode, Optional<String> mcpClient) {

        public Request {
            fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
            Objects.requireNonNull(confirmationCode, "confirmationCode");
            Objects.requireNonNull(mcpClient, "mcpClient");
        }
    }

    /** The preview of a first call, or the result of a confirmed one. */
    public sealed interface Response {

        record Preview(ChangePreview preview) implements Response {
            public Preview {
                Objects.requireNonNull(preview, "preview");
            }
        }

        /**
         * @param runtimeExport the export of an {@code export} that is {@code EXECUTED} or
         *                      {@code UNKNOWN}, empty otherwise
         * @param warnings      the version gate's warnings and an audit record that could not be
         *                      written
         */
        record Completed(ChangeResult result, Optional<RuntimeExport> runtimeExport,
            List<String> warnings) implements Response {
            public Completed {
                Objects.requireNonNull(result, "result");
                Objects.requireNonNull(runtimeExport, "runtimeExport");
                warnings = List.copyOf(warnings);
            }
        }
    }

    /** The checked inputs of an export. */
    private record Export(boolean excludeModel, ExportFilter filter) {
    }

    /**
     * The checked inputs of a change.
     *
     * @param object the file name of an export, otherwise the operation id
     * @param export present exactly for {@code export}
     */
    private record Change(ActionSpec spec, String object, Optional<Export> export) {

        String action() {
            return spec.action();
        }

        /** An operation id is accepted in either case and names one object either way. */
        String lockKey() {
            return export.isPresent() ? "export:" + object : object.toLowerCase(Locale.ROOT);
        }

        String target() {
            return export.isPresent() ? "run-time data export " + object
                : "blocked processes of " + object;
        }
    }

    /**
     * The blocked processes as read before a change; an export has no such read.
     *
     * @param compared the canonical preview state (research D-14)
     */
    private record Before(String compared, String shown,
        Optional<ChangePreview.Affected> affected) {

        boolean nothingBlocked() {
            return affected.filter(set -> set.count() == 0).isPresent();
        }
    }

    /** What a sent change gave. */
    private record Sent(ChangeOutcome outcome, String answer,
        Optional<RuntimeExport> runtimeExport) {
    }

    private final RuntimeReadGuard reads;
    private final ChangeGuard guard;
    private final ChangeLocks locks;
    private final ChangeChallenges challenges;
    private final ChangeAudit audit;
    private final GatewayFactory gateways;

    public RuntimeTransferService(RuntimeReadGuard reads, ChangeGuard guard, ChangeLocks locks,
        ChangeChallenges challenges, ChangeAudit audit, GatewayFactory gateways) {
        this.reads = Objects.requireNonNull(reads, "reads");
        this.guard = Objects.requireNonNull(guard, "guard");
        this.locks = Objects.requireNonNull(locks, "locks");
        this.challenges = Objects.requireNonNull(challenges, "challenges");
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
        if (!isOperationId(operationId)) {
            throw call.refused(AuditRecord.Step.EXECUTE, invalidOperationId().error());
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

    /**
     * Runs one change call: a preview, or the confirmed change with its result.
     *
     * @throws ToolErrorException every refusal, after its audit record ({@code INVALID_INPUT},
     *     the codes of {@link ChangeGuard#admit}, {@code PRECONDITION_FAILED},
     *     {@code CONFIRMATION_INVALID}, {@link ChangeChallenges.Conflict}, the error of a failed
     *     read before the change); {@code INTERNAL} if a first audit record cannot be written
     */
    public Response execute(Request request) {
        Objects.requireNonNull(request, "request");
        Map<String, Object> input = new LinkedHashMap<>(request.fields());
        input.put("reason", request.reason());
        input.computeIfPresent(CONDITIONS, (key, value) -> auditedConditions(value));
        request.confirmationCode()
            .ifPresent(code -> input.put(AuditRecord.CONFIRMATION_CODE, code));
        // these changes always need a server code, so a call without one is a preview
        AuditRecord.Step step = request.confirmationCode().isPresent()
            ? AuditRecord.Step.EXECUTE : AuditRecord.Step.PREVIEW;
        Change change;
        try {
            change = validate(request);
        } catch (ToolErrorException e) {
            throw refuse(audit.call(TOOL, String.valueOf(request.node()),
                String.valueOf(request.action()), input, request.mcpClient()), step, e);
        }
        WritePolicy policy = guard.admit(TOOL, request.node(), change.spec(), input);
        NodeId node = policy.node();
        ChangeAudit.Call call = audit.call(TOOL, node.value(), change.action(), input,
            request.mcpClient());
        call.account(policy.account());
        ChangeLocks.Lock lock;
        try {
            lock = locks.acquire(node, change.spec().area(), change.lockKey());
        } catch (ToolErrorException e) {
            throw refuse(call, step, e);
        }
        try (lock) {
            Before before = readBefore(call, step, change, node);
            Map<String, Object> bound = new LinkedHashMap<>(request.fields());
            bound.put("action", change.action());
            String fingerprint = ChangeChallenges.fingerprint(bound);
            if (request.confirmationCode().isEmpty()) {
                return before.nothingBlocked() ? nothingToDo(call, change, node, before, policy)
                    : new Response.Preview(issue(call, step,
                        preview(change, node, before, policy), before, fingerprint, policy));
            }
            try {
                String previewed = challenges.redeem(request.confirmationCode().get(), TOOL, node,
                    fingerprint);
                if (!before.nothingBlocked()) {
                    challenges.confirmOrConflict(previewed, before.compared(), fingerprint,
                        preview(change, node, before, policy), policy.confirmationTtl());
                }
            } catch (ToolErrorException e) {
                throw refuse(call, step, e);
            }
            return before.nothingBlocked() ? nothingToDo(call, change, node, before, policy)
                : run(call, change, node, before, policy);
        }
    }

    private Before readBefore(ChangeAudit.Call call, AuditRecord.Step step, Change change,
        NodeId node) {
        if (change.export().isPresent()) {
            return new Before(COUNT_UNKNOWN, COUNT_UNKNOWN, Optional.empty());
        }
        try {
            return before(node, blockedProcesses(node, change.object()));
        } catch (ToolErrorException e) {
            throw refuse(call, step, e);
        } catch (RuntimeException e) {
            LOG.error("{} {} on {}: reading the blocked processes failed unexpectedly", TOOL,
                change.action(), node, e);
            throw refuse(call, step, new ToolErrorException(ToolError.of(ErrorCode.INTERNAL,
                "Reading the blocked processes on " + node + " failed unexpectedly ("
                    + e.getClass().getSimpleName() + "); nothing was changed",
                "A defect of the MCP server", "Check the MCP server log on stderr")
                .withNode(node)));
        }
    }

    private static Before before(NodeId node, List<BlockedProcess> processes) {
        List<String> ids = processes.stream().map(BlockedProcess::processId).sorted().toList();
        boolean countOnly = ids.size() > MAX_COMPARED_IDS;
        String compared = countOnly ? "count " + ids.size()
            : ChangeChallenges.fingerprint(Map.of("ids", ids));
        ChangePreview.Affected affected = countOnly
            ? new ChangePreview.Affected(ids.size(), List.of(), true)
            : ChangePreview.Affected.of(ids);
        return new Before(compared, blockedOn(node, ids.size()), Optional.of(affected));
    }

    private static String blockedOn(NodeId node, int count) {
        return count + " blocked process" + (count == 1 ? "" : "es") + " on " + node;
    }

    /** The preview without its code; {@link #issue} adds it. */
    private static ChangePreview preview(Change change, NodeId node, Before before,
        WritePolicy policy) {
        List<String> effects = new ArrayList<>();
        String requested;
        String backup;
        if (change.export().isPresent()) {
            Export export = change.export().get();
            requested = "export the run-time data of the processes with "
                + export.filter().render() + " into " + change.object() + "; "
                + (export.excludeModel()
                    ? "INUBIT is asked to leave out model data (--excludeModel)"
                    : "INUBIT is not asked to leave out model data");
            effects.addAll(EXPORT_EFFECTS);
            if (export.excludeModel()) {
                effects.add(EXCLUDE_MODEL_EFFECT);
            }
            backup = "none: an archive of the same name is overwritten and not backed up";
        } else {
            boolean resume = change.action().equals(RESUME);
            requested = resume ? "resume the blocked processes" : "delete the blocked processes";
            effects.addAll(resume ? RESUME_EFFECTS : DELETE_EFFECTS);
            if (before.affected().filter(set -> set.count() > MAX_COMPARED_IDS).isPresent()) {
                effects.add(COUNT_ONLY_EFFECT);
            }
            backup = resume ? "none: nothing is removed or replaced"
                : "none: the processes are removed without a backup";
        }
        return new ChangePreview(node, TOOL, change.action(),
            change.spec().area().name().toLowerCase(Locale.ROOT), change.target(), before.shown(),
            requested, before.affected(), effects, backup, Optional.empty(), policy.warnings());
    }

    private ChangePreview issue(ChangeAudit.Call call, AuditRecord.Step step,
        ChangePreview preview, Before before, String fingerprint, WritePolicy policy) {
        ChangePreview.Confirmation confirmation;
        try {
            confirmation = challenges.issue(TOOL, preview.node(), fingerprint, before.compared(),
                policy.confirmationTtl());
        } catch (ToolErrorException e) {
            throw refuse(call, step, e);
        }
        try {
            call.challengeIssued(confirmation.code(), "Preview of " + preview.action() + " on "
                + preview.node() + ": " + preview.target() + ", code valid until "
                + confirmation.expiresAt());
        } catch (ToolErrorException e) {
            challenges.discard(confirmation.code());
            throw e;
        }
        LOG.info("{} {} on {}: CHALLENGE_ISSUED (audit id {})", TOOL, preview.action(),
            preview.node(), call.auditId());
        return new ChangePreview(preview.node(), preview.tool(), preview.action(), preview.area(),
            preview.target(), preview.before(), preview.requested(), preview.affected(),
            preview.effects(), preview.backup(), Optional.of(confirmation), preview.warnings());
    }

    private static Response.Completed nothingToDo(ChangeAudit.Call call, Change change,
        NodeId node, Before before, WritePolicy policy) {
        call.nothingToDo(NO_BLOCKED_PROCESSES + " (" + node + "); nothing was sent");
        LOG.info("{} {} on {}: NOTHING_TO_DO (audit id {})", TOOL, change.action(), node,
            call.auditId());
        return new Response.Completed(new ChangeResult(node, TOOL, change.action(),
            change.target(), ChangeOutcome.NOTHING_TO_DO, before.shown(),
            NO_BLOCKED_PROCESSES + "; nothing was sent", Optional.of(before.shown()),
            Optional.empty(), OptionalInt.empty(), Optional.empty(),
            ChangeResult.RestartNeeded.FALSE, call.auditId()), Optional.empty(),
            policy.warnings());
    }

    private Response.Completed run(ChangeAudit.Call call, Change change, NodeId node,
        Before before, WritePolicy policy) {
        String action = change.action();
        call.pending("About to " + action + " on " + node + ": " + change.target());
        Sent sent = send(change, node, policy.permit());

        Optional<String> after = Optional.empty();
        Optional<String> reReadFailed = Optional.empty();
        Optional<String> operationId = change.export().isEmpty() ? Optional.of(change.object())
            : sent.runtimeExport().flatMap(RuntimeExport::operationId);
        if (operationId.isEmpty()) {
            reReadFailed = Optional.of("there is no operation id to list the blocked processes"
                + " of");
        } else {
            try {
                after = Optional.of(blockedOn(node,
                    blockedProcesses(node, operationId.get()).size()));
            } catch (ToolErrorException e) {
                reReadFailed = Optional.of(e.error().code() + ": " + e.error().message());
            } catch (RuntimeException e) {
                LOG.error("{} {} on {}: reading the blocked processes again failed unexpectedly",
                    TOOL, action, node, e);
                reReadFailed = Optional.of(ErrorCode.INTERNAL + ": reading the blocked processes"
                    + " again failed unexpectedly (" + e.getClass().getSimpleName() + ")");
            }
        }

        // the answer comes first: it holds the operation id, and the audit text is bounded
        String text = action + " on " + node + ": " + sent.outcome() + " (" + sent.answer()
            + "); after: " + after.orElse("re-read failed");
        Optional<String> auditWarning = switch (sent.outcome()) {
            case EXECUTED -> call.executed(text);
            case UNKNOWN -> call.unknown(text);
            default -> call.failed(text);
        };
        LOG.info("{} {} on {}: {} (audit id {})", TOOL, action, node, sent.outcome(),
            call.auditId());
        List<String> warnings = new ArrayList<>(policy.warnings());
        auditWarning.ifPresent(warnings::add);
        return new Response.Completed(new ChangeResult(node, TOOL, action, change.target(),
            sent.outcome(), before.shown(), sent.answer(), after, reReadFailed,
            OptionalInt.empty(), Optional.empty(), ChangeResult.RestartNeeded.FALSE,
            call.auditId()), sent.runtimeExport(), warnings);
    }

    /** Sends the change once; its failure is an outcome, not an exception (research D-29). */
    private Sent send(Change change, NodeId node, WritePermit permit) {
        try {
            RuntimeTransferPort port = gateways.runtimeTransfer(node);
            if (change.export().isPresent()) {
                Export export = change.export().get();
                return exported(port.export(change.object(), export.excludeModel(),
                    export.filter(), permit));
            }
            String answer = change.action().equals(RESUME)
                ? port.resume(change.object(), permit)
                : port.deleteBlocked(change.object(), permit);
            return new Sent(ChangeOutcome.EXECUTED, answer, Optional.empty());
        } catch (ToolErrorException e) {
            return failed(change, e, e.error().code() + ": " + e.error().message(),
                e.error().excerpt());
        } catch (RuntimeException e) {
            LOG.error("{} {} on {} failed unexpectedly", TOOL, change.action(), node, e);
            return failed(change, e, ErrorCode.INTERNAL + ": " + change.action()
                + " failed unexpectedly (" + e.getClass().getSimpleName() + ")",
                Optional.empty());
        }
    }

    private static Sent exported(RuntimeExport export) {
        if (export.operationId().isEmpty()) {
            return new Sent(ChangeOutcome.UNKNOWN,
                EXPORT_UNCLEAR + " (INUBIT's answer names no readable operation id)"
                    + excerpt(export.unreadAnswer()),
                Optional.of(export.withoutAnswer()));
        }
        String answer = "INUBIT ran the export: operation id " + export.operationId().get()
            + ", host " + export.host().orElse("not named") + ", archive "
            + export.archivePath().orElse("path not named");
        return new Sent(ChangeOutcome.EXECUTED, answer, Optional.of(export));
    }

    /** For {@code UNKNOWN}, {@code inubitAnswer} follows the fixed text: that one is never cut. */
    private static Sent failed(Change change, RuntimeException failure, String error,
        Optional<String> inubitAnswer) {
        ChangeOutcome outcome = SendFailure.outcome(failure);
        if (outcome != ChangeOutcome.UNKNOWN) {
            return new Sent(outcome, error, Optional.empty());
        }
        String unclear = change.export().isPresent() ? EXPORT_UNCLEAR : CHANGE_UNCLEAR;
        Optional<RuntimeExport> unreported = change.export().map(export -> new RuntimeExport(
            Optional.empty(), Optional.empty(), change.object(), Optional.empty()));
        return new Sent(outcome, unclear + " (" + error + ")" + excerpt(inubitAnswer),
            unreported);
    }

    private static String excerpt(Optional<String> inubitAnswer) {
        return inubitAnswer.map(text -> " Excerpt: " + text).orElse("");
    }

    /**
     * The conditions as audited: if too long for one input, cut with a marker that names the
     * SHA-256 of the full value, so that nothing is lost without a trace (FR-023).
     */
    private static String auditedConditions(Object conditions) {
        String full = String.valueOf(conditions);
        if (full.length() <= ChangeAudit.MAX_AUDITED_INPUT) {
            return full;
        }
        String marker = " [cut, sha256 of the full value: " + sha256(full) + "]";
        return full.substring(0, ChangeAudit.MAX_AUDITED_INPUT - marker.length()) + marker;
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is part of every Java runtime", e);
        }
    }

    /** The blocked processes of an operation; none for an unknown id too (AS10). */
    private List<BlockedProcess> blockedProcesses(NodeId node, String operationId) {
        try {
            return gateways.runtimeTransfer(node).listBlocked(operationId);
        } catch (InubitRefusal noneBlocked) {
            // the port's only refusal of this read, for unknown ids too
            return List.of();
        }
    }

    /** All blocked processes; a failed read closes the audit record as {@code FAILED}. */
    private List<BlockedProcess> read(ChangeAudit.Call call, NodeId node, String operationId) {
        try {
            return blockedProcesses(node, operationId);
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

    // --- input validation (FR-020) -------------------------------------------------------------

    private static Change validate(Request request) {
        ActionSpec spec = switch (String.valueOf(request.action())) {
            case EXPORT -> EXPORT_SPEC;
            case RESUME -> RESUME_SPEC;
            case DELETE_BLOCKED -> DELETE_BLOCKED_SPEC;
            default -> throw invalid("The action is not one of " + EXPORT + ", " + RESUME + ", "
                + DELETE_BLOCKED);
        };
        Map<String, Object> fields = request.fields();
        Set<String> allowed = spec == EXPORT_SPEC ? Set.of(FILE_NAME, EXCLUDE_MODEL, CONDITIONS)
            : Set.of(OPERATION_ID);
        if (!allowed.containsAll(fields.keySet())) {
            throw invalid(spec.action() + " takes only "
                + String.join(", ", new TreeSet<>(allowed)) + " and reason");
        }
        Change change = spec == EXPORT_SPEC ? export(fields) : operation(spec, fields);
        if (request.reason() == null || !REASON.matcher(request.reason()).matches()) {
            throw invalid("reason must be 1 to 500 characters on one line");
        }
        return change;
    }

    private static Change export(Map<String, Object> fields) {
        if (!(fields.get(CONDITIONS) instanceof List<?> conditions) || conditions.isEmpty()) {
            throw invalid("An export needs at least one condition: without one it would block"
                + " every process of the server");
        }
        if (!(fields.get(EXCLUDE_MODEL) instanceof Boolean excludeModel)) {
            throw invalid("The export request is incomplete: excludeModel (true or false) must say"
                + " whether INUBIT is asked to leave out model data");
        }
        if (!(fields.get(FILE_NAME) instanceof String fileName)
            || !ARCHIVE_NAME.matcher(fileName).matches()) {
            throw invalid("fileName must be the name of a .zip archive, never a path: letters,"
                + " digits, '.', '_' and '-'");
        }
        ExportFilter filter = new ExportFilter(
            conditions.stream().map(RuntimeTransferService::condition).toList());
        return new Change(EXPORT_SPEC, fileName,
            Optional.of(new Export(excludeModel, filter)));
    }

    private static ExportCondition condition(Object value) {
        if (!(value instanceof Map<?, ?> condition)
            || !Set.of("column", "equals", "in").containsAll(condition.keySet())) {
            throw invalid("A condition has a column and either equals or in");
        }
        Object in = condition.get("in");
        if (in != null && !(in instanceof List<?>)) {
            throw invalid("in must be a list of values");
        }
        // what is no string becomes "", which ExportCondition rejects
        return new ExportCondition(text(condition.get("column")),
            Optional.ofNullable(condition.get("equals")).map(RuntimeTransferService::text),
            Optional.ofNullable((List<?>) in)
                .map(values -> values.stream().map(RuntimeTransferService::text).toList()));
    }

    private static String text(Object value) {
        return value instanceof String text ? text : "";
    }

    private static Change operation(ActionSpec spec, Map<String, Object> fields) {
        if (!(fields.get(OPERATION_ID) instanceof String operationId)
            || !isOperationId(operationId)) {
            throw invalidOperationId();
        }
        return new Change(spec, operationId, Optional.empty());
    }

    private static boolean isOperationId(String operationId) {
        return UUID_PATTERN.matcher(operationId).matches();
    }

    private static ToolErrorException invalidOperationId() {
        return invalid("operationId must be the UUID of a run-time data export or import");
    }

    private static ToolErrorException invalid(String message) {
        return new ToolErrorException(ToolError.of(ErrorCode.INVALID_INPUT,
            message + "; nothing was changed",
            "The input does not match the transfer_runtime_data action",
            "Correct the input and call transfer_runtime_data again"));
    }

    // --- helpers ------------------------------------------------------------------------------

    /**
     * Audits {@code e} as {@code REFUSED} and returns it unchanged (a
     * {@link ChangeChallenges.Conflict} keeps its preview), or {@code INTERNAL} if the record
     * could not be written.
     */
    private static ToolErrorException refuse(ChangeAudit.Call call, AuditRecord.Step step,
        ToolErrorException e) {
        ToolErrorException refusal = call.refused(step, e.error());
        return refusal.error() == e.error() ? e : refusal;
    }

    private static CoverageKey cli(String entry) {
        return new CoverageKey(Channel.CLI, entry);
    }

    /** A change that sends {@code entry} and reads the blocked processes. */
    private static ActionSpec change(String action, String entry) {
        Set<CoverageKey> entries = Set.of(cli(entry), cli("process listBlocked"));
        return change(action, entries, input -> entries);
    }

    private static ActionSpec change(String action, Set<CoverageKey> entries,
        Function<Map<String, Object>, Set<CoverageKey>> variant) {
        return new ActionSpec(TOOL, action, Capability.RUNTIME_TRANSFER,
            ActionSpec.Area.RUNTIME_DATA, ActionSpec.Kind.CHANGE, entries, variant, Set.of(), true,
            Optional.empty(), ActionSpec.RestartNotice.NONE);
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
