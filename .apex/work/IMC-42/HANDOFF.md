# Handoff — IMC-42 · Executing → Verifying · 2026-12-12 · execution run (APEX Executor)

## Status
Execution done; M4 Executing → Verifying. PR #131 (https://github.com/D4lD4r/inubit-mcp-server/pull/131),
branch `claude/027-imc-42-mandate-b`, base `main` `d8df8380`. Code at `f3ed7e4e`; later commits touch only
`validation.md`, `tasks.md`, reviews and this handoff.
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce` (Story 5, FR-008, FR-010 – FR-013, SC-006);
plan/tasks @ `4d8a491f` (`reviews/plan-r2.md`). Tasks T013 – T019 all `[X]`.

## Done since last handoff
- T013 – T019 through `d4ld4r-speckit-duo:implement` (implementer, then independent task reviewer).
  Rounds: T013 1, T014 3 (r3 = Windows CI fix), T015 2, T016 1, T017 1, T018 1, T019 1. Review files
  `specs/027-windows-ci-git-starts/reviews/T013-r1.md` … `T019-r1.md`. 10 minor findings logged, none open
  as blocker or major.
- `GitCli`: `show` via one `cat-file --batch` start (D-10 + plan-r2 minor 1 exit-stage mapping);
  `lastServerState` / `localChanges` via one `log --ignore-missing … HEAD` start with `rev-parse`
  fallback (D-11). New `GitCliStartsTest` (34 tests).
- Local `mvn -B -ntp clean verify` at `402fab03` (code = T017): exit 0, 11:15, 11855 (62 skipped) / 18 / 4.
- CI run 49029450026 at `f3ed7e4e`: build (Linux) and windows green, CodeQL green.

## Next step
Verification run (APEX Verifier): check PR #131 against the spec in an own worktree; evidence package;
M6 (risk class medium) or M5.

## Open questions
- None.

## Decisions received
- Risk class medium (Daniel, 2026-12-09).

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- Windows run 49027582219 (head `34ca3668`) red: `GitCliStartsTest.aWorkspaceDeletedAndInitialisedAgainForgetsEarlierCommits`
  `AccessDenied` deleting read-only `.git\objects` files; test helper fixed in `f3ed7e4e` (T014-r3).
- FR-008 evidence: use `git diff origin/main -- src/main` (local `main` ref is stale at `c365613e`, T018 minor).
- D-13 / SC-001 / SC-002: starts −50.4 % as estimated, but Windows 14:13 (> 12 min) and `RepositoryImportTest`
  261.4 s (> 180 s) miss with Mandate B alone; recorded in `validation.md` section B for Mandates C and D.
  `RestoreServiceTest` slower (82 s → 102 s) with fewer starts, not analysed.
- Open minors worth a look: T016 `batchHeader` catches all `RuntimeException` and treats a negative size as absent
  (garbage git output only); T016 LF/CR test `continue`s instead of an assumption on Windows; T017 `logOfHead` lets
  callers pass `HEAD -- <pathspec>`; T015 `localChanges` "before" count derived from code, not observed.
- 64 MiB Drain bound: the batch stdout also carries the commit object, so the largest readable blob is a few
  hundred bytes smaller than before (Javadoc of `show`, research D-10).

## Claims for verification
- `show` 3 → 1 start, `lastServerState` / `localChanges` 2 → 1 (with commits), unborn 1 → 1, no repository 1 → 2
  (accepted, D-11): `GitCliStartsTest`, `validation.md` section B.
- Same results and failures: characterization tests observed green before the change (T014), start-count tests
  observed red first (T015); `GitCliTest` and callers' tests unchanged and green.
- `src/main` changes `GitCli.java` only; interface, writes, `status`, `changedPaths` unchanged.

## Budget
Not metered in the pilot.
