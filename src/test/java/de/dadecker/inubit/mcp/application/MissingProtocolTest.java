package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.application.MissingProtocol.Judgement;
import de.dadecker.inubit.mcp.application.MissingProtocol.Operation;
import de.dadecker.inubit.mcp.application.RawOutputReport.Written;
import de.dadecker.inubit.mcp.domain.model.ImportOutcome;
import de.dadecker.inubit.mcp.domain.model.RawOutput;
import de.dadecker.inubit.mcp.domain.port.ImportPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

/**
 * Feature 028 T008 (data-model.md → MissingProtocol, contracts/protocol-missing.md §1 and §4): the
 * warning texts of an import call without a readable StartCLI protocol, one test per row of §1,
 * and the one WARN log line that {@code keep} writes, in its normal and its FR-010 form.
 */
class MissingProtocolTest {

    private static final String REASON = "StartCLI printed no import protocol";
    private static final String FILE = ".reports/cli-output-42-import.txt";
    private static final String STDOUT = "stdout line that must stay out of the log";
    private static final String STDERR = "stderr line that must stay out of the log";

    @TempDir
    Path root;

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private Level previousLevel;

    @BeforeEach
    void captureLogs() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        logs.setContext(context);
        logs.start();
        Logger logger = context.getLogger(MissingProtocol.class);
        logger.addAppender(logs);
        previousLevel = logger.getLevel();
        logger.setLevel(Level.TRACE);
    }

    @AfterEach
    void tearDown() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        Logger logger = context.getLogger(MissingProtocol.class);
        logger.detachAppender(logs);
        logger.setLevel(previousLevel);
        logs.stop();
    }

    // contracts §1, one test per row

    @Test
    void importPathReexportEqual() {
        assertThat(kept(MissingProtocol.importCall()).warning(Judgement.VERIFIED)).isEqualTo(
            "StartCLI printed no readable import protocol (" + REASON + "); the import was"
                + " verified by re-export; raw output in " + FILE);
    }

    @Test
    void importPathReexportDiffersOrFailed() {
        String expected = "StartCLI printed no readable import protocol (" + REASON + "); the"
            + " import was not verified; raw output in " + FILE;

        assertThat(kept(MissingProtocol.importCall()).warning(Judgement.DIFFERS))
            .isEqualTo(expected);
        assertThat(kept(MissingProtocol.importCall()).warning(Judgement.REEXPORT_FAILED))
            .isEqualTo(expected);
    }

    @Test
    void importPathRollbackReimport() {
        assertThat(kept(MissingProtocol.rollbackCall()).warning(Judgement.DECIDED_BY_REEXPORT))
            .isEqualTo("The rollback re-import printed no readable StartCLI protocol (" + REASON
                + "); the rollback was decided by re-export; raw output in " + FILE);
    }

    @Test
    void deployStepReexportEqual() {
        assertThat(kept(MissingProtocol.deployStep(ImportPort.Mode.MODULE, "modules"))
            .warning(Judgement.VERIFIED)).isEqualTo("The module step of modules printed no"
                + " readable StartCLI protocol (" + REASON + "); it was verified by re-export;"
                + " raw output in " + FILE);
    }

    @Test
    void deployStepReexportDiffers() {
        assertThat(kept(MissingProtocol.deployStep(ImportPort.Mode.WORKFLOW_INACTIVE, "GRP-01"))
            .warning(Judgement.DIFFERS)).isEqualTo("The inactive workflow step of GRP-01 printed"
                + " no readable StartCLI protocol (" + REASON + "); the re-export differs (see the"
                + " verify report); raw output in " + FILE);
    }

    @Test
    void deployStepReexportFailed() {
        assertThat(kept(MissingProtocol.deployStep(ImportPort.Mode.WORKFLOW_ACTIVE, "GRP-01"))
            .warning(Judgement.REEXPORT_FAILED)).isEqualTo("The active workflow step of GRP-01"
                + " printed no readable StartCLI protocol (" + REASON + "); it could not be"
                + " verified: the re-export failed; raw output in " + FILE);
    }

    @Test
    void deployStepALaterStepFailed() {
        assertThat(kept(MissingProtocol.deployStep(ImportPort.Mode.MODULE, "modules"))
            .warning(Judgement.NOT_JUDGED)).isEqualTo("The module step of modules printed no"
                + " readable StartCLI protocol (" + REASON + "); it was not judged: the deployment"
                + " stopped at a later step; raw output in " + FILE);
    }

    @Test
    void deploymentRollbackReimport() {
        assertThat(kept(MissingProtocol.reimport(Operation.ROLLBACK, 2, "GRP-01"))
            .warning(Judgement.DECIDED_BY_REEXPORT)).isEqualTo("The rollback re-import 2 (GRP-01)"
                + " printed no readable StartCLI protocol (" + REASON + "); the rollback was"
                + " decided by re-export; raw output in " + FILE);
    }

    @Test
    void deploymentRestoreReimport() {
        assertThat(kept(MissingProtocol.reimport(Operation.RESTORE, 1, "modules"))
            .warning(Judgement.DECIDED_BY_REEXPORT)).isEqualTo("The restore re-import 1 (modules)"
                + " printed no readable StartCLI protocol (" + REASON + "); the restore was"
                + " decided by re-export; raw output in " + FILE);
    }

    @Test
    void aFileThatCouldNotBeKeptGivesTheFr010Form() {
        MissingProtocol missing = new MissingProtocol(MissingProtocol.importCall(), REASON,
            new Written.NotKept("AccessDeniedException: .reports"));

        assertThat(missing.warning(Judgement.VERIFIED)).isEqualTo(
            "StartCLI printed no readable import protocol (" + REASON + "); the import was"
                + " verified by re-export; the raw StartCLI output could not be kept"
                + " (AccessDeniedException: .reports)");
    }

    // contracts §4, the log line of keep

    @Test
    void keepWritesTheFileAndLogsOneWarnLineWithNodeReasonAndFile() throws IOException {
        MissingProtocol missing = MissingProtocol.keep(new RawOutputReport(root),
            "cli-output-42-import.txt", MissingProtocol.importCall(), "dev/node1", outcome());

        assertThat(missing).isEqualTo(new MissingProtocol("import", REASON,
            new Written.Kept(FILE)));
        assertThat(Files.readString(root.resolve(FILE))).contains(STDOUT, STDERR);
        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).isEqualTo("StartCLI printed no readable"
                + " import protocol on dev/node1 (" + REASON + "); raw output in " + FILE)
                .doesNotContain(STDOUT, STDERR);
        });
    }

    @Test
    void keepLogsTheFr010FormWhenTheFileCannotBeWritten() throws IOException {
        Files.writeString(root.resolve(".reports"), "a file where the folder should be");

        MissingProtocol missing = MissingProtocol.keep(new RawOutputReport(root),
            "GRP-01-dev_node1-rollback2.txt", MissingProtocol.reimport(Operation.ROLLBACK, 2,
                "GRP-01"), "dev/node1", outcome());

        String why = ((Written.NotKept) missing.file()).why();
        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).isEqualTo("The raw StartCLI output of"
                + " rollback re-import 2 (GRP-01) on dev/node1 could not be kept: " + why)
                .doesNotContain(STDOUT, STDERR);
        });
    }

    /** A missing protocol whose file was kept at {@link #FILE}. */
    private static MissingProtocol kept(String call) {
        return new MissingProtocol(call, REASON, new Written.Kept(FILE));
    }

    private static ImportOutcome.ProtocolMissing outcome() {
        return new ImportOutcome.ProtocolMissing(REASON, new RawOutput(STDOUT + "\n", STDERR));
    }
}
