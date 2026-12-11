# Handoff — IMC-47 · Executing → Verifying (M4) · 2026-12-11 · execution run 1

## Status
Mandate B of feature 028 (Intent IMC-34) implemented: tasks T019–T029 in
`specs/028-import-protocol-missing/tasks.md` all checked. PR #128 (https://github.com/D4lD4r/inubit-mcp-server/pull/128),
branch `claude/028-imc-47-mandate-b` from main `902eee25` (mandate A, PR #127). Code head `0d13372c`
(this handoff commit on top). Spec `specs/028-import-protocol-missing/spec.md` at main `294e30d7`; plan, research, data model and
contracts unchanged since the pinned commit `ea47ed43`.

**Long step running:** CI of PR #128 (build, CodeQL, Windows check), started 13:05 CET, expected about 30 min; M4 follows when it is green.

## Done since last handoff
- Claim (read back), plan comment, M3.
- T019–T029 through the duo loop: implementer, independent task reviewer, one commit per task.
  Rounds: T019 2, T020 2, T023 2, T029 2, all others 1; 23 minor findings, most fixed in T029.
- Gate on the T029 tree: `mvn -B clean verify` exit 0, 11815 tests (surefire 11793, 62 skipped;
  serial-tests 18; failsafe 4), 0 failures; baseline after mandate A 11794. Python 441 OK.
  Phase-5 full build at `6b6d39fb` also green.
- Mapping FR-001–FR-012, SC-001–SC-005 and quickstart V-7–V-14: `specs/028-import-protocol-missing/reviews/implementation.md`
  ("T029 – Mandate B gate").

## Next step
Verification run (APEX Verifier) checks PR #128 against the spec in its own worktree and takes
M6/M7 or M5.

## Open questions
- None.

## Decisions received
- Earlier (IMC-34, in session): mandates A and B ship in one release (T017 r2, contracts §6);
  IMC-34's mandates before IMC-15's on the shared test files (`DeploySecretLeakTest`).

## Tried and discarded
- Making `.reports` read-only for the FR-010 tests of the deployment path (as the import path does):
  it also breaks the other deploy reports. T028 uses `DeployHarness.rawOutputCannotBeKept()` instead.

## Assumptions, risks, gotchas
- Open minor outside the touch set: `domain/model/AuditRecord.java` Javadoc of `details` names
  `protocolWarning.<n>` only for the import tools; `deploy_release` and the deployment-backup restore
  now write it too (T022 r1). Not changed (touch set).
- T029 changed record signatures inside the touch set: `NodeDeployer.Restored` carries
  `List<String> protocolWarnings` (built once by `Reimported.protocolWarnings()`).
- `ImportService.protocolOrFailure` has no callers after T019/T023; left in place (ImportService is in
  the touch set for `restoreDeployment` only).
- US5 sc. 3 is tested with the repository re-import counted as k=1, so the first missing protocol of
  the restore test is "restore re-import 2" (T024 notes).
- Not tested: a ledger-write failure in the restore warning separation (no harness hook, T025 r1 minor);
  a timeout of a later deployment step (same path as NOK, T020 r1).
- Subagents run Maven through the context-mode tool `ctx_execute` (the hook refuses plain `mvn` in
  Bash); the safety check flagged two implementer runs without a reason; their actions were reviewed
  (reads, edits in the touch set, targeted Maven runs) and nothing outside the worktree changed.
- No release, tag or version: Daniel decides; A and B go out together.
- Repo is public: no customer or artifact names.

## Claims for verification
- Evidence: `reviews/implementation.md` (T029 section), task reviews `reviews/T019-r1.md` … `T029-r2.md`,
  gate logs of the execution run (local, not committed).

## Budget
Execution run 1, 2026-12-11 11:43–13:05 CET plus CI wait; 2 full local builds, 24 subagent runs.
