package de.dadecker.inubit.mcp.application;

import static de.dadecker.inubit.mcp.adapter.TestNodeConfig.storeLabels;
import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;

import de.dadecker.inubit.mcp.adapter.CredentialGuard;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliExportRunner;
import de.dadecker.inubit.mcp.adapter.cli.CliImportRunner;
import de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifier;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.CliTagRunner;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.v81.V81ArtifactAdapter;
import de.dadecker.inubit.mcp.adapter.cli.v81.V81ImportAdapter;
import de.dadecker.inubit.mcp.adapter.cli.v81.V81TagAdapter;
import de.dadecker.inubit.mcp.adapter.git.GitCli;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ConnectorFlags;
import de.dadecker.inubit.mcp.domain.model.InventoryItem;
import de.dadecker.inubit.mcp.domain.model.InventoryKind;
import de.dadecker.inubit.mcp.domain.model.ModuleRef;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.port.ArtifactPort;
import de.dadecker.inubit.mcp.domain.port.ImportPort;
import de.dadecker.inubit.mcp.domain.port.InventoryPort;
import de.dadecker.inubit.mcp.domain.port.TagPort;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

/**
 * Test support of the deployment tests (feature 005, research D-16, tasks T010, stage 2
 * review #7): one {@link FakeServer} per node — the source nodes {@code dev/node1} and
 * {@code dev/node2}, the chained targets {@code int/node1}…{@code int/node3} and the package-only
 * {@code prod/node1} — each behind the real 8.1 adapters on its own
 * {@link ScriptedProcessLauncher}, so that every StartCLI call is scripted per node and a call on
 * a node that should not be written fails the test; plus a fake REST inventory per node (diagram
 * list with diagram groups, module list, the modules of each workflow), a real git workspace,
 * real backups, a recording audit and a {@link MutableClock}.
 *
 * <p>By default every server holds diagram group {@code GRP-01} of owner {@code jdoe}
 * ({@code grp-a.zip} without edit mode); on the source nodes {@code Module-0005} imports the
 * repository file {@link #RELEASE_XSL} (version {@code 1.0}, {@link #RELEASE_XSL_V1}), which the
 * targets do not have. {@link #DeployHarness(Path, boolean) With empty targets} the targets have
 * no artifact at all. {@link #DeployHarness(Path, java.util.function.Function) Any servers} can
 * be given, e.g. {@link FakeServer#synthetic} for SC-007.
 */
public final class DeployHarness {

    public static final NodeId SOURCE = NodeId.parse("dev/node1");
    public static final NodeId SOURCE2 = NodeId.parse("dev/node2");
    /** The nodes of the source group {@code dev}, in configuration order. */
    public static final List<NodeId> SOURCES = List.of(NodeId.parse("dev/node1"),
        NodeId.parse("dev/node2"));
    public static final NodeId INT1 = NodeId.parse("int/node1");
    public static final NodeId INT2 = NodeId.parse("int/node2");
    public static final NodeId INT3 = NodeId.parse("int/node3");
    public static final NodeId PROD = NodeId.parse("prod/node1");
    /** The nodes of the chained target group {@code int}, in configuration order. */
    public static final List<NodeId> TARGETS = List.of(INT1, INT2, INT3);
    public static final String OWNER = "jdoe";
    public static final String GROUP = "GRP-01";
    public static final String RELEASE_XSL = "/Root/jdoe/xsd/release.xsl";
    public static final String RELEASE_XSL_V1 = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        + "<xsl:stylesheet xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\" version=\"3.0\">"
        + "<xsl:variable name=\"releaseVersion\" select=\"'v1'\"/></xsl:stylesheet>";
    public static final String PASSWORD = "S3cr3t-deploy-harness";
    static final String EXPORT_OK = "JAVA_HOME is set\nPassword: \n"
        + "1-OK: Workflow group exported successfully.\n";
    static final String MODULE_OK = "JAVA_HOME is set\nPassword: \n"
        + "1-OK: Module exported successfully.\n";
    static final String REPOSITORY_OK = "JAVA_HOME is set\nPassword: \n"
        + "1-OK: Repository path exported successfully.\n";

    /** The CLI adapters' scrubber; {@link #PASSWORD} is registered, as in production (028). */
    private final SecretScrubber scrubber = new SecretScrubber();
    public final Path root;
    private RawOutputReport rawOutput;
    public final Path cliHome;
    /** Stand-in for {@code ~/.inubit-mcp/<profile>} (backups, deployments, packages). */
    public final Path profileHome;
    public final Map<NodeId, FakeServer> servers = new LinkedHashMap<>();
    /** The REST reads of every node, e.g. {@code int/node1 diagrams jdoe}. */
    public final List<String> restCalls = new CopyOnWriteArrayList<>();
    public final Map<NodeId, ScriptedProcessLauncher> cli = new LinkedHashMap<>();
    /** Feature 013 (T027): every StartCLI call is started for real ({@link #throughTheLaunch}). */
    private boolean launched;
    public final List<AuditRecord> audit = new CopyOnWriteArrayList<>();
    public final MutableClock clock = new MutableClock(Instant.parse("2026-10-07T10:00:00Z"));
    /** Feature 009: the {@code versionLine} of each node ({@code V8_1} if absent). */
    public final Map<NodeId, VersionSetting> versionLines = new ConcurrentHashMap<>();
    /** Feature 009: the version state of the nodes, e.g. to seed a client probe. */
    public final NodeVersions versions = new NodeVersions(clock,
        node -> versionLines.getOrDefault(node, VersionSetting.V8_1),
        node -> Duration.ofMinutes(10));
    /**
     * Feature 009: the detections of the gates of {@link #importService()} and
     * {@link #deployService} (none if pinned).
     */
    public final FakeVersionDetection detection = new FakeVersionDetection(versions);
    /**
     * Feature 017 (research D-24): the write lock of every StartCLI runner, the real lock of
     * {@link #versions} as in production; records the permits and can inject a version change.
     */
    public final de.dadecker.inubit.mcp.testing.RecordingWriteLock writeLock =
        new de.dadecker.inubit.mcp.testing.RecordingWriteLock(versions);
    /**
     * Feature 017 (review of stage 5): the import and tag ports of the target nodes report an
     * unexpected response to {@link #versions} through the real stale wrapper, as in production;
     * below it, the next import after {@link #unexpectedImportResponse} was set is reported as
     * {@code UNEXPECTED_RESPONSE}
     * ({@link de.dadecker.inubit.mcp.testing.UnreadableProtocolImports}).
     */
    public boolean staleReporting;
    /** Feature 028 (research D-8): set by a test, the next import answers unexpectedly. */
    public final java.util.concurrent.atomic.AtomicBoolean unexpectedImportResponse =
        new java.util.concurrent.atomic.AtomicBoolean();
    /** Feature 009: the capability matrix of the gate of {@link #deployService}. */
    public CapabilityMatrix matrix = CapabilityMatrix.production();
    public final BackupStore backups;
    public final GitCli history;
    /** Plain git helpers ({@code log}, {@code snapshot}, {@code git}) on {@link #root}. */
    public final ExportHarness workspace;

    /** The harness with targets that hold the diagram group (head of {@code grp-a.zip}). */
    public DeployHarness(Path temp) throws IOException {
        this(temp, false);
    }

    /**
     * @param emptyTargets true: the target and package-only nodes have no artifact at all
     */
    public DeployHarness(Path temp, boolean emptyTargets) throws IOException {
        this(temp, node -> {
            if (node.group().value().equals("dev")) {
                FakeServer source = FakeServer.of(withRepositoryReference(
                    ImportHarness.withoutEditMode()));
                source.putRepositoryFile(RELEASE_XSL, RELEASE_XSL_V1);
                return source;
            }
            return emptyTargets ? new FakeServer() : FakeServer.of(
                ImportHarness.withoutEditMode());
        });
    }

    /** The harness with the server {@code servers} gives for each node. */
    public DeployHarness(Path temp, java.util.function.Function<NodeId, FakeServer> servers)
        throws IOException {
        this(temp, servers, List.of(SOURCE, SOURCE2, INT1, INT2, INT3, PROD));
    }

    /**
     * The harness with only the nodes {@code nodes} (e.g. two target nodes for SC-007), each
     * with the server {@code servers} gives.
     */
    public DeployHarness(Path temp, java.util.function.Function<NodeId, FakeServer> servers,
        List<NodeId> nodes) throws IOException {
        this.root = Files.createDirectories(temp.resolve("workspace"));
        this.cliHome = Files.createDirectories(temp.resolve("client"));
        this.profileHome = Files.createDirectories(temp.resolve("profile"));
        this.rawOutput = new RawOutputReport(root);
        FakeStartCli.install(cliHome);
        this.backups = new BackupStore(profileHome.resolve("backups"), clock,
            PrivateFiles.forHost());
        this.workspace = new ExportHarness(root);
        this.history = workspace.history;
        this.ledger = new DeploymentLedger(profileHome.resolve("deployments"),
            PrivateFiles.forHost());
        for (NodeId node : nodes) {
            this.servers.put(node, servers.apply(node));
            cli.put(node, new ScriptedProcessLauncher());
        }
    }

    /**
     * Feature 013 (T027): from now on every StartCLI call of every node is started for real —
     * the substitute StartCLI of the host platform (on Windows {@code startcli.bat} through the
     * command interpreter) prints each scripted answer with CRLF line ends. Call it before
     * scripting any call.
     */
    public DeployHarness throughTheLaunch() throws IOException {
        FakeStartCli.install(cliHome, Map.of(
            de.dadecker.inubit.mcp.testing.ArgvRecorder.CRLF, "true"));
        Path replies = Files.createDirectories(profileHome.resolveSibling("replies"));
        for (NodeId node : List.copyOf(cli.keySet())) {
            cli.put(node, ScriptedProcessLauncher.throughTheLaunch(
                new de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncher(),
                Files.createDirectories(replies.resolve(node.value().replace('/', '-')))));
        }
        launched = true;
        return this;
    }

    /** {@code export} with {@code Module-0005} importing {@link #RELEASE_XSL}. */
    static byte[] withRepositoryReference(byte[] export) {
        Map<String, byte[]> entries = new LinkedHashMap<>(
            de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures.entries(export));
        String anchor = "  &lt;xsl:output method=\"xml\" encoding=\"UTF-8\"/>";
        String module = new String(entries.get("module/module-0005.xml"),
            java.nio.charset.StandardCharsets.UTF_8);
        if (!module.contains(anchor)) {
            throw new IllegalStateException("module-0005.xml changed");
        }
        entries.put("module/module-0005.xml", module.replace(anchor,
            "  &lt;xsl:import href=\"inubitrepository:" + RELEASE_XSL + "\"/>\n" + anchor)
            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures.zip(entries);
    }

    // --- ports of a node (real 8.1 adapters on the node's scripted StartCLI) ------------------

    private EffectiveNodeConfig server(NodeId node) {
        return TestNodeConfig.node().id(node.value()).cliHome(cliHome)
            .cliJavaHome(launched ? Path.of(System.getProperty("java.home"))
                : Path.of("/opt/jdk-17"))
            .cliExportTimeout(Duration.ofSeconds(launched ? 120 : 2)).build();
    }

    private NodeCredentials credentials(NodeId node) {
        return new NodeCredentials(node,
            Optional.of(new SourcedValue<>(OWNER, "HARNESS_USERNAME")),
            Optional.of(new SourcedValue<>(scrubber.register(PASSWORD), "HARNESS_PASSWORD")),
            Optional.empty(), Optional.empty());
    }

    private CliRunner runner(NodeId node) {
        return TestCliRunners.forHost(cli.get(node), launched ? System.getenv()
            : Map.of("PATH", Platform.searchPath()), new CliResources("acme",
                PrivateFiles.forHost()),
            // as Wiring: StartCLI is chosen by the effective version (feature 017, D-4)
            versions::effectiveVersion,
            de.dadecker.inubit.mcp.domain.port.ClientCheckLookup.NONE, writeLock);
    }

    private CredentialGuard guard(NodeId node) {
        return new CredentialGuard(storeLabels("INUBIT", node), clock);
    }

    private CliExportRunner exports(NodeId node) {
        return new CliExportRunner(server(node), credentials(node), guard(node), runner(node),
            new CliOutputClassifier(scrubber));
    }

    /** The artifact port of {@code node}. */
    public ArtifactPort artifacts(NodeId node) {
        return new V81ArtifactAdapter(exports(node), () -> { });
    }

    /** The import port of {@code node}. */
    public ImportPort imports(NodeId node) {
        ImportPort port = new V81ImportAdapter(new CliImportRunner(server(node),
            credentials(node), guard(node), runner(node),
            new CliOutputClassifier(scrubber)), () -> { });
        return staleReporting ? de.dadecker.inubit.mcp.adapter.StaleReportingTestPorts.imports(
            node, versions, new de.dadecker.inubit.mcp.testing.UnreadableProtocolImports(port,
                unexpectedImportResponse))
            : port;
    }

    /** The tag port of {@code node}. */
    public TagPort tags(NodeId node) {
        TagPort port = new V81TagAdapter(node, exports(node), new CliTagRunner(server(node),
            credentials(node), guard(node), runner(node),
            new CliOutputClassifier(scrubber)), () -> { });
        return staleReporting ? de.dadecker.inubit.mcp.adapter.StaleReportingTestPorts.tags(node,
            versions, port) : port;
    }

    /**
     * The REST inventory of {@code node}: the owner's diagram list with diagram groups, the
     * module list, and the modules each workflow runs; every read is recorded in
     * {@link #restCalls}.
     */
    public InventoryPort inventory(NodeId node) {
        FakeServer server = servers.get(node);
        return new InventoryPort() {
            @Override
            public List<InventoryItem> listDiagrams(String owner) {
                restCalls.add(node + " diagrams " + owner);
                return server.diagrams().entrySet().stream().map(e -> InventoryItem.diagram(
                    node, e.getKey(), "technical", e.getValue(), owner)).toList();
            }

            @Override
            public DiagramDetail diagramDetail(String owner, String name) {
                restCalls.add(node + " diagram " + name);
                List<String> used = server.modulesOf(name);
                List<ModuleRef> refs = new java.util.ArrayList<>();
                for (int i = 0; i < used.size(); i++) {
                    refs.add(new ModuleRef(used.get(i), "tw" + server.pluginType(used.get(i))
                        .orElse("Unknown").replace(" ", ""), Integer.toString(i + 1)));
                }
                return new DiagramDetail(name, Optional.of("technical"), Optional.empty(), refs);
            }

            @Override
            public DiagramMetadata diagramMetadata(String name) {
                throw new AssertionError("not used");
            }

            @Override
            public VersionHistory versionHistory(String owner, String type, String group) {
                throw new AssertionError("not used");
            }

            @Override
            public List<ModuleEntry> listModules(String owner) {
                restCalls.add(node + " modules " + owner);
                return server.moduleTypes().entrySet().stream().map(e -> new ModuleEntry(
                    new InventoryItem(node, InventoryKind.MODULE, e.getKey(), e.getValue(),
                        e.getValue(), owner, Optional.empty(), Optional.empty(),
                        Optional.empty(), Optional.empty()), Optional.empty(), Optional.empty(),
                    new ConnectorFlags(false, false, false), Optional.empty())).toList();
            }
        };
    }

    // --- the deployment service (feature 005, stage 2) ----------------------------------------

    /** The codes the deployment service issues. */
    public final WriteChallengeRegistry challenges = new WriteChallengeRegistry(clock);
    /** The deployment ledger below {@link #profileHome}. */
    public final DeploymentLedger ledger;

    /** The deploy lock directory {@code <profile>/deployments}. */
    public Path deployments() {
        return profileHome.resolve("deployments");
    }

    /**
     * The chain {@code dev → int (exclude) → prod (package only)} with the nodes of this
     * harness.
     */
    public static de.dadecker.inubit.mcp.domain.model.StageChain chain(
        List<de.dadecker.inubit.mcp.domain.model.StageChain.Exclusion> exclude) {
        Map<de.dadecker.inubit.mcp.domain.model.GroupId,
            de.dadecker.inubit.mcp.domain.model.StageChain.ChainLink> targets =
            new LinkedHashMap<>();
        targets.put(INT1.group(), new de.dadecker.inubit.mcp.domain.model.StageChain.ChainLink(
            SOURCE.group(), de.dadecker.inubit.mcp.domain.model.DeployMode.EXECUTE, exclude));
        targets.put(PROD.group(), new de.dadecker.inubit.mcp.domain.model.StageChain.ChainLink(
            INT1.group(), de.dadecker.inubit.mcp.domain.model.DeployMode.PACKAGE_ONLY,
            List.of()));
        return new de.dadecker.inubit.mcp.domain.model.StageChain(targets);
    }

    /** The feature-003 checks on a rendered release below {@code root} (no server lookups). */
    public ReleasePlanner.ReleaseChecker releaseChecker() {
        de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceInspector inspector =
            new de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceInspector();
        return (releaseRoot, paths) -> new ArtifactCheckService(releaseRoot, inspector,
            new de.dadecker.inubit.mcp.adapter.xslt.SaxonXsltRunner(releaseRoot),
            group -> Optional.empty(), node -> {
                throw new AssertionError("no server lookups");
            }, node -> Optional.empty(), ResultLimiter.withDefaults(), clock,
            FakeVersionDetection.pinned81()).checkPaths(paths, false);
    }

    /** The release planner on the real 8.1 archive adapters. */
    public ReleasePlanner planner() {
        return new ReleasePlanner(new ReleasePlanner.Dependencies(this::artifacts,
            this::inventory, new de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec(),
            new de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchives(),
            new de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchives(),
            releaseChecker(), node -> new ImportService.Account(OWNER, node.name()
                + ".example.test"), root, clock));
    }

    /** {@code deploy_release} on this harness with the chain {@link #chain}. */
    public DeployService deployService(
        List<de.dadecker.inubit.mcp.domain.model.StageChain.Exclusion> exclude) {
        return deployService(exclude, audit::add);
    }

    /** As {@link #deployService(List)} with the audit port {@code serviceAudit}. */
    public DeployService deployService(
        List<de.dadecker.inubit.mcp.domain.model.StageChain.Exclusion> exclude,
        de.dadecker.inubit.mcp.domain.port.AuditPort serviceAudit) {
        return deployService(chain(exclude), serviceAudit);
    }

    /** {@code deploy_release} on this harness with the chain {@code chain}. */
    public DeployService deployService(de.dadecker.inubit.mcp.domain.model.StageChain chain) {
        return deployService(chain, audit::add);
    }

    private DeployService deployService(de.dadecker.inubit.mcp.domain.model.StageChain chain,
        de.dadecker.inubit.mcp.domain.port.AuditPort serviceAudit) {
        List<NodeId> nodes = new java.util.ArrayList<>(servers.keySet());
        DeployGuard guard = new DeployGuard(chain, new TargetResolver(nodes),
            group -> Optional.of(OWNER), audit::add,
            gateWithoutClients(versions, detection, matrix), "acme", clock,
            java.util.UUID::randomUUID);
        return new DeployService(new DeployService.Dependencies(root, deployments(), "acme",
            guard, new ReleaseDiscovery(this::artifacts,
                new de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec(),
                new de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchives(), root),
            planner(), ledger, challenges, java.time.Duration.ofMinutes(30), serviceAudit, clock,
            java.util.UUID::randomUUID, deployer(serviceAudit), history,
            new de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchives(),
            PrivateFiles.forHost()));
    }

    /** The node deployer on the real 8.1 adapters of this harness. */
    public NodeDeployer deployer(de.dadecker.inubit.mcp.domain.port.AuditPort serviceAudit) {
        return new NodeDeployer(new NodeDeployer.Dependencies(planner(),
            new de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchives(),
            new de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchives(),
            new de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec(), this::imports,
            this::tags, node -> new ImportService.Account(OWNER, node.name() + ".example.test"),
            backups, ledger, serviceAudit, "acme", clock, java.util.UUID::randomUUID, root,
            new DiagramGroupTagger(root), packages(), rawOutput));
    }

    /**
     * From now on the raw output of an import call without a protocol cannot be kept (FR-010): its
     * report root is a file, so {@code .reports} cannot be created. Other reports are unaffected.
     */
    public void rawOutputCannotBeKept() throws IOException {
        rawOutput = new RawOutputReport(Files.writeString(profileHome.resolve("not-a-folder"), ""));
    }

    /**
     * {@code restore_backup} and the other tools of feature 004 on this harness (T026): no node
     * is a development stage; {@code int} receives deployments, {@code prod} packages.
     */
    public ImportService importService() {
        return importService(false);
    }

    /**
     * As {@link #importService()}; with {@code developmentTargets} the int nodes are also
     * development stages with client-side confirmation.
     */
    public ImportService importService(boolean developmentTargets) {
        Map<NodeId, de.dadecker.inubit.mcp.domain.model.DevelopmentPolicy> policies =
            new LinkedHashMap<>();
        servers.keySet().forEach(node -> policies.put(node,
            new de.dadecker.inubit.mcp.domain.model.DevelopmentPolicy(node, node.equals(PROD),
                developmentTargets && TARGETS.contains(node), developmentTargets
                    && TARGETS.contains(node)
                    ? de.dadecker.inubit.mcp.domain.model.WritePolicy.Confirmation.CLIENT
                    : de.dadecker.inubit.mcp.domain.model.WritePolicy.Confirmation.SERVER,
                Duration.ofMinutes(5), de.dadecker.inubit.mcp.domain.model.E2ePolicy.FORBIDDEN,
                Optional.empty(), false)));
        de.dadecker.inubit.mcp.domain.model.StageChain chain = chain(List.of());
        DevelopmentGuard guard = new DevelopmentGuard(new TargetResolver(
            new java.util.ArrayList<>(servers.keySet())), policies::get, node -> { },
            gateWithoutClients(versions, detection, CapabilityMatrix.production()),
            group -> chain.link(group).map(
                de.dadecker.inubit.mcp.domain.model.StageChain.ChainLink::mode),
            Duration.ofMinutes(30));
        de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceInspector inspector =
            new de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceInspector();
        return new ImportService(new ImportService.Dependencies(root, "acme", guard,
            policies::get, history, inspector, new ArtifactCheckService(root, inspector,
                new de.dadecker.inubit.mcp.adapter.xslt.SaxonXsltRunner(root),
                group -> Optional.empty(), this::inventory, node -> Optional.of(OWNER),
                ResultLimiter.withDefaults(), clock, FakeVersionDetection.pinned81()),
            new de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec(),
            new de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchives(),
            new de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchives(), this::artifacts,
            this::imports, this::tags, this::inventory, node -> Optional.of(OWNER),
            node -> new ImportService.Account(OWNER, node.name() + ".example.test"), challenges,
            backups, audit::add, clock, java.util.UUID::randomUUID,
            Optional.of(deployer(audit::add)), rawOutput));
    }

    /** The package writer below {@link #profileHome} ({@code packages}). */
    public PackageWriter packages() {
        return new PackageWriter(profileHome.resolve("packages"), clock,
            PrivateFiles.forHost());
    }

    // --- scripting (per node, in launch order) -----------------------------------------------

    /** The next call on {@code node} is the release export of {@code tag}. */
    public DeployHarness exportRelease(NodeId node, String tag) {
        FakeServer server = servers.get(node);
        cli.get(node).expect("export --exportWorkflowUser '" + OWNER + "' --exportWorkflowType"
            + " 'technical' --exportWorkflowGroup '' --exportTag '" + tag + "'")
            .then(spec -> ImportHarness.write(ScriptedProcessLauncher.exportFile(spec),
                server.exportRelease(tag)))
            .replying(EXPORT_OK, "", 0);
        return this;
    }

    /**
     * The next call on {@code node} is the export of the diagram group (head); like StartCLI it
     * answers {@code Workflow group not found} if the server does not have it.
     */
    public DeployHarness exportGroup(NodeId node) {
        return exportGroup(node, GROUP);
    }

    /** As {@link #exportGroup(NodeId)} for diagram group {@code group}. */
    public DeployHarness exportGroup(NodeId node, String group) {
        FakeServer server = servers.get(node);
        cli.get(node).expect("export --exportWorkflowUser '" + OWNER + "' --exportWorkflowType"
            + " 'technical' --exportWorkflowGroup '" + group + "' --exportFile")
            .answering(spec -> {
                Optional<byte[]> export = server.exportWorkflowGroup(group);
                if (export.isEmpty()) {
                    return new ScriptedProcessLauncher.Reply("JAVA_HOME is set\nPassword: \n"
                        + "EXECUTION ERROR\nInternal INUBIT error!\n2-NOK: Workflow group not"
                        + " found: " + group + "\n", "", 1);
                }
                ImportHarness.write(ScriptedProcessLauncher.exportFile(spec), export.get());
                return new ScriptedProcessLauncher.Reply(EXPORT_OK, "", 0);
            });
        return this;
    }

    /** The next call on {@code node} is a module export ({@code NOT_FOUND} if missing). */
    public DeployHarness exportModule(NodeId node, String pluginType, String name) {
        FakeServer server = servers.get(node);
        cli.get(node).expect("export --exportModule '" + name + "' --exportModuleGroup '"
            + pluginType + "' --exportModuleUser '" + OWNER + "'")
            .answering(spec -> {
                Optional<byte[]> export = server.exportModule(pluginType, name);
                if (export.isEmpty()) {
                    return new ScriptedProcessLauncher.Reply("JAVA_HOME is set\nPassword: \n"
                        + "EXECUTION ERROR\nInternal INUBIT error!\n2-NOK: The module " + name
                        + " not found\n", "", 1);
                }
                ImportHarness.write(ScriptedProcessLauncher.exportFile(spec), export.get());
                return new ScriptedProcessLauncher.Reply(MODULE_OK, "", 0);
            });
        return this;
    }

    /**
     * The next call on {@code node} is the repository export of {@code path}; a path the server
     * does not have fails like the recorded {@code Path not found}.
     */
    public DeployHarness exportRepository(NodeId node, String path) {
        FakeServer server = servers.get(node);
        cli.get(node).expect("export --exportRepositoryPath '" + path + "'")
            .answering(spec -> {
                Optional<byte[]> zip = server.exportRepository(path);
                if (zip.isEmpty()) {
                    return new ScriptedProcessLauncher.Reply(
                        FakeProcessLauncher.fixtureText("export_repository_not_found.stdout"),
                        FakeProcessLauncher.fixtureText("export_repository_not_found.stderr")
                            .replace("//ibis:Root/jdoe/xsd/no-such-dir", "//ibis:"
                                + path.substring(1)), 1);
                }
                ImportHarness.write(ScriptedProcessLauncher.exportFile(spec), zip.get());
                return new ScriptedProcessLauncher.Reply(REPOSITORY_OK, "", 0);
            });
        return this;
    }

    /**
     * The next call on {@code node} is a workflow or module import with exactly
     * {@code options} after the file; the server applies it with the active flag the options
     * name.
     */
    public DeployHarness importApplied(NodeId node, String options) {
        FakeServer server = servers.get(node);
        Boolean active = options.contains("--importWorkflowActive") ? Boolean.TRUE
            : options.contains("--importWorkflowInactive") ? Boolean.FALSE : null;
        cli.get(node).expect(Pattern.compile("^import --importFile '[^']+' "
                + Pattern.quote(options) + "$"))
            .capturingImportFile()
            .replyingWith(spec -> server.importArchive(ImportHarness.read(
                ScriptedProcessLauncher.importFile(spec)), active));
        return this;
    }

    /**
     * As {@link #importApplied}, but StartCLI prints no readable protocol
     * ({@code import_no_protocol}): the server applies the import all the same.
     */
    public DeployHarness importAppliedWithoutProtocol(NodeId node, String options) {
        return importAppliedWithoutProtocol(node, options,
            FakeProcessLauncher.fixtureText("import_no_protocol.stdout"),
            FakeProcessLauncher.fixtureText("import_no_protocol.stderr"));
    }

    /** As above, with the given stdout and stderr (for output that echoes a secret). */
    public DeployHarness importAppliedWithoutProtocol(NodeId node, String options, String stdout,
        String stderr) {
        FakeServer server = servers.get(node);
        cli.get(node).expect(Pattern.compile("^import --importFile '[^']+' "
                + Pattern.quote(options) + "$"))
            .then(spec -> server.importArchive(ImportHarness.read(
                ScriptedProcessLauncher.importFile(spec)), null))
            .replying(stdout, stderr, 0);
        return this;
    }

    /** The next call on {@code node} is a repository import into {@code /Root/jdoe}. */
    public DeployHarness importRepositoryApplied(NodeId node) {
        FakeServer server = servers.get(node);
        cli.get(node).expect(Pattern.compile("^import --importFile '[^']+'"
                + " --importRepositoryPath '/Root/" + OWNER + "'$"))
            .capturingImportFile()
            .replyingWith(spec -> server.importRepository(ImportHarness.read(
                ScriptedProcessLauncher.importFile(spec)), OWNER));
        return this;
    }

    /** The next call on {@code node} is a refused import ({@code 1-NOK}). */
    public DeployHarness importRefused(NodeId node) {
        cli.get(node).expect("import ").replying("import_nok");
        return this;
    }

    /**
     * The next call on {@code node} tags diagram group {@code GRP-01} with {@code tag}; the
     * server records the tagged state (and the referenced repository files) like INUBIT.
     */
    public DeployHarness tagMoved(NodeId node, String tag) {
        return tagMoved(node, GROUP, tag);
    }

    /** As {@link #tagMoved(NodeId, String)} for diagram group {@code group}. */
    public DeployHarness tagMoved(NodeId node, String group, String tag) {
        FakeServer server = servers.get(node);
        cli.get(node).expect("tag --tagMove '" + tag + "' --tagWorkflowGroup '" + group
                + "' --tagWorkflowType 'technical' --tagUser '" + OWNER + "'")
            .then(spec -> server.tag(group, tag))
            .replying("tag_ok");
        return this;
    }

    /**
     * The next calls on {@code node} tag {@code group} with {@code tag} and read its history
     * for the verification of the tag ({@code DiagramGroupTagger}).
     */
    public DeployHarness tagVerified(NodeId node, String group, String tag) {
        tagMoved(node, group, tag);
        return exportHistory(node, group);
    }

    /** The next call on {@code node} is the history export of {@code group}. */
    public DeployHarness exportHistory(NodeId node, String group) {
        FakeServer server = servers.get(node);
        cli.get(node).expect("export --exportWorkflowUser '" + OWNER + "' --exportWorkflowType"
            + " 'technical' --exportWorkflowGroup '" + group + "' --includeHistory")
            .answering(spec -> {
                ImportHarness.write(ScriptedProcessLauncher.exportFile(spec),
                    server.exportHistory(group).orElseThrow());
                return new ScriptedProcessLauncher.Reply(EXPORT_OK, "", 0);
            });
        return this;
    }

    /** The next call on {@code node} is any export, which fails as if the node were down. */
    public DeployHarness exportFails(NodeId node) {
        cli.get(node).expect("export ").replying("unreachable");
        return this;
    }

    /** Tags {@code group} with {@code tag} on every source node, as a person did before. */
    public DeployHarness tagged(String group, String tag) {
        SOURCES.forEach(node -> servers.get(node).tag(group, tag));
        return this;
    }

    /** Fails if a node saw an unexpected call or a scripted call did not happen. */
    public void verifyComplete() {
        cli.forEach((node, launcher) -> {
            try {
                launcher.verifyComplete();
            } catch (AssertionError e) {
                throw new AssertionError(node + ": " + e.getMessage(), e);
            }
        });
    }

    /** The {@code --execCommand} lines of every node, prefixed with the node id, in node order. */
    public List<String> launches() {
        return cli.entrySet().stream().flatMap(entry -> entry.getValue().execCommands().stream()
            .map(line -> entry.getKey() + " " + line)).toList();
    }

    // --- feature 007: the order of a module's connections ------------------------------------

    /**
     * The connections ({@code moduleOutId/ConnectionId}) of a workflow module, in this order, as
     * {@link FakeServer#publishWorkflow} and {@link FakeServer#tamperNextImport} see a workflow
     * (normalized, root {@code Workflow}).
     */
    public static String connections(String... keys) {
        StringBuilder text = new StringBuilder();
        for (String key : keys) {
            String[] parts = key.split("/");
            text.append("    <Connection moduleOutId=\"").append(parts[0]).append("\">\n")
                .append("      <ConnectionId>").append(parts[1]).append("</ConnectionId>\n")
                .append("    </Connection>\n");
        }
        return text.toString();
    }

    /**
     * {@code xml} (a workflow of {@link FakeServer}) with the two connections of
     * {@code Workflow-0001}/{@code Module-0002} ({@code 4/9}, {@code 3/6}) swapped.
     */
    public static String swapModule0002(String xml) {
        String pair = connections("4/9", "3/6");
        String swapped = connections("3/6", "4/9");
        if (xml.contains(pair)) {
            return xml.replace(pair, swapped);
        }
        if (xml.contains(swapped)) {
            return xml.replace(swapped, pair);
        }
        throw new IllegalStateException("the connections of Module-0002 are not in the file");
    }

    /**
     * The state of workflow {@code name} of {@code GRP-01} on {@code node} as 0.5.0 recorded it
     * (in a deploy backup or the ledger): the fingerprint over its legacy canonical form, with
     * the connections in file order; {@code legacy} false gives today's form.
     */
    @SuppressWarnings("deprecation")
    public String workflowState(NodeId node, String name, boolean legacy) {
        byte[] export = servers.get(node).exportWorkflowGroup(GROUP).orElseThrow();
        String path = node.group().value() + "/" + OWNER + "/workflows/" + GROUP + "/" + name
            + ".xml";
        byte[] file = new de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec().prepare(
            node.group(), OWNER, List.of(export)).files().get(path);
        var releases = new de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchives();
        return ConflictDetector.fingerprint(new java.util.TreeMap<>(Map.of(path, legacy
            ? releases.legacyCanonical(path, file) : releases.canonical(path, file))));
    }
}
