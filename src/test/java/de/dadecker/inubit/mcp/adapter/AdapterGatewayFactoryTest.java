package de.dadecker.inubit.mcp.adapter;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import de.dadecker.inubit.mcp.adapter.cli.CliClientProbe;
import de.dadecker.inubit.mcp.adapter.cli.CliConcurrencyLimiter;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.CliSystem;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ProcessContainment;
import de.dadecker.inubit.mcp.adapter.cli.ProcessRun;
import de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.helper.HelperInstallation;
import de.dadecker.inubit.mcp.adapter.cli.v61.V61PortSet;
import de.dadecker.inubit.mcp.adapter.cli.v61.V61QueryRules;
import de.dadecker.inubit.mcp.adapter.cli.v74.V74PortSet;
import de.dadecker.inubit.mcp.adapter.cli.v74.V74Profile;
import de.dadecker.inubit.mcp.adapter.rest.RestFixtures;
import de.dadecker.inubit.mcp.adapter.rest.TestCertificates;
import de.dadecker.inubit.mcp.adapter.rest.v81.V81QueryRules;
import de.dadecker.inubit.mcp.application.NodeVersions;
import de.dadecker.inubit.mcp.config.CredentialNames;
import de.dadecker.inubit.mcp.config.CredentialStore;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.FailureKind;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.ParameterNames;
import de.dadecker.inubit.mcp.config.SecretPlan;
import de.dadecker.inubit.mcp.config.SecretSourceConfig;
import de.dadecker.inubit.mcp.config.StoreLocation;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.CredentialState;
import de.dadecker.inubit.mcp.domain.model.EntryPart;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.LogQuery;
import de.dadecker.inubit.mcp.domain.model.LogType;
import de.dadecker.inubit.mcp.domain.model.NodeAccess;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ProcessQuery;
import de.dadecker.inubit.mcp.domain.model.QueueEntryRef;
import de.dadecker.inubit.mcp.domain.model.ServerLogKind;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.UnavailablePart;
import de.dadecker.inubit.mcp.domain.model.VersionRange;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.node.IoMessageRef;
import de.dadecker.inubit.mcp.domain.model.node.LoggerName;
import de.dadecker.inubit.mcp.domain.model.node.NodeConfigName;
import de.dadecker.inubit.mcp.domain.model.node.TemporaryLevel;
import de.dadecker.inubit.mcp.domain.port.ArtifactPort;
import de.dadecker.inubit.mcp.domain.port.ClusterNodePort;
import de.dadecker.inubit.mcp.domain.port.Gateway;
import de.dadecker.inubit.mcp.domain.port.ImportPort;
import de.dadecker.inubit.mcp.domain.port.InventoryPort;
import de.dadecker.inubit.mcp.domain.port.IoLogPort;
import de.dadecker.inubit.mcp.domain.port.LogLevelPort;
import de.dadecker.inubit.mcp.domain.port.LogPort;
import de.dadecker.inubit.mcp.domain.port.ModelDetailPort;
import de.dadecker.inubit.mcp.domain.port.MonitoringPort;
import de.dadecker.inubit.mcp.domain.port.NodeConfigPort;
import de.dadecker.inubit.mcp.domain.port.PartnerManagementPort;
import de.dadecker.inubit.mcp.domain.port.ProcessControlPort;
import de.dadecker.inubit.mcp.domain.port.ProcessQueryPort;
import de.dadecker.inubit.mcp.domain.port.QueueEntryContentPort;
import de.dadecker.inubit.mcp.domain.port.RuntimeTransferPort;
import de.dadecker.inubit.mcp.domain.port.ServerLogPort;
import de.dadecker.inubit.mcp.domain.port.ServerOperationPort;
import de.dadecker.inubit.mcp.domain.port.ServerSettingsPort;
import de.dadecker.inubit.mcp.domain.port.TagAdministrationPort;
import de.dadecker.inubit.mcp.domain.port.TagPort;
import de.dadecker.inubit.mcp.domain.port.UserDirectoryPort;
import de.dadecker.inubit.mcp.domain.port.VersionObserver;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.FakeCredentialStore;
import de.dadecker.inubit.mcp.testing.FakeParameterStore;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.RecordingVersionObserver;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.TestCliRunners.FixedSystem;
import de.dadecker.inubit.mcp.testing.TestPermits;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T029: adapter selection per server and version line (FR-029, Constitution V). {@code AUTO} is
 * resolved lazily, once per server, from {@code /system/info} (recorded 8.1.17 fixture).
 */
@Timeout(60)
class AdapterGatewayFactoryTest {

    private static final String SYSTEM_INFO = "/ibis/rest/system/info";
    private static final String HEALTHCHECK = "/ibis/rest/healthcheck";
    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final NodeId ENT2 = NodeId.parse("dev/node2");
    private static WireMockServer wireMock;

    private final SecretScrubber scrubber = new SecretScrubber();

    @BeforeAll
    static void start() {
        wireMock = TestCertificates.httpsWireMock(TestCertificates.get().localhostKeyStore());
    }

    @AfterAll
    static void stop() {
        wireMock.stop();
    }

    @BeforeEach
    void reset() {
        wireMock.resetAll();
    }

    private static String fixture(String name) {
        try (InputStream in = AdapterGatewayFactoryTest.class.getResourceAsStream(
            "/fixtures/v8_1/rest/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String systemInfoWithVersion(String version) {
        return fixture("system_info.xml").replace("value=\"8.1.17\"", "value=\"" + version + "\"");
    }

    private static void systemInfo(int status, String body) {
        wireMock.stubFor(get(urlPathEqualTo(SYSTEM_INFO)).willReturn(aResponse()
            .withStatus(status).withHeader("Content-Type", "application/xml;charset=UTF-8")
            .withBody(body)));
    }

    private static EffectiveNodeConfig server(NodeId id, VersionSetting line) {
        return TestNodeConfig.node().id(id.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort())
            .trustStore(TestCertificates.get().trustStore()).versionLine(line).build();
    }

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-01T08:00:00Z"));
    private final RecordingVersionObserver versions = new RecordingVersionObserver();

    private AdapterGatewayFactory factory(EffectiveNodeConfig... servers) {
        return factory(PortSetRegistry.v81Default(), versions, servers);
    }

    private AdapterGatewayFactory factory(PortSetRegistry portSets, VersionObserver observer,
        EffectiveNodeConfig... servers) {
        List<NodeId> ids = new ArrayList<>();
        for (EffectiveNodeConfig server : servers) {
            ids.add(server.id());
        }
        return new AdapterGatewayFactory(List.of(servers), TestSecrets.credentialStore(
            List.of(servers), Map.of("INUBIT_DEV_USERNAME", "jdoe", "INUBIT_DEV_PASSWORD",
                "gateway-test-pw"), scrubber),
            scrubber, clock,
            TestCliRunners.forHost(new SystemProcessLauncher(), Map.of(),
                new CliResources("acme", PrivateFiles.forHost())),
            observer, portSets);
    }

    private static int systemInfoCalls() {
        return wireMock.findAll(getRequestedFor(urlPathEqualTo(SYSTEM_INFO))).size();
    }

    @Test
    void configuredV81SelectsTheV81AdaptersWithoutCallingTheServer() {
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            Gateway gateway = factory.forServer(DEV);

            assertThat(gateway.node()).isEqualTo(DEV);
            assertThat(gateway.adapterLine()).isEqualTo(Gateway.AdapterLine.V8_1);
            assertThat(gateway.detectedVersion()).isEmpty();
            assertThat(gateway.warnings()).isEmpty();
            assertThat(systemInfoCalls()).isZero();
        }
    }

    @Test
    void autoIsDetectedLazilyOnceAndCachedPerServer() {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO),
            server(ENT2, VersionSetting.AUTO))) {
            assertThat(systemInfoCalls()).as("nothing is called at construction").isZero();

            Gateway first = factory.forServer(DEV);
            Gateway second = factory.forServer(DEV);

            assertThat(second).isSameAs(first);
            assertThat(first.adapterLine()).isEqualTo(Gateway.AdapterLine.V8_1);
            assertThat(first.detectedVersion()).contains("8.1.17");
            assertThat(first.warnings()).isEmpty();
            assertThat(systemInfoCalls()).isEqualTo(1);

            factory.forServer(ENT2);
            factory.forServer(ENT2);
            assertThat(systemInfoCalls()).as("one detection per server").isEqualTo(2);
        }
        wireMock.verify(getRequestedFor(urlPathEqualTo(SYSTEM_INFO))
            .withHeader("Authorization", matching("Basic .+")));
    }

    @Test
    void concurrentCallsDetectOnlyOnce() throws Exception {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO));
            ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Callable<Gateway>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                calls.add(() -> factory.forServer(DEV));
            }
            List<Gateway> gateways = new ArrayList<>();
            for (Future<Gateway> future : executor.invokeAll(calls)) {
                gateways.add(future.get());
            }

            assertThat(gateways).allSatisfy(g -> assertThat(g).isSameAs(gateways.get(0)));
            assertThat(systemInfoCalls()).isEqualTo(1);
        }
    }

    @Test
    void configuredV9xUsesTheV81AdaptersWithoutAVersionWarning() {
        // feature 009 (T013): version warnings come from the version gate, not the gateway
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V9_X))) {
            Gateway gateway = factory.forServer(DEV);

            assertThat(gateway.adapterLine()).isEqualTo(Gateway.AdapterLine.V8_1);
            assertThat(gateway.warnings()).isEmpty();
            assertThat(systemInfoCalls()).isZero();
        }
    }

    /** Feature 009 T005: until the version gate exists, a pin behaves like its line. */
    @Test
    void aPinnedVersionBehavesLikeItsLineWithoutCallingTheServer() {
        VersionSetting pinned81 = VersionSetting.parse("8.1.17").orElseThrow();
        VersionSetting pinned90 = VersionSetting.parse("9.0.7-HF1").orElseThrow();
        try (AdapterGatewayFactory factory = factory(server(DEV, pinned81),
            server(ENT2, pinned90))) {
            Gateway on81 = factory.forServer(DEV);
            Gateway on90 = factory.forServer(ENT2);

            assertThat(on81.adapterLine()).isEqualTo(Gateway.AdapterLine.V8_1);
            assertThat(on81.detectedVersion()).isEmpty();
            assertThat(on81.warnings()).isEmpty();
            assertThat(on90.adapterLine()).isEqualTo(Gateway.AdapterLine.V8_1);
            assertThat(on90.warnings()).as("no version warning (T013)").isEmpty();
            assertThat(systemInfoCalls()).isZero();
        }
    }

    @Test
    void detected9xUsesTheV81AdaptersAndReportsTheVersionWithoutAWarning() {
        systemInfo(200, systemInfoWithVersion("9.0.2"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            Gateway gateway = factory.forServer(DEV);

            assertThat(gateway.adapterLine()).isEqualTo(Gateway.AdapterLine.V8_1);
            assertThat(gateway.detectedVersion()).contains("9.0.2");
            assertThat(gateway.warnings()).as("no version warning (T013)").isEmpty();
            assertThat(versions.events()).containsExactly("detected dev/node1 9.0.2");
        }
    }

    @Test
    void detectionFailureFallsBackToV81CachedForSixtySecondsThenRetried() {
        systemInfo(401, "<html><body>HTTP Status 401</body></html>");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            Gateway fallback = factory.forServer(DEV);

            assertThat(fallback.adapterLine()).isEqualTo(Gateway.AdapterLine.V8_1);
            assertThat(fallback.detectedVersion()).isEmpty();
            assertThat(fallback.warnings()).as("no \"assuming 8.1\" warning (T013)").isEmpty();
            assertThat(versions.events()).containsExactly("detectionFailed dev/node1 AUTH_FAILED");

            systemInfo(200, fixture("system_info.xml"));
            clock.advance(AdapterGatewayFactory.FAILED_DETECTION_TTL.minusSeconds(1));
            assertThat(factory.forServer(DEV)).as("cached within the window").isSameAs(fallback);
            assertThat(systemInfoCalls()).isEqualTo(1);

            clock.advance(Duration.ofSeconds(1));
            Gateway detected = factory.forServer(DEV);
            assertThat(detected.detectedVersion()).contains("8.1.17");
            assertThat(detected.warnings()).isEmpty();
            clock.advance(Duration.ofHours(1));
            assertThat(factory.forServer(DEV)).as("a detected version is kept").isSameAs(detected);
            assertThat(systemInfoCalls()).isEqualTo(2);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403})
    void rejectedCredentialsAreNotRetriedWithinTheWindow(int status) {
        // every retry would be another failed login and could lock the account (Phase 2c R1)
        systemInfo(status, "<html><body>HTTP Status " + status + "</body></html>");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            Gateway fallback = factory.forServer(DEV);
            for (int i = 0; i < 5; i++) {
                clock.advance(Duration.ofSeconds(10));
                assertThat(factory.forServer(DEV)).isSameAs(fallback);
            }

            assertThat(systemInfoCalls()).isEqualTo(1);
            assertThat(versions.events()).containsExactly("detectionFailed dev/node1 "
                + (status == 401 ? "AUTH_FAILED" : "FORBIDDEN"));
        }
    }

    /** Feature 012 T011 (FR-003): both detection paths report a 404 as a missing endpoint. */
    @Test
    void aDetectionAnswered404IsReportedWithTheEndpointMissing() {
        systemInfo(404, "<html>Not Found</html>");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            assertThat(factory.forServer(DEV).adapterLine()).isEqualTo(Gateway.AdapterLine.V8_1);
            assertThat(codeOf(() -> factory.detect(DEV)))
                .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);

            assertThat(versions.events()).containsExactly(
                "detectionFailed dev/node1 UNEXPECTED_RESPONSE endpointMissing",
                "detectionFailed dev/node1 UNEXPECTED_RESPONSE endpointMissing");
        }
    }

    /**
     * Feature 012 T011 (FR-003): the health call's {@code /system/info} reports a 404 as a
     * missing endpoint too, so get_health after the detection keeps the flag.
     */
    @Test
    void aSystemInfoOfTheMonitoringAnswered404IsReportedWithTheEndpointMissing() {
        systemInfo(404, "<html>Not Found</html>");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            assertThat(codeOf(() -> factory.detect(DEV)))
                .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            clock.advance(AdapterGatewayFactory.FAILED_DETECTION_TTL);

            assertThatThrownBy(factory.monitoring(DEV)::systemInfo)
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
                    assertThat(e.error().message()).isEqualTo("INUBIT endpoint not found for GET"
                        + " /ibis/rest/system/info (HTTP 404); the node may run another INUBIT"
                        + " version");
                });

            // the stale report of an endpoint 404 (feature 009 D-10) keeps the failure
            assertThat(versions.events()).containsExactly(
                "detectionFailed dev/node1 UNEXPECTED_RESPONSE endpointMissing",
                "detectionFailed dev/node1 UNEXPECTED_RESPONSE endpointMissing",
                "stale dev/node1");
        }
    }

    @Test
    void anUnreachableServerIsAlsoNotProbedAgainWithinTheWindow() {
        wireMock.stubFor(get(urlPathEqualTo(SYSTEM_INFO)).willReturn(aResponse()
            .withFault(Fault.CONNECTION_RESET_BY_PEER)));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            Gateway fallback = factory.forServer(DEV);
            int callsOfTheDetection = systemInfoCalls(); // the JDK client may retry a reset GET
            clock.advance(Duration.ofSeconds(30));

            assertThat(factory.forServer(DEV)).isSameAs(fallback);
            assertThat(versions.events()).containsExactly("detectionFailed dev/node1 UNREACHABLE");
            assertThat(systemInfoCalls()).isEqualTo(callsOfTheDetection);
        }
    }

    // --- monitoring without detection (Phase 3 review H1) ------------------------------------

    private static int authenticatedCalls() {
        return wireMock.findAll(com.github.tomakehurst.wiremock.client.WireMock
            .anyRequestedFor(com.github.tomakehurst.wiremock.client.WireMock.anyUrl())
            .withHeader("Authorization", matching("Basic .+"))).size();
    }

    @Test
    void monitoringIsAvailableWithoutVersionDetection() {
        wireMock.stubFor(get(urlEqualTo(HEALTHCHECK)).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json")
            .withBody(fixture("healthcheck.json"))));
        systemInfo(200, fixture("system_info.xml"));
        wireMock.stubFor(get(urlPathEqualTo(SYSTEM_INFO)).willReturn(aResponse()
            .withFixedDelay(5000).withBody(fixture("system_info.xml"))));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            long start = System.nanoTime();
            assertThat(factory.monitoring(DEV).healthcheck().status().name()).isEqualTo("OK");

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(
                Duration.ofSeconds(2));
            assertThat(systemInfoCalls()).isZero();
            assertThat(factory.knownGateway(DEV)).as("AUTO is not detected yet").isEmpty();
        }
    }

    @Test
    void processAndLogPortsAreAvailableWithoutVersionDetection() {
        // US2 uses the same non-blocking rule as the monitoring (Phase 3 review H1)
        wireMock.stubFor(get(urlPathEqualTo(SYSTEM_INFO)).willReturn(aResponse()
            .withFixedDelay(5000).withBody(fixture("system_info.xml"))));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            long start = System.nanoTime();
            ProcessQueryPort processes = factory.processes(DEV);
            LogPort logs = factory.logs(DEV);

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(
                Duration.ofSeconds(1));
            assertThat(systemInfoCalls()).isZero();
            assertThat(processes).isSameAs(factory.processes(DEV));
            assertThat(logs).isSameAs(factory.logs(DEV));
            assertThat(factory.knownGateway(DEV)).as("AUTO is not detected yet").isEmpty();
        }
    }

    @Test
    void theGatewayHandsOutTheSameUs2Ports() {
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            Gateway gateway = factory.forServer(DEV);

            assertThat(gateway.processes()).isSameAs(factory.processes(DEV));
            assertThat(gateway.logs()).isSameAs(factory.logs(DEV));
            assertThat(wireMock.getAllServeEvents()).isEmpty();
        }
    }

    @Test
    void theInventoryPortIsAvailableWithoutVersionDetection() {
        // US3 uses the same non-blocking rule (design note 2 of the US3 handoff)
        wireMock.stubFor(get(urlPathEqualTo(SYSTEM_INFO)).willReturn(aResponse()
            .withFixedDelay(5000).withBody(fixture("system_info.xml"))));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            long start = System.nanoTime();
            InventoryPort inventory = factory.inventory(DEV);

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(
                Duration.ofSeconds(1));
            assertThat(inventory).isNotNull().isSameAs(factory.inventory(DEV));
            assertThat(systemInfoCalls()).isZero();
            assertThat(factory.knownGateway(DEV)).as("AUTO is not detected yet").isEmpty();
        }
    }

    @Test
    void theV81GatewayProvidesTheArtifactPort() throws NoSuchMethodException {
        // T020: the 8.1 gateway overrides the CLI_UNAVAILABLE default of Gateway.artifacts()
        assertThat(V81Gateway.class.getDeclaredMethod("artifacts").getDeclaringClass())
            .isEqualTo(V81Gateway.class);
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            assertThat(factory.forServer(DEV).artifacts()).isNotNull()
                .isSameAs(factory.artifacts(DEV));
            assertThat(wireMock.getAllServeEvents()).isEmpty();
        }
    }

    @Test
    void theV81GatewayProvidesTheImportAndTagPorts() throws NoSuchMethodException {
        // feature 004 (T014): the 8.1 gateway overrides the CLI_UNAVAILABLE defaults
        assertThat(V81Gateway.class.getDeclaredMethod("imports").getDeclaringClass())
            .isEqualTo(V81Gateway.class);
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            // feature 009 T007: the 8.1 adapters behind the stale-reporting decorators
            assertThat(factory.forServer(DEV).imports()).isNotNull()
                .isSameAs(factory.imports(DEV))
                .isInstanceOf(StaleReportingPorts.Imports.class);
            // T021
            assertThat(factory.forServer(DEV).tags()).isNotNull()
                .isSameAs(factory.tags(DEV))
                .isInstanceOf(StaleReportingPorts.Tags.class);
            assertThat(wireMock.getAllServeEvents()).isEmpty();
        }
    }

    @Test
    void theV81GatewayProvidesThePartnerManagementPort() throws NoSuchMethodException {
        // feature 018 (T013, research D-4): the 8.1 gateway overrides the UNSUPPORTED_VERSION
        // default of Gateway.partners(), behind the stale-reporting decorator
        assertThat(V81Gateway.class.getDeclaredMethod("partners").getDeclaringClass())
            .isEqualTo(V81Gateway.class);
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            assertThat(factory.forServer(DEV).partners()).isNotNull()
                .isSameAs(factory.partners(DEV))
                .isInstanceOf(StaleReportingPorts.Partners.class);
            assertThat(wireMock.getAllServeEvents()).isEmpty();
        }
    }

    @Test
    void withoutAConfiguredServerLogAdapterADownloadFailsWithCliUnavailable()
        throws NoSuchMethodException {
        // feature 021 T011 (research D-19): the 8.1 gateway hands out the port set's server-log
        // port behind the stale-reporting decorator; the 8.1 port set without helper host has
        // no server-log adapter (T026 wires it into the one with)
        assertThat(V81Gateway.class.getDeclaredMethod("serverLogs").getDeclaringClass())
            .isEqualTo(V81Gateway.class);
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            ServerLogPort port = factory.serverLogs(DEV);
            assertThat(port).isInstanceOf(StaleReportingPorts.ServerLogs.class)
                .isSameAs(factory.forServer(DEV).serverLogs());

            assertThat(codeOf(() -> port.download(ServerLogKind.TRACE,
                InubitVersion.parse("8.1.17").orElseThrow(), System.nanoTime())))
                .isEqualTo(ErrorCode.CLI_UNAVAILABLE);
            assertThat(wireMock.getAllServeEvents()).isEmpty();
        }
        assertThat(versions.events()).as("no stale mark").isEmpty();
    }

    /** One call of every method of the node-tool ports of feature 024 on {@code version}. */
    private static List<ThrowingCallable> nodeToolCalls(ClusterNodePort clusterNodes,
        IoLogPort ioLog, NodeConfigPort nodeConfig, LogLevelPort logLevel,
        InubitVersion version) {
        long deadline = System.nanoTime();
        Duration timeout = Duration.ofSeconds(30);
        return List.of(
            () -> clusterNodes.nodes(Optional.empty(), version, deadline),
            () -> ioLog.list("4711", "Workflow-0001", version, deadline),
            () -> ioLog.read("4711", "Workflow-0001",
                IoMessageRef.of("4711@@@Orders(acme)(Module-0003)@@@Input.1"), version, deadline),
            () -> nodeConfig.values(List.of(NodeConfigName.CLUSTER_NAME), version, deadline),
            () -> logLevel.answeringNode(version, deadline),
            () -> logLevel.raise(TemporaryLevel.DEBUG,
                new LoggerName("com.inubit.ibis.acme.Orders"), version, timeout),
            () -> logLevel.resetAll(version, timeout));
    }

    @Test
    void withoutNodeToolAdaptersThe81PortSetFailsWithCliUnavailable()
        throws NoSuchMethodException {
        // feature 024 T015 (research D-24): the 8.1 gateway hands out the port set's node-tool
        // ports behind the stale-reporting decorators; the 8.1 port set has no node-tool
        // adapter yet, so the PortSet compatibility constructor fills in CLI_UNAVAILABLE
        for (String accessor : List.of("clusterNodes", "ioLog", "nodeConfig", "logLevel")) {
            assertThat(V81Gateway.class.getDeclaredMethod(accessor).getDeclaringClass())
                .as(accessor).isEqualTo(V81Gateway.class);
        }
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            Gateway gateway = factory.forServer(DEV);
            assertThat(factory.clusterNodes(DEV))
                .isInstanceOf(StaleReportingPorts.ClusterNodeList.class)
                .isSameAs(gateway.clusterNodes());
            assertThat(factory.ioLog(DEV)).isInstanceOf(StaleReportingPorts.IoLog.class)
                .isSameAs(gateway.ioLog());
            assertThat(factory.nodeConfig(DEV)).isInstanceOf(StaleReportingPorts.NodeConfig.class)
                .isSameAs(gateway.nodeConfig());
            assertThat(factory.logLevel(DEV)).isInstanceOf(StaleReportingPorts.LogLevel.class)
                .isSameAs(gateway.logLevel());

            for (ThrowingCallable call : nodeToolCalls(factory.clusterNodes(DEV),
                factory.ioLog(DEV), factory.nodeConfig(DEV), factory.logLevel(DEV),
                InubitVersion.parse("8.1.17").orElseThrow())) {
                assertThat(catchThrowable(call)).isInstanceOfSatisfying(ToolErrorException.class,
                    e -> assertThat(e.error().code()).isEqualTo(ErrorCode.CLI_UNAVAILABLE));
            }
            assertThat(wireMock.getAllServeEvents()).isEmpty();
        }
        assertThat(versions.events()).as("no stale mark").isEmpty();
    }

    @Test
    void the81And90PortSetsReadTheServerSettings(@TempDir Path root) throws IOException {
        // feature 022 T020: the settings adapter of the 8.1 port set, which 9.0 reuses, with and
        // without helper host, behind the stale-reporting decorator: the REST parts on the
        // node's client, the StartCLI parts on the node's StartCLI runner
        wireMock.stubFor(get(urlPathEqualTo("/ibis/rest/license"))
            .willReturn(RestFixtures.response("admin-license", "xml")));
        EffectiveNodeConfig on81 = server(DEV, VersionSetting.parse("8.1.17").orElseThrow());
        EffectiveNodeConfig on90 = server(ENT2, VersionSetting.parse("9.0.7").orElseThrow());
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost())) {
            for (PortSetRegistry portSets : List.of(PortSetRegistry.v81Default().withV90(),
                queueEntryPorts(Files.createDirectories(root.resolve("tmp")), resources))) {
                try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(on81, on90),
                    on81, on90)) {
                    for (NodeId node : List.of(DEV, ENT2)) {
                        ServerSettingsPort port = factory.serverSettings(node);
                        assertThat(port).isInstanceOf(StaleReportingPorts.ServerSettings.class)
                            .isSameAs(factory.forServer(node).serverSettings());

                        assertThat(port.license().expiryDate())
                            .contains(LocalDate.of(2046, 10, 8));
                        assertThat(codeOf(() ->
                            port.cliSettings(Set.of(UnavailablePart.THREADS))))
                            .as("no StartCLI client configured")
                            .isEqualTo(ErrorCode.CLI_UNAVAILABLE);
                    }
                }
            }
        }
        wireMock.verify(4, getRequestedFor(urlPathEqualTo("/ibis/rest/license")));
        assertThat(wireMock.getAllServeEvents()).hasSize(4);
    }

    @Test
    void the81And90PortSetsReadTheUsers(@TempDir Path root) throws IOException {
        // feature 022 T033: the user adapter of the 8.1 port set, which 9.0 reuses, with and
        // without helper host, behind the stale-reporting decorator: the login list on the
        // node's client, the StartCLI reads on the node's StartCLI runner
        wireMock.stubFor(get(urlPathEqualTo("/ibis/rest/user/users"))
            .willReturn(RestFixtures.response("admin-users", "xml")));
        EffectiveNodeConfig on81 = server(DEV, VersionSetting.parse("8.1.17").orElseThrow());
        EffectiveNodeConfig on90 = server(ENT2, VersionSetting.parse("9.0.7").orElseThrow());
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost())) {
            for (PortSetRegistry portSets : List.of(PortSetRegistry.v81Default().withV90(),
                queueEntryPorts(Files.createDirectories(root.resolve("tmp")), resources))) {
                try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(on81, on90),
                    on81, on90)) {
                    for (NodeId node : List.of(DEV, ENT2)) {
                        UserDirectoryPort port = factory.userDirectory(node);
                        assertThat(port).isInstanceOf(StaleReportingPorts.UserDirectory.class)
                            .isSameAs(factory.forServer(node).userDirectory());

                        assertThat(port.listUsers()).hasSize(58);
                        for (Runnable call : List.<Runnable>of(
                            () -> port.readUsers(List.of("jdoe")), port::loggedIn)) {
                            assertThat(codeOf(call)).as("no StartCLI client configured")
                                .isEqualTo(ErrorCode.CLI_UNAVAILABLE);
                        }
                    }
                }
            }
        }
        wireMock.verify(4, getRequestedFor(urlPathEqualTo("/ibis/rest/user/users")));
        assertThat(wireMock.getAllServeEvents()).hasSize(4);
    }

    @Test
    void the81And90PortSetsReadTheModelDetails(@TempDir Path root) throws IOException {
        // feature 022 T042: the model detail adapter of the 8.1 port set, which 9.0 reuses, with
        // and without helper host, behind the stale-reporting decorator: the module on the
        // node's client, the library list on the node's StartCLI runner
        String module = "/ibis/rest/model/nodeByModel/Workflow-0301/100";
        wireMock.stubFor(get(urlPathEqualTo(module))
            .willReturn(RestFixtures.response("admin-model-node-by-model", "xml")));
        EffectiveNodeConfig on81 = server(DEV, VersionSetting.parse("8.1.17").orElseThrow());
        EffectiveNodeConfig on90 = server(ENT2, VersionSetting.parse("9.0.7").orElseThrow());
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost())) {
            for (PortSetRegistry portSets : List.of(PortSetRegistry.v81Default().withV90(),
                queueEntryPorts(Files.createDirectories(root.resolve("tmp")), resources))) {
                try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(on81, on90),
                    on81, on90)) {
                    for (NodeId node : List.of(DEV, ENT2)) {
                        ModelDetailPort port = factory.modelDetails(node);
                        assertThat(port).isInstanceOf(StaleReportingPorts.ModelDetails.class)
                            .isSameAs(factory.forServer(node).modelDetails());

                        assertThat(port.module("Workflow-0301", "100").name())
                            .isEqualTo("Demo-DB-Probe");
                        assertThat(codeOf(() -> port.libraries("driver")))
                            .as("no StartCLI client configured")
                            .isEqualTo(ErrorCode.CLI_UNAVAILABLE);
                    }
                }
            }
        }
        wireMock.verify(4, getRequestedFor(urlPathEqualTo(module)));
        assertThat(wireMock.getAllServeEvents()).hasSize(4);
    }

    @Test
    void the81And90PortSetsOperateTheServer(@TempDir Path root) throws IOException {
        // feature 022 T058: the server operation adapter of the 8.1 port set, which 9.0 reuses,
        // with and without helper host, behind the stale-reporting decorator: the set of
        // processes in ERROR on the node's client, the StartCLI forms on the node's StartCLI runner
        queueLog(200, """
            {"queueLog":{"total":1,"success":true,"count":1,"row":[{"owner":"OWNERS",
            "moduleName":"M","workflowName":"W","globalPId":110219899,
            "startTime":1790861373734,"workflowId":110219899,
            "status":{"level":0,"content":"Error"}}]}}""");
        EffectiveNodeConfig on81 = server(DEV, VersionSetting.parse("8.1.17").orElseThrow());
        EffectiveNodeConfig on90 = server(ENT2, VersionSetting.parse("9.0.7").orElseThrow());
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost())) {
            for (PortSetRegistry portSets : List.of(PortSetRegistry.v81Default().withV90(),
                queueEntryPorts(Files.createDirectories(root.resolve("tmp")), resources))) {
                try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(on81, on90),
                    on81, on90)) {
                    for (NodeId node : List.of(DEV, ENT2)) {
                        ServerOperationPort port = factory.serverOperation(node);
                        assertThat(port).isInstanceOf(StaleReportingPorts.ServerOperation.class)
                            .isSameAs(factory.forServer(node).serverOperation());

                        assertThat(port.errorProcesses(Instant.parse("2026-10-01T08:00:00Z"))
                            .ids()).containsExactly("110219899");
                        assertThat(codeOf(port::maintenanceState))
                            .as("no StartCLI client configured")
                            .isEqualTo(ErrorCode.CLI_UNAVAILABLE);
                    }
                }
            }
        }
        wireMock.verify(4, postRequestedFor(urlPathEqualTo("/ibis/rest/log/queueLog")));
        assertThat(wireMock.getAllServeEvents()).hasSize(4);
    }

    @Test
    void the81And90PortSetsTransferRuntimeData(@TempDir Path root) throws IOException {
        // feature 022 T071: the run-time transfer adapter of the 8.1 port set, which 9.0
        // reuses, with and without helper host, behind the stale-reporting decorator
        EffectiveNodeConfig on81 = server(DEV, VersionSetting.parse("8.1.17").orElseThrow());
        EffectiveNodeConfig on90 = server(ENT2, VersionSetting.parse("9.0.7").orElseThrow());
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost())) {
            for (PortSetRegistry portSets : List.of(PortSetRegistry.v81Default().withV90(),
                queueEntryPorts(Files.createDirectories(root.resolve("tmp")), resources))) {
                try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(on81, on90),
                    on81, on90)) {
                    for (NodeId node : List.of(DEV, ENT2)) {
                        RuntimeTransferPort port = factory.runtimeTransfer(node);
                        assertThat(port)
                            .isInstanceOf(StaleReportingPorts.RuntimeTransfer.class)
                            .isSameAs(factory.forServer(node).runtimeTransfer());

                        assertThat(codeOf(() -> port.listBlocked(
                            "11111111-2222-4333-8444-555555555501")))
                            .as("no StartCLI client configured")
                            .isEqualTo(ErrorCode.CLI_UNAVAILABLE);
                    }
                }
            }
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void the81And90PortSetsAdministerTags(@TempDir Path root) throws IOException {
        // feature 022 T063: the tag administration adapter of the 8.1 port set, which 9.0
        // reuses, with and without helper host, behind the stale-reporting decorator; every
        // form runs on the node's StartCLI runner
        EffectiveNodeConfig on81 = server(DEV, VersionSetting.parse("8.1.17").orElseThrow());
        EffectiveNodeConfig on90 = server(ENT2, VersionSetting.parse("9.0.7").orElseThrow());
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost())) {
            for (PortSetRegistry portSets : List.of(PortSetRegistry.v81Default().withV90(),
                queueEntryPorts(Files.createDirectories(root.resolve("tmp")), resources))) {
                try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(on81, on90),
                    on81, on90)) {
                    for (NodeId node : List.of(DEV, ENT2)) {
                        TagAdministrationPort port = factory.tagAdministration(node);
                        assertThat(port)
                            .isInstanceOf(StaleReportingPorts.TagAdministration.class)
                            .isSameAs(factory.forServer(node).tagAdministration());

                        assertThat(codeOf(() -> port.activeTag("jdoe")))
                            .as("no StartCLI client configured")
                            .isEqualTo(ErrorCode.CLI_UNAVAILABLE);
                    }
                }
            }
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void theGatewayHandsOutTheSameInventoryPort() {
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            assertThat(factory.forServer(DEV).inventory()).isNotNull()
                .isSameAs(factory.inventory(DEV));
            assertThat(wireMock.getAllServeEvents()).isEmpty();
        }
    }

    /** Feature 013 T013: the node's classifier names the client script of the runner's platform. */
    @Test
    void theStartCliNextStepsOfAWindowsRunnerNameTheBatchFile(@TempDir Path cliHome)
        throws IOException {
        Files.writeString(Files.createDirectories(cliHome.resolve("bin")).resolve("startcli.bat"),
            "@echo off\r\n");
        EffectiveNodeConfig config = TestNodeConfig.node().id(DEV.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort()).cliHome(cliHome)
            .cliJavaHome(Path.of("/opt/jdk-17")).build();
        FakeProcessLauncher launcher = FakeProcessLauncher.replaying("unknown_command");
        try (AdapterGatewayFactory factory = new AdapterGatewayFactory(List.of(config),
            TestSecrets.credentialStore(List.of(config), Map.of("INUBIT_DEV_USERNAME", "jdoe",
                "INUBIT_DEV_PASSWORD", "gateway-test-pw"), scrubber), scrubber, clock,
            TestCliRunners.simulatedWindows(launcher, Map.of(), new ProcessContainment.Bound(),
                new CliResources("acme", PrivateFiles.forHost())),
            versions, PortSetRegistry.v81Default())) {

            assertThatThrownBy(() -> factory.processControl(DEV).kill("1",
                TestPermits.of(DEV, Capability.PROCESS_CONTROL)))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.INTERNAL);
                    assertThat(e.error().nextStep()).contains("(bin\\startcli.bat -v)");
                });
            assertThat(launcher.launchCount()).isOne();
        }
    }

    @Test
    void theInventoryExportsUseTheGivenCliRunnerAndTheServersCredentialGuard(
        @TempDir Path cliHome) throws IOException {
        FakeStartCli.install(cliHome);
        EffectiveNodeConfig config = TestNodeConfig.node().id(DEV.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort())
            .trustStore(TestCertificates.get().trustStore()).cliHome(cliHome)
            .cliJavaHome(Path.of("/opt/jdk-17")).build();
        FakeProcessLauncher launcher = FakeProcessLauncher.replaying("login_failed");
        systemInfo(200, fixture("system_info.xml")); // the login before the export (review I3)
        try (AdapterGatewayFactory factory = new AdapterGatewayFactory(List.of(config),
            TestSecrets.credentialStore(List.of(config), Map.of("INUBIT_DEV_USERNAME", "jdoe",
                "INUBIT_DEV_PASSWORD", "gateway-test-pw"), scrubber), scrubber, clock,
            TestCliRunners.forHost(launcher, Map.of("PATH", Platform.searchPath()),
                new CliResources("acme", PrivateFiles.forHost())),
            versions, PortSetRegistry.v81Default())) {

            assertThatThrownBy(() -> factory.inventory(DEV).listModules("OWNERS"))
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().code()).isEqualTo(ErrorCode.AUTH_FAILED));
            assertThatThrownBy(() -> factory.processes(DEV).findByProcessId("1",
                clock.instant(), Duration.ofMinutes(60)))
                .as("the CLI login failure pauses the REST logins of the server")
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().message()).contains("avoid account lockout"));
            assertThat(launcher.launchCount()).isEqualTo(1);
            assertThat(systemInfoCalls()).as("only the login before the export").isEqualTo(1);
        }
    }

    @Test
    void theSystemInfoOfTheMonitoringCompletesTheDetection() {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            factory.monitoring(DEV).systemInfo();

            Gateway known = factory.knownGateway(DEV).orElseThrow();
            assertThat(known.detectedVersion()).contains("8.1.17");
            assertThat(known.warnings()).isEmpty();
            assertThat(factory.forServer(DEV)).isSameAs(known);
            assertThat(systemInfoCalls()).as("no second /system/info").isEqualTo(1);
        }
    }

    @Test
    void anUnsupportedVersionFromTheMonitoringIsReportedWithoutAWarning() {
        systemInfo(200, systemInfoWithVersion("9.1.0"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            factory.monitoring(DEV).systemInfo();

            Gateway known = factory.knownGateway(DEV).orElseThrow();
            assertThat(known.detectedVersion()).contains("9.1.0");
            assertThat(known.warnings()).as("no version warning (T013)").isEmpty();
            assertThat(versions.events()).containsExactly("detected dev/node1 9.1.0");
        }
    }

    @Test
    void aFailedSystemInfoOfTheMonitoringIsCachedAsFallbackAndBlocksFurtherLogins() {
        systemInfo(401, "<html>HTTP Status 401</html>");
        wireMock.stubFor(get(urlPathEqualTo("/ibis/rest/metrics")).willReturn(aResponse()
            .withStatus(401)));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            MonitoringPort monitoring = factory.monitoring(DEV);
            assertThatThrownBy(monitoring::systemInfo).isInstanceOf(ToolErrorException.class);
            assertThatThrownBy(monitoring::metrics)
                .isInstanceOfSatisfying(ToolErrorException.class, e -> assertThat(
                    e.error().message()).contains("avoid account lockout"));

            Gateway known = factory.knownGateway(DEV).orElseThrow();
            assertThat(known.detectedVersion()).isEmpty();
            assertThat(known.warnings()).as("no \"assuming 8.1\" warning (T013)").isEmpty();
            assertThat(versions.events()).containsExactly("detectionFailed dev/node1 AUTH_FAILED");
            assertThat(factory.forServer(DEV)).isSameAs(known);
            assertThat(monitoring.credentialsConfirmed()).isFalse();
            assertThat(authenticatedCalls()).as("one failed login only").isEqualTo(1);
        }
    }

    @Test
    void successfulAuthenticatedCallsConfirmTheCredentials() {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            MonitoringPort monitoring = factory.monitoring(DEV);
            assertThat(monitoring.credentialsConfirmed()).isFalse();

            monitoring.systemInfo();

            assertThat(monitoring.credentialsConfirmed()).isTrue();
            assertThat(factory.forServer(DEV).monitoring()).isSameAs(monitoring);
        }
    }

    @Test
    void configuredLinesAreKnownWithoutCallingTheServer() {
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1),
            server(ENT2, VersionSetting.V9_X))) {
            // feature 011: credentials are read on first use (from the store, not the server)
            assertThat(factory.knownGateway(DEV)).isEmpty();
            factory.prepareCredentials(DEV, Duration.ofSeconds(5));
            factory.prepareCredentials(ENT2, Duration.ofSeconds(5));
            assertThat(factory.knownGateway(DEV)).get()
                .extracting(Gateway::warnings).asList().isEmpty();
            assertThat(factory.knownGateway(ENT2).orElseThrow().warnings())
                .as("no version warning (T013)").isEmpty();
            assertThat(wireMock.getAllServeEvents()).isEmpty();
        }
    }

    @Test
    void theCredentialsOfACredentialStoreNodeAreReadOnFirstUse() {
        // feature 011 (FR-006): nothing is read when the factory is built
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            assertThat(factory.credentialsHeld(DEV)).isFalse();
            assertThat(factory.prepareCredentials(DEV, Duration.ofSeconds(5)))
                .isEqualTo(CredentialState.READY);
            assertThat(factory.credentialsHeld(DEV)).isTrue();
            // T014: once held, get_health finds them ready without waiting, even with a zero bound
            assertThat(factory.prepareCredentials(DEV, Duration.ZERO))
                .isEqualTo(CredentialState.READY);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSingleNodeCallWaitsForTheCredentialStoreLongerThanTheParameterStoreTimeout() {
        // feature 011 (T013, research R-7, quickstart Q22): the wait is the node's store timeout
        // (60 s, an access dialog may be open), not the 10 s of Parameter Store
        EffectiveNodeConfig dev = server(DEV, VersionSetting.V8_1);
        FakeCredentialStore store = TestSecrets.store(Map.of("INUBIT_DEV_USERNAME", "jdoe",
            "INUBIT_DEV_PASSWORD", "gateway-test-pw"));
        store.delay(dev.credentialNames().nodeName(CredentialNames.USERNAME),
            NodeSecrets.STORE_TIMEOUT.plusSeconds(1));
        try (AdapterGatewayFactory factory = new AdapterGatewayFactory(List.of(dev),
            Map.of(DEV, NodeSecrets.credentialStore(dev, store, scrubber, clock)), scrubber,
            clock, TestCliRunners.forHost(new SystemProcessLauncher(), Map.of(),
                new CliResources("acme",
                    PrivateFiles.forHost())), versions, PortSetRegistry.v81Default())) {

            assertThat(factory.logs(DEV)).isNotNull();

            assertThat(factory.credentialsHeld(DEV)).isTrue();
            assertThat(store.reads().get(0).timeout())
                .isGreaterThan(NodeSecrets.STORE_TIMEOUT.multipliedBy(5));
        }
    }

    @Test
    void theQueryRulesNeedNoCredentials() {
        // feature 011 (review T013-T015 r2): a refused request reads no credential store entry
        EffectiveNodeConfig dev = server(DEV, VersionSetting.V8_1);
        FakeCredentialStore store = TestSecrets.store(Map.of("INUBIT_DEV_USERNAME", "jdoe",
            "INUBIT_DEV_PASSWORD", "gateway-test-pw"));
        try (AdapterGatewayFactory factory = new AdapterGatewayFactory(List.of(dev),
            Map.of(DEV, NodeSecrets.credentialStore(dev, store, scrubber, clock)), scrubber,
            clock, TestCliRunners.forHost(new SystemProcessLauncher(), Map.of(),
                new CliResources("acme",
                    PrivateFiles.forHost())), versions, PortSetRegistry.v81Default())) {
            LogQuery workflowOnTheAuditLog = new LogQuery(LogType.AUDIT_LOG, Optional.empty(),
                Optional.empty(), Optional.of("Workflow-0001"), Optional.empty(), Set.of(),
                Optional.empty(), 0, 10);
            ProcessQuery tooDeep = new ProcessQuery(Set.of(), false, Duration.ofMinutes(5),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), 9_995, 10,
                Instant.parse("2026-10-31T08:00:00Z"), Optional.empty());

            assertThatThrownBy(() -> factory.queryRules(DEV).validate(workflowOnTheAuditLog))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> assertThat(e.error().code())
                    .isEqualTo(ErrorCode.INVALID_INPUT));
            assertThatThrownBy(() -> factory.queryRules(DEV).validate(tooDeep))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> assertThat(e.error().code())
                    .isEqualTo(ErrorCode.INVALID_INPUT));
            assertThat(store.reads()).isEmpty();
            assertThat(factory.credentialsHeld(DEV)).isFalse();
            assertThatThrownBy(() -> factory.queryRules(NodeId.parse("dev/unknown")))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> assertThat(e.error().code())
                    .isEqualTo(ErrorCode.TARGET_UNKNOWN));
        }
    }

    @Test
    void anInterruptedDetectionIsNotCached() throws Exception {
        wireMock.stubFor(get(urlPathEqualTo(SYSTEM_INFO)).willReturn(aResponse()
            .withFixedDelay(3000).withBody(fixture("system_info.xml"))));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            Thread detection = Thread.ofVirtual().start(() -> factory.forServer(DEV));
            Thread.sleep(300);
            detection.interrupt();
            detection.join(5000);
            Thread health = Thread.ofVirtual().start(() -> {
                try {
                    factory.monitoring(DEV).systemInfo();
                } catch (ToolErrorException e) {
                    // cancelled
                }
            });
            Thread.sleep(300);
            health.interrupt();
            health.join(5000);

            assertThat(factory.knownGateway(DEV)).as("a cancelled call is no failed detection")
                .isEmpty();
            assertThat(versions.events()).as("nor is it reported").isEmpty();
            systemInfo(200, fixture("system_info.xml"));
            assertThat(factory.forServer(DEV).detectedVersion()).contains("8.1.17");
        }
    }

    @Test
    void clientUsesTheV81MaintenanceProbe() {
        // With MaintenanceProbe.NONE a 503 would be UNREACHABLE (Phase 2b review N-1)
        systemInfo(503, "Service Unavailable");
        wireMock.stubFor(get(urlEqualTo(HEALTHCHECK)).willReturn(aResponse().withStatus(503)
            .withHeader("Content-Type", "application/json")
            .withBody("{\"status\":\"OK\",\"maintenancemode\":1}")));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            factory.forServer(DEV);
            assertThat(versions.events())
                .containsExactly("detectionFailed dev/node1 MAINTENANCE_MODE");
        }
        wireMock.verify(1, getRequestedFor(urlEqualTo(HEALTHCHECK)));
    }

    @Test
    void systemInfoWithoutVersionFallsBackAndIsAFailedDetection() {
        systemInfo(200,
            "<SystemInformationList xmlns=\"inubit.com/ibis/external/systeminformation\">"
            + "<SystemInformation name=\"FreeMemory\" value=\"1\"/></SystemInformationList>");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            assertThat(factory.forServer(DEV).detectedVersion()).isEmpty();
            assertThat(versions.events())
                .containsExactly("detectionFailed dev/node1 UNEXPECTED_RESPONSE");
        }
    }

    @Test
    void anUnusableTrustStoreIsATlsErrorOfTheServer() {
        EffectiveNodeConfig broken = TestNodeConfig.node().id(DEV.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort())
            .trustStore(java.nio.file.Path.of("does-not-exist.p12"))
            .versionLine(VersionSetting.AUTO).build();
        try (AdapterGatewayFactory factory = factory(broken)) {
            assertThatThrownBy(() -> factory.forServer(DEV))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.TLS_ERROR);
                    assertThat(e.error().node()).contains(DEV);
                });
        }
    }

    @Test
    void anUnconfiguredServerIsUnknown() {
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            assertThatThrownBy(() -> factory.forServer(ENT2))
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().code()).isEqualTo(ErrorCode.TARGET_UNKNOWN));
        }
    }

    // --- feature 009 T007: detection port, reporting and stale triggers ----------------------

    private static void queueLog(int status, String body) {
        wireMock.stubFor(post(urlPathEqualTo("/ibis/rest/log/queueLog")).willReturn(aResponse()
            .withStatus(status).withHeader("Content-Type", "application/json").withBody(body)));
    }

    private static void modelList(int status, String body) {
        wireMock.stubFor(get(urlPathEqualTo("/ibis/rest/model/models")).willReturn(aResponse()
            .withStatus(status).withHeader("Content-Type", "application/xml").withBody(body)));
    }

    private static ErrorCode codeOf(Runnable call) {
        try {
            call.run();
        } catch (ToolErrorException e) {
            return e.error().code();
        }
        throw new AssertionError("expected a ToolErrorException");
    }

    @Test
    void detectOnAnUndetectedNodeSendsOneRequestAndCompletesTheSlotsDetection() {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            InubitVersion version = factory.detect(DEV);

            assertThat(version.raw()).isEqualTo("8.1.17");
            assertThat(factory.forServer(DEV).detectedVersion()).contains("8.1.17");
            assertThat(systemInfoCalls()).as("forServer uses the detection").isEqualTo(1);
            assertThat(versions.events()).containsExactly("detected dev/node1 8.1.17");
        }
    }

    @Test
    void detectBypassesTheDetectedGatewayAndDetectsAgain() {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            factory.forServer(DEV);
            assertThat(factory.detect(DEV).raw()).isEqualTo("8.1.17");
            assertThat(systemInfoCalls()).as("not answered from the slot's cache").isEqualTo(2);

            systemInfo(200, systemInfoWithVersion("9.0.2"));
            InubitVersion upgraded = factory.detect(DEV);

            assertThat(upgraded.major()).isEqualTo(9);
            assertThat(systemInfoCalls()).isEqualTo(3);
            assertThat(factory.knownGateway(DEV).orElseThrow().detectedVersion())
                .as("the adapter selection follows the re-detection").contains("9.0.2");
            assertThat(versions.events()).containsExactly("detected dev/node1 8.1.17",
                "detected dev/node1 8.1.17", "detected dev/node1 9.0.2");
        }
    }

    @Test
    void aFailedDetectIsThrownAndReportedAndTheSlotsBackOffOnlyHoldsTheAdapterSelection() {
        systemInfo(500, "<html>internal error</html>");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            assertThat(codeOf(() -> factory.detect(DEV)))
                .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            Gateway fallback = factory.forServer(DEV);
            assertThat(fallback.detectedVersion()).isEmpty();
            assertThat(systemInfoCalls()).as("forServer keeps the slot's 60 s fallback")
                .isEqualTo(1);

            clock.advance(Duration.ofSeconds(10));
            systemInfo(200, fixture("system_info.xml"));
            assertThat(factory.detect(DEV).raw())
                .as("detect is not held back by the slot's fallback").isEqualTo("8.1.17");

            assertThat(systemInfoCalls()).isEqualTo(2);
            assertThat(factory.forServer(DEV).detectedVersion()).contains("8.1.17");
            assertThat(versions.events()).containsExactly(
                "detectionFailed dev/node1 UNEXPECTED_RESPONSE", "detected dev/node1 8.1.17");
        }
    }

    @Test
    void aFailedReDetectionKeepsTheDetectedGateway() {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            Gateway detected = factory.forServer(DEV);
            systemInfo(401, "<html>HTTP Status 401</html>");

            assertThat(codeOf(() -> factory.detect(DEV))).isEqualTo(ErrorCode.AUTH_FAILED);

            assertThat(factory.forServer(DEV)).isSameAs(detected);
            assertThat(versions.events()).containsExactly("detected dev/node1 8.1.17",
                "detectionFailed dev/node1 AUTH_FAILED");
        }
    }

    @Test
    void aVersionWithoutMajorMinorIsAFailedDetection() {
        systemInfo(200, systemInfoWithVersion("unknown"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            assertThatThrownBy(() -> factory.detect(DEV))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
                    assertThat(e.error().node()).contains(DEV);
                    assertThat(e.error().message()).contains("'unknown'");
                });
            assertThat(versions.events())
                .containsExactly("detectionFailed dev/node1 UNEXPECTED_RESPONSE");
        }
    }

    @Test
    void theSlotReportsOnlyItsAutoDetections() {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO),
            server(ENT2, VersionSetting.V8_1))) {
            factory.forServer(DEV);
            factory.forServer(DEV);
            factory.forServer(ENT2);
            factory.monitoring(ENT2).systemInfo(); // observations are HealthService's (T016)

            assertThat(versions.events()).containsExactly("detected dev/node1 8.1.17");
        }
    }

    @Test
    void theMonitoringsSystemInfoReportsTheSlotsFirstDetectionOnly() {
        systemInfo(200, fixture("system_info.xml"));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            MonitoringPort monitoring = factory.monitoring(DEV);
            monitoring.systemInfo();
            monitoring.systemInfo();

            assertThat(versions.events()).containsExactly("detected dev/node1 8.1.17");
        }
    }

    @Test
    void theMonitoringsFailedSystemInfoReportsTheSlotsFailedDetection() {
        systemInfo(401, "<html>HTTP Status 401</html>");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.AUTO))) {
            assertThat(codeOf(factory.monitoring(DEV)::systemInfo))
                .isEqualTo(ErrorCode.AUTH_FAILED);

            assertThat(versions.events()).containsExactly("detectionFailed dev/node1 AUTH_FAILED");
        }
    }

    @Test
    void aParserUnexpectedResponseMarksTheNodeStaleAndIsRethrown() {
        queueLog(200, "{\"somethingElse\":{}}");
        modelList(200, "<unexpected/>");
        systemInfo(200, "not xml");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            assertThat(codeOf(() -> factory.processes(DEV).findByProcessId("1",
                clock.instant(), Duration.ofMinutes(60)))).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            assertThat(codeOf(() -> factory.forServer(DEV).inventory().listDiagrams("OWNERS")))
                .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            assertThat(codeOf(factory.monitoring(DEV)::systemInfo))
                .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);

            assertThat(versions.events()).containsExactly("stale dev/node1", "stale dev/node1",
                "stale dev/node1");
        }
    }

    @Test
    void a406MarksTheNodeStale() {
        queueLog(406, "Not Acceptable");
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            assertThat(codeOf(() -> factory.processes(DEV).findByProcessId("1",
                clock.instant(), Duration.ofMinutes(60)))).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);

            assertThat(versions.events()).containsExactly("stale dev/node1");
        }
    }

    @Test
    void aMissingEndpointMarksTheNodeStaleButAMissingResourceDoesNot() {
        modelList(404, "<html>not found</html>");
        wireMock.stubFor(get(urlPathEqualTo("/ibis/rest/model/modelByName/Missing"))
            .willReturn(aResponse().withStatus(404)));
        try (AdapterGatewayFactory factory = factory(server(DEV, VersionSetting.V8_1))) {
            assertThat(codeOf(() -> factory.inventory(DEV).listDiagrams("OWNERS")))
                .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            assertThat(codeOf(() -> factory.inventory(DEV).diagramDetail("OWNERS", "Missing")))
                .isEqualTo(ErrorCode.NOT_FOUND);

            assertThat(versions.events()).containsExactly("stale dev/node1");
        }
    }

    // --- feature 009 T024: port-set selection by effective version (research D-16) ----------

    private static final NodeId ENT3 = NodeId.parse("dev/node3");
    private static final VersionRange V7_9 = new VersionRange(7, 9, 7, 9);
    private static final VersionRange V9_0 = new VersionRange(9, 0, 9, 0);

    /** Every port factory call, e.g. {@code 7.9 dev/node1}. */
    private final List<String> built = new CopyOnWriteArrayList<>();

    /** A test-only port set whose ports throw {@code UnsupportedOperationException(name)}. */
    private PortSetRegistry.Factory fakePortSet(String name) {
        return node -> {
            built.add(name + " " + node.server().id());
            return new PortSet(fake(ProcessQueryPort.class, name), fake(LogPort.class, name),
                fake(InventoryPort.class, name), fake(ProcessControlPort.class, name),
                fake(ArtifactPort.class, name), fake(ImportPort.class, name),
                fake(TagPort.class, name), fake(PartnerManagementPort.class, name));
        };
    }

    private static <T> T fake(Class<T> type, String name) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
            (proxy, method, args) -> {
                throw new UnsupportedOperationException(name);
            }));
    }

    /** The name of the port set behind a handed-out (stale-reporting) log port. */
    private static String portSetOf(LogPort port) {
        try {
            port.validate(null);
        } catch (UnsupportedOperationException e) {
            return e.getMessage();
        }
        throw new AssertionError("not a test-only port set");
    }

    private NodeVersions nodeVersions(EffectiveNodeConfig... servers) {
        Map<NodeId, VersionSetting> lines = new java.util.HashMap<>();
        for (EffectiveNodeConfig server : servers) {
            lines.put(server.id(), server.versionLine());
        }
        return new NodeVersions(clock, lines::get, id -> Duration.ofMinutes(10));
    }

    @Test
    void theDefaultPortSetServes81_90AndUnknownVersions() {
        EffectiveNodeConfig on81 = server(DEV, VersionSetting.parse("8.1.17").orElseThrow());
        EffectiveNodeConfig on90 = server(ENT2, VersionSetting.parse("9.0.7").orElseThrow());
        EffectiveNodeConfig unknown = server(ENT3, VersionSetting.AUTO);
        PortSetRegistry portSets = new PortSetRegistry(fakePortSet("default"))
            .register(V7_9, fakePortSet("7.9"), V81QueryRules.INSTANCE);
        try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(on81, on90, unknown),
            on81, on90, unknown)) {
            assertThat(portSetOf(factory.logs(DEV))).isEqualTo("default");
            assertThat(portSetOf(factory.logs(ENT2))).isEqualTo("default");
            assertThat(portSetOf(factory.logs(ENT3))).isEqualTo("default");
            assertThat(built).containsExactly("default dev/node1", "default dev/node2",
                "default dev/node3");
            assertThat(wireMock.getAllServeEvents()).as("the selection detects nothing")
                .isEmpty();
        }
    }

    @Test
    void v81DefaultRegistersOnlyThe81PortSetAsTheDefaultForEveryVersion() {
        PortSetRegistry v81Default = PortSetRegistry.v81Default();
        for (String version : List.of("7.9.1", "8.1.17", "9.1.0", "10.2")) {
            PortSetRegistry.Selection selection =
                v81Default.select(InubitVersion.parse(version));
            assertThat(selection.range()).as(version).isEmpty();
            assertThat(selection.factory()).as(version).isSameAs(v81Default.select(
                Optional.empty()).factory());
        }
        modelList(404, "<html>not found</html>");
        EffectiveNodeConfig on91 = server(DEV, VersionSetting.parse("9.1.0").orElseThrow());
        try (AdapterGatewayFactory factory = factory(v81Default, nodeVersions(on91), on91)) {
            assertThat(codeOf(() -> factory.inventory(DEV).listDiagrams("OWNERS")))
                .as("the 8.1 model list endpoint").isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            wireMock.verify(1, getRequestedFor(urlPathEqualTo("/ibis/rest/model/models")));
        }
    }

    @Test
    void aRegisteredRangeIsSelectedAfterTheDetection() {
        systemInfo(200, systemInfoWithVersion("7.9.3"));
        EffectiveNodeConfig node = server(DEV, VersionSetting.AUTO);
        PortSetRegistry portSets = new PortSetRegistry(fakePortSet("default"))
            .register(V7_9, fakePortSet("7.9"), V81QueryRules.INSTANCE);
        try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(node), node)) {
            assertThat(portSetOf(factory.logs(DEV))).as("before the detection").isEqualTo("default");

            factory.detect(DEV);

            assertThat(portSetOf(factory.logs(DEV))).isEqualTo("7.9");
            assertThat(portSetOf(factory.forServer(DEV).logs())).as("the gateway's ports")
                .isEqualTo("7.9");
            assertThat(factory.processes(DEV)).as("kept within the range")
                .isSameAs(factory.processes(DEV));
            assertThat(built).containsExactly("default dev/node1", "7.9 dev/node1");
            assertThat(systemInfoCalls()).as("only the detection").isEqualTo(1);
        }
    }

    @Test
    void aReDetectionIntoAnotherRangeRebuildsThePortSet() {
        systemInfo(200, systemInfoWithVersion("7.9.3"));
        EffectiveNodeConfig node = server(DEV, VersionSetting.AUTO);
        PortSetRegistry portSets = new PortSetRegistry(fakePortSet("default"))
            .register(V7_9, fakePortSet("7.9"), V81QueryRules.INSTANCE)
            .register(V9_0, fakePortSet("9.0"), V81QueryRules.INSTANCE);
        try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(node), node)) {
            factory.detect(DEV);
            LogPort on79 = factory.logs(DEV);
            assertThat(portSetOf(on79)).isEqualTo("7.9");

            systemInfo(200, systemInfoWithVersion("7.9.4"));
            factory.detect(DEV);
            assertThat(factory.logs(DEV)).as("same range: not rebuilt").isSameAs(on79);

            systemInfo(200, systemInfoWithVersion("9.0.2"));
            factory.detect(DEV);
            assertThat(portSetOf(factory.logs(DEV))).isEqualTo("9.0");
            assertThat(portSetOf(factory.forServer(DEV).logs())).isEqualTo("9.0");

            systemInfo(200, fixture("system_info.xml"));
            factory.detect(DEV);
            assertThat(portSetOf(factory.logs(DEV))).as("8.1.17: the default")
                .isEqualTo("default");

            assertThat(built).containsExactly("7.9 dev/node1", "9.0 dev/node1",
                "default dev/node1");
        }
    }

    /** Feature 017 (T006, research D-14): the 9.0 range of the production registry. */
    @Test
    void anAutoNodeMovingFrom81To90RebuildsItsPortsWithoutFurtherRequests() {
        systemInfo(200, fixture("system_info.xml"));
        EffectiveNodeConfig node = server(DEV, VersionSetting.AUTO);
        PortSetRegistry portSets = PortSetRegistry.v81Default().withV90();
        try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(node), node)) {
            factory.detect(DEV);
            LogPort on81 = factory.logs(DEV);
            assertThat(factory.logs(DEV)).as("kept within 8.1").isSameAs(on81);

            systemInfo(200, systemInfoWithVersion("9.0.7"));
            factory.detect(DEV);
            LogPort on90 = factory.logs(DEV);

            assertThat(on90).as("rebuilt for the 9.0 range").isNotSameAs(on81);
            assertThat(factory.logs(DEV)).as("kept within 9.0").isSameAs(on90);
            assertThat(wireMock.getAllServeEvents()).as("only the two detections").hasSize(2)
                .allSatisfy(event -> assertThat(event.getRequest().getUrl())
                    .startsWith(SYSTEM_INFO));
        }
    }

    @Test
    void theQueryRulesOfARegisteredRangeAreTheOnesRegisteredWithIt() {
        // review T013-T015 r2: the rules are explicit per port set
        EffectiveNodeConfig on79 = server(DEV, VersionSetting.parse("7.9.3").orElseThrow());
        EffectiveNodeConfig on81 = server(ENT2, VersionSetting.parse("8.1.17").orElseThrow());
        de.dadecker.inubit.mcp.domain.port.QueryRules rules79 =
            new de.dadecker.inubit.mcp.domain.port.QueryRules() {
                @Override
                public void validate(LogQuery query) {
                }

                @Override
                public void validate(ProcessQuery query) {
                }
            };
        PortSetRegistry portSets = PortSetRegistry.v81Default().register(V7_9,
            fakePortSet("7.9"), rules79);
        try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(on79, on81), on79,
            on81)) {
            assertThat(factory.queryRules(DEV)).isSameAs(rules79);
            assertThat(factory.queryRules(ENT2)).isSameAs(V81QueryRules.INSTANCE);
        }
    }

    @Test
    void theNodeToolPortsComeFromThePortSetOfTheNodesVersion() {
        // feature 024 T015 (research D-24): factory and gateway hand out the node-tool ports of
        // the port set selected for the node's version
        EffectiveNodeConfig node = server(DEV, VersionSetting.parse("7.9.3").orElseThrow());
        PortSetRegistry.Factory others = fakePortSet("7.9");
        PortSetRegistry portSets = PortSetRegistry.v81Default().register(V7_9, resources -> {
            PortSet ports = others.create(resources);
            return new PortSet(ports.processes(), ports.logs(), ports.inventory(),
                ports.processControl(), ports.artifacts(), ports.imports(), ports.tags(),
                ports.partners(), ports.queueEntryContent(), ports.serverLogs(),
                ports.serverSettings(), ports.userDirectory(), ports.modelDetails(),
                fake(ClusterNodePort.class, "7.9"), fake(IoLogPort.class, "7.9"),
                fake(NodeConfigPort.class, "7.9"), fake(LogLevelPort.class, "7.9"));
        }, V81QueryRules.INSTANCE);
        InubitVersion version = InubitVersion.parse("7.9.3").orElseThrow();
        try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(node), node)) {
            Gateway gateway = factory.forServer(DEV);
            List<ThrowingCallable> calls = new ArrayList<>(nodeToolCalls(factory.clusterNodes(DEV),
                factory.ioLog(DEV), factory.nodeConfig(DEV), factory.logLevel(DEV), version));
            calls.addAll(nodeToolCalls(gateway.clusterNodes(), gateway.ioLog(),
                gateway.nodeConfig(), gateway.logLevel(), version));
            for (ThrowingCallable call : calls) {
                assertThat(catchThrowable(call)).isInstanceOf(UnsupportedOperationException.class)
                    .hasMessage("7.9");
            }
            assertThat(built).containsExactly("7.9 dev/node1");
        }
    }

    @Test
    void theSelectedPortSetIsStillWrappedByTheStaleTrigger() {
        EffectiveNodeConfig node = server(DEV, VersionSetting.parse("7.9.3").orElseThrow());
        PortSetRegistry portSets = PortSetRegistry.v81Default().register(V7_9,
            fakePortSet("7.9"), V81QueryRules.INSTANCE);
        try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(node), node)) {
            assertThat(factory.logs(DEV)).isInstanceOf(StaleReportingPorts.Logs.class);
            assertThat(portSetOf(factory.logs(DEV))).isEqualTo("7.9");
        }
    }

    // --- feature 012 T025: the 6.1 selection builds no REST client (research D-4) ------------

    /** The shared 6.1 client probe as {@code Wiring} builds it; it never runs here. */
    private static final CliClientProbe V61_PROBE = new CliClientProbe(TestCliRunners.forHost(spec -> {
        throw new AssertionError("no client probe expected: " + spec.command());
    }, Map.of(), new CliResources("acme", PrivateFiles.forHost())), id -> {
        throw new AssertionError("no client probe expected: " + id);
    }, CapabilityMatrix.production(), Clock.systemUTC());
    private static final CliConcurrencyLimiter V61_LIMITER =
        new CliConcurrencyLimiter(CapabilityMatrix.production());
    private static final PortSetRegistry.Factory V61_PORTS =
        V61PortSet.factory(V61_PROBE, V61_LIMITER);
    private static final PortSetRegistry.CliHealthFactory V61_HEALTH =
        V61PortSet.cliHealth(V61_PROBE, V61_LIMITER);

    /** As {@code Wiring} registers it. */
    private static final PortSetRegistry WITH_V61 = PortSetRegistry.v81Default()
        .register(V61PortSet.RANGE, V61_PORTS, V61QueryRules.INSTANCE, V61_HEALTH);

    /** A node whose REST client cannot be built: its trust store does not exist. */
    private static EffectiveNodeConfig withoutUsableClient(VersionSetting line) {
        return TestNodeConfig.node().id(DEV.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort())
            .trustStore(Path.of("does-not-exist.p12")).versionLine(line).build();
    }

    @Test
    void aSixOneNodeGetsItsPortsAndHealthPortWithoutRestClient() {
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            assertThat(factory.access(DEV)).isEqualTo(NodeAccess.CLI_ONLY);
            assertThat(factory.cliHealth(DEV)).isPresent();
            assertThat(factory.cliHealth(DEV).get()).as("built once")
                .isSameAs(factory.cliHealth(DEV).get());
            assertThat(codeOf(() -> factory.logs(DEV).query(null)))
                .isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
            assertThat(codeOf(() -> factory.processes(DEV).findByProcessId("1",
                Instant.EPOCH, Duration.ofHours(1)))).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
            assertThat(factory.logs(DEV)).as("still wrapped by the stale trigger")
                .isInstanceOf(StaleReportingPorts.Logs.class);

            // the REST client of this node fails to build, so the calls above built none
            assertThat(codeOf(() -> factory.monitoring(DEV))).isEqualTo(ErrorCode.TLS_ERROR);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSevenFourNodeIsCliOnlyAndRefusesWithoutRestClient() {
        // feature 025 T008 (research D-5): registered after 6.1 as Wiring does
        PortSetRegistry portSets = WITH_V61.register(V74PortSet.RANGE,
            V74PortSet.factory(V61_PROBE, V61_LIMITER), new V61QueryRules(V74Profile.PROFILE),
            V74PortSet.cliHealth(V61_PROBE, V61_LIMITER));
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V7_4);
        try (AdapterGatewayFactory factory = factory(portSets, nodeVersions(node), node)) {
            assertThat(factory.access(DEV)).isEqualTo(NodeAccess.CLI_ONLY);
            assertThat(codeOf(() -> factory.logs(DEV).query(null)))
                .isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
            // T031: the StartCLI health port, as for 6.1
            assertThat(factory.cliHealth(DEV)).isPresent();

            // the REST client of this node fails to build, so the calls above built none
            assertThat(codeOf(() -> factory.monitoring(DEV))).isEqualTo(ErrorCode.TLS_ERROR);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void an81NodeHasNoCliHealthPortAndTheQuestionBuildsNothing() {
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V8_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            assertThat(factory.access(DEV)).isEqualTo(NodeAccess.REST_AND_CLI);
            assertThat(factory.cliHealth(DEV)).isEmpty();
            assertThat(codeOf(() -> factory.logs(DEV))).as("the 8.1 port set needs the client")
                .isEqualTo(ErrorCode.TLS_ERROR);
            assertThat(codeOf(() -> factory.access(ENT2))).isEqualTo(ErrorCode.TARGET_UNKNOWN);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSixOnePortSetIsRebuiltWithRotatedCredentials() {
        putAwsCredentials();
        List<NodeCredentials> builtWith = new CopyOnWriteArrayList<>();
        PortSetRegistry portSets = PortSetRegistry.v81Default().register(V61PortSet.RANGE,
            resources -> {
                assertThat(resources.client()).isNull();
                builtWith.add(resources.credentials());
                return V61_PORTS.create(resources);
            }, V61QueryRules.INSTANCE, V61_HEALTH);
        EffectiveNodeConfig node = server(DEV, VersionSetting.V6_1);
        NodeSecrets secrets = awsSecrets(Optional.empty());
        try (AdapterGatewayFactory factory = new AdapterGatewayFactory(List.of(node),
            Map.of(DEV, secrets), scrubber, clock, TestCliRunners.forHost(new SystemProcessLauncher(),
                Map.of(), new CliResources("acme", PrivateFiles.forHost())), nodeVersions(node), portSets)) {
            LogPort before = factory.logs(DEV);
            assertThat(factory.logs(DEV)).isSameAs(before);

            store.put(EU, AWS_PASSWORD, "test-password-2");
            secrets.reread();

            assertThat(factory.logs(DEV)).isNotSameAs(before);
            assertThat(builtWith).hasSize(2);
            assertThat(builtWith.get(1).password().orElseThrow().value().reveal())
                .isEqualTo("test-password-2");
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    // --- feature 010 T011: secrets of AWS nodes, fetched on first use (R-7, FR-006a) -------

    private static final StoreLocation EU = new StoreLocation("eu-central-1", Optional.empty());
    private static final String AWS_USERNAME = "/test/dev/node1/username";
    private static final String AWS_PASSWORD = "/test/dev/node1/password";
    private static final String AWS_TRUST = "/test/dev/node1/truststore-password";

    private final FakeParameterStore store = new FakeParameterStore();

    private NodeSecrets awsSecrets(Optional<String> trustStorePassword) {
        return NodeSecrets.aws(new SecretPlan(DEV,
            new SecretSourceConfig.AwsParameterStore(EU.region(), EU.awsProfile()),
            SecretPlan.Origin.NODE, Optional.empty(), Optional.of(new ParameterNames(
                Optional.of(AWS_USERNAME), Optional.of(AWS_PASSWORD), trustStorePassword,
                Optional.empty(), Optional.empty()))), store, scrubber, clock);
    }

    private AdapterGatewayFactory awsFactory(EffectiveNodeConfig server, NodeSecrets secrets) {
        return new AdapterGatewayFactory(List.of(server), Map.of(server.id(), secrets), scrubber,
            clock, TestCliRunners.forHost(new SystemProcessLauncher(), Map.of(),
                new CliResources("acme",
                    PrivateFiles.forHost())), versions, PortSetRegistry.v81Default());
    }

    private void putAwsCredentials() {
        store.put(EU, AWS_USERNAME, "test-user-1").put(EU, AWS_PASSWORD, "test-password-1");
    }

    private static void collect(Runnable call, List<ToolErrorException> failures) {
        try {
            call.run();
        } catch (ToolErrorException e) {
            failures.add(e);
        }
    }

    @Test
    void anAwsNodesFirstAuthenticatedCallFetchesOnceAndUsesTheStoredValues() {
        systemInfo(200, fixture("system_info.xml"));
        putAwsCredentials();
        store.put(EU, AWS_TRUST, TestCertificates.PASSWORD);
        // the trust store needs the fetched password: it is part of the TLS context
        EffectiveNodeConfig node = TestNodeConfig.node().id(DEV.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort())
            .trustStore(TestCertificates.get().protectedTrustStore())
            .versionLine(VersionSetting.AUTO).build();
        try (AdapterGatewayFactory factory = awsFactory(node, awsSecrets(Optional.of(AWS_TRUST)))) {
            assertThat(store.calls()).as("nothing is fetched at construction").isZero();

            Gateway gateway = factory.forServer(DEV);
            factory.monitoring(DEV);
            factory.logs(DEV);
            factory.detect(DEV);

            assertThat(gateway.detectedVersion()).contains("8.1.17");
            assertThat(store.requests()).singleElement().satisfies(request -> assertThat(
                request.names()).containsExactly(AWS_USERNAME, AWS_PASSWORD, AWS_TRUST));
        }
        String basic = "Basic " + Base64.getEncoder().encodeToString(
            "test-user-1:test-password-1".getBytes(StandardCharsets.UTF_8));
        wireMock.verify(2, getRequestedFor(urlPathEqualTo(SYSTEM_INFO))
            .withHeader("Authorization", equalTo(basic)));
    }

    @Test
    void aFailedFetchFailsTheCallBeforeAnyInubitRequest() {
        systemInfo(200, fixture("system_info.xml"));
        store.put(EU, AWS_USERNAME, "test-user-1")
            .fail(EU, AWS_PASSWORD, FailureKind.ACCESS_DENIED, "test detail");
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.AUTO),
            awsSecrets(Optional.empty()))) {
            List<ToolErrorException> failures = new ArrayList<>();
            collect(() -> factory.forServer(DEV), failures);
            collect(() -> factory.detect(DEV), failures);
            collect(() -> factory.monitoring(DEV), failures);
            collect(() -> factory.processes(DEV), failures);
            collect(() -> factory.inventory(DEV), failures);

            assertThat(failures).hasSize(5).allSatisfy(e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.AUTH_FAILED);
                assertThat(e.error().message()).contains("dev/node1", AWS_PASSWORD,
                    "access denied");
            });
            assertThat(store.calls()).as("the back-off answers the later calls").isEqualTo(1);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
        assertThat(versions.events()).as("no detection was attempted").isEmpty();
    }

    @Test
    void pathsThatDoNotContactTheNodeFetchNothing() {
        putAwsCredentials();
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.V8_1),
            awsSecrets(Optional.empty()))) {
            assertThat(factory.knownGateway(DEV)).as("unknown until the secrets are there")
                .isEmpty();
            // T013: the up-front validation of the fan-out tools asks this without fetching
            assertThat(factory.credentialsHeld(DEV)).isFalse();
            assertThatThrownBy(() -> factory.forServer(ENT2))
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().code()).isEqualTo(ErrorCode.TARGET_UNKNOWN));
            assertThat(store.calls()).isZero();

            factory.logs(DEV);

            assertThat(store.calls()).isEqualTo(1);
            assertThat(factory.knownGateway(DEV)).isPresent();
            assertThat(factory.credentialsHeld(DEV)).isTrue();
        }
        assertThat(store.calls()).isEqualTo(1);
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aCallerInterruptedWhileAnotherCallersFetchIsPendingReturnsAtOnce() throws Exception {
        putAwsCredentials();
        store.delay(EU, Duration.ofSeconds(30));
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.AUTO),
            awsSecrets(Optional.empty()))) {
            List<ToolErrorException> first = new CopyOnWriteArrayList<>();
            List<ToolErrorException> second = new CopyOnWriteArrayList<>();
            Thread fetching = Thread.ofVirtual().start(() -> collect(() -> factory.forServer(DEV),
                first));
            long fetchDeadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (store.calls() == 0 && System.nanoTime() < fetchDeadline) {
                Thread.onSpinWait();
            }
            assertThat(store.calls()).as("the first caller's fetch has started").isEqualTo(1);
            // detect takes the same slot lock as forServer; it waits for the secrets before
            Thread waiting = Thread.ofVirtual().start(() -> collect(() -> factory.detect(DEV),
                second));
            long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (waiting.getState() != Thread.State.TIMED_WAITING
                && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }

            waiting.interrupt();

            assertThat(waiting.join(Duration.ofSeconds(5))).as("returns at once").isTrue();
            assertThat(second).singleElement().satisfies(e ->
                assertThat(e.error().code()).isEqualTo(ErrorCode.TIMEOUT));
            assertThat(fetching.isAlive()).as("the first caller still waits").isTrue();
            fetching.interrupt();
            assertThat(fetching.join(Duration.ofSeconds(5))).isTrue();
            assertThat(first).singleElement().satisfies(e ->
                assertThat(e.error().code()).isEqualTo(ErrorCode.TIMEOUT));
            assertThat(store.calls()).isEqualTo(1);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    // --- feature 010 T014: get_health prepares the credentials within its budget (R-9) -----

    @Test
    void preparingTheCredentialsReturnsPendingAtTheBoundAndTheFetchContinues() {
        putAwsCredentials();
        store.delay(EU, Duration.ofMillis(1500));
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.V8_1),
            awsSecrets(Optional.empty()))) {
            long start = System.nanoTime();
            CredentialState first = factory.prepareCredentials(DEV, Duration.ofMillis(200));
            Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

            assertThat(first).isEqualTo(CredentialState.PENDING);
            assertThat(elapsed).as("never blocks beyond the bound")
                .isLessThan(Duration.ofMillis(200 + 700));
            assertThat(factory.credentialsHeld(DEV)).isFalse();

            // the same fetch continues: a later call with enough bound finds it ready
            assertThat(factory.prepareCredentials(DEV, Duration.ofSeconds(5)))
                .isEqualTo(CredentialState.READY);
            assertThat(factory.credentialsHeld(DEV)).isTrue();
            assertThat(store.calls()).as("one fetch for both calls").isEqualTo(1);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void preparingTheCredentialsWithAZeroBoundStartsTheFetchWithoutWaiting() throws InterruptedException {
        putAwsCredentials();
        store.delay(EU, Duration.ofMillis(500));
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.V8_1),
            awsSecrets(Optional.empty()))) {
            long start = System.nanoTime();
            CredentialState state = factory.prepareCredentials(DEV, Duration.ZERO);
            Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

            assertThat(state).isEqualTo(CredentialState.PENDING);
            assertThat(elapsed).isLessThan(Duration.ofMillis(400));
            long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (!factory.credentialsHeld(DEV) && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            assertThat(factory.credentialsHeld(DEV)).as("the fetch ran on its own").isTrue();
            assertThat(factory.prepareCredentials(DEV, Duration.ZERO))
                .isEqualTo(CredentialState.READY);
            assertThat(store.calls()).isEqualTo(1);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void preparingTheCredentialsThrowsTheFailureOfTheFetch() {
        store.put(EU, AWS_USERNAME, "test-user-1")
            .fail(EU, AWS_PASSWORD, FailureKind.ACCESS_DENIED, "test detail");
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.V8_1),
            awsSecrets(Optional.empty()))) {
            assertThatThrownBy(() -> factory.prepareCredentials(DEV, Duration.ofSeconds(5)))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.AUTH_FAILED);
                    assertThat(e.error().message()).contains("dev/node1", AWS_PASSWORD);
                });
            // within the back-off the recorded failure is thrown at once, also for a zero bound
            assertThatThrownBy(() -> factory.prepareCredentials(DEV, Duration.ZERO))
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().code()).isEqualTo(ErrorCode.AUTH_FAILED));
            assertThatThrownBy(() -> factory.prepareCredentials(ENT2, Duration.ZERO))
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().code()).isEqualTo(ErrorCode.TARGET_UNKNOWN));
            assertThat(store.calls()).isEqualTo(1);
        }
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    // --- feature 010 T016: re-read on rejection (R-10, FR-010, US4) ----------------------------

    private static String basic(String username, String password) {
        return "Basic " + Base64.getEncoder().encodeToString(
            (username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /** INUBIT answers {@code /system/info} with 200 for {@code password} and 401 otherwise. */
    private static void inubitAccepts(String password) {
        systemInfo(401, "<html>HTTP Status 401</html>");
        wireMock.stubFor(get(urlPathEqualTo(SYSTEM_INFO))
            .withHeader("Authorization", equalTo(basic("test-user-1", password)))
            .willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/xml;charset=UTF-8")
                .withBody(fixture("system_info.xml"))));
    }

    private static int loginsWith(String password) {
        return wireMock.findAll(getRequestedFor(urlPathEqualTo(SYSTEM_INFO))
            .withHeader("Authorization", equalTo(basic("test-user-1", password)))).size();
    }

    @Test
    void aRotatedPasswordIsUsedByTheNextCallAndTheOldClientPortsAndGatewayAreDiscarded() {
        putAwsCredentials();
        inubitAccepts("test-password-2"); // rotated in INUBIT and in Parameter Store
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.AUTO),
            awsSecrets(Optional.empty()))) {
            MonitoringPort oldMonitoring = factory.monitoring(DEV); // built with the old values
            LogPort oldLogs = factory.logs(DEV);
            store.put(EU, AWS_PASSWORD, "test-password-2");

            // the detection's login is rejected while the slot's lock is held; the re-read
            // finds the new password; the rejected detection fails as today (fallback)
            Gateway fallback = factory.forServer(DEV);

            assertThat(fallback.detectedVersion()).isEmpty();
            assertThat(store.calls()).as("first fetch and one re-read").isEqualTo(2);

            Gateway next = factory.forServer(DEV);

            assertThat(next).isNotSameAs(fallback);
            assertThat(next.detectedVersion()).as("detected with the new password")
                .contains("8.1.17");
            assertThat(next.monitoring()).isNotSameAs(oldMonitoring)
                .isSameAs(factory.monitoring(DEV));
            assertThat(factory.logs(DEV)).isNotSameAs(oldLogs);
            assertThat(factory.monitoring(DEV).credentialsConfirmed()).isTrue();
            // a caller still holding the old client does not log in with the old values
            assertThatThrownBy(oldMonitoring::systemInfo)
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.AUTH_FAILED);
                    assertThat(e.error().message()).contains("replaced");
                });
            assertThat(store.calls()).isEqualTo(2);
        }
        assertThat(loginsWith("test-password-1")).isEqualTo(1);
        assertThat(loginsWith("test-password-2")).isEqualTo(1);
    }

    @Test
    void anUnchangedPasswordPausesTheNodeForSixtySecondsAfterOneReRead() {
        putAwsCredentials();
        inubitAccepts("test-password-2"); // INUBIT has a new password, Parameter Store not yet
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.V8_1),
            awsSecrets(Optional.empty()))) {
            MonitoringPort monitoring = factory.monitoring(DEV);

            assertThatThrownBy(monitoring::systemInfo)
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().code()).isEqualTo(ErrorCode.AUTH_FAILED));
            assertThatThrownBy(() -> factory.monitoring(DEV).systemInfo())
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().message()).contains("avoid account lockout"));
            assertThat(factory.monitoring(DEV)).as("nothing changed: same client")
                .isSameAs(monitoring);
            assertThat(store.calls()).as("first fetch and one re-read").isEqualTo(2);
            assertThat(authenticatedCalls()).isEqualTo(1);

            // corrected in Parameter Store: picked up by the first rejection after the pause
            store.put(EU, AWS_PASSWORD, "test-password-2");
            clock.advance(CredentialGuard.PAUSE);
            assertThatThrownBy(monitoring::systemInfo).isInstanceOf(ToolErrorException.class);
            assertThat(factory.monitoring(DEV).systemInfo().version()).contains("8.1.17");
        }
        assertThat(loginsWith("test-password-1")).isEqualTo(2);
        assertThat(loginsWith("test-password-2")).isEqualTo(1);
    }

    @Test
    void aRejectedGraceLoginPausesTheNodeWithoutAnotherReRead() {
        putAwsCredentials();
        systemInfo(401, "<html>HTTP Status 401</html>"); // INUBIT accepts neither value
        try (AdapterGatewayFactory factory = awsFactory(server(DEV, VersionSetting.V8_1),
            awsSecrets(Optional.empty()))) {
            MonitoringPort monitoring = factory.monitoring(DEV);
            store.put(EU, AWS_PASSWORD, "test-password-2");

            assertThatThrownBy(monitoring::systemInfo).isInstanceOf(ToolErrorException.class);
            assertThatThrownBy(() -> factory.monitoring(DEV).systemInfo())
                .as("the one further login, with the new password")
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().message()).contains("HTTP 401"));
            assertThatThrownBy(() -> factory.monitoring(DEV).systemInfo())
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error().message()).contains("avoid account lockout"));

            assertThat(store.calls()).as("first fetch and one re-read").isEqualTo(2);
            assertThat(authenticatedCalls()).as("at most two failed logins").isEqualTo(2);
        }
        assertThat(loginsWith("test-password-2")).isEqualTo(1);
    }

    // --- feature 020 T022: the 8.1/9.0 port set reads queue entries over the CLI (D-17) -----

    private static final Set<EntryPart> DATA_ONLY = Set.of(EntryPart.DATA);

    private final FakeProcessLauncher helperLauncher = FakeProcessLauncher.of("", "", 0);
    private final CliConcurrencyLimiter helperLimiter =
        new CliConcurrencyLimiter(CapabilityMatrix.production());

    /** As {@code Wiring} builds it: one helper host, process run and slot limiter for all. */
    private PortSetRegistry queueEntryPorts(Path tempRoot, CliResources resources) {
        HelperInstallation.Host host = Platform.windows()
            ? new HelperInstallation.Host(true, Map.of(),
                new FixedSystem(new CliSystem.Read(TestCliRunners.SYSTEM_DIRECTORY),
                    Charset.forName("IBM850")),
                ProcessContainment.Bound::new, resources, tempRoot)
            : new HelperInstallation.Host(false, Map.of(),
                new FixedSystem(new CliSystem.Unreadable("not Windows"), StandardCharsets.UTF_8),
                ProcessContainment.Bound::new, resources, tempRoot);
        return PortSetRegistry.v81Default(host, new ProcessRun(helperLauncher, resources),
                helperLimiter).withV90()
            .register(V61PortSet.RANGE, V61_PORTS, V61QueryRules.INSTANCE, V61_HEALTH);
    }

    /** A node with a (fake) StartCLI client and JDK below {@code root}. */
    private static EffectiveNodeConfig cliNode(NodeId id, VersionSetting line, Path root)
        throws IOException {
        Path client = root.resolve("client");
        Files.createDirectories(client.resolve("lib").resolve("shared"));
        Files.createDirectories(client.resolve("conf"));
        if (!Files.exists(client.resolve("lib").resolve("ibis.jar"))) {
            Files.createFile(client.resolve("lib").resolve("ibis.jar"));
        }
        Path bin = Files.createDirectories(root.resolve("jdk").resolve("bin"));
        for (String name : List.of("java", "java.exe")) {
            Path java = bin.resolve(name);
            if (!Files.exists(java)) {
                Files.createFile(java);
                if (!Platform.windows()) {
                    Files.setPosixFilePermissions(java,
                        PosixFilePermissions.fromString("rwx------"));
                }
            }
        }
        return TestNodeConfig.node().id(id.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort())
            .trustStore(TestCertificates.get().trustStore()).versionLine(line)
            .cliHome(client).cliJavaHome(root.resolve("jdk")).cliTimeout(Duration.ofSeconds(1))
            .build();
    }

    private static QueueEntryRef entryOf(NodeId node) {
        return new QueueEntryRef(node, "Workflow-0001", "Order-0001.xml", 772);
    }

    private static void assertNothingLeftBelow(Path tempRoot) throws IOException {
        try (var left = Files.list(tempRoot)) {
            assertThat(left).isEmpty();
        }
    }

    @Test
    void the81And90PortSetsReadQueueEntriesOverTheCliWithTheSharedStartCliSlots(
        @TempDir Path root) throws IOException {
        Path tempRoot = Files.createDirectories(root.resolve("tmp"));
        EffectiveNodeConfig on81 = cliNode(DEV, VersionSetting.parse("8.1.17").orElseThrow(),
            root);
        EffectiveNodeConfig on90 = cliNode(ENT2, VersionSetting.parse("9.0.7").orElseThrow(),
            root);
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost());
             AdapterGatewayFactory factory = factory(queueEntryPorts(tempRoot, resources),
                 nodeVersions(on81, on90), on81, on90)) {
            for (EffectiveNodeConfig node : List.of(on81, on90)) {
                QueueEntryContentPort port = factory.queueEntryContent(node.id());
                assertThat(port).as("still wrapped by the stale trigger")
                    .isInstanceOf(StaleReportingPorts.QueueEntryContent.class);
                assertThat(factory.queueEntryContent(node.id())).as("built once")
                    .isSameAs(port);
                assertThat(factory.forServer(node.id()).queueEntryContent()).isSameAs(port);
                InubitVersion version = ((VersionSetting.Pinned) node.versionLine()).version();

                // both slots of the node taken elsewhere: the helper waits for one (TIMEOUT)
                try (CliConcurrencyLimiter.Permit first =
                         helperLimiter.acquireForHelper(node, Duration.ZERO);
                     CliConcurrencyLimiter.Permit second =
                         helperLimiter.acquireForHelper(node, Duration.ZERO)) {
                    assertThatThrownBy(() -> port.read(entryOf(node.id()), version, DATA_ONLY))
                        .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                            assertThat(e.error().code()).isEqualTo(ErrorCode.TIMEOUT);
                            assertThat(e.error().message())
                                .startsWith("No StartCLI slot on " + node.id() + " became free");
                            assertThat(e.error().node()).contains(node.id());
                        });
                }
            }
        }
        assertThat(helperLauncher.launchCount()).isZero();
        assertNothingLeftBelow(tempRoot);
        assertThat(versions.events()).as("a slot timeout is no stale mark").isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void the81And90PortSetsDownloadServerLogsWithTheSharedStartCliSlots(@TempDir Path root)
        throws IOException {
        // feature 021 T026 (research D-15, D-19): the server-log adapter of the 8.1/9.0 port set
        Path tempRoot = Files.createDirectories(root.resolve("tmp"));
        EffectiveNodeConfig on81 = cliNode(DEV, VersionSetting.parse("8.1.17").orElseThrow(),
            root);
        EffectiveNodeConfig on90 = cliNode(ENT2, VersionSetting.parse("9.0.7").orElseThrow(),
            root);
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost());
             AdapterGatewayFactory factory = factory(queueEntryPorts(tempRoot, resources),
                 nodeVersions(on81, on90), on81, on90)) {
            for (EffectiveNodeConfig node : List.of(on81, on90)) {
                ServerLogPort port = factory.serverLogs(node.id());
                assertThat(port).as("still wrapped by the stale trigger")
                    .isInstanceOf(StaleReportingPorts.ServerLogs.class)
                    .isSameAs(factory.forServer(node.id()).serverLogs());
                InubitVersion version = ((VersionSetting.Pinned) node.versionLine()).version();

                // both slots of the node taken elsewhere: the download waits for one (TIMEOUT)
                try (CliConcurrencyLimiter.Permit first =
                         helperLimiter.acquireForHelper(node, Duration.ZERO);
                     CliConcurrencyLimiter.Permit second =
                         helperLimiter.acquireForHelper(node, Duration.ZERO)) {
                    assertThatThrownBy(() -> port.download(ServerLogKind.TRACE, version,
                        System.nanoTime() + Duration.ofMillis(100).toNanos()))
                        .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                            assertThat(e.error().code()).isEqualTo(ErrorCode.TIMEOUT);
                            assertThat(e.error().message()).isEqualTo("The trace log download"
                                + " from " + node.id() + " did not finish within"
                                + " cliExportTimeout (120 s)");
                            assertThat(e.error().node()).contains(node.id());
                        });
                }
            }
        }
        assertThat(versions.events()).as("a slot timeout is no stale mark").isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void theClientHelperWaitsOutTheCredentialPauseOfTheNodesRestClient(@TempDir Path root)
        throws IOException {
        Path tempRoot = Files.createDirectories(root.resolve("tmp"));
        systemInfo(401, "<html>HTTP Status 401</html>");
        EffectiveNodeConfig node = cliNode(DEV, VersionSetting.V8_1, root);
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost());
             AdapterGatewayFactory factory = factory(queueEntryPorts(tempRoot, resources),
                 nodeVersions(node), node)) {
            assertThatThrownBy(() -> factory.monitoring(DEV).systemInfo())
                .isInstanceOf(ToolErrorException.class);

            assertThatThrownBy(() -> factory.queueEntryContent(DEV).read(entryOf(DEV),
                InubitVersion.parse("8.1.17").orElseThrow(), DATA_ONLY))
                .as("the guard of the node's REST client, so no further login")
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.AUTH_FAILED);
                    assertThat(e.error().message()).contains("avoid account lockout");
                    assertThat(e.error().node()).contains(DEV);
                });
        }
        assertThat(helperLauncher.launchCount()).isZero();
        assertNothingLeftBelow(tempRoot);
        assertThat(authenticatedCalls()).as("the one failed login only").isEqualTo(1);
    }

    @Test
    void aSixOneNodeRefusesServerLogsWithoutContact() {
        // feature 021 T011 (research D-19): the 6.1 port set refuses as RefusingPorts
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            ServerLogPort port = factory.serverLogs(DEV);
            assertThat(port).isInstanceOf(StaleReportingPorts.ServerLogs.class);

            assertThatThrownBy(() -> port.download(ServerLogKind.TRACE,
                InubitVersion.parse("6.1.0").orElseThrow(), System.nanoTime()))
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error()).isEqualTo(new RefusingPorts(DEV).refusal().error()));
        }
        assertThat(versions.events()).isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSixOneNodeRefusesServerSettingsWithoutContact() {
        // feature 022 T020: the 6.1 port set refuses as RefusingPorts
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            ServerSettingsPort port = factory.serverSettings(DEV);
            assertThat(port).isInstanceOf(StaleReportingPorts.ServerSettings.class);

            assertThatThrownBy(port::license)
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error()).isEqualTo(new RefusingPorts(DEV).refusal().error()));
        }
        assertThat(versions.events()).isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSixOneNodeRefusesUserReadsWithoutContact() {
        // feature 022 T033: the 6.1 port set refuses as RefusingPorts
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            UserDirectoryPort port = factory.userDirectory(DEV);
            assertThat(port).isInstanceOf(StaleReportingPorts.UserDirectory.class);

            assertThatThrownBy(port::listUsers)
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error()).isEqualTo(new RefusingPorts(DEV).refusal().error()));
        }
        assertThat(versions.events()).isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSixOneNodeRefusesModelDetailReadsWithoutContact() {
        // feature 022 T042: the 6.1 port set refuses as RefusingPorts
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            ModelDetailPort port = factory.modelDetails(DEV);
            assertThat(port).isInstanceOf(StaleReportingPorts.ModelDetails.class);

            assertThatThrownBy(() -> port.module("Workflow-0301", "100"))
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error()).isEqualTo(new RefusingPorts(DEV).refusal().error()));
        }
        assertThat(versions.events()).isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSixOneNodeRefusesServerOperationsWithoutContact() {
        // feature 022 T058: the 6.1 port set refuses as RefusingPorts
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            ServerOperationPort port = factory.serverOperation(DEV);
            assertThat(port).isInstanceOf(StaleReportingPorts.ServerOperation.class);

            assertThatThrownBy(port::maintenanceState)
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error()).isEqualTo(new RefusingPorts(DEV).refusal().error()));
        }
        assertThat(versions.events()).isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSixOneNodeRefusesTagAdministrationWithoutContact() {
        // feature 022 T063: the 6.1 port set refuses as RefusingPorts
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            TagAdministrationPort port = factory.tagAdministration(DEV);
            assertThat(port).isInstanceOf(StaleReportingPorts.TagAdministration.class);

            assertThatThrownBy(() -> port.activeTag("jdoe"))
                .isInstanceOfSatisfying(ToolErrorException.class, e ->
                    assertThat(e.error()).isEqualTo(new RefusingPorts(DEV).refusal().error()));
        }
        assertThat(versions.events()).isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSixOneNodeRefusesTheNodeToolsWithoutContact() {
        // feature 024 T015 (research D-24): the 6.1 port set refuses as RefusingPorts
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (AdapterGatewayFactory factory = factory(WITH_V61, nodeVersions(node), node)) {
            assertThat(factory.clusterNodes(DEV))
                .isInstanceOf(StaleReportingPorts.ClusterNodeList.class);

            for (ThrowingCallable call : nodeToolCalls(factory.clusterNodes(DEV),
                factory.ioLog(DEV), factory.nodeConfig(DEV), factory.logLevel(DEV),
                InubitVersion.parse("6.1.0").orElseThrow())) {
                assertThat(catchThrowable(call)).isInstanceOfSatisfying(ToolErrorException.class,
                    e -> assertThat(e.error()).isEqualTo(new RefusingPorts(DEV).refusal().error()));
            }
        }
        assertThat(versions.events()).isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }

    @Test
    void aSixOneNodeRefusesQueueEntryContentWithoutContact(@TempDir Path root)
        throws IOException {
        Path tempRoot = Files.createDirectories(root.resolve("tmp"));
        EffectiveNodeConfig node = withoutUsableClient(VersionSetting.V6_1);
        try (CliResources resources = new CliResources("acme", PrivateFiles.forHost());
             AdapterGatewayFactory factory = factory(queueEntryPorts(tempRoot, resources),
                 nodeVersions(node), node)) {
            QueueEntryContentPort port = factory.queueEntryContent(DEV);
            assertThat(port).isInstanceOf(StaleReportingPorts.QueueEntryContent.class);

            assertThatThrownBy(() -> port.read(entryOf(DEV),
                InubitVersion.parse("6.1.0").orElseThrow(), DATA_ONLY))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                    assertThat(e.error().node()).contains(DEV);
                });
        }
        assertThat(helperLauncher.launchCount()).isZero();
        assertNothingLeftBelow(tempRoot);
        assertThat(versions.events()).isEmpty();
        assertThat(wireMock.getAllServeEvents()).isEmpty();
    }
}
