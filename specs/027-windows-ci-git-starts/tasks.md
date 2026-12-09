---

description: "Task list for fewer git process starts in the test harness and the git adapter, cut into Mandates A – D (feature 027, IMC-15)"
---

# Tasks: Windows CI with Fewer git Process Starts in the Test Harness and the git Adapter

**Input**: Design documents from `specs/027-windows-ci-git-starts/` (spec amended for option B and
approved in `reviews/spec-r2.md`, merged as `0172ccce`; plan, research D-1 – D-14, data-model,
quickstart). No `contracts/`: no external interface changes.

**Tests**: mandatory (constitution Principle III, spec FR-013): each task that adds behaviour starts
with its failing test; the characterization tests of `GitCli` pass against the unchanged code
first. Every task ends with a green build. No test contacts INUBIT. All git tests use real git.

**Build**: `mvn -B -ntp clean verify` (never two builds in parallel in one checkout).

**Organization**: phases follow the mandate cut of `plan.md`, not story priority: the counter
(Story 4, P3) must land first so that the baseline is measured before anything else changes
(Story 4 scenario 3, spec review r2 minor 4).

| Mandate | Card | Tasks | Stories | Requires |
|---|---|---|---|---|
| **A** Git start counter and "before" baseline | IMC-41 | T001 – T012 | US4 | – |
| **B** `GitCli`: fewer git starts per read | IMC-42 | T013 – T019 | US5 | A (IMC-41) |
| **C** Template repositories through `ImportHarness` | IMC-43 | T020 – T025 | US1 (FR-001), US2 | A (IMC-41) |
| **D** Measure, order the forks, validate | IMC-44 | T026 – T031 | US1, US2, US3, US4 | B, C (IMC-42, IMC-43) |

Paths below: `test/` = `src/test/java/de/dadecker/inubit/mcp/`, `main/` =
`src/main/java/de/dadecker/inubit/mcp/`, `FEATURE/` = `specs/027-windows-ci-git-starts/`.

## Format: `[ID] [P?] [Story] Description`

---

## Phase 1: Setup (Mandate A)

- [ ] T001 Create `FEATURE/validation.md` with four sections, each owned by one mandate: "Baseline
  before any change (A)", "Git adapter reads (B, Story 5, SC-006)", "Template copies (C)", "After,
  success criteria and fork order (D)"; each later mandate writes only its own section (shared
  hotspot, P2-18).

---

## Phase 2: Foundational — User Story 4, the number of git starts is visible (Priority: P3, Mandate A)

**Goal**: every git start of test code is counted per test class and printed in both CI jobs
(FR-006; research D-1 – D-3), before any other change.

**Independent Test**: `mvn -B -ntp clean verify`, then `target/git-starts/*.txt` as in quickstart §1.

- [ ] T002 [US4] Write failing tests `test/testsupport/GitStartsTest.java` for the counts of
  `data-model.md` Git start count (`GitStarts.run`, `GitStarts.pid`, `GitStarts.counts`,
  `GitStarts.templates`, `GitStarts.unattributed`): the counted launcher counts each `launch` and
  delegates unchanged; a start is added to the current class; `GitStarts.template(name)` attributes
  the starts inside it to `template:<name>` (needed by Mandate C); starts outside a class context
  go to `unattributed`; counting is thread-safe.
- [ ] T003 [US4] Implement `test/testsupport/GitStarts.java` (research D-1) so that T002 passes,
  including `counting(ProcessLauncher)` and `template(name, action)`.
- [ ] T004 [US4] Implement `test/testsupport/TestGit.java`: `run(Path dir, String... args)` counts
  through `GitStarts`, then runs `git` with the same argument array, environment and output
  handling the call sites use today (research D-1); add its test to `GitStartsTest.java`.
- [ ] T005 [US4] Write failing tests `test/testsupport/GitStartsReportTest.java` for the report
  format of research D-2: first line naming what is counted and that git starts of `GitCli`
  instances built by production `Wiring` are not counted; one line per executed class sorted by
  name, classes with 0 included; one `template:<name>` line per template; file name
  `target/git-starts/<run>-<pid>.txt`.
- [ ] T006 [US4] Implement `test/testsupport/GitStartsReport.java` and
  `test/testsupport/GitStartsExtension.java` (research D-2: `beforeAll` registers the class with
  0 and makes it current; a closeable resource in the root store writes the report at the end of
  the JVM's run).
- [ ] T007 [US4] Register the extension for every test class:
  `src/test/resources/META-INF/services/org.junit.jupiter.api.extension.Extension` and
  `junit.jupiter.extensions.autodetection.enabled=true` in
  `src/test/resources/junit-platform.properties` (keep its existing timeout settings).
- [ ] T008 [US4] Set the system property `gitStarts.run` to `unit`, `serial` and `integration` in
  the default surefire execution, the `serial-tests` execution and the failsafe plugin of
  `pom.xml` (lines 433 – 477); change nothing else there (fork count, groups stay, FR-007).
- [ ] T009 [US4] Route the test-side git starts of the harnesses through the counter in
  `test/application/ExportHarness.java`: its `GitCli` gets `GitStarts.counting(system::launch)`
  (lines 71 – 74) and its `git()` helper runs through `TestGit` (lines 207 – 226). `ImportHarness`
  and `DeployHarness` inherit both; no assertion changes.
- [ ] T010 [P] [US4] Route the remaining `ProcessBuilder` git calls through `TestGit` and hand
  directly built `GitCli` instances a counted launcher, with the same arguments and no assertion
  change: `test/adapter/git/GitCliTest.java` (line 89 and its `GitCli`),
  `test/isolation/TwoProfilesTest.java` (line 379), `test/security/ArchiveExportSecretLeakTest.java`
  (line 413), `test/security/ImportSecretLeakTest.java` (line 241),
  `test/security/DeploySecretLeakTest.java` (line 343), `test/security/SecretLeakTest.java`
  (line 272 and its `GitCli` at line 138), `test/security/IdentifierScanner.java` (line 154).
  Afterwards `grep -rn '"git"' src/test/java` shows no other test-side start outside `TestGit`.
- [ ] T011 [US4] Add a step "Print git starts" with `if: always()` after "Build and test" to both
  jobs of `.github/workflows/ci.yml` (research D-3: `tail -n +1 target/git-starts/*.txt` on Linux,
  the `Get-ChildItem … Get-Content` form in pwsh on Windows; a missing directory prints a line and
  does not fail the job).
- [ ] T012 [US4] Measure the baseline on unchanged tests and unchanged `GitCli` (research D-4,
  D-13 step 1): a local `mvn -B -ntp clean verify` and the CI run of Mandate A's pull request on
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
  outside `GitCli`, `lastServerState` and `localChanges` reflect it (FR-011).
- [ ] T015 [US5] Write the start-count tests in `test/adapter/git/GitCliStartsTest.java` with a
  counted launcher and observe them **fail** (FR-013, Story 5 scenario 2): `show` 1 start (today 3);
  `lastServerState` and `localChanges` 1 start on a repository with commits and on an unborn
  `HEAD` (today 2); `status`, `changedPaths` 1 start (unchanged); `init`, `commitAll`, `restore`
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
  request (SC-006).

**Checkpoint**: Mandate B merged; production `GitCli` starts fewer processes, results unchanged.

---

## Phase 4: User Story 1 (FR-001) and User Story 2, template repositories (Priority: P1, Mandate C)

**Goal**: the common starting state of `ImportHarness` is prepared once per test JVM and copied per
test (FR-001, FR-002, FR-009; research D-5, D-6; plan "Template scope (C)"); every class keeps
real git (FR-004).

**Independent Test**: `mvn -B -ntp test -Dtest='GitTemplatesTest,ImportHarnessTemplateTest'`, then
the full build with the same test counts.

- [ ] T020 [US1] Write failing tests `test/testsupport/GitTemplatesTest.java` for
  `data-model.md` Template repository (`GitTemplates.name`, `GitTemplates.directory`,
  `GitTemplates.preparation`, state): a template is prepared once per name per JVM, also when two
  threads ask at once; a failed preparation fails the asking test and is retried by the next; the
  copy equals a fresh preparation (files outside `.git`, `git log` subjects, bodies and trailers,
  `git status`); two copies are independent (a commit in one is not in the other); the template is
  unchanged after a test commits in its copy; a copy can be deleted on Windows (no read-only
  files); the preparation's git starts count on `template:<name>`.
- [ ] T021 [US1] Implement `test/testsupport/GitTemplates.java` (research D-5): directory
  `target/git-templates/<pid>-<random>/<name>/`, preparation through `GitStarts.template(name, …)`
  with real git, `copy(name, target)` with `Files.walk`/`Files.copy` without `COPY_ATTRIBUTES`,
  shutdown hook that deletes the JVM's directory (FR-009). T020 passes.
- [ ] T022 [US1] Before changing the harness, list in `FEATURE/validation.md` section C every effect
  of the `ImportHarness` constructor's export beyond the workspace directory (audit records, the
  scripted launcher's call log, service state, files outside the workspace) and which tests observe
  each. Then write failing `test/application/ImportHarnessTemplateTest.java`: for each scripted
  variant (`grpA`, `module`, the public constructor with `grp-b.zip` and with
  `ExportHarness.large(…)`) a harness built from the template and one built by the real export
  have the same workspace files, `git log` (subjects, bodies, trailers), `git status` and every
  listed observable effect; `grpAThroughTheLaunch` is not templated.
- [ ] T023 [US1] Change `test/application/ImportHarness.java` (constructor, lines 149 – 187) to take
  its workspace from `GitTemplates` keyed by the content hash of the fixture, owner, diagram group
  or module and plugin type, for the scripted launcher only, and to reproduce every effect listed in
  T022; a variant whose effects cannot be reproduced keeps the real export (name it in
  `validation.md`). The "through the launch" variants keep the real export. T022's test passes.
- [ ] T024 [US2] Run the full build: the 29 classes marked "template copy" in `plan.md` pass
  without a change to their own code, their assertions and time thresholds unchanged (FR-005; the
  serial `RepositoryImportTimingTest` measures its step with real git as before); tests run and
  skipped per run equal Mandate A's baseline (SC-004); nothing is written outside `target/` and the
  JUnit temp directories (FR-009, feature 023 tests green).
- [ ] T025 [US2] Record in `FEATURE/validation.md` section C the local git starts per class after
  the conversion next to Mandate A's local "before" numbers, the templates prepared per JVM, and
  the green Linux and Windows CI runs of Mandate C's pull request.

**Checkpoint**: Mandate C merged; per-test seed setup replaced by copies.

---

## Phase 5: User Stories 1 – 3 and Story 4 "after", measure and validate (Mandate D)

**Goal**: SC-001 – SC-005 read on the finished branch; fork order decided (FR-007, research D-7,
D-13 step 3).

**Independent Test**: quickstart §1 – §3 on the CI runs named below.

- [ ] T026 [US2] Check the class decision table of `FEATURE/plan.md` against the code at Mandate D's
  base commit (SC-005): every class with FR-004 "yes" runs against real git or a template copy;
  `grep -rl InMemoryVersionHistory src/test` finds nothing (research D-14); classes added on `main`
  since `b6ab8c6b` that start git are added to the table. Record the check in
  `FEATURE/validation.md` section D.
- [ ] T027 [US1] Read the CI run of Mandate D's pull request on both jobs (quickstart §3): Windows and
  Linux Maven `Total time`, per-class `Time elapsed`, the end time of each Windows fork, tests run
  and skipped per run, git starts per class ("after", Story 4 scenario 3, compared with Mandate A's
  "before" for the same classes). A run that hangs or is cancelled is re-run once and the hang is
  noted on IMC-15. Record all of it in `FEATURE/validation.md` section D.
- [ ] T028 [US1] Decide the fork order by research D-7 from T027's numbers: no change, or
  `<runOrder>balanced</runOrder>` with `runOrder.statisticsFile` pointing to a committed
  `src/test/resources/surefire-run-order.txt` refreshed from that CI run, in the default surefire
  execution of `pom.xml`; fork count unchanged (FR-007). Record the decision and the per-fork end
  times in `FEATURE/validation.md`; if the order changed, read one more pull request run (T027).
- [ ] T029 [US3] Check SC-003 in the same runs: Linux Maven `Total time` ≤ 10:50 min; record it.
- [ ] T030 [US1] After the merge of Mandate D, read the first CI run on `main` (SC-001 – SC-004) and
  record it in `FEATURE/validation.md` (follow-up commit through a pull request). Any missed
  target: raise a Question on IMC-15 with the run link, naming the stand-in (research D-14) as the
  next lever inside the spec; do not change a target (FR-008, spec edge cases).
- [ ] T031 [US1] Walk through `FEATURE/quickstart.md` §1 – §3 once against the finished `main` and correct
  any step that no longer matches.

---

## Dependencies & Execution Order

- **A** (T001 – T012) first. Within A: T002 → T003 → T004; T005 → T006 → T007; T008 – T011 after
  T006; T010 [P] alongside T009 (different files); T012 last.
- **B** (T013 – T019) and **C** (T020 – T025) after A is merged, in parallel: disjoint files except
  their own sections of `validation.md`. B never touches harnesses or `GitCliTest`; C never touches
  `GitCli` or `GitCliTest`.
- Within B: T013 → T014 → T015 (failing) → T016 → T017 → T018 → T019 (test-first, FR-013).
- Within C: T020 (failing) → T021 → T022 (failing) → T023 → T024 → T025.
- **D** (T026 – T031) after B and C are merged; T030 after D's own merge.

## Parallel Example

```text
After Mandate A is merged:
  Mandate B: T013 … T019  (main/adapter/git/GitCli.java, test/adapter/git/GitCliStartsTest.java)
  Mandate C: T020 … T025  (test/testsupport/GitTemplates*.java, test/application/ImportHarness*.java)
```

## Implementation Strategy

- MVP: Mandates A and B — the counter shows the starts, and `GitCli` removes most of them (~51 % of
  the measured starts, research D-13); every user of the adapter gains, the tests prove the same.
- Then C (~9 % more), then D reads the targets. A miss after D is a Question, not a new target.
