package de.dadecker.inubit.mcp.domain.model;

import java.util.Set;

/**
 * What a tool needs from an INUBIT node, with its kind and channels as in the spec's
 * "Tool classification" (data-model.md → Capability). {@code list_nodes} and
 * {@code check_artifacts} need no capability.
 */
public enum Capability {
    MONITORING(Kind.READ, Set.of(Channel.REST)),
    /** {@code find_processes}. */
    PROCESS_DIAGNOSIS(Kind.READ, Set.of(Channel.REST)),
    /** {@code query_logs}. */
    LOG_DIAGNOSIS(Kind.READ, Set.of(Channel.REST)),
    /** Diagrams via REST; modules and the history via StartCLI, each admitted on its own. */
    INVENTORY(Kind.READ, Set.of(Channel.REST, Channel.CLI), Admission.PER_CHANNEL),
    /** {@code find_partners}: the Partner Management of system diagrams (feature 018). */
    PARTNER_MANAGEMENT(Kind.READ, Set.of(Channel.REST)),
    WORKSPACE_EXPORT(Kind.READ, Set.of(Channel.CLI)),
    /** StartCLI plus REST reads. */
    DEVELOPMENT_WRITE(Kind.WRITE, Set.of(Channel.CLI, Channel.REST)),
    DEPLOYMENT(Kind.WRITE, Set.of(Channel.CLI, Channel.REST)),
    E2E_TEST(Kind.WRITE, Set.of(Channel.SOAP, Channel.REST)),
    /** REST read plus StartCLI. */
    PROCESS_CONTROL(Kind.WRITE, Set.of(Channel.REST, Channel.CLI)),
    /**
     * {@code read_queue_entry}: REST lookup plus a helper on the INUBIT client (feature 020),
     * admitted for both in one call.
     */
    QUEUE_ENTRY_READ(Kind.READ, Set.of(Channel.REST, Channel.CLI)),
    /** {@code download_server_log} with {@code log: trace}: StartCLI (feature 021). */
    TRACE_LOG_READ(Kind.READ, Set.of(Channel.CLI)),
    /**
     * {@code download_server_log} with {@code log: webservice}: a helper on the INUBIT client
     * (feature 021).
     */
    WEBSERVICE_LOG_READ(Kind.READ, Set.of(Channel.CLI)),
    /**
     * {@code get_server_settings}: REST and StartCLI parts, each admitted by the coverage gate on
     * its own (feature 022, research D-1, D-2).
     */
    SERVER_SETTINGS(Kind.READ, Set.of(Channel.REST, Channel.CLI)),
    /**
     * {@code read_users}: the login list over REST, groups, roles, personal fields and logins
     * over StartCLI (feature 022, US2, research D-20).
     */
    USER_DIRECTORY(Kind.READ, Set.of(Channel.REST, Channel.CLI)),
    /**
     * {@code read_model_details}: a module over REST, the libraries over StartCLI (feature 022,
     * US3, research D-21).
     */
    MODEL_DETAILS(Kind.READ, Set.of(Channel.REST, Channel.CLI)),
    /** {@code list_cluster_nodes}: a helper on the INUBIT client (feature 024). */
    CLUSTER_NODES_READ(Kind.READ, Set.of(Channel.CLI)),
    /** {@code read_io_log}: a helper on the INUBIT client (feature 024). */
    IO_LOG_READ(Kind.READ, Set.of(Channel.CLI)),
    /** {@code get_node_config}: a helper on the INUBIT client (feature 024). */
    NODE_CONFIG_READ(Kind.READ, Set.of(Channel.CLI)),
    /**
     * {@code set_temporary_log_level} and {@code reset_temporary_log_level}: StartCLI
     * {@code trace -nl}/{@code -r} (feature 024).
     */
    LOG_LEVEL_WRITE(Kind.WRITE, Set.of(Channel.CLI)),
    /**
     * {@code operate_server}: maintenance, trace, debug, the midnight task and deleting the
     * processes in ERROR over StartCLI, the readiness and the set of processes in ERROR over REST
     * (feature 022, US4, research D-22).
     */
    SERVER_OPERATION(Kind.WRITE, Set.of(Channel.REST, Channel.CLI)),
    /**
     * {@code manage_tags}: the active tag of a user and the removal of a tag in one diagram group
     * or repository path over StartCLI (feature 022, US4, research D-18).
     */
    TAG_ADMINISTRATION(Kind.WRITE, Set.of(Channel.CLI)),
    /**
     * {@code transfer_runtime_data}: the run-time data export, the blocked processes and their
     * resume and deletion over StartCLI (feature 022, US5, research D-4). A change capability,
     * since the export blocks processes; listing them is a read of it.
     */
    RUNTIME_TRANSFER(Kind.WRITE, Set.of(Channel.CLI)),
    /**
     * The management check of {@code get_inventory_item} and {@code read_model_details}: which
     * system diagrams manage a module, over REST (feature 026, research D-2).
     */
    MODULE_MANAGEMENT(Kind.READ, Set.of(Channel.REST));

    /** Whether the capability only reads from INUBIT or changes it. */
    public enum Kind {
        READ,
        WRITE
    }

    /** Whether the version gate admits a tool call for all its channels at once or per part. */
    private enum Admission {
        WHOLE_CALL,
        PER_CHANNEL
    }

    private final Kind kind;
    private final Set<Channel> channels;
    private final Admission admission;

    Capability(Kind kind, Set<Channel> channels) {
        this(kind, channels, Admission.WHOLE_CALL);
    }

    Capability(Kind kind, Set<Channel> channels, Admission admission) {
        this.kind = kind;
        this.channels = channels;
        this.admission = admission;
    }

    public Kind kind() {
        return kind;
    }

    /** The channels the capability's tools use (unmodifiable). */
    public Set<Channel> channels() {
        return channels;
    }

    /**
     * Whether its tools ask the version gate per channel, so that a part over one channel still
     * runs while another is refused ({@code inventory}); otherwise one call is admitted for all
     * its channels at once.
     */
    public boolean admittedPerChannel() {
        return admission == Admission.PER_CHANNEL;
    }

    /**
     * The capability as named in the spec's tool classification, in refusals and in
     * {@code --check-config}.
     */
    public String label() {
        return switch (this) {
            case MONITORING -> "monitoring";
            case PROCESS_DIAGNOSIS -> "process diagnosis";
            case LOG_DIAGNOSIS -> "log diagnosis";
            case INVENTORY -> "inventory";
            case PARTNER_MANAGEMENT -> "partner management";
            case WORKSPACE_EXPORT -> "workspace export";
            case DEVELOPMENT_WRITE -> "development writes";
            case DEPLOYMENT -> "deployment";
            case E2E_TEST -> "end-to-end test";
            case PROCESS_CONTROL -> "process control";
            case QUEUE_ENTRY_READ -> "reading Queue Manager entries";
            case TRACE_LOG_READ -> "downloading the trace log";
            case WEBSERVICE_LOG_READ -> "downloading the web service log";
            case SERVER_SETTINGS -> "reading server settings";
            case USER_DIRECTORY -> "reading users";
            case MODEL_DETAILS -> "reading model details";
            case CLUSTER_NODES_READ -> "reading the cluster's node list";
            case IO_LOG_READ -> "reading module input/output logging";
            case NODE_CONFIG_READ -> "reading node configuration values";
            case LOG_LEVEL_WRITE -> "changing temporary log levels";
            case SERVER_OPERATION -> "operating the server";
            case TAG_ADMINISTRATION -> "managing tags";
            case RUNTIME_TRANSFER -> "transferring run-time data";
            case MODULE_MANAGEMENT -> "checking module management";
        };
    }
}
