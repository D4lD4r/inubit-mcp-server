package de.dadecker.inubit.mcp.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Plain git for test code (outside the classes under test), counted in {@link GitStarts}
 * (research D-1). One method per way the call sites use git today.
 */
public final class TestGit {

    private static final long LISTING_TIMEOUT_SECONDS = 60;

    private TestGit() {
    }

    /** Exit code and output (stderr merged in) of one git run. */
    public record Result(int exitCode, String output) {
    }

    /**
     * Counts one start, runs {@code git -C dir args} without system and global configuration,
     * fails the test on a non-zero exit and returns the output (UTF-8, stderr merged in).
     */
    public static String run(Path dir, String... args) {
        Result result = runRaw(StandardCharsets.UTF_8, dir, args);
        assertThat(result.exitCode()).as("git %s: %s", String.join(" ", args), result.output())
            .isZero();
        return result.output();
    }

    /**
     * Like {@link #run} but does not check the exit code and decodes the output as ISO-8859-1, so
     * every byte survives (for {@code cat-file --batch-all-objects}, searched for raw bytes).
     */
    public static Result runBytes(Path dir, String... args) {
        return runRaw(StandardCharsets.ISO_8859_1, dir, args);
    }

    /**
     * Counts one start, runs {@code git args} in {@code dir} with the caller's configuration and
     * discards stderr. Returns stdout, or empty when git cannot start or exits non-zero. A
     * timeout or an interrupt is an {@link IOException}.
     */
    public static Optional<byte[]> runIfPossible(Path dir, String... args) throws IOException {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        GitStarts.countStart();
        Process process;
        try {
            process = new ProcessBuilder(command).directory(dir.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            return Optional.empty();
        }
        byte[] output = process.getInputStream().readAllBytes();
        try {
            if (!process.waitFor(LISTING_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("git " + args[0] + " timed out");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while running git " + args[0], e);
        }
        return process.exitValue() == 0 ? Optional.of(output) : Optional.empty();
    }

    private static Result runRaw(Charset charset, Path dir, String... args) {
        List<String> command = new ArrayList<>(List.of("git", "-C", dir.toString()));
        command.addAll(List.of(args));
        GitStarts.countStart();
        try {
            ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
            builder.environment().put("GIT_CONFIG_NOSYSTEM", "1");
            builder.environment().put("GIT_CONFIG_GLOBAL", "/dev/null");
            Process process = builder.start();
            process.getOutputStream().close();
            String output = new String(process.getInputStream().readAllBytes(), charset);
            return new Result(process.waitFor(), output);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
