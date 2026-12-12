# Handoff — IMC-43 · Executing · 2026-12-12 · execution run (APEX Executor)

## Status
Mandate C of feature 027 (IMC-15), task range T020 – T026. Claimed (M3) 2026-12-12 23:14.
Branch `claude/027-imc-43-mandate-c`, cut from `main` `d8df8380` (IMC-41 and IMC-45 merged).
Worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-027c`.
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce`; plan and tasks on `main`
(`specs/027-windows-ci-git-starts/plan.md`, `tasks.md`).

Progress: T020 – T025 done (reviews `reviews/T020-r1.md` … `T025-r1.md`), T026 in progress.
PR #132 (https://github.com/D4lD4r/inubit-mcp-server/pull/132).

**Running now (2026-12-13 00:23 CET):** CI of PR #132 (Linux and Windows jobs), expected ~45 min; T026 reads it.
Local "after" git-start reports saved at `/private/tmp/claude-502/s/536439399141/scratchpad/git-starts-after/`.

## Done since last handoff
- Claim with read-back, plan comment, M3.
- tasks.md T021 amended with plan review r2 minor 2 (clear the read-only flag on copies and before
  the shutdown-hook delete); T021 and T023 lines reworded to the API the tests fix.
- T020 `GitTemplatesTest`, T021 `GitTemplates`, T022 inventory (validation.md section C) and
  `ImportHarnessTemplateTest`, T023 `ImportHarness` from templates with seeded form
  `grpA(temp, Seed)` and shared seeds, T024 five `@BeforeEach` converted (−11 git starts per test). T025 full build green:
  unit 11848 / serial 18 / integration 4, 62 skipped, 13:32 min; nothing outside `target/`.

## Next step
T026: record local git starts after vs. Mandate A's before per class, templates per JVM, and the CI
runs of PR #132 in validation.md section C; then M4 when the head's checks are green.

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
