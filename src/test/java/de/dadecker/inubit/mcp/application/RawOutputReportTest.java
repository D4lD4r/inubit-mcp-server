package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.dadecker.inubit.mcp.application.RawOutputReport.Written;
import de.dadecker.inubit.mcp.domain.model.RawOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Feature 028 T007 (research D-4, FR-009, FR-010, contracts/protocol-missing.md §3): the
 * raw-output file of an import call without a readable StartCLI protocol – header, stdout and
 * stderr sections, a 64 KiB limit shared by both streams with markers on the cut, and a write
 * that never throws.
 */
class RawOutputReportTest {

    private static final String REASON = "no import protocol found in the output";
    private static final String HEADER = "StartCLI printed no readable import protocol: " + REASON;
    private static final Pattern MARKER =
        Pattern.compile("^\\[truncated: (\\d+) bytes, (\\d+) bytes kept]$", Pattern.MULTILINE);
    private static final char REPLACEMENT = 0xFFFD;

    @TempDir
    Path root;

    @Test
    void theHeaderComesFirstThenStdoutThenStderr() {
        String text = RawOutputReport.format(REASON, new RawOutput("out line 1\nout line 2\n",
            "err line"));

        assertThat(text).isEqualTo(HEADER + "\n"
            + "--- stdout ---\n"
            + "out line 1\nout line 2\n"
            + "--- stderr ---\n"
            + "err line\n");
    }

    @Test
    void anEmptyStreamIsWrittenAsEmpty() {
        String text = RawOutputReport.format(REASON, new RawOutput("", ""));

        assertThat(text).isEqualTo(HEADER + "\n"
            + "--- stdout ---\n"
            + "(empty)\n"
            + "--- stderr ---\n"
            + "(empty)\n");
    }

    @Test
    void stdoutAloneAbove64KiBGetsTheShareAShortStderrDoesNotUse() {
        String stdout = "a".repeat(70_000);
        String stderr = "short error";

        String text = RawOutputReport.format(REASON, new RawOutput(stdout, stderr));

        int kept = 65_536 - stderr.length();
        assertThat(section(text, "stdout")).isEqualTo("a".repeat(kept) + "\n"
            + "[truncated: 70000 bytes, " + kept + " bytes kept]\n");
        assertThat(section(text, "stderr")).isEqualTo(stderr + "\n");
        assertThat(markers(text)).isEqualTo(1);
    }

    @Test
    void bothStreamsAbove32KiBAreCutToHalfEachWithTwoMarkers() {
        String stdout = "O".repeat(40_000);
        String stderr = "E".repeat(50_000);

        String text = RawOutputReport.format(REASON, new RawOutput(stdout, stderr));

        assertThat(section(text, "stdout")).isEqualTo("O".repeat(32_768) + "\n"
            + "[truncated: 40000 bytes, 32768 bytes kept]\n");
        assertThat(section(text, "stderr")).isEqualTo("E".repeat(32_768) + "\n"
            + "[truncated: 50000 bytes, 32768 bytes kept]\n");
        assertThat(markers(text)).isEqualTo(2);
        // Header, labels and markers contain no capital O or E: these count the kept output.
        long output = text.chars().filter(c -> c == 'O' || c == 'E').count();
        assertThat(output).isLessThanOrEqualTo(65_536);
    }

    @Test
    void stdoutAbove32KiBIsKeptWhenStderrLeavesRoom() {
        String stdout = "o".repeat(48_000);
        String stderr = "e".repeat(10_000);

        String text = RawOutputReport.format(REASON, new RawOutput(stdout, stderr));

        assertThat(section(text, "stdout")).isEqualTo(stdout + "\n");
        assertThat(section(text, "stderr")).isEqualTo(stderr + "\n");
        assertThat(markers(text)).isZero();
    }

    @Test
    void aCutNeverSplitsAMultiByteCharacter() {
        // 32 767 ASCII bytes, then a 3-byte character that crosses the 32 768-byte limit.
        String stdout = "a".repeat(32_767) + "€" + "b".repeat(10);
        String stderr = "e".repeat(40_000);

        String text = RawOutputReport.format(REASON, new RawOutput(stdout, stderr));

        assertThat(section(text, "stdout")).isEqualTo("a".repeat(32_767) + "\n"
            + "[truncated: 32780 bytes, 32767 bytes kept]\n");
        assertThat(text).doesNotContain(String.valueOf(REPLACEMENT));
    }

    @Test
    void theMarkerGivesTheOriginalAndTheKeptSizeInUtf8Bytes() {
        // 20 000 two-byte characters: 40 000 bytes, cut to 32 768 bytes (16 384 characters).
        String stdout = "ä".repeat(20_000);
        String stderr = "e".repeat(40_000);

        String text = RawOutputReport.format(REASON, new RawOutput(stdout, stderr));

        Matcher marker = MARKER.matcher(section(text, "stdout"));
        assertThat(marker.find()).isTrue();
        assertThat(marker.group(1)).isEqualTo("40000");
        assertThat(marker.group(2)).isEqualTo("32768");
        assertThat(section(text, "stdout")).startsWith("ä".repeat(16_384) + "\n[truncated");
    }

    @Test
    void writePutsTheFileBelowReportsAndReturnsItsRelativePath() throws IOException {
        RawOutput output = new RawOutput("out", "err");

        Written written = new RawOutputReport(root).write("cli-output-1-import.txt", REASON, output);

        assertThat(written).isEqualTo(new Written.Kept(".reports/cli-output-1-import.txt"));
        assertThat(Files.readString(root.resolve(".reports/cli-output-1-import.txt"),
            StandardCharsets.UTF_8)).isEqualTo(RawOutputReport.format(REASON, output));
    }

    @Test
    void aWriteIntoAReadOnlyFolderReturnsNotKeptAndDoesNotThrow() throws IOException {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
        Path reports = Files.createDirectory(root.resolve(".reports"));
        Files.setPosixFilePermissions(reports, PosixFilePermissions.fromString("r-xr-xr-x"));
        try {
            Written written = new RawOutputReport(root)
                .write("cli-output-1-import.txt", REASON, new RawOutput("secret-free out", "err"));

            assertThat(written).isInstanceOf(Written.NotKept.class);
            assertThat(((Written.NotKept) written).why()).isNotBlank()
                .doesNotContain("secret-free out");
            assertThat(reports.resolve("cli-output-1-import.txt")).doesNotExist();
        } finally {
            Files.setPosixFilePermissions(reports, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    /** The lines of one section, from the line after its label up to the next label or the end. */
    private static String section(String text, String stream) {
        String label = "--- " + stream + " ---\n";
        int start = text.indexOf(label) + label.length();
        int end = text.indexOf("--- stderr ---\n", start);
        return text.substring(start, end < 0 ? text.length() : end);
    }

    private static long markers(String text) {
        return MARKER.matcher(text).results().count();
    }
}
