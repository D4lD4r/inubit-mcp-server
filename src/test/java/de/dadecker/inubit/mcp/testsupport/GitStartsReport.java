package de.dadecker.inubit.mcp.testsupport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/** Renders and writes the git-starts report of one test JVM (research D-2). */
final class GitStartsReport {

    private static final String HEADER = "# git starts through launchers created in test code; "
        + "git starts of GitCli instances built by production Wiring are not counted (FR-006)";

    private GitStartsReport() {
    }

    static Path file(Path targetDir, String run, long pid) {
        return targetDir.resolve("git-starts").resolve(run + "-" + pid + ".txt");
    }

    static String render(GitStarts.Counts state) {
        StringBuilder report = new StringBuilder(HEADER).append('\n');
        appendLines(report, "", state.counts());
        appendLines(report, "template:", state.templates());
        if (state.unattributed() > 0) {
            report.append("unattributed ").append(state.unattributed()).append('\n');
        }
        return report.toString();
    }

    /** Replaces the whole file: written beside it, then moved over the old one. */
    static void write(Path file, GitStarts.Counts state) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            Files.writeString(temporary, render(state), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void appendLines(StringBuilder report, String prefix, Map<String, Integer> counts) {
        counts.forEach((name, count) ->
            report.append(prefix).append(name).append(' ').append(count).append('\n'));
    }
}
