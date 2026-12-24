# Handoff — IMC-65 · Plan review → Planning (I16) · 2026-12-24 · plan review run, round 2 of 3

## Status
Plan review round 2: **CHANGES_REQUESTED** (no blocker, 1 major, 1 minor). Review file:
`specs/029-import-new-connector-verify/reviews/plan-r2.md`; reviewed commit c50d217a. Branch
`029-import-new-connector-verify-plan`, plan PR https://github.com/D4lD4r/inubit-mcp-server/pull/146 stays open. Spec pin unchanged:
bf83171030665af11f017346071c34763fd6add1. No open Question, no flag. **Round 3 is the last round.**

| Mandate | Tasks | Requires | Risk | State |
|---|---|---|---|---|
| IMC-66 (A): the verification accepts what INUBIT adds to new modules (US1 to US3) | T001–T010 | – | high | Draft |
| IMC-67 (B): verify reports without secrets (US4) | T011–T020 | IMC-66 released | high | Draft |

## Done since last handoff
- Independent review of plan, tasks and design documents; all findings of round 1 are resolved.
- Both Draft cards checked against the mandate-ready checklist (table in the review file): no gap of their own.

## Next step
Plan run (account APEX Executor), then I15 for round 3:
1. Major (mandate B): the rule for equal shown content drops the notes that name a property. Correct contract §2
   and §3, research D-6 and the state table in data-model.md; add the four "only difference" cases to T014
   and T016.
2. Minor: an equal document that is named in the report must not raise the file count; add the case to T016.
3. After the push, update the plan commit on IMC-66 and IMC-67.

## Open questions
- None raised as a card.

## Decisions received
- None in this run.

## Tried and discarded
- I17 (back to spec): FR-007 and US4 scenario 8 cover the major finding; the gap is in the plan.
- Forced paths as a plain set in `SecretPaths`: it cannot find a placeholder in a harmless property. A predicate on
  path and value serves the collecting and the masking pass.
- `text(byte[])` returning `Optional`: two shapes for one report. `other` returns a `Shown`.
- Kept from round 1: ignoring `encrypted` and `<WorkflowName>` in the general comparison also loosens the conflict
  check and `deploy_release` (FR-005); masking the finished diff fails, because a keystore spans lines and the diff
  cuts it; one mandate for everything is too much for one review at risk class high.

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
