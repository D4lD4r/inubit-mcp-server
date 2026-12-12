# Verification — IMC-41 (feature 027, Mandate A) · round 1

**Verifier**: APEX Verifier (verification run, own worktree, detached at `ea91b8c3`) · 2026-12-12 16:30
**Artifact**: PR #129, branch `claude/027-imc-41-mandate-a`, head `ea91b8c3` (code identical to `4439471f`; later commits touch only `validation.md`, `tasks.md`, `reviews/T012-r1.md` and the handoff)
**Pinned spec**: `specs/027-windows-ci-git-starts/spec.md` at main `0172ccce` (unchanged on `main` `7e037078` and by the PR); plan and tasks at `4d8a491f` (approved in `reviews/plan-r2.md`)
**Scope**: Story 4 scenarios 1, 2 and 3 ("before"), FR-006; constraints FR-005, FR-007, FR-008, FR-009; tasks T001 – T012
**Verdict**: **APPROVED**: 0 blockers, 0 majors, 5 minors (logged). Evidence is complete for risk class medium, so the card moves by M6 to `Awaiting approval` (M8 by the Product Engineer).

## Own checks

| Check | Result |
|---|---|
| Base | merge base = `origin/main` = `7e037078` (IMC-45 #127, IMC-47 #128 merged); no rebase needed; PR mergeable |
| `mvn -B -ntp clean verify` (own worktree, macOS) | exit 0, BUILD SUCCESS, 13:52; 11821 (62 skipped) + 18 + 4 tests, 0 failures, 0 errors (equals the claim) |
| Own report files | `target/git-starts/` has `unit-*.txt`, `serial-*.txt`, `integration-*.txt`, each with the FR-006 header line; total 35044 (equals the claim for local macOS) |
| CI `4439471f` (run 48987180651) | build and windows green; Linux 11821/18/4 (61 skipped), Windows 11983/18/4 (160 skipped); "Print git starts" prints 3 files (Linux) and 7 files (Windows) with header; sums 35043 and 34843 (equal `validation.md`) |
| CI `d6694415` (run 48989474165, code identical) | build and windows green; Windows 11983/18/4 (160 skipped), 21:19 |
| CI `ea91b8c3` (run 48989484961, code identical) | build green; **windows red**: 2 errors, `ImportRollbackTest.aRefusedImportThatChangedNothingNeedsNoRollback` (45 s) and `ImportServiceRefusalTest.aReasonThatWouldBreakTheCheckinCommentIsInvalid` (35 s), both `PRECONDITION_FAILED: The export into … workspace failed (ToolErrorException) and the workspace could not be restored`. Same error on `main` `c365613e` on 2026-11-30 (run 46388608684, `RepositoryImportFailureTest`, `RepositoryImportTest`, about 36 s each), before this feature. Both classes pass in the two other runs of the same code. This is an existing Windows flake and Mandate A does not cause it (minor 5) |
| Baseline re-read (SC-004) | main CI run 48981189194 at `7e037078`: Linux 11793/18/4 (61), Windows 11955/18/4 (160). The branch adds exactly +28 unit tests (`GitStartsTest` 20, `GitStartsReportTest` 7, `GitStartsRegistrationTest` 1, counted in source); serial, integration and skipped are unchanged |
| Mutation 1: the counting launcher in `GitStarts.Counts.counting` no longer counts | 12 of 28 counter tests fail (`GitStartsTest` 8, `GitStartsReportTest` 4); reverted |
| Mutation 2: `junit.jupiter.extensions.autodetection.enabled=false` | `GitStartsRegistrationTest` fails; reverted; worktree clean |
| Touch set | every changed code, test, resource and CI file is inside the card's touch set; outside it are only work state (`.apex/work/IMC-15`, `IMC-41`) and the Spec Kit artifacts that come from the plan branch `8cc3a40d` |
| Plan artifacts | unchanged against `8cc3a40d` except the checkboxes T001 – T012 in `tasks.md`; `spec.md` not changed by the PR |
| `.apex/work/IMC-15/HANDOFF.md` | the branch version (plan review r2, 2026-12-10) is newer than the one on `main` (spec review r2, 2026-12-09) and replaces it on merge, as intended |

## Spec items

| Item | Evidence | Status |
|---|---|---|
| FR-006 | `GitStarts.counting` wraps the launchers of `ExportHarness` (and so `ImportHarness` and `DeployHarness`), `GitCliTest` and `SecretLeakTest`; `TestGit` counts every test-side git run. `GitStartsExtension` (auto-detected) writes `target/git-starts/<run>-<pid>.txt` at every close of the root context, with one line per class sorted (0 included), `template:<name>` lines and the header saying that production `Wiring` is not counted. `gitStarts.run` is set per surefire, serial and failsafe execution | met |
| Story 4 sc. 1 | own build and both CI jobs write the files; header present; the template line mechanism is tested (`GitStartsTest`, `GitStartsReportTest`). No template exists yet (Mandate C) | met |
| Story 4 sc. 2 | "Print git starts" (`if: always()`) in both jobs prints every JVM file of the three runs (Linux 3, Windows 7) | met |
| Story 4 sc. 3 ("before") | `validation.md` "Baseline before any change (A)": per-JVM files and totals, tests run and skipped, Maven time, ten slowest Windows classes. Cross-checked against the CI logs (sums 35043 / 34843; `RepositoryImportTest` 412.4 s / 47 tests) | met |
| FR-005 | test counts as above; every replaced git helper keeps its exit-code assertion (`TestGit.run` asserts zero; `ImportSecretLeakTest` and `SecretLeakTest` assert `exitCode()` as before; `DeploySecretLeakTest.objects` had none and has none; `IdentifierScanner` keeps empty-on-failure and the 60 s timeout). No test removed, disabled or moved | met |
| FR-007 | `pom.xml` diff adds only `systemPropertyVariables`; `ci.yml` adds only the print steps; `-DforkCount=3`, groups and run order unchanged | met |
| FR-008 | `git diff origin/main...HEAD -- src/main` is empty | met |
| FR-009 | reports only below `target/git-starts/` (temp file plus atomic move in the same folder); `TestGit` writes nothing and keeps `GIT_CONFIG_GLOBAL=/dev/null` | met |
| T010 acceptance grep | hits only `TestGit` and two fake `LaunchSpec` literals in `GitStartsTest` (start no git; known from T010-r1) | met |

## Minor findings (logged, not blocking)

1. **`unattributed` is reachable only before the first class.** `GitStarts.leaveClass` is never called (the extension has no `afterAll`), so a start between two classes counts for the previous class. No run shows an `unattributed` line. Known from T006-r1. Worth fixing when Mandate C adds templates.
2. **Attribution relies on sequential classes per JVM.** The current class is JVM-wide. This is correct today because no JUnit parallel execution is configured. Parallel classes would attribute starts wrongly; the Javadoc says so.
3. **`SecretLeakTest.gitObjects` now runs without system and global git configuration** (it used the caller's before). The assertion is unchanged and the behaviour now matches the other helpers. Known from T010-r1.
4. **The SC-004 text is stale.** `main` moved to 11793 / 11955, and Windows skipped tests rose from 157 to 160 before this branch (cause not analysed). The re-read baseline, which SC-004 allows, is the one that counts. Mandate D must compare against the re-read baseline + 28.
5. **Existing Windows flake.** `PRECONDITION_FAILED … the workspace could not be restored` (about 35 – 45 s per test) hit 2 import tests in run 48989484961, and other import tests on `main` `c365613e` (2026-11-30). It is a candidate for a Loop finding. The PR head checks must be green before the merge (integration run).

## Release and merge notes

Merge before IMC-42 and IMC-43 are claimed: their "before" numbers are measured on unchanged code (Story 4 sc. 3). Mandate A ships only test code and CI changes, so it is not coupled to any release.
