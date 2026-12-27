package de.dadecker.inubit.mcp.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Feature 022 T077 (research D-10, data-model SecretEntryName). */
class SecretEntryNameTest {

    @ParameterizedTest
    @ValueSource(strings = {"A", "NEW_USER_PW", "KEY2", "PASSWORD_NEW", "MYPASSWORD",
        "A23456789012345678901234567890123456789012345678"})
    void acceptsAName(String value) {
        assertThat(new SecretEntryName(value).value()).isEqualTo(value);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"new_user_pw", "1KEY", "_KEY", "KEY-1", "KEY 1", "KEY\n",
        "A234567890123456789012345678901234567890123456789"})
    void refusesAValueOutsideThePattern(String value) {
        assertRefused(value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"USERNAME", "PASSWORD", "TRUSTSTORE_PASSWORD", "E2E_USERNAME",
        "E2E_PASSWORD", "NODE1_USERNAME", "NODE1_PASSWORD", "ENTRY_NODE1_PASSWORD",
        "X_TRUSTSTORE_PASSWORD", "X_E2E_USERNAME", "X_E2E_PASSWORD"})
    void refusesALoginKindAsNameOrSuffix(String value) {
        assertRefused(value);
    }

    @Test
    void theRefusalNeverEchoesTheInput() {
        // a caller may pass the secret itself instead of the name of its entry
        ToolErrorException refused = catchThrowableOfType(ToolErrorException.class,
            () -> new SecretEntryName("s3cret-Value-0001"));

        assertThat(refused.error().toString()).doesNotContain("s3cret-Value-0001");
    }

    private static void assertRefused(String value) {
        ToolErrorException refused = catchThrowableOfType(ToolErrorException.class,
            () -> new SecretEntryName(value));

        assertThat(refused).isNotNull();
        assertThat(refused.error().code()).isEqualTo(ErrorCode.INVALID_INPUT);
    }
}
