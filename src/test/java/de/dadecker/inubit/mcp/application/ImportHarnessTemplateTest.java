package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReader;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.NodeVersionState;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.WritePolicy;
import de.dadecker.inubit.mcp.testsupport.GitStarts;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Feature 027, T022: a harness built from a template repository equals one built by the real
 * export (and the same seed) in the workspace files, the history, the status and every other
 * observable effect of the export (validation.md, section "Template copies (C)"). Real git.
 *
 * <p>Assumed API of T023 (this test does not compile before it):
 * <ul>
 *   <li>{@code ImportHarness.byRealExport(temp, fixture, owner, diagramGroup, module,
 *       pluginType)} (package-private, static): what the public constructor and
 *       {@code module(...)} do today, always with the real export; {@code module} is
 *       {@code null} for a diagram group;
 *   <li>{@code grpA(temp)}, {@code module(...)} and the public constructor build from a
 *       template;
 *   <li>{@code ImportHarness.SeedBody}: a functional interface,
 *       {@code void apply(ImportHarness harness) throws Exception};
 *   <li>{@code ImportHarness.Seed}: a named seed, {@code String name()} and
 *       {@code apply(harness)}; {@code Seed.of(String name, SeedBody body)} makes one. A seed ends at the commit {@code export dev/jdoe: repository}; the
 *       uncommitted edits stay in the tests;
 *   <li>{@code ImportHarness.grpA(temp, seed)}: {@code grpA} from the template of
 *       {@code seed.name()}, whose preparation runs the seed once on a harness of the template
 *       directory; the copies do not run it again;
 *   <li>one shared constant per seed, used here and by the {@code @BeforeEach} of T024:
 *       {@code ImportHarness.IMPORT_SEED} (RepositoryImportTest, RepositoryImportFailureTest),
 *       {@code RESTORE_SEED}, {@code STEP_SEED}, {@code CHANGE_SET_SEED}. The seeds are defined
 *       there, not in this test, so one template name never holds two callbacks.
 * </ul>
 *
 * <p>A seed may change the workspace files and the history only: every other observable effect
 * (validation.md, effect 8) is compared, and the clock, version lines, detections, write-lock
 * permits, pending scripted launches, target lists, confirmation and files outside the workspace
 * are part of the comparison. Not compared, and a seed must not set them: the private
 * {@code repositoryWrite}, {@code matrix}, {@code tagPorts}, {@code archives}, {@code inubit},
 * {@code backups} contents (files below the backups directory are covered).
 */
class ImportHarnessTemplateTest {

    private static final String LOG_FORMAT = "--format=%an <%ae>|%cn <%ce>%n%s%n%b%n%(trailers)%n--end--";

    @TempDir
    Path temp;

    /** What a test can see of a harness (validation.md, effects 1 to 8). */
    private record Observed(SortedMap<String, String> workspaceFiles, String log, String status,
        String tree, List<String> artifactCalls, Map<String, String> artifactExports,
        List<NodeId> detectionRequests, List<NodeId> harnessDetectionRequests,
        NodeVersionState devVersion, NodeVersionState testVersion, boolean staleReporting,
        boolean unexpectedImportResponse, int auditRecords, int cliLaunches,
        List<String> pendingOrUnexpectedLaunches, int writePermits, Instant clock,
        Map<NodeId, String> versionLines, List<String> targetModules,
        List<String> targetDiagrams, Object confirmation,
        List<String> filesOutsideTheWorkspace) {
    }

    /** A harness built from a template and the same one built by the real export. */
    private record Variant(String name, Build templated, Build real) {

        @Override
        public String toString() {
            return name;
        }
    }

    @FunctionalInterface
    private interface Build {
        ImportHarness at(Path temp) throws Exception;
    }

    static List<Variant> variants() {
        byte[] grpB = ArtifactFixtures.bytes("grp-b.zip");
        byte[] large = ExportHarness.large(20, 100);
        var module = new ArchiveReader().read(ArtifactFixtures.bytes("module-one.zip"))
            .moduleIndex().get(0);
        return List.of(
            new Variant("grpA", ImportHarness::grpA, temp -> real(temp,
                ImportHarness.withoutEditMode(), "jdoe", "GRP-01", null, null)),
            new Variant("module", temp -> ImportHarness.module(temp,
                ArtifactFixtures.bytes("module-one.zip"), "OWNERS", module.name(),
                module.pluginType()), temp -> real(temp, ArtifactFixtures.bytes("module-one.zip"),
                    "OWNERS", "-", module.name(), module.pluginType())),
            new Variant("public constructor, grp-b.zip",
                temp -> new ImportHarness(temp, grpB, "OWNERS", "GRP-02"),
                temp -> real(temp, grpB, "OWNERS", "GRP-02", null, null)),
            new Variant("public constructor, large export",
                temp -> new ImportHarness(temp, large, "jdoe", "GRP-01"),
                temp -> real(temp, large, "jdoe", "GRP-01", null, null)));
    }

    /** The seeds of the five Repository*Test classes (T024), one shared definition each. */
    static List<ImportHarness.Seed> seeds() {
        return List.of(ImportHarness.IMPORT_SEED, ImportHarness.RESTORE_SEED,
            ImportHarness.STEP_SEED, ImportHarness.CHANGE_SET_SEED);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("variants")
    void aHarnessFromTheTemplateEqualsOneFromTheRealExport(Variant variant) throws Exception {
        ImportHarness fromTemplate = variant.templated().at(dir("template"));
        ImportHarness fromExport = variant.real().at(dir("real"));

        assertSame(fromTemplate, fromExport);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("seeds")
    void aSeededGrpAEqualsTheRealExportPlusTheSeed(ImportHarness.Seed seed) throws Exception {
        ImportHarness fromTemplate = ImportHarness.grpA(dir("template"), seed);
        ImportHarness fromExport = real(dir("real"), ImportHarness.withoutEditMode(), "jdoe",
            "GRP-01", null, null);
        seed.apply(fromExport);

        assertSame(fromTemplate, fromExport);
    }

    @Test
    void theSecondHarnessOfASeedGetsAnUntouchedTemplate() throws Exception {
        ImportHarness.Seed seed = ImportHarness.STEP_SEED;
        ImportHarness first = ImportHarness.grpA(dir("one"), seed);
        first.edit(first.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
        first.exports.history.commitAll("changed in the first harness");

        ImportHarness second = ImportHarness.grpA(dir("two"), seed);

        assertThat(second.exports.log()).doesNotContain("changed in the first harness");
        assertThat(second.read(second.workflow("Workflow-0001"))).contains("xPos=\"120\"");
        assertThat(second.exports.git("status", "--porcelain=v1")).isBlank();
    }

    @Test
    void seedNamesThatCleaningWouldEqualKeepTheirOwnTemplates() throws Exception {
        ImportHarness first = ImportHarness.grpA(dir("one"), ImportHarness.Seed.of("a b",
            harness -> harness.write("marker.txt", "first")));
        ImportHarness second = ImportHarness.grpA(dir("two"), ImportHarness.Seed.of("a_b",
            harness -> harness.write("marker.txt", "second")));

        assertThat(first.read("marker.txt")).isEqualTo("first");
        assertThat(second.read("marker.txt")).isEqualTo("second");
    }

    @Test
    void theSharedExportBytesCannotBeChangedByACaller() {
        byte[] changed = ImportHarness.withoutEditMode();
        changed[0] ^= 1;

        assertThat(ImportHarness.withoutEditMode()).isNotEqualTo(changed);
    }

    @Test
    void aSeedThatWritesOutsideTheWorkspaceIsDetected() throws Exception {
        assertLeakDetected("stray-file", harness ->
            Files.writeString(harness.cliHome.resolve("stray.txt"), "x"),
            observed -> observed.filesOutsideTheWorkspace().contains("client/stray.txt"));
    }

    @Test
    void aSeedThatAdvancesTheClockIsDetected() throws Exception {
        assertLeakDetected("clock", harness -> harness.clock.advance(Duration.ofMinutes(5)),
            observed -> !observed.clock().equals(Instant.parse("2026-10-07T10:00:00Z")));
    }

    @Test
    void aSeedThatSetsVersionLinesIsDetected() throws Exception {
        assertLeakDetected("version-lines", harness ->
            harness.versionLines.put(ImportHarness.DEV, VersionSetting.V8_1),
            observed -> !observed.versionLines().isEmpty());
    }

    @Test
    void aSeedThatDetectsAVersionIsDetected() throws Exception {
        assertLeakDetected("detected-version", harness ->
            harness.versions.detected(ImportHarness.DEV, InubitVersion.parse("8.1.0").orElseThrow()),
            observed -> !observed.devVersion().equals(observed.testVersion()));
    }

    @Test
    void aSeedThatSetsTheStaleSwitchesIsDetected() throws Exception {
        assertLeakDetected("stale-switches", harness -> {
            harness.staleReporting = true;
            harness.unexpectedImportResponse.set(true);
        }, observed -> observed.staleReporting() && observed.unexpectedImportResponse());
    }

    @Test
    void aSeedThatScriptsALaunchIsDetected() throws Exception {
        assertLeakDetected("scripted-launch", harness -> harness.cli.expect("exec"),
            observed -> !observed.pendingOrUnexpectedLaunches().isEmpty());
    }

    @Test
    void aSeedThatSetsTheConfirmationOrTargetsIsDetected() throws Exception {
        assertLeakDetected("confirmation", harness -> {
            harness.confirmation = WritePolicy.Confirmation.SERVER;
            harness.targetModules.add("Module-0001");
        }, observed -> observed.confirmation() == WritePolicy.Confirmation.SERVER
            && observed.targetModules().equals(List.of("Module-0001")));
    }

    @Test
    void grpAThroughTheLaunchIsNotTemplated() throws Exception {
        long before = gitStarts();
        ImportHarness.grpAThroughTheLaunch(dir("one"));
        long afterFirst = gitStarts();
        ImportHarness.grpAThroughTheLaunch(dir("two"));

        assertThat(afterFirst - before).isPositive();
        assertThat(gitStarts() - afterFirst).isEqualTo(afterFirst - before);
    }

    /** Every git start counted so far in this JVM, wherever it is attributed. */
    private static long gitStarts() {
        return GitStarts.counts().values().stream().mapToInt(Integer::intValue).sum()
            + GitStarts.templates().values().stream().mapToInt(Integer::intValue).sum()
            + GitStarts.unattributed();
    }

    /** The seed applied to a template and to the real export differs, and only in the leak. */
    private void assertLeakDetected(String name, ImportHarness.SeedBody leak,
        Predicate<Observed> inTheDifference) throws Exception {
        ImportHarness.Seed leaking = ImportHarness.Seed.of("Leak-" + name, harness -> {
            ImportHarness.STEP_SEED.apply(harness);
            leak.apply(harness);
        });
        ImportHarness fromTemplate = ImportHarness.grpA(dir("template"), leaking);
        ImportHarness fromExport = real(dir("real"), ImportHarness.withoutEditMode(), "jdoe",
            "GRP-01", null, null);
        leaking.apply(fromExport);

        Observed template = observe(fromTemplate);
        Observed export = observe(fromExport);
        assertThat(template).isNotEqualTo(export);
        assertThat(template.workspaceFiles()).isEqualTo(export.workspaceFiles());
        assertThat(template.log()).isEqualTo(export.log());
        assertThat(template.status()).isEqualTo(export.status());
        assertThat(inTheDifference.test(export)).isTrue();
    }

    // --- the comparison ----------------------------------------------------------------------

    private static void assertSame(ImportHarness fromTemplate, ImportHarness fromExport) {
        Observed template = observe(fromTemplate);
        Observed export = observe(fromExport);

        assertThat(export.workspaceFiles()).isNotEmpty();
        assertThat(export.log()).contains("Server-State: dev");
        assertThat(template.workspaceFiles()).isEqualTo(export.workspaceFiles());
        assertThat(template.log()).isEqualTo(export.log());
        assertThat(template.status()).isEqualTo(export.status());
        assertThat(template).isEqualTo(export);
    }

    private static Observed observe(ImportHarness harness) {
        return new Observed(workspaceFiles(harness.root), harness.exports.git("log", LOG_FORMAT),
            harness.exports.git("status", "--porcelain=v1", "--untracked-files=all"),
            harness.exports.git("rev-parse", "HEAD^{tree}"),
            List.copyOf(harness.exports.artifacts.calls), fixtureDigests(harness),
            harness.exports.detection.requests(), harness.detection.requests(),
            harness.versions.state(ImportHarness.DEV), harness.versions.state(ImportHarness.TEST),
            harness.staleReporting, harness.unexpectedImportResponse.get(), harness.audit.size(),
            harness.cli.launches().size(), pendingOrUnexpected(harness),
            harness.writeLock.permits().size(), harness.clock.instant(),
            versionLines(harness), List.copyOf(harness.targetModules),
            List.copyOf(harness.targetDiagrams), harness.confirmation,
            filesOutside(harness.root));
    }

    /** The stored export fixtures by name, as a hash of their bytes. */
    private static Map<String, String> fixtureDigests(ImportHarness harness) {
        Map<String, String> digests = new TreeMap<>();
        harness.exports.artifacts.exports.forEach((name, bytes) ->
            digests.put(name, sha256(bytes)));
        return digests;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<NodeId, String> versionLines(ImportHarness harness) {
        Map<NodeId, String> lines = new TreeMap<>(
            Comparator.comparing(Objects::toString));
        harness.versionLines.forEach((node, setting) -> lines.put(node, String.valueOf(setting)));
        return lines;
    }

    /** Scripted launches still waiting, and launches that matched no script step. */
    private static List<String> pendingOrUnexpected(ImportHarness harness) {
        List<String> found = new ArrayList<>(harness.cli.unexpected());
        try {
            harness.cli.verifyComplete();
        } catch (AssertionError e) {
            found.add(e.getMessage());
        }
        return found;
    }

    /** Every file of the workspace except {@code .git}, with its content. */
    private static SortedMap<String, String> workspaceFiles(Path root) {
        SortedMap<String, String> files = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                String relative = root.relativize(file).toString().replace('\\', '/');
                if (!relative.startsWith(".git/")) {
                    files.put(relative, new String(Files.readAllBytes(file),
                        StandardCharsets.ISO_8859_1));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return files;
    }

    /** The files below the test's directory but outside the workspace (client, backups, ...). */
    private static List<String> filesOutside(Path root) {
        Path base = root.getParent();
        try (Stream<Path> walk = Files.walk(base)) {
            return walk.filter(Files::isRegularFile).filter(file -> !file.startsWith(root))
                .map(file -> base.relativize(file).toString().replace('\\', '/')).sorted()
                .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // --- the real export ---------------------------------------------------------------------

    private static ImportHarness real(Path temp, byte[] fixture, String owner,
        String diagramGroup, String module, String pluginType) throws IOException {
        return ImportHarness.byRealExport(temp, fixture, owner, diagramGroup, module,
            pluginType);
    }

    private Path dir(String name) throws IOException {
        return Files.createDirectories(temp.resolve(name));
    }
}
