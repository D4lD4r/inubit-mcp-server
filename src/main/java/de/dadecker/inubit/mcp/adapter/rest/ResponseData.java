package de.dadecker.inubit.mcp.adapter.rest;

import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.SecretTextMasker;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import java.util.Optional;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The error text a 200 answer of a write can carry in {@code responsedata} (feature 022, research
 * D-8, D-29). Only a text that a live check recorded for the endpoint is an
 * {@link InubitRefusal}; any other one may come after INUBIT has already changed something.
 */
public final class ResponseData {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ResponseData() {
    }

    /**
     * Returns if the answer is empty or a JSON object without a text in {@code responsedata}.
     *
     * @param recordedRefusals the refusal texts recorded for the endpoint, without surrounding
     *     whitespace
     * @throws InubitRefusal for one of those texts
     * @throws ToolErrorException {@code UNEXPECTED_RESPONSE} for any other error text and for an
     *     answer that cannot be read
     */
    public static void requireNoError(RestResponse response, NodeId node,
        Set<String> recordedRefusals) {
        Optional<String> text = errorText(response.bodyText(), node);
        if (text.isEmpty()) {
            return;
        }
        boolean refused = recordedRefusals.contains(text.get());
        ToolError error = error(node,
            refused ? "INUBIT refused the change" : "INUBIT answered with an error",
            refused ? "See the excerpt" : "INUBIT may have changed something before it failed",
            refused ? "Fix the cause named in the excerpt, then retry"
                : "Check the current state on the server before you retry")
            .withExcerpt(SecretTextMasker.mask(SecretScrubber.global().scrub(text.get())));
        throw refused ? new InubitRefusal(error) : new ToolErrorException(error);
    }

    private static Optional<String> errorText(String body, NodeId node) {
        if (body.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode answer = JSON.readTree(body);
            if (answer.isObject()) {
                JsonNode data = answer.get("responsedata");
                if (data == null || data.isNull()) {
                    return Optional.empty();
                }
                if (data.isString()) {
                    return Optional.of(data.asString().strip()).filter(text -> !text.isEmpty());
                }
            }
        } catch (JacksonException e) {
            // reported below; the parser message would quote the answer
        }
        throw new ToolErrorException(error(node, "The answer of INUBIT cannot be read",
            "The answer has another form than expected",
            "Check the current state on the server before you retry"));
    }

    private static ToolError error(NodeId node, String message, String likelyCause,
        String nextStep) {
        return ToolError.of(ErrorCode.UNEXPECTED_RESPONSE, message, likelyCause, nextStep)
            .withNode(node);
    }
}
