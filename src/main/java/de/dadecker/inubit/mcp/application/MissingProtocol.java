package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.application.RawOutputReport.Written;
import de.dadecker.inubit.mcp.domain.model.ImportOutcome;
import de.dadecker.inubit.mcp.domain.port.ImportPort;
import java.util.Locale;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * An import call that printed no readable StartCLI protocol, after its raw output was kept
 * (feature 028, data-model.md → MissingProtocol, contracts/protocol-missing.md §1 and §4). Shared
 * by {@code ImportService} and {@code NodeDeployer}, which create it only through
 * {@link #keep}.
 *
 * @param call   the import call as the warning names it; one of the factories {@link #importCall},
 *               {@link #rollbackCall}, {@link #deployStep} and {@link #reimport}
 * @param reason the parser's message ({@link ImportOutcome.ProtocolMissing#reason()})
 * @param file   where the raw output is, or why it could not be kept (FR-010)
 */
record MissingProtocol(String call, String reason, Written file) {

    private static final Logger LOG = LoggerFactory.getLogger(MissingProtocol.class);
    private static final String IMPORT = "import";

    /** How the import call was judged once its protocol was missing. */
    enum Judgement {
        /** The re-export equals the sent artifacts. */
        VERIFIED,
        /** The re-export differs from the sent artifacts. */
        DIFFERS,
        /** The re-export failed. */
        REEXPORT_FAILED,
        /** A later deployment step failed before the re-export. */
        NOT_JUDGED,
        /** A rollback or restore re-import, whose state follows the existing re-export comparison. */
        DECIDED_BY_REEXPORT
    }

    /** The operation of a deployment re-import. */
    enum Operation {
        ROLLBACK, RESTORE
    }

    MissingProtocol {
        Objects.requireNonNull(call, "call");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(file, "file");
    }

    /** The import of {@code import_artifacts}, {@code set_active} and an import-backup restore. */
    static String importCall() {
        return IMPORT;
    }

    /** The rollback re-import of the import path. */
    static String rollbackCall() {
        return "rollback re-import";
    }

    /** A {@code deploy_release} step: {@code <mode> step of <group>}. */
    static String deployStep(ImportPort.Mode mode, String group) {
        String text = switch (mode) {
            case MODULE -> "module";
            case WORKFLOW_INACTIVE -> "inactive workflow";
            case WORKFLOW_ACTIVE -> "active workflow";
            case WORKFLOW -> throw new IllegalArgumentException(
                "A deployment step imports a module, an inactive or an active workflow");
        };
        return text + " step of " + group;
    }

    /**
     * A re-import of a deployment rollback or restore: {@code <operation> re-import <k> (<label>)},
     * where {@code label} is what the re-import sent ({@code modules} or the diagram group).
     */
    static String reimport(Operation operation, int k, String label) {
        return operation.name().toLowerCase(Locale.ROOT) + " re-import " + k + " ("
            + label + ")";
    }

    /**
     * Keeps a missing protocol: writes the raw output to {@code .reports/<fileName>} and logs one
     * WARN line that names the node, the reason and the file (or, with FR-010, why the file could
     * not be kept). Never logs stdout or stderr.
     */
    static MissingProtocol keep(RawOutputReport report, String fileName, String call, String node,
        ImportOutcome.ProtocolMissing outcome) {
        Written file = report.write(fileName, outcome.reason(), outcome.output());
        switch (file) {
            case Written.Kept kept -> LOG.warn(
                "StartCLI printed no readable import protocol on {} ({}); raw output in {}", node,
                outcome.reason(), kept.relativePath());
            case Written.NotKept notKept -> LOG.warn(
                "The raw StartCLI output of {} on {} could not be kept: {}", call, node,
                notKept.why());
        }
        return new MissingProtocol(call, outcome.reason(), file);
    }

    /** The user-visible warning of contracts §1 for this call and judgement. */
    String warning(Judgement judgement) {
        boolean importCall = call.equals(IMPORT);
        String head = importCall
            ? "StartCLI printed no readable import protocol (" + reason + "); "
            : "The " + call + " printed no readable StartCLI protocol (" + reason + "); ";
        String verdict = switch (judgement) {
            case VERIFIED -> importCall ? "the import was verified by re-export"
                : "it was verified by re-export";
            case DIFFERS -> importCall ? "the import was not verified"
                : "the re-export differs (see the verify report)";
            case REEXPORT_FAILED -> importCall ? "the import was not verified"
                : "it could not be verified: the re-export failed";
            case NOT_JUDGED -> "it was not judged: the deployment stopped at a later step";
            case DECIDED_BY_REEXPORT -> "the " + call.split(" ", 2)[0] + " was decided by re-export";
        };
        String where = file instanceof Written.Kept
            ? "raw output in " + rawOutputText() : rawOutputText();
        return head + verdict + "; " + where;
    }

    /** The kept file's relative path, or the sentence that says why it could not be kept. */
    String rawOutputText() {
        return switch (file) {
            case Written.Kept kept -> kept.relativePath();
            case Written.NotKept notKept -> "the raw StartCLI output could not be kept ("
                + notKept.why() + ")";
        };
    }
}
