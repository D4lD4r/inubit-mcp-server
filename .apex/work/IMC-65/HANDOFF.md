# Handoff — IMC-65 · Plan review, extra round granted, back to Planning · 2026-12-25 · plan review run

## Status
Daniel answered IMC-68 with option A: one extra plan review round (`decisions/0023`), so N = 4. Plan, tasks and mandate
cards are unchanged since round 3 (CHANGES_REQUESTED, 1 major, 3 minor; reviewed plan: d028b6b3). Therefore no new round
and no new review file: this run applies the answer (QC5), takes I16 with the findings of round 3 and removes the flag.
Review file: `specs/029-import-new-connector-verify/reviews/plan-r3.md`. Plan PR
https://github.com/D4lD4r/inubit-mcp-server/pull/146 stays open. Spec pin unchanged:
bf83171030665af11f017346071c34763fd6add1. IMC-65 has no predecessor, so there is no base to check.

| Mandate | Tasks | Requires | Risk | State |
|---|---|---|---|---|
| IMC-66 (A): the verification accepts what INUBIT adds to new modules (US1 to US3) | T001–T010 | – | high | Draft |
| IMC-67 (B): verify reports without secrets (US4) | T011–T020 | IMC-66 released | high | Draft |

Both cards meet the mandate-ready checklist; the tests of IMC-67 must gain the case of the major finding.

## Done since last handoff
- Answer on IMC-68 applied; no change to plan, tasks or mandate cards.

## Next step
The plan run fixes the findings of plan-r3 below, updates the commit on IMC-66 and IMC-67 and takes I15. Then plan review
round 4 follows, the last granted round: it ends with an approval or with a new Question card.

## Open questions
- None.

## Open findings (plan-r3)
- Major, mandate B: a differing plain property is not named if the difference is on a later line of a multi-line value
  (contract §2 and §3, D-8, T014, T016, T018; against US4 sc. 2 and SC-003). Add a neutral note and tests.
- Minor: password sent empty that comes back with another type and a harmless name (D-7, T013); two rows of the state
  table with `@file:` have no test (T015); T016 is large, split it.

## Decisions received
- IMC-68 (Daniel, 2026-12-25): option A, one extra plan review round. Procedural; the spec does not change.

## Tried and discarded
- I17: the spec already defines the wanted result.
- Approving with an open major finding: not allowed by the review gate.
- Kept from earlier rounds: a `=== ` block for an equal document raises the number of files in the failure message; a
  line in the list of differences turns a successful import into a failure; whole-call tests with a plain value at a
  password position in the re-export do not work, because the export redacts it; ignoring `encrypted` and
  `<WorkflowName>` in the general comparison (FR-005); masking the finished diff; one mandate for everything.

## Assumptions, risks, gotchas
- No code was changed; no build and no tests ran in this run.
- Touch sets overlap with the mandates of feature 022 (IMC-3 is in Executing) in `docs/tools.md`,
  `CHANGELOG.md` and the glob `T/application/Fake*.java`. The sweep therefore does not start IMC-66 while IMC-3
  is in Executing.
- `.specify/` is git-ignored: it was copied into the worktree, `feature.json` points to this feature.
- Outside this feature: the conflict report (`.reports/conflict-<auditId>.diff`) also prints workspace files
  as they are, secrets included. No spec ID covers it; a candidate for a card of its own.
- Repo is public: no customer or artifact names in plan, tasks, fixtures or commits.
- CI waived (decisions/0028).
