# Research: Windows CI with fewer git process starts in the test harness and the git adapter

**Feature**: 027 · **Spec**: [spec.md](spec.md) (amendment for option B approved in spec review
round 2, `reviews/spec-r2.md`, merged as `0172ccce`) · **Intent**: IMC-15 · **Base commit of the
plan**: `b6ab8c6b` (`main`; test sources of the inventory unchanged since `6f46ea68`)

Decisions are numbered D-1 … D-n and referenced from [plan.md](plan.md) and `tasks.md`.

## D-1 Where the count is taken: a counting launcher in test code

- **Decision**: A test-support class `GitStarts` (package `de.dadecker.inubit.mcp.testsupport`,
  `src/test/java`) holds the counts of the running test JVM. Every git process that test code
  starts goes through one of two counted entry points:
  1. `GitStarts.counting(ProcessLauncher)`: a `ProcessLauncher` wrapper that counts each
     `launch(...)` and delegates. `ExportHarness` (and through it `ImportHarness`,
     `DeployHarness`), `SecretLeakTest` and `GitCliTest` hand their `GitCli` a counted
     launcher instead of `system::launch`.
  2. `TestGit.run(Path dir, String... args)`: the one helper for test code that runs `git`
     itself through `ProcessBuilder` today (`ExportHarness`' own `git` helper, `GitCliTest`,
     `TwoProfilesTest`, the secret-leak tests, `IdentifierScanner`). It counts, then runs
     `git` with the same argument array and environment the call site uses today.
- **Rationale**: FR-006 counts "git processes started through launchers created in test code";
  the production `SystemProcessLauncher` and `GitCli` stay untouched (FR-008). One counted
  entry point per kind of start makes a forgotten call site visible in review (D-3 lists them).
- **Alternatives considered**: a Java agent or `ProcessHandle` polling (counts production
  `Wiring` starts too, which FR-006 excludes, and is platform-dependent); counting inside
  `GitCli` (production change, FR-008).

## D-2 Attribution and report: a JUnit Jupiter extension, one file per test JVM

- **Decision**: `GitStartsExtension` (test support) is registered for every test class through
  JUnit's extension auto-detection (`src/test/resources/META-INF/services/
  org.junit.jupiter.api.extension.Extension` plus
  `junit.jupiter.extensions.autodetection.enabled=true` in
  `src/test/resources/junit-platform.properties`). In `beforeAll` it registers the class with
  count 0 and makes it the current class; `GitStarts` adds every start to the current class.
  It stores an `AutoCloseable` in the root `ExtensionContext.Store`; every time the engine
  closes the root context, that resource rewrites `target/git-starts/<run>-<pid>.txt` whole from
  the JVM-wide `GitStarts` state (written to a temporary file in the same directory, then moved
  over the old one), never appending and never resetting the counts. With `-DforkCount=3` and
  `reuseForks`, surefire streams classes to a fork and runs one launcher execution per class, so
  the root context closes after every class, not once per JVM; the last close leaves the complete
  file (plan review r1 minor). The file holds:
  - first line: `# git starts through launchers created in test code; git starts of GitCli
    instances built by production Wiring are not counted (FR-006)`;
  - one line per executed test class, sorted by name: `<fully qualified class> <count>`,
    **including classes with 0 starts** (spec review r3 minor 2, so that `validation.md`
    compares the same set before and after);
  - one line per per-JVM template (D-5): `template:<name> <count>`;
  - starts outside any class context (static initializers before `beforeAll`) on a line
    `unattributed <count>`.
  `<run>` comes from the system property `gitStarts.run`, set per Maven execution: `unit`
  (default surefire execution), `serial` (execution `serial-tests`), `integration` (failsafe).
- **Rationale**: test classes run one after another inside a JVM (no parallel execution is
  configured in `junit-platform.properties`; parallelism comes only from forks, FR-007), so a
  JVM-wide "current class" attributes every start correctly, also starts made on other threads
  of the code under test. Auto-detection reaches every class without touching 120 test sources
  and also gives the 0-lines. JUnit 6.1.3 is already a test dependency; no new dependency.
- **Alternatives considered**: a JUnit Platform `TestExecutionListener` (needs the
  `junit-platform-launcher` artifact as an extra test dependency); `@ExtendWith` on each class
  (misses classes and gives no 0-lines); a shutdown hook (runs after surefire may have reported
  the fork as finished, and is not run when the fork is killed — the root store is closed
  before the fork ends).

## D-3 Printing the counts in the CI log

- **Decision**: Both CI jobs get a step after `Build and test`, with `if: always()`, that prints
  every `target/git-starts/*.txt` with its file name (`build`: `tail -n +1
  target/git-starts/*.txt`; `windows`: `Get-ChildItem target/git-starts/*.txt | ForEach-Object
  { "== $($_.Name)"; Get-Content $_ }`). If the directory is missing, the step prints a line
  saying so and does not fail the job.
- **Rationale**: Story 4 scenario 2 asks for the counts of every test JVM of the three runs in the
  log of both jobs; a separate step keeps them out of the interleaved fork output and still prints
  them when a test failed.
- **Alternatives considered**: printing from the extension to stdout (interleaved with three forks'
  output, and surefire may route fork stdout to report files); uploading an artifact (not "in the
  log").

## D-4 Measuring before converting

- **Decision**: The counter (D-1, D-2, D-3) lands first, on unchanged tests. Its counts from a CI
  run of both jobs (and a local run) are recorded in `validation.md` as "before"; the same table
  is filled "after" once the conversions are done (Story 4 scenario 3).
- **Rationale**: the spec requires the comparison for the same classes, and the numbers decide
  which classes are worth converting first (critical path: the classes of the Background table).

## D-5 Template repositories: per JVM, below `target/`, copied file by file

- **Decision**: `GitTemplates` (test support) prepares a named template at most once per test
  JVM, the first time a test asks for it, below
  `target/git-templates/<pid>-<random>/<name>/` (spec review r3 minor 3: a killed JVM leaves
  nothing outside the build directory; `mvn clean` removes it). Preparation runs real `git`
  through a counted launcher; its starts go to the `template:<name>` line (FR-006). The template
  is never written after preparation. `GitTemplates.copy(name, target)` copies the template tree
  into the test's own `@TempDir` with `Files.walk` and `Files.copy` **without**
  `COPY_ATTRIBUTES`, so git's read-only object files become ordinary writable files in the copy
  and the JUnit temp-dir cleanup can delete them on Windows. A JVM shutdown hook deletes the
  JVM's template directory (best effort; FR-009 "when the JVM ends at the latest").
  Preparation is `synchronized` per name; a failed preparation fails the test that asked for it
  and is retried by the next one.
  **Seeded templates** (FR-001 for class-level seeds, plan review r1 major): a template may be
  keyed by a harness variant plus a seed name. Its preparation builds the variant's harness by the
  real export (or from the variant's template), runs the seed callback once (repository files,
  edits, `exports.history.commitAll` with `Server-State`, all with real git through the counted
  launcher) and keeps the resulting workspace; a copy does not run the callback again. A seed may
  change only the workspace and its history; `ImportHarnessTemplateTest` checks copy ≡ real
  export plus seed (D-6).
- **Rationale**: FR-001 allows "once per test JVM"; many classes seed the same starting state
  (D-8), so one template per JVM saves more than one per class. Each fork has its own `<pid>`
  directory and each test its own copy, so no test sees or changes another's repository (FR-002,
  edge case "Test JVMs run in parallel"). A copy is a real git repository prepared by real
  `git` (FR-004 as clarified in round 2). `GitCli` passes identity, `autocrlf`, `quotepath`,
  hooks path and signing as `-c` options on every call and uses no global or system
  configuration, so a copied repository behaves exactly like a freshly created one; only commit
  ids and dates differ, which no test may depend on (checked in D-8).
- **Alternatives considered**: `git clone --local` or `git worktree add` per test (each is still a
  git start, and worktrees share the object store, against FR-002); a template per class in a
  `@TempDir` of `@BeforeAll` (allowed by FR-001 and FR-009, but repeats the same preparation in
  every class); copying with `COPY_ATTRIBUTES` (keeps read-only objects that block the temp-dir
  cleanup on Windows).

## D-6 Equivalence check of a template copy

- **Decision**: A test `GitTemplatesTest` proves for each template that a copy equals a fresh
  preparation: same file tree and contents (outside `.git`), same `git log` subjects, bodies and
  trailers, same `git status`, and that two copies are independent (a commit in one is not in the
  other) and that deleting a copy works on Windows (read-only objects). It uses real git and is
  listed with "real git" in the class decisions.
- **Rationale**: the template replaces setup in classes that assert on git history (FR-004); the
  check makes "same starting state" a tested fact instead of an assumption (edge cases "same git
  identity …", "next test starts from the unchanged template").

## D-7 Class order and distribution over the three Windows forks

- **Decision**: No change to the fork count (FR-007). The order is decided on the Windows run
  after the conversions, read from the per-class `Time elapsed` lines and the fork end times:
  1. if no class takes more than about a third of the run and the forks end within a few
     minutes of each other: no change;
  2. otherwise the default surefire execution runs the longest classes first:
     `<runOrder>balanced</runOrder>` with `runOrder.statisticsFile` pointing to a statistics file
     committed under `src/test/resources/` (a fresh CI runner has no surefire statistics of its
     own, so without a committed file `balanced` falls back to the default order). The file is
     refreshed from a CI run of the converted suite.
  The decision and the per-fork end times are recorded in `validation.md`.
- **Rationale**: Background: `RepositoryImportTest` ends last and sets the length of the run;
  with fewer git starts it may no longer dominate, so the order is decided on measured numbers,
  not up front. Forks take the next class when they become free, so starting the longest class
  first is enough; nothing else about the distribution needs to change.
- **Alternatives considered**: splitting a long class into several classes (changes test
  structure; not part of this plan — a class still above 3 min after Mandate D is a miss of SC-002
  and raised as a Question, T031, plan review r1 minor); a fixed class list per fork (brittle when
  classes are added).

## D-8 Where the git starts come from (measured 2026-11-30) — feasibility finding

**Status: resolved.** The measurement showed that the first spec (FR-004, FR-008 without a
production change) did not leave enough git starts to remove for the Intent's targets (SC-001,
SC-002). Question IMC-31 was answered with option B; the spec was amended (FR-008, FR-010 –
FR-013, Story 5) and approved. D-10 – D-13 design option B.

### Method

A logging `git` shim first on `PATH` (macOS, git 2.56.1, worktree at `c365613e`), one
`mvn surefire:test -Dtest=<class>` per class, every git start logged with its working directory,
subcommand and arguments. Local times are macOS times, not Windows times; the counts are
platform-independent.

### Counts per class (all git starts, harness and production `GitCli` together)

| Class | Tests | git starts | per test | `cat-file` | `rev-parse` | `log` | write cmds (`add`/`diff`/`commit`) | seed setup (template-able) |
|---|---|---|---|---|---|---|---|---|
| RepositoryImportTest | 47 | 7635 | 162 | 4680 | 1202 | 1041 | 497 | ~564 (7 %) |
| RepositoryImportFailureTest | 12 | 2864 | 239 | 1872 | 421 | 396 | 111 | ~144 (5 %) |
| ImportRecoveryTest | 10 | 2212 | 221 | 1365 | 352 | 315 | 111 | ~77 (3 %) |
| RepositoryChangeSetTest | 24 | 1973 | 82 | 504 | 637 | 535 | 225 | ~288 (15 %) |
| ImportRollbackTest | 14 | 1446 | 103 | 909 | 205 | 186 | 90 | ~98 (7 %) |
| RepositoryRestoreTest | 16 | 1398 | 87 | 618 | 267 | 199 | 207 | ~192 (14 %) |
| ImportConfirmationTest | 8 | 1282 | 160 | 837 | 184 | 165 | 57 | ~56 (4 %) |
| RestoreServiceTest | 14 | 1198 | 86 | 696 | 174 | 135 | 126 | ~98 (8 %) |
| ImportServiceTest | 12 | 1008 | 84 | 561 | 160 | 137 | 96 | ~84 (8 %) |
| ImportTagTest | 8 | 687 | 86 | 417 | 101 | 83 | 54 | ~56 (8 %) |
| ImportServiceVersionTest | 15 | 643 | 43 | 351 | 93 | 66 | 81 | ~105 (16 %) |
| RepositoryStepTest | 15 | 639 | 43 | 78 | 213 | 168 | 135 | ~180 (28 %) |
| SetActiveTest | 15 | 305 | 20 | 99 | 43 | 21 | 75 | ~105 (34 %) |
| WorkspaceExportTest | 21 | 216 | 10 | 0 | 34 | 12 | 75 | 0 (export is the act under test) |
| DeployExecuteTest | 11 | 72 | 7 | 0 | 11 | 4 | 35 | 0 (deploy commit is the act under test) |
| **Sum** | | **23578** | | | | | | **~2047 (9 %)** |

Seed setup = 7 starts per `ImportHarness` construction (initial export: `init`, `status`, `add`,
`diff`, `commit`, `rev-parse`, `status`) plus 5 for the extra repository-export commit of the
`Repository*` classes.

### What the test bodies start

In `RepositoryImportTest` (and likewise `ImportConfirmationTest`):

- `cat-file`: 1560 `GitCli.show` calls × 3 starts each (`cat-file -e <commit>^{commit}`,
  `cat-file -t`, `cat-file blob`) = 61 % of all starts.
- `rev-parse --verify -q` + `log --format=…(trailers:key=Server-State…)`: `lastServerState` and
  `localChanges`, ≈ 27 %.
- **56 % of all starts (54 % in `ImportConfirmationTest`) are exact repeats of a read whose
  answer cannot have changed**: the same `cat-file` on the same commit id (content-addressed),
  or the same `rev-parse`/`log` in the same repository with no write in between.

These calls come from production code under test (`ChangeSetBuilder`, `ConflictDetector`,
`RepositoryStep` through `GitCli`); FR-008 keeps them unchanged, and FR-004 requires the classes
that start most of them to keep real git.

### What the approved spec allows, estimated

| Lever (spec) | Share of git starts removed in the measured classes |
|---|---|
| Template copies for the seed setup (FR-001) | ~9 % |
| Stand-in for classes without git assertions (FR-003): of the measured classes only `ImportConfirmationTest`, `ImportServiceVersionTest` (minus their seed) | ~7 % |
| **Together** | **~15–17 %** |

The measured classes are the slowest classes of the Windows baseline. With git about two thirds of
the Windows test time (Intent: 1714 s of git time in one JVM), 15–17 % fewer starts give roughly
10–12 % less time: about **18 min instead of the target 12 min** (SC-001), and
`RepositoryImportTest` stays around 6 min on Windows (SC-002: 3 min). Splitting the class and
ordering the forks (D-7) can bring each class under 3 min but not the total under 12 min.

### What would reach the target (outside the approved spec)

| Option | Change | Estimated starts removed | Spec / Intent impact |
|---|---|---|---|
| A | Test-side read cache: a `VersionHistoryPort` decorator in the harnesses over the real `GitCli` that answers a repeated `show` (same commit id) and a repeated `lastServerState`/`localChanges` (no write since) from the previous real answer | ~56 % + templates ~7 % ≈ 60 % | Amends FR-004 (production reads in history-asserting classes would no longer each run a git command); Intent stays test-only, risk low |
| B | Production `GitCli`: `show` with one git start instead of three, and `lastServerState` with one instead of two (or a read cache per commit id inside `GitCli`) | ~40–55 % + templates ≈ 50–60 % | Lifts FR-008 for the git adapter; widens the Intent (production change, also faster imports for Windows users of the server); risk class to be re-assessed |
| C | Keep the spec: templates, stand-in, split and order | ~15–17 % | Success criteria SC-001/SC-002 re-shaped (e.g. Windows ≤ 18 min) |

Answered 2026-12-09 (IMC-31): option B; A and C rejected (spec Clarifications).

## D-9 Class inventory (base `b6ab8c6b`)

51 non-live test classes start git (inventory by reading the code, 2026-11-30 at `c365613e`;
re-checked 2026-12-09 at `73d53eff` = the plan's base `b6ab8c6b` plus the plan draft, test sources
unchanged since `6f46ea68`): most through the
harnesses (`ExportHarness`, `ImportHarness`, `DeployHarness`); `GitCliTest`, `SecretLeakTest` and
`ArchiveExportSecretLeakTest` through `GitCli` or `ProcessBuilder` directly;
`NoCustomerIdentifiersTest` through `IdentifierScanner` on the project checkout; and four with git
through production `Wiring` (`ExportArtifactsToolTest` in one test, `WindowsReadOnlyToolsTest`,
`TwoProfilesTest`, `WiringAuditTest`). 28 of them assert on git history or the git adapter
(FR-004, the "yes" rows of the class decision table in `plan.md`); the classes that
drive `ImportService` without such assertions could use a stand-in only if it models
`lastServerState`, `localChanges` and `show` (the change set is computed from them). The per-class
decision table is in `plan.md`.

## D-10 `GitCli.show` in one git start: `cat-file --batch`

- **Decision**: `show(commit, path)` starts one `git cat-file --batch` and writes two lines to its
  standard input, then closes it: `<commit>^{commit}` and `<commit>:<path>` (UTF-8). The answer per
  line is either a header `<id> <type> <size>` followed by exactly `<size>` bytes and a line feed,
  or `<object> missing` / `<object> ambiguous`. Mapping, each to today's result (FR-010):
  - line 1 `missing` or `ambiguous` (unknown commit, removed commit, ambiguous abbreviation) →
    `IllegalArgumentException("The commit is not in the workspace history")`, as today's failing
    `cat-file -e`;
  - line 2 `missing` or `ambiguous` (path not in the commit), or a type other than `blob` (path is
    a directory) → `Optional.empty()`, as today's tolerated `cat-file -t`;
  - line 2 `blob` → the `<size>` content bytes, as today's `cat-file blob`.
  - The start exits non-zero before line 1 is answered (no repository, broken repository) →
    `IllegalArgumentException` as above (today's first start tolerates failure); after line 1 was
    answered as a commit → `ToolErrorException` as `unusable("git cat-file failed …")` with git's
    stderr as excerpt, as today's failing `cat-file blob`; fewer content bytes than the header
    announced → the same `ToolErrorException`.
  - A path that contains a line feed or carriage return cannot be written as one batch line; such a
    path keeps today's three starts, so its answer stays the same.
  The fixed `-c` options, environment, empty hooks directory, timeout and stopping of a process
  that runs too long come from the unchanged `execute` path; only standard input is written
  before it is closed (FR-010). `checkCommit` and `checkPath` run first and unchanged, so their
  `IllegalArgumentException` messages stay identical.
- **Rationale**: `show` is 61 % of the starts of `RepositoryImportTest` (D-8); three starts become
  one. `cat-file --batch` exists in every git version the server supports (≥ 2.32), so the minimum
  git version does not change (Principle V). Checked locally (git 2.56.1): a known commit, a file
  with a space in a sub-directory, a directory (type `tree`), a missing path, an unknown commit and
  a non-ASCII file name addressed by an abbreviated commit id all answer as listed. The Windows
  behaviour (UTF-8 paths on standard input, CRLF never written because only `\n` is sent) is proven
  by the characterization and start-count tests running in the Windows CI job (FR-013).
- **Alternatives considered**: `cat-file --batch-command` (git 2.36, raises the minimum version);
  `git show <commit>:<path>` (one start, but a directory prints a tree listing and a missing path or
  commit is known only from git's error text); keeping `-e` and combining `-t` with `blob` (two
  starts instead of one).
- **Confirmed for git 2.32 (T013)**: `Documentation/git-cat-file.txt` and `builtin/cat-file.c` at tag v2.32.0 document and print `<object> SP missing LF` and `<object> SP ambiguous LF` for `--batch`.
- **Start-count test (T015)**: `GitCliStartsTest.showTakesOneGitStart` pins `show` at 1 start; before T017 it counts 3.
- **Implemented (T016)**: exit stage maps as: before the line-1 answer → `IllegalArgumentException`; before the line-2 header → `Optional.empty()`; exit or short content after a blob header → `ToolErrorException`. The 64 MiB `Drain` limit also counts the commit object and headers, so the largest readable blob is a few hundred bytes smaller than before (documented in the Javadoc of `show`).

## D-11 `lastServerState` and `localChanges` in one git start

- **Decision**: Both reads drop the separate `hasCommits()` start (`rev-parse --verify -q HEAD`)
  and run their `log` with `--ignore-missing` before the pathspec, with `HEAD` named explicitly:
  `git log --ignore-missing <format> HEAD -- <pathspec>`. In a repository without any commit
  (unborn `HEAD`) git ignores the missing `HEAD`, prints nothing and exits 0, so the read returns
  the empty result as today. Only if this `log` start exits non-zero does the read run today's
  `rev-parse --verify -q HEAD` (tolerating failure): empty → empty result, as today, where a failing
  `rev-parse` (no repository, broken `HEAD`) also meant "no commits"; otherwise the `log` failure
  is thrown exactly as today's `run("log", …)` throws it (same message, excerpt and error code). A
  timeout of the `log` start is thrown at once, as today.
- **Rationale**: about 27 % of the starts in the slowest classes are `rev-parse` + `log` of these
  two reads (D-8); on a repository with commits, two starts become one; on an unborn `HEAD` the read
  stays at one start (today `hasCommits()` returns after one). On a directory that is no
  repository, or with a broken `HEAD`, the read takes two starts instead of one (`log` fails, then
  the `rev-parse` fallback) with the same result (plan review r1 minor). That is accepted: the
  read then returns empty and the workspace has no export yet, a state outside the measured runs;
  Story 5 scenario 2 concerns the reads whose count the change reduces, and T015 records the
  1 → 2 as accepted in `validation.md`. The fallback keeps the one behaviour
  `--ignore-missing` alone would change (a directory that is no repository answers "empty" today).
  Checked locally (git 2.56.1): `log --ignore-missing HEAD -- x` in a fresh `git init` exits 0 with
  no output. That `--ignore-missing` behaves the same in git 2.32 (the supported minimum) is checked
  against the git 2.32 documentation in the task that changes the reads, and proven on the CI
  runners' git by the characterization tests (FR-013).
- **Alternatives considered**: reusing the answer of an earlier `rev-parse`/`log` until the next
  write (not allowed: FR-011, the history can change outside the server); parsing git's error text
  of a failing `log` on an unborn `HEAD` (depends on git's wording and language).
- **Confirmed for git 2.32 (T013)**: `Documentation/rev-list-options.txt` at tag v2.32.0, included by `git-log.txt`, lists `--ignore-missing` ("Upon seeing an invalid object name in the input, pretend as if the bad input was not given"), the meaning D-11 uses.
- **Start-count tests (T015)**: `GitCliStartsTest` pins `lastServerState`/`localChanges` at 1 start on a repository with commits and on an unborn `HEAD`, and at 2 on a directory that is no repository; before T016 the repository case counts 2 and the non-repository case 1.

## D-12 No reuse store in `GitCli` (FR-011, FR-012)

- **Decision**: `GitCli` keeps no answers between calls. FR-011 allows reusing only the content of
  a path in a commit, and only after the same call confirmed that the commit still exists — which
  is itself a git start. D-10 already answers `show` with exactly one start, so a reuse store
  would save no git start, only transferred bytes. FR-012 is therefore met trivially: nothing is
  kept, in memory or on disk; there is nothing to bound and nothing shared between threads beyond
  today's state. For the record (spec review r2 minor 3): production `Wiring` creates three
  `GitCli` instances per profile (`Wiring.java` lines 599, 727, 737); with a reuse limit of 0 bytes
  the total kept is 0.
- **Rationale**: spec review r2 minor 2 — keep a reuse store only if the measurement shows a gain
  beyond combining the starts of `show`; by construction there is none in git starts. Less state in
  a production adapter on the path of every import, export and restore lowers the risk (risk class
  medium).
- **Alternatives considered**: a bounded per-instance map keyed by full commit id and path,
  confirmed per call (same number of starts as D-10, plus memory and thread-safety obligations);
  keying by abbreviated id (spec review r2 minor 1: would need the abbreviation resolved first — the
  batch line `<commit>^{commit}` resolves it in the same start anyway).

## D-13 Expected effect, re-measurement and order of the work

- **Decision**: Estimate from the D-8 counts (15 slowest classes, 23578 starts): D-10 removes two
  of three `cat-file` starts per `show` (12987 `cat-file` starts → ~8660 fewer, ~37 %); D-11
  removes the `rev-parse` of up to ~3460 `log` reads (~14 %); template copies remove ~2050 seed
  starts (~9 %: the `ImportHarness` export plus the class-level seed commit of the five
  `Repository*` classes, plan "Template scope (C)"; `RepositoryChangeSetTest` keeps one
  `rev-parse` per test); together ~60 %. In `RepositoryImportTest` (7635 starts): ~3120 + ~1000 + ~560 ≈
  61 %. The order of the work keeps the baseline honest (spec review r2 minor 4, Story 4
  scenario 3): (1) the counter lands on unchanged tests and unchanged `GitCli` and is measured in CI
  and locally ("before" in `validation.md`); (2) the `GitCli` change and the template conversion
  follow, independently of each other; (3) the CI runs of the finished branch are measured
  ("after"), the fork order is decided (D-7), and SC-001 – SC-006 are read. A missed target after
  (3) is raised as a Question (FR-008, spec Assumptions); the next lever inside the spec would be
  the stand-in (D-14).
- **Rationale**: the measured counts, not the estimate, decide (spec Background); measuring
  before any conversion is the only way to attribute the gain.

## D-14 No version history stand-in in this plan (FR-003)

- **Decision**: No test class switches to a stand-in; `InMemoryVersionHistory` (draft data model)
  is not built. Every class keeps real git, as today or on a template copy.
- **Rationale**: FR-003 is a MAY. With option B the stand-in's share is ~7 % (D-8) and it would
  have to model `lastServerState`, `localChanges` and `show` faithfully (D-9) — a second
  implementation of the history semantics that tests would then trust. Not building it keeps
  FR-004 trivially true for all classes and the plan smaller. If the "after" measurement misses a
  target, the stand-in is the first lever named in the Question (D-13).
- **Alternatives considered**: the stand-in for `ImportConfirmationTest` and
  `ImportServiceVersionTest` as in the draft (~7 %, more test code to review than it saves).
