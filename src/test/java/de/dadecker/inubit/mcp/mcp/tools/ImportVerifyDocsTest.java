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
 * T021 (contracts §2 to §4): docs/tools.md says what a verify report shows of secrets, when it
 * leaves content out, which notes it adds and where masking ends; the CHANGELOG says that reports
 * of older versions keep their content.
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

    private static String unreleasedChanges() throws IOException {
        String text = folded(CHANGELOG);
        return text.substring(text.indexOf("## [Unreleased]"), text.indexOf("## [0.11.2]"));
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
    void theImportSectionSaysThatVerifyReportsShowPlaceholders() throws IOException {
        assertThat(importArtifacts()).contains(
            "**Secrets in verify reports**",
            "show placeholders instead of secrets",
            "`${secret:<path>}`, on both sides",
            "A copy of a secret value of eight or more characters",
            "Byte counts are those of the shown content");
    }

    @Test
    void theImportSectionNamesTheToolsThatWriteMaskedReports() throws IOException {
        assertThat(importArtifacts()).contains(
            "of failed verifications of `import_artifacts`, `set_active` and `restore_backup`");
    }

    @Test
    void theImportSectionShowsTheLineOfADocumentWithoutABlock() throws IOException {
        assertThat(importArtifacts()).contains(
            "`\\ <document path>: content left out: <property path> of <module.xml path> refers to"
                + " it and is secret`");
    }

    @Test
    void theImportSectionSaysWhenAReportLeavesContentOut() throws IOException {
        assertThat(importArtifacts()).contains(
            "`\\ content left out: <reason>`",
            "the secret positions of this file cannot be determined",
            "no property of <module.xml path> refers to it",
            "masking is not supported for this file",
            "the secret positions of <module.xml path> cannot be determined",
            "<property path> of <module.xml path> refers to it and is secret");
    }

    @Test
    void theImportSectionListsTheNotesOfAReport() throws IOException {
        assertThat(importArtifacts()).contains(
            "`\\ the value of <property path> differs (not shown)`",
            "`\\ <property path>: sent as a reference to <document path>, the server shows a"
                + " placeholder`",
            "`\\ <property path>: the server shows a placeholder, the values cannot be compared`",
            "`\\ <property path>: the difference is in a masked copy of a secret`",
            "`\\ <property path>: some of the lines above belong to it`",
            "`\\ the shown content is equal; the difference is in a masked place`");
    }

    @Test
    void theImportSectionNamesTheLimitsOfMasking() throws IOException {
        assertThat(importArtifacts()).contains(
            "A value shorter than eight characters (white space not counted, XML escapes resolved)"
                + " is masked only at its secret position",
            "The search for copies is not complete: check a report before you pass it on",
            "Element, attribute and property names and file paths are never masked",
            "Reports written by older versions keep their content");
    }

    @Test
    void theVerifyReportParagraphOfTheDevelopmentToolsSaysThatSecretsAreMasked()
        throws IOException {
        assertThat(section(TOOLS, "## Development on a development stage (feature 004)"))
            .contains("with placeholders instead of secrets"
                + " ([`import_artifacts`](#import_artifacts))");
    }

    @Test
    void theChangelogSaysThatOlderReportsKeepTheirContent() throws IOException {
        assertThat(unreleasedChanges()).contains(
            "verify reports of `import_artifacts`, `set_active` and `restore_backup`",
            "placeholders instead of secrets",
            "Reports written by older versions keep their content");
    }

    @Test
    void theChangelogNamesTheFix() throws IOException {
        assertThat(unreleasedChanges()).contains(
            "no longer answers `VERIFY_MISMATCH` for new modules",
            "`<WorkflowName>`", "`encrypted=\"true\"`");
    }
}
