# Handoff — IMC-1 · Planning · 2026-12-22 · plan review r12 (round 6 of 7): changes requested

## Status
Plan review r12 ended with CHANGES_REQUESTED: 0 blocker, 1 major, 2 minor. Review file
`specs/022-full-interface-coverage/reviews/plan-r12.md`, commit b1a4a71a, reviewed at 20f791d0. All four findings of r11
are resolved. IMC-1 goes back to Planning (I16). All ten mandates stay in Draft. The spec pin is unchanged (`4b4b97ac`),
no gap in the spec. PR #143 (documents only) is open and is merged with the approval. No open Question.

## Findings to resolve
| Finding | What is missing | Place |
|---|---|---|
| 1 (major) `sendMessage` on 9.0 when L-36 is yes there but not on 8.1 | H then does not build the action (T102a) and 8.1 does not record L-33, but D-34 and LS-8 offer it on 9.0. T103 excepts L-36 from the Question card rule | T102a, T103, T103d, LS-7, LS-8, D-34, touch set I; IMC-57, IMC-56 |
| 2 (minor) touch set I | `CliSessionCommand` and `UserImportFileParser` for differences on 9.0 | plan.md, T103d, IMC-57 |
| 3 (minor) D-34 not carried through | transition `Excluded` → `Reachable`; the 8.1 sentence for the view `logins` | data-model.md `CoverageState`, contract `read_users` |

The reviewer names two ways for finding 1:
- build `sendMessage` in T102a in any case and let the coverage rows decide per version; L-33 is then recorded on 8.1 as
  well, or the quoting form is added after LS-8;
- limit the exception in T103 to the case that H built the action; otherwise a Question card decides before any 9.0 work.

T103d should also name the same case for `importUsers` and `importGroups` (T100a, L-30 to L-32).

## Next
- Plan run: resolve the findings, update the mandate cards, take I15.
- Then `plan-r13.md`, round 7 of 7, the last round granted by IMC-61. It ends like the third: approval, or a new Question
  card and the flag.

## Checked, and not checked
- Every touch set on the ten cards is identical to plan.md (script); nine cards meet the mandate-ready checklist, IMC-57
  does not (findings 1 and 2).
- Nothing was built or tested; no INUBIT system was contacted.

## Later
- Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
- IMC-12 (open) is the same defect as T087a; whichever is delivered first makes the other void.
