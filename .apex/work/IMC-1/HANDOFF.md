# Handoff — IMC-1 · Plan review → Planning (I16) · 2026-12-22 · plan review round 8

## Status
Verdict CHANGES_REQUESTED, round 2 of 3 for this revision: 0 blocker, 3 major, 8 minor findings.
Review file: `specs/022-full-interface-coverage/reviews/plan-r8.md`. Reviewed commit: 9b74e392.
All ten mandates stay in Draft; the spec pin is unchanged (`4b4b97ac`). No gap in the spec, no open Question.

## Next step
Plan run: work in the major findings, then I15. The next review file is `plan-r9.md`, round 3 of 3. Without approval
there, a Question card is raised and IMC-1 is blocked.

## Major findings
1. `changeConfiguration`: the path rule refuses paths the read returns (`~1`, `+`); list elements and the JSON type of
   the value sent are not decided (data-model.md, D-23, T088, T090, LS-4).
2. No usable rule for `rename.name` (files, directories, metadata), the `setDbConnectionTolerance` ranges and
   `sendMessage.recipients` (contract, data-model.md, T080, T088, T089, T102a, LS-4).
11. Recipes and touch sets of IMC-3, IMC-4, IMC-53, IMC-54 and IMC-5 leave out existing files that a new tool,
   capability or port has to change. Compare with commit c98bd7e3 (US4).

## Assumptions, risks, gotchas
- PR #143 (documents only) stays open until the plan review approves.
- The Owner actions for LS-1 to LS-9 are not raised yet; the command sets are part of the review.
- Nothing was built or tested, and no INUBIT system was contacted in this run.
- The repository is public: no customer or artifact names.

## Budget
Not tracked by the pilot setup.
