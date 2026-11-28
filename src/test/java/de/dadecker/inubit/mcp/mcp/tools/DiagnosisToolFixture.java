package de.dadecker.inubit.mcp.mcp.tools;

import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.AdapterGatewayFactory;
import de.dadecker.inubit.mcp.adapter.PortSetRegistry;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncher;
import de.dadecker.inubit.mcp.adapter.rest.TestCertificates;
import de.dadecker.inubit.mcp.application.DiagnosisService;
import de.dadecker.inubit.mcp.application.FanOut;
import de.dadecker.inubit.mcp.application.NodeVersions;
import de.dadecker.inubit.mcp.application.ResultLimiter;
import de.dadecker.inubit.mcp.application.SecretTiming;
import de.dadecker.inubit.mcp.application.TargetResolver;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.infra.ResultJson;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import de.dadecker.inubit.mcp.mcp.SchemaResources;
import de.dadecker.inubit.mcp.mcp.ToolHandler;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import io.modelcontextprotocol.json.schema.JsonSchemaValidator;
import io.modelcontextprotocol.json.schema.jackson3.DefaultJsonSchemaValidator;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The US2 tools with the production adapters: {@code dev/node1} and {@code qa/node1} on
 * HTTPS WireMock servers, {@code qa/node2} unreachable ({@code 127.0.0.1:9}). The nodes are
 * pinned to {@code V8_1} (the version gate of feature 009 admits without a detection request)
 * unless a test gives {@code dev/node1} another {@code versionLine}.
 */
final class DiagnosisToolFixture implements AutoCloseable {

    static final String PASSWORD = "diagnosis-tool-test-pw";
    static final Duration TIMEOUT = Duration.ofSeconds(2);
    static final JsonMapper JSON = JsonMapper.builder().build();

    final SecretScrubber scrubber = new SecretScrubber();
    final AdapterGatewayFactory gateways;
    final McpTestClient client;

    DiagnosisToolFixture(WireMockServer dev, WireMockServer integration,
        Function<DiagnosisService, ToolHandler> tool) {
        this(dev, integration, tool, VersionSetting.V8_1);
    }

    /** @param devVersionLine the {@code versionLine} of {@code dev/node1} */
    DiagnosisToolFixture(WireMockServer dev, WireMockServer integration,
        Function<DiagnosisService, ToolHandler> tool, VersionSetting devVersionLine) {
        this(dev, integration, tool, devVersionLine, InterfaceCoverage.production());
    }

    /**
     * @param devVersionLine the {@code versionLine} of {@code dev/node1}
     * @param coverage       the coverage list of the version gate (T045b: {@code userColumn} is
     *                       admitted by its {@code CLI ps -u} row)
     */
    DiagnosisToolFixture(WireMockServer dev, WireMockServer integration,
        Function<DiagnosisService, ToolHandler> tool, VersionSetting devVersionLine,
        InterfaceCoverage coverage) {
        List<EffectiveNodeConfig> servers = List.of(
            server("dev/node1", "https://localhost:" + dev.httpsPort(), devVersionLine),
            server("qa/node1", "https://localhost:" + integration.httpsPort(),
                VersionSetting.V8_1),
            server("qa/node2", "https://127.0.0.1:9", VersionSetting.V8_1));
        List<NodeId> ids = servers.stream().map(EffectiveNodeConfig::id).toList();
        Map<NodeId, VersionSetting> versionLines = servers.stream().collect(Collectors.toMap(
            EffectiveNodeConfig::id, EffectiveNodeConfig::versionLine));
        NodeVersions versions = new NodeVersions(Clock.systemUTC(), versionLines::get,
            id -> Duration.ofMinutes(10));
        gateways = new AdapterGatewayFactory(servers, TestSecrets.credentialStore(servers, Map.of(
            "INUBIT_DEV_USERNAME", "jdoe", "INUBIT_DEV_PASSWORD", PASSWORD,
            "INUBIT_QA_USERNAME", "jdoe", "INUBIT_QA_PASSWORD", PASSWORD), scrubber), scrubber,
            Clock.systemUTC(), TestCliRunners.forHost(new SystemProcessLauncher(), Map.of(),
                new CliResources("acme",
                    PrivateFiles.forHost())), versions, PortSetRegistry.v81Default());
        // feature 011: credentials are read on first use; read them now (from the store double,
        // no request to INUBIT), so that the input checks without network run before the fan-out
        ids.forEach(id -> gateways.prepareCredentials(id, Duration.ofSeconds(5)));
        Map<NodeId, Duration> timeouts = servers.stream().collect(Collectors.toMap(
            EffectiveNodeConfig::id, EffectiveNodeConfig::timeout));
        Map<NodeId, Duration> thresholds = servers.stream().collect(Collectors.toMap(
            EffectiveNodeConfig::id, EffectiveNodeConfig::hangingThreshold));
        Map<NodeId, Duration> cliTimeouts = servers.stream().collect(Collectors.toMap(
            EffectiveNodeConfig::id, EffectiveNodeConfig::cliTimeout));
        DiagnosisService diagnosis = new DiagnosisService(gateways, new TargetResolver(ids),
            new FanOut(), ResultLimiter.withDefaults(), timeouts::get, cliTimeouts::get,
            thresholds::get, Clock.systemUTC(), ResultJson::size,
            gateWithoutClients(versions, gateways, CapabilityMatrix.production(), coverage),
            SecretTiming.NONE);
        client = McpTestClient.start(List.of(tool.apply(diagnosis)), scrubber);
        client.initialize();
    }

    private static EffectiveNodeConfig server(String id, String baseUrl,
        VersionSetting versionLine) {
        return TestNodeConfig.node().id(id).baseUrl(baseUrl)
            .trustStore(TestCertificates.get().trustStore()).timeout(TIMEOUT)
            .versionLine(versionLine).build();
    }

    /** The parsed {@code {"error": …}} of a tool error result. */
    static JsonNode toolError(JsonNode result) {
        assertThat(result.path("isError").asBoolean()).as(result.toString()).isTrue();
        assertThat(result.has("structuredContent")).isFalse();
        return JSON.readTree(result.path("content").get(0).path("text").asString())
            .path("error");
    }

    static void assertMatchesOutputSchema(String tool, JsonNode result) {
        assertThat(result.path("isError").asBoolean()).as(result.toString()).isFalse();
        JsonSchemaValidator.ValidationResponse validation =
            validateOutputSchema(tool, result.path("structuredContent"));
        assertThat(validation.valid()).as(validation.errorMessage()).isTrue();
        assertThat(JSON.readTree(result.path("content").get(0).path("text").asString()))
            .isEqualTo(result.path("structuredContent"));
    }

    /** {@code structuredContent} validated against the output schema of {@code tool}. */
    static JsonSchemaValidator.ValidationResponse validateOutputSchema(String tool,
        JsonNode structuredContent) {
        @SuppressWarnings("unchecked")
        Map<String, Object> schema = JSON.readValue(SchemaResources.forClasspath()
            .load("schemas/" + tool + ".output.json"), Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> content = JSON.treeToValue(structuredContent, Map.class);
        return new DefaultJsonSchemaValidator().validate(schema, content);
    }

    @Override
    public void close() {
        client.close();
        gateways.close();
    }
}
