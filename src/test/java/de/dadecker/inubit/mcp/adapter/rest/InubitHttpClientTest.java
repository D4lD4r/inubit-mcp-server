package de.dadecker.inubit.mcp.adapter.rest;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToXml;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static de.dadecker.inubit.mcp.adapter.TestNodeConfig.storeLabels;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.CredentialGuard;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.NotConnectedException;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.infra.Secret;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** T021: the REST client against WireMock over HTTPS (research R-5). */
@Timeout(30)
class InubitHttpClientTest {

    private static final TestCertificates CERTS = TestCertificates.get();
    private static final String USER = "jdoe";
    private static final String PASSWORD = "S3cr3t-pa55!";
    private static final String TOKEN = Base64.getEncoder()
        .encodeToString((USER + ":" + PASSWORD).getBytes(StandardCharsets.UTF_8));
    private static final String ACCEPT = "application/json, application/xml;q=0.9, */*;q=0.8";
    private static final NodeId ID = NodeId.parse("dev/node1");

    private static WireMockServer wireMock;

    private final SecretScrubber scrubber = new SecretScrubber();
    private final List<InubitHttpClient> clients = new ArrayList<>();
    private MaintenanceProbe probe = MaintenanceProbe.NONE;
    private Secret password;

    @BeforeAll
    static void startWireMock() {
        wireMock = httpsServer(CERTS.localhostKeyStore());
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @AfterEach
    void closeClients() {
        clients.forEach(InubitHttpClient::close);
    }

    @BeforeEach
    void reset() {
        wireMock.resetAll();
        password = scrubber.register(PASSWORD);
        scrubber.registerBasicAuth(USER, password);
    }

    private static WireMockServer httpsServer(Path keyStore) {
        return TestCertificates.httpsWireMock(keyStore);
    }

    private InubitHttpClient track(InubitHttpClient client) {
        clients.add(client);
        return client;
    }

    private static TestNodeConfig trusted(WireMockServer server) {
        return TestNodeConfig.node()
            .baseUrl("https://localhost:" + server.httpsPort())
            .trustStore(CERTS.trustStore());
    }

    private InubitHttpClient client(EffectiveNodeConfig config) {
        return track(new InubitHttpClient(config,
            Optional.of(new InubitHttpClient.Credentials(USER, password)), Optional.empty(),
            probe, scrubber));
    }

    private InubitHttpClient client() {
        return client(trusted(wireMock).build());
    }

    private static byte[] fixture(String name) throws IOException {
        try (InputStream in = InubitHttpClientTest.class.getResourceAsStream(
            "/fixtures/v8_1/rest/" + name)) {
            return in.readAllBytes();
        }
    }

    private ToolError errorOf(Runnable call) {
        try {
            call.run();
        } catch (ToolErrorException e) {
            assertThat(e.error().toString() + e.getMessage())
                .doesNotContain(PASSWORD, TOKEN);
            assertThat(e.error().node()).contains(ID);
            return e.error();
        }
        throw new AssertionError("expected a ToolErrorException");
    }

    private void stubStatus(int status, String contentType, String body) {
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(status)
            .withHeader("Content-Type", contentType).withBody(body)));
    }

    @Test
    void getSendsBasicAuthAndTheAcceptHeaderAndReturnsTheBody() throws IOException {
        byte[] systemInfo = fixture("system_info.xml");
        wireMock.stubFor(get(urlEqualTo("/ibis/rest/system/info")).willReturn(aResponse()
            .withHeader("Content-Type", "application/xml").withBody(systemInfo)));

        RestResponse response = client().get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of());

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.contentType()).contains("application/xml");
        assertThat(response.body()).isEqualTo(systemInfo);
        assertThat(response.bodyText()).contains("SystemInformationList");
        wireMock.verify(getRequestedFor(urlEqualTo("/ibis/rest/system/info"))
            .withHeader("Authorization", equalTo("Basic " + TOKEN))
            .withHeader("Accept", equalTo(ACCEPT)));
    }

    @Test
    void theAuthorizationHeaderIsSentOnEveryRequest() {
        stubStatus(200, "application/json", "{}");
        InubitHttpClient client = client();

        client.get(RestEndpoint.METRICS, List.of(), Map.of("format", "json"));
        client.get(RestEndpoint.METRICS, List.of(), Map.of("format", "json"));

        wireMock.verify(2, getRequestedFor(urlEqualTo("/ibis/rest/metrics?format=json"))
            .withHeader("Authorization", equalTo("Basic " + TOKEN)));
    }

    @Test
    void withoutCredentialsNoAuthorizationHeaderIsSent() {
        stubStatus(200, "application/json", "{\"status\":\"OK\"}");
        InubitHttpClient client = track(new InubitHttpClient(trusted(wireMock).build(),
            Optional.empty(), Optional.empty(), MaintenanceProbe.NONE, scrubber));

        client.get(RestEndpoint.HEALTHCHECK, List.of(), Map.of());

        wireMock.verify(getRequestedFor(urlEqualTo("/ibis/rest/healthcheck"))
            .withHeader("Authorization", absent())
            .withHeader("Accept", equalTo(ACCEPT)));
    }

    @Test
    void getWithoutCredentialsOmitsTheAuthorizationHeaderOfAClientWithCredentials() {
        stubStatus(200, "application/json", "{\"status\":\"OK\"}");
        InubitHttpClient client = client();

        RestResponse response = client.getWithoutCredentials(RestEndpoint.HEALTHCHECK, List.of(),
            Map.of());
        client.get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of());

        assertThat(response.bodyText()).contains("OK");
        wireMock.verify(getRequestedFor(urlEqualTo("/ibis/rest/healthcheck"))
            .withHeader("Authorization", absent())
            .withHeader("Accept", equalTo(ACCEPT)));
        wireMock.verify(getRequestedFor(urlEqualTo("/ibis/rest/system/info"))
            .withHeader("Authorization", equalTo("Basic " + TOKEN)));
    }

    @Test
    void getWithoutCredentialsMapsErrorsAndAcceptsStatuses() {
        stubStatus(503, "application/json", "{\"status\":\"NOT_READY\"}");
        InubitHttpClient client = client();

        assertThat(client.getWithoutCredentials(RestEndpoint.READY, List.of(), Map.of(),
            503).status())
            .isEqualTo(503);
        assertThat(errorOf(() -> client.getWithoutCredentials(RestEndpoint.READY, List.of(),
            Map.of()))
            .code()).isEqualTo(ErrorCode.UNREACHABLE);
    }

    // --- credential guard (Phase 3 review M2) ------------------------------------------------

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-01T08:00:00Z"));

    private InubitHttpClient guardedClient(CredentialGuard guard) {
        return track(new InubitHttpClient(trusted(wireMock).build(),
            Optional.of(new InubitHttpClient.Credentials(USER, password)), Optional.empty(),
            probe, scrubber, guard));
    }

    private static int authenticatedRequests() {
        return wireMock.findAll(getRequestedFor(anyUrl())
            .withHeader("Authorization", com.github.tomakehurst.wiremock.client.WireMock
                .matching("Basic .+"))).size();
    }

    @Test
    void aRejectedLoginBlocksAuthenticatedCallsForSixtySecondsWithoutNetwork() {
        stubStatus(401, "text/html", "<html>HTTP Status 401</html>");
        CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT", ID), clock);
        InubitHttpClient client = guardedClient(guard);

        assertThat(errorOf(() -> client.get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of())).code())
            .isEqualTo(ErrorCode.AUTH_FAILED);
        ToolError cached = errorOf(() -> client.get(RestEndpoint.METRICS, List.of(), Map.of()));
        clock.advance(Duration.ofSeconds(59));
        ToolError stillCached = errorOf(() -> client.get(RestEndpoint.METRICS, List.of(),
            Map.of()));

        assertThat(cached.code()).isEqualTo(ErrorCode.AUTH_FAILED);
        assertThat(cached.message()).contains("not retried for 60 s");
        assertThat(stillCached.message()).contains("not retried for 1 s");
        assertThat(authenticatedRequests()).as("one failed login only").isEqualTo(1);

        client.getWithoutCredentials(RestEndpoint.HEALTHCHECK, List.of(), Map.of(), 401);
        assertThat(wireMock.findAll(getRequestedFor(urlEqualTo("/ibis/rest/healthcheck"))))
            .as("unauthenticated calls are not blocked").hasSize(1);

        clock.advance(Duration.ofSeconds(1));
        errorOf(() -> client.get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of()));
        assertThat(authenticatedRequests()).as("retried after the pause").isEqualTo(2);
    }

    @Test
    void concurrentUnconfirmedCallsMakeOnlyOneLoginAttempt() throws Exception {
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(401)
            .withFixedDelay(300).withBody("no")));
        InubitHttpClient client =
            guardedClient(new CredentialGuard(storeLabels("INUBIT", ID), clock));
        List<java.util.concurrent.Future<ErrorCode>> calls = new ArrayList<>();
        try (java.util.concurrent.ExecutorService executor =
            java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 5; i++) {
                calls.add(executor.submit(() ->
                    errorOf(() -> client.get(RestEndpoint.SYSTEM_INFO, List.of(),
                        Map.of())).code()));
            }
            for (java.util.concurrent.Future<ErrorCode> call : calls) {
                assertThat(call.get()).isEqualTo(ErrorCode.AUTH_FAILED);
            }
        }

        assertThat(authenticatedRequests()).isEqualTo(1);
    }

    @Test
    void successAndForbiddenConfirmTheCredentials() {
        CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT", ID), clock);
        InubitHttpClient client = guardedClient(guard);
        stubStatus(403, "text/html", "forbidden");
        errorOf(() -> client.get(RestEndpoint.METRICS, List.of(), Map.of()));
        assertThat(guard.confirmed()).as("403: authenticated, but not allowed").isTrue();

        CredentialGuard other = new CredentialGuard(storeLabels("INUBIT", ID), clock);
        stubStatus(200, "application/json", "{}");
        guardedClient(other).get(RestEndpoint.METRICS, List.of(), Map.of());
        assertThat(other.confirmed()).isTrue();
    }

    @Test
    void otherFailuresNeitherConfirmNorBlock() {
        CredentialGuard guard = new CredentialGuard(storeLabels("INUBIT", ID), clock);
        InubitHttpClient client = guardedClient(guard);
        stubStatus(500, "text/html", "boom");

        errorOf(() -> client.get(RestEndpoint.METRICS, List.of(), Map.of()));
        errorOf(() -> client.get(RestEndpoint.METRICS, List.of(), Map.of()));

        assertThat(guard.confirmed()).isFalse();
        assertThat(authenticatedRequests()).isEqualTo(2);
    }

    @Test
    void queryParametersAreEncodedInOrder() {
        stubStatus(200, "application/xml", "<ModelList/>");
        Map<String, String> query = new LinkedHashMap<>();
        query.put("user", "OWNERS Group&co");
        query.put("deep", "true");

        client().get(RestEndpoint.MODELS, List.of(), query);

        wireMock.verify(getRequestedFor(
            urlEqualTo("/ibis/rest/model/models?user=OWNERS%20Group%26co&deep=true")));
    }

    @Test
    void pathSegmentsCanBeEncoded() {
        assertThat(InubitHttpClient.encodePathSegment("OWNERS BPD/Ä?x"))
            .isEqualTo("OWNERS%20BPD%2F%C3%84%3Fx");
    }

    @Test
    void postSendsTheBodyWithItsContentType() {
        stubStatus(200, "application/json", "{\"queueLog\":{\"total\":0}}");
        String body = "<logRequest><startIndex>0</startIndex><noOfItems>5</noOfItems>"
            + "</logRequest>";

        RestResponse response = client().post(RestEndpoint.LOG, List.of("queueLog"),
            Map.of("format", "json"), body, "application/xml");

        assertThat(response.bodyText()).contains("queueLog");
        wireMock.verify(postRequestedFor(urlPathEqualTo("/ibis/rest/log/queueLog"))
            .withQueryParam("format", equalTo("json"))
            .withHeader("Content-Type", equalTo("application/xml"))
            .withHeader("Authorization", equalTo("Basic " + TOKEN))
            .withHeader("Accept", equalTo(ACCEPT))
            .withRequestBody(equalToXml(body)));
    }

    @Test
    void unauthorizedWithATomcatPageIsAuthFailedWithoutParsingTheBody() throws IOException {
        stubStatus(401, "text/html;charset=utf-8", "<html><head><title>HTTP Status 401 –"
            + " Unauthorized</title></head><body><h1>HTTP Status 401 – Unauthorized</h1>"
            + "<p>Tomcat page</p></body></html>");

        ToolError error = errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of()));

        assertThat(error.code()).isEqualTo(ErrorCode.AUTH_FAILED);
        assertThat(error.excerpt()).isEmpty();
        assertThat(error.toString()).doesNotContain("Tomcat page");
        // Phase 3 re-review N5: the concrete variables of this server, like the guard's message
        // feature 011 (T016): the credential store entries, no restart needed
        assertThat(error.nextStep()).contains("INUBIT_DEV_NODE1_PASSWORD",
            "INUBIT_DEV_PASSWORD", "INUBIT_DEV_NODE1_USERNAME", "no restart is needed");
        assertThat(error.nextStep()).doesNotContain("<STAGE>", "<SERVER>");
    }

    @Test
    void forbiddenIsMapped() {
        stubStatus(403, "text/html", "<html>forbidden</html>");

        assertThat(errorOf(() -> client().get(RestEndpoint.METRICS, List.of(), Map.of())).code())
            .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void notFoundIsMapped() {
        stubStatus(404, "text/html", "<html>not found</html>");

        assertThat(errorOf(() -> client().get(RestEndpoint.MODEL_BY_NAME, List.of("x"), Map.of()))
            .code()).isEqualTo(ErrorCode.NOT_FOUND);
    }

    /** Feature 009 T007 (research D-10): a resource 404 stays NOT_FOUND, no stale trigger. */
    @Test
    void notFoundOfAResourceRequestIsMapped() {
        stubStatus(404, "text/html", "<html>not found</html>");

        assertThat(errorOf(() -> client().get(RestEndpoint.MODEL_BY_NAME, List.of("x"), Map.of(),
            InubitHttpClient.ResourceKind.RESOURCE)).code()).isEqualTo(ErrorCode.NOT_FOUND);
    }

    /** Feature 009 T007 (research D-10): a fixed endpoint that is missing is another version. */
    @Test
    void notFoundOfAnEndpointRequestIsAnUnexpectedResponse() {
        stubStatus(404, "text/html", "<html>not found</html>");

        ToolError get = errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of(),
            InubitHttpClient.ResourceKind.ENDPOINT));
        ToolError post = errorOf(() -> client().post(RestEndpoint.LOG, List.of("queueLog"),
            Map.of("format", "json"), "<logRequest/>", "application/xml",
            InubitHttpClient.ResourceKind.ENDPOINT));

        for (ToolError error : List.of(get, post)) {
            assertThat(error.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
            assertThat(error.message()).contains("endpoint not found",
                "the node may run another INUBIT version", "(HTTP 404)");
        }
        assertThat(get.message()).contains("GET /ibis/rest/system/info");
        assertThat(post.message()).contains("POST /ibis/rest/log/queueLog");
    }

    /** Feature 012 T011 (FR-003): only a 404 of an endpoint request is a missing endpoint. */
    @Test
    void onlyNotFoundOfAnEndpointRequestIsMarkedAsAMissingEndpoint() {
        stubStatus(404, "text/html", "<html>not found</html>");

        assertThatThrownBy(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of(),
            InubitHttpClient.ResourceKind.ENDPOINT))
            .isInstanceOf(InubitHttpClient.EndpointMissing.class);
        assertThatThrownBy(() -> client().get(RestEndpoint.MODEL_BY_NAME, List.of("x"), Map.of(),
            InubitHttpClient.ResourceKind.RESOURCE))
            .isNotInstanceOf(InubitHttpClient.EndpointMissing.class);

        stubStatus(500, "text/html", "<html>boom</html>");

        assertThatThrownBy(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of(),
            InubitHttpClient.ResourceKind.ENDPOINT))
            .isInstanceOf(ToolErrorException.class)
            .isNotInstanceOf(InubitHttpClient.EndpointMissing.class);
    }

    @Test
    void anAcceptedNotFoundOfAnEndpointRequestIsReturned() {
        stubStatus(404, "text/html", "<html>not found</html>");

        assertThat(client().get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of(),
            InubitHttpClient.ResourceKind.ENDPOINT, 404).status()).isEqualTo(404);
    }

    @Test
    void serviceUnavailableIsMaintenanceModeWhenTheProbeSaysSo() {
        stubStatus(503, "text/html", "<html>Service Unavailable</html>");
        AtomicInteger probes = new AtomicInteger();
        probe = () -> {
            probes.incrementAndGet();
            return Optional.of(true);
        };

        assertThat(errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of())).code())
            .isEqualTo(ErrorCode.MAINTENANCE_MODE);
        assertThat(probes).hasValue(1);
    }

    @Test
    void serviceUnavailableWithoutMaintenanceIsUnreachableWithAnExcerpt() {
        stubStatus(503, "text/html", "<html><body>Service Unavailable " + PASSWORD
            + "</body></html>");
        probe = () -> Optional.of(false);

        ToolError error = errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of()));

        assertThat(error.code()).isEqualTo(ErrorCode.UNREACHABLE);
        assertThat(error.likelyCause()).isEqualTo("INUBIT answered 503: starting up,"
            + " overloaded, or behind a proxy that is not serving");
        assertThat(error.nextStep()).isEqualTo("run get_health");
        assertThat(error.excerpt()).contains("Service Unavailable ***");
    }

    @Test
    void serviceUnavailableIsUnreachableWhenTheProbeFailsOrKnowsNothing() {
        stubStatus(503, "text/html", "<html>Service Unavailable</html>");

        probe = () -> {
            throw new IllegalStateException("probe broke");
        };
        assertThat(errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of())).code())
            .isEqualTo(ErrorCode.UNREACHABLE);
        probe = Optional::empty;
        assertThat(errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of())).code())
            .isEqualTo(ErrorCode.UNREACHABLE);
    }

    @Test
    void otherStatusesDoNotAskTheMaintenanceProbe() {
        stubStatus(500, "text/html", "<html>boom</html>");
        probe = () -> {
            throw new AssertionError("must not be called");
        };

        assertThat(errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of())).code())
            .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
    }

    @Test
    void responsesAboveTheBodyLimitAreRejected() {
        stubStatus(200, "application/json", "x".repeat(10_000));
        InubitHttpClient client = track(new InubitHttpClient(trusted(wireMock).build(),
            Optional.empty(), Optional.empty(), MaintenanceProbe.NONE, scrubber, 1024));

        ToolError error = errorOf(() -> client.get(RestEndpoint.MODEL_EXPORT,
            List.of("systemLog"), Map.of()));

        assertThat(error.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(error.message()).contains("too large");
        assertThat(InubitHttpClient.MAX_BODY_BYTES).isEqualTo(64L << 20);
    }

    @Test
    void responsesWithinTheBodyLimitAreReturned() {
        stubStatus(200, "application/json", "x".repeat(1024));
        InubitHttpClient client = track(new InubitHttpClient(trusted(wireMock).build(),
            Optional.empty(), Optional.empty(), MaintenanceProbe.NONE, scrubber, 1024));

        assertThat(client.get(RestEndpoint.MODEL_EXPORT, List.of("systemLog"),
            Map.of()).body()).hasSize(1024);
    }

    private static byte[] gzip(byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(out)) {
            zip.write(content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private static void stubEncoded(String encoding, byte[] body) {
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/zip")
            .withHeader("Content-Encoding", encoding).withBody(body)));
    }

    @Test
    void aGzipEncodedBodyIsDecoded() throws IOException {
        // INUBIT 9.0.10 sends the model export gzip-encoded although no Accept-Encoding was sent
        // (live check 2026-11-11, feature 017 F-3)
        byte[] archive = fixture("model_export_sample.zip");
        stubEncoded("gzip", gzip(archive));

        RestResponse response = client().get(RestEndpoint.MODEL_EXPORT, List.of("Workflow-0101"),
            Map.of(),
            InubitHttpClient.MediaRange.ANY);

        assertThat(response.body()).isEqualTo(archive);
        assertThat(response.contentType()).contains("application/zip");
    }

    @Test
    void theContentEncodingIsReadCaseInsensitivelyAndXGzipCounts() throws IOException {
        byte[] archive = fixture("model_export_sample.zip");
        for (String encoding : List.of("GZIP", "x-gzip", " gzip ")) {
            wireMock.resetAll();
            stubEncoded(encoding, gzip(archive));

            assertThat(client().get(RestEndpoint.MODEL_EXPORT, List.of("Workflow-0101"),
                Map.of()).body())
                .as(encoding).isEqualTo(archive);
        }
    }

    @Test
    void anIdentityOrUnknownContentEncodingLeavesTheBodyAsReceived() {
        byte[] body = "PK-not-really".getBytes(StandardCharsets.UTF_8);
        for (String encoding : List.of("identity", "br")) {
            wireMock.resetAll();
            stubEncoded(encoding, body);

            assertThat(client().get(RestEndpoint.MODEL_EXPORT, List.of("Workflow-0101"),
                Map.of()).body())
                .as(encoding).isEqualTo(body);
        }
    }

    @Test
    void aGzipEncodedErrorBodyIsDecodedForTheExcerpt() {
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(500)
            .withHeader("Content-Type", "text/plain").withHeader("Content-Encoding", "gzip")
            .withBody(gzip("Internal INUBIT error".getBytes(StandardCharsets.UTF_8)))));

        ToolError error = errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of()));

        assertThat(error.excerpt()).hasValueSatisfying(excerpt ->
            assertThat(excerpt).contains("Internal INUBIT error"));
    }

    @Test
    void aGzipEncodedBodyAboveTheBodyLimitIsRejected() {
        // the bound applies to the decoded size, so a small compressed body cannot expand freely
        stubEncoded("gzip", gzip(new byte[10_000]));
        InubitHttpClient client = track(new InubitHttpClient(trusted(wireMock).build(),
            Optional.empty(), Optional.empty(), MaintenanceProbe.NONE, scrubber, 1024));

        ToolError error = errorOf(() -> client.get(RestEndpoint.MODEL_EXPORT,
            List.of("Workflow-0101"),
            Map.of()));

        assertThat(error.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(error.message()).contains("too large");
    }

    @Test
    void aCorruptGzipBodyIsAnUnexpectedResponse() {
        stubEncoded("gzip", "not gzip at all".getBytes(StandardCharsets.UTF_8));

        ToolError error = errorOf(() -> client().get(RestEndpoint.MODEL_EXPORT,
            List.of("Workflow-0101"),
            Map.of()));

        assertThat(error.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(error.message()).contains("gzip").contains("/ibis/rest/model/export/");
    }

    @Test
    void aSecretAcrossTheExcerptWindowBoundaryIsStillScrubbed() {
        // tags fill the first ~4 KB, so after stripping, the text at the 4 KB cut lands at the
        // start of the excerpt; the password straddles that cut
        String tags = "<b></b>".repeat(584);
        String body = tags + "x".repeat(4096 - tags.length() - 6) + "ab " + PASSWORD + " tail";
        stubStatus(500, "text/html", body);

        ToolError error = errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of()));

        assertThat(error.excerpt()).hasValueSatisfying(excerpt -> assertThat(excerpt)
            .contains("ab").doesNotContain(PASSWORD.substring(0, 3)));
    }

    /**
     * A Bearer token that starts before the 4 KB cut of the excerpt window and ends after it: the
     * window is masked together with its overlap, so no prefix of the token survives the cut.
     */
    @Test
    void aFreeTextSecretAcrossTheExcerptWindowBoundaryIsMaskedAsAWhole() {
        // tags fill most of the first 4 KB, so after stripping, the cut lands in the excerpt
        String tags = "<b></b>".repeat(570);
        String body = tags + "x".repeat(4096 - tags.length() - 23) + " sent Bearer "
            + TestSecrets.FREE_TEXT_BEARER + " tail";
        stubStatus(500, "text/html", body);

        ToolError error = errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of()));

        assertThat(error.excerpt()).hasValueSatisfying(excerpt -> assertThat(excerpt)
            .contains("sent Bearer").doesNotContain(TestSecrets.FREE_TEXT_BEARER.substring(0, 6)));
    }

    /**
     * A long secret early in the body is masked to a short placeholder, so the masked window is
     * shorter than {@value InubitHttpClient#EXCERPT_WINDOW} chars; a token cut at the raw window
     * edge (window plus overlap) must still not reach the excerpt in part.
     */
    @Test
    void aTokenCutAtTheRawWindowEdgeDoesNotSurviveWhenMaskingShortensTheWindow() {
        String head = "<html><body><p password=\"" + "A".repeat(1000) + "\"></p>";
        String tags = "<b></b>".repeat((4593 - head.length()) / 7);
        String body = head + tags + " ".repeat(4593 - head.length() - tags.length())
            + " Bearer abcdefghijklmnopqrstuvwxyz0123456789 tail";
        assertThat(body.indexOf(" Bearer ")).isEqualTo(4593);
        stubStatus(500, "text/html", body);

        ToolError error = errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of()));

        assertThat(error.excerpt()).hasValueSatisfying(excerpt -> assertThat(excerpt)
            .doesNotContain("abcdefg", "AAAAAAAA"));
    }

    /**
     * Free-text secrets in error bodies of each form (HTML, XML, the 9.0 JSON message, plain
     * text) are masked in the excerpt after the registered ones are scrubbed.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "500|text/html|<html><body><h1>Error</h1><p>Odd %s for %s</p></body></html>",
        "400|application/xml|<error><message>Odd %s for %s</message></error>",
        "502|application/json|{\"statusCode\": 502, \"message\": \"Odd %s for %s\"}",
        "503|text/plain|Odd %s for %s"})
    void freeTextSecretsInAnErrorBodyAreMaskedInTheExcerpt(int status, String type,
        String template) {
        stubStatus(status, type, template.formatted(TestSecrets.FREE_TEXT_SECRETS, PASSWORD));

        ToolError error = errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of()));

        assertThat(error.excerpt()).hasValueSatisfying(excerpt -> {
            assertThat(excerpt).contains("Odd password=${secret:data.password} pwd=",
                "sent Bearer ${secret:authorization}", ";user=app;password=${secret:",
                "jdbc:postgresql://app:${secret:authorization}@db.example.test", " for ***");
            TestSecrets.assertNoLeak(excerpt);
            assertThat(excerpt).doesNotContain(PASSWORD);
        });
    }

    @Test
    void trustStoreProblemsInTheConstructorNameTheServer() {
        ToolError missing = errorOf(() -> client(TestNodeConfig.node()
            .baseUrl("https://localhost:1").trustStore(Path.of("/no/such/trust.p12")).build()));
        ToolError badPin = errorOf(() -> client(TestNodeConfig.node()
            .baseUrl("https://localhost:1").trustStore(CERTS.trustStore()).pin("xyz").build()));

        assertThat(missing.code()).isEqualTo(ErrorCode.TLS_ERROR);
        assertThat(badPin.code()).isEqualTo(ErrorCode.TLS_ERROR);
        assertThat(badPin.message()).contains("pinnedCertificateSha256");
    }

    @Test
    void acceptedStatusesAreReturnedInsteadOfMapped() {
        stubStatus(503, "application/json", "{\"status\":\"NOT_READY\",\"message\":\"m\"}");

        RestResponse response = client().get(RestEndpoint.READY, List.of(), Map.of(), 503);

        assertThat(response.status()).isEqualTo(503);
        assertThat(response.bodyText()).contains("NOT_READY");
    }

    @Test
    void otherStatusesAreUnexpectedResponsesWithAScrubbedBoundedExcerpt() throws IOException {
        String html = new String(fixture("log_processLog.html"), StandardCharsets.UTF_8)
            .replace("[message 1]", "echo " + PASSWORD + " " + TOKEN)
            + "x".repeat(2000);
        stubStatus(500, "text/html;charset=UTF-8", html);

        ToolError error = errorOf(() -> client().get(RestEndpoint.MODEL_EXPORT,
            List.of("processLog"), Map.of("format", "json")));

        assertThat(error.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(error.message()).contains("500");
        assertThat(error.excerpt()).hasValueSatisfying(excerpt -> {
            assertThat(excerpt).hasSizeLessThanOrEqualTo(ToolError.MAX_EXCERPT_LENGTH)
                .contains("DBConnectorFieldNotFoundInAvailableNames", "echo ***")
                .doesNotContain("<p", PASSWORD, TOKEN);
        });
    }

    @Test
    void redirectsAreNotFollowed() {
        wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(302)
            .withHeader("Location", "https://localhost:" + wireMock.httpsPort() + "/login")));

        assertThat(errorOf(() -> client().get(RestEndpoint.SYSTEM_INFO, List.of(),
            Map.of())).code())
            .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        wireMock.verify(0, getRequestedFor(urlEqualTo("/login")));
    }

    @Test
    void theConfiguredTimeoutYieldsTimeout() {
        wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withFixedDelay(3000)
            .withBody("late")));
        InubitHttpClient client = client(trusted(wireMock).timeout(Duration.ofMillis(300))
            .build());
        long start = System.nanoTime();

        ToolError error = errorOf(() -> client.get(RestEndpoint.SYSTEM_INFO, List.of(), Map.of()));

        assertThat(error.code()).isEqualTo(ErrorCode.TIMEOUT);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void connectionRefusedIsUnreachable() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        InubitHttpClient client = client(TestNodeConfig.node()
            .baseUrl("https://127.0.0.1:" + port).trustStore(CERTS.trustStore()).build());

        assertThat(errorOf(() -> client.get(RestEndpoint.HEALTHCHECK, List.of(), Map.of())).code())
            .isEqualTo(ErrorCode.UNREACHABLE);
    }

    // --- connection never opened (feature 022, research D-29) ----------------------------------

    @Test
    void aRefusedConnectionWasNeverOpened() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        InubitHttpClient client = client(TestNodeConfig.node()
            .baseUrl("https://127.0.0.1:" + port).trustStore(CERTS.trustStore()).build());

        assertThatThrownBy(() -> client.get(RestEndpoint.HEALTHCHECK, List.of(), Map.of()))
            .isInstanceOf(NotConnectedException.class);
    }

    @Test
    void aRejectedCertificateLeavesTheConnectionUnopened() {
        InubitHttpClient client = client(TestNodeConfig.node()
            .baseUrl("https://localhost:" + wireMock.httpsPort()).build()); // JVM default trust

        assertThatThrownBy(() -> client.get(RestEndpoint.HEALTHCHECK, List.of(), Map.of()))
            .isInstanceOf(NotConnectedException.class);
    }

    @Test
    void aTimeoutAfterSendingHadAnOpenConnection() {
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withFixedDelay(3_000)));
        InubitHttpClient client = client(trusted(wireMock).timeout(Duration.ofMillis(500))
            .build());

        assertThatThrownBy(() -> client.get(RestEndpoint.HEALTHCHECK, List.of(), Map.of()))
            .isInstanceOfSatisfying(ToolErrorException.class,
                e -> assertThat(e.error().code()).isEqualTo(ErrorCode.TIMEOUT))
            .isNotInstanceOf(NotConnectedException.class);
        wireMock.verify(getRequestedFor(anyUrl()));
    }

    @Test
    void unknownHostIsUnreachable() {
        // .invalid never resolves (RFC 6761); a slow resolver may hit the timeout instead
        InubitHttpClient client = client(TestNodeConfig.node()
            .baseUrl("https://no-such-host.invalid:8443").trustStore(CERTS.trustStore())
            .timeout(Duration.ofSeconds(3)).build());

        assertThat(errorOf(() -> client.get(RestEndpoint.HEALTHCHECK, List.of(), Map.of())).code())
            .isIn(ErrorCode.UNREACHABLE, ErrorCode.TIMEOUT);
    }

    @Test
    void untrustedCertificateIsATlsError() {
        InubitHttpClient client = client(TestNodeConfig.node()
            .baseUrl("https://localhost:" + wireMock.httpsPort()).build()); // JVM default trust

        assertThat(errorOf(() -> client.get(RestEndpoint.HEALTHCHECK, List.of(), Map.of())).code())
            .isEqualTo(ErrorCode.TLS_ERROR);
    }

    @Test
    void pinMismatchIsATlsError() {
        InubitHttpClient client = client(trusted(wireMock)
            .pin(TestCertificates.fingerprint(CERTS.selfsignedCertificate())).build());

        assertThat(errorOf(() -> client.get(RestEndpoint.HEALTHCHECK, List.of(), Map.of())).code())
            .isEqualTo(ErrorCode.TLS_ERROR);
    }

    @Test
    void selfsignedCertificateWorksOnlyWithDisabledHostnameVerificationAndThePin() {
        WireMockServer selfsigned = httpsServer(CERTS.selfsignedKeyStore());
        try {
            selfsigned.stubFor(get(anyUrl()).willReturn(aResponse().withBody("{}")));
            String baseUrl = "https://localhost:" + selfsigned.httpsPort();
            String pin = TestCertificates.fingerprint(CERTS.selfsignedCertificate());
            InubitHttpClient strict = client(TestNodeConfig.node().baseUrl(baseUrl)
                .trustStore(CERTS.trustStore()).pin(pin).build());
            InubitHttpClient relaxed = client(TestNodeConfig.node().baseUrl(baseUrl)
                .trustStore(CERTS.trustStore()).disableHostnameVerification(pin).build());

            assertThat(errorOf(() -> strict.get(RestEndpoint.HEALTHCHECK, List.of(),
                Map.of())).code())
                .isEqualTo(ErrorCode.TLS_ERROR);
            assertThat(relaxed.get(RestEndpoint.HEALTHCHECK, List.of(),
                Map.of()).status()).isEqualTo(200);
        } finally {
            selfsigned.stop();
        }
    }

    /**
     * Feature 014 T010: a marked stage whose two servers present different certificates. Both
     * servers share the stage's trust store (holding both certificates) and each has its own node
     * pin, as {@code EffectiveNodeConfig.resolve} yields for a stage without a group pin.
     */
    @Test
    void eachServerOfAStageWithDistinctCertificatesChecksItsOwnPin() {
        WireMockServer serverB = httpsServer(CERTS.selfsignedKeyStore());
        try {
            wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withBody("{}")));
            serverB.stubFor(get(anyUrl()).willReturn(aResponse().withBody("{}")));
            String pinA = TestCertificates.fingerprint(CERTS.localhostCertificate());
            String pinB = TestCertificates.fingerprint(CERTS.selfsignedCertificate());

            InubitHttpClient a = client(stageServer("int/a", wireMock, false, pinA));
            InubitHttpClient b = client(stageServer("int/b", serverB, true, pinB));

            assertThat(a.get(RestEndpoint.HEALTHCHECK, List.of(),
                Map.of()).status()).isEqualTo(200);
            assertThat(b.get(RestEndpoint.HEALTHCHECK, List.of(),
                Map.of()).status()).isEqualTo(200);
        } finally {
            serverB.stop();
        }
    }

    @Test
    void aServerPresentingTheOtherServersCertificateFailsOnlyThePin() {
        WireMockServer serverB = httpsServer(CERTS.selfsignedKeyStore());
        try {
            wireMock.stubFor(get(anyUrl()).willReturn(aResponse().withBody("{}")));
            serverB.stubFor(get(anyUrl()).willReturn(aResponse().withBody("{}")));
            String pinA = TestCertificates.fingerprint(CERTS.localhostCertificate());
            String pinB = TestCertificates.fingerprint(CERTS.selfsignedCertificate());

            // each server's address now presents the other server's certificate
            InubitHttpClient a = client(stageServer("int/a", wireMock, false, pinB));
            InubitHttpClient b = client(stageServer("int/b", serverB, true, pinA));

            for (var entry : Map.of("int/a", a, "int/b", b).entrySet()) {
                ToolError error = stageErrorOf(NodeId.parse(entry.getKey()),
                    () -> entry.getValue().get(RestEndpoint.HEALTHCHECK, List.of(), Map.of()));
                assertThat(error.code()).isEqualTo(ErrorCode.TLS_ERROR);
                assertThat(error.message())
                    .contains("(CertificateException)")
                    .doesNotContain("CertPathValidatorException");
            }
            assertThat(wireMock.getAllServeEvents()).isEmpty();
            assertThat(serverB.getAllServeEvents()).isEmpty();
        } finally {
            serverB.stop();
        }
    }

    /**
     * A server of the marked stage {@code int}: the shared trust store and the server's own pin;
     * the self-signed server (no matching host name) runs with hostname verification off, so only
     * the pin decides.
     */
    private static EffectiveNodeConfig stageServer(String id, WireMockServer server,
        boolean disableHostnameVerification, String pin) {
        TestNodeConfig config = TestNodeConfig.node().id(id)
            .baseUrl("https://localhost:" + server.httpsPort())
            .trustStore(CERTS.trustStore());
        return (disableHostnameVerification
            ? config.disableHostnameVerification(pin) : config.pin(pin)).build();
    }

    private ToolError stageErrorOf(NodeId node, Runnable call) {
        try {
            call.run();
        } catch (ToolErrorException e) {
            assertThat(e.error().toString() + e.getMessage()).doesNotContain(PASSWORD, TOKEN);
            assertThat(e.error().node()).contains(node);
            return e.error();
        }
        throw new AssertionError("expected a ToolErrorException for " + node);
    }

    @Test
    void createUsesTheResolvedCredentials() {
        stubStatus(200, "application/json", "{}");
        EffectiveNodeConfig config = trusted(wireMock).build();
        NodeCredentials credentials = new NodeCredentials(ID,
            Optional.of(new SourcedValue<>(USER, "INUBIT_DEV_USERNAME")),
            Optional.of(new SourcedValue<>(password, "INUBIT_DEV_PASSWORD")),
            Optional.empty(), Optional.empty());

        track(InubitHttpClient.create(config, credentials, MaintenanceProbe.NONE, scrubber))
            .get(RestEndpoint.METRICS, List.of(), Map.of());

        wireMock.verify(getRequestedFor(urlEqualTo("/ibis/rest/metrics"))
            .withHeader("Authorization", equalTo("Basic " + TOKEN)));
    }

    @Test
    void toStringRevealsNoCredentials() {
        assertThat(client().toString()).doesNotContain(PASSWORD, TOKEN);
        assertThat(new InubitHttpClient.Credentials(USER, password).toString())
            .doesNotContain(PASSWORD);
    }
}
