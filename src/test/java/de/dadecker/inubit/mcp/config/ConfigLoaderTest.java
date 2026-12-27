package de.dadecker.inubit.mcp.config;

import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.dadecker.inubit.mcp.domain.model.DeployMode;
import de.dadecker.inubit.mcp.domain.model.DevelopmentPolicy;
import de.dadecker.inubit.mcp.domain.model.E2ePolicy;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ProfileInfo;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.WritePolicy;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConfigLoaderTest {

    private static final String MINIMAL = """
        profile:
          name: acme
        groups:
          - name: dev
            nodes:
              - name: node1
                baseUrl: https://inubit.example.test:8443
        """;

    @TempDir
    Path home;

    private final Map<String, String> env = new HashMap<>();

    private ConfigLoader loader() {
        return new ConfigLoader(env, home, false);
    }

    private static Path resource(String name) {
        try {
            return Path.of(ConfigLoaderTest.class.getResource("/config/" + name).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private LoadedConfig load(String resourceName) {
        return loader().loadFile(resource(resourceName));
    }

    private static EffectiveNodeConfig server(LoadedConfig loaded, String id) {
        return loaded.config().effectiveNodes().stream()
            .filter(s -> s.id().equals(NodeId.parse(id)))
            .findFirst()
            .orElseThrow();
    }

    private Path write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }

    @Nested
    class Location {

        private Path defaultLocation;

        @BeforeEach
        void setUp() {
            defaultLocation = home.resolve(".config/inubit-mcp/config.yaml");
        }

        @Test
        void commandLineArgumentComesFirst() throws IOException {
            Path cli = write(home.resolve("cli.yaml"), MINIMAL);
            Path fromEnv = write(home.resolve("env.yaml"), MINIMAL);
            write(defaultLocation, MINIMAL);
            env.put("INUBIT_MCP_CONFIG", fromEnv.toString());

            assertThat(loader().locate(cli.toString())).isEqualTo(cli);
        }

        @Test
        void environmentVariableComesSecond() throws IOException {
            Path fromEnv = write(home.resolve("env.yaml"), MINIMAL);
            write(defaultLocation, MINIMAL);
            env.put("INUBIT_MCP_CONFIG", fromEnv.toString());

            assertThat(loader().locate()).isEqualTo(fromEnv);
        }

        @Test
        void userConfigDirectoryComesLast() throws IOException {
            write(defaultLocation, MINIMAL);

            assertThat(loader().locate()).isEqualTo(defaultLocation);
        }

        @Test
        void blankEnvironmentVariableIsIgnored() throws IOException {
            write(defaultLocation, MINIMAL);
            env.put("INUBIT_MCP_CONFIG", "  ");

            assertThat(loader().locate()).isEqualTo(defaultLocation);
        }

        @Test
        void windowsUsesAppData() throws IOException {
            Path appData = home.resolve("AppData/Roaming");
            Path windowsLocation = write(appData.resolve("inubit-mcp/config.yaml"), MINIMAL);
            env.put("APPDATA", appData.toString());

            assertThat(new ConfigLoader(env, home, true).locate())
                .isEqualTo(windowsLocation);
        }

        @Test
        void tildeIsExpandedInTheGivenLocations() throws IOException {
            Path cli = write(home.resolve("conf/cli.yaml"), MINIMAL);
            Path fromEnv = write(home.resolve("conf/env.yaml"), MINIMAL);

            assertThat(loader().locate("~/conf/cli.yaml")).isEqualTo(cli);
            env.put("INUBIT_MCP_CONFIG", "~/conf/env.yaml");
            assertThat(loader().locate()).isEqualTo(fromEnv);
        }

        @Test
        void missingFileListsTheSearchedLocations() {
            env.put("INUBIT_MCP_CONFIG", home.resolve("nowhere.yaml").toString());

            assertThatThrownBy(() -> loader().locate())
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("No configuration file found")
                .hasMessageContaining("INUBIT_MCP_CONFIG")
                .hasMessageContaining(home.resolve("nowhere.yaml").toString());
        }

        @Test
        void nothingConfiguredListsAllThreeSources() {
            assertThatThrownBy(() -> loader().locate())
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("--config")
                .hasMessageContaining("INUBIT_MCP_CONFIG")
                .hasMessageContaining(defaultLocation.toString());
        }

        @Test
        void anExplicitButMissingFileDoesNotFallBack() throws IOException {
            write(defaultLocation, MINIMAL);
            Path missing = home.resolve("missing.yaml");

            assertThatThrownBy(() -> loader().locate(missing.toString()))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining(missing.toString());
        }

        // --- 002 research D-9: profile selection ----------------------------------------------

        private Path profileFile(String name) {
            return home.resolve(".config/inubit-mcp/" + name + ".yaml");
        }

        private String profileYaml(String name) {
            return MINIMAL.replace("name: acme", "name: " + name);
        }

        @Test
        void theProfileArgumentSelectsItsFileInTheDefaultDirectory() throws IOException {
            Path acme = write(profileFile("acme"), profileYaml("acme"));
            write(profileFile("globex"), profileYaml("globex"));
            write(defaultLocation, MINIMAL);

            assertThat(loader().locate(null, "acme")).isEqualTo(acme);
        }

        @Test
        void onWindowsTheProfileFileIsInAppData() throws IOException {
            Path appData = home.resolve("AppData/Roaming");
            Path acme = write(appData.resolve("inubit-mcp/acme.yaml"), profileYaml("acme"));
            env.put("APPDATA", appData.toString());

            assertThat(new ConfigLoader(env, home, true).locate(null, "acme")).isEqualTo(acme);
        }

        @Test
        void theProfileEnvironmentVariableSelectsTheProfileFileLikeTheArgument()
            throws IOException {
            Path globex = write(profileFile("globex"), profileYaml("globex"));
            write(defaultLocation, MINIMAL);
            env.put("INUBIT_MCP_PROFILE", "globex");

            assertThat(loader().locate()).isEqualTo(globex);
        }

        @Test
        void theOrderIsConfigProfileConfigVariableProfileVariableDefault() throws IOException {
            Path cli = write(home.resolve("cli.yaml"), MINIMAL);
            Path acme = write(profileFile("acme"), profileYaml("acme"));
            Path fromEnv = write(home.resolve("env.yaml"), MINIMAL);
            Path globex = write(profileFile("globex"), profileYaml("globex"));
            write(defaultLocation, MINIMAL);
            env.put("INUBIT_MCP_CONFIG", fromEnv.toString());
            env.put("INUBIT_MCP_PROFILE", "globex");

            assertThat(loader().locate(cli.toString(), null)).isEqualTo(cli);
            assertThat(loader().locate(null, "acme")).isEqualTo(acme);
            assertThat(loader().locate(null, null)).isEqualTo(fromEnv);
            env.remove("INUBIT_MCP_CONFIG");
            assertThat(loader().locate(null, null)).isEqualTo(globex);
            env.remove("INUBIT_MCP_PROFILE");
            assertThat(loader().locate(null, null)).isEqualTo(defaultLocation);
        }

        @Test
        void aMissingProfileFileIsAnErrorWithoutFallback() throws IOException {
            write(defaultLocation, MINIMAL);

            assertThatThrownBy(() -> loader().locate(null, "acme"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("--profile acme")
                .hasMessageContaining(profileFile("acme").toString());
            env.put("INUBIT_MCP_PROFILE", "acme");
            assertThatThrownBy(() -> loader().locate())
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("INUBIT_MCP_PROFILE=acme")
                .hasMessageContaining(profileFile("acme").toString());
        }

        @Test
        void anInvalidProfileNameInTheEnvironmentIsAnErrorAndNeverAPath() throws IOException {
            write(home.resolve("x.yaml"), MINIMAL);
            env.put("INUBIT_MCP_PROFILE", "../../x");

            assertThatThrownBy(() -> loader().locate())
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("INUBIT_MCP_PROFILE")
                .hasMessageContaining(ProfileInfo.NAME_PATTERN.pattern());
        }

        @Test
        void theSelectedProfileMustBeTheOneInTheFile() throws IOException {
            write(profileFile("acme"), profileYaml("globex"));

            assertThatThrownBy(() -> loader().load(null, "acme"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("profile.name 'globex'")
                .hasMessageContaining("--profile acme");
            env.put("INUBIT_MCP_PROFILE", "acme");
            assertThatThrownBy(() -> loader().load(null, null))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("profile.name 'globex'")
                .hasMessageContaining("INUBIT_MCP_PROFILE=acme");
        }

        @Test
        void anInvalidDeclaredNameIsNotPrintedInTheMismatchError() throws IOException {
            // 002 US2 review P3a: no terminal control sequences from the file in the message
            write(profileFile("acme"), MINIMAL.replace("name: acme",
                "name: \"x\\e[2Jcleared\\u0007\""));

            assertThatThrownBy(() -> loader().load(null, "acme"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("profile.name (invalid profile.name)")
                .hasMessageNotContaining("\u001b").hasMessageNotContaining("[2J")
                .hasMessageNotContaining("\u0007");
        }

        @Test
        void theReservedNameAuditCannotBeSelected() throws IOException {
            write(profileFile("audit"), profileYaml("audit"));
            env.put("INUBIT_MCP_PROFILE", "audit");

            assertThatThrownBy(() -> loader().locate())
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("INUBIT_MCP_PROFILE").hasMessageContaining("audit");
        }

        @Test
        void aMatchingProfileLoads() throws IOException {
            Path acme = write(profileFile("acme"), profileYaml("acme"));

            LoadedConfig loaded = loader().load(null, "acme");

            assertThat(loaded.source()).isEqualTo(acme);
            assertThat(loaded.config().profile().name()).isEqualTo("acme");
        }

        @Test
        void anExplicitConfigFileNeedsNoMatchingName() throws IOException {
            Path cli = write(home.resolve("cli.yaml"), profileYaml("globex"));

            assertThat(loader().load(cli.toString(), null).config().profile().name())
                .isEqualTo("globex");
        }

        @Test
        void loadUsesTheLocatedFile() throws IOException {
            Path cli = write(home.resolve("cli.yaml"), MINIMAL);

            LoadedConfig loaded = loader().load(cli.toString());

            assertThat(loaded.source()).isEqualTo(cli);
            assertThat(loaded.config().groups()).hasSize(1);
        }
    }

    @Nested
    class Parsing {

        @Test
        void parsesStagesAndServersInConfigOrder() {
            LoadedConfig loaded = load("full.yaml");

            assertThat(loaded.config().groups()).extracting(GroupConfig::name)
                .containsExactly("dev", "test", "prod");
            assertThat(loaded.config().groups().get(1).nodes())
                .extracting(NodeConfig::name)
                .containsExactly("inubit01", "inubit02");
            assertThat(loaded.config().effectiveNodes()).extracting(s -> s.id().value())
                .containsExactly("dev/inubit01", "test/inubit01", "test/inubit02",
                    "prod/inubit01", "prod/inubit02");
            assertThat(loaded.credentialKeys()).isEmpty();
        }

        @Test
        void parsesTopLevelSettings() {
            ProfileConfig config = load("full.yaml").config();

            assertThat(config.logLevel()).isEqualTo(LogLevel.DEBUG);
            assertThat(config.auditDirectory()).isEqualTo(home.resolve("audit-dir"));
            assertThat(config.resultLimits()).isEqualTo(new ResultLimits(20, 1000));
        }

        @Test
        void topLevelDefaultsApplyWhenOmitted() {
            ProfileConfig config = load("minimal.yaml").config();

            assertThat(config.logLevel()).isEqualTo(LogLevel.INFO);
            // 002 research D-7: one audit directory per profile, below the injected home
            assertThat(config.auditDirectory())
                .isEqualTo(home.resolve(".inubit-mcp").resolve(config.profile().name())
                    .resolve("audit"));
            assertThat(config.resultLimits()).isEqualTo(new ResultLimits(100, 50000));
            assertThat(ResultLimits.DEFAULT).isEqualTo(new ResultLimits(100, 50000));
        }

        @Test
        void partialResultLimitsKeepTheOtherDefault() {
            ProfileConfig config = loader().parse(MINIMAL + "resultLimits:\n  maxItems: 7\n",
                home.resolve("inline.yaml")).config();

            assertThat(config.resultLimits()).isEqualTo(new ResultLimits(7, 50000));
        }

        @Test
        void builtInDefaultsApplyToEveryInheritedField() {
            EffectiveNodeConfig server = server(load("minimal.yaml"), "dev/node1");

            assertThat(server.timeout()).isEqualTo(Duration.parse("PT5S"));
            assertThat(server.cliTimeout()).isEqualTo(Duration.parse("PT30S"));
            assertThat(server.cliExportTimeout()).isEqualTo(Duration.parse("PT120S"));
            assertThat(server.hangingThreshold()).isEqualTo(Duration.parse("PT60M"));
            assertThat(server.confirmationTtl()).isEqualTo(Duration.parse("PT5M"));
            assertThat(server.inventory().owner()).as("no built-in owner (FR-014)")
                .isEmpty();
            assertThat(server.inventory().cacheTtl()).isEqualTo(Duration.parse("PT10M"));
            assertThat(server.write().enabled()).isFalse();
            assertThat(server.write().productionOptIn()).isFalse();
            assertThat(server.write().confirmation()).isEqualTo(ConfirmationMode.SERVER);
            assertThat(server.versionLine()).isEqualTo(VersionSetting.AUTO);
            assertThat(server.production()).isFalse();
            assertThat(server.allowInsecureHttp()).isFalse();
            assertThat(server.tls().trustStore()).isEmpty();
            assertThat(server.tls().disableHostnameVerification()).isFalse();
            assertThat(server.tls().pinnedCertificateSha256()).isEmpty();
            assertThat(server.cli().home()).isEmpty();
            assertThat(server.cli().javaHome()).isEmpty();
            assertThat(server.cliConfigured()).isFalse();
        }

        @Test
        void defaultsSectionAppliesWhereStageAndServerAreSilent() {
            EffectiveNodeConfig server = server(load("full.yaml"), "dev/inubit01");

            assertThat(server.timeout()).isEqualTo(Duration.parse("PT7S"));
            assertThat(server.cliTimeout()).isEqualTo(Duration.parse("PT31S"));
            assertThat(server.cliExportTimeout()).isEqualTo(Duration.parse("PT121S"));
            assertThat(server.hangingThreshold()).isEqualTo(Duration.parse("PT61M"));
            assertThat(server.confirmationTtl()).isEqualTo(Duration.parse("PT6M"));
            assertThat(server.inventory().owner()).contains("DEFOWNER");
            assertThat(server.inventory().cacheTtl()).isEqualTo(Duration.parse("PT11M"));
            assertThat(server.cli().home()).contains(home.resolve("client"));
            assertThat(server.cli().javaHome()).contains(Path.of("/opt/jdk17"));
            assertThat(server.cliConfigured()).isTrue();
        }

        @Test
        void stageOverridesDefaults() {
            EffectiveNodeConfig server = server(load("full.yaml"), "test/inubit01");

            assertThat(server.timeout()).isEqualTo(Duration.parse("PT8S"));
            assertThat(server.cliTimeout()).isEqualTo(Duration.parse("PT32S"));
            assertThat(server.cliExportTimeout()).isEqualTo(Duration.parse("PT122S"));
            assertThat(server.hangingThreshold()).isEqualTo(Duration.parse("PT62M"));
            assertThat(server.confirmationTtl()).isEqualTo(Duration.parse("PT7M"));
            assertThat(server.inventory().owner()).contains("STAGEOWNER");
            assertThat(server.inventory().cacheTtl()).isEqualTo(Duration.parse("PT11M"));
            assertThat(server.versionLine()).isEqualTo(VersionSetting.V8_1);
            assertThat(server.write().enabled()).isTrue();
            assertThat(server.write().confirmation()).isEqualTo(ConfirmationMode.SERVER);
            assertThat(server.tls().trustStore())
                .contains(home.resolve(".config/inubit-mcp/truststore.p12"));
            assertThat(server.cli().home()).contains(Path.of("/opt/stage-client"));
            assertThat(server.cli().javaHome()).contains(Path.of("/opt/jdk17"));
        }

        @Test
        void serverOverridesStageFieldByField() {
            EffectiveNodeConfig server = server(load("full.yaml"), "test/inubit02");

            assertThat(server.timeout()).isEqualTo(Duration.parse("PT9S"));
            assertThat(server.cliTimeout()).isEqualTo(Duration.parse("PT33S"));
            assertThat(server.cliExportTimeout()).isEqualTo(Duration.parse("PT123S"));
            assertThat(server.hangingThreshold()).isEqualTo(Duration.parse("PT63M"));
            assertThat(server.confirmationTtl()).isEqualTo(Duration.parse("PT8M"));
            assertThat(server.inventory().owner()).contains("SRVOWNER");
            assertThat(server.inventory().cacheTtl()).isEqualTo(Duration.parse("PT13M"));
            assertThat(server.versionLine()).isEqualTo(VersionSetting.V9_X);
            assertThat(server.write().enabled()).isFalse();
            assertThat(server.write().confirmation()).isEqualTo(ConfirmationMode.CLIENT);
            // trustStore comes from the stage, the other TLS fields from the server
            assertThat(server.tls().trustStore())
                .contains(home.resolve(".config/inubit-mcp/truststore.p12"));
            assertThat(server.tls().disableHostnameVerification()).isTrue();
            assertThat(server.tls().pinnedCertificateSha256()).contains(
                "AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89");
            assertThat(server.cli().url())
                .isEqualTo(URI.create(
                    "https://cli.example.test:8443/ibis/servlet/IBISSoapServlet"));
            assertThat(server.cli().home()).contains(Path.of("/opt/server-client"));
            assertThat(server.cli().javaHome()).contains(Path.of("/opt/server-jdk"));
        }

        @Test
        void cliUrlDefaultsToTheSoapServletOfTheBaseUrl() {
            LoadedConfig loaded = load("full.yaml");

            assertThat(server(loaded, "test/inubit01").cli().url()).isEqualTo(
                URI.create(
                    "https://inubit-test-01.example.test:8443/ibis/servlet/IBISSoapServlet"));
            assertThat(server(loaded, "dev/inubit01").baseUrl())
                .isEqualTo(URI.create("https://inubit-dev-01.example.test:8443"));
        }

        @Test
        void productionIsAStagePropertyAndLocksWriteAccessWithoutOptIn() {
            LoadedConfig loaded = load("full.yaml");
            EffectiveNodeConfig optedIn = server(loaded, "prod/inubit01");
            EffectiveNodeConfig locked = server(loaded, "prod/inubit02");

            assertThat(optedIn.production()).isTrue();
            assertThat(optedIn.write().productionOptIn()).isTrue();
            assertThat(optedIn.effectiveWriteEnabled()).isTrue();
            assertThat(locked.production()).isTrue();
            assertThat(locked.write().enabled()).isTrue();
            assertThat(locked.effectiveWriteEnabled()).isFalse();
            assertThat(locked.allowInsecureHttp()).isTrue();
            assertThat(server(loaded, "dev/inubit01").effectiveWriteEnabled()).isTrue();
            assertThat(server(loaded, "test/inubit02").effectiveWriteEnabled()).isFalse();
        }

        @Test
        void topLevelXKeysAndAnchorsAreAccepted() {
            LoadedConfig loaded = load("anchors.yaml");

            for (String id : List.of("dev/node1", "qa/node1", "qa/node2")) {
                EffectiveNodeConfig server = server(loaded, id);
                assertThat(server.tls().trustStore())
                    .contains(home.resolve(".config/inubit-mcp/truststore.p12"));
                assertThat(server.tls().disableHostnameVerification()).isTrue();
                assertThat(server.tls().pinnedCertificateSha256()).isPresent();
            }
        }

        @Test
        void anchorsOnSequencesAreResolved() {
            String yaml = """
                profile:
                  name: acme
                x-nodes: &servers
                  - name: node1
                    baseUrl: https://inubit.example.test:8443
                groups:
                  - name: a
                    nodes: *servers
                  - name: b
                    nodes: *servers
                """;

            assertThat(loader().parse(yaml, home.resolve("seq.yaml")).config().effectiveNodes())
                .extracting(s -> s.id().value())
                .containsExactly("a/node1", "b/node1");
        }

        @Test
        void anchorsOnScalarsAreRejectedWithAHint() {
            // Jackson's YAML parser does not report anchors on scalar values
            String yaml = MINIMAL + "x-t: &t PT3S\ndefaults:\n  timeout: *t\n";

            assertThatThrownBy(() -> loader().parse(yaml, home.resolve("scalar.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Undefined alias '*t'")
                .hasMessageContaining("mappings and sequences");
        }

        @Test
        void unknownTopLevelKeyIsRejected() {
            assertThatThrownBy(() -> load("unknown-top-level-key.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'logLevl'");
        }

        @Test
        void unknownNestedKeyIsRejectedWithItsPath() {
            assertThatThrownBy(() -> load("unknown-server-key.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'tiemout'")
                .hasMessageContaining("groups[0].nodes[0]");
        }

        @Test
        void xKeysBelowTheTopLevelAreRejected() {
            assertThatThrownBy(() -> load("nested-x-key.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'x-comment'");
        }

        @Test
        void credentialKeysAreReportedWithTheirPathsAndNeverTheirValues() {
            LoadedConfig loaded = load("credentials-in-yaml.yaml");

            assertThat(loaded.credentialKeys()).containsExactlyInAnyOrder(
                "username", "x-shared.password", "groups[0].credentials",
                "groups[0].nodes[0].username", "groups[0].nodes[0].password",
                "groups[0].nodes[0].tls.trustStorePassword");
            assertThat(loaded.toString()).doesNotContain("do-not-put-me-here", "jdoe",
                "in-an-x-block", "also-not-here", "top-level-user", "group-level-secret");
            assertThat(loaded.config().effectiveNodes()).hasSize(1);
        }

        @Test
        void duplicateKeysAreRejected() {
            assertThatThrownBy(() -> load("duplicate-key.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("name");
        }

        @Test
        void malformedYamlIsRejectedWithItsLocation() {
            assertThatThrownBy(() -> load("malformed.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("malformed.yaml")
                .hasMessageContaining("line");
        }

        @Test
        void undefinedAliasIsRejected() {
            assertThatThrownBy(() -> load("undefined-alias.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("missing");
        }

        @Test
        void emptyDocumentIsRejected() {
            assertThatThrownBy(() -> loader().parse("# nothing\n", home.resolve("empty.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("empty");
        }

        @Test
        void topLevelSequenceIsRejected() {
            assertThatThrownBy(() -> loader().parse("- a\n- b\n", home.resolve("list.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("mapping");
        }

        @Test
        void invalidValueIsRejected() {
            assertThatThrownBy(() -> loader().parse(MINIMAL + "logLevel: VERBOSE\n",
                home.resolve("bad.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("logLevel")
                .hasMessageContaining("ERROR, WARN, INFO, DEBUG, TRACE")
                .hasMessageNotContaining("VERBOSE");
        }

        @Test
        void explicitNullAuditDirectoryUsesTheDefault() {
            ProfileConfig config = loader().parse(MINIMAL + "auditDirectory: null\n",
                home.resolve("null.yaml")).config();

            assertThat(config.auditDirectory()).isEqualTo(home.resolve(".inubit-mcp/acme/audit"));
        }

        @Test
        void twoProfilesGetSeparateDefaultAuditDirectories() {
            ProfileConfig acme = loader().parse(MINIMAL, home.resolve("acme.yaml")).config();
            ProfileConfig globex = loader().parse(MINIMAL.replace("name: acme", "name: globex"),
                home.resolve("globex.yaml")).config();

            assertThat(acme.auditDirectory()).isEqualTo(home.resolve(".inubit-mcp/acme/audit"));
            assertThat(globex.auditDirectory())
                .isEqualTo(home.resolve(".inubit-mcp/globex/audit"));
        }

        @Test
        void anInvalidProfileNameNeverBecomesPartOfTheDefaultAuditDirectory() {
            // the name is reported by ConfigValidator; the server never starts with it
            ProfileConfig config = loader().parse(MINIMAL.replace("name: acme",
                "name: \"../../etc\""), home.resolve("odd.yaml")).config();

            assertThat(config.auditDirectory().normalize().toString()).doesNotContain("etc");
            assertThat(config.auditDirectory())
                .isEqualTo(home.resolve(".inubit-mcp/(invalid profile.name)/audit"))
                .as("not the 001 directory").isNotEqualTo(home.resolve(".inubit-mcp/audit"));
            assertThat(config.auditDirectory().normalize().startsWith(home.resolve(".inubit-mcp")))
                .isTrue();
        }

        @Test
        void durationsMustBeIsoStrings() {
            for (String value : new String[] {"5", "abc", "true", "{a: 1}"}) {
                String yaml = MINIMAL + "defaults:\n  timeout: " + value + "\n";
                assertThatThrownBy(() -> loader().parse(yaml, home.resolve("d.yaml")))
                    .as(value)
                    .isInstanceOf(ConfigException.class)
                    .hasMessageContaining("defaults.timeout")
                    .hasMessageContaining("ISO-8601");
            }
        }

        @Test
        void nestedDurationErrorsNameTheKeyPath() {
            String yaml = MINIMAL.replace("baseUrl:", "cliTimeout: 30\n        baseUrl:");

            assertThatThrownBy(() -> loader().parse(yaml, home.resolve("d.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("groups[0].nodes[0].cliTimeout");
        }

        @Test
        void userInfoInUrlsIsReportedAndTheValuesAreDroppedWithoutEcho() {
            String yaml = """
                profile:
                  name: acme
                groups:
                  - name: dev
                    cli:
                      url: https://cliuser:cl1pw@cli.example.test/ibis/servlet/IBISSoapServlet
                    nodes:
                      - name: node1
                        baseUrl: https://jdoe:hunter2@inubit.example.test:8443
                """;

            LoadedConfig loaded = loader().parse(yaml, home.resolve("u.yaml"));

            assertThat(loaded.urlProblems()).hasSize(2);
            assertThat(loaded.urlProblems()).anySatisfy(p -> assertThat(p)
                .contains("dev/node1", "baseUrl", "user info"));
            assertThat(loaded.urlProblems()).anySatisfy(p -> assertThat(p)
                .contains("groups[0] 'dev'", "cli.url", "user info"));
            // feature 011 (review T013-T014 r1): the advice names the two sources
            assertThat(loaded.urlProblems()).allSatisfy(p -> assertThat(p)
                .contains("credential store", "AWS Parameter Store")
                .doesNotContain("environment variables"));
            GroupConfig stage = loaded.config().groups().get(0);
            assertThat(stage.cli().url()).isEmpty();
            assertThat(stage.nodes().get(0).baseUrl()).isEmpty();
            assertThat(loaded.toString() + loaded.urlProblems())
                .doesNotContain("hunter2", "jdoe", "cl1pw", "cliuser", "example.test");
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "https://jdoe:hunter2@inubit.example.test:8443",
            "https://jdoe:hunter2@x@inubit.example.test:8443",
            "https://jdoe:hunter2/q@inubit.example.test:8443",
            "https://jdoe:hunter2#x@inubit.example.test:8443",
            "https://jdoe:hunter2?x@inubit.example.test:8443",
            "https://inubit.example.test:8443/path@hunter2",
            "https://jdoe:hunter2@bad host"})
        void anyAtSignInTheBaseUrlCountsAsUserInfoAndDropsTheValue(String url) {
            String yaml = MINIMAL.replace("https://inubit.example.test:8443", "\"" + url + "\"");

            LoadedConfig loaded = loader().parse(yaml, home.resolve("at.yaml"));

            assertThat(loaded.urlProblems()).singleElement().satisfies(p -> assertThat(p)
                .contains("dev/node1", "baseUrl", "user info")
                .doesNotContain("hunter2", "jdoe", "example.test"));
            assertThat(loaded.config().groups().get(0).nodes().get(0).baseUrl()).isEmpty();
            assertThat(loaded.toString()).doesNotContain("hunter2", "jdoe");
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "https://jdoe:hunter2@x@cli.example.test/x",
            "https://jdoe:hunter2/q@cli.example.test/x",
            "https://jdoe:hunter2#x@cli.example.test/x"})
        void anyAtSignInTheCliUrlCountsAsUserInfoAndDropsTheValue(String url) {
            String yaml = MINIMAL + "        cli:\n          url: \"" + url + "\"\n";

            LoadedConfig loaded = loader().parse(yaml, home.resolve("at-cli.yaml"));

            assertThat(loaded.urlProblems()).singleElement().satisfies(p -> assertThat(p)
                .contains("dev/node1", "cli.url", "user info")
                .doesNotContain("hunter2", "jdoe", "example.test"));
            assertThat(server(loaded, "dev/node1").cli().url()).isEqualTo(URI.create(
                "https://inubit.example.test:8443/ibis/servlet/IBISSoapServlet"));
            assertThat(loaded.toString()).doesNotContain("hunter2", "jdoe");
        }

        @Test
        void queryAndFragmentInTheBaseUrlAreReportedAndStripped() {
            String yaml = MINIMAL.replace("https://inubit.example.test:8443",
                "https://inubit.example.test:8443/base/?token=abc#frag");

            LoadedConfig loaded = loader().parse(yaml, home.resolve("q.yaml"));

            assertThat(loaded.urlProblems()).singleElement().satisfies(p -> assertThat(p)
                .contains("dev/node1", "query or fragment").doesNotContain("abc"));
            assertThat(server(loaded, "dev/node1").baseUrl())
                .isEqualTo(URI.create("https://inubit.example.test:8443/base"));
            assertThat(loaded.toString()).doesNotContain("token=abc");
        }

        @Test
        void malformedUrlIsRejectedWithoutEchoingIt() {
            String yaml = MINIMAL.replace("https://inubit.example.test:8443",
                "\"https://bad host/hunter2\"");

            assertThatThrownBy(() -> loader().parse(yaml, home.resolve("m.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("groups[0].nodes[0].baseUrl")
                .hasMessageNotContaining("hunter2");
        }

        @Test
        void effectiveConfigRejectsUrlsWithUserInfo() {
            NodeConfig entry = new NodeConfig("node1",
                java.util.Optional.of(URI.create("https://u:secretpw@h.example.test")), false, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
            GroupConfig stage = new GroupConfig("dev", false, List.of(entry), null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null);

            assertThatThrownBy(() -> EffectiveNodeConfig.resolve(Defaults.EMPTY, stage, entry,
                "INUBIT_ACME", SecretPlan.resolve(CredentialsConfig.EMPTY, "INUBIT_ACME", stage,
                    entry)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("secretpw");
        }

        @ParameterizedTest
        @ValueSource(strings = {"https://u:secretpw#x@h.example.test",
            "https://h.example.test/secretpw@x"})
        void effectiveConfigRejectsUrlsWithAnyAtSign(String url) {
            NodeConfig entry = new NodeConfig("node1",
                java.util.Optional.of(URI.create(url)), false, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
            GroupConfig stage = new GroupConfig("dev", false, List.of(entry), null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null);

            assertThatThrownBy(() -> EffectiveNodeConfig.resolve(Defaults.EMPTY, stage, entry,
                "INUBIT_ACME", SecretPlan.resolve(CredentialsConfig.EMPTY, "INUBIT_ACME", stage,
                    entry)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("secretpw");
        }

        @Test
        void trailingSlashesAreRemovedFromThePathOnly() {
            String yaml = MINIMAL.replace("https://inubit.example.test:8443",
                "https://inubit.example.test:8443/base//");

            assertThat(server(loader().parse(yaml, home.resolve("s.yaml")), "dev/node1").baseUrl())
                .isEqualTo(URI.create("https://inubit.example.test:8443/base"));
        }

        @Test
        void mergeKeysAreRejectedWithAHint() {
            String yaml = """
                profile:
                  name: acme
                x-tls: &tls
                  disableHostnameVerification: false
                groups:
                  - name: dev
                    tls:
                      <<: *tls
                    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test:8443
                """;

            assertThatThrownBy(() -> loader().parse(yaml, home.resolve("merge.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Merge keys")
                .hasMessageContaining("anchor");
        }

        @Test
        void multipleYamlDocumentsAreRejected() {
            assertThatThrownBy(() -> loader().parse(MINIMAL + "---\n" + MINIMAL,
                home.resolve("multi.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("one YAML document");
        }

        @Test
        void nullListEntriesAreRejectedWithTheirPath() {
            String yaml = "profile:\n  name: acme\ngroups:\n  - name: dev\n    nodes:\n      -\n";

            assertThatThrownBy(() -> loader().parse(yaml, home.resolve("null-entry.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Empty list entry at groups[0].nodes[0]");
        }

        @Test
        void serverIdsIncludeServersWithoutBaseUrl() {
            ProfileConfig config = loader().parse("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                      - name: INVALID
                """, home.resolve("ids.yaml")).config();

            assertThat(config.nodeIds()).containsExactly(NodeId.parse("dev/node1"));
            assertThat(config.resolvableNodes()).isEmpty();
        }

        @Test
        void unreadableFileIsReported() {
            Path missing = home.resolve("missing.yaml");

            assertThatThrownBy(() -> loader().loadFile(missing))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining(missing.toString());
        }
    }

    /**
     * Feature 009 (T005, research D-2, contracts/configuration-delta.md): {@code versionLine}
     * accepts {@code AUTO}, {@code V8_1}, {@code V9_X} or a full version as a string; feature 012
     * (T003, FR-002) adds {@code V6_1}; feature 017 (T003, research D-9) adds {@code V9_0};
     * feature 025 (T004, FR-001, research D-1) adds {@code V7_4}.
     */
    @Nested
    class VersionLineValues {

        private static final String EXPECTED =
            "expected AUTO, V6_1, V7_4, V8_1, V9_0, V9_X or a full version such as \"8.1.17\"";

        private VersionSetting nodeSetting(String value) {
            String yaml = MINIMAL.replace("baseUrl:",
                "versionLine: " + value + "\n        baseUrl:");
            return server(loader().parse(yaml, home.resolve("v.yaml")), "dev/node1")
                .versionLine();
        }

        @Test
        void theThreeKeywordsKeepTheirSpelling() {
            assertThat(nodeSetting("AUTO")).isEqualTo(VersionSetting.AUTO)
                .isInstanceOf(VersionSetting.Auto.class);
            assertThat(nodeSetting("V8_1")).isEqualTo(new VersionSetting.Line(8,
                OptionalInt.of(1)));
            assertThat(nodeSetting("V9_X")).isEqualTo(new VersionSetting.Line(9,
                OptionalInt.empty()));
            assertThat(List.of(nodeSetting("AUTO"), nodeSetting("V8_1"), nodeSetting("V9_X"))
                .stream().map(VersionSetting::text)).containsExactly("AUTO", "V8_1", "V9_X");
        }

        @Test
        void sixOneIsALineAndAFourPartPin() {
            assertThat(nodeSetting("V6_1")).isEqualTo(VersionSetting.V6_1);
            assertThat(nodeSetting("V6_1").text()).isEqualTo("V6_1");
            assertThat(nodeSetting("\"6.1.0.89-HF1\"")).isEqualTo(new VersionSetting.Pinned(
                new InubitVersion(6, 1, OptionalInt.of(0), OptionalInt.of(89), "6.1.0.89-HF1")));
        }

        @Test
        void sevenFourIsALineAndAFourPartPin() {
            assertThat(nodeSetting("V7_4")).isEqualTo(VersionSetting.V7_4);
            assertThat(nodeSetting("V7_4").text()).isEqualTo("V7_4");
            assertThat(nodeSetting("\"7.4.0.90-HF1\"").text()).isEqualTo("7.4.0.90-HF1");
        }

        @Test
        void nineZeroIsALineBesideTheMajorOnlyLine() {
            assertThat(nodeSetting("V9_0")).isEqualTo(VersionSetting.V9_0)
                .isEqualTo(new VersionSetting.Line(9, OptionalInt.of(0)));
            assertThat(nodeSetting("V9_0").text()).isEqualTo("V9_0");
            assertThat(nodeSetting("V9_X")).isEqualTo(VersionSetting.V9_X);
        }

        @Test
        void aFullVersionIsAPin() {
            VersionSetting pinned = nodeSetting("\"8.1.17\"");

            assertThat(pinned).isInstanceOf(VersionSetting.Pinned.class);
            InubitVersion version = ((VersionSetting.Pinned) pinned).version();
            assertThat(version.major()).isEqualTo(8);
            assertThat(version.minor()).isEqualTo(1);
            assertThat(version.patch()).hasValue(17);
            assertThat(pinned.text()).isEqualTo("8.1.17");
            assertThat(nodeSetting("8.1.17").text()).as("unquoted, YAML reads it as text")
                .isEqualTo("8.1.17");
        }

        @Test
        void aPinKeepsItsSuffix() {
            VersionSetting pinned = nodeSetting("\"9.0.7-HF1\"");

            assertThat(pinned).isInstanceOf(VersionSetting.Pinned.class);
            assertThat(((VersionSetting.Pinned) pinned).version().patch()).hasValue(7);
            assertThat(pinned.text()).isEqualTo("9.0.7-HF1");
        }

        @Test
        void surroundingBlanksAreIgnored() {
            assertThat(nodeSetting("\" V8_1 \"").text()).isEqualTo("V8_1");
            assertThat(nodeSetting("\" 8.1.17 \"").text()).isEqualTo("8.1.17");
        }

        @ParameterizedTest
        @ValueSource(strings = {"8.1", "\"8.1\"", "\"6.1\"", "\"V10\"", "auto", "\"\"", "17", "true",
            "\"x8.1.17\"", "V7_X"})
        void anythingElseIsRefusedWithoutEcho(String value) {
            String yaml = MINIMAL.replace("baseUrl:",
                "versionLine: " + value + "\n        baseUrl:");

            assertThatThrownBy(() -> loader().parse(yaml, home.resolve("v.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageStartingWith("Invalid versionLine at groups[0].nodes[0].versionLine")
                .hasMessageEndingWith(EXPECTED)
                .hasMessageNotContaining("V10");
        }

        @Test
        void aGroupValueIsCheckedToo() {
            String yaml = MINIMAL.replace("    nodes:", "    versionLine: 9.0\n    nodes:");

            assertThatThrownBy(() -> loader().parse(yaml, home.resolve("v.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Invalid versionLine at groups[0].versionLine in ")
                .hasMessageEndingWith(EXPECTED);
        }

        @Test
        void otherInvalidValuesKeepTheGenericMessage() {
            assertThatThrownBy(() -> loader().parse(MINIMAL + "logLevel: VERBOSE\n",
                home.resolve("bad.yaml")))
                .hasMessageStartingWith("Invalid value at logLevel");
        }
    }

    /** T011 (feature 003, FR-001): the optional top-level {@code workspace}. */
    @Nested
    class Workspace {

        @Test
        void defaultsToTheProfilesDirectoryBelowTheHome() {
            ProfileConfig config = loader().parse(MINIMAL, home.resolve("acme.yaml")).config();

            assertThat(config.workspace()).isEqualTo(home.resolve(".inubit-mcp/acme/workspace"));
            assertThat(loader().parse(MINIMAL + "workspace: null\n", home.resolve("n.yaml"))
                .config().workspace()).isEqualTo(home.resolve(".inubit-mcp/acme/workspace"));
        }

        @Test
        void twoProfilesGetSeparateDefaultWorkspaces() {
            ProfileConfig globex = loader().parse(MINIMAL.replace("name: acme", "name: globex"),
                home.resolve("globex.yaml")).config();

            assertThat(globex.workspace()).isEqualTo(home.resolve(".inubit-mcp/globex/workspace"));
        }

        @Test
        void aGivenWorkspaceIsUsedWithTheHomeExpanded() {
            assertThat(loader().parse(MINIMAL + "workspace: ~/work/acme-inubit\n",
                home.resolve("a.yaml")).config().workspace())
                .isEqualTo(home.resolve("work/acme-inubit"));
            assertThat(loader().parse(MINIMAL + "workspace: /srv/inubit/acme\n",
                home.resolve("b.yaml")).config().workspace())
                .isEqualTo(Path.of("/srv/inubit/acme"));
            // relative paths are loaded as given; ConfigValidator reports them
            assertThat(loader().parse(MINIMAL + "workspace: relative/ws\n",
                home.resolve("c.yaml")).config().workspace()).isEqualTo(Path.of("relative/ws"));
        }

        @Test
        void anInvalidProfileNameNeverBecomesPartOfTheDefaultWorkspace() {
            ProfileConfig config = loader().parse(MINIMAL.replace("name: acme",
                "name: \"../../etc\""), home.resolve("odd.yaml")).config();

            assertThat(config.workspace())
                .isEqualTo(home.resolve(".inubit-mcp/(invalid profile.name)/workspace"));
        }

        @Test
        void aWorkspaceThatIsNoPathIsRefused() {
            assertThatThrownBy(() -> loader().parse(MINIMAL + "workspace: [a, b]\n",
                home.resolve("d.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("workspace")
                .hasMessageContaining("a file system path");
        }
    }

    /** Feature 004 (T004, research D-1, D-21, contracts/configuration-delta.md). */
    @Nested
    class Development {

        private static final String LAYERED = """
            profile:
              name: acme
            defaults:
              development:
                confirmation: CLIENT
              e2eTests: CONFIRM
            groups:
              - name: dev
                development:
                  enabled: true
                e2eTests: FREE
                e2e:
                  soap:
                    baseUrl: https://inubit-dev.example.test:8443
                nodes:
                  - name: node1
                    baseUrl: https://inubit-dev.example.test:8443
                  - name: node2
                    baseUrl: https://inubit-dev-2.example.test:8443
                    development:
                      enabled: false
                      confirmation: SERVER
                    e2eTests: FORBIDDEN
                    e2e:
                      soap:
                        baseUrl: http://inubit-dev-2.example.test:8080
              - name: test
                nodes:
                  - name: node1
                    baseUrl: https://inubit-test.example.test:8443
            """;

        private LoadedConfig parse(String yaml) {
            return loader().parse(yaml, home.resolve("dev.yaml"));
        }

        @Test
        void withoutSettingsNothingIsADevelopmentNode() {
            LoadedConfig loaded = load("minimal.yaml");
            EffectiveNodeConfig server = server(loaded, "dev/node1");

            assertThat(server.development().enabled()).isFalse();
            assertThat(server.development().confirmation()).isEqualTo(ConfirmationMode.SERVER);
            assertThat(server.development().e2eTests()).isEqualTo(E2ePolicy.FORBIDDEN);
            assertThat(server.development().soapBaseUrl()).isEmpty();
        }

        @Test
        void theNodeWinsOverItsGroupAndTheGroupOverTheDefaults() {
            LoadedConfig loaded = parse(LAYERED);
            EffectiveNodeConfig fromGroup = server(loaded, "dev/node1");
            EffectiveNodeConfig fromNode = server(loaded, "dev/node2");
            EffectiveNodeConfig fromDefaults = server(loaded, "test/node1");

            assertThat(fromGroup.development().enabled()).isTrue();
            assertThat(fromGroup.development().confirmation())
                .isEqualTo(ConfirmationMode.CLIENT);
            assertThat(fromGroup.development().e2eTests()).isEqualTo(E2ePolicy.FREE);
            assertThat(fromGroup.development().soapBaseUrl())
                .contains(URI.create("https://inubit-dev.example.test:8443"));
            assertThat(fromNode.development().enabled()).isFalse();
            assertThat(fromNode.development().confirmation()).isEqualTo(ConfirmationMode.SERVER);
            assertThat(fromNode.development().e2eTests()).isEqualTo(E2ePolicy.FORBIDDEN);
            assertThat(fromNode.development().soapBaseUrl())
                .contains(URI.create("http://inubit-dev-2.example.test:8080"));
            assertThat(fromDefaults.development().enabled()).isFalse();
            assertThat(fromDefaults.development().confirmation())
                .isEqualTo(ConfirmationMode.CLIENT);
            assertThat(fromDefaults.development().e2eTests()).isEqualTo(E2ePolicy.CONFIRM);
            assertThat(fromDefaults.development().soapBaseUrl()).isEmpty();
        }

        @Test
        void theDevelopmentPolicyCarriesTheEffectiveSettings() {
            EffectiveNodeConfig server = server(parse(LAYERED), "dev/node1");

            DevelopmentPolicy policy = server.developmentPolicy();

            assertThat(policy.node()).isEqualTo(NodeId.parse("dev/node1"));
            assertThat(policy.enabled()).isTrue();
            assertThat(policy.production()).isFalse();
            assertThat(policy.confirmation()).isEqualTo(WritePolicy.Confirmation.CLIENT);
            assertThat(policy.confirmationTtl()).isEqualTo(Duration.parse("PT5M"));
            assertThat(policy.e2eTests()).isEqualTo(E2ePolicy.FREE);
            assertThat(policy.soapBaseUrl())
                .contains(URI.create("https://inubit-dev.example.test:8443"));
        }

        @Test
        void theOwnersSettingIsAnUnknownKey() {
            // research D-26: no owner kind any more; imports always name the owner with
            // --importUser, for users and user groups alike
            assertThatThrownBy(() -> parse(MINIMAL + "owners:\n  OWNERS: USER_GROUP\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'owners' at the top level");
        }

        @Test
        void unknownKeysOfTheNewSectionsAreStillRejected() {
            assertThatThrownBy(() -> parse(MINIMAL.replace("    nodes:",
                "    development:\n      enable: true\n    nodes:")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'enable'");
            assertThatThrownBy(() -> parse(MINIMAL.replace("    nodes:",
                "    e2e:\n      soap:\n        url: https://x.example.test\n    nodes:")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'url'");
            assertThatThrownBy(() -> parse(MINIMAL.replace("    nodes:",
                "    e2eTests: SOMETIMES\n    nodes:")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("FREE, CONFIRM, FORBIDDEN");
        }

        /** Feature 008 (T009, research D-1, D-2). */
        @Test
        void theRepositorySwitchIsReadOnEveryLevelAndResolvedNodeFirst() {
            LoadedConfig loaded = parse("""
                profile:
                  name: acme
                defaults:
                  development:
                    repository: WRITE
                groups:
                  - name: dev
                    development:
                      enabled: true
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-dev.example.test:8443
                      - name: node2
                        baseUrl: https://inubit-dev-2.example.test:8443
                        development:
                          repository: READ_ONLY
                  - name: test
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-test.example.test:8443
                """);

            assertThat(loaded.config().defaults().development().repository())
                .contains(RepositoryMode.WRITE);
            assertThat(loaded.config().groups().get(0).nodes().get(1).development().repository())
                .contains(RepositoryMode.READ_ONLY);
            assertThat(server(loaded, "dev/node1").development().repositoryWrite()).isTrue();
            assertThat(server(loaded, "dev/node2").development().repositoryWrite()).isFalse();
            assertThat(server(loaded, "test/node1").development().repositoryWrite()).isFalse();
            assertThat(server(loaded, "dev/node1").developmentPolicy().repositoryWrite()).isTrue();
        }

        @Test
        void withoutTheRepositorySwitchADevelopmentNodeIsReadOnly() {
            EffectiveNodeConfig server = server(parse(LAYERED), "dev/node1");

            assertThat(server.development().enabled()).isTrue();
            assertThat(server.development().repositoryWrite()).isFalse();
            assertThat(server.developmentPolicy().repositoryWrite()).isFalse();
        }

        @Test
        void anUnknownRepositoryModeIsALoaderErrorListingTheValues() {
            assertThatThrownBy(() -> parse(MINIMAL.replace("    nodes:",
                "    development:\n      repository: read-write\n    nodes:")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("development.repository")
                .hasMessageContaining("READ_ONLY, WRITE");
        }

        @Test
        void userInfoInTheSoapBaseUrlIsDroppedAndReportedWithoutTheValue() {
            LoadedConfig loaded = parse(MINIMAL.replace("    nodes:",
                "    e2e:\n      soap:\n        baseUrl: https://u:soap-secret@x.example.test\n"
                    + "    nodes:"));

            assertThat(loaded.urlProblems()).singleElement().asString()
                .contains("e2e.soap.baseUrl").doesNotContain("soap-secret");
            assertThat(server(loaded, "dev/node1").development().soapBaseUrl()).isEmpty();
            assertThat(loaded.toString()).doesNotContain("soap-secret");
        }
    }

    /** Feature 005 (T011, research D-2, contracts/configuration-delta.md). */
    @Nested
    class Deploy {

        private GroupConfig group(LoadedConfig loaded, String name) {
            return loaded.config().groups().stream().filter(g -> g.name().equals(name))
                .findFirst().orElseThrow();
        }

        @Test
        void theChainIsReadPerGroup() {
            LoadedConfig loaded = load("deploy-chain.yaml");

            assertThat(group(loaded, "dev").deploy()).isEmpty();
            DeployConfig integration = group(loaded, "int").deploy().orElseThrow();
            assertThat(integration.from()).isEqualTo("dev");
            assertThat(integration.mode()).isEqualTo(DeployMode.EXECUTE);
            assertThat(integration.exclude()).containsExactly(
                new ExcludeRule(java.util.Optional.of("GRP-SYS"), java.util.Optional.empty(),
                    java.util.Optional.empty()),
                new ExcludeRule(java.util.Optional.empty(), java.util.Optional.of("CFG_*"),
                    java.util.Optional.empty()),
                new ExcludeRule(java.util.Optional.empty(), java.util.Optional.empty(),
                    java.util.Optional.of("/Root/*/stage/**")));
            DeployConfig qa = group(loaded, "qa").deploy().orElseThrow();
            assertThat(qa.from()).isEqualTo("int");
            assertThat(qa.exclude()).isEmpty();
            assertThat(group(loaded, "prod").deploy().orElseThrow().mode())
                .isEqualTo(DeployMode.PACKAGE_ONLY);
        }

        @Test
        void theDeployConfirmationTtlDefaultsToThirtyMinutes() {
            assertThat(load("deploy-chain.yaml").config().defaults().deployConfirmationTtl())
                .contains(Duration.parse("PT45M"));
            assertThat(load("deploy-chain.yaml").config().defaults()
                .effectiveDeployConfirmationTtl()).isEqualTo(Duration.parse("PT45M"));
            assertThat(load("minimal.yaml").config().defaults().deployConfirmationTtl()).isEmpty();
            assertThat(load("minimal.yaml").config().defaults().effectiveDeployConfirmationTtl())
                .isEqualTo(Duration.parse("PT30M"));
            assertThat(Defaults.BUILTIN_DEPLOY_CONFIRMATION_TTL)
                .isEqualTo(Duration.parse("PT30M"));
        }

        @Test
        void deployOnANodeIsAnUnknownKey() {
            assertThatThrownBy(() -> load("deploy-on-node.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'deploy' at groups[1].nodes[0]");
        }

        @Test
        void theModeIsExecuteOrPackageOnly() {
            assertThatThrownBy(() -> load("deploy-unknown-mode.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("groups[1].deploy.mode")
                .hasMessageContaining("EXECUTE, PACKAGE_ONLY");
        }

        @Test
        void anExcludeEntryHasOnlyItsThreeKeys() {
            assertThatThrownBy(() -> load("deploy-unknown-exclude-key.yaml"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'path'");
        }

        @Test
        void unknownKeysOfTheDeployRecordAreRejected() {
            assertThatThrownBy(() -> loader().parse(MINIMAL.replace("    nodes:",
                "    deploy:\n      source: dev\n    nodes:"), home.resolve("d.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'source'");
        }
    }

    /** Feature 019 (T008, research D-1, contracts/configuration-delta.md). */
    @Nested
    class Knowledge {

        private LoadedConfig parse(String yaml) {
            return loader().parse(yaml, home.resolve("k.yaml"));
        }

        @Test
        void withoutTheBlockTheKnowledgeLiesInTheProfilesDirectoryAndRecordingIsOn() {
            for (String block : List.of("", "knowledge:\n", "knowledge: {}\n",
                "knowledge:\n  directory:\n  recording:\n")) {
                KnowledgeConfig knowledge = parse(MINIMAL + block).config().knowledge();

                assertThat(knowledge.directory()).as(block)
                    .isEqualTo(home.resolve(".inubit-mcp/acme/knowledge"));
                assertThat(knowledge.recording()).as(block).isTrue();
            }
        }

        @Test
        void aGivenDirectoryIsUsedWithTheHomeExpanded() {
            assertThat(parse(MINIMAL + "knowledge:\n  directory: ~/Notes/inubit/acme\n").config()
                .knowledge().directory()).isEqualTo(home.resolve("Notes/inubit/acme"));
            assertThat(parse(MINIMAL + "knowledge:\n  directory: /srv/notes\n").config()
                .knowledge().directory()).isEqualTo(Path.of("/srv/notes"));
            // relative paths are loaded as given; ConfigValidator reports them
            assertThat(parse(MINIMAL + "knowledge:\n  directory: notes\n").config()
                .knowledge().directory()).isEqualTo(Path.of("notes"));
        }

        @Test
        void recordingCanBeTurnedOff() {
            assertThat(parse(MINIMAL + "knowledge:\n  recording: false\n").config().knowledge()
                .recording()).isFalse();
            assertThat(parse(MINIMAL + "knowledge:\n  recording: true\n").config().knowledge()
                .recording()).isTrue();
        }

        @Test
        void anInvalidProfileNameNeverBecomesPartOfTheDefaultDirectory() {
            ProfileConfig config = parse(MINIMAL.replace("name: acme", "name: \"../../etc\""))
                .config();

            assertThat(config.knowledge().directory())
                .isEqualTo(home.resolve(".inubit-mcp/(invalid profile.name)/knowledge"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"yes\"", "yes", "\"false\"", "0", "[true]"})
        void aNonBooleanRecordingIsRejectedWithoutEchoingIt(String value) {
            assertThatThrownBy(() -> parse(MINIMAL + "knowledge:\n  recording: " + value + "\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessage("Invalid value at knowledge.recording in " + home.resolve("k.yaml")
                    + ": expected true or false");
        }

        @Test
        void unknownKeysAndOtherPlacesAreRejected() {
            assertThatThrownBy(() -> parse(MINIMAL + "knowledge:\n  path: /x\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'path' at knowledge");
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  knowledge:\n"
                + "    recording: false\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'knowledge' at defaults");
            assertThatThrownBy(() -> parse(MINIMAL + "knowledge:\n  directory: [a, b]\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("knowledge.directory");
        }
    }

    /** Feature 016 (T012, contracts/configuration-delta.md). */
    @Nested
    class UpdateCheck {

        private LoadedConfig parse(String yaml) {
            return loader().parse(yaml, home.resolve("u.yaml"));
        }

        @Test
        void theCheckIsOnUnlessTurnedOff() {
            assertThat(parse(MINIMAL).config().updateCheck()).isEqualTo(UpdateCheckConfig.DEFAULT);
            assertThat(UpdateCheckConfig.DEFAULT.on()).isTrue();
            assertThat(parse(MINIMAL + "updateCheck:\n  enabled: false\n").config().updateCheck()
                .on()).isFalse();
            assertThat(parse(MINIMAL + "updateCheck:\n  enabled: true\n").config().updateCheck()
                .on()).isTrue();
            assertThat(parse(MINIMAL + "updateCheck: {}\n").config().updateCheck().on()).isTrue();
            assertThat(parse(MINIMAL + "updateCheck:\n  enabled:\n").config().updateCheck())
                .as("an empty value is the default").isEqualTo(UpdateCheckConfig.DEFAULT);
        }

        @Test
        void anUnknownKeyBelowUpdateCheckIsRejected() {
            assertThatThrownBy(() -> parse(MINIMAL + "updateCheck:\n  interval: 12h\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'interval' at updateCheck");
        }

        @Test
        void updateCheckInTheDefaultsIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  updateCheck:\n"
                + "    enabled: false\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'updateCheck' at defaults");
        }

        @ParameterizedTest
        @ValueSource(strings = {"no", "off", "\"maybe\"", "0", "\"false\"", "[false]"})
        void aNonBooleanValueIsRejectedNamingTheKey(String value) {
            assertThatThrownBy(() -> parse(MINIMAL + "updateCheck:\n  enabled: " + value + "\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Invalid value at updateCheck.enabled")
                .hasMessageContaining("expected true or false")
                .hasMessageNotContaining("maybe");
        }
    }

    /** Feature 015 (T016, research R-15, contracts/configuration-delta.md). */
    @Nested
    class Archives {

        private LoadedConfig parse(String yaml) {
            return loader().parse(yaml, home.resolve("a.yaml"));
        }

        private static String onGroup(String archives) {
            return MINIMAL.replace("    nodes:", "    archives:\n" + archives + "    nodes:");
        }

        @Test
        void theOptInIsReadPerGroup() {
            assertThat(parse(onGroup("      productionOptIn: true\n")).config().groups().get(0)
                .archives()).isEqualTo(new ArchivesConfig(Optional.of(true)));
            assertThat(parse(onGroup("      productionOptIn: false\n")).config().groups().get(0)
                .archives().productionOptIn()).contains(false);
            assertThat(parse(MINIMAL).config().groups().get(0).archives())
                .isEqualTo(ArchivesConfig.EMPTY);
            assertThat(ArchivesConfig.EMPTY.productionOptIn()).isEmpty();
            assertThat(parse(onGroup("")).config().groups().get(0).archives())
                .isEqualTo(ArchivesConfig.EMPTY);
            assertThat(parse(onGroup("      productionOptIn:\n")).config().groups().get(0)
                .archives()).as("an empty value is the default").isEqualTo(ArchivesConfig.EMPTY);
        }

        @Test
        void archivesOnANodeIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(MINIMAL + "        archives:\n"
                + "          productionOptIn: true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'archives' at groups[0].nodes[0]");
        }

        @Test
        void archivesInTheDefaultsIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  archives:\n"
                + "    productionOptIn: true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'archives' at defaults");
        }

        @Test
        void anUnknownKeyBelowArchivesIsRejected() {
            assertThatThrownBy(() -> parse(onGroup("      productionOptin: true\n")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'productionOptin' at groups[0].archives");
        }

        @ParameterizedTest
        @ValueSource(strings = {"yes", "\"maybe\"", "1", "0", "\"true\"", "[true]",
            "{ on: true }"})
        void aNonBooleanValueIsRejectedNamingTheKey(String value) {
            assertThatThrownBy(() -> parse(onGroup("      productionOptIn: " + value + "\n")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("groups[0].archives.productionOptIn")
                .hasMessageContaining("true or false")
                .hasMessageNotContaining("maybe");
        }
    }

    /** Feature 020 (T002, FR-003, research D-15): {@code unsupported.queueEntryRead}. */
    @Nested
    class Unsupported {

        private LoadedConfig parse(String yaml) {
            return loader().parse(yaml, home.resolve("u.yaml"));
        }

        private static String onGroup(String unsupported) {
            return MINIMAL.replace("    nodes:", "    unsupported:" + unsupported + "    nodes:");
        }

        private UnsupportedConfig unsupportedOf(String yaml) {
            return parse(yaml).config().groups().get(0).unsupported();
        }

        @Test
        void theOptInIsReadPerGroup() {
            assertThat(unsupportedOf(onGroup("\n      queueEntryRead: true\n")))
                .isEqualTo(new UnsupportedConfig(Optional.of(true), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
            assertThat(unsupportedOf(onGroup("\n      queueEntryRead: false\n")).queueEntryRead())
                .contains(false);
            assertThat(unsupportedOf(MINIMAL)).isEqualTo(UnsupportedConfig.EMPTY);
            assertThat(UnsupportedConfig.EMPTY.queueEntryRead()).isEmpty();
            assertThat(unsupportedOf(onGroup("\n"))).as("an empty block is the default")
                .isEqualTo(UnsupportedConfig.EMPTY);
            assertThat(unsupportedOf(onGroup("\n      queueEntryRead:\n")))
                .as("an empty value is the default").isEqualTo(UnsupportedConfig.EMPTY);
            assertThat(unsupportedOf(onGroup("\n      queueEntryRead: null\n")))
                .as("null is the default").isEqualTo(UnsupportedConfig.EMPTY);
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"true\"", "1", "0", "yes", "[true]", "{ on: true }"})
        void aNonBooleanValueIsRejectedWithoutTheValue(String value) {
            assertThatThrownBy(() -> parse(onGroup("\n      queueEntryRead: " + value + "\n")))
                .isInstanceOf(ConfigException.class)
                .hasMessage("Invalid value at groups[0].unsupported.queueEntryRead in "
                    + home.resolve("u.yaml") + ": expected true or false");
        }

        @Test
        void theErrorTextsLeakNoSecret() {
            for (String value : List.of(
                "\"" + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\"",
                "[" + TestSecrets.CONFIGURED_PASSWORD + "]",
                "{ password: " + TestSecrets.CONFIGURED_PASSWORD + ", trustStorePassword: "
                    + TestSecrets.TRUST_STORE_PASSWORD + " }")) {
                assertThatThrownBy(() -> parse(onGroup("\n      queueEntryRead: " + value + "\n")))
                    .isInstanceOf(ConfigException.class)
                    .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
            }
            assertThatThrownBy(() -> parse(onGroup("\n      archiveRead: "
                + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\n")))
                .isInstanceOf(ConfigException.class)
                .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  unsupported:\n"
                + "    queueEntryRead: " + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\n"))
                .isInstanceOf(ConfigException.class)
                .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
        }

        @Test
        void anotherKeyBelowUnsupportedIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(onGroup("\n      archiveRead: true\n")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'archiveRead' at groups[0].unsupported");
        }

        @Test
        void unsupportedOnANodeIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(MINIMAL + "        unsupported:\n"
                + "          queueEntryRead: true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'unsupported' at groups[0].nodes[0]");
        }

        @Test
        void unsupportedInTheDefaultsIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  unsupported:\n"
                + "    queueEntryRead: true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'unsupported' at defaults");
        }

        /** Feature 021 (T008, FR-003, research D-17): {@code unsupported.serverLogRead}. */
        @Test
        void theServerLogOptInIsReadPerGroup() {
            assertThat(unsupportedOf(onGroup("\n      serverLogRead: true\n")))
                .isEqualTo(new UnsupportedConfig(Optional.empty(), Optional.of(true),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
            assertThat(unsupportedOf(onGroup("\n      serverLogRead: false\n")).serverLogRead())
                .contains(false);
            assertThat(UnsupportedConfig.EMPTY.serverLogRead()).isEmpty();
            assertThat(unsupportedOf(onGroup("\n      serverLogRead:\n")))
                .as("an empty value is the default").isEqualTo(UnsupportedConfig.EMPTY);
            assertThat(unsupportedOf(onGroup("\n      serverLogRead: null\n")))
                .as("null is the default").isEqualTo(UnsupportedConfig.EMPTY);
            assertThat(parse(onGroup("\n      serverLogRead: null\n")).config().effectiveNodes()
                .get(0).serverLogRead()).as("the default is off").isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"true\"", "1", "0", "yes", "[true]", "{ on: true }"})
        void aNonBooleanServerLogValueIsRejectedWithoutTheValue(String value) {
            assertThatThrownBy(() -> parse(onGroup("\n      serverLogRead: " + value + "\n")))
                .isInstanceOf(ConfigException.class)
                .hasMessage("Invalid value at groups[0].unsupported.serverLogRead in "
                    + home.resolve("u.yaml") + ": expected true or false");
        }

        @Test
        void theServerLogErrorTextsLeakNoSecret() {
            for (String value : List.of(
                "\"" + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\"",
                "[" + TestSecrets.CONFIGURED_PASSWORD + "]",
                "{ password: " + TestSecrets.CONFIGURED_PASSWORD + ", trustStorePassword: "
                    + TestSecrets.TRUST_STORE_PASSWORD + " }")) {
                assertThatThrownBy(() -> parse(onGroup("\n      serverLogRead: " + value + "\n")))
                    .isInstanceOf(ConfigException.class)
                    .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
            }
            assertThatThrownBy(() -> parse(onGroup("\n      traceRead: "
                + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\n")))
                .isInstanceOf(ConfigException.class)
                .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
            assertThatThrownBy(() -> parse(MINIMAL + "        unsupported:\n"
                + "          serverLogRead: " + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\n"))
                .isInstanceOf(ConfigException.class)
                .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  unsupported:\n"
                + "    serverLogRead: " + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\n"))
                .isInstanceOf(ConfigException.class)
                .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
        }

        @Test
        void traceReadBelowUnsupportedIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(onGroup("\n      traceRead: true\n")))
                .isInstanceOf(ConfigException.class)
                .hasMessage("Unknown key 'traceRead' at groups[0].unsupported in "
                    + home.resolve("u.yaml"));
        }

        @Test
        void theServerLogOptInOnANodeOrInTheDefaultsIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(MINIMAL + "        unsupported:\n"
                + "          serverLogRead: true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessage("Unknown key 'unsupported' at groups[0].nodes[0] in "
                    + home.resolve("u.yaml"));
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  unsupported:\n"
                + "    serverLogRead: true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'unsupported' at defaults");
        }

        @Test
        void theTwoOptInsAreIndependent() {
            LoadedConfig queueOnly = parse(onGroup(
                "\n      queueEntryRead: true\n      serverLogRead: false\n"));
            assertThat(queueOnly.config().groups().get(0).unsupported())
                .isEqualTo(new UnsupportedConfig(Optional.of(true), Optional.of(false),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
            assertThat(queueOnly.config().effectiveNodes().get(0).queueEntryRead()).isTrue();
            assertThat(queueOnly.config().effectiveNodes().get(0).serverLogRead()).isFalse();

            LoadedConfig serverLogOnly = parse(onGroup(
                "\n      queueEntryRead: false\n      serverLogRead: true\n"));
            assertThat(serverLogOnly.config().groups().get(0).unsupported())
                .isEqualTo(new UnsupportedConfig(Optional.of(false), Optional.of(true),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
            assertThat(serverLogOnly.config().effectiveNodes().get(0).queueEntryRead()).isFalse();
            assertThat(serverLogOnly.config().effectiveNodes().get(0).serverLogRead()).isTrue();
        }

        /**
         * Feature 024 (T003, FR-002, research D-5): {@code unsupported.nodeStatusRead},
         * {@code ioLogRead}, {@code nodeConfigRead} and {@code logLevelWrite}.
         */
        @ParameterizedTest
        @ValueSource(strings = {"nodeStatusRead", "ioLogRead", "nodeConfigRead", "logLevelWrite"})
        void aNodeToolOptInIsReadPerGroup(String key) {
            assertThat(unsupportedOf(onGroup("\n      " + key + ": true\n")))
                .isEqualTo(NodeToolOptIns.only(key, true));
            assertThat(unsupportedOf(onGroup("\n      " + key + ": false\n")))
                .isEqualTo(NodeToolOptIns.only(key, false));
            assertThat(unsupportedOf(onGroup("\n      " + key + ":\n")))
                .as("an empty value is the default").isEqualTo(UnsupportedConfig.EMPTY);
            assertThat(unsupportedOf(onGroup("\n      " + key + ": null\n")))
                .as("null is the default").isEqualTo(UnsupportedConfig.EMPTY);
            assertThat(NodeToolOptIns.of(parse(onGroup("\n      " + key + ": null\n")).config()
                .effectiveNodes().get(0), key)).as("the default is off").isFalse();
            assertThat(NodeToolOptIns.of(parse(MINIMAL).config().effectiveNodes().get(0), key))
                .as("no block is off").isFalse();
            assertThat(NodeToolOptIns.of(parse(onGroup("\n      " + key + ": true\n")).config()
                .effectiveNodes().get(0), key)).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"nodeStatusRead", "ioLogRead", "nodeConfigRead", "logLevelWrite"})
        void aNonBooleanNodeToolValueIsRejectedWithoutTheValue(String key) {
            for (String value : List.of("\"true\"", "1", "0", "yes", "[true]", "{ on: true }")) {
                assertThatThrownBy(() -> parse(onGroup("\n      " + key + ": " + value + "\n")))
                    .as(value)
                    .isInstanceOf(ConfigException.class)
                    .hasMessage("Invalid value at groups[0].unsupported." + key + " in "
                        + home.resolve("u.yaml") + ": expected true or false");
            }
        }

        @ParameterizedTest
        @ValueSource(strings = {"nodeStatusRead", "ioLogRead", "nodeConfigRead", "logLevelWrite"})
        void theNodeToolErrorTextsLeakNoSecret(String key) {
            for (String value : List.of(
                "\"" + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\"",
                "[" + TestSecrets.CONFIGURED_PASSWORD + "]",
                "{ password: " + TestSecrets.CONFIGURED_PASSWORD + ", trustStorePassword: "
                    + TestSecrets.TRUST_STORE_PASSWORD + " }")) {
                assertThatThrownBy(() -> parse(onGroup("\n      " + key + ": " + value + "\n")))
                    .isInstanceOf(ConfigException.class)
                    .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
            }
            assertThatThrownBy(() -> parse(MINIMAL + "        unsupported:\n"
                + "          " + key + ": " + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\n"))
                .isInstanceOf(ConfigException.class)
                .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  unsupported:\n"
                + "    " + key + ": " + TestSecrets.CREDENTIAL_PAYLOAD_VALUE + "\n"))
                .isInstanceOf(ConfigException.class)
                .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
        }

        @ParameterizedTest
        @ValueSource(strings = {"nodeStatusRead", "ioLogRead", "nodeConfigRead", "logLevelWrite"})
        void aNodeToolOptInOnANodeOrInTheDefaultsIsAnUnknownKey(String key) {
            assertThatThrownBy(() -> parse(MINIMAL + "        unsupported:\n"
                + "          " + key + ": true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessage("Unknown key 'unsupported' at groups[0].nodes[0] in "
                    + home.resolve("u.yaml"));
            assertThatThrownBy(() -> parse(MINIMAL + "defaults:\n  unsupported:\n"
                + "    " + key + ": true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'unsupported' at defaults");
        }

        @Test
        void aKeyResemblingANodeToolOptInIsAnUnknownKey() {
            assertThatThrownBy(() -> parse(onGroup("\n      logLevelRead: true\n")))
                .isInstanceOf(ConfigException.class)
                .hasMessage("Unknown key 'logLevelRead' at groups[0].unsupported in "
                    + home.resolve("u.yaml"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"nodeStatusRead", "ioLogRead", "nodeConfigRead", "logLevelWrite"})
        void aNodeToolOptInIsIndependentOfTheOthers(String key) {
            List<String> others = new ArrayList<>(NodeToolOptIns.KEYS);
            others.remove(key);

            EffectiveNodeConfig alone = parse(onGroup("\n      " + key + ": true\n"
                + "      queueEntryRead: false\n      serverLogRead: false\n"
                + others.stream().map(k -> "      " + k + ": false\n").collect(joining())))
                .config().effectiveNodes().get(0);
            assertThat(NodeToolOptIns.of(alone, key)).isTrue();
            assertThat(alone.queueEntryRead()).isFalse();
            assertThat(alone.serverLogRead()).isFalse();
            others.forEach(k -> assertThat(NodeToolOptIns.of(alone, k)).as(k).isFalse());

            EffectiveNodeConfig allButThis = parse(onGroup("\n      " + key + ": false\n"
                + "      queueEntryRead: true\n      serverLogRead: true\n"
                + others.stream().map(k -> "      " + k + ": true\n").collect(joining())))
                .config().effectiveNodes().get(0);
            assertThat(NodeToolOptIns.of(allButThis, key)).isFalse();
            assertThat(allButThis.queueEntryRead()).isTrue();
            assertThat(allButThis.serverLogRead()).isTrue();
            others.forEach(k -> assertThat(NodeToolOptIns.of(allButThis, k)).as(k).isTrue());
        }
    }

    /** Feature 010 (T003, research R-4): the {@code credentials} section at three levels. */
    @Nested
    class CredentialsSections {

        private static final String PASTED = "pasted-secret-value-1";

        private LoadedConfig parse(String yaml) {
            return loader().parse(yaml, home.resolve("c.yaml"));
        }

        /** {@code MINIMAL} with {@code groupLines} and {@code nodeLines} (unindented) inserted. */
        private String withCredentials(String groupLines, String nodeLines) {
            return MINIMAL
                .replace("    nodes:\n", indent(groupLines, 4) + "    nodes:\n")
                .replace("        baseUrl: https://inubit.example.test:8443\n",
                    "        baseUrl: https://inubit.example.test:8443\n"
                        + indent(nodeLines, 8));
        }

        private static String indent(String lines, int spaces) {
            return lines.isEmpty() ? "" : lines.indent(spaces);
        }

        private void assertRefused(String yaml, String... expected) {
            assertThatThrownBy(() -> parse(yaml))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("c.yaml")
                .hasMessageContainingAll(expected)
                .hasMessageNotContaining(PASTED);
        }

        @Test
        void sourcesAndParameterNamesAreLoadedAtAllLevels() {
            String yaml = """
                profile:
                  name: acme
                credentials:
                  envPrefix: INUBIT_ACME
                  source:
                    type: credentialStore
                    prefix: INUBIT_ACME
                groups:
                  - name: prod
                    credentials:
                      source:
                        type: awsParameterStore
                        region: eu-central-1
                        awsProfile: test-profile
                      parameters:
                        username: /inubit/prod/username
                        password: /inubit/prod/password
                        trustStorePassword: /inubit/prod/ts-pass
                        e2eUsername: /inubit/prod/e2e-user
                        e2ePassword: /inubit/prod/e2e-pass
                    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test:8443
                        credentials:
                          parameters:
                            password: /inubit/prod/node1/password
                      - name: node2
                        baseUrl: https://inubit.example.test:8444
                        credentials:
                          source: { type: credentialStore }
                """;

            LoadedConfig loaded = parse(yaml);
            ProfileConfig config = loaded.config();
            GroupConfig group = config.groups().get(0);

            assertThat(loaded.credentialKeys()).isEmpty();
            assertThat(config.credentials().envPrefix()).contains("INUBIT_ACME");
            assertThat(config.credentials().source()).contains(
                new SecretSourceConfig.SystemStore(Optional.of("INUBIT_ACME")));
            assertThat(config.credentials().parameters()).isEmpty();
            assertThat(group.credentials().source()).contains(
                new SecretSourceConfig.AwsParameterStore("eu-central-1",
                    Optional.of("test-profile")));
            assertThat(group.credentials().parameters()).contains(new ParameterNames(
                Optional.of("/inubit/prod/username"), Optional.of("/inubit/prod/password"),
                Optional.of("/inubit/prod/ts-pass"), Optional.of("/inubit/prod/e2e-user"),
                Optional.of("/inubit/prod/e2e-pass")));
            assertThat(group.credentials().envPrefix()).isEmpty();
            NodeConfig node1 = group.nodes().get(0);
            assertThat(node1.credentials().source()).isEmpty();
            assertThat(node1.credentials().parameters()).contains(new ParameterNames(
                Optional.empty(), Optional.of("/inubit/prod/node1/password"), Optional.empty(),
                Optional.empty(), Optional.empty()));
            assertThat(group.nodes().get(1).credentials().source())
                .contains(new SecretSourceConfig.SystemStore(Optional.empty()));
        }

        @Test
        void withoutCredentialsSectionsGroupsAndNodesHaveEmptyOnes() {
            ProfileConfig config = parse(MINIMAL).config();

            assertThat(config.credentials()).isEqualTo(CredentialsConfig.EMPTY);
            assertThat(config.groups().get(0).credentials()).isEqualTo(CredentialsConfig.EMPTY);
            assertThat(config.groups().get(0).nodes().get(0).credentials())
                .isEqualTo(CredentialsConfig.EMPTY);
        }

        @ParameterizedTest
        @ValueSource(strings = {"credentials:\n", "credentials: null\n", "credentials: {}\n",
            "credentials:\n  source:\n  parameters:\n"})
        void anEmptyOrNullSectionOnAGroupOrNodeIsTreatedAsAbsent(String section) {
            LoadedConfig loaded = parse(withCredentials(section, section));

            assertThat(loaded.credentialKeys()).isEmpty();
            GroupConfig group = loaded.config().groups().get(0);
            assertThat(group.credentials()).isEqualTo(CredentialsConfig.EMPTY);
            assertThat(group.nodes().get(0).credentials()).isEqualTo(CredentialsConfig.EMPTY);
        }

        @Test
        void aScalarCredentialsValueOnAGroupOrNodeIsStillACredentialKey() {
            LoadedConfig loaded = parse(withCredentials("credentials: " + PASTED + "\n",
                "credentials: [" + PASTED + "]\n"));

            assertThat(loaded.credentialKeys()).containsExactly("groups[0].credentials",
                "groups[0].nodes[0].credentials");
            assertThat(loaded.toString()).doesNotContain(PASTED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"pasted-secret-value-1", "\"pasted-secret-value-1\"",
            "/inubit/pasted-secret-value-1:3", "\"/inubit//pasted-secret-value-1\"",
            "/inubit/pasted-secret-value-1/",
            "arn:aws:ssm:eu-central-1:000000000000:parameter/pasted-secret-value-1"})
        void aPastedPasswordOrAnInvalidNameIsRefusedWithoutEchoingIt(String value) {
            String yaml = withCredentials("", "credentials:\n  parameters:\n    password: "
                + value + "\n");

            assertRefused(yaml, "groups[0].nodes[0].credentials.parameters.password",
                ParameterNames.NAME_RULE);
        }

        @ParameterizedTest
        @ValueSource(strings = {"12345", "true", "[a, b]", "{ name: x }"})
        void aParameterNameMustBeText(String value) {
            String yaml = withCredentials("credentials:\n  parameters:\n    username: "
                + value + "\n", "");

            assertRefused(yaml, "groups[0].credentials.parameters.username");
        }

        @Test
        void envPrefixOnAGroupOrNodeIsRefused() {
            assertRefused(withCredentials("credentials:\n  envPrefix: INUBIT_X\n", ""),
                "Unknown key 'envPrefix'", "groups[0].credentials", "top level");
            assertRefused(withCredentials("", "credentials:\n  envPrefix: INUBIT_X\n"),
                "Unknown key 'envPrefix'", "groups[0].nodes[0].credentials", "top level");
        }

        @Test
        void parametersAtTheTopLevelAreRefused() {
            assertRefused(MINIMAL + "credentials:\n  parameters:\n    password: /a/b\n",
                "Unknown key 'parameters'", "at credentials", "groups and nodes");
        }

        @ParameterizedTest
        @ValueSource(strings = {"accessKeyId", "secretAccessKey", "sessionToken", "user"})
        void anUnknownKeyInsideCredentialsIsRefusedWithoutItsValue(String key) {
            assertRefused(withCredentials("credentials:\n  " + key + ": " + PASTED + "\n", ""),
                "Unknown key '" + key + "'", "groups[0].credentials");
            assertRefused(MINIMAL + "credentials:\n  " + key + ": " + PASTED + "\n",
                "Unknown key '" + key + "'", "at credentials");
        }

        @ParameterizedTest
        @ValueSource(strings = {"accessKeyId", "secretAccessKey", "sessionToken", "roleArn"})
        void awsKeysInsideSourceAreRefusedWithoutTheirValues(String key) {
            String source = "credentials:\n  source:\n    type: awsParameterStore\n"
                + "    region: eu-central-1\n    " + key + ": " + PASTED + "\n";

            assertRefused(withCredentials("", source), "Unknown key '" + key + "'",
                "groups[0].nodes[0].credentials.source", "region, awsProfile");
            assertRefused(MINIMAL + source, "Unknown key '" + key + "'",
                "at credentials.source");
        }

        @ParameterizedTest
        @ValueSource(strings = {"accessKeyId", "secretAccessKey", "region", "prefix"})
        void anUnknownKeyInsideParametersIsRefusedWithoutItsValue(String key) {
            assertRefused(withCredentials("credentials:\n  parameters:\n    " + key + ": "
                + PASTED + "\n", ""), "Unknown key '" + key + "'",
                "groups[0].credentials.parameters");
        }

        @Test
        void sourceKeysDependOnTheType() {
            assertRefused(withCredentials("credentials:\n  source:\n    type: credentialStore\n"
                + "    region: eu-central-1\n", ""), "Unknown key 'region'",
                "groups[0].credentials.source", "type, prefix");
            assertRefused(withCredentials("credentials:\n  source:\n"
                + "    type: awsParameterStore\n    region: eu-central-1\n"
                + "    prefix: INUBIT_X\n", ""), "Unknown key 'prefix'",
                "groups[0].credentials.source");
        }

        @ParameterizedTest
        @ValueSource(strings = {"source: {}", "source: { prefix: INUBIT_X }",
            "source: { type: pasted-secret-value-1 }", "source: { type: [a] }",
            "source: pasted-secret-value-1"})
        void aMissingOrUnknownSourceTypeIsRefused(String source) {
            assertRefused(withCredentials("credentials:\n  " + source + "\n", ""),
                "groups[0].credentials.source");
        }

        @Test
        void theEnvironmentSourceIsRefusedWithItsReplacementAndTheGuide() {
            // feature 011 (US3-1, research R-6): environment variables are no longer a source
            for (String yaml : List.of(
                MINIMAL + "credentials:\n  source:\n    type: environment\n",
                withCredentials("credentials:\n  source: { type: environment }\n", ""),
                withCredentials("", "credentials:\n  source:\n    type: environment\n"
                    + "    prefix: INUBIT_ACME\n"))) {
                assertThatThrownBy(() -> parse(yaml))
                    .isInstanceOf(ConfigException.class)
                    .hasMessageContainingAll("credentials.source.type", "environment",
                        "removed in 0.7.0", "type credentialStore", "type awsParameterStore",
                        "docs/migration-environment-variables.md");
            }
            assertThatThrownBy(() -> parse(withCredentials("",
                "credentials:\n  source: { type: environment }\n")))
                .hasMessageContaining("groups[0].nodes[0].credentials.source.type");
        }

        @Test
        void anUnknownTypeListsTheSupportedTypes() {
            assertThatThrownBy(() -> parse(withCredentials(
                "credentials:\n  source: { type: keychain }\n", "")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("one of credentialStore, awsParameterStore");
        }

        @Test
        void theRegionIsRequired() {
            assertRefused(withCredentials("credentials:\n  source:\n"
                + "    type: awsParameterStore\n", ""),
                "groups[0].credentials.source.region", "awsParameterStore");
        }

        @ParameterizedTest
        @ValueSource(strings = {"region: pasted-secret-value-1", "region: EU-CENTRAL-1",
            "awsProfile: \"pasted secret value 1\"", "awsProfile: [a]"})
        void anInvalidLocationIsRefusedNamingTheKeyPath(String line) {
            String key = line.substring(0, line.indexOf(':'));
            String yaml = withCredentials("", "credentials:\n  source:\n"
                + "    type: awsParameterStore\n"
                + (key.equals("region") ? "" : "    region: eu-central-1\n")
                + "    " + line + "\n");

            assertRefused(yaml, "groups[0].nodes[0].credentials.source." + key);
        }

        @Test
        void anInvalidEnvironmentPrefixIsRefusedNamingTheKeyPath() {
            assertRefused(withCredentials("credentials:\n  source:\n    type: credentialStore\n"
                + "    prefix: pasted-secret-value-1\n", ""),
                "groups[0].credentials.source.prefix", ProfileInfo.PREFIX_PATTERN.pattern());
        }

        @Test
        void passwordKeysOutsideTheParameterKindsAreStillStrippedAndReported() {
            LoadedConfig loaded = parse(withCredentials("""
                credentials:
                  source:
                    type: awsParameterStore
                    region: eu-central-1
                    password: pasted-secret-value-1
                  parameters:
                    username: /inubit/dev/username
                    adminPassword: pasted-secret-value-1
                """, "credentials:\n  username: pasted-secret-value-1\n"));

            assertThat(loaded.credentialKeys()).containsExactlyInAnyOrder(
                "groups[0].credentials.source.password",
                "groups[0].credentials.parameters.adminPassword",
                "groups[0].nodes[0].credentials.username");
            assertThat(loaded.toString()).doesNotContain(PASTED);
            assertThat(loaded.config().groups().get(0).credentials().parameters()
                .orElseThrow().username()).contains("/inubit/dev/username");
        }
    }

    /** Feature 014: {@code tls.pinPerServer} binds on stages and servers (FR-001, research R-1, R-2). */
    @Nested
    class PinPerServer {

        private GroupConfig group(LoadedConfig loaded, String name) {
            return loaded.config().groups().stream()
                .filter(g -> g.name().equals(name))
                .findFirst()
                .orElseThrow();
        }

        @Test
        void bindsOnTheMarkedStageOnly() {
            LoadedConfig loaded = load("pin-per-server.yaml");

            assertThat(group(loaded, "int").tls().pinPerServer()).contains(true);
            assertThat(group(loaded, "int").tls().marksStage()).isTrue();
            assertThat(group(loaded, "dev").tls().pinPerServer()).isEmpty();
            assertThat(group(loaded, "dev").tls().marksStage()).isFalse();
            assertThat(group(loaded, "int").nodes())
                .allSatisfy(n -> assertThat(n.tls().pinPerServer()).isEmpty());
        }

        @Test
        void falseBindsAndDoesNotMarkTheStage() {
            String yaml = MINIMAL.replace("    nodes:\n",
                "    tls:\n      pinPerServer: false\n    nodes:\n");

            TlsConfig tls = loader().parse(yaml, home.resolve("false.yaml")).config()
                .groups().get(0).tls();

            assertThat(tls.pinPerServer()).contains(false);
            assertThat(tls.marksStage()).isFalse();
        }

        @Test
        void bindsOnAServerSoThatTheValidatorCanRefuseIt() {
            String yaml = MINIMAL + "        tls:\n          pinPerServer: true\n";

            NodeConfig node = loader().parse(yaml, home.resolve("node.yaml")).config()
                .groups().get(0).nodes().get(0);

            assertThat(node.tls().pinPerServer()).contains(true);
        }

        @ParameterizedTest
        @ValueSource(strings = {"  pinPerServer: true\n", "  trustStore: ~/ts.p12\n"})
        void defaultsTlsIsRefusedAsAnUnknownKey(String entry) {
            String yaml = MINIMAL + "defaults:\n  tls:\n  " + entry;

            assertThatThrownBy(() -> loader().parse(yaml, home.resolve("defaults.yaml")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'tls'");
        }

        @ParameterizedTest
        @ValueSource(strings = {"full.yaml", "anchors.yaml"})
        void existingProfilesHaveNoMarkedStage(String resourceName) {
            ProfileConfig config = load(resourceName).config();

            assertThat(config.groups()).allSatisfy(g -> {
                assertThat(g.tls().pinPerServer()).isEmpty();
                assertThat(g.tls().marksStage()).isFalse();
                assertThat(g.nodes()).allSatisfy(n -> assertThat(n.tls().pinPerServer()).isEmpty());
            });
        }
    }

    /** Feature 022 (T067, research D-9): the group's {@code administration} opt-ins. */
    @Nested
    class Administration {

        private static String onGroup(String administration) {
            return MINIMAL.replace("    nodes:", "    administration:" + administration
                + "    nodes:");
        }

        private AdministrationConfig administrationOf(String yaml) {
            return loader().parse(yaml, home.resolve("a.yaml")).config().groups().get(0)
                .administration();
        }

        @Test
        void theOptInsAreReadPerGroup() {
            assertThat(administrationOf(onGroup("\n      objects: true\n      users: true\n")))
                .isEqualTo(new AdministrationConfig(true, false, false, true, false));
            assertThat(administrationOf(onGroup("\n      libraries: true\n"
                + "      settings: true\n      runtimeData: true\n")))
                .isEqualTo(new AdministrationConfig(false, true, true, false, true));
        }

        @Test
        void everyAreaIsOffByDefault() {
            for (String yaml : List.of(MINIMAL, onGroup("\n"), onGroup("\n      objects:\n"))) {
                assertThat(administrationOf(yaml)).as(yaml)
                    .isEqualTo(Defaults.BUILTIN_ADMINISTRATION);
            }
            assertThat(Defaults.BUILTIN_ADMINISTRATION.enabledKeys()).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"objects", "libraries", "settings", "users", "runtimeData"})
        void aNonBooleanValueIsRejectedWithoutTheValue(String key) {
            for (String value : List.of("yes", "1", "0", "\"true\"", "[true]",
                TestSecrets.CONFIGURED_PASSWORD)) {
                assertThatThrownBy(() -> administrationOf(
                    onGroup("\n      " + key + ": " + value + "\n")))
                    .as(value)
                    .isInstanceOf(ConfigException.class)
                    .hasMessage("Invalid value at groups[0].administration." + key + " in "
                        + home.resolve("a.yaml") + ": expected true or false")
                    .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
            }
        }

        @Test
        void anotherKeyBelowAdministrationIsAnUnknownKey() {
            assertThatThrownBy(() -> administrationOf(onGroup("\n      license: true\n")))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'license' at groups[0].administration");
        }

        @Test
        void administrationOnANodeIsAnUnknownKey() {
            assertThatThrownBy(() -> administrationOf(MINIMAL
                + "        administration:\n          objects: true\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'administration' at groups[0].nodes[0]");
        }
    }

    /** Feature 022 (T075, research D-9): the profile's {@code uploads} block. */
    @Nested
    class Uploads {

        private static final long KIB = 1024;
        private static final long MIB = 1024 * KIB;

        private UploadsConfig uploadsOf(String uploads) {
            return loader().parse(MINIMAL + uploads, home.resolve("a.yaml")).config().uploads();
        }

        @Test
        void uploadsAreOffWithoutTheBlock() {
            for (String yaml : List.of("", "uploads:\n", "uploads:\n  folders:\n  maxBytes:\n")) {
                assertThat(uploadsOf(yaml)).as(yaml).isEqualTo(UploadsConfig.EMPTY);
            }
        }

        @Test
        void theFoldersAreReadAndTheHomeDirectoryIsExpanded() {
            assertThat(uploadsOf("uploads:\n  folders:\n    - ~/inubit-uploads\n").folders())
                .containsExactly(home.resolve("inubit-uploads"));
        }

        @Test
        void sizesAreReadWithAUnitOrAsBytes() {
            UploadsConfig.MaxBytes maxBytes = uploadsOf("""
                uploads:
                  maxBytes:
                    license: 2KiB
                    keystore: 4096
                    userImport: "5000"
                    ediRules: 3MiB
                    metadataImport: 1GiB
                    library: 4GiB
                """).maxBytes();

            assertThat(maxBytes).isEqualTo(new UploadsConfig.MaxBytes(2 * KIB, 4096, 5000,
                3 * MIB, 1024 * MIB, Defaults.BUILTIN_UPLOAD_MAX_BYTES.isConnectorInput(),
                4096 * MIB));
        }

        @ParameterizedTest
        @ValueSource(strings = {"10MB", "1.5MiB", "1.5", "-1", "MiB", "1 MiB", "true", "[1]",
            "99999999999999999999", "9999999999999GiB", TestSecrets.CONFIGURED_PASSWORD})
        void anythingElseIsRejectedWithoutTheValue(String value) {
            assertThatThrownBy(() -> uploadsOf("uploads:\n  maxBytes:\n    license: " + value
                + "\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessage("Invalid value at uploads.maxBytes.license in "
                    + home.resolve("a.yaml")
                    + ": expected a size such as 10MiB or a number of bytes")
                .satisfies(e -> TestSecrets.assertNoLeak(e.getMessage()));
        }

        @Test
        void anUnknownKeyBelowUploadsIsRejected() {
            assertThatThrownBy(() -> uploadsOf("uploads:\n  folder: /tmp\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'folder' at uploads");
            assertThatThrownBy(() -> uploadsOf("uploads:\n  maxBytes:\n    runtimeData: 1\n"))
                .isInstanceOf(ConfigException.class)
                .hasMessageContaining("Unknown key 'runtimeData' at uploads.maxBytes");
        }
    }
}
