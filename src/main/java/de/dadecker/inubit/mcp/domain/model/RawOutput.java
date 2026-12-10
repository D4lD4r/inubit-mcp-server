package de.dadecker.inubit.mcp.domain.model;

import java.util.Objects;

/**
 * The raw stdout and stderr of a StartCLI import call that printed no readable protocol (feature
 * 028, research D-3, data-model.md → RawOutput). Built only by the CLI adapter after masking, so
 * both texts are masked and uncut. {@link #toString()} gives sizes only, never content, to keep
 * the output out of logs.
 */
public record RawOutput(String stdout, String stderr) {

    public RawOutput {
        Objects.requireNonNull(stdout, "stdout");
        Objects.requireNonNull(stderr, "stderr");
    }

    @Override
    public String toString() {
        return "RawOutput[stdout=" + stdout.length() + " chars, stderr=" + stderr.length() + " chars]";
    }
}
