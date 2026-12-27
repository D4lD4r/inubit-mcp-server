package de.dadecker.inubit.mcp.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import de.dadecker.inubit.mcp.TestWiring;
import de.dadecker.inubit.mcp.adapter.aws.SsmParameterStore;
import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncher;
import de.dadecker.inubit.mcp.adapter.os.CredentialStores;
import de.dadecker.inubit.mcp.config.ConfigException;
import de.dadecker.inubit.mcp.config.ConfigLoader;
import de.dadecker.inubit.mcp.config.ConfigValidator;
import de.dadecker.inubit.mcp.config.CredentialStore;
import de.dadecker.inubit.mcp.config.DevelopmentConfig;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.GroupConfig;
import de.dadecker.inubit.mcp.config.KnowledgeConfig;
import de.dadecker.inubit.mcp.config.LoadedConfig;
import de.dadecker.inubit.mcp.config.NodeConfig;
import de.dadecker.inubit.mcp.config.ParameterStore;
import de.dadecker.inubit.mcp.config.ProfileConfig;
import de.dadecker.inubit.mcp.config.RepositoryMode;
import de.dadecker.inubit.mcp.config.ValidationReport;
import de.dadecker.inubit.mcp.config.WorkspaceDirectory;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;

/**
 * The live node of the opt-in live tests (Constitution III; 002 research D-13):
 * {@code INUBIT_LIVE_NODE} (e.g. {@code test/node1}) from the real configuration, located like
 * the server locates it without arguments (002 research D-9: {@code INUBIT_MCP_CONFIG}, then
 * {@code INUBIT_MCP_PROFILE}, then {@code ~/.config/inubit-mcp/config.yaml}); feature 011
 * (research R-14): the wiring reads the credentials exactly as the server does, from the
 * credential store of this system or AWS Parameter Store. Skips without the variable; the variable
 * of feature 001, {@code INUBIT_LIVE_SERVER}, is refused with a hint; a node whose group is
 * {@code production: true} is refused before anything is contacted.
 *
 * <p>Feature 023 (research D-4): the configuration and the credential store come from the real
 * home, but every wiring writes its state (backups, ledger, packages, audit, workspace unless a
 * test passes one, knowledge) below the temporary {@link #stateDirectory()} of this target, never
 * below the real {@code ~/.inubit-mcp}.
 */
record LiveTarget(NodeId node, LoadedConfig loaded, SecretScrubber scrubber, boolean windows,
    LiveState state) {

    static final String NODE_VARIABLE = "INUBIT_LIVE_NODE";
    /** The variable of feature 001; refused (002 research D-13). */
    static final String OLD_SERVER_VARIABLE = "INUBIT_LIVE_SERVER";
    /** The node of the development live test (feature 004). */
    static final String DEVELOPMENT_NODE_VARIABLE = "INUBIT_LIVE_DEV_NODE";

    static LiveTarget resolve() {
        return resolve(System.getenv(), Path.of(System.getProperty("user.home")),
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows"));
    }

    /**
     * @param environment the process environment (live target, configuration location)
     * @param home        the user's home directory
     * @param windows     whether the tests run on Windows
     */
    static LiveTarget resolve(Map<String, String> environment, Path home, boolean windows) {
        return resolve(environment, home, windows, NODE_VARIABLE);
    }

    private static LiveTarget resolve(Map<String, String> environment, Path home,
        boolean windows, String nodeVariable) {
        if (isSet(environment.get(OLD_SERVER_VARIABLE))) {
            fail(OLD_SERVER_VARIABLE + " is no longer supported; use " + NODE_VARIABLE
                + "=<group>/<node> instead, and select the profile with "
                + ConfigLoader.PROFILE_ENV + "=<profile> (docs/live-tests.md)");
        }
        String target = environment.get(nodeVariable);
        Assumptions.assumeTrue(isSet(target), nodeVariable
            + " is not set (e.g. test/node1); the live test is skipped");
        NodeId nodeId;
        try {
            nodeId = NodeId.parse(target.strip());
        } catch (IllegalArgumentException e) {
            throw new AssertionError(nodeVariable + " must name one configured node as"
                + " <group>/<node>: " + e.getMessage(), e);
        }

        Configured configured = configured(environment, home, windows);
        LoadedConfig loaded = configured.loaded();
        EffectiveNodeConfig node = loaded.config().effectiveNodes().stream()
            .filter(candidate -> candidate.id().equals(nodeId))
            .findFirst()
            .orElseThrow(() -> new AssertionError(nodeId + " is not configured in "
                + loaded.source()));
        if (node.production()) {
            fail("Refusing to run live tests against " + nodeId
                + ": its group is production: true (Constitution III)");
        }
        return new LiveTarget(nodeId, loaded, configured.scrubber(), windows, new LiveState());
    }

    /** The validated real configuration. */
    private record Configured(LoadedConfig loaded, SecretScrubber scrubber) {
    }

    private static Configured configured(Map<String, String> environment, Path home,
        boolean windows) {
        // the same location order, profile checks and validation as the server (Launcher)
        ConfigLoader loader = new ConfigLoader(environment, home, windows);
        LoadedConfig loaded;
        try {
            loaded = loader.load(null, null);
        } catch (ConfigException e) {
            throw new AssertionError(e.getMessage(), e);
        }
        List<LoadedConfig> otherProfiles = loader.otherProfiles(loaded.source());
        SecretScrubber scrubber = new SecretScrubber();
        // the workspace is not prepared: live tests must not create the person's real
        // workspace (feature 003, review M11); a test that needs one uses a temporary directory
        ValidationReport report = new ConfigValidator(Files::exists, environment, windows,
            Path.of(System.getProperty("java.io.tmpdir")), source -> otherProfiles,
            workspace -> new WorkspaceDirectory.Usable(false)).validate(loaded);
        assertThat(report.errors()).as("configuration errors in " + loaded.source()).isEmpty();
        return new Configured(loaded, scrubber);
    }

    /** The target group of the deployment live test (feature 005, T030). */
    static final String DEPLOY_TARGET_VARIABLE = "INUBIT_LIVE_DEPLOY_TARGET";

    /**
     * The target of the opt-in deployment live test (feature 005, T030):
     * {@code INUBIT_LIVE_DEPLOY_TARGET} names ONE group of the real configuration that receives
     * deployments in mode {@code EXECUTE}; a node id, a group without {@code deploy}, a
     * package-only group and any group with a production node are refused before anything is
     * contacted. {@link #node()} is the group's first node.
     */
    static LiveTarget resolveDeployment() {
        return resolveDeployment(System.getenv(), Path.of(System.getProperty("user.home")),
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows"));
    }

    /** As {@link #resolveDeployment()} with the given environment, home and platform. */
    static LiveTarget resolveDeployment(Map<String, String> environment, Path home,
        boolean windows) {
        String target = environment.get(DEPLOY_TARGET_VARIABLE);
        Assumptions.assumeTrue(isSet(target), DEPLOY_TARGET_VARIABLE + " is not set (the id of"
            + " one group that receives deployments); the deployment live test is skipped");
        String group = target.strip();
        if (group.contains("/")) {
            fail(DEPLOY_TARGET_VARIABLE + " must be the id of one group, not a node: " + group);
        }
        Configured configured = configured(environment, home, windows);
        LoadedConfig loaded = configured.loaded();
        List<EffectiveNodeConfig> nodes = loaded.config().effectiveNodes().stream()
            .filter(node -> node.id().group().value().equals(group)).toList();
        if (nodes.isEmpty()) {
            fail(group + " is not a configured group of " + loaded.source());
        }
        if (nodes.stream().anyMatch(EffectiveNodeConfig::production)) {
            fail("Refusing to run the deployment live test against " + group + ": it is"
                + " production: true (Constitution III)");
        }
        de.dadecker.inubit.mcp.domain.model.StageChain.ChainLink link = loaded.config()
            .stageChain().link(nodes.get(0).id().group()).orElse(null);
        if (link == null) {
            fail("Refusing to run the deployment live test: " + group + " receives no"
                + " deployments (no deploy record)");
        }
        if (link.mode() == de.dadecker.inubit.mcp.domain.model.DeployMode.PACKAGE_ONLY) {
            fail("Refusing to run the deployment live test: " + group + " is package-only");
        }
        return new LiveTarget(nodes.get(0).id(), loaded, configured.scrubber(), windows,
            new LiveState());
    }

    /**
     * The node of the opt-in development live test (feature 004, research D-23):
     * {@code INUBIT_LIVE_DEV_NODE}, resolved like {@link #resolve}, and refused unless it is a
     * development stage ({@code development.enabled}); a production group is refused anyway.
     */
    static LiveTarget resolveDevelopment() {
        return resolveDevelopment(System.getenv(), Path.of(System.getProperty("user.home")),
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows"));
    }

    /** As {@link #resolveDevelopment()} with the given environment, home and platform. */
    static LiveTarget resolveDevelopment(Map<String, String> environment, Path home,
        boolean windows) {
        LiveTarget live = resolve(environment, home, windows, DEVELOPMENT_NODE_VARIABLE);
        boolean development = live.loaded().config().effectiveNodes().stream()
            .filter(node -> node.id().equals(live.node()))
            .anyMatch(node -> node.development().enabled());
        if (!development) {
            fail("Refusing to run the development live test: " + live.node() + " is not a"
                + " development node (development.enabled is not true for it)");
        }
        return live;
    }

    private static boolean isSet(String value) {
        return value != null && !value.isBlank();
    }

    /** The production wiring for the real configuration. */
    TestWiring wiring() {
        return wiring(loaded.config(), store(), SsmParameterStore::new);
    }

    /**
     * The production wiring of {@code config} with the given stores (feature 011, research R-14):
     * the live tests pass the credential store of this system and the AWS Parameter Store client,
     * exactly as the server does; {@link LiveTargetTest} passes doubles.
     */
    TestWiring wiring(ProfileConfig config, CredentialStore credentialStore,
        Supplier<ParameterStore> parameterStore) {
        return wiring(isolated(config, null), credentialStore, parameterStore,
            new SystemProcessLauncher());
    }

    /**
     * The production wiring that starts its processes through {@code launcher} (feature 020: the
     * queue entry live test records the helper's raw output).
     */
    TestWiring wiring(ProcessLauncher launcher) {
        return wiring(isolated(loaded.config(), null), store(), SsmParameterStore::new, launcher);
    }

    /**
     * The production wiring of {@code config}, a changed in-memory copy of the real configuration
     * (feature 021: the server log live test's unreachable port).
     */
    TestWiring wiring(ProfileConfig config) {
        return wiring(config, store(), SsmParameterStore::new);
    }

    /**
     * The production wiring with {@code workspace} instead of the configured one (feature 003):
     * a live test never writes into the person's real workspace.
     */
    TestWiring wiring(Path workspace) {
        return wiring(loaded.config(), workspace);
    }

    /** Whether {@code development.repository} is effectively {@code WRITE} on {@link #node()}. */
    boolean repositoryWrite() {
        return loaded.config().effectiveNodes().stream()
            .filter(candidate -> candidate.id().equals(node))
            .anyMatch(candidate -> candidate.development().repositoryWrite());
    }

    /**
     * As {@link #wiring(Path)}, with {@code development.repository: READ_ONLY} on {@link #node()}
     * only (feature 008, quickstart "Live" step 3: the node set to read-only in a copy of the
     * profile and the server restarted). The copy exists in memory only; the real configuration
     * file is never changed.
     */
    TestWiring readOnlyRepositoryWiring(Path workspace) {
        return wiring(readOnlyRepositoryConfig(), workspace);
    }

    /** The configuration with {@code development.repository: READ_ONLY} on {@link #node()}. */
    ProfileConfig readOnlyRepositoryConfig() {
        ProfileConfig config = loaded.config();
        List<GroupConfig> groups = config.groups().stream()
            .map(group -> !group.name().equals(node.group().value()) ? group
                : new GroupConfig(group.name(), group.production(), group.nodes().stream()
                    .map(candidate -> candidate.name().equals(node.name())
                        ? readOnlyRepository(candidate) : candidate)
                    .toList(), group.write(), group.tls(), group.cli(), group.inventory(),
                    group.versionLine(), group.timeout(), group.cliTimeout(),
                    group.cliExportTimeout(), group.hangingThreshold(), group.confirmationTtl(),
                    group.development(), group.e2eTests(), group.e2e(), group.deploy(),
                    group.credentials(), group.archives(), group.unsupported(), group.administration()))
            .toList();
        return new ProfileConfig(config.profile(), config.terminology(), config.credentials(),
            groups, config.defaults(), config.auditDirectory(), config.logLevel(),
            config.resultLimits(), config.workspace(), config.updateCheck(), config.knowledge(),
            config.uploads());
    }

    private static NodeConfig readOnlyRepository(NodeConfig node) {
        DevelopmentConfig development = node.development();
        return new NodeConfig(node.name(), node.baseUrl(), node.allowInsecureHttp(),
            node.versionLine(), node.write(), node.tls(), node.cli(), node.inventory(),
            node.timeout(), node.cliTimeout(), node.cliExportTimeout(), node.hangingThreshold(),
            node.confirmationTtl(), new DevelopmentConfig(development.enabled(),
                development.confirmation(), Optional.of(RepositoryMode.READ_ONLY)),
            node.e2eTests(), node.e2e(), node.credentials());
    }

    private TestWiring wiring(ProfileConfig config, Path workspace) {
        return wiring(isolated(config, workspace), store(), SsmParameterStore::new,
            new SystemProcessLauncher());
    }

    /**
     * The wiring of an already {@link #isolated} {@code config} on the home that all wirings of
     * this target share (feature 023, research D-4: a backup taken in one wiring can be restored
     * in a later one, as on a real server).
     */
    private TestWiring wiring(ProfileConfig config, CredentialStore credentialStore,
        Supplier<ParameterStore> parameterStore, ProcessLauncher launcher) {
        return TestWiring.withHome(config, credentialStore, scrubber, Files::exists, windows,
            launcher, System.getenv(), parameterStore, stateDirectory().resolve("home"));
    }

    /** The temporary directory that holds the state of every wiring of this target. */
    Path stateDirectory() {
        return state.directory();
    }

    /**
     * {@code config} with its audit, knowledge and (unless {@code workspace} is given) workspace
     * directories below {@link #stateDirectory()}; {@code knowledge.recording} is kept.
     */
    ProfileConfig isolated(ProfileConfig config, Path workspace) {
        Path directory = stateDirectory();
        return new ProfileConfig(config.profile(), config.terminology(), config.credentials(),
            config.groups(), config.defaults(), directory.resolve("audit"), config.logLevel(),
            config.resultLimits(), workspace != null ? workspace : directory.resolve("workspace"),
            config.updateCheck(),
            new KnowledgeConfig(directory.resolve("knowledge"), config.knowledge().recording()),
            config.uploads());
    }

    /** The credential store of this system, as the server picks it (Launcher). */
    static CredentialStore store() {
        return CredentialStores.forOs(System.getProperty("os.name"), new SystemProcessLauncher(),
            System.getenv(), Path.of(System.getProperty("user.home")));
    }

    /**
     * The state directory of one {@link LiveTarget} (feature 023, research D-4): created on first
     * use, its path printed once to stderr, deleted recursively at JVM exit.
     */
    static final class LiveState {

        private Path directory;

        synchronized Path directory() {
            if (directory == null) {
                try {
                    directory = Files.createTempDirectory("inubit-mcp-live");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                System.err.println("[live] state directory: " + directory);
                Path created = directory;
                Runtime.getRuntime().addShutdownHook(new Thread(() -> delete(created),
                    "inubit-mcp-live-state-cleanup"));
            }
            return directory;
        }

        private static void delete(Path directory) {
            try (Stream<Path> paths = Files.walk(directory)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            } catch (IOException | UncheckedIOException e) {
                System.err.println("[live] could not delete " + directory + ": " + e);
            }
        }
    }
}
