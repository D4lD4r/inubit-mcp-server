package de.dadecker.inubit.mcp.domain.model;

import java.util.List;

/**
 * A refusal by INUBIT that a live check recorded for the endpoint or command (feature 022,
 * research D-29): nothing was changed. It has the code {@code UNEXPECTED_RESPONSE} like an answer
 * that cannot be read, so only its type tells the two apart; {@link #withNode} and
 * {@link #withWarnings} keep it.
 */
public final class InubitRefusal extends ToolErrorException {

    private static final long serialVersionUID = 1L;

    public InubitRefusal(ToolError error) {
        this(error, null);
    }

    /** @param details shown with the error, {@code null} if none */
    public InubitRefusal(ToolError error, Object details) {
        this(error, details, List.of());
    }

    private InubitRefusal(ToolError error, Object details, List<String> warnings) {
        super(error, details, warnings);
    }

    /** This refusal with the node id of the server that answered. */
    public InubitRefusal withNode(NodeId node) {
        return new InubitRefusal(error().withNode(node), details().orElse(null), warnings());
    }

    @Override
    public InubitRefusal withWarnings(List<String> warnings) {
        return new InubitRefusal(error(), details().orElse(null), warnings);
    }
}
