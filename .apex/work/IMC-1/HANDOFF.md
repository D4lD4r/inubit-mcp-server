# Handoff — IMC-1 · Plan review · 2026-12-22 · blocked by IMC-60

## Status
Plan review r10 (round 4 of 4, the round granted by IMC-59) ended with **CHANGES_REQUESTED**: 0 blocker, 2 major,
2 minor. No round is left, so there is no transition: the card stays in Plan review with the flag. Question: IMC-60
(another plan review round, recommendation A). The ten mandates stay in Draft. The spec pin is unchanged (`4b4b97ac`).
PR #143 (documents only) is open and is merged with the approval.

- Review file: `specs/022-full-interface-coverage/reviews/plan-r10.md`, commit 99357650
- Reviewed: commit 0ca354b6. All findings of r9 are resolved.

## Open findings
| Finding | Place |
|---|---|
| 1 (major) the fix for sessions with exit code 1 (T093, mandate F) is needed in mandate E already | T093, T088, T089, research D-31, plan.md "Across Intents", touch set E |
| 2 (major) LS-7 records `msglist`, `msgread`, `msgdel` in a session, the server sends them in script mode | live-checks.md LS-7, T102, T102a, research D-20, D-33, L-17 |
| 3 (minor) a refusal inside a 200 answer | T068, T078, research D-29 |
| 4 (minor) `ExecuteQueuedProcesses` not mentioned | research D-30 |

## Next
When IMC-60 is answered, the plan review run applies it (QC5). If it grants a round and plan, tasks and cards are
unchanged: I16 with the findings of r10, no new review file. The next review file is then `plan-r11.md`.

## Checked, and not checked
- Both major findings were checked against the code, the fixtures and the documents.
- The touch set of every card is identical to plan.md; the `requires` chain is linked on the board.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
