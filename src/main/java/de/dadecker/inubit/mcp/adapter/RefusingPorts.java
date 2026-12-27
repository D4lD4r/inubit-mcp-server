package de.dadecker.inubit.mcp.adapter;

import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.CliSettingsSnapshot;
import de.dadecker.inubit.mcp.domain.model.ConfigurationView;
import de.dadecker.inubit.mcp.domain.model.EntryPart;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.ImportOutcome;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.InventoryItem;
import de.dadecker.inubit.mcp.domain.model.LibraryEntry;
import de.dadecker.inubit.mcp.domain.model.LicenseFacts;
import de.dadecker.inubit.mcp.domain.model.ListedUser;
import de.dadecker.inubit.mcp.domain.model.LogEntry;
import de.dadecker.inubit.mcp.domain.model.LogQuery;
import de.dadecker.inubit.mcp.domain.model.LoginEntry;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Page;
import de.dadecker.inubit.mcp.domain.model.ProcessInstance;
import de.dadecker.inubit.mcp.domain.model.ProcessQuery;
import de.dadecker.inubit.mcp.domain.model.ProcessRows;
import de.dadecker.inubit.mcp.domain.model.QueueEntries;
import de.dadecker.inubit.mcp.domain.model.QueueEntryRef;
import de.dadecker.inubit.mcp.domain.model.RawEntryContent;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.ServerLogKind;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.TraceLevel;
import de.dadecker.inubit.mcp.domain.model.UserFacts;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.model.node.ClusterNodes;
import de.dadecker.inubit.mcp.domain.model.node.IoLogListing;
import de.dadecker.inubit.mcp.domain.model.node.IoMessageRef;
import de.dadecker.inubit.mcp.domain.model.node.LoggerName;
import de.dadecker.inubit.mcp.domain.model.node.NodeConfigName;
import de.dadecker.inubit.mcp.domain.model.node.NodeConfigValues;
import de.dadecker.inubit.mcp.domain.model.node.TemporaryLevel;
import de.dadecker.inubit.mcp.domain.model.partner.DiagramRef;
import de.dadecker.inubit.mcp.domain.port.ArtifactPort;
import de.dadecker.inubit.mcp.domain.port.ClusterNodePort;
import de.dadecker.inubit.mcp.domain.port.DownloadedLog;
import de.dadecker.inubit.mcp.domain.port.ImportPort;
import de.dadecker.inubit.mcp.domain.port.InventoryPort;
import de.dadecker.inubit.mcp.domain.port.IoLogPort;
import de.dadecker.inubit.mcp.domain.port.LogLevelPort;
import de.dadecker.inubit.mcp.domain.port.LogPort;
import de.dadecker.inubit.mcp.domain.port.ModelDetailPort;
import de.dadecker.inubit.mcp.domain.port.NodeConfigPort;
import de.dadecker.inubit.mcp.domain.port.PartnerManagementPort;
import de.dadecker.inubit.mcp.domain.port.ProcessControlPort;
import de.dadecker.inubit.mcp.domain.port.ProcessQueryPort;
import de.dadecker.inubit.mcp.domain.port.QueueEntryContentPort;
import de.dadecker.inubit.mcp.domain.port.RuntimeTransferPort;
import de.dadecker.inubit.mcp.domain.port.ServerLogPort;
import de.dadecker.inubit.mcp.domain.port.ServerOperationPort;
import de.dadecker.inubit.mcp.domain.port.ServerSettingsPort;
import de.dadecker.inubit.mcp.domain.port.TagAdministrationPort;
import de.dadecker.inubit.mcp.domain.port.TagPort;
import de.dadecker.inubit.mcp.domain.port.UserDirectoryPort;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The ports a StartCLI-only node does not offer (feature 012, research D-4; INUBIT 7.4: feature
 * 025, research D-5): every method throws {@code UNSUPPORTED_VERSION} naming the node and its
 * release, without contacting the node. The version gate refuses these calls first; this is the
 * second line of defence. One instance can serve as each port of a {@link PortSet}.
 */
public final class RefusingPorts implements ProcessQueryPort, LogPort, InventoryPort,
    ProcessControlPort, ArtifactPort, ImportPort, TagPort, PartnerManagementPort,
    QueueEntryContentPort, ServerLogPort, ServerSettingsPort, UserDirectoryPort, ModelDetailPort,
    ClusterNodePort, IoLogPort, NodeConfigPort, LogLevelPort, ServerOperationPort,
    TagAdministrationPort, RuntimeTransferPort {

    private final NodeId node;
    private final String release;
    private final String likelyCause;

    /** The refusal of an INUBIT 6.1 node. */
    public RefusingPorts(NodeId node) {
        this(node, "6.1");
    }

    /**
     * The refusal of a node of {@code release} whose StartCLI adapters serve a few reads (6.1;
     * 7.4: feature 025, FR-024).
     */
    public RefusingPorts(NodeId node, String release) {
        this(node, release,
            "INUBIT " + release + " is supported read-only through StartCLI, for a few reads only");
    }

    /** The refusal of a node of {@code release} (e.g. "7.4") with its likely cause. */
    public RefusingPorts(NodeId node, String release, String likelyCause) {
        this.node = Objects.requireNonNull(node, "node");
        this.release = Objects.requireNonNull(release, "release");
        this.likelyCause = Objects.requireNonNull(likelyCause, "likelyCause");
    }

    /** The refusal every method of this class throws. */
    public ToolErrorException refusal() {
        return new ToolErrorException(ToolError.of(ErrorCode.UNSUPPORTED_VERSION,
            "This operation is not available on " + node + " (INUBIT " + release
                + ", StartCLI only); nothing was sent",
            likelyCause,
            "Call list_nodes for what this node supports, or use the INUBIT Workbench")
            .withNode(node));
    }

    @Override
    public void validate(ProcessQuery query) {
        throw refusal();
    }

    @Override
    public Page<ProcessInstance> find(ProcessQuery query) {
        throw refusal();
    }

    @Override
    public ProcessRows findByProcessId(String processId, Instant now,
        Duration hangingThreshold) {
        throw refusal();
    }

    @Override
    public QueueEntries queueEntries(String processId) {
        throw refusal();
    }

    @Override
    public void validate(LogQuery query) {
        throw refusal();
    }

    @Override
    public Page<LogEntry> query(LogQuery query) {
        throw refusal();
    }

    @Override
    public List<InventoryItem> listDiagrams(String owner) {
        throw refusal();
    }

    @Override
    public DiagramDetail diagramDetail(String owner, String name) {
        throw refusal();
    }

    @Override
    public DiagramMetadata diagramMetadata(String name) {
        throw refusal();
    }

    @Override
    public VersionHistory versionHistory(String owner, String type, String group) {
        throw refusal();
    }

    @Override
    public List<ModuleEntry> listModules(String owner) {
        throw refusal();
    }

    /** {@link ProcessControlPort}, {@link ImportPort} and {@link TagPort}. */
    @Override
    public void checkAvailable() {
        throw refusal();
    }

    @Override
    public String restart(String processId, WritePermit permit) {
        throw refusal();
    }

    @Override
    public String kill(String processId, WritePermit permit) {
        throw refusal();
    }

    @Override
    public byte[] exportWorkflowGroup(String owner, String diagramGroup) {
        throw refusal();
    }

    @Override
    public byte[] exportWorkflowGroupWithHistory(String owner, String diagramGroup) {
        throw refusal();
    }

    @Override
    public byte[] exportModule(String owner, String pluginType, String name) {
        throw refusal();
    }

    @Override
    public byte[] exportRelease(String owner, String tag) {
        throw refusal();
    }

    @Override
    public byte[] exportRepository(String path) {
        throw refusal();
    }

    @Override
    public ImportOutcome importArchive(byte[] archive, Mode mode, String owner,
        WritePermit permit) {
        throw refusal();
    }

    @Override
    public void importRepository(byte[] archive, String owner, WritePermit permit) {
        throw refusal();
    }

    @Override
    public History history(String owner, String diagramGroup) {
        throw refusal();
    }

    @Override
    public void tag(String tag, String diagramGroup, String owner, WritePermit permit) {
        throw refusal();
    }

    @Override
    public Result read(String owner, List<DiagramRef> systemDiagrams) {
        throw refusal();
    }

    @Override
    public RawEntryContent read(QueueEntryRef ref, InubitVersion version, Set<EntryPart> parts) {
        throw refusal();
    }

    @Override
    public DownloadedLog download(ServerLogKind kind, InubitVersion version, long deadlineNanos) {
        throw refusal();
    }

    @Override
    public LicenseFacts license() {
        throw refusal();
    }

    @Override
    public ConfigurationView configuration(Optional<String> section, int maxValues,
        int maxChars) {
        throw refusal();
    }

    @Override
    public CliSettingsSnapshot cliSettings(Set<String> parts) {
        throw refusal();
    }

    @Override
    public List<ListedUser> listUsers() {
        throw refusal();
    }

    @Override
    public List<UserFacts> readUsers(List<String> logins) {
        throw refusal();
    }

    @Override
    public List<LoginEntry> loggedIn() {
        throw refusal();
    }

    @Override
    public ModuleDetail module(String diagram, String moduleId) {
        throw refusal();
    }

    @Override
    public LibraryEntry.Listing libraries(String type) {
        throw refusal();
    }

    @Override
    public ClusterNodes nodes(Optional<String> details, InubitVersion version,
        long deadlineNanos) {
        throw refusal();
    }

    @Override
    public IoLogListing list(String processId, String workflow, InubitVersion version,
        long deadlineNanos) {
        throw refusal();
    }

    @Override
    public IoLogRead read(String processId, String workflow, IoMessageRef ref,
        InubitVersion version, long deadlineNanos) {
        throw refusal();
    }

    @Override
    public NodeConfigValues values(List<NodeConfigName> names, InubitVersion version,
        long deadlineNanos) {
        throw refusal();
    }

    @Override
    public String answeringNode(InubitVersion version, long deadlineNanos) {
        throw refusal();
    }

    @Override
    public void raise(TemporaryLevel level, LoggerName logger, InubitVersion version,
        Duration timeout) {
        throw refusal();
    }

    @Override
    public void resetAll(InubitVersion version, Duration timeout) {
        throw refusal();
    }

    @Override
    public boolean maintenanceState() {
        throw refusal();
    }

    @Override
    public String switchMaintenance(boolean on, Optional<Boolean> executeQueued,
        WritePermit permit) {
        throw refusal();
    }

    @Override
    public void switchReadiness(boolean ready, WritePermit permit) {
        throw refusal();
    }

    @Override
    public void switchTrace(boolean on, WritePermit permit) {
        throw refusal();
    }

    @Override
    public TraceLevel setTraceLevel(TraceLevel level, WritePermit permit) {
        throw refusal();
    }

    @Override
    public void triggerMidnightTask(WritePermit permit) {
        throw refusal();
    }

    @Override
    public ErrorProcesses errorProcesses(Instant now) {
        throw refusal();
    }

    @Override
    public String deleteErrorProcesses(WritePermit permit) {
        throw refusal();
    }

    @Override
    public Optional<String> activeTag(String user) {
        throw refusal();
    }

    @Override
    public void setActiveTag(String user, String tag, WritePermit permit) {
        throw refusal();
    }

    @Override
    public void removeActiveTag(String user, WritePermit permit) {
        throw refusal();
    }

    @Override
    public RuntimeExport export(String fileName, boolean excludeModel, ExportFilter filter,
        WritePermit permit) {
        throw refusal();
    }

    @Override
    public List<BlockedProcess> listBlocked(String operationId) {
        throw refusal();
    }

    @Override
    public String resume(String operationId, WritePermit permit) {
        throw refusal();
    }

    @Override
    public String deleteBlocked(String operationId, WritePermit permit) {
        throw refusal();
    }
}
