package de.dadecker.inubit.mcp;

import de.dadecker.inubit.mcp.adapter.AdapterGatewayFactory;
import de.dadecker.inubit.mcp.adapter.NodeSecrets;
import de.dadecker.inubit.mcp.adapter.PortSetRegistry;
import de.dadecker.inubit.mcp.adapter.ProfileSecrets;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec;
import de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchives;
import de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchives;
import de.dadecker.inubit.mcp.adapter.archive.v81.V81WorkflowArchives;
import de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceInspector;
import de.dadecker.inubit.mcp.adapter.aws.SsmParameterStore;
import de.dadecker.inubit.mcp.adapter.cli.CliClientProbe;
import de.dadecker.inubit.mcp.adapter.cli.CliConcurrencyLimiter;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliClientSelector;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.CliSystem;
import de.dadecker.inubit.mcp.adapter.cli.CliVersionProbe;
import de.dadecker.inubit.mcp.adapter.cli.HandshakeStartCliPinProbe;
import de.dadecker.inubit.mcp.adapter.cli.ProcessContainment;
import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ProcessRun;
import de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.SystemProcessLiveness;
import de.dadecker.inubit.mcp.adapter.cli.helper.HelperInstallation;
import de.dadecker.inubit.mcp.adapter.cli.v61.V61PortSet;
import de.dadecker.inubit.mcp.adapter.cli.v61.V61QueryRules;
import de.dadecker.inubit.mcp.adapter.cli.v74.V74PortSet;
import de.dadecker.inubit.mcp.adapter.cli.v74.V74Profile;
import de.dadecker.inubit.mcp.adapter.os.JnaDriveTypeApi;
import de.dadecker.inubit.mcp.adapter.os.NoJob;
import de.dadecker.inubit.mcp.adapter.os.OsPrivateFileSystem;
import de.dadecker.inubit.mcp.adapter.os.PosixSystem;
import de.dadecker.inubit.mcp.adapter.os.WindowsNetworkPaths;
import de.dadecker.inubit.mcp.adapter.os.WindowsSystem;
import de.dadecker.inubit.mcp.adapter.soap.SoapE2eClient;
import de.dadecker.inubit.mcp.adapter.git.GitCli;
import de.dadecker.inubit.mcp.adapter.xslt.SaxonXsltRunner;
import de.dadecker.inubit.mcp.application.ActionCatalog;
import de.dadecker.inubit.mcp.application.ArchiveExportAudit;
import de.dadecker.inubit.mcp.application.ArchiveExportService;
import de.dadecker.inubit.mcp.application.ArchiveFolderWriter;
import de.dadecker.inubit.mcp.application.ArtifactCheckService;
import de.dadecker.inubit.mcp.application.BackupStore;
import de.dadecker.inubit.mcp.application.ChangeAudit;
import de.dadecker.inubit.mcp.application.ChangeChallenges;
import de.dadecker.inubit.mcp.application.ChangeGuard;
import de.dadecker.inubit.mcp.application.ChangeLocks;
import de.dadecker.inubit.mcp.application.ConfirmationRegistry;
import de.dadecker.inubit.mcp.application.DeployGuard;
import de.dadecker.inubit.mcp.application.DeployService;
import de.dadecker.inubit.mcp.application.DeploymentLedger;
import de.dadecker.inubit.mcp.application.DevelopmentGuard;
import de.dadecker.inubit.mcp.application.DiagnosisService;
import de.dadecker.inubit.mcp.application.DiagramGroupTagger;
import de.dadecker.inubit.mcp.application.E2eTestService;
import de.dadecker.inubit.mcp.application.ExcerptPermit;
import de.dadecker.inubit.mcp.application.FanOut;
import de.dadecker.inubit.mcp.application.HealthService;
import de.dadecker.inubit.mcp.application.ImportService;
import de.dadecker.inubit.mcp.application.InventoryCache;
import de.dadecker.inubit.mcp.application.InventoryService;
import de.dadecker.inubit.mcp.application.LogFileWriter;
import de.dadecker.inubit.mcp.application.ManagementService;
import de.dadecker.inubit.mcp.application.ModelDetailService;
import de.dadecker.inubit.mcp.application.NodeDeployer;
import de.dadecker.inubit.mcp.application.NodeOverview;
import de.dadecker.inubit.mcp.application.NodeVersions;
import de.dadecker.inubit.mcp.application.RuntimeReadGuard;
import de.dadecker.inubit.mcp.application.RuntimeTransferService;
import de.dadecker.inubit.mcp.application.VersionGate;
import de.dadecker.inubit.mcp.application.PackageWriter;
import de.dadecker.inubit.mcp.application.PartnerAudit;
import de.dadecker.inubit.mcp.application.PartnerService;
import de.dadecker.inubit.mcp.application.ProcessControlService;
import de.dadecker.inubit.mcp.application.QueueEntryService;
import de.dadecker.inubit.mcp.application.RawOutputReport;
import de.dadecker.inubit.mcp.application.ReleaseDiscovery;
import de.dadecker.inubit.mcp.application.ReleasePlanner;
import de.dadecker.inubit.mcp.application.ResultLimiter;
import de.dadecker.inubit.mcp.application.SecretTiming;
import de.dadecker.inubit.mcp.application.ServerLogAudit;
import de.dadecker.inubit.mcp.application.ServerLogService;
import de.dadecker.inubit.mcp.application.ServerOperationService;
import de.dadecker.inubit.mcp.application.ServerSettingsService;
import de.dadecker.inubit.mcp.application.TagAdministrationService;
import de.dadecker.inubit.mcp.application.TagService;
import de.dadecker.inubit.mcp.application.TargetFolderRules;
import de.dadecker.inubit.mcp.application.TargetResolver;
import de.dadecker.inubit.mcp.application.UpdateStatus;
import de.dadecker.inubit.mcp.application.UserReadService;
import de.dadecker.inubit.mcp.application.WorkspaceService;
import de.dadecker.inubit.mcp.application.WriteChallengeRegistry;
import de.dadecker.inubit.mcp.application.WriteGuard;
import de.dadecker.inubit.mcp.application.knowledge.KnowledgeAnnouncement;
import de.dadecker.inubit.mcp.application.knowledge.KnowledgeAudit;
import de.dadecker.inubit.mcp.application.knowledge.KnowledgeDirectory;
import de.dadecker.inubit.mcp.application.knowledge.KnowledgeLimits;
import de.dadecker.inubit.mcp.application.knowledge.KnowledgeService;
import de.dadecker.inubit.mcp.application.knowledge.NoteRefs;
import de.dadecker.inubit.mcp.application.nodetools.ClusterNodeService;
import de.dadecker.inubit.mcp.application.nodetools.IoLogService;
import de.dadecker.inubit.mcp.application.nodetools.LeaseScheduler;
import de.dadecker.inubit.mcp.application.nodetools.LeaseStore;
import de.dadecker.inubit.mcp.application.nodetools.LogLevelAudit;
import de.dadecker.inubit.mcp.application.nodetools.LogLevelService;
import de.dadecker.inubit.mcp.application.nodetools.NodeConfigService;
import de.dadecker.inubit.mcp.application.nodetools.NodeLogLevelLocks;
import de.dadecker.inubit.mcp.application.nodetools.ProcessLiveness;
import de.dadecker.inubit.mcp.config.ConfigLocation;
import de.dadecker.inubit.mcp.config.ConfirmationMode;
import de.dadecker.inubit.mcp.config.CredentialNames;
import de.dadecker.inubit.mcp.config.CredentialStore;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.ParameterStore;
import de.dadecker.inubit.mcp.config.ProfileConfig;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.DeployMode;
import de.dadecker.inubit.mcp.domain.model.DevelopmentPolicy;
import de.dadecker.inubit.mcp.domain.model.Durations;
import de.dadecker.inubit.mcp.domain.model.E2ePolicy;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ProfileInfo;
import de.dadecker.inubit.mcp.domain.model.StageChain;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.WritePolicy;
import de.dadecker.inubit.mcp.domain.model.node.Lease;
import de.dadecker.inubit.mcp.domain.model.node.LeaseAttempt;
import de.dadecker.inubit.mcp.domain.model.node.LeaseOwner;
import de.dadecker.inubit.mcp.domain.model.node.LeaseState;
import de.dadecker.inubit.mcp.domain.port.ClientSelectionPort;
import de.dadecker.inubit.mcp.domain.port.ClientVersionPort;
import de.dadecker.inubit.mcp.domain.port.E2ePort;
import de.dadecker.inubit.mcp.domain.port.GatewayFactory;
import de.dadecker.inubit.mcp.domain.port.LeaseView;
import de.dadecker.inubit.mcp.domain.port.NetworkPathProbe;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import de.dadecker.inubit.mcp.infra.AuditLog;
import de.dadecker.inubit.mcp.infra.ClockProvider;
import de.dadecker.inubit.mcp.infra.ResultJson;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpServerFactory;
import de.dadecker.inubit.mcp.mcp.ResultMapper;
import de.dadecker.inubit.mcp.mcp.SchemaResources;
import de.dadecker.inubit.mcp.mcp.ToolHandler;
import de.dadecker.inubit.mcp.mcp.UpdateNotice;
import de.dadecker.inubit.mcp.mcp.tools.CheckArtifactsTool;
import de.dadecker.inubit.mcp.mcp.tools.ExportArchivesTool;
import de.dadecker.inubit.mcp.mcp.tools.ExportArtifactsTool;
import de.dadecker.inubit.mcp.mcp.tools.FindPartnersTool;
import de.dadecker.inubit.mcp.mcp.tools.FindProcessesTool;
import de.dadecker.inubit.mcp.mcp.tools.GetHealthTool;
import de.dadecker.inubit.mcp.mcp.tools.GetServerSettingsTool;
import de.dadecker.inubit.mcp.mcp.tools.GetInventoryItemTool;
import de.dadecker.inubit.mcp.mcp.tools.GetNodeConfigTool;
import de.dadecker.inubit.mcp.mcp.tools.DeployReleaseTool;
import de.dadecker.inubit.mcp.mcp.tools.DownloadServerLogTool;
import de.dadecker.inubit.mcp.mcp.tools.ImportArtifactsTool;
import de.dadecker.inubit.mcp.mcp.tools.KillProcessTool;
import de.dadecker.inubit.mcp.mcp.tools.ListClusterNodesTool;
import de.dadecker.inubit.mcp.mcp.tools.ListInventoryTool;
import de.dadecker.inubit.mcp.mcp.tools.ReadIoLogTool;
import de.dadecker.inubit.mcp.mcp.tools.ReadKnowledgeTool;
import de.dadecker.inubit.mcp.mcp.tools.RecordKnowledgeTool;
import de.dadecker.inubit.mcp.mcp.tools.ListNodesTool;
import de.dadecker.inubit.mcp.mcp.tools.ManageTagsTool;
import de.dadecker.inubit.mcp.mcp.tools.OperateServerTool;
import de.dadecker.inubit.mcp.mcp.tools.QueryLogsTool;
import de.dadecker.inubit.mcp.mcp.tools.ReadQueueEntryTool;
import de.dadecker.inubit.mcp.mcp.tools.ReadModelDetailsTool;
import de.dadecker.inubit.mcp.mcp.tools.ReadUsersTool;
import de.dadecker.inubit.mcp.mcp.tools.ResetTemporaryLogLevelTool;
import de.dadecker.inubit.mcp.mcp.tools.RestoreBackupTool;
import de.dadecker.inubit.mcp.mcp.tools.SetActiveTool;
import de.dadecker.inubit.mcp.mcp.tools.SetTemporaryLogLevelTool;
import de.dadecker.inubit.mcp.mcp.tools.RunE2eTestTool;
import de.dadecker.inubit.mcp.mcp.tools.TagArtifactsTool;
import de.dadecker.inubit.mcp.mcp.tools.TransferRuntimeDataTool;
import de.dadecker.inubit.mcp.mcp.tools.RestartProcessTool;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Composition root: builds the shared components from a validated configuration and the tool
 * handlers on top of them. This is the only place that knows the concrete adapters.
 *
 * <p><b>Extension point:</b> each user-story phase adds its handlers in {@link #toolHandlers()}
 * (US1: {@code list_nodes}, {@code get_health}; US2: {@code find_processes},
 * {@code query_logs}; US3: {@code list_inventory}, {@code get_inventory_item}; feature 003:
 * {@code export_artifacts}, only if a node may use a StartCLI client home (feature 017: for
 * some version, {@link ClientSelectionPort#anyCandidate}), and {@code check_artifacts};
 * feature 015: {@code export_archives} under the same condition as {@code export_artifacts};
 * feature 020: {@code read_queue_entry} only if {@link #anyQueueEntryReadNode()}; feature 021:
 * {@code download_server_log} only if {@link #anyServerLogNode()}; feature 024:
 * {@code list_cluster_nodes} only if {@link #anyClusterNodesNode()}, {@code read_io_log} only if
 * {@link #anyIoLogNode()}, {@code get_node_config} only if {@link #anyNodeConfigNode()}).
 * Feature 012 (research D-12): the read tools other than {@code list_nodes}, {@code get_health}
 * and {@code check_artifacts} are announced only if some node may run their capability
 * ({@link #possiblyCapable}).
 * The write tools
 * of US4 ({@code restart_process}, {@code kill_process}) are added only if
 * {@link #anyWriteEnabled()} (contracts/mcp-tools.md, Story 4 / AS 6); their service, the write
 * guard and the audit log ({@code auditDirectory}, written only on a write call) are built in any
 * case. Feature 024 (research D-6): {@code set_temporary_log_level} and
 * {@code reset_temporary_log_level} after them, only if {@link #anyLogLevelNode()}. Feature
 * 004: {@code import_artifacts}, {@code restore_backup}, {@code set_active} and
 * {@code tag_artifacts} only if {@link #anyDevelopmentNode()} ({@code restore_backup} also if
 * {@link #anyDeploymentTarget()}, feature 005), {@code run_e2e_test} only if
 * {@link #anyE2eNode()} (its SOAP clients are created per node on first use); their services
 * share one
 * challenge registry and the audit log; the import service uses the check service and keeps
 * its backups in
 * {@code <home>/.inubit-mcp/<profile>/backups} (created on the first import), {@code <home>}
 * being the home handed to the constructor (feature 023). Feature 009 (research
 * D-12): these conditions ignore nodes pinned to a version on which the tool's capability is
 * unsupported ({@link #possiblyCapable}); {@code deploy_release} needs such a target node.
 *
 * <p>The JVM shutdown hook that stops StartCLI work is registered as the last step of the
 * constructor, so that a failing constructor leaves no hook behind (US3 re-review N2). Feature
 * 024 (research D-17): it first resets the open log-level leases of this instance
 * ({@link #resetLeasesOnShutdown()}).
 */
final class Wiring implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(Wiring.class);
    /**
     * The least time stopping the lease scheduler waits: a running tick holds the store lock at
     * most {@code LogLevelService.STORE_WAIT}.
     */
    private static final Duration SCHEDULER_STOP = Duration.ofSeconds(2);

    private final ProfileInfo profile;
    /** Feature 012 (research D-12): the capability matrix, injectable for tests. */
    private final CapabilityMatrix matrix;
    private final SecretScrubber scrubber;
    private final List<EffectiveNodeConfig> servers;
    private final TargetResolver targets;
    private final FanOut fanOut;
    private final ResultLimiter limiter;
    private final ClockProvider clock;
    private final AdapterGatewayFactory gateways;
    /** Feature 009: the StartCLI client probe for {@code get_health} and the version gate. */
    private final ClientVersionPort clientVersions;
    /** Feature 009 (research D-9): the {@code list_nodes} view with the version state. */
    private final NodeOverview overview;
    private final HealthService health;
    /** Feature 016: the last update check, shown by {@code get_health}. */
    private final UpdateStatus updateStatus = new UpdateStatus();
    private final DiagnosisService diagnosis;
    private final InventoryService inventory;
    /** Feature 018: offered where partner management is possibly available (FR-001). */
    private final FindPartnersTool findPartners;
    private final ProcessControlService processControl;
    /** Feature 022 (US4): announced where some node has write access, as restart_process. */
    private final OperateServerTool operateServer;
    /** Feature 022 (US4): announced as {@link #operateServer}. */
    private final ManageTagsTool manageTags;
    /** Feature 022 (US5): announced where some group has {@code administration.runtimeData}. */
    private final TransferRuntimeDataTool transferRuntimeData;
    /** Feature 020: built for every configuration; announced only under its opt-in. */
    private final ReadQueueEntryTool readQueueEntry;
    private final ClientSelectionPort clientSelection;
    /** Feature 022 (research D-2): the tool actions of the coverage gate; stories add theirs. */
    private final ActionCatalog actions = new ActionCatalog(Stream.of(
        Stream.of(ServerSettingsService.SPEC), UserReadService.SPECS.stream(),
        ModelDetailService.SPECS.stream(), ArchiveExportService.SPECS.stream(),
        ServerOperationService.SPECS.stream(), TagAdministrationService.SPECS.stream(),
        Stream.of(RuntimeTransferService.LIST_BLOCKED, RuntimeTransferService.EXPORT_SPEC,
            RuntimeTransferService.RESUME_SPEC, RuntimeTransferService.DELETE_BLOCKED_SPEC))
        .flatMap(specs -> specs).toList());
    private final ExportArtifactsTool exportArtifacts;
    /** Feature 015: offered under the condition of {@code export_artifacts} (research R-16). */
    private final ExportArchivesTool exportArchives;
    private final CheckArtifactsTool checkArtifacts;
    /** Feature 021: built for every configuration; announced as {@link #anyServerLogNode()}. */
    private final DownloadServerLogTool downloadServerLog;
    /** Feature 022 (US1): announced where some node may read the server settings. */
    private final GetServerSettingsTool getServerSettings;
    /** Feature 022 (US2): announced where some node may read the user directory. */
    private final ReadUsersTool readUsers;
    /** Feature 022 (US3): announced where some node may read the model details. */
    private final ReadModelDetailsTool readModelDetails;
    /** Feature 024: built for every configuration; announced as {@link #anyClusterNodesNode()}. */
    private final ListClusterNodesTool listClusterNodes;
    /** Feature 024: built for every configuration; announced as {@link #anyIoLogNode()}. */
    private final ReadIoLogTool readIoLog;
    /** Feature 024: built for every configuration; announced as {@link #anyNodeConfigNode()}. */
    private final GetNodeConfigTool getNodeConfig;
    /**
     * Feature 019 (research D-7): the credentials of every node of the profile; feature 021
     * (research D-11): also masked in the excerpt of {@code download_server_log}.
     */
    private final ProfileSecrets profileSecrets;
    /** Feature 019: the profile's local knowledge, read with all its credentials known (D-7). */
    private final KnowledgeService knowledge;
    private final boolean knowledgeRecording;
    private final ImportArtifactsTool importArtifacts;
    private final RestoreBackupTool restoreBackup;
    /** Feature 005: the stage chain of the configuration (empty: none). */
    private final StageChain chain;
    private final SetActiveTool setActive;
    private final TagArtifactsTool tagArtifacts;
    private final RunE2eTestTool runE2eTest;
    /** Feature 005: offered if a group receives deployments. */
    private final Optional<DeployReleaseTool> deployRelease;
    /** The SOAP test clients, created on first use per node and closed with the wiring. */
    private final Map<NodeId, SoapE2eClient> e2eClients = new java.util.concurrent
        .ConcurrentHashMap<>();
    private final CliResources cliResources;
    private final Thread cleanupHook;
    /** Feature 024 (research D-12, D-16, D-17): the profile's temporary log-level leases. */
    private final LeaseStore leaseStore;
    private final LeaseScheduler leaseScheduler;
    private final LogLevelService logLevels;
    private final ProcessLiveness liveness;
    /** The {@code cliTimeout} of each configured server; a lease of any other is never reset. */
    private final Map<NodeId, Duration> cliTimeouts = new HashMap<>();
    /** Whether {@link #startLeases()} ran, so that {@link #close()} resets the leases. */
    private final AtomicBoolean leasesStarted = new AtomicBoolean();
    /** The first {@link #resetLeasesOnShutdown()}; later calls wait for it. */
    private final AtomicReference<CompletableFuture<Void>> leaseReset = new AtomicReference<>();
    /** Feature 015 (research R-9): the configuration roots an archive target stays out of. */
    private final ConfigLocation configLocation;
    /** Feature 023 (research D-6a): the locations derived from the handed-in home. */
    private final HomeLocations homeLocations;
    /**
     * Feature 015 (research R-10): tells whether a drive letter is a mapped network drive; the
     * native API is loaded only on Windows, on the first drive letter asked.
     */
    private final NetworkPathProbe networkPathProbe;

    /**
     * @param config  a configuration that {@code ConfigValidator} reported no errors for
     * @param credentialStore the credential store of the running system (feature 011); nothing is
     *     read here
     * @param exists  file-system check for the CLI availability of {@code list_nodes}
     * @param windows whether the server runs on Windows ({@code startcli.bat})
     * @param configLocation the default configuration directory and the configuration file in use
     *     (feature 015, research R-9)
     * @param userHome the home below which the per-profile state lies
     *     ({@code <home>/.inubit-mcp}); the caller's, never the process's
     */
    Wiring(ProfileConfig config, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock, Predicate<Path> exists, boolean windows,
        ConfigLocation configLocation, Path userHome) {
        this(config, credentialStore, scrubber, clock, exists, windows, new SystemProcessLauncher(),
            System.getenv(), SsmParameterStore::new, configLocation, userHome);
    }

    /**
     * As above, with the launcher of StartCLI and the environment its allowlist is copied from
     * (tests replace StartCLI with a fake).
     */
    Wiring(ProfileConfig config, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock, Predicate<Path> exists, boolean windows, ProcessLauncher launcher,
        Map<String, String> environment, ConfigLocation configLocation, Path userHome) {
        this(config, credentialStore, scrubber, clock, exists, windows, launcher, environment,
            SsmParameterStore::new, configLocation, userHome);
    }

    /**
     * As above, with the Parameter Store of the AWS nodes (feature 010), created only if a node
     * reads its secrets from it; nothing is fetched here (FR-006a). StartCLI's processes count as
     * contained ({@link NoJob}): tests never bind their JVM to a job.
     */
    Wiring(ProfileConfig config, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock, Predicate<Path> exists, boolean windows, ProcessLauncher launcher,
        Map<String, String> environment, Supplier<ParameterStore> parameterStore,
        ConfigLocation configLocation, Path userHome) {
        this(config, credentialStore, scrubber, clock, exists, windows, launcher, environment,
            parameterStore, configLocation, userHome, new NoJob());
    }

    /** As above, with a capability matrix other than the production one (tests, feature 012). */
    Wiring(ProfileConfig config, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock, Predicate<Path> exists, boolean windows, ProcessLauncher launcher,
        Map<String, String> environment, Supplier<ParameterStore> parameterStore,
        ConfigLocation configLocation, Path userHome, CapabilityMatrix matrix) {
        this(config, credentialStore, scrubber, clock, exists, windows, launcher, environment,
            parameterStore, configLocation, userHome, new NoJob(), OsPrivateFileSystem.forHost(),
            matrix);
    }

    /**
     * As above, with the containment of StartCLI's processes that {@code Launcher} set up once for
     * the process (feature 013, research R-7): the StartCLI runner refuses to start StartCLI while
     * it is unavailable. The runner's system queries are those of the platform ({@code windows}).
     */
    Wiring(ProfileConfig config, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock, Predicate<Path> exists, boolean windows, ProcessLauncher launcher,
        Map<String, String> environment, Supplier<ParameterStore> parameterStore,
        ConfigLocation configLocation, Path userHome, ProcessContainment containment) {
        this(config, credentialStore, scrubber, clock, exists, windows, launcher, environment,
            parameterStore, configLocation, userHome, containment, OsPrivateFileSystem.forHost());
    }

    /**
     * As above, with the private file system that {@code Launcher} uses too (feature 013,
     * FR-007): the export and import directories and the audit directory and log are created
     * through it.
     */
    Wiring(ProfileConfig config, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock, Predicate<Path> exists, boolean windows, ProcessLauncher launcher,
        Map<String, String> environment, Supplier<ParameterStore> parameterStore,
        ConfigLocation configLocation, Path userHome, ProcessContainment containment,
        PrivateFileSystem privateFiles) {
        this(config, credentialStore, scrubber, clock, exists, windows, launcher, environment,
            parameterStore, configLocation, userHome, containment, privateFiles,
            CapabilityMatrix.production());
    }

    /** As above, with the capability matrix of the INUBIT versions (feature 012). */
    Wiring(ProfileConfig config, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock, Predicate<Path> exists, boolean windows, ProcessLauncher launcher,
        Map<String, String> environment, Supplier<ParameterStore> parameterStore,
        ConfigLocation configLocation, Path userHome, ProcessContainment containment,
        PrivateFileSystem privateFiles, CapabilityMatrix matrix) {
        this(config, credentialStore, scrubber, clock, exists, windows, launcher, environment,
            parameterStore, configLocation, userHome, containment, privateFiles, matrix,
            InterfaceCoverage.production());
    }

    /** As above, with the coverage list the version gate admits calls by (tests, feature 022). */
    Wiring(ProfileConfig config, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock, Predicate<Path> exists, boolean windows, ProcessLauncher launcher,
        Map<String, String> environment, Supplier<ParameterStore> parameterStore,
        ConfigLocation configLocation, Path userHome, ProcessContainment containment,
        PrivateFileSystem privateFiles, CapabilityMatrix matrix, InterfaceCoverage coverage) {
        Objects.requireNonNull(containment, "containment");
        Objects.requireNonNull(privateFiles, "privateFiles");
        this.configLocation = Objects.requireNonNull(configLocation, "configLocation");
        Objects.requireNonNull(userHome, "userHome");
        this.networkPathProbe = new WindowsNetworkPaths(windows, JnaDriveTypeApi::new);
        this.profile = config.profileInfo();
        this.matrix = matrix;
        this.scrubber = scrubber;
        // 002 research D-8: the export directories carry the profile name
        // feature 013 (FR-007): the export and import directories are private on every platform
        this.cliResources = new CliResources(profile.name(), privateFiles);
        // feature 024 (research D-17): the open leases are reset before StartCLI work is stopped
        this.cleanupHook = new Thread(this::shutdownHook, "inubit-mcp-cli-cleanup");
        Terminology terms = profile.terminology();
        this.servers = config.effectiveNodes();
        this.targets = new TargetResolver(servers.stream().map(EffectiveNodeConfig::id).toList(),
            terms);
        this.fanOut = new FanOut();
        this.limiter = new ResultLimiter(config.resultLimits().maxItems(),
            config.resultLimits().maxChars());
        this.clock = clock;
        Map<NodeId, EffectiveNodeConfig> byId = new HashMap<>();
        servers.forEach(server -> byId.put(server.id(), server));
        // feature 009 (research D-4): the per-node version state, fed by the adapters
        NodeVersions versions = new NodeVersions(clock.clock(),
            id -> byId.get(id).versionLine(), id -> byId.get(id).inventory().cacheTtl());
        // feature 017 (research D-4): StartCLI is chosen per call by the effective version; a
        // write's process is started under the node's write lock (FR-018, research D-24)
        CliSystem cliSystem = windows ? new WindowsSystem() : new PosixSystem();
        CliRunner cliRunner = new CliRunner(launcher, environment, windows, cliSystem,
            containment, cliResources, new HandshakeStartCliPinProbe(),
            versions::effectiveVersion, versions, versions);
        // feature 009 (research D-16): the 8.1 port set, as default for every version; feature
        // 017 (research D-14): explicitly for 9.0 too; feature 012 (research D-4): the 6.1 port
        // set and health port, CLI-only (no REST client); feature 025 (research D-5): after it
        // the 7.4 port set, CLI-only: the 6.1 process query and health ports and query rules
        // with the 7.4 profile (T031, T032, FR-024), every other port refusing
        Map<NodeId, NodeSecrets> secrets = secrets(servers,
            CredentialNames.allLoginCandidates(config), credentialStore, scrubber, clock,
            parameterStore);
        // one client-option probe for all 6.1 and 7.4 nodes and one concurrency limiter for
        // every node's StartCLI sessions and queue-entry helpers (D-8, D-9; feature 020 research
        // D-17)
        CliClientProbe clientOptions = new CliClientProbe(cliRunner, byId::get, matrix,
            clock.clock());
        CliConcurrencyLimiter cliLimiter = new CliConcurrencyLimiter(matrix);
        // feature 020 (research D-17): the queue-entry helper of the 8.1/9.0 port set runs on
        // the runner's host (environment, system, containment, private resources) and takes its
        // StartCLI slot from that limiter; credentials and guard are the node's (port set)
        HelperInstallation.Host helperHost = new HelperInstallation.Host(windows, environment,
            cliSystem, containment, cliResources, Path.of(System.getProperty("java.io.tmpdir")));
        PortSetRegistry portSets = PortSetRegistry.v81Default(helperHost,
            new ProcessRun(launcher, cliResources), cliLimiter);
        this.gateways = new AdapterGatewayFactory(servers, secrets, scrubber, clock.clock(),
            cliRunner, versions, portSets.withV90()
                .register(V61PortSet.RANGE, V61PortSet.factory(clientOptions, cliLimiter),
                    V61QueryRules.INSTANCE, V61PortSet.cliHealth(clientOptions, cliLimiter))
                .register(V74PortSet.RANGE, V74PortSet.factory(clientOptions, cliLimiter),
                    new V61QueryRules(V74Profile.PROFILE),
                    V74PortSet.cliHealth(clientOptions, cliLimiter)));
        // feature 009 (research D-7): the StartCLI client probe, on the same runner so that a
        // shutdown also stops a running probe
        this.clientVersions = new CliVersionProbe(cliRunner, byId::get);
        // feature 009 (FR-002): get_health and the gate probe the client of nodes with StartCLI
        // installed; outside get_health the probe is bounded by the node's cliTimeout. Feature
        // 017 (research D-7): the client of a node is chosen by the version at hand
        ClientSelectionPort clientSelection =
            new CliClientSelector(cliRunner, byId::get, exists, windows);
        this.clientSelection = clientSelection;
        // feature 022 (research D-2): the coverage list of the gate, loaded (and checked) at start
        VersionGate versionGate = new VersionGate(versions, gateways, matrix, clientVersions,
            clientSelection, id -> byId.get(id).cliTimeout(), terms,
            servers.stream().anyMatch(server -> !server.cliSources().clients().isEmpty()),
            coverage);
        Map<NodeId, Duration> timeouts = new HashMap<>();
        servers.forEach(server -> timeouts.put(server.id(), server.timeout()));
        // feature 011 (research R-8): get_health names the credential store a read waits for
        Map<NodeId, String> stores = new HashMap<>();
        servers.stream().filter(server -> !server.secretPlan().aws())
            .forEach(server -> stores.put(server.id(), credentialStore.kind().displayName()));
        // feature 024 (FR-045, research D-12, D-23): the profile's lease store below
        // <home>/.inubit-mcp/<profile>/log-levels (created on the first lease); get_health reads it
        Path leaseDirectory = LeaseStore.defaultDirectory(userHome, profile.name());
        this.leaseStore = new LeaseStore(leaseDirectory, privateFiles, clock.clock());
        this.health = new HealthService(gateways, targets, fanOut, timeouts::get, clock.clock(),
            versionGate, versions, clientVersions, clientSelection,
            id -> Optional.ofNullable(stores.get(id)), leaseStore);
        Map<NodeId, Duration> hangingThresholds = new HashMap<>();
        servers.forEach(server -> hangingThresholds.put(server.id(), server.hangingThreshold()));
        // feature 010/011 (research R-8, FR-008): a fan-out branch waits for its node's first
        // read as long as its store may take, but only while the credentials are not held
        Map<NodeId, Duration> fetchWaits = new HashMap<>();
        secrets.forEach((id, nodeSecrets) -> fetchWaits.put(id, nodeSecrets.timeout()));
        SecretTiming secretTiming = new SecretTiming(fetchWaits,
            id -> secrets.get(id).held().isPresent(), stores);
        this.diagnosis = new DiagnosisService(gateways, targets, fanOut, limiter, timeouts::get,
            id -> byId.get(id).cliTimeout(), hangingThresholds::get, clock.clock(),
            ResultJson::size, versionGate, secretTiming);
        // feature 022 (US1): the settings reads, gated per part by the coverage list (D-2)
        this.getServerSettings = new GetServerSettingsTool(new ServerSettingsService(gateways,
            targets, fanOut, limiter, timeouts::get, id -> byId.get(id).cliTimeout(),
            versionGate, secretTiming)::read, updateStatus::current);
        // feature 022 (US2): the user reads of one server, gated per view by the coverage list
        this.readUsers = new ReadUsersTool(new UserReadService(targets, versionGate,
            gateways::userDirectory));
        // feature 020 (FR-011): the configured credentials are replaced before the masking
        this.readQueueEntry = new ReadQueueEntryTool(new QueueEntryService(targets,
            id -> byId.get(id).queueEntryRead(), versionGate, gateways::processes,
            gateways::queueEntryContent, scrubber::scrub));
        // feature 018 (research D-6): the partner reads use dedicated scopes of the same cache
        InventoryCache inventoryCache =
            new InventoryCache(clock.clock(), id -> byId.get(id).inventory().cacheTtl());
        // feature 018 (FR-020): every call audited in the shared audit log
        AuditLog audit = new AuditLog(config.auditDirectory(), scrubber, privateFiles);
        PartnerAudit.Dependencies partnerAudits = new PartnerAudit.Dependencies(audit,
            clock.clock(), profile.name(), UUID::randomUUID);
        PartnerService partners = new PartnerService(gateways, targets, fanOut, limiter,
            inventoryCache, id -> byId.get(id).inventory().owner(), timeouts::get,
            id -> byId.get(id).cliExportTimeout(), ResultJson::size, terms, versionGate,
            secretTiming, partnerAudits);
        // feature 026 (research D-4): the management index uses the same cache
        ManagementService management = new ManagementService(gateways, inventoryCache,
            versionGate, timeouts::get, clock.clock());
        // feature 018 (FR-015): a technical workflow's partner usage reads through partners;
        // feature 026 (FR-001): a found module's management section through management
        this.inventory = new InventoryService(gateways, targets, fanOut, limiter, inventoryCache,
            id -> byId.get(id).inventory().owner(), timeouts::get,
            id -> byId.get(id).cliExportTimeout(), id -> byId.get(id).cliTimeout(),
            CliRunner.KILL_GRACE.multipliedBy(2), ResultJson::size, terms, versionGate,
            secretTiming, partners, management);
        // feature 022 (US3): one module or the libraries of one server, gated per action;
        // feature 026 (FR-009): a module's management section through the same cache
        this.readModelDetails = new ReadModelDetailsTool(new ModelDetailService(targets,
            versionGate, gateways::modelDetails, gateways::inventory, inventoryCache,
            id -> byId.get(id).inventory().owner(), management));
        // feature 010 (research R-16): built per lookup, so that the account of an AWS node is
        // the username fetched after startup; a lookup never fetches. Unknown ids give null,
        // which the guard treats as no write access
        Function<NodeId, WritePolicy> policies = id -> byId.containsKey(id)
            ? policy(byId.get(id), secrets.get(id)) : null;
        // feature 019 (research D-7, option A): notes are shown only with every configured
        // credential of the profile known; a tool call waits as long as the slowest store. With
        // recording on, notes are written under the knowledge lock and audited in the shared log
        // (D-10); with it off the service is read-only
        this.profileSecrets = new ProfileSecrets(secrets, scrubber);
        this.knowledgeRecording = config.knowledge().recording();
        this.knowledge = new KnowledgeService(
            new KnowledgeDirectory(config.knowledge().directory(), privateFiles, clock.clock()),
            profileSecrets, new NoteRefs(new SecureRandom()), profileSecrets.timeout(),
            knowledgeRecording ? new KnowledgeService.Writing(privateFiles, clock.clock(),
                new KnowledgeAudit.Dependencies(audit, clock.clock(), profile.name(),
                    UUID::randomUUID)) : null);
        WriteGuard writeGuard = new WriteGuard(targets, policies, gateways, versionGate);
        this.processControl = new ProcessControlService(writeGuard, policies,
            gateways, new ConfirmationRegistry(clock.clock()), audit, clock.clock(),
            UUID::randomUUID, profile.name());
        this.findPartners = new FindPartnersTool(partners, partnerAudits);
        // feature 003: the workspace history uses the system git (not the StartCLI launcher)
        Path workspace = config.workspace();
        this.exportArtifacts = new ExportArtifactsTool(new WorkspaceService(workspace,
            new GitCli(workspace, profile.name(), new SystemProcessLauncher(), environment,
                privateFiles),
            new ArchiveCodec(), gateways::artifacts, gateways::inventory, versionGate), targets,
            id -> byId.get(id).inventory().owner(), limiter);
        // feature 015: the archives go to a user-chosen local folder outside the server's
        // directories (research R-9); production only with archives.productionOptIn (R-15);
        // the shared audit log
        TargetFolderRules folders = new TargetFolderRules(userHome, workspace,
            config.auditDirectory(), configLocation.roots(), environment, networkPathProbe,
            windows);
        this.exportArchives = new ExportArchivesTool(new ArchiveExportService(targets,
            id -> byId.get(id).inventory().owner(), id -> policies.apply(id).account(),
            id -> byId.get(id).production(), id -> byId.get(id).archivesProductionOptIn(),
            folders, gateways::artifacts, new V81WorkflowArchives(), versionGate,
            new ArchiveFolderWriter(), limiter, new ArchiveExportAudit.Dependencies(audit,
                clock.clock(), profile.name(), UUID::randomUUID)));
        // feature 021: the server logs go to a user-chosen folder under the same folder rules,
        // within the node's cliExportTimeout; the excerpt is masked with the credentials of every
        // node (research D-11, as for the local knowledge); the shared audit log
        this.downloadServerLog = new DownloadServerLogTool(new ServerLogService(targets,
            id -> byId.get(id).serverLogRead(), id -> policies.apply(id).account(), folders,
            versionGate, gateways, id -> byId.get(id).cliExportTimeout(), profileSecrets,
            profileSecrets.timeout(), new ExcerptPermit(), new LogFileWriter(),
            new ServerLogAudit.Dependencies(audit, clock.clock(), profile.name(),
                UUID::randomUUID), clock.clock(), System::nanoTime)::download);
        // feature 024 (FR-010): the cluster's node list through the INUBIT client helper of the
        // node's port set, within the node's cliTimeout
        this.listClusterNodes = new ListClusterNodesTool(new ClusterNodeService(targets,
            id -> byId.get(id).nodeStatusRead(), versionGate, gateways,
            id -> byId.get(id).cliTimeout(), System::nanoTime)::list);
        // feature 024 (FR-020 ... FR-023): the I/O log through the same helper, the listing within
        // the node's cliTimeout, a message within its cliExportTimeout; the configured credentials
        // are replaced before the masking (as for read_queue_entry)
        this.readIoLog = new ReadIoLogTool(new IoLogService(targets,
            id -> byId.get(id).ioLogRead(), versionGate, gateways,
            id -> byId.get(id).cliTimeout(), id -> byId.get(id).cliExportTimeout(),
            scrubber::scrub, System::nanoTime)::read);
        // feature 024 (FR-030 ... FR-032): the node configuration through the same helper, within
        // the node's cliTimeout
        this.getNodeConfig = new GetNodeConfigTool(new NodeConfigService(targets,
            id -> byId.get(id).nodeConfigRead(), versionGate, gateways,
            id -> byId.get(id).cliTimeout(), System::nanoTime)::read);
        ArtifactCheckService checks = new ArtifactCheckService(workspace,
            new WorkspaceInspector(), new SaxonXsltRunner(workspace), group -> servers.stream()
                .map(EffectiveNodeConfig::id).filter(id -> id.group().equals(group)).findFirst(),
            gateways::inventory, id -> byId.get(id).inventory().owner(), limiter,
            clock.clock(), versionGate);
        this.checkArtifacts = new CheckArtifactsTool(checks);
        // feature 004: the development tools (offered only with a development node)
        Map<NodeId, DevelopmentPolicy> development = new HashMap<>();
        servers.forEach(server -> development.put(server.id(), server.developmentPolicy()));
        StageChain chain = config.stageChain();
        this.chain = chain;
        // feature 009 (FR-004): list_nodes reads the version state, it never contacts a node
        this.overview = new NodeOverview(servers.stream()
            .map(server -> server.summary(exists, windows)).toList(), versions, matrix,
            (id, withClient) -> allowed(byId.get(id), withClient), clientSelection);
        DevelopmentGuard developmentGuard = new DevelopmentGuard(targets, development::get,
            node -> gateways.imports(node).checkAvailable(), versionGate,
            group -> Optional.ofNullable(
                chain.targets().get(group)).map(StageChain.ChainLink::mode),
            config.defaults().effectiveDeployConfirmationTtl());
        Function<NodeId, ImportService.Account> accounts = id -> new ImportService.Account(
            policies.apply(id).account().orElse("unknown"), byId.get(id).baseUrl().getHost());
        WriteChallengeRegistry challenges = new WriteChallengeRegistry(clock.clock());
        Path backups = BackupStore.defaultRoot(userHome, profile.name());
        Path deployments = DeploymentLedger.defaultDirectory(userHome, profile.name());
        Path packages = PackageWriter.defaultDirectory(userHome, profile.name());
        // research D-6a: TargetFolderRules derives this root from userHome itself
        this.homeLocations = new HomeLocations(backups, deployments, packages,
            userHome.resolve(".inubit-mcp"));
        this.tagArtifacts = new TagArtifactsTool(new TagService(new TagService.Dependencies(
            workspace, profile.name(), developmentGuard, gateways::tags,
            id -> byId.get(id).inventory().owner(), accounts, challenges, audit, clock.clock(),
            UUID::randomUUID)));
        Function<NodeId, E2ePort> e2ePorts = id -> {
            // feature 010 (FR-006a, research R-7): both reads before computeIfAbsent, so a slow
            // read blocks no other entry and a failed one is not cached as a client; feature 011
            // (research R-7, review T013-T015 r2): each read gets the node's store timeout of its
            // own, so that the access dialogs of the main read (username, password, trust store
            // password) cannot use up the time of the end-to-end read; the call may take twice
            // the store timeout on a fresh node, which E2eTestService allows (it has no overall
            // deadline)
            NodeSecrets nodeSecrets = secrets.get(id);
            Optional<de.dadecker.inubit.mcp.infra.Secret> trustStorePassword = nodeSecrets
                .current(nodeSecrets.timeout()).trustStorePassword()
                .map(SourcedValue::value);
            Optional<SoapE2eClient.BasicAuth> auth = nodeSecrets.e2e(nodeSecrets.timeout())
                .map(e2e -> new SoapE2eClient.BasicAuth(e2e.username().value(),
                    e2e.password().value()));
            return e2eClients.computeIfAbsent(id, node -> new SoapE2eClient(byId.get(node),
                development.get(node).soapBaseUrl().orElseThrow(), trustStorePassword, auth,
                versions));
        };
        this.runE2eTest = new RunE2eTestTool(new E2eTestService(new E2eTestService.Dependencies(
            workspace, backups, profile.name(), developmentGuard, e2ePorts,
            gateways::logs, gateways::processes, hangingThresholds::get, accounts, challenges,
            audit, clock.clock(), UUID::randomUUID)));
        // feature 005: deploy_release along the stage chain (offered only with a chain)
        Optional<NodeDeployer> deployer = Optional.empty();
        if (chain.isEmpty()) {
            this.deployRelease = Optional.empty();
        } else {
            ArchiveCodec codec = new ArchiveCodec();
            V81ReleaseArchives releases = new V81ReleaseArchives();
            V81ImportArchives importArchives = new V81ImportArchives();
            DeploymentLedger ledger = new DeploymentLedger(deployments, privateFiles);
            ReleasePlanner planner = new ReleasePlanner(new ReleasePlanner.Dependencies(
                gateways::artifacts, gateways::inventory, codec, releases, importArchives,
                (releaseRoot, paths) -> new ArtifactCheckService(releaseRoot,
                    new WorkspaceInspector(), new SaxonXsltRunner(releaseRoot), group ->
                        Optional.empty(), gateways::inventory, id -> Optional.empty(), limiter,
                    clock.clock(), versionGate).checkPaths(paths, false), accounts, workspace,
                clock.clock()));
            NodeDeployer nodeDeployer = new NodeDeployer(new NodeDeployer.Dependencies(planner,
                releases, importArchives, codec, gateways::imports, gateways::tags, accounts,
                new BackupStore(backups, clock.clock(), privateFiles), ledger, audit,
                profile.name(), clock.clock(), UUID::randomUUID, workspace,
                new DiagramGroupTagger(workspace), new PackageWriter(packages, clock.clock(),
                    privateFiles), new RawOutputReport(workspace)));
            deployer = Optional.of(nodeDeployer);
            DeployService deploy = new DeployService(new DeployService.Dependencies(workspace,
                deployments, profile.name(), new DeployGuard(chain, targets, group ->
                    servers.stream().filter(server -> server.id().group().equals(group))
                        .findFirst().flatMap(server -> server.inventory().owner()), audit,
                    versionGate, profile.name(), clock.clock(), UUID::randomUUID),
                new ReleaseDiscovery(gateways::artifacts, codec, releases, workspace), planner,
                ledger, challenges, config.defaults().effectiveDeployConfirmationTtl(), audit,
                clock.clock(), UUID::randomUUID, nodeDeployer, new GitCli(workspace, profile.name(),
                    new SystemProcessLauncher(), environment, privateFiles), importArchives,
                privateFiles));
            this.deployRelease = Optional.of(new DeployReleaseTool(deploy,
                config.resultLimits().maxItems()));
        }
        // feature 004 (feature 005, T026: and the restore of deployment backups)
        ImportService imports = new ImportService(
            new ImportService.Dependencies(workspace, profile.name(), developmentGuard,
                development::get,
                new GitCli(workspace, profile.name(), new SystemProcessLauncher(), environment,
                    privateFiles),
                new WorkspaceInspector(), checks, new ArchiveCodec(), new V81ImportArchives(),
                new V81ReleaseArchives(), gateways::artifacts, gateways::imports, gateways::tags,
                gateways::inventory,
                id -> byId.get(id).inventory().owner(), accounts, challenges,
                new BackupStore(backups, clock.clock(), privateFiles),
                audit, clock.clock(), UUID::randomUUID, deployer,
                new RawOutputReport(workspace)));
        this.importArtifacts = new ImportArtifactsTool(imports);
        this.restoreBackup = new RestoreBackupTool(imports);
        this.setActive = new SetActiveTool(imports);
        // feature 024 (FR-043 ... FR-045, research D-12, D-16, D-17): the node locks next to the
        // lease store (above), the log-level service on the shared challenge registry and audit
        // log, and the scheduler (startLeases()); a takeover is recorded with the server's INUBIT
        // account (D-22)
        this.liveness = new SystemProcessLiveness();
        servers.forEach(server -> cliTimeouts.put(server.id(), server.cliTimeout()));
        LogLevelAudit logLevelAudit = new LogLevelAudit(audit, clock.clock(), profile.name(),
            UUID::randomUUID);
        this.logLevels = new LogLevelService(writeGuard, id -> byId.get(id).logLevelWrite(),
            gateways, challenges, leaseStore, new NodeLogLevelLocks(leaseDirectory, privateFiles),
            liveness, logLevelAudit, id -> byId.get(id).cliTimeout(), clock.clock(),
            System::nanoTime);
        this.leaseScheduler = new LeaseScheduler(leaseStore, logLevels, liveness, logLevelAudit,
            cliTimeouts::containsKey,
            id -> Optional.ofNullable(policies.apply(id)).flatMap(WritePolicy::account),
            clock.clock());
        // feature 022 (US4, research D-12, D-13, D-17): the change tools on the shared challenge
        // registry and audit log; the administration opt-ins of each server's group (step 4)
        ChangeAudit changeAudit = new ChangeAudit(audit, clock.clock(), profile.name(),
            UUID::randomUUID);
        ChangeGuard changeGuard = new ChangeGuard(targets, policies,
            (id, area) -> byId.get(id).administration().enabled(area), gateways, versionGate,
            changeAudit);
        ChangeLocks changeLocks = new ChangeLocks();
        ChangeChallenges changeChallenges = new ChangeChallenges(challenges);
        this.operateServer = new OperateServerTool(new ServerOperationService(changeGuard,
            changeLocks, changeChallenges, changeAudit, gateways, clock.clock())::execute);
        // the active tag of a user only: tag removal and deletion are excluded (research D-18)
        this.manageTags = new ManageTagsTool(new TagAdministrationService(changeGuard,
            changeLocks, changeChallenges, changeAudit, gateways)::execute);
        // feature 022 (US5): listing the blocked processes is a read with its own guard
        RuntimeReadGuard runtimeReads = new RuntimeReadGuard(targets,
            id -> Optional.ofNullable(policies.apply(id)).flatMap(WritePolicy::account),
            (id, area) -> byId.get(id).administration().enabled(area), gateways, versionGate);
        RuntimeTransferService runtimeTransfer = new RuntimeTransferService(runtimeReads,
            changeGuard, changeLocks, changeChallenges, changeAudit, gateways);
        this.transferRuntimeData = new TransferRuntimeDataTool(runtimeTransfer::execute,
            runtimeTransfer::listBlocked);
        // last step (N2): SIGTERM (and System.exit) stop running StartCLI work and delete the
        // export directories
        Runtime.getRuntime().addShutdownHook(cleanupHook);
    }

    /**
     * Feature 010 (research R-7), feature 011 (research R-7): one {@link NodeSecrets} per node,
     * read on first use: credential store nodes from {@code credentialStore}, AWS nodes from the
     * one Parameter Store, which is created only if there is an AWS node.
     */
    private static Map<NodeId, NodeSecrets> secrets(List<EffectiveNodeConfig> servers,
        Set<String> loginNames, CredentialStore credentialStore, SecretScrubber scrubber,
        ClockProvider clock,
        Supplier<ParameterStore> parameterStore) {
        ParameterStore store = servers.stream().anyMatch(server -> server.secretPlan().aws())
            ? parameterStore.get() : null;
        Map<NodeId, NodeSecrets> secrets = new HashMap<>();
        for (EffectiveNodeConfig server : servers) {
            secrets.put(server.id(), server.secretPlan().aws()
                ? NodeSecrets.aws(server.secretPlan(), store, scrubber, clock.clock())
                : NodeSecrets.credentialStore(server, credentialStore, scrubber, clock.clock(),
                    loginNames));
        }
        return secrets;
    }

    /**
     * The write settings of {@code server} with the INUBIT account for the audit (research
     * R-16): the username {@code secrets} hold (read on first use), else the name it is read from:
     * {@code (Parameter Store <username parameter>)} for an AWS node, {@code (credential store
     * <node entry> or <group entry>)} for a credential store node (feature 011, research R-17);
     * never reads.
     */
    private static WritePolicy policy(EffectiveNodeConfig server, NodeSecrets secrets) {
        Optional<String> account = secrets.held()
            .flatMap(held -> held.username().map(SourcedValue::value));
        if (account.isEmpty() && server.secretPlan().aws()) {
            account = Optional.of("(Parameter Store " + server.secretPlan().names().orElseThrow()
                .username().orElseThrow() + ")");
        } else if (account.isEmpty()) {
            CredentialNames names = server.credentialNames();
            account = Optional.of("(credential store " + names.nodeName(CredentialNames.USERNAME)
                + " or " + names.groupName(CredentialNames.USERNAME) + ")");
        }
        return new WritePolicy(server.id(), server.production(), server.write().enabled(),
            server.write().productionOptIn(),
            server.write().confirmation() == ConfirmationMode.CLIENT
                ? WritePolicy.Confirmation.CLIENT : WritePolicy.Confirmation.SERVER,
            server.confirmationTtl(), account);
    }

    /** The tools to register. */
    List<ToolHandler> toolHandlers() {
        List<ToolHandler> handlers = new ArrayList<>();
        handlers.add(new ListNodesTool(profile, overview::nodes));
        handlers.add(new GetHealthTool(health, updateStatus::current));
        // feature 019 (research D-15): for every profile, also without nodes; recording only
        // with knowledge.recording on
        handlers.add(new ReadKnowledgeTool(knowledge));
        if (knowledgeRecording) {
            handlers.add(new RecordKnowledgeTool(knowledge));
        }
        // feature 012 (research D-12): a read tool only if some node may run its capability
        if (anyPossiblyCapable(Capability.PROCESS_DIAGNOSIS)) {
            handlers.add(new FindProcessesTool(diagnosis));
        }
        if (anyPossiblyCapable(Capability.LOG_DIAGNOSIS)) {
            handlers.add(new QueryLogsTool(diagnosis));
        }
        if (anyQueueEntryReadNode()) {
            handlers.add(readQueueEntry);
        }
        if (anyServerLogNode()) {
            handlers.add(downloadServerLog);
        }
        // feature 022 (contracts/mcp-tools-delta.md "Announcement"): also without a client
        if (anyPossiblyCapable(Capability.SERVER_SETTINGS)) {
            handlers.add(getServerSettings);
        }
        if (anyPossiblyCapable(Capability.USER_DIRECTORY)) {
            handlers.add(readUsers);
        }
        if (anyPossiblyCapable(Capability.MODEL_DETAILS)) {
            handlers.add(readModelDetails);
        }
        if (anyClusterNodesNode()) {
            handlers.add(listClusterNodes);
        }
        if (anyIoLogNode()) {
            handlers.add(readIoLog);
        }
        if (anyNodeConfigNode()) {
            handlers.add(getNodeConfig);
        }
        if (anyPossiblyCapable(Capability.INVENTORY)) {
            handlers.add(new ListInventoryTool(inventory));
            handlers.add(new GetInventoryItemTool(inventory));
        }
        // feature 018 (research D-1): REST like get_inventory_item; 6.1 refuses the capability
        if (anyPossiblyCapable(Capability.PARTNER_MANAGEMENT)) {
            handlers.add(findPartners);
        }
        // feature 017 (research D-7): a client home some version of the node may use
        if (servers.stream().anyMatch(server -> clientSelection.anyCandidate(server.id())
            && possiblyCapable(server, Capability.WORKSPACE_EXPORT))) {
            handlers.add(exportArtifacts);
            handlers.add(exportArchives);
        }
        handlers.add(checkArtifacts);
        if (anyWriteEnabled()) {
            handlers.add(new RestartProcessTool(processControl));
            handlers.add(new KillProcessTool(processControl));
            handlers.add(operateServer);
            handlers.add(manageTags);
        }
        // feature 022 (US5): also without write access, listing the blocked processes is a read
        if (servers.stream().anyMatch(server -> server.administration().runtimeData())) {
            handlers.add(transferRuntimeData);
        }
        if (anyLogLevelNode()) {
            handlers.add(new SetTemporaryLogLevelTool(logLevels::set));
            handlers.add(new ResetTemporaryLogLevelTool(logLevels::reset));
        }
        if (anyDevelopmentNode()) {
            handlers.add(importArtifacts);
            handlers.add(restoreBackup);
            handlers.add(setActive);
            handlers.add(tagArtifacts);
        } else if (anyDeploymentTarget()) {
            handlers.add(restoreBackup); // feature 005 (T026): deployment backups
        }
        if (anyE2eNode()) {
            handlers.add(runE2eTest);
        }
        if (anyDeploymentTargetNode()) {
            deployRelease.ifPresent(handlers::add);
        }
        return List.copyOf(handlers);
    }

    /** The profile this process serves. */
    ProfileInfo profile() {
        return profile;
    }

    /**
     * The MCP server for {@code handlers} (normally {@link #toolHandlers()}): the profile's
     * server info, instructions and rendered tool descriptions, the classpath schemas and the
     * shared scrubber.
     */
    McpServerFactory serverFactory(String version, List<ToolHandler> handlers) {
        return serverFactory(version, handlers, UpdateNotice.NONE);
    }

    /**
     * As above, with the update notice of feature 016 (FR-017 to FR-019) and the knowledge
     * paragraph as {@link #knowledgeOverview()} finds the notes now.
     */
    McpServerFactory serverFactory(String version, List<ToolHandler> handlers,
        UpdateNotice updateNotice) {
        return serverFactory(version, handlers, updateNotice, knowledgeOverview());
    }

    /** As above, with the knowledge paragraph of {@code knowledgeState} (feature 019, D-8). */
    McpServerFactory serverFactory(String version, List<ToolHandler> handlers,
        UpdateNotice updateNotice, KnowledgeAnnouncement.State knowledgeState) {
        return new McpServerFactory(version, profile, handlers, SchemaResources.forClasspath(),
            new ResultMapper(scrubber), updateNotice,
            KnowledgeAnnouncement.paragraph(knowledgeRecording, knowledgeState));
    }

    /**
     * What the local knowledge holds at start for the instructions (feature 019, research D-7,
     * D-8): with notes, the profile's credentials are read first, for at most
     * {@link KnowledgeLimits#START_PREPARE}; without notes nothing is read.
     */
    KnowledgeAnnouncement.State knowledgeOverview() {
        return knowledgeOverview(KnowledgeLimits.START_PREPARE);
    }

    /** As above, waiting at most {@code bound} for the credentials (tests use a short one). */
    KnowledgeAnnouncement.State knowledgeOverview(Duration bound) {
        return knowledge.overview(bound);
    }

    GatewayFactory gateways() {
        return gateways;
    }

    /** Feature 022 (coverage check 6): the registered tool actions. */
    ActionCatalog actionCatalog() {
        return actions;
    }

    /** The configuration location the server runs with (feature 015, research R-9). */
    /** Feature 016: the status the update check records and {@code get_health} shows. */
    UpdateStatus updateStatus() {
        return updateStatus;
    }

    /** Feature 023 (research D-6a): the locations below the home, as handed to the services. */
    HomeLocations homeLocations() {
        return homeLocations;
    }

    /**
     * The per-profile state below the home handed to the constructor, and the root that
     * {@code TargetFolderRules} keeps archive exports out of ({@code <home>/.inubit-mcp}).
     */
    record HomeLocations(Path backups, Path deployments, Path packages,
        Path forbiddenExportRoot) {
    }

    ConfigLocation configLocation() {
        return configLocation;
    }

    TargetResolver targets() {
        return targets;
    }

    FanOut fanOut() {
        return fanOut;
    }

    ResultLimiter limiter() {
        return limiter;
    }

    ClockProvider clock() {
        return clock;
    }

    /**
     * True if at least one node is a development stage (feature 004, FR-001) that is not pinned
     * to a version without development writes ({@link #possiblyCapable}).
     */
    boolean anyDevelopmentNode() {
        return servers.stream().anyMatch(server -> server.development().enabled()
            && possiblyCapable(server, Capability.DEVELOPMENT_WRITE));
    }

    /**
     * Feature 005 (T026): true if a group receives deployments in mode {@code EXECUTE}; its
     * nodes get deployment backups that {@code restore_backup} restores. Such a node must also
     * not be pinned to a version without deployments ({@link #possiblyCapable}).
     */
    boolean anyDeploymentTarget() {
        return servers.stream().anyMatch(server -> chain.link(server.id().group())
            .filter(link -> link.mode() == DeployMode.EXECUTE).isPresent()
            && possiblyCapable(server, Capability.DEPLOYMENT));
    }

    /** True if a node of a group that receives deployments (in either mode) may deploy. */
    private boolean anyDeploymentTargetNode() {
        return servers.stream().anyMatch(server -> chain.link(server.id().group()).isPresent()
            && possiblyCapable(server, Capability.DEPLOYMENT));
    }

    /**
     * True if at least one development node allows end-to-end tests ({@code e2eTests} other
     * than {@code FORBIDDEN}, feature 004, contracts/mcp-tools-delta.md), or a non-production
     * node of a group that receives deployments (feature 005, T027); that node must also not be
     * pinned to a version without end-to-end tests ({@link #possiblyCapable}).
     */
    boolean anyE2eNode() {
        return servers.stream().anyMatch(server -> possiblyCapable(server, Capability.E2E_TEST)
            && e2eNode(server));
    }

    /** True if {@code server} allows end-to-end tests (see {@link #anyE2eNode()}). */
    private boolean e2eNode(EffectiveNodeConfig server) {
        DevelopmentPolicy policy = server.developmentPolicy();
        return policy.e2eTests() != E2ePolicy.FORBIDDEN && (policy.enabled()
            || (!policy.production() && chain.link(policy.node().group()).isPresent()));
    }

    /**
     * Feature 009 (FR-003, FR-004): the capabilities the configuration of {@code server} allows,
     * before its version is considered: the reads always, the workspace export with the StartCLI
     * client of its current version installed ({@code withClient}, feature 017), development
     * writes on a development stage, deployments in a group that receives them, end-to-end tests
     * where allowed, process control with write access; feature 020 (research D-15): reading
     * Queue Manager entries with the group's {@code unsupported.queueEntryRead} and the client;
     * feature 021 (research D-17): downloading the trace log with the client, the web service log
     * with the client and the group's {@code unsupported.serverLogRead}; feature 022 (research
     * D-1): reading the server settings, allowed without a client; its StartCLI parts are then
     * reported unavailable per part (research D-2); reading the users (US2), allowed without a
     * client as well, since its login list comes over REST; reading the model details (US3),
     * allowed without a client too, since a module is read over REST; feature 024 (research D-6):
     * listing the cluster's nodes with the client and the group's
     * {@code unsupported.nodeStatusRead}, reading the I/O log with the client and the group's
     * {@code unsupported.ioLogRead}, reading the node configuration with the client and the
     * group's {@code unsupported.nodeConfigRead}, changing the temporary log level with the
     * client, effective write access and the group's {@code unsupported.logLevelWrite}; feature
     * 022 (US4): operating the server and managing tags with write access, like process control;
     * feature 026 (research D-2): checking module management, a REST read, always; feature 022
     * (US5): transferring run-time data with the client and the group's
     * {@code administration.runtimeData}, with or without write access, since listing the blocked
     * processes is a read (FR-016a).
     */
    private Set<Capability> allowed(EffectiveNodeConfig server, boolean withClient) {
        Set<Capability> allowed = EnumSet.of(Capability.MONITORING,
            Capability.PROCESS_DIAGNOSIS, Capability.LOG_DIAGNOSIS, Capability.INVENTORY,
            Capability.PARTNER_MANAGEMENT, Capability.SERVER_SETTINGS, Capability.USER_DIRECTORY,
            Capability.MODEL_DETAILS, Capability.MODULE_MANAGEMENT);
        if (withClient) {
            allowed.add(Capability.WORKSPACE_EXPORT);
        }
        if (server.development().enabled() && !server.production()) {
            allowed.add(Capability.DEVELOPMENT_WRITE);
        }
        if (chain.link(server.id().group()).isPresent()) {
            allowed.add(Capability.DEPLOYMENT);
        }
        if (e2eNode(server)) {
            allowed.add(Capability.E2E_TEST);
        }
        if (server.effectiveWriteEnabled()) {
            allowed.add(Capability.PROCESS_CONTROL);
            allowed.add(Capability.SERVER_OPERATION);
            allowed.add(Capability.TAG_ADMINISTRATION);
        }
        if (withClient && server.administration().runtimeData()) {
            allowed.add(Capability.RUNTIME_TRANSFER);
        }
        if (withClient && server.queueEntryRead()) {
            allowed.add(Capability.QUEUE_ENTRY_READ);
        }
        if (withClient) {
            allowed.add(Capability.TRACE_LOG_READ);
        }
        if (withClient && server.serverLogRead()) {
            allowed.add(Capability.WEBSERVICE_LOG_READ);
        }
        if (withClient && server.nodeStatusRead()) {
            allowed.add(Capability.CLUSTER_NODES_READ);
        }
        if (withClient && server.ioLogRead()) {
            allowed.add(Capability.IO_LOG_READ);
        }
        if (withClient && server.nodeConfigRead()) {
            allowed.add(Capability.NODE_CONFIG_READ);
        }
        if (withClient && server.effectiveWriteEnabled() && server.logLevelWrite()) {
            allowed.add(Capability.LOG_LEVEL_WRITE);
        }
        return allowed;
    }

    /**
     * True if at least one server has effective write access (Story 4 / AS 6) and is not pinned
     * to a version without process control ({@link #possiblyCapable}).
     */
    boolean anyWriteEnabled() {
        return servers.stream().anyMatch(server -> server.effectiveWriteEnabled()
            && possiblyCapable(server, Capability.PROCESS_CONTROL));
    }

    /**
     * Feature 020 (FR-002, research D-15): true if a node of a group with
     * {@code unsupported.queueEntryRead} may read Queue Manager entries ({@link #possiblyCapable})
     * and has a client home some version of it may use ({@link ClientSelectionPort#anyCandidate}).
     */
    private boolean anyQueueEntryReadNode() {
        return servers.stream().anyMatch(server -> server.queueEntryRead()
            && possiblyCapable(server, Capability.QUEUE_ENTRY_READ)
            && clientSelection.anyCandidate(server.id()));
    }

    /**
     * Feature 021 (FR-002, research D-17): true if a node has a client home some version of it
     * may use ({@link ClientSelectionPort#anyCandidate}) and may download the trace log, or, with
     * the group's {@code unsupported.serverLogRead}, the web service log
     * ({@link #possiblyCapable}); independent of write access.
     */
    private boolean anyServerLogNode() {
        return servers.stream().anyMatch(server -> clientSelection.anyCandidate(server.id())
            && (possiblyCapable(server, Capability.TRACE_LOG_READ)
                || server.serverLogRead()
                    && possiblyCapable(server, Capability.WEBSERVICE_LOG_READ)));
    }

    /**
     * Feature 024 (FR-002, research D-6): true if a node of a group with
     * {@code unsupported.nodeStatusRead} may list the cluster's nodes ({@link #possiblyCapable})
     * and has a client home some version of it may use ({@link ClientSelectionPort#anyCandidate});
     * independent of write access.
     */
    private boolean anyClusterNodesNode() {
        return servers.stream().anyMatch(server -> server.nodeStatusRead()
            && possiblyCapable(server, Capability.CLUSTER_NODES_READ)
            && clientSelection.anyCandidate(server.id()));
    }

    /**
     * Feature 024 (FR-002, research D-6): true if a node of a group with
     * {@code unsupported.ioLogRead} may read the I/O log ({@link #possiblyCapable}) and has a
     * client home some version of it may use ({@link ClientSelectionPort#anyCandidate});
     * independent of write access.
     */
    private boolean anyIoLogNode() {
        return servers.stream().anyMatch(server -> server.ioLogRead()
            && possiblyCapable(server, Capability.IO_LOG_READ)
            && clientSelection.anyCandidate(server.id()));
    }

    /**
     * Feature 024 (FR-002, research D-6): true if a node of a group with
     * {@code unsupported.nodeConfigRead} may read the node configuration
     * ({@link #possiblyCapable}) and has a client home some version of it may use
     * ({@link ClientSelectionPort#anyCandidate}); independent of write access.
     */
    private boolean anyNodeConfigNode() {
        return servers.stream().anyMatch(server -> server.nodeConfigRead()
            && possiblyCapable(server, Capability.NODE_CONFIG_READ)
            && clientSelection.anyCandidate(server.id()));
    }

    /**
     * Feature 024 (FR-040, research D-6): true if a node with effective write access of a group
     * with {@code unsupported.logLevelWrite} may change the temporary log level
     * ({@link #possiblyCapable}) and has a client home some version of it may use
     * ({@link ClientSelectionPort#anyCandidate}).
     */
    private boolean anyLogLevelNode() {
        return servers.stream().anyMatch(server -> server.effectiveWriteEnabled()
            && server.logLevelWrite()
            && possiblyCapable(server, Capability.LOG_LEVEL_WRITE)
            && clientSelection.anyCandidate(server.id()));
    }

    /** True if some node may run {@code capability} ({@link #possiblyCapable}). */
    private boolean anyPossiblyCapable(Capability capability) {
        return servers.stream().anyMatch(server -> possiblyCapable(server, capability));
    }

    /**
     * Feature 009 (research D-12, FR-007): false if {@code server} is pinned to a line or
     * version on which the matrix declares {@code capability} unsupported; an {@code AUTO} node
     * may turn out to run a capable version, if the matrix admits one (feature 021: no version
     * downloads a server log before its recording).
     */
    private boolean possiblyCapable(EffectiveNodeConfig server, Capability capability) {
        return switch (server.versionLine()) {
            case VersionSetting.Auto auto -> matrix.possiblySupported(capability);
            case VersionSetting.Line line -> matrix.stateOfLine(line.major(), line.minor(),
                capability) != SupportState.UNSUPPORTED;
            case VersionSetting.Pinned pinned -> matrix.state(Optional.of(pinned.version()),
                capability) != SupportState.UNSUPPORTED;
        };
    }

    /**
     * Stops the running StartCLI processes and deletes the export directories (review I1); called
     * as soon as stdin is closed, before the MCP session is shut down. Later CLI calls are refused.
     */
    void stopCliWork() {
        cliResources.close();
    }

    /** Whether StartCLI work has been stopped ({@link #stopCliWork()} or the shutdown hook). */
    boolean cliWorkStopped() {
        return cliResources.closed();
    }

    /**
     * What {@code Launcher} logs about the leases at the start (feature 024, research D-17,
     * FR-045).
     *
     * @param open     the open leases of the profile
     * @param warnings one per {@code RESET_FAILED} lease of a configured server and one per open
     *                 lease of a server no longer configured
     */
    record LeaseStart(int open, List<String> warnings) {
    }

    /**
     * Reads the open leases of the profile, then starts the lease scheduler, whose first tick is
     * the startup cleanup (research D-17). Nothing is reported if the store cannot be read: the
     * scheduler warns about that.
     */
    LeaseStart startLeases() {
        int open = 0;
        List<String> warnings = new ArrayList<>();
        if (leaseStore.leases() instanceof LeaseView.Snapshot.Leases stored) {
            List<Lease> openLeases = stored.leases().stream()
                .filter(lease -> lease.state().open()).toList();
            open = openLeases.size();
            openLeases.stream().filter(lease -> lease.state() == LeaseState.RESET_FAILED
                    && cliTimeouts.containsKey(lease.server()))
                .map(lease -> "Temporary log level lease " + lease.leaseId() + " of "
                    + lease.server() + " (INUBIT node " + lease.inubitNode() + "): the last reset"
                    + " failed" + lease.lastAttempt().flatMap(LeaseAttempt::reason)
                        .map(reason -> " (" + reason.text() + ")").orElse("")
                    + "; the level may still be raised until the reset is retried")
                .forEach(warnings::add);
            warnings.addAll(leaseScheduler.pendingForgetWarnings());
        }
        leasesStarted.set(true);
        leaseScheduler.start();
        return new LeaseStart(open, warnings);
    }

    /**
     * Feature 024 (research D-17, FR-043): stops the lease scheduler, then resets every open lease
     * of this instance on a configured server ({@link LogLevelService#cleanup}, trigger
     * {@code shutdown}), the nodes in parallel. Stopping the scheduler (a running tick and
     * cleanup) and the resets share one deadline: the largest {@code cliTimeout} of the nodes with
     * own open leases, but at least {@link #SCHEDULER_STOP}; the resets get what is left. A lease
     * not reset by then stays open for the next start or another instance. Called when stdin is
     * closed, by the shutdown hook and by {@link #close()}, before StartCLI work is stopped; the
     * first call does the work, a later one waits for it.
     */
    void resetLeasesOnShutdown() {
        CompletableFuture<Void> mine = new CompletableFuture<>();
        CompletableFuture<Void> first = leaseReset.compareAndExchange(null, mine);
        if (first != null) {
            first.join();
            return;
        }
        try {
            // the ticks stop first, so that no tick decides on a lease reset here
            Duration largest = largestCliTimeout(ownOpenLeases().keySet());
            Duration bound = largest.compareTo(SCHEDULER_STOP) > 0 ? largest : SCHEDULER_STOP;
            long deadline = System.nanoTime() + bound.toNanos();
            leaseScheduler.shutdown(bound);
            Map<NodeId, List<Lease>> perNode = ownOpenLeases();
            if (perNode.isEmpty()) {
                return;
            }
            ExecutorService resets = Executors.newFixedThreadPool(perNode.size(),
                Thread.ofPlatform().daemon().name("inubit-mcp-shutdown-reset-", 0).factory());
            perNode.values().forEach(leases -> resets.submit(() -> leases.forEach(this::reset)));
            resets.shutdown();
            boolean ended;
            try {
                ended = resets.awaitTermination(Math.max(0, deadline - System.nanoTime()),
                    TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                ended = false;
            }
            if (!ended) {
                resets.shutdownNow();
                LOG.warn("Temporary log levels not reset within {} at shutdown; their leases stay"
                    + " open for the next start or another instance",
                    Durations.human(bound));
            }
        } finally {
            mine.complete(null);
        }
    }

    private Duration largestCliTimeout(Set<NodeId> nodes) {
        return nodes.stream().map(cliTimeouts::get).max(Duration::compareTo)
            .orElse(Duration.ZERO);
    }

    /** The open leases this instance owns on configured servers, per server. */
    private Map<NodeId, List<Lease>> ownOpenLeases() {
        if (!(leaseStore.leases() instanceof LeaseView.Snapshot.Leases stored)) {
            return Map.of();
        }
        LeaseOwner self = liveness.self();
        return stored.leases().stream()
            .filter(lease -> lease.state().open() && lease.owner().equals(self)
                && cliTimeouts.containsKey(lease.server()))
            .collect(Collectors.groupingBy(Lease::server, LinkedHashMap::new,
                Collectors.toList()));
    }

    private void reset(Lease lease) {
        try {
            logLevels.cleanup(lease, LogLevelAudit.Trigger.SHUTDOWN);
        } catch (RuntimeException e) {
            LOG.warn("Shutdown reset of lease {} on {} failed ({})", lease.leaseId(),
                lease.server(), e.getClass().getSimpleName());
        }
    }

    /** The JVM shutdown hook (SIGTERM, {@code System.exit}): the leases, then StartCLI work. */
    void shutdownHook() {
        resetLeasesOnShutdown();
        cliResources.close();
    }

    @Override
    public void close() {
        // serve may end early (interrupted, failed) without the reset after stdin closed
        if (leasesStarted.get()) {
            resetLeasesOnShutdown();
        }
        e2eClients.values().forEach(SoapE2eClient::close);
        cliResources.close();
        gateways.close();
        try {
            Runtime.getRuntime().removeShutdownHook(cleanupHook);
        } catch (IllegalStateException e) {
            // the JVM is already shutting down; the hook runs (or ran) anyway
        }
    }
}
