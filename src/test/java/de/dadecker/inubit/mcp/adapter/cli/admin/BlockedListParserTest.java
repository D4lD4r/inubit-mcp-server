package de.dadecker.inubit.mcp.adapter.cli.admin;

import static de.dadecker.inubit.mcp.adapter.cli.admin.AdminCliFixtures.answer;
import static de.dadecker.inubit.mcp.adapter.cli.admin.AdminCliFixtures.assertUnknown;
import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * T071 (feature 022, US5): the answer of `process listBlocked` as recorded on 8.1.17 (T069,
 * `admin-runtime-list-blocked`): a heading and one process id per line.
 */
class BlockedListParserTest {

    private static final String HEADING = "Processes currently blocked:";

    @Test
    void theRecordedAnswerIsOneProcessPerLineInItsOrder() {
        assertThat(BlockedListParser.parse(answer("admin-runtime-list-blocked")))
            .containsExactly(BlockedProcess.of("100000002"), BlockedProcess.of("100000001"));
    }

    @Test
    void theHeadingAloneIsNoProcess() {
        assertThat(BlockedListParser.parse(List.of(HEADING + " "))).isEmpty();
    }

    @Test
    void anUnknownAnswerIsUnexpectedAndNeverGuessed() {
        assertUnknown(() -> BlockedListParser.parse(List.of()));
        assertUnknown(() -> BlockedListParser.parse(List.of("100000001")));
        assertUnknown(() -> BlockedListParser.parse(List.of(HEADING, "100000001 Waiting")));
        assertUnknown(() -> BlockedListParser.parse(List.of(HEADING, "0")));
    }

    @Test
    void theExcerptShowsTheUnknownAnswerWithSecretsMasked() {
        String error = assertUnknown(() -> BlockedListParser.parse(
            List.of(HEADING, TestSecrets.FREE_TEXT_SECRETS))).toString();

        TestSecrets.assertNoLeak(error);
    }
}
