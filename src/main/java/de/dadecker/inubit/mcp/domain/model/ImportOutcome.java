package de.dadecker.inubit.mcp.domain.model;

import java.util.Objects;

/**
 * The result of one import archive call that INUBIT did not refuse (feature 028, research D-1,
 * data-model.md → ImportOutcome). A failed import and a timeout stay exceptions.
 */
public sealed interface ImportOutcome {

    /** StartCLI printed a readable protocol. */
    record Read(ImportProtocol protocol) implements ImportOutcome {

        public Read {
            Objects.requireNonNull(protocol, "protocol");
        }
    }

    /**
     * Exit code 0, no NOK message, output not truncated, and no readable protocol.
     *
     * @param reason the parser's message, never blank
     * @param output the masked stdout and stderr of the call
     */
    record ProtocolMissing(String reason, RawOutput output) implements ImportOutcome {

        public ProtocolMissing {
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(output, "output");
            if (reason.isBlank()) {
                throw new IllegalArgumentException("A missing protocol needs a reason");
            }
        }
    }
}
