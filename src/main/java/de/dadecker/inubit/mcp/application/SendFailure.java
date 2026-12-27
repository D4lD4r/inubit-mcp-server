package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.ChangeOutcome;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NotConnectedException;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;

/**
 * The outcome of a change whose send failed (feature 022, research D-29, for the changes of US5 to
 * US7): {@code FAILED} if INUBIT cannot have changed anything, otherwise {@code UNKNOWN}. The type
 * of the error decides before its code.
 */
final class SendFailure {

    private SendFailure() {
    }

    static ChangeOutcome outcome(RuntimeException failure) {
        return switch (failure) {
            case InubitRefusal refusal -> ChangeOutcome.FAILED;
            case NotConnectedException notConnected -> ChangeOutcome.FAILED;
            case ToolErrorException error -> switch (error.error().code()) {
                // refused before contact, or refused by INUBIT
                case TARGET_UNKNOWN, AUTH_FAILED, FORBIDDEN, MAINTENANCE_MODE, NOT_FOUND,
                    INVALID_INPUT, CLI_UNAVAILABLE, WRITE_DISABLED, PRODUCTION_PROTECTED,
                    CONFIRMATION_REQUIRED, CONFIRMATION_INVALID, PRECONDITION_FAILED,
                    UNSUPPORTED_VERSION, NOT_CONFIGURED, NOT_DEVELOPMENT, CONFLICT,
                    SECRET_UNRESOLVED, E2E_FORBIDDEN, CHAIN_VIOLATION, SOURCE_INCONSISTENT,
                    DEPLOY_LOCKED, REPOSITORY_WRITE_DENIED -> ChangeOutcome.FAILED;
                // INUBIT may have changed something
                case TIMEOUT, UNREACHABLE, TLS_ERROR, UNEXPECTED_RESPONSE, IMPORT_FAILED,
                    VERIFY_MISMATCH, INTERNAL -> ChangeOutcome.UNKNOWN;
            };
            default -> ChangeOutcome.UNKNOWN;
        };
    }
}
