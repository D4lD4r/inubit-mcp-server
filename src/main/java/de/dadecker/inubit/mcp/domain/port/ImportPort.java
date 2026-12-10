package de.dadecker.inubit.mcp.domain.port;

import de.dadecker.inubit.mcp.domain.model.ImportOutcome;
import de.dadecker.inubit.mcp.domain.model.WritePermit;

/**
 * Imports into one INUBIT server (feature 004, research D-8; 8.1: StartCLI {@code import
 * --returnProtocol}). The archive holds secret values: an adapter keeps it only in a private
 * temporary directory that is deleted on every path. Failures are thrown as
 * {@link de.dadecker.inubit.mcp.domain.model.ToolErrorException} with the server id.
 *
 * <p>Feature 017 (FR-018, research D-24): every write takes the {@link WritePermit} of the call's
 * admission for this port's node and is handed off under the node's {@link WriteLock}; after a
 * version change since the admission it is refused with {@code UNSUPPORTED_VERSION} and nothing
 * is sent. A permit for another node is an {@link IllegalArgumentException}; nothing is sent.
 */
public interface ImportPort {

    /** How the archive is imported. */
    enum Mode {
        /** {@code --importWorkflow}: the workflows (and the modules in the archive). */
        WORKFLOW,
        /** {@code --importWorkflow --importWorkflowActive}. */
        WORKFLOW_ACTIVE,
        /** {@code --importWorkflow --importWorkflowInactive}. */
        WORKFLOW_INACTIVE,
        /** {@code --importModule}: a module-only archive. */
        MODULE
    }

    /**
     * Checks without launching anything that an import can run (CLI, credentials).
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException
     *     {@code CLI_UNAVAILABLE} or {@code AUTH_FAILED}
     */
    void checkAvailable();

    /**
     * Imports {@code archive} for {@code owner} and returns the outcome: INUBIT's protocol
     * ({@link ImportOutcome.Read}) or a missing protocol ({@link ImportOutcome.ProtocolMissing},
     * feature 028, research D-1). The owner may be
     * a user or a user group: INUBIT 8.1 takes both with {@code --importUser} (research D-26).
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException {@code INVALID_INPUT}
     *     before anything is launched; {@code IMPORT_FAILED} if StartCLI reports a failure or an
     *     unreadable protocol; {@code TIMEOUT} (the import may have happened)
     */
    ImportOutcome importArchive(byte[] archive, Mode mode, String owner, WritePermit permit);

    /**
     * Imports the repository files of {@code archive} (entries relative to
     * {@code /Root/<owner>}) into the repository of {@code owner} (feature 005, research D-1).
     * INUBIT prints no protocol; the caller verifies the result by a repository export. Key
     * material is never part of such an archive.
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException {@code INVALID_INPUT}
     *     before anything is launched; {@code IMPORT_FAILED} if StartCLI does not confirm the
     *     import; {@code TIMEOUT} (the import may have happened)
     */
    void importRepository(byte[] archive, String owner, WritePermit permit);
}
