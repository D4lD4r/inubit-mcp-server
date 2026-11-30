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
| Tests run (parallel unit run / serial unit run / integration run) | 11719 / 18 / 4 | 11881 / 18 / 4 |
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
   runs reports the same number of tests run as the baseline on each platform, and the number of
   skipped tests is not higher.
2. **Given** a test whose assertion is about the content of the git history (commits, messages,
   tags, file states in a commit, restore from history) or about the git adapter itself, **When** it
   runs, **Then** it runs against a real git repository created by real `git` commands.
3. **Given** a test where the version history is only a collaborator and not under test, **When** it
   runs, **Then** it may use a stand-in for the version history instead of a real repository.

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

1. **Given** a test run, **When** it ends, **Then** the number of git processes started by the test
   harness is available per test class, on Linux as well as on Windows.
2. **Given** the counts before and after the feature, **When** they are compared for the same test
   classes, **Then** the comparison is recorded in the feature's validation evidence.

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
- The serial test group (performance and timing tests run in their own single JVM) keeps its
  timing assertions meaningful; a timing test must not get faster only because it no longer measures
  the step it is about.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Test classes that need a git repository with the same starting state in every test
  MUST create that starting state at most once per test class (or once per test JVM) and give each
  test its own independent copy of it.
- **FR-002**: Each test MUST still get a repository that no other test can see or change, also when
  test JVMs and test classes run in parallel.
- **FR-003**: Tests whose subject is not the version history MUST NOT start git processes for it;
  they use a stand-in for the version history that records what was asked of it.
- **FR-004**: Tests whose assertions concern the git history or the git adapter (see Story 2,
  scenario 2) MUST keep running against real git repositories and real `git` commands.
- **FR-005**: The number of tests run in each of the three test runs MUST stay the same on each
  platform, and the number of skipped tests MUST NOT rise; no test may be removed, disabled, merged
  into another or moved to the live-only groups to meet the time targets.
- **FR-006**: The test harness MUST count the git processes it starts and make the count per test
  class available at the end of a test run (Story 4).
- **FR-007**: The order and distribution of test classes over the parallel test JVMs MAY change
  (for example so that the longest class does not run last), as long as FR-002 and FR-005 hold.
- **FR-008**: Production code and the shipped JAR MUST NOT change. Changes are limited to test
  sources, test resources and the test-run configuration of the build and CI. If a target can only
  be reached with a production change, the work stops at that point and a Question is raised.
- **FR-009**: Temporary repositories, templates and copies MUST live below the test's temporary
  directories and be removed with them; nothing is written to the developer's home directory
  (feature 023 stays satisfied).

### Key Entities

- **Template repository**: a git repository in the common starting state of a test class (initial
  commit, configuration, identity), prepared once and only read afterwards.
- **Test workspace**: the per-test copy of a template repository (or a fresh repository where the
  test needs another state) that the test may change freely.
- **Version history stand-in**: a test double for the version history that keeps what tests ask it
  to record and returns it, without starting processes.
- **Git start count**: the number of git processes started by the test harness, per test class and
  per run.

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
- **SC-005**: Every test that asserted on git history before the feature still runs against a real
  repository afterwards (checked in the review against the list of such tests).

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
  runners with the current three test JVMs on Windows.
- The number of test classes that start git (41 in the Intent; a source search on `main` at
  `6f46ea68` finds 43 test sources that refer to git, harnesses and helpers included) is
  approximate; the plan establishes the exact list.
- Risk class low: only test code and test configuration change, so no production behavior is at
  risk; a test that silently stops checking something is the main risk and is covered by FR-004,
  FR-005 and SC-005.
