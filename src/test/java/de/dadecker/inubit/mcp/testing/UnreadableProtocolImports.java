package de.dadecker.inubit.mcp.testing;

import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ImportOutcome;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.port.ImportPort;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * An import port that, once the test arms its trigger, lets the next import run and then reports
 * it as {@code UNEXPECTED_RESPONSE}, whatever the protocol says: the import has landed on the
 * server, as with a port that cannot read the answer of StartCLI. The trigger fires once;
 * everything else is passed through. Placed below the real stale wrapper, it lets a test raise a
 * write's own stale mark (feature 017, research D-24; feature 028, research D-8).
 */
public final class UnreadableProtocolImports implements ImportPort {

    /** The message of the reported {@code UNEXPECTED_RESPONSE}. */
    public static final String UNEXPECTED = "StartCLI answered the import in an unknown format";

    private final ImportPort delegate;
    private final AtomicBoolean trigger;

    /** {@code delegate}, failing its next import after {@code trigger} was set. */
    public UnreadableProtocolImports(ImportPort delegate, AtomicBoolean trigger) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.trigger = Objects.requireNonNull(trigger, "trigger");
    }

    @Override
    public void checkAvailable() {
        delegate.checkAvailable();
    }

    @Override
    public ImportOutcome importArchive(byte[] archive, Mode mode, String owner,
        WritePermit permit) {
        ImportOutcome outcome = delegate.importArchive(archive, mode, owner, permit);
        if (trigger.getAndSet(false)) {
            throw new ToolErrorException(ToolError.of(ErrorCode.UNEXPECTED_RESPONSE, UNEXPECTED,
                "StartCLI answered in an unknown format", "Check the import on the node"));
        }
        return outcome;
    }

    @Override
    public void importRepository(byte[] archive, String owner, WritePermit permit) {
        delegate.importRepository(archive, owner, permit);
    }
}
