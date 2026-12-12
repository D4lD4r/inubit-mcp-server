package de.dadecker.inubit.mcp.testsupport;

import java.io.IOException;
import java.nio.file.Path;

/** Stub so that GitStartsReportTest fails by behaviour; T006 replaces it (research D-2). */
final class GitStartsReport {

    private GitStartsReport() {
    }

    static Path file(Path targetDir, String run, long pid) {
        return targetDir;
    }

    static String render(GitStarts.Counts state) {
        return "";
    }

    static void write(Path file, GitStarts.Counts state) throws IOException {
    }
}
