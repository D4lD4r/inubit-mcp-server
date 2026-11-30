# Research: Windows CI with fewer git process starts in the test harness

**Feature**: 027 · **Spec**: [spec.md](spec.md) (approved in spec review round 3, merged as
`c365613e`) · **Intent**: IMC-15 · **Base commit of the inventory**: `c365613e` (test sources
unchanged since `6f46ea68`)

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
  It stores an `AutoCloseable` in the root `ExtensionContext.Store`; when the engine closes
  the root context at the end of the JVM's run, that resource writes
  `target/git-starts/<run>-<pid>.txt`:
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
  structure; only as a last resort if a class stays above 3 min after conversion, without
  changing the number of tests, FR-005, and named in `validation.md`); a fixed class list per
  fork (brittle when classes are added).

## D-8 Where the git starts come from (measured 2026-11-30) — feasibility finding

**Status: blocks the plan.** The measurement shows that the approved spec (FR-004, FR-008) does
not leave enough git starts to remove for the Intent's targets (SC-001, SC-002). Raised as a
Question on IMC-15 (P2-23 I8); the plan is not completed until it is answered.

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

The plan continues once the Question is answered (option A or B: the spec goes back to Specify for
the amendment; option C: the success criteria go back to Shaping, P2-23 I8).

## D-9 Class inventory (base `c365613e`)

51 non-live test classes start git (inventory by reading the code, 2026-11-30): most through the
harnesses (`ExportHarness`, `ImportHarness`, `DeployHarness`); `GitCliTest`, `SecretLeakTest` and
`ArchiveExportSecretLeakTest` through `GitCli` or `ProcessBuilder` directly;
`NoCustomerIdentifiersTest` through `IdentifierScanner` on the project checkout; and four with git
through production `Wiring` (`ExportArtifactsToolTest` in one test, `WindowsReadOnlyToolsTest`,
`TwoProfilesTest`, `WiringAuditTest`). 29 of them assert on git history or the git adapter
(FR-004); the classes that
drive `ImportService` without such assertions could use a stand-in only if it models
`lastServerState`, `localChanges` and `show` (the change set is computed from them). The per-class
decision table goes into `plan.md` once D-8 is decided.
