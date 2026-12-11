# Handoff — IMC-47 · Executing · 2026-12-11 · execution run 1

## Status
Executing. Phase 5 (T019–T022) done and pushed; head `6b6d39fb`. Phase 6 (T023–T025) in progress.

**Long step running:** full `mvn -B clean verify` plus Python tests for the phase-5 head `6b6d39fb` in a separate worktree (`../inubit-mcp-server-wt/imc-47-phase5`), started 12:07 CET, expected about 20 min.

Mandate B of feature 028 (Intent IMC-34): tasks T019–T029 in `specs/028-import-protocol-missing/tasks.md` (phases 5–7).
Branch `claude/028-imc-47-mandate-b` from main `902eee25` (Mandate A, PR #127, merged).
Spec `specs/028-import-protocol-missing/spec.md` at main `294e30d7`; plan, research, data model and contracts unchanged since
the pinned commit `ea47ed43` (only the T001–T018 checkboxes differ). Plan review: `reviews/plan-r2.md`
APPROVED.

## Done since last handoff
- Claim, plan comment, M3.
- T019, T020, T021, T022 approved by the task reviewer (`reviews/T019-r1..r2`, `T020-r1..r2`, `T021-r1`, `T022-r1`), one commit each.

## Next step
T023 (rollback re-import without protocol in `NodeDeployer.reimport`), then T024, T025.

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
