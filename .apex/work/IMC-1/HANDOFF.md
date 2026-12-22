# Handoff — IMC-1 · Planning → Plan review (I15) · 2026-12-22 · plan run after review r7

## Status
The six major and four minor findings of `specs/022-full-interface-coverage/reviews/plan-r7.md` are worked in.
No open Question. All ten mandates stay in Draft; the spec pin is unchanged (`4b4b97ac`).

## Next step
Plan review: file `plan-r8.md`, round 2 of 3 for this revision.

## What changed, by finding
1. L-30 (group list), L-31 (role list), L-32 (additional groups on 8.1) in LS-5, with a fallback per action:
   research D-32, T092 to T097, T100a, T100b.
2. research "Live checks" points to `live-checks.md` for US5 to US7; D-23 no longer describes the
   full-document PUT; T104 takes its fallbacks from `live-checks.md`.
3. data-model.md: one rule per field, `UploadType` with its limit keys; contract: results of `validate` and
   `listBlocked`; T076, T083, T085, T093a name the rules.
4. Message texts: one rule for subject and text, session form, quoting recorded as L-33 in LS-7 (D-33). If no
   form carries every allowed text, a Question card is raised, because FR-020 would be narrowed.
5. (minor) T102 split: T102 reads, T102a changes, T102b tool and delivery.
6. (minor) Constitution check names `UNKNOWN`. 7. (minor) duplicate row in D-6 removed.
8. Mandate I is critical.
9. Mandate J: live set LS-9 (T103a) for L-4, L-19 and the changing smoke steps; T046d closed; L-20 moved to
   LS-2 (mandate C), because L-14 needs its answer; touch set completed.
10. (minor) A plan PR is open.

## Assumptions, risks, gotchas
- That INUBIT has no documented command to list groups or roles comes from our own interface notes; LS-5 step
  1a checks it.
- `msgsend` as a session command is not recorded yet; LS-7 checks it.
- The Owner actions for LS-1 to LS-9 are not raised yet; the command sets are part of the review.
- Nothing was built or tested, and no INUBIT system was contacted in this run.
- The repository is public: no customer or artifact names.

## Budget
Not tracked by the pilot setup.
