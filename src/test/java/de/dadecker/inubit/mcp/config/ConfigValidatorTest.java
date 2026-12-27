package de.dadecker.inubit.mcp.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.dadecker.inubit.mcp.domain.model.CliClientOptions;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import de.dadecker.inubit.mcp.testing.WindowsAcl;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * One test per row of "Startup validation outcomes" in contracts/configuration.md, plus the
 * additional checks of data-model.md.
 */
class ConfigValidatorTest {

    private static final Path HOME = Platform.absolutePath("/home/test");
    private static final String PIN =
        "AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89";
    private static final String CLI_HOME = "/opt/client";
    /** Owner-only permissions are checked on POSIX; the Windows equivalent follows in T026. */
    private static final boolean POSIX =
        FileSystems.getDefault().supportedFileAttributeViews().contains("posix");

    private final Map<String, String> env = new HashMap<>();
    private final Set<Path> existing = new HashSet<>();
    /** Workspaces the validator asked to prepare; no directory is created by these tests. */
    private final List<Path> prepared = new ArrayList<>();
    private WorkspaceDirectory.Result workspaceResult = new WorkspaceDirectory.Usable(false);
    private boolean windows;
    private Path tempDirectory = Platform.posixPath("/var/tmp/inubit-test");
    private StartCliHost host = StartCliHost.unchecked();

    @BeforeEach
    void setUp() {
        env.put("JAVA_HOME", "/opt/jdk");
        existing.add(Path.of(CLI_HOME, "bin", "startcli.sh"));
        existing.add(Path.of(CLI_HOME, "bin", "startcli.bat"));
        existing.add(Path.of("/opt/truststore.p12"));
        existing.add(Path.of("/opt/jdk17"));
    }

    /** Validates as on Windows, with a {@code java.io.tmpdir} that passes the Windows rule. */
    private void runOnWindows() {
        windows = true;
        tempDirectory = Path.of("C:/Temp/inubit-test");
    }

    private ValidationReport validate(String yaml) {
        LoadedConfig loaded = new ConfigLoader(Map.of(), HOME, windows)
            .parse(yaml, HOME.resolve("config.yaml"));
        // feature 011: no credential comes from the environment; nothing is read at startup
        return new ConfigValidator(existing::contains, env, windows, tempDirectory,
            source -> List.of(), workspace -> {
                prepared.add(workspace);
                return workspaceResult;
            }, host).validate(loaded);
    }

    private static String server(String settings) {
        return """
            profile:
              name: acme
            groups:
              - name: dev
                inventory:
                  owner: INTEGRATION
                nodes:
                  - name: node1
                    baseUrl: https://inubit.example.test:8443
            """ + settings.indent(8);
    }

    @Test
    void aTemporaryDirectoryStartCliCannotTakeIsAWarningWhenTheCliIsConfigured() {
        // review I9: exports are written below java.io.tmpdir, whose path goes into --execCommand
        tempDirectory = Platform.posixPath("/var/tmp/odd~dir");
        String cli = """
            defaults:
              cliHome: /opt/client
              cliJavaHome: /opt/jdk17
            """;

        ValidationReport withCli = validate(cli + server(""));
        ValidationReport withoutCli = validate(server(""));

        assertThat(withCli.errors()).isEmpty();
        assertThat(withCli.warnings()).singleElement().asString()
            .contains("java.io.tmpdir", "/var/tmp/odd~dir", "CLI_UNAVAILABLE");
        assertThat(withoutCli.warnings()).isEmpty();
    }

    @Test
    void theTemporaryDirectoryMustLeaveRoomForTheLongestProfileScopedExportPath() {
        // 002 research D-8: inubit-mcp-export-<profile>-<pid>-<random>/<file> below
        // java.io.tmpdir must still fit into one StartCLI path value (1024 characters)
        String cli = """
            defaults:
              cliHome: /opt/client
              cliJavaHome: /opt/jdk17
            """;
        tempDirectory = Platform.posixPath("/" + "t".repeat(949));

        assertThat(validate(cli + server("")).warnings()).singleElement().asString()
            .contains("java.io.tmpdir", "CLI_UNAVAILABLE");
    }

    @Test
    void validConfigurationHasNoFindings() {
        ValidationReport report = validate("""
            profile:
              name: acme
            defaults:
              cliHome: /opt/client
              cliJavaHome: /opt/jdk17
              inventory:
                owner: INTEGRATION
            groups:
              - name: dev
                tls:
                  trustStore: /opt/truststore.p12
                nodes:
                  - name: node1
                    baseUrl: https://inubit.example.test:8443
              - name: prod
                production: true
                nodes:
                  - name: node1
                    baseUrl: https://node1.example.test:8443
                  - name: node2
                    baseUrl: https://node2.example.test:8443
            """);

        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(report.hasErrors()).isFalse();
    }

    @Nested
    class Errors {

        @Test
        void credentialKeysInTheYaml() {
            ValidationReport report = validate(server("""
                username: jdoe
                password: in-the-file
                """) + "credentials:\n  password: top-level-secret\n");

            assertThat(report.errors()).hasSize(3);
            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("groups[0].nodes[0].password", "store the value in the credential store",
                    "or in AWS Parameter Store and name it in credentials.parameters"));
            // 002: the top-level credentials section is allowed, a password inside it is not
            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("credentials.password"));
            assertThat(String.join("\n", report.errors()))
                .doesNotContain("in-the-file", "jdoe", "top-level-secret");
        }

        @Test
        void credentialKeysNameTheVariablesUnderTheEffectivePrefix() {
            // 002 research D-6: the hint names the variables this profile reads
            ValidationReport defaultPrefix = validate(server("password: in-the-file\n"));
            ValidationReport explicitPrefix = validate(server("password: in-the-file\n")
                + "credentials:\n  prefix: INUBIT_TEAM\n");

            assertThat(defaultPrefix.errors()).singleElement().asString()
                .contains("INUBIT_ACME_<GROUP>[_<NODE>]_USERNAME");
            assertThat(explicitPrefix.errors()).anySatisfy(e -> assertThat(e)
                .contains("INUBIT_TEAM_<GROUP>[_<NODE>]_USERNAME"));
        }

        @Test
        void missingCredentialsAreNoStartupError() {
            // feature 011 (FR-006): entries are read on first use; a missing one fails that call
            ValidationReport report = validate(server(""));

            assertThat(report.errors()).isEmpty();
        }

        @Test
        void leftoverCredentialVariablesAreOneWarningWithNamesOnly() {
            // feature 011 (FR-003)
            env.put("INUBIT_ACME_DEV_PASSWORD", "leftover-Pw-1");
            env.put("INUBIT_ACME_DEV_NODE1_TRUSTSTORE_PASSWORD", "leftover-Ts-2");

            ValidationReport report = validate(server(""));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().satisfies(w -> assertThat(w)
                .contains("no longer read", "INUBIT_ACME_DEV_PASSWORD",
                    "INUBIT_ACME_DEV_NODE1_TRUSTSTORE_PASSWORD")
                .doesNotContain("leftover-Pw-1", "leftover-Ts-2"));
        }

        @Test
        void collidingDerivedEntryNames() {
            // feature 011 (research R-10): reported by the validator, not on first use
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: a-b
                    nodes:
                      - name: c
                        baseUrl: https://one.example.test
                  - name: a
                    nodes:
                      - name: b-c
                        baseUrl: https://two.example.test
                """);

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("Credential store entry names collide", "a-b/c", "a/b-c",
                    "INUBIT_ACME_A_B_C_USERNAME"));
        }

        @Test
        void aNodeEntryCollidingWithAnotherGroupsGroupWideEntryIsAnError() {
            // review T013-T014 r1 (from CredentialResolverTest): node a/b and group a-b
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: a-b
                    nodes:
                      - name: x
                        baseUrl: https://one.example.test
                  - name: a
                    nodes:
                      - name: b
                        baseUrl: https://two.example.test
                """);

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("Credential store entry names collide", "INUBIT_ACME_A_B_USERNAME",
                    "group a-b", "node a/b"));
        }

        @Test
        void aNodeNamedTruststoreCollidesWithTheGroupsTrustStorePasswordEntry() {
            // review T013-T014 r1 (from CredentialResolverTest): <GROUP>_TRUSTSTORE_PASSWORD
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: truststore
                        baseUrl: https://one.example.test
                """);

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("Credential store entry names collide",
                    "INUBIT_ACME_DEV_TRUSTSTORE_PASSWORD"));
        }

        @Test
        void duplicateStageName() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://one.example.test
                  - name: dev
                    nodes:
                      - name: other
                        baseUrl: https://two.example.test
                """);

            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("Duplicate group name 'dev'"));
        }

        @Test
        void duplicateServerNameWithinAStage() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://one.example.test
                      - name: node1
                        baseUrl: https://two.example.test
                """);

            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("Duplicate node name 'node1'", "dev"));
        }

        @Test
        void sameServerNameInDifferentStagesIsAllowed() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://one.example.test
                  - name: qa
                    nodes:
                      - name: node1
                        baseUrl: https://two.example.test
                """);

            assertThat(report.errors()).isEmpty();
        }

        @Test
        void invalidStageOrServerName() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: DEV
                    nodes:
                      - name: node1
                        baseUrl: https://one.example.test
                  - name: qa
                    nodes:
                      - name: "inubit_1"
                        baseUrl: https://two.example.test
                      - name: "%s"
                        baseUrl: https://three.example.test
                  - nodes:
                      - name: x
                        baseUrl: https://four.example.test
                """.formatted("a".repeat(33)));

            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("Invalid group name 'DEV'", "^[a-z0-9][a-z0-9-]{0,31}$"));
            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("Invalid node name 'inubit_1'"));
            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("Invalid node name '" + "a".repeat(33)));
            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("groups[2]", "name is missing"));
        }

        @Test
        void clientConfirmationOnAProductionStage() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: prod
                    production: true
                    write:
                      confirmation: CLIENT
                    nodes:
                      - name: node1
                        baseUrl: https://one.example.test
                      - name: node2
                        baseUrl: https://two.example.test
                        write:
                          confirmation: SERVER
                """);

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("prod/node1", "CLIENT", "production"));
        }

        @Test
        void clientConfirmationOnAServerOfAProductionStage() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: prod
                    production: true
                    nodes:
                      - name: node1
                        baseUrl: https://one.example.test
                        write:
                          confirmation: CLIENT
                """);

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("prod/node1", "CLIENT"));
        }

        @Test
        void aConfirmationTtlLongerThanOneHourIsAnError() {
            // Phase 6 review W5: a confirmation must refer to a recent preview
            ValidationReport report = validate(server("confirmationTtl: PT61M\n"));

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "confirmationTtl", "PT1H"));
        }

        @Test
        void aConfirmationTtlOfOneHourIsAllowed() {
            assertThat(validate(server("confirmationTtl: PT1H\n")).errors()).isEmpty();
        }

        @Test
        void clientConfirmationOutsideProductionIsAllowed() {
            assertThat(validate(server("write:\n  confirmation: CLIENT\n")).errors()).isEmpty();
        }

        @Test
        void httpWithoutAllowInsecureHttp() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: http://inubit.example.test:8080
                """);

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "http://", "allowInsecureHttp"));
        }

        @Test
        void unsupportedSchemeOrMissingBaseUrl() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: ftp
                        baseUrl: ftp://inubit.example.test
                      - name: nourl
                """);

            assertThat(report.errors())
                .anySatisfy(e -> assertThat(e).contains("dev/ftp", "https://"));
            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("dev/nourl", "baseUrl is missing"));
        }

        @Test
        void disabledHostnameVerificationWithoutPin() {
            ValidationReport report =
                validate(server("tls:\n  disableHostnameVerification: true\n"));

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "disableHostnameVerification", "pinnedCertificateSha256"));
        }

        @Test
        void malformedPin() {
            ValidationReport report =
                validate(server("tls:\n  pinnedCertificateSha256: 'AB:CD'\n"));

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "pinnedCertificateSha256"));
        }

        @Test
        void pinWithoutColonsIsAccepted() {
            ValidationReport report = validate(server(
                "tls:\n  pinnedCertificateSha256: '" + PIN.replace(":", "").toLowerCase() + "'\n"));

            assertThat(report.errors()).isEmpty();
        }

        @Test
        void trustStorePasswordWithoutCliIsAllowed() {
            ValidationReport report = validate(server("tls:\n  trustStore: /opt/truststore.p12\n"));

            assertThat(report.errors()).isEmpty();
        }

        @Test
        void trustStoreFileNotFound() {
            ValidationReport report = validate(server("tls:\n  trustStore: /missing.p12\n"));

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", Path.of("/missing.p12").toString()));
        }

        @Test
        void noStagesOrStageWithoutServers() {
            assertThat(validate("profile:\n  name: acme\nlogLevel: INFO\n").errors())
                .anySatisfy(e -> assertThat(e).contains("at least one group"));
            assertThat(validate("profile:\n  name: acme\ngroups:\n  - name: dev\n").errors())
                .anySatisfy(e -> assertThat(e).contains("dev", "at least one node"));
        }

        @Test
        void nonPositiveLimitsAndDurations() {
            ValidationReport report = validate(server("timeout: PT0S\n")
                + "resultLimits:\n  maxItems: 0\n  maxChars: -1\n");

            assertThat(report.errors()).anySatisfy(e -> assertThat(e).contains("maxItems"));
            assertThat(report.errors()).anySatisfy(e -> assertThat(e).contains("maxChars"));
            assertThat(report.errors())
                .anySatisfy(e -> assertThat(e).contains("dev/node1", "timeout"));
        }

        @Test
        void inventoryOwnerMustBeSafeForTheCli() {
            ValidationReport report = validate(server("inventory:\n  owner: \"OWNERS'; rm\"\n"));

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "inventory.owner"));
        }

        @Test
        void inventoryOwnerMustNotStartWithADash() {
            ValidationReport report = validate(server("inventory:\n  owner: \"-OWNERS\"\n"));

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "inventory.owner"));
        }

        @Test
        void cliUrlWithHttpWithoutAllowInsecureHttp() {
            ValidationReport report = validate(server("cli:\n  url: http://cli.example.test/x\n"));

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "cli.url", "allowInsecureHttp"));
        }

        @Test
        void cliUrlWithUnsupportedScheme() {
            ValidationReport report = validate(server("cli:\n  url: ftp://cli.example.test/x\n"));

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "cli.url", "https://"));
        }

        @Test
        void userInfoInUrlsIsAnErrorWithoutTheValue() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://jdoe:hunter2@inubit.example.test
                        cli:
                          url: https://jdoe:hunter2@cli.example.test/x
                """);

            assertThat(report.errors())
                .anySatisfy(e -> assertThat(e).contains("dev/node1", "baseUrl", "user info"))
                .anySatisfy(e -> assertThat(e).contains("dev/node1", "cli.url", "user info"))
                .allSatisfy(e -> assertThat(e).doesNotContain("hunter2", "jdoe"));
        }

        @Test
        void queryInTheBaseUrlIsAnError() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test/?a=b
                """);

            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/node1", "query or fragment"));
        }

        @Test
        void maxCharsBelowTenThousand() {
            assertThat(validate(server("") + "resultLimits:\n  maxChars: 9999\n").errors())
                .singleElement().satisfies(e -> assertThat(e).contains("maxChars", "10000"));
            assertThat(validate(server("") + "resultLimits:\n  maxChars: 10000\n").errors())
                .isEmpty();
        }

        @Test
        void allErrorsAreCollectedAndReportedTogether() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                password: nope
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: http://inubit.example.test
                        tls:
                          disableHostnameVerification: true
                  - name: prod
                    production: true
                    nodes:
                      - name: node1
                        baseUrl: https://prod.example.test
                        write:
                          confirmation: CLIENT
                """);

            assertThat(report.errors()).hasSize(4);
            assertThat(report.hasErrors()).isTrue();
        }
    }

    @Nested
    class Warnings {

        private static final String CLI_WITHOUT_OWNER = """
            profile:
              name: acme
            terminology:
              group: { singular: Umgebung, plural: Umgebungen }
              node: { singular: Knoten, plural: Knoten }
            defaults:
              cliHome: /opt/client
              cliJavaHome: /opt/jdk17
            groups:
              - name: dev
                nodes:
                  - name: node1
                    baseUrl: https://node1.example.test:8443
                  - name: node2
                    baseUrl: https://node2.example.test:8443
            """;

        @Test
        void noInventoryOwnerAnywhereWhileACliIsConfiguredIsOneWarning() {
            ValidationReport report = validate(CLI_WITHOUT_OWNER);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).as("002-T014, research D-10").singleElement()
                .asString().contains("inventory.owner", "NOT_CONFIGURED", "list_inventory",
                    "get_inventory_item", "Umgebung", "Knoten")
                .doesNotContainPattern("(?i)\\b(stages?|servers?|groups?|nodes?)\\b");
        }

        @Test
        void nodesWithoutOwnerAreListedWhenOtherNodesHaveOne() {
            String yaml = CLI_WITHOUT_OWNER.replace("""
                      - name: node2
                """, """
                      - name: node2
                        inventory:
                          owner: INTEGRATION
                """);

            assertThat(validate(yaml).warnings()).as("002 review U6").singleElement()
                .asString().contains("Knoten without inventory.owner", "dev/node1",
                    "NOT_CONFIGURED")
                .doesNotContain("dev/node2");
        }

        @Test
        void nodesWithoutOwnerAreNotListedWithoutCli() {
            assertThat(validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://node1.example.test:8443
                      - name: node2
                        baseUrl: https://node2.example.test:8443
                        inventory:
                          owner: INTEGRATION
                """).warnings()).isEmpty();
        }

        @Test
        void noInventoryOwnerWithoutCliIsNoWarning() {
            assertThat(validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test:8443
                """).warnings()).isEmpty();
        }

        @Test
        void httpWithAllowInsecureHttp() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: http://inubit.example.test:8080
                        allowInsecureHttp: true
                """);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().satisfies(w -> assertThat(w)
                .contains("dev/node1", "http://"));
        }

        @Test
        void disabledHostnameVerificationWithPin() {
            ValidationReport report = validate(server("""
                tls:
                  disableHostnameVerification: true
                  pinnedCertificateSha256: '%s'
                """.formatted(PIN)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().satisfies(w -> assertThat(w)
                .contains("dev/node1", "hostname verification"));
        }

        @Test
        void startCliScriptNotFound() {
            ValidationReport report =
                validate(server("cli:\n  home: /opt/other\n  javaHome: /opt/jdk17\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().satisfies(w -> assertThat(w)
                .contains("dev/node1", Path.of("/opt/other/bin/startcli.sh").toString(),
                    "CLI_UNAVAILABLE"));
        }

        @Test
        void onWindowsAValidCliConfigurationHasNoFindings() {
            runOnWindows();

            ValidationReport report =
                validate(server("cli:\n  home: /opt/client\n  javaHome: /opt/jdk17\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void onWindowsAMissingBatchFileIsAWarning() {
            runOnWindows();

            ValidationReport report =
                validate(server("cli:\n  home: /opt/other\n  javaHome: /opt/jdk17\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("dev/node1: "
                + Path.of("/opt/other/bin/startcli.bat") + " not found; CLI-backed capabilities"
                + " report CLI_UNAVAILABLE");
        }

        @Test
        void withoutCliHomeWindowsGivesNoCliWarning() {
            runOnWindows();

            assertThat(validate(server("timeout: PT5S\n")).warnings()).isEmpty();
        }

        @Test
        void noCliJavaHomeAndNoJavaHome() {
            env.remove("JAVA_HOME");

            ValidationReport report = validate(server("cli:\n  home: /opt/client\n"));

            assertThat(report.warnings()).singleElement().satisfies(w -> assertThat(w)
                .contains("dev/node1", "JAVA_HOME", "cliJavaHome"));
        }

        @Test
        void javaHomeOfTheServerIsAnAcceptedFallback() {
            assertThat(validate(server("cli:\n  home: /opt/client\n")).warnings()).isEmpty();
        }

        @Test
        void configuredCliJavaHomeNotFound() {
            ValidationReport report =
                validate(server("cli:\n  home: /opt/client\n  javaHome: /nope\n"));

            assertThat(report.warnings()).singleElement().satisfies(w -> assertThat(w)
                .contains("dev/node1", Path.of("/nope").toString()));
        }

        @Test
        void versionLine9RefusesWritesAndRunsReadsUnverified() {
            ValidationReport report = validate(server("versionLine: V9_X\n"));

            assertThat(report.errors()).isEmpty();
            // feature 017 (FR-011): the warning suggests V9_0 or AUTO
            assertThat(report.warnings()).containsExactly("versionLine V9_X of dev/node1 does not"
                + " select 9.0 support; use V9_0 (INUBIT 9.0.x) or AUTO");
        }

        @Test
        void aV61NodeWithoutCliHomeIsAWarningOnly() {
            // feature 012 (FR-014): the server starts, the node answers CLI_UNAVAILABLE
            for (String line : List.of("V6_1", "\"6.1.0\"", "\"6.1.0.89-HF1\"")) {
                ValidationReport report = validate(server("versionLine: " + line + "\n"));

                assertThat(report.errors()).as(line).isEmpty();
                assertThat(report.warnings()).as(line).containsExactly("dev/node1: INUBIT 6.1 is"
                    + " reached through StartCLI only, but no cliHome is configured; its"
                    + " capabilities report CLI_UNAVAILABLE");
            }
        }

        @Test
        void aV74NodeWithoutItsOwnClientIsAWarningNamingTheCliClientsEntry() {
            // feature 025 (FR-029, FR-035): health and processes use the 7.4 client, never the
            // version-less cliHome, so a configured cliHome does not count; the 6.1 warning above
            // stays
            for (String defaults : List.of("", "defaults:\n  cliHome: /opt/client\n")) {
                for (String line : List.of("V7_4", "\"7.4.0.90\"", "\"7.4.0.90-HF1\"")) {
                    ValidationReport report = validate(defaults
                        + server("versionLine: " + line + "\n"));

                    assertThat(report.errors()).as(line).isEmpty();
                    assertThat(report.warnings()).as(line).containsExactly("dev/node1: INUBIT 7.4"
                        + " is reached through StartCLI only, but neither cli.home nor"
                        + " defaults.cliClients.\"7.4\" is configured; its capabilities report"
                        + " CLI_UNAVAILABLE");
                }
            }
        }

        @Test
        void aV61NodeWhoseCliHomeHasNoStartCliKeepsTheExistingWarning() {
            ValidationReport report = validate(server(
                "versionLine: V6_1\ncli:\n  home: /opt/other\n  javaHome: /opt/jdk17\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("dev/node1: "
                + Path.of("/opt/other/bin/startcli.sh") + " not found; CLI-backed capabilities"
                + " report CLI_UNAVAILABLE");
        }

        @Test
        void aV61NodeWithAStartCliInstallationHasNoFinding() {
            assertThat(validate(server("versionLine: V6_1\ncli:\n  home: /opt/client\n"))
                .warnings()).isEmpty();
        }

        @Test
        void an81NodeWithoutCliHomeHasNoFinding() {
            for (String line : List.of("V8_1", "\"8.1.17\"", "AUTO")) {
                ValidationReport report = validate(server("versionLine: " + line + "\n"));

                assertThat(report.errors()).as(line).isEmpty();
                assertThat(report.warnings()).as(line).isEmpty();
            }
        }

        @Test
        void aV61NodeWithAnHttpStartCliUrlFollowsTheExistingRule() {
            // feature 012 (US5-8, FR-012): the rule applies to the effective StartCLI URL
            String http = """
                profile:
                  name: acme
                groups:
                  - name: dev
                    versionLine: V6_1
                    cli:
                      home: /opt/client
                    inventory:
                      owner: INTEGRATION
                    nodes:
                      - name: node1
                        baseUrl: http://inubit.example.test:8080
                """;
            String overridden = server("versionLine: V6_1\ncli:\n  home: /opt/client\n"
                + "  url: http://cli.example.test:8080/ibis/servlet/IBISSoapServlet\n");

            ValidationReport insecure = validate(http);
            ValidationReport allowed = validate(http + "        allowInsecureHttp: true\n");
            ValidationReport insecureCli = validate(overridden);
            ValidationReport allowedCli = validate(overridden + "        allowInsecureHttp: true\n");

            assertThat(insecure.errors()).containsExactly("dev/node1: baseUrl uses http://; use"
                + " https:// or set allowInsecureHttp: true");
            assertThat(allowed.errors()).isEmpty();
            assertThat(allowed.warnings()).containsExactly("dev/node1: baseUrl uses http://"
                + " (allowInsecureHttp: true); credentials are sent unencrypted");
            assertThat(insecureCli.errors()).containsExactly("dev/node1: cli.url uses http://; use"
                + " https:// or set allowInsecureHttp: true");
            assertThat(allowedCli.errors()).isEmpty();
            assertThat(allowedCli.warnings()).containsExactly("dev/node1: cli.url uses http://"
                + " (allowInsecureHttp: true); the CLI password is sent unencrypted");
        }

        @Test
        void aV61NodeHasNoClientOptionFindingWithoutTheProbeOfCheckConfig() {
            // feature 012 (FR-012a): the client options are read by --check-config only
            ValidationReport report = validate(server("""
                versionLine: V6_1
                tls:
                  trustStore: /opt/truststore.p12
                  disableHostnameVerification: true
                  pinnedCertificateSha256: '%s'
                cli:
                  home: /opt/client
                  javaHome: /opt/jdk17
                """.formatted(PIN)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("dev/node1: hostname verification is"
                + " disabled; the certificate is checked against the pinned SHA-256 fingerprint"
                + " instead");
        }

        @Test
        void aV74NodeHasNoClientOptionFindingWithoutTheProbeOfCheckConfig() {
            // feature 025 T015 (FR-010a): as for 6.1, validate() runs no probe and gives a 7.4
            // node with these settings no option finding; that a 7.4 node gets the -h probe of a
            // 6.1 node is pinned in
            // CliClientProbeTest.aSevenFourNodeIsProbedWithMinusHAsASixOneNode
            ValidationReport report = validate(server("""
                versionLine: V7_4
                tls:
                  trustStore: /opt/truststore.p12
                  disableHostnameVerification: true
                  pinnedCertificateSha256: '%s'
                cli:
                  home: /opt/client
                  javaHome: /opt/jdk17
                """.formatted(PIN)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("dev/node1: hostname verification is"
                + " disabled; the certificate is checked against the pinned SHA-256 fingerprint"
                + " instead");
        }

        @Test
        void aClientWithoutHostNameOptionIsAWarningWhenHostNamesAreSkippedWithAPin() {
            // feature 012 (FR-012a, US5-4): an option that could not be read counts as absent
            EffectiveNodeConfig node = node("versionLine: V6_1\ntls:\n"
                + "  disableHostnameVerification: true\n  pinnedCertificateSha256: '" + PIN + "'\n");

            assertThat(warnings(node, options(false, false, 17), ""))
                .containsExactly("dev/node1: the StartCLI client offers no option to skip"
                    + " host-name verification; StartCLI-backed tools on this node are refused"
                    + " (TLS_ERROR)");
            assertThat(warnings(node, options(false, true, 17), "")).isEmpty();
            assertThat(ConfigValidator.clientOptionWarnings(new Terminology("Umgebung",
                "Umgebungen", "Knoten", "Knoten"), node, options(false, false, 17), ""))
                .as("FR-007").singleElement().asString().contains("on this Knoten are refused");
            assertThat(warnings(node("versionLine: V6_1\n"), options(false, false, 17), ""))
                .as("host names are verified").isEmpty();
        }

        @Test
        void aPkcs12TrustStoreIsAWarningForARuntimeBelowJava8OrOfUnknownVersion() {
            EffectiveNodeConfig node =
                node("versionLine: V6_1\ntls:\n  trustStore: /opt/truststore.p12\n");

            assertThat(warnings(node, options(true, false, 7), "PKCS12")).containsExactly(
                "dev/node1: the StartCLI runtime (Java 7) cannot read the PKCS12 trust store;"
                    + " convert it to JKS or set cliJavaHome");
            assertThat(warnings(node, options(true, false, null), "PKCS12")).containsExactly(
                "dev/node1: the StartCLI runtime (Java unknown) cannot read the PKCS12 trust"
                    + " store; convert it to JKS or set cliJavaHome");
            assertThat(warnings(node, options(true, false, 8), "PKCS12")).isEmpty();
            assertThat(warnings(node, options(true, false, 7), "JKS")).as("Java 7 reads JKS")
                .isEmpty();
        }

        @Test
        void aTrustStorePathWithSpacesIsAWarningForAClientWithoutTrustStoreOption() {
            EffectiveNodeConfig node =
                node("versionLine: V6_1\ntls:\n  trustStore: \"/opt/trust store.jks\"\n");

            assertThat(warnings(node, options(false, false, 7), "JKS")).containsExactly(
                "dev/node1: the trust-store path contains spaces, which the StartCLI runtime"
                    + " settings cannot carry; use a path without spaces");
            assertThat(warnings(node, options(true, false, 7), "JKS"))
                .as("the client's own option carries the path").isEmpty();
        }

        @Test
        void aClientOfferingWhatTheNodeNeedsHasNoFinding() {
            assertThat(warnings(node("versionLine: V6_1\n"), options(false, false, null), ""))
                .isEmpty();
        }

        private static List<String> warnings(EffectiveNodeConfig node, CliClientOptions options,
            String trustStoreType) {
            return ConfigValidator.clientOptionWarnings(Terminology.DEFAULT, node, options,
                trustStoreType);
        }

        private static EffectiveNodeConfig node(String settings) {
            return new ConfigLoader(Map.of(), HOME, false)
                .parse(server(settings), HOME.resolve("config.yaml"))
                .config().resolvableNodes().getFirst();
        }

        private static CliClientOptions options(boolean trustStoreOption,
            boolean hostNameOption, Integer java) {
            return new CliClientOptions(trustStoreOption, hostNameOption, true,
                Optional.ofNullable(java));
        }

        @Test
        void cliUrlWithHttpAndAllowInsecureHttp() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test
                        allowInsecureHttp: true
                        cli:
                          url: http://cli.example.test/x
                """);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().satisfies(w -> assertThat(w)
                .contains("dev/node1", "cli.url", "http://"));
        }

        @Test
        void stageLevelCliUrlSharedByServers() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    cli:
                      url: https://cli.example.test/x
                    nodes:
                      - name: one
                        baseUrl: https://one.example.test
                      - name: two
                        baseUrl: https://two.example.test
                """);

            assertThat(report.warnings()).singleElement().satisfies(w -> assertThat(w)
                .contains("Group 'dev'", "cli.url", "2 nodes"));
        }

        @Test
        void aNodeWithoutBaseUrlIsAnErrorWithoutWarnings() {
            ValidationReport report = validate(server("") + """
                  - name: nourl
                """.indent(4));

            assertThat(report.warnings()).isEmpty();
            assertThat(report.errors()).singleElement().satisfies(e -> assertThat(e)
                .contains("dev/nourl", "baseUrl is missing"));
        }

    }

    /**
     * Feature 013 T015 (FR-002, FR-011, contracts/configuration-delta.md): the configured values
     * StartCLI receives through the Windows command interpreter. Each problem is a warning; the
     * node's REST tools stay available (no error), and no message contains the value.
     */
    @Nested
    class OnWindows {

        private static final String CLI_UNAVAILABLE = "; CLI-backed capabilities report"
            + " CLI_UNAVAILABLE";

        @BeforeEach
        void onWindows() {
            runOnWindows();
        }

        private ValidationReport validateCli(String home, String settings) {
            existing.add(Path.of(home, "bin", "startcli.bat"));
            return validate(server("cli:\n  home: '" + home + "'\n" + settings));
        }

        private String interprets(String setting, String characterClass) {
            return "dev/node1: " + setting + " contains a character the Windows command"
                + " interpreter interprets (" + characterClass + ")" + CLI_UNAVAILABLE;
        }

        @Test
        void aRefusedCharacterInTheCliHomeIsNamedWithItsClass() {
            ValidationReport report = validateCli("/opt/client!8.1", "  javaHome: /opt/jdk17\n");

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings())
                .containsExactly(interprets("cli.home", "exclamation mark"));
        }

        @Test
        void aSemicolonInTheCliJavaHomeIsRefused() {
            existing.add(Path.of("/opt/jdk;17"));

            ValidationReport report = validateCli(CLI_HOME, "  javaHome: '/opt/jdk;17'\n");

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings())
                .containsExactly(interprets("cli.javaHome", "semicolon"));
        }

        @Test
        void withoutCliJavaHomeTheServersJavaHomeIsChecked() {
            env.remove("JAVA_HOME");
            env.put("Java_Home", "/opt/jdk^17");

            ValidationReport report = validateCli(CLI_HOME, "");

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly(interprets("JAVA_HOME", "caret"));
        }

        @Test
        void theExactJavaHomeSpellingWinsAsInTheRunner() {
            env.put("JAVA_HOME", "/opt/jdk17");
            env.put("Java_Home", "/opt/jdk^17");

            assertThat(validateCli(CLI_HOME, "").warnings()).isEmpty();
        }

        @Test
        void aBlankExactJavaHomeIsUnsetEvenIfAnotherSpellingIsSet() {
            env.put("JAVA_HOME", " ");
            env.put("Java_Home", "/opt/jdk17");

            assertThat(validateCli(CLI_HOME, "").warnings()).singleElement()
                .satisfies(w -> assertThat(w).contains("nor JAVA_HOME is set"));
        }

        @Test
        void aRefusedCharacterInTheTrustStoreIsNamed() {
            existing.add(Path.of("/opt/trust&store.p12"));

            ValidationReport report = validate(server("""
                cli:
                  home: /opt/client
                  javaHome: /opt/jdk17
                tls:
                  trustStore: '/opt/trust&store.p12'
                """));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings())
                .containsExactly(interprets("tls.trustStore", "ampersand"));
        }

        @Test
        void aRefusedCharacterInTheStartCliUrlIsNamed() {
            ValidationReport report = validateCli(CLI_HOME,
                "  javaHome: /opt/jdk17\n  url: 'https://cli.example.test/x!y'\n");

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly(interprets("cli.url", "exclamation mark"));
        }

        @Test
        void aNetworkPathAsCliHomeIsAWarning() {
            ValidationReport report =
                validateCli("\\\\files.example.test\\share\\client", "  javaHome: /opt/jdk17\n");

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("dev/node1: cli.home is a network path"
                + " (\\\\…); StartCLI needs a local drive path on Windows");
        }

        @Test
        void configuredValuesThatMakeTheCommandLineTooLongAreAWarningNamingTheLongest() {
            String home = "/" + "c".repeat(WindowsArguments.MAX_LINE_LENGTH);

            ValidationReport report = validateCli(home, "  javaHome: /opt/jdk17\n");

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("dev/node1: the StartCLI command line"
                + " would exceed 6143 characters (cli.home)" + CLI_UNAVAILABLE);
        }

        @Test
        void theLengthCheckAssumesAUsernameOfSixtyFourCharactersAndAnEmptyCommand() {
            String url = "https://cli.example.test/ibis/servlet/IBISSoapServlet";
            // the line with the CLI home "": script, -u, 64-character username, --execCommand,
            // an empty command, url; the home "/c…c" adds its own length
            int fixed = WindowsArguments.lineLength(Path.of("/bin/startcli.bat").toString(),
                List.of("-u", "u".repeat(64), "--execCommand", "", url));
            String fits = "/" + "c".repeat(WindowsArguments.MAX_LINE_LENGTH - fixed - 1);
            String tooLong = fits + "c";

            assertThat(validateCli(fits, "  javaHome: /opt/jdk17\n  url: " + url + "\n")
                .warnings()).isEmpty();
            assertThat(validateCli(tooLong, "  javaHome: /opt/jdk17\n  url: " + url + "\n")
                .warnings()).singleElement().asString()
                .contains("would exceed 6143 characters (cli.home)");
        }

        @Test
        void anUnreadableSystemDirectoryIsOneWarningPerProfile() {
            host = new StartCliHost(Optional.of("GetSystemDirectoryW failed (Windows error 5)"),
                Optional.empty());

            ValidationReport report = validate(twoNodesWithCli());

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("StartCLI cannot be started: the"
                + " Windows system directory could not be read (GetSystemDirectoryW failed"
                + " (Windows error 5))" + CLI_UNAVAILABLE);
        }

        @Test
        void anUnavailableContainmentIsOneWarningPerProfile() {
            host = new StartCliHost(Optional.empty(),
                Optional.of("CreateJobObjectW failed (Windows error 5)"));

            ValidationReport report = validate(twoNodesWithCli());

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("StartCLI processes could not be bound"
                + " to the server (CreateJobObjectW failed (Windows error 5))" + CLI_UNAVAILABLE);
        }

        @Test
        void theHostStateIsIrrelevantWithoutACliOrOffWindows() {
            host = new StartCliHost(Optional.of("GetSystemDirectoryW failed (Windows error 5)"),
                Optional.of("CreateJobObjectW failed (Windows error 5)"));

            assertThat(validate(server("timeout: PT5S\n")).warnings()).isEmpty();
            windows = false;
            tempDirectory = Platform.posixPath("/var/tmp/inubit-test");
            assertThat(validate(twoNodesWithCli()).warnings()).isEmpty();
        }

        private static String twoNodesWithCli() {
            return """
                defaults:
                  cliHome: /opt/client
                  cliJavaHome: /opt/jdk17
                profile:
                  name: acme
                groups:
                  - name: dev
                    inventory:
                      owner: INTEGRATION
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-1.example.test:8443
                      - name: node2
                        baseUrl: https://inubit-2.example.test:8443
                """;
        }

        // --- T018 (FR-009, R-3, US1 AS6): java.io.tmpdir follows the Windows path rule -------

        private String tmpdirWarning() {
            ValidationReport report = validateCli(CLI_HOME, "  javaHome: /opt/jdk17\n");
            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).hasSize(1);
            return report.warnings().get(0);
        }

        @Test
        void aTemporaryDirectoryOutsideTheWindowsRuleIsAWarningWithTheRemedy() {
            tempDirectory = Path.of("C:/Users/svc/odd~dir");

            assertThat(tmpdirWarning()).contains("java.io.tmpdir", tempDirectory.toString(),
                CliPaths.WINDOWS_PATH_VALUE.pattern(), "CLI_UNAVAILABLE", "-Djava.io.tmpdir=");
        }

        @Test
        void aNetworkPathAsTemporaryDirectoryIsAWarning() {
            tempDirectory = Path.of("\\\\files.example.test\\share\\tmp");

            assertThat(tmpdirWarning()).contains("java.io.tmpdir", "CLI_UNAVAILABLE");
        }

        @Test
        void theTemporaryDirectoryMustLeaveRoomForTheLongestExportPathOnWindows() {
            // the longest export file below it (repository.zip) has 106 characters; Windows
            // allows 259 in all
            tempDirectory = Path.of("C:/" + "t".repeat(149));
            ValidationReport fits = validateCli(CLI_HOME, "  javaHome: /opt/jdk17\n");
            tempDirectory = Path.of("C:/" + "t".repeat(150));

            assertThat(fits.warnings()).isEmpty();
            assertThat(tmpdirWarning()).contains("java.io.tmpdir", "CLI_UNAVAILABLE");
        }

        @Test
        void aTemporaryDirectoryWithBackslashesPassesTheWindowsRule() {
            tempDirectory = Path.of("C:\\Users\\svc\\AppData\\Local\\Temp");

            assertThat(validateCli(CLI_HOME, "  javaHome: /opt/jdk17\n").warnings()).isEmpty();
        }
    }

    /**
     * 002 T031 (contracts/configuration.md → Startup validation; spec edge cases): best-effort
     * warnings for another profile file in the default configuration directory that would share
     * the audit directory, the credential variables or the profile name with this one.
     */
    @Nested
    class OtherProfileFiles {

        private static final String GROUPS = """
            groups:
              - name: test
                nodes:
                  - name: node1
                    baseUrl: https://node1.test.example.test:8443
            """;

        @TempDir
        Path home;

        private Path configDirectory() {
            return home.resolve(".config/inubit-mcp");
        }

        private Path write(Path file, String yaml) throws IOException {
            Files.createDirectories(file.getParent());
            return Files.writeString(file, yaml);
        }

        private Path profileFile(String fileName, String name, String settings)
            throws IOException {
            return write(configDirectory().resolve(fileName),
                "profile:\n  name: " + name + "\n" + settings + GROUPS);
        }

        private ValidationReport validateFile(Path file) {
            ConfigLoader loader = new ConfigLoader(Map.of(), home, false);
            LoadedConfig loaded = loader.loadFile(file);
            ProfileConfig config = loaded.config();
            
            return new ConfigValidator(existing::contains, env, false, tempDirectory,
                loader::otherProfiles,
                workspace -> WorkspaceDirectory.prepare(workspace, PrivateFiles.forHost()))
                .validate(loaded);
        }

        @Test
        void profilesWithTheirOwnDefaultsGiveNoWarning() throws IOException {
            Path acme = profileFile("acme.yaml", "acme", "");
            profileFile("globex.yaml", "globex", "");

            ValidationReport report = validateFile(acme);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void theSameAuditDirectoryIsAWarningNamingTheOtherFile() throws IOException {
            Path acme = profileFile("acme.yaml", "acme", "auditDirectory: ~/shared-audit\n");
            Path globex = profileFile("globex.yaml", "globex",
                "auditDirectory: ~/shared-audit\n");

            ValidationReport report = validateFile(acme);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().asString()
                .contains(globex.toString(), "'globex'", "audit directory",
                    home.resolve("shared-audit").toString())
                .doesNotContain("profile name", "entry prefix");
        }

        @Test
        void theSameEffectiveCredentialPrefixIsAWarning() throws IOException {
            // acme's default prefix INUBIT_ACME, configured explicitly by the other profile
            Path acme = profileFile("acme.yaml", "acme", "");
            Path globex = profileFile("globex.yaml", "globex",
                "credentials:\n  prefix: INUBIT_ACME\n");

            ValidationReport report = validateFile(acme);

            assertThat(report.warnings()).singleElement().asString()
                .contains(globex.toString(), "'globex'", "credential entry prefix INUBIT_ACME")
                .doesNotContain("profile name", "audit directory");
            // both configure test/node1, so they also derive the same names (review P1)
            assertThat(report.errors()).singleElement().asString()
                .contains(globex.toString(), "INUBIT_ACME_TEST_USERNAME");
        }

        @Test
        void profilesWhoseNodesAreAllAwsShareNoCredentialVariables() throws IOException {
            // T007 (research R-13, spec edge case "two profiles read the same parameter")
            String aws = """
                credentials:
                  prefix: INUBIT_SHARED
                groups:
                  - name: test
                    credentials:
                      source:
                        type: awsParameterStore
                        region: eu-central-1
                      parameters:
                        username: /inubit/test/username
                        password: /inubit/test/password
                    nodes:
                      - name: node1
                        baseUrl: https://node1.test.example.test:8443
                """;
            Path acme = write(configDirectory().resolve("acme.yaml"),
                "profile:\n  name: acme\n" + aws);
            Path globex = write(configDirectory().resolve("globex.yaml"),
                "profile:\n  name: globex\n" + aws);

            assertThat(validateFile(acme).errors()).isEmpty();
            assertThat(validateFile(globex).errors()).isEmpty();
            // an environment profile with the same names next to them shares nothing either
            Path initech = profileFile("initech.yaml", "initech",
                "credentials:\n  prefix: INUBIT_SHARED\n");
            assertThat(validateFile(initech).errors()).isEmpty();
            assertThat(validateFile(acme).errors()).isEmpty();
            // T007 review r1: the same prefix is no shared variable unless both read variables
            assertThat(validateFile(acme).warnings()).as("acme and globex: AWS only")
                .noneMatch(warning -> warning.contains("credential entry prefix"));
            assertThat(validateFile(initech).warnings()).as("initech next to AWS-only profiles")
                .noneMatch(warning -> warning.contains("credential entry prefix"));
        }

        // --- T035 (feature 003, FR-003): no shared workspace ----------------------------------

        @Test
        void twoProfilesWithTheSameWorkspaceAreAnErrorNamingBothAndThePath() throws IOException {
            Path acme = profileFile("acme.yaml", "acme", "workspace: ~/shared-workspace\n");
            Path globex = profileFile("globex.yaml", "globex",
                "workspace: ~/shared-workspace\n");

            ValidationReport report = validateFile(acme);

            assertThat(report.errors()).singleElement().asString()
                .contains("'acme'", "'globex'", globex.toString(),
                    home.resolve("shared-workspace").toString());
            assertThat(validateFile(globex).errors()).singleElement().asString()
                .contains(acme.toString(), "'acme'", "'globex'");
        }

        @Test
        void aWorkspaceInsideAnotherIsAnErrorBothWays() throws IOException {
            Path acme = profileFile("acme.yaml", "acme", "workspace: ~/work\n");
            Path globex = profileFile("globex.yaml", "globex", "workspace: ~/work/globex\n");

            assertThat(validateFile(acme).errors()).singleElement().asString()
                .contains("'globex'", home.resolve("work/globex").toString(), "contains");
            assertThat(validateFile(globex).errors()).singleElement().asString()
                .contains("'acme'", home.resolve("work").toString(), "inside");
        }

        @Test
        void aWorkspaceReachedThroughASymbolicLinkIsTheSameWorkspace() throws IOException {
            // review M2: real paths, also of a workspace that does not exist yet
            Files.createSymbolicLink(home.resolve("alias"), home);
            Path acme = profileFile("acme.yaml", "acme", "workspace: ~/work/shared\n");
            profileFile("globex.yaml", "globex", "workspace: ~/alias/work/shared\n");

            assertThat(validateFile(acme).errors()).singleElement().asString()
                .contains("'globex'", "is also the workspace of");
        }

        @Test
        void onACaseInsensitiveFileSystemTheCaseOfAWorkspaceDoesNotMatter() throws IOException {
            Files.createDirectories(home.resolve("Work"));
            boolean insensitive = Files.exists(home.resolve("work"));
            Path acme = profileFile("acme.yaml", "acme", "workspace: ~/Work/ws\n");
            profileFile("globex.yaml", "globex", "workspace: ~/work/WS\n");

            assertThat(validateFile(acme).errors()).as("case-insensitive: %s", insensitive)
                .hasSize(insensitive ? 1 : 0);
        }

        @Test
        void siblingWorkspacesWithACommonPrefixAreNoError() throws IOException {
            Path acme = profileFile("acme.yaml", "acme", "workspace: ~/work\n");
            profileFile("globex.yaml", "globex", "workspace: ~/work-globex\n");

            assertThat(validateFile(acme).errors()).isEmpty();
        }

        @Test
        void theSameProfileNameIsAWarningThatNamesEverythingTheCopiesShare() throws IOException {
            Path acme = profileFile("acme.yaml", "acme", "");
            Path copy = profileFile("acme-copy.yaml", "acme", "");

            ValidationReport report = validateFile(acme);

            assertThat(report.warnings()).singleElement().asString()
                .contains(copy.toString(), "profile name 'acme'", "unique",
                    "credential entry prefix INUBIT_ACME", "audit directory", "workspace");
            // re-review N1: a copy of the same profile may start (spec edge case)
            assertThat(report.errors()).isEmpty();
        }

        @Test
        void aCopyWithAnotherPrefixNamesTheSharedVariablesInItsWarning() throws IOException {
            // INUBIT_ACME + group 2-test meets INUBIT_ACME_2 + group test, same profile name
            Path acme = profileWithGroup("acme.yaml", "acme", "2-test");
            write(configDirectory().resolve("acme-copy.yaml"), """
                profile:
                  name: acme
                credentials:
                  prefix: INUBIT_ACME_2
                groups:
                  - name: test
                    nodes:
                      - name: node1
                        baseUrl: https://node1.example.test:8443
                """);

            ValidationReport report = validateFile(acme);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().asString()
                .contains("profile name 'acme'", "INUBIT_ACME_2_TEST_USERNAME");
        }

        @Test
        void twoDifferentProfilesWithTheSameExplicitPrefixAndGroupAreAnError()
            throws IOException {
            // re-review N1 (b): different customers sharing INUBIT_DEV_*
            Path acme = profileFile("acme.yaml", "acme",
                "credentials:\n  prefix: INUBIT\n");
            Path globex = profileFile("globex.yaml", "globex",
                "credentials:\n  prefix: INUBIT\n");

            ValidationReport report = validateFile(acme);

            assertThat(report.errors()).singleElement().asString()
                .contains(globex.toString(), "'globex'", "INUBIT_TEST_USERNAME");
            assertThat(report.warnings()).singleElement().asString()
                .contains("credential entry prefix INUBIT");
        }

        @Test
        void theSamePrefixWithoutACommonVariableNameIsOnlyAWarning() throws IOException {
            // re-review N1 (d)
            Path acme = write(configDirectory().resolve("acme.yaml"), """
                profile:
                  name: acme
                credentials:
                  prefix: INUBIT_TEAM
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://node1.example.test:8443
                """);
            profileFile("globex.yaml", "globex", "credentials:\n  prefix: INUBIT_TEAM\n");

            ValidationReport report = validateFile(acme);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().asString()
                .contains("credential entry prefix INUBIT_TEAM")
                .doesNotContain("INUBIT_TEAM_DEV", "INUBIT_TEAM_TEST");
        }

        @Test
        void aFileGivenOutsideTheDefaultDirectoryIsComparedWithTheProfilesInIt()
            throws IOException {
            Path elsewhere = write(home.resolve("elsewhere/acme.yaml"),
                "profile:\n  name: acme\n" + GROUPS);
            Path inDirectory = profileFile("acme.yaml", "acme", "");

            ValidationReport report = validateFile(elsewhere);

            assertThat(report.warnings()).singleElement().asString()
                .contains(inDirectory.toString(), "profile name 'acme'");
        }

        @Test
        void unreadableOrInvalidOtherFilesAndOtherFileTypesAreIgnored() throws IOException {
            Path acme = profileFile("acme.yaml", "acme", "auditDirectory: ~/a\n");
            write(configDirectory().resolve("broken.yaml"), "groups: [unclosed\n");
            write(configDirectory().resolve("notes.txt"), "profile:\n  name: acme\n" + GROUPS);
            Files.createDirectories(configDirectory().resolve("dir.yaml"));

            ValidationReport report = validateFile(acme);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }

        // --- 002 US2 review P1: nested prefixes derive identical variable names -------------

        private Path profileWithGroup(String fileName, String name, String group)
            throws IOException {
            return write(configDirectory().resolve(fileName), """
                profile:
                  name: %s
                groups:
                  - name: %s
                    nodes:
                      - name: node1
                        baseUrl: https://node1.example.test:8443
                """.formatted(name, group));
        }

        @Test
        void anotherProfileDerivingTheSameVariableNameIsAnErrorNamingOnlyTheNames()
            throws IOException {
            // INUBIT_ACME + group 2-test == INUBIT_ACME_2 + group test
            Path acme = profileWithGroup("acme.yaml", "acme", "2-test");
            Path acme2 = profileWithGroup("acme-2.yaml", "acme-2", "test");

            ValidationReport fromAcme = validateFile(acme);
            ValidationReport fromAcme2 = validateFile(acme2);

            assertThat(fromAcme.errors()).singleElement().asString()
                .contains(acme2.toString(), "'acme-2'", "INUBIT_ACME_2_TEST_USERNAME",
                    "INUBIT_ACME_2_TEST_PASSWORD", "INUBIT_ACME_2_TEST_NODE1_PASSWORD")
                .doesNotContain("secret-value");
            assertThat(fromAcme2.errors()).singleElement().asString()
                .contains(acme.toString(), "'acme'", "INUBIT_ACME_2_TEST_USERNAME");
        }

        @Test
        void nestedPrefixesWithoutACommonVariableNameAreNoError() throws IOException {
            Path acme = profileWithGroup("acme.yaml", "acme", "dev");
            profileWithGroup("acme-2.yaml", "acme-2", "test");

            ValidationReport report = validateFile(acme);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void theExplicitPrefixInubitAgainstADefaultPrefixIsAnErrorWhenNamesMeet()
            throws IOException {
            // INUBIT + group acme-test == INUBIT_ACME + group test
            Path legacy = write(configDirectory().resolve("legacy.yaml"), """
                profile:
                  name: legacy
                credentials:
                  prefix: INUBIT
                groups:
                  - name: acme-test
                    nodes:
                      - name: node1
                        baseUrl: https://node1.example.test:8443
                """);
            profileWithGroup("acme.yaml", "acme", "test");

            assertThat(validateFile(legacy).errors()).singleElement().asString()
                .contains("INUBIT_ACME_TEST_USERNAME");
        }

        // --- 002 US2 review P3a: names from other files are printed only if valid ------------

        @Test
        void anInvalidProfileNameOfAnotherFileIsNeverPrinted() throws IOException {
            Path acme = profileFile("acme.yaml", "acme", "");
            profileFile("odd.yaml", "\"x\\e[31mred\\u0007\"",
                "credentials:\n  prefix: INUBIT_ACME\n");

            ValidationReport report = validateFile(acme);

            assertThat(String.join("\n", report.warnings()) + String.join("\n", report.errors()))
                .contains("(invalid profile.name)", "credential entry prefix INUBIT_ACME")
                .doesNotContain("\u001b", "\u0007", "[31m");
        }
    }

    /** 002 US2 review P3b: "audit" would put the profile's audit data into the 001 directory. */
    @Test
    void theProfileNameAuditIsReserved() {
        ValidationReport report = validate(server("").replace("name: acme", "name: audit"));

        assertThat(report.errors()).anySatisfy(error -> assertThat(error)
            .contains("profile.name", "'audit'", "reserved"));
    }

    /** T011 (feature 003, FR-001, FR-002): the workspace setting. */
    @Nested
    class Workspace {

        @Test
        void theDefaultWorkspaceIsPrepared() {
            ValidationReport report = validate(server(""));

            assertThat(report.errors()).isEmpty();
            assertThat(prepared).containsExactly(HOME.resolve(".inubit-mcp/acme/workspace"));
            assertThat(report.workspace()).contains(new WorkspaceDirectory.Usable(false));
        }

        @Test
        void theReportKeepsWhetherTheWorkspaceWasCreated() {
            // review M10: --check-config prints "created" (T034)
            workspaceResult = new WorkspaceDirectory.Usable(true);

            assertThat(validate(server("")).workspace())
                .contains(new WorkspaceDirectory.Usable(true));
        }

        @Test
        void aRelativeWorkspaceIsAnErrorNamingThePath() {
            ValidationReport report = validate("workspace: relative/ws\n" + server(""));

            assertThat(report.errors()).singleElement().asString()
                .contains("workspace", Path.of("relative/ws").toString(),
                    "must be absolute after expansion");
            assertThat(prepared).isEmpty();
            assertThat(report.workspace()).isEmpty();
        }

        @Test
        void anUnusableWorkspaceIsAnError() {
            Path workspace = Platform.absolutePath("/srv/ws");
            workspaceResult = new WorkspaceDirectory.Unusable(
                "The workspace " + workspace + " must be readable and writable");

            ValidationReport report = validate("workspace: " + workspace + "\n" + server(""));

            assertThat(report.errors()).containsExactly(
                "The workspace " + workspace + " must be readable and writable");
            assertThat(report.workspace()).contains(workspaceResult);
        }

        @Test
        void nothingIsPreparedForAnInvalidProfileName() {
            ValidationReport report = validate(server("").replace("name: acme", "name: Acme!"));

            assertThat(report.errors()).isNotEmpty();
            assertThat(prepared).isEmpty();
        }
    }

    /** T011: preparing a workspace on the real file system. */
    @Nested
    class WorkspaceOnDisk {

        private static final PrivateFileSystem FILES = PrivateFiles.forHost();

        @TempDir
        Path home;

        @Test
        void aMissingWorkspaceIsCreatedOwnerOnlyWithItsMissingParents() throws IOException {
            Path workspace = home.resolve("a/b/workspace");

            WorkspaceDirectory.Result result = WorkspaceDirectory.prepare(workspace, FILES);

            assertThat(result).isEqualTo(new WorkspaceDirectory.Usable(true));
            if (POSIX) {
                for (Path created : List.of(home.resolve("a"), home.resolve("a/b"), workspace)) {
                    assertThat(PosixFilePermissions.toString(
                        Files.getPosixFilePermissions(created)))
                        .as(created.toString()).isEqualTo("rwx------");
                }
            }
            assertThat(WorkspaceDirectory.prepare(workspace, FILES))
                .isEqualTo(new WorkspaceDirectory.Usable(false));
        }

        @Test
        void anExistingWorkspaceKeepsItsPermissions() throws IOException {
            assumeTrue(POSIX);
            Path workspace = Files.createDirectory(home.resolve("ws"),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwxr-x---")));

            assertThat(WorkspaceDirectory.prepare(workspace, FILES))
                .isEqualTo(new WorkspaceDirectory.Usable(false));
            assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(workspace)))
                .isEqualTo("rwxr-x---");
        }

        @Test
        void aWorkspaceThatIsNotWritableIsUnusable() throws IOException {
            assumeTrue(POSIX);
            Path workspace = Files.createDirectory(home.resolve("ro"),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("r-x------")));

            assertThat(WorkspaceDirectory.prepare(workspace, FILES))
                .isInstanceOfSatisfying(WorkspaceDirectory.Unusable.class, u -> assertThat(
                    u.problem()).contains(workspace.toString(), "must be readable and writable"));
        }

        @Test
        void aFileOrAnUncreatableWorkspaceIsUnusable() throws IOException {
            Path file = Files.writeString(home.resolve("file"), "x");

            assertThat(WorkspaceDirectory.prepare(file, FILES))
                .isInstanceOfSatisfying(WorkspaceDirectory.Unusable.class,
                    u -> assertThat(u.problem()).contains(file.toString(), "not a directory"));
            assertThat(WorkspaceDirectory.prepare(file.resolve("below"), FILES))
                .isInstanceOfSatisfying(WorkspaceDirectory.Unusable.class, u -> assertThat(
                    u.problem()).contains(file.resolve("below").toString(), "cannot be created"));
        }

        // --- feature 013 T026 (FR-007): created through the PrivateFileSystem port ---------

        @Test
        void aWorkspaceThatCannotBeMadePrivateIsUnusableAndNotCreated() {
            Path workspace = home.resolve("a/workspace");

            assertThat(WorkspaceDirectory.prepare(workspace, PrivateFiles.failing()))
                .isInstanceOfSatisfying(WorkspaceDirectory.Unusable.class, u -> assertThat(
                    u.problem()).contains(workspace.toString(), "cannot be created"));
            assertThat(home.resolve("a")).doesNotExist();
        }

        @Test
        void anExistingWorkspaceIsNeitherCreatedNorChecked() throws IOException {
            Path workspace = Files.createDirectory(home.resolve("ws"));

            assertThat(WorkspaceDirectory.prepare(workspace, PrivateFiles.failing()))
                .isEqualTo(new WorkspaceDirectory.Usable(false));
        }

        @Test
        @EnabledOnOs(OS.WINDOWS)
        void onWindowsANewWorkspaceAndItsNewParentsArePrivate() throws Exception {
            Path workspace = home.resolve("a/b/workspace");

            assertThat(WorkspaceDirectory.prepare(workspace, FILES))
                .isEqualTo(new WorkspaceDirectory.Usable(true));

            for (Path created : List.of(home.resolve("a"), home.resolve("a/b"), workspace)) {
                WindowsAcl.assertPrivate(created, WindowsAcl.DIRECTORY_INHERITANCE);
            }
        }

        @Test
        void theValidatorCreatesTheWorkspaceAtStartup() {
            LoadedConfig loaded = new ConfigLoader(Map.of(), home, false).parse(server(""),
                home.resolve("config.yaml"));

            ValidationReport report = new ConfigValidator(existing::contains, env, false,
                tempDirectory, source -> List.of(),
                workspace -> WorkspaceDirectory.prepare(workspace, FILES)).validate(loaded);

            assertThat(report.errors()).isEmpty();
            assertThat(home.resolve(".inubit-mcp/acme/workspace")).isDirectory();
        }
    }

    /** Feature 004 (T004, research D-1, D-21, D-25, contracts/configuration-delta.md). */
    @Nested
    class Development {

        private static String profile(String devGroup, String prodGroup) {
            return """
                profile:
                  name: acme
                groups:
                  - name: dev
                """ + devGroup.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-dev.example.test:8443
                  - name: prod
                    production: true
                """ + prodGroup.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-prod.example.test:8443
                """;
        }

        @Test
        void aDevelopmentGroupWithE2eTestsHasNoFindings() {
            ValidationReport report = validate(profile("""
                development:
                  enabled: true
                e2eTests: CONFIRM
                e2e:
                  soap:
                    baseUrl: https://inubit-dev.example.test:8443
                """, "e2eTests: FORBIDDEN\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void e2eVariablesOverPlainHttpAreNoLongerAStartupError() {
            // review m-c: the e2e credentials must not travel in clear text; feature 011 (research
            // R-11): credential store entries are refused when read
            // (NodeSecretsCredentialStoreTest)
            String http = profile("""
                development:
                  enabled: true
                e2eTests: FREE
                e2e:
                  soap:
                    baseUrl: http://inubit-dev.example.test:8080
                """, "");
            assertThat(validate(http).errors()).isEmpty();

            env.put("INUBIT_ACME_DEV_E2E_USERNAME", "e2e-user");
            env.put("INUBIT_ACME_DEV_E2E_PASSWORD", "e2e-validator-pw");
            ValidationReport report = validate(http);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).anySatisfy(warning -> assertThat(warning)
                .contains("no longer read", "INUBIT_ACME_DEV_E2E_USERNAME")
                .doesNotContain("e2e-validator-pw"));
        }

        @Test
        void aNodeNamedE2eIsAnErrorWhereItsGroupAllowsE2eTests() {
            // review m-d: <PREFIX>_<GROUP>_E2E_USERNAME would be the node's own USERNAME
            String yaml = """
                profile:
                  name: acme
                groups:
                  - name: dev
                %s
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-dev.example.test:8443
                      - name: e2e
                        baseUrl: https://inubit-dev-2.example.test:8443
                """;
            assertThat(validate(yaml.formatted("")).errors()).isEmpty();

            ValidationReport report = validate(yaml.formatted("""
                    e2eTests: CONFIRM
                    e2e:
                      soap:
                        baseUrl: https://inubit-dev.example.test:8443
                """.stripTrailing()));

            assertThat(report.errors()).anySatisfy(error -> assertThat(error)
                .contains("dev/e2e", "e2e", "INUBIT_ACME_DEV_E2E_USERNAME"));
        }

        @Test
        void theDerivedVariableNamesIncludeTheE2eVariables() {
            // review m-g: another profile's e2e variables are known, not typos
            ProfileConfig config = new ConfigLoader(Map.of(), HOME, false).parse(profile("", ""),
                HOME.resolve("config.yaml")).config();

            assertThat(config.credentialEntryNames()).contains("INUBIT_ACME_DEV_E2E_USERNAME",
                "INUBIT_ACME_DEV_E2E_PASSWORD", "INUBIT_ACME_DEV_NODE1_E2E_PASSWORD");
        }

        @Test
        void developmentOnAProductionGroupIsAnError() {
            ValidationReport report = validate(profile("", """
                development:
                  enabled: true
                """));

            assertThat(report.errors()).singleElement().asString()
                .contains("prod/node1", "development.enabled", "production");
        }

        @Test
        void developmentInheritedFromTheDefaultsByAProductionGroupIsAnError() {
            ValidationReport report = validate(profile("", "") + """
                defaults:
                  development:
                    enabled: true
                """);

            assertThat(report.errors()).anySatisfy(error -> assertThat(error)
                .contains("prod/node1", "development.enabled"));
        }

        @Test
        void e2eTestsOtherThanForbiddenOnAProductionGroupAreAnError() {
            for (String policy : List.of("FREE", "CONFIRM")) {
                ValidationReport report = validate(profile("", """
                    e2eTests: %s
                    e2e:
                      soap:
                        baseUrl: https://inubit-prod.example.test:8443
                    """.formatted(policy)));

                assertThat(report.errors()).as(policy).singleElement().asString()
                    .contains("prod/node1", "e2eTests " + policy, "production");
            }
        }

        @Test
        void e2eTestsWithoutASoapBaseUrlAreAnError() {
            ValidationReport report = validate(profile("e2eTests: FREE\n", ""));

            assertThat(report.errors()).singleElement().asString()
                .contains("dev/node1", "e2e.soap.baseUrl");
        }

        @Test
        void aPlainHttpSoapBaseUrlIsAWarning() {
            ValidationReport report = validate(profile("""
                e2eTests: FREE
                e2e:
                  soap:
                    baseUrl: http://inubit-dev.example.test:8080
                """, ""));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().asString()
                .contains("dev/node1", "e2e.soap.baseUrl", "http://");
        }

        @Test
        void aSoapBaseUrlMustBeAnAbsoluteHttpUrlWithoutQuery() {
            ValidationReport relative = validate(profile("""
                e2e:
                  soap:
                    baseUrl: /ibis/ws
                """, ""));
            ValidationReport ftp = validate(profile("""
                e2e:
                  soap:
                    baseUrl: ftp://inubit-dev.example.test
                """, ""));
            ValidationReport query = validate(profile("""
                e2e:
                  soap:
                    baseUrl: https://inubit-dev.example.test:8443/?x=1
                """, ""));

            assertThat(relative.errors()).singleElement().asString()
                .contains("dev/node1", "e2e.soap.baseUrl", "absolute");
            assertThat(ftp.errors()).singleElement().asString()
                .contains("dev/node1", "e2e.soap.baseUrl", "absolute");
            assertThat(query.errors()).singleElement().asString()
                .contains("e2e.soap.baseUrl", "query or fragment");
        }

        @Test
        void moreThanOneDevelopmentNodeInAGroupIsAnError() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    development:
                      enabled: true
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-dev-1.example.test:8443
                      - name: node2
                        baseUrl: https://inubit-dev-2.example.test:8443
                      - name: node3
                        baseUrl: https://inubit-dev-3.example.test:8443
                        development:
                          enabled: false
                """);

            assertThat(report.errors()).singleElement().asString()
                .contains("dev", "node1", "node2", "at most one").doesNotContain("node3");
        }

        @Test
        void oneDevelopmentNodePerGroupIsFine() {
            ValidationReport report = validate("""
                profile:
                  name: acme
                groups:
                  - name: dev
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-dev-1.example.test:8443
                        development:
                          enabled: true
                      - name: node2
                        baseUrl: https://inubit-dev-2.example.test:8443
                  - name: test
                    development:
                      enabled: true
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-test.example.test:8443
                """);

            assertThat(report.errors()).isEmpty();
        }
    }

    /**
     * Feature 008 (T014, research D-2, contracts/configuration-delta.md): only an explicitly set
     * {@code development.repository: WRITE} can be wrong; an inherited one is silently read-only
     * on a node that is not a development node.
     */
    @Nested
    class RepositorySwitch {

        private static final String WRITE = """
            development:
              repository: WRITE
            """;

        /** Group {@code dev} with the development node {@code node1}, {@code int}, {@code prod}. */
        private static String profile(String defaults, String devGroup, String intGroup,
            String intNode, String prodGroup, String prodNode) {
            return """
                profile:
                  name: acme
                """ + defaults + """
                groups:
                  - name: dev
                """ + devGroup.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-dev-1.example.test:8443
                        development:
                          enabled: true
                      - name: node2
                        baseUrl: https://inubit-dev-2.example.test:8443
                  - name: int
                """ + intGroup.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-int.example.test:8443
                """ + intNode.indent(8) + """
                  - name: prod
                    production: true
                """ + prodGroup.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-prod.example.test:8443
                """ + prodNode.indent(8);
        }

        private static Map<String, Boolean> repositoryWrite(String yaml) {
            Map<String, Boolean> effective = new java.util.TreeMap<>();
            new ConfigLoader(Map.of(), HOME, false).parse(yaml, HOME.resolve("config.yaml"))
                .config().resolvableNodes().forEach(node -> effective.put(node.id().value(),
                    node.development().repositoryWrite()));
            return effective;
        }

        @Test
        void writeSetOnANodeThatIsNotADevelopmentNodeIsAnError() {
            ValidationReport report = validate(profile("", "", "", WRITE, "", ""));

            assertThat(report.errors()).singleElement().asString()
                .contains("int/node1", "development.repository", "WRITE", "development.enabled");
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void writeSetOnADevelopmentNodeIsValid() {
            String yaml = profile("", "", "", "", "", "").replace("""
                        development:
                          enabled: true
                """, """
                        development:
                          enabled: true
                          repository: WRITE
                """);

            ValidationReport report = validate(yaml);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
            assertThat(repositoryWrite(yaml)).containsEntry("dev/node1", true)
                .containsEntry("dev/node2", false);
        }

        @Test
        void writeSetOnAProductionGroupIsAnError() {
            ValidationReport report = validate(profile("", "", "", "", WRITE, ""));

            assertThat(report.errors()).singleElement().asString()
                .contains("prod", "development.repository", "WRITE", "production")
                .doesNotContain("prod/node1");
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void writeSetOnANodeOfAProductionGroupIsOneError() {
            // the node is no development node either; the production rule names it once
            ValidationReport report = validate(profile("", "", "", "", "", WRITE));

            assertThat(report.errors()).singleElement().asString()
                .contains("prod/node1", "development.repository", "WRITE", "production");
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void writeInTheDefaultsTakesEffectOnlyOnTheDevelopmentNode() {
            // D-2 differs from development.enabled
            // (developmentInheritedFromTheDefaultsByAProductionGroupIsAnError): an inherited
            // WRITE is no error, not even for the production group
            String yaml = profile("""
                defaults:
                  development:
                    repository: WRITE
                """, "", "", "", "", "");

            ValidationReport report = validate(yaml);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
            assertThat(repositoryWrite(yaml)).isEqualTo(Map.of("dev/node1", true,
                "dev/node2", false, "int/node1", false, "prod/node1", false));
        }

        @Test
        void writeOnANonProductionGroupWithoutADevelopmentNodeIsAWarning() {
            ValidationReport report = validate(profile("", "", WRITE, "", "", ""));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().asString()
                .contains("int", "development.repository", "WRITE", "no effect");
            assertThat(validate(profile("", WRITE, "", "", "", "")).warnings())
                .as("dev has a development node").isEmpty();
        }

        @Test
        void aNodeWithReadOnlyBeatsAGroupWithWrite() {
            String yaml = profile("", WRITE, "", "", "", "").replace("""
                        development:
                          enabled: true
                """, """
                        development:
                          enabled: true
                          repository: READ_ONLY
                """);

            ValidationReport report = validate(yaml);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
            assertThat(repositoryWrite(yaml)).containsEntry("dev/node1", false);
        }

        @Test
        void theMessagesUseTheProfilesTerminology() {
            String yaml = profile("", "", WRITE, WRITE, WRITE, WRITE).replace("""
                profile:
                  name: acme
                """, """
                profile:
                  name: acme
                terminology:
                  group: { singular: Umgebung, plural: Umgebungen }
                  node: { singular: Knoten, plural: Knoten }
                """);

            ValidationReport report = validate(yaml);

            assertThat(report.errors()).hasSize(3);
            assertThat(report.warnings()).hasSize(1);
            List<String> messages = new ArrayList<>(report.errors());
            messages.addAll(report.warnings());
            assertThat(messages).allSatisfy(message -> assertThat(message)
                .contains("development.repository")
                .containsAnyOf("Umgebung", "Knoten")
                .doesNotContainPattern("(?i)\\b(stages?|servers?|groups?|nodes?)\\b"));
        }
    }

    private static final String CLI_VALUE_RULE = ConfigValidator.CLI_VALUE_PATTERN.pattern();

    /** Feature 005 (T011, research D-2): the lifetime of a deployment's confirmation code. */
    @Nested
    class DeployConfirmationTtl {

        @Test
        void isPositiveAndAtMostTwoHours() {
            for (String ttl : List.of("PT0S", "-PT1M")) {
                assertThat(validate("defaults:\n  deployConfirmationTtl: " + ttl + "\n"
                    + server("")).errors()).singleElement().asString()
                    .contains("deployConfirmationTtl must be positive");
            }
            assertThat(validate("defaults:\n  deployConfirmationTtl: PT2H1S\n" + server(""))
                .errors()).singleElement().asString()
                .contains("deployConfirmationTtl must be at most PT2H");
            assertThat(validate("defaults:\n  deployConfirmationTtl: PT2H\n" + server(""))
                .errors()).isEmpty();
            assertThat(validate(server("")).errors()).isEmpty();
        }
    }

    /** Feature 005 (T012, research D-2): {@code checkChain}, one test per rule. */
    @Nested
    class Chain {

        /** dev → int (two nodes) and prod (production); each group's extra settings. */
        private String chain(String dev, String integration, String prod) {
            return """
                profile:
                  name: acme
                defaults:
                  cliHome: /opt/client
                groups:
                  - name: dev
                """ + dev.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-dev.example.test:8443
                  - name: int
                """ + integration.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-int-1.example.test:8443
                      - name: node2
                        baseUrl: https://inubit-int-2.example.test:8443
                  - name: prod
                    production: true
                """ + prod.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-prod.example.test:8443
                """;
        }

        @Test
        void aValidChainHasNoErrors() {
            ValidationReport report = validate(chain("", """
                deploy:
                  from: dev
                  exclude:
                    - diagramGroup: GRP-SYS
                    - name: "CFG_*"
                    - repositoryPath: "/Root/*/stage/**"
                """, "deploy: { from: int, mode: PACKAGE_ONLY }"));

            assertThat(report.errors()).isEmpty();
        }

        @Test
        void fromMustNameAnExistingOtherGroup() {
            assertThat(validate(chain("", "deploy: { from: test }", "")).errors())
                .singleElement().asString()
                .contains("int", "deploy.from", "'test'", "an existing group other than this"
                    + " one");
            assertThat(validate(chain("", "deploy: { from: int }", "")).errors())
                .singleElement().asString()
                .contains("int", "deploy.from", "an existing group other than this one");
            assertThat(validate(chain("", "deploy: { mode: EXECUTE }", "")).errors())
                .singleElement().asString().contains("int", "deploy.from", "required");
        }

        @Test
        void theChainIsAcyclicAndACycleIsNamed() {
            ValidationReport report = validate(chain("deploy: { from: int }",
                "deploy: { from: dev }", ""));

            assertThat(report.errors()).singleElement().asString()
                .contains("cycle", "dev → int → dev");
            assertThat(validate(chain("deploy: { from: prod }", "deploy: { from: dev }",
                "deploy: { from: int, mode: PACKAGE_ONLY }")).errors()).singleElement()
                .asString().contains("dev → prod → int → dev");
        }

        @Test
        void executeOnProductionNeedsTheOptInOnEveryNode() {
            assertThat(validate(chain("", "", "deploy: { from: dev }")).errors())
                .singleElement().asString()
                .contains("prod/node1", "write.productionOptIn", "PACKAGE_ONLY");
            assertThat(validate(chain("", "", """
                deploy: { from: dev }
                write: { enabled: true, productionOptIn: true }
                """)).errors()).isEmpty();
            assertThat(validate(chain("", "", "deploy: { from: dev, mode: PACKAGE_ONLY }"))
                .errors()).isEmpty();
        }

        @Test
        void theDeployRecordIsTheWriteEnablementOfDeployments() {
            // stage 3 review M3 (Constitution I): write.* (restart, kill) stays independent
            assertThat(validate(chain("", """
                deploy: { from: dev }
                write: { enabled: false }
                """, "")).errors()).isEmpty();
            assertThat(validate(chain("", "", """
                deploy: { from: dev, mode: PACKAGE_ONLY }
                write: { enabled: true, productionOptIn: true }
                """)).errors()).isEmpty();
        }

        @Test
        void anOptInOnSomeNodesOnlyIsNamedForTheOthers() {
            String yaml = chain("", "", "deploy: { from: dev }").replace("""
                      - name: node1
                        baseUrl: https://inubit-prod.example.test:8443
                """, """
                      - name: node1
                        baseUrl: https://inubit-prod.example.test:8443
                        write: { enabled: true, productionOptIn: true }
                      - name: node2
                        baseUrl: https://inubit-prod-2.example.test:8443
                """);

            assertThat(validate(yaml).errors()).singleElement().asString()
                .contains("prod/node2").doesNotContain("prod/node1");
        }

        @Test
        void everyNodeOfTargetAndSourceNeedsAStartCliInstallation() {
            String yaml = chain("", "deploy: { from: dev }", "")
                .replace("defaults:\n  cliHome: /opt/client\n", "");
            String withSourceCli = yaml.replace("""
                  - name: int
                """, """
                  - name: int
                    cli: { home: /opt/client }
                """).replace("""
                  - name: dev
                """, """
                  - name: dev
                    cli: { home: /opt/client }
                """);

            assertThat(validate(yaml).errors()).singleElement().asString()
                .contains("cli.home", "dev/node1", "int/node1", "int/node2")
                .doesNotContain("prod/node1");
            assertThat(validate(withSourceCli).errors()).isEmpty();
        }

        @Test
        void anExcludeEntryHasExactlyOneNonBlankKey() {
            for (String entry : List.of("{}", "{ diagramGroup: GRP-SYS, name: \"CFG_*\" }",
                "{ name: \" \" }", "{ repositoryPath: \"\" }")) {
                assertThat(validate(chain("", "deploy:\n  from: dev\n  exclude:\n    - "
                    + entry + "\n", "")).errors()).as(entry).singleElement().asString()
                    .contains("int", "deploy.exclude[0]", "exactly one of diagramGroup, name,"
                        + " repositoryPath");
            }
        }

        @Test
        void theMessagesUseTheProfilesTerminology() {
            String yaml = chain("", "deploy: { from: test }", "").replace("profile:\n"
                + "  name: acme\n", "profile:\n  name: acme\nterminology:\n"
                + "  group: { singular: stage, plural: stages }\n"
                + "  node: { singular: server, plural: servers }\n");

            assertThat(validate(yaml).errors()).singleElement().asString()
                .contains("an existing stage other than this one");
        }
    }

    /** Feature 010 (T004, research R-6, contracts/configuration-delta.md). */
    @Nested
    class SecretSources {

        private static final String AWS = """
            source:
              type: awsParameterStore
              region: eu-central-1
            """;

        private static final String NAMES = """
            parameters:
              username: /inubit/dev/username
              password: /inubit/dev/password
            """;

        /** Group {@code dev} with {@code credentials} (group) and node1 with (node). */
        private static String profile(String top, String group, String node, String settings) {
            return "profile:\n  name: acme\n" + top + """
                groups:
                  - name: dev
                    inventory:
                      owner: INTEGRATION
                """ + section(group).indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test:8443
                """ + section(node).indent(8) + settings.indent(8);
        }

        private static String section(String credentials) {
            return credentials.isEmpty() ? "" : "credentials:\n" + credentials.indent(2);
        }

        private static String awsGroup(String extraNames) {
            return AWS + NAMES + extraNames.indent(2);
        }

        @Test
        void anAwsGroupWithBothNamesHasNoFindings() {
            ValidationReport report = validate(profile("", awsGroup(""), "", ""));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void anAwsNodeWithoutAUsernameOrPasswordNameIsAnError() {
            ValidationReport report = validate(profile("", AWS
                + "parameters:\n  username: /inubit/dev/username\n", "", ""));
            ValidationReport noNames = validate(profile("", AWS, "", ""));

            assertThat(report.errors()).singleElement().asString().contains("dev/node1",
                "no Parameter Store name for the password",
                "credentials.parameters.password on the node or its group");
            assertThat(noNames.errors()).hasSize(2)
                .anySatisfy(e -> assertThat(e).contains("credentials.parameters.username"))
                .anySatisfy(e -> assertThat(e).contains("credentials.parameters.password"));
        }

        @Test
        void aNodeWithItsOwnSourceNeedsItsOwnNames() {
            String own = """
                source:
                  type: awsParameterStore
                  region: eu-west-1
                parameters:
                  password: /inubit/node1/password
                """;

            ValidationReport report = validate(profile("", awsGroup(""), own, ""));

            assertThat(report.errors()).singleElement().asString()
                .contains("dev/node1", "credentials.parameters.username", "own credentials.source")
                .doesNotContain("or its group");
        }

        @Test
        void onlyOneEndToEndNameIsAnErrorNamingTheMissingKey() {
            ValidationReport report = validate(profile("",
                awsGroup("e2eUsername: /inubit/dev/e2e-user"), "", ""));
            ValidationReport both = validate(profile("",
                awsGroup("e2eUsername: /inubit/dev/e2e-user"),
                "parameters:\n  e2ePassword: /inubit/node1/e2e-pass\n", ""));

            assertThat(report.errors()).singleElement().asString()
                .contains("dev/node1", "credentials.parameters.e2ePassword", "e2eUsername");
            assertThat(both.errors()).isEmpty();
        }

        @Test
        void aProfileEnvironmentPrefixOtherThanEnvPrefixIsAnErrorNamingBothKeys() {
            // US1-3
            String top = "credentials:\n  envPrefix: INUBIT_LEGACY\n  source:\n"
                + "    type: credentialStore\n    prefix: %s\n";

            ValidationReport report = validate(profile(top.formatted("INUBIT_OTHER"), "", "", ""));
            ValidationReport equal = validate(profile(top.formatted("INUBIT_LEGACY"), "", "", ""));
            // a group or node with its own prefix is an override, not a contradiction
            ValidationReport group = validate(profile("credentials:\n  envPrefix: INUBIT_LEGACY\n",
                "source:\n  type: credentialStore\n  prefix: INUBIT_OTHER\n", "", ""));

            assertThat(report.errors()).anySatisfy(e -> assertThat(e)
                .contains("credentials.source.prefix", "credentials.envPrefix"));
            assertThat(equal.errors()).isEmpty();
            assertThat(group.errors()).isEmpty();
        }

        @Test
        void aTrustStorePasswordNameOnANodeWithACliIsAnError() {
            String cli = """
                tls:
                  trustStore: /opt/truststore.p12
                cli:
                  home: /opt/client
                  javaHome: /opt/jdk17
                """;
            String names = awsGroup("trustStorePassword: /inubit/dev/ts-pass");

            ValidationReport report = validate(profile("", names, "", cli));
            ValidationReport withoutCli = validate(profile("", names, "",
                "tls:\n  trustStore: /opt/truststore.p12\n"));

            assertThat(report.errors()).singleElement().asString().contains("dev/node1",
                "credentials.parameters.trustStorePassword", "/inubit/dev/ts-pass", "CLI",
                "process argument");
            assertThat(withoutCli.errors()).isEmpty();
            assertThat(withoutCli.warnings()).isEmpty();
        }

        @Test
        void aTrustStorePasswordNameWithoutATrustStoreIsAWarning() {
            ValidationReport report = validate(profile("",
                awsGroup("trustStorePassword: /inubit/dev/ts-pass"), "", ""));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().asString().contains("dev/node1",
                "credentials.parameters.trustStorePassword", "/inubit/dev/ts-pass",
                "tls.trustStore", "ignored");
        }

        @Test
        void parameterNamesOfAnEnvironmentGroupAreIgnoredWithAWarning() {
            // the profile is AWS, the group overrides it with environment variables
            String top = "credentials:\n" + AWS.indent(2);

            ValidationReport report = validate(profile(top,
                "source:\n  type: credentialStore\n" + NAMES, "", ""));
            ValidationReport implicit = validate(profile("", NAMES, "", ""));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().asString()
                .contains("Group 'dev'", "credentials.parameters", "ignored",
                    "credential store");
            assertThat(implicit.warnings()).singleElement().asString()
                .contains("Group 'dev'", "credentials.parameters", "ignored");
        }

        @Test
        void parameterNamesOfAnEnvironmentNodeInAnAwsGroupAreIgnoredWithAWarning() {
            String node = "source:\n  type: credentialStore\n"
                + "parameters:\n  password: /inubit/node1/password\n";

            ValidationReport report = validate(profile("", awsGroup(""), node, ""));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).singleElement().asString()
                .contains("dev/node1", "credentials.parameters", "ignored",
                    "credential store");
        }

        @Test
        void endToEndNamesOverPlainHttpAreAnError() {
            String development = """
                development:
                  enabled: true
                e2eTests: %s
                e2e:
                  soap:
                    baseUrl: http://inubit-dev.example.test:8080
                """;
            String names = awsGroup("e2eUsername: /inubit/dev/e2e-user\n"
                + "e2ePassword: /inubit/dev/e2e-pass");

            ValidationReport report = validate(profile("", names, "",
                development.formatted("FREE")));
            ValidationReport forbidden = validate(profile("", names, "",
                development.formatted("FORBIDDEN")));
            ValidationReport withoutNames = validate(profile("", awsGroup(""), "",
                development.formatted("FREE")));

            assertThat(report.errors()).singleElement().asString().contains("dev/node1",
                "http://", "/inubit/dev/e2e-user", "/inubit/dev/e2e-pass", "clear text");
            assertThat(forbidden.errors()).isEmpty();
            assertThat(withoutNames.errors()).isEmpty();
        }

        @Test
        void theMessagesUseTheProfilesTerminology() {
            String yaml = profile("terminology:\n  group: { singular: stage, plural: stages }\n"
                + "  node: { singular: server, plural: servers }\n", AWS, "", "");

            assertThat(validate(yaml).errors()).hasSize(2).allSatisfy(e -> assertThat(e)
                .contains("on the server or its stage"));
        }

        // --- T007 (research R-13): the environment checks consider only environment nodes -----

        /**
         * Like {@link ConfigValidatorTest#validate}, but resolved with the secret plans (as the
         * Launcher does) and with the group-wide variables of the environment nodes only.
         */
        private ValidationReport validateWithPlans(String yaml) {
            LoadedConfig loaded = new ConfigLoader(Map.of(), HOME, windows)
                .parse(yaml, HOME.resolve("config.yaml"));
            ProfileConfig config = loaded.config();
            return new ConfigValidator(existing::contains, env, windows, tempDirectory,
                source -> List.of(), workspace -> workspaceResult).validate(loaded);
        }

        private static ProfileConfig parse(String yaml) {
            return new ConfigLoader(Map.of(), HOME, false).parse(yaml, HOME.resolve("config.yaml"))
                .config();
        }

        @Test
        void aMixedProfileReportsCollisionsOnlyAmongItsEnvironmentNodes() {
            // a-b/c and a/b-c (environment) collide; q-r/s (environment) and q/r-s (AWS) do not
            String yaml = """
                profile:
                  name: acme
                groups:
                  - name: a-b
                    nodes:
                      - name: c
                        baseUrl: https://c.example.test:8443
                  - name: a
                    nodes:
                      - name: b-c
                        baseUrl: https://b-c.example.test:8443
                  - name: q-r
                    nodes:
                      - name: s
                        baseUrl: https://s.example.test:8443
                  - name: q
                    credentials:
                """ + (AWS + NAMES).indent(6) + """
                    nodes:
                      - name: r-s
                        baseUrl: https://r-s.example.test:8443
                """;

            ValidationReport report = validateWithPlans(yaml);

            assertThat(report.errors()).singleElement().asString()
                .contains("collide", "a-b/c", "a/b-c", "INUBIT_ACME_A_B_C_USERNAME")
                .doesNotContain("q-r", "r-s", "INUBIT_ACME_Q");
        }

        @Test
        void aProfileDerivesTheVariableNamesOfItsEnvironmentNodesOnly() {
            ProfileConfig allAws = parse(profile("credentials:\n" + AWS.indent(2), NAMES, "",
                ""));
            ProfileConfig mixed = parse(profile("", awsGroup(""),
                "source:\n  type: credentialStore\n  prefix: INUBIT_OWN\n", "") + """
                  - name: qa
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-qa.example.test:8443
                """);

            assertThat(allAws.credentialEntryNames()).isEmpty();
            assertThat(mixed.credentialEntryNames())
                .contains("INUBIT_OWN_DEV_NODE1_PASSWORD", "INUBIT_OWN_DEV_E2E_USERNAME",
                    "INUBIT_ACME_QA_NODE1_PASSWORD", "INUBIT_ACME_QA_E2E_PASSWORD")
                .noneMatch(name -> name.startsWith("INUBIT_ACME_DEV"));
        }

        @Test
        void endToEndVariablesDoNotCountForAnAwsNodeOverPlainHttp() {
            // variables that would match the AWS node under the profile prefix are not its own
            env.put("INUBIT_ACME_DEV_E2E_USERNAME", "e2e-user");
            env.put("INUBIT_ACME_DEV_E2E_PASSWORD", "e2e-validator-pw");
            String development = """
                development:
                  enabled: true
                e2eTests: FREE
                e2e:
                  soap:
                    baseUrl: http://inubit-dev.example.test:8080
                """;

            ValidationReport withoutNames = validateWithPlans(profile("", awsGroup(""), "",
                development));
            ValidationReport withNames = validateWithPlans(profile("",
                awsGroup("e2eUsername: /inubit/dev/e2e-user\ne2ePassword: /inubit/dev/e2e-pass"),
                "", development));

            assertThat(withoutNames.errors()).isEmpty();
            assertThat(withoutNames.warnings()).anySatisfy(warning -> assertThat(warning)
                .contains("dev/node1", "http://", "unencrypted"));
            assertThat(withNames.errors()).singleElement().asString()
                .contains("dev/node1", "/inubit/dev/e2e-user", "/inubit/dev/e2e-pass",
                    "clear text")
                .doesNotContain("INUBIT_ACME_DEV_E2E");
        }

        @Test
        void aNodeNamedE2eClashesOnlyAsAnEnvironmentNode() {
            String development = """
                e2eTests: CONFIRM
                e2e:
                  soap:
                    baseUrl: https://inubit-dev.example.test:8443
                """;
            String yaml = """
                profile:
                  name: acme
                groups:
                  - name: dev
                    credentials:
                """ + (AWS + NAMES).indent(6) + development.indent(4) + """
                    nodes:
                      - name: node1
                        baseUrl: https://inubit-dev.example.test:8443
                      - name: e2e
                        baseUrl: https://inubit-dev-2.example.test:8443
                %s
                """;

            ValidationReport aws = validateWithPlans(yaml.formatted(""));
            ValidationReport environment = validateWithPlans(yaml.formatted(
                "credentials:\n  source:\n    type: credentialStore\n".indent(8).stripTrailing()));

            assertThat(aws.errors()).isEmpty();
            assertThat(environment.errors()).anySatisfy(error -> assertThat(error)
                .contains("dev/e2e", "clashes", "INUBIT_ACME_DEV_E2E_USERNAME"));
        }
    }

    /** Feature 015 (T016, research R-15, contracts/configuration-delta.md). */
    @Nested
    class Archives {

        private static String profile(boolean production, String archives) {
            return """
                profile:
                  name: acme
                groups:
                  - name: dev
                    production: %s
                %s    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test:8443
                """.formatted(production, archives);
        }

        private static String optIn(boolean value) {
            return "    archives:\n      productionOptIn: " + value + "\n";
        }

        @Test
        void theOptInOnANonProductionGroupIsAWarning() {
            ValidationReport report = validate(profile(false, optIn(true)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly(
                "archives.productionOptIn has no effect on group dev (not production)");
        }

        @Test
        void theWarningUsesTheProfileTerminology() {
            ValidationReport report = validate(profile(false, optIn(true)).replace(
                "groups:\n", "terminology:\n  group: { singular: stage, plural: stages }\n"
                    + "  node: { singular: server, plural: servers }\ngroups:\n"));

            assertThat(report.warnings()).containsExactly(
                "archives.productionOptIn has no effect on stage dev (not production)");
        }

        @Test
        void theOptInOnAProductionGroupAndAFalseOrAbsentOptInAreNoFinding() {
            for (String yaml : List.of(profile(true, optIn(true)), profile(true, optIn(false)),
                profile(false, optIn(false)), profile(false, ""), profile(true, ""))) {
                ValidationReport report = validate(yaml);

                assertThat(report.errors()).as(yaml).isEmpty();
                assertThat(report.warnings()).as(yaml).isEmpty();
            }
        }
    }

    /** Feature 020 (T028, US2-5, contracts/configuration-delta.md → Validation). */
    @Nested
    class QueueEntryRead {

        private static String profile(boolean production, String unsupported) {
            return """
                profile:
                  name: acme
                groups:
                  - name: prod
                    production: %s
                %s    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test:8443
                """.formatted(production, unsupported);
        }

        private static String optIn(boolean value) {
            return "    unsupported:\n      queueEntryRead: " + value + "\n";
        }

        @Test
        void theOptInOnAProductionGroupIsAWarning() {
            ValidationReport report = validate(profile(true, optIn(true)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("unsupported.queueEntryRead is enabled"
                + " on production group prod: Queue Manager entries are read through an"
                + " undocumented INUBIT interface without vendor support");
            TestSecrets.assertNoLeak(String.join("\n", report.warnings()));
        }

        @Test
        void theWarningUsesTheProfileTerminology() {
            ValidationReport report = validate(profile(true, optIn(true)).replace(
                "groups:\n", "terminology:\n  group: { singular: stage, plural: stages }\n"
                    + "  node: { singular: server, plural: servers }\ngroups:\n"));

            assertThat(report.warnings()).containsExactly("unsupported.queueEntryRead is enabled"
                + " on production stage prod: Queue Manager entries are read through an"
                + " undocumented INUBIT interface without vendor support");
        }

        @Test
        void theOptInOnANonProductionGroupAndAFalseOrAbsentOptInAreNoFinding() {
            for (String yaml : List.of(profile(false, optIn(true)), profile(true, optIn(false)),
                profile(false, optIn(false)), profile(false, ""), profile(true, ""))) {
                ValidationReport report = validate(yaml);

                assertThat(report.errors()).as(yaml).isEmpty();
                assertThat(report.warnings()).as(yaml).isEmpty();
            }
        }
    }

    /** Feature 021 (T042, FR-016, US2-6, research D-17). */
    @Nested
    class ServerLogRead {

        private static String profile(boolean production, String unsupported) {
            return QueueEntryRead.profile(production, unsupported);
        }

        private static String optIn(boolean value) {
            return "    unsupported:\n      serverLogRead: " + value + "\n";
        }

        @Test
        void theOptInOnAProductionGroupIsAWarning() {
            ValidationReport report = validate(profile(true, optIn(true)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("unsupported.serverLogRead is enabled"
                + " on production group prod: the web service log is read through an"
                + " undocumented INUBIT interface without vendor support");
            TestSecrets.assertNoLeak(String.join("\n", report.warnings()));
        }

        @Test
        void theWarningUsesTheProfileTerminology() {
            ValidationReport report = validate(profile(true, optIn(true)).replace(
                "groups:\n", "terminology:\n  group: { singular: stage, plural: stages }\n"
                    + "  node: { singular: server, plural: servers }\ngroups:\n"));

            assertThat(report.warnings()).containsExactly("unsupported.serverLogRead is enabled"
                + " on production stage prod: the web service log is read through an"
                + " undocumented INUBIT interface without vendor support");
        }

        @Test
        void bothOptInsOnAProductionGroupGiveBothWarningsQueueEntryReadFirst() {
            ValidationReport report = validate(profile(true,
                "    unsupported:\n      serverLogRead: true\n      queueEntryRead: true\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly(
                "unsupported.queueEntryRead is enabled on production group prod: Queue Manager"
                    + " entries are read through an undocumented INUBIT interface without vendor"
                    + " support",
                "unsupported.serverLogRead is enabled on production group prod: the web service"
                    + " log is read through an undocumented INUBIT interface without vendor"
                    + " support");
        }

        @Test
        void theOptInOnANonProductionGroupAndAFalseOrAbsentOptInAreNoFinding() {
            for (String yaml : List.of(profile(false, optIn(true)), profile(true, optIn(false)),
                profile(false, optIn(false)), profile(false, ""), profile(true, ""))) {
                ValidationReport report = validate(yaml);

                assertThat(report.errors()).as(yaml).isEmpty();
                assertThat(report.warnings()).as(yaml).isEmpty();
            }
        }
    }

    /**
     * Feature 024 (T005, FR-003, research D-5): the four node-tool opt-ins
     * (contracts/configuration-delta.md → Validation).
     */
    @Nested
    class NodeToolOptIn {

        private static final String WRITE_ACCESS =
            "    write:\n      enabled: true\n      productionOptIn: true\n";

        private static final String NO_EFFECT = "unsupported.logLevelWrite has no effect on"
            + " group test: write access is off (cleanup resets of recorded leases still run)";

        private static String profile(boolean production, String settings) {
            return """
                profile:
                  name: acme
                groups:
                  - name: %s
                    production: %s
                %s    nodes:
                      - name: node1
                        baseUrl: https://inubit.example.test:8443
                      - name: node2
                        baseUrl: https://inubit-2.example.test:8443
                """.formatted(production ? "prod" : "test", production, settings);
        }

        private static String optIn(String key, boolean value) {
            return "    unsupported:\n      " + key + ": " + value + "\n";
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
            "nodeStatusRead | the cluster's node list is read through an undocumented INUBIT"
                + " interface without vendor support",
            "ioLogRead      | module input and output messages are read through an undocumented"
                + " INUBIT interface without vendor support; they can contain business and"
                + " personal data",
            "nodeConfigRead | node configuration values are read through an undocumented INUBIT"
                + " interface without vendor support",
            "logLevelWrite  | temporary log levels of production nodes can be changed; the"
                + " answering node is looked up through an undocumented INUBIT interface"})
        void eachOptInOnAProductionGroupIsAWarning(String key, String effect) {
            ValidationReport report = validate(profile(true, WRITE_ACCESS + optIn(key, true)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("unsupported." + key
                + " is enabled on production group prod: " + effect);
            TestSecrets.assertNoLeak(String.join("\n", report.warnings()));
        }

        @ParameterizedTest
        @ValueSource(strings = {"nodeStatusRead", "ioLogRead", "nodeConfigRead", "logLevelWrite"})
        void anOptInOnANonProductionGroupAndAFalseOrAbsentOptInAreNoFinding(String key) {
            for (String yaml : List.of(profile(false, WRITE_ACCESS + optIn(key, true)),
                profile(true, WRITE_ACCESS + optIn(key, false)),
                profile(false, optIn(key, false)), profile(false, ""), profile(true, ""))) {
                ValidationReport report = validate(yaml);

                assertThat(report.errors()).as(yaml).isEmpty();
                assertThat(report.warnings()).as(yaml).isEmpty();
            }
        }

        @Test
        void logLevelWriteOnAGroupWithoutWriteAccessIsAWarning() {
            ValidationReport report = validate(profile(false, optIn("logLevelWrite", true)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly(NO_EFFECT);
        }

        @Test
        void logLevelWriteWithWriteAccessOnOneNodeOfTheGroupIsNoFinding() {
            ValidationReport report = validate(profile(false, "    write:\n      enabled: true\n"
                + optIn("logLevelWrite", true)).replace(
                    "baseUrl: https://inubit.example.test:8443\n",
                    "baseUrl: https://inubit.example.test:8443\n"
                        + "        write:\n          enabled: false\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void logLevelWriteOnAProductionGroupWithoutTheWriteProductionOptInGivesBothWarnings() {
            ValidationReport report = validate(profile(true, "    write:\n      enabled: true\n"
                + optIn("logLevelWrite", true)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly(
                "unsupported.logLevelWrite is enabled on production group prod: temporary log"
                    + " levels of production nodes can be changed; the answering node is looked"
                    + " up through an undocumented INUBIT interface",
                NO_EFFECT.replace("group test", "group prod"));
        }

        @Test
        void theWarningsUseTheProfileTerminology() {
            String stages = "terminology:\n  group: { singular: stage, plural: stages }\n"
                + "  node: { singular: server, plural: servers }\ngroups:\n";

            assertThat(validate(profile(true, WRITE_ACCESS + optIn("ioLogRead", true))
                .replace("groups:\n", stages)).warnings()).containsExactly("unsupported.ioLogRead"
                    + " is enabled on production stage prod: module input and output messages are"
                    + " read through an undocumented INUBIT interface without vendor support; they"
                    + " can contain business and personal data");
            assertThat(validate(profile(false, optIn("logLevelWrite", true))
                .replace("groups:\n", stages)).warnings())
                .containsExactly(NO_EFFECT.replace("group test", "stage test"));
        }
    }

    /** Feature 014: rules V-1 and V-3 … V-11 of contracts/configuration.md (research R-3). */
    @Nested
    class PinPerServer {

        private static final String PIN_B =
            "CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:CC:33:0E:04";
        private static final String MARKED_TLS = """
                tls:
                  pinPerServer: true
                  trustStore: /opt/truststore.p12
            """;
        private static final String B_PINNED = """
                    baseUrl: https://int-b.example.test:8443
                    tls:
                      pinnedCertificateSha256: "%s"
            """.formatted(PIN_B);

        /**
         * Stage {@code int} with server {@code a} (https, own pin) and server {@code b}; the
         * stage's {@code tls} line(s) and the body of {@code b} are inserted as given.
         */
        private static String profile(String top, String stageTls, String nodeB) {
            return "profile:\n  name: acme\n" + top + "groups:\n  - name: int\n" + stageTls + """
                    nodes:
                      - name: a
                        baseUrl: https://int-a.example.test:8443
                        tls:
                          pinnedCertificateSha256: "%s"
                      - name: b
                """.formatted(PIN) + nodeB;
        }

        @Test
        void aServersOwnPinWithASharedStageTrustStoreIsValid() {
            assertThat(validate(profile("", MARKED_TLS, B_PINNED)).errors()).isEmpty();
        }

        @Test
        void theFixtureIsValid() throws Exception {
            existing.add(HOME.resolve(".config/inubit-mcp/acme-dev-truststore.p12"));
            existing.add(HOME.resolve(".config/inubit-mcp/acme-int-truststore.p12"));
            String yaml = Files.readString(Path.of(
                ConfigValidatorTest.class.getResource("/config/pin-per-server.yaml").toURI()));

            assertThat(validate(yaml).errors()).isEmpty();
        }

        @Test
        void v1PinPerServerOnAServerIsAnError() {
            String nodeB = B_PINNED + "          pinPerServer: true\n";

            assertThat(validate(profile("", MARKED_TLS, nodeB)).errors())
                .containsExactly("int/b: tls.pinPerServer is only valid on the group");
        }

        @Test
        void v1PinPerServerOnAServerThroughAnAliasIsAnError() {
            String top = """
                x-int-b: &x-int-b
                  pinPerServer: true
                  pinnedCertificateSha256: "%s"
                """.formatted(PIN_B);
            String nodeB = """
                        baseUrl: https://int-b.example.test:8443
                        tls: *x-int-b
                """;

            assertThat(validate(profile(top, MARKED_TLS, nodeB)).errors())
                .containsExactly("int/b: tls.pinPerServer is only valid on the group");
        }

        @Test
        void v3AStagePinIsAnError() {
            String stageTls = MARKED_TLS + "      pinnedCertificateSha256: \"" + PIN + "\"\n";

            assertThat(validate(profile("", stageTls, B_PINNED)).errors())
                .containsExactly("group 'int': tls.pinnedCertificateSha256 is not allowed with"
                    + " tls.pinPerServer; set it on each node");
        }

        @Test
        void v3AStagePinThroughAnAliasIsAnError() {
            String top = """
                x-int: &x-int
                  pinPerServer: true
                  trustStore: /opt/truststore.p12
                  pinnedCertificateSha256: "%s"
                """.formatted(PIN);

            assertThat(validate(profile(top, "    tls: *x-int\n", B_PINNED)).errors())
                .containsExactly("group 'int': tls.pinnedCertificateSha256 is not allowed with"
                    + " tls.pinPerServer; set it on each node");
        }

        @Test
        void v4AStageWithoutTrustStoreIsAnError() {
            String stageTls = """
                    tls:
                      pinPerServer: true
                """;

            assertThat(validate(profile("", stageTls, B_PINNED)).errors())
                .containsExactly("group 'int': tls.pinPerServer needs tls.trustStore on the group");
        }

        @Test
        void v5ATrustStoreOnAServerIsAnError() {
            String nodeB = B_PINNED + "          trustStore: /opt/truststore.p12\n";

            assertThat(validate(profile("", MARKED_TLS, nodeB)).errors())
                .containsExactly("int/b: tls.trustStore is not allowed on this node of group 'int'"
                    + " with tls.pinPerServer; set it on the group");
        }

        @Test
        void v6AnHttpsServerWithoutItsOwnPinIsAnError() {
            String nodeB = "        baseUrl: https://int-b.example.test:8443\n";

            assertThat(validate(profile("", MARKED_TLS, nodeB)).errors())
                .containsExactly("int/b: tls.pinPerServer on group 'int' needs"
                    + " tls.pinnedCertificateSha256 on this node");
        }

        @Test
        void v7AnHttpServerWithoutAPinIsValid() {
            String nodeB = """
                        baseUrl: http://int-b.example.test:8080
                        allowInsecureHttp: true
                """;

            assertThat(validate(profile("", MARKED_TLS, nodeB)).errors()).isEmpty();
        }

        @Test
        void v8AServerPinThroughAnAliasIsValid() {
            String top = """
                x-int-b: &x-int-b
                  pinnedCertificateSha256: "%s"
                """.formatted(PIN_B);
            String nodeB = """
                        baseUrl: https://int-b.example.test:8443
                        tls: *x-int-b
                """;

            assertThat(validate(profile(top, MARKED_TLS, nodeB)).errors()).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"      pinPerServer: false\n", ""})
        void v9AnUnmarkedStageKeepsTheUniformRules(String pinPerServer) {
            // a stage pin, a server trust store and a server without own pin: all valid here
            String stageTls = "    tls:\n" + pinPerServer
                + "      trustStore: /opt/truststore.p12\n"
                + "      pinnedCertificateSha256: \"" + PIN + "\"\n";
            String nodeB = """
                        baseUrl: https://int-b.example.test:8443
                        tls:
                          trustStore: /opt/truststore.p12
                """;

            assertThat(validate(profile("", stageTls, nodeB)).errors()).isEmpty();
        }

        @Test
        void aMalformedServerPinIsStillReported() {
            String nodeB = """
                        baseUrl: https://int-b.example.test:8443
                        tls:
                          pinnedCertificateSha256: "not-a-fingerprint"
                """;

            assertThat(validate(profile("", MARKED_TLS, nodeB)).errors())
                .containsExactly("int/b: tls.pinnedCertificateSha256 must be a SHA-256"
                    + " fingerprint (64 hex digits, optionally colon-separated)");
        }

        @Test
        void theMessagesUseTheProfilesTerminology() {
            String top = """
                terminology:
                  group: { singular: Umgebung, plural: Umgebungen }
                  node: { singular: Knoten, plural: Knoten }
                """;
            String stageTls = """
                    tls:
                      pinPerServer: true
                      pinnedCertificateSha256: "%s"
                """.formatted(PIN);
            String nodeB = """
                        baseUrl: https://int-b.example.test:8443
                        tls:
                          pinPerServer: true
                          trustStore: /opt/truststore.p12
                """;

            assertThat(validate(profile(top, stageTls, nodeB)).errors())
                .containsExactlyInAnyOrder(
                    "int/b: tls.pinPerServer is only valid on the Umgebung",
                    "Umgebung 'int': tls.pinnedCertificateSha256 is not allowed with"
                        + " tls.pinPerServer; set it on each Knoten",
                    "Umgebung 'int': tls.pinPerServer needs tls.trustStore on the Umgebung",
                    "int/b: tls.trustStore is not allowed on this Knoten of Umgebung 'int' with"
                        + " tls.pinPerServer; set it on the Umgebung",
                    "int/b: tls.pinPerServer on Umgebung 'int' needs"
                        + " tls.pinnedCertificateSha256 on this Knoten");
        }

        private static final String UNMARKED_TLS = """
                tls:
                  trustStore: /opt/truststore.p12
            """;
        private static final String STAGE_CLI = """
                cli:
                  url: https://int.example.test:8443/ibis/servlet/IBISSoapServlet
            """;
        private static final String STAGE_SOAP = """
                e2e:
                  soap:
                    baseUrl: https://int.example.test:8443
            """;
        private static final String CLI_INHERITED_B = "int/b: cli.url is inherited from group"
            + " 'int' with tls.pinPerServer; set cli.url on each node";
        private static final String SOAP_INHERITED_B = "int/b: e2e.soap.baseUrl is inherited from"
            + " group 'int' with tls.pinPerServer; set e2e.soap.baseUrl on each node";

        /**
         * Stage {@code int} with the https servers {@code a} and {@code b}, each with its own pin;
         * {@code stage} is added to the stage, {@code nodeA} and {@code nodeB} to each server.
         */
        private static String twoServers(String stageTls, String stage, String nodeA,
            String nodeB) {
            return "profile:\n  name: acme\ngroups:\n  - name: int\n" + stageTls + stage + """
                    nodes:
                      - name: a
                        baseUrl: https://int-a.example.test:8443
                        tls:
                          pinnedCertificateSha256: "%s"
                """.formatted(PIN) + nodeA + "      - name: b\n" + B_PINNED + nodeB;
        }

        private static String ownCli(String server) {
            return "        cli:\n          url: https://int-" + server
                + ".example.test:8443/ibis/servlet/IBISSoapServlet\n";
        }

        private static String ownSoap(String server) {
            return "        e2e:\n          soap:\n            baseUrl: https://int-" + server
                + ".example.test:8443\n";
        }

        @Test
        void v10EachServerInheritingTheStagesCliUrlIsAnError() {
            ValidationReport report = validate(twoServers(MARKED_TLS, STAGE_CLI, "", ""));

            assertThat(report.errors()).containsExactly(
                "int/a: cli.url is inherited from group 'int' with tls.pinPerServer; set cli.url"
                    + " on each node",
                CLI_INHERITED_B);
        }

        @Test
        void v10OnlyTheServerWithoutItsOwnCliUrlIsReported() {
            ValidationReport report = validate(
                twoServers(MARKED_TLS, STAGE_CLI, ownCli("a"), ""));

            assertThat(report.errors()).containsExactly(CLI_INHERITED_B);
            // the existing stage-level warning stays for every stage (contract V-10)
            assertThat(report.warnings()).contains("Group 'int': cli.url is set for 2 nodes, so"
                + " all of them use the same StartCLI endpoint; set cli.url per node instead");
        }

        @Test
        void v10EveryServerWithItsOwnCliUrlIsValid() {
            assertThat(validate(twoServers(MARKED_TLS, STAGE_CLI, ownCli("a"), ownCli("b")))
                .errors()).isEmpty();
        }

        @Test
        void v11EachServerInheritingTheStagesSoapAddressIsAnError() {
            ValidationReport report = validate(twoServers(MARKED_TLS, STAGE_SOAP, "", ""));

            assertThat(report.errors()).containsExactly(
                "int/a: e2e.soap.baseUrl is inherited from group 'int' with tls.pinPerServer;"
                    + " set e2e.soap.baseUrl on each node",
                SOAP_INHERITED_B);
        }

        @Test
        void v11OnlyTheServerWithoutItsOwnSoapAddressIsReported() {
            assertThat(validate(twoServers(MARKED_TLS, STAGE_SOAP, ownSoap("a"), "")).errors())
                .containsExactly(SOAP_INHERITED_B);
        }

        @Test
        void v11EveryServerWithItsOwnSoapAddressIsValid() {
            assertThat(validate(twoServers(MARKED_TLS, STAGE_SOAP, ownSoap("a"), ownSoap("b")))
                .errors()).isEmpty();
        }

        @Test
        void v10V11AMarkedStageWithOneServerMaySetBothAddressesOnTheStage() {
            String yaml = "profile:\n  name: acme\ngroups:\n  - name: int\n" + MARKED_TLS
                + STAGE_CLI + STAGE_SOAP + """
                    nodes:
                      - name: a
                        baseUrl: https://int-a.example.test:8443
                        tls:
                          pinnedCertificateSha256: "%s"
                """.formatted(PIN);

            assertThat(validate(yaml).errors()).isEmpty();
        }

        @Test
        void v10V11AnUnmarkedStageMayShareBothAddressesAndKeepsTheWarning() {
            ValidationReport report = validate(
                twoServers(UNMARKED_TLS, STAGE_CLI + STAGE_SOAP, "", ""));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).contains("Group 'int': cli.url is set for 2 nodes, so"
                + " all of them use the same StartCLI endpoint; set cli.url per node instead");
        }

        @Test
        void v10V11TheMessagesUseTheProfilesTerminology() {
            String yaml = twoServers(MARKED_TLS, STAGE_CLI + STAGE_SOAP, ownCli("a"), ownSoap("b"))
                .replace("profile:\n  name: acme\n", """
                    profile:
                      name: acme
                    terminology:
                      group: { singular: Umgebung, plural: Umgebungen }
                      node: { singular: Knoten, plural: Knoten }
                    """);

            assertThat(validate(yaml).errors()).containsExactlyInAnyOrder(
                "int/a: e2e.soap.baseUrl is inherited from Umgebung 'int' with tls.pinPerServer;"
                    + " set e2e.soap.baseUrl on each Knoten",
                "int/b: cli.url is inherited from Umgebung 'int' with tls.pinPerServer; set"
                    + " cli.url on each Knoten");
        }

        private static final String HTTP_B = """
                    baseUrl: http://int-b.example.test:8080
                    allowInsecureHttp: true
            """;
        private static final String PIN_MISSING_B = "int/b: tls.pinPerServer on group 'int' needs"
            + " tls.pinnedCertificateSha256 on this node";

        /** Marked stage {@code int} with the single http server {@code b}; {@code stage} is added. */
        private static String oneHttpServer(String stage, String nodeB) {
            return "profile:\n  name: acme\ngroups:\n  - name: int\n" + MARKED_TLS + stage
                + "    nodes:\n      - name: b\n" + HTTP_B + nodeB;
        }

        @Test
        void v6AnHttpServerWithAnHttpsCliUrlOrSoapAddressNeedsItsOwnPin() {
            // T029b: the StartCLI probe and the SOAP client connect to these addresses via https
            assertThat(validate(profile("", MARKED_TLS, HTTP_B + ownCli("b"))).errors())
                .containsExactly(PIN_MISSING_B);
            assertThat(validate(profile("", MARKED_TLS, HTTP_B + ownSoap("b"))).errors())
                .containsExactly(PIN_MISSING_B);
        }

        @Test
        void v6AnHttpServerInheritingAnHttpsAddressOfItsMarkedStageNeedsItsOwnPin() {
            assertThat(validate(oneHttpServer(STAGE_CLI, "")).errors())
                .containsExactly(PIN_MISSING_B);
            assertThat(validate(oneHttpServer(STAGE_SOAP, "")).errors())
                .containsExactly(PIN_MISSING_B);
        }

        @Test
        void v6AnHttpServerWithAnHttpsAddressAndItsOwnPinIsValid() {
            String pinB = "        tls:\n          pinnedCertificateSha256: \"" + PIN_B + "\"\n";

            assertThat(validate(profile("", MARKED_TLS, HTTP_B + ownCli("b") + pinB)).errors())
                .isEmpty();
            assertThat(validate(oneHttpServer(STAGE_CLI + STAGE_SOAP, pinB)).errors()).isEmpty();
        }

        @Test
        void v7AnHttpServerWithHttpAddressesNeedsNoPin() {
            String httpAddresses = """
                        cli:
                          url: http://int-b.example.test:8080/ibis/servlet/IBISSoapServlet
                        e2e:
                          soap:
                            baseUrl: http://int-b.example.test:8080
                """;

            assertThat(validate(oneHttpServer("", httpAddresses)).errors()).isEmpty();
        }
    }

    /**
     * Feature 022 (T067, research D-9): findings for the {@code administration} opt-ins
     * (contracts/configuration-delta.md).
     */
    @Nested
    class AdministrationOptIn {

        private static final String WRITE = "    write:\n      enabled: true\n";

        private static String profile(boolean production, String settings) {
            return NodeToolOptIn.profile(production, settings);
        }

        private static String optIn(String area) {
            return "    administration:\n      " + area + ": true\n";
        }

        @ParameterizedTest
        @ValueSource(strings = {"objects", "libraries", "settings", "users", "runtimeData"})
        void eachAreaOnAProductionGroupIsAWarning(String area) {
            ValidationReport report = validate(profile(true, WRITE + optIn(area)));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("administration." + area
                + " is enabled on production group prod");
        }

        @ParameterizedTest
        @ValueSource(strings = {"objects", "libraries", "settings", "users"})
        void anAreaOfAGroupWithoutAWriteEnabledNodeIsAnError(String area) {
            ValidationReport report = validate(profile(false, optIn(area)));

            assertThat(report.errors()).containsExactly("administration." + area
                + " has no effect on group test: write.enabled is false on every node");
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void runtimeDataOfAGroupWithoutAWriteEnabledNodeIsAWarning() {
            ValidationReport report = validate(profile(false, optIn("runtimeData")));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).containsExactly("administration.runtimeData allows only"
                + " reads on group test: write.enabled is false on every node");
        }

        @Test
        void oneWriteEnabledNodeIsEnough() {
            ValidationReport report = validate(profile(false, WRITE + optIn("objects")).replace(
                "baseUrl: https://inubit.example.test:8443\n",
                "baseUrl: https://inubit.example.test:8443\n"
                    + "        write:\n          enabled: false\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }

        @Test
        void aDisabledAreaIsNoFinding() {
            ValidationReport report = validate(profile(true,
                "    administration:\n      objects: false\n"));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }
    }

    /** Feature 022 (T075, research D-9): the checks of {@code uploads} at start. */
    @Nested
    class Uploads {

        @TempDir
        Path home;

        private ValidationReport validateUploads(String uploads) {
            LoadedConfig loaded = new ConfigLoader(Map.of(), home, windows)
                .parse(server("") + uploads, home.resolve("config.yaml"));
            return new ConfigValidator(existing::contains, env, windows, tempDirectory,
                source -> List.of(), workspace -> workspaceResult, host)
                .withServerPaths(home, home.resolve(".config/inubit-mcp"))
                .validate(loaded);
        }

        private static String folder(Object path) {
            return "uploads:\n  folders:\n    - '" + path + "'\n";
        }

        @Test
        void anExistingFolderOutsideTheDataDirectoryIsAccepted() throws IOException {
            Path uploads = Files.createDirectory(home.resolve("uploads"));

            ValidationReport report = validateUploads(folder(uploads));

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).noneMatch(warning -> warning.contains("uploads"));
        }

        @Test
        void aRelativeFolderIsAnError() {
            assertThat(validateUploads(folder("uploads")).errors()).containsExactly(
                "uploads.folders: uploads must be absolute after expansion of ~");
        }

        @Test
        void aMissingFolderOrAFileIsAnError() throws IOException {
            Path missing = home.resolve("missing");
            Path plainFile = Files.createFile(home.resolve("file"));

            assertThat(validateUploads(folder(missing)).errors()).containsExactly(
                "uploads.folders: " + missing + " is not an existing folder");
            assertThat(validateUploads(folder(plainFile)).errors()).containsExactly(
                "uploads.folders: " + plainFile + " is not an existing folder");
        }

        @Test
        @DisabledOnOs(OS.WINDOWS)
        void aSymbolicLinkIsAnError() throws IOException {
            Path target = Files.createDirectory(home.resolve("target"));
            Path link = Files.createSymbolicLink(home.resolve("link"), target);

            assertThat(validateUploads(folder(link)).errors()).containsExactly(
                "uploads.folders: " + link + " is a symbolic link; name the folder itself");
        }

        @ParameterizedTest
        @ValueSource(strings = {".inubit-mcp", ".inubit-mcp/acme/workspace"})
        void aFolderInTheServersDataDirectoryIsAnError(String relative) throws IOException {
            Path inside = Files.createDirectories(home.resolve(relative));

            assertThat(validateUploads(folder(inside)).errors()).containsExactly(
                "uploads.folders: " + inside + " lies inside the server data directory"
                    + " ~/.inubit-mcp");
        }

        @Test
        @DisabledOnOs(OS.WINDOWS)
        void aFolderReachingTheDataDirectoryThroughALinkIsAnError() throws IOException {
            Files.createDirectories(home.resolve(".inubit-mcp/acme"));
            Path link = Files.createSymbolicLink(home.resolve("shortcut"),
                home.resolve(".inubit-mcp"));

            assertThat(validateUploads(folder(link.resolve("acme"))).errors()).containsExactly(
                "uploads.folders: " + link.resolve("acme")
                    + " lies inside the server data directory ~/.inubit-mcp");
        }

        @ParameterizedTest
        @ValueSource(strings = {"license", "keystore", "userImport", "ediRules",
            "metadataImport", "isConnectorInput", "library"})
        void aSizeOutsideOneKiBToFourGiBIsAnError(String type) {
            for (String size : List.of("1023", "4294967297")) {
                assertThat(validateUploads("uploads:\n  maxBytes:\n    " + type + ": " + size
                    + "\n").errors()).as(size).containsExactly(
                        "uploads.maxBytes." + type + " must be from 1KiB to 4GiB");
            }
            for (String size : List.of("1KiB", "4GiB")) {
                assertThat(validateUploads("uploads:\n  maxBytes:\n    " + type + ": " + size
                    + "\n").errors()).as(size).isEmpty();
            }
        }
    }
}
