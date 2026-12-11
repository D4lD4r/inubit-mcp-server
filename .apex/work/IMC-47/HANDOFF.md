# Handoff — IMC-47 · Executing · 2026-12-11 · execution run 1

## Status
Executing. T019–T028 done and pushed; T029 (gate) implemented, not yet reviewed (head `13eee8a8` plus working-tree changes).

**Long step running:** full `mvn -B clean verify` plus Python tests for the T029 tree in the worktree, started 12:38 CET, expected about 20 min. Then the T029 task review, PR, M4.

Mandate B of feature 028 (Intent IMC-34): tasks T019–T029 in `specs/028-import-protocol-missing/tasks.md` (phases 5–7).
Branch `claude/028-imc-47-mandate-b` from main `902eee25` (Mandate A, PR #127, merged).
Spec `specs/028-import-protocol-missing/spec.md` at main `294e30d7`; plan, research, data model and contracts unchanged since
the pinned commit `ea47ed43` (only the T001–T018 checkboxes differ). Plan review: `reviews/plan-r2.md`
APPROVED.

## Done since last handoff
- Claim, plan comment, M3.
- T019–T028 approved by the task reviewer (`reviews/T0xx-r<n>.md`), one commit each, pushed.
- Phase-5 full build at `6b6d39fb` green (`mvn -B clean verify` exit 0, Python exit 0): [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0

## Next step
Fill the full-build figures into `reviews/implementation.md`, T029 task review, open the PR, M4 to Verifying, hand over to the verifier run.

## Open questions
- None.

## Decisions received
- Earlier (IMC-34, in session): mandates A and B ship in one release (T017 r2, contracts §6);
  IMC-34's mandates before IMC-15's on the shared test files (`DeploySecretLeakTest`).

## Tried and discarded
- Nothing yet.

## Assumptions, risks, gotchas
- Work happens in the worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-028b`; the main
  checkout holds unrelated local changes in `.claude/skills/`.
- From the IMC-45 verification for this mandate: `DeployHarness` scrubber gap; "until mandate B"
  lines in `docs/tools.md` and `CHANGELOG.md` to replace; `ImportService.protocolOrFailure` still
  used by `NodeDeployer` (mechanical T004 behaviour to revert in T019 and T023).
- plan-r2 minors in scope: manifest `warnings` of a deployment-backup restore are written by
  `NodeDeployer.restore` (T025); T020/T022/T025/T028 name no test file (default:
  `DeployProtocolMissingTest` / `RestoreDeploymentTest`).
- Full `mvn -B clean verify` takes about 15 min; it runs from the orchestrator, never in subagents.
- Offline tests only; no INUBIT node, no StartCLI (autonomy level of the card).
- No customer or artifact names in code, fixtures, commits or PR text.
- Open minor (T022 r1): `domain/model/AuditRecord.java` Javadoc of `details` names `protocolWarning.<n>` only for import tools; the file is outside the touch set, left as a finding for the verifier.

## Claims for verification
- None yet.

## Budget
Execution run 1 started 2026-12-11 11:43 (CET).
