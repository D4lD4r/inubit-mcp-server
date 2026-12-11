package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.RawOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Writes the raw StartCLI output of an import call that printed no readable protocol to
 * {@code .reports/<fileName>} below the workspace root (feature 028, research D-4, FR-009, FR-010,
 * contracts/protocol-missing.md §3).
 *
 * <p>The file holds a header line with the reason, then the stdout section and the stderr section,
 * each under its label; an empty stream is written as {@code (empty)}. Both sections together keep
 * at most 65 536 bytes (UTF-8): each stream gets 32 768, and the share one stream does not use goes
 * to the other. A cut section ends with {@code [truncated: <original> bytes, <kept> bytes kept]};
 * cuts fall on a character boundary. The output is masked by the CLI adapter before it gets here.
 */
public final class RawOutputReport {

    /** Where the raw output went: the relative path of the file, or why it could not be kept. */
    public sealed interface Written {

        /** @param relativePath the file's path relative to the workspace root */
        record Kept(String relativePath) implements Written {

            public Kept {
                Objects.requireNonNull(relativePath, "relativePath");
            }
        }

        /** @param why why the file could not be written; never contains the output */
        record NotKept(String why) implements Written {

            public NotKept {
                Objects.requireNonNull(why, "why");
            }
        }
    }

    private static final String REPORTS = ".reports";
    private static final int LIMIT = 65_536;
    private static final int HALF = LIMIT / 2;

    private final Path root;

    /** @param root the workspace root; files go to {@code <root>/.reports/} */
    public RawOutputReport(Path root) {
        this.root = Objects.requireNonNull(root, "root");
    }

    /**
     * Formats {@code output} and writes it to {@code .reports/<fileName>}, replacing a file of that
     * name. Never throws: a failure is returned as {@link Written.NotKept} (FR-010).
     */
    public Written write(String fileName, String reason, RawOutput output) {
        try {
            Path file = root.resolve(REPORTS).resolve(fileName);
            Files.createDirectories(file.getParent());
            Files.writeString(file, format(reason, output), StandardCharsets.UTF_8);
            return new Written.Kept(REPORTS + "/" + fileName);
        } catch (IOException | RuntimeException e) {
            return new Written.NotKept(e.getMessage() == null
                ? e.getClass().getSimpleName()
                : e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /** The content of the file: header, stdout section, stderr section. */
    static String format(String reason, RawOutput output) {
        byte[] stdout = output.stdout().getBytes(StandardCharsets.UTF_8);
        byte[] stderr = output.stderr().getBytes(StandardCharsets.UTF_8);
        StringBuilder text = new StringBuilder()
            .append("StartCLI printed no readable import protocol: ").append(reason).append('\n');
        section(text, "stdout", stdout, LIMIT - Math.min(stderr.length, HALF));
        section(text, "stderr", stderr, LIMIT - Math.min(stdout.length, HALF));
        return text.toString();
    }

    private static void section(StringBuilder text, String label, byte[] bytes, int budget) {
        text.append("--- ").append(label).append(" ---\n");
        if (bytes.length == 0) {
            text.append("(empty)\n");
            return;
        }
        int kept = Math.min(bytes.length, budget);
        while (kept < bytes.length && kept > 0 && (bytes[kept] & 0xC0) == 0x80) {
            kept--; // a UTF-8 continuation byte: the cut would split a character
        }
        text.append(new String(bytes, 0, kept, StandardCharsets.UTF_8));
        if (text.charAt(text.length() - 1) != '\n') {
            text.append('\n');
        }
        if (kept < bytes.length) {
            text.append("[truncated: ").append(bytes.length).append(" bytes, ").append(kept)
                .append(" bytes kept]\n");
        }
    }
}
