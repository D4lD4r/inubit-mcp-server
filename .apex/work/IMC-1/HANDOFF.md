# Handoff — IMC-1 · Planning · 2026-12-22 · two extra plan review rounds granted (IMC-61)

## Status
Plan review r11 (round 5 of 5, the round granted by IMC-60) ended with **CHANGES_REQUESTED**: 0 blocker, 1 major,
3 minor. Daniel Decker answered IMC-61 with option B: two more plan review rounds (decisions/0023). Plan, tasks and
mandate cards are unchanged since r11, so no new round was held: IMC-61 is Applied, the flag is cleared and the card
is back in Planning (I16) with the findings of r11. The ten mandates stay in Draft. The spec pin is unchanged
(`4b4b97ac`). PR #143 (documents only) is open and is merged with the approval.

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
- Plan run: resolve the findings of r11 as the reviewer proposes (finding 1: live check of `--who` on 9.0 with an open
  Workbench session; if it shows no logins, `sendMessage` is not offered on 9.0 and its rows are excluded, FR-002),
  update plan, tasks, live checks, contract and the card IMC-57, then take I15.
- Then plan review `plan-r12.md`, round 6 of 7. `plan-r13.md` is round 7 of 7, the last round granted by IMC-61. It ends
  like the third: approval, or a new Question card and the flag.

## Checked, and not checked
- The major finding was checked against the coverage list, the 9.0 recording notes, the spec and the tasks.
- The touch set of every card matches plan.md; the `requires` chain is linked on the board.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
- Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
- IMC-12 (open) is the same defect as T087a; whichever is delivered first makes the other void.
