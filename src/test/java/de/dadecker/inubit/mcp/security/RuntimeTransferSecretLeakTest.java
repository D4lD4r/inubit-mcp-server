package de.dadecker.inubit.mcp.security;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.TestWiring;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.config.ConfigLoader;
import de.dadecker.inubit.mcp.config.ProfileConfig;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.GitFreeTempDir;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

/**
 * Feature 022 T073 (SC-005): the whole path of {@code transfer_runtime_data} from a loaded
 * configuration through the wired tool, service, adapter and StartCLI runner, with a fake StartCLI
 * that answers every command with planted secrets. No result, audit record or log line carries one
 * of them or the configured password.
 *
 * <p>Group {@code dev} has the run-time data opt-in but no write access, group {@code test} both.
 * The coverage list and the capability matrix are test ones: the production declarations offer the
 * tool on no version yet.
 */
@Timeout(60)
class RuntimeTransferSecretLeakTest {

    private static final String PASSWORD = TestSecrets.CONFIGURED_PASSWORD;
    private static final String ID = "11111111-2222-4333-8444-555555555501";
    private static final String PREAMBLE = "JAVA_HOME is set\nPassword: \n";
    private static final String PLANTED = TestSecrets.FREE_TEXT_SECRETS + " " + PASSWORD;
    private static final String COVERAGE = """
        # delivered-stories:
        channel\tentry\tkind\tarea\tstory\tv8_1\tv9_0\twaits
        CLI\tprocess listBlocked\tREAD\tD\tUS5\treachable:transfer_runtime_data/listBlocked\tplanned\t-
        CLI\tprocess export\tWRITE\tD\tUS5\treachable:transfer_runtime_data/export\tplanned\t-
        CLI\tprocess export --excludeModel\tWRITE\tD\tUS5\treachable:transfer_runtime_data/export\tplanned\t-
        CLI\tprocess export --filterExpression\tWRITE\tD\tUS5\treachable:transfer_runtime_data/export\tplanned\t-
        CLI\tprocess resume\tWRITE\tD\tUS5\treachable:transfer_runtime_data/resume\tplanned\t-
        CLI\tprocess deleteBlocked\tWRITE\tD\tUS5\treachable:transfer_runtime_data/deleteBlocked\tplanned\t-
        """;

    /** What one StartCLI run answers. */
    private record Reply(String stdout, String stderr, int exit) {

        static Reply of(String answer) {
            return new Reply(PREAMBLE + answer + "\n", "", 0);
        }
    }

    @TempDir(factory = GitFreeTempDir.class)
    Path temp;

    private final SecretScrubber scrubber = new SecretScrubber();
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final List<String> commands = new CopyOnWriteArrayList<>();
    private final Map<String, Reply> answers = new LinkedHashMap<>();
    private Level previousLevel;
    private TestWiring wiring;
    private McpTestClient client;

    @BeforeEach
    void setUp() throws IOException {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        logs.setContext(context);
        logs.start();
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(logs);
        Logger ours = context.getLogger("de.dadecker");
        previousLevel = ours.getLevel();
        ours.setLevel(Level.TRACE);
        wiring = wiring();
        client = McpTestClient.start(wiring.toolHandlers(), scrubber);
        client.initialize();
    }

    @AfterEach
    void tearDown() {
        client.close();
        wiring.close();
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(logs);
        logs.stop();
        context.getLogger("de.dadecker").setLevel(previousLevel);
    }

    /** T072 review: listing needs the run-time data opt-in only (FR-016a). */
    @Test
    void aGroupWithoutWriteAccessListsItsBlockedProcessesButCannotResumeThem() {
        answers.put("process listBlocked", Reply.of("Processes currently blocked: \n100000001"));

        JsonNode listed = call("dev/node1", Map.of("action", "listBlocked", "operationId", ID));
        JsonNode resumed = call("dev/node1", Map.of("action", "resume", "operationId", ID,
            "reason", "migration"));

        assertThat(listed.path("isError").asBoolean()).as(listed.toString()).isFalse();
        assertThat(listed.path("structuredContent").path("page").path("items").get(0)
            .path("processId").asString()).isEqualTo("100000001");
        assertThat(resumed.path("content").get(0).path("text").asString())
            .contains("WRITE_DISABLED");
        assertThat(commands).containsExactly("process listBlocked " + ID);
    }

    @Test
    void answersWithSecretsLeakNone() {
        answers.put("process export", Reply.of("Runtime data export was successful! " + PLANTED
            + "\ncluster: aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeee01\nnode: " + PLANTED
            + "\nfile path: /opt/inubit/backup/" + PLANTED + "\nOperation ID is: " + ID));
        answers.put("process listBlocked", Reply.of("Processes currently blocked: \n100000001"));
        answers.put("process resume", Reply.of("Resume of processes successful"));
        answers.put("process deleteBlocked",
            Reply.of("Deleting blocked processes successful for operation id: " + ID + " "
                + PLANTED));

        List<JsonNode> results = everyAction();

        assertThat(results).allSatisfy(result -> assertThat(result.path("isError").asBoolean())
            .as(result.toString()).isFalse());
        assertThat(commands).anyMatch(command -> command.startsWith("process export "))
            .anyMatch(command -> command.startsWith("process resume "))
            .anyMatch(command -> command.startsWith("process deleteBlocked "));
        assertNoLeak(results);
    }

    @Test
    void failedRunsWithSecretsOnBothStreamsLeakNone() {
        Reply failure = new Reply(PREAMBLE + PLANTED + "\n", PLANTED, 1);
        answers.put("process export", failure);
        answers.put("process listBlocked", Reply.of("Processes currently blocked: \n100000001"));
        answers.put("process resume", failure);
        answers.put("process deleteBlocked", failure);

        List<JsonNode> results = everyAction();

        assertThat(commands).anyMatch(command -> command.startsWith("process export "));
        assertNoLeak(results);
    }

    /** For UNKNOWN the result also shows what INUBIT printed, masked. */
    @Test
    void theAnswersOfUnknownOutcomesAreShownWithoutSecrets() {
        Reply unknown = Reply.of("Unexpected words " + PLANTED);
        answers.put("process export", unknown);
        answers.put("process listBlocked", Reply.of("Processes currently blocked: \n100000001"));
        answers.put("process resume", unknown);
        answers.put("process deleteBlocked", unknown);

        List<JsonNode> results = everyAction();

        assertThat(results).extracting(result ->
            result.path("structuredContent").path("result"))
            .filteredOn(result -> !result.isMissingNode())
            .hasSize(3)
            .allSatisfy(result -> {
                assertThat(result.path("outcome").asString()).isEqualTo("UNKNOWN");
                assertThat(result.path("inubitAnswer").asString())
                    .contains("Excerpt: Unexpected words");
            });
        assertNoLeak(results);
    }

    /**
     * The record of a refused change holds the caller's reason. The audit log scrubs the secrets
     * registered by then: the password is registered once a call has read the credentials.
     */
    @Test
    void aRefusedChangeIsAuditedWithItsReasonWithoutTheConfiguredPassword() {
        answers.put("process listBlocked", Reply.of("Processes currently blocked: \n100000001"));
        call("dev/node1", Map.of("action", "listBlocked", "operationId", ID));

        call("dev/node1", Map.of("action", "resume", "operationId", ID, "reason",
            "migration with " + PASSWORD));

        assertThat(auditText()).contains("REFUSED", "migration with ", ID);
        TestSecrets.assertNoLeak(auditText());
    }

    @Test
    void anUnknownListAnswerWithSecretsLeaksNone() {
        answers.put("process listBlocked", Reply.of(PLANTED));

        JsonNode listed = call("test/node1", Map.of("action", "listBlocked", "operationId", ID));
        JsonNode resumed = call("test/node1", Map.of("action", "resume", "operationId", ID,
            "reason", "migration"));

        assertThat(List.of(listed, resumed)).allSatisfy(result ->
            assertThat(result.path("isError").asBoolean()).as(result.toString()).isTrue());
        assertNoLeak(List.of(listed, resumed));
    }

    // --- the calls -----------------------------------------------------------------------------

    /** The list, then the preview and the confirmed call of each change, on {@code test}. */
    private List<JsonNode> everyAction() {
        List<JsonNode> results = new ArrayList<>();
        results.add(call("test/node1", Map.of("action", "listBlocked", "operationId", ID)));
        Map<String, Object> export = Map.of("action", "export", "fileName", "move.zip",
            "excludeModel", true, "conditions",
            List.of(Map.of("column", "orderKey", "equals", "4711")), "reason", "migration");
        for (Map<String, Object> change : List.of(export,
            Map.<String, Object>of("action", "resume", "operationId", ID, "reason", "migration"),
            Map.<String, Object>of("action", "deleteBlocked", "operationId", ID, "reason",
                "migration"))) {
            JsonNode preview = call("test/node1", change);
            results.add(preview);
            Map<String, Object> confirmed = new LinkedHashMap<>(change);
            confirmed.put("confirmationCode", preview.path("structuredContent").path("preview")
                .path("confirmation").path("code").asString());
            results.add(call("test/node1", confirmed));
        }
        return results;
    }

    private JsonNode call(String node, Map<String, Object> arguments) {
        Map<String, Object> withNode = new LinkedHashMap<>(arguments);
        withNode.put("node", node);
        return client.callTool("transfer_runtime_data", withNode, Duration.ofSeconds(30));
    }

    // --- the checks ----------------------------------------------------------------------------

    private void assertNoLeak(List<JsonNode> results) {
        String rendered = results.stream().map(JsonNode::toString)
            .collect(Collectors.joining("\n"));
        String audit = auditText();
        String log = List.copyOf(logs.list).stream()
            .map(event -> event.getFormattedMessage() + (event.getThrowableProxy() == null ? ""
                : "\n" + ThrowableProxyUtil.asString(event.getThrowableProxy())))
            .collect(Collectors.joining("\n"));
        assertThat(audit).as("audit records were written").isNotBlank();
        assertThat(log).as("log lines were captured").isNotBlank();
        for (String text : List.of(rendered, audit, log)) {
            TestSecrets.assertNoLeak(text);
        }
    }

    private String auditText() {
        try (Stream<Path> files = Files.walk(temp.resolve("audit"))) {
            return files.filter(Files::isRegularFile).map(file -> {
                try {
                    return Files.readString(file);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }).collect(Collectors.joining("\n"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // --- the wiring ----------------------------------------------------------------------------

    private TestWiring wiring() throws IOException {
        Path cli = temp.resolve("client");
        FakeStartCli.install(cli);
        String yaml = """
            profile:
              name: acme
            auditDirectory: %1$s/audit
            workspace: %1$s/workspace
            groups:
              - name: dev
                versionLine: V8_1
                administration:
                  runtimeData: true
                cli:
                  home: %2$s
                  javaHome: %3$s
                nodes:
                  - name: node1
                    baseUrl: http://node1.dev.example.test:8000
                    allowInsecureHttp: true
              - name: test
                versionLine: V8_1
                administration:
                  runtimeData: true
                write:
                  enabled: true
                cli:
                  home: %2$s
                  javaHome: %3$s
                nodes:
                  - name: node1
                    baseUrl: http://node1.test.example.test:8000
                    allowInsecureHttp: true
            """.formatted(temp, cli, System.getProperty("java.home"));
        ProfileConfig config = new ConfigLoader(Map.of(), temp, false)
            .parse(yaml, temp.resolve("config.yaml")).config();
        return TestWiring.of(config, TestSecrets.store(Map.of(
                "INUBIT_ACME_DEV_USERNAME", "jdoe", "INUBIT_ACME_DEV_PASSWORD", PASSWORD,
                "INUBIT_ACME_TEST_USERNAME", "jdoe", "INUBIT_ACME_TEST_PASSWORD", PASSWORD)),
            scrubber, Files::exists, Platform.windows(), launcher(),
            Map.of("PATH", Platform.searchPath()),
            new CapabilityMatrix(List.of(),
                Map.of(Capability.RUNTIME_TRANSFER, SupportState.SUPPORTED)),
            InterfaceCoverage.load(new StringReader(COVERAGE)));
    }

    /** A run with a command answers by its prefix; the client version probe is replayed. */
    private ProcessLauncher launcher() {
        return spec -> {
            if (!spec.startCliArguments().contains("--execCommand")) {
                return FakeProcessLauncher.replaying("version").launch(spec);
            }
            String command = ScriptedProcessLauncher.execCommand(spec);
            commands.add(command);
            Reply reply = answers.entrySet().stream()
                .filter(answer -> command.startsWith(answer.getKey() + " "))
                .map(Map.Entry::getValue).findFirst()
                .orElseThrow(() -> new AssertionError("no answer for " + command));
            return FakeProcessLauncher.of(reply.stdout(), reply.stderr(), reply.exit())
                .launch(spec);
        };
    }
}
