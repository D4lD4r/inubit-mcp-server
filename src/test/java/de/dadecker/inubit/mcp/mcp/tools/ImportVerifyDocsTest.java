package de.dadecker.inubit.mcp.mcp.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * T009 (feature 029, FR-010): docs/tools.md lists the changes that the verification of
 * {@code import_artifacts} accepts for new modules (contracts/verify-report.md §4), says that they
 * hold for a retry without an export in between and that a secret value cannot be compared; the
 * CHANGELOG names the fix.
 */
class ImportVerifyDocsTest {

    private static final Path TOOLS = Path.of("docs/tools.md");
    private static final Path CHANGELOG = Path.of("CHANGELOG.md");

    /** The text with quote markers and line breaks folded into single spaces. */
    private static String folded(Path file) throws IOException {
        return Files.readString(file).replaceAll("\\n> ?", " ").replaceAll("\\s+", " ");
    }

    /** The folded part of {@code file} from {@code heading} up to the next heading. */
    private static String section(Path file, String heading) throws IOException {
        String text = folded(file);
        assertThat(text).contains(heading);
        String rest = text.substring(text.indexOf(heading) + heading.length());
        int end = rest.indexOf(" ##");
        return end < 0 ? rest : rest.substring(0, end);
    }

    private static String importArtifacts() throws IOException {
        return section(TOOLS, "## `import_artifacts`");
    }

    @Test
    void theImportSectionListsTheAcceptedChangesOfNewModules() throws IOException {
        assertThat(importArtifacts()).contains(
            "**What INUBIT adds to a new module**",
            "new in the workspace (no exported state)",
            "a `<WorkflowName>` in `index.xml`, naming a workflow of the import that uses the"
                + " module",
            "`encrypted=\"true\"` on a `type=\"Password\"` property that was sent with a plain"
                + " value",
            "the `${secret:…}` placeholder in place of an embedded `type=\"KeyStore\"` value",
            "Every other difference fails the verification as before");
    }

    @Test
    void theImportSectionLimitsOnlyTheFirstTwoChangesToNewModules() throws IOException {
        assertThat(importArtifacts()).contains(
            "so do the first two changes in a module with an exported state",
            "the keystore placeholder is accepted for every module, as before",
            "`set_active` and `restore_backup` accept neither of the first two changes");
    }

    @Test
    void theImportSectionSaysThatTheChangesHoldForARetryWithoutAnExport() throws IOException {
        assertThat(importArtifacts()).contains(
            "The accepted changes also hold for a retry with the same files, without an export in between");
    }

    @Test
    void theImportSectionSaysThatSecretValuesCannotBeCompared() throws IOException {
        assertThat(importArtifacts()).contains(
            "cannot compare a password or keystore value, because a re-export never shows it");
    }

    @Test
    void theVerifyStepOfTheDevelopmentToolsPointsToTheAcceptedChanges() throws IOException {
        assertThat(section(TOOLS, "## Development on a development stage (feature 004)"))
            .contains("what INUBIT adds to a new module is accepted"
                + " ([`import_artifacts`](#import_artifacts))");
    }

    @Test
    void theChangelogNamesTheFix() throws IOException {
        String text = folded(CHANGELOG);
        String unreleased = text.substring(text.indexOf("## [Unreleased]"),
            text.indexOf("## [0.11.2]"));

        assertThat(unreleased).contains(
            "no longer answers `VERIFY_MISMATCH` for new modules",
            "`<WorkflowName>`", "`encrypted=\"true\"`");
    }
}
