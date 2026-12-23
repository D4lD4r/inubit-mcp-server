package de.dadecker.inubit.mcp.application;

import static de.dadecker.inubit.mcp.application.ExportHarness.DEV;
import static de.dadecker.inubit.mcp.application.ExportHarness.diagramGroups;
import static de.dadecker.inubit.mcp.application.ExportHarness.modules;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures;
import de.dadecker.inubit.mcp.application.WorkspaceService.ExportResult;
import de.dadecker.inubit.mcp.application.WorkspaceService.ModuleRef;
import de.dadecker.inubit.mcp.domain.model.ClientKey;
import de.dadecker.inubit.mcp.domain.model.ClientVersion;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.GroupId;
import de.dadecker.inubit.mcp.domain.model.HistoryEntry;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.PathChange;
import de.dadecker.inubit.mcp.domain.model.ProbedClient;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.WorkspacePath;
import de.dadecker.inubit.mcp.domain.port.ArchiveCodecPort;
import de.dadecker.inubit.mcp.domain.port.ArchiveCodecPort.PreparedExport;
import de.dadecker.inubit.mcp.domain.port.VersionHistoryPort;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * T021 (research D-9, FR-016 – FR-020, SC-001, SC-006): the export transaction of
 * {@link WorkspaceService} on a real git history with a fake StartCLI.
 */
class WorkspaceExportTest {

    private static final GroupId GROUP = DEV.group();

    @TempDir
    Path root;

    private ExportHarness harness;

    @BeforeEach
    void setUp() {
        harness = new ExportHarness(root);
        harness.artifacts.exports.put("GRP-01", ArtifactFixtures.bytes("grp-a.zip"));
        harness.artifacts.exports.put("GRP-02", ArtifactFixtures.bytes("grp-b.zip"));
    }

    /** {@code path} with {@code /} as its separator, as the history records it on every host. */
    private static String slashed(Path path) {
        return path.toString().replace(path.getFileSystem().getSeparator(), "/");
    }

    private static String workflow(String owner, String diagramGroup, String name) {
        return slashed(WorkspacePath.workflow(GROUP, owner, diagramGroup, name).toRelativePath());
    }

    @Test
    void anExportWritesTheFilesAndRecordsOneHistoryEntry() {
        ExportResult result = harness.service().export(diagramGroups("OWNERS", "GRP-02"));

        assertThat(harness.artifacts.calls).containsExactly("group OWNERS GRP-02");
        assertThat(result.node()).isEqualTo(DEV);
        assertThat(result.workspace()).isEqualTo(root);
        assertThat(result.localChanges()).isEmpty();
        assertThat(result.unchanged()).isFalse();
        assertThat(result.export()).hasValueSatisfying(entry -> {
            assertThat(entry.message()).isEqualTo("export dev/node1: diagram group GRP-02 ("
                + entry.changes().size() + " files)");
            assertThat(entry.changes()).extracting(PathChange::path)
                .contains(workflow("OWNERS", "GRP-02", "Workflow-0003"));
        });
        assertThat(result.secretsReplaced()).isGreaterThan(40);
        assertThat(harness.log()).containsExactly(result.export().orElseThrow().message());
        assertThat(harness.history.status()).isEmpty();
        assertThat(root.resolve(workflow("OWNERS", "GRP-02", "Workflow-0003"))).isRegularFile();
        try (WorkspaceLock lock = WorkspaceLock.acquire(root)) {
            assertThat(lock).as("the lock is released").isNotNull();
        }
    }

    @Test
    void anExportEntryCarriesTheServerStateTrailerOfItsGroup() {
        // feature 004 (T007, research D-3, D-25): the base of a later import
        harness.service().export(diagramGroups("OWNERS", "GRP-02"));
        String workflow = workflow("OWNERS", "GRP-02", "Workflow-0003");

        assertThat(harness.git("log", "-1", "--format=%(trailers:key=Server-State,valueonly)")
            .strip()).isEqualTo("dev");
        assertThat(harness.history.lastServerState(GROUP, workflow)).contains(
            harness.git("rev-parse", "HEAD").strip());
    }

    @Test
    void localChangesCarryNoServerState() throws IOException {
        harness.service().export(diagramGroups("OWNERS", "GRP-02"));
        String exported = harness.git("rev-parse", "HEAD").strip();
        String workflow = workflow("OWNERS", "GRP-02", "Workflow-0003");
        Files.writeString(root.resolve(workflow), Files.readString(root.resolve(workflow))
            + "<!-- edited -->\n");
        harness.artifacts.exports.put("GRP-02", ArtifactFixtures.bytes("grp-b.zip"));

        harness.service().export(diagramGroups("OWNERS", "GRP-02"));

        assertThat(harness.log()).hasSize(3).element(1).asString().startsWith("local changes");
        assertThat(harness.git("log", "-1", "--skip=1",
            "--format=%(trailers:key=Server-State,valueonly)").strip()).isEmpty();
        assertThat(harness.history.lastServerState(GROUP, workflow))
            .contains(harness.git("rev-parse", "HEAD").strip())
            .isNotEqualTo(Optional.of(exported));
    }

    @Test
    void anUnchangedReExportRecordsNothing() {
        WorkspaceService service = harness.service();
        service.export(diagramGroups("jdoe", "GRP-01"));
        SortedMap<String, String> before = harness.snapshot();

        ExportResult second = service.export(diagramGroups("jdoe", "GRP-01"));

        assertThat(second.unchanged()).isTrue();
        assertThat(second.export()).isEmpty();
        assertThat(harness.log()).hasSize(1);
        assertThat(harness.snapshot()).isEqualTo(before);
    }

    @Test
    void aReExportThatFindsALocalChangeOnTheServerRecordsItAsServerStateOnce()
        throws IOException {
        WorkspaceService service = harness.service();
        service.export(diagramGroups("jdoe", "GRP-01"));
        String workflow = workflow("jdoe", "GRP-01", "Workflow-0001");
        String before = "xPos=\"520\" yPos=\"130\"";
        String after = "xPos=\"530\" yPos=\"130\"";
        Files.writeString(root.resolve(workflow), Files.readString(root.resolve(workflow))
            .replace(before, after));
        harness.history.commitAll("local changes: 1 files");
        harness.artifacts.exports.put("GRP-01", ExportHarness.rewrite("grp-a.zip",
            "workflow/workflow.xml", xml -> xml.replace(before, after)));

        ExportResult confirming = service.export(diagramGroups("jdoe", "GRP-01"));

        assertThat(confirming.unchanged()).isTrue();
        assertThat(confirming.export()).hasValueSatisfying(entry -> assertThat(entry.changes())
            .isEmpty());
        assertThat(harness.git("log", "-1",
            "--format=%(trailers:key=Server-State-Confirms,valueonly)").strip())
            .isEqualTo(workflow);
        assertThat(harness.history.lastServerState(GROUP, workflow))
            .contains(harness.git("rev-parse", "HEAD").strip());
        assertThat(harness.history.localChanges(GROUP, "dev/jdoe")).isEmpty();

        assertThat(service.export(diagramGroups("jdoe", "GRP-01")).export()).isEmpty();
        assertThat(harness.log()).hasSize(3);
    }

    @Test
    void aReExportWithSwappedConnectionsIsUnchanged() {
        // feature 007 (US3, FR-008): INUBIT writes a module's connections in any order
        WorkspaceService service = harness.service();
        service.export(diagramGroups("jdoe", "GRP-01"));
        SortedMap<String, String> before = harness.snapshot();
        harness.artifacts.exports.put("GRP-01", ExportHarness.rewrite("grp-a.zip",
            "workflow/workflow.xml", ImportHarness::swapModule0002));

        ExportResult second = service.export(diagramGroups("jdoe", "GRP-01"));

        assertThat(second.unchanged()).as(() -> String.valueOf(second.export())).isTrue();
        assertThat(harness.snapshot()).isEqualTo(before);
        assertThat(harness.log()).hasSize(1);
    }

    @Test
    void aReExportWithSwappedAndChangedConnectionsIsModified() {
        WorkspaceService service = harness.service();
        service.export(diagramGroups("jdoe", "GRP-01"));
        harness.artifacts.exports.put("GRP-01", ExportHarness.rewrite("grp-a.zip",
            "workflow/workflow.xml", xml -> ImportHarness.swapModule0002(xml).replace(
                ImportHarness.connections(false, "3/6", "4/9"), ImportHarness.connections(
                    false, "3/6", "4/10"))));

        ExportResult second = service.export(diagramGroups("jdoe", "GRP-01"));

        assertThat(second.export()).hasValueSatisfying(entry -> assertThat(entry.changes())
            .containsExactly(new PathChange(workflow("jdoe", "GRP-01", "Workflow-0001"),
                PathChange.Kind.MODIFIED)));
        assertThat(harness.snapshot().get(workflow("jdoe", "GRP-01", "Workflow-0001")))
            .contains("<ConnectionId>10</ConnectionId>");
    }

    @Test
    void aReExportWhoseCheckinCommentsGrewIsUnchanged() {
        // live acceptance (SC-001): INUBIT appends ### segments to every workflow's check-in
        // comment on each export, also before the @@@Deploying User suffix
        WorkspaceService service = harness.service();
        service.export(diagramGroups("jdoe", "GRP-01"));
        SortedMap<String, String> before = harness.snapshot();
        harness.artifacts.exports.put("GRP-01", ExportHarness.grownComments());

        ExportResult second = service.export(diagramGroups("jdoe", "GRP-01"));

        assertThat(second.unchanged()).as(() -> String.valueOf(second.export())).isTrue();
        assertThat(harness.snapshot()).isEqualTo(before);
        assertThat(harness.log()).hasSize(1);
    }

    @Test
    void personWrittenCommentSegmentsStayInTheFilesAndTheirChangesAreRecorded() throws Exception {
        // review I1 (FR-014): ### also separates segments written by a person
        WorkspaceService service = harness.service();
        service.export(diagramGroups("jdoe", "GRP-01"));
        service.export(diagramGroups("OWNERS", "GRP-02"));
        try (var files = Files.walk(root.resolve("dev"))) {
            // every fixture workflow but Workflow-0004 (comment "###") has "JD: Fixture"
            assertThat(files.filter(f -> slashed(f).contains("/workflows/")
                && f.toString().endsWith(".xml") && !f.endsWith("Workflow-0004.xml")).toList())
                .hasSize(5).allSatisfy(file ->
                    assertThat(Files.readString(file)).contains("JD: Fixture"));
        }
        harness.artifacts.exports.put("GRP-01", ExportHarness.rewrite("grp-a.zip",
            "workflow/workflow.xml", xml -> xml.replace("JD: Fixture###",
                "JD: Fixture edited###")));

        ExportResult edited = service.export(diagramGroups("jdoe", "GRP-01"));

        assertThat(edited.export()).hasValueSatisfying(entry -> assertThat(entry.changes())
            .contains(new PathChange(workflow("jdoe", "GRP-01", "Workflow-0001"),
                PathChange.Kind.MODIFIED)));
    }

    @Test
    void aChangedStylesheetIsExactlyOneModifiedPath() {
        WorkspaceService service = harness.service();
        service.export(diagramGroups("jdoe", "GRP-01"));
        harness.artifacts.exports.put("GRP-01", ExportHarness.rewrite("grp-a.zip",
            "module/module-0001.xml", xml -> xml.replace("&lt;xsl:output method=\"xml\"",
                "&lt;xsl:output method=\"text\"")));

        ExportResult second = service.export(diagramGroups("jdoe", "GRP-01"));

        assertThat(second.export()).hasValueSatisfying(entry -> assertThat(entry.changes())
            .containsExactly(new PathChange(slashed(WorkspacePath.embedded(GROUP, "jdoe",
                "XSLT Converter", "Module-0001", "xslt.stylesheet", "xsl").toRelativePath()),
                PathChange.Kind.MODIFIED)));
    }

    @Test
    void artifactsNoLongerExportedDisappearAndWarningsAreReported() {
        WorkspaceService service = harness.service();
        ExportResult first = service.export(diagramGroups("jdoe", "GRP-01"));
        assertThat(first.warnings())
            .containsExactly("Workflow Workflow-0002 is in edit mode by jdoe (CheckoutUser)");
        String module9 = slashed(WorkspacePath.moduleIndex(GROUP, "jdoe", "Assign",
            "Module-0009").toRelativePath());
        assertThat(root.resolve(module9)).isRegularFile();
        harness.artifacts.exports.put("GRP-01", ExportHarness.withoutModule0009());

        ExportResult second = service.export(diagramGroups("jdoe", "GRP-01"));

        assertThat(root.resolve(module9)).doesNotExist();
        assertThat(second.export().orElseThrow().changes())
            .contains(new PathChange(module9, PathChange.Kind.DELETED));
        assertThat(second.warnings()).contains("1 used module(s) are not part of the export"
            + " (e.g. modules of another owner) and were not written");
    }

    @Test
    void aModuleIsExportedWithItsPluginTypeLookedUp() {
        harness.artifacts.exports.put("Module-0023", ArtifactFixtures.bytes("module-one.zip"));
        harness.pluginTypes.put("Module-0023", "XSLT Converter");

        ExportResult result = harness.service().export(modules("OWNERS",
            new ModuleRef("Module-0023", Optional.empty())));

        assertThat(harness.artifacts.calls).containsExactly("listModules OWNERS",
            "module OWNERS XSLT Converter Module-0023");
        assertThat(result.export().orElseThrow().message())
            .startsWith("export dev/node1: module Module-0023 (");
        assertThat(root.resolve(WorkspacePath.module(GROUP, "OWNERS", "XSLT Converter",
            "Module-0023").toRelativePath())).isRegularFile();
    }

    @Test
    void aModuleMissingFromTheModuleListIsNotFound() {
        assertThatThrownBy(() -> harness.service().export(modules("OWNERS",
            new ModuleRef("Module-0404", Optional.empty()))))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.NOT_FOUND);
                assertThat(e.error().node()).contains(DEV);
                assertThat(e.error().message()).contains("Module-0404", "OWNERS");
            });
        assertThat(harness.artifacts.calls).containsExactly("listModules OWNERS");
    }

    @Test
    void aSecondExportIsRefusedAtOnceWhileTheWorkspaceIsLocked() {
        harness.history.init();
        try (WorkspaceLock held = WorkspaceLock.acquire(root)) {
            assertThatThrownBy(() -> harness.service().export(diagramGroups("jdoe", "GRP-01")))
                .isInstanceOfSatisfying(ToolErrorException.class, e -> assertThat(
                    e.error().code()).isEqualTo(ErrorCode.PRECONDITION_FAILED));
        }
        assertThat(harness.artifacts.calls).isEmpty();
    }

    @Test
    void aFailingExportOrAnUnreadableArchiveLeavesTheWorkspaceUnchanged() {
        WorkspaceService service = harness.service();
        service.export(diagramGroups("jdoe", "GRP-01"));
        SortedMap<String, String> before = harness.snapshot();

        assertThatThrownBy(() -> service.export(diagramGroups("jdoe", "GRP-01", "GRP-404")))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> assertThat(e.error().code())
                .isEqualTo(ErrorCode.NOT_FOUND));
        harness.artifacts.exports.put("GRP-01", "not a zip".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.export(diagramGroups("jdoe", "GRP-01")))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
                assertThat(e.error().node()).contains(DEV);
            });

        assertThat(harness.snapshot()).isEqualTo(before);
        assertThat(harness.log()).hasSize(1);
    }

    @Test
    void aFailureWhileWritingRestoresTheWorkspaceFromTheHistory() {
        harness.service().export(diagramGroups("jdoe", "GRP-01"));
        SortedMap<String, String> before = harness.snapshot();
        harness.artifacts.exports.put("GRP-01", ExportHarness.withoutModule0009());
        ArchiveCodec real = new ArchiveCodec();
        ArchiveCodecPort failing = new ArchiveCodecPort() {
            @Override
            public PreparedExport prepare(GroupId group, String owner,
                List<byte[]> archives) {
                PreparedExport prepared = real.prepare(group, owner, archives);
                return new PreparedExport() {
                    @Override
                    public int secretsReplaced() {
                        return prepared.secretsReplaced();
                    }

                    @Override
                    public List<String> warnings() {
                        return prepared.warnings();
                    }

                    @Override
                    public List<String> scope() {
                        return prepared.scope();
                    }

                    @Override
                    public java.util.SortedMap<String, byte[]> files() {
                        return prepared.files();
                    }

                    @Override
                    public java.util.Map<String, String> inEditMode() {
                        return prepared.inEditMode();
                    }

                    @Override
                    public void writeTo(Path workspace) {
                        prepared.writeTo(workspace);
                        throw new UncheckedIOException(new IOException("No space left on device"));
                    }
                };
            }

            @Override
            public PreparedExport prepareRepository(GroupId group, String owner,
                List<byte[]> archives) {
                return real.prepareRepository(group, owner, archives);
            }
        };

        assertThatThrownBy(() -> harness.service(failing).export(diagramGroups("jdoe",
            "GRP-01"))).isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.PRECONDITION_FAILED);
                assertThat(e.error().message()).contains("restored");
            });

        assertThat(harness.snapshot()).isEqualTo(before);
        assertThat(harness.log()).hasSize(1);
        assertThat(harness.history.status()).isEmpty();
    }

    @Test
    void aFailureWhileRecordingTheExportAlsoRestoresTheWorkspace() {
        // review M1: steps 4 and 5 are undone together; otherwise the next export would commit
        // the server state as "local changes"
        harness.service().export(diagramGroups("jdoe", "GRP-01"));
        SortedMap<String, String> before = harness.snapshot();
        harness.artifacts.exports.put("GRP-01", ExportHarness.withoutModule0009());
        VersionHistoryPort failingCommit = new VersionHistoryPort() {
            @Override
            public void init() {
                harness.history.init();
            }

            @Override
            public List<PathChange> status() {
                return harness.history.status();
            }

            @Override
            public Optional<HistoryEntry> commitAll(String message,
                Map<String, String> trailers, List<String> confirmed) {
                if (message.startsWith("export ")) {
                    throw new ToolErrorException(ToolError.of(ErrorCode.PRECONDITION_FAILED,
                        "git commit failed", "fake", "fake"));
                }
                return harness.history.commitAll(message, trailers, confirmed);
            }

            @Override
            public void restore(Path subtree) {
                harness.history.restore(subtree);
            }

            @Override
            public Optional<String> lastServerState(GroupId group, String path) {
                return harness.history.lastServerState(group, path);
            }

            @Override
            public Optional<byte[]> show(String commit, String path) {
                return harness.history.show(commit, path);
            }

            @Override
            public List<PathChange> changedPaths(String fromCommit, String subtree) {
                return harness.history.changedPaths(fromCommit, subtree);
            }

            @Override
            public List<LocalChange> localChanges(GroupId group, String subtree) {
                return harness.history.localChanges(group, subtree);
            }
        };
        WorkspaceService service = new WorkspaceService(root, failingCommit, new ArchiveCodec(),
            node -> harness.artifacts, node -> {
                throw new AssertionError("not used");
            }, FakeVersionDetection.pinned81());

        assertThatThrownBy(() -> service.export(diagramGroups("jdoe", "GRP-01")))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> assertThat(e.error().code())
                .isEqualTo(ErrorCode.PRECONDITION_FAILED));

        assertThat(harness.snapshot()).isEqualTo(before);
        assertThat(harness.history.status()).isEmpty();
        assertThat(harness.log()).hasSize(1);
    }

    // --- feature 009: version gate (T013) ----------------------------------------------------

    /** {@code dev/node1} is {@code AUTO} and detects INUBIT {@code raw}. */
    private void devRuns(String raw) {
        harness.versionLines.put(DEV, VersionSetting.AUTO);
        harness.detection.answer(DEV, raw);
    }

    @Test
    void onInubit91TheExportRunsWithTheUnverifiedWarningFirst() {
        devRuns("9.1.0");

        ExportResult result = harness.service().export(diagramGroups("jdoe", "GRP-01"));

        assertThat(result.export()).isPresent();
        assertThat(result.warnings()).containsExactly("INUBIT 9.1.0 on dev/node1 is not verified"
            + " for workspace export; results may be incomplete",
            "Workflow Workflow-0002 is in edit mode by jdoe (CheckoutUser)");
        assertThat(harness.detection.requests()).containsExactly(DEV);
    }

    @Test
    void onInubit81TheExportCarriesNoVersionWarning() {
        devRuns("8.1.17");

        ExportResult result = harness.service().export(diagramGroups("jdoe", "GRP-01"));

        assertThat(result.warnings())
            .containsExactly("Workflow Workflow-0002 is in edit mode by jdoe (CheckoutUser)");
        assertThat(harness.detection.requests()).containsExactly(DEV);
    }

    @Test
    void anUnknownVersionRunsTheExportWithAWarning() {
        harness.versionLines.put(DEV, VersionSetting.AUTO);
        harness.detection.fail(DEV, ErrorCode.AUTH_FAILED);

        ExportResult result = harness.service().export(diagramGroups("OWNERS", "GRP-02"));

        assertThat(result.export()).isPresent();
        assertThat(result.warnings()).first().isEqualTo("the INUBIT version of dev/node1 is"
            + " unknown (AUTH_FAILED at 2026-10-18T08:00:00Z); results are unverified");
    }

    @Test
    void aClientThatExcludesTheServerVersionRefusesTheExportBeforeAnythingHappens() {
        devRuns("9.0.7");
        harness.versions.clientProbed(DEV, new ProbedClient(ClientKey.NONE, new ClientVersion(
            InubitVersion.parse("8.1.17").orElseThrow(), InubitVersion.parse("4.0.1"),
            InubitVersion.parse("8.1.17"))));

        assertThatThrownBy(() -> harness.service().export(diagramGroups("jdoe", "GRP-01")))
            .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                assertThat(e.error().code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
                assertThat(e.error().node()).contains(DEV);
                assertThat(e.error().message()).startsWith("export_artifacts: StartCLI client"
                    + " 8.1.17 of dev/node1 supports INUBIT 4.0.1 to 8.1.17, which excludes"
                    + " INUBIT 9.0.7");
            });

        assertThat(harness.artifacts.calls).as("no StartCLI export").isEmpty();
        assertThat(harness.log()).isEmpty();
        assertThat(harness.snapshot()).isEmpty();
    }

    @Test
    void aLargeDiagramGroupIsExportedWithinOneMinute() throws IOException {
        // SC-006: 1 diagram group, 20 workflows, 100 modules; StartCLI answers at once
        harness.artifacts.exports.put("GRP-01", ExportHarness.large(20, 100));
        long start = System.nanoTime();

        ExportResult result = harness.service().export(diagramGroups("jdoe", "GRP-01"));

        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
        assertThat(elapsed).isLessThan(Duration.ofSeconds(60));
        try (var workflows = Files.list(root.resolve(workflow("jdoe", "GRP-01", "x"))
            .getParent())) {
            assertThat(workflows.count()).isEqualTo(20);
        }
        Path modules = root.resolve(WorkspacePath.moduleIndex(GROUP, "jdoe", "Assign", "x")
            .toRelativePath()).getParent().getParent().getParent();
        try (var pluginTypes = Files.list(modules)) {
            assertThat(pluginTypes.mapToLong(type -> {
                try (var names = Files.list(type)) {
                    return names.count();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }).sum()).isEqualTo(100);
        }
        assertThat(result.export()).isPresent();
    }
}
