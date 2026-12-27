package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.GatewayFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The admission of a run-time data read of feature 022 (research D-12, FR-016a), before anything
 * is read from INUBIT. In this order:
 *
 * <ol>
 *   <li>the node must be one configured server: a group id is {@code INVALID_INPUT}, an unknown
 *       id {@code TARGET_UNKNOWN};
 *   <li>the group's {@code administration.runtimeData} opt-in is required
 *       ({@code NOT_CONFIGURED});
 *   <li>{@link VersionGate#admitCall} with the entries of the action
 *       ({@code UNSUPPORTED_VERSION});
 *   <li>a usable StartCLI client and credentials ({@code CLI_UNAVAILABLE},
 *       {@code AUTH_FAILED}).
 * </ol>
 *
 * <p>There are no write checks: a read needs neither the write enablement nor the production
 * opt-in. Every refusal is audited as {@code REFUSED} on the {@link ChangeAudit.Call} of the read.
 */
public final class RuntimeReadGuard {

    private static final Logger LOG = LoggerFactory.getLogger(RuntimeReadGuard.class);

    private final TargetResolver targets;
    private final Function<NodeId, Optional<String>> accounts;
    private final BiPredicate<NodeId, ActionSpec.Area> administration;
    private final GatewayFactory gateways;
    private final VersionGate gate;

    /** The server a read is admitted on, with the version gate's warnings and notes. */
    public record Admission(NodeId node, List<String> warnings) {
        public Admission {
            Objects.requireNonNull(node, "node");
            warnings = List.copyOf(warnings);
        }
    }

    /**
     * @param accounts       the INUBIT username of each configured server, for the audit
     * @param administration whether the group of a server has opted in to an area
     *                       ({@code administration.<area>})
     */
    public RuntimeReadGuard(TargetResolver targets, Function<NodeId, Optional<String>> accounts,
        BiPredicate<NodeId, ActionSpec.Area> administration, GatewayFactory gateways,
        VersionGate gate) {
        this.targets = Objects.requireNonNull(targets, "targets");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.administration = Objects.requireNonNull(administration, "administration");
        this.gateways = Objects.requireNonNull(gateways, "gateways");
        this.gate = Objects.requireNonNull(gate, "gate");
    }

    /**
     * Admits the read of {@code spec} on the server {@code node}.
     *
     * @param call the audit of this read, which records a refusal
     * @throws ToolErrorException {@code INVALID_INPUT}, {@code TARGET_UNKNOWN},
     *     {@code NOT_CONFIGURED}, {@code UNSUPPORTED_VERSION}, {@code CLI_UNAVAILABLE} or
     *     {@code AUTH_FAILED}, audited as {@code REFUSED}; {@code INTERNAL} if that audit record
     *     could not be written
     */
    public Admission admit(ChangeAudit.Call call, String node, ActionSpec spec) {
        try {
            NodeId id = targets.resolveSingleServer(node);
            call.account(accounts.apply(id));
            if (!administration.test(id, ActionSpec.Area.RUNTIME_DATA)) {
                throw notConfigured(spec.tool(), id);
            }
            VersionGate.Admission admission = gate.admitCall(spec.tool(), id, spec,
                spec.callEntries());
            gateways.processControl(id).checkAvailable();
            List<String> warnings = new ArrayList<>(admission.warnings());
            warnings.addAll(admission.notes());
            return new Admission(id, warnings);
        } catch (ToolErrorException e) {
            ToolErrorException refusal = call.refused(AuditRecord.Step.EXECUTE, e.error());
            LOG.info("{} {}: REFUSED ({}, audit id {})", spec.tool(), spec.action(),
                e.error().code(), call.auditId());
            throw refusal;
        }
    }

    private ToolErrorException notConfigured(String tool, NodeId id) {
        Terminology terms = targets.terms();
        String group = terms.render("{group} ") + id.group();
        return new ToolErrorException(ToolError.of(ErrorCode.NOT_CONFIGURED,
            tool + " is not enabled for " + group + ": administration.runtimeData is not set;"
                + " nothing was read",
            terms.render("Run-time data is not accessible unless the {group} opts in"),
            "Set administration.runtimeData: true on " + group + " in the configuration file and"
                + " restart the MCP client").withNode(id));
    }
}
