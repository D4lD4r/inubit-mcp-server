package de.dadecker.inubit.mcp.adapter;

import static de.dadecker.inubit.mcp.testing.TestSecrets.SECRET_ENTRY_VALUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.config.ConfigLoader;
import de.dadecker.inubit.mcp.config.CredentialNames;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.FailureKind;
import de.dadecker.inubit.mcp.config.ParameterNames;
import de.dadecker.inubit.mcp.config.ProfileConfig;
import de.dadecker.inubit.mcp.config.SecretPlan;
import de.dadecker.inubit.mcp.config.SecretSourceConfig;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.SecretEntryName;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.SecretEntryPort;
import de.dadecker.inubit.mcp.infra.Secret;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.FakeCredentialStore;
import de.dadecker.inubit.mcp.testing.FakeParameterStore;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Feature 022 T077 (research D-10): the named secret entries of one node. */
class NodeSecretsEntryTest {

    private static final Duration BOUND = Duration.ofSeconds(10);
    private static final SecretEntryName NAME = new SecretEntryName("NEW_USER_PW");
    private static final String NODE_ENTRY = "INUBIT_ACME_TEST_ENTRY_NODE1_ENTRY_NEW_USER_PW";
    private static final String GROUP_ENTRY = "INUBIT_ACME_TEST_ENTRY_NEW_USER_PW";

    /**
     * Group {@code test} with node {@code entry-node1} and group {@code test-entry} with node
     * {@code node1}: the login entries of both look like entries of group {@code test}.
     */
    private static final String PROFILE = """
        profile:
          name: acme
        groups:
          - name: test
            nodes:
              - name: entry-node1
                baseUrl: https://node1.example.test:8443
          - name: test-entry
            nodes:
              - name: node1
                baseUrl: https://node2.example.test:8443
        """;

    @TempDir
    Path home;

    private final FakeCredentialStore store = new FakeCredentialStore();
    private final SecretScrubber scrubber = new SecretScrubber();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-31T08:00:00Z"));
    private final Logger logger = (Logger) org.slf4j.LoggerFactory.getLogger(NodeSecrets.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private ProfileConfig profile;

    @BeforeEach
    void loadProfileAndCaptureLog() throws IOException {
        Path file = Files.writeString(home.resolve("acme.yaml"), PROFILE);
        profile = new ConfigLoader(Map.of(), home, false).loadFile(file).config();
        appender.start();
        logger.addAppender(appender);
        logger.setAdditive(false);
    }

    @AfterEach
    void releaseLog() {
        logger.setAdditive(true);
        logger.detachAppender(appender);
        appender.stop();
    }

    private EffectiveNodeConfig testNode() {
        return profile.effectiveNodes().getFirst();
    }

    private NodeSecrets secrets() {
        return secrets(CredentialNames.allLoginCandidates(profile));
    }

    private NodeSecrets secrets(Set<String> loginNames) {
        return NodeSecrets.credentialStore(testNode(), store, scrubber, clock, loginNames);
    }

    @Test
    void theGroupEntryIsReadAfterTheNodeEntryAndRegisteredWithTheScrubber() {
        store.put(GROUP_ENTRY, SECRET_ENTRY_VALUE);

        Secret value = secrets().entry(NAME, BOUND);

        assertThat(value.reveal()).isEqualTo(SECRET_ENTRY_VALUE);
        assertThat(store.reads()).extracting(FakeCredentialStore.Read::account)
            .containsExactly(NODE_ENTRY, GROUP_ENTRY);
        TestSecrets.assertNoLeak(scrubber.scrub("x " + SECRET_ENTRY_VALUE + " y"));
    }

    @Test
    void theNodeEntryWins() {
        store.put(NODE_ENTRY, SECRET_ENTRY_VALUE).put(GROUP_ENTRY, "group-value-0002");

        assertThat(secrets().entry(NAME, BOUND).reveal()).isEqualTo(SECRET_ENTRY_VALUE);
    }

    @Test
    void theReadIsBoundedByTheCallersBound() {
        store.put(NODE_ENTRY, SECRET_ENTRY_VALUE);

        secrets().entry(NAME, Duration.ofSeconds(3));

        assertThat(store.reads().getFirst().timeout())
            .isLessThanOrEqualTo(Duration.ofSeconds(3)).isPositive();
    }

    @Test
    void aChangedEntryIsReadAgain() {
        NodeSecrets secrets = secrets();
        store.put(NODE_ENTRY, "first-value-0001");
        secrets.entry(NAME, BOUND);
        store.put(NODE_ENTRY, SECRET_ENTRY_VALUE);

        assertThat(secrets.entry(NAME, BOUND).reveal()).isEqualTo(SECRET_ENTRY_VALUE);
    }

    @Test
    void thePortChecksTheEntryAndRegistersItsValue() {
        store.put(GROUP_ENTRY, SECRET_ENTRY_VALUE);
        SecretEntryPort port = secrets();

        port.requireEntry(NAME, BOUND);

        TestSecrets.assertNoLeak(scrubber.scrub("x " + SECRET_ENTRY_VALUE + " y"));
    }

    @Test
    void theLoginCandidatesOfEveryNodeAreKnown() {
        assertThat(CredentialNames.allLoginCandidates(profile)).contains(
            "INUBIT_ACME_TEST_ENTRY_NODE1_PASSWORD",
            "INUBIT_ACME_TEST_ENTRY_NODE1_USERNAME",
            "INUBIT_ACME_TEST_ENTRY_PASSWORD",
            "INUBIT_ACME_TEST_PASSWORD",
            "INUBIT_ACME_TEST_ENTRY_NODE1_E2E_PASSWORD");
    }

    @Test
    void aResolvedNameThatIsALoginNameIsRefusedBeforeAnyRead() {
        // unreachable through a valid SecretEntryName today; the second rule of D-10
        NodeSecrets secrets = secrets(Set.of(GROUP_ENTRY));
        store.put(NODE_ENTRY, SECRET_ENTRY_VALUE).put(GROUP_ENTRY, SECRET_ENTRY_VALUE);

        ToolErrorException refused = refusal(secrets);

        assertThat(refused.error().code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(store.reads()).isEmpty();
        TestSecrets.assertNoLeak(refused.error().toString());
    }

    @Test
    void withoutTheLoginNamesOfTheProfileEveryEntryIsRefused() {
        store.put(NODE_ENTRY, SECRET_ENTRY_VALUE);

        ToolErrorException refused = refusal(
            NodeSecrets.credentialStore(testNode(), store, scrubber, clock));

        assertThat(refused.error().code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
        assertThat(store.reads()).isEmpty();
    }

    @Test
    void anAwsNodeHasNoSecretEntries() {
        NodeId node = NodeId.parse("test/node1");
        SecretPlan plan = new SecretPlan(node,
            new SecretSourceConfig.AwsParameterStore("eu-central-1", Optional.empty()),
            SecretPlan.Origin.NODE, Optional.empty(), Optional.of(new ParameterNames(
                Optional.of("/acme/username"), Optional.of("/acme/password"), Optional.empty(),
                Optional.empty(), Optional.empty())));

        ToolErrorException refused = refusal(
            NodeSecrets.aws(plan, new FakeParameterStore(), scrubber, clock));

        assertThat(refused.error().code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
        assertThat(refused.error().message()).contains("test/node1", "NEW_USER_PW",
            "AWS Parameter Store");
        assertThat(refused.error().nextStep()).contains("credential store");
    }

    @Test
    void aMissingEntryNamesBothEntriesAndTheStore() {
        store.put(NODE_ENTRY, "");

        ToolErrorException refused = refusal(secrets());

        assertThat(refused.error().code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
        assertThat(refused.error().message()).contains("test/entry-node1", "NEW_USER_PW",
            "macOS Keychain");
        assertThat(refused.error().nextStep()).contains(NODE_ENTRY, GROUP_ENTRY, "inubit-mcp");
        assertThat(store.reads()).extracting(FakeCredentialStore.Read::account)
            .containsExactly(NODE_ENTRY, GROUP_ENTRY);
    }

    @Test
    void anUnreadableEntryDoesNotFallBackAndLeaksNothing() {
        store.fail(NODE_ENTRY, FailureKind.ACCESS_DENIED, "denied " + SECRET_ENTRY_VALUE)
            .put(GROUP_ENTRY, SECRET_ENTRY_VALUE);
        scrubber.register(SECRET_ENTRY_VALUE);

        ToolErrorException refused = refusal(secrets());

        assertThat(refused.error().code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
        assertThat(refused.error().message()).contains(NODE_ENTRY, "macOS Keychain");
        assertThat(store.reads()).hasSize(1);
        TestSecrets.assertNoLeak(refused.error().toString() + logged());
    }

    @Test
    void theNextStepOfAnUnreadableEntryFitsTheFailureKind() {
        assertThat(nextStepAfter(FailureKind.ACCESS_DENIED)).startsWith("Unlock the macOS");
        assertThat(nextStepAfter(FailureKind.TIMEOUT)).startsWith("Answer the access dialog");
        assertThat(nextStepAfter(FailureKind.STORE_NOT_AVAILABLE))
            .startsWith("Install or start the credential store");
        assertThat(nextStepAfter(FailureKind.INVALID_VALUE))
            .startsWith("Correct the entry " + NODE_ENTRY);
    }

    private String nextStepAfter(FailureKind kind) {
        store.fail(NODE_ENTRY, kind, "failed");
        return refusal(secrets()).error().nextStep();
    }

    @Test
    void aValueTooShortToBeScrubbedIsRefusedWithoutBeingShown() {
        store.put(NODE_ENTRY, "q7z");

        ToolErrorException refused = refusal(secrets());

        assertThat(refused.error().code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
        assertThat(refused.error().message()).contains(NODE_ENTRY, "shorter than 4");
        assertThat(refused.error().toString() + logged()).doesNotContain("q7z");
    }

    private static ToolErrorException refusal(NodeSecrets secrets) {
        ToolErrorException refused = catchThrowableOfType(ToolErrorException.class,
            () -> secrets.entry(NAME, BOUND));
        assertThat(refused).isNotNull();
        return refused;
    }

    private String logged() {
        List<String> lines = appender.list.stream().map(event -> event.getFormattedMessage()
            + event.getKeyValuePairs()).toList();
        return String.join("\n", lines);
    }
}
