package de.dadecker.inubit.mcp.adapter;

import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.CliSettingsSnapshot;
import de.dadecker.inubit.mcp.domain.model.ConfigurationView;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.LibraryEntry;
import de.dadecker.inubit.mcp.domain.model.LicenseFacts;
import de.dadecker.inubit.mcp.domain.model.ListedUser;
import de.dadecker.inubit.mcp.domain.model.LoginEntry;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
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
import de.dadecker.inubit.mcp.domain.port.ArtifactPort;
import de.dadecker.inubit.mcp.domain.port.ClusterNodePort;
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
 * The version-specific ports of one server: US2 (REST), US3 (REST and CLI exports), US4 (CLI),
 * feature 003 (CLI exports), feature 004 (CLI imports and tags), feature 018 (REST partner
 * management), feature 020 (queue-entry content over the StartCLI client), feature 021 (server
 * log downloads), feature 022 (server settings, US1, the user directory, US2, the model
 * details, US3, and the server operation, US4, each over REST and StartCLI, and the tag
 * administration, US4, and the run-time data transfer, US5, over StartCLI) and feature 024 (the
 * node tools). Built by a {@link PortSetRegistry.Factory} chosen for the node's effective version
 * (feature 009 research D-16); the monitoring port is not part of it.
 */
public record PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
    ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
    TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent,
    ServerLogPort serverLogs, ServerSettingsPort serverSettings,
    UserDirectoryPort userDirectory, ModelDetailPort modelDetails, ClusterNodePort clusterNodes,
    IoLogPort ioLog, NodeConfigPort nodeConfig, LogLevelPort logLevel,
    ServerOperationPort serverOperation, TagAdministrationPort tagAdministration,
    RuntimeTransferPort runtimeTransfer) {

    /**
     * The queue-entry port of port sets without a queue-entry adapter (before feature 020): it
     * refuses as {@link RefusingPorts} refuses, {@code UNSUPPORTED_VERSION} for the entry's node
     * without contact (research D-17).
     */
    static final QueueEntryContentPort NO_QUEUE_ENTRIES = (ref, version, parts) ->
        new RefusingPorts(ref.node()).read(ref, version, parts);

    /**
     * The server-log port of port sets without a server-log adapter (before feature 021): a
     * download fails with {@code CLI_UNAVAILABLE} (research D-19).
     */
    static final ServerLogPort NO_SERVER_LOGS = (kind, version, deadlineNanos) -> {
        throw new ToolErrorException(ToolError.of(ErrorCode.CLI_UNAVAILABLE,
            "Server log downloads are not available on this adapter line",
            "This port set has no server-log adapter",
            "Use a node with an INUBIT 8.1 CLI installation (cliHome)"));
    };

    /** The settings port of port sets without a settings adapter (before feature 022). */
    private static final ServerSettingsPort NO_SERVER_SETTINGS = new ServerSettingsPort() {
        @Override
        public LicenseFacts license() {
            throw noServerSettings();
        }

        @Override
        public ConfigurationView configuration(Optional<String> section, int maxValues,
            int maxChars) {
            throw noServerSettings();
        }

        @Override
        public CliSettingsSnapshot cliSettings(Set<String> parts) {
            throw noServerSettings();
        }
    };

    /** The user-directory port of port sets without a user adapter (before feature 022, US2). */
    private static final UserDirectoryPort NO_USER_DIRECTORY = new UserDirectoryPort() {
        @Override
        public List<ListedUser> listUsers() {
            throw noUserDirectory();
        }

        @Override
        public List<UserFacts> readUsers(List<String> logins) {
            throw noUserDirectory();
        }

        @Override
        public List<LoginEntry> loggedIn() {
            throw noUserDirectory();
        }
    };

    /**
     * The model-detail port of port sets without a model detail adapter (before feature 022,
     * US3).
     */
    private static final ModelDetailPort NO_MODEL_DETAILS = new ModelDetailPort() {
        @Override
        public ModuleDetail module(String diagram, String moduleId) {
            throw noModelDetails();
        }

        @Override
        public LibraryEntry.Listing libraries(String type) {
            throw noModelDetails();
        }
    };

    /**
     * The server operation port of port sets without a server operation adapter (before feature
     * 022, US4).
     */
    private static final ServerOperationPort NO_SERVER_OPERATION = new ServerOperationPort() {
        @Override
        public boolean maintenanceState() {
            throw noServerOperation();
        }

        @Override
        public String switchMaintenance(boolean on, Optional<Boolean> executeQueued,
            WritePermit permit) {
            throw noServerOperation();
        }

        @Override
        public void switchReadiness(boolean ready, WritePermit permit) {
            throw noServerOperation();
        }

        @Override
        public void switchTrace(boolean on, WritePermit permit) {
            throw noServerOperation();
        }

        @Override
        public TraceLevel setTraceLevel(TraceLevel level, WritePermit permit) {
            throw noServerOperation();
        }

        @Override
        public void triggerMidnightTask(WritePermit permit) {
            throw noServerOperation();
        }

        @Override
        public ErrorProcesses errorProcesses(Instant now) {
            throw noServerOperation();
        }

        @Override
        public String deleteErrorProcesses(WritePermit permit) {
            throw noServerOperation();
        }
    };

    /**
     * The tag administration port of port sets without a tag administration adapter (before
     * feature 022, US4).
     */
    private static final TagAdministrationPort NO_TAG_ADMINISTRATION =
        new TagAdministrationPort() {
            @Override
            public Optional<String> activeTag(String user) {
                throw noTagAdministration();
            }

            @Override
            public void setActiveTag(String user, String tag, WritePermit permit) {
                throw noTagAdministration();
            }

            @Override
            public void removeActiveTag(String user, WritePermit permit) {
                throw noTagAdministration();
            }
        };

    /**
     * The run-time transfer port of port sets without a run-time transfer adapter (before feature
     * 022, US5).
     */
    private static final RuntimeTransferPort NO_RUNTIME_TRANSFER = new RuntimeTransferPort() {
        @Override
        public RuntimeExport export(String fileName, boolean excludeModel, ExportFilter filter,
            WritePermit permit) {
            throw noRuntimeTransfer();
        }

        @Override
        public List<BlockedProcess> listBlocked(String operationId) {
            throw noRuntimeTransfer();
        }

        @Override
        public String resume(String operationId, WritePermit permit) {
            throw noRuntimeTransfer();
        }

        @Override
        public String deleteBlocked(String operationId, WritePermit permit) {
            throw noRuntimeTransfer();
        }
    };

    public PortSet {
        Objects.requireNonNull(processes, "processes");
        Objects.requireNonNull(logs, "logs");
        Objects.requireNonNull(inventory, "inventory");
        Objects.requireNonNull(processControl, "processControl");
        Objects.requireNonNull(artifacts, "artifacts");
        Objects.requireNonNull(imports, "imports");
        Objects.requireNonNull(tags, "tags");
        Objects.requireNonNull(partners, "partners");
        Objects.requireNonNull(queueEntryContent, "queueEntryContent");
        Objects.requireNonNull(serverLogs, "serverLogs");
        Objects.requireNonNull(serverSettings, "serverSettings");
        Objects.requireNonNull(userDirectory, "userDirectory");
        Objects.requireNonNull(modelDetails, "modelDetails");
        Objects.requireNonNull(clusterNodes, "clusterNodes");
        Objects.requireNonNull(ioLog, "ioLog");
        Objects.requireNonNull(nodeConfig, "nodeConfig");
        Objects.requireNonNull(logLevel, "logLevel");
        Objects.requireNonNull(serverOperation, "serverOperation");
        Objects.requireNonNull(tagAdministration, "tagAdministration");
        Objects.requireNonNull(runtimeTransfer, "runtimeTransfer");
    }

    /**
     * The ports before feature 022, US5: a run-time transfer call fails with
     * {@code UNSUPPORTED_VERSION}, as the default of {@code Gateway#runtimeTransfer()}. Used by
     * port sets without a run-time transfer adapter.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent,
        ServerLogPort serverLogs, ServerSettingsPort serverSettings,
        UserDirectoryPort userDirectory, ModelDetailPort modelDetails, ClusterNodePort clusterNodes,
        IoLogPort ioLog, NodeConfigPort nodeConfig, LogLevelPort logLevel,
        ServerOperationPort serverOperation, TagAdministrationPort tagAdministration) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            queueEntryContent, serverLogs, serverSettings, userDirectory, modelDetails,
            clusterNodes, ioLog, nodeConfig, logLevel, serverOperation, tagAdministration,
            NO_RUNTIME_TRANSFER);
    }

    /**
     * The ports before the tag administration of feature 022, US4: it fails with
     * {@code UNSUPPORTED_VERSION}, as the default of {@code Gateway#tagAdministration()}. Used by
     * port sets without a tag administration adapter.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent,
        ServerLogPort serverLogs, ServerSettingsPort serverSettings,
        UserDirectoryPort userDirectory, ModelDetailPort modelDetails, ClusterNodePort clusterNodes,
        IoLogPort ioLog, NodeConfigPort nodeConfig, LogLevelPort logLevel,
        ServerOperationPort serverOperation) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            queueEntryContent, serverLogs, serverSettings, userDirectory, modelDetails,
            clusterNodes, ioLog, nodeConfig, logLevel, serverOperation, NO_TAG_ADMINISTRATION);
    }

    /**
     * The ports before feature 022, US4: a server operation fails with
     * {@code UNSUPPORTED_VERSION}, as the default of {@code Gateway#serverOperation()}, the tag
     * administration as by the previous constructor. Used by port sets without a server operation
     * adapter.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent,
        ServerLogPort serverLogs, ServerSettingsPort serverSettings,
        UserDirectoryPort userDirectory, ModelDetailPort modelDetails, ClusterNodePort clusterNodes,
        IoLogPort ioLog, NodeConfigPort nodeConfig, LogLevelPort logLevel) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            queueEntryContent, serverLogs, serverSettings, userDirectory, modelDetails,
            clusterNodes, ioLog, nodeConfig, logLevel, NO_SERVER_OPERATION);
    }

    /**
     * The ports before feature 024: every node-tool call fails with {@code CLI_UNAVAILABLE}
     * (research D-24), a server operation as by the previous constructor. Used by port sets
     * without node-tool adapters.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent,
        ServerLogPort serverLogs, ServerSettingsPort serverSettings,
        UserDirectoryPort userDirectory, ModelDetailPort modelDetails) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            queueEntryContent, serverLogs, serverSettings, userDirectory, modelDetails,
            NodeToolsUnavailable.INSTANCE, NodeToolsUnavailable.INSTANCE,
            NodeToolsUnavailable.INSTANCE, NodeToolsUnavailable.INSTANCE);
    }

    /**
     * The ports before feature 022, US3: a model-detail read fails with
     * {@code UNSUPPORTED_VERSION}, as the default of {@code Gateway#modelDetails()}, a node-tool
     * call as by the previous constructor. Used by port sets without a model detail adapter.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent,
        ServerLogPort serverLogs, ServerSettingsPort serverSettings,
        UserDirectoryPort userDirectory) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            queueEntryContent, serverLogs, serverSettings, userDirectory, NO_MODEL_DETAILS);
    }

    /**
     * The ports before feature 022, US2: a user-directory read fails with
     * {@code UNSUPPORTED_VERSION}, as the default of {@code Gateway#userDirectory()}, a
     * model-detail read and a node-tool call as by the previous constructor. Used by port sets
     * without a user adapter.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent,
        ServerLogPort serverLogs, ServerSettingsPort serverSettings) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            queueEntryContent, serverLogs, serverSettings, NO_USER_DIRECTORY);
    }

    /**
     * The ports before feature 022: a settings read fails with {@code UNSUPPORTED_VERSION}, as
     * the default of {@code Gateway#serverSettings()}, a user-directory read as by the previous
     * constructor. Used by port sets without a settings adapter.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent,
        ServerLogPort serverLogs) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            queueEntryContent, serverLogs, NO_SERVER_SETTINGS);
    }

    /**
     * The ports before feature 021: a server log download fails with {@code CLI_UNAVAILABLE}
     * (research D-19), a settings read as by the previous constructor. Used by port sets
     * without a server-log adapter.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners, QueueEntryContentPort queueEntryContent) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            queueEntryContent, NO_SERVER_LOGS);
    }

    /**
     * The ports before feature 020: queue-entry content is refused as {@link RefusingPorts}
     * refuses it, {@code UNSUPPORTED_VERSION} for the entry's node without contact (research
     * D-17), a server log download as by the previous constructor. Used by port sets without a
     * queue-entry adapter.
     */
    public PortSet(ProcessQueryPort processes, LogPort logs, InventoryPort inventory,
        ProcessControlPort processControl, ArtifactPort artifacts, ImportPort imports,
        TagPort tags, PartnerManagementPort partners) {
        this(processes, logs, inventory, processControl, artifacts, imports, tags, partners,
            NO_QUEUE_ENTRIES);
    }

    private static ToolErrorException noServerSettings() {
        return new ToolErrorException(ToolError.of(ErrorCode.UNSUPPORTED_VERSION,
            "Server settings are not available on this adapter line",
            "This port set has no server settings adapter",
            "Call list_nodes for what this node supports"));
    }

    private static ToolErrorException noUserDirectory() {
        return new ToolErrorException(ToolError.of(ErrorCode.UNSUPPORTED_VERSION,
            "User reads are not available on this adapter line",
            "This port set has no user directory adapter",
            "Call list_nodes for what this node supports"));
    }

    private static ToolErrorException noServerOperation() {
        return new ToolErrorException(ToolError.of(ErrorCode.UNSUPPORTED_VERSION,
            "Server operations are not available on this adapter line",
            "This port set has no server operation adapter",
            "Call list_nodes for what this node supports"));
    }

    private static ToolErrorException noRuntimeTransfer() {
        return new ToolErrorException(ToolError.of(ErrorCode.UNSUPPORTED_VERSION,
            "Run-time data transfer is not available on this adapter line",
            "This port set has no run-time transfer adapter",
            "Call list_nodes for what this node supports"));
    }

    private static ToolErrorException noTagAdministration() {
        return new ToolErrorException(ToolError.of(ErrorCode.UNSUPPORTED_VERSION,
            "Tag administration is not available on this adapter line",
            "This port set has no tag administration adapter",
            "Call list_nodes for what this node supports"));
    }

    private static ToolErrorException noModelDetails() {
        return new ToolErrorException(ToolError.of(ErrorCode.UNSUPPORTED_VERSION,
            "Model details are not available on this adapter line",
            "This port set has no model detail adapter",
            "Call list_nodes for what this node supports"));
    }

    /** The node-tool ports of a port set without node-tool adapters (feature 024). */
    static final class NodeToolsUnavailable
        implements ClusterNodePort, IoLogPort, NodeConfigPort, LogLevelPort {

        static final NodeToolsUnavailable INSTANCE = new NodeToolsUnavailable();

        private static ToolErrorException unavailable() {
            return new ToolErrorException(ToolError.of(ErrorCode.CLI_UNAVAILABLE,
                "The node tools are not available on this adapter line",
                "This port set has no node-tool adapter",
                "Use a node with an INUBIT 8.1 or 9.0 client home (cliHome)"));
        }

        @Override
        public ClusterNodes nodes(Optional<String> details, InubitVersion version,
            long deadlineNanos) {
            throw unavailable();
        }

        @Override
        public IoLogListing list(String processId, String workflow, InubitVersion version,
            long deadlineNanos) {
            throw unavailable();
        }

        @Override
        public IoLogRead read(String processId, String workflow, IoMessageRef ref,
            InubitVersion version, long deadlineNanos) {
            throw unavailable();
        }

        @Override
        public NodeConfigValues values(List<NodeConfigName> names, InubitVersion version,
            long deadlineNanos) {
            throw unavailable();
        }

        @Override
        public String answeringNode(InubitVersion version, long deadlineNanos) {
            throw unavailable();
        }

        @Override
        public void raise(TemporaryLevel level, LoggerName logger, InubitVersion version,
            Duration timeout) {
            throw unavailable();
        }

        @Override
        public void resetAll(InubitVersion version, Duration timeout) {
            throw unavailable();
        }
    }
}
