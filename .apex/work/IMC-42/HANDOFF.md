# Handoff — IMC-42 · Executing · 2026-12-12 · execution run (APEX Executor)

## Status
Claimed (M3) at 2026-12-12 21:43 CET by the execution run (APEX Executor), queued by the board sweep
(launcher entry `IMC-42-execution.json`). Branch `claude/027-imc-42-mandate-b` from `main` `d8df8380`
(IMC-41 merged; plan and tasks of feature 027 are on main). Worktree
`/Users/dadecker/Development/Privat/inubit-mcp-server-027b`.
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce` (Story 5, FR-008, FR-010 – FR-013, SC-006);
plan/tasks @ `4d8a491f` (approved, `reviews/plan-r2.md`). Task range T013 – T019.

## Done since last handoff
- Claim with read-back, plan comment, M3.
- T013 – T018 approved by independent task reviewers and pushed; review files
  `specs/027-windows-ci-git-starts/reviews/T013-r1.md` … `T018-r1.md`.
- Full `mvn -B -ntp clean verify` at `402fab03`: exit 0, 11:15 min, 11855 (62 skipped) / 18 / 4.
- PR #131 (https://github.com/D4lD4r/inubit-mcp-server/pull/131) opened.

## Next step
**Waiting now (2026-12-12 22:19 CET): CI of PR #131 (Linux build ~9 min, Windows ~20 min, until about
22:44).** Then T019 (after counts and CI times in `validation.md` section B), M4.

## Open questions
- None.

## Decisions received
- Risk class medium (Daniel, 2026-12-09).

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- Plan review r2 minor 1 (D-10 / T016): exit before the line-2 header → `Optional.empty()` (today's
  tolerated `cat-file -t`); exit or short content after a `blob` header → `ToolErrorException`; name the
  64 MiB Drain edge (the batch stdout also carries the commit object).
- Full `mvn -B -ntp clean verify` takes ~14 min; run by the orchestrator, not by subagents.
- Windows CI flake (2 import tests `PRECONDITION_FAILED … the workspace could not be restored`) is known
  from IMC-41; a rerun is the remedy if it recurs.

## Claims for verification
- None yet.

## Budget
Not metered in the pilot.
