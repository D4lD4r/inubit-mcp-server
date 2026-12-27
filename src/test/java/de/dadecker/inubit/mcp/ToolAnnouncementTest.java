package de.dadecker.inubit.mcp;

import de.dadecker.inubit.mcp.testing.TestSecrets;
import de.dadecker.inubit.mcp.testing.TraceMatrix;
import de.dadecker.inubit.mcp.testing.WebServiceMatrix;
import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import de.dadecker.inubit.mcp.config.ConfigLoader;
import de.dadecker.inubit.mcp.config.ProfileConfig;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.infra.ClockProvider;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.ToolHandler;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * T012 (feature 012, research D-12, US3-4): a read tool is announced only if some node may run
 * its capability; {@code list_nodes}, {@code get_health} and {@code check_artifacts} always.
 * Feature 019 (research D-15): {@code read_knowledge} always, right after {@code get_health},
 * and {@code record_knowledge} after it with {@code knowledge.recording} on (the default).
 * Feature 020 (T030, FR-002, SC-002): {@code read_queue_entry} only for an opted-in node that may
 * run the capability and has a client home. Feature 021 (T031, FR-002, D-17):
 * {@code download_server_log} for a node with a client home that may download the trace log;
 * T043: or for a node of a group with {@code unsupported.serverLogRead} with a client home that
 * may download the web service log. Feature 022 (T022, contracts/mcp-tools-delta.md
 * "Announcement"): {@code get_server_settings} for a node that may read the server settings, with
 * or without a client home; the production matrix admits it on no version before T025. T035:
 * {@code read_users} likewise for a node that may read the user directory, right after
 * {@code get_server_settings}; the production matrix admits it on no version before T037.
 * T043: {@code read_model_details} likewise for a node that may read the model details, right
 * after {@code read_users}; the production matrix admits it on 8.1 since T046.
 * Feature 024 (T023, FR-002, SC-005, D-6): {@code list_cluster_nodes} only for a node of a group
 * with {@code unsupported.nodeStatusRead} that may list the cluster's nodes and has a client home;
 * T030: {@code read_io_log} the same with {@code unsupported.ioLogRead}; T036:
 * {@code get_node_config} the same with {@code unsupported.nodeConfigRead}; T054:
 * {@code set_temporary_log_level} and {@code reset_temporary_log_level} only for a node with
 * effective write access, {@code unsupported.logLevelWrite} and a client home that may change the
 * log level.
 */
class ToolAnnouncementTest {

    private static final List<String> ALWAYS = List.of("list_nodes", "get_health",
        "read_knowledge", "record_knowledge", "check_artifacts");
    private static final List<String> READS = List.of("find_processes", "query_logs",
        "list_inventory", "get_inventory_item", "export_artifacts", "export_archives",
        "find_partners");

    @TempDir
    Path temp;

    /** The tools announced for groups {@code old} and {@code lab}, both with StartCLI. */
    private List<String> toolNames(String oldLine, String labLine, CapabilityMatrix matrix) {
        String yaml = """
            profile:
              name: acme
            workspace: %s
            groups:
              - name: old
                versionLine: %s
                cli:
                  home: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:1
              - name: lab
                versionLine: %s
                cli:
                  home: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:2
            """.formatted(temp.resolve("workspace"), oldLine, temp.resolve("cli-old"), labLine,
            temp.resolve("cli-lab"));
        return toolNames(yaml, matrix);
    }

    /**
     * Feature 017 (T022, research D-7, plan review 1 finding 6): the tools announced for one node
     * with {@code versionLine}, a {@code defaults.cliClients."9.0"} entry and no other client.
     */
    private List<String> toolNamesWithNineEntry(String versionLine) {
        String yaml = """
            profile:
              name: acme
            workspace: %s
            defaults:
              cliClients:
                "9.0":
                  home: %s
            groups:
              - name: test
                versionLine: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:1
            """.formatted(temp.resolve("workspace"), temp.resolve("cli-9.0"), versionLine);
        return toolNames(yaml, CapabilityMatrix.production());
    }

    private List<String> toolNames(String yaml, CapabilityMatrix matrix) {
        ProfileConfig config = new ConfigLoader(Map.of(), temp, false)
            .parse(yaml, temp.resolve("config.yaml")).config();
        SecretScrubber scrubber = new SecretScrubber();
        ProcessLauncher failing = spec -> {
            throw new IOException("StartCLI must not be launched in this test");
        };
        try (Wiring wiring = new Wiring(config, TestSecrets.store(Map.of()), scrubber,
            ClockProvider.system(), path -> false, false, failing, Map.of(), () -> {
                throw new AssertionError("no node reads from the Parameter Store");
            }, TestWiring.TEST_CONFIG_LOCATION, temp.resolve("home"), matrix)) {
            return wiring.toolHandlers().stream().map(ToolHandler::name).toList();
        }
    }

    /**
     * Feature 020 (T030, FR-002, research D-15): the tools announced for one group {@code test}
     * with {@code versionLine} and the group lines {@code groupLines} (indented as in the profile),
     * one node and a {@code defaults.cliClients."9.0"} entry only if {@code nineEntry}.
     */
    private List<String> queueEntryTools(String versionLine, String groupLines,
        boolean nineEntry) {
        return groupTools(versionLine, groupLines, nineEntry, CapabilityMatrix.production());
    }

    /** As {@link #queueEntryTools}, with {@code matrix}. */
    private List<String> groupTools(String versionLine, String groupLines, boolean nineEntry,
        CapabilityMatrix matrix) {
        String defaults = nineEntry ? """
            defaults:
              cliClients:
                "9.0":
                  home: %s
            """.formatted(temp.resolve("cli-9.0")) : "";
        String yaml = """
            profile:
              name: acme
            workspace: %s
            %sgroups:
              - name: test
                versionLine: %s
            %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:1
            """.formatted(temp.resolve("workspace"), defaults, versionLine, groupLines);
        return toolNames(yaml, matrix);
    }

    private String cliHome() {
        return "    cli:\n      home: " + temp.resolve("cli-test");
    }

    private static String optIn(String value) {
        return "    unsupported:\n      queueEntryRead: " + value;
    }

    @Test
    void withoutAnOptInTheToolListIsUnchangedByFeature020() {
        // feature 021 T033: an AUTO node with a client home also announces download_server_log;
        // feature 022 T025, T037, T046: and get_server_settings, read_users and
        // read_model_details, as it may run 8.1
        List<String> withoutFeature020 = List.of("list_nodes", "get_health",
            "read_knowledge", "record_knowledge", "find_processes", "query_logs",
            "download_server_log", "get_server_settings", "read_users", "read_model_details",
            "list_inventory", "get_inventory_item", "find_partners", "export_artifacts",
            "export_archives", "check_artifacts");

        assertThat(queueEntryTools("AUTO", cliHome(), false))
            .containsExactlyElementsOf(withoutFeature020);
        assertThat(queueEntryTools("AUTO", optIn("false") + "\n" + cliHome(), false))
            .containsExactlyElementsOf(withoutFeature020);
    }

    @Test
    void anOptedInAutoNodeWithAClientHomeAnnouncesTheQueueEntryRead() {
        assertThat(queueEntryTools("AUTO", optIn("true") + "\n" + cliHome(), false))
            .containsExactly("list_nodes", "get_health", "read_knowledge", "record_knowledge",
                "find_processes", "query_logs", "read_queue_entry", "download_server_log",
                "get_server_settings", "read_users", "read_model_details", "list_inventory",
                "get_inventory_item", "find_partners", "export_artifacts", "export_archives",
                "check_artifacts");
    }

    @Test
    void anOptedInEightOneNodeWithAClientHomeAnnouncesIt() {
        assertThat(queueEntryTools("V8_1", optIn("true") + "\n" + cliHome(), false))
            .contains("read_queue_entry");
    }

    @Test
    void anOptedInSixOneNodeDoesNotAnnounceIt() {
        assertThat(queueEntryTools("V6_1", optIn("true") + "\n" + cliHome(), false))
            .doesNotContain("read_queue_entry");
    }

    @Test
    void anOptedInNineZeroNodeWithItsClientAnnouncesIt() {
        // CapabilityMatrix.production(): 9.0 is supported since its recording (T038)
        assertThat(queueEntryTools("V9_0", optIn("true"), true))
            .contains("export_artifacts", "read_queue_entry");
    }

    @Test
    void anOptedInNodeWithoutAClientHomeDoesNotAnnounceIt() {
        assertThat(queueEntryTools("AUTO", optIn("true"), false))
            .doesNotContain("read_queue_entry", "export_artifacts");
    }

    @Test
    void theOptInAndTheClientHomeMustBeOnTheSameNode() {
        String yaml = """
            profile:
              name: acme
            workspace: %s
            groups:
              - name: test
                unsupported:
                  queueEntryRead: true
                nodes:
                  - name: node1
                    baseUrl: https://localhost:1
              - name: prod
                cli:
                  home: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:2
            """.formatted(temp.resolve("workspace"), temp.resolve("cli-prod"));

        assertThat(toolNames(yaml, CapabilityMatrix.production())).contains("export_artifacts")
            .doesNotContain("read_queue_entry");
    }

    @Test
    void theKnowledgeToolsFollowGetHealthEvenWithoutAnyReadTool() {
        assertThat(toolNames("V6_1", "V6_1", CapabilityMatrix.production()).subList(0, 4))
            .containsExactly("list_nodes", "get_health", "read_knowledge", "record_knowledge");
    }

    @Test
    void aNodePinnedToEightOneDoesNotAnnounceTheExportsForANineEntry() {
        assertThat(toolNamesWithNineEntry("V8_1")).doesNotContain("export_artifacts",
            "export_archives");
    }

    @Test
    void aNodePinnedToNineZeroAnnouncesTheExportsForItsEntry() {
        assertThat(toolNamesWithNineEntry("V9_0")).contains("export_artifacts",
            "export_archives");
    }

    @Test
    void anAutoNodeAnnouncesTheExportsForAnyEntry() {
        assertThat(toolNamesWithNineEntry("AUTO")).contains("export_artifacts",
            "export_archives");
    }

    @Test
    void aNodeOnNineWithoutMinorUsesOnlyTheVersionlessClient() {
        assertThat(toolNamesWithNineEntry("V9_X")).doesNotContain("export_artifacts",
            "export_archives");
    }

    @Test
    void onlySixOneNodesAnnounceProcessDiagnosisAsTheOnlyReadTool() {
        // feature 025 (T035, FR-036): process diagnosis is unverified on 6.1
        List<String> names = toolNames("V6_1", "V6_1", CapabilityMatrix.production());

        assertThat(names).containsAll(ALWAYS).contains("find_processes")
            .doesNotContain("query_logs", "list_inventory", "get_inventory_item",
                "export_artifacts", "export_archives", "find_partners");
    }

    @Test
    void aMixedProfileAnnouncesEveryReadTool() {
        List<String> names = toolNames("V6_1", "V8_1", CapabilityMatrix.production());

        assertThat(names).containsAll(ALWAYS).containsAll(READS);
    }

    @Test
    void onlySevenFourNodesAnnounceTheToolsThatAreAlwaysAnnouncedAndFindProcesses() {
        // feature 025 T012 (FR-009, research D-8), T035 (FR-030): of the 7.4 capabilities only
        // monitoring and process diagnosis are unverified, so find_processes is the only read
        // tool announced, and no opt-in, write or log-level tool, even with write access and
        // every opt-in (development, deployment and e2e tools: DevelopmentWiringTest); with and
        // without a client home, as the announcement does not depend on a client
        List<String> expected = Stream.concat(ALWAYS.stream(), Stream.of("find_processes"))
            .toList();
        String optIns = writeEnabled(true) + "    unsupported:\n"
            + "      queueEntryRead: true\n      serverLogRead: true\n"
            + "      nodeStatusRead: true\n      ioLogRead: true\n"
            + "      nodeConfigRead: true\n      logLevelWrite: true\n";
        for (String line : List.of("V7_4", "\"7.4.0.90\"")) {
            for (String groupLines : List.of(optIns + cliHome(), optIns.stripTrailing())) {
                assertThat(groupTools(line, groupLines, false, CapabilityMatrix.production()))
                    .as(line + " " + groupLines).containsExactlyInAnyOrderElementsOf(expected);
            }
        }
        assertThat(toolNames("V7_4", "\"7.4.0.90\"", CapabilityMatrix.production()))
            .containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void anAutoProfileAnnouncesEveryReadTool() {
        List<String> names = toolNames("AUTO", "AUTO", CapabilityMatrix.production());

        assertThat(names).containsAll(ALWAYS).containsAll(READS);
    }

    // --- feature 021 T031: download_server_log (FR-002, US1-6, SC-002, research D-17) ---------

    @Test
    void aClientHomeWithoutAnyUnsupportedSettingAnnouncesTheDownload() {
        // US1-6: no opt-in needed for the trace log
        // feature 022 T022: the test matrix also admits the server settings on 8.1; T035: and
        // the user directory; T043: and the model details
        assertThat(groupTools("V8_1", cliHome(), false, TraceMatrix.admittingEightOne()))
            .containsExactly("list_nodes", "get_health", "read_knowledge", "record_knowledge",
                "find_processes", "query_logs", "download_server_log", "get_server_settings",
                "read_users", "read_model_details", "list_inventory", "get_inventory_item",
                "find_partners", "export_artifacts", "export_archives", "check_artifacts");
        assertThat(groupTools("AUTO", cliHome(), false, TraceMatrix.admittingEightOne()))
            .as("an AUTO node may run 8.1").contains("download_server_log");
    }

    @Test
    void theDownloadIsOfferedInReadOnlyModeAlsoOnAProductionGroupWithoutAnyOptIn() {
        // FR-002: independent of write.*, archives.* and the production write opt-ins
        for (String groupLines : List.of(cliHome(), "    production: true\n" + cliHome(),
            "    write:\n      enabled: false\n" + cliHome())) {
            assertThat(groupTools("V8_1", groupLines, false, TraceMatrix.admittingEightOne()))
                .as(groupLines).contains("download_server_log")
                .doesNotContain("restart_process", "kill_process", "import_artifacts");
        }
    }

    @Test
    void withoutAClientHomeAnywhereTheDownloadIsNotAnnounced() {
        assertThat(groupTools("V8_1", "", false, TraceMatrix.admittingEightOne()))
            .doesNotContain("download_server_log", "export_artifacts");
    }

    @Test
    void nodesPinnedToSixOneOnlyDoNotAnnounceTheDownload() {
        assertThat(toolNames("V6_1", "V6_1", TraceMatrix.admittingEightOne()))
            .doesNotContain("download_server_log");
        assertThat(toolNames("V6_1", "V8_1", TraceMatrix.admittingEightOne()))
            .contains("download_server_log");
    }

    @Test
    void onTheProductionMatrixThe81And90RecordingsAnnounceTheDownload() {
        // T033: 8.1 admits the trace log, so an 8.1 and an AUTO node with a client home run it;
        // feature 022 T025, T037: 8.1 (and so an AUTO node) also admits the server settings and
        // the users; T026, T037a: 9.0 admits the server settings and the users; feature 022
        // T046, T046a: 8.1 (and so an AUTO node) and 9.0 also admit the model details
        List<String> withDownload = List.of("list_nodes", "get_health", "read_knowledge",
            "record_knowledge", "find_processes", "query_logs", "download_server_log",
            "list_inventory", "get_inventory_item", "find_partners", "export_artifacts",
            "export_archives", "check_artifacts");
        List<String> withModelDetails = new ArrayList<>(withDownload);
        withModelDetails.add(withModelDetails.indexOf("list_inventory"), "get_server_settings");
        withModelDetails.add(withModelDetails.indexOf("list_inventory"), "read_users");
        withModelDetails.add(withModelDetails.indexOf("list_inventory"), "read_model_details");
        assertThat(groupTools("V8_1", cliHome(), false, CapabilityMatrix.production()))
            .containsExactlyElementsOf(withModelDetails);
        assertThat(groupTools("AUTO", cliHome(), false, CapabilityMatrix.production()))
            .containsExactlyElementsOf(withModelDetails);
        // feature 021 T046: 8.1 also admits the web service log, which adds no tool for an
        // opted-in node
        assertThat(groupTools("V8_1", serverLogOptIn("true") + "\n" + cliHome(), false,
            CapabilityMatrix.production())).containsExactlyElementsOf(withModelDetails);
        // T051: 9.0 admits the trace log, so a node pinned to 9.0 with a 9.0 client runs it
        assertThat(groupTools("V9_0", "", true, CapabilityMatrix.production()))
            .containsExactlyElementsOf(withModelDetails);
        // T052: 9.0 also admits the web service log, which adds no tool for an opted-in node
        assertThat(groupTools("V9_0", serverLogOptIn("true"), true,
            CapabilityMatrix.production())).containsExactlyElementsOf(withModelDetails);
    }

    // --- feature 021 T043: the web service branch of download_server_log (FR-002, D-17) ----
    // the test matrix admits no trace log, so only the web service branch can announce the tool

    private static String serverLogOptIn(String value) {
        return "    unsupported:\n      serverLogRead: " + value;
    }

    /**
     * The tools announced for group {@code old} ({@code optedInLine}, {@code serverLogRead: true},
     * a client home only if {@code optedInClient}) next to group {@code lab} (8.1, client home,
     * no opt-in), with {@link WebServiceMatrix#admittingEightOneWithoutTrace()}.
     */
    private List<String> webServiceTools(String optedInLine, boolean optedInClient) {
        String client = optedInClient ? """
                cli:
                  home: %s
            """.formatted(temp.resolve("cli-old")) : "";
        String yaml = """
            profile:
              name: acme
            workspace: %s
            groups:
              - name: old
                versionLine: %s
                unsupported:
                  serverLogRead: true
            %s    nodes:
                  - name: node1
                    baseUrl: https://localhost:1
              - name: lab
                versionLine: V8_1
                cli:
                  home: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:2
            """.formatted(temp.resolve("workspace"), optedInLine, client,
            temp.resolve("cli-lab"));
        return toolNames(yaml, WebServiceMatrix.admittingEightOneWithoutTrace());
    }

    @Test
    void anOptedInNodeWithAClientHomeAnnouncesTheDownloadForTheWebServiceLog() {
        CapabilityMatrix matrix = WebServiceMatrix.admittingEightOneWithoutTrace();
        // feature 022 T022: the test matrix also admits the server settings on 8.1; T035: and
        // the user directory; T043: and the model details
        assertThat(groupTools("V8_1", serverLogOptIn("true") + "\n" + cliHome(), false, matrix))
            .containsExactly("list_nodes", "get_health", "read_knowledge", "record_knowledge",
                "find_processes", "query_logs", "download_server_log", "get_server_settings",
                "read_users", "read_model_details", "list_inventory", "get_inventory_item",
                "find_partners", "export_artifacts", "export_archives", "check_artifacts");
        assertThat(groupTools("AUTO", serverLogOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("an AUTO node may run 8.1").contains("download_server_log");
        assertThat(webServiceTools("V8_1", true)).contains("download_server_log");
    }

    @Test
    void withoutTheOptInTheWebServiceLogDoesNotAnnounceTheDownload() {
        CapabilityMatrix matrix = WebServiceMatrix.admittingEightOneWithoutTrace();
        assertThat(groupTools("V8_1", cliHome(), false, matrix))
            .contains("export_artifacts").doesNotContain("download_server_log");
        assertThat(groupTools("V8_1", serverLogOptIn("false") + "\n" + cliHome(), false, matrix))
            .contains("export_artifacts").doesNotContain("download_server_log");
    }

    @Test
    void anOptInOnlyOnAGroupPinnedToSixOneOrWithoutAClientHomeDoesNotAnnounceIt() {
        // lab has a client home on 8.1 but no opt-in
        assertThat(webServiceTools("V6_1", true)).doesNotContain("download_server_log");
        assertThat(webServiceTools("V8_1", false)).doesNotContain("download_server_log");
    }

    // --- feature 024 T023: list_cluster_nodes (FR-002, SC-005, research D-6) -----------------

    /** The T001 reference (SC-005): the tools of a client home on 8.1 or AUTO without opt-in. */
    private static final List<String> REFERENCE = List.of("list_nodes", "get_health",
        "read_knowledge", "record_knowledge", "find_processes", "query_logs", "download_server_log",
        "get_server_settings", "read_users", "read_model_details",
        "list_inventory", "get_inventory_item",
        "find_partners", "export_artifacts", "export_archives", "check_artifacts");

    private static String nodeStatusOptIn(String value) {
        return "    unsupported:\n      nodeStatusRead: " + value;
    }

    @Test
    void anOptedInNodeWithAClientHomeAnnouncesListClusterNodes() {
        // TraceMatrix admits every capability on 8.1 but the web service log, the cluster's
        // node list included
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", nodeStatusOptIn("true") + "\n" + cliHome(), false,
            matrix)).containsExactly("list_nodes", "get_health", "read_knowledge",
                "record_knowledge", "find_processes", "query_logs", "download_server_log",
                "get_server_settings", "read_users", "read_model_details",
                "list_cluster_nodes", "list_inventory",
                "get_inventory_item", "find_partners", "export_artifacts", "export_archives",
                "check_artifacts");
        assertThat(groupTools("AUTO", nodeStatusOptIn("true") + "\n" + cliHome(), false,
            matrix)).as("an AUTO node may run 8.1").contains("list_cluster_nodes");
        assertThat(groupTools("V8_1", "    production: true\n    write:\n      enabled: false\n"
            + nodeStatusOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("read-only, independent of write.*").contains("list_cluster_nodes");
    }

    @Test
    void withoutTheOptInOrAClientHomeListClusterNodesIsNotAnnounced() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", cliHome(), false, matrix))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V8_1", nodeStatusOptIn("false") + "\n" + cliHome(), false,
            matrix)).containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V8_1", nodeStatusOptIn("true"), false, matrix))
            .doesNotContain("list_cluster_nodes", "export_artifacts");
    }

    @Test
    void aNodePinnedToSixOneDoesNotAnnounceListClusterNodes() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V6_1", nodeStatusOptIn("true") + "\n" + cliHome(), false,
            matrix)).doesNotContain("list_cluster_nodes");
        // the opt-in on the 6.1 group, the 8.1 client home on another group without it
        String yaml = """
            profile:
              name: acme
            workspace: %s
            groups:
              - name: legacy
                versionLine: V6_1
                unsupported:
                  nodeStatusRead: true
                cli:
                  home: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:1
              - name: test
                versionLine: V8_1
                cli:
                  home: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:2
            """.formatted(temp.resolve("workspace"), temp.resolve("cli-legacy"),
            temp.resolve("cli-test"));
        assertThat(toolNames(yaml, matrix)).contains("download_server_log")
            .doesNotContain("list_cluster_nodes");
    }

    @Test
    void onTheProductionMatrixListClusterNodesIsAnnouncedForAnOptedInNodeOf81Or90OrAuto() {
        // since T025 the production matrix supports CLUSTER_NODES_READ on 8.1, since T062 on 9.0
        CapabilityMatrix production = CapabilityMatrix.production();
        List<String> withClusterNodes = List.of("list_nodes", "get_health", "read_knowledge",
            "record_knowledge", "find_processes", "query_logs", "download_server_log",
            "get_server_settings", "read_users", "read_model_details",
            "list_cluster_nodes", "list_inventory",
            "get_inventory_item", "find_partners", "export_artifacts", "export_archives",
            "check_artifacts");
        assertThat(groupTools("V8_1", nodeStatusOptIn("true") + "\n" + cliHome(), false,
            production)).containsExactlyElementsOf(withClusterNodes);
        assertThat(groupTools("AUTO", nodeStatusOptIn("true") + "\n" + cliHome(), false,
            production)).containsExactlyElementsOf(withClusterNodes);
        assertThat(groupTools("V9_0", nodeStatusOptIn("true"), true, production))
            .containsExactlyElementsOf(withClusterNodes);
        assertThat(groupTools("V9_0", "", true, production))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V9_0", nodeStatusOptIn("true"), false, production))
            .as("without a 9.0 client").doesNotContain("list_cluster_nodes");
        assertThat(groupTools("V8_1", cliHome(), false, production))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("AUTO", cliHome(), false, production))
            .containsExactlyElementsOf(REFERENCE);
    }

    // --- feature 024 T030: read_io_log (FR-002, SC-005, research D-6) --------------------------

    private static String ioLogOptIn(String value) {
        return "    unsupported:\n      ioLogRead: " + value;
    }

    @Test
    void anOptedInNodeWithAClientHomeAnnouncesReadIoLog() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", ioLogOptIn("true") + "\n" + cliHome(), false, matrix))
            .containsExactly("list_nodes", "get_health", "read_knowledge", "record_knowledge",
                "find_processes", "query_logs", "download_server_log",
                "get_server_settings", "read_users", "read_model_details",
                "read_io_log",
                "list_inventory", "get_inventory_item", "find_partners", "export_artifacts",
                "export_archives", "check_artifacts");
        assertThat(groupTools("V8_1", "    unsupported:\n      nodeStatusRead: true\n"
            + "      ioLogRead: true\n" + cliHome(), false, matrix))
            .as("after list_cluster_nodes")
            .containsSubsequence("list_cluster_nodes", "read_io_log", "list_inventory");
        assertThat(groupTools("AUTO", ioLogOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("an AUTO node may run 8.1").contains("read_io_log");
        assertThat(groupTools("V8_1", "    production: true\n    write:\n      enabled: false\n"
            + ioLogOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("read-only, independent of write.*").contains("read_io_log");
    }

    @Test
    void withoutTheOptInOrAClientHomeReadIoLogIsNotAnnounced() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", ioLogOptIn("false") + "\n" + cliHome(), false, matrix))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V8_1", ioLogOptIn("true"), false, matrix))
            .doesNotContain("read_io_log", "export_artifacts");
        assertThat(groupTools("V8_1", nodeStatusOptIn("true") + "\n" + cliHome(), false,
            matrix)).as("another node-tool opt-in").doesNotContain("read_io_log");
        assertThat(groupTools("V6_1", ioLogOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("pinned to 6.1").doesNotContain("read_io_log");
    }

    @Test
    void onTheProductionMatrixReadIoLogIsNotAnnouncedBeforeItsRecording() {
        // IO_LOG_READ stays unsupported on 8.1 and 9.0 until T032
        CapabilityMatrix production = CapabilityMatrix.production();
        assertThat(groupTools("V8_1", ioLogOptIn("true") + "\n" + cliHome(), false, production))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("AUTO", ioLogOptIn("true") + "\n" + cliHome(), false, production))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V9_0", ioLogOptIn("true"), true, production))
            .containsExactlyElementsOf(REFERENCE);
    }

    // --- feature 024 T036: get_node_config (FR-002, SC-005, research D-6) ----------------------

    private static String nodeConfigOptIn(String value) {
        return "    unsupported:\n      nodeConfigRead: " + value;
    }

    @Test
    void anOptedInNodeWithAClientHomeAnnouncesGetNodeConfig() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", nodeConfigOptIn("true") + "\n" + cliHome(), false, matrix))
            .containsExactly("list_nodes", "get_health", "read_knowledge", "record_knowledge",
                "find_processes", "query_logs", "download_server_log",
                "get_server_settings", "read_users", "read_model_details",
                "get_node_config",
                "list_inventory", "get_inventory_item", "find_partners", "export_artifacts",
                "export_archives", "check_artifacts");
        assertThat(groupTools("V8_1", "    unsupported:\n      nodeStatusRead: true\n"
            + "      ioLogRead: true\n      nodeConfigRead: true\n" + cliHome(), false, matrix))
            .as("after list_cluster_nodes and read_io_log")
            .containsSubsequence("list_cluster_nodes", "read_io_log", "get_node_config",
                "list_inventory");
        assertThat(groupTools("AUTO", nodeConfigOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("an AUTO node may run 8.1").contains("get_node_config");
        assertThat(groupTools("V8_1", "    production: true\n    write:\n      enabled: false\n"
            + nodeConfigOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("read-only, independent of write.*").contains("get_node_config");
    }

    @Test
    void withoutTheOptInOrAClientHomeGetNodeConfigIsNotAnnounced() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", nodeConfigOptIn("false") + "\n" + cliHome(), false, matrix))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V8_1", nodeConfigOptIn("true"), false, matrix))
            .doesNotContain("get_node_config", "export_artifacts");
        assertThat(groupTools("V8_1", ioLogOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("another node-tool opt-in").doesNotContain("get_node_config");
        assertThat(groupTools("V6_1", nodeConfigOptIn("true") + "\n" + cliHome(), false, matrix))
            .as("pinned to 6.1").doesNotContain("get_node_config");
    }

    @Test
    void onTheProductionMatrixGetNodeConfigIsAnnouncedForAnOptedInNodeOf81Or90OrAuto() {
        // since T038 the production matrix supports NODE_CONFIG_READ on 8.1, since T064 on 9.0
        CapabilityMatrix production = CapabilityMatrix.production();
        List<String> withNodeConfig = List.of("list_nodes", "get_health", "read_knowledge",
            "record_knowledge", "find_processes", "query_logs", "download_server_log",
            "get_server_settings", "read_users", "read_model_details",
            "get_node_config", "list_inventory",
            "get_inventory_item", "find_partners", "export_artifacts", "export_archives",
            "check_artifacts");
        assertThat(groupTools("V8_1", nodeConfigOptIn("true") + "\n" + cliHome(), false,
            production)).containsExactlyElementsOf(withNodeConfig);
        assertThat(groupTools("AUTO", nodeConfigOptIn("true") + "\n" + cliHome(), false,
            production)).containsExactlyElementsOf(withNodeConfig);
        assertThat(groupTools("V9_0", nodeConfigOptIn("true"), true, production))
            .containsExactlyElementsOf(withNodeConfig);
        assertThat(groupTools("V9_0", "", true, production))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V9_0", nodeConfigOptIn("true"), false, production))
            .as("without a 9.0 client").doesNotContain("get_node_config");
        assertThat(groupTools("V8_1", cliHome(), false, production))
            .containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("AUTO", cliHome(), false, production))
            .containsExactlyElementsOf(REFERENCE);
    }

    // --- feature 024 T054: the log-level tools (FR-002, FR-040, SC-005, research D-6) ----------

    private static final List<String> LOG_LEVEL_TOOLS = List.of("set_temporary_log_level",
        "reset_temporary_log_level");

    private static String writeEnabled(boolean enabled) {
        return "    write:\n      enabled: " + enabled + "\n";
    }

    private static String logLevelOptIn(String value) {
        return "    unsupported:\n      logLevelWrite: " + value + "\n";
    }

    @Test
    void aNodeWithWriteAccessTheOptInAndAClientHomeAnnouncesBothLogLevelTools() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", writeEnabled(true) + logLevelOptIn("true") + cliHome(),
            false, matrix))
            .containsExactly("list_nodes", "get_health", "read_knowledge", "record_knowledge",
                "find_processes", "query_logs", "download_server_log",
                "get_server_settings", "read_users", "read_model_details",
                "list_inventory",
                "get_inventory_item", "find_partners", "export_artifacts", "export_archives",
                "check_artifacts", "restart_process", "kill_process", "operate_server",
                "manage_tags", "set_temporary_log_level", "reset_temporary_log_level");
        assertThat(groupTools("AUTO", writeEnabled(true) + logLevelOptIn("true") + cliHome(),
            false, matrix)).as("an AUTO node may run 8.1").containsAll(LOG_LEVEL_TOOLS);
        assertThat(groupTools("V8_1", "    production: true\n    write:\n      enabled: true\n"
            + "      productionOptIn: true\n" + logLevelOptIn("true") + cliHome(), false, matrix))
            .as("production with write.productionOptIn").containsAll(LOG_LEVEL_TOOLS);
    }

    @Test
    void withoutWriteAccessTheOptInOrAClientHomeTheLogLevelToolsAreNotAnnounced() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", writeEnabled(false) + logLevelOptIn("true") + cliHome(),
            false, matrix)).as("write disabled").containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V8_1", logLevelOptIn("true") + cliHome(), false, matrix))
            .as("write not configured").containsExactlyElementsOf(REFERENCE);
        assertThat(groupTools("V8_1", "    production: true\n" + writeEnabled(true)
            + logLevelOptIn("true") + cliHome(), false, matrix))
            .as("production without write.productionOptIn")
            .doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
        assertThat(groupTools("V8_1", writeEnabled(true) + logLevelOptIn("false") + cliHome(),
            false, matrix)).as("without the opt-in").contains("restart_process")
            .doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
        assertThat(groupTools("V8_1", writeEnabled(true) + cliHome(), false, matrix))
            .as("opt-in not set").doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
        assertThat(groupTools("V8_1", writeEnabled(true) + logLevelOptIn("true"), false, matrix))
            .as("without a client home").contains("restart_process")
            .doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
        assertThat(groupTools("V6_1", writeEnabled(true) + logLevelOptIn("true") + cliHome(),
            false, matrix)).as("pinned to 6.1").doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
    }

    @Test
    void theWriteAccessTheOptInAndTheClientHomeMustBeOnTheSameNode() {
        String yaml = """
            profile:
              name: acme
            workspace: %s
            groups:
              - name: test
                versionLine: V8_1
                write:
                  enabled: true
                cli:
                  home: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:1
              - name: lab
                versionLine: V8_1
                unsupported:
                  logLevelWrite: true
                cli:
                  home: %s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:2
            """.formatted(temp.resolve("workspace"), temp.resolve("cli-test"),
            temp.resolve("cli-lab"));

        assertThat(toolNames(yaml, TraceMatrix.admittingEightOne())).contains("restart_process")
            .doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
    }

    @Test
    void onTheProductionMatrixTheLogLevelToolsAreAnnouncedForAnOptedInNodeOf81Or90OrAuto() {
        // since T058 the production matrix supports LOG_LEVEL_WRITE on 8.1, since T065 on 9.0
        CapabilityMatrix production = CapabilityMatrix.production();
        for (String line : List.of("V8_1", "AUTO")) {
            assertThat(groupTools(line, writeEnabled(true) + logLevelOptIn("true") + cliHome(),
                false, production)).as(line).containsAll(LOG_LEVEL_TOOLS);
            assertThat(groupTools(line, writeEnabled(true) + cliHome(), false, production))
                .as(line + " without the opt-in").doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
        }
        assertThat(groupTools("V9_0", writeEnabled(true) + logLevelOptIn("true"), true,
            production)).containsAll(LOG_LEVEL_TOOLS);
        assertThat(groupTools("V9_0", writeEnabled(true), true, production))
            .as("9.0 without the opt-in").doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
        assertThat(groupTools("V9_0", logLevelOptIn("true"), true, production))
            .as("9.0 without write access").doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
        assertThat(groupTools("V9_0", writeEnabled(true) + logLevelOptIn("true"), false,
            production)).as("without a 9.0 client").doesNotContainAnyElementsOf(LOG_LEVEL_TOOLS);
    }

    // --- feature 022 T022: get_server_settings (contracts/mcp-tools-delta.md "Announcement") --

    @Test
    void onTheProductionMatrixTheServerSettingsAreAnnouncedFor81And90() {
        // T025 flipped 8.1, T026 flipped 9.0
        assertThat(groupTools("V8_1", cliHome(), false, CapabilityMatrix.production()))
            .contains("get_server_settings");
        assertThat(groupTools("V8_1", "", false, CapabilityMatrix.production()))
            .as("research D-1: without a client the StartCLI parts are unavailable")
            .contains("get_server_settings");
        assertThat(groupTools("AUTO", cliHome(), false, CapabilityMatrix.production()))
            .as("an AUTO node may run 8.1").contains("get_server_settings");
        assertThat(toolNames("V6_1", "V8_1", CapabilityMatrix.production()))
            .contains("get_server_settings");
        assertThat(groupTools("V9_0", "", true, CapabilityMatrix.production()))
            .contains("get_server_settings");
        assertThat(toolNames("V6_1", "V6_1", CapabilityMatrix.production()))
            .doesNotContain("get_server_settings");
    }

    @Test
    void aMatrixAdmittingTheServerSettingsAnnouncesThemWithoutAClientHome() {
        // research D-1: allowed without a client; the StartCLI parts are then unavailable
        // feature 022 T035: the test matrix also admits the user directory on 8.1; T043: and
        // the model details
        assertThat(groupTools("V8_1", "", false, TraceMatrix.admittingEightOne()))
            .containsExactly("list_nodes", "get_health", "read_knowledge", "record_knowledge",
                "find_processes", "query_logs", "get_server_settings", "read_users",
                "read_model_details", "list_inventory", "get_inventory_item", "find_partners",
                "check_artifacts");
        assertThat(groupTools("AUTO", "", false, TraceMatrix.admittingEightOne()))
            .as("an AUTO node may run 8.1").contains("get_server_settings");
        assertThat(toolNames("V6_1", "V8_1", TraceMatrix.admittingEightOne()))
            .contains("get_server_settings");
    }

    @Test
    void nodesPinnedToVersionsWithoutTheServerSettingsDoNotAnnounceThem() {
        assertThat(toolNames("V6_1", "V6_1", TraceMatrix.admittingEightOne()))
            .doesNotContain("get_server_settings");
        assertThat(groupTools("V9_0", "", true, TraceMatrix.admittingEightOne()))
            .doesNotContain("get_server_settings");
    }

    // --- feature 022 T035: read_users (contracts/mcp-tools-delta.md "Announcement") ---------

    @Test
    void aMatrixAdmittingTheUserDirectoryAnnouncesReadUsersWithOrWithoutAClientHome() {
        // without a client the users view lists the logins with groups and roles unavailable
        for (String groupLines : List.of("", cliHome())) {
            List<String> names = groupTools("V8_1", groupLines, false,
                TraceMatrix.admittingEightOne());
            assertThat(names).as(groupLines).contains("read_users");
            assertThat(names.indexOf("read_users")).as("right after get_server_settings")
                .isEqualTo(names.indexOf("get_server_settings") + 1);
        }
        assertThat(groupTools("AUTO", "", false, TraceMatrix.admittingEightOne()))
            .as("an AUTO node may run 8.1").contains("read_users");
        assertThat(toolNames("V6_1", "V8_1", TraceMatrix.admittingEightOne()))
            .contains("read_users");
    }

    @Test
    void nodesPinnedToVersionsWithoutTheUserDirectoryDoNotAnnounceReadUsers() {
        assertThat(toolNames("V6_1", "V6_1", TraceMatrix.admittingEightOne()))
            .doesNotContain("read_users");
        assertThat(groupTools("V9_0", "", true, TraceMatrix.admittingEightOne()))
            .doesNotContain("read_users");
    }

    @Test
    void onTheProductionMatrixReadUsersIsAnnouncedFor81And90() {
        // T037 flipped 8.1, T037a flipped 9.0
        assertThat(groupTools("V8_1", cliHome(), false, CapabilityMatrix.production()))
            .contains("read_users");
        assertThat(groupTools("V8_1", "", false, CapabilityMatrix.production()))
            .as("without a client the groups and roles are unavailable").contains("read_users");
        assertThat(groupTools("AUTO", cliHome(), false, CapabilityMatrix.production()))
            .as("an AUTO node may run 8.1").contains("read_users");
        assertThat(toolNames("V6_1", "V8_1", CapabilityMatrix.production()))
            .contains("read_users");
        assertThat(groupTools("V9_0", "", true, CapabilityMatrix.production()))
            .contains("read_users");
        assertThat(toolNames("V6_1", "V6_1", CapabilityMatrix.production()))
            .doesNotContain("read_users");
    }

    // --- feature 022 T043: read_model_details (contracts/mcp-tools-delta.md "Announcement") --

    @Test
    void aMatrixAdmittingTheModelDetailsAnnouncesReadModelDetailsWithOrWithoutAClientHome() {
        // without a client the module is still read over REST
        for (String groupLines : List.of("", cliHome())) {
            List<String> names = groupTools("V8_1", groupLines, false,
                TraceMatrix.admittingEightOne());
            assertThat(names).as(groupLines).contains("read_model_details");
            assertThat(names.indexOf("read_model_details")).as("right after read_users")
                .isEqualTo(names.indexOf("read_users") + 1);
        }
        assertThat(groupTools("AUTO", "", false, TraceMatrix.admittingEightOne()))
            .as("an AUTO node may run 8.1").contains("read_model_details");
        assertThat(toolNames("V6_1", "V8_1", TraceMatrix.admittingEightOne()))
            .contains("read_model_details");
    }

    @Test
    void nodesPinnedToVersionsWithoutTheModelDetailsDoNotAnnounceReadModelDetails() {
        assertThat(toolNames("V6_1", "V6_1", TraceMatrix.admittingEightOne()))
            .doesNotContain("read_model_details");
        assertThat(groupTools("V9_0", "", true, TraceMatrix.admittingEightOne()))
            .doesNotContain("read_model_details");
    }

    @Test
    void onTheProductionMatrixReadModelDetailsIsAnnouncedFor81And90() {
        // T046 flipped 8.1, T046a flipped 9.0
        assertThat(groupTools("V8_1", cliHome(), false, CapabilityMatrix.production()))
            .contains("read_model_details");
        assertThat(groupTools("V8_1", "", false, CapabilityMatrix.production()))
            .as("without a client the module is still read over REST")
            .contains("read_model_details");
        assertThat(groupTools("AUTO", cliHome(), false, CapabilityMatrix.production()))
            .as("an AUTO node may run 8.1").contains("read_model_details");
        assertThat(toolNames("V6_1", "V8_1", CapabilityMatrix.production()))
            .contains("read_model_details");
        assertThat(groupTools("V9_0", "", true, CapabilityMatrix.production()))
            .contains("read_model_details");
        assertThat(toolNames("V6_1", "V6_1", CapabilityMatrix.production()))
            .doesNotContain("read_model_details");
    }

    // --- feature 022 T061: operate_server (contracts/mcp-tools-delta.md "Announcement") -------

    @Test
    void aWriteEnabledNodeAnnouncesOperateServerRightAfterKillProcess() {
        // announced where some node has write access, also while the production matrix keeps
        // SERVER_OPERATION "not yet verified" (each call is then refused by the version gate)
        for (CapabilityMatrix matrix : List.of(TraceMatrix.admittingEightOne(),
            CapabilityMatrix.production())) {
            for (String groupLines : List.of(writeEnabled(true), writeEnabled(true) + cliHome())) {
                List<String> names = groupTools("V8_1", groupLines, false, matrix);
                assertThat(names).as(groupLines).contains("operate_server");
                assertThat(names.indexOf("operate_server")).as("right after kill_process")
                    .isEqualTo(names.indexOf("kill_process") + 1);
            }
        }
        assertThat(groupTools("AUTO", writeEnabled(true), false, TraceMatrix.admittingEightOne()))
            .as("an AUTO node").contains("operate_server");
        assertThat(groupTools("V8_1", "    production: true\n    write:\n      enabled: true\n"
            + "      productionOptIn: true\n", false, TraceMatrix.admittingEightOne()))
            .as("production with write.productionOptIn").contains("operate_server");
    }

    @Test
    void withoutWriteAccessOperateServerIsNotAnnounced() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", writeEnabled(false) + cliHome(), false, matrix))
            .as("write disabled").doesNotContain("operate_server");
        assertThat(groupTools("V8_1", cliHome(), false, matrix))
            .as("write not configured").doesNotContain("operate_server");
        assertThat(groupTools("V8_1", "    production: true\n" + writeEnabled(true) + cliHome(),
            false, matrix)).as("production without write.productionOptIn")
            .doesNotContain("operate_server");
    }

    // --- feature 022 T064: manage_tags (contracts/mcp-tools-delta.md "Announcement") ----------

    @Test
    void aWriteEnabledNodeAnnouncesManageTagsRightAfterOperateServer() {
        // announced where some node has write access, also while the production matrix keeps
        // TAG_ADMINISTRATION "not yet verified" (each call is then refused by the version gate)
        for (CapabilityMatrix matrix : List.of(TraceMatrix.admittingEightOne(),
            CapabilityMatrix.production())) {
            for (String groupLines : List.of(writeEnabled(true), writeEnabled(true) + cliHome())) {
                List<String> names = groupTools("V8_1", groupLines, false, matrix);
                assertThat(names.indexOf("manage_tags")).as("right after operate_server: %s",
                    groupLines).isEqualTo(names.indexOf("operate_server") + 1);
            }
        }
        assertThat(groupTools("AUTO", writeEnabled(true), false, TraceMatrix.admittingEightOne()))
            .as("an AUTO node").contains("manage_tags");
        assertThat(groupTools("V8_1", "    production: true\n    write:\n      enabled: true\n"
            + "      productionOptIn: true\n", false, TraceMatrix.admittingEightOne()))
            .as("production with write.productionOptIn").contains("manage_tags");
    }

    @Test
    void withoutWriteAccessManageTagsIsNotAnnounced() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        assertThat(groupTools("V8_1", writeEnabled(false) + cliHome(), false, matrix))
            .as("write disabled").doesNotContain("manage_tags");
        assertThat(groupTools("V8_1", cliHome(), false, matrix))
            .as("write not configured").doesNotContain("manage_tags");
        assertThat(groupTools("V8_1", "    production: true\n" + writeEnabled(true) + cliHome(),
            false, matrix)).as("production without write.productionOptIn")
            .doesNotContain("manage_tags");
    }

    // --- feature 022 T073: transfer_runtime_data (contracts/mcp-tools-delta.md "Announcement") -

    private static final String RUNTIME_DATA_OPT_IN =
        "    administration:\n      runtimeData: true\n";

    @Test
    void aGroupWithTheRunTimeDataOptInAnnouncesTransferRunTimeData() {
        // listBlocked is a read (FR-016a): no write access needed; the production matrix keeps
        // RUNTIME_TRANSFER "not yet verified", so each call is refused by the version gate
        assertThat(groupTools("V8_1", RUNTIME_DATA_OPT_IN, false, CapabilityMatrix.production()))
            .as("without write access").contains("transfer_runtime_data")
            .doesNotContain("manage_tags");
        List<String> names = groupTools("V8_1", RUNTIME_DATA_OPT_IN + writeEnabled(true), false,
            CapabilityMatrix.production());
        assertThat(names.indexOf("transfer_runtime_data")).as("right after manage_tags")
            .isEqualTo(names.indexOf("manage_tags") + 1);
    }

    @Test
    void withoutTheRunTimeDataOptInTransferRunTimeDataIsNotAnnounced() {
        CapabilityMatrix matrix = TraceMatrix.admittingEightOne();
        for (String groupLines : List.of(cliHome(), writeEnabled(true) + cliHome(),
            "    administration:\n      runtimeData: false\n      objects: true\n"
                + writeEnabled(true))) {
            assertThat(groupTools("V8_1", groupLines, false, matrix)).as(groupLines)
                .doesNotContain("transfer_runtime_data");
        }
    }
}
