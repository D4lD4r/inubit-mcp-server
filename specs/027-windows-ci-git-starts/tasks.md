---

description: "Task list for fewer git process starts in the test harness and the git adapter, cut into Mandates A – D (feature 027, IMC-15)"
---

# Tasks: Windows CI with Fewer git Process Starts in the Test Harness and the git Adapter

**Input**: Design documents from `specs/027-windows-ci-git-starts/` (spec amended for option B and
approved in `reviews/spec-r2.md`, merged as `0172ccce`; plan, research D-1 – D-14, data-model,
quickstart), revised after plan review round 1 (`reviews/plan-r1.md`). No `contracts/`: no external interface changes.

**Tests**: mandatory (constitution Principle III, spec FR-013): each task that adds behaviour starts
with its failing test; the characterization tests of `GitCli` pass against the unchanged code
first. Every task ends with a green build. No test contacts INUBIT. All git tests use real git.

**Build**: `mvn -B -ntp clean verify` (never two builds in parallel in one checkout).

**Organization**: phases follow the mandate cut of `plan.md`, not story priority: the counter
(Story 4, P3) must land first so that the baseline is measured before anything else changes
(Story 4 scenario 3, spec review r2 minor 4).

**Across Intents** (P2-18; Daniel's decision on IMC-34, 2026-12-10): feature 028's mandates go
first. IMC-45 changes `test/application/ImportHarness.java` (Mandate C) and
`test/security/ImportSecretLeakTest.java` (Mandate A); IMC-47 changes
`test/security/DeploySecretLeakTest.java` (Mandate A). Mandate A starts on `main` after IMC-45 and
IMC-47 are merged, Mandate C after IMC-45 and A; every 027 mandate branch is cut from that `main` or
rebased onto it before its pull request. So A's baseline (T012) and C's inventory of the
constructor's effects (T022) are taken on `main` after IMC-34's mandates, and "before" and "after"
compare the same suite.

| Mandate | Card | Tasks | Stories | Requires |
|---|---|---|---|---|
| **A** Git start counter and "before" baseline | IMC-41 | T001 – T012 | US4 | IMC-45, IMC-47 (feature 028, IMC-34) |
| **B** `GitCli`: fewer git starts per read | IMC-42 | T013 – T019 | US5 | A (IMC-41) |
| **C** Template repositories through `ImportHarness`, class seeds included | IMC-43 | T020 – T026 | US1 (FR-001), US2 | A (IMC-41), IMC-45 (feature 028) |
| **D** Measure, order the forks, validate | IMC-44 | T027 – T032 | US1, US2, US3, US4 | B, C (IMC-42, IMC-43) |

Paths below: `test/` = `src/test/java/de/dadecker/inubit/mcp/`, `main/` =
`src/main/java/de/dadecker/inubit/mcp/`, `FEATURE/` = `specs/027-windows-ci-git-starts/`.

## Format: `[ID] [P?] [Story] Description`

---

## Phase 1: Setup (Mandate A)

- [X] T001 Create `FEATURE/validation.md` with four sections, each owned by one mandate: "Baseline
  before any change (A)", "Git adapter reads (B, Story 5, SC-006)", "Template copies (C)", "After,
  success criteria and fork order (D)"; each later mandate writes only its own section (shared
  hotspot, P2-18).

---

## Phase 2: Foundational — User Story 4, the number of git starts is visible (Priority: P3, Mandate A)

**Goal**: every git start of test code is counted per test class and printed in both CI jobs
(FR-006; research D-1 – D-3), before any other change.

**Independent Test**: `mvn -B -ntp clean verify`, then `target/git-starts/*.txt` as in quickstart §1.

- [X] T002 [US4] Write failing tests `test/testsupport/GitStartsTest.java` for the counts of
  `data-model.md` Git start count (`GitStarts.run`, `GitStarts.pid`, `GitStarts.counts`,
  `GitStarts.templates`, `GitStarts.unattributed`): the counted launcher counts each `launch` and
  delegates unchanged; a start is added to the current class; `GitStarts.template(name)` attributes
  the starts inside it to `template:<name>` (needed by Mandate C); starts outside a class context
  go to `unattributed`; counting is thread-safe.
- [X] T003 [US4] Implement `test/testsupport/GitStarts.java` (research D-1) so that T002 passes,
  including `counting(ProcessLauncher)` and `template(name, action)`.
- [X] T004 [US4] Add failing tests for `TestGit` to `test/testsupport/GitStartsTest.java` and observe
  them fail (Principle III): `run(Path dir, String... args)` adds one start to the current class,
  runs `git` with the same argument array, environment and output handling the call sites use today,
  and returns git's output. Then implement `test/testsupport/TestGit.java` (research D-1) so that
  they pass.
- [X] T005 [US4] Write failing tests `test/testsupport/GitStartsReportTest.java` for the report
  format of research D-2: first line naming what is counted and that git starts of `GitCli`
  instances built by production `Wiring` are not counted; one line per executed class sorted by
  name, classes with 0 included; one `template:<name>` line per template; file name
  `target/git-starts/<run>-<pid>.txt`; two consecutive closes of the root context in one JVM (surefire
  with `reuseForks`, research D-2) leave one complete file with the counts of both classes, neither
  two files nor only the second class.
- [X] T006 [US4] Implement `test/testsupport/GitStartsReport.java` and
  `test/testsupport/GitStartsExtension.java` (research D-2: `beforeAll` registers the class with
  0 and makes it current; a closeable resource in the root store rewrites the whole report from the
  JVM-wide `GitStarts` state at every close of the root context — with `reuseForks` surefire may
  close it after every class — and never appends or resets). T005 passes.
- [X] T007 [US4] Register the extension for every test class:
  `src/test/resources/META-INF/services/org.junit.jupiter.api.extension.Extension` and
  `junit.jupiter.extensions.autodetection.enabled=true` in
  `src/test/resources/junit-platform.properties` (keep its existing timeout settings).
- [X] T008 [US4] Set the system property `gitStarts.run` to `unit`, `serial` and `integration` in
  the default surefire execution, the `serial-tests` execution and the failsafe plugin of
  `pom.xml` (lines 433 – 477); change nothing else there (fork count, groups stay, FR-007).
- [X] T009 [US4] Route the test-side git starts of the harnesses through the counter in
  `test/application/ExportHarness.java`: its `GitCli` gets `GitStarts.counting(system::launch)`
  (lines 71 – 74) and its `git()` helper runs through `TestGit` (lines 207 – 226). `ImportHarness`
  and `DeployHarness` inherit both; no assertion changes.
- [X] T010 [P] [US4] Route the remaining `ProcessBuilder` git calls through `TestGit` and hand
  directly built `GitCli` instances a counted launcher, with the same arguments and no assertion
  change: `test/adapter/git/GitCliTest.java` (line 87 and its `GitCli` at line 73),
  `test/isolation/TwoProfilesTest.java` (line 377), `test/security/ArchiveExportSecretLeakTest.java`
  (line 411), `test/security/ImportSecretLeakTest.java` (line 241),
  `test/security/DeploySecretLeakTest.java` (line 343), `test/security/SecretLeakTest.java`
  (line 272 and its `GitCli` at line 138), `test/security/IdentifierScanner.java` (line 155). Line
  numbers at `b6ab8c6b`; after the rebase onto IMC-45 and IMC-47 the two leak tests' calls are found by
  their `new ProcessBuilder("git"`. Afterwards
  `grep -rnE 'ProcessBuilder\("git"|List\.of\("git"|"git", "ls-files"' src/test/java` finds only
  `test/testsupport/TestGit.java`; the remaining `"git"` literals start no git (assertions and fake
  launchers in `GitCliTest` lines 233, 327, 350, 361; `DocsWindowsStatementsTest` line 71;
  `TargetFolderRulesTest` line 249).
- [X] T011 [US4] Add a step "Print git starts" with `if: always()` after "Build and test" to both
  jobs of `.github/workflows/ci.yml` (research D-3: `tail -n +1 target/git-starts/*.txt` on Linux,
  the `Get-ChildItem … Get-Content` form in pwsh on Windows; a missing directory prints a line and
  does not fail the job).
- [X] T012 [US4] Measure the baseline on unchanged tests and unchanged `GitCli`, on `main` after
  IMC-45 and IMC-47 are merged (research D-4, D-13 step 1): a local `mvn -B -ntp clean verify` and the CI run of Mandate A's pull request on
  both jobs. Record in `FEATURE/validation.md` "Baseline before any change": git starts per class
  and per template of every test JVM of the three runs (both platforms), tests run and skipped per
  run (must equal SC-004's baseline or the one re-read from the base commit), Maven `Total time`
  and the ten slowest Windows classes.

**Checkpoint**: Mandate A merged; the "before" numbers exist. B and C may start, in parallel.

---

## Phase 3: User Story 5, the git adapter gives the same answers with fewer git starts (Priority: P1, Mandate B)

**Goal**: `show` in one git start, `lastServerState` and `localChanges` in one, same results and
failures (FR-008, FR-010 – FR-013; research D-10 – D-12; data-model "Read of the git adapter").

**Independent Test**: quickstart §2b on Linux and in the Windows CI job.

- [ ] T013 [US5] Confirm in the git 2.32 documentation (`git-cat-file`, `git-rev-list` options of
  `git log`) that `cat-file --batch` answers `<object> missing` / `<object> ambiguous` as research
  D-10 assumes and that `--ignore-missing` exists with the meaning D-11 uses; record the result
  in one line each under D-10 and D-11 in `FEATURE/research.md`. If either is missing in 2.32:
  stop, raise a Question (minimum git version is Principle V).
- [ ] T014 [US5] Write the characterization tests in `test/adapter/git/GitCliStartsTest.java`
  against real git and observe them **pass on the unchanged `GitCli`** (FR-013): for `show`,
  `lastServerState` and `localChanges`, every state of Story 5 scenario 1 — repository without
  any commit, file present, file missing, path is a directory, commit unknown, commit removed after
  an earlier read (`git reset --hard` plus `git reflog expire --expire=now --all` and
  `git gc --prune=now` through `TestGit`, and workspace deleted and initialised again), abbreviated
  and full commit ids, history with and without server-state trailers, paths with spaces and
  non-ASCII characters, a directory that is no repository; each asserts the value, or the exception
  type and, for `IllegalArgumentException`, the exact message, for `ToolErrorException` the error
  code, likely cause and next step. Plus Story 5 scenario 3: after a commit made through `TestGit`
  outside `GitCli`, `lastServerState` and `localChanges` reflect it (FR-011). Plus FR-010 and the
  edge case of a combined read that fails or times out: for `show`, `lastServerState` and
  `localChanges`, a hanging launcher (the read fails after the timeout with today's error and the
  process is stopped) and a launcher whose git start fails (today's `ToolErrorException`), as
  `GitCliTest` does for the other reads (lines 325 – 376).
- [ ] T015 [US5] Write the start-count tests in `test/adapter/git/GitCliStartsTest.java` with a
  counted launcher and observe the cases whose count the change reduces **fail** (FR-013, Story 5
  scenario 2): `show` 1 start (today 3); `lastServerState` and `localChanges` 1 start on a
  repository with commits (today 2); on an unborn `HEAD` 1 start (today 1 as well: `hasCommits()`
  returns after one start); on a directory that is no repository 2 starts (today 1: `log` fails,
  then the `rev-parse` fallback, research D-11 — accepted, marked as such in `validation.md`);
  `status`, `changedPaths` 1 start (unchanged); `init`, `commitAll`, `restore`
  the same count as before (writes unchanged, FR-010). Record the "before" counts per read in
  `FEATURE/validation.md` section B.
- [ ] T016 [US5] Implement `show` with one `git cat-file --batch` start in
  `main/adapter/git/GitCli.java` as research D-10 describes: an internal variant of `execute` that
  writes given bytes to standard input before closing it, keeping every `-c` option, the
  environment, the empty hooks directory, the timeout and the stopping of a process unchanged;
  parsing of header and exactly `<size>` content bytes; the mapping of `missing`, `ambiguous`,
  non-blob types, non-zero exit before and after the commit line, and short content; paths with a
  line feed or carriage return keep the three starts. `checkCommit`, `checkPath` and the public
  signature stay; update the Javadoc of `show`. T014 and T015's `show` cases pass.
- [ ] T017 [US5] Implement `lastServerState` and `localChanges` with one
  `git log --ignore-missing … HEAD -- <pathspec>` start in `main/adapter/git/GitCli.java` as
  research D-11 describes (fallback `rev-parse --verify -q HEAD` only after a non-zero exit;
  otherwise today's failure unchanged; a timeout thrown at once). Writes, `status` and
  `changedPaths` are not touched. T014 and T015 pass completely.
- [ ] T018 [US5] Run the full build: `GitCliTest` keeps all its assertions and passes; the callers'
  tests (`ChangeSetBuilderTest`, `ConflictDetectorTest`, `RepositoryStepTest`, the `Repository*`,
  `Import*`, `Restore*`, `SetActive*` and `Workspace*` tests) pass unchanged (Story 5 scenario 4);
  `git diff main -- src/main` shows changes in `GitCli.java` only (FR-008).
- [ ] T019 [US5] Record the "after" counts per read next to the "before" counts in
  `FEATURE/validation.md` section B, and the green Linux and Windows CI runs of Mandate B's pull
  request (SC-006), with that run's Windows Maven `Total time` and slowest Windows class next to
  Mandate A's, so that a miss of the estimate (research D-13) shows before Mandate D.

**Checkpoint**: Mandate B merged; production `GitCli` starts fewer processes, results unchanged.

---

## Phase 4: User Story 1 (FR-001) and User Story 2, template repositories (Priority: P1, Mandate C)

**Goal**: the common starting state of `ImportHarness`, and the class-level seed commit of five
`Repository*` classes, are prepared once per test JVM and copied per test (FR-001, FR-002, FR-009;
research D-5, D-6; plan "Template scope (C)"); every class keeps real git (FR-004).

**Independent Test**: `mvn -B -ntp test -Dtest='GitTemplatesTest,ImportHarnessTemplateTest'`, then
the full build with the same test counts.

- [X] T020 [US1] Write failing tests `test/testsupport/GitTemplatesTest.java` for
  `data-model.md` Template repository (`GitTemplates.name`, `GitTemplates.directory`,
  `GitTemplates.preparation`, state): a template is prepared once per name per JVM, also when two
  threads ask at once; a failed preparation fails the asking test and is retried by the next; the
  copy equals a fresh preparation (files outside `.git`, `git log` subjects, bodies and trailers,
  `git status`); two copies are independent (a commit in one is not in the other); the template is
  unchanged after a test commits in its copy; a copy can be deleted on Windows (no read-only
  files); the preparation's git starts count on `template:<name>`.
- [X] T021 [US1] Implement `test/testsupport/GitTemplates.java` (research D-5): directory
  `target/git-templates/<pid>-<random>/<name>/`, preparation through `GitStarts.template(name, …)`
  with real git, `copy(name, preparation, target)` (first preparation for a name wins) with `Files.walk`/`Files.copy` without `COPY_ATTRIBUTES`,
  clearing the read-only flag explicitly on every copied file and on the template's files before
  the shutdown hook deletes them (plan review r2 minor 2: on Windows `Files.copy` keeps
  `FILE_ATTRIBUTE_READONLY`, so D-5's "become ordinary writable files" does not hold),
  shutdown hook that deletes the JVM's directory (FR-009). T020 passes.
- [X] T022 [US1] Before changing the harness, on `main` after IMC-45 is merged (it changes the
  constructor), list in `FEATURE/validation.md` section C every effect
  of the `ImportHarness` constructor's export beyond the workspace directory (audit records, the
  scripted launcher's call log, service state, files outside the workspace) and which tests observe
  each. Then write failing `test/application/ImportHarnessTemplateTest.java`: for each scripted
  variant (`grpA`, `module`, the public constructor with `grp-b.zip` and with
  `ExportHarness.large(…)`), and for each class seed of T024 on `grpA`, a harness built from the
  template and one built by the real export (plus the seed callback) have the same workspace files,
  `git log` (subjects, bodies, trailers), `git status` and every listed observable effect; a seed
  callback that changes anything beyond the workspace and its history fails the test;
  `grpAThroughTheLaunch` is not templated.
- [ ] T023 [US1] Change `test/application/ImportHarness.java` (constructor, lines 149 – 187) to take
  its workspace from `GitTemplates` keyed by the content hash of the fixture, owner, diagram group
  or module and plugin type, for the scripted launcher only, and to reproduce every effect listed in
  T022; a variant whose effects cannot be reproduced keeps the real export (name it in
  `validation.md`). The "through the launch" variants keep the real export. Add the seeded form
  `ImportHarness.grpA(temp, Seed)` (`Seed.of(name, body)`, with the shared `IMPORT_SEED`, `RESTORE_SEED`, `STEP_SEED`, `CHANGE_SET_SEED` constants and the package-private `byRealExport`): a template keyed by the variant's key plus the seed
  name holds the workspace after the seed callback (`repositoryFile`, `edit`,
  `exports.history.commitAll`) ran once on a real-export harness; a copy does not run the callback
  again (research D-5 "Seeded templates"). T022's test passes.
- [ ] T024 [US1] Convert the class-level seeds (FR-001, plan "Template scope (C)"): the
  `@BeforeEach` of `test/application/RepositoryImportTest.java`,
  `test/application/RepositoryImportFailureTest.java`, `test/application/RepositoryRestoreTest.java`,
  `test/application/RepositoryStepTest.java` and `test/application/RepositoryChangeSetTest.java` take
  their seed (repository files; in `RepositoryChangeSetTest` also the two module references; the
  commit `export dev/jdoe: repository` with `Server-State`) from the seeded form of T023 instead of
  committing it in every test. What follows the commit in `@BeforeEach` (uncommitted edits,
  `FakeServer` set-up, service construction) stays per test; `RepositoryChangeSetTest` reads the
  seeded commit id with one `rev-parse HEAD`. No test method, assertion or time threshold changes;
  each class passes alone, and its local git starts (counter of Mandate A) drop by the seed's starts
  per test.
- [ ] T025 [US2] Run the full build: the 29 classes marked "template copy" in `plan.md` pass,
  24 without a change to their own code and the five of T024 with only their `@BeforeEach` changed, their assertions and time thresholds unchanged (FR-005; the
  serial `RepositoryImportTimingTest` measures its step with real git as before); tests run and
  skipped per run equal Mandate A's baseline (SC-004); nothing is written outside `target/` and the
  JUnit temp directories (FR-009, feature 023 tests green).
- [ ] T026 [US2] Record in `FEATURE/validation.md` section C the local git starts per class after
  the conversion next to Mandate A's local "before" numbers, the templates prepared per JVM, and
  the green Linux and Windows CI runs of Mandate C's pull request, with that run's Windows Maven
  `Total time` and slowest Windows class next to Mandate A's (early sign of a miss, research D-13).

**Checkpoint**: Mandate C merged; per-test seed setup replaced by copies.

---

## Phase 5: User Stories 1 – 3 and Story 4 "after", measure and validate (Mandate D)

**Goal**: SC-001 – SC-005 read on the finished branch; fork order decided (FR-007, research D-7,
D-13 step 3).

**Independent Test**: quickstart §1 – §3 on the CI runs named below.

- [ ] T027 [US2] Check the class decision table of `FEATURE/plan.md` against the code at Mandate D's
  base commit (SC-005): every class with FR-004 "yes" runs against real git or a template copy;
  `grep -rl InMemoryVersionHistory src/test` finds nothing (research D-14); classes added on `main`
  since `b6ab8c6b` that start git are added to the table. Record the check in
  `FEATURE/validation.md` section D.
- [ ] T028 [US1] Read the CI run of Mandate D's pull request on both jobs (quickstart §3): Windows and
  Linux Maven `Total time`, per-class `Time elapsed`, the end time of each Windows fork, tests run
  and skipped per run, git starts per class ("after", Story 4 scenario 3, compared with Mandate A's
  "before" for the same classes). A run that hangs or is cancelled is re-run once and the hang is
  noted on IMC-15. Record all of it in `FEATURE/validation.md` section D.
- [ ] T029 [US1] Decide the fork order by research D-7 from T028's numbers: no change, or
  `<runOrder>balanced</runOrder>` with `runOrder.statisticsFile` pointing to a committed
  `src/test/resources/surefire-run-order.txt` refreshed from that CI run, in the default surefire
  execution of `pom.xml`; fork count unchanged (FR-007). Record the decision and the per-fork end
  times in `FEATURE/validation.md`; if the order changed, read one more pull request run (T028).
- [ ] T030 [US3] Check SC-003 in the same runs: Linux Maven `Total time` ≤ 10:50 min; record it.
- [ ] T031 [US1] After the merge of Mandate D, read the first CI run on `main` (SC-001 – SC-004) and
  record it in `FEATURE/validation.md` (follow-up commit through a pull request). Any missed
  target, also a class still above 3 min (no class is split, research D-7): raise a Question on IMC-15 with the run link, naming the stand-in (research D-14) as the
  next lever inside the spec; do not change a target (FR-008, spec edge cases).
- [ ] T032 [US1] Walk through `FEATURE/quickstart.md` §1 – §3 once against the finished `main` and correct
  any step that no longer matches.

---

## Dependencies & Execution Order

- **A** (T001 – T012) first, after feature 028's IMC-45 and IMC-47 are merged (across Intents,
  above). Within A: T002 → T003 → T004; T005 → T006 → T007; T008 – T011 after
  T006; T010 [P] alongside T009 (different files); T012 last.
- **B** (T013 – T019) and **C** (T020 – T026) after A is merged, in parallel: disjoint files except
  their own sections of `validation.md`. B never touches harnesses or `GitCliTest`; C never touches
  `GitCli` or `GitCliTest`.
- Within B: T013 → T014 → T015 (failing) → T016 → T017 → T018 → T019 (test-first, FR-013).
- Within C (after IMC-45 as well): T020 (failing) → T021 → T022 (failing) → T023 → T024 → T025 →
  T026.
- **D** (T027 – T032) after B and C are merged; T031 after D's own merge.

## Parallel Example

```text
After Mandate A is merged:
  Mandate B: T013 … T019  (main/adapter/git/GitCli.java, test/adapter/git/GitCliStartsTest.java)
  Mandate C: T020 … T026  (test/testsupport/GitTemplates*.java, test/application/ImportHarness*.java,
                           @BeforeEach of five test/application/Repository*Test.java)
```

## Implementation Strategy

- MVP: Mandates A and B — the counter shows the starts, and `GitCli` removes most of them (~51 % of
  the measured starts, research D-13); every user of the adapter gains, the tests prove the same.
- Then C (~9 % more), then D reads the targets. A miss after D is a Question, not a new target.
