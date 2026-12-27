package de.dadecker.inubit.mcp.adapter.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Feature 022 T078 (research D-8, D-29): an error text in {@code responsedata} of a 200. */
class ResponseDataTest {

    private static final NodeId NODE = NodeId.parse("dev/node1");
    private static final String REFUSAL = "The user acme.admin is locked and was not changed";
    private static final Set<String> REFUSALS = Set.of(REFUSAL);

    private static RestResponse answer(String body) {
        return new RestResponse(200, Optional.of("application/json"),
            body.getBytes(StandardCharsets.UTF_8));
    }

    private static ToolErrorException failureOf(String body, Set<String> refusals) {
        return catchThrowableOfType(ToolErrorException.class,
            () -> ResponseData.requireNoError(answer(body), NODE, refusals));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  \n", "{}", "{\"responsedata\":null}",
        "{\"responsedata\":\"  \"}", "{\"name\":\"acme\"}"})
    void anAnswerWithoutAnErrorTextPasses(String body) {
        assertThatCode(() -> ResponseData.requireNoError(answer(body), NODE, REFUSALS))
            .doesNotThrowAnyException();
    }

    @Test
    void aListedRefusalIsAnInubitRefusalWithTheNodeAndTheText() {
        ToolErrorException failure =
            failureOf("{\"responsedata\":\" " + REFUSAL + "\\n\"}", REFUSALS);

        assertThat(failure).isInstanceOf(InubitRefusal.class);
        ToolError error = failure.error();
        assertThat(error.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(error.node()).contains(NODE);
        assertThat(error.excerpt()).contains(REFUSAL);
    }

    @Test
    void anUnknownErrorTextIsAPlainUnexpectedResponse() {
        ToolErrorException failure =
            failureOf("{\"responsedata\":\"Something broke halfway\"}", REFUSALS);

        assertThat(failure).isNotInstanceOf(InubitRefusal.class);
        assertThat(failure.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(failure.error().node()).contains(NODE);
        assertThat(failure.error().excerpt()).contains("Something broke halfway");
    }

    @Test
    void anEmptyListMakesEveryErrorTextUnknown() {
        ToolErrorException failure =
            failureOf("{\"responsedata\":\"" + REFUSAL + "\"}", Set.of());

        assertThat(failure).isNotInstanceOf(InubitRefusal.class);
        assertThat(failure.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"<html>not json</html>", "[1]", "{\"responsedata\":{\"a\":1}}",
        "{broken"})
    void anAnswerThatCannotBeReadIsAnUnexpectedResponse(String body) {
        assertThatThrownBy(() -> ResponseData.requireNoError(answer(body), NODE, REFUSALS))
            .isExactlyInstanceOf(ToolErrorException.class)
            .satisfies(e -> assertThat(((ToolErrorException) e).error().code())
                .isEqualTo(ErrorCode.UNEXPECTED_RESPONSE));
    }

    @Test
    void theErrorTextIsMasked() {
        ToolError error = failureOf("{\"responsedata\":\"failed: "
            + TestSecrets.FREE_TEXT_SECRETS + "\"}", Set.of()).error();

        TestSecrets.assertNoLeak(error.toString());
    }
}
