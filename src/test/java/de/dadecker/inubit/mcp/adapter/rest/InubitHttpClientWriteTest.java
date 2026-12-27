package de.dadecker.inubit.mcp.adapter.rest;

import static com.github.tomakehurst.wiremock.client.WireMock.aMultipart;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.binaryEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.rest.InubitHttpClient.JsonBody;
import de.dadecker.inubit.mcp.adapter.rest.InubitHttpClient.ResourceKind;
import de.dadecker.inubit.mcp.adapter.rest.RestEndpoint.Method;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.port.WriteLock;
import de.dadecker.inubit.mcp.infra.Secret;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.RecordingWriteLock;
import de.dadecker.inubit.mcp.testing.TestPermits;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;

/**
 * Feature 022 T078 (research D-8): PUT, DELETE and POST with a JSON or multipart body. No PUT or
 * DELETE endpoint exists yet, so these two are sent through the package-private
 * {@code write}.
 */
@Timeout(60)
class InubitHttpClientWriteTest {

    private static final NodeId NODE = NodeId.parse("dev/node1");
    private static final String THING = "/ibis/rest/test/thing";
    private static final String READY_OFF = "/ibis/rest/ready/off";

    private static WireMockServer wireMock;

    private final SecretScrubber scrubber = new SecretScrubber();
    private final RecordingWriteLock lock = new RecordingWriteLock(new WriteLock() {
        @Override
        public <T> T handOff(WritePermit permit,
            Function<Optional<InubitVersion>, T> action) {
            return action.apply(Optional.empty());
        }
    });
    private InubitHttpClient client;

    @TempDir
    Path directory;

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
        client = new InubitHttpClient(TestNodeConfig.node().id(NODE.value())
            .baseUrl("https://localhost:" + wireMock.httpsPort())
            .timeout(Duration.ofSeconds(30))
            .trustStore(TestCertificates.get().trustStore()).build(),
            Optional.of(new InubitHttpClient.Credentials("jdoe",
                scrubber.register(TestSecrets.CONFIGURED_PASSWORD))),
            Optional.empty(), MaintenanceProbe.NONE, scrubber);
    }

    @AfterEach
    void close() {
        client.close();
    }

    private static WritePermit permit() {
        return TestPermits.of(NODE, Capability.SERVER_OPERATION);
    }

    private static void answer(int status, String body) {
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(status)
            .withBody(body)));
    }

    private RestResponse put(InubitHttpClient.Body body) {
        return client.write(Method.PUT, THING, Map.of(), Optional.of(body),
            ResourceKind.RESOURCE, permit(), lock);
    }

    @Test
    void putSendsTheJsonBodyWithCredentialsInsideTheWriteLock() {
        answer(200, "{}");

        RestResponse response = put(new JsonBody("{\"name\":\"acme\"}"));

        assertThat(response.status()).isEqualTo(200);
        assertThat(lock.permits()).containsExactly(permit());
        wireMock.verify(1, putRequestedFor(urlEqualTo(THING))
            .withHeader("Content-Type", equalTo("application/json"))
            .withHeader("Authorization", matching("Basic .+"))
            .withRequestBody(equalToJson("{\"name\":\"acme\"}")));
    }

    @Test
    void deleteSendsTheQueryAndNoBody() {
        answer(200, "");

        client.write(Method.DELETE, THING, Map.of("name", "a b"), Optional.empty(),
            ResourceKind.RESOURCE, permit(), lock);

        assertThat(lock.permits()).hasSize(1);
        wireMock.verify(1, deleteRequestedFor(urlEqualTo(THING + "?name=a%20b"))
            .withHeader("Content-Type", absent()));
        assertThat(wireMock.getAllServeEvents().getFirst().getRequest().getBody()).isEmpty();
    }

    @Test
    void postSendsAJsonBodyToItsEndpoint() {
        answer(200, "");

        client.post(RestEndpoint.READY_SWITCH, List.of("off"), Map.of(),
            new JsonBody("{\"a\":1}"), ResourceKind.ENDPOINT, permit(), lock);

        wireMock.verify(1, postRequestedFor(urlEqualTo(READY_OFF))
            .withRequestBody(equalToJson("{\"a\":1}")));
        assertThat(lock.permits()).hasSize(1);
    }

    @Test
    void aPermitOfAnotherNodeSendsNothing() {
        assertThatThrownBy(() -> client.write(Method.DELETE, THING, Map.of(), Optional.empty(),
            ResourceKind.RESOURCE,
            TestPermits.of("dev/node2", Capability.SERVER_OPERATION), lock))
            .isInstanceOf(IllegalArgumentException.class);

        wireMock.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void everyVerbRefusesAnEndpointOfAnotherMethod() {
        JsonBody body = new JsonBody("{}");

        assertRefused(Method.GET,
            () -> client.get(RestEndpoint.LOG, List.of("systemLog"), Map.of()));
        assertRefused(Method.GET, () -> client.get(RestEndpoint.LOG, List.of("systemLog"),
            Map.of(), InubitHttpClient.MediaRange.ANY));
        assertRefused(Method.GET, () -> client.getWithoutCredentials(RestEndpoint.READY_SWITCH,
            List.of("off"), Map.of()));
        assertRefused(Method.POST,
            () -> client.post(RestEndpoint.READY, List.of(), Map.of(), "x", "text/plain"));
        assertRefused(Method.POST,
            () -> client.post(RestEndpoint.READY, List.of(), permit(), lock));
        assertRefused(Method.POST, () -> client.post(RestEndpoint.READY, List.of(), Map.of(),
            body, ResourceKind.RESOURCE, permit(), lock));
        assertRefused(Method.PUT, () -> client.put(RestEndpoint.READY, List.of(), Map.of(), body,
            ResourceKind.RESOURCE, permit(), lock));
        assertRefused(Method.DELETE, () -> client.delete(RestEndpoint.READY, List.of(), Map.of(),
            ResourceKind.RESOURCE, permit(), lock));
        wireMock.verify(0, anyRequestedFor(anyUrl()));
    }

    private static void assertRefused(Method verb, ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(IllegalArgumentException.class)
            .hasMessageEndingWith("endpoint, not " + verb);
    }

    @Test
    void aMultipartRequestCarriesTheFieldsAndTheFile() throws IOException {
        answer(200, "");
        byte[] content = "<users><user name=\"acme\"/></users>\r\n--x"
            .getBytes(StandardCharsets.UTF_8);
        Path file = Files.write(directory.resolve("users.xml"), content);

        try (FileChannel channel = FileChannel.open(file)) {
            put(new Multipart().field("group", "globex ä")
                .field("password", Secret.of(TestSecrets.SECRET_ENTRY_VALUE))
                .file("file", "us\"ers\r\n.xml", channel, content.length, sha256(content),
                    "application/xml"));
        }

        wireMock.verify(1, putRequestedFor(urlEqualTo(THING))
            .withHeader("Content-Type", matching("multipart/form-data; boundary=.+"))
            .withHeader("Content-Length", matching("[0-9]+"))
            .withRequestBodyPart(aMultipart().withName("group")
                .withBody(equalTo("globex ä")).build())
            .withRequestBodyPart(aMultipart().withName("password")
                .withBody(equalTo(TestSecrets.SECRET_ENTRY_VALUE)).build())
            .withRequestBodyPart(aMultipart().withName("file")
                .withHeader("Content-Type", equalTo("application/xml"))
                .withHeader("Content-Disposition", containing("filename=\"us%22ers%0D%0A.xml\""))
                .withBody(binaryEqualTo(content)).build()));
    }

    @Test
    void aFiftyMebibyteFileIsSentCompletely() throws IOException {
        answer(200, "");
        byte[] content = new byte[50 << 20];
        new Random(22).nextBytes(content);
        Path file = Files.write(directory.resolve("library.zip"), content);

        try (FileChannel channel = FileChannel.open(file)) {
            put(new Multipart().file("file", "library.zip", channel, content.length,
                sha256(content), "application/zip"));
        }

        wireMock.verify(1, putRequestedFor(urlEqualTo(THING)).withRequestBodyPart(
            aMultipart().withName("file").withBody(binaryEqualTo(content)).build()));
    }

    @Test
    void aFileIsReadOnlyAsFarAsTheBodyIsAskedFor() throws Exception {
        int size = 50 << 20;
        byte[] content = new byte[size];
        Path file = Files.write(directory.resolve("library.zip"), content);

        try (CountingChannel channel = new CountingChannel(FileChannel.open(file))) {
            FewBuffers consumer = new FewBuffers(4);
            new Multipart()
                .file("file", "library.zip", channel, size, sha256(content), "application/zip")
                .publisher().subscribe(consumer);

            assertThat(consumer.received.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(channel.bytesRead).isBetween(1L, 1L << 20);
            consumer.subscription.cancel();
        }
    }

    @Test
    void aFileThatCannotBeReadIsReportedAsALocalProblem() throws IOException {
        answer(200, "");
        Path file = Files.write(directory.resolve("license.lic"), new byte[1024]);
        FileChannel closed = FileChannel.open(file);
        closed.close();

        ToolError error = errorOf(() -> put(new Multipart()
            .file("file", "license.lic", closed, 1024, "unchecked", "text/plain")));

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(error.message()).contains("license.lic", "could not be read");
    }

    @ParameterizedTest
    @CsvSource({"changed, was changed", "shortened, became shorter"})
    void aFileThatNoLongerMatchesIsNotSentCompletely(String change, String reason)
        throws IOException {
        answer(200, "");
        byte[] content = new byte[1 << 20];
        Path file = Files.write(directory.resolve("license.lic"), content);
        String checked = sha256(content);
        if (change.equals("changed")) {
            content[content.length - 1] = 1;
            Files.write(file, content);
        } else {
            try (RandomAccessFile shorter = new RandomAccessFile(file.toFile(), "rw")) {
                shorter.setLength(1024);
            }
        }

        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            ToolError error = errorOf(() -> put(new Multipart()
                .file("file", "license.lic", channel, 1 << 20, checked, "text/plain")));

            assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
            assertThat(error.message()).contains(reason);
        }
        // WireMock never received a complete request
        assertThat(wireMock.getAllServeEvents()).allSatisfy(event -> assertThat(
            event.getRequest().getBodyAsString()).doesNotEndWith("--\r\n"));
    }

    @ParameterizedTest
    @CsvSource({"401, AUTH_FAILED", "403, FORBIDDEN", "404, NOT_FOUND", "503, UNREACHABLE"})
    void errorStatusesOfAWriteAreMapped(int status, ErrorCode code) {
        answer(status, "refused");

        ToolError error = errorOf(() -> put(new Multipart().field("name", "acme")));

        assertThat(error.code()).isEqualTo(code);
        assertThat(error.message()).contains("PUT " + THING);
    }

    @Test
    void aSecretFieldAppearsInNoLogLineErrorOrToString() {
        Secret secret = scrubber.register(TestSecrets.SECRET_ENTRY_VALUE);
        Multipart body = new Multipart().field("password", secret);
        answer(500, "echo " + TestSecrets.SECRET_ENTRY_VALUE);
        Logger logger = (Logger) LoggerFactory.getLogger("de.dadecker");
        Level level = logger.getLevel();
        ListAppender<ILoggingEvent> log = new ListAppender<>();
        log.start();
        logger.addAppender(log);
        logger.setLevel(Level.TRACE);
        try {
            ToolError error = errorOf(() -> put(body));

            TestSecrets.assertNoLeak(error.toString() + body + log.list.stream()
                .map(ILoggingEvent::getFormattedMessage).toList());
            assertThat(body.toString()).contains("password");
        } finally {
            logger.detachAppender(log);
            logger.setLevel(level);
        }
    }

    @Test
    void aJsonBodyDoesNotShowItsContent() {
        assertThat(new JsonBody("{\"password\":\"" + TestSecrets.SECRET_ENTRY_VALUE + "\"}")
            .toString()).isEqualTo("JsonBody[***]");
    }

    private static ToolError errorOf(Runnable call) {
        return catchThrowableOfType(ToolErrorException.class, call::run).error();
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Asks a body publisher for some buffers and no more. */
    private static final class FewBuffers implements Flow.Subscriber<ByteBuffer> {

        private final int demand;
        private final CountDownLatch received;
        private Flow.Subscription subscription;

        FewBuffers(int demand) {
            this.demand = demand;
            this.received = new CountDownLatch(demand);
        }

        @Override
        public void onSubscribe(Flow.Subscription newSubscription) {
            subscription = newSubscription;
            newSubscription.request(demand);
        }

        @Override
        public void onNext(ByteBuffer item) {
            received.countDown();
        }

        @Override
        public void onError(Throwable error) {
            throw new AssertionError(error);
        }

        @Override
        public void onComplete() {
            // never reached: the demand is far below the size of the body
        }
    }

    /** Records how much of the file was read. */
    private static final class CountingChannel implements SeekableByteChannel {

        private final SeekableByteChannel file;
        private long bytesRead;

        CountingChannel(SeekableByteChannel file) {
            this.file = file;
        }

        @Override
        public int read(ByteBuffer target) throws IOException {
            int count = file.read(target);
            bytesRead += Math.max(0, count);
            return count;
        }

        @Override
        public int write(ByteBuffer source) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long position() throws IOException {
            return file.position();
        }

        @Override
        public SeekableByteChannel position(long position) throws IOException {
            file.position(position);
            return this;
        }

        @Override
        public long size() throws IOException {
            return file.size();
        }

        @Override
        public SeekableByteChannel truncate(long size) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isOpen() {
            return file.isOpen();
        }

        @Override
        public void close() throws IOException {
            file.close();
        }
    }
}
