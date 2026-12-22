# Handoff — IMC-1 · Plan review, blocked by a Question · 2026-12-22 · after plan review round 9

## Status
Plan review round 9 (round 3 of 3 for this revision) ended with CHANGES_REQUESTED: 0 blocker, 2 major, 6 minor
(`specs/022-full-interface-coverage/reviews/plan-r9.md`). No round is left, so there is no transition: IMC-1 stays in
Plan review with the flag, and a Question card asks for an extra round (decisions/0023). The ten mandates stay in
Draft. The spec pin is unchanged (`4b4b97ac`). PR #143 (documents only) is open and not merged.

## Open major findings
1. `changeConfiguration` bypasses the limits of `setPrivilegedShare` (and possibly `setWorkflowThreads`): the
   `PrivilegedWorkflowThreads*` settings and `SchedulerThreadsCount` are not in the list of research D-30.
2. No output field is defined for `RuntimeExport` and `RuntimeImport`; the contract says "inside `ChangeResult`",
   which has no such component. The choice decides the touch set of mandate A.

## Next step
- The human answers the Question card linked to IMC-1.
- If it grants an extra round and plan, tasks and cards are unchanged: the next plan review run applies the answer
  (QC5), clears the flag and takes I16 with the findings of r9, without a new round. The plan run fixes them; the
  granted round is `plan-r10.md`.

## Checked, and not checked
- Both major findings were checked against the recorded fixtures, the data model and the code.
- By script: card touch sets equal plan.md, each open task in one mandate, class names against the touch sets.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
