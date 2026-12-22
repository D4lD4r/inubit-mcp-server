# Handoff — IMC-1 · Plan review · 2026-12-22 · findings of plan review r12 worked in, ready for round 7 of 7

## Status
All findings of `specs/022-full-interface-coverage/reviews/plan-r12.md` (1 major, 2 minor) are worked in, commit
e38bdcb6. IMC-1 goes to Plan review (I15). All ten mandates stay in Draft and name this commit. The spec pin is
unchanged (`4b4b97ac`), `spec.md` is not changed. PR #143 (documents only) is open and is merged with the approval.
No open Question.

## Where each finding is resolved
| Finding | Resolution | Place |
|---|---|---|
| 1 (major) `sendMessage` on 9.0 when L-36 is yes there but not on 8.1 | The second way of the reviewer: the exception in T103 holds only if H built the action. Otherwise a Question card decides before any 9.0 work on it, the 9.0 rows stay `planned`, and the card blocks mandate J (T104). The rule covers every action or view A to H left out for its 8.1 answer; T103d names `importUsers` and `importGroups` | T103, T103d, T104, LS-8, D-34, plan.md "Known unknowns", contract `administer_users`; IMC-56, IMC-57, IMC-58 |
| 2 (minor) touch set I | `CliSessionCommand`, `CliSessionParser` and `UserImportFileParser` added; any other file needs a Question card | plan.md, T103d, IMC-57 |
| 3 (minor) D-34 not carried through | transition `Excluded` → `Reachable` with a new recording; the 8.1 sentence for the view `logins` | data-model.md `CoverageState`, contract `read_users` |

Rejected for finding 1: building `sendMessage` in H in any case (code without a version that offers it if 9.0 also says
no, and messages of L-33 sent on 8.1 for nothing). Reason in D-34.

## Next
- Plan review run: `plan-r13.md`, round 7 of 7, the last round granted by IMC-61. It ends like the third: approval, or a
  new Question card and the flag.

## Checked, and not checked
- By script: the block of each mandate on its card is identical to plan.md; all ten cards name e38bdcb6.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
- Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
- IMC-12 (open) is the same defect as T087a; whichever is delivered first makes the other void.
