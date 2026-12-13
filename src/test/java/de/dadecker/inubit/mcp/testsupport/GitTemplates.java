package de.dadecker.inubit.mcp.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Template repositories (research D-5): a named repository is prepared at most once per test JVM,
 * below {@code target/git-templates/<pid>-<random>/<name>/}, and copied into each test's own
 * directory. The first preparation given for a name wins; later callers' preparations are
 * ignored. The template is never written after preparation. A shutdown hook deletes the JVM's
 * directory (FR-009).
 */
public final class GitTemplates {

    /** Fills an empty directory with the template's content; runs real git. */
    @FunctionalInterface
    public interface Preparation {
        void prepare(Path directory) throws Exception;
    }

    private static final Path JVM_DIRECTORY = Path.of("target", "git-templates",
        GitStarts.pid() + "-" + UUID.randomUUID()).toAbsolutePath();
    private static final Map<String, Object> LOCKS = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> PREPARED = new ConcurrentHashMap<>();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(GitTemplates::deleteJvmDirectory));
    }

    private GitTemplates() {
    }

    /** Where the template {@code name} lives (it may not be prepared yet). */
    public static Path directory(String name) {
        return JVM_DIRECTORY.resolve(name);
    }

    /**
     * Prepares the template on first use (a failed preparation is retried from an empty directory
     * by the next caller) and copies its tree into {@code target}; the copy has no read-only
     * files.
     */
    public static void copy(String name, Preparation preparation, Path target) throws Exception {
        Path template = ensurePrepared(name, preparation);
        try (Stream<Path> tree = Files.walk(template)) {
            for (Path source : (Iterable<Path>) tree::iterator) {
                Path destination = target.resolve(template.relativize(source).toString());
                if (Files.isDirectory(source)) {
                    Files.createDirectories(destination);
                } else {
                    Files.copy(source, destination);
                    makeWritable(destination);
                }
            }
        }
    }

    private static Path ensurePrepared(String name, Preparation preparation) throws Exception {
        Path template = directory(name);
        synchronized (LOCKS.computeIfAbsent(name, key -> new Object())) {
            if (!PREPARED.containsKey(name)) {
                try {
                    deleteTree(template);
                    Files.createDirectories(template);
                    GitStarts.template(name, () -> {
                        preparation.prepare(template);
                        return null;
                    });
                } catch (Exception | Error e) {
                    try {
                        deleteTree(template);
                    } catch (IOException | UncheckedIOException cleanup) {
                        e.addSuppressed(cleanup);
                    }
                    throw e;
                }
                PREPARED.put(name, Boolean.TRUE);
            }
        }
        return template;
    }

    private static void deleteJvmDirectory() {
        try {
            deleteTree(JVM_DIRECTORY);
        } catch (IOException | UncheckedIOException e) {
            // best effort: mvn clean removes what is left
        }
    }

    /** Clears the read-only flag first: on Windows git's object files and copies keep it. */
    public static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> tree = Files.walk(root)) {
            for (Path path : (Iterable<Path>) tree.sorted(Comparator.reverseOrder())::iterator) {
                makeWritable(path);
                Files.delete(path);
            }
        }
    }

    private static void makeWritable(Path path) {
        path.toFile().setWritable(true);
    }
}
