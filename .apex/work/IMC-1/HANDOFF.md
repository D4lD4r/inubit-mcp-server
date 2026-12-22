# Handoff — IMC-1 · Plan review · 2026-12-22 · blocked by IMC-61

## Status
Plan review r11 (round 5 of 5, the round granted by IMC-60) ended with **CHANGES_REQUESTED**: 0 blocker, 1 major,
3 minor. No round is left, so there is no transition: the card stays in Plan review with the flag. Question: IMC-61
(another plan review round, recommendation A). The ten mandates stay in Draft. The spec pin is unchanged (`4b4b97ac`).
PR #143 (documents only) is open and is merged with the approval.

- Review file: `specs/022-full-interface-coverage/reviews/plan-r11.md`, commit a87cd1f9
- Reviewed: commit 50a15286. All findings of r10 are resolved.

## Open findings
| Finding | Place |
|---|---|
| 1 (major) on 9.0 the logins cannot be read, so the preview of `sendMessage` cannot name the recipients (US7 AS8), and "nobody else is logged in" cannot be checked before LS-7 | T102a, T103d, live-checks.md LS-7 and LS-8, research "Live checks", contract `administer_users`, touch set I, card IMC-57 |
| 2 (minor) contract names L-17 without L-35 | contracts/mcp-tools-delta.md `read_users`, `administer_users` |
| 3 (minor) `InubitRefusal` can get lost when a runner rebuilds the error | T068, refusal rule in tasks.md, research D-29 |
| 4 (minor) files of T087a missing in touch set F if F comes before E | plan.md "Why a chain" |

## Next
When IMC-61 is answered, the plan review run applies it (QC5). If it grants a round and plan, tasks and cards are
unchanged: I16 with the findings of r11, no new review file. The next review file is then `plan-r12.md`.

## Checked, and not checked
- The major finding was checked against the coverage list, the 9.0 recording notes, the spec and the tasks.
- The touch set of every card matches plan.md; the `requires` chain is linked on the board.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
- Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
- IMC-12 (open) is the same defect as T087a; whichever is delivered first makes the other void.
