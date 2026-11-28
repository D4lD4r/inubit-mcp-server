package de.dadecker.inubit.mcp.application;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.AdapterGatewayFactory;
import de.dadecker.inubit.mcp.adapter.PortSetRegistry;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.rest.RestFixtures;
import de.dadecker.inubit.mcp.adapter.rest.TestCertificates;
import de.dadecker.inubit.mcp.application.InventoryService.ItemRequest;
import de.dadecker.inubit.mcp.application.ModelDetailService.Read;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.InventoryKind;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection.Status;
import de.dadecker.inubit.mcp.domain.model.management.ManagingElement;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable;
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

/**
 * Feature 026 (T015, US2, quickstart V-7 … V-10, V-20, research D-7, D-13): the module read by
 * {@code read_model_details} carries the management section next to its unchanged properties,
 * checked against the {@link ManagementFixture} fake server with the production adapters.
 * {@code dev/node1} has the owner {@code OWNERS}; {@code dev/node2} runs on the same fake server
 * without {@code inventory.owner}, {@code dev/node3} with the owner on INUBIT 9.0, where checking
 * module management is refused (FR-015). {@link InventoryService} shares the cache, so that a
 * {@code get_inventory_item} call can load the module list first.
 */
@Timeout(60)
class ModelDetailServiceManagementTest {

    private static final NodeId NODE1 = NodeId.parse("dev/node1");
    private static final NodeId NODE2 = NodeId.parse("dev/node2");
    private static final NodeId NODE3 = NodeId.parse("dev/node3");
    private static final String PASSWORD = "model-detail-management-test-pw";
    private static final String MODEL = "/ibis/rest/model/";
    private static final List<String> PLANTED = List.of("synthetic-secret-3916",
        "synthetic-secret-3917", "synthetic-secret-3918");

    private static WireMockServer server;

    @TempDir
    Path cliHome;

    private AdapterGatewayFactory gateways;
    private FakeProcessLauncher startCli;
    private InventoryService inventory;
    private ModelDetailService service;

    @BeforeAll
    static void start() {
        server = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
    }

    @AfterAll
    static void stop() {
        server.stop();
    }

    @BeforeEach
    void setUp() throws IOException {
        server.resetAll();
        ManagementFixture.stub(server);
        FakeStartCli.install(cliHome);
        List<EffectiveNodeConfig> servers = List.of(node(NODE1, "OWNERS", VersionSetting.V8_1),
            node(NODE2, null, VersionSetting.V8_1), node(NODE3, "OWNERS", VersionSetting.V9_0));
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
            clock, TestCliRunners.forHost(startCli, Map.of("PATH", Platform.searchPath()),
                new CliResources("acme", PrivateFiles.forHost())),
            versions, PortSetRegistry.v81Default());
        InventoryCache cache = new InventoryCache(clock, id -> byId.get(id).inventory().cacheTtl());
        VersionGate gate = gateWithoutClients(versions, gateways, CapabilityMatrix.production(),
            InterfaceCoverage.production());
        TargetResolver targets = new TargetResolver(ids);
        Function<NodeId, Duration> timeouts = id -> byId.get(id).timeout();
        Function<NodeId, Optional<String>> owners = id -> byId.get(id).inventory().owner();
        PartnerService partners = new PartnerService(gateways, targets, new FanOut(),
            ResultLimiter.withDefaults(), cache, owners, timeouts,
            id -> byId.get(id).cliExportTimeout(), ResultJson::size, Terminology.DEFAULT, gate,
            SecretTiming.NONE, new PartnerAudit.Dependencies(record -> {
                throw new AssertionError("no audit record expected");
            }, clock, "default", UUID::randomUUID));
        ManagementService management = new ManagementService(gateways, cache, gate, timeouts,
            clock);
        inventory = new InventoryService(gateways, targets, new FanOut(),
            ResultLimiter.withDefaults(), cache, owners, timeouts,
            id -> byId.get(id).cliExportTimeout(), id -> byId.get(id).cliTimeout(),
            CliRunner.KILL_GRACE.multipliedBy(2), ResultJson::size, Terminology.DEFAULT, gate,
            SecretTiming.NONE, partners, management);
        service = new ModelDetailService(targets, gate, gateways::modelDetails,
            gateways::inventory, cache, owners, management);
    }

    @AfterEach
    void tearDown() {
        gateways.close();
    }

    private EffectiveNodeConfig node(NodeId id, String owner, VersionSetting version) {
        return TestNodeConfig.node().id(id.toString())
            .baseUrl("https://localhost:" + server.httpsPort())
            .trustStore(TestCertificates.get().trustStore()).timeout(Duration.ofSeconds(2))
            .cliHome(cliHome).cliJavaHome(Path.of("/opt/jdk-17")).inventoryOwner(owner)
            .versionLine(version).build();
    }

    private Read<ManagedModuleDetail> module(NodeId node, String diagram, String moduleId) {
        Read<ManagedModuleDetail> read = service.module(node.toString(), diagram, moduleId);
        // leak check: no planted secret of the fixtures in the serialized result
        String json = ResultJson.mapper().writeValueAsString(read.value());
        PLANTED.forEach(secret -> assertThat(json).doesNotContain(secret));
        return read;
    }

    private int requests(String path) {
        return server.findAll(getRequestedFor(urlPathEqualTo(MODEL + path))).size();
    }

    @Test
    void v7TheManagedModuleKeepsItsPropertiesAndCarriesTheSectionOfGetInventoryItem() {
        ManagementSection expected = inventory.item(new ItemRequest(NODE1.toString(),
                InventoryKind.MODULE, "Demo-HTTP-Out-A", false)).getFirst()
            .payload().orElseThrow().item().management().orElseThrow();

        Read<ManagedModuleDetail> read = module(NODE1, "TW-Out", "301");

        // the module's own properties as the port reads them, untouched (plan Constraints)
        assertThat(read.value().module())
            .isEqualTo(gateways.modelDetails(NODE1).module("TW-Out", "301"));
        assertThat(read.value().management()).contains(expected);
        assertThat(expected.status()).isEqualTo(Status.MANAGED);
        assertThat(expected.warnings()).isEmpty();
        assertThat(expected.elements()).extracting(ManagingElement::element)
            .containsExactly("Central-Backend");
    }

    @Test
    void v8ASystemDiagramElementHasNoSectionAndStartsNoCheck() {
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/SD-HTTP/204"))
            .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/xml")
                .withBody(RestFixtures.text("admin-model-node-by-model-central-backend.xml")
                    .replace("type=\"sdExtSystem\"", "type=\"sdCommunicationCloud\"")
                    .replace("id=\"201\"", "id=\"204\""))));

        Read<ManagedModuleDetail> element = module(NODE1, "SD-HTTP", "201");
        Read<ManagedModuleDetail> cloud = module(NODE1, "SD-HTTP", "204");

        assertThat(element.value().module().type()).isEqualTo("sdExtSystem");
        assertThat(element.value().module().properties()).extracting(p -> p.name())
            .contains("ResourceSettings", "ResourcesLinked");
        assertThat(element.value().management()).isEmpty();
        assertThat(cloud.value().module().type()).isEqualTo("sdCommunicationCloud");
        assertThat(cloud.value().management()).isEmpty();
        assertThat(requests("models")).isZero();
        assertThat(requests("modelByName/SD-HTTP")).isZero();
    }

    @Test
    void v9WithoutOwnerTheSectionIsUnknownNotConfiguredAndNothingElseIsRead() {
        Read<ManagedModuleDetail> read = module(NODE2, "TW-Out", "301");

        assertThat(read.value().module().name()).isEqualTo("Demo-HTTP-Out-A");
        assertThat(read.value().module().properties()).isNotEmpty();
        ManagementSection section = read.value().management().orElseThrow();
        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.owner()).isEmpty();
        assertThat(section.reason()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
            assertThat(reason.message()).contains("dev/node2", "inventory.owner");
            assertThat(reason.nextStep()).contains("inventory.owner");
        });
        assertThat(requests("models")).isZero();
        assertThat(requests("modelByName/SD-HTTP")).isZero();
    }

    @Test
    void v10ADiagramOutsideTheOwnersListIsUnknownWithoutReadingTheSystemDiagrams() {
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/TW-Foreign/301"))
            .willReturn(RestFixtures.response("admin-model-node-by-model-managed-module", "xml")));

        Read<ManagedModuleDetail> read = module(NODE1, "TW-Foreign", "301");

        assertThat(read.value().module().name()).isEqualTo("Demo-HTTP-Out-A");
        ManagementSection section = read.value().management().orElseThrow();
        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.owner()).contains("OWNERS");
        assertThat(section.collectedAt()).isEmpty();
        assertThat(section.reason()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.NOT_FOUND);
            assertThat(reason.message()).contains("TW-Foreign",
                "does not belong to the configured owner");
        });
        assertThat(requests("models")).isEqualTo(1);
        assertThat(requests("modelByName/SD-HTTP")).isZero();
    }

    @Test
    void v15OnA90NodeTheGatesRefusalComesBeforeTheDiagramList() {
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/TW-Foreign/301"))
            .willReturn(RestFixtures.response("admin-model-node-by-model-managed-module", "xml")));

        Read<ManagedModuleDetail> read = module(NODE3, "TW-Foreign", "301");

        assertThat(read.value().module().name()).isEqualTo("Demo-HTTP-Out-A");
        ManagementSection section = read.value().management().orElseThrow();
        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.owner()).contains("OWNERS");
        assertThat(section.collectedAt()).isEmpty();
        assertThat(section.reason()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
            assertThat(reason.message()).contains("not yet verified");
        });
        assertThat(requests("models")).isZero();
        assertThat(requests("modelByName/SD-HTTP")).isZero();
    }

    @Test
    void v20WithoutACachedModuleListTheCheckTakesTheFallbackAndRunsNoStartCli() {
        Read<ManagedModuleDetail> read = module(NODE1, "TW-Out", "301");

        ManagementSection section = read.value().management().orElseThrow();
        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.elements()).extracting(ManagingElement::element)
            .containsExactly("Central-Backend");
        assertThat(section.warnings()).anySatisfy(warning ->
            assertThat(warning).startsWith("module list not loaded"));
        assertThat(startCli.processes()).as("no StartCLI run").isEmpty();
    }

    @Test
    void aFailedDiagramListIsTheChecksFirstUnreadItem() {
        server.stubFor(get(urlPathEqualTo(MODEL + "models"))
            .willReturn(aResponse().withStatus(500)));

        Read<ManagedModuleDetail> read = module(NODE1, "TW-Out", "301");

        assertThat(read.value().module().name()).isEqualTo("Demo-HTTP-Out-A");
        ManagementSection section = read.value().management().orElseThrow();
        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.systemDiagramsChecked()).isZero();
        assertThat(section.firstNotRead()).hasValueSatisfying(item ->
            assertThat(item.kind()).isEqualTo(Unreadable.Kind.DIAGRAM_LIST));
    }
}
