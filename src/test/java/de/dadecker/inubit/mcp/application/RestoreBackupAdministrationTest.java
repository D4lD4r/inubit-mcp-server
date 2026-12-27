package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures;
import de.dadecker.inubit.mcp.application.BackupStore.Manifest.ObjectKind;
import de.dadecker.inubit.mcp.domain.model.AuditOutcome;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WriteOutcome;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * T081 (feature 022, research D-15): {@code restore_backup} accepts an {@code ADMINISTRATION}
 * backup of a workflow or module on a development node and sends it through the import path of
 * the other backups, with its conflict check against the state the change left. Every other
 * object kind is imported by hand from the files the refusal names.
 */
@Timeout(120)
class RestoreBackupAdministrationTest {

    @TempDir
    Path temp;

    private static ImportService.RestoreRequest restore(String node, String ref) {
        return new ImportService.RestoreRequest(node, ref, "Undo the change", Optional.empty(),
            Optional.empty());
    }

    private static WriteOutcome completed(ImportService.Response response) {
        assertThat(response).isInstanceOf(ImportService.Response.Completed.class);
        return ((ImportService.Response.Completed) response).outcome();
    }

    private static ToolError refusal(ImportHarness harness, ImportService.RestoreRequest request) {
        ToolErrorException exception = catchThrowableOfType(ToolErrorException.class,
            () -> harness.service().restore(request));
        assertThat(exception).as("expected a refusal").isNotNull();
        harness.cli.verifyComplete();
        assertThat(harness.inubit.imported).as("nothing was imported").isEmpty();
        assertThat(harness.audit("restore_backup")).last().satisfies(record ->
            assertThat(record.outcome()).isEqualTo(AuditOutcome.REFUSED));
        return exception.error();
    }

    /** The {@code ADMINISTRATION} backup of `name`, as {@link AdministrationBackups} stores it. */
    private static BackupStore.Manifest backup(ImportHarness harness, NodeId node,
        ObjectKind kind, String name, byte[] export) {
        return harness.backups.write(BackupStore.Manifest.administration(
            UUID.randomUUID().toString(), new BackupStore.AdministrationScope(node, kind, name),
            "jdoe", harness.clock.instant()), List.of(export));
    }

    /** Records the state the change left of the artifact `key`, as the changing call does. */
    private static void recordStateLeft(ImportHarness harness, BackupStore.Manifest backup,
        String key, byte[] exportAfterTheChange) {
        SortedMap<String, byte[]> files = new TreeMap<>(new ArchiveCodec()
            .prepare(ImportHarness.DEV.group(), "jdoe", List.of(exportAfterTheChange)).files());
        files.keySet().removeIf(path -> !path.equals(key) && !path.startsWith(key + "/"));
        assertThat(files).isNotEmpty();
        harness.backups.update(backup.with("EXECUTED",
            Map.of(backup.scope(), ConflictDetector.fingerprint(files))));
    }

    @Test
    void theWorkflowOfAnAdministrationBackupIsRestored() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        BackupStore.Manifest backup = backup(harness, ImportHarness.DEV, ObjectKind.WORKFLOW,
            "Workflow-0001",
            AdministrationBackupsTest.withHistory(harness.inubit.exportWorkflowGroup()));
        harness.inubit.changeWorkflows(xml -> xml.replace("xPos=\"120\"", "xPos=\"999\""));
        recordStateLeft(harness, backup,
            ConflictDetector.key(harness.workflow("Workflow-0001")),
            harness.inubit.exportWorkflowGroup());
        harness.exportGroup().importRestored().exportGroup();

        WriteOutcome outcome = completed(harness.service()
            .restore(restore("dev/node1", backup.auditId())));

        harness.cli.verifyComplete();
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.modified()).containsExactly("Workflow-0001");
        String server = harness.inubit.workflowXml();
        int second = server.indexOf("<WorkflowName>Workflow-0002</WorkflowName>");
        assertThat(server.substring(0, second)).doesNotContain("xPos=\"999\"");
        assertThat(server.substring(second)).as("the rest of the diagram group stays")
            .contains("xPos=\"999\"");
        String sent = new String(ArtifactFixtures.entries(harness.inubit.imported.get(0))
            .get("workflow/workflow.xml"), StandardCharsets.UTF_8);
        assertThat(sent).contains("<WorkflowName>Workflow-0001</WorkflowName>")
            .doesNotContain("Workflow-0002");
        assertThat(harness.backups.find(outcome.auditId().toString())).isPresent();
    }

    @Test
    void theModuleOfAnAdministrationBackupIsRestored() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        String directory = harness.moduleDirectory("Module-0003");
        String pluginType = directory.split("/")[3];
        BackupStore.Manifest backup = backup(harness, ImportHarness.DEV, ObjectKind.MODULE,
            "Module-0003", harness.inubit.exportModule(pluginType, "Module-0003"));
        harness.inubit.changeModule("Module-0003", xml -> xml.replace("</Properties>",
            "<Property name=\"x.added\">1</Property></Properties>"));
        recordStateLeft(harness, backup, directory,
            harness.inubit.exportModule(pluginType, "Module-0003"));
        harness.exportModule(pluginType, "Module-0003")
            .importApplied("--importModule --importUser 'jdoe' --returnProtocol")
            .exportModule(pluginType, "Module-0003");

        WriteOutcome outcome = completed(harness.service()
            .restore(restore("dev/node1", backup.auditId())));

        harness.cli.verifyComplete();
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.modified()).containsExactly("Module-0003");
        assertThat(new String(ArtifactFixtures.entries(harness.inubit.imported.get(0))
            .get("module/module-0003.xml"), StandardCharsets.UTF_8)).doesNotContain("x.added");
    }

    @Test
    void anAdministrationBackupWithoutTheStateTheChangeLeftIsRefused() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        BackupStore.Manifest backup = backup(harness, ImportHarness.DEV, ObjectKind.WORKFLOW,
            "Workflow-0001", harness.inubit.exportWorkflowGroup());
        harness.exportGroup();

        ToolError error = refusal(harness, restore("dev/node1", backup.auditId()));

        assertThat(error.code()).isEqualTo(ErrorCode.PRECONDITION_FAILED);
        assertThat(error.message()).contains("not recorded", "Workflow-0001");
    }

    @Test
    void anAdministrationBackupThatDoesNotHoldItsObjectIsRefused() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        List<BackupStore.Manifest> incomplete = List.of(
            backup(harness, ImportHarness.DEV, ObjectKind.WORKFLOW, "Workflow-9999",
                harness.inubit.exportWorkflowGroup()),
            backup(harness, ImportHarness.DEV, ObjectKind.MODULE, "Module-9999",
                harness.inubit.exportWorkflowGroup()));

        for (BackupStore.Manifest backup : incomplete) {
            ToolError error = refusal(harness, restore("dev/node1", backup.auditId()));

            assertThat(error.code()).isEqualTo(ErrorCode.PRECONDITION_FAILED);
            assertThat(error.message()).contains("nothing was sent", backup.scope());
        }
        assertThat(harness.cli.launches()).isEmpty();
    }

    @Test
    void aWorkflowThatIsNoLongerOnTheNodeIsNotRestored() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        BackupStore.Manifest backup = backup(harness, ImportHarness.DEV, ObjectKind.WORKFLOW,
            "Workflow-0001", harness.inubit.exportWorkflowGroup());
        recordStateLeft(harness, backup,
            ConflictDetector.key(harness.workflow("Workflow-0001")),
            harness.inubit.exportWorkflowGroup());
        harness.inubit.changeWorkflows(xml -> xml.replace(
            "<WorkflowName>Workflow-0001</WorkflowName>",
            "<WorkflowName>Workflow-0001-renamed</WorkflowName>"));
        harness.exportGroup();

        ToolError error = refusal(harness, restore("dev/node1", backup.auditId()));

        assertThat(error.code()).isEqualTo(ErrorCode.CONFLICT);
        assertThat(error.message()).contains("Workflow-0001");
    }

    @Test
    void aModuleThatIsNoLongerOnTheNodeIsNotRestored() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        String directory = harness.moduleDirectory("Module-0003");
        String pluginType = directory.split("/")[3];
        // the fake server cannot lose a module: the backup holds one it never had
        byte[] export = renamed(harness.inubit.exportModule(pluginType, "Module-0003"),
            "Module-0003", "Module-0099");
        BackupStore.Manifest backup = backup(harness, ImportHarness.DEV, ObjectKind.MODULE,
            "Module-0099", export);
        recordStateLeft(harness, backup, directory.replace("Module-0003", "Module-0099"),
            export);
        harness.exportModule(pluginType, "Module-0099");

        ToolError error = refusal(harness, restore("dev/node1", backup.auditId()));

        assertThat(error.code()).isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(error.message()).contains("Module-0099");
    }

    private static byte[] renamed(byte[] export, String module, String newName) {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        ArtifactFixtures.entries(export).forEach((name, content) -> entries.put(
            name.replace(module.toLowerCase(Locale.ROOT), newName.toLowerCase(Locale.ROOT)),
            new String(content, StandardCharsets.UTF_8).replace(module, newName)
                .getBytes(StandardCharsets.UTF_8)));
        return ArtifactFixtures.zip(entries);
    }

    @Test
    void otherObjectKindsAreRefusedWithThePathsForAManualImport() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);

        for (ObjectKind kind : List.of(ObjectKind.METADATA, ObjectKind.REPOSITORY)) {
            BackupStore.Manifest backup = backup(harness, ImportHarness.DEV, kind, "name",
                "PK-fake-zip".getBytes(StandardCharsets.UTF_8));

            ToolError error = refusal(harness, restore("dev/node1", backup.auditId()));

            assertThat(error.code()).as(kind.name()).isEqualTo(ErrorCode.PRECONDITION_FAILED);
            assertThat(error.message()).contains("nothing was sent");
            assertThat(error.nextStep()).contains(harness.backups.root()
                .resolve(backup.zips().get(0)).toString());
        }
        assertThat(harness.cli.launches()).isEmpty();
    }

    @Test
    void anAdministrationBackupIsNotRestoredOnANodeThatIsNoDevelopmentStage()
        throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        BackupStore.Manifest backup = backup(harness, ImportHarness.TEST, ObjectKind.WORKFLOW,
            "Workflow-0001", harness.inubit.exportWorkflowGroup());

        ToolError error = refusal(harness, restore("test/node1", backup.auditId()));

        assertThat(error.code()).isEqualTo(ErrorCode.NOT_DEVELOPMENT);
        assertThat(harness.cli.launches()).isEmpty();
    }
}
