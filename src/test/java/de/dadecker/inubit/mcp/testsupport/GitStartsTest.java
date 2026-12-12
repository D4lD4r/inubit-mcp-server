package de.dadecker.inubit.mcp.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher.LaunchSpec;
import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher.LaunchedProcess;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The counts of {@link GitStarts} (data-model.md, Git start count). Each test counts on its own
 * {@link GitStarts.Counts}, so no fake class or template reaches the JVM-wide state that is
 * written as the report. Only {@code run} and {@code pid} are read from the static facade.
 */
class GitStartsTest {

    private static final LaunchSpec GIT_STATUS =
        new LaunchSpec(List.of("git", "status"), Map.of(), Path.of("."));

    private final GitStarts.Counts state = new GitStarts.Counts();

    @Test
    void countedLauncherDelegatesEachLaunchUnchanged() throws IOException {
        RecordingLauncher delegate = new RecordingLauncher();
        ProcessLauncher counted = state.counting(delegate);
        state.enterClass("test.DelegatesClass");
        LaunchSpec second = new LaunchSpec(List.of("git", "log"), Map.of("A", "b"), Path.of("x"));

        LaunchedProcess first = counted.launch(GIT_STATUS);
        LaunchedProcess other = counted.launch(second);

        assertThat(delegate.specs).containsExactly(GIT_STATUS, second);
        assertThat(first).isSameAs(delegate.process);
        assertThat(other).isSameAs(delegate.process);
    }

    @Test
    void everyLaunchIsAddedToTheCurrentClass() throws IOException {
        ProcessLauncher counted = state.counting(new RecordingLauncher());
        state.enterClass("test.CountedClass");

        counted.launch(GIT_STATUS);
        counted.launch(GIT_STATUS);
        counted.launch(GIT_STATUS);

        assertThat(state.counts()).containsEntry("test.CountedClass", 3);
    }

    @Test
    void aClassWithoutStartsIsPresentWithZero() {
        state.enterClass("test.QuietClass");

        assertThat(state.counts()).containsEntry("test.QuietClass", 0);
    }

    @Test
    void startsAreAttributedToTheClassThatIsCurrentWhenTheyHappen() throws IOException {
        ProcessLauncher counted = state.counting(new RecordingLauncher());

        state.enterClass("test.FirstClass");
        counted.launch(GIT_STATUS);
        state.enterClass("test.SecondClass");
        counted.launch(GIT_STATUS);
        counted.launch(GIT_STATUS);

        assertThat(state.counts())
            .containsEntry("test.FirstClass", 1)
            .containsEntry("test.SecondClass", 2);
    }

    @Test
    void startsInsideATemplateGoToTheTemplateAndNotToTheClass() throws Exception {
        ProcessLauncher counted = state.counting(new RecordingLauncher());
        state.enterClass("test.TemplateUserClass");
        counted.launch(GIT_STATUS);

        state.template("test-template", () -> {
            counted.launch(GIT_STATUS);
            counted.launch(GIT_STATUS);
            return null;
        });
        counted.launch(GIT_STATUS);

        assertThat(state.templates()).containsEntry("test-template", 2);
        assertThat(state.counts()).containsEntry("test.TemplateUserClass", 2);
    }

    @Test
    void templateReturnsTheResultOfItsAction() throws Exception {
        String result = state.template("test-template-result", () -> "prepared");

        assertThat(result).isEqualTo("prepared");
    }

    @Test
    void templateStartsAreCountedAgainWhenTheTemplateRunsAgain() throws Exception {
        ProcessLauncher counted = state.counting(new RecordingLauncher());

        state.template("test-template-twice", () -> counted.launch(GIT_STATUS));
        state.template("test-template-twice", () -> counted.launch(GIT_STATUS));

        assertThat(state.templates()).containsEntry("test-template-twice", 2);
    }

    @Test
    void attributionReturnsToTheClassAfterATemplateThatFails() throws IOException {
        ProcessLauncher counted = state.counting(new RecordingLauncher());
        state.enterClass("test.AfterFailureClass");

        try {
            state.template("test-template-failing", () -> {
                counted.launch(GIT_STATUS);
                throw new IllegalStateException("preparation failed");
            });
        } catch (Exception expected) {
            assertThat(expected).isInstanceOf(IllegalStateException.class);
        }
        counted.launch(GIT_STATUS);

        assertThat(state.templates()).containsEntry("test-template-failing", 1);
        assertThat(state.counts()).containsEntry("test.AfterFailureClass", 1);
    }

    @Test
    void startsOutsideAClassContextAreUnattributed() throws IOException {
        ProcessLauncher counted = state.counting(new RecordingLauncher());
        state.leaveClass();
        int before = state.unattributed();
        Map<String, Integer> countsBefore = state.counts();

        counted.launch(GIT_STATUS);
        counted.launch(GIT_STATUS);

        assertThat(state.unattributed()).isEqualTo(before + 2);
        assertThat(state.counts()).isEqualTo(countsBefore);
    }

    @Test
    void countsReturnedEarlierDoNotChangeLater() throws IOException {
        ProcessLauncher counted = state.counting(new RecordingLauncher());
        state.enterClass("test.SnapshotClass");
        Map<String, Integer> snapshot = state.counts();

        counted.launch(GIT_STATUS);

        assertThat(snapshot).containsEntry("test.SnapshotClass", 0);
        assertThat(state.counts()).containsEntry("test.SnapshotClass", 1);
    }

    @Test
    void runComesFromTheSystemProperty() {
        String previous = System.getProperty("gitStarts.run");
        System.setProperty("gitStarts.run", "serial");
        try {
            assertThat(GitStarts.run()).isEqualTo("serial");
        } finally {
            restoreProperty("gitStarts.run", previous);
        }
    }

    @Test
    void pidIsTheProcessIdOfTheTestJvm() {
        assertThat(GitStarts.pid()).isEqualTo(ProcessHandle.current().pid());
    }

    @Test
    void concurrentLaunchesAreAllCounted() throws Exception {
        int threads = 8;
        int launchesPerThread = 500;
        ProcessLauncher counted = state.counting(new RecordingLauncher());
        state.enterClass("test.ConcurrentClass");
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> done = new ArrayList<>();
            for (int thread = 0; thread < threads; thread++) {
                done.add(pool.submit(() -> {
                    go.await();
                    for (int launch = 0; launch < launchesPerThread; launch++) {
                        counted.launch(GIT_STATUS);
                    }
                    return null;
                }));
            }
            go.countDown();
            for (Future<?> future : done) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(state.counts()).containsEntry("test.ConcurrentClass", threads * launchesPerThread);
    }

    @Test
    void testGitAddsOneStartAndReturnsGitsOutput(@TempDir Path repository) throws Exception {
        long before = totalStarts();

        String output = TestGit.run(repository, "init", "--quiet");
        String version = TestGit.run(repository, "--version");

        assertThat(totalStarts()).isEqualTo(before + 2);
        assertThat(output).isEmpty();
        assertThat(version).startsWith("git version");
        assertThat(repository.resolve(".git")).isDirectory();
    }

    @Test
    void testGitRunsInTheGivenDirectoryAndMergesErrorOutput(@TempDir Path repository)
        throws Exception {
        TestGit.run(repository, "init", "--quiet");
        Files.writeString(repository.resolve("a.txt"), "x");

        String status = TestGit.run(repository, "status", "--short");
        String untracked = TestGit.run(repository, "rev-parse", "--is-inside-work-tree");

        assertThat(status).isEqualTo("?? a.txt\n");
        assertThat(untracked).isEqualTo("true\n");
    }

    @Test
    void testGitIgnoresSystemAndGlobalConfiguration(@TempDir Path repository) throws Exception {
        TestGit.run(repository, "init", "--quiet");

        String globalValue = TestGit.run(repository, "config", "--show-origin", "--list");

        assertThat(globalValue).doesNotContain("file:/etc/gitconfig")
            .doesNotContain(".gitconfig");
    }

    @Test
    void testGitFailsTheTestOnANonZeroExitAndStillCountsTheStart(@TempDir Path repository) {
        long before = totalStarts();

        assertThatThrownBy(() -> TestGit.run(repository, "rev-parse", "HEAD"))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("git rev-parse HEAD");

        assertThat(totalStarts()).isEqualTo(before + 1);
    }

    @Test
    void testGitRunBytesKeepsEveryByteAndReturnsTheExitCodeWithoutFailing(@TempDir Path repository)
        throws Exception {
        byte[] content = {(byte) 0xC3, (byte) 0x28, (byte) 0xFF};
        TestGit.run(repository, "init", "--quiet");
        Files.write(repository.resolve("b.bin"), content);
        TestGit.run(repository, "add", "b.bin");
        TestGit.run(repository, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q",
            "-m", "x");
        long before = totalStarts();

        TestGit.Result objects = TestGit.runBytes(repository, "cat-file", "--batch-all-objects",
            "--batch");
        TestGit.Result failed = TestGit.runBytes(repository, "rev-parse", "HEAD~5");

        assertThat(totalStarts()).isEqualTo(before + 2);
        assertThat(objects.exitCode()).isZero();
        assertThat(objects.output()).contains(new String(content, StandardCharsets.ISO_8859_1));
        assertThat(failed.exitCode()).isNotZero();
    }

    @Test
    void testGitRunIfPossibleReturnsStdoutWithoutStderrAndCountsOneStart(@TempDir Path repository)
        throws Exception {
        TestGit.run(repository, "init", "--quiet");
        Files.writeString(repository.resolve("a.txt"), "x");
        long before = totalStarts();

        Optional<byte[]> files = TestGit.runIfPossible(repository, "ls-files", "-z", "--others");

        assertThat(totalStarts()).isEqualTo(before + 1);
        assertThat(files).hasValueSatisfying(bytes ->
            assertThat(new String(bytes, StandardCharsets.UTF_8)).isEqualTo("a.txt\0"));
    }

    @Test
    void testGitRunIfPossibleIsEmptyOnANonZeroExit(@TempDir Path directory) throws Exception {
        long before = totalStarts();

        Optional<byte[]> result = TestGit.runIfPossible(directory, "rev-parse", "HEAD");

        assertThat(result).isEmpty();
        assertThat(totalStarts()).isEqualTo(before + 1);
    }

    private static long totalStarts() {
        long total = GitStarts.unattributed();
        for (int count : GitStarts.counts().values()) {
            total += count;
        }
        for (int count : GitStarts.templates().values()) {
            total += count;
        }
        return total;
    }

    private static void restoreProperty(String key, String previous) {
        if (previous == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, previous);
        }
    }

    /** Records every spec and answers with one stand-in process; thread-safe. */
    private static final class RecordingLauncher implements ProcessLauncher {

        final LaunchedProcess process = (LaunchedProcess) Proxy.newProxyInstance(
            GitStartsTest.class.getClassLoader(), new Class<?>[] {LaunchedProcess.class},
            (proxy, method, args) -> {
                throw new UnsupportedOperationException(method.getName());
            });
        final List<LaunchSpec> specs = Collections.synchronizedList(new ArrayList<>());

        @Override
        public LaunchedProcess launch(LaunchSpec spec) {
            specs.add(spec);
            return process;
        }
    }
}
