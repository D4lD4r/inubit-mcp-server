# Handoff — IMC-44 · Mandate ready → Executing · 2026-12-13 · run IMC-44-execution-20261213094357 (APEX Executor)

## Status
Executing. T027 done (reviewed, `reviews/T027-r1.md`). Draft PR #133 (https://github.com/D4lD4r/inubit-mcp-server/pull/133).
**Long step running (2026-12-13 09:47):** waiting for the CI run of PR #133 (both jobs) for T028; expected ~25 min (Windows job ~15 – 22 min plus setup).
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce`; plan and tasks @ `4d8a491f` (now on `main`).
Branch `claude/027-imc-44-mandate-d`, cut from `main` `c1af0aca` (Mandates A, B, C merged). Task range T027 – T032.

## Done since last handoff
- Claim with read-back (assignee APEX Executor, state Mandate ready).
- Worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-027d`; `git check-ignore --no-index .apex/work/IMC-44/HANDOFF.md`: no match.

## Next step
T028: read the CI run of PR #133 per quickstart §3 and record it in validation.md section D.

## Open questions
- None yet. A missed target is raised as a Question on IMC-15 with the run link (T031, card).

## Decisions received
- IMC-34 (2026-12-10, Daniel): feature 028 mandates first (done).
- Risk class medium (Daniel, 2026-12-09).

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- Early signal, CI run 49085924313 (PR #132 head `64515fe1` = main + B + C): Windows Maven 14:15 min
  (SC-001 ≤ 12:00), slowest Windows class `RepositoryImportTest` 206.1 s (SC-002 ≤ 180 s),
  Linux 10:02 min (SC-003 ≤ 10:50). A miss of SC-001 and SC-002 is likely; targets are not changed (FR-008).
- CI times of unchanged code spread by several minutes (validation.md section A: Windows 18:20 / 20:12 / 22:12).
- Windows timing flake on `main`: `LeaseSchedulerTest.startRunsTheFirstTickAtOnceWithoutBlocking`.
- T031 and T032 run only after this mandate's PR is merged (follow-up PR); M4 covers T027 – T030.
- Full `mvn -B -ntp clean verify` takes ~14 min locally; run by the orchestrator, not by subagents.
- Jira: cloudId `danieldecker.atlassian.net`; executor moves only with `atlassian-apex-executor`.

## Claims for verification
- None yet.

## Budget
Not metered in the pilot.
