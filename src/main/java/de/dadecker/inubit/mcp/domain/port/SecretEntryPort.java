package de.dadecker.inubit.mcp.domain.port;

import de.dadecker.inubit.mcp.domain.model.SecretEntryName;
import java.time.Duration;

/**
 * The named secret entries of one server (feature 022, research D-10). The port never hands a value
 * out; an adapter that sends one to INUBIT reads it in the adapter layer.
 */
public interface SecretEntryPort {

    /**
     * Checks that the entry can be read and registers its value for scrubbing, without contacting
     * INUBIT.
     *
     * @param bound how long to wait for the store
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException {@code NOT_CONFIGURED} if the
     *     server has no such entry or cannot have one, {@code INVALID_INPUT} if the name resolves
     *     to a login entry; never with a value
     */
    void requireEntry(SecretEntryName name, Duration bound);
}
