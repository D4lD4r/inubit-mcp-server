package de.dadecker.inubit.mcp.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Template repositories (data-model.md, Template repository; research D-5, D-6). Real git; every
 * test uses its own template name, because the templates live once per JVM.
 */
class GitTemplatesTest {

    private static final String LOG_FORMAT = "--format=%s%n%b%n%(trailers)%n--end--";

    @TempDir
    Path temp;

    private final String name = "test-" + UUID.randomUUID();

    @Test
    void preparesOncePerNameAndCopiesEveryTime() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        GitTemplates.Preparation counting = directory -> {
            runs.incrementAndGet();
            prepareRepository(directory);
        };

        GitTemplates.copy(name, counting, Files.createDirectory(temp.resolve("one")));
        GitTemplates.copy(name, counting, Files.createDirectory(temp.resolve("two")));

        assertThat(runs).hasValue(1);
    }

    @Test
    void twoThreadsAskingAtOncePrepareOnce() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        CountDownLatch preparing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        GitTemplates.Preparation slow = directory -> {
            runs.incrementAndGet();
            preparing.countDown();
            release.await();
            prepareRepository(directory);
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> copyTo("first", slow));
            assertThat(preparing.await(30, TimeUnit.SECONDS)).isTrue();
            Future<?> second = pool.submit(() -> copyTo("second", slow));
            TimeUnit.MILLISECONDS.sleep(200);
            release.countDown();

            first.get(60, TimeUnit.SECONDS);
            second.get(60, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(runs).hasValue(1);
        assertThat(temp.resolve("first/a.txt")).exists();
        assertThat(temp.resolve("second/a.txt")).exists();
    }

    @Test
    void failedPreparationFailsTheAskingTestAndIsRetriedByTheNext() throws Exception {
        GitTemplates.Preparation failing = directory -> {
            Files.writeString(directory.resolve("half-done.txt"), "x");
            throw new IllegalStateException("preparation broke");
        };
        AtomicInteger retries = new AtomicInteger();
        GitTemplates.Preparation working = directory -> {
            retries.incrementAndGet();
            assertThat(directory).isEmptyDirectory();
            prepareRepository(directory);
        };

        assertThatThrownBy(() -> GitTemplates.copy(name, failing, Files.createDirectory(temp.resolve("bad"))))
            .hasMessageContaining("preparation broke");
        Path copy = Files.createDirectory(temp.resolve("good"));
        GitTemplates.copy(name, working, copy);

        assertThat(retries).hasValue(1);
        assertThat(copy.resolve("a.txt")).exists();
        assertThat(copy.resolve("half-done.txt")).doesNotExist();
    }

    @Test
    void copyEqualsFreshPreparation() throws Exception {
        Path fresh = Files.createDirectory(temp.resolve("fresh"));
        prepareRepository(fresh);
        Path copy = Files.createDirectory(temp.resolve("copy"));

        GitTemplates.copy(name, GitTemplatesTest::prepareRepository, copy);

        assertThat(filesOutsideGit(copy)).isEqualTo(filesOutsideGit(fresh));
        assertThat(TestGit.run(copy, "log", LOG_FORMAT)).isEqualTo(TestGit.run(fresh, "log", LOG_FORMAT));
        assertThat(TestGit.run(copy, "status", "--porcelain=v1"))
            .isEqualTo(TestGit.run(fresh, "status", "--porcelain=v1"))
            .isNotBlank();
        assertThat(TestGit.run(copy, "log", LOG_FORMAT)).contains("Server-State: abc123");
    }

    @Test
    void twoCopiesAreIndependent() throws Exception {
        Path one = Files.createDirectory(temp.resolve("one"));
        Path two = Files.createDirectory(temp.resolve("two"));
        GitTemplates.copy(name, GitTemplatesTest::prepareRepository, one);
        GitTemplates.copy(name, GitTemplatesTest::prepareRepository, two);

        Files.writeString(one.resolve("only-in-one.txt"), "x");
        commitAll(one, "second commit");

        assertThat(TestGit.run(one, "log", "--format=%s")).contains("second commit");
        assertThat(TestGit.run(two, "log", "--format=%s")).doesNotContain("second commit");
        assertThat(two.resolve("only-in-one.txt")).doesNotExist();
    }

    @Test
    void templateIsUnchangedAfterATestCommitsInItsCopy() throws Exception {
        Path copy = Files.createDirectory(temp.resolve("copy"));
        GitTemplates.copy(name, GitTemplatesTest::prepareRepository, copy);
        Path template = GitTemplates.directory(name);
        assertThat(template.toString().replace('\\', '/'))
            .contains("/target/git-templates/" + ProcessHandle.current().pid() + "-");
        Map<String, String> filesBefore = filesOutsideGit(template);
        String logBefore = TestGit.run(template, "log", LOG_FORMAT);
        String statusBefore = TestGit.run(template, "--no-optional-locks", "status", "--porcelain=v1");

        Files.writeString(copy.resolve("a.txt"), "changed in the copy");
        commitAll(copy, "commit in the copy");

        assertThat(filesOutsideGit(template)).isEqualTo(filesBefore);
        assertThat(TestGit.run(template, "log", LOG_FORMAT)).isEqualTo(logBefore);
        assertThat(TestGit.run(template, "--no-optional-locks", "status", "--porcelain=v1"))
            .isEqualTo(statusBefore);
    }

    @Test
    void copyHasNoReadOnlyFilesAndCanBeDeleted() throws Exception {
        GitTemplates.Preparation withReadOnlyFile = directory -> {
            prepareRepository(directory);
            Path locked = Files.writeString(directory.resolve("locked.txt"), "x");
            assertThat(locked.toFile().setReadOnly()).isTrue();
        };
        Path copy = Files.createDirectory(temp.resolve("copy"));

        GitTemplates.copy(name, withReadOnlyFile, copy);

        try (Stream<Path> files = Files.walk(copy)) {
            assertThat(files.filter(Files::isRegularFile)).allMatch(Files::isWritable);
        }
        deleteTree(copy);
        assertThat(copy).doesNotExist();
    }

    @Test
    void preparationStartsCountOnTheTemplateLine() throws Exception {
        GitTemplates.copy(name, GitTemplatesTest::prepareRepository, Files.createDirectory(temp.resolve("one")));
        GitTemplates.copy(name, GitTemplatesTest::prepareRepository, Files.createDirectory(temp.resolve("two")));

        assertThat(GitStarts.templates()).containsEntry(name, PREPARATION_GIT_STARTS);
    }

    private static final int PREPARATION_GIT_STARTS = 3;

    private void copyTo(String directoryName, GitTemplates.Preparation preparation) {
        try {
            GitTemplates.copy(name, preparation, Files.createDirectory(temp.resolve(directoryName)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A repository with one commit (subject, body and trailer), one edited tracked file and one
     * untracked file. Exactly {@link #PREPARATION_GIT_STARTS} git starts (init, add, commit).
     */
    private static void prepareRepository(Path directory) throws IOException {
        TestGit.run(directory, "init", "-q");
        Files.writeString(directory.resolve("a.txt"), "first\n");
        Files.createDirectories(directory.resolve("sub"));
        Files.writeString(directory.resolve("sub/b.txt"), "second\n");
        commitAll(directory, "export dev/jdoe: repository", "Details of the export",
            "Server-State: abc123");
        Files.writeString(directory.resolve("a.txt"), "edited after the commit\n");
        Files.writeString(directory.resolve("untracked.txt"), "new\n");
    }

    private static void commitAll(Path directory, String... messageParagraphs) throws IOException {
        TestGit.run(directory, "add", "-A");
        List<String> args = new ArrayList<>(List.of("-c", "user.name=Test",
            "-c", "user.email=test@example.org", "-c", "commit.gpgsign=false", "commit", "-q"));
        for (String paragraph : messageParagraphs) {
            args.add("-m");
            args.add(paragraph);
        }
        TestGit.run(directory, args.toArray(String[]::new));
    }

    private static Map<String, String> filesOutsideGit(Path root) throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                Path relative = root.relativize(file);
                if (!relative.startsWith(".git")) {
                    files.put(relative.toString().replace('\\', '/'),
                        new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1));
                }
            }
        }
        return files;
    }

    private static void deleteTree(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.delete(path);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
    }
}
