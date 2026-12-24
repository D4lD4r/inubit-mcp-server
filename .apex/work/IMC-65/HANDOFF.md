# Handoff — IMC-65 · Plan review → Planning (I16) · 2026-12-24 · plan review run, round 1 of 3

## Status
Plan review round 1: **CHANGES_REQUESTED** (no blocker, 1 major, 7 minor). Review file:
`specs/029-import-new-connector-verify/reviews/plan-r1.md`; reviewed commit eb5159bf. Branch
`029-import-new-connector-verify-plan`, plan PR https://github.com/D4lD4r/inubit-mcp-server/pull/146 stays open. No open Question, no flag.

| Mandate | Tasks | Requires | Risk | State |
|---|---|---|---|---|
| IMC-66 (A): the verification accepts what INUBIT adds to new modules (US1 to US3) | T001–T010 | – | high | Draft |
| IMC-67 (B): verify reports without secrets (US4) | T011–T019 | IMC-66 released | high | Draft |

## Done since last handoff
- Independent review of plan, tasks and design documents; both Draft cards checked against the
  mandate-ready checklist (table in the review file).

## Next step
Plan run (account APEX Executor), then I15 for round 2:
1. Major: a position is also secret if either side holds a `${secret:…}` placeholder there. Correct research
   D-7 and data-model.md "Secret position"; add both failing cases to T013 and T014.
2. Work in the minor findings where they are cheap. If the touch sets change, change plan.md and both cards.
3. After the push, update the plan commit on IMC-66 and IMC-67.

## Open questions
- None raised as a card.

## Decisions received
- None in this run.

## Tried and discarded
- I17 (back to spec): the spec's definition of a secret position covers the major finding; the gap is in the
  plan.
- Kept from the plan run: ignoring `encrypted` and `<WorkflowName>` in the general comparison also loosens
  the conflict check and `deploy_release` (FR-005); masking the finished diff fails, because a keystore spans
  lines and the diff cuts it; one mandate for everything is too much for one review at risk class high.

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
