package de.dadecker.inubit.mcp.security;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static de.dadecker.inubit.mcp.testing.FakeVersionDetection.gateWithoutClients;
import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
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
import de.dadecker.inubit.mcp.application.NodeVersions;
import de.dadecker.inubit.mcp.application.PartnerAudit;
import de.dadecker.inubit.mcp.application.PartnerService;
import de.dadecker.inubit.mcp.application.ResultLimiter;
import de.dadecker.inubit.mcp.application.SecretTiming;
import de.dadecker.inubit.mcp.application.TargetResolver;
import de.dadecker.inubit.mcp.application.VersionGate;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.InventoryKind;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.management.ManagementIndex;
import de.dadecker.inubit.mcp.infra.ResultJson;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import de.dadecker.inubit.mcp.mcp.tools.GetInventoryItemTool;
import de.dadecker.inubit.mcp.mcp.tools.ManagementFixture;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

/**
 * Feature 026 T014 (SC-003, quickstart V-18, research D-9): {@code get_inventory_item} over MCP
 * with the production adapters against the {@link ManagementFixture} fake server. The planted
 * secrets are {@code synthetic-secret-3916} (element {@code Central-Backend}, node 201),
 * {@code -3917} (element {@code Second-Backend}, node 202), {@code -3918} (the managed module's own
 * node 301 in {@code TW-Out}) and {@code -3911} … {@code -3914} (the element of
 * {@code admin-model-node-by-model-sd-ext-system.xml}, served as node 202 in a second round).
 * None of them, nor the node's password, appears in a result (JSON and decoded text), in an error
 * or its excerpt when a {@code 500} or an unreadable answer echoes them, in a captured log line
 * (TRACE) or anywhere in the cached {@link ManagementIndex} ({@link InventoryCache#peek}).
 */
@Timeout(120)
class ManagementSecretLeakTest {

    private static final NodeId DEV1 = NodeId.parse("dev/node1");
    private static final String OWNER = "OWNERS";
    private static final String PASSWORD = "management-leak-password-0526";
    private static final String NODE_BY_MODEL = "/ibis/rest/model/nodeByModel/";
    private static final List<String> PLANTED = List.of("synthetic-secret-3911",
        "synthetic-secret-3912", "synthetic-secret-3913", "synthetic-secret-3914",
        "synthetic-secret-3916", "synthetic-secret-3917", "synthetic-secret-3918");
    private static final List<String> SECRETS =
        Stream.concat(PLANTED.stream(), Stream.of(PASSWORD)).toList();
    /** Raw prefix of an error body the module detail excerpt is built from (ModuleDetailXmlParser). */
    private static final int EXCERPT_WINDOW = 4096;
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
    /** The modules of {@code export_modules_management.zip}. */
    private static final List<String> MODULES = List.of("Demo-HTTP-Out-A", "Demo-HTTP-Out-B",
        "Demo-HTTP-Out-C", "Demo-HTTP-Out-D");

    /** The served answers by diagram and node id, as {@link ManagementFixture#stub} serves them. */
    private static final Map<String, String> SERVED = new LinkedHashMap<>();

    static {
        SERVED.put("SD-HTTP/201",
            RestFixtures.text("admin-model-node-by-model-central-backend.xml"));
        SERVED.put("SD-HTTP/202",
            RestFixtures.text("admin-model-node-by-model-sd-ext-system-2.xml"));
        SERVED.put("TW-Out/301",
            RestFixtures.text("admin-model-node-by-model-managed-module.xml"));
    }

    /** The element of PR #113 with four planted secrets, served as node 202 of SD-HTTP. */
    private static final String SD_EXT_SYSTEM =
        RestFixtures.text("admin-model-node-by-model-sd-ext-system.xml")
            .replace("id=\"49\"", "id=\"202\"");

    private static WireMockServer wireMock;

    @TempDir
    Path cliHome;

    /** As in production: the module detail parser scrubs its excerpt with the global one. */
    private final SecretScrubber scrubber = SecretScrubber.global();
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final InventoryCache cache =
        new InventoryCache(Clock.systemUTC(), node -> Duration.ofMinutes(10));
    private final AtomicInteger maskedInCache = new AtomicInteger();
    private Level previousLevel;
    private AdapterGatewayFactory gateways;
    private McpTestClient client;

    @BeforeAll
    static void start() {
        wireMock = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
    }

    @AfterAll
    static void stop() {
        wireMock.stop();
    }

    @BeforeEach
    void setUp() throws IOException {
        wireMock.resetAll();
        ManagementFixture.stub(wireMock);
        FakeStartCli.install(cliHome);
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        logs.setContext(context);
        logs.start();
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(logs);
        Logger ours = context.getLogger("de.dadecker");
        previousLevel = ours.getLevel();
        ours.setLevel(Level.TRACE);
        startClient();
    }

    @AfterEach
    void tearDown() {
        if (client != null) {
            client.close();
        }
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(logs);
        logs.stop();
        context.getLogger("de.dadecker").setLevel(previousLevel);
    }

    @Test
    void theServedAnswersCarryEveryPlantedSecret() {
        String served = String.join("\n", SERVED.values()) + "\n" + SD_EXT_SYSTEM;

        assertThat(served).contains(PLANTED);
        assertThat(SD_EXT_SYSTEM).contains("type=\"sdExtSystem\" id=\"202\"");
    }

    /**
     * Every module of the fixture, first on the T002 answers, then with the PR #113 element as
     * node 202 (refresh): the managed module shows the elements' settings masked and is compared,
     * and no secret reaches a result, a log line or the cached index.
     */
    @Test
    void everyModuleOfTheFixturesLeaksNoSecret() {
        List<JsonNode> results = new ArrayList<>();
        for (String module : MODULES) {
            results.add(call(module, false));
        }
        JsonNode managed = management(results.get(0));
        assertThat(managed.path("status").asString()).isEqualTo("managed");
        assertThat(managed.path("complete").asBoolean()).isTrue();
        assertThat(managed.path("elements").get(0).path("settings")).anySatisfy(setting ->
            assertThat(setting.path("masked").asBoolean()).isTrue());
        assertThat(managed.path("elements").get(0).path("differing")).isNotEmpty();
        assertThat(management(results.get(3)).path("status").asString())
            .isEqualTo("not_managed");
        for (String node : SERVED.keySet()) {
            assertThat(wireMock.findAll(getRequestedFor(urlPathEqualTo(NODE_BY_MODEL + node))))
                .as("read " + node).isNotEmpty();
        }
        assertCacheHoldsNoSecret();

        stubNode("SD-HTTP/202", xml(SD_EXT_SYSTEM));
        for (String module : MODULES) {
            results.add(call(module, true));
        }
        JsonNode twice = management(results.get(MODULES.size()));
        assertThat(twice.path("elements")).as("Central-Backend and the PR #113 element")
            .hasSize(2);
        assertThat(twice.path("elements").get(1).path("settings")).anySatisfy(setting ->
            assertThat(setting.path("masked").asBoolean()).isTrue());

        assertThat(results).allSatisfy(result ->
            assertThat(result.path("isError").asBoolean()).as(result.toString()).isFalse());
        assertThat(logText()).as("the index load was logged").contains("Management index of");
        assertNoSecret(results, List.of());
        assertCacheHoldsNoSecret();
    }

    /**
     * Each element read and the own-properties read answered by a {@code 500} echoing the node's
     * password and that read's own served answer (the PR #113 element on its own as node 202),
     * and by an unreadable {@code 200} cut right after a planted secret: the management section is
     * incomplete or not compared, and neither the result nor the adapter's error with its
     * (masked) excerpt nor a log line carries a secret; an incomplete index is not cached.
     */
    @Test
    void errorAnswersEchoingThePlantedSecretsLeakNoSecret() {
        List<JsonNode> results = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        for (ResponseDefinitionBuilder answer : echoes(SD_EXT_SYSTEM)) {
            failOnce("SD-HTTP/202", answer, results, errors);
        }
        assertThat(cache.peek(managementKey())).as("an incomplete index is not held").isEmpty();

        for (Map.Entry<String, String> node : SERVED.entrySet()) {
            String body = node.getValue();
            String secret = PLANTED.stream().filter(body::contains).findFirst().orElseThrow();
            List<ResponseDefinitionBuilder> answers = new ArrayList<>(echoes(body));
            answers.add(xml(body.substring(0, body.indexOf(secret) + secret.length())));
            for (ResponseDefinitionBuilder answer : answers) {
                failOnce(node.getKey(), answer, results, errors);
            }
            stubNode(node.getKey(), xml(body));
        }

        assertNoSecret(results, errors);
        // the last round failed only the own-properties read, so its complete index is cached
        assertCacheHoldsNoSecret();
    }

    // --- support -------------------------------------------------------------------------------

    /** The production composition of {@code get_inventory_item} for {@code dev/node1}. */
    private void startClient() {
        EffectiveNodeConfig server = TestNodeConfig.node().id(DEV1.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort())
            .trustStore(TestCertificates.get().trustStore()).timeout(Duration.ofSeconds(10))
            .versionLine(VersionSetting.V8_1).cliHome(cliHome).cliJavaHome(Path.of("/opt/jdk-17"))
            .cliExportTimeout(Duration.ofSeconds(120)).build();
        List<EffectiveNodeConfig> servers = List.of(server);
        NodeVersions versions = new NodeVersions(Clock.systemUTC(),
            id -> server.versionLine(), id -> server.inventory().cacheTtl());
        gateways = new AdapterGatewayFactory(servers, TestSecrets.credentialStore(servers, Map.of(
            "INUBIT_DEV_USERNAME", "jdoe", "INUBIT_DEV_PASSWORD", PASSWORD), scrubber), scrubber,
            Clock.systemUTC(), TestCliRunners.forHost(ManagementFixture.startCli(),
                Map.of("PATH", Platform.searchPath()),
                new CliResources("acme", PrivateFiles.forHost())),
            versions, PortSetRegistry.v81Default());
        VersionGate gate = gateWithoutClients(versions, gateways, CapabilityMatrix.production());
        TargetResolver targets = new TargetResolver(List.of(DEV1));
        PartnerService partners = new PartnerService(gateways, targets, new FanOut(),
            ResultLimiter.withDefaults(), cache, id -> server.inventory().owner(),
            id -> server.timeout(), id -> server.cliExportTimeout(), ResultJson::size,
            Terminology.DEFAULT, gate, SecretTiming.NONE, new PartnerAudit.Dependencies(record -> {
                throw new AssertionError("get_inventory_item writes no audit record");
            }, Clock.systemUTC(), "default", UUID::randomUUID));
        InventoryService inventory = new InventoryService(gateways, targets, new FanOut(),
            ResultLimiter.withDefaults(), cache, id -> server.inventory().owner(),
            id -> server.timeout(), id -> server.cliExportTimeout(), id -> server.cliTimeout(),
            CliRunner.KILL_GRACE.multipliedBy(2), ResultJson::size, Terminology.DEFAULT, gate,
            SecretTiming.NONE, partners,
            new ManagementService(gateways, cache, gate, id -> server.timeout(),
                Clock.systemUTC()));
        client = McpTestClient.start(List.of(new GetInventoryItemTool(inventory)), scrubber);
        client.initialize();
    }

    private JsonNode call(String module, boolean refresh) {
        return client.callTool("get_inventory_item", Map.of("target", DEV1.value(),
            "kind", "MODULE", "name", module, "refresh", refresh));
    }

    private static JsonNode management(JsonNode result) {
        return result.path("structuredContent").path("results").get(0).path("item")
            .path("management");
    }

    private static void stubNode(String diagramAndId, ResponseDefinitionBuilder answer) {
        wireMock.stubFor(get(urlPathEqualTo(NODE_BY_MODEL + diagramAndId)).willReturn(answer));
    }

    private static ResponseDefinitionBuilder xml(String body) {
        return aResponse().withStatus(200).withHeader("Content-Type", "application/xml")
            .withBody(body);
    }

    /**
     * A {@code 500} as HTML and as XML whose body is the node's password followed by {@code body}.
     * Every secret of that echo ends inside the raw excerpt window and, with the HTML tags
     * removed, inside what ToolError keeps of an excerpt, so only masking keeps it out; a fixture
     * that grows past that fails here instead of passing because the secret is cut off.
     */
    private static List<ResponseDefinitionBuilder> echoes(String body) {
        String echo = PASSWORD + " " + body;
        String text = HTML_TAG.matcher(echo).replaceAll(" ").replaceAll("\\s+", " ").strip();
        List<String> echoed = SECRETS.stream().filter(echo::contains).toList();
        assertThat(echoed).as("echoed secrets").contains(PASSWORD).hasSizeGreaterThan(1);
        for (String secret : echoed) {
            assertThat(echo.indexOf(secret) + secret.length()).as("raw end of " + secret)
                .isLessThanOrEqualTo(EXCERPT_WINDOW);
            assertThat(text.indexOf(secret) + secret.length()).as("text end of " + secret)
                .isLessThanOrEqualTo(ToolError.MAX_EXCERPT_LENGTH);
        }
        return List.of(
            aResponse().withStatus(500).withHeader("Content-Type", "text/html").withBody(echo),
            aResponse().withStatus(500).withHeader("Content-Type", "application/xml")
                .withBody(echo));
    }

    /**
     * {@code answer} for {@code diagramAndId}, then {@code get_inventory_item} (into
     * {@code results}) and the adapter's own read, whose error has a masked excerpt (into
     * {@code errors}).
     */
    private void failOnce(String diagramAndId, ResponseDefinitionBuilder answer,
        List<JsonNode> results, List<String> errors) {
        stubNode(diagramAndId, answer);
        JsonNode result = call("Demo-HTTP-Out-A", true);
        assertThat(result.path("isError").asBoolean()).as(result.toString()).isFalse();
        JsonNode management = management(result);
        if (diagramAndId.startsWith("SD-HTTP/")) {
            assertThat(management.path("complete").asBoolean(true)).isFalse();
            assertThat(management.path("firstNotRead").path("nodeId").asString())
                .isEqualTo(diagramAndId.substring("SD-HTTP/".length()));
        } else {
            assertThat(management.path("elements").get(0).has("comparisonUnavailable"))
                .as(management.toString()).isTrue();
        }
        results.add(result);
        String[] parts = diagramAndId.split("/");
        ToolError error = errorOf(() -> gateways.modelDetails(DEV1).module(parts[0], parts[1]));
        assertThat(error.excerpt()).as("excerpt of " + diagramAndId)
            .hasValueSatisfying(excerpt -> assertThat(excerpt).contains(SecretScrubber.MASK));
        errors.add(reported(error) + "\n" + error.excerpt().orElse(""));
    }

    private static ToolError errorOf(Supplier<?> call) {
        try {
            call.get();
        } catch (ToolErrorException e) {
            return e.error();
        }
        throw new AssertionError("expected a ToolErrorException");
    }

    /** What a tool error hands on from {@code error}: code and message, cause and next step. */
    private static String reported(ToolError error) {
        return String.join("\n", error.code() + ": " + error.message(), error.likelyCause(),
            error.nextStep());
    }

    // --- the checks ----------------------------------------------------------------------------

    /** No secret in the {@code results} (JSON and decoded text), the {@code errors} or the log. */
    private void assertNoSecret(List<JsonNode> results, List<String> errors) {
        String result = results.stream().map(each -> each.toString() + "\n" + texts(each))
            .collect(Collectors.joining("\n"));
        String error = String.join("\n", errors);
        String log = logText();
        for (String secret : SECRETS) {
            assertThat(result).as("result: " + secret).doesNotContain(secret);
            assertThat(error).as("error: " + secret).doesNotContain(secret);
            assertThat(log).as("log: " + secret).doesNotContain(secret);
        }
    }

    /**
     * The cached management index of {@code dev/node1} (scope {@code management:<owner>} of
     * {@link ManagementService}): no secret in any string of its object graph, and at least one
     * masked setting, so the settings were held.
     */
    private void assertCacheHoldsNoSecret() {
        Optional<InventoryCache.Snapshot<ManagementIndex>> snapshot = cache.peek(managementKey());
        assertThat(snapshot).as("cached management index").isPresent();
        List<String> held = new ArrayList<>();
        maskedInCache.set(0);
        walk(snapshot.get().value(), held, new IdentityHashMap<>());
        assertThat(maskedInCache.get()).as("masked settings in the cache").isPositive();
        String text = String.join("\n", held);
        for (String secret : SECRETS) {
            assertThat(text).as("cache: " + secret).doesNotContain(secret);
        }
    }

    private static InventoryCache.Key managementKey() {
        return new InventoryCache.Key(DEV1, InventoryKind.DIAGRAM, "management:" + OWNER);
    }

    /** Every string of {@code value}'s object graph. */
    private void walk(Object value, List<String> held, IdentityHashMap<Object, Boolean> seen) {
        if (value == null || seen.put(value, Boolean.TRUE) != null) {
            return;
        }
        if (value instanceof ModuleDetail.Property property && property.masked()) {
            maskedInCache.incrementAndGet();
        }
        if (value instanceof String text) {
            held.add(text);
        } else if (value instanceof Enum<?> constant) {
            held.add(constant.name());
        } else if (value instanceof Optional<?> optional) {
            optional.ifPresent(inner -> walk(inner, held, seen));
        } else if (value instanceof Collection<?> collection) {
            collection.forEach(inner -> walk(inner, held, seen));
        } else if (value instanceof Map<?, ?> map) {
            map.forEach((key, inner) -> {
                walk(key, held, seen);
                walk(inner, held, seen);
            });
        } else if (value.getClass().getName().startsWith("de.dadecker.")) {
            for (Class<?> type = value.getClass(); type != null; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers())) {
                        field.setAccessible(true);
                        try {
                            walk(field.get(value), held, seen);
                        } catch (IllegalAccessException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                }
            }
        } else {
            held.add(String.valueOf(value));
        }
    }

    /** Every text value and property name of {@code node}, decoded. */
    private static String texts(JsonNode node) {
        StringBuilder text = new StringBuilder();
        collect(node, text);
        return text.toString();
    }

    private static void collect(JsonNode node, StringBuilder text) {
        if (node.isString()) {
            text.append(node.asString()).append('\n');
        }
        node.forEach(inner -> collect(inner, text));
        node.propertyNames().forEach(name -> text.append(name).append('\n'));
    }

    private String logText() {
        StringBuilder text = new StringBuilder();
        for (ILoggingEvent event : List.copyOf(logs.list)) {
            text.append(event.getFormattedMessage()).append('\n');
            if (event.getThrowableProxy() != null) {
                text.append(ThrowableProxyUtil.asString(event.getThrowableProxy())).append('\n');
            }
        }
        return text.toString();
    }
}
