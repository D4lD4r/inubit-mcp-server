# Handoff — IMC-1 · Plan review · 2026-12-22 · plan approved in round 7 of 7

## Status
Plan review r13: APPROVED (0 blocker, 0 major, 3 minor), `specs/022-full-interface-coverage/reviews/plan-r13.md`.
Reviewed commit e38bdcb6, spec pin `4b4b97ac`. All ten mandate cards meet the mandate-ready checklist. PR #143
(documents only) is merged with the approval; then the mandates go to Mandate ready (M1) and IMC-1 to In execution (I7).
The board shows whether these moves are done. No open Question.

## Minor findings, to resolve in mandate I (IMC-57)
| Finding | What to do | Place |
|---|---|---|
| 1 `waits` on US7 rows | US7 is not in `delivered-stories` before T104, so a `waits` value on its rows breaks the load of the coverage list. Keep `-`; name the open check in the comment line and on the Question card | T103, D-34 |
| 2 refusal of an action that was not built | Without an `ActionSpec` the call is `INVALID_INPUT`, not `UNSUPPORTED_VERSION`. Limit the test and the contract sentence to the case that mandate H built the action, or keep the action name with its `ActionSpec` (to settle in H, T102a) | T103, T103d, contract `administer_users` |
| 3 login listed under another name on 9.0 | New reason text in the 9.0 row `-who`, with `UsersV90ContractTest` | T103d |

## Next
- Mandate A (IMC-3) is the first: its first step is the live set LS-1, with an Owner action for the approval of the
  command set. The other mandates follow in the chain A to J.
- The Owner actions for LS-1 to LS-9 are not raised yet; each mandate raises its own.

## Checked, and not checked
- By script: the block of each mandate on its card is identical to plan.md; all ten cards name e38bdcb6.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
- IMC-12 (open) is the same defect as T087a; whichever is delivered first makes the other void.
