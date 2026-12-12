package de.dadecker.inubit.mcp.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The report of git starts (research D-2). Each test renders its own {@link GitStarts.Counts}, so
 * no fake class reaches the JVM-wide state that the extension writes.
 */
class GitStartsReportTest {

    private final GitStarts.Counts state = new GitStarts.Counts();

    @Test
    void firstLineNamesWhatIsCountedAndWhatIsNot() {
        List<String> lines = renderedLines();

        assertThat(lines.get(0))
            .startsWith("#")
            .contains("git starts")
            .contains("test code")
            .contains("GitCli")
            .contains("Wiring")
            .contains("not counted");
    }

    @Test
    void oneLineForEveryExecutedClassSortedByNameZeroIncluded() throws Exception {
        state.enterClass("test.BClass");
        state.enterClass("test.AClass");
        state.enterClass("test.QuietClass");
        state.counting(spec -> null).launch(null);
        state.enterClass("test.BClass");
        state.counting(spec -> null).launch(null);
        state.counting(spec -> null).launch(null);

        List<String> lines = renderedLines();

        assertThat(lines.subList(1, lines.size()))
            .containsExactly("test.AClass 0", "test.BClass 2", "test.QuietClass 0");
    }

    @Test
    void oneTemplateLinePerTemplateAfterTheClasses() throws Exception {
        state.enterClass("test.UserClass");
        state.template("beta", () -> {
            state.counting(spec -> null).launch(null);
            return null;
        });
        state.template("alpha", () -> {
            state.counting(spec -> null).launch(null);
            state.counting(spec -> null).launch(null);
            return null;
        });

        List<String> lines = renderedLines();

        assertThat(lines.subList(1, lines.size()))
            .containsExactly("test.UserClass 0", "template:alpha 2", "template:beta 1");
    }

    @Test
    void startsOutsideAnyClassGoOnTheUnattributedLine() throws Exception {
        state.counting(spec -> null).launch(null);

        assertThat(renderedLines()).contains("unattributed 1");
    }

    @Test
    void fileNameIsRunAndPidBelowGitStarts(@TempDir Path target) {
        Path file = GitStartsReport.file(target, "serial", 4711L);

        assertThat(file).isEqualTo(target.resolve("git-starts").resolve("serial-4711.txt"));
    }

    @Test
    void writeCreatesTheDirectoryAndTheFileHoldsTheRenderedReport(@TempDir Path target)
        throws IOException {
        state.enterClass("test.OnlyClass");
        Path file = GitStartsReport.file(target, "unit", 1L);

        GitStartsReport.write(file, state);

        assertThat(Files.readString(file, StandardCharsets.UTF_8))
            .isEqualTo(GitStartsReport.render(state))
            .contains("test.OnlyClass 0");
    }

    @Test
    void twoConsecutiveClosesLeaveOneCompleteFileWithBothClasses(@TempDir Path target)
        throws Exception {
        Path file = GitStartsReport.file(target, "unit", 1L);
        state.enterClass("test.FirstClass");
        state.counting(spec -> null).launch(null);
        GitStartsReport.write(file, state);

        state.enterClass("test.SecondClass");
        state.counting(spec -> null).launch(null);
        state.counting(spec -> null).launch(null);
        GitStartsReport.write(file, state);

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        assertThat(lines.subList(1, lines.size()))
            .containsExactly("test.FirstClass 1", "test.SecondClass 2");
        assertThat(lines).filteredOn(line -> line.startsWith("#")).hasSize(1);
        try (Stream<Path> files = Files.list(file.getParent())) {
            assertThat(files.toList()).containsExactly(file);
        }
    }

    private List<String> renderedLines() {
        return GitStartsReport.render(state).lines().toList();
    }
}
