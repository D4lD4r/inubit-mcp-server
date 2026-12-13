# Verification — IMC-42 (feature 027, Mandate B) · round 1

**Verifier**: APEX Verifier (verification run, own worktree, detached at `b501ae95`) · 2026-12-13 00:05
**Artifact**: PR #131, branch `claude/027-imc-42-mandate-b`, head `b501ae95` (code identical to `f3ed7e4e`; later commits touch only `validation.md`, `tasks.md`, `reviews/T019-r1.md` and the handoff)
**Pinned spec**: `specs/027-windows-ci-git-starts/spec.md` at main `0172ccce` (not changed by the PR); plan, research D-10 – D-12 and tasks at `4d8a491f` (approved in `reviews/plan-r2.md`)
**Scope**: Story 5 scenarios 1 – 4, FR-008, FR-010 – FR-013, SC-006; tasks T013 – T019
**Verdict**: **APPROVED**: 0 blockers, 0 majors, 6 minors (logged). Evidence is complete for risk class medium, so the card moves by M6 to `Awaiting approval` (M8 by the Product Engineer). The record file is named per card because `reviews/verification-r1.md` belongs to IMC-41.

## Own checks

| Check | Result |
|---|---|
| Base | merge base = `origin/main` = `d8df8380` (IMC-41 #129 merged); no rebase needed; PR mergeable |
| `mvn -B -ntp clean verify` (own worktree, macOS, git 2.56.1) | exit 0, BUILD SUCCESS, 11:20; 11855 (62 skipped) + 18 + 4 tests, 0 failures, 0 errors (equals the claim) |
| Own git-start reports | unit 16729 + serial 667 + integration 0 = 17396; Linux CI claim 17395, the +1 is `NoCustomerIdentifiersTest` locally, as in Mandate A. `RepositoryImportTest` 3478 (equals `validation.md`) |
| Targeted run at head | `GitCliStartsTest` 34/0, `GitCliTest` 31/0 (1 skipped, file unchanged), `RepositoryImportTest` 47, `RepositoryImportFailureTest` 12, `RepositoryChangeSetTest` 24, `RepositoryRestoreTest` 16, `RepositoryStepTest` 15, `WorkspaceExportTest` 21, `ImportArtifactsToolTest` 14, `PortsTest` 13, `SecretLeakTest` 2: 229 run, 0 failures |
| FR-013 test-first, `f7fd27b4` (T014, `src/main` = main) | `GitCliStartsTest` 24 characterization tests, all green on the unchanged `GitCli` |
| FR-013 test-first, `ee19fc7c` (T015, `src/main` = main) | 30 run, exactly 3 failures, all start-count tests: `showTakesOneGitStart`, `lastServerStateAndLocalChangesTakeOneGitStartInARepositoryWithCommits`, `lastServerStateAndLocalChangesTakeTwoGitStartsInADirectoryThatIsNoRepository`; every characterization test green |
| Mutation 1: `show` treats a tree as a blob | `showOfAMissingFileOrADirectoryIsEmpty` and `GitCliTest.showReturnsTheContentOfAFileAtARevision` fail; reverted |
| Mutation 2: missing commit answer accepted instead of `IllegalArgumentException` | 7 `GitCliStartsTest` + `GitCliTest.showFailsForACommitThatIsNotInTheHistory` fail; reverted |
| Mutation 3: `log` without `--ignore-missing` | `lastServerStateAndLocalChangesTakeOneGitStartBeforeTheFirstCommit` fails (result unchanged through the fallback, only the count catches it); reverted |
| Mutation 4: short or failed blob accepted | `aBlobReadThatExitsNonZeroAfter…` and `aBlobShorterThanItsHeaderAnnounces…` fail; reverted; worktree clean |
| CI `f3ed7e4e` (run 49029450026) | build and windows green; Linux 11855/18/4 (61 skipped), `GitCliStartsTest` 34 and `GitCliTest` 31 green; Windows 12017/18/4 (160 skipped), `GitCliStartsTest` 34 (6.7 s) and `GitCliTest` 31 green, 14:13. Equals `validation.md` |
| CI `b501ae95` (run 49031312002) | build green (12:31), CodeQL green. windows attempt 1 failed after 48 min: "The hosted runner lost communication with the server", no test result, no log (infrastructure). Rerun once (attempt 2, job 150831793964): green, 12017/18/4 (160 skipped), `GitCliStartsTest` 34 and `GitCliTest` 31 green, 15:38 |
| git 2.32 (T013) | `builtin/cat-file.c` at `v2.32.0` prints `%s missing` and `%s ambiguous`; `Documentation/rev-list-options.txt` at `v2.32.0` lists `--ignore-missing`. Minimum git version unchanged |
| Touch set | `src/main` changes `GitCli.java` only; `src/test` adds `GitCliStartsTest.java` only; `validation.md` changes section B only; `research.md` adds lines under D-10 and D-11 only; `tasks.md` only the T013 – T019 checkboxes; rest is work state and review files. `spec.md` and `plan.md` untouched |

## Code review of `GitCli` (against FR-010)

- `show`: one `cat-file --batch` start with `<commit>^{commit}` and `<commit>:<path>` on standard input. Commit `missing` / `ambiguous` → `IllegalArgumentException` with the old message; file `missing`, a tree or any non-blob → empty; exit before the commit answer → `IllegalArgumentException`, exit before the file header → empty (both as the tolerated starts of the old code); exit or short content after a blob header → `ToolErrorException` built by the same `unusable(…)` path. LF/CR paths keep the three old starts. No content filters, as before.
- `lastServerState` / `localChanges`: explicit `HEAD` plus `--ignore-missing`; output parsing unchanged. Non-zero exit → `rev-parse` decides: no commit → empty (as before), else the `log` failure is thrown as `run` threw it.
- `start`: command, safety options, environment, timeout and process stopping unchanged; standard input now carries the batch lines (empty for every other start); both drains start before the write, so no pipe deadlock. Writes, `status`, `changedPaths` untouched. No reuse store (D-12), so FR-011 and FR-012 hold by keeping nothing.

## Spec items

| Item | Evidence | Status |
|---|---|---|
| Story 5 sc. 1 / FR-010 | characterization tests cover no commit, file present, missing, directory, unknown commit, commit removed after an earlier read, workspace re-initialised, abbreviated and full ids, trailers with and without server state, spaces and non-ASCII paths, timeout, start failure, non-zero exits; green before (`f7fd27b4`) and after (head), Linux and Windows CI | met |
| Story 5 sc. 2 / SC-006 | start-count tests red first (`ee19fc7c`), green after; `validation.md` section B: `show` 3 → 1, `lastServerState` / `localChanges` 2 → 1, unborn 1 → 1, no repository 1 → 2 (accepted, D-11) | met |
| Story 5 sc. 3 / FR-011 | `aCommitMadeOutsideGitCliIsReflectedByTheNextRead`, `aCommitRemovedAfterAnEarlierReadIsUnknownAgain`; no answer is kept | met |
| Story 5 sc. 4 | `GitCliTest` and the callers' tests unchanged and green (own full build, CI) | met |
| FR-008 | `git diff origin/main...b501ae95 -- src/main`: `GitCli.java` only; `VersionHistoryPort` and public methods unchanged | met |
| FR-012 | no reuse store | met (vacuously, D-12) |
| FR-013 | test-first observed at `f7fd27b4` / `ee19fc7c`; `GitCliTest` keeps all assertions (file unchanged) | met |

## Minor findings (logged)

1. 64 MiB output limit: the batch output also carries the commit object and two headers, so a blob within a few hundred bytes below 64 MiB now ends in `ToolErrorException` (INTERNAL, "more than … bytes") where it was returned before. Narrow FR-010 deviation, named in the Javadoc and research D-10 and accepted as plan-review r2 minor 1.
2. A directory that is no repository takes 2 starts instead of 1 (accepted in D-11; results equal).
3. `validation.md` section B: the `localChanges` "before" count of 2 is derived from the code; the plain assertions stop at `lastServerState` (T015 minor, open).
4. The `localChanges` case with the spaces/non-ASCII path asserts only an empty list (T014 minor, open); `show` and `lastServerState` cover that path.
5. Time targets: Windows 14:13 (> 12 min, SC-001) and `RepositoryImportTest` 261.4 s (> 180 s, SC-002) are not reached by Mandate B alone; they are Mandate D's success criteria, recorded for C and D. `RestoreServiceTest` got slower (82 → 102 s) with fewer starts, not analysed.
6. Windows CI attempt 1 on `b501ae95` ended after 48 min with "The hosted runner lost communication with the server" and no test result; same code green in run 49029450026. Rerun once as the spec's edge case prescribes; attempt 2 green. Candidate Loop finding if it recurs.

## Claims of the handoff

All claims held: start counts, test-first order, unchanged `GitCliTest` and callers, `src/main` = `GitCli.java`, local and CI test counts, git-start totals. The open minors were disclosed by the executor.
