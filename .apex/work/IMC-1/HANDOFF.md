# Handoff — IMC-1 · Plan review · 2026-12-22 · findings of r9 worked in

## Status
The two major and six minor findings of `specs/022-full-interface-coverage/reviews/plan-r9.md` are worked in. The card
goes to Plan review (I15). The next review is `plan-r10.md`, round 4 of 4: the extra round granted by IMC-59
(decisions/0023). It ends like the third: approval, or a new Question card and the flag. The ten mandates stay in Draft.
The spec pin is unchanged (`4b4b97ac`). PR #143 (documents only) is open and is merged with the approval.

## Where each finding of r9 is resolved
| Finding | Place |
|---|---|
| 1 (major) limits bypassed by `changeConfiguration` | research D-30 (list and "Settings with an action of their own"), contract `change_server_settings`, T090, LS-4 step 2a |
| 2 (major) no field for export and import results | contract `transfer_runtime_data` "Result", data-model.md "RuntimeTransfer results", T072a, T073; `ChangeResult` is not changed, so touch set A stays as it is |
| 3 limit of the change list | contract, data-model.md `ConfigurationChange`, T090 |
| 4 order of T094 and T095 | T095 now stands before T094 |
| 5 adapter methods not named | T100, T102a; touch set G gains `UserImportAnswerParser` |
| 6 leak check of message texts | T102, touch set H |
| 7 tool descriptions on 9.0 | T103, touch set I |
| 8 old import form | research D-11, D-16, D-25 |

## Decisions of this run
- `changeConfiguration` refuses the settings with an action of their own instead of repeating the limits.
  `TracingIsActive` and `TracingLevel` are on the list for the same reason, beyond what the review asked for.
- `SchedulerThreadsCount` stays refused with every answer of LS-4 step 2a; the answer decides only the error text.

## Checked, and not checked
- Every setting of D-30 exists in the recorded 8.1 and 9.0 `admin-configurations.json`.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
