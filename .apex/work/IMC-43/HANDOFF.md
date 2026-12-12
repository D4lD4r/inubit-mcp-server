# Handoff — IMC-43 · Executing · 2026-12-12 · execution run (APEX Executor)

## Status
Mandate C of feature 027 (IMC-15), task range T020 – T026. Claimed (M3) 2026-12-12 23:14.
Branch `claude/027-imc-43-mandate-c`, cut from `main` `d8df8380` (IMC-41 and IMC-45 merged).
Worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-027c`.
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce`; plan and tasks on `main`
(`specs/027-windows-ci-git-starts/plan.md`, `tasks.md`).

Progress: no task done yet. Next: T020.

## Done since last handoff
- Claim with read-back, plan comment, M3.
- tasks.md T021 amended with plan review r2 minor 2 (clear the read-only flag on copies and before
  the shutdown-hook delete).

## Next step
T020 via `d4ld4r-speckit-duo:implement` (implementer → task-reviewer), one commit and push per task.

## Open questions
- None.

## Decisions received
- IMC-34 (2026-12-10, Daniel): feature 028 mandates first; this branch is cut after IMC-45 merged.
- Risk class medium (Daniel, 2026-12-09).

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- research.md D-5 still says copies without `COPY_ATTRIBUTES` become writable; wrong on Windows
  (plan review r2 minor 2). research.md is outside this mandate's touch set; tasks.md T021 carries
  the correction. quickstart §2 `-Dtest=GitTemplatesTest` lacks `ImportHarnessTemplateTest`
  (minor 3), quickstart belongs to Mandate D (T032).
- Full `mvn -B -ntp clean verify` (~15 min) runs in the orchestrator, not in subagents.
- Known Windows CI flake: import tests `PRECONDITION_FAILED … the workspace could not be restored`
  (see IMC-41 handoff); rerun once if it recurs.
- Mandate B (IMC-42) runs in parallel; it owns validation.md section B, this mandate section C only.

## Claims for verification
- None yet.

## Budget
Not metered in the pilot.
