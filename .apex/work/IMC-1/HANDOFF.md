# Handoff — IMC-1 · Planning · 2026-12-22 · extra plan review round granted (IMC-59)

## Status
Plan review round 9 (round 3 of 3 for this revision) ended with CHANGES_REQUESTED: 0 blocker, 2 major, 6 minor
(`specs/022-full-interface-coverage/reviews/plan-r9.md`). Question IMC-59 was answered by Daniel Decker on 2026-12-22
with option A: one extra plan review round (decisions/0023). Plan, tasks and mandate cards are unchanged since r9, so
no new round was held: the card goes back to Planning (I16) with the findings of r9. The ten mandates stay in Draft.
The spec pin is unchanged (`4b4b97ac`). PR #143 (documents only) is open and not merged.

## Open major findings
1. `changeConfiguration` bypasses the limits of `setPrivilegedShare` (and possibly `setWorkflowThreads`): the
   `PrivilegedWorkflowThreads*` settings and `SchedulerThreadsCount` are not in the list of research D-30.
2. No output field is defined for `RuntimeExport` and `RuntimeImport`; the contract says "inside `ChangeResult`",
   which has no such component. The choice decides the touch set of mandate A.

The minor findings 3 to 8 are in the review file. Findings 2, 6 and 7 concern touch sets on the cards IMC-3, IMC-56
and IMC-57; finding 1 concerns the scope of IMC-54.

## Next step
- Plan run: resolve the findings of r9 as the reviewer proposes, update plan, tasks, contracts and the cards, take I15.
- Then plan review round 10 (`plan-r10.md`), round 4 of 4: the granted round. It ends like the third: approval, or a
  new Question card and the flag.

## Checked, and not checked
- This run held no review. It checked that plan, tasks and contracts have no commit after `8fc6e0ba`, and that no
  mandate card was updated after r9.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
