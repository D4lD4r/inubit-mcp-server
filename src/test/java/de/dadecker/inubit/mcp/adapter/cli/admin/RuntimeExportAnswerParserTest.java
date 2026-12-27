package de.dadecker.inubit.mcp.adapter.cli.admin;

import static de.dadecker.inubit.mcp.adapter.cli.admin.AdminCliFixtures.answer;
import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * T071 (feature 022, US5): the answer of `process export` as recorded on 8.1.17 (T069,
 * `admin-runtime-export*`); an answer without a readable operation id is a result of its own.
 */
class RuntimeExportAnswerParserTest {

    private static final String PATH =
        "/opt/inubit/server/process_engine/../ibis_root/ibis_data/backup/l22a.zip";

    @Test
    void theRecordedAnswerNamesTheOperationIdTheHostAndThePath() {
        RuntimeExport export = parse(answer("admin-runtime-export"));

        assertThat(export.operationId()).contains("11111111-2222-4333-8444-555555555501");
        assertThat(export.host()).contains("inubit-dev-1");
        assertThat(export.fileName()).isEqualTo("l22a.zip");
        assertThat(export.archivePath()).contains(PATH);
    }

    /** INUBIT overwrites an existing archive and says nothing about it (L-23). */
    @Test
    void theAnswerForAnExistingArchiveNameHasTheSameForm() {
        assertThat(parse(answer("admin-runtime-export-existing-name")).operationId())
            .contains("11111111-2222-4333-8444-555555555502");
    }

    @Test
    void anAnswerWithoutAReadableOperationIdIsAResultWithoutOne() {
        for (List<String> block : List.of(
            List.<String>of(),
            List.of("Something else"),
            List.of("node: inubit-dev-1", "Operation ID is: not-a-uuid"),
            List.of("Operation ID is: 11111111-2222-4333-8444-555555555501",
                "Operation ID is: 11111111-2222-4333-8444-555555555502"))) {
            RuntimeExport export = parse(block);

            assertThat(export.operationId()).as("%s", block).isEmpty();
            assertThat(export.fileName()).isEqualTo("l22a.zip");
        }
    }

    @Test
    void theHostAndThePathAreKeptWithoutAnOperationId() {
        RuntimeExport export = parse(List.of("node: inubit-dev-1", "file path: " + PATH));

        assertThat(export.host()).contains("inubit-dev-1");
        assertThat(export.archivePath()).contains(PATH);
    }

    @Test
    void aPathOfMoreThan500CharactersIsLeftOutNotCut() {
        String longest = "/" + "a".repeat(499);

        assertThat(parse(List.of("file path: " + longest)).archivePath()).contains(longest);
        assertThat(parse(List.of("file path: " + longest + "a")).archivePath()).isEmpty();
    }

    @Test
    void aSecretInTheAnswerIsMasked() {
        RuntimeExport export = parse(List.of("node: " + TestSecrets.FREE_TEXT_SECRETS,
            "file path: /x " + TestSecrets.FREE_TEXT_SECRETS,
            TestSecrets.FREE_TEXT_SECRETS));

        TestSecrets.assertNoLeak(export.toString());
    }

    private static RuntimeExport parse(List<String> block) {
        return RuntimeExportAnswerParser.parse("l22a.zip", block);
    }
}
