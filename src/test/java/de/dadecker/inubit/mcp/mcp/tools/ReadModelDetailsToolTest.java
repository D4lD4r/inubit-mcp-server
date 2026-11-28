package de.dadecker.inubit.mcp.mcp.tools;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static de.dadecker.inubit.mcp.mcp.tools.DiagnosisToolFixture.assertMatchesOutputSchema;
import static de.dadecker.inubit.mcp.mcp.tools.DiagnosisToolFixture.toolError;
import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.AdapterGatewayFactory;
import de.dadecker.inubit.mcp.adapter.PortSetRegistry;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.rest.RestFixtures;
import de.dadecker.inubit.mcp.adapter.rest.TestCertificates;
import de.dadecker.inubit.mcp.application.FanOut;
import de.dadecker.inubit.mcp.application.InventoryCache;
import de.dadecker.inubit.mcp.application.InventoryService;
import de.dadecker.inubit.mcp.application.ManagementService;
import de.dadecker.inubit.mcp.application.ModelDetailService;
import de.dadecker.inubit.mcp.application.NodeVersions;
import de.dadecker.inubit.mcp.application.PartnerAudit;
import de.dadecker.inubit.mcp.application.PartnerService;
import de.dadecker.inubit.mcp.application.ResultLimiter;
import de.dadecker.inubit.mcp.application.SecretTiming;
import de.dadecker.inubit.mcp.application.TargetResolver;
import de.dadecker.inubit.mcp.application.VersionGate;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ClientKey;
import de.dadecker.inubit.mcp.domain.model.ClientVersion;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.ItemBounds;
import de.dadecker.inubit.mcp.domain.model.LibraryEntry;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail.Connection;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail.Property;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ProbedClient;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.port.ModelDetailPort;
import de.dadecker.inubit.mcp.infra.ResultJson;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import de.dadecker.inubit.mcp.mcp.SchemaResources;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestClientSelection;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * T043 (feature 022, US3 AS2, AS3, contracts/mcp-tools-delta.md {@code read_model_details}):
 * {@code read_model_details} over MCP on the real {@link ModelDetailService} with a fake
 * {@link ModelDetailPort}. The action enum has exactly {@code module} and {@code libraries}: no
 * {@code moduleName}, {@code metadata} or {@code checkIsConnector} (owner decision 2026-11-14).
 * Feature 026 (T016, quickstart V-7 … V-10): {@code module.management} in every status matches
 * {@code $defs.Management}, which is the same as {@code get_inventory_item}'s; the
 * {@link ManagementFixture} tests run both tools on the production adapters and one cache.
 */
@Timeout(60)
class ReadModelDetailsToolTest {

    /** The tool description, pinned word for word. */
    private static final String CONTRACT_DESCRIPTION = "Read the model details of one INUBIT"
        + " {node}. `target` takes the id of exactly one {node} (`<{group}>/<{node}>`). `action`"
        + " picks what to read: `module` reads the one module `moduleId` (the module's numeric id)"
        + " of the diagram `diagram` over REST, with its type, parent, outgoing connections and"
        + " properties in INUBIT's order; secret values are masked: a property whose name is a"
        + " secret name, whose type is `Password` or whose value is key material is shown as"
        + " `masked` and counted in `maskedCount`, and a credential inside a value (such as the"
        + " password of a database URL) is replaced by a placeholder; a `Map` or `List` property"
        + " (such as the connection settings and linked modules of a system diagram element)"
        + " lists its `entries`, each masked on its own. An unknown module id gives"
        + " NOT_FOUND on INUBIT 8.1 and UNEXPECTED_RESPONSE with a hint on 9.0. `libraries`"
        + " lists the uploaded library files with StartCLI, `libraryType`"
        + " `driver` or `plugin`, or both without it (one StartCLI run per type, drivers first),"
        + " paged with `offset` and `limit` (at most 100); `nextOffset` gives the next page. Until"
        + " a listed library is recorded, each line of the answer is read as one file name and"
        + " `rowFormatVerified` is false. Reads only; changes nothing on INUBIT.";

    private static final NodeId DEV1 = NodeId.parse("dev/node1");
    private static final String DIAGRAM = "Workflow-0301";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String LIST = """
        # delivered-stories:
        channel\tentry\tkind\tarea\tstory\tv8_1\tv9_0\twaits
        REST\tGET /model/nodeByModel/{model}/{node}\tREAD\tE\tUS3\treachable:read_model_details/module\tplanned\t-
        CLI\tlibrary --list\tREAD\tC\tUS3\treachable:read_model_details/libraries\tplanned\t-
        CLI\tlibrary --type\tREAD\tC\tUS3\treachable:read_model_details/libraries\tplanned\t-
        """;

    private static WireMockServer server;

    private final FakeModelDetails port = new FakeModelDetails();
    private McpTestClient client;
    @TempDir
    Path cliHome;
    private AdapterGatewayFactory gateways;
    private McpTestClient managed;

    @BeforeAll
    static void start() {
        server = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
    }

    @AfterAll
    static void stop() {
        server.stop();
    }

    @BeforeEach
    void setUp() {
        NodeVersions versions = new NodeVersions(Clock.systemUTC(),
            Map.of(DEV1, VersionSetting.V8_1)::get, node -> Duration.ofMinutes(10));
        versions.clientProbed(DEV1, new ProbedClient(ClientKey.NONE, new ClientVersion(
            InubitVersion.parse("8.1.12").orElseThrow(), InubitVersion.parse("8.1.0"),
            InubitVersion.parse("8.1.99"))));
        VersionGate gate = new VersionGate(versions, new FakeVersionDetection(versions),
            everythingSupported(), (node, version, timeout) -> {
                throw new AssertionError("no client probe expected for " + node);
            }, TestClientSelection.of(DEV1::equals), node -> Duration.ZERO,
            Terminology.DEFAULT, false, InterfaceCoverage.load(new StringReader(LIST)));
        // no owner: the management check (feature 026) contacts nothing
        InventoryCache cache = new InventoryCache(Clock.systemUTC(),
            node -> Duration.ofMinutes(10));
        client = McpTestClient.start(List.of(new ReadModelDetailsTool(new ModelDetailService(
            new TargetResolver(List.of(DEV1)), gate, node -> port, node -> {
                throw new AssertionError("no diagram list expected for " + node);
            }, cache, node -> Optional.empty(), new ManagementService(
                new FakeVersionDetection(versions), cache, gate, node -> Duration.ofSeconds(2),
                Clock.systemUTC())))), new SecretScrubber());
        client.initialize();
    }

    @AfterEach
    void tearDown() {
        client.close();
        if (managed != null) {
            managed.close();
            gateways.close();
        }
    }

    // --- announcement -------------------------------------------------------------------------

    @Test
    void theToolIsReadOnlyWithTheContractDescriptionAndSchema() {
        JsonNode tool = client.listTools().path("tools").get(0);

        assertThat(tool.path("name").asString()).isEqualTo("read_model_details");
        assertThat(ReadModelDetailsTool.DESCRIPTION).isEqualTo(CONTRACT_DESCRIPTION);
        assertThat(tool.path("description").asString())
            .isEqualTo("[acme] " + Terminology.DEFAULT.render(CONTRACT_DESCRIPTION));
        JsonNode annotations = tool.path("annotations");
        assertThat(annotations.path("title").asString()).isEqualTo("Read INUBIT model details");
        assertThat(annotations.path("readOnlyHint").asBoolean(false)).isTrue();
        assertThat(annotations.path("destructiveHint").asBoolean(true)).isFalse();
        assertThat(annotations.path("idempotentHint").asBoolean(false)).isTrue();
        JsonNode schema = tool.path("inputSchema");
        assertThat(schema.path("required")).extracting(JsonNode::asString)
            .containsExactly("target", "action");
        assertThat(schema.path("properties").propertyNames()).containsExactly("target", "action",
            "diagram", "moduleId", "libraryType", "offset", "limit");
        assertThat(schema.path("properties").path("action").path("enum"))
            .extracting(JsonNode::asString)
            .as("no moduleName, metadata or checkIsConnector (owner decision 2026-11-14)")
            .containsExactly("module", "libraries");
        assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(schema.path("properties").path("limit").path("default").asInt())
            .isEqualTo(ModelDetailService.DEFAULT_LIMIT);
    }

    @Test
    void theDescriptionStatesTheContractPoints() {
        String description = ReadModelDetailsTool.DESCRIPTION.toLowerCase(Locale.ROOT);

        // AS2 masking and NOT_FOUND; AS3 and L-21 the unverified row format
        assertThat(description).contains("reads only", "changes nothing", "`password`",
            "secret name", "key material", "`maskedcount`", "not_found",
            "each line of the answer is read as one file name", "`rowformatverified` is false",
            "one startcli run per type");
    }

    // --- input schema -------------------------------------------------------------------------

    @Test
    void theSchemaRejectsMalformedCallsBeforeTheService() {
        List<Map<String, Object>> calls = List.of(
            Map.of(),
            Map.of("target", "dev/node1"),
            Map.of("action", "libraries"),
            Map.of("target", "dev", "action", "libraries"),
            Map.of("target", "dev/node1", "action", "metadata"),
            Map.of("target", "dev/node1", "action", "checkIsConnector"),
            Map.of("target", "dev/node1", "action", "module"),
            Map.of("target", "dev/node1", "action", "module", "diagram", DIAGRAM),
            Map.of("target", "dev/node1", "action", "module", "moduleId", "100"),
            Map.of("target", "dev/node1", "action", "module", "diagram", DIAGRAM,
                "moduleId", "1a"),
            Map.of("target", "dev/node1", "action", "module", "diagram", DIAGRAM,
                "moduleId", "12345678901"),
            Map.of("target", "dev/node1", "action", "module", "diagram", "../x",
                "moduleId", "100"),
            Map.of("target", "dev/node1", "action", "module", "diagram", DIAGRAM,
                "moduleName", "Demo-DB-Probe"),
            Map.of("target", "dev/node1", "action", "module", "diagram", DIAGRAM,
                "moduleId", "100", "libraryType", "driver"),
            Map.of("target", "dev/node1", "action", "module", "diagram", DIAGRAM,
                "moduleId", "100", "offset", 0),
            Map.of("target", "dev/node1", "action", "libraries", "diagram", DIAGRAM),
            Map.of("target", "dev/node1", "action", "libraries", "moduleId", "100"),
            Map.of("target", "dev/node1", "action", "libraries", "libraryType", "jar"),
            Map.of("target", "dev/node1", "action", "libraries", "offset", -1),
            Map.of("target", "dev/node1", "action", "libraries", "offset", 10_000),
            Map.of("target", "dev/node1", "action", "libraries", "limit", 0),
            Map.of("target", "dev/node1", "action", "libraries", "limit", 101),
            Map.of("target", "dev/node1", "action", "libraries", "unknown", true));

        for (Map<String, Object> arguments : calls) {
            JsonNode response = client.callTool("read_model_details", arguments);
            assertThat(response.path("isError").asBoolean()).as(arguments.toString()).isTrue();
            assertThat(response.has("structuredContent")).isFalse();
            assertThat(response.path("content").get(0).path("text").asString())
                .as("the schema, not the service's ToolError: %s", arguments)
                .doesNotContain("\"code\"");
        }
        assertThat(port.moduleCalls).as("the service was not called").isEmpty();
        assertThat(port.libraryCalls).isEmpty();
    }

    @Test
    void theLimitsOfTheSchemaAreInclusive() {
        String longest = "D".repeat(200);
        port.module = module(longest, "1234567890");
        port.listings.put("plugin", listing("plugin"));
        port.listings.put("driver", listing("driver"));
        List<Map<String, Object>> arguments = List.of(
            Map.of("target", "dev/node1", "action", "module", "diagram", longest,
                "moduleId", "1234567890"),
            Map.of("target", "dev/node1", "action", "libraries", "offset", 0, "limit", 1),
            Map.of("target", "dev/node1", "action", "libraries", "libraryType", "plugin",
                "offset", 9999, "limit", 100));

        for (Map<String, Object> call : arguments) {
            JsonNode response = client.callTool("read_model_details", call);
            assertThat(response.path("isError").asBoolean()).as(response.toString()).isFalse();
            assertMatchesOutputSchema("read_model_details", response);
        }
    }

    // --- module (AS2) -------------------------------------------------------------------------

    @Test
    void aModuleHasTheContractShapeWithItsMaskedProperties() {
        port.module = new ModuleDetail(DIAGRAM, "100", "Demo-DB-Probe", "twDatabaseConnector",
            Optional.of("7"), List.of(new Connection("22", "1")), List.of(
                Property.shown("dbURL", "String", "jdbc:postgresql://db.example.test/demo",
                    false),
                Property.shown("query", "String", "SELECT id" + ItemBounds.TRUNCATION_MARKER,
                    true),
                Property.masked("Password", "Password")), 1);

        JsonNode content = call(Map.of("target", "dev/node1", "action", "module",
            "diagram", DIAGRAM, "moduleId", "100"));

        assertThat(content.propertyNames()).containsExactly("node", "action", "source", "module",
            "warnings");
        assertThat(content).isEqualTo(json("""
            {"node": "dev/node1", "action": "module", "source": "REST",
             "module": {"diagram": "Workflow-0301", "moduleId": "100", "name": "Demo-DB-Probe",
               "type": "twDatabaseConnector", "parentId": "7",
               "connections": [{"id": "22", "targetId": "1"}],
               "properties": [
                 {"name": "dbURL", "type": "String",
                  "value": "jdbc:postgresql://db.example.test/demo"},
                 {"name": "query", "type": "String", "value": "%s", "truncated": true},
                 {"name": "Password", "type": "Password", "masked": true}],
               "maskedCount": 1,
               "management": {"status": "unknown", "complete": false,
                 "systemDiagramsChecked": 0, "systemDiagramsNotRead": 0, "warnings": [],
                 "reason": {"code": "NOT_CONFIGURED",
                   "message": "dev/node1 has no inventory.owner, so the system diagrams that may manage the module cannot be checked",
                   "nextStep": "set inventory.owner for dev/node1 or in defaults"},
                 "truncated": false}},
             "warnings": []}""".formatted("SELECT id" + ItemBounds.TRUNCATION_MARKER)));
        assertThat(port.moduleCalls).containsExactly(DIAGRAM + "/100");
    }

    @Test
    void aMapOrListPropertyShowsItsEntriesInTheSchema() {
        port.module = new ModuleDetail("System-0001", "49", "Demo-ExtSystem", "sdExtSystem",
            Optional.empty(), List.of(), List.of(
                Property.entries("ResourceSettings", "Map", List.of(
                    Property.shown("ServerName", "String", "https://demo.example.test", false),
                    Property.masked("Password", "Password"))),
                Property.entries("ResourcesLinked", "List", List.of(
                    Property.shown("Module", "String", "Demo-HTTP-Out-A", false))),
                Property.masked("ProxyCredentials", "Map")), 2);

        JsonNode content = call(Map.of("target", "dev/node1", "action", "module",
            "diagram", "System-0001", "moduleId", "49"));

        assertThat(content.path("module").path("properties")).isEqualTo(json("""
            [{"name": "ResourceSettings", "type": "Map", "entries": [
               {"name": "ServerName", "type": "String", "value": "https://demo.example.test"},
               {"name": "Password", "type": "Password", "masked": true}]},
             {"name": "ResourcesLinked", "type": "List", "entries": [
               {"name": "Module", "type": "String", "value": "Demo-HTTP-Out-A"}]},
             {"name": "ProxyCredentials", "type": "Map", "masked": true}]"""));
        assertThat(content.path("module").path("maskedCount").asInt()).isEqualTo(2);
        assertThat(content.path("module").has("management"))
            .as("a system diagram element is not a managed module (V-8)").isFalse();
    }

    @Test
    void anUnknownModuleIdIsNotFoundForTheNode() {
        port.moduleFailure = new ToolErrorException(ToolError.of(ErrorCode.NOT_FOUND,
            "Module 999 was not found in diagram '" + DIAGRAM + "' on dev/node1",
            "INUBIT reports that the diagram has no module with this id",
            "Check the diagram name and the module id").withNode(DEV1));

        JsonNode error = toolError(client.callTool("read_model_details", Map.of(
            "target", "dev/node1", "action", "module", "diagram", DIAGRAM, "moduleId", "999")));

        assertThat(error.path("code").asString()).isEqualTo("NOT_FOUND");
        assertThat(error.path("node").asString()).isEqualTo("dev/node1");
    }

    // --- management (feature 026, T016) -------------------------------------------------------

    @Test
    void v7TheManagedModuleCarriesTheSectionOfGetInventoryItemNextToItsProperties() {
        startManaged();
        JsonNode item = managed.callTool("get_inventory_item", Map.of("target", "dev/node1",
            "kind", "MODULE", "name", "Demo-HTTP-Out-A"));
        assertMatchesOutputSchema("get_inventory_item", item);
        JsonNode expected = item.path("structuredContent").path("results").get(0).path("item")
            .path("management");

        JsonNode module = callManaged("TW-Out", "301").path("module");

        assertThat(expected.path("status").asString()).isEqualTo("managed");
        assertThat(module.path("management")).isEqualTo(expected);
        assertThat(module.path("management").path("elements").get(0).path("element").asString())
            .isEqualTo("Central-Backend");
        assertThat(module.path("properties")).isEqualTo(json("""
            [{"name": "InputConnector", "type": "Boolean", "value": "false"},
             {"name": "OutputConnector", "type": "Boolean", "value": "true"},
             {"name": "IsActive", "type": "Boolean", "value": "true"},
             {"name": "ServerName", "type": "String", "value": "http://localhost:8000/dummy"},
             {"name": "Login", "type": "String", "value": ""},
             {"name": "Password", "type": "Password", "masked": true}]"""));
        assertThat(module.path("maskedCount").asInt()).isEqualTo(1);
    }

    @Test
    void aNotManagedModuleMatchesTheManagementSchema() {
        startManaged();
        stubUnlinkedModule();

        JsonNode management = callManaged("TW-Out", "302").path("module").path("management");

        assertThat(management.path("status").asString()).isEqualTo("not_managed");
        assertThat(management.path("complete").asBoolean()).isTrue();
        assertThat(management.has("elements")).isFalse();
        assertThat(management.has("reason")).isFalse();
    }

    @Test
    void anUnknownModuleWithFirstNotReadMatchesTheManagementSchema() {
        startManaged();
        stubUnlinkedModule();
        server.stubFor(get(urlPathEqualTo("/ibis/rest/model/nodeByModel/SD-HTTP/202"))
            .willReturn(aResponse().withStatus(500)));

        JsonNode management = callManaged("TW-Out", "302").path("module").path("management");

        assertThat(management.path("status").asString()).isEqualTo("unknown");
        assertThat(management.path("complete").asBoolean(true)).isFalse();
        assertThat(management.path("firstNotRead").path("nodeId").asString()).isEqualTo("202");
        assertThat(management.has("reason")).isTrue();
        assertThat(management.has("elements")).isFalse();
    }

    @Test
    void v8TheRecordedSystemDiagramElementHasNoSection() {
        startManaged();

        JsonNode module = callManaged("SD-HTTP", "201").path("module");

        assertThat(module.path("type").asString()).isEqualTo("sdExtSystem");
        assertThat(module.has("management")).isFalse();
    }

    @Test
    void theManagementDefinitionsAreTheSameAsGetInventoryItems() {
        JsonNode own = JSON.readTree(SchemaResources.forClasspath()
            .load("schemas/read_model_details.output.json")).path("$defs");
        JsonNode inventory = JSON.readTree(SchemaResources.forClasspath()
            .load("schemas/get_inventory_item.output.json")).path("$defs");

        for (String definition : List.of("Management", "Reason", "DiagramRef", "Property")) {
            assertThat(own.path(definition)).as(definition)
                .isEqualTo(inventory.path(definition));
        }
    }

    // --- libraries (AS3, L-21) ----------------------------------------------------------------

    @Test
    void theLibrariesArePagedWithTheUnverifiedRowFormat() {
        port.listings.put("driver", listing("driver", "ojdbc11.jar"));
        port.listings.put("plugin", listing("plugin", "custom-plugin.jar", "other-plugin.jar"));

        JsonNode content = call(Map.of("target", "dev/node1", "action", "libraries",
            "limit", 2));

        assertThat(content).isEqualTo(json("""
            {"node": "dev/node1", "action": "libraries", "source": "CLI",
             "page": {"items": [{"file": "ojdbc11.jar", "type": "driver"},
                 {"file": "custom-plugin.jar", "type": "plugin"}],
               "offset": 0, "limit": 2, "total": 3, "totalIsLowerBound": false,
               "truncated": false, "nextOffset": 2},
             "rowFormatVerified": false,
             "warnings": []}"""));
        assertThat(port.libraryCalls).containsExactly("driver", "plugin");
    }

    @Test
    void oneLibraryTypeIsOneRun() {
        port.listings.put("plugin", listing("plugin", "custom-plugin.jar"));

        JsonNode content = call(Map.of("target", "dev/node1", "action", "libraries",
            "libraryType", "plugin"));

        assertThat(content.path("page").path("items").toString())
            .isEqualTo("[{\"file\":\"custom-plugin.jar\",\"type\":\"plugin\"}]");
        assertThat(port.libraryCalls).containsExactly("plugin");
    }

    // --- helpers ------------------------------------------------------------------------------

    /** Calls the tool; the result validates against the output schema. */
    private JsonNode call(Map<String, Object> arguments) {
        JsonNode response = client.callTool("read_model_details", arguments);
        assertThat(response.path("isError").asBoolean()).as(response.toString()).isFalse();
        assertMatchesOutputSchema("read_model_details", response);
        return response.path("structuredContent");
    }

    /** {@code module} on the {@link ManagementFixture} server; validated as {@link #call}. */
    private JsonNode callManaged(String diagram, String moduleId) {
        JsonNode response = managed.callTool("read_model_details", Map.of("target", "dev/node1",
            "action", "module", "diagram", diagram, "moduleId", moduleId));
        assertMatchesOutputSchema("read_model_details", response);
        return response.path("structuredContent");
    }

    /** {@code TW-Out} node 302: {@code Demo-HTTP-Out-D}, which no system diagram element links. */
    private static void stubUnlinkedModule() {
        server.stubFor(get(urlPathEqualTo("/ibis/rest/model/nodeByModel/TW-Out/302"))
            .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/xml")
                .withBody(RestFixtures.text("admin-model-node-by-model-managed-module.xml")
                    .replace("Demo-HTTP-Out-A", "Demo-HTTP-Out-D")
                    .replace("id=\"301\"", "id=\"302\""))));
    }

    /**
     * {@link #managed}: {@code get_inventory_item} and {@code read_model_details} for
     * {@code dev/node1} (owner {@code OWNERS}, INUBIT 8.1) on the {@link ManagementFixture}
     * server, sharing one {@link InventoryCache} and {@link ManagementService} as in production.
     */
    private void startManaged() {
        server.resetAll();
        ManagementFixture.stub(server);
        try {
            FakeStartCli.install(cliHome);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        EffectiveNodeConfig node = TestNodeConfig.node().id(DEV1.value())
            .baseUrl("https://localhost:" + server.httpsPort())
            .trustStore(TestCertificates.get().trustStore()).timeout(Duration.ofSeconds(2))
            .cliHome(cliHome).cliJavaHome(Path.of("/opt/jdk-17")).versionLine(VersionSetting.V8_1)
            .build();
        List<EffectiveNodeConfig> servers = List.of(node);
        Clock clock = Clock.systemUTC();
        SecretScrubber scrubber = new SecretScrubber();
        NodeVersions versions = new NodeVersions(clock, id -> node.versionLine(),
            id -> node.inventory().cacheTtl());
        gateways = new AdapterGatewayFactory(servers, TestSecrets.credentialStore(servers, Map.of(
            "INUBIT_DEV_USERNAME", "jdoe", "INUBIT_DEV_PASSWORD", "read-model-details-test-pw"),
            scrubber), scrubber, clock, TestCliRunners.forHost(ManagementFixture.startCli(),
                Map.of("PATH", Platform.searchPath()),
                new CliResources("acme", PrivateFiles.forHost())),
            versions, PortSetRegistry.v81Default());
        InventoryCache cache = new InventoryCache(clock, id -> node.inventory().cacheTtl());
        VersionGate gate = gateWithoutClients(versions, gateways, CapabilityMatrix.production(),
            InterfaceCoverage.production());
        TargetResolver targets = new TargetResolver(List.of(DEV1));
        PartnerService partners = new PartnerService(gateways, targets, new FanOut(),
            ResultLimiter.withDefaults(), cache, id -> node.inventory().owner(),
            id -> node.timeout(), id -> node.cliExportTimeout(), ResultJson::size,
            Terminology.DEFAULT, gate, SecretTiming.NONE, new PartnerAudit.Dependencies(record -> {
                throw new AssertionError("no audit record expected");
            }, clock, "default", UUID::randomUUID));
        ManagementService management = new ManagementService(gateways, cache, gate,
            id -> node.timeout(), clock);
        InventoryService inventory = new InventoryService(gateways, targets, new FanOut(),
            ResultLimiter.withDefaults(), cache, id -> node.inventory().owner(),
            id -> node.timeout(), id -> node.cliExportTimeout(), id -> node.cliTimeout(),
            CliRunner.KILL_GRACE.multipliedBy(2), ResultJson::size, Terminology.DEFAULT, gate,
            SecretTiming.NONE, partners, management);
        managed = McpTestClient.start(List.of(new GetInventoryItemTool(inventory),
            new ReadModelDetailsTool(new ModelDetailService(targets, gate,
                gateways::modelDetails, gateways::inventory, cache,
                id -> node.inventory().owner(), management))), scrubber);
        managed.initialize();
    }

    private static ModuleDetail module(String diagram, String moduleId) {
        return new ModuleDetail(diagram, moduleId, "Demo-DB-Probe", "twDatabaseConnector",
            Optional.empty(), List.of(), List.of(), 0);
    }

    private static LibraryEntry.Listing listing(String type, String... files) {
        return new LibraryEntry.Listing(IntStream.range(0, files.length)
            .mapToObj(i -> new LibraryEntry(files[i], type)).toList(), false);
    }

    private static CapabilityMatrix everythingSupported() {
        Map<Capability, SupportState> states = new EnumMap<>(Capability.class);
        for (Capability capability : Capability.values()) {
            states.put(capability, SupportState.SUPPORTED);
        }
        return new CapabilityMatrix(List.of(), states);
    }

    private static JsonNode json(String text) {
        return JSON.readTree(text);
    }

    /** The model details of dev/node1, recording what was asked. */
    private static final class FakeModelDetails implements ModelDetailPort {

        volatile ModuleDetail module;
        volatile ToolErrorException moduleFailure;
        final Map<String, LibraryEntry.Listing> listings = new HashMap<>();
        final List<String> moduleCalls = new CopyOnWriteArrayList<>();
        final List<String> libraryCalls = new CopyOnWriteArrayList<>();

        @Override
        public ModuleDetail module(String diagram, String moduleId) {
            moduleCalls.add(diagram + "/" + moduleId);
            if (moduleFailure != null) {
                throw moduleFailure;
            }
            return module;
        }

        @Override
        public LibraryEntry.Listing libraries(String type) {
            libraryCalls.add(type);
            return listings.get(type);
        }
    }
}
