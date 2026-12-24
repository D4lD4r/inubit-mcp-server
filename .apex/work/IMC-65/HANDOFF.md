# Handoff — IMC-65 · Planning → Plan review (I15) · 2026-12-24 · plan run, round 1

## Status
Plan and tasks are written, two mandates are drafted. Branch `029-import-new-connector-verify-plan`, plan PR
https://github.com/D4lD4r/inubit-mcp-server/pull/146 (documents only, merged with the approval of the plan review). No open Question, no flag.

| Mandate | Tasks | Requires | Risk |
|---|---|---|---|
| IMC-66 (A): the verification accepts what INUBIT adds to new modules (US1 to US3) | T001–T010 | – | high |
| IMC-67 (B): verify reports without secrets (US4) | T011–T019 | IMC-66 released | high |

## Done since last handoff
- `plan.md`, `research.md` (D-1 to D-13), `data-model.md`, `contracts/verify-report.md`, `quickstart.md`,
  `tasks.md` in `specs/029-import-new-connector-verify/`. Spec pin: bf83171030665af11f017346071c34763fd6add1. The spec is unchanged.
- The four minor findings of spec-r3 are settled in research D-12.

## Next step
Plan review run (account APEX Verifier): review plan, tasks and both Draft cards.

## Open questions
- None raised as a card.

## Decisions received
- None in this run.

## Tried and discarded
- Ignoring `encrypted` and `<WorkflowName>` in the general comparison: also loosens the conflict check and
  `deploy_release` (FR-005).
- Masking the finished diff: a keystore spans lines and the diff cuts it.
- One mandate for everything: too much for one review at risk class high.

## Assumptions, risks, gotchas
- No code was changed and no build ran in this run; the design was derived from reading the code at bf831710.
- Touch sets overlap with the mandates of feature 022 (IMC-3 is in Executing) in `docs/tools.md`,
  `CHANGELOG.md` and the glob `T/application/Fake*.java`. The sweep therefore does not start IMC-66 while IMC-3
  is in Executing.
- `.specify/` is git-ignored: it was copied into the worktree, `feature.json` points to this feature.
- Outside this feature: the conflict report (`.reports/conflict-<auditId>.diff`) also prints workspace files
  as they are, secrets included. No spec ID covers it; a candidate for a card of its own.
- Repo is public: no customer or artifact names in plan, tasks, fixtures or commits.
- CI waived (decisions/0028).
