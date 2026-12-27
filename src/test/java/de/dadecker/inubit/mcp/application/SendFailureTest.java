package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.domain.model.ChangeOutcome;
import de.dadecker.inubit.mcp.domain.model.ContactedException;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NotConnectedException;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Feature 022 (T068, research D-29): the outcome of a change whose send failed. */
class SendFailureTest {

    /** The codes after which INUBIT may have changed something; every other code is FAILED. */
    private static final Set<ErrorCode> MAY_HAVE_CHANGED = EnumSet.of(ErrorCode.TIMEOUT,
        ErrorCode.UNREACHABLE, ErrorCode.TLS_ERROR, ErrorCode.UNEXPECTED_RESPONSE,
        ErrorCode.IMPORT_FAILED, ErrorCode.VERIFY_MISMATCH, ErrorCode.INTERNAL);

    private static ToolError error(ErrorCode code) {
        return ToolError.of(code, "message", "cause", "next step");
    }

    @ParameterizedTest
    @EnumSource(ErrorCode.class)
    void everyErrorCodeHasADecision(ErrorCode code) {
        ChangeOutcome expected =
            MAY_HAVE_CHANGED.contains(code) ? ChangeOutcome.UNKNOWN : ChangeOutcome.FAILED;

        assertThat(SendFailure.outcome(new ToolErrorException(error(code)))).isEqualTo(expected);
        assertThat(SendFailure.outcome(new ContactedException(error(code)))).isEqualTo(expected);
    }

    @Test
    void anUnexpectedResponseIsFailedOnlyAsARecordedRefusal() {
        ToolError answer = error(ErrorCode.UNEXPECTED_RESPONSE);

        assertThat(SendFailure.outcome(new InubitRefusal(answer)))
            .isEqualTo(ChangeOutcome.FAILED);
        assertThat(SendFailure.outcome(new ToolErrorException(answer)))
            .isEqualTo(ChangeOutcome.UNKNOWN);
    }

    @ParameterizedTest
    @EnumSource(value = ErrorCode.class, names = {"UNREACHABLE", "TIMEOUT", "TLS_ERROR"})
    void aConnectionThatWasNeverOpenedIsFailed(ErrorCode code) {
        assertThat(SendFailure.outcome(new NotConnectedException(error(code))))
            .isEqualTo(ChangeOutcome.FAILED);
    }

    @Test
    void anErrorThatIsNoToolErrorIsUnknown() {
        assertThat(SendFailure.outcome(new IllegalStateException("boom")))
            .isEqualTo(ChangeOutcome.UNKNOWN);
    }
}
