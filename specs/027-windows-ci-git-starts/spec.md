# Feature Specification: Windows CI with fewer git process starts in the test harness

**Feature Branch**: `027-windows-ci-git-starts`

**Created**: 2026-11-30

**Status**: Draft

**Intent**: IMC-15 (risk class low, priority medium)

**Input**: User description: "IMC-15 — Windows CI: fewer git process starts in the test harness.
Outcome: the Windows CI job of inubit-mcp-server runs the same tests in about half of today's time,
because the test harness starts far fewer git processes. Baseline: PR #103 (merged as e79e40b6)
runs the Windows tests in three JVMs and cut the Maven run from 43 to 21 min. What is left is mostly
the 41 test classes that build workspaces through GitCli: every git start costs about 20x more on
Windows than on Linux (1714 s vs 80 s in one JVM). RepositoryImportTest alone takes 8.7 min and runs
last while the other JVMs idle. Direction: prepare a template repository once per test class and
copy it per test instead of git init and commit in every @BeforeEach; use a fake VersionHistoryPort
where git itself is not under test. Success criteria: Windows Maven run at most 12 min; no test
class above 3 min on Windows; Linux job not slower; same number of tests. Risk class: low, test code
only."

## Clarifications

### Session 2026-11-30 (spec review round 1, `reviews/spec-r1.md`)

- Q: Which tests must use real git and which may use the version history stand-in (FR-003 vs
  FR-004)? → A: A test class whose assertions concern the git history or the git adapter keeps real
  git; FR-004 takes precedence. Other test classes that get their version history from a test
  harness (`ExportHarness` and the import and deploy harnesses built on it) may use the stand-in.
  Test classes that get git through production `Wiring` keep it unchanged (FR-008). The plan
  decides per class and lists the decision (SC-005).
- Q: What does the git start counter count, and where does the count appear? → A: The git
  processes started through process launchers created in test code (the harnesses and the test
  helpers that run `git` themselves). Git starts of `GitCli` instances built by production `Wiring`
  are not counted, and the report says so. The count is written per test class to a file under
  `target/git-starts/` and printed in the CI log of both jobs.
- Q: May the number of Windows test JVMs change? → A: No. Windows keeps three test JVMs
  (`-DforkCount=3`), Linux keeps the default; only the order and distribution of the classes over
  them may change. The gain has to come from fewer git starts.

### Session 2026-11-30 (spec review round 2, `reviews/spec-r2.md`)

- Q: Does a per-test copy of a template repository count as real git for FR-004? → A: Yes. A
  per-test copy of a template repository that real `git` commands prepared (FR-001) is a real git
  repository; test classes that assert on git history may use it. FR-003 lists it as "real git on a
  template copy".
- Q: What stays unchanged in a test class that gets git through production `Wiring`? → A: Only the
  git starts of that `Wiring` (FR-008). Repository setup that the class does with its own test-side
  `git` calls (e.g. the `git -C workspace` helper of `TwoProfilesTest`) falls under FR-001 like any
  other test code. This refines the round-1 answer above.
- Q: To which class are the git starts of preparing a per-JVM template counted, and which test runs
  write counts? → A: They are reported on a line of their own per template, not attributed to a
  class. Every test JVM of all three test runs (unit run, serial unit run, integration run) writes
  its counts.
- Q: Where is the before/after comparison of git starts recorded? → A: In
  `specs/027-windows-ci-git-starts/validation.md`, as in earlier features.

## Background

The CI pipeline has two jobs: `build` on Linux and `windows` on Windows. Since PR #103 the Windows
job runs the unit tests in three test JVMs. Its time still goes mostly to `git` processes: 41 test
classes (count from the Intent), most of them through the shared export, deploy and import
harnesses, build a workspace with a real git
repository, and most of them create and commit that repository again before every single test.
Starting a `git` process costs about 20 times more on Windows than on Linux (1714 s against 80 s of
git time in one JVM).

Baseline measured on `main` before this feature (CI run of `b4585783`, 2026-11-28, and of
`6f46ea68`, 2026-11-29):

| Measure | Linux job | Windows job |
|---|---|---|
| Maven run (`Total time`) | 9:51 min and 9:28 min | 20:12 min |
| Tests run (unit run / serial unit run / integration run) | 11719 / 18 / 4 | 11881 / 18 / 4 |
| Tests skipped (unit run) | 61 | 157 |
| Slowest test classes | – | `RepositoryImportTest` 401 s, `ImportServiceTest` 141 s, `ImportServiceVersionTest` 132 s, `WindowsProcessTreeTest` 129 s, `RepositoryImportFailureTest` 126 s, `ImportRecoveryTest` 122 s, `RepositoryChangeSetTest` 118 s, `ImportTagTest` 105 s |

`RepositoryImportTest` is the single longest class; it ends last while the other test JVMs are
already idle, so it sets the length of the whole run.

The Windows run of `6f46ea68` did not finish (its build step was still running when the job ended
after 47 min); that run is not used as a baseline and its cause is not part of this feature (see Out
of Scope).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - A Windows CI run takes about half the time (Priority: P1)

As the developer of inubit-mcp-server, I open a pull request and the Windows job reports its result
in about half of today's time, so a change waits for one slow job instead of two and a red Windows
result reaches me while I still remember the change.

**Why this priority**: This is the outcome of the Intent. The Windows job is the longest step
between a pushed change and a mergeable pull request.

**Independent Test**: Run the CI pipeline on the feature branch and read the Maven `Total time` of
the Windows job.

**Acceptance Scenarios**:

1. **Given** the feature is complete, **When** the CI pipeline runs on the pull request and on the
   first `main` commit after the merge, **Then** the Windows Maven run takes at most 12 min in each
   of these runs.
2. **Given** the same runs, **When** the per-class test times of the Windows job are read, **Then**
   no test class takes longer than 3 min.

---

### User Story 2 - The tests keep proving the same things (Priority: P1)

As the developer, I rely on the suite as a safety net: speeding it up must not remove tests, skip
tests, or stop checking the git behavior that the product depends on (history of exported and
imported artifacts, commits, tags, restore).

**Why this priority**: A faster suite that proves less is not an improvement; the constitution
(Principle III) makes the tests the safety guarantee.

**Independent Test**: Compare the test counts of a CI run on the branch with the baseline table, and
check that every test that asserts on repository history still runs against a real git repository.

**Acceptance Scenarios**:

1. **Given** the feature is complete, **When** the CI pipeline runs, **Then** each of the three test
   runs reports the same number of tests run as the baseline on each platform (SC-004), and the
   number of skipped tests is not higher.
2. **Given** a test class with any assertion about the content of the git history (commits,
   messages, tags, file states in a commit, restore from history) or about the git adapter itself,
   **When** it runs, **Then** it runs against a real git repository: one created by real `git`
   commands, or a per-test copy of a template repository that real `git` commands prepared (FR-001).
3. **Given** a test class without such an assertion that gets its version history from a test
   harness, **When** it runs, **Then** it may use the version history stand-in instead of a real
   repository; the plan states for each such class whether it does.
4. **Given** a test class that gets git through production `Wiring`, **When** it runs, **Then** the
   git starts of that `Wiring` stay as today (FR-008); repository setup done by the class's own test
   code falls under FR-001.

---

### User Story 3 - The Linux job does not pay for it (Priority: P2)

As the developer, I do not want the Windows gain to cost time on the Linux job, which is also the
job the release relies on.

**Why this priority**: A guard on the outcome, not the outcome itself.

**Independent Test**: Read the Maven `Total time` of the Linux job in the same CI runs as Story 1.

**Acceptance Scenarios**:

1. **Given** the feature is complete, **When** the CI pipeline runs on the pull request and on the
   first `main` commit after the merge, **Then** the Linux Maven run takes at most 10:50 min (the
   slower baseline run of 9:51 min plus 10 % for run-to-run noise) in each run.

---

### User Story 4 - The number of git starts is visible (Priority: P3)

As the developer, I can see how many git processes each test class starts, so a new test that falls
back to creating a repository per test is noticed before the Windows job slows down again.

**Why this priority**: Keeps the gain; not needed to reach it.

**Independent Test**: Run the unit tests locally on any platform and read the reported git start
counts.

**Acceptance Scenarios**:

1. **Given** a test run, **When** it ends, **Then** the number of git processes started through
   launchers created in test code is written per test class to `target/git-starts/`, on Linux as
   well as on Windows, git starts that prepare a per-JVM template are written on a line of their own
   per template, and the report states that git starts through production `Wiring` are not counted.
2. **Given** a CI run, **When** the tests have ended, **Then** the counts of every test JVM of the
   three test runs (unit run, serial unit run, integration run) appear in the CI log of the Linux and
   of the Windows job.
3. **Given** the counter is added and measured on the unchanged tests first, before any test class
   is converted, **When** the before and after counts are compared for the same test classes,
   **Then** the comparison is recorded in `specs/027-windows-ci-git-starts/validation.md`.

### Edge Cases

- Test JVMs run in parallel: a prepared template repository must never be shared in a way that lets
  one test see or change another test's repository, in the same JVM or across JVMs.
- A test changes its workspace (commits, tags, deletes files): the next test of the class starts
  from the unchanged template, not from the state the previous test left.
- A test needs a repository state the template does not have (empty repository, no initial commit,
  a broken or locked repository): it still builds that state itself; only the common starting state
  comes from the template.
- Copying a repository on Windows: the copy must work with read-only git object files and with
  long paths, and leave nothing behind that blocks the deletion of the temporary directory.
- The template is prepared with the same git identity, line-ending and configuration settings the
  per-test setup uses today, so tests that check commit authors or file contents see the same
  values.
- The serial test group (performance and timing tests run in their own single JVM): a test whose
  measured step includes git operations keeps using real git for that step, and its time threshold
  stays unchanged.
- A measured CI run (SC-001 to SC-003) hangs or is cancelled, like the Windows run of `6f46ea68`:
  it is re-run once, and the hang is recorded as a separate finding on IMC-15. A run that finishes
  and misses a target counts as a miss; the targets are not raised.
- The pull request run meets the targets but the first `main` run after the merge misses one: the
  feature has not met its success criteria; the miss is reported on IMC-15 with the run link as a
  follow-up, not fixed by changing the targets.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Test classes that need a git repository with the same starting state in every test
  MUST create that starting state at most once per test class (or once per test JVM) and give each
  test its own independent copy of it.
- **FR-002**: Each test MUST still get a repository that no other test can see or change, also when
  test JVMs and test classes run in parallel.
- **FR-003**: A test class that is not covered by FR-004 and gets its version history from a test
  harness (`ExportHarness` and the import and deploy harnesses built on it) MAY use the version
  history stand-in instead of real git. A test class that gets git through production `Wiring`
  keeps the git starts of that `Wiring` unchanged (FR-008); the repository setup done by its own
  test code falls under FR-001 like any other test class. The plan lists for each test class that
  starts git whether it keeps real git as today, uses real git on a template copy (FR-001), or uses
  the stand-in.
- **FR-004**: A test class with any assertion about the git history or the git adapter (see Story
  2, scenario 2) MUST keep running against real git repositories and real `git` commands. A
  per-test copy of a template repository that real `git` commands prepared (FR-001) counts as a
  real git repository. FR-004 takes precedence over FR-003.
- **FR-005**: The number of tests run in each of the three test runs MUST stay the same on each
  platform, and the number of skipped tests MUST NOT rise, against the baseline as defined in
  SC-004; no test may be removed, disabled, merged into another or moved to the live-only groups to
  meet the time targets. No assertion is removed or weakened and no time threshold is raised,
  except where the stand-in replaces git under FR-003 and the assertion moves to what the stand-in
  recorded.
- **FR-006**: Test code MUST count the git processes started through process launchers created in
  test code (the harnesses and the test helpers that run `git` themselves) and, at the end of each
  test JVM of all three test runs (unit run, serial unit run, integration run), write one line per
  test class (class name, count) to a file under `target/git-starts/`. Git starts that prepare a
  per-JVM template (FR-001, FR-009) are written on a line of their own per template, not attributed
  to a test class. The report states that git starts of `GitCli` instances built by production
  `Wiring` are not counted. The CI jobs on Linux and Windows print these counts in their log
  (Story 4).
- **FR-007**: The number of test JVMs per platform MUST stay as today (Windows three, via
  `-DforkCount=3`; Linux the default). Only the order and distribution of test classes over them MAY
  change (for example so that the longest class does not run last), as long as FR-002 and FR-005
  hold.
- **FR-008**: Production code and the shipped JAR MUST NOT change. Changes are limited to test
  sources, test resources and the test-run configuration of the build and CI. If a target can only
  be reached with a production change, the work stops at that point and a Question is raised.
- **FR-009**: Per-test repositories and copies, and per-class templates, MUST live below a
  JUnit-managed temporary directory (per test or per class) and be removed with it; per-JVM
  templates MUST live below `java.io.tmpdir` or `target/` and be removed when the JVM ends at the
  latest. Nothing is written to the developer's home directory (feature 023 stays satisfied).

### Key Entities

- **Template repository**: a git repository in the common starting state of a test class (initial
  commit, configuration, identity), prepared once and only read afterwards.
- **Test workspace**: the per-test copy of a template repository (or a fresh repository where the
  test needs another state) that the test may change freely.
- **Version history stand-in**: a test double for the version history that keeps what tests ask it
  to record and returns it, without starting processes.
- **Git start count**: the number of git processes started through launchers created in test code,
  per test class (or per per-JVM template) and per test JVM (FR-006).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: The Windows CI Maven run takes at most 12 min (baseline 20:12 min) on the pull request
  run and on the first `main` run after the merge.
- **SC-002**: No test class takes longer than 3 min in those Windows runs (baseline: the longest
  class takes 401 s).
- **SC-003**: The Linux CI Maven run takes at most 10:50 min in the same runs (baseline 9:28 and
  9:51 min).
- **SC-004**: Each test run reports the same number of tests run as the baseline (Linux 11719 / 18 /
  4, Windows 11881 / 18 / 4), with no more skipped tests (Linux 61, Windows 157), unless tests added
  on `main` in the meantime change the baseline, in which case the baseline is re-read from the
  `main` commit the branch is based on.
- **SC-005**: The plan lists, from the base commit of the branch, every test class that asserts on
  git history or on the git adapter, and states for each that it still uses real git afterwards
  (FR-004); the implementation review checks that list.

## Out of Scope

- Changes to production code, including the git adapter, its process launching or its error
  handling (FR-008).
- The unfinished Windows run of `6f46ea68` on 2026-11-29 (job ended after 47 min with the build step
  still running). It is not investigated or fixed here; if it recurs it is a separate finding.
- Faster git on the Windows runner itself (other runner images, git builds, file-system or
  antivirus settings of the runner).
- Speeding up test classes whose time does not come from git processes, such as
  `WindowsProcessTreeTest`, beyond what FR-007 gives by distributing them.
- The live test groups (`live`, `live-store`), which do not run in CI.

## Assumptions

- The success criteria of IMC-15, marked as a proposal in the Intent, were approved with the Intent
  (I2) and are taken as they are.
- "Same number of tests" means the counts the test runner reports per run, compared per platform;
  the two platforms differ today because some tests run only on one of them.
- The 10 % allowance on the Linux job covers the run-to-run variation of the hosted runners (the two
  baseline runs differ by 23 s); it is not a budget for slower tests.
- Times are read from the Maven `Total time` of the CI build step and from the per-class
  `Time elapsed` lines of the test runner, on GitHub-hosted `windows-latest` and `ubuntu-latest`
  runners with the current three test JVMs on Windows, which stay as they are (FR-007).
- The number of test classes that start git (41 in the Intent; a source search on `main` at
  `6f46ea68` finds 43 test sources that refer to git, harnesses and helpers included) is
  approximate; the plan establishes the exact list.
- Risk class low: only test code and test configuration change, so no production behavior is at
  risk; a test that silently stops checking something is the main risk and is covered by FR-004,
  FR-005 and SC-005.
