package de.dadecker.inubit.mcp.domain.model;

import java.util.List;

/**
 * A {@link ToolErrorException} of a request whose connection was never opened, so INUBIT cannot
 * have changed anything (feature 022, research D-29). It carries the same {@link ToolError}.
 */
public final class NotConnectedException extends ToolErrorException {

    private static final long serialVersionUID = 1L;

    public NotConnectedException(ToolError error) {
        super(error);
    }

    private NotConnectedException(ToolError error, Object details, List<String> warnings) {
        super(error, details, warnings);
    }

    /** Stays a {@code NotConnectedException}. */
    @Override
    public NotConnectedException withWarnings(List<String> warnings) {
        return new NotConnectedException(error(), details().orElse(null), warnings);
    }
}
