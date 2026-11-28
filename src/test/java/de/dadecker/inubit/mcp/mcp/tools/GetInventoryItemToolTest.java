package de.dadecker.inubit.mcp.mcp.tools;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static de.dadecker.inubit.mcp.mcp.tools.DiagnosisToolFixture.JSON;
import static de.dadecker.inubit.mcp.mcp.tools.DiagnosisToolFixture.assertMatchesOutputSchema;
import static de.dadecker.inubit.mcp.mcp.tools.DiagnosisToolFixture.validateOutputSchema;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.rest.RestFixtures;
import de.dadecker.inubit.mcp.adapter.rest.TestCertificates;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import io.modelcontextprotocol.json.schema.JsonSchemaValidator;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * T088: {@code get_inventory_item} over MCP with the real adapters against WireMock and a fake
 * StartCLI (contracts/mcp-tools.md §6, quickstart V8). Feature 009 (T012): the version warning
 * of a node is in its entry. Feature 026 (T012): a found module's {@code management} section in
 * every status matches {@code $defs.Management} (contracts/management-section.md §1); (T019) a
 * system diagram's {@code managedModules} matches {@code $defs.SystemDiagramManagement} (§2).
 */
@Timeout(60)
class GetInventoryItemToolTest {

    private static final String DESCRIPTION = "[acme] Show details of one diagram or module:"
        + " version history (version, check-in user and time, comment, tags), active flag,"
        + " modules used (diagrams), last change. Call it with the id of one group to compare its"
        + " nodes. A connector module's connection settings can be managed centrally by a"
        + " system diagram; the module result's `management` says whether, by which element and"
        + " with which settings — read it before trusting the module's own connection properties."
        + " The detail of a system diagram lists in `managedModules` the modules its external"
        + " systems manage.";
    private static WireMockServer dev;
    private static WireMockServer integration;

    private InventoryToolFixture fixture;

    @BeforeAll
    static void start() {
        dev = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
        integration = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
    }

    @AfterAll
    static void stop() {
        dev.stop();
        integration.stop();
    }

    @BeforeEach
    void setUp() {
        dev.resetAll();
        integration.resetAll();
        InventoryToolFixture.stubInventory(dev);
        InventoryToolFixture.stubInventory(integration);
        fixture = new InventoryToolFixture(dev, integration, GetInventoryItemTool::new);
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private JsonNode call(Map<String, Object> arguments) {
        return fixture.client.callTool("get_inventory_item", arguments);
    }

    private static JsonNode entry(JsonNode result, int index) {
        return result.path("structuredContent").path("results").get(index);
    }

    @Test
    void theToolIsListedReadOnlyIdempotentAndOpenWorldWithTheContractSchema() {
        JsonNode tool = fixture.client.listTools().path("tools").get(0);

        assertThat(tool.path("name").asString()).isEqualTo("get_inventory_item");
        assertThat(tool.path("description").asString()).isEqualTo(DESCRIPTION);
        JsonNode annotations = tool.path("annotations");
        assertThat(annotations.path("readOnlyHint").asBoolean()).isTrue();
        assertThat(annotations.path("destructiveHint").asBoolean(true)).isFalse();
        assertThat(annotations.path("idempotentHint").asBoolean()).isTrue();
        assertThat(annotations.path("openWorldHint").asBoolean()).isTrue();
        JsonNode input = tool.path("inputSchema");
        assertThat(input.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(input.path("required")).extracting(JsonNode::asString)
            .containsExactly("target", "kind", "name");
        assertThat(input.path("properties").propertyNames()).containsExactlyInAnyOrder(
            "target", "kind", "name", "refresh");
        assertThat(input.path("properties").path("kind").path("enum"))
            .extracting(JsonNode::asString).containsExactly("DIAGRAM", "MODULE");
        assertThat(input.path("properties").path("name").path("minLength").asInt())
            .isEqualTo(1);
        assertThat(input.path("properties").path("name").path("maxLength").asInt())
            .isEqualTo(200);
        assertThat(input.path("properties").path("refresh").path("default").asBoolean(true))
            .isFalse();
        JsonNode item = tool.path("outputSchema").path("$defs").path("InventoryDetail")
            .path("properties");
        assertThat(item.propertyNames()).doesNotContain("activeVersion");
    }

    @Test
    void onInubit90TheEntryOfTheNodeCarriesNoVersionWarning() throws IOException {
        fixture.close();
        fixture = new InventoryToolFixture(dev, integration, GetInventoryItemTool::new,
            VersionSetting.AUTO);
        try (InputStream body = getClass().getResourceAsStream(
            "/fixtures/v9_0/rest/system_info.xml")) {
            dev.stubFor(get(urlPathEqualTo("/ibis/rest/system/info")).willReturn(aResponse()
                .withStatus(200).withHeader("Content-Type", "application/xml;charset=UTF-8")
                .withBody(body.readAllBytes())));
        }

        JsonNode result = call(Map.of("target", "dev/node1", "kind", "DIAGRAM",
            "name", "Workflow-0101"));

        assertMatchesOutputSchema("get_inventory_item", result);
        JsonNode entry = entry(result, 0);
        assertThat(entry.has("warnings")).as("INUBIT 9.0 is declared: no warnings").isFalse();
        assertThat(entry.path("item").path("versions")).isNotEmpty();
    }

    @Test
    void aWorkflowShowsItsVersionsNewestFirstActiveFlagAndModules() {
        // quickstart V8
        JsonNode result = call(Map.of("target", "dev/node1", "kind", "DIAGRAM",
            "name", "Workflow-0101"));

        assertMatchesOutputSchema("get_inventory_item", result);
        JsonNode entry = entry(result, 0);
        assertThat(entry.has("error")).isFalse();
        assertThat(entry.has("warnings")).as("INUBIT 8.1: no warnings").isFalse();
        assertThat(entry.has("collectedAt")).isTrue();
        JsonNode item = entry.path("item");
        assertThat(item.path("name").asString()).isEqualTo("Workflow-0101");
        assertThat(item.path("type").asString()).isEqualTo("technical");
        assertThat(item.path("group").asString()).isEqualTo("GRP-41");
        assertThat(item.path("owner").asString()).isEqualTo("OWNERS");
        assertThat(item.path("active").asBoolean()).isTrue();
        assertThat(item.path("checkinComment").asString()).isEqualTo("[message 107]");
        assertThat(item.path("modules")).hasSize(3);
        assertThat(item.path("modules").get(1).path("nodeId").asString()).isEqualTo("102");
        List<Integer> versions = new ArrayList<>();
        item.path("versions").forEach(version -> versions.add(version.path("version").asInt()));
        assertThat(versions).containsExactly(6, 5, 4, 3, 2, 1);
        JsonNode newest = item.path("versions").get(0);
        assertThat(newest.path("checkinUser").asString()).isEqualTo("user1");
        assertThat(Instant.parse(newest.path("checkinAt").asString()))
            .isEqualTo(Instant.parse("2026-01-23T06:54:27Z"));
        assertThat(newest.path("tags").isArray()).isTrue();
        assertThat(Instant.parse(item.path("lastChange").asString()))
            .isEqualTo(Instant.parse("2026-01-23T06:54:27Z"));
        assertThat(item.has("activeVersion")).isFalse();
        assertThat(item.path("unavailable")).isEmpty();
        assertThat(item.path("truncated").asBoolean(true)).isFalse();
        String command = fixture.launcher.last().spec().command().toString();
        assertThat(command).contains("--exportWorkflowGroup 'GRP-41'")
            .doesNotContain(InventoryToolFixture.PASSWORD);
    }

    @Test
    void anUnknownNameIsNotFoundWithSimilarNamesInsideASuccessfulResult() {
        JsonNode result = call(Map.of("target", "dev/node1", "kind", "DIAGRAM",
            "name", "orkflow-0101"));

        assertMatchesOutputSchema("get_inventory_item", result);
        JsonNode entry = entry(result, 0);
        assertThat(entry.path("error").path("code").asString()).isEqualTo("NOT_FOUND");
        assertThat(entry.path("item").path("similarNames")).isNotEmpty().hasSizeLessThanOrEqualTo(5);
        assertThat(entry.path("item").path("similarNames").get(0).asString())
            .isEqualTo("Workflow-0101");
        assertThat(entry.path("item").has("versions")).isFalse();
        assertThat(fixture.launcher.launchCount()).isZero();
    }

    @Test
    void aStageTargetComparesServersAndReportsTheMissingCliAsUnavailable() {
        JsonNode result = call(Map.of("target", "qa", "kind", "DIAGRAM",
            "name", "Workflow-0101"));

        assertMatchesOutputSchema("get_inventory_item", result);
        JsonNode first = entry(result, 0);
        assertThat(first.path("node").asString()).isEqualTo("qa/node1");
        assertThat(first.path("item").path("active").asBoolean()).isTrue();
        assertThat(first.path("item").has("versions")).isFalse();
        JsonNode unavailable = first.path("item").path("unavailable").get(0);
        assertThat(unavailable.path("part").asString()).isEqualTo("versions");
        assertThat(unavailable.path("reason").asString()).startsWith("CLI_UNAVAILABLE: ");
        assertThat(entry(result, 1).path("node").asString()).isEqualTo("qa/node2");
        assertThat(entry(result, 1).path("error").path("code").asString())
            .isEqualTo("UNREACHABLE");
    }

    @Test
    void aModuleShowsItsIndexEntryWithConnectorFlags() {
        JsonNode result = call(Map.of("target", "dev/node1", "kind", "MODULE",
            "name", "Module-0001"));

        assertMatchesOutputSchema("get_inventory_item", result);
        JsonNode item = entry(result, 0).path("item");
        assertThat(item.path("kind").asString()).isEqualTo("MODULE");
        assertThat(item.path("type").asString()).isEqualTo("AS2 Connector");
        assertThat(item.path("workflows").get(0).asString())
            .as("the connector's own workflow (no workflow node names it here)")
            .isEqualTo("Workflow-0283");
        assertThat(item.path("workflowCount").asInt()).isEqualTo(1);
        assertThat(item.path("usageComplete").asBoolean()).isTrue();
        assertThat(item.path("connector").path("output").asBoolean()).isTrue();
        assertThat(item.path("userComment").asString()).isEqualTo("[message 168]");
        assertThat(Instant.parse(item.path("lastChange").asString()))
            .isEqualTo(Instant.parse("2013-01-18T12:13:25Z"));
        assertThat(item.has("modules")).isFalse();
        assertThat(item.path("unavailable").get(0).path("part").asString())
            .isEqualTo("versions");
    }

    @Test
    void aStoppedHistoryExportIsAPartialResultNotAServerTimeout() {
        // review I4: StartCLI ignores SIGTERM and is killed after the kill grace; the fan-out
        // deadline leaves room for that, so the detail arrives with versions unavailable
        fixture.close();
        fixture = new InventoryToolFixture(dev, integration, GetInventoryItemTool::new,
            FakeProcessLauncher.of("", "", 0).ignoringDestroy(), Duration.ofMillis(300));

        JsonNode result = call(Map.of("target", "dev/node1", "kind", "DIAGRAM",
            "name", "Workflow-0101"));

        assertMatchesOutputSchema("get_inventory_item", result);
        JsonNode entry = entry(result, 0);
        assertThat(entry.has("error")).as(entry.toString()).isFalse();
        assertThat(entry.path("item").path("active").asBoolean()).isTrue();
        assertThat(entry.path("item").has("versions")).isFalse();
        JsonNode unavailable = entry.path("item").path("unavailable").get(0);
        assertThat(unavailable.path("reason").asString()).startsWith("TIMEOUT: ");
        assertThat(unavailable.path("nextStep").asString()).contains("cliExportTimeout");
        assertThat(fixture.launcher.last().destroyedForcibly()).isTrue();
    }

    /** {@code dev/node1} on the {@link ManagementFixture} fake server (feature 026). */
    private void useManagementFixture() {
        fixture.close();
        dev.resetAll();
        ManagementFixture.stub(dev);
        fixture = new InventoryToolFixture(dev, integration, GetInventoryItemTool::new,
            ManagementFixture.startCli(), Duration.ofSeconds(120));
    }

    private JsonNode management(String module) {
        JsonNode result = call(Map.of("target", "dev/node1", "kind", "MODULE", "name", module));
        assertMatchesOutputSchema("get_inventory_item", result);
        return entry(result, 0).path("item").path("management");
    }

    @Test
    void aManagedModuleMatchesTheManagementSchema() {
        useManagementFixture();

        JsonNode management = management("Demo-HTTP-Out-A");

        assertThat(management.path("status").asString()).isEqualTo("managed");
        assertThat(management.path("complete").asBoolean()).isTrue();
        JsonNode element = management.path("elements").get(0);
        assertThat(element.path("element").asString()).isEqualTo("Central-Backend");
        assertThat(element.path("settings")).anySatisfy(setting ->
            assertThat(setting.path("masked").asBoolean()).isTrue());
        assertThat(element.path("differing")).isNotEmpty();
        assertThat(management.has("reason")).isFalse();
    }

    @Test
    void aNotManagedModuleMatchesTheManagementSchema() {
        useManagementFixture();

        JsonNode management = management("Demo-HTTP-Out-D");

        assertThat(management.path("status").asString()).isEqualTo("not_managed");
        assertThat(management.path("complete").asBoolean()).isTrue();
        assertThat(management.has("elements")).isFalse();
        assertThat(management.has("firstNotRead")).isFalse();
    }

    @Test
    void anUnknownModuleOfARefusedVersionMatchesTheManagementSchema() throws IOException {
        // INUBIT 9.0: checking module management is not yet verified, so the gate refuses it
        fixture.close();
        fixture = new InventoryToolFixture(dev, integration, GetInventoryItemTool::new,
            VersionSetting.AUTO);
        try (InputStream body = getClass().getResourceAsStream(
            "/fixtures/v9_0/rest/system_info.xml")) {
            dev.stubFor(get(urlPathEqualTo("/ibis/rest/system/info")).willReturn(aResponse()
                .withStatus(200).withHeader("Content-Type", "application/xml;charset=UTF-8")
                .withBody(body.readAllBytes())));
        }

        JsonNode management = management("Module-0001");

        assertThat(management.path("status").asString()).isEqualTo("unknown");
        assertThat(management.path("reason").path("code").asString())
            .isEqualTo("UNSUPPORTED_VERSION");
        assertThat(management.has("firstNotRead")).isFalse();
        assertThat(management.has("elements")).isFalse();
    }

    @Test
    void anIncompleteManagedModuleMatchesTheManagementSchema() {
        useManagementFixture();
        dev.stubFor(get(urlPathEqualTo("/ibis/rest/model/nodeByModel/SD-HTTP/202"))
            .willReturn(aResponse().withStatus(500)));

        JsonNode management = management("Demo-HTTP-Out-A");

        assertThat(management.path("status").asString()).isEqualTo("managed");
        assertThat(management.path("complete").asBoolean(true)).isFalse();
        JsonNode firstNotRead = management.path("firstNotRead");
        assertThat(firstNotRead.path("kind").asString()).isEqualTo("element");
        assertThat(firstNotRead.path("nodeId").asString()).isEqualTo("202");
        assertThat(firstNotRead.path("systemDiagram").path("name").asString())
            .isEqualTo("SD-HTTP");
    }

    @Test
    void anUnknownModuleWithFirstNotReadMatchesTheManagementSchema() {
        useManagementFixture();
        dev.stubFor(get(urlPathEqualTo("/ibis/rest/model/nodeByModel/SD-HTTP/202"))
            .willReturn(aResponse().withStatus(500)));

        JsonNode management = management("Demo-HTTP-Out-D");

        assertThat(management.path("status").asString()).isEqualTo("unknown");
        assertThat(management.path("firstNotRead").path("kind").asString())
            .isEqualTo("element");
        assertThat(management.has("reason")).isTrue();
        assertThat(management.has("elements")).isFalse();
    }

    // --- the schema rules (T012, T019) ----------------------------------------------------------

    private static final String REASON = """
        {"code": "UNEXPECTED_RESPONSE", "message": "m", "nextStep": "n"}""";
    private static final String SD_HTTP = """
        {"name": "SD-HTTP", "diagramGroup": "GRP-CONNECT"}""";

    /**
     * One rule of a schema definition, checked on the result of looking up {@code name}:
     * {@code prepare} turns its section into another valid one, {@code breaking} then breaks
     * exactly that rule.
     */
    record Rule(String rule, String name, Consumer<ObjectNode> prepare,
        Consumer<ObjectNode> breaking) {

        @Override
        public String toString() {
            return rule;
        }
    }

    private static Consumer<ObjectNode> set(String field, String json) {
        return node -> node.set(field, JSON.readTree(json));
    }

    private static Consumer<ObjectNode> remove(String field) {
        return node -> node.remove(field);
    }

    private static Consumer<ObjectNode> in(String field, Consumer<ObjectNode> change) {
        return node -> change.accept((ObjectNode) node.path(field));
    }

    private static Consumer<ObjectNode> inFirst(String field, Consumer<ObjectNode> change) {
        return node -> change.accept((ObjectNode) node.path(field).get(0));
    }

    private static Consumer<ObjectNode> unchanged() {
        return node -> { };
    }

    /** The rules of {@code $defs.Management} (contracts/management-section.md §1). */
    static Stream<Rule> managementRules() {
        String managed = "Demo-HTTP-Out-A";
        String notManaged = "Demo-HTTP-Out-D";
        String elements = """
            [{"systemDiagram": %s, "element": "Central-Backend", "settings": []}]"""
            .formatted(SD_HTTP);
        String element = """
            {"kind": "element", "name": "Second-Backend", "systemDiagram": %s, "nodeId": "202",
             "code": "UNEXPECTED_RESPONSE", "message": "m"}""".formatted(SD_HTTP);
        String diagramList = """
            {"kind": "diagramList", "code": "UNREACHABLE", "message": "m"}""";
        Consumer<ObjectNode> unknown = set("status", "\"unknown\"")
            .andThen(set("complete", "false")).andThen(set("reason", REASON));
        return Stream.of(
            new Rule("managed without elements", managed, unchanged(), remove("elements")),
            new Rule("managed with reason", managed, set("elements", elements),
                set("reason", REASON)),
            new Rule("unknown without reason", notManaged, unknown, remove("reason")),
            new Rule("unknown with elements", notManaged, unknown, set("elements", elements)),
            new Rule("not_managed with elements", notManaged, unchanged(),
                set("elements", elements)),
            new Rule("not_managed not complete", notManaged, unchanged(),
                set("complete", "false")),
            new Rule("not_managed with reason", notManaged, unchanged(), set("reason", REASON)),
            new Rule("not_managed with firstNotRead", notManaged, unchanged(),
                set("firstNotRead", element)),
            new Rule("an element firstNotRead without nodeId", notManaged,
                unknown.andThen(set("firstNotRead", element)),
                in("firstNotRead", remove("nodeId"))),
            new Rule("a diagramList firstNotRead with systemDiagram", notManaged,
                unknown.andThen(set("firstNotRead", diagramList)),
                in("firstNotRead", set("systemDiagram", SD_HTTP))),
            new Rule("a diagramList firstNotRead with nodeId", notManaged,
                unknown.andThen(set("firstNotRead", diagramList)),
                in("firstNotRead", set("nodeId", "\"202\""))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("managementRules")
    void theSchemaRejectsAManagementSectionThatBreaksARule(Rule rule) {
        useManagementFixture();
        JsonNode result = call(Map.of("target", "dev/node1", "kind", "MODULE",
            "name", rule.name()));

        assertBroken(result.path("structuredContent"),
            (ObjectNode) entry(result, 0).path("item").path("management"), rule);
    }

    /**
     * The rules of {@code $defs.SystemDiagramManagement} (§2), on {@code SD-HTTP} with the
     * owner's module list cached; a gate's {@code unavailable} without {@code collectedAt},
     * {@code truncated: true} and warnings are prepared as valid sections.
     */
    static Stream<Rule> managedModulesRules() {
        String sd = "SD-HTTP";
        Consumer<ObjectNode> gateRefused = set("elements", "[]").andThen(remove("collectedAt"))
            .andThen(set("unavailable", """
                {"code": "UNSUPPORTED_VERSION", "message": "m", "nextStep": "n"}"""));
        Consumer<ObjectNode> failedElement = inFirst("elements", remove("connectorType")
            .andThen(remove("settings")).andThen(remove("linked")).andThen(set("error", REASON)));
        return Stream.of(
            new Rule("elements beside unavailable", sd, unchanged(), set("unavailable", REASON)),
            new Rule("no elements without unavailable", sd, unchanged(), set("elements", "[]")),
            new Rule("moduleListUnavailable beside the gate's unavailable", sd, gateRefused,
                set("moduleListUnavailable", REASON)),
            new Rule("no collectedAt without unavailable", sd, unchanged(),
                remove("collectedAt")),
            new Rule("found beside moduleListUnavailable", sd, unchanged(),
                set("moduleListUnavailable", REASON)),
            new Rule("no found without moduleListUnavailable", sd, unchanged(),
                inFirst("elements", inFirst("linked", remove("found")))),
            new Rule("an error entry with settings", sd, failedElement,
                inFirst("elements", set("settings", "[]"))),
            new Rule("no truncated", sd,
                set("truncated", "true").andThen(set("warnings", "[\"w\"]")),
                remove("truncated")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("managedModulesRules")
    void theSchemaRejectsManagedModulesThatBreakARule(Rule rule) {
        useManagementFixture();
        management("Demo-HTTP-Out-D"); // loads the owner's module list into the cache
        JsonNode result = call(Map.of("target", "dev/node1", "kind", "DIAGRAM",
            "name", rule.name()));

        assertBroken(result.path("structuredContent"),
            (ObjectNode) entry(result, 0).path("item").path("managedModules"), rule);
    }

    /** {@code content} is valid with {@code section} prepared and invalid once broken. */
    private static void assertBroken(JsonNode content, ObjectNode section, Rule rule) {
        assertThat(validateOutputSchema("get_inventory_item", content).valid())
            .as("the lookup").isTrue();
        rule.prepare().accept(section);
        JsonSchemaValidator.ValidationResponse prepared =
            validateOutputSchema("get_inventory_item", content);
        assertThat(prepared.valid()).as("prepared: " + prepared.errorMessage()).isTrue();
        rule.breaking().accept(section);
        assertThat(validateOutputSchema("get_inventory_item", content).valid())
            .as("broken: " + section).isFalse();
    }

    // --- managedModules of a system diagram (T019) ---------------------------------------------

    private JsonNode systemDiagram() {
        JsonNode result = call(Map.of("target", "dev/node1", "kind", "DIAGRAM", "name", "SD-HTTP"));
        assertMatchesOutputSchema("get_inventory_item", result);
        return result;
    }

    private static JsonNode managedModules(JsonNode result) {
        return entry(result, 0).path("item").path("managedModules");
    }

    @Test
    void aSystemDiagramWithFoundMarksMatchesTheManagedModulesSchema() {
        useManagementFixture();
        management("Demo-HTTP-Out-D"); // loads the owner's module list into the cache

        JsonNode managed = managedModules(systemDiagram());

        assertThat(managed.path("collectedAt").isString()).isTrue();
        assertThat(managed.has("moduleListUnavailable")).isFalse();
        assertThat(managed.has("unavailable")).isFalse();
        assertThat(managed.path("truncated").asBoolean(true)).isFalse();
        JsonNode central = managed.path("elements").get(0);
        assertThat(central.path("element").asString()).isEqualTo("Central-Backend");
        assertThat(central.path("nodeId").asString()).isEqualTo("201");
        assertThat(central.path("connectorType").asString()).isEqualTo("HTTP Connector");
        assertThat(central.path("settings")).anySatisfy(setting ->
            assertThat(setting.path("masked").asBoolean()).isTrue());
        JsonNode second = managed.path("elements").get(1).path("linked");
        assertThat(second.get(0).path("found").asBoolean()).isTrue();
        assertThat(second.get(2).path("name").asString()).isEqualTo("Demo-HTTP-Gone");
        assertThat(second.get(2).path("found").asBoolean(true)).isFalse();
    }

    @Test
    void aSystemDiagramWithAnUnreadableElementMatchesTheManagedModulesSchema() {
        useManagementFixture();
        dev.stubFor(get(urlPathEqualTo("/ibis/rest/model/nodeByModel/SD-HTTP/201"))
            .willReturn(aResponse().withStatus(500)));
        management("Demo-HTTP-Out-D");

        JsonNode failed = managedModules(systemDiagram()).path("elements").get(0);

        assertThat(failed.path("element").asString()).isEqualTo("Central-Backend");
        assertThat(failed.path("error").path("code").asString())
            .isEqualTo("UNEXPECTED_RESPONSE");
        assertThat(failed.has("settings")).isFalse();
        assertThat(failed.has("linked")).isFalse();
        assertThat(failed.has("connectorType")).isFalse();
    }

    @Test
    void aSystemDiagramWithoutACachedModuleListMatchesTheManagedModulesSchema() {
        useManagementFixture();

        JsonNode managed = managedModules(systemDiagram());

        assertThat(managed.path("moduleListUnavailable").path("code").asString())
            .isEqualTo("PRECONDITION_FAILED");
        assertThat(managed.path("elements")).hasSize(2).allSatisfy(element ->
            assertThat(element.path("linked")).isNotEmpty().allSatisfy(module ->
                assertThat(module.has("found")).isFalse()));
    }

    @Test
    void anUnavailableSystemDiagramMatchesTheManagedModulesSchema() {
        useManagementFixture();
        // the detail's own element list is read, the index's read of it fails
        String model = "/ibis/rest/model/modelByName/SD-HTTP";
        dev.stubFor(get(urlPathEqualTo(model)).inScenario("sd")
            .whenScenarioStateIs(Scenario.STARTED).willSetStateTo("failing")
            .willReturn(RestFixtures.response("model-by-name-systemdiagram", "xml")));
        dev.stubFor(get(urlPathEqualTo(model)).inScenario("sd")
            .whenScenarioStateIs("failing").willReturn(aResponse().withStatus(500)));

        JsonNode managed = managedModules(systemDiagram());

        assertThat(managed.path("elements")).isEmpty();
        assertThat(managed.path("unavailable").path("code").asString())
            .isEqualTo("UNEXPECTED_RESPONSE");
        assertThat(managed.path("collectedAt").isString()).isTrue();
        assertThat(managed.has("moduleListUnavailable")).isFalse();
    }
}
