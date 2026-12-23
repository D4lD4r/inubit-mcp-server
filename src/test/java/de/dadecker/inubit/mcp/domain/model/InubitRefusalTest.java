package de.dadecker.inubit.mcp.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Feature 022 (T068, research D-29): a recorded refusal keeps its type on the way up. */
class InubitRefusalTest {

    private static final ToolError ERROR =
        ToolError.of(ErrorCode.UNEXPECTED_RESPONSE, "m", "c", "n");
    private static final NodeId NODE = NodeId.parse("dev/node1");

    @Test
    void withNodeKeepsTheTypeTheDetailsAndTheCode() {
        InubitRefusal refusal = new InubitRefusal(ERROR, "details")
            .withWarnings(List.of("not verified"))
            .withNode(NODE);

        assertThat(refusal.error()).isEqualTo(ERROR.withNode(NODE));
        assertThat(refusal.error().code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(refusal.details()).contains("details");
        assertThat(refusal.warnings()).containsExactly("not verified");
    }

    @Test
    void withWarningsKeepsTheTypeTheDetailsAndTheCode() {
        ToolErrorException refusal = new InubitRefusal(ERROR, "details")
            .withWarnings(List.of("not verified"));

        assertThat(refusal).isInstanceOf(InubitRefusal.class);
        assertThat(refusal.error()).isEqualTo(ERROR);
        assertThat(refusal.details()).contains("details");
        assertThat(refusal.warnings()).containsExactly("not verified");
    }
}
