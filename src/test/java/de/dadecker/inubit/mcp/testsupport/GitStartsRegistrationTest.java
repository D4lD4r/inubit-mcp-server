package de.dadecker.inubit.mcp.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The extension is auto-detected, so a class without {@code @ExtendWith} is registered at 0 starts. */
class GitStartsRegistrationTest {

    @Test
    void extensionRegistersThisClassWithoutExtendWith() {
        assertThat(GitStarts.counts()).containsKey(GitStartsRegistrationTest.class.getName());
    }
}
