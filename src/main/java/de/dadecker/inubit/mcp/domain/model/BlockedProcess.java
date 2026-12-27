package de.dadecker.inubit.mcp.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * A process a run-time data export or import keeps blocked (feature 022, US5, data-model.md
 * "BlockedProcess"). StartCLI lists the process id only (recorded on 8.1.17, T069).
 */
public record BlockedProcess(String processId, Optional<String> workflow,
    Optional<String> state) {

    public BlockedProcess {
        Objects.requireNonNull(processId, "processId");
        Objects.requireNonNull(workflow, "workflow");
        Objects.requireNonNull(state, "state");
    }

    /** A process of which only the id is known. */
    public static BlockedProcess of(String processId) {
        return new BlockedProcess(processId, Optional.empty(), Optional.empty());
    }
}
