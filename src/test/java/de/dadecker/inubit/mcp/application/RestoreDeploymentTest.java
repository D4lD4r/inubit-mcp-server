package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.domain.model.AuditOutcome;
import de.dadecker.inubit.mcp.domain.model.ArtifactClass;
import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.ClientKey;
import de.dadecker.inubit.mcp.domain.model.ClientVersion;
import de.dadecker.inubit.mcp.domain.model.DeploymentPreview;
import de.dadecker.inubit.mcp.domain.model.DeploymentResult;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.NodePlan;
import de.dadecker.inubit.mcp.domain.model.ProbedClient;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.WriteOutcome;
import de.dadecker.inubit.mcp.domain.model.WritePreview;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/**
 * T026 (feature 005, US3, FR-019, research D-13): {@code restore_backup} of a deployment backup
 * on a node of a target group — admitted although the node is no development stage, always with
 * a preview and a server code; it re-imports the workflows, modules and repository files the
 * deployment changed on that node (from the backup, with the node's current secrets), verifies
 * them, and lists what the deployment created (nothing is deleted). Feature 009 (T011): the
 * version gate admits it as a {@code DEPLOYMENT} write on the node.
 */
class RestoreDeploymentTest extends DeployExecution {

    private static final String SOURCE_MODULE = "XSLT Converter";
    private static final String WORKFLOW_INACTIVE = "--importWorkflow --importWorkflowInactive"
        + " --importUser 'jdoe' --returnProtocol";
    private static final String WORKFLOW = "--importWorkflow --importUser 'jdoe'"
        + " --returnProtocol";
    private static final String OLD_XSL = DeployHarness.RELEASE_XSL_V1.replace("'v1'", "'v0'");

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private Level previousLevel;

    @BeforeEach
    void captureLog() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        logs.setContext(context);
        logs.start();
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(logs);
        Logger ours = context.getLogger("de.dadecker");
        previousLevel = ours.getLevel();
        ours.setLevel(Level.TRACE);
    }

    @AfterEach
    void releaseLog() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(logs);
        logs.stop();
        context.getLogger("de.dadecker").setLevel(previousLevel);
    }

    /** The connection ids of the workflows of {@code GRP-01} on {@code node}, in order. */
    private List<String> connections(NodeId node) {
        String xml = harness.servers.get(node).exportWorkflowGroup("GRP-01").map(zip ->
            ArtifactFixtures.entries(zip).values().stream().map(bytes -> new String(bytes,
                StandardCharsets.UTF_8)).reduce("", String::concat)).orElseThrow();
        return Pattern.compile("<ConnectionId>\\d+<").matcher(xml).results()
            .map(MatchResult::group).toList();
    }

    private String module(NodeId node) {
        return new String(ArtifactFixtures.entries(harness.servers.get(node).exportModule(
            SOURCE_MODULE, "Module-0005").orElseThrow()).get("module/module-0005.xml"),
            StandardCharsets.UTF_8);
    }

    /**
     * Deploys a release that changes Workflow-0001 and Module-0005 and — with
     * {@code changedFile} — the repository file the targets hold in an older version (else it
     * is new there).
     */
    private DeploymentResult deploy(boolean changedFile) {
        if (changedFile) {
            DeployHarness.TARGETS.forEach(node -> harness.servers.get(node)
                .putRepositoryFile(DeployHarness.RELEASE_XSL, OLD_XSL));
        }
        Consumer<FakeServer> change = server -> server.publishWorkflow("Workflow-0001", xml ->
            xml.replace("<ConnectionId>5</ConnectionId>", "<ConnectionId>7</ConnectionId>"));
        source(change, true);
        DeployHarness.TARGETS.forEach(this::nodeExports);
        DeploymentPreview preview = harness.deployService(List.of()).deploy(request(
            Optional.empty())).preview().orElseThrow();
        executeStart();
        DeployHarness.TARGETS.forEach(node -> {
            nodeExports(node);
            harness.importRepositoryApplied(node).importApplied(node, MODULE_IMPORT)
                .importApplied(node, WORKFLOW_INACTIVE);
            nodeExports(node);
            harness.tagVerified(node, "GRP-01", TAG);
        });
        DeploymentResult result = execute(preview);
        assertThat(result.outcome()).isEqualTo(DeploymentResult.Outcome.EXECUTED);
        return result;
    }

    private static ImportService.RestoreRequest restore(String backupRef,
        Optional<String> code) {
        return new ImportService.RestoreRequest("int/node1", backupRef, "Undo " + TAG, code,
            Optional.of("client/1.0"));
    }

    private List<AuditRecord> restoreAudit() {
        return harness.audit.stream().filter(r -> r.capability().equals("restore_backup"))
            .toList();
    }

    @Test
    void aDeploymentIsRestoredOnItsNodeAfterAPreviewWithAServerCode() {
        harness(false);
        List<String> before = connections(DeployHarness.INT1);
        String moduleBefore = module(DeployHarness.INT1);
        DeploymentResult deployed = deploy(true);
        String backupRef = deployed.nodes().get(0).backupRef().orElseThrow();
        assertThat(connections(DeployHarness.INT1)).contains("<ConnectionId>7<");
        long imports = harness.launches().stream().filter(line -> line.startsWith(
            "int/node1 import")).count();
        nodeExports(DeployHarness.INT1); // the restore plan of the preview

        ImportService.Response first = harness.importService().restore(restore(backupRef,
            Optional.empty()));

        assertThat(first).isInstanceOf(ImportService.Response.WriteChallenge.class);
        WritePreview preview = ((ImportService.Response.WriteChallenge) first).preview();
        assertThat(preview.node()).isEqualTo(DeployHarness.INT1);
        assertThat(preview.modify()).containsExactlyInAnyOrder("Workflow-0001", "Module-0005",
            DeployHarness.RELEASE_XSL);
        assertThat(harness.launches()).filteredOn(line -> line.startsWith("int/node1 import"))
            .hasSize((int) imports); // the preview sent nothing
        nodeExports(DeployHarness.INT1); // the plan again
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importApplied(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        nodeExports(DeployHarness.INT1); // verification

        ImportService.Response second = harness.importService().restore(restore(backupRef,
            Optional.of(preview.confirmationCode())));

        WriteOutcome outcome = ((ImportService.Response.Completed) second).outcome();
        assertThat(outcome.outcome()).as(outcome.toString())
            .isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.modified()).containsExactlyInAnyOrder("Workflow-0001",
            "Module-0005", DeployHarness.RELEASE_XSL);
        assertThat(outcome.backupRef()).isPresent().get().isNotEqualTo(backupRef);
        assertThat(connections(DeployHarness.INT1)).isEqualTo(before);
        assertThat(harness.servers.get(DeployHarness.INT1).active("Workflow-0001"))
            .contains(false);
        assertThat(harness.servers.get(DeployHarness.INT1).repositoryContent(
            DeployHarness.RELEASE_XSL)).contains(OLD_XSL);
        assertThat(module(DeployHarness.INT1)).doesNotContain("inubitrepository:");
        assertThat(moduleBefore).doesNotContain("inubitrepository:");
        assertThat(connections(DeployHarness.INT2)).contains("<ConnectionId>7<");
        assertThat(restoreAudit()).extracting(AuditRecord::step, AuditRecord::outcome)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple(AuditRecord.Step.PREVIEW,
                    AuditOutcome.CHALLENGE_ISSUED),
                org.assertj.core.groups.Tuple.tuple(AuditRecord.Step.EXECUTE,
                    AuditOutcome.PENDING),
                org.assertj.core.groups.Tuple.tuple(AuditRecord.Step.EXECUTE,
                    AuditOutcome.EXECUTED));
        assertThat(restoreAudit()).allMatch(r -> r.node().equals("int/node1"));
        assertThat(harness.backups.find(outcome.backupRef().get())).get().satisfies(own ->
            assertThat(own.outcome()).isEqualTo("EXECUTED"));
        harness.verifyComplete();
    }

    @Test
    void aRestoreReImportWithoutProtocolIsKeptAndTheOtherReImportIsStillSent()
        throws IOException {
        // feature 028, US5 sc. 3: the module re-import (second call, after the repository file)
        // printed no protocol; the workflow re-import follows
        harness(false);
        String backupRef = deploy(true).nodes().get(0).backupRef().orElseThrow();
        nodeExports(DeployHarness.INT1);
        WritePreview preview = ((ImportService.Response.WriteChallenge) harness.importService()
            .restore(restore(backupRef, Optional.empty()))).preview();
        nodeExports(DeployHarness.INT1);
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        nodeExports(DeployHarness.INT1);

        WriteOutcome outcome = ((ImportService.Response.Completed) harness.importService()
            .restore(restore(backupRef, Optional.of(preview.confirmationCode())))).outcome();

        assertThat(outcome.outcome()).as(outcome.toString())
            .isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.modified()).containsExactlyInAnyOrder("Workflow-0001", "Module-0005",
            DeployHarness.RELEASE_XSL);
        String file = ".reports/cli-output-" + outcome.auditId() + "-int-node1-restore2.txt";
        assertThat(outcome.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly("The restore re-import 2 (modules) printed no readable StartCLI"
                + " protocol (StartCLI printed no import protocol); the restore was decided by"
                + " re-export; raw output in " + file);
        assertThat(harness.root.resolve(file)).exists();
        assertThat(reportTexts()).anyMatch(text -> text.contains("Restore of int/node1")
            && text.contains("re-imported without protocol: modules, raw output: " + file));
        List<String> logged = logs.list.stream().filter(event -> event.getFormattedMessage()
            .contains("no readable import protocol")).peek(event -> assertThat(event.getLevel())
                .isEqualTo(Level.WARN)).map(ILoggingEvent::getFormattedMessage).toList();
        assertThat(logged).containsExactly("StartCLI printed no readable import protocol on"
            + " int/node1 (StartCLI printed no import protocol); raw output in " + file);
        FakeProcessLauncher.fixtureText("import_no_protocol.stdout").lines()
            .filter(line -> !line.isBlank()).forEach(line -> assertThat(logs.list)
                .noneMatch(event -> event.getFormattedMessage().contains(line)));
        harness.verifyComplete();
    }

    private List<String> reportTexts() throws IOException {
        try (Stream<Path> files = Files.walk(harness.root.resolve(".reports"))) {
            List<String> texts = new ArrayList<>();
            for (Path path : files.filter(Files::isRegularFile).toList()) {
                texts.add(Files.readString(path));
            }
            return texts;
        }
    }

    /**
     * The confirmed restore of the deployment backup whose module re-import (the second call)
     * printed no protocol; with {@code moduleBack} false the module does not come back.
     */
    private WriteOutcome restoreWithModuleImportWithoutProtocol(boolean moduleBack) {
        String backupRef = deploy(true).nodes().get(0).backupRef().orElseThrow();
        nodeExports(DeployHarness.INT1);
        WritePreview preview = ((ImportService.Response.WriteChallenge) harness.importService()
            .restore(restore(backupRef, Optional.empty()))).preview();
        nodeExports(DeployHarness.INT1);
        harness.importRepositoryApplied(DeployHarness.INT1);
        if (!moduleBack) {
            harness.cli.get(DeployHarness.INT1).then(spec -> harness.servers.get(
                DeployHarness.INT1).tamperNextImport = new String[] {"xslt_mode",
                    "xslt_mode_X"});
        }
        harness.importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        nodeExports(DeployHarness.INT1);
        return ((ImportService.Response.Completed) harness.importService()
            .restore(restore(backupRef, Optional.of(preview.confirmationCode())))).outcome();
    }

    private static String restoreWarning(String file) {
        return "The restore re-import 2 (modules) printed no readable StartCLI protocol"
            + " (StartCLI printed no import protocol); the restore was decided by re-export;"
            + " raw output in " + file;
    }

    @Test
    void theWarningOfARestoreReImportWithoutProtocolIsInItsManifestAndItsFinalAuditRecord() {
        // feature 028, US5 (research D-7, m4)
        harness(false);

        WriteOutcome outcome = restoreWithModuleImportWithoutProtocol(true);

        String warning = restoreWarning(".reports/cli-output-" + outcome.auditId()
            + "-int-node1-restore2.txt");
        assertThat(outcome.outcome()).as(outcome.toString())
            .isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(harness.backups.find(outcome.backupRef().orElseThrow()).orElseThrow()
            .warnings()).containsExactly(warning);
        assertThat(restoreAudit()).last().satisfies(record -> {
            assertThat(record.outcome()).isEqualTo(AuditOutcome.EXECUTED);
            assertThat(record.details()).containsExactly(
                Map.entry("protocolWarning.1", warning));
        });
        harness.verifyComplete();
    }

    @Test
    void aRestoreReImportWhoseRawOutputCannotBeKeptIsStillDecidedByReExport()
        throws IOException {
        // feature 028, FR-010 (m8): the restore through ImportService.restoreDeployment
        harness(false);
        harness.rawOutputCannotBeKept();
        String backupRef = deploy(true).nodes().get(0).backupRef().orElseThrow();
        nodeExports(DeployHarness.INT1);
        WritePreview preview = ((ImportService.Response.WriteChallenge) harness.importService()
            .restore(restore(backupRef, Optional.empty()))).preview();
        nodeExports(DeployHarness.INT1);
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        nodeExports(DeployHarness.INT1);

        WriteOutcome outcome = ((ImportService.Response.Completed) harness.importService()
            .restore(restore(backupRef, Optional.of(preview.confirmationCode())))).outcome();

        String head = "The raw StartCLI output of restore re-import 2 (modules) on int/node1"
            + " could not be kept: ";
        List<ILoggingEvent> lines = logs.list.stream().filter(event -> event.getFormattedMessage()
            .contains("no readable import protocol") || event.getFormattedMessage()
            .contains("could not be kept")).toList();
        assertThat(lines).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).startsWith(head);
        });
        String why = lines.getFirst().getFormattedMessage().substring(head.length());
        assertThat(why).isNotBlank();
        FakeProcessLauncher.fixtureText("import_no_protocol.stdout").lines()
            .filter(line -> !line.isBlank()).forEach(line -> assertThat(logs.list)
                .noneMatch(event -> event.getFormattedMessage().contains(line)));
        String warning = "The restore re-import 2 (modules) printed no readable StartCLI"
            + " protocol (StartCLI printed no import protocol); the restore was decided by"
            + " re-export; the raw StartCLI output could not be kept (" + why + ")";
        assertThat(outcome.outcome()).as(outcome.toString())
            .isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(warning);
        assertThat(harness.backups.find(outcome.backupRef().orElseThrow()).orElseThrow()
            .warnings()).containsExactly(warning);
        assertThat(restoreAudit()).last().satisfies(record -> assertThat(record.details())
            .containsExactly(Map.entry("protocolWarning.1", warning)));
        harness.verifyComplete();
    }

    @Test
    void anIncompleteRestoreKeepsItsOwnWarningOutOfTheManifestAndTheProtocolWarnings() {
        harness(false);

        WriteOutcome outcome = restoreWithModuleImportWithoutProtocol(false);

        String warning = restoreWarning(".reports/cli-output-" + outcome.auditId()
            + "-int-node1-restore2.txt");
        assertThat(outcome.outcome()).as(outcome.toString())
            .isEqualTo(WriteOutcome.Outcome.FAILED);
        assertThat(outcome.warnings()).anyMatch(w -> w.contains("The restore of int/node1 is"
            + " incomplete"));
        assertThat(harness.backups.find(outcome.backupRef().orElseThrow()).orElseThrow()
            .warnings()).containsExactly(warning);
        assertThat(restoreAudit()).last().satisfies(record -> {
            assertThat(record.outcome()).isEqualTo(AuditOutcome.FAILED);
            assertThat(record.details()).containsExactly(
                Map.entry("protocolWarning.1", warning));
        });
        harness.verifyComplete();
    }

    @Test
    void theRestoreOfADeploymentIsHandedOffWithTheDeploymentPermitOfItsNode() {
        // feature 017 (T045, FR-018, research D-24): restore_backup of a deployment backup
        harness(false);
        String backupRef = deploy(true).nodes().get(0).backupRef().orElseThrow();
        int deployed = harness.writeLock.permits().size();
        nodeExports(DeployHarness.INT1);
        WritePreview preview = ((ImportService.Response.WriteChallenge) harness.importService()
            .restore(restore(backupRef, Optional.empty()))).preview();
        nodeExports(DeployHarness.INT1);
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importApplied(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        nodeExports(DeployHarness.INT1);

        harness.importService().restore(restore(backupRef,
            Optional.of(preview.confirmationCode())));

        assertThat(harness.writeLock.permits().subList(deployed,
            harness.writeLock.permits().size())).hasSize(3).allSatisfy(permit -> {
                assertThat(permit.node()).isEqualTo(DeployHarness.INT1);
                assertThat(permit.capability()).isEqualTo(Capability.DEPLOYMENT);
            });
        harness.verifyComplete();
    }

    @Test
    void aDeploymentBackupRestoresItsRepositoryFileWithoutTheDevelopmentRepositorySwitch() {
        // feature 008 (FR-018, research D-9): int/node1 is no development stage and its
        // development.repository is READ_ONLY (importService()); the switch and the
        // repository.<n> audit inputs of a development restore do not apply
        harness(false);
        DeploymentResult deployed = deploy(true);
        String backupRef = deployed.nodes().get(0).backupRef().orElseThrow();
        nodeExports(DeployHarness.INT1);
        WritePreview preview = ((ImportService.Response.WriteChallenge) harness.importService()
            .restore(restore(backupRef, Optional.empty()))).preview();
        assertThat(preview.modify()).contains(DeployHarness.RELEASE_XSL);
        nodeExports(DeployHarness.INT1);
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importApplied(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        nodeExports(DeployHarness.INT1);

        WriteOutcome outcome = ((ImportService.Response.Completed) harness.importService()
            .restore(restore(backupRef, Optional.of(preview.confirmationCode())))).outcome();

        assertThat(outcome.outcome()).as(outcome.toString())
            .isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.modified()).contains(DeployHarness.RELEASE_XSL);
        assertThat(harness.servers.get(DeployHarness.INT1).repositoryContent(
            DeployHarness.RELEASE_XSL)).contains(OLD_XSL);
        assertThat(restoreAudit()).extracting(AuditRecord::outcome).containsExactly(
            AuditOutcome.CHALLENGE_ISSUED, AuditOutcome.PENDING, AuditOutcome.EXECUTED);
        assertThat(restoreAudit()).allSatisfy(record -> assertThat(record.inputs().keySet())
            .noneMatch(key -> key.startsWith("repository.")));
        harness.verifyComplete();
    }

    @Test
    void whatTheDeploymentCreatedStaysAndIsListed() {
        harness(false);
        DeploymentResult deployed = deploy(false);
        String backupRef = deployed.nodes().get(0).backupRef().orElseThrow();
        // the backup has no repository file: the new one is not read
        harness.exportGroup(DeployHarness.INT1);
        WritePreview preview = ((ImportService.Response.WriteChallenge) harness.importService()
            .restore(restore(backupRef, Optional.empty()))).preview();
        assertThat(preview.notes()).anyMatch(note -> note.contains(DeployHarness.RELEASE_XSL));
        harness.exportGroup(DeployHarness.INT1);
        harness.importApplied(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        harness.exportGroup(DeployHarness.INT1);

        WriteOutcome outcome = ((ImportService.Response.Completed) harness.importService()
            .restore(restore(backupRef, Optional.of(preview.confirmationCode())))).outcome();

        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.modified()).containsExactlyInAnyOrder("Workflow-0001",
            "Module-0005");
        assertThat(outcome.createdNotRemoved()).containsExactly(DeployHarness.RELEASE_XSL);
        assertThat(harness.servers.get(DeployHarness.INT1).repositoryContent(
            DeployHarness.RELEASE_XSL)).contains(DeployHarness.RELEASE_XSL_V1);
        harness.verifyComplete();
    }

    @Test
    void aNodeChangedSinceTheDeploymentIsAConflictAndNothingIsSent() {
        harness(false);
        DeploymentResult deployed = deploy(false);
        harness.servers.get(DeployHarness.INT1).publishModule("Module-0005", text ->
            text.replace("xslt_mode", "xslt_mode_colleague"));
        harness.exportGroup(DeployHarness.INT1);

        ToolErrorException e = org.assertj.core.api.Assertions.catchThrowableOfType(
            ToolErrorException.class, () -> harness.importService().restore(restore(
                deployed.nodes().get(0).backupRef().orElseThrow(), Optional.empty())));

        assertThat(e).isNotNull();
        assertThat(e.error().code()).isEqualTo(ErrorCode.CONFLICT);
        assertThat(e.error().message()).contains("Module-0005");
        assertThat(restoreAudit()).singleElement().satisfies(record ->
            assertThat(record.outcome()).isEqualTo(AuditOutcome.REFUSED));
        assertThat(harness.launches()).filteredOn(line -> line.startsWith("int/node1 import"))
            .hasSize(3); // the deployment's only
        harness.verifyComplete();
    }

    @Test
    void aTargetNodeIsNotAdmittedForAnythingButADeploymentBackupOfItsOwn() {
        harness(false);
        DeploymentResult deployed = deploy(false);

        ToolErrorException unknown = org.assertj.core.api.Assertions.catchThrowableOfType(
            ToolErrorException.class, () -> harness.importService().restore(restore(
                UUID.randomUUID().toString(), Optional.empty())));
        ToolErrorException foreign = org.assertj.core.api.Assertions.catchThrowableOfType(
            ToolErrorException.class, () -> harness.importService().restore(restore(
                deployed.nodes().get(1).backupRef().orElseThrow(), Optional.empty())));

        assertThat(unknown.error().code()).isEqualTo(ErrorCode.NOT_DEVELOPMENT);
        assertThat(foreign.error().code()).isEqualTo(ErrorCode.NOT_DEVELOPMENT);
        harness.verifyComplete();
    }

    @Test
    void aDeploymentBackupOnADevelopmentNodeIsStillPreviewedWithTheDeployTtl() {
        // final review n1: CLIENT confirmation and a 5-minute TTL do not apply
        harness(false);
        DeploymentResult deployed = deploy(false);
        harness.exportGroup(DeployHarness.INT1);

        ImportService.Response first = harness.importService(true).restore(restore(
            deployed.nodes().get(0).backupRef().orElseThrow(), Optional.empty()));

        assertThat(first).isInstanceOf(ImportService.Response.WriteChallenge.class);
        assertThat(((ImportService.Response.WriteChallenge) first).preview().expiresAt())
            .isEqualTo(harness.clock.instant().plus(java.time.Duration.ofMinutes(30)));
        harness.verifyComplete();
    }

    @Test
    void aRestoreAdmittedAsDeploymentRestoreHasTheDeployTtl() {
        harness(false);
        DeploymentResult deployed = deploy(false);
        harness.exportGroup(DeployHarness.INT1);

        ImportService.Response first = harness.importService().restore(restore(
            deployed.nodes().get(0).backupRef().orElseThrow(), Optional.empty()));

        assertThat(((ImportService.Response.WriteChallenge) first).preview().expiresAt())
            .isEqualTo(harness.clock.instant().plus(java.time.Duration.ofMinutes(30)));
        harness.verifyComplete();
    }

    @Test
    void theNextPreviewDoesNotReportThisServersOwnRestoreAsOutsideTheChain() {
        // final review m2: the ledger records the restored state
        harness(false);
        DeploymentResult deployed = deploy(false);
        String backupRef = deployed.nodes().get(0).backupRef().orElseThrow();
        harness.exportGroup(DeployHarness.INT1);
        WritePreview preview = ((ImportService.Response.WriteChallenge) harness.importService()
            .restore(restore(backupRef, Optional.empty()))).preview();
        harness.exportGroup(DeployHarness.INT1);
        harness.importApplied(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        harness.exportGroup(DeployHarness.INT1);
        WriteOutcome restored = ((ImportService.Response.Completed) harness.importService()
            .restore(restore(backupRef, Optional.of(preview.confirmationCode())))).outcome();
        assertThat(restored.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        source(server -> { }, false);
        DeployHarness.TARGETS.forEach(this::nodeExports);

        DeploymentPreview again = harness.deployService(List.of()).deploy(request(
            Optional.empty())).preview().orElseThrow();

        assertThat(again.plans().get(0).node()).isEqualTo(DeployHarness.INT1);
        assertThat(again.plans().get(0).counts())
            .containsEntry(ArtifactClass.CHANGED, 2);
        assertThat(again.plans().get(0).warnings()).noneMatch(warning -> warning.kind()
            == NodePlan.WarningKind.OUTSIDE_CHAIN);
        assertThat(harness.ledger.entries(DeployHarness.INT1).get(
            "module:XSLT Converter/Module-0005").auditId())
            .isEqualTo(restored.auditId().toString());
        harness.verifyComplete();
    }

    // --- feature 009, T011: the version gate (DEPLOYMENT, WRITE, StartCLI and REST) ----------

    @Test
    void aTargetNodeOnInubit91IsRefusedAfterOnlyTheDetection() {
        harness(false);
        String backupRef = deploy(false).nodes().get(0).backupRef().orElseThrow();
        harness.versionLines.put(DeployHarness.INT1, VersionSetting.AUTO);
        harness.detection.answer(DeployHarness.INT1, "9.1.0");
        int launches = harness.launches().size();
        int restCalls = harness.restCalls.size();

        ToolErrorException e = org.assertj.core.api.Assertions.catchThrowableOfType(
            ToolErrorException.class, () -> harness.importService().restore(restore(backupRef,
                Optional.empty())));

        assertThat(e).isNotNull();
        ToolError error = e.error();
        assertThat(error.code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
        assertThat(error.node()).contains(DeployHarness.INT1);
        assertThat(error.message()).startsWith("restore_backup: ").contains("deployment")
            .contains("INUBIT 9.1.0 on int/node1").contains("nothing was sent");
        assertThat(restoreAudit()).singleElement().satisfies(record ->
            assertThat(record.outcome()).isEqualTo(AuditOutcome.REFUSED));
        assertThat(harness.detection.requests()).containsExactly(DeployHarness.INT1);
        assertThat(harness.launches()).hasSize(launches);
        assertThat(harness.restCalls).hasSize(restCalls);
        harness.verifyComplete();
    }

    @Test
    void aDeploymentRestoreWithAClientPatchMismatchRunsWithTheWarning() {
        harness(false);
        String backupRef = deploy(false).nodes().get(0).backupRef().orElseThrow();
        harness.versionLines.put(DeployHarness.INT1, VersionSetting.AUTO);
        harness.detection.answer(DeployHarness.INT1, "8.1.18");
        harness.versions.clientProbed(DeployHarness.INT1, new ProbedClient(ClientKey.NONE,
            new ClientVersion(version("8.1.17"),
            Optional.of(version("4.0.1")), Optional.of(version("8.1.17")))));
        harness.exportGroup(DeployHarness.INT1);
        WritePreview preview = ((ImportService.Response.WriteChallenge) harness.importService()
            .restore(restore(backupRef, Optional.empty()))).preview();
        harness.exportGroup(DeployHarness.INT1);
        harness.importApplied(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW);
        harness.exportGroup(DeployHarness.INT1);

        WriteOutcome outcome = ((ImportService.Response.Completed) harness.importService()
            .restore(restore(backupRef, Optional.of(preview.confirmationCode())))).outcome();

        assertThat(outcome.outcome()).as(outcome.toString())
            .isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.warnings()).contains("StartCLI client 8.1.17 on int/node1"
            + " differs from INUBIT 8.1.18 (mismatch);"
            + " StartCLI-backed tools still run, but their results may be unreliable");
        assertThat(harness.detection.requests()).containsOnly(DeployHarness.INT1);
        harness.verifyComplete();
    }

    private static InubitVersion version(String raw) {
        return InubitVersion.parse(raw).orElseThrow();
    }

    // --- feature 007: states recorded by 0.5.0 (FR-009, contract P-5) -----------------------

    private static final String WORKFLOW_KEY = "workflow:GRP-01/Workflow-0001";

    /**
     * Replaces the recorded state of Workflow-0001 in the backup {@code backupRef} with the
     * fingerprint 0.5.0 computed: over the legacy canonical form, connections in file order.
     */
    private void recordLegacyWorkflowState(String backupRef) {
        BackupStore.Manifest manifest = harness.backups.find(backupRef).orElseThrow();
        String legacy = harness.workflowState(DeployHarness.INT1, "Workflow-0001", true);
        // Module-0002 lists 4/9 before 3/6: the legacy value is not today's
        assertThat(manifest.intendedState().get(WORKFLOW_KEY)).isEqualTo(harness.workflowState(
            DeployHarness.INT1, "Workflow-0001", false)).isNotEqualTo(legacy);
        Map<String, String> states = new TreeMap<>(
            manifest.intendedState());
        states.put(WORKFLOW_KEY, legacy);
        harness.backups.update(manifest.with(manifest.outcome(), states));
    }

    @Test
    void aDeploymentBackupRecordedBeforeTheUpgradeIsStillRestorable() {
        harness(false);
        String backupRef = deploy(false).nodes().get(0).backupRef().orElseThrow();
        recordLegacyWorkflowState(backupRef);
        harness.exportGroup(DeployHarness.INT1);

        ImportService.Response first = harness.importService().restore(restore(backupRef,
            Optional.empty()));

        assertThat(first).isInstanceOf(ImportService.Response.WriteChallenge.class);
        assertThat(((ImportService.Response.WriteChallenge) first).preview().modify())
            .contains("Workflow-0001");
        harness.verifyComplete();
    }

    @Test
    void aRealChangeSinceADeploymentRecordedBeforeTheUpgradeIsAConflict() {
        harness(false);
        String backupRef = deploy(false).nodes().get(0).backupRef().orElseThrow();
        recordLegacyWorkflowState(backupRef);
        harness.servers.get(DeployHarness.INT1).publishWorkflow("Workflow-0001", xml -> xml
            .replace(DeployHarness.connections("4/9", "3/6"), DeployHarness.connections("3/6",
                "4/10")));
        harness.exportGroup(DeployHarness.INT1);

        ToolErrorException e = org.assertj.core.api.Assertions.catchThrowableOfType(
            ToolErrorException.class, () -> harness.importService().restore(restore(backupRef,
                Optional.empty())));

        assertThat(e).isNotNull();
        assertThat(e.error().code()).isEqualTo(ErrorCode.CONFLICT);
        assertThat(e.error().message()).contains("Workflow-0001");
        harness.verifyComplete();
    }
}
