package de.dadecker.inubit.mcp.mcp.tools;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;

import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.AdapterGatewayFactory;
import de.dadecker.inubit.mcp.adapter.PortSetRegistry;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncher;
import de.dadecker.inubit.mcp.adapter.rest.RestFixtures;
import de.dadecker.inubit.mcp.adapter.rest.TestCertificates;
import de.dadecker.inubit.mcp.application.FanOut;
import de.dadecker.inubit.mcp.application.InventoryCache;
import de.dadecker.inubit.mcp.application.InventoryService;
import de.dadecker.inubit.mcp.application.ManagementService;
import de.dadecker.inubit.mcp.application.NodeVersions;
import de.dadecker.inubit.mcp.application.PartnerAudit;
import de.dadecker.inubit.mcp.application.PartnerService;
import de.dadecker.inubit.mcp.application.ResultLimiter;
import de.dadecker.inubit.mcp.application.SecretTiming;
import de.dadecker.inubit.mcp.application.TargetResolver;
import de.dadecker.inubit.mcp.application.VersionGate;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.infra.ResultJson;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import de.dadecker.inubit.mcp.mcp.ToolHandler;
import de.dadecker.inubit.mcp.testing.ArgvRecorder;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The US3 tools with the production adapters: {@code dev/node1} on an HTTPS WireMock server with
 * a fake StartCLI that writes the recorded export ZIPs, {@code qa/node1} on WireMock without
 * CLI home, {@code qa/node2} unreachable ({@code 127.0.0.1:9}). The nodes are pinned to
 * {@code V8_1} (the version gate of feature 009 admits without a detection request) unless a test
 * gives {@code dev/node1} another {@code versionLine}.
 */
final class InventoryToolFixture implements AutoCloseable {

    static final String PASSWORD = "inventory-tool-test-pw";
    private static final Duration TIMEOUT = Duration.ofSeconds(2);
    private static final Pattern EXPORT_FILE = Pattern.compile("--exportFile '([^']+)'");

    final SecretScrubber scrubber = new SecretScrubber();
    final FakeProcessLauncher launcher;
    final AdapterGatewayFactory gateways;
    final McpTestClient client;
    private final Path cliHome;

    InventoryToolFixture(WireMockServer dev, WireMockServer integration,
        Function<InventoryService, ToolHandler> tool) {
        this(dev, integration, tool, exportingStartCli(), Duration.ofSeconds(120));
    }

    /**
     * @param launcher         the fake StartCLI of {@code dev/node1}
     * @param exportTimeout    the {@code cliExportTimeout} of {@code dev/node1}
     */
    InventoryToolFixture(WireMockServer dev, WireMockServer integration,
        Function<InventoryService, ToolHandler> tool, FakeProcessLauncher launcher,
        Duration exportTimeout) {
        this(dev, integration, tool, launcher, exportTimeout, VersionSetting.V8_1);
    }

    /** @param devVersionLine the {@code versionLine} of {@code dev/node1} */
    InventoryToolFixture(WireMockServer dev, WireMockServer integration,
        Function<InventoryService, ToolHandler> tool, VersionSetting devVersionLine) {
        this(dev, integration, tool, exportingStartCli(), Duration.ofSeconds(120),
            devVersionLine);
    }

    private InventoryToolFixture(WireMockServer dev, WireMockServer integration,
        Function<InventoryService, ToolHandler> tool, FakeProcessLauncher launcher,
        Duration exportTimeout, VersionSetting devVersionLine) {
        this(dev, integration, tool, launcher, exportTimeout, devVersionLine, false);
    }

    /**
     * Feature 013 (T021): the tools through the real launch of the host platform — on Windows
     * {@code startcli.bat} through the command interpreter — with the substitute StartCLI writing
     * the recorded export ZIPs and replaying the recorded output with CRLF line ends.
     * {@link #launcher} is {@code null}.
     */
    static InventoryToolFixture throughTheLaunch(WireMockServer dev, WireMockServer integration,
        Function<InventoryService, ToolHandler> tool) {
        return new InventoryToolFixture(dev, integration, tool, null, Duration.ofSeconds(120),
            VersionSetting.V8_1, true);
    }

    private InventoryToolFixture(WireMockServer dev, WireMockServer integration,
        Function<InventoryService, ToolHandler> tool, FakeProcessLauncher launcher,
        Duration exportTimeout, VersionSetting devVersionLine, boolean launched) {
        try {
            cliHome = Files.createTempDirectory("inventory-tool-cli");
            if (launched) {
                FakeStartCli.install(cliHome, Map.of(
                    ArgvRecorder.REPLAY, "export_history_sample",
                    ArgvRecorder.EXPORT_FIXTURE, "export_history_sample.zip",
                    ArgvRecorder.EXPORT_MODULE_FIXTURE, "export_modules_sample.zip",
                    ArgvRecorder.CRLF, "true"));
            } else {
                FakeStartCli.install(cliHome);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.launcher = launcher;
        ProcessLauncher used = launched ? new SystemProcessLauncher() : launcher;
        Map<String, String> environment = launched ? System.getenv()
            : Map.of("PATH", Platform.searchPath());
        Path javaHome = launched ? Path.of(System.getProperty("java.home"))
            : Path.of("/opt/jdk-17");
        List<EffectiveNodeConfig> servers = List.of(
            server("dev/node1", "https://localhost:" + dev.httpsPort())
                .versionLine(devVersionLine).cliHome(cliHome)
                .cliJavaHome(javaHome).cliExportTimeout(exportTimeout).build(),
            server("qa/node1", "https://localhost:" + integration.httpsPort()).build(),
            server("qa/node2", "https://127.0.0.1:9").build());
        List<NodeId> ids = servers.stream().map(EffectiveNodeConfig::id).toList();
        Map<NodeId, EffectiveNodeConfig> byId = servers.stream().collect(
            Collectors.toMap(EffectiveNodeConfig::id, Function.identity()));
        NodeVersions versions = new NodeVersions(Clock.systemUTC(),
            id -> byId.get(id).versionLine(), id -> byId.get(id).inventory().cacheTtl());
        gateways = new AdapterGatewayFactory(servers, TestSecrets.credentialStore(servers, Map.of(
            "INUBIT_DEV_USERNAME", "jdoe", "INUBIT_DEV_PASSWORD", PASSWORD,
            "INUBIT_QA_USERNAME", "jdoe", "INUBIT_QA_PASSWORD", PASSWORD), scrubber), scrubber,
            Clock.systemUTC(),
            TestCliRunners.forHost(used, environment,
                new CliResources("acme", PrivateFiles.forHost())),
            versions, PortSetRegistry.v81Default());
        InventoryCache cache =
            new InventoryCache(Clock.systemUTC(), id -> byId.get(id).inventory().cacheTtl());
        VersionGate gate = gateWithoutClients(versions, gateways, CapabilityMatrix.production());
        // feature 018 (FR-015): a technical workflow's partner usage; never audited
        PartnerService partners = new PartnerService(gateways, new TargetResolver(ids),
            new FanOut(), ResultLimiter.withDefaults(), cache,
            id -> byId.get(id).inventory().owner(), id -> byId.get(id).timeout(),
            id -> byId.get(id).cliExportTimeout(), ResultJson::size, Terminology.DEFAULT, gate,
            SecretTiming.NONE, new PartnerAudit.Dependencies(record -> {
                throw new AssertionError("get_inventory_item writes no audit record");
            }, Clock.systemUTC(), "default", UUID::randomUUID));
        InventoryService inventory = new InventoryService(gateways, new TargetResolver(ids),
            new FanOut(), ResultLimiter.withDefaults(), cache,
            id -> byId.get(id).inventory().owner(), id -> byId.get(id).timeout(),
            id -> byId.get(id).cliExportTimeout(), id -> byId.get(id).cliTimeout(),
            CliRunner.KILL_GRACE.multipliedBy(2),
            ResultJson::size, Terminology.DEFAULT, gate, SecretTiming.NONE, partners,
            new ManagementService(gateways, cache, gate, id -> byId.get(id).timeout(),
                Clock.systemUTC()));
        client = McpTestClient.start(List.of(tool.apply(inventory)), scrubber);
        client.initialize();
    }

    private static TestNodeConfig server(String id, String baseUrl) {
        return TestNodeConfig.node().id(id).baseUrl(baseUrl)
            .trustStore(TestCertificates.get().trustStore()).timeout(TIMEOUT)
            .versionLine(VersionSetting.V8_1);
    }

    /** StartCLI writing the recorded module or history export, depending on the command. */
    static FakeProcessLauncher exportingStartCli() {
        return exportingStartCli("export_modules_sample.zip");
    }

    /** StartCLI writing {@code modulesFixture} as the module export, the recorded history else. */
    static FakeProcessLauncher exportingStartCli(String modulesFixture) {
        byte[] modules = FakeProcessLauncher.fixture(modulesFixture);
        byte[] history = FakeProcessLauncher.fixture("export_history_sample.zip");
        return FakeProcessLauncher.replaying("export_history_sample").onLaunch(spec -> {
            List<String> arguments = spec.startCliArguments();
            String command = arguments.get(arguments.indexOf("--execCommand") + 1);
            Matcher matcher = EXPORT_FILE.matcher(command);
            if (matcher.find()) {
                try {
                    Files.write(Path.of(matcher.group(1)),
                        command.contains("--exportModule") ? modules : history);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        });
    }

    /** The recorded REST inventory answers on {@code server}. */
    static void stubInventory(WireMockServer server) {
        server.stubFor(get(urlPathEqualTo("/ibis/rest/system/info"))
            .willReturn(RestFixtures.response("system_info", "xml")));
        server.stubFor(get(urlPathEqualTo("/ibis/rest/model/models"))
            .willReturn(RestFixtures.response("model_models_owner", "xml")));
        server.stubFor(get(urlPathEqualTo("/ibis/rest/model/modelByName/Workflow-0101"))
            .atPriority(1).willReturn(RestFixtures.response("modelByName_sample", "xml")));
        // T126: the module usage index reads every technical workflow; the others have no nodes
        server.stubFor(get(urlPathMatching("/ibis/rest/model/modelByName/.+")).atPriority(10)
            .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/xml")
                .withBody(model("any", ""))));
        server.stubFor(get(urlPathEqualTo("/ibis/rest/model/export/Workflow-0101"))
            .willReturn(aResponse().withStatus(200)
                .withBody(RestFixtures.bytes("model_export_sample.zip"))));
    }

    /** A {@code modelByName} answer of a technical workflow with the given nodes. */
    static String model(String name, String nodes) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><ns4:Model name=\"" + name
            + "\" type=\"technical\" ns2:version=\"head\" group=\"G\""
            + " xmlns:ns2=\"inubit.com/ibis/external/base\""
            + " xmlns:ns4=\"inubit.com/ibis/external/model\">" + nodes + "</ns4:Model>";
    }

    @Override
    public void close() {
        client.close();
        gateways.close();
        try (Stream<Path> paths = Files.walk(cliHome)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
