package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReader;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures;
import de.dadecker.inubit.mcp.application.BackupStore.Manifest;
import de.dadecker.inubit.mcp.application.BackupStore.Manifest.ObjectKind;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.ArtifactPort;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * T081 (feature 022, research D-15, FR-018): the backup before every delete, rename or replace —
 * the export D-15 names for each object kind, stored as an {@code ADMINISTRATION} backup. A
 * backup that cannot be taken is a tool error, so the caller never reaches the change.
 */
class AdministrationBackupsTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final Instant NOW = Instant.parse("2026-11-17T08:00:00Z");

    @TempDir
    Path home;

    private final MutableClock clock = new MutableClock(NOW);
    private final ExportingArtifacts artifacts = new ExportingArtifacts();
    private final UUID auditId = UUID.randomUUID();

    private BackupStore store(PrivateFileSystem files) {
        return new BackupStore(home.resolve("backups"), clock, files);
    }

    private AdministrationBackups backups(PrivateFileSystem files) {
        return new AdministrationBackups(store(files), node -> artifacts, new ArchiveCodec(),
            clock);
    }

    private AdministrationBackups backups() {
        return backups(PrivateFiles.forHost());
    }

    private void assertStored(Manifest manifest, ObjectKind kind, String name, String owner,
        String export) {
        assertThat(artifacts.calls).containsExactly(export);
        assertThat(manifest.auditId()).isEqualTo(auditId.toString());
        assertThat(manifest.node()).isEqualTo(DEV);
        assertThat(manifest.kind()).isEqualTo(Manifest.Kind.ADMINISTRATION);
        assertThat(manifest.objectKind()).contains(kind);
        assertThat(manifest.scope()).isEqualTo(name);
        assertThat(manifest.owner()).isEqualTo(owner);
        assertThat(manifest.takenAt()).isEqualTo(NOW);
        BackupStore stored = store(PrivateFiles.forHost());
        assertThat(stored.find(auditId.toString())).contains(manifest);
        assertThat(stored.exports(auditId.toString())).containsExactly(artifacts.answered);
    }

    /** `export` with the extra entry of a history export. */
    static byte[] withHistory(byte[] export) {
        Map<String, byte[]> entries = new LinkedHashMap<>(ArtifactFixtures.entries(export));
        entries.put("versionHistory.xml",
            "<VersionInformation/>".getBytes(StandardCharsets.UTF_8));
        return ArtifactFixtures.zip(entries);
    }

    @Test
    void aWorkflowIsBackedUpAsTheExportOfItsDiagramGroupWithHistory() {
        Manifest manifest = backups().workflow(auditId, DEV, "jdoe", "GRP-01",
            "Workflow-0001");

        assertStored(manifest, ObjectKind.WORKFLOW, "Workflow-0001", "jdoe",
            "history group jdoe GRP-01");
    }

    @Test
    void aModuleIsBackedUpAsItsModuleExport() {
        Manifest manifest = backups().module(auditId, DEV, "jdoe", "Assign", "Module-0003");

        assertStored(manifest, ObjectKind.MODULE, "Module-0003", "jdoe",
            "module jdoe Assign Module-0003");
    }

    @Test
    void anExportThatDoesNotHoldTheWorkflowIsRefused() {
        ToolError error = refused(() -> backups().workflow(auditId, DEV, "jdoe", "GRP-01",
            "Workflow-9999"));

        assertThat(error.code()).isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(error.message()).contains("nothing was sent", "Workflow-9999", "GRP-01");
        assertThat(error.node()).contains(DEV);
        assertThat(store(PrivateFiles.forHost()).find(auditId.toString())).isEmpty();
    }

    @Test
    void anExportOfAnotherDiagramGroupDoesNotBackUpTheWorkflow() {
        ToolError error = refused(() -> backups().workflow(auditId, DEV, "jdoe", "GRP-02",
            "Workflow-0001"));

        assertThat(error.code()).isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(store(PrivateFiles.forHost()).find(auditId.toString())).isEmpty();
    }

    @Test
    void anExportThatDoesNotHoldTheModuleIsRefused() {
        artifacts.moduleExported = "Module-0004";

        ToolError error = refused(() -> backups().module(auditId, DEV, "jdoe", "Assign",
            "Module-0003"));

        assertThat(error.code()).isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(error.message()).contains("nothing was sent", "Module-0003");
        assertThat(store(PrivateFiles.forHost()).find(auditId.toString())).isEmpty();
    }

    @Test
    void anExportThatIsNoReadableZipIsRefused() {
        artifacts.moduleAnswer = truncated(
            artifacts.inubit.exportModule("Assign", "Module-0003"));

        assertUnreadableModuleExport("not a readable ZIP");
    }

    @Test
    void anExportLargerThanTheReaderAcceptsIsRefusedBeforeItIsRead() throws IOException {
        byte[] export = zipOfZeros(ArchiveReader.MAX_BYTES / 2 + 1, 2);

        ToolErrorException refusal =
            refusal(() -> AdministrationBackups.withoutHistory(export));

        assertThat(refusal.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(refusal.error().message()).contains("too large");
    }

    @Test
    void theExportBoundIsTheOneOfTheArchiveReader() {
        assertThat(AdministrationBackups.MAX_EXPORT_BYTES).isEqualTo(ArchiveReader.MAX_BYTES);
    }

    private void assertUnreadableModuleExport(String reason) {
        ToolError error = refused(() -> backups().module(auditId, DEV, "jdoe", "Assign",
            "Module-0003"));

        assertThat(error.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(error.message()).contains("nothing was sent", reason);
        assertThat(error.node()).contains(DEV);
        assertThat(store(PrivateFiles.forHost()).find(auditId.toString())).isEmpty();
    }

    /** The first half of `zip`: it ends inside an entry. */
    private static byte[] truncated(byte[] zip) {
        return Arrays.copyOf(zip, zip.length / 2);
    }

    private static byte[] zipOfZeros(long entrySize, int entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] zeros = new byte[1 << 16];
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (int i = 0; i < entries; i++) {
                out.putNextEntry(new ZipEntry("module/zeros-" + i + ".xml"));
                for (long left = entrySize; left > 0; left -= zeros.length) {
                    out.write(zeros, 0, (int) Math.min(left, zeros.length));
                }
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    @Test
    void aMetadataImportBacksUpTheWholeRegistry() {
        Manifest manifest = backups().metadataRegistry(auditId, DEV);

        assertStored(manifest, ObjectKind.METADATA, "*", "", "metadata []");
    }

    @Test
    void aMetadataRenameBacksUpTheNamedEntry() {
        Manifest manifest = backups().metadataEntry(auditId, DEV, "Invoice");

        assertStored(manifest, ObjectKind.METADATA, "Invoice", "", "metadata [Invoice]");
    }

    @Test
    void aRepositoryFileOrDirectoryIsBackedUpByItsPath() {
        Manifest manifest = backups().repository(auditId, DEV, "/Root/jdoe/xsd");

        assertStored(manifest, ObjectKind.REPOSITORY, "/Root/jdoe/xsd", "",
            "repository /Root/jdoe/xsd");
    }

    @Test
    void anExportThatFailsStoresNothingAndSaysThatNothingWasSent() {
        artifacts.failure = new ToolErrorException(ToolError.of(ErrorCode.TIMEOUT,
            "StartCLI did not answer", "The server is busy", "Retry").withNode(DEV)
            .withExcerpt("2-NOK"), "the details").withWarnings(List.of("a warning"));
        List<Function<AdministrationBackups, Manifest>> everyKind = List.of(
            b -> b.workflow(auditId, DEV, "jdoe", "GRP-01", "Order"),
            b -> b.module(auditId, DEV, "jdoe", "XSLT Converter", "Mapper"),
            b -> b.metadataRegistry(auditId, DEV),
            b -> b.metadataEntry(auditId, DEV, "Invoice"),
            b -> b.repository(auditId, DEV, "/Root/jdoe/xsd"));

        for (Function<AdministrationBackups, Manifest> backup : everyKind) {
            ToolErrorException refusal = refusal(() -> backup.apply(backups()));
            ToolError error = refusal.error();

            assertThat(error.code()).isEqualTo(ErrorCode.TIMEOUT);
            assertThat(error.likelyCause()).isEqualTo("The server is busy");
            assertThat(error.excerpt()).contains("2-NOK");
            assertThat(refusal.details()).contains("the details");
            assertThat(refusal.warnings()).containsExactly("a warning");
            assertThat(error.message()).contains("nothing was sent", "StartCLI did not answer");
            assertThat(error.node()).contains(DEV);
        }
        assertThat(store(PrivateFiles.forHost()).find(auditId.toString())).isEmpty();
    }

    @Test
    void aBackupThatCannotBeWrittenSaysThatNothingWasSent() {
        AdministrationBackups backups = backups(PrivateFiles.failingFiles());

        ToolError error = refused(() -> backups.repository(auditId, DEV, "/Root/jdoe/a.xsd"));

        assertThat(error.code()).isEqualTo(ErrorCode.INTERNAL);
        assertThat(error.message()).contains("nothing was sent", "cannot be written");
        assertThat(error.likelyCause()).contains("backup directory");
        assertThat(error.node()).contains(DEV);
    }

    @Test
    void anExportThatBreaksIsNotBlamedOnTheBackupDirectory() {
        artifacts.broken = new UnsupportedOperationException("exportMetadata");

        ToolError error = refused(() -> backups().metadataRegistry(auditId, DEV));

        assertThat(error.code()).isEqualTo(ErrorCode.INTERNAL);
        assertThat(error.message()).contains("nothing was sent", "exportMetadata");
        assertThat(error.likelyCause()).contains("export").doesNotContain("directory");
    }

    @Test
    void anAuditIdThatHasABackupAlreadyIsNotBlamedOnTheBackupDirectory() {
        backups().metadataRegistry(auditId, DEV);

        ToolError error = refused(() -> backups().metadataRegistry(auditId, DEV));

        assertThat(error.code()).isEqualTo(ErrorCode.INTERNAL);
        assertThat(error.message()).contains("nothing was sent", "audit id");
        assertThat(error.likelyCause()).doesNotContain("directory");
    }

    @Test
    void theNewestBackupOfAnObjectIsKeptWhoeverOwnedIt() {
        UUID older = UUID.randomUUID();
        clock.advance(java.time.Duration.ofDays(-40));
        backups().module(older, DEV, "jdoe", "Assign", "Module-0003");
        clock.advance(java.time.Duration.ofDays(1));
        backups().module(auditId, DEV, "asmith", "Assign", "Module-0003");
        clock.advance(java.time.Duration.ofDays(39));

        BackupStore.Sweep sweep = store(PrivateFiles.forHost()).sweep();

        assertThat(sweep.removed()).extracting(BackupStore.Removed::auditId)
            .containsExactly(older.toString());
    }

    private static ToolError refused(Runnable backup) {
        return refusal(backup).error();
    }

    private static ToolErrorException refusal(Runnable backup) {
        ToolErrorException exception =
            catchThrowableOfType(ToolErrorException.class, backup::run);
        assertThat(exception).as("expected a refusal").isNotNull();
        return exception;
    }

    /**
     * Answers a workflow or module export from the fixture server and every other export with
     * its own description, or fails with {@link #failure} or {@link #broken}.
     */
    private static final class ExportingArtifacts implements ArtifactPort {

        private final List<String> calls = new ArrayList<>();
        private final FakeInubit inubit =
            new FakeInubit(ArtifactFixtures.bytes("grp-a.zip"));
        private ToolErrorException failure;
        private RuntimeException broken;
        /** The module a module export holds instead of the one asked for. */
        private String moduleExported;
        /** What a module export answers instead of the fixture's export. */
        private byte[] moduleAnswer;
        private byte[] answered;

        private byte[] export(String call, Supplier<byte[]> content) {
            if (failure != null) {
                throw failure;
            }
            if (broken != null) {
                throw broken;
            }
            calls.add(call);
            answered = content.get();
            return answered;
        }

        private byte[] export(String call) {
            return export(call, () -> call.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public byte[] exportWorkflowGroup(String owner, String diagramGroup) {
            throw new AssertionError("the backup keeps the history");
        }

        @Override
        public byte[] exportWorkflowGroupWithHistory(String owner, String diagramGroup) {
            return export("history group " + owner + " " + diagramGroup,
                () -> withHistory(inubit.exportWorkflowGroup()));
        }

        @Override
        public byte[] exportModule(String owner, String pluginType, String name) {
            return export("module " + owner + " " + pluginType + " " + name,
                () -> moduleAnswer != null ? moduleAnswer : inubit.exportModule(pluginType,
                    moduleExported == null ? name : moduleExported));
        }

        @Override
        public byte[] exportRelease(String owner, String tag) {
            throw new AssertionError("not used");
        }

        @Override
        public byte[] exportRepository(String path) {
            return export("repository " + path);
        }

        @Override
        public byte[] exportMetadata(List<String> metadataNames) {
            return export("metadata " + metadataNames);
        }
    }
}
