package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.domain.model.AuditOutcome;
import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.DeploymentPreview;
import de.dadecker.inubit.mcp.domain.model.DeploymentResult;
import de.dadecker.inubit.mcp.domain.model.DeploymentResult.State;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.slf4j.LoggerFactory;

/**
 * Feature 028 T019 and T020 (US2 sc. 1 to 4, FR-009, research D-6,
 * contracts/protocol-missing.md §1, §3, §4): a deployment whose first protocol-bearing import
 * step (the module step) printed no readable StartCLI protocol goes on with the next step and
 * is decided by the verify re-export. Equal, it is a success with one warning that names the
 * step and the raw-output file
 * {@code .reports/cli-output-<auditId>-<group>-<node>-step<k>.txt}, and the log has one WARN line
 * for the step and no stdout or stderr text. A readable protocol of another step is still
 * checked.
 */
@Timeout(120)
class DeployProtocolMissingTest extends DeployExecution {

    private static final String REASON = "StartCLI printed no import protocol";
    private static final String WORKFLOW_IMPORT = "--importWorkflow --importWorkflowInactive"
        + " --importUser 'jdoe' --returnProtocol";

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

    /** A release with a changed workflow: repository file (step 1), module (2), workflow (3). */
    private DeploymentPreview previewWithWorkflow() {
        harness(false);
        source(server -> server.publishWorkflow("Workflow-0001", xml -> xml.replace(
            "<ConnectionId>5</ConnectionId>", "<ConnectionId>7</ConnectionId>")), true);
        DeployHarness.TARGETS.forEach(this::nodeExports);
        return harness.deployService(List.of()).deploy(request(Optional.empty())).preview()
            .orElseThrow();
    }

    /** The calls of a node that takes the release; the module step may have no protocol. */
    private void deployedWithWorkflow(NodeId node, boolean moduleStepWithoutProtocol) {
        deployedWithWorkflow(node, moduleStepWithoutProtocol ? Optional.of(
            FakeProcessLauncher.fixtureText("import_no_protocol.stdout")) : Optional.empty());
    }

    /** As above; the module step prints {@code moduleStdout}, which has no protocol. */
    private void deployedWithWorkflow(NodeId node, Optional<String> moduleStdout) {
        nodeExports(node); // re-check
        harness.importRepositoryApplied(node);
        if (moduleStdout.isPresent()) {
            harness.importAppliedWithoutProtocol(node, MODULE_IMPORT, moduleStdout.get(),
                FakeProcessLauncher.fixtureText("import_no_protocol.stderr"));
        } else {
            harness.importApplied(node, MODULE_IMPORT);
        }
        harness.importApplied(node, WORKFLOW_IMPORT);
        nodeExports(node); // verification
        harness.tagVerified(node, "GRP-01", TAG);
    }

    private static String file(DeploymentResult result, String node) {
        return ".reports/cli-output-" + result.auditId() + "-" + node + "-step2.txt";
    }

    private static String warning(String file) {
        return warning("it was verified by re-export", file);
    }

    private static String warning(String verdict, String file) {
        return warning("module step of modules", verdict, file);
    }

    private static String warning(String step, String verdict, String file) {
        return "The " + step + " printed no readable StartCLI protocol (" + REASON + "); "
            + verdict + "; raw output in " + file;
    }

    private static String stepFile(DeploymentResult result, int step) {
        return ".reports/cli-output-" + result.auditId() + "-int-node1-step" + step + ".txt";
    }

    @Test
    void aModuleStepWithoutProtocolAndAnEqualReExportIsASuccessWithOneWarning()
        throws IOException {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        deployedWithWorkflow(DeployHarness.INT1, true);
        deployedWithWorkflow(DeployHarness.INT2, false);
        deployedWithWorkflow(DeployHarness.INT3, false);

        DeploymentResult result = execute(preview);

        assertThat(result.outcome()).isEqualTo(DeploymentResult.Outcome.EXECUTED);
        assertThat(result.nodes()).extracting(n -> n.state()).containsOnly(State.DEPLOYED);
        String file = file(result, "int-node1");
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(warning(file));
        assertThat(Files.readString(harness.root.resolve(file))).isEqualTo(
            "StartCLI printed no readable import protocol: " + REASON + "\n--- stdout ---\n"
                + FakeProcessLauncher.fixtureText("import_no_protocol.stdout")
                + "--- stderr ---\n"
                + FakeProcessLauncher.fixtureText("import_no_protocol.stderr"));
        assertThat(loggedMissingProtocol()).containsExactly("StartCLI printed no readable import"
            + " protocol on int/node1 (" + REASON + "); raw output in " + file);
        assertNoOutputInLog();
        assertThat(everythingKept(result)).noneMatch(text -> text.contains(
            DeployHarness.PASSWORD));
        harness.verifyComplete();
    }

    @Test
    void theWarningOfASuccessIsInTheManifestAndTheAuditDetailsOfItsNode() {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        deployedWithWorkflow(DeployHarness.INT1, true);
        deployedWithWorkflow(DeployHarness.INT2, false);
        deployedWithWorkflow(DeployHarness.INT3, false);

        DeploymentResult result = execute(preview);

        String expected = warning(file(result, "int-node1"));
        assertThat(manifestWarnings(result, 0)).containsExactly(expected);
        assertThat(manifestWarnings(result, 1)).isEmpty();
        assertThat(nodeRecord(DeployHarness.INT1, AuditOutcome.EXECUTED).details())
            .containsExactly(Map.entry("protocolWarning.1", expected));
        assertThat(nodeRecord(DeployHarness.INT2, AuditOutcome.EXECUTED).details()).isEmpty();
        harness.verifyComplete();
    }

    @Test
    void theWarningOfAFailureIsInTheManifestAndTheAuditDetailsOfItsNode() {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        nodeExports(DeployHarness.INT1); // re-check
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importRefused(DeployHarness.INT1);
        nodeExports(DeployHarness.INT1); // the state after the failure
        harness.importApplied(DeployHarness.INT1, MODULE_IMPORT); // rollback from the backup
        nodeExports(DeployHarness.INT1);

        DeploymentResult result = execute(preview);

        String expected = warning("it was not judged: the deployment stopped at a later step",
            stepFile(result, 2));
        assertThat(manifestWarnings(result, 0)).containsExactly(expected);
        assertThat(nodeRecord(DeployHarness.INT1, AuditOutcome.FAILED).details())
            .containsExactly(Map.entry("protocolWarning.1", expected));
        harness.verifyComplete();
    }

    private List<String> manifestWarnings(DeploymentResult result, int node) {
        return harness.backups.find(result.nodes().get(node).backupRef().orElseThrow())
            .orElseThrow().warnings();
    }

    private AuditRecord nodeRecord(NodeId node, AuditOutcome outcome) {
        return audit().stream().filter(r -> r.node().equals(node.value())
            && r.outcome() == outcome).findFirst().orElseThrow();
    }

    @Test
    void aSecretEchoedByTheOutputIsMaskedInTheRawOutputFileAndNowhereElse() throws IOException {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        deployedWithWorkflow(DeployHarness.INT1, Optional.of("importing as "
            + DeployHarness.PASSWORD + "\n"
            + FakeProcessLauncher.fixtureText("import_no_protocol.stdout")));
        deployedWithWorkflow(DeployHarness.INT2, false);
        deployedWithWorkflow(DeployHarness.INT3, false);

        DeploymentResult result = execute(preview);

        assertThat(result.outcome()).isEqualTo(DeploymentResult.Outcome.EXECUTED);
        assertThat(Files.readString(harness.root.resolve(file(result, "int-node1"))))
            .contains("importing as " + SecretScrubber.MASK).doesNotContain(DeployHarness.PASSWORD);
        assertThat(everythingKept(result)).noneMatch(text -> text.contains(DeployHarness.PASSWORD));
        harness.verifyComplete();
    }

    @Test
    void aReadableProtocolOfAnotherStepIsStillChecked() throws IOException {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        nodeExports(DeployHarness.INT1); // re-check
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT);
        harness.cli.get(DeployHarness.INT1).expect("import ").replying("import_protocol_mismatch");
        nodeExports(DeployHarness.INT1); // the state after the failure
        harness.importApplied(DeployHarness.INT1, MODULE_IMPORT); // rollback from the backup
        nodeExports(DeployHarness.INT1); // verification of the rollback

        DeploymentResult result = execute(preview);

        assertThat(result.outcome()).isEqualTo(DeploymentResult.Outcome.FAILED);
        assertThat(result.nodes().get(0).failure()).get().satisfies(failure -> {
            assertThat(failure.code()).isEqualTo(ErrorCode.IMPORT_FAILED);
            assertThat(failure.step()).isEqualTo("protocol");
        });
        assertThat(result.nodes().get(1).state()).isEqualTo(State.NOT_STARTED);
        assertThat(harness.root.resolve(file(result, "int-node1"))).exists();
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(warning("it was not judged: the deployment stopped at a later step",
                file(result, "int-node1")));
        assertThat(loggedMissingProtocol()).hasSize(1);
        assertNoOutputInLog();
        harness.verifyComplete();
    }

    @Test
    void aDifferingReExportKeepsTheWarningAsDiffers() {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        nodeExports(DeployHarness.INT1); // re-check
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW_IMPORT);
        harness.cli.get(DeployHarness.INT1).then(spec -> harness.servers.get(
            DeployHarness.INT1).tamperNextImport = new String[] {"<ConnectionId>7<",
                "<ConnectionId>9<"}); // a real difference: verification fails
        nodeExports(DeployHarness.INT1);
        rolledBack(DeployHarness.INT1);

        DeploymentResult result = execute(preview);

        assertFailedAtVerify(result);
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(warning("the re-export differs (see the verify report)",
                file(result, "int-node1")));
        harness.verifyComplete();
    }

    @Test
    void severalStepsWithoutProtocolGiveOneWarningEachInStepOrder() {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        nodeExports(DeployHarness.INT1); // re-check
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT);
        harness.cli.get(DeployHarness.INT1).then(spec -> harness.servers.get(
            DeployHarness.INT1).tamperNextImport = new String[] {"<ConnectionId>7<",
                "<ConnectionId>9<"}); // the workflow import stores a difference
        harness.importAppliedWithoutProtocol(DeployHarness.INT1, WORKFLOW_IMPORT);
        nodeExports(DeployHarness.INT1);
        rolledBack(DeployHarness.INT1);

        DeploymentResult result = execute(preview);

        assertFailedAtVerify(result);
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(
                warning("module step of modules", "the re-export differs (see the verify report)",
                    stepFile(result, 2)),
                warning("inactive workflow step of GRP-01",
                    "the re-export differs (see the verify report)", stepFile(result, 3)));
        harness.verifyComplete();
    }

    @Test
    void aRefusedLaterStepKeepsTheWarningAsNotJudged() {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        nodeExports(DeployHarness.INT1); // re-check
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importRefused(DeployHarness.INT1);
        nodeExports(DeployHarness.INT1); // the state after the failure
        harness.importApplied(DeployHarness.INT1, MODULE_IMPORT); // rollback from the backup
        nodeExports(DeployHarness.INT1);

        DeploymentResult result = execute(preview);

        assertThat(result.outcome()).isEqualTo(DeploymentResult.Outcome.FAILED);
        assertThat(result.nodes().get(0).state()).isEqualTo(State.ROLLED_BACK);
        assertThat(result.nodes().get(0).failure()).get().satisfies(failure -> {
            assertThat(failure.code()).isEqualTo(ErrorCode.IMPORT_FAILED);
            assertThat(failure.step()).isEqualTo("import");
        });
        assertThat(result.nodes().get(1).state()).isEqualTo(State.NOT_STARTED);
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(warning("it was not judged: the deployment stopped at a later step",
                stepFile(result, 2)));
        harness.verifyComplete();
    }

    @Test
    void aFailedReExportKeepsTheWarningAsReExportFailed() {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        nodeExports(DeployHarness.INT1); // re-check
        harness.importRepositoryApplied(DeployHarness.INT1)
            .importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, WORKFLOW_IMPORT);
        harness.exportFails(DeployHarness.INT1); // the verification cannot read the node
        nodeExports(DeployHarness.INT1); // the rollback reads it again
        rolledBack(DeployHarness.INT1);

        DeploymentResult result = execute(preview);

        assertFailedAtVerify(result);
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(warning("it could not be verified: the re-export failed",
                file(result, "int-node1")));
        harness.verifyComplete();
    }

    private static final String ROLLBACK_WORKFLOW_IMPORT =
        "--importWorkflow --importUser 'jdoe' --returnProtocol";

    private static String rollbackWarning(int k, String label, String file) {
        return "The rollback re-import " + k + " (" + label + ") printed no readable StartCLI"
            + " protocol (" + REASON + "); the rollback was decided by re-export; raw output in "
            + file;
    }

    private static String rollbackFile(DeploymentResult result, int k) {
        return ".reports/cli-output-" + result.auditId() + "-int-node1-rollback" + k + ".txt";
    }

    /** A deployment of node 1 whose verification fails; its rollback starts with the module. */
    private void failingVerificationOf(NodeId node) {
        nodeExports(node); // re-check
        harness.importRepositoryApplied(node).importApplied(node, MODULE_IMPORT)
            .importApplied(node, WORKFLOW_IMPORT);
        harness.cli.get(node).then(spec -> harness.servers.get(node).tamperNextImport =
            new String[] {"<ConnectionId>7<", "<ConnectionId>9<"}); // verification fails
        nodeExports(node);
    }

    /**
     * Asserts that the log has exactly one line about the missing protocol of {@code call}, the
     * WARN line of contracts §4 in its FR-010 form, and no output text; returns its {@code <why>}.
     */
    private String loggedNotKept(String call) {
        String head = "The raw StartCLI output of " + call + " on int/node1 could not be kept: ";
        List<ILoggingEvent> lines = logs.list.stream().filter(event -> event.getFormattedMessage()
            .contains("no readable import protocol") || event.getFormattedMessage()
            .contains("could not be kept")).toList();
        assertThat(lines).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).startsWith(head);
        });
        assertNoOutputInLog();
        String why = lines.getFirst().getFormattedMessage().substring(head.length());
        assertThat(why).isNotBlank();
        return why;
    }

    private static String notKeptWarning(String call, String verdict, String why) {
        return "The " + call + " printed no readable StartCLI protocol (" + REASON + "); "
            + verdict + "; the raw StartCLI output could not be kept (" + why + ")";
    }

    @Test
    void aModuleStepWhoseRawOutputCannotBeKeptIsStillASuccessWithTheFr010Warning()
        throws IOException {
        DeploymentPreview preview = previewWithWorkflow();
        harness.rawOutputCannotBeKept();
        executeStart();
        deployedWithWorkflow(DeployHarness.INT1, true);
        deployedWithWorkflow(DeployHarness.INT2, false);
        deployedWithWorkflow(DeployHarness.INT3, false);

        DeploymentResult result = execute(preview);

        String why = loggedNotKept("module step of modules");
        assertThat(result.outcome()).isEqualTo(DeploymentResult.Outcome.EXECUTED);
        assertThat(result.nodes()).extracting(n -> n.state()).containsOnly(State.DEPLOYED);
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(notKeptWarning("module step of modules",
                "it was verified by re-export", why));
        assertThat(harness.root.resolve(file(result, "int-node1"))).doesNotExist();
        assertThat(nodeRecord(DeployHarness.INT1, AuditOutcome.EXECUTED).details())
            .containsExactly(Map.entry("protocolWarning.1", notKeptWarning(
                "module step of modules", "it was verified by re-export", why)));
        harness.verifyComplete();
    }

    @Test
    void aRollbackReImportWhoseRawOutputCannotBeKeptIsStillDecidedByReExport()
        throws IOException {
        DeploymentPreview preview = previewWithWorkflow();
        harness.rawOutputCannotBeKept();
        executeStart();
        failingVerificationOf(DeployHarness.INT1);
        harness.importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, ROLLBACK_WORKFLOW_IMPORT);
        nodeExports(DeployHarness.INT1);

        DeploymentResult result = execute(preview);

        String why = loggedNotKept("rollback re-import 1 (modules)");
        assertFailedAtVerify(result);
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(notKeptWarning("rollback re-import 1 (modules)",
                "the rollback was decided by re-export", why));
        assertThat(harness.root.resolve(rollbackFile(result, 1))).doesNotExist();
        String warning = notKeptWarning("rollback re-import 1 (modules)",
            "the rollback was decided by re-export", why);
        assertThat(manifestWarnings(result, 0)).containsExactly(warning);
        assertThat(nodeRecord(DeployHarness.INT1, AuditOutcome.FAILED).details())
            .containsEntry("protocolWarning.1", warning);
        assertThat(reportTexts()).anyMatch(text -> text.contains("Rollback of int/node1")
            && text.contains("re-imported without protocol: modules, raw output: "
                + "the raw StartCLI output could not be kept (" + why + ")"));
        harness.verifyComplete();
    }

    @Test
    void aRollbackModuleReImportWithoutProtocolIsKeptAndTheRollbackIsDecidedByReExport()
        throws IOException {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        failingVerificationOf(DeployHarness.INT1);
        harness.importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, ROLLBACK_WORKFLOW_IMPORT);
        nodeExports(DeployHarness.INT1);

        DeploymentResult result = execute(preview);

        assertFailedAtVerify(result);
        String file = rollbackFile(result, 1);
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(rollbackWarning(1, "modules", file));
        assertThat(manifestWarnings(result, 0))
            .containsExactly(rollbackWarning(1, "modules", file));
        assertThat(nodeRecord(DeployHarness.INT1, AuditOutcome.FAILED).details())
            .containsEntry("protocolWarning.1", rollbackWarning(1, "modules", file));
        assertThat(Files.readString(harness.root.resolve(file))).isEqualTo(
            "StartCLI printed no readable import protocol: " + REASON + "\n--- stdout ---\n"
                + FakeProcessLauncher.fixtureText("import_no_protocol.stdout")
                + "--- stderr ---\n"
                + FakeProcessLauncher.fixtureText("import_no_protocol.stderr"));
        assertThat(loggedMissingProtocol()).containsExactly("StartCLI printed no readable import"
            + " protocol on int/node1 (" + REASON + "); raw output in " + file);
        assertNoOutputInLog();
        assertThat(reportTexts()).anyMatch(text -> text.contains("Rollback of int/node1")
            && text.contains("re-imported without protocol: modules, raw output: " + file));
        harness.verifyComplete();
    }

    @Test
    void aRollbackThatIsNotBackToItsStateAfterAReImportWithoutProtocolIsRollbackFailed() {
        DeploymentPreview preview = previewWithWorkflow();
        executeStart();
        failingVerificationOf(DeployHarness.INT1);
        harness.cli.get(DeployHarness.INT1).then(spec -> harness.servers.get(
            DeployHarness.INT1).tamperNextImport = new String[] {"xslt_mode",
                "xslt_mode_X"}); // the module does not come back
        harness.importAppliedWithoutProtocol(DeployHarness.INT1, MODULE_IMPORT)
            .importApplied(DeployHarness.INT1, ROLLBACK_WORKFLOW_IMPORT);
        nodeExports(DeployHarness.INT1);

        DeploymentResult result = execute(preview);

        assertThat(result.nodes().get(0).state()).isEqualTo(State.ROLLBACK_FAILED);
        assertThat(result.warnings()).filteredOn(w -> w.contains("no readable StartCLI protocol"))
            .containsExactly(rollbackWarning(1, "modules", rollbackFile(result, 1)));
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

    /** The rollback of a node from its backup, then the check that it is back. */
    private void rolledBack(NodeId node) {
        harness.importApplied(node, MODULE_IMPORT)
            .importApplied(node, "--importWorkflow --importUser 'jdoe' --returnProtocol");
        nodeExports(node);
    }

    private static void assertFailedAtVerify(DeploymentResult result) {
        assertThat(result.outcome()).isEqualTo(DeploymentResult.Outcome.FAILED);
        assertThat(result.nodes().get(0).state()).isEqualTo(State.ROLLED_BACK);
        assertThat(result.nodes().get(0).failure()).get().satisfies(failure -> {
            assertThat(failure.code()).isEqualTo(ErrorCode.VERIFY_MISMATCH);
            assertThat(failure.step()).isEqualTo("verify");
        });
        assertThat(result.nodes().get(1).state()).isEqualTo(State.NOT_STARTED);
    }

    private List<String> loggedMissingProtocol() {
        List<ILoggingEvent> missing = logs.list.stream().filter(event -> event
            .getFormattedMessage().contains("no readable import protocol")).toList();
        assertThat(missing).extracting(ILoggingEvent::getLevel).containsOnly(Level.WARN);
        return missing.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    /** FR-009: no stdout or stderr line of the fixture reaches the log. */
    private void assertNoOutputInLog() {
        List<String> logged = logs.list.stream().map(ILoggingEvent::getFormattedMessage)
            .toList();
        Stream.of(FakeProcessLauncher.fixtureText("import_no_protocol.stdout"),
                FakeProcessLauncher.fixtureText("import_no_protocol.stderr"))
            .flatMap(text -> text.lines()).filter(line -> !line.isBlank())
            .forEach(line -> assertThat(logged).as("log line with %s", line)
                .noneMatch(text -> text.contains(line)));
    }

    /** The result text and every file the call left in the workspace and the profile. */
    private List<String> everythingKept(DeploymentResult result) throws IOException {
        List<String> texts = new ArrayList<>(List.of(result.toString()));
        texts.addAll(logs.list.stream().map(ILoggingEvent::getFormattedMessage).toList());
        for (Path dir : List.of(harness.root, harness.profileHome)) {
            try (Stream<Path> files = Files.walk(dir)) {
                for (Path path : files.filter(Files::isRegularFile)
                    .filter(p -> !p.toString().contains(".git")).toList()) {
                    texts.add(Files.readString(path, StandardCharsets.ISO_8859_1));
                }
            }
        }
        return texts;
    }
}
