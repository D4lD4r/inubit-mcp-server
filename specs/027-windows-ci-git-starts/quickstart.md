# Quickstart: validating feature 027

How to check each success criterion. Numbers go into [validation.md](validation.md).

## Prerequisites

- JDK 21, Maven, git ≥ 2.32 on `PATH` (as for every build of this repository).
- For SC-001 – SC-003: push access to a branch with an open pull request against `main`, and the
  `gh` CLI.

## 1. Git start counts (Story 4, FR-006)

```bash
mvn -B -ntp clean verify
ls target/git-starts/
head -3 target/git-starts/unit-*.txt
```

Expected: one file per test JVM and run (`unit-<pid>.txt`, `serial-<pid>.txt`,
`integration-<pid>.txt`); the first line states that git starts through production `Wiring` are
not counted; every executed test class has a line, classes without git with `0`; templates on
`template:<name>` lines. In CI the step "Print git starts" shows the same files in the log of the
`build` and the `windows` job.

Before/after: the counts of the unconverted suite (first counter commit) and of the converted
suite are compared per class in `validation.md` (Story 4 scenario 3).

## 2. Same tests, same proof (Story 2, SC-004, SC-005, FR-004, FR-005)

```bash
mvn -B -ntp clean verify 2>&1 | grep -E 'Tests run: [0-9]+, Failures' | tail -3
```

Compare the three summary lines (unit run, serial run, integration run) per platform with the
baseline of spec SC-004 (Linux 11719 / 18 / 4, skipped 61; Windows 11881 / 18 / 4, skipped 157),
re-read from the base commit if `main` added tests. Then check the class decision table of
[plan.md](plan.md): every class keeps `real git` or uses a `template copy`; no stand-in exists
(research D-14), so `grep -rl InMemoryVersionHistory src/test` finds nothing.

```bash
mvn -B -ntp test -Dtest=GitTemplatesTest
```

Expected: green; it proves a template copy equals a fresh preparation and that copies are
independent (research D-6).

## 2b. The git adapter: same answers, fewer starts (Story 5, SC-006, FR-010 – FR-013)

```bash
mvn -B -ntp test -Dtest='GitCliTest,GitCliStartsTest'
```

Expected: green on Linux and in the `windows` CI job. `GitCliStartsTest` asserts the git starts per
call of `show` (1, was 3), `lastServerState` and `localChanges` (1 on a repository with commits,
was 2); the characterization cases of Story 5 scenario 1 (repository without any commit, file
present, file missing, directory, unknown commit, commit removed after an earlier read,
abbreviated and full ids, history with and without server-state trailers, paths with spaces and
non-ASCII characters) pass before and after the change. The before and after counts per read are
in `validation.md`. The callers' tests (`ChangeSetBuilder`, `ConflictDetector`, `RepositoryStep`
and the import, export and restore tests) pass without a change to their assertions (Story 5
scenario 4).

## 3. Windows and Linux time (Story 1, Story 3, SC-001 – SC-003)

Measured runs (spec review r3 minor 1): the **last CI run of the pull request before the merge**
and the **first CI run on `main` after the merge**.

```bash
gh run list --branch <feature-branch> --workflow CI --limit 1
gh run view <run-id> --log | grep -E 'Total time|Time elapsed: [0-9.]+ s -- in'
```

Expected per run: Windows `Total time` ≤ 12:00 min, no Windows class above 180 s, Linux
`Total time` ≤ 10:50 min. A run that hangs or is cancelled is re-run once and the hang is noted on
IMC-15; a finished run that misses a target is a miss (spec edge cases).
