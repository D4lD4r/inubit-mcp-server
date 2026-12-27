package de.dadecker.inubit.mcp.application;

import static de.dadecker.inubit.mcp.adapter.TestNodeConfig.storeLabels;
import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;
import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.adapter.CredentialGuard;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec;
import de.dadecker.inubit.mcp.adapter.archive.v81.MetaStore;
import de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchives;
import de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchives;
import de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceInspector;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlNormalizer;
import de.dadecker.inubit.mcp.adapter.cli.CliExportRunner;
import de.dadecker.inubit.mcp.adapter.cli.CliImportRunner;
import de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifier;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.v81.V81ArtifactAdapter;
import de.dadecker.inubit.mcp.adapter.cli.v81.V81ImportAdapter;
import de.dadecker.inubit.mcp.adapter.xslt.SaxonXsltRunner;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ConnectorFlags;
import de.dadecker.inubit.mcp.domain.model.DevelopmentPolicy;
import de.dadecker.inubit.mcp.domain.model.E2ePolicy;
import de.dadecker.inubit.mcp.domain.model.InventoryItem;
import de.dadecker.inubit.mcp.domain.model.InventoryKind;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.WorkspacePath;
import de.dadecker.inubit.mcp.domain.model.WritePolicy;
import de.dadecker.inubit.mcp.domain.port.ArtifactPort;
import de.dadecker.inubit.mcp.domain.port.ImportPort;
import de.dadecker.inubit.mcp.domain.port.InventoryPort;
import de.dadecker.inubit.mcp.domain.port.VersionHistoryPort;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testsupport.GitTemplates;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * Test support of the import tests (feature 004): a workspace exported from a fixture into a
 * real git history, a {@link FakeInubit} behind the real 8.1 adapters on a
 * {@link ScriptedProcessLauncher} (so every StartCLI call is scripted and nothing unscripted can
 * run), a recording audit, real backups, and the {@link ImportService} on top.
 */
public final class ImportHarness {

    public static final NodeId DEV = NodeId.parse("dev/node1");
    public static final NodeId TEST = NodeId.parse("test/node1");
    public static final String PASSWORD = "S3cr3t-import-harness";
    public static final String EXPORT_OK = "JAVA_HOME is set\nPassword: \n"
        + "1-OK: Workflow group exported successfully.\n";
    public static final String MODULE_OK = "JAVA_HOME is set\nPassword: \n"
        + "1-OK: Module exported successfully.\n";

    public final Path root;
    public final Path cliHome;
    public final ExportHarness exports;
    public final FakeInubit inubit;
    public final ScriptedProcessLauncher cli;
    public final List<AuditRecord> audit = new CopyOnWriteArrayList<>();
    /** The CLI adapters' scrubber; {@link #PASSWORD} is registered, as in production (028 T015). */
    private final SecretScrubber scrubber = new SecretScrubber();
    public final MutableClock clock = new MutableClock(Instant.parse("2026-10-07T10:00:00Z"));
    public final BackupStore backups;
    public final List<String> targetModules = new ArrayList<>();
    public final List<String> targetDiagrams = new ArrayList<>();
    public final String owner;
    public final String diagramGroup;
    public WritePolicy.Confirmation confirmation = WritePolicy.Confirmation.CLIENT;
    /** Feature 009: the {@code versionLine} of each node ({@code V8_1} if absent). */
    public final Map<NodeId, VersionSetting> versionLines = new ConcurrentHashMap<>();
    /** Feature 009: the version state of the nodes, e.g. to seed a client probe. */
    public final NodeVersions versions = new NodeVersions(clock,
        node -> versionLines.getOrDefault(node, VersionSetting.V8_1),
        node -> Duration.ofMinutes(10));
    /** Feature 009: the detections of the gate (none for pinned nodes). */
    public final FakeVersionDetection detection = new FakeVersionDetection(versions);
    /**
     * Feature 017 (research D-24): the write lock of every StartCLI runner, the real lock of
     * {@link #versions} as in production; records the permits and can inject a version change.
     */
    public final de.dadecker.inubit.mcp.testing.RecordingWriteLock writeLock =
        new de.dadecker.inubit.mcp.testing.RecordingWriteLock(versions);
    /**
     * Feature 017 (review of stage 5): the import and tag ports of {@link #service()} report an
     * unexpected response to {@link #versions} through the real stale wrapper, as in production;
     * below it, the next import after {@link #unexpectedImportResponse} was set is reported as
     * {@code UNEXPECTED_RESPONSE} ({@link de.dadecker.inubit.mcp.testing.UnreadableProtocolImports}).
     */
    public boolean staleReporting;
    /** Feature 028 (research D-8): set by a test, the next import answers unexpectedly. */
    public final java.util.concurrent.atomic.AtomicBoolean unexpectedImportResponse =
        new java.util.concurrent.atomic.AtomicBoolean();
    /** Feature 009: the capability matrix of the version gate of {@link #service()}. */
    public CapabilityMatrix matrix = CapabilityMatrix.production();
    /** The nodes whose effective {@code development.repository} is {@code WRITE} (feature 008). */
    private final Set<NodeId> repositoryWrite = new HashSet<>();
    /** Wraps the archive port (e.g. to inject an unexpected failure). */
    /** Replaces the scripted tag port when set (e.g. to make resolving it fail). */
    public java.util.function.Function<NodeId, de.dadecker.inubit.mcp.domain.port.TagPort>
        tagPorts;
    public java.util.function.UnaryOperator<de.dadecker.inubit.mcp.domain.port.ImportArchivePort>
        archives = java.util.function.UnaryOperator.identity();
    private final List<UUID> ids = new CopyOnWriteArrayList<>();
    private final EffectiveNodeConfig server;
    private final NodeCredentials credentials;
    /** Feature 013 (T027): every StartCLI call is started for real. */
    private final boolean launched;

    /**
     * Where the workspace of a harness comes from: a real export, or a copy of a template
     * repository that one real export prepared (feature 027, research D-5).
     */
    private enum Source { REAL_EXPORT, TEMPLATE }

    /** The export that gives the harness its workspace. */
    private record Export(byte[] fixture, String owner, String diagramGroup, String module,
        String pluginType) {

        /** The name the fake server knows the fixture by. */
        String artifactName() {
            return module == null ? diagramGroup : module;
        }

        /** The entry the export leaves in {@code exports.artifacts.calls}. */
        String call() {
            return module == null ? "group " + owner + " " + diagramGroup
                : "module " + owner + " " + pluginType + " " + module;
        }

        void run(ExportHarness exports) {
            exports.artifacts.exports.put(artifactName(), fixture);
            WorkspaceService.ExportRequest request = module == null
                ? new WorkspaceService.ExportRequest(DEV, owner, List.of(diagramGroup), List.of(),
                    List.of())
                : new WorkspaceService.ExportRequest(DEV, owner, List.of(),
                    List.of(new WorkspaceService.ModuleRef(module, Optional.of(pluginType))),
                    List.of());
            exports.service().export(request);
        }

        /** Names the template: the content of the fixture, owner, group or module, plugin type. */
        String templateName(Seed seed) {
            MessageDigest digest = sha256();
            digest.update(fixture);
            for (String part : new String[] {owner, diagramGroup, module, pluginType,
                seed == null ? null : seed.name()}) {
                digest.update(("\0" + part).getBytes(StandardCharsets.UTF_8));
            }
            String name = "import-" + HexFormat.of().formatHex(digest.digest(), 0, 16);
            // the digest holds the raw seed name; the suffix only makes the directory readable
            return seed == null ? name
                : name + "-" + seed.name().replaceAll("[^A-Za-z0-9._-]", "_");
        }

        private static MessageDigest sha256() {
            try {
                return MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** What a test does to the workspace of the harness after the export. */
    @FunctionalInterface
    public interface SeedBody {
        void apply(ImportHarness harness) throws Exception;
    }

    /**
     * A named seed: its template holds the workspace after {@code body} ran once on a harness of
     * the real export. The body may change the workspace files and their history only.
     */
    public record Seed(String name, SeedBody body) {

        public static Seed of(String name, SeedBody body) {
            return new Seed(name, body);
        }

        public void apply(ImportHarness harness) throws Exception {
            body.apply(harness);
        }
    }

    private static final String XSD = "application/x-xsd+xml";
    private static final String XSL = "application/xslt+xml";

    /** {@code RepositoryImportTest} and {@code RepositoryImportFailureTest}. */
    public static final Seed IMPORT_SEED = Seed.of("repository-import", harness -> {
        harness.repositoryFile("xsd/a.xsd", schema("a"), XSD);
        harness.commitRepositoryExport();
    });

    /** {@code RepositoryRestoreTest}. */
    public static final Seed RESTORE_SEED = Seed.of("repository-restore", harness -> {
        harness.repositoryFile("xsd/a.xsd", schema("a"), XSD);
        harness.repositoryFile("xsd/c.xsd", schema("c"), XSD);
        harness.commitRepositoryExport();
    });

    /** {@code RepositoryStepTest}. */
    public static final Seed STEP_SEED = Seed.of("repository-step", harness -> {
        harness.repositoryFile("xsd/a.xsd", schema("a"), XSD);
        harness.repositoryFile("xsd/b.xsd", schema("b"), XSD);
        harness.repositoryFile("xsl/c.xsl", "<xsl:stylesheet version=\"2.0\" xmlns:xsl="
            + "\"http://www.w3.org/1999/XSL/Transform\"/>\n", XSL);
        harness.commitRepositoryExport();
    });

    /** {@code RepositoryChangeSetTest}. */
    public static final Seed CHANGE_SET_SEED = Seed.of("repository-change-set", harness -> {
        harness.referenceRepositoryFile("Module-0001", "/Root/jdoe/xsd/a.xsd");
        harness.referenceRepositoryFile("Module-0005", "/Root/jdoe/xsl/c.xsl");
        harness.repositoryFile("xsd/a.xsd",
            schemaWith("<xs:include schemaLocation=\"b.xsd\"/>"), XSD);
        harness.repositoryFile("xsd/b.xsd", schemaWith(""), XSD);
        harness.repositoryFile("xsl/c.xsl", "<xsl:stylesheet version=\"2.0\" xmlns:xsl="
            + "\"http://www.w3.org/1999/XSL/Transform\"/>\n", XSL);
        harness.repositoryFile("other/d.xsd", schemaWith(""), XSD);
        harness.commitRepositoryExport();
    });

    private static String schema(String element) {
        return "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">\n  <xs:element name=\""
            + element + "\"/>\n</xs:schema>\n";
    }

    private static String schemaWith(String body) {
        return "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">" + body
            + "</xs:schema>\n";
    }

    private void referenceRepositoryFile(String module, String repositoryPath) {
        edit(moduleDirectory(module) + "/module.xml", "</Properties>",
            "<Property name=\"x.repository\">inubitrepository:" + repositoryPath
                + "</Property></Properties>");
    }

    /** Commits the workspace as a verified server state of the group, as an export does. */
    private void commitRepositoryExport() {
        exports.history.commitAll("export dev/jdoe: repository",
            Map.of(VersionHistoryPort.SERVER_STATE, DEV.group().value()));
    }

    /**
     * @param temp    a temporary directory of the test
     * @param fixture the export the workspace and the fake server start from
     */
    public ImportHarness(Path temp, byte[] fixture, String owner, String diagramGroup)
        throws IOException {
        this(temp, new Export(fixture, owner, diagramGroup, null, null), false, Source.TEMPLATE,
            null);
    }

    /** The harness on a module-only export of {@code module} (plugin type {@code pluginType}). */
    public static ImportHarness module(Path temp, byte[] fixture, String owner, String module,
        String pluginType) throws IOException {
        return new ImportHarness(temp, new Export(fixture, owner, "-", module, pluginType), false,
            Source.TEMPLATE, null);
    }

    /** The harness whose workspace is made by the real export, not copied from a template. */
    static ImportHarness byRealExport(Path temp, byte[] fixture, String owner,
        String diagramGroup, String module, String pluginType) throws IOException {
        return new ImportHarness(temp,
            new Export(fixture, owner, diagramGroup, module, pluginType), false,
            Source.REAL_EXPORT, null);
    }

    private ImportHarness(Path temp, Export export, boolean launched, Source source, Seed seed)
        throws IOException {
        byte[] fixture = export.fixture();
        String owner = export.owner();
        String diagramGroup = export.diagramGroup();
        this.root = Files.createDirectories(temp.resolve("workspace"));
        this.cliHome = Files.createDirectories(temp.resolve("client"));
        this.launched = launched;
        if (launched) {
            FakeStartCli.install(cliHome, Map.of(
                de.dadecker.inubit.mcp.testing.ArgvRecorder.CRLF, "true"));
            this.cli = ScriptedProcessLauncher.throughTheLaunch(
                new de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncher(),
                Files.createDirectories(temp.resolve("replies")));
        } else {
            FakeStartCli.install(cliHome);
            this.cli = new ScriptedProcessLauncher();
        }
        this.owner = owner;
        this.diagramGroup = diagramGroup;
        this.exports = new ExportHarness(root);
        if (source == Source.REAL_EXPORT) {
            export.run(exports);
        } else {
            copyTemplate(export, seed);
        }
        this.inubit = new FakeInubit(fixture);
        this.backups = new BackupStore(temp.resolve("backups"), clock, PrivateFiles.forHost());
        this.server = TestNodeConfig.node().id(DEV.value()).cliHome(cliHome)
            .cliJavaHome(launched ? Path.of(System.getProperty("java.home"))
                : Path.of("/opt/jdk-17"))
            .cliExportTimeout(Duration.ofSeconds(launched ? 120 : 2)).build();
        this.credentials = new NodeCredentials(DEV,
            Optional.of(new SourcedValue<>("jdoe", "INUBIT_DEV_USERNAME")),
            Optional.of(new SourcedValue<>(scrubber.register(PASSWORD), "INUBIT_DEV_PASSWORD")),
            Optional.empty(), Optional.empty());
    }

    /** The harness on {@code grp-a.zip} without its edit mode (GRP-01 of jdoe). */
    public static ImportHarness grpA(Path temp) throws IOException {
        return new ImportHarness(temp, withoutEditMode(), "jdoe", "GRP-01");
    }

    /**
     * {@link #grpA(Path)} from the template of {@code seed}: the workspace after the seed ran
     * once on a harness of the real export; a copy does not run it again.
     */
    public static ImportHarness grpA(Path temp, Seed seed) throws IOException {
        return new ImportHarness(temp, grpAExport(), false, Source.TEMPLATE, seed);
    }

    /**
     * Feature 013 (T027): the harness on {@code grp-a.zip} whose StartCLI calls are started for
     * real — the substitute StartCLI of the host platform (on Windows {@code startcli.bat}
     * through the command interpreter) prints each scripted answer with CRLF line ends. Its
     * workspace is made by the real export.
     */
    public static ImportHarness grpAThroughTheLaunch(Path temp) throws IOException {
        return new ImportHarness(temp, grpAExport(), true, Source.REAL_EXPORT, null);
    }

    private static Export grpAExport() {
        return new Export(withoutEditMode(), "jdoe", "GRP-01", null, null);
    }

    /**
     * Copies the template of {@code export} (and {@code seed}) into the workspace and gives the
     * harness the in-memory effects of the export again: the fixture and the artifact call.
     */
    private void copyTemplate(Export export, Seed seed) throws IOException {
        try {
            GitTemplates.copy(export.templateName(seed), directory -> prepare(directory, export,
                seed), root);
        } catch (IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        exports.artifacts.exports.put(export.artifactName(), export.fixture());
        exports.artifacts.calls.add(export.call());
    }

    /** Fills the empty template directory: the real export, then the seed on a harness of it. */
    private static void prepare(Path directory, Export export, Seed seed) throws Exception {
        if (seed == null) {
            export.run(new ExportHarness(directory));
            return;
        }
        Path scratch = directory.resolve("scratch");
        ImportHarness harness = byRealExport(scratch, export.fixture(), export.owner(),
            export.diagramGroup(), export.module(), export.pluginType());
        seed.apply(harness);
        try (Stream<Path> children = Files.list(harness.root)) {
            for (Path child : (Iterable<Path>) children::iterator) {
                Files.move(child, directory.resolve(child.getFileName().toString()));
            }
        }
        GitTemplates.deleteTree(scratch);
    }

    /**
     * {@code grp-a.zip} with {@code Workflow-0002} no longer in edit mode. Built once: zipping
     * stamps the current time, and equal bytes keep the template of {@link #grpA(Path)}. Every
     * call returns a copy, so a caller cannot change the shared bytes.
     */
    public static byte[] withoutEditMode() {
        return WithoutEditMode.BYTES.clone();
    }

    private static final class WithoutEditMode {
        static final byte[] BYTES = ExportHarness.rewrite("grp-a.zip", "workflow/workflow.xml",
            xml -> xml.replace("<CheckoutUser>jdoe</CheckoutUser>", ""));
    }

    public ImportService service() {
        CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT", DEV),
            clock);
        CliRunner runner = runner();
        CliOutputClassifier classifier = new CliOutputClassifier(scrubber);
        ArtifactPort artifacts = new V81ArtifactAdapter(new CliExportRunner(server, credentials,
            guard, runner, classifier), () -> { });
        ImportPort cliImports = new V81ImportAdapter(new CliImportRunner(server, credentials,
            guard, runner, classifier), () -> { });
        de.dadecker.inubit.mcp.domain.port.TagPort cliTags = tags(guard, runner, classifier);
        ImportPort imports = staleReporting ? de.dadecker.inubit.mcp.adapter
            .StaleReportingTestPorts.imports(DEV, versions,
                new de.dadecker.inubit.mcp.testing.UnreadableProtocolImports(cliImports,
                    unexpectedImportResponse))
            : cliImports;
        de.dadecker.inubit.mcp.domain.port.TagPort tags = staleReporting
            ? de.dadecker.inubit.mcp.adapter.StaleReportingTestPorts.tags(DEV, versions, cliTags)
            : cliTags;
        DevelopmentPolicy policy = new DevelopmentPolicy(DEV, false, true, confirmation,
            Duration.ofMinutes(5), E2ePolicy.FORBIDDEN, Optional.empty(),
            repositoryWrite.contains(DEV));
        DevelopmentPolicy test = new DevelopmentPolicy(TEST, false, false,
            WritePolicy.Confirmation.SERVER, Duration.ofMinutes(5), E2ePolicy.FORBIDDEN,
            Optional.empty(), repositoryWrite.contains(TEST));
        Map<NodeId, DevelopmentPolicy> policies = Map.of(DEV, policy, TEST, test);
        WorkspaceInspector inspector = new WorkspaceInspector();
        return new ImportService(new ImportService.Dependencies(root, "acme",
            new DevelopmentGuard(new TargetResolver(List.of(DEV, TEST)), policies::get,
                node -> imports.checkAvailable(), gateWithoutClients(versions, detection,
                    matrix)),
            policies::get, exports.history, inspector,
            new ArtifactCheckService(root, inspector, new SaxonXsltRunner(root),
                group -> Optional.of(DEV), node -> inventory(), node -> Optional.of(owner),
                ResultLimiter.withDefaults(), clock, FakeVersionDetection.pinned81()),
            new ArchiveCodec(), archives.apply(new V81ImportArchives()),
            new V81ReleaseArchives(), node -> artifacts,
            node -> imports, node -> tagPorts != null ? tagPorts.apply(node) : tags,
            node -> inventory(), node -> Optional.of(owner),
            node -> new ImportService.Account("jdoe", "inubit-dev-1.example.test"),
            new WriteChallengeRegistry(clock), backups, audit::add, clock, this::nextId));
    }

    /**
     * Feature 013 (T027): the {@link TagService} of {@code tag_artifacts} on {@link #DEV} with
     * the 8.1 tag port on {@link #cli}, built like the one of {@link #service()}.
     */
    public TagService tagService() {
        CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT", DEV), clock);
        de.dadecker.inubit.mcp.domain.port.TagPort tags = tags(guard, runner(),
            new CliOutputClassifier(scrubber));
        DevelopmentPolicy policy = new DevelopmentPolicy(DEV, false, true, confirmation,
            Duration.ofMinutes(5), E2ePolicy.FORBIDDEN, Optional.empty(), false);
        return new TagService(new TagService.Dependencies(root, "acme",
            new DevelopmentGuard(new TargetResolver(List.of(DEV)), Map.of(DEV, policy)::get,
                node -> tags.checkAvailable(), gateWithoutClients(versions, detection, matrix)),
            node -> tags, node -> Optional.of(owner),
            node -> new ImportService.Account("jdoe", "inubit-dev-1.example.test"),
            new WriteChallengeRegistry(clock), audit::add, clock, this::nextId));
    }

    private de.dadecker.inubit.mcp.domain.port.TagPort tags(CredentialGuard guard,
        CliRunner runner, CliOutputClassifier classifier) {
        return new de.dadecker.inubit.mcp.adapter.cli.v81.V81TagAdapter(DEV,
            new CliExportRunner(server, credentials, guard, runner, classifier),
            new de.dadecker.inubit.mcp.adapter.cli.CliTagRunner(server, credentials, guard,
                runner, classifier), () -> { });
    }

    private CliRunner runner() {
        return TestCliRunners.forHost(cli, launched ? System.getenv()
            : Map.of("PATH", Platform.searchPath()), new CliResources("acme",
                PrivateFiles.forHost()),
            TestCliRunners.UNKNOWN_VERSIONS,
            de.dadecker.inubit.mcp.domain.port.ClientCheckLookup.NONE, writeLock);
    }

    /**
     * The 8.1 artifact port of {@link #DEV} on {@link #cli}, built like the one of
     * {@link #service()} (feature 008: {@link RepositoryStep} tests).
     */
    public ArtifactPort artifacts() {
        CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT", DEV),
            clock);
        CliRunner runner = runner();
        return new V81ArtifactAdapter(new CliExportRunner(server, credentials, guard, runner,
            new CliOutputClassifier(scrubber)), () -> { });
    }

    /**
     * Sets the effective {@code development.repository} of {@code node} (feature 008) for the
     * services created afterwards; every node starts read-only.
     */
    public ImportHarness repositoryWrite(NodeId node, boolean write) {
        if (write) {
            repositoryWrite.add(node);
        } else {
            repositoryWrite.remove(node);
        }
        return this;
    }

    private UUID nextId() {
        UUID id = UUID.randomUUID();
        ids.add(id);
        return id;
    }

    private InventoryPort inventory() {
        return new InventoryPort() {
            @Override
            public List<InventoryItem> listDiagrams(String owner) {
                return targetDiagrams.stream().map(name -> InventoryItem.diagram(DEV, name,
                    "technical", diagramGroup, owner)).toList();
            }

            @Override
            public DiagramDetail diagramDetail(String owner, String name) {
                throw new AssertionError("not used");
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
                return targetModules.stream().map(name -> new ModuleEntry(new InventoryItem(
                    DEV, InventoryKind.MODULE, name, "Assign", "Assign", owner,
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()),
                    Optional.empty(), Optional.empty(), new ConnectorFlags(false, false, false),
                    Optional.empty())).toList();
            }
        };
    }

    // --- scripting ---------------------------------------------------------------------------

    /** The next StartCLI call is an export of the diagram group from the fake server. */
    public ImportHarness exportGroup() {
        cli.expect("export --exportWorkflowUser '" + owner + "' --exportWorkflowType"
            + " 'technical' --exportWorkflowGroup '" + diagramGroup + "'")
            .then(spec -> write(ScriptedProcessLauncher.exportFile(spec),
                inubit.exportWorkflowGroup())).replying(EXPORT_OK, "", 0);
        return this;
    }

    /**
     * The next StartCLI call is a module export from the fake server; like the real StartCLI it
     * answers {@code 2-NOK: The module <name> not found} if the server has no such module.
     */
    public ImportHarness exportModule(String pluginType, String name) {
        cli.expect("export --exportModule '" + name + "' --exportModuleGroup '" + pluginType
            + "' --exportModuleUser '" + owner + "'")
            .answering(spec -> {
                if (!inubit.hasModule(name)) {
                    return new ScriptedProcessLauncher.Reply("JAVA_HOME is set\nPassword: \n"
                        + "EXECUTION ERROR\nInternal INUBIT error!\n2-NOK: The module " + name
                        + " not found\n", "", 1);
                }
                write(ScriptedProcessLauncher.exportFile(spec), inubit.exportModule(pluginType,
                    name));
                return new ScriptedProcessLauncher.Reply(MODULE_OK, "", 0);
            });
        return this;
    }

    /** The next StartCLI call is an export that fails (the spike's broken group). */
    public ImportHarness exportFails() {
        cli.expect("export ").replying("JAVA_HOME is set\nPassword: \n"
            + "2-NOK: Workflow group not found: " + diagramGroup + "\n", "", 1);
        return this;
    }

    /** The next StartCLI call is an import that the fake server applies. */
    public ImportHarness importApplied(String expectedOptions) {
        cli.expect(java.util.regex.Pattern.compile("^import --importFile '[^']+' "
            + java.util.regex.Pattern.quote(expectedOptions) + "$"))
            .capturingImportFile()
            .replyingWith(spec -> inubit.importArchive(read(
                ScriptedProcessLauncher.importFile(spec))));
        return this;
    }

    /** A workflow import for the user {@code jdoe}. */
    public ImportHarness importApplied() {
        return importApplied("--importWorkflow --importUser '" + owner
            + "' --returnProtocol");
    }

    /**
     * A restore of the inactive fixture workflows: the backed-up flag is imported with
     * {@code --importWorkflowInactive} (review m-b).
     */
    public ImportHarness importRestored() {
        return importApplied("--importWorkflow --importWorkflowInactive --importUser '" + owner
            + "' --returnProtocol");
    }

    /**
     * The next StartCLI call is {@code tag --tagMove '<tag>'} of the diagram group (T030); it
     * prints nothing and succeeds, or fails with {@code 2-NOK} if {@code fails}.
     */
    public ImportHarness tagMoved(String tag, boolean fails) {
        ScriptedProcessLauncher step = cli.expect("tag --tagMove '" + tag + "' --tagWorkflowGroup '"
            + diagramGroup + "' --tagWorkflowType 'technical' --tagUser '" + owner + "'");
        if (fails) {
            step.replying("JAVA_HOME is set\nPassword: \n2-NOK: Tag failed.\n", "", 1);
        } else {
            step.replying("tag_ok");
        }
        return this;
    }

    /**
     * The next StartCLI call is the history export of the diagram group (T030): its workflows
     * {@code Workflow-0001}, {@code Workflow-0002} and module {@code Module-0003}, whose current
     * versions carry {@code tag} unless named in {@code untagged}.
     */
    public ImportHarness historyExport(String tag, String... untagged) {
        java.util.Set<String> missing = java.util.Set.of(untagged);
        java.util.function.Function<String, String> version = name -> "<Version><versionNode>2"
            + "</versionNode>" + (missing.contains(name) ? "" : "<Tags><Tag>" + tag + "</Tag>"
                + "</Tags>") + "</Version><Version><versionNode>1</versionNode></Version>";
        String xml = "<VersionInformation><Workflows><WorkflowGroup Name=\"" + diagramGroup
            + "\"><Workflow Name=\"Workflow-0001\" Type=\"technical\">" + version.apply(
                "Workflow-0001") + "</Workflow><Workflow Name=\"Workflow-0002\""
            + " Type=\"technical\">" + version.apply("Workflow-0002") + "</Workflow>"
            + "</WorkflowGroup></Workflows><Modules><Module Name=\"Module-0003\">"
            + version.apply("Module-0003") + "</Module></Modules></VersionInformation>";
        cli.expect("export --exportWorkflowUser '" + owner + "' --exportWorkflowType"
            + " 'technical' --exportWorkflowGroup '" + diagramGroup + "' --includeHistory")
            .then(spec -> write(ScriptedProcessLauncher.exportFile(spec),
                de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures.zip(Map.of(
                    "versionHistory.xml", xml.getBytes(StandardCharsets.UTF_8)))))
            .replying("JAVA_HOME is set\nPassword: \n1-OK: Workflow group exported"
                + " successfully.\n", "", 0);
        return this;
    }

    /**
     * The next StartCLI call is the repository export of {@code path} from {@code node} (feature
     * 008); a path the node does not have fails like the recorded {@code Path not found}.
     */
    public ImportHarness exportRepository(FakeServer node, String path) {
        cli.expect("export --exportRepositoryPath '" + path + "'").answering(spec -> {
            Optional<byte[]> zip = node.exportRepository(path);
            if (zip.isEmpty()) {
                return new ScriptedProcessLauncher.Reply(
                    FakeProcessLauncher.fixtureText("export_repository_not_found.stdout"),
                    FakeProcessLauncher.fixtureText("export_repository_not_found.stderr")
                        .replace("//ibis:Root/jdoe/xsd/no-such-dir", "//ibis:"
                            + path.substring(1)), 1);
            }
            write(ScriptedProcessLauncher.exportFile(spec), zip.get());
            return new ScriptedProcessLauncher.Reply(DeployHarness.REPOSITORY_OK, "", 0);
        });
        return this;
    }

    /**
     * The next StartCLI call is a repository import into {@code /Root/<owner>} that {@code node}
     * applies (feature 008).
     */
    public ImportHarness importRepositoryApplied(FakeServer node) {
        cli.expect(java.util.regex.Pattern.compile("^import --importFile '[^']+'"
                + " --importRepositoryPath '/Root/" + owner + "'$"))
            .capturingImportFile()
            .replyingWith(spec -> node.importRepository(read(
                ScriptedProcessLauncher.importFile(spec)), owner));
        return this;
    }

    /** The next StartCLI call is an import that INUBIT refuses ({@code 1-NOK}). */
    public ImportHarness importRefused() {
        cli.expect("import ").replying("import_nok");
        return this;
    }

    // --- workspace ---------------------------------------------------------------------------

    public String workflow(String name) {
        return WorkspacePath.workflow(DEV.group(), owner, diagramGroup, name).toRelativePath()
            .toString().replace('\\', '/');
    }

    /** The directory of module {@code name}, whatever its plugin type. */
    public String moduleDirectory(String name) {
        try (Stream<Path> walk = Files.walk(root.resolve(DEV.group().value()))) {
            return walk.filter(Files::isDirectory)
                .filter(dir -> dir.getFileName().toString().equals(name))
                .map(dir -> root.relativize(dir).toString().replace('\\', '/')).findFirst()
                .orElseThrow();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void edit(String path, String from, String to) {
        try {
            Path file = root.resolve(path);
            String text = Files.readString(file, StandardCharsets.UTF_8);
            assertThat(text).as(path).contains(from);
            Files.writeString(file, text.replace(from, to), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String read(String path) {
        try {
            return Files.readString(root.resolve(path), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void write(String path, String content) {
        write(root.resolve(path), content.getBytes(StandardCharsets.UTF_8));
    }

    static void write(Path file, byte[] content) {
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static byte[] read(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Writes repository file {@code /Root/<owner>/<path>} into the workspace as an export would
     * (feature 008): {@code content} at {@code <group>/<owner>/repository/Root/<owner>/<path>}
     * and its {@code .meta} record with metadata of type {@code contentType}, version
     * {@code 1.0}. Nothing is committed.
     *
     * @return the workspace path of the file
     */
    public String repositoryFile(String path, String content, String contentType) {
        String repositoryPath = "/Root/" + owner + "/" + path;
        WorkspacePath file = WorkspacePath.repository(DEV.group(), owner, repositoryPath);
        String metadata = "<Property name=\"" + path.substring(path.lastIndexOf('/') + 1)
            + "\" type=\"RepositoryFile\" anonymousRead=\"true\" uuid=\"" + UUID.nameUUIDFromBytes(
                repositoryPath.getBytes(StandardCharsets.UTF_8)) + "\" path=\"" + repositoryPath
            + "\" contentType=\"" + contentType + "\" version=\"1.0\"><Description>Workspace"
            + " file</Description></Property>";
        String relative = file.toRelativePath().toString().replace('\\', '/');
        write(relative, content);
        write(root.resolve(file.metaPath()), MetaStore.serialize(Map.of("metadata", new String(
            XmlNormalizer.normalize(metadata.getBytes(StandardCharsets.UTF_8)),
            StandardCharsets.UTF_8))));
        return relative;
    }

    /** A request for the diagram group. */
    public ImportService.ImportRequest group(String reason) {
        return new ImportService.ImportRequest(DEV.value(), Optional.empty(),
            Optional.of(diagramGroup), List.of(), reason, Optional.empty(), Optional.empty());
    }

    /** The same request with a confirmation code. */
    public static ImportService.ImportRequest confirmed(ImportService.ImportRequest request,
        String code) {
        return new ImportService.ImportRequest(request.node(), request.owner(),
            request.diagramGroup(), request.modules(), request.repositoryPaths(),
            request.reason(), Optional.of(code), request.mcpClient(), request.tag());
    }

    /** A request for the repository paths {@code paths} of the owner (feature 008, T028). */
    public ImportService.ImportRequest repositoryPaths(String reason, String... paths) {
        return new ImportService.ImportRequest(DEV.value(), Optional.empty(), Optional.empty(),
            List.of(), List.of(paths), reason, Optional.empty(), Optional.empty(),
            Optional.empty());
    }

    /** The request for the diagram group with a tag (T030). */
    public ImportService.ImportRequest tagged(String reason, String tag) {
        return new ImportService.ImportRequest(DEV.value(), Optional.empty(),
            Optional.of(diagramGroup), List.of(), reason, Optional.empty(), Optional.empty(),
            Optional.of(tag));
    }

    /** The audit records of one capability. */
    public List<AuditRecord> audit(String capability) {
        return audit.stream().filter(record -> record.capability().equals(capability))
            .toList();
    }

    // --- feature 029: a new connector module -------------------------------------------------

    /** The plugin type of the module of {@link #writeNewConnector}. */
    public static final String CONNECTOR_TYPE = "REST Connector";

    /** A connector module written by {@link #writeNewConnector} and its generated secrets. */
    public record NewConnector(String name, String directory, String password, String keystore) {

        @Override
        public String toString() {
            return "NewConnector[" + directory + "]";
        }
    }

    /**
     * Writes a new connector module by hand: an index entry without {@code <WorkflowName>} and a
     * {@code module.xml} with one plain property, one {@code type="Password"} and one
     * {@code type="KeyStore"} property with generated values.
     */
    public NewConnector writeNewConnector(String name, boolean keystoreWithLineBreaks) {
        SecureRandom random = new SecureRandom();
        byte[] passwordBytes = new byte[18];
        byte[] keystoreBytes = new byte[600];
        random.nextBytes(passwordBytes);
        random.nextBytes(keystoreBytes);
        String password = Base64.getUrlEncoder().encodeToString(passwordBytes);
        Base64.Encoder encoder = keystoreWithLineBreaks
            ? Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
            : Base64.getEncoder();
        String keystore = encoder.encodeToString(keystoreBytes);
        String source = moduleDirectory("Module-0003");
        String directory = source.replace("/Assign/Module-0003", "/" + CONNECTOR_TYPE + "/" + name);
        write(directory + "/index.xml", read(source + "/index.xml")
            .replace("Module-0003", name)
            .replace("<PluginName>Assign<", "<PluginName>" + CONNECTOR_TYPE + "<"));
        write(directory + "/module.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<Properties version=\"4.1\">\n"
            + "  <Property name=\"Url\">https://partner.example.test/api</Property>\n"
            + "  <Property name=\"Password\" type=\"Password\">" + password + "</Property>\n"
            + "  <Property name=\"KeyStore\" type=\"KeyStore\">" + keystore + "</Property>\n"
            + "</Properties>\n");
        return new NewConnector(name, directory, password, keystore);
    }

    /** Lets {@code workflow} use module {@code name} in place of its module {@code replaced}. */
    public void bind(String workflow, String replaced, String name) {
        edit(workflow, ">" + replaced + "<", ">" + name + "<");
    }

    // --- feature 007: the order of a module's connections ------------------------------------

    /**
     * The connections ({@code moduleOutId/ConnectionId}) of a workflow module of
     * {@code grp-a.zip}, in this order, as the fake server stores its workflow file: indented
     * like the normalized archive after an import ({@code normalized}), else in one line as in
     * the fixture.
     */
    public static String connections(boolean normalized, String... keys) {
        StringBuilder text = new StringBuilder();
        for (String key : keys) {
            String[] parts = key.split("/");
            text.append(normalized ? "          " : "").append("<Connection moduleOutId=\"")
                .append(parts[0]).append("\">").append(normalized ? "\n            " : "")
                .append("<ConnectionId>").append(parts[1]).append("</ConnectionId>")
                .append(normalized ? "\n          " : "").append("</Connection>")
                .append(normalized ? "\n" : "");
        }
        return text.toString();
    }

    /**
     * {@code xml} (a workflow file of the fake server) with the two connections of
     * {@code Workflow-0001}/{@code Module-0002} ({@code 4/9}, {@code 3/6}) swapped, in either
     * form and either order; nothing else changes.
     */
    public static String swapModule0002(String xml) {
        for (boolean normalized : new boolean[] {true, false}) {
            String pair = connections(normalized, "4/9", "3/6");
            String swapped = connections(normalized, "3/6", "4/9");
            if (xml.contains(pair)) {
                return xml.replace(pair, swapped);
            }
            if (xml.contains(swapped)) {
                return xml.replace(swapped, pair);
            }
        }
        throw new IllegalStateException("the connections of Module-0002 are not in the file");
    }
}
