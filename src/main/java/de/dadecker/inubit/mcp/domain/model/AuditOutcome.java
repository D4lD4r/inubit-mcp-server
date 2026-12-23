package de.dadecker.inubit.mcp.domain.model;

/**
 * The outcome of one audit record (data-model.md → AuditRecord).
 *
 * <p>{@link #PENDING} marks the {@code EXECUTE} record that is written and forced to disk
 * <em>before</em> the StartCLI call (research R-14, fail closed); the record with the final
 * outcome ({@link #EXECUTED}, {@link #FAILED} or {@link #UNKNOWN}) follows the call with the same
 * {@code auditId}.
 * {@link #PACKAGED} (feature 005, research D-10): the package of a package-only node was written;
 * nothing was sent to it.
 */
public enum AuditOutcome {
    CHALLENGE_ISSUED,
    PENDING,
    EXECUTED,
    REFUSED,
    FAILED,
    /** Feature 022 (research D-29): it cannot be told whether INUBIT made the change. */
    UNKNOWN,
    /**
     * Feature 015 (research R-12): writing failed: some or no archives were written, one failed,
     * the rest not attempted.
     */
    PARTIALLY_COMPLETED,
    PACKAGED
}
