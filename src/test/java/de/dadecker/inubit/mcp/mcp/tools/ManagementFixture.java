package de.dadecker.inubit.mcp.mcp.tools;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;

import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.AdapterGatewayFactory;
import de.dadecker.inubit.mcp.adapter.PortSetRegistry;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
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
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.infra.ResultJson;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The fake server of the management check (feature 026, tasks.md T002, T010, quickstart
 * "Validation scenarios"): the owner's diagram list holds the system diagram {@code SD-HTTP} and
 * the technical workflow {@code TW-Out}; {@code SD-HTTP} has the {@code sdExtSystem} elements
 * {@code Central-Backend} (node 201, links {@code Demo-HTTP-Out-A} and {@code -B}) and
 * {@code Second-Backend} (node 202, links {@code -B}, {@code -C} and {@code Demo-HTTP-Gone});
 * {@code TW-Out} uses {@code Demo-HTTP-Out-A} as node 301. The module list is the StartCLI export
 * {@code export_modules_management.zip} ({@code -A} … {@code -D}, {@code -C} twice).
 */
public final class ManagementFixture {

    private static final String MODEL = "/ibis/rest/model/";
    private static final NodeId DEV1 = NodeId.parse("dev/node1");

    private ManagementFixture() {
    }

    /** Stubs the REST answers of the T002 fixtures on {@code server}. */
    public static void stub(WireMockServer server) {
        server.stubFor(get(urlPathEqualTo("/ibis/rest/system/info"))
            .willReturn(RestFixtures.response("system_info", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "models"))
            .willReturn(RestFixtures.response("model-models-management", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "modelByName/SD-HTTP"))
            .willReturn(RestFixtures.response("model-by-name-systemdiagram", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "modelByName/TW-Out"))
            .willReturn(RestFixtures.response("model-by-name-tw-out", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/SD-HTTP/201"))
            .willReturn(RestFixtures.response("admin-model-node-by-model-central-backend", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/SD-HTTP/202"))
            .willReturn(RestFixtures.response("admin-model-node-by-model-sd-ext-system-2", "xml")));
        server.stubFor(get(urlPathEqualTo(MODEL + "nodeByModel/TW-Out/301"))
            .willReturn(RestFixtures.response("admin-model-node-by-model-managed-module", "xml")));
        // T018: the export metadata of the system diagram's detail (get_inventory_item DIAGRAM)
        server.stubFor(get(urlPathEqualTo(MODEL + "export/SD-HTTP"))
            .willReturn(RestFixtures.response("model_export_systemdiagram", "zip")));
    }

    /** StartCLI exporting {@code export_modules_management.zip} as the module list. */
    public static FakeProcessLauncher startCli() {
        return InventoryToolFixture.exportingStartCli("export_modules_management.zip");
    }

    /**
     * Both tools over MCP, the gateways they read through and the cache they share; closing
     * closes client and gateways.
     */
    public record Tools(McpTestClient client, AdapterGatewayFactory gateways,
        InventoryCache cache) implements AutoCloseable {

        @Override
        public void close() {
            client.close();
            gateways.close();
        }
    }

    /**
     * {@code get_inventory_item} and {@code read_model_details} for {@code dev/node1} (owner
     * {@code OWNERS}, INUBIT 8.1) on {@code server}, on the production adapters and sharing one
     * {@link InventoryCache} and {@link ManagementService} as in production. The caller stubs
     * {@code server} and installs the fake StartCLI in {@code cliHome}.
     *
     * @param scrubber the scrubber of the MCP layer and the credential store
     * @param password the node's password in the credential store
     */
    public static Tools start(WireMockServer server, Path cliHome, SecretScrubber scrubber,
        String password) {
        EffectiveNodeConfig node = TestNodeConfig.node().id(DEV1.value())
            .baseUrl("https://localhost:" + server.httpsPort())
            .trustStore(TestCertificates.get().trustStore()).timeout(Duration.ofSeconds(2))
            .cliHome(cliHome).cliJavaHome(Path.of("/opt/jdk-17")).versionLine(VersionSetting.V8_1)
            .build();
        List<EffectiveNodeConfig> servers = List.of(node);
        Clock clock = Clock.systemUTC();
        NodeVersions versions = new NodeVersions(clock, id -> node.versionLine(),
            id -> node.inventory().cacheTtl());
        AdapterGatewayFactory gateways = new AdapterGatewayFactory(servers,
            TestSecrets.credentialStore(servers, Map.of("INUBIT_DEV_USERNAME", "jdoe",
                "INUBIT_DEV_PASSWORD", password), scrubber), scrubber, clock,
            TestCliRunners.forHost(startCli(), Map.of("PATH", Platform.searchPath()),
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
        McpTestClient client = McpTestClient.start(List.of(new GetInventoryItemTool(inventory),
            new ReadModelDetailsTool(new ModelDetailService(targets, gate,
                gateways::modelDetails, gateways::inventory, cache,
                id -> node.inventory().owner(), management))), scrubber);
        client.initialize();
        return new Tools(client, gateways, cache);
    }
}
