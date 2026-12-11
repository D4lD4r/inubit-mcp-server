# Handoff — IMC-47 · Executing · 2026-12-11 · execution run 1

## Status
Claimed (assignee APEX Executor, read back), plan posted, M3 Mandate ready → Executing.

Mandate B of feature 028 (Intent IMC-34): tasks T019–T029 in `specs/028-import-protocol-missing/tasks.md` (phases 5–7).
Branch `claude/028-imc-47-mandate-b` from main `902eee25` (Mandate A, PR #127, merged).
Spec `specs/028-import-protocol-missing/spec.md` at main `294e30d7`; plan, research, data model and contracts unchanged since
the pinned commit `ea47ed43` (only the T001–T018 checkboxes differ). Plan review: `reviews/plan-r2.md`
APPROVED.

## Done since last handoff
- Claim and plan comment on IMC-47; worktree and branch created.

## Next step
T019 (tests first in `application/DeployProtocolMissingTest.java`, then `NodeDeployer.send`/`deploy`) through the duo loop (`d4ld4r-speckit-duo:implement`), with T021 alongside.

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

## Claims for verification
- None yet.

## Budget
Execution run 1 started 2026-12-11 11:43 (CET).
