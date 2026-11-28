package de.dadecker.inubit.mcp.application;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import de.dadecker.inubit.mcp.adapter.AdapterGatewayFactory;
import de.dadecker.inubit.mcp.adapter.PortSetRegistry;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.rest.RestFixtures;
import de.dadecker.inubit.mcp.adapter.rest.TestCertificates;
import de.dadecker.inubit.mcp.application.InventoryService.ItemRequest;
import de.dadecker.inubit.mcp.application.InventoryService.ListRequest;
import de.dadecker.inubit.mcp.application.InventoryService.Lookup;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InventoryDetail;
import de.dadecker.inubit.mcp.domain.model.InventoryKind;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail.Property;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.NodeResult;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.management.Difference;
import de.dadecker.inubit.mcp.domain.model.management.ElementEntry;
import de.dadecker.inubit.mcp.domain.model.management.LinkedModule;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection.Status;
import de.dadecker.inubit.mcp.domain.model.management.ManagingElement;
import de.dadecker.inubit.mcp.domain.model.management.SystemDiagramManagement;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable;
import de.dadecker.inubit.mcp.domain.model.partner.DiagramRef;
import de.dadecker.inubit.mcp.infra.ResultJson;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.tools.ManagementFixture;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

/**
 * Feature 026 (T010, US1, quickstart V-1 … V-6, V-17): every module found by
 * {@code get_inventory_item} carries {@code management}, checked against the
 * {@link ManagementFixture} fake server with the production adapters. {@code dev/node1} and
 * {@code dev/node2} each run on their own HTTPS WireMock server with a fake StartCLI exporting
 * the module list of the fixture.
 *
 * <p>T018 (US3, quickstart V-11 … V-13, V-19 … V-21): the detail of the system diagram
 * {@code SD-HTTP} ({@code kind: DIAGRAM}) carries {@code managedModules}.
 */
@Timeout(60)
class InventoryServiceManagementTest {

    private static final NodeId NODE1 = NodeId.parse("dev/node1");
    private static final NodeId NODE2 = NodeId.parse("dev/node2");
    private static final String PASSWORD = "inventory-management-test-pw";
    private static final String NODE_BY_MODEL = "/ibis/rest/model/nodeByModel/";
    private static final String SD_HTTP_MODEL = "/ibis/rest/model/modelByName/SD-HTTP";
    private static final String MODELS = "/ibis/rest/model/models";
    private static final DiagramRef SD_HTTP = new DiagramRef("SD-HTTP", "GRP-CONNECT");
    private static final List<String> PLANTED = List.of("synthetic-secret-3916",
        "synthetic-secret-3917", "synthetic-secret-3918");

    private static WireMockServer server1;
    private static WireMockServer server2;

    @TempDir
    Path cliHome;

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private Level previousLevel;
    private AdapterGatewayFactory gateways;
    private InventoryService service;
    private FakeProcessLauncher startCli;

    @BeforeAll
    static void start() {
        server1 = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
        server2 = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
    }

    @AfterAll
    static void stop() {
        server1.stop();
        server2.stop();
    }

    @BeforeEach
    void setUp() throws IOException {
        server1.resetAll();
        server2.resetAll();
        ManagementFixture.stub(server1);
        ManagementFixture.stub(server2);
        FakeStartCli.install(cliHome);
        Logger ours = (Logger) LoggerFactory.getLogger("de.dadecker");
        logs.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        logs.start();
        ours.addAppender(logs);
        previousLevel = ours.getLevel();
        ours.setLevel(Level.TRACE);
        List<EffectiveNodeConfig> servers = List.of(node(NODE1, server1), node(NODE2, server2));
        List<NodeId> ids = servers.stream().map(EffectiveNodeConfig::id).toList();
        Map<NodeId, EffectiveNodeConfig> byId = servers.stream().collect(
            Collectors.toMap(EffectiveNodeConfig::id, Function.identity()));
        Clock clock = Clock.systemUTC();
        SecretScrubber scrubber = new SecretScrubber();
        NodeVersions versions = new NodeVersions(clock, id -> byId.get(id).versionLine(),
            id -> byId.get(id).inventory().cacheTtl());
        startCli = ManagementFixture.startCli();
        gateways = new AdapterGatewayFactory(servers, TestSecrets.credentialStore(servers, Map.of(
            "INUBIT_DEV_USERNAME", "jdoe", "INUBIT_DEV_PASSWORD", PASSWORD), scrubber), scrubber,
            clock, TestCliRunners.forHost(startCli,
                Map.of("PATH", Platform.searchPath()),
                new CliResources("acme", PrivateFiles.forHost())),
            versions, PortSetRegistry.v81Default());
        InventoryCache cache = new InventoryCache(clock, id -> byId.get(id).inventory().cacheTtl());
        VersionGate gate = gateWithoutClients(versions, gateways, CapabilityMatrix.production());
        TargetResolver targets = new TargetResolver(ids);
        Function<NodeId, Duration> timeouts = id -> byId.get(id).timeout();
        PartnerService partners = new PartnerService(gateways, targets, new FanOut(),
            ResultLimiter.withDefaults(), cache, id -> byId.get(id).inventory().owner(), timeouts,
            id -> byId.get(id).cliExportTimeout(), ResultJson::size, Terminology.DEFAULT, gate,
            SecretTiming.NONE, new PartnerAudit.Dependencies(record -> {
                throw new AssertionError("get_inventory_item writes no audit record");
            }, clock, "default", UUID::randomUUID));
        ManagementService management = new ManagementService(gateways, cache, gate, timeouts,
            clock);
        service = new InventoryService(gateways, targets, new FanOut(),
            ResultLimiter.withDefaults(), cache, id -> byId.get(id).inventory().owner(), timeouts,
            id -> byId.get(id).cliExportTimeout(), id -> byId.get(id).cliTimeout(),
            CliRunner.KILL_GRACE.multipliedBy(2), ResultJson::size, Terminology.DEFAULT, gate,
            SecretTiming.NONE, partners, management);
    }

    @AfterEach
    void tearDown() {
        gateways.close();
        Logger ours = (Logger) LoggerFactory.getLogger("de.dadecker");
        ours.detachAppender(logs);
        ours.setLevel(previousLevel);
        logs.stop();
    }

    private EffectiveNodeConfig node(NodeId id, WireMockServer server) {
        return TestNodeConfig.node().id(id.toString())
            .baseUrl("https://localhost:" + server.httpsPort())
            .trustStore(TestCertificates.get().trustStore()).timeout(Duration.ofSeconds(2))
            .cliHome(cliHome).cliJavaHome(Path.of("/opt/jdk-17")).build();
    }

    private List<NodeResult<Lookup>> module(String target, String name) {
        List<NodeResult<Lookup>> results = service.item(
            new ItemRequest(target, InventoryKind.MODULE, name, false));
        assertNoPlantedSecret(results);
        return results;
    }

    /** Leak check: no planted secret of the fixtures in the serialized results or a log line. */
    private void assertNoPlantedSecret(List<NodeResult<Lookup>> results) {
        String json = ResultJson.mapper().writeValueAsString(results);
        StringBuilder log = new StringBuilder();
        for (ILoggingEvent event : List.copyOf(logs.list)) {
            log.append(event.getFormattedMessage()).append('\n');
            if (event.getThrowableProxy() != null) {
                log.append(ThrowableProxyUtil.asString(event.getThrowableProxy())).append('\n');
            }
        }
        PLANTED.forEach(secret -> {
            assertThat(json).as("result").doesNotContain(secret);
            assertThat(log.toString()).as("log").doesNotContain(secret);
        });
    }

    private ManagementSection management(String name) {
        return section(module(NODE1.toString(), name).getFirst());
    }

    private static ManagementSection section(NodeResult<Lookup> result) {
        assertThat(result.error()).as(() -> result.error().toString()).isEmpty();
        return result.payload().orElseThrow().item().management().orElseThrow();
    }

    private static Property shown(String name, String value) {
        return Property.shown(name, "String", value, false);
    }

    @Test
    void v1AManagedModuleNamesItsElementWithTheCentralSettingsAndWhatDiffers() {
        ManagementSection section = management("Demo-HTTP-Out-A");

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.complete()).isTrue();
        assertThat(section.owner()).contains("OWNERS");
        assertThat(section.systemDiagramsChecked()).isEqualTo(1);
        assertThat(section.warnings()).isEmpty();
        assertThat(section.elements()).hasSize(1);
        ManagingElement element = section.elements().getFirst();
        assertThat(element.systemDiagram()).isEqualTo(SD_HTTP);
        assertThat(element.element()).isEqualTo("Central-Backend");
        assertThat(element.connectorType()).contains("HTTP Connector");
        assertThat(element.settings()).contains(shown("ServerName",
            "https://central.example.test"), Property.masked("Password", "Password"));
        // the module's own properties come from its node 301 in TW-Out (research D-6)
        assertThat(element.differing()).containsExactly(new Difference("ServerName",
            "https://central.example.test", "http://localhost:8000/dummy"));
        assertThat(element.comparisonUnavailable()).isEmpty();
    }

    @Test
    void v2AModuleLinkedByNoElementIsNotManaged() {
        ManagementSection section = management("Demo-HTTP-Out-D");

        assertThat(section.status()).isEqualTo(Status.NOT_MANAGED);
        assertThat(section.complete()).isTrue();
        assertThat(section.systemDiagramsChecked()).isEqualTo(1);
        assertThat(section.elements()).isEmpty();
        assertThat(section.firstNotRead()).isEmpty();
    }

    @Test
    void v3AModuleLinkedByBothElementsNamesBothAndWarns() {
        ManagementSection section = management("Demo-HTTP-Out-B");

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.elements()).extracting(ManagingElement::element)
            .containsExactly("Central-Backend", "Second-Backend");
        assertThat(section.warnings()).contains("managed more than once");
        // -B is used by no technical workflow: no own properties to compare (research D-6)
        assertThat(section.elements()).allSatisfy(element -> {
            assertThat(element.differing()).isEmpty();
            assertThat(element.comparisonUnavailable()).hasValueSatisfying(reason ->
                assertThat(reason.code()).isEqualTo(ErrorCode.NOT_FOUND));
        });
    }

    @Test
    void v4OnAStageEachServerNamesItsOwnCentralSettings() {
        server2.stubFor(get(urlPathEqualTo(NODE_BY_MODEL + "SD-HTTP/201"))
            .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/xml")
                .withBody(RestFixtures.text("admin-model-node-by-model-central-backend.xml")
                    .replace("https://central.example.test",
                        "https://central-2.example.test"))));

        List<NodeResult<Lookup>> results = module("dev", "Demo-HTTP-Out-A");

        assertThat(results).extracting(NodeResult::node).containsExactly(NODE1, NODE2);
        assertThat(section(results.get(0)).elements().getFirst().settings())
            .contains(shown("ServerName", "https://central.example.test"));
        assertThat(section(results.get(1)).elements().getFirst().settings())
            .contains(shown("ServerName", "https://central-2.example.test"));
    }

    @Test
    void v5AnUnreadableSecondElementLeavesTheModuleManagedButIncomplete() {
        server1.stubFor(get(urlPathEqualTo(NODE_BY_MODEL + "SD-HTTP/202"))
            .willReturn(aResponse().withStatus(500)));

        ManagementSection section = management("Demo-HTTP-Out-A");

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.complete()).isFalse();
        assertThat(section.elements()).extracting(ManagingElement::element)
            .containsExactly("Central-Backend");
        assertThat(section.firstNotRead()).hasValueSatisfying(item -> {
            assertThat(item.kind()).isEqualTo(Unreadable.Kind.ELEMENT);
            assertThat(item.name()).contains("Second-Backend");
            assertThat(item.systemDiagram()).contains(SD_HTTP);
            assertThat(item.nodeId()).contains("202");
        });
        assertThat(section.systemDiagramsNotRead()).isEqualTo(1);
        assertThat(section.warnings())
            .contains("incomplete: further management cannot be ruled out");
    }

    @Test
    void v6OfTwoModulesOfOneNameTheOneOfTheElementsTypeIsManagedWithoutAttributionWarning() {
        NodeResult<Lookup> result = module(NODE1.toString(), "Demo-HTTP-Out-C").getFirst();

        assertThat(result.payload().orElseThrow().item().type()).contains("HTTP Connector");
        ManagementSection section = section(result);
        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.elements()).extracting(ManagingElement::element)
            .containsExactly("Second-Backend");
        assertThat(section.warnings()).doesNotContain("cannot be attributed to a single module",
            "type does not match");
    }

    @Test
    void v17ASecondCallWithinTheTtlReadsNoSystemDiagramOrElementAgain() {
        management("Demo-HTTP-Out-A");
        management("Demo-HTTP-Out-A");

        assertThat(server1.findAll(getRequestedFor(
            urlPathEqualTo("/ibis/rest/model/modelByName/SD-HTTP")))).hasSize(1);
        assertThat(server1.findAll(getRequestedFor(
            urlPathEqualTo(NODE_BY_MODEL + "SD-HTTP/201")))).hasSize(1);
        assertThat(server1.findAll(getRequestedFor(
            urlPathEqualTo(NODE_BY_MODEL + "SD-HTTP/202")))).hasSize(1);
        // the module's own properties are not cached (research D-6)
        assertThat(server1.findAll(getRequestedFor(
            urlPathEqualTo(NODE_BY_MODEL + "TW-Out/301")))).hasSize(2);
    }

    @Test
    void aModuleThatIsNotFoundHasNoManagement() {
        NodeResult<Lookup> result = service.item(new ItemRequest(NODE1.toString(),
            InventoryKind.MODULE, "Demo-HTTP-Out-X", false)).getFirst();

        assertThat(result.error()).hasValueSatisfying(error ->
            assertThat(error.code()).isEqualTo(ErrorCode.NOT_FOUND));
        InventoryDetail item = result.payload().orElseThrow().item();
        assertThat(item.management()).isEmpty();
        assertThat(server1.findAll(getRequestedFor(
            urlPathEqualTo("/ibis/rest/model/modelByName/SD-HTTP")))).isEmpty();
    }

    // --- managedModules of a system diagram (T018) ---------------------------------------------

    private List<NodeResult<Lookup>> diagram(String name, boolean refresh) {
        List<NodeResult<Lookup>> results = service.item(
            new ItemRequest(NODE1.toString(), InventoryKind.DIAGRAM, name, refresh));
        assertNoPlantedSecret(results);
        return results;
    }

    private InventoryDetail systemDiagram(boolean refresh) {
        NodeResult<Lookup> result = diagram(SD_HTTP.name(), refresh).getFirst();
        assertThat(result.error()).as(() -> result.error().toString()).isEmpty();
        return result.payload().orElseThrow().item();
    }

    private SystemDiagramManagement managedModules(boolean refresh) {
        return systemDiagram(refresh).managedModules().orElseThrow();
    }

    /** Loads the owner's module list into the cache, as a module call does. */
    private void loadModuleList() {
        management("Demo-HTTP-Out-D");
    }

    private static List<String> names(ElementEntry entry) {
        return entry.linked().orElseThrow().stream().map(LinkedModule::name).toList();
    }

    @Test
    void v11v19TheSystemDiagramListsItsElementsInInubitsOrderAndMarksAMissingModule() {
        loadModuleList();

        InventoryDetail detail = systemDiagram(false);

        assertThat(detail.modules().orElseThrow()).as("the other fields are unchanged").hasSize(4);
        SystemDiagramManagement managed = detail.managedModules().orElseThrow();
        assertThat(managed.unavailable()).isEmpty();
        assertThat(managed.moduleListUnavailable()).isEmpty();
        assertThat(managed.collectedAt()).isPresent();
        assertThat(managed.warnings()).as("V-19: no version warning on 8.1").isEmpty();
        assertThat(managed.truncated()).isFalse();
        assertThat(managed.elements()).extracting(ElementEntry::element, ElementEntry::nodeId)
            .containsExactly(tuple("Central-Backend", "201"),
                tuple("Second-Backend", "202"));
        ElementEntry central = managed.elements().get(0);
        assertThat(central.connectorType()).contains("HTTP Connector");
        assertThat(central.settings().orElseThrow()).contains(
            shown("ServerName", "https://central.example.test"),
            Property.masked("Password", "Password"));
        assertThat(central.linked().orElseThrow()).containsExactly(
            new LinkedModule("Demo-HTTP-Out-A", Optional.of(true)),
            new LinkedModule("Demo-HTTP-Out-B", Optional.of(true)));
        assertThat(central.error()).isEmpty();
        assertThat(managed.elements().get(1).linked().orElseThrow()).containsExactly(
            new LinkedModule("Demo-HTTP-Out-B", Optional.of(true)),
            new LinkedModule("Demo-HTTP-Out-C", Optional.of(true)),
            new LinkedModule("Demo-HTTP-Gone", Optional.of(false)));
    }

    @Test
    void v12ASystemDiagramWithoutExternalSystemsHasNoManagedModulesAndReadsNoIndex() {
        server1.stubFor(get(urlPathEqualTo(SD_HTTP_MODEL)).willReturn(aResponse()
            .withStatus(200).withHeader("Content-Type", "application/xml")
            .withBody(RestFixtures.text("model-by-name-systemdiagram.xml")
                .replace("type=\"sdExtSystem\"", "type=\"sdCommunicationCloud\""))));

        InventoryDetail detail = systemDiagram(false);

        assertThat(detail.managedModules()).isEmpty();
        assertThat(detail.modules().orElseThrow()).hasSize(4);
        assertThat(server1.findAll(getRequestedFor(urlPathEqualTo(SD_HTTP_MODEL))))
            .as("only the detail's own element list").hasSize(1);
        assertThat(server1.findAll(getRequestedFor(urlPathMatching(NODE_BY_MODEL + ".*"))))
            .isEmpty();
    }

    @Test
    void v13v20WithoutACachedModuleListTheNamesHaveNoMarkAndNoModuleExportRuns() {
        SystemDiagramManagement managed = managedModules(false);

        assertThat(managed.moduleListUnavailable()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.PRECONDITION_FAILED);
            assertThat(reason.message()).contains("module list", "OWNERS", "dev/node1");
            assertThat(reason.nextStep()).contains("kind: MODULE");
        });
        assertThat(managed.elements()).hasSize(2).allSatisfy(entry ->
            assertThat(entry.linked().orElseThrow()).isNotEmpty()
                .allSatisfy(module -> assertThat(module.found()).isEmpty()));
        assertThat(names(managed.elements().get(1)))
            .containsExactly("Demo-HTTP-Out-B", "Demo-HTTP-Out-C", "Demo-HTTP-Gone");
        // research D-13: the check never starts the StartCLI module export
        assertThat(startCli.processes()).noneSatisfy(process ->
            assertThat(String.join(" ", process.spec().startCliArguments()))
                .contains("--exportModule"));
    }

    @Test
    void v13AnUnreadableElementKeepsItsPlaceWithNameNodeIdAndError() {
        server1.stubFor(get(urlPathEqualTo(NODE_BY_MODEL + "SD-HTTP/201"))
            .willReturn(aResponse().withStatus(500)));
        loadModuleList(); // an incomplete index is not cached: the detail reads it again

        InventoryDetail detail = systemDiagram(false);

        assertThat(detail.modules().orElseThrow()).hasSize(4);
        SystemDiagramManagement managed = detail.managedModules().orElseThrow();
        assertThat(managed.unavailable()).isEmpty();
        assertThat(managed.elements()).extracting(ElementEntry::element)
            .as("INUBIT's order, the unreadable element first").containsExactly(
                "Central-Backend", "Second-Backend");
        ElementEntry failed = managed.elements().get(0);
        assertThat(failed.nodeId()).isEqualTo("201");
        assertThat(failed.connectorType()).isEmpty();
        assertThat(failed.settings()).isEmpty();
        assertThat(failed.linked()).isEmpty();
        assertThat(failed.error()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            assertThat(reason.nextStep()).isEqualTo(
                "check the system diagram with get_inventory_item, then retry with refresh: true");
        });
        assertThat(names(managed.elements().get(1)))
            .containsExactly("Demo-HTTP-Out-B", "Demo-HTTP-Out-C", "Demo-HTTP-Gone");
    }

    @Test
    void v13AReadableElementWithoutResourcesLinkedHasAnEmptyLinkedList() {
        server1.stubFor(get(urlPathEqualTo(NODE_BY_MODEL + "SD-HTTP/202"))
            .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/xml")
                .withBody(RestFixtures.text("admin-model-node-by-model-sd-ext-system-2.xml")
                    .replaceAll("<ns2:Property name=\"ResourcesLinked\".*</ns2:Properties>",
                        "</ns2:Properties>"))));

        ElementEntry second = managedModules(false).elements().get(1);

        assertThat(second.element()).isEqualTo("Second-Backend");
        assertThat(second.error()).isEmpty();
        assertThat(second.settings().orElseThrow()).isNotEmpty();
        assertThat(second.linked()).contains(List.of());
    }

    @Test
    void v13ASystemDiagramTheIndexCouldNotReadIsUnavailableWithItsCode() {
        // the detail's own element list is read, the index's read of it fails
        server1.stubFor(get(urlPathEqualTo(SD_HTTP_MODEL)).inScenario("sd")
            .whenScenarioStateIs(Scenario.STARTED).willSetStateTo("failing")
            .willReturn(RestFixtures.response("model-by-name-systemdiagram", "xml")));
        server1.stubFor(get(urlPathEqualTo(SD_HTTP_MODEL)).inScenario("sd")
            .whenScenarioStateIs("failing").willReturn(aResponse().withStatus(500)));

        InventoryDetail detail = systemDiagram(false);

        assertThat(detail.modules().orElseThrow()).hasSize(4);
        SystemDiagramManagement managed = detail.managedModules().orElseThrow();
        assertThat(managed.elements()).isEmpty();
        assertThat(managed.collectedAt()).isPresent();
        assertThat(managed.moduleListUnavailable()).isEmpty();
        assertThat(managed.unavailable()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            assertThat(reason.nextStep()).isEqualTo(
                "check the system diagram with get_inventory_item, then retry with refresh: true");
        });
    }

    @Test
    void v13ASystemDiagramMissingFromTheCachedIndexIsNotFoundUntilARefresh() {
        // the index is collected while the diagram list does not hold SD-HTTP yet
        server1.stubFor(get(urlPathEqualTo(MODELS)).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/xml")
            .withBody(RestFixtures.text("model-models-management.xml").replace(
                "<ns4:Model name=\"SD-HTTP\" type=\"systemdiagram\" ns2:version=\"head\""
                    + " group=\"GRP-CONNECT\"/>", ""))));
        loadModuleList();
        // then SD-HTTP is created and the diagram list (not the index) is loaded again
        server1.stubFor(get(urlPathEqualTo(MODELS))
            .willReturn(RestFixtures.response("model-models-management", "xml")));
        service.list(new ListRequest(NODE1.toString(), InventoryKind.DIAGRAM, Optional.empty(),
            Optional.empty(), Optional.empty(), 0, 100, true));

        SystemDiagramManagement stale = managedModules(false);
        SystemDiagramManagement refreshed = managedModules(true);

        assertThat(stale.elements()).isEmpty();
        assertThat(stale.collectedAt()).isPresent();
        assertThat(stale.unavailable()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.NOT_FOUND);
            assertThat(reason.message()).contains("SD-HTTP", "collected at");
            assertThat(reason.nextStep()).isEqualTo("call again with refresh: true");
        });
        assertThat(refreshed.unavailable()).isEmpty();
        assertThat(refreshed.elements()).extracting(ElementEntry::element)
            .containsExactly("Central-Backend", "Second-Backend");
    }

    @Test
    void v21AFailedDiagramListOfTheIndexMakesTheManagedModulesUnavailable() {
        // with refresh the detail and then the index read the diagram list; the second fails
        server1.stubFor(get(urlPathEqualTo(MODELS)).inScenario("list")
            .whenScenarioStateIs(Scenario.STARTED).willSetStateTo("failing")
            .willReturn(RestFixtures.response("model-models-management", "xml")));
        server1.stubFor(get(urlPathEqualTo(MODELS)).inScenario("list")
            .whenScenarioStateIs("failing").willReturn(aResponse().withStatus(500)));

        SystemDiagramManagement managed = managedModules(true);

        assertThat(managed.elements()).isEmpty();
        assertThat(managed.collectedAt()).as("an index was had").isPresent();
        assertThat(managed.unavailable()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            assertThat(reason.nextStep()).isEqualTo(
                "check get_health and list_inventory with type: systemdiagram, then retry");
        });
    }
}
