# Handoff — IMC-1 · Plan review · 2026-12-22 · findings of plan review r10 worked in

## Status
All findings of `plan-r10.md` (0 blocker, 2 major, 2 minor) are resolved in commit 50a15286. No open Question. The spec pin
is unchanged (`4b4b97ac`). The ten mandates stay in Draft and are updated to this commit. PR #143 (documents only) is
open and is merged with the approval.

## Where each finding is resolved
| Finding | Place |
|---|---|
| 1 (major) sessions with exit code 1 are needed in mandate E | the task moved from F (T093) to E (T087a, before T088); research D-31; plan.md "Why a chain", "Across Intents", touch sets E and F; quickstart rows E and F |
| 2 (major) LS-7 recorded another command form than the server sends | live-checks.md "Rules" (form of every command) and LS-7 (steps 1 to 4, fallback L-35); new check L-35; T101, T102, T102a; research D-20, D-33 |
| 3 (minor) a refusal inside a 200 answer | research D-29 and D-8 (`InubitRefusal`, `ResponseData`); T068, T078 and the "Refusal rule" in tasks.md; touch sets A and B |
| 4 (minor) `ExecuteQueuedProcesses` | research D-30: refused, the error names `operate_server` `setMaintenance` |

## Next
- Plan review `plan-r11.md`, round 5 of 5, the round granted by IMC-60. It ends like the third: approval (M1 for the ten
  mandates, I7), or a new Question card and the flag.

## Checked, and not checked
- By script: the class and test names in the tasks of A to H against the touch sets of plan.md.
- `ExecuteQueuedProcesses` exists in the recorded 8.1 and 9.0 configurations.
- Nothing was built or tested; no INUBIT system was contacted. That `ExecuteQueuedProcesses` is the value of
  `maintenance -eq` is concluded from the name only.

## Later
- Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
- IMC-12 (open) is the same defect as T087a; whichever is delivered first makes the other void.
