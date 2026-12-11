package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.dadecker.inubit.mcp.application.BackupStore.Manifest;
import de.dadecker.inubit.mcp.application.BackupStore.Removed;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.WindowsAcl;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * T008 (feature 004, research D-13, D-25, FR-010): backups outside the workspace history — one
 * raw ZIP per scope export plus a manifest without secrets, owner-only, found by audit id, and
 * removed after 30 days unless they are the newest of their node, owner and scope.
 */
class BackupStoreTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final Instant NOW = Instant.parse("2026-10-06T08:00:00Z");
    private static final String SECRET = "S3cr3t-pw-in-backup";
    /** Owner-only permissions are checked on POSIX; the Windows access list below (T025). */
    private static final boolean POSIX =
        FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
    private static final PrivateFileSystem FILES = PrivateFiles.forHost();

    @TempDir
    Path home;

    private final MutableClock clock = new MutableClock(NOW);

    private Path root() {
        return BackupStore.defaultRoot(home, "acme");
    }

    private BackupStore store() {
        return new BackupStore(root(), clock, FILES);
    }

    private static Manifest manifest(String auditId, NodeId node, String owner, String scope,
        Instant takenAt) {
        return new Manifest(auditId, node, owner, scope,
            List.of("Workflow-0001", "Module-0001"), List.of("Module-0009"),
            Map.of("Workflow-0001", "sha256:aa", "Module-0001", "sha256:bb"), "PENDING",
            takenAt, List.of());
    }

    private static byte[] export(String text) {
        return ("PK-fake-zip " + text).getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void theDefaultRootIsBelowTheProfileDirectory() {
        assertThat(BackupStore.defaultRoot(home, "acme"))
            .isEqualTo(home.resolve(".inubit-mcp/acme/backups"));
    }

    @Test
    void aBackupIsOneZipPerExportPlusTheManifestOwnerOnly() throws IOException {
        String id = UUID.randomUUID().toString();

        Manifest written = store().write(manifest(id, DEV, "jdoe", "diagram group GRP-01", NOW),
            List.of(export("first " + SECRET), export("second")));

        assertThat(written.zips()).containsExactly(id + "-1.zip", id + "-2.zip");
        assertThat(Files.readAllBytes(root().resolve(id + "-1.zip")))
            .isEqualTo(export("first " + SECRET));
        assertThat(Files.readAllBytes(root().resolve(id + "-2.zip"))).isEqualTo(export("second"));
        assertThat(root().resolve(id + ".json")).isRegularFile();
        try (Stream<Path> files = Files.list(root())) {
            assertThat(files.toList()).hasSize(3);
        }
        if (POSIX) {
            assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(root())))
                .isEqualTo("rwx------");
            try (Stream<Path> files = Files.list(root())) {
                assertThat(files.toList()).allSatisfy(file -> assertThat(
                    PosixFilePermissions.toString(Files.getPosixFilePermissions(file)))
                    .as(file.getFileName().toString()).isEqualTo("rw-------"));
            }
        }
    }

    @Test
    void anExistingDirectoryWithWiderPermissionsIsTightened() throws IOException {
        assumeTrue(POSIX);
        Files.createDirectories(root(), PosixFilePermissions.asFileAttribute(
            PosixFilePermissions.fromString("rwxr-xr-x")));

        store().write(manifest(UUID.randomUUID().toString(), DEV, "jdoe", "g", NOW),
            List.of(export("x")));

        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(root())))
            .isEqualTo("rwx------");
    }

    @Test
    void theManifestHoldsNamesAndHashesButNoSecret() throws IOException {
        String id = UUID.randomUUID().toString();

        store().write(manifest(id, DEV, "jdoe", "diagram group GRP-01", NOW),
            List.of(export(SECRET)));

        String json = Files.readString(root().resolve(id + ".json"));
        assertThat(json).doesNotContain(SECRET).doesNotContain("PK-fake-zip")
            .contains("\"auditId\"", id, "\"node\"", "dev/node1", "\"owner\"", "jdoe",
                "\"scope\"", "diagram group GRP-01", "\"changeSet\"", "Workflow-0001",
                "\"created\"", "Module-0009", "\"intendedState\"", "sha256:aa", "\"outcome\"",
                "PENDING", "\"takenAt\"", "2026-10-06T08:00:00Z", "\"zips\"", id + "-1.zip");
    }

    @Test
    void findReadsTheManifestBack() {
        String id = UUID.randomUUID().toString();
        Manifest odd = new Manifest(id, DEV, "jdoe", "module \"Größe\\1\"\n/x",
            List.of("A \"quoted\" name", "Tab\there"), List.of(),
            Map.of("A \"quoted\" name", "sha256:01"), "PENDING", NOW, List.of());

        Manifest written = store().write(odd, List.of(export("x")));

        assertThat(store().find(id)).contains(written);
        assertThat(written.zips()).containsExactly(id + "-1.zip");
    }

    @Test
    void anUnknownOrMalformedReferenceIsNotFound() {
        assertThat(store().find(UUID.randomUUID().toString())).isEmpty();
        for (String ref : List.of("../../etc/passwd", "", "x.json", "ABC")) {
            assertThat(store().find(ref)).as(ref).isEmpty();
        }
        assertThat(root()).as("nothing is created by a lookup").doesNotExist();
    }

    @Test
    void theExportsAreReadBackInOrder() {
        String id = UUID.randomUUID().toString();
        store().write(manifest(id, DEV, "jdoe", "g", NOW), List.of(export("1"), export("2")));

        assertThat(store().exports(id)).containsExactly(export("1"), export("2"));
    }

    @Test
    void updateRewritesTheManifestAndKeepsTheZips() {
        String id = UUID.randomUUID().toString();
        Manifest written = store().write(manifest(id, DEV, "jdoe", "g", NOW),
            List.of(export("1")));
        Manifest executed = new Manifest(id, DEV, "jdoe", "g", written.changeSet(),
            List.of("Module-0009", "Module-0010"), Map.of("Workflow-0001", "sha256:cc"),
            "EXECUTED", NOW, written.zips());

        store().update(executed);

        assertThat(store().find(id)).contains(executed);
        assertThat(store().exports(id)).containsExactly(export("1"));
    }

    @Test
    void anAuditIdIsWrittenOnlyOnceAndMustBeAUuid() {
        String id = UUID.randomUUID().toString();
        store().write(manifest(id, DEV, "jdoe", "g", NOW), List.of(export("1")));

        assertThatIllegalStateException().isThrownBy(() -> store().write(
            manifest(id, DEV, "jdoe", "g", NOW), List.of(export("2"))));
        assertThatIllegalArgumentException().isThrownBy(() -> store().write(
            manifest("../x", DEV, "jdoe", "g", NOW), List.of(export("2"))));
        assertThat(store().exports(id)).containsExactly(export("1"));
    }

    @Test
    void retentionRemovesBackupsOlderThan30DaysUnlessNewestOfTheirScope() {
        BackupStore store = store();
        String a = backup(store, "jdoe", "G1", 40);
        String b = backup(store, "jdoe", "G1", 35);
        String c = backup(store, "jdoe", "G1", 1);
        String d = backup(store, "jdoe", "G2", 40);
        String e = backup(store, "OWNERS", "G1", 31);
        String f = backup(store, "OWNERS", "G1", 32);
        String g = backup(store, "jdoe", "G3", 29);
        String h = backup(store, "jdoe", "G3", 30);

        BackupStore.Sweep sweep = store.sweep();
        List<Removed> removed = sweep.removed();

        assertThat(sweep.skipped()).isZero();
        assertThat(removed).as("oldest first").extracting(Removed::auditId)
            .containsExactly(a, b, f);
        assertThat(removed).filteredOn(r -> r.auditId().equals(a)).singleElement()
            .satisfies(r -> {
                assertThat(r.node()).isEqualTo(DEV);
                assertThat(r.owner()).isEqualTo("jdoe");
                assertThat(r.scope()).isEqualTo("G1");
                assertThat(r.takenAt()).isEqualTo(NOW.minus(Duration.ofDays(40)));
            });
        for (String kept : List.of(c, d, e, g, h)) {
            assertThat(store.find(kept)).as(kept).isPresent();
        }
        for (String gone : List.of(a, b, f)) {
            assertThat(store.find(gone)).as(gone).isEmpty();
            assertThat(root().resolve(gone + "-1.zip")).doesNotExist();
        }
        assertThat(store.sweep().removed()).isEmpty();
    }

    @Test
    void retentionKeysIncludeTheNode() {
        BackupStore store = store();
        String old = backup(store, DEV, "jdoe", "G1", 40);
        String otherNode = backup(store, NodeId.parse("dev2/node1"), "jdoe", "G1", 1);

        assertThat(store.sweep().removed()).isEmpty();
        assertThat(store.find(old)).isPresent();
        assertThat(store.find(otherNode)).isPresent();
    }

    @Test
    void aManifestNamingFilesOutsideItsBackupIsNeverTrusted() throws IOException {
        // review I2: a tampered manifest must not make find, exports or the sweep touch other
        // files
        BackupStore store = store();
        String valid = backup(store, "jdoe", "G1", 1);
        Path victim = home.resolve("victim.zip");
        Files.writeString(victim, "keep me");
        String tampered = UUID.randomUUID().toString();
        String json = Files.readString(root().resolve(valid + ".json"))
            .replace(valid + "-1.zip", "../../victim.zip").replace(valid, tampered)
            .replace("2026-10-05T08:00:00Z", "2026-08-01T08:00:00Z");
        Files.writeString(root().resolve(tampered + ".json"), json);

        BackupStore.Sweep sweep = store.sweep();

        assertThat(store.find(tampered)).isEmpty();
        assertThat(sweep.removed()).isEmpty();
        assertThat(sweep.skipped()).isEqualTo(1);
        assertThat(victim).hasContent("keep me");
        assertThat(store.find(valid)).isPresent();
    }

    @Test
    void aManifestWithANullNameOrHashIsNotRead() throws IOException {
        // 024-T045 r1: the JSON reader now accepts null, a manifest must still hold text only
        BackupStore store = store();
        Path manifest = root().resolve(backup(store, "jdoe", "G1", 1) + ".json");
        String json = Files.readString(manifest);

        for (String tampered : List.of(json.replace("\"sha256:aa\"", "null"),
            json.replace("\"Module-0009\"", "null"))) {
            assertThat(tampered).isNotEqualTo(json);
            Files.writeString(manifest, tampered);

            assertThat(store.find(manifest.getFileName().toString().replace(".json", "")))
                .isEmpty();
        }
    }

    @Test
    void aManifestWhoseIdDiffersFromItsFileNameIsSkipped() throws IOException {
        BackupStore store = store();
        String old = backup(store, "jdoe", "G1", 40);
        backup(store, "jdoe", "G1", 1);
        String other = UUID.randomUUID().toString();
        Files.move(root().resolve(old + ".json"), root().resolve(other + ".json"));

        BackupStore.Sweep sweep = store.sweep();

        assertThat(sweep.removed()).isEmpty();
        assertThat(sweep.skipped()).isEqualTo(1);
        assertThat(store.find(other)).isEmpty();
        assertThat(root().resolve(old + "-1.zip")).exists();
    }

    @Test
    void aWriteThatFailsPartWayLeavesNoZipBehind() throws IOException {
        // review M3
        String id = UUID.randomUUID().toString();
        Files.createDirectories(root());
        Files.writeString(root().resolve(id + "-2.zip"), "in the way");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> store().write(
            manifest(id, DEV, "jdoe", "g", NOW), List.of(export("1"), export("2"))))
            .isInstanceOf(IllegalStateException.class);

        assertThat(root().resolve(id + "-1.zip")).doesNotExist();
        assertThat(root().resolve(id + ".json")).doesNotExist();
        assertThat(store().find(id)).isEmpty();
    }

    @Test
    void retentionWithoutBackupDirectoryRemovesNothing() {
        assertThat(store().sweep().removed()).isEmpty();
        assertThat(root()).doesNotExist();
    }

    private String backup(BackupStore store, String owner, String scope, int daysAgo) {
        return backup(store, DEV, owner, scope, daysAgo);
    }

    private String backup(BackupStore store, NodeId node, String owner, String scope,
        int daysAgo) {
        String id = UUID.randomUUID().toString();
        store.write(manifest(id, node, owner, scope, NOW.minus(Duration.ofDays(daysAgo))),
            List.of(export(id)));
        return id;
    }

    // --- feature 005 (T021, research D-7, D-13): backups of deployments ----------------------

    @Test
    void aDeploymentBackupNamesItsKindGroupsRepositoryPathsTagAndSource() {
        String id = "00000000-0000-0000-0000-00000000d021";
        Manifest deployment = new Manifest(id, NodeId.parse("int/node1"), "jdoe", "deploy TAG-01",
            List.of("Module-0005"), List.of(), Map.of(), "PENDING", NOW, List.of(),
            Manifest.Kind.DEPLOYMENT, List.of("GRP-01"), List.of("/Root/jdoe/xsd/release.xsl"),
            Optional.of("TAG-01"), Optional.of("dev"));

        store().write(deployment, List.of(export("a")));

        Manifest read = store().find(id).orElseThrow();
        assertThat(read.kind()).isEqualTo(Manifest.Kind.DEPLOYMENT);
        assertThat(read.groups()).containsExactly("GRP-01");
        assertThat(read.repositoryPaths()).containsExactly("/Root/jdoe/xsd/release.xsl");
        assertThat(read.tag()).contains("TAG-01");
        assertThat(read.source()).contains("dev");
    }

    @Test
    void aManifestOfFeature004IsReadAsAnImport() throws IOException {
        String id = "00000000-0000-0000-0000-00000000d004";
        store().write(manifest(id, DEV, "jdoe", "g", NOW), List.of(export("a")));
        Path file = root().resolve(id + ".json");
        String json = Files.readString(file);
        assertThat(json).contains("\"kind\": \"IMPORT\"");
        Files.writeString(file, json.replaceAll("(?m)^  \"kind\": \"IMPORT\",\n", "")
            .replaceAll("(?m)^  \"repositoryPaths\": \\[],\n", ""));
        assertThat(Files.readString(file)).doesNotContain("\"kind\"", "\"repositoryPaths\"");

        Manifest read = store().find(id).orElseThrow();

        assertThat(read.kind()).isEqualTo(Manifest.Kind.IMPORT);
        assertThat(read.groups()).isEmpty();
        assertThat(read.repositoryPaths()).isEmpty();
        assertThat(read.tag()).isEmpty();
    }

    // --- feature 028 (T021, research D-7): warnings of a deployment or restore ---------------

    @Test
    void theWarningsOfAManifestRoundTripAndAreWrittenOnlyWhenPresent() throws IOException {
        String withId = "00000000-0000-0000-0000-00000000f021";
        String withoutId = "00000000-0000-0000-0000-00000000f022";
        Manifest plain = manifest(withId, DEV, "jdoe", "g", NOW);
        Manifest warned = new Manifest(withId, plain.node(), plain.owner(), plain.scope(),
            plain.changeSet(), plain.created(), plain.intendedState(), plain.outcome(),
            plain.takenAt(), plain.zips(), plain.kind(), plain.groups(), plain.repositoryPaths(),
            plain.tag(), plain.source(), plain.objectKind(),
            List.of("step 1: no \"protocol\"", "step 2: second"));

        store().write(warned, List.of(export("a")));
        store().write(manifest(withoutId, DEV, "jdoe", "g2", NOW), List.of(export("b")));

        assertThat(store().find(withId).orElseThrow().warnings())
            .containsExactly("step 1: no \"protocol\"", "step 2: second");
        assertThat(Files.readString(root().resolve(withoutId + ".json")))
            .doesNotContain("\"warnings\"");
        assertThat(store().find(withoutId).orElseThrow().warnings()).isEmpty();
    }

    @Test
    void aManifestWithoutTheWarningsKeyReadsEmptyAndUpdateKeepsTheWarnings() {
        String id = "00000000-0000-0000-0000-00000000f023";
        Manifest written = store().write(manifest(id, DEV, "jdoe", "g", NOW),
            List.of(export("a")));
        assertThat(written.warnings()).isEmpty();
        Manifest warned = new Manifest(id, written.node(), written.owner(), written.scope(),
            written.changeSet(), written.created(), written.intendedState(), "EXECUTED",
            written.takenAt(), written.zips(), written.kind(), written.groups(),
            written.repositoryPaths(), written.tag(), written.source(), written.objectKind(),
            List.of("w"));

        store().update(warned);

        assertThat(store().find(id).orElseThrow().warnings()).containsExactly("w");
        store().update(store().find(id).orElseThrow().with("FAILED", Map.of()));
        assertThat(store().find(id).orElseThrow().warnings()).containsExactly("w");
    }

    // --- feature 008 (T030, research D-8): repository files in import backups ----------------

    private static Manifest importWithRepository(String id) {
        return new Manifest(id, DEV, "jdoe", "repository paths xsd",
            List.of("/Root/jdoe/xsd/a.xsd", "/Root/jdoe/xsd/new.xsd"),
            List.of("/Root/jdoe/xsd/new.xsd"), Map.of(), "PENDING", NOW, List.of(),
            Manifest.Kind.IMPORT, List.of(), List.of("/Root/jdoe/xsd/a.xsd"), Optional.empty(),
            Optional.empty());
    }

    @Test
    void anImportBackupKeepsItsRepositoryPaths() throws IOException {
        String id = "00000000-0000-0000-0000-00000000e030";

        store().write(importWithRepository(id), List.of(export("a")));

        assertThat(Files.readString(root().resolve(id + ".json")))
            .contains("\"repositoryPaths\": [\"/Root/jdoe/xsd/a.xsd\"]")
            .doesNotContain("\"groups\"", "\"tag\"", "\"source\"");
        Manifest read = store().find(id).orElseThrow();
        assertThat(read.kind()).isEqualTo(Manifest.Kind.IMPORT);
        assertThat(read.repositoryPaths()).containsExactly("/Root/jdoe/xsd/a.xsd");
    }

    @Test
    void anUpdateWithANewOutcomeKeepsKindAndRepositoryPaths() {
        // regression (research D-8): ImportService.updateManifest used the feature-004
        // constructor, which drops kind and repositoryPaths
        String id = "00000000-0000-0000-0000-00000000e031";
        Manifest written = store().write(importWithRepository(id), List.of(export("a")));
        Map<String, String> state = Map.of("repository:/Root/jdoe/xsd/a.xsd", "sha256:aa");

        store().update(written.with("EXECUTED", state));

        Manifest read = store().find(id).orElseThrow();
        assertThat(read).isEqualTo(written.with("EXECUTED", state));
        assertThat(read.kind()).isEqualTo(Manifest.Kind.IMPORT);
        assertThat(read.repositoryPaths()).containsExactly("/Root/jdoe/xsd/a.xsd");
        assertThat(read.intendedState()).containsExactlyEntriesOf(state);
        assertThat(read.zips()).containsExactly(id + "-1.zip");
    }

    @Test
    void theIntendedStateOfARepositoryFileIsKeyedByItsPathAndHashesItsBytes() {
        byte[] content = "<xs:schema/>".getBytes(StandardCharsets.UTF_8);
        byte[] withNewline = "<xs:schema/>\n".getBytes(StandardCharsets.UTF_8);

        Map<String, String> state = BackupStore.repositoryState(Map.of(
            "/Root/jdoe/xsd/a.xsd", content, "/Root/jdoe/b.xsl", withNewline));

        assertThat(state).containsOnlyKeys("repository:/Root/jdoe/xsd/a.xsd",
            "repository:/Root/jdoe/b.xsl");
        assertThat(state.get("repository:/Root/jdoe/xsd/a.xsd")).matches("sha256:[0-9a-f]{64}")
            .isEqualTo(BackupStore.repositoryState(Map.of("/Root/jdoe/xsd/a.xsd",
                content.clone())).get("repository:/Root/jdoe/xsd/a.xsd"))
            .as("byte identity: a trailing newline counts")
            .isNotEqualTo(BackupStore.repositoryState(Map.of("/Root/jdoe/xsd/a.xsd",
                withNewline)).get("repository:/Root/jdoe/xsd/a.xsd"))
            .as("the path counts")
            .isNotEqualTo(BackupStore.repositoryState(Map.of("/Root/jdoe/xsd/c.xsd",
                content)).get("repository:/Root/jdoe/xsd/c.xsd"));
    }

    // --- feature 013 T025 (FR-007): created through the PrivateFileSystem port -------------

    @Test
    void aDirectoryThatCannotBeMadePrivateFailsTheBackupAndIsNotCreated() {
        BackupStore store = new BackupStore(root(), clock, PrivateFiles.failing());
        String id = UUID.randomUUID().toString();

        assertThatThrownBy(() -> store.write(manifest(id, DEV, "jdoe", "g", NOW),
            List.of(export("1")))).isInstanceOf(UncheckedIOException.class)
            .hasMessage("The backup cannot be written to " + root());
        assertThat(home.resolve(".inubit-mcp")).doesNotExist();
    }

    @Test
    void aFileThatCannotBeMadePrivateFailsTheBackupAndNothingIsWritten() throws IOException {
        BackupStore store = new BackupStore(root(), clock, PrivateFiles.failingFiles());
        String id = UUID.randomUUID().toString();

        assertThatThrownBy(() -> store.write(manifest(id, DEV, "jdoe", "g", NOW),
            List.of(export("1 " + SECRET)))).isInstanceOf(UncheckedIOException.class)
            .hasMessage("The backup cannot be written to " + root());
        try (Stream<Path> files = Files.list(root())) {
            assertThat(files).isEmpty();
        }
        assertThat(store().find(id)).isEmpty();
    }

    @Test
    void aManifestThatCannotBeMadePrivateFailsTheUpdateAndTheOldOneIsKept() throws IOException {
        String id = UUID.randomUUID().toString();
        Manifest written = store().write(manifest(id, DEV, "jdoe", "g", NOW),
            List.of(export("1")));
        BackupStore failing = new BackupStore(root(), clock, PrivateFiles.failingFiles());

        assertThatThrownBy(() -> failing.update(written.with("EXECUTED", Map.of())))
            .isInstanceOf(UncheckedIOException.class)
            .hasMessage("The backup manifest cannot be written");
        assertThat(store().find(id)).contains(written);
        try (Stream<Path> files = Files.list(root())) {
            assertThat(files.map(file -> file.getFileName().toString()))
                .containsExactlyInAnyOrder(id + "-1.zip", id + ".json");
        }
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void onWindowsTheDirectoryAndEveryFileArePrivate() throws Exception {
        String id = UUID.randomUUID().toString();
        Manifest written = store().write(manifest(id, DEV, "jdoe", "g", NOW),
            List.of(export("1 " + SECRET), export("2")));
        store().update(written.with("EXECUTED", Map.of())); // a moved temporary manifest

        WindowsAcl.assertPrivate(home.resolve(".inubit-mcp"), WindowsAcl.DIRECTORY_INHERITANCE);
        WindowsAcl.assertPrivate(root().getParent(), WindowsAcl.DIRECTORY_INHERITANCE);
        WindowsAcl.assertPrivate(root(), WindowsAcl.DIRECTORY_INHERITANCE);
        try (Stream<Path> files = Files.list(root())) {
            for (Path file : files.toList()) {
                WindowsAcl.assertPrivate(file, "None");
            }
        }
        assertThat(store().find(id).orElseThrow().outcome()).isEqualTo("EXECUTED");
    }
}
