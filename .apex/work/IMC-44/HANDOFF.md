# Handoff — IMC-44 · Executing → Verifying · 2026-12-13 · run IMC-44-execution-20261213094357 (APEX Executor)

## Status
M4 Executing → Verifying (2026-12-13 10:14). PR #133 (https://github.com/D4lD4r/inubit-mcp-server/pull/133), branch `claude/027-imc-44-mandate-d`, base `main` `c1af0aca`.
Tasks T027 – T030 `[X]` (each reviewed, round 1, `specs/027-windows-ci-git-starts/reviews/T027-r1.md` … `T030-r1.md`). T031 and T032 open: they run after the merge.
The diff changes documents only (`git diff c1af0aca HEAD -- src pom.xml .github` is empty).
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce`; plan and tasks @ `4d8a491f` (now on `main`).
Branch `claude/027-imc-44-mandate-d`, cut from `main` `c1af0aca` (Mandates A, B, C merged). Task range T027 – T032.

**Long step (2026-12-13 10:14):** CI run of the PR head (both jobs), expected ~20 min; M4 is taken only when it is green.

## Done since last handoff
- T027: class decision table checked at `c1af0aca` (SC-005); six classes added since `b6ab8c6b` added to plan.md; no stand-in exists.
- T028: CI run 49089033236 (head `332be45a`) read on both jobs: Windows 16:50 min, Linux 10:14 min, slowest Windows class `RepositoryImportTest` 242.4 s, tests 11882/18/4 (61 skipped) and 12044/18/4 (160), git starts −56 % (Windows 34843 → 15296). No hang.
- T029: fork order unchanged (research D-7 item 1: largest class 28 % of the unit phase, forks end within 5 s); pom.xml untouched.
- T030: SC-003 met (10:14 ≤ 10:50); summary SC-001 missed, SC-002 missed, SC-003 – SC-005 met.
- Question IMC-50 (blocks IMC-15, relates to IMC-44) raised for the misses, options A stand-in / B re-shape / C split / D accept, recommendation B. Comment on IMC-15.

## Next step
Verification run (APEX Verifier): check PR #133 against spec SC-001 – SC-005 and tasks T027 – T030. After M8 and the merge: a run for T031 (read the first `main` CI run after the merge, add it to validation.md section D through a follow-up PR and to IMC-50) and T032 (walk through quickstart §1 – §3 on `main`).

## Open questions
- [IMC-50](https://danieldecker.atlassian.net/browse/IMC-50) — SC-001 / SC-002 missed on the PR run; blocks IMC-15 (I9), not IMC-44. Options A – D, recommendation B (re-shape the targets).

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
- Open minors (logged, not fixed): T027-r1 (FR-004 of `ImportProtocolMissingTest` arguably "yes"; FR-004 count; section A claim), T030-r1 (Linux spread wording, a double blank line).
- Question IMC-50 is open; it blocks IMC-15 (I9), not this mandate's verification.

## Claims for verification
- validation.md section D matches CI run 49089033236 and section A (reviewed per task).
- SC-001 and SC-002 are missed on the PR run; SC-003 – SC-005 met; fork order unchanged by D-7.
- No production code, test, target or fork count changed.

## Budget
Not metered in the pilot.
