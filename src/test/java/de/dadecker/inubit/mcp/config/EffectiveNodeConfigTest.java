package de.dadecker.inubit.mcp.config;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.application.ActionSpec;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Feature 008 (T009, research D-1, D-2): the effective {@code development.repository}. It is
 * {@code WRITE} only if it resolves to {@code WRITE} (node, group, {@code defaults}, built-in)
 * and the node is a development stage ({@code enabled} and not {@code production}).
 *
 * <p>Feature 009 (T005, research D-2): the effective {@code versionLine}, node → group →
 * {@code AUTO}, and its configured text in the {@code list_nodes} summary.
 *
 * <p>Feature 015 (T016, research R-15): {@code archivesProductionOptIn()} is the group's
 * {@code archives.productionOptIn}, built-in {@code false}.
 *
 * <p>Feature 014 (T006): the effective TLS of a stage marked with {@code tls.pinPerServer}.
 *
 * <p>Feature 020 (T002, research D-15): {@code queueEntryRead()} is the group's
 * {@code unsupported.queueEntryRead}, built-in {@code false}, kept by every copy.
 *
 * <p>Feature 021 (T008, research D-17): {@code serverLogRead()} is the group's
 * {@code unsupported.serverLogRead}, built-in {@code false}, kept by every copy and independent
 * of {@code queueEntryRead()}.
 *
 * <p>Feature 024 (T003, research D-5): {@code nodeStatusRead()}, {@code ioLogRead()},
 * {@code nodeConfigRead()} and {@code logLevelWrite()} are the group's {@code unsupported} values,
 * built-in {@code false}, reach every node of the group and are kept by every copy.
 */
class EffectiveNodeConfigTest {

    private static final DevelopmentConfig WRITE = repository(RepositoryMode.WRITE);
    private static final DevelopmentConfig READ_ONLY = repository(RepositoryMode.READ_ONLY);
    private static final DevelopmentConfig ENABLED =
        new DevelopmentConfig(Optional.of(true), Optional.empty(), Optional.empty());

    private static DevelopmentConfig repository(RepositoryMode mode) {
        return new DevelopmentConfig(Optional.empty(), Optional.empty(), Optional.of(mode));
    }

    private static DevelopmentConfig enabledWith(RepositoryMode mode) {
        return new DevelopmentConfig(Optional.of(true), Optional.empty(), Optional.of(mode));
    }

    private static Defaults defaults(DevelopmentConfig development) {
        return new Defaults(null, null, null, null, null, null, null, null, development, null,
            null);
    }

    private static NodeConfig node(DevelopmentConfig development) {
        return new NodeConfig("node1", Optional.of(URI.create("https://inubit.example.test:8443")),
            false, null, null, null, null, null, null, null, null, null, null, development, null,
            null, null);
    }

    private static GroupConfig group(boolean production, DevelopmentConfig development,
        NodeConfig node) {
        return new GroupConfig("dev", production, List.of(node), null, null, null, null, null,
            null, null, null, null, null, development, null, null, null, null, null, null, null);
    }

    /** Resolves without any {@code credentials} section (prefix {@code INUBIT}). */
    private static EffectiveNodeConfig resolve(Defaults defaults, GroupConfig group,
        NodeConfig node) {
        return EffectiveNodeConfig.resolve(defaults, group, node, "INUBIT",
            SecretPlan.resolve(CredentialsConfig.EMPTY, "INUBIT", group, node));
    }

    private static boolean repositoryWrite(Defaults defaults, GroupConfig group) {
        EffectiveNodeConfig server =
            resolve(defaults, group, group.nodes().get(0));
        return server.development().repositoryWrite();
    }

    @Test
    void theBuiltInIsReadOnly() {
        assertThat(repositoryWrite(Defaults.EMPTY, group(false, ENABLED, node(null)))).isFalse();
        assertThat(Defaults.BUILTIN_DEVELOPMENT_REPOSITORY).isEqualTo(RepositoryMode.READ_ONLY);
        assertThat(EffectiveNodeConfig.NO_DEVELOPMENT.repositoryWrite()).isFalse();
    }

    @Test
    void writeTakesEffectOnADevelopmentStageFromEveryLevel() {
        assertThat(repositoryWrite(Defaults.EMPTY, group(false, ENABLED, node(WRITE)))).isTrue();
        assertThat(repositoryWrite(Defaults.EMPTY,
            group(false, enabledWith(RepositoryMode.WRITE), node(null)))).isTrue();
        assertThat(repositoryWrite(defaults(WRITE), group(false, ENABLED, node(null)))).isTrue();
    }

    @Test
    void theNodeWinsOverTheGroupAndTheGroupOverTheDefaults() {
        assertThat(repositoryWrite(Defaults.EMPTY,
            group(false, enabledWith(RepositoryMode.WRITE), node(READ_ONLY)))).isFalse();
        assertThat(repositoryWrite(defaults(WRITE),
            group(false, enabledWith(RepositoryMode.READ_ONLY), node(null)))).isFalse();
        assertThat(repositoryWrite(defaults(READ_ONLY),
            group(false, enabledWith(RepositoryMode.READ_ONLY), node(WRITE)))).isTrue();
    }

    @Test
    void writeHasNoEffectOnANodeThatIsNoDevelopmentStage() {
        assertThat(repositoryWrite(defaults(WRITE), group(false, null, node(null)))).isFalse();
        assertThat(repositoryWrite(Defaults.EMPTY, group(false, WRITE, node(WRITE)))).isFalse();
        assertThat(repositoryWrite(Defaults.EMPTY,
            group(false, ENABLED, node(new DevelopmentConfig(Optional.of(false),
                Optional.empty(), Optional.of(RepositoryMode.WRITE)))))).isFalse();
    }

    @Test
    void writeHasNoEffectOnAProductionGroup() {
        assertThat(repositoryWrite(defaults(WRITE), group(true, ENABLED, node(WRITE)))).isFalse();
    }

    @Test
    void theDevelopmentPolicyAndWithTimeoutKeepTheEffectiveSwitch() {
        GroupConfig group = group(false, ENABLED, node(WRITE));
        EffectiveNodeConfig server =
            resolve(Defaults.EMPTY, group, group.nodes().get(0));

        assertThat(server.developmentPolicy().repositoryWrite()).isTrue();
        assertThat(server.withTimeout(Duration.ofSeconds(1)).development().repositoryWrite())
            .isTrue();
    }

    private static final VersionSetting PINNED = new VersionSetting.Pinned(
        new InubitVersion(9, 0, OptionalInt.of(7), "9.0.7-HF1"));

    private static VersionSetting versionLine(VersionSetting groupValue,
        VersionSetting nodeValue) {
        NodeConfig node = new NodeConfig("node1",
            Optional.of(URI.create("https://inubit.example.test:8443")), false,
            Optional.ofNullable(nodeValue), null, null, null, null, null, null, null, null, null,
            null, null, null, null);
        GroupConfig group = new GroupConfig("dev", false, List.of(node), null, null, null, null,
            Optional.ofNullable(groupValue), null, null, null, null, null, null, null, null, null,
            null, null, null, null);
        return resolve(Defaults.EMPTY, group, node).versionLine();
    }

    @Test
    void theVersionLineDefaultsToAuto() {
        assertThat(versionLine(null, null)).isEqualTo(VersionSetting.AUTO);
        assertThat(Defaults.BUILTIN_VERSION_LINE).isEqualTo(VersionSetting.AUTO);
    }

    @Test
    void theNodeVersionLineWinsOverTheGroup() {
        assertThat(versionLine(VersionSetting.V9_X, null)).isEqualTo(VersionSetting.V9_X);
        assertThat(versionLine(VersionSetting.V9_X, PINNED)).isEqualTo(PINNED);
        assertThat(versionLine(PINNED, VersionSetting.V8_1)).isEqualTo(VersionSetting.V8_1);
        assertThat(versionLine(null, VersionSetting.AUTO)).isEqualTo(VersionSetting.AUTO);
    }

    @Test
    void theSummaryShowsTheConfiguredText() {
        for (VersionSetting setting : List.of(VersionSetting.AUTO, VersionSetting.V8_1,
            VersionSetting.V9_X, PINNED)) {
            NodeConfig node = new NodeConfig("node1",
                Optional.of(URI.create("https://inubit.example.test:8443")), false,
                Optional.of(setting), null, null, null, null, null, null, null, null, null, null,
                null, null, null);
            GroupConfig group = group(false, null, node);
            EffectiveNodeConfig server =
                resolve(Defaults.EMPTY, group, node);

            assertThat(server.summary(path -> false, false).versionLine())
                .isEqualTo(setting.text());
        }
        assertThat(PINNED.text()).isEqualTo("9.0.7-HF1");
    }

    private static boolean archivesProductionOptIn(boolean production, ArchivesConfig archives) {
        NodeConfig node = node(null);
        GroupConfig group = new GroupConfig("prod", production, List.of(node), null, null, null,
            null, null, null, null, null, null, null, null, null, null, null, null, archives,
            null, null);
        return resolve(Defaults.EMPTY, group, node).archivesProductionOptIn();
    }

    @Test
    void theArchivesOptInIsTheGroupValueAndFalseByDefault() {
        assertThat(archivesProductionOptIn(true, null)).isFalse();
        assertThat(archivesProductionOptIn(true, ArchivesConfig.EMPTY)).isFalse();
        assertThat(archivesProductionOptIn(true, new ArchivesConfig(Optional.of(false))))
            .isFalse();
        assertThat(archivesProductionOptIn(true, new ArchivesConfig(Optional.of(true))))
            .isTrue();
        assertThat(archivesProductionOptIn(false, new ArchivesConfig(Optional.of(true))))
            .as("the value as configured; the service decides by production")
            .isTrue();
    }

    @Test
    void theArchivesOptInIsIndependentOfTheWriteSettingsAndKeptByWithTimeout() {
        NodeConfig node = node(null);
        GroupConfig group = new GroupConfig("prod", true, List.of(node),
            new WriteConfig(Optional.of(true), Optional.of(true), Optional.empty()), null, null,
            null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        EffectiveNodeConfig withWrite = resolve(Defaults.EMPTY, group, node);
        GroupConfig optedIn = new GroupConfig("prod", true, List.of(node),
            new WriteConfig(Optional.of(false), Optional.empty(), Optional.empty()), null, null,
            null, null, null, null, null, null, null, null, null, null, null, null,
            new ArchivesConfig(Optional.of(true)), null, null);
        EffectiveNodeConfig archives = resolve(Defaults.EMPTY, optedIn, node);

        assertThat(withWrite.effectiveWriteEnabled()).isTrue();
        assertThat(withWrite.archivesProductionOptIn()).isFalse();
        assertThat(archives.effectiveWriteEnabled()).isFalse();
        assertThat(archives.archivesProductionOptIn()).isTrue();
        assertThat(archives.withTimeout(Duration.ofSeconds(1)).archivesProductionOptIn())
            .isTrue();
    }

    private static EffectiveNodeConfig withUnsupported(UnsupportedConfig unsupported) {
        NodeConfig node = node(null);
        GroupConfig group = new GroupConfig("prod", true, List.of(node), null, null, null, null,
            null, null, null, null, null, null, null, null, null, null, null, null, unsupported, null);
        return resolve(Defaults.EMPTY, group, node);
    }

    /** Feature 022 (T067, research D-9, D-12 step 4): OPERATION and READ need no opt-in. */
    @ParameterizedTest
    @EnumSource(ActionSpec.Area.class)
    void withoutOptInsOnlyOperationAndReadAreEnabled(ActionSpec.Area area) {
        assertThat(withUnsupported(null).administration().enabled(area))
            .isEqualTo(area == ActionSpec.Area.OPERATION || area == ActionSpec.Area.READ);
    }

    @ParameterizedTest
    @CsvSource({"OBJECTS, objects", "LIBRARIES, libraries", "SETTINGS, settings",
        "USERS, users", "RUNTIME_DATA, runtimeData"})
    void anAreaOptInIsTheGroupValueAndEnablesOnlyThatArea(ActionSpec.Area area, String key) {
        AdministrationConfig only = new AdministrationConfig(key.equals("objects"),
            key.equals("libraries"), key.equals("settings"), key.equals("users"),
            key.equals("runtimeData"));
        GroupConfig group = new GroupConfig("dev", false, List.of(node(null)), null, null, null,
            null, null, null, null, null, null, null, null, null, null, null, null, null, null,
            only);
        EffectiveNodeConfig server = resolve(Defaults.EMPTY, group, node(null));

        assertThat(Arrays.stream(ActionSpec.Area.values())
            .filter(server.administration()::enabled))
            .containsExactly(ActionSpec.Area.OPERATION, area, ActionSpec.Area.READ);
        assertThat(server.administration().enabledKeys()).containsExactly(key);
        assertThat(server.withTimeout(Duration.ofSeconds(1))
            .entryProbe(Path.of("client"), Optional.empty()).administration()).isEqualTo(only);
    }

    private static UnsupportedConfig queueEntryRead(boolean value) {
        return new UnsupportedConfig(Optional.of(value), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty());
    }

    private static UnsupportedConfig serverLogRead(boolean value) {
        return new UnsupportedConfig(Optional.empty(), Optional.of(value), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty());
    }

    @Test
    void theQueueEntryReadOptInIsTheGroupValueAndFalseByDefault() {
        assertThat(withUnsupported(null).queueEntryRead()).isFalse();
        assertThat(withUnsupported(UnsupportedConfig.EMPTY).queueEntryRead()).isFalse();
        assertThat(withUnsupported(queueEntryRead(false)).queueEntryRead()).isFalse();
        assertThat(withUnsupported(queueEntryRead(true)).queueEntryRead()).isTrue();
    }

    @Test
    void theQueueEntryReadOptInSurvivesEveryCopy() {
        EffectiveNodeConfig optedIn = withUnsupported(queueEntryRead(true));
        EffectiveNodeConfig.Cli other = new EffectiveNodeConfig.Cli(
            URI.create("https://other.example.test:8443/cli"), Optional.empty(), Optional.empty());

        assertThat(optedIn.withTimeout(Duration.ofSeconds(1)).queueEntryRead()).isTrue();
        assertThat(optedIn.withCli(other).queueEntryRead()).isTrue();
        assertThat(optedIn.entryProbe(Path.of("client"), Optional.empty()).queueEntryRead())
            .isTrue();
        assertThat(withUnsupported(null).withTimeout(Duration.ofSeconds(1)).withCli(other)
            .entryProbe(Path.of("client"), Optional.empty()).queueEntryRead()).isFalse();
    }

    @Test
    void theServerLogReadOptInIsTheGroupValueAndFalseByDefault() {
        assertThat(withUnsupported(null).serverLogRead()).isFalse();
        assertThat(withUnsupported(UnsupportedConfig.EMPTY).serverLogRead()).isFalse();
        assertThat(withUnsupported(serverLogRead(false)).serverLogRead()).isFalse();
        assertThat(withUnsupported(serverLogRead(true)).serverLogRead()).isTrue();
        assertThat(withUnsupported(serverLogRead(true)).queueEntryRead()).isFalse();
        assertThat(withUnsupported(queueEntryRead(true)).serverLogRead()).isFalse();
    }

    @Test
    void theServerLogReadOptInSurvivesEveryCopy() {
        EffectiveNodeConfig optedIn = withUnsupported(serverLogRead(true));
        EffectiveNodeConfig.Cli other = new EffectiveNodeConfig.Cli(
            URI.create("https://other.example.test:8443/cli"), Optional.empty(), Optional.empty());

        assertThat(optedIn.withTimeout(Duration.ofSeconds(1)).serverLogRead()).isTrue();
        assertThat(optedIn.withCli(other).serverLogRead()).isTrue();
        assertThat(optedIn.entryProbe(Path.of("client"), Optional.empty()).serverLogRead())
            .isTrue();
        assertThat(withUnsupported(null).withTimeout(Duration.ofSeconds(1)).withCli(other)
            .entryProbe(Path.of("client"), Optional.empty()).serverLogRead()).isFalse();
    }

    @Test
    void theConstructorWithoutCliSourcesIsNotOptedIn() {
        EffectiveNodeConfig o = withUnsupported(
            new UnsupportedConfig(Optional.of(true), Optional.of(true), Optional.of(true),
                Optional.of(true), Optional.of(true), Optional.of(true)));

        EffectiveNodeConfig built = new EffectiveNodeConfig(o.id(), o.production(), o.baseUrl(),
            o.allowInsecureHttp(), o.versionLine(), o.write(), o.tls(), o.cli(), o.inventory(),
            o.timeout(), o.cliTimeout(), o.cliExportTimeout(), o.hangingThreshold(),
            o.confirmationTtl(), o.credentialPrefix(), o.development(), o.secretPlan(),
            o.archivesProductionOptIn());

        assertThat(built.queueEntryRead()).isFalse();
        assertThat(built.serverLogRead()).isFalse();
        for (String key : NodeToolOptIns.KEYS) {
            assertThat(NodeToolOptIns.of(o, key)).as(key).isTrue();
            assertThat(NodeToolOptIns.of(built, key)).as(key).isFalse();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"nodeStatusRead", "ioLogRead", "nodeConfigRead", "logLevelWrite"})
    void aNodeToolOptInIsTheGroupValueOnEveryNodeAndFalseByDefault(String key) {
        NodeConfig first = node(null);
        NodeConfig second = new NodeConfig("node2",
            Optional.of(URI.create("https://inubit2.example.test:8443")), false, null, null, null,
            null, null, null, null, null, null, null, null, null, null, null);
        GroupConfig group = new GroupConfig("prod", true, List.of(first, second), null, null,
            null, null, null, null, null, null, null, null, null, null, null, null, null, null,
            NodeToolOptIns.only(key, true), null);

        assertThat(NodeToolOptIns.of(resolve(Defaults.EMPTY, group, first), key)).isTrue();
        assertThat(NodeToolOptIns.of(resolve(Defaults.EMPTY, group, second), key)).isTrue();
        assertThat(NodeToolOptIns.of(withUnsupported(null), key)).isFalse();
        assertThat(NodeToolOptIns.of(withUnsupported(UnsupportedConfig.EMPTY), key)).isFalse();
        assertThat(NodeToolOptIns.of(withUnsupported(NodeToolOptIns.only(key, false)), key))
            .isFalse();
        EffectiveNodeConfig optedIn = withUnsupported(NodeToolOptIns.only(key, true));
        assertThat(optedIn.queueEntryRead()).isFalse();
        assertThat(optedIn.serverLogRead()).isFalse();
        NodeToolOptIns.KEYS.stream().filter(k -> !k.equals(key))
            .forEach(k -> assertThat(NodeToolOptIns.of(optedIn, k)).as(k).isFalse());
    }

    @ParameterizedTest
    @ValueSource(strings = {"nodeStatusRead", "ioLogRead", "nodeConfigRead", "logLevelWrite"})
    void aNodeToolOptInSurvivesEveryCopy(String key) {
        EffectiveNodeConfig optedIn = withUnsupported(NodeToolOptIns.only(key, true));
        EffectiveNodeConfig.Cli other = new EffectiveNodeConfig.Cli(
            URI.create("https://other.example.test:8443/cli"), Optional.empty(), Optional.empty());

        assertThat(NodeToolOptIns.of(optedIn.withTimeout(Duration.ofSeconds(1)), key)).isTrue();
        assertThat(NodeToolOptIns.of(optedIn.withCli(other), key)).isTrue();
        assertThat(NodeToolOptIns.of(
            optedIn.entryProbe(Path.of("client"), Optional.empty()), key)).isTrue();
        assertThat(NodeToolOptIns.of(withUnsupported(null).withTimeout(Duration.ofSeconds(1))
            .withCli(other).entryProbe(Path.of("client"), Optional.empty()), key)).isFalse();
    }

    private static final String PIN_A =
        "BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:BB:22:F0:03";
    private static final String PIN_B =
        "CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:0E:04";

    /**
     * Feature 014 (T006, FR-002, FR-003, research R-4), regression: in a stage marked with
     * {@code tls.pinPerServer} every server keeps the stage's one trust store and checks only its
     * own pin. The existing node-before-group resolution already does this.
     */
    @Test
    void aMarkedStageGivesEachServerTheStageTrustStoreAndItsOwnPin(@TempDir Path home)
        throws URISyntaxException {
        Path file = Path.of(
            EffectiveNodeConfigTest.class.getResource("/config/pin-per-server.yaml").toURI());
        ProfileConfig config = new ConfigLoader(Map.of(), home, false).loadFile(file).config();
        GroupConfig stage = config.groups().stream()
            .filter(g -> g.name().equals("int"))
            .findFirst()
            .orElseThrow();
        Map<String, Optional<String>> effectivePins = new HashMap<>();

        assertThat(stage.tls().trustStore()).isPresent();
        assertThat(stage.tls().pinnedCertificateSha256()).isEmpty();
        for (NodeConfig node : stage.nodes()) {
            EffectiveNodeConfig.Tls tls = config.effectiveNodes().stream()
                .filter(s -> s.id().equals(NodeId.of("int", node.name())))
                .findFirst()
                .orElseThrow()
                .tls();

            assertThat(tls.trustStore()).isEqualTo(stage.tls().trustStore());
            effectivePins.put(node.name(), tls.pinnedCertificateSha256());
        }
        // Each server has exactly its own pin, so none has the other server's pin.
        assertThat(effectivePins)
            .isEqualTo(Map.of("a", Optional.of(PIN_A), "b", Optional.of(PIN_B)));
    }

    /**
     * Feature 014 (T012, FR-005a, research R-15): the effective {@code Tls.pinPerServer} is the
     * stage's {@code tls.pinPerServer}; it decides whether StartCLI calls are probed first.
     */
    @Test
    void pinPerServerIsTrueForTheServersOfAMarkedStageOnly(@TempDir Path home)
        throws URISyntaxException {
        Path file = Path.of(
            EffectiveNodeConfigTest.class.getResource("/config/pin-per-server.yaml").toURI());
        ProfileConfig config = new ConfigLoader(Map.of(), home, false).loadFile(file).config();
        Map<NodeId, Boolean> pinPerServer = new HashMap<>();

        for (EffectiveNodeConfig server : config.effectiveNodes()) {
            pinPerServer.put(server.id(), server.tls().pinPerServer());
        }

        assertThat(pinPerServer).isEqualTo(Map.of(NodeId.parse("dev/node1"), false,
            NodeId.parse("int/a"), true, NodeId.parse("int/b"), true));
    }

    @Test
    void theThreeArgumentTlsConstructorIsNotPinPerServer() {
        EffectiveNodeConfig.Tls tls = new EffectiveNodeConfig.Tls(Optional.empty(), true,
            Optional.of(PIN_A));

        assertThat(tls.pinPerServer()).isFalse();
        assertThat(tls.disableHostnameVerification()).isTrue();
        assertThat(tls.pinnedCertificateSha256()).contains(PIN_A);
    }
}
