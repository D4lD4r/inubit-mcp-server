package de.dadecker.inubit.mcp.config;

import de.dadecker.inubit.mcp.application.nodetools.LeaseScheduler;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.CliClientOptions;
import de.dadecker.inubit.mcp.domain.model.ClientVersion;
import de.dadecker.inubit.mcp.domain.model.GroupId;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.MajorMinor;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.NodeVersionState;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.DevelopmentPolicy;
import de.dadecker.inubit.mcp.domain.model.E2ePolicy;
import de.dadecker.inubit.mcp.domain.model.StageChain;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.node.Lease;
import de.dadecker.inubit.mcp.domain.port.LeaseView;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Text printed by {@code --check-config}: the profile, its terminology, credential store entry
 * scheme, audit directory and workspace ({@code ok}, {@code created} or the problem), then per
 * group the nodes with their id, the effective write flag, the development and end-to-end test
 * settings (feature 004, once any node configures them; with the SOAP base address but never
 * its user information), CLI
 * availability, the {@code deploy} line of a node whose group receives deployments (feature 005)
 * and where each credential comes from, then all warnings and errors. Feature 005 adds a
 * {@code Chains:} block (one line per stage chain and the exclusions of each target) before the
 * groups. Feature 009 (FR-011a, research D-13) adds the {@code versionLine} setting and, for a
 * node whose StartCLI client was probed, the client version with its declared range and its
 * comparison with a concrete pin. Feature 010 (research R-12) adds the secret source to the node
 * lines; an AWS node shows its region, AWS profile and parameter names with the outcome of
 * {@link ParameterCheck}. Feature 011 (research R-13): every node line shows
 * {@code secrets: credentialStore (<store>)} or {@code secrets: awsParameterStore (…)}; a
 * credential store node shows per kind the entry found (or both names) with the outcome of
 * {@link EntryCheck}, and the {@code Credential store entries:} line names the scheme once some
 * node reads entries under the profile prefix. Feature 012 (FR-014, research D-13) follows the
 * setting of a node pinned to a CLI-only version (6.1) with
 * {@code (INUBIT 6.1, StartCLI only; available: …; refused: …)} and (FR-012a, research D-8)
 * shows the client options of such a node inside its client part.
 * Feature 015 (research R-15): every group line ends with {@code archives: allowed},
 * {@code archives: refused (no archives.productionOptIn)} or
 * {@code archives: allowed (archives.productionOptIn)}. Feature 020 (FR-017): once some group
 * has {@code unsupported.queueEntryRead: true}, every group line ends with
 * {@code , queueEntryRead: off} or {@code , queueEntryRead: enabled (unsupported)}; feature 021
 * (FR-016) likewise appends {@code , serverLogRead: …} once some group has
 * {@code unsupported.serverLogRead: true}; feature 024 (FR-003, research D-5) then appends
 * {@code nodeStatusRead}, {@code ioLogRead}, {@code nodeConfigRead} and {@code logLevelWrite} the
 * same way, each only once some group sets it; and (FR-045, research D-23) a
 * {@code Temporary log levels:} section with one line per open lease of the lease store, which is
 * only read.
 * Feature 022 (research D-9): each group line is followed by {@code administration: <areas>}, or
 * {@code administration: none}. Once {@code uploads.folders} names a folder, an {@code Uploads:}
 * line before the chains and groups shows the folders and size limits.
 * Groups and nodes are named with the profile's display names (FR-007). Values and URLs are never
 * printed.
 */
public final class ConfigSummary {

    private static final String MISSING = "(missing)";

    private final Predicate<Path> exists;
    private final boolean windows;
    private final CapabilityMatrix matrix;

    public ConfigSummary(Predicate<Path> exists, boolean windows) {
        this(exists, windows, CapabilityMatrix.production());
    }

    /** With a matrix other than {@link CapabilityMatrix#production()} (tests). */
    ConfigSummary(Predicate<Path> exists, boolean windows, CapabilityMatrix matrix) {
        this.exists = exists;
        this.windows = windows;
        this.matrix = matrix;
    }

    /**
     * @param clients the StartCLI client of each node whose probe succeeded (feature 009); a
     *                failed probe is among the warnings of {@code report}
     * @param options the StartCLI client options of each node pinned to a CLI-only version
     *                (feature 012); shown only for a node in {@code clients}
     * @param parameters the Parameter Store check of the AWS nodes (feature 010); its findings
     *                are among those of {@code report}
     * @param entries the credential store check (feature 011); its findings are among those of
     *                {@code report}
     */
    public String render(LoadedConfig loaded, ValidationReport report,
        Map<NodeId, ClientVersion> clients, Map<NodeId, CliClientOptions> options,
        ParameterCheck.Result parameters, EntryCheck.Result entries) {
        return render(loaded, report, clients, options, parameters, entries, List.of());
    }

    /**
     * @param checked one entry per distinct StartCLI client (feature 017, T025), each shown as
     *                {@link CheckedClient#line()} after the node lines
     */
    public String render(LoadedConfig loaded, ValidationReport report,
        Map<NodeId, ClientVersion> clients, Map<NodeId, CliClientOptions> options,
        ParameterCheck.Result parameters, EntryCheck.Result entries,
        List<CheckedClient> checked) {
        return render(loaded, report, clients, options, parameters, entries, checked,
            Optional.empty(), List.of(), List.of());
    }

    /**
     * @param knowledge shown as the {@code Knowledge:} line after the workspace (feature 019,
     *                  T011); the launcher always gives it
     */
    public String render(LoadedConfig loaded, ValidationReport report,
        Map<NodeId, ClientVersion> clients, Map<NodeId, CliClientOptions> options,
        ParameterCheck.Result parameters, EntryCheck.Result entries,
        List<CheckedClient> checked, KnowledgeStatus knowledge) {
        return render(loaded, report, clients, options, parameters, entries, checked,
            Optional.of(knowledge), List.of(), List.of());
    }

    /**
     * @param leases    the lease store of the profile (feature 024, FR-045, research D-23), read
     *                  once: a section {@code Temporary log levels:} after the node lines with one
     *                  line per open lease, or a warning if it cannot be read
     * @param leaseFile the store's file, named in that warning
     */
    public String render(LoadedConfig loaded, ValidationReport report,
        Map<NodeId, ClientVersion> clients, Map<NodeId, CliClientOptions> options,
        ParameterCheck.Result parameters, EntryCheck.Result entries,
        List<CheckedClient> checked, KnowledgeStatus knowledge, LeaseView leases,
        Path leaseFile) {
        return switch (leases.leases()) {
            case LeaseView.Snapshot.Leases stored -> render(loaded, report, clients, options,
                parameters, entries, checked, Optional.of(knowledge),
                leaseLines(stored.leases(), loaded.config()), List.of());
            case LeaseView.Snapshot.Unreadable unreadable -> render(loaded, report, clients,
                options, parameters, entries, checked, Optional.of(knowledge), List.of(),
                List.of("The temporary log level leases in " + leaseFile + " cannot be read ("
                    + unreadable.reason() + "); setting a temporary log level and forgetting a"
                    + " lease are refused until the file is fixed or moved;"
                    + " reset_temporary_log_level with node still resets the node"));
        };
    }

    private String render(LoadedConfig loaded, ValidationReport report,
        Map<NodeId, ClientVersion> clients, Map<NodeId, CliClientOptions> options,
        ParameterCheck.Result parameters, EntryCheck.Result entries,
        List<CheckedClient> checked, Optional<KnowledgeStatus> knowledge,
        List<String> leaseLines, List<String> leaseWarnings) {
        ProfileConfig config = loaded.config();
        Terminology terms = config.terminology().effectiveOrDefault();
        StringBuilder out = new StringBuilder();
        out.append("Configuration: ").append(loaded.source()).append('\n');
        out.append("Profile: ").append(config.profile().name().isEmpty() ? MISSING
            : config.profile().name());
        config.profile().description()
            .ifPresent(description -> out.append(" (").append(description).append(')'));
        out.append('\n');
        out.append("Terminology: ").append(terms.groupSingular()).append('/')
            .append(terms.groupPlural()).append(", ").append(terms.nodeSingular()).append('/')
            .append(terms.nodePlural()).append('\n');
        // 002 US2: what keeps this profile apart from others running side by side; feature 011:
        // once some node reads credential store entries under the profile prefix
        Map<NodeId, SecretPlan> plans = config.secretPlans();
        if (plans.isEmpty() || plans.values().stream().anyMatch(plan -> plan.entries()
            .filter(names -> names.prefix().equals(config.credentialPrefix())).isPresent())) {
            out.append("Credential store entries: service ").append(CredentialStore.SERVICE)
                .append(", account ").append(config.credentialPrefix()).append('_')
                .append(ConfigValidator.variablePart(terms)).append("_<KIND> (")
                .append(storeName(entries.store())).append(")\n");
        }
        out.append("Audit directory: ").append(config.auditDirectory()).append('\n');
        // feature 003 (FR-004): ok, created just now, or why it cannot be used
        out.append("Workspace: ").append(config.workspace()).append(" (")
            .append(report.workspace().map(result -> switch (result) {
                case WorkspaceDirectory.Usable usable -> usable.created() ? "created" : "ok";
                case WorkspaceDirectory.Unusable unusable -> unusable.problem();
            }).orElse("not usable: see the errors")).append(")\n");
        knowledge.ifPresent(status -> out.append(status.line()).append('\n'));
        // feature 022: shown once the profile names an upload folder
        if (!config.uploads().folders().isEmpty()) {
            out.append("Uploads: ").append(uploads(config.uploads())).append('\n');
        }
        // feature 004: shown once a node is a development stage or allows end-to-end tests
        boolean development = config.resolvableNodes().stream().map(
            EffectiveNodeConfig::developmentPolicy).anyMatch(policy -> policy.enabled()
                || policy.e2eTests() != E2ePolicy.FORBIDDEN);
        // feature 005: the stage chain, once any group has deploy
        Map<String, DeployConfig> deploys = new LinkedHashMap<>();
        config.groups().forEach(group -> group.deploy()
            .ifPresent(deploy -> deploys.putIfAbsent(group.name(), deploy)));
        appendChains(out, config, deploys);
        // feature 020 (FR-017): the state is shown once some group of the profile opts in, even
        // one without a resolvable node
        boolean queueEntryRead = config.groups().stream().anyMatch(g -> g.unsupported()
            .queueEntryRead().orElse(Defaults.BUILTIN_QUEUE_ENTRY_READ));
        // feature 021 (FR-016, D-17): the same for serverLogRead, after the queueEntryRead state
        boolean serverLogRead = config.groups().stream().anyMatch(g -> g.unsupported()
            .serverLogRead().orElse(Defaults.BUILTIN_SERVER_LOG_READ));
        // feature 024 (FR-003, D-5): the node-tool opt-ins likewise, in this order after them
        boolean nodeStatusRead = config.groups().stream().anyMatch(g -> g.unsupported()
            .nodeStatusRead().orElse(Defaults.BUILTIN_NODE_STATUS_READ));
        boolean ioLogRead = config.groups().stream().anyMatch(g -> g.unsupported()
            .ioLogRead().orElse(Defaults.BUILTIN_IO_LOG_READ));
        boolean nodeConfigRead = config.groups().stream().anyMatch(g -> g.unsupported()
            .nodeConfigRead().orElse(Defaults.BUILTIN_NODE_CONFIG_READ));
        boolean logLevelWrite = config.groups().stream().anyMatch(g -> g.unsupported()
            .logLevelWrite().orElse(Defaults.BUILTIN_LOG_LEVEL_WRITE));
        GroupId group = null;
        for (EffectiveNodeConfig server : config.resolvableNodes()) {
            if (!server.id().group().equals(group)) {
                group = server.id().group();
                out.append(terms.render("{Group} ")).append(group)
                    .append(server.production() ? " (production)" : "").append(": archives: ")
                    .append(archives(server))
                    .append(queueEntryRead ? queueEntryRead(server) : "")
                    .append(serverLogRead ? serverLogRead(server) : "")
                    .append(nodeStatusRead ? optIn("nodeStatusRead", server.nodeStatusRead()) : "")
                    .append(ioLogRead ? optIn("ioLogRead", server.ioLogRead()) : "")
                    .append(nodeConfigRead ? optIn("nodeConfigRead", server.nodeConfigRead()) : "")
                    .append(logLevelWrite ? optIn("logLevelWrite", server.logLevelWrite()) : "")
                    .append('\n')
                    .append("  administration: ")
                    .append(names(server.administration().enabledKeys()))
                    .append('\n');
            }
            out.append("  ").append(terms.render("{Node} ")).append(server.id()).append(": ")
                .append(writeFlag(server))
                .append(development ? ", " + development(server) : "")
                .append(", cli: ").append(cliAvailable(server) ? "available" : "unavailable")
                .append(clientChoice(server, terms))
                .append(", inubit: ").append(server.versionLine().text())
                .append(cliOnly(server));
            Optional.ofNullable(clients.get(server.id()))
                .ifPresent(client -> out.append(client(server.versionLine(), client,
                    Optional.ofNullable(options.get(server.id())))));
            Optional.ofNullable(deploys.get(server.id().group().value())).ifPresent(deploy ->
                out.append(", deploy: from ").append(deploy.from().strip()).append(" (")
                    .append(deploy.mode()).append(')'));
            // feature 011 (research R-13): the source of every node
            if (server.secretPlan().aws()) {
                out.append(", secrets: awsParameterStore");
                appendParameters(out, server.secretPlan(), parameters);
            } else {
                out.append(", secrets: credentialStore (").append(storeName(entries.store()))
                    .append(')');
                appendEntries(out, server, entries);
            }
            out.append('\n');
        }
        checked.forEach(client -> out.append(client.line()).append('\n'));
        if (!leaseLines.isEmpty()) {
            out.append("Temporary log levels:\n");
            leaseLines.forEach(line -> out.append("  ").append(line).append('\n'));
        }
        appendList(out, "Warnings:", Stream.concat(report.warnings().stream(),
            leaseWarnings.stream()).toList());
        appendList(out, "Errors:", report.errors());
        out.append(report.hasErrors()
            ? "Result: FAILED (" + report.errors().size() + " error(s))"
            : "Result: OK").append('\n');
        return out.toString();
    }

    /** Feature 022 (research D-9): the upload folders and the limit of each file type. */
    private static String uploads(UploadsConfig uploads) {
        UploadsConfig.MaxBytes limits = uploads.maxBytes();
        return uploads.folders().stream().map(Path::toString).collect(Collectors.joining(", "))
            + " (maxBytes: license " + UploadsConfig.ByteSize.text(limits.license())
            + ", keystore " + UploadsConfig.ByteSize.text(limits.keystore())
            + ", userImport " + UploadsConfig.ByteSize.text(limits.userImport())
            + ", ediRules " + UploadsConfig.ByteSize.text(limits.ediRules())
            + ", metadataImport " + UploadsConfig.ByteSize.text(limits.metadataImport())
            + ", isConnectorInput " + UploadsConfig.ByteSize.text(limits.isConnectorInput())
            + ", library " + UploadsConfig.ByteSize.text(limits.library()) + ")";
    }

    /**
     * One line per open lease (FR-045, contracts/configuration-delta.md); a lease of a server not
     * in {@code config} names the day it is forgotten ({@link LeaseScheduler#forgetDate}).
     */
    private static List<String> leaseLines(List<Lease> leases, ProfileConfig config) {
        Set<NodeId> configured = config.resolvableNodes().stream().map(EffectiveNodeConfig::id)
            .collect(Collectors.toSet());
        return leases.stream().filter(lease -> lease.state().open())
            .map(lease -> lease.server() + " (INUBIT node " + lease.inubitNode() + "): "
                + lease.loggers().size() + " logger(s), until " + lease.expiresAt() + ", "
                + lease.state() + (configured.contains(lease.server()) ? ""
                    : " (server no longer configured; forgotten automatically on "
                        + LeaseScheduler.forgetDate(lease) + ")"))
            .toList();
    }

    /**
     * Feature 017 (FR-015): {@code , client: <dir> (<source>), address: <kind>} for the version
     * the node's {@code versionLine} gives; for {@code AUTO} the version-less choice followed by
     * {@code ; chosen at runtime by the detected version}. Empty for a node whose client does
     * not depend on its version, which keeps its 0.8.0 line (FR-009).
     */
    private static String clientChoice(EffectiveNodeConfig server, Terminology terms) {
        if (!server.choosesCliByVersion()) {
            return "";
        }
        CliChoice choice = server.cliForSetting();
        String source = switch (choice.source()) {
            case NODE -> terms.render("{node} cli.home");
            case GROUP -> terms.render("{group} cli.home");
            case VERSION_ENTRY -> "cliClients \"" + choice.entry().orElseThrow().text() + "\"";
            case DEFAULTS -> "defaults.cliHome";
            case NONE -> "";
        };
        String client = choice.cli().home().map(home -> home + " (" + source + ")")
            .orElse("none");
        String address = switch (choice.address()) {
            case SERVLET_PATH -> "servlet path";
            case BASE_URL -> "base URL";
            case CONFIGURED -> "configured";
        };
        return ", client: " + client + ", address: " + address
            + (server.versionLine() instanceof VersionSetting.Auto
                ? "; chosen at runtime by the detected version" : "");
    }

    /**
     * Feature 011: {@code , username ← <entry> <status>, password ← …} and the optional kinds
     * that are present; an entry that was not found shows both names ({@code <node> | <group>}).
     * A required kind without an outcome (the check did not run for the node) is
     * {@code not checked}, so that no line lacks an outcome.
     */
    private static void appendEntries(StringBuilder out, EffectiveNodeConfig server,
        EntryCheck.Result entries) {
        CredentialNames names = server.credentialNames();
        for (String key : EntryCheck.KEYS) {
            Optional<EntryCheck.Line> line = entries.line(server.id(), key);
            boolean required = key.equals("username") || key.equals("password");
            if (line.isPresent()) {
                out.append(", ").append(key).append(" ← ").append(line.get().shown()).append(' ')
                    .append(line.get().status().text());
            } else if (required) {
                String kind = key.equals("username") ? CredentialNames.USERNAME
                    : CredentialNames.PASSWORD;
                out.append(", ").append(key).append(" ← ").append(names.nodeName(kind))
                    .append(" | ").append(names.groupName(kind)).append(' ')
                    .append(EntryCheck.Status.NOT_CHECKED.text());
            }
        }
    }

    /** The store in a node line; a system without a supported store says so. */
    private static String storeName(StoreKind kind) {
        return kind == StoreKind.NONE ? "none on this system" : kind.displayName();
    }

    /**
     * Feature 010: {@code (<region>[, profile <p>]), username ← <name> <status>, password ← …}
     * and the optional names that are configured; a missing required name is
     * {@code (missing)}.
     */
    private static void appendParameters(StringBuilder out, SecretPlan plan,
        ParameterCheck.Result parameters) {
        SecretSourceConfig.AwsParameterStore source =
            (SecretSourceConfig.AwsParameterStore) plan.source();
        out.append(" (").append(ParameterCheck.where(
            new StoreLocation(source.region(), source.awsProfile()))).append(')');
        for (String key : ParameterCheck.KEYS) {
            Optional<String> name = ParameterCheck.name(plan.names().orElseThrow(), key);
            boolean required = key.equals("username") || key.equals("password");
            if (name.isPresent() || required) {
                out.append(", ").append(key).append(" ← ").append(name.orElse(MISSING));
                parameters.status(plan.node(), key)
                    .ifPresent(status -> out.append(' ').append(status.text()));
            }
        }
    }

    /**
     * Feature 005 (research D-2): {@code Chains:} with one line per chain and, per target with
     * exclusions, {@code <group> excludes: <key> <pattern>, …}. A chain that cannot be derived
     * (an invalid {@code deploy} record or a cycle, reported among the errors) is not drawn.
     */
    private static void appendChains(StringBuilder out, ProfileConfig config,
        Map<String, DeployConfig> deploys) {
        if (deploys.isEmpty()) {
            return;
        }
        StageChain chain;
        try {
            chain = config.stageChain();
        } catch (IllegalArgumentException e) {
            out.append("Chains: not shown, see the errors\n");
            return;
        }
        out.append("Chains:\n");
        chain.render().forEach(line -> out.append("  ").append(line).append('\n'));
        chain.targets().forEach((target, link) -> {
            if (!link.exclude().isEmpty()) {
                out.append("  ").append(target).append(" excludes: ").append(String.join(", ",
                    link.exclude().stream().map(StageChain.Exclusion::toString).toList()))
                    .append('\n');
            }
        });
    }

    /**
     * Feature 009 (FR-011a): {@code , client: <version> (<from>–<to>)} (without range if the
     * client declares none), then {@code , client vs pin: match | mismatch | not comparable}
     * for a concrete pin, followed by {@code , pin outside client range} if the client's range
     * excludes the pin (FR-011), else {@code , server version: determined at runtime}. Feature
     * 012 (FR-012a): with client options, {@code ; options: [no ]trust-store option, [no
     * ]host-name option} closes the parentheses ({@code (options: …)} without range). Feature
     * 025 (FR-010a, research D-9): {@code ; not used until a <major.minor> capability is
     * verified} follows for a setting whose version has no verified capability yet (7.4).
     */
    private String client(VersionSetting setting, ClientVersion client,
        Optional<CliClientOptions> options) {
        List<String> details = new ArrayList<>();
        client.supportedFrom().ifPresent(from -> details.add(from.raw() + "–"
            + client.supportedTo().orElseThrow().raw()));
        options.ifPresent(read -> details.add("options: "
            + (read.trustStoreFilePath() ? "" : "no ") + "trust-store option, "
            + (read.disableHostNameVerification() ? "" : "no ") + "host-name option"));
        String range = details.isEmpty() ? "" : " (" + String.join("; ", details) + ")";
        String server = setting instanceof VersionSetting.Pinned pinned
            ? "client vs pin: " + switch (matrix.comparePatch(client,
                    Optional.of(pinned.version()))) {
                case MATCH -> "match";
                case MISMATCH -> "mismatch";
                case NOT_COMPARABLE -> "not comparable";
            } + (client.compatibleWith(Optional.of(pinned.version()))
                == ClientVersion.Compatibility.INCOMPATIBLE ? ", pin outside client range" : "")
            : "server version: determined at runtime";
        Optional<InubitVersion> version = NodeVersionState.initial(setting).effectiveVersion();
        String notUsed = matrix.allNotYetVerified(version) ? "; not used until a "
            + MajorMinor.of(version.orElseThrow()).text() + " capability is verified" : "";
        return ", client: " + client.version().raw() + range + ", " + server + notUsed;
    }

    /**
     * Feature 012 (FR-014, research D-13): {@code  (INUBIT 6.1, StartCLI only; available: <names>
     * | none; refused: <names> | none)} for a setting pinned to a CLI-only version, else empty.
     * Judged on the pin as the version gate and {@code list_nodes} do: on a CLI-only version a
     * capability runs only if the matrix declares it {@code SUPPORTED} or, for a read,
     * {@code UNVERIFIED} (feature 025, FR-030, FR-036). Reading Queue Manager
     * entries is listed only for a group with {@code unsupported.queueEntryRead} (feature 020),
     * downloading the web service log only for one with {@code unsupported.serverLogRead}
     * (feature 021), each node tool only for one with its own opt-in (feature 024, research D-5).
     */
    private String cliOnly(EffectiveNodeConfig server) {
        Optional<InubitVersion> pin =
            NodeVersionState.initial(server.versionLine()).effectiveVersion();
        if (!matrix.isCliOnly(pin)) {
            return "";
        }
        List<String> available = new ArrayList<>();
        List<String> refused = new ArrayList<>();
        for (Capability capability : Capability.values()) {
            if (!optedIn(server, capability)) {
                continue;
            }
            // UNVERIFIED is declared for reads only (CapabilityMatrix)
            SupportState state = matrix.state(pin, capability);
            (state == SupportState.SUPPORTED || state == SupportState.UNVERIFIED
                ? available : refused).add(capability.label());
        }
        InubitVersion version = pin.orElseThrow();
        return " (INUBIT " + version.major() + "." + version.minor() + ", StartCLI only;"
            + " available: " + names(available) + "; refused: " + names(refused) + ")";
    }

    /** Whether the group of {@code server} has the opt-in a capability needs, if any. */
    private static boolean optedIn(EffectiveNodeConfig server, Capability capability) {
        return switch (capability) {
            case QUEUE_ENTRY_READ -> server.queueEntryRead();
            case WEBSERVICE_LOG_READ -> server.serverLogRead();
            case CLUSTER_NODES_READ -> server.nodeStatusRead();
            case IO_LOG_READ -> server.ioLogRead();
            case NODE_CONFIG_READ -> server.nodeConfigRead();
            case LOG_LEVEL_WRITE -> server.logLevelWrite();
            case RUNTIME_TRANSFER -> server.administration().runtimeData();
            case MONITORING, PROCESS_DIAGNOSIS, LOG_DIAGNOSIS, INVENTORY, PARTNER_MANAGEMENT,
                WORKSPACE_EXPORT, DEVELOPMENT_WRITE, DEPLOYMENT, E2E_TEST, PROCESS_CONTROL,
                TRACE_LOG_READ, SERVER_SETTINGS, USER_DIRECTORY, MODEL_DETAILS,
                SERVER_OPERATION, TAG_ADMINISTRATION, MODULE_MANAGEMENT -> true;
        };
    }

    private static String names(List<String> names) {
        return names.isEmpty() ? "none" : String.join(", ", names);
    }

    /** CLI home configured and {@code startcli} found (data-model.md → NodeSummary). */
    boolean cliAvailable(EffectiveNodeConfig server) {
        return server.cliAvailable(exists, windows);
    }

    /**
     * Feature 004 (FR-005): {@code development: on (confirmation …) | off, e2e: FREE (<url>) |
     * CONFIRM (<url>) | FORBIDDEN}; the URL without user information. Feature 008: a development
     * node adds {@code repository: write | read-only} (the effective switch) after its
     * confirmation.
     */
    private static String development(EffectiveNodeConfig server) {
        DevelopmentPolicy policy = server.developmentPolicy();
        String development = policy.enabled() ? "development: on (confirmation "
            + policy.confirmation() + "), repository: "
            + (policy.repositoryWrite() ? "write" : "read-only") : "development: off";
        String e2e = "e2e: " + policy.e2eTests() + (policy.e2eTests() == E2ePolicy.FORBIDDEN
            ? "" : policy.soapBaseUrl().map(url -> " (" + withoutUserInfo(url) + ")")
                .orElse(""));
        return development + ", " + e2e;
    }

    private static String withoutUserInfo(URI url) {
        try {
            return new URI(url.getScheme(), null, url.getHost(), url.getPort(), url.getPath(),
                null, null).toString();
        } catch (URISyntaxException e) {
            return url.getScheme() + "://" + url.getHost();
        }
    }

    /**
     * Feature 015 (research R-15): whether {@code export_archives} may run on the group;
     * {@code archives.productionOptIn} is a group setting, so any node of the group tells.
     */
    private static String archives(EffectiveNodeConfig server) {
        if (!server.production()) {
            return "allowed";
        }
        return server.archivesProductionOptIn() ? "allowed (archives.productionOptIn)"
            : "refused (no archives.productionOptIn)";
    }

    /** Feature 020 (FR-017): a group setting, so any node of the group tells. */
    private static String queueEntryRead(EffectiveNodeConfig server) {
        return server.queueEntryRead() ? ", queueEntryRead: enabled (unsupported)"
            : ", queueEntryRead: off";
    }

    /** Feature 021 (FR-016): a group setting, so any node of the group tells. */
    private static String serverLogRead(EffectiveNodeConfig server) {
        return server.serverLogRead() ? ", serverLogRead: enabled (unsupported)"
            : ", serverLogRead: off";
    }

    /** Feature 024 (FR-003): the state of a group's node-tool opt-in {@code key}. */
    private static String optIn(String key, boolean enabled) {
        return ", " + key + (enabled ? ": enabled (unsupported)" : ": off");
    }

    private static String writeFlag(EffectiveNodeConfig server) {
        if (server.effectiveWriteEnabled()) {
            return "write enabled (confirmation " + server.write().confirmation() + ")";
        }
        if (server.write().enabled() && server.production()) {
            return "read-only (production, no productionOptIn)";
        }
        return "read-only";
    }

    private static void appendList(StringBuilder out, String title, List<String> lines) {
        if (!lines.isEmpty()) {
            out.append(title).append('\n');
            lines.forEach(line -> out.append("  - ").append(line).append('\n'));
        }
    }
}
