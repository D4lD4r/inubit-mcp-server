package de.dadecker.inubit.mcp;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.adapter.rest.RestFixtures;
import de.dadecker.inubit.mcp.adapter.rest.TestCertificates;
import de.dadecker.inubit.mcp.application.ImportHarness;
import de.dadecker.inubit.mcp.config.ConfigLoader;
import de.dadecker.inubit.mcp.config.ConfigLocation;
import de.dadecker.inubit.mcp.config.ProfileConfig;
import de.dadecker.inubit.mcp.config.StoreLocation;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.LicenseFacts;
import de.dadecker.inubit.mcp.domain.model.ListedUser;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.port.ServerOperationPort;
import de.dadecker.inubit.mcp.domain.port.ServerOperationPort.ErrorProcesses;
import de.dadecker.inubit.mcp.infra.ClockProvider;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import de.dadecker.inubit.mcp.testing.FakeParameterStore;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.TestPermits;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Feature 010 (T020, research R-16, Constitution VII): the INUBIT account in the audit records
 * and in the check-in comment of an import, through the production wiring. An AWS node's records
 * carry the username fetched from Parameter Store, also when the fetch happens during the audited
 * call; a record written before any fetch carries {@code (Parameter Store <username parameter>)};
 * feature 011 (research R-17): a credential store node carries {@code (credential store <node
 * entry> or <group entry>)} until it is read, then the read username. INUBIT is an HTTPS WireMock
 * (REST) plus the scripted StartCLI and fake server of {@link ImportHarness}.
 */
@Timeout(120)
class WiringAuditTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final StoreLocation EU = new StoreLocation("eu-central-1", Optional.empty());
    private static final String USERNAME = "/test/dev/username";
    private static final String PASSWORD = "/test/dev/password";
    private static final String AWS_USER = "aws-audit-user";
    private static final String ENV_USER = "env-audit-user";
    private static final String PLACEHOLDER = "(Parameter Store " + USERNAME + ")";
    private static final String QUEUE_LOG = "/ibis/rest/log/queueLog";
    private static final String PID = "110219899";

    @TempDir
    Path temp;

    private WireMockServer inubit;
    private ImportHarness harness;
    private final FakeParameterStore store = new FakeParameterStore();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-21T08:00:00Z"));
    private final SecretScrubber scrubber = new SecretScrubber();
    private Wiring wiring;
    private McpTestClient client;

    @BeforeEach
    void start() throws IOException {
        inubit = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
        inubit.stubFor(get(urlPathEqualTo("/ibis/rest/healthcheck"))
            .willReturn(RestFixtures.response("healthcheck", "json")));
        inubit.stubFor(get(urlPathEqualTo("/ibis/rest/system/info"))
            .willReturn(RestFixtures.response("system_info", "xml")));
        inubit.stubFor(post(urlPathEqualTo(QUEUE_LOG)).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json").withBody("""
                {"queueLog":{"total":1,"success":true,"count":1,"row":[{"owner":"OWNERS",
                "moduleName":"M","workflowName":"W","globalPId":110219899,
                "startTime":1790861373734,"workflowId":110219899,
                "status":{"level":0,"content":"Error"}}]}}""")));
        harness = ImportHarness.grpA(temp);
        harness.edit(harness.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
    }

    @AfterEach
    void stop() {
        if (client != null) {
            client.close();
        }
        if (wiring != null) {
            wiring.close();
        }
        inubit.stop();
    }

    /** {@code credentials}: the dev group's {@code credentials} section, or empty. */
    private void startServer(String credentials, Map<String, String> variables) {
        String yaml = """
            profile:
              name: acme
            auditDirectory: %1$s
            workspace: %2$s
            defaults:
              cliHome: %3$s
              cliJavaHome: /opt/jdk-17
              inventory:
                owner: jdoe
            groups:
              - name: dev
                versionLine: V8_1
                development:
                  enabled: true
                  confirmation: CLIENT
                write:
                  enabled: true
                  confirmation: CLIENT
                tls:
                  trustStore: %4$s
            %5$s
                nodes:
                  - name: node1
                    baseUrl: https://localhost:%6$d
                  - name: node2
                    baseUrl: https://localhost:%6$d
                    write:
                      enabled: false
            """.formatted(temp.resolve("audit"), harness.root, harness.cliHome,
            TestCertificates.get().trustStore(), credentials.indent(4).stripTrailing(),
            inubit.httpsPort());
        ProfileConfig config = new ConfigLoader(Map.of(), temp, false)
            .parse(yaml, temp.resolve("config.yaml")).config();
        Map<String, String> environment = new HashMap<>(variables);
        // the workspace history runs the system git
        environment.put("PATH", System.getenv().getOrDefault("PATH", "/usr/bin"));
        wiring = new Wiring(config, TestSecrets.store(environment), scrubber,
            new ClockProvider(clock), Files::exists, Platform.windows(), startCli(), environment,
            () -> store, new ConfigLocation(temp.resolve("config"),
                temp.resolve("config/config.yaml")), temp.resolve("home"));
        client = McpTestClient.start(wiring.toolHandlers(), scrubber);
        client.initialize();
    }

    /** The scripted StartCLI of the harness; the client version probe answers 8.1.17. */
    private ProcessLauncher startCli() {
        return spec -> spec.startCliArguments().contains("--execCommand") ? harness.cli.launch(spec)
            : FakeProcessLauncher.replaying("version").launch(spec);
    }

    private void startAwsServer() {
        store.put(EU, USERNAME, AWS_USER).put(EU, PASSWORD, "test-password-1");
        startServer("""
            credentials:
              source:
                type: awsParameterStore
                region: eu-central-1
              parameters:
                username: %s
                password: %s
            """.formatted(USERNAME, PASSWORD), Map.of());
    }

    private void startEnvironmentServer() {
        startServer("", Map.of("INUBIT_ACME_DEV_USERNAME", ENV_USER,
            "INUBIT_ACME_DEV_PASSWORD", "test-password-2"));
    }

    private JsonNode call(String tool, Map<String, Object> arguments) {
        return client.callTool(tool, arguments, Duration.ofSeconds(60));
    }

    private JsonNode restart() {
        harness.cli.expect("processErrorStart " + PID).replying("processErrorStart_ok");
        return call("restart_process", Map.of("node", "dev/node1", "processId", PID,
            "reason", "audit test"));
    }

    private JsonNode importGroup() {
        // the module list of the owner (inventory) is a module export of the fake server
        harness.cli.expect("export --exportModule '' --exportModuleGroup ''"
            + " --exportModuleUser 'jdoe'").then(spec -> write(
                ScriptedProcessLauncher.exportFile(spec), harness.inubit.exportWorkflowGroup()))
            .replying(ImportHarness.MODULE_OK, "", 0);
        harness.exportGroup().importApplied().exportGroup();
        return call("import_artifacts", Map.of("node", "dev/node1", "diagramGroup", "GRP-01",
            "reason", "audit test"));
    }

    private static void write(Path file, byte[] content) {
        try {
            Files.write(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void assertExecuted(JsonNode result) {
        assertThat(result.path("isError").asBoolean()).as(result.toString()).isFalse();
        assertThat(result.path("structuredContent").path("result").path("outcome").asString())
            .as(result.toString()).isEqualTo("EXECUTED");
    }

    /** The audit records of {@code capability}, in order. */
    private List<JsonNode> audit(String capability) throws IOException {
        List<JsonNode> records = new ArrayList<>();
        try (Stream<Path> files = Files.list(temp.resolve("audit"))) {
            for (Path file : files.sorted().toList()) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    JsonNode record = JSON.readTree(line);
                    if (record.path("capability").asString().equals(capability)) {
                        records.add(record);
                    }
                }
            }
        }
        return records;
    }

    private static List<String> accounts(List<JsonNode> records) {
        return records.stream().map(record -> record.path("account").asString()).toList();
    }

    /** The workflow file of every archive the fake server received. */
    private String importedWorkflows() {
        StringBuilder text = new StringBuilder();
        harness.inubit.imported.forEach(zip -> text.append(new String(ArtifactFixtures
            .entries(zip).get("workflow/workflow.xml"), StandardCharsets.UTF_8)));
        return text.toString();
    }

    @Test
    void anExecutedRestartOnAnAwsNodeCarriesTheUsernameFetchedDuringTheCall() throws IOException {
        startAwsServer();

        JsonNode restarted = restart();

        assertExecuted(restarted);
        assertThat(store.calls()).as("the state read fetched the secrets").isEqualTo(1);
        List<JsonNode> records = audit("restart_process");
        assertThat(records).extracting(record -> record.path("outcome").asString())
            .containsExactly("PENDING", "EXECUTED");
        assertThat(accounts(records)).containsOnly(AWS_USER);
        assertThat(records.toString()).doesNotContain("test-password-1");
    }

    @Test
    void anImportOnAnAwsNodeCarriesTheFetchedUsernameInItsAuditAndCheckInComment()
        throws IOException {
        startAwsServer();

        assertExecuted(importGroup());

        harness.cli.verifyComplete();
        List<JsonNode> records = audit("import_artifacts");
        assertThat(records).extracting(record -> record.path("outcome").asString())
            .containsExactly("PENDING", "EXECUTED");
        assertThat(accounts(records)).containsOnly(AWS_USER);
        assertThat(importedWorkflows()).contains("Deploying User: " + AWS_USER + "@@@")
            .doesNotContain(PLACEHOLDER, "Deploying User: unknown");
        assertThat(records.toString()).doesNotContain("test-password-1");
    }

    @Test
    void aRefusalBeforeAnyFetchCarriesTheParameterNameAndALaterOneTheFetchedUsername()
        throws IOException {
        startAwsServer();
        Map<String, Object> readOnly = Map.of("node", "dev/node2", "processId", PID);

        JsonNode refused = call("restart_process", readOnly);

        assertThat(refused.toString()).as("refused").contains("WRITE_DISABLED");
        assertThat(store.calls()).as("nothing was fetched").isZero();
        assertThat(accounts(audit("restart_process"))).containsExactly(PLACEHOLDER);

        call("find_processes", Map.of("target", "dev/node2"));
        assertThat(store.calls()).as("the read fetched the secrets of node2").isEqualTo(1);
        call("restart_process", readOnly);

        assertThat(accounts(audit("restart_process"))).containsExactly(PLACEHOLDER, AWS_USER);
    }

    @Test
    void aCredentialStoreNodeCarriesItsEntryNameUntilReadThenTheUsername() throws IOException {
        // feature 011 (research R-17): before the first read the audit names the entries
        startEnvironmentServer();

        JsonNode refused = call("restart_process", Map.of("node", "dev/node2",
            "processId", PID));
        assertThat(refused.toString()).as("refused").contains("WRITE_DISABLED");
        assertExecuted(restart());
        assertExecuted(importGroup());

        assertThat(store.calls()).isZero();
        assertThat(accounts(audit("restart_process"))).containsExactly(
            "(credential store INUBIT_ACME_DEV_NODE2_USERNAME or INUBIT_ACME_DEV_USERNAME)",
            ENV_USER, ENV_USER);
        assertThat(accounts(audit("import_artifacts"))).containsOnly(ENV_USER);
        assertThat(importedWorkflows()).contains("Deploying User: " + ENV_USER + "@@@");
    }

    @Test
    void anImportLeavesTheRealHomeUntouched() throws IOException {
        // feature 023 (research D-6, FR-008): the backup of an import lands below the handed-in
        // home (temp/home), not below the real one; keyed on the import's audit id, so other
        // processes writing below the real home do not interfere
        startEnvironmentServer();

        assertExecuted(importGroup());

        String auditId = audit("import_artifacts").getLast().path("auditId").asString();
        assertThat(auditId).as("audit id of the import").isNotEmpty();
        Path realHome = Path.of(System.getProperty("user.home")).resolve(".inubit-mcp");
        List<Path> leaked = List.of();
        if (Files.isDirectory(realHome)) {
            try (Stream<Path> files = Files.walk(realHome)) {
                leaked = files.filter(file -> file.getFileName().toString().startsWith(auditId))
                    .toList();
            }
        }
        assertThat(leaked).as("files of the import %s below %s", auditId, realHome).isEmpty();
        assertThat(temp.resolve("home/.inubit-mcp/acme/backups").resolve(auditId + ".json"))
            .as("backup manifest below the handed-in home").isRegularFile();
    }

    @Test
    void aSettingsReadThroughTheProductionWiringWritesNoAuditRecord() throws IOException {
        // feature 022 T020: the production 8.1 port set reads GET /license with the node's
        // credentials; reads are not audited (Constitution VII)
        inubit.stubFor(get(urlPathEqualTo("/ibis/rest/license"))
            .willReturn(RestFixtures.response("admin-license", "xml")));
        startEnvironmentServer();

        LicenseFacts license = wiring.gateways().serverSettings(NodeId.parse("dev/node1"))
            .license();

        assertThat(license.expiryDate()).contains(LocalDate.of(2046, 10, 8));
        inubit.verify(1, getRequestedFor(urlPathEqualTo("/ibis/rest/license"))
            .withHeader("Authorization", matching("Basic .+")));
        assertThat(auditRecords()).as("audit records").isEmpty();
    }

    @Test
    void aUserListThroughTheProductionWiringWritesNoAuditRecord() throws IOException {
        // feature 022 T033: the production 8.1 port set lists the users over GET /user/users
        // with the node's credentials; reads are not audited (Constitution VII)
        inubit.stubFor(get(urlPathEqualTo("/ibis/rest/user/users"))
            .willReturn(RestFixtures.response("admin-users", "xml")));
        startEnvironmentServer();

        List<ListedUser> users = wiring.gateways().userDirectory(NodeId.parse("dev/node1"))
            .listUsers();

        assertThat(users).hasSize(58);
        inubit.verify(1, getRequestedFor(urlPathEqualTo("/ibis/rest/user/users"))
            .withQueryParam("type", equalTo("processEngineUser"))
            .withHeader("Authorization", matching("Basic .+")));
        assertThat(auditRecords()).as("audit records").isEmpty();
    }

    @Test
    void aModuleReadThroughTheProductionWiringWritesNoAuditRecord() throws IOException {
        // feature 022 T042: the production 8.1 port set reads a module over
        // GET /model/nodeByModel as XML with the node's credentials; reads are not audited
        String module = "/ibis/rest/model/nodeByModel/Workflow-0301/100";
        inubit.stubFor(get(urlPathEqualTo(module))
            .willReturn(RestFixtures.response("admin-model-node-by-model", "xml")));
        startEnvironmentServer();

        ModuleDetail detail = wiring.gateways().modelDetails(NodeId.parse("dev/node1"))
            .module("Workflow-0301", "100");

        assertThat(detail.name()).isEqualTo("Demo-DB-Probe");
        inubit.verify(1, getRequestedFor(urlPathEqualTo(module))
            .withHeader("Accept", equalTo("application/xml, */*;q=0.1"))
            .withHeader("Authorization", matching("Basic .+")));
        assertThat(auditRecords()).as("audit records").isEmpty();
    }

    @Test
    void theErrorProcessSetThroughTheProductionWiringIsReadFromTheQueueLog() throws IOException {
        // feature 022 T058 (D-14): the production 8.1 port set reads the processes in ERROR
        // over POST /log/queueLog with the node's credentials; reads are not audited
        startEnvironmentServer();

        ErrorProcesses errors = wiring.gateways().serverOperation(NodeId.parse("dev/node1"))
            .errorProcesses(clock.instant());

        assertThat(errors).isEqualTo(new ErrorProcesses(1, List.of(PID), List.of("W")));
        inubit.verify(1, postRequestedFor(urlPathEqualTo(QUEUE_LOG))
            .withRequestBody(containing("Error"))
            .withHeader("Authorization", matching("Basic .+")));
        assertThat(auditRecords()).as("audit records").isEmpty();
    }

    @Test
    void aReadinessSwitchThroughTheProductionWiringIsHandedOffUnderTheNodesVersion()
        throws IOException {
        // feature 022 T058 (research D-22, feature 017 D-24): the production port set hands the
        // POST /ready/{status} off under the node's write lock: a permit of the pinned 8.1 is
        // sent, one admitted on 9.0 is refused and sends nothing; the port audits nothing
        inubit.stubFor(post(urlPathEqualTo("/ibis/rest/ready/off"))
            .willReturn(aResponse().withStatus(200)));
        startEnvironmentServer();
        ServerOperationPort operation = wiring.gateways()
            .serverOperation(NodeId.parse("dev/node1"));

        operation.switchReadiness(false, TestPermits.of("dev/node1",
            Capability.SERVER_OPERATION));
        Throwable refused = catchThrowable(() -> operation.switchReadiness(false,
            new WritePermit(NodeId.parse("dev/node1"), Capability.SERVER_OPERATION,
                InubitVersion.parse("9.0.7").orElseThrow())));

        inubit.verify(1, postRequestedFor(urlPathEqualTo("/ibis/rest/ready/off"))
            .withHeader("Authorization", matching("Basic .+")));
        assertThat(refused).isInstanceOfSatisfying(ToolErrorException.class, e ->
            assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION));
        assertThat(auditRecords()).as("audit records").isEmpty();
    }

    @Test
    void theRunTimeTransferPortThroughTheProductionWiringRunsStartCli() throws IOException {
        // feature 022 T071: the production 8.1 port set reads the blocked processes over
        // StartCLI; the port audits nothing (the read is audited by its service, T072)
        startEnvironmentServer();
        String id = "11111111-2222-4333-8444-555555555501";
        harness.cli.expect(Pattern.compile(Pattern.quote("process listBlocked " + id)))
            .replying("admin-runtime-list-blocked");

        List<BlockedProcess> blocked = wiring.gateways()
            .runtimeTransfer(NodeId.parse("dev/node1")).listBlocked(id);

        assertThat(blocked).extracting(BlockedProcess::processId)
            .containsExactly("100000002", "100000001");
        assertThat(auditRecords()).as("audit records").isEmpty();
    }

    /** Every line of every file in the audit directory. */
    private List<String> auditRecords() throws IOException {
        List<String> records = new ArrayList<>();
        if (Files.isDirectory(temp.resolve("audit"))) {
            try (Stream<Path> files = Files.list(temp.resolve("audit"))) {
                for (Path file : files.toList()) {
                    records.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
                }
            }
        }
        return records;
    }

    @Test
    void findPartnersRefusalsBeforeAnyServerIsContactedAreInTheSharedAuditLog()
        throws IOException {
        // feature 018 (T022, FR-020): one record per refused call, its node the target as given
        startEnvironmentServer();

        JsonNode overlap = call("find_partners", Map.of("target", "dev",
            "compareWith", "dev/node1"));
        JsonNode unknown = call("find_partners", Map.of("target", "qa"));

        assertThat(overlap.toString()).as("refused").contains("INVALID_INPUT");
        assertThat(unknown.toString()).as("refused").contains("TARGET_UNKNOWN");
        List<JsonNode> records = audit("find_partners");
        assertThat(records).extracting(record -> record.path("node").asString())
            .containsExactly("dev", "qa");
        assertThat(records).extracting(record -> record.path("outcome").asString())
            .containsOnly("REFUSED");
        assertThat(records).allSatisfy(record -> {
            assertThat(record.path("profile").asString()).isEqualTo("acme");
            assertThat(record.path("callId").asString()).isNotEmpty();
            assertThat(record.path("mcpClient").asString()).isEqualTo("mcp-test-client/1.0");
        });
        assertThat(inubit.getAllServeEvents()).as("no server was contacted").isEmpty();
    }
}
