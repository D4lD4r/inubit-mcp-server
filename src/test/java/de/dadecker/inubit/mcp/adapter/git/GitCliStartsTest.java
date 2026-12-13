package de.dadecker.inubit.mcp.adapter.git;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.ProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncher;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.GroupId;
import de.dadecker.inubit.mcp.domain.model.PathChange.Kind;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import de.dadecker.inubit.mcp.domain.port.VersionHistoryPort.LocalChange;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testsupport.GitStarts;
import de.dadecker.inubit.mcp.testsupport.TestGit;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * T014 (feature 027, FR-013, FR-010, FR-011): characterization of the three combined reads
 * {@code show}, {@code lastServerState} and {@code localChanges} of {@link GitCli} against the
 * real {@code git}. The expectations describe today's behaviour; they must pass before and after
 * the reads are restructured. T015 adds the number of git starts of each call (FR-013, D-10,
 * D-11).
 */
class GitCliStartsTest {

    private static final PrivateFileSystem FILES = PrivateFiles.forHost();
    private static final Map<String, String> ENVIRONMENT =
        Map.of("PATH", System.getenv().getOrDefault("PATH", "/usr/bin"));
    private static final GroupId DEV = new GroupId("dev");
    private static final Map<String, String> DEV_STATE = Map.of("Server-State", "dev");
    private static final String UNKNOWN_COMMIT = "0123456789abcdef0123456789abcdef01234567";
    private static final String COMMIT_ID = "89abcdef0123456789abcdef0123456789abcdef";
    private static final String NOT_IN_HISTORY = "The commit is not in the workspace history";
    private static final String COMMIT_HEADER = COMMIT_ID + " commit 3\n";
    private static final String BLOB_HEADER = "0123456789abcdef0123456789abcdef01234567 blob 6\n";
    private static final String SPACED = "dev/with space/üä ß.xml";

    @TempDir
    static Path sharedRoot;

    private static GitCli sharedGit;
    private static String stateCommit;
    private static String localCommit;
    private static String legacyCommit;
    private static String otherGroupCommit;

    @TempDir
    Path root;

    /**
     * History of the shared repository, newest last: a server state of dev, a local change, a
     * feature-003 export without trailer, a server state of another group.
     */
    @BeforeAll
    static void buildSharedHistory() throws IOException {
        sharedGit = gitIn(sharedRoot);
        sharedGit.init();
        writeIn(sharedRoot, "dev/a.xml", "a1");
        writeIn(sharedRoot, "dev/sub/x.xml", "x");
        writeIn(sharedRoot, SPACED, "spaced");
        stateCommit = fullId(sharedRoot, sharedGit.commitAll("export dev/node1: G (3 files)",
            DEV_STATE).orElseThrow().commit());
        writeIn(sharedRoot, "dev/a.xml", "a2");
        writeIn(sharedRoot, "dev/local.xml", "local");
        localCommit = fullId(sharedRoot, sharedGit.commitAll("local changes: 2 files")
            .orElseThrow().commit());
        writeIn(sharedRoot, "legacy/old.xml", "old");
        legacyCommit = fullId(sharedRoot, sharedGit.commitAll("export dev/node1: legacy")
            .orElseThrow().commit());
        writeIn(sharedRoot, "dev/other.xml", "other");
        otherGroupCommit = fullId(sharedRoot, sharedGit.commitAll("export test/node1: G",
            Map.of("Server-State", "test")).orElseThrow().commit());
    }

    // --- show -----------------------------------------------------------------------------

    @Test
    void showReturnsTheFileOfAnAbbreviatedOrFullCommit() {
        assertThat(sharedGit.show(stateCommit.substring(0, 7), "dev/a.xml"))
            .map(bytes -> new String(bytes, StandardCharsets.UTF_8)).contains("a1");
        assertThat(sharedGit.show(stateCommit, "dev/a.xml"))
            .map(bytes -> new String(bytes, StandardCharsets.UTF_8)).contains("a1");
        assertThat(sharedGit.show(localCommit, "dev/a.xml"))
            .map(bytes -> new String(bytes, StandardCharsets.UTF_8)).contains("a2");
    }

    @Test
    void showReadsAPathWithSpacesAndNonAsciiCharacters() {
        assertThat(sharedGit.show(stateCommit, SPACED))
            .map(bytes -> new String(bytes, StandardCharsets.UTF_8)).contains("spaced");
    }

    @Test
    void showOfAMissingFileOrADirectoryIsEmpty() {
        assertThat(sharedGit.show(stateCommit, "dev/missing.xml")).isEmpty();
        assertThat(sharedGit.show(stateCommit, "dev/local.xml")).isEmpty();
        assertThat(sharedGit.show(stateCommit, "dev/sub")).isEmpty();
        assertThat(sharedGit.show(stateCommit, "dev")).isEmpty();
    }

    @Test
    void showRefusesAnUnknownCommitAndMalformedArguments() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.show(UNKNOWN_COMMIT, "dev/a.xml"))
            .withMessage(NOT_IN_HISTORY);
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.show("abcdef", "dev/a.xml"))
            .withMessage("A commit must be 7 to 40 lower-case hex digits");
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.show("HEAD", "dev/a.xml"))
            .withMessage("A commit must be 7 to 40 lower-case hex digits");
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.show(stateCommit, ""))
            .withMessage("A path must be inside the workspace (not .git)");
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.show(stateCommit, ".git/config"))
            .withMessage("A subtree to restore must be a path inside the workspace (not .git)");
    }

    @Test
    void showInARepositoryWithoutACommitRefusesEveryCommit() {
        GitCli git = gitIn(root);
        git.init();

        assertThatIllegalArgumentException()
            .isThrownBy(() -> git.show(UNKNOWN_COMMIT, "dev/a.xml")).withMessage(NOT_IN_HISTORY);
    }

    // --- lastServerState ------------------------------------------------------------------

    @Test
    void lastServerStateIsTheNewestEntryThatRecordsAServerStateOfTheGroup() {
        assertThat(sharedGit.lastServerState(DEV, "dev/a.xml")).contains(stateCommit);
        assertThat(sharedGit.lastServerState(DEV, "dev/sub")).contains(stateCommit);
        assertThat(sharedGit.lastServerState(DEV, "dev")).contains(stateCommit);
        assertThat(sharedGit.lastServerState(DEV, SPACED)).contains(stateCommit);
    }

    @Test
    void lastServerStateTakesAnExportWithoutTrailerAsServerStateByItsSubject() {
        assertThat(sharedGit.lastServerState(DEV, "legacy/old.xml")).contains(legacyCommit);
    }

    @Test
    void lastServerStateIgnoresLocalEntriesAndOtherGroups() {
        assertThat(sharedGit.lastServerState(DEV, "dev/local.xml")).isEmpty();
        assertThat(sharedGit.lastServerState(DEV, "dev/other.xml")).isEmpty();
        assertThat(sharedGit.lastServerState(new GroupId("test"), "dev/other.xml"))
            .contains(otherGroupCommit);
        assertThat(sharedGit.lastServerState(DEV, "dev/missing.xml")).isEmpty();
    }

    @Test
    void lastServerStateRefusesPathsOutsideTheWorkspace() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.lastServerState(DEV, ""))
            .withMessage("A path must be inside the workspace (not .git)");
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.lastServerState(DEV, "../outside"))
            .withMessage("A subtree to restore must be a path inside the workspace (not .git)");
    }

    @Test
    void lastServerStateWithoutACommitIsEmpty() {
        GitCli git = gitIn(root);
        git.init();

        assertThat(git.lastServerState(DEV, "dev/a.xml")).isEmpty();
    }

    // --- localChanges ---------------------------------------------------------------------

    @Test
    void localChangesListsTheFilesWhoseNewestEntryIsNotAServerState() {
        assertThat(sharedGit.localChanges(DEV, "dev")).containsExactlyInAnyOrder(
            new LocalChange("dev/a.xml", Kind.MODIFIED, Optional.of(stateCommit)),
            new LocalChange("dev/local.xml", Kind.ADDED, Optional.empty()),
            new LocalChange("dev/other.xml", Kind.ADDED, Optional.empty()));
    }

    @Test
    void localChangesOfOneFileAFolderOrAPathWithSpecialCharacters() {
        assertThat(sharedGit.localChanges(DEV, "dev/a.xml")).containsExactly(
            new LocalChange("dev/a.xml", Kind.MODIFIED, Optional.of(stateCommit)));
        assertThat(sharedGit.localChanges(DEV, "dev/with space")).isEmpty();
        assertThat(sharedGit.localChanges(DEV, SPACED)).isEmpty();
        assertThat(sharedGit.localChanges(DEV, "dev/sub")).isEmpty();
        assertThat(sharedGit.localChanges(DEV, "dev/missing")).isEmpty();
        assertThat(sharedGit.localChanges(DEV, "legacy")).isEmpty();
    }

    @Test
    void localChangesRefusesPathsOutsideTheWorkspace() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.localChanges(DEV, ""))
            .withMessage("A path must be inside the workspace (not .git)");
        assertThatIllegalArgumentException()
            .isThrownBy(() -> sharedGit.localChanges(DEV, ".git"))
            .withMessage("A subtree to restore must be a path inside the workspace (not .git)");
    }

    @Test
    void localChangesWithoutACommitIsEmpty() {
        GitCli git = gitIn(root);
        git.init();

        assertThat(git.localChanges(DEV, "dev")).isEmpty();
    }

    @Test
    void localChangesReportAFileDeletedAfterAServerStateAndForgetAFileAddedAndRemoved()
        throws IOException {
        GitCli git = gitIn(root);
        git.init();
        writeIn(root, "dev/a.xml", "a");
        String state = fullId(root, git.commitAll("export dev/node1: G", DEV_STATE)
            .orElseThrow().commit());
        writeIn(root, "dev/b.xml", "b");
        git.commitAll("local changes: 1 file");
        Files.delete(root.resolve("dev/a.xml"));
        Files.delete(root.resolve("dev/b.xml"));
        git.commitAll("local changes: 2 files");

        assertThat(git.localChanges(DEV, "dev")).containsExactly(
            new LocalChange("dev/a.xml", Kind.DELETED, Optional.of(state)));
    }

    // --- no repository, removed commits, commits outside GitCli ---------------------------

    @Test
    void aDirectoryThatIsNoRepositoryHasNoHistory() {
        GitCli git = gitIn(root);

        assertThat(git.lastServerState(DEV, "dev/a.xml")).isEmpty();
        assertThat(git.localChanges(DEV, "dev")).isEmpty();
        assertThatIllegalArgumentException()
            .isThrownBy(() -> git.show(UNKNOWN_COMMIT, "dev/a.xml")).withMessage(NOT_IN_HISTORY);
    }

    @Test
    void aCommitRemovedAfterAnEarlierReadIsUnknownAgain() throws IOException {
        GitCli git = gitIn(root);
        git.init();
        writeIn(root, "dev/a.xml", "a1");
        String first = fullId(root, git.commitAll("export dev/node1: G", DEV_STATE)
            .orElseThrow().commit());
        writeIn(root, "dev/a.xml", "a2");
        String second = fullId(root, git.commitAll("export dev/node1: G", DEV_STATE)
            .orElseThrow().commit());
        assertThat(git.show(second, "dev/a.xml")).isPresent();
        assertThat(git.lastServerState(DEV, "dev/a.xml")).contains(second);

        TestGit.run(root, "reset", "--hard", "-q", first);
        TestGit.run(root, "reflog", "expire", "--expire=now", "--all");
        TestGit.run(root, "gc", "--prune=now", "-q");

        assertThatIllegalArgumentException().isThrownBy(() -> git.show(second, "dev/a.xml"))
            .withMessage(NOT_IN_HISTORY);
        assertThat(git.show(first, "dev/a.xml"))
            .map(bytes -> new String(bytes, StandardCharsets.UTF_8)).contains("a1");
        assertThat(git.lastServerState(DEV, "dev/a.xml")).contains(first);
        assertThat(git.localChanges(DEV, "dev")).isEmpty();
    }

    @Test
    void aWorkspaceDeletedAndInitialisedAgainForgetsEarlierCommits() throws IOException {
        GitCli git = gitIn(root);
        git.init();
        writeIn(root, "dev/a.xml", "a");
        String commit = fullId(root, git.commitAll("export dev/node1: G", DEV_STATE)
            .orElseThrow().commit());
        assertThat(git.show(commit, "dev/a.xml")).isPresent();
        deleteContents(root);

        git.init();

        assertThatIllegalArgumentException().isThrownBy(() -> git.show(commit, "dev/a.xml"))
            .withMessage(NOT_IN_HISTORY);
        assertThat(git.lastServerState(DEV, "dev/a.xml")).isEmpty();
        assertThat(git.localChanges(DEV, "dev")).isEmpty();
    }

    @Test
    void aCommitMadeOutsideGitCliIsReflectedByTheNextRead() throws IOException {
        GitCli git = gitIn(root);
        git.init();
        writeIn(root, "dev/a.xml", "a1");
        String state = fullId(root, git.commitAll("export dev/node1: G", DEV_STATE)
            .orElseThrow().commit());
        assertThat(git.lastServerState(DEV, "dev/a.xml")).contains(state);
        assertThat(git.localChanges(DEV, "dev")).isEmpty();

        writeIn(root, "dev/a.xml", "a2");
        commitOutside("outside local change");

        assertThat(git.lastServerState(DEV, "dev/a.xml")).contains(state);
        assertThat(git.localChanges(DEV, "dev")).containsExactly(
            new LocalChange("dev/a.xml", Kind.MODIFIED, Optional.of(state)));

        writeIn(root, "dev/a.xml", "a3");
        commitOutside("outside export", "Server-State: dev");

        String outsideState = TestGit.run(root, "rev-parse", "HEAD").strip();
        assertThat(git.lastServerState(DEV, "dev/a.xml")).contains(outsideState);
        assertThat(git.localChanges(DEV, "dev")).isEmpty();
    }

    // --- git starts per call (T015, FR-013) -----------------------------------------------

    @Test
    void showTakesOneGitStart() {
        AtomicInteger starts = new AtomicInteger();

        countedIn(sharedRoot, starts).show(stateCommit, "dev/a.xml");

        assertThat(starts).hasValue(1);
    }

    @Test
    void lastServerStateAndLocalChangesTakeOneGitStartInARepositoryWithCommits() {
        AtomicInteger lastServerState = new AtomicInteger();
        AtomicInteger localChanges = new AtomicInteger();

        countedIn(sharedRoot, lastServerState).lastServerState(DEV, "dev/a.xml");
        countedIn(sharedRoot, localChanges).localChanges(DEV, "dev");

        assertThat(lastServerState).as("lastServerState").hasValue(1);
        assertThat(localChanges).as("localChanges").hasValue(1);
    }

    @Test
    void lastServerStateAndLocalChangesTakeOneGitStartBeforeTheFirstCommit() {
        gitIn(root).init();
        AtomicInteger lastServerState = new AtomicInteger();
        AtomicInteger localChanges = new AtomicInteger();

        countedIn(root, lastServerState).lastServerState(DEV, "dev/a.xml");
        countedIn(root, localChanges).localChanges(DEV, "dev");

        assertThat(lastServerState).as("lastServerState").hasValue(1);
        assertThat(localChanges).as("localChanges").hasValue(1);
    }

    /** Accepted (research D-11): the failed log is followed by the rev-parse fallback. */
    @Test
    void lastServerStateAndLocalChangesTakeTwoGitStartsInADirectoryThatIsNoRepository() {
        AtomicInteger lastServerState = new AtomicInteger();
        AtomicInteger localChanges = new AtomicInteger();

        countedIn(root, lastServerState).lastServerState(DEV, "dev/a.xml");
        countedIn(root, localChanges).localChanges(DEV, "dev");

        assertThat(lastServerState).as("lastServerState").hasValue(2);
        assertThat(localChanges).as("localChanges").hasValue(2);
    }

    @Test
    void statusAndChangedPathsTakeOneGitStart() {
        AtomicInteger status = new AtomicInteger();
        AtomicInteger changedPaths = new AtomicInteger();

        countedIn(sharedRoot, status).status();
        countedIn(sharedRoot, changedPaths).changedPaths(stateCommit, "dev");

        assertThat(status).as("status").hasValue(1);
        assertThat(changedPaths).as("changedPaths").hasValue(1);
    }

    @Test
    void theWritesKeepTheirGitStarts() throws IOException {
        AtomicInteger init = new AtomicInteger();
        GitCli git = countedIn(root, init);
        git.init();
        assertThat(init).as("init").hasValue(1);

        writeIn(root, "dev/a.xml", "a");
        AtomicInteger commit = new AtomicInteger();
        countedIn(root, commit).commitAll("local changes: 1 file");
        assertThat(commit).as("commitAll with changes").hasValue(4);

        AtomicInteger nothingToCommit = new AtomicInteger();
        countedIn(root, nothingToCommit).commitAll("local changes: 0 files");
        assertThat(nothingToCommit).as("commitAll without changes").hasValue(2);

        AtomicInteger tracked = new AtomicInteger();
        countedIn(root, tracked).restore(Path.of("dev"));
        assertThat(tracked).as("restore of a tracked subtree").hasValue(4);

        AtomicInteger untracked = new AtomicInteger();
        countedIn(root, untracked).restore(Path.of("other"));
        assertThat(untracked).as("restore of an untracked subtree").hasValue(4);
    }

    // --- a launcher that hangs or fails (FR-010) ------------------------------------------

    @Test
    void aReadWhoseGitDoesNotFinishIsStoppedAndReportedAsTimeout() {
        for (var read : reads().entrySet()) {
            FakeProcessLauncher hanging = FakeProcessLauncher.of("", "", 0).hanging();
            GitCli slow = gitWith(hanging, Duration.ofMillis(200));

            assertThatThrownBy(() -> read.getValue().accept(slow)).as(read.getKey())
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.TIMEOUT);
                    assertThat(e.error().message()).startsWith("git ")
                        .contains("did not finish within", root.toString());
                    assertThat(e.error().likelyCause()).isEqualTo("The workspace is very large,"
                        + " on a slow or hanging file system, or locked by another git process");
                    assertThat(e.error().nextStep()).isEqualTo("Check the workspace directory"
                        + " and retry");
                });
            assertThat(hanging.last().destroyed()).as(read.getKey()).isTrue();
        }
    }

    @Test
    void aReadWhoseGitCannotBeStartedIsAPreconditionFailure() {
        for (var read : reads().entrySet()) {
            FakeProcessLauncher broken = FakeProcessLauncher.of("", "", 0).failingToLaunch(
                new IOException("Cannot run program \"git\": error=13, Permission denied"));
            GitCli git = gitWith(broken, Duration.ofSeconds(30));

            assertThatThrownBy(() -> read.getValue().accept(git)).as(read.getKey())
                .isInstanceOfSatisfying(ToolErrorException.class, e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.PRECONDITION_FAILED);
                    assertThat(e.error().message()).isEqualTo("git could not be started in the"
                        + " workspace " + root + " (IOException)");
                    assertThat(e.error().likelyCause()).isEqualTo("The git command is not"
                        + " executable, or the workspace directory is missing or not accessible");
                    assertThat(e.error().nextStep()).isEqualTo("Check the permissions of git and"
                        + " of the workspace directory");
                });
        }
    }

    @Test
    void aReadWhoseEveryGitStartExitsNonZeroFindsNoHistory() {
        GitCli git = gitWith(FakeProcessLauncher.of("", "fatal: not a git repository", 128),
            Duration.ofSeconds(30));

        assertThatIllegalArgumentException().isThrownBy(() -> git.show(UNKNOWN_COMMIT, "dev/a.xml"))
            .withMessage(NOT_IN_HISTORY);
        assertThat(git.lastServerState(DEV, "dev/a.xml")).isEmpty();
        assertThat(git.localChanges(DEV, "dev")).isEmpty();
    }

    @Test
    void aLogThatExitsNonZeroAfterTheHeadWasFoundIsAPreconditionFailure() {
        ProcessLauncher logFails = routing(Map.of("rev-parse", answer(COMMIT_ID + "\n", "", 0),
            "log", answer("", "fatal: bad object HEAD", 128)));
        GitCli git = gitWith(logFails, Duration.ofSeconds(30));

        assertThatThrownBy(() -> git.lastServerState(DEV, "dev/a.xml"))
            .isInstanceOfSatisfying(ToolErrorException.class,
                e -> assertGitFailed(e, "git log", "fatal: bad object HEAD"));
        assertThatThrownBy(() -> git.localChanges(DEV, "dev"))
            .isInstanceOfSatisfying(ToolErrorException.class,
                e -> assertGitFailed(e, "git log", "fatal: bad object HEAD"));
    }

    @Test
    void aBlobReadThatExitsNonZeroAfterTheCommitAndTypeWereFoundIsAPreconditionFailure() {
        GitCli git = batchAnswering(COMMIT_HEADER + "abc\n" + BLOB_HEADER + "hello\n",
            "fatal: unable to read blob", 128);

        assertThatThrownBy(() -> git.show(COMMIT_ID, "dev/a.xml"))
            .isInstanceOfSatisfying(ToolErrorException.class,
                e -> assertGitFailed(e, "git cat-file", "fatal: unable to read blob"));
    }

    @Test
    void aBlobShorterThanItsHeaderAnnouncesIsAPreconditionFailure() {
        GitCli git = batchAnswering(COMMIT_HEADER + "abc\n" + BLOB_HEADER + "he", "", 0);

        assertThatThrownBy(() -> git.show(COMMIT_ID, "dev/a.xml"))
            .isInstanceOfSatisfying(ToolErrorException.class,
                e -> {
                    assertThat(e.error().code()).isEqualTo(ErrorCode.PRECONDITION_FAILED);
                    assertThat(e.error().message()).isEqualTo("git cat-file failed in the"
                        + " workspace " + root + " (exit 0)");
                });
    }

    @Test
    void aBatchThatExitsNonZeroBeforeTheFileHeaderFindsTheFileEmpty() {
        assertThat(batchAnswering(COMMIT_HEADER + "abc\n", "fatal: broken", 128)
            .show(COMMIT_ID, "dev/a.xml")).isEmpty();
        assertThat(batchAnswering(COMMIT_HEADER + "abc\n" + COMMIT_ID + ":dev/a.xml missing\n",
            "", 0).show(COMMIT_ID, "dev/a.xml")).isEmpty();
    }

    @Test
    void aBatchThatExitsNonZeroBeforeTheCommitAnswerRefusesTheCommit() {
        GitCli git = batchAnswering("", "fatal: broken", 128);

        assertThatIllegalArgumentException().isThrownBy(() -> git.show(COMMIT_ID, "dev/a.xml"))
            .withMessage(NOT_IN_HISTORY);
    }

    @Test
    void aPathWithALineFeedOrCarriageReturnKeepsTheThreeStarts() throws IOException {
        for (String name : List.of("dev/a\nb.xml", "dev/a\rb.xml")) {
            if (!canCreate(name)) {
                continue;
            }
            GitCli git = gitIn(root);
            git.init();
            writeIn(root, name, "odd");
            String commit = fullId(root, git.commitAll("local changes: 1 file").orElseThrow()
                .commit());
            AtomicInteger starts = new AtomicInteger();

            Optional<byte[]> content = countedIn(root, starts).show(commit, name);

            assertThat(content).map(bytes -> new String(bytes, StandardCharsets.UTF_8))
                .contains("odd");
            assertThat(starts).as(name).hasValue(3);
            deleteContents(root);
        }
    }

    private boolean canCreate(String name) {
        try {
            Files.createDirectories(root.resolve("probe"));
            Files.writeString(root.resolve("probe").resolve(name.substring(4)), "x");
            return true;
        } catch (IOException | java.nio.file.InvalidPathException e) {
            return false;
        } finally {
            try {
                deleteContents(root);
            } catch (IOException e) {
                // the next write fails visibly
            }
        }
    }

    /** One git start answering whatever is written to it, as {@code cat-file --batch} would. */
    private GitCli batchAnswering(String stdout, String stderr, int exitCode) {
        return gitWith(spec -> {
            if (!spec.command().contains("--batch")) {
                throw new AssertionError("unexpected git " + spec.command());
            }
            return FakeProcessLauncher.of(stdout, stderr, exitCode).launch(spec);
        }, Duration.ofSeconds(30));
    }

    // --- helpers --------------------------------------------------------------------------

    private Map<String, Consumer<GitCli>> reads() {
        Map<String, Consumer<GitCli>> reads = new LinkedHashMap<>();
        reads.put("show", git -> git.show(UNKNOWN_COMMIT, "dev/a.xml"));
        reads.put("lastServerState", git -> git.lastServerState(DEV, "dev/a.xml"));
        reads.put("localChanges", git -> git.localChanges(DEV, "dev"));
        return reads;
    }

    private void assertGitFailed(ToolErrorException e, String command, String stderr) {
        assertThat(e.error().code()).isEqualTo(ErrorCode.PRECONDITION_FAILED);
        assertThat(e.error().message()).isEqualTo(command + " failed in the workspace " + root
            + " (exit 128)");
        assertThat(e.error().likelyCause()).isEqualTo("The workspace is not a usable git"
            + " repository or not writable");
        assertThat(e.error().nextStep()).isEqualTo("Check the workspace directory (setting"
            + " workspace) and its permissions");
        assertThat(e.error().excerpt()).contains(stderr);
    }

    private static FakeProcessLauncher answer(String stdout, String stderr, int exitCode) {
        return FakeProcessLauncher.of(stdout, stderr, exitCode);
    }

    /** Answers each git start with the launcher registered for its subcommand. */
    private static ProcessLauncher routing(Map<String, FakeProcessLauncher> bySubcommand) {
        return spec -> {
            FakeProcessLauncher answer = bySubcommand.get(gitSubcommand(spec));
            if (answer == null) {
                throw new AssertionError("unexpected git " + spec.command());
            }
            return answer.launch(spec);
        };
    }

    /** The git subcommand: the first argument after the executable that is not a -c option. */
    private static String gitSubcommand(ProcessLauncher.LaunchSpec spec) {
        List<String> command = spec.command();
        int i = 1;
        while (command.get(i).equals("-c")) {
            i += 2;
        }
        return command.get(i);
    }

    private GitCli gitWith(ProcessLauncher launcher, Duration timeout) {
        return new GitCli(root, "acme", launcher, ENVIRONMENT, "git", timeout, FILES);
    }

    private static GitCli gitIn(Path directory) {
        return new GitCli(directory, "acme", GitStarts.counting(new SystemProcessLauncher()),
            ENVIRONMENT, FILES);
    }

    /**
     * A git on {@code directory} that counts its starts in {@code starts}; the real starts also
     * reach the per-class report.
     */
    private static GitCli countedIn(Path directory, AtomicInteger starts) {
        ProcessLauncher system = GitStarts.counting(new SystemProcessLauncher());
        return new GitCli(directory, "acme", spec -> {
            starts.incrementAndGet();
            return system.launch(spec);
        }, ENVIRONMENT, FILES);
    }

    private static void writeIn(Path directory, String path, String content) throws IOException {
        Path file = directory.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static String fullId(Path directory, String commit) {
        return TestGit.run(directory, "rev-parse", commit).strip();
    }

    /** A commit through plain git, as another tool on the workspace would make it. */
    private void commitOutside(String subject, String... trailerParagraph) {
        TestGit.run(root, "add", "-A");
        List<String> command = new ArrayList<>(List.of("-c", "user.name=Outside", "-c",
            "user.email=outside@localhost", "commit", "-q", "-m", subject));
        for (String paragraph : trailerParagraph) {
            command.addAll(List.of("-m", paragraph));
        }
        TestGit.run(root, command.toArray(String[]::new));
    }

    private static void deleteContents(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                if (!path.equals(directory)) {
                    // git writes object files read-only; Windows refuses to delete those
                    path.toFile().setWritable(true);
                    Files.delete(path);
                }
            }
        }
    }
}
