# Handoff — IMC-1 · Spec review → Specifying (I13) · 2026-12-22 · spec review run 2

## Status
Spec review of the revision for US5–US7: **CHANGES_REQUESTED**, 0 blocker, 1 major, 5 minor.
Reviewed commit `1d83bab3`, branch `022-full-interface-coverage-us5-us7`, PR #142 (open, not merged).
Review file: `specs/022-full-interface-coverage/reviews/spec-r5.md`. The three major findings of r4 are
resolved.

## Round count
`spec-r5.md` is **round 2 of 3** of this revision (r4 was round 1). r6 is round 3, the last one
without a granted extra round. `spec-r1.md` to `spec-r3.md` belong to the first specification of
November 2026, which ended with APPROVED in r3 and was merged.

## Next step
Specify run: resolve the major finding in `spec.md`, then I12 again.
1. Edge case "gets no answer in time", US5: after a run-time data export or import whose answer was
   lost, the operation id is unknown, so the blocked processes cannot be listed, resumed or deleted.
   State what the result says and how the id is found, or that there is no way.

The minor findings are logged in the review file; they do not block.

## Open questions
- None raised by the review. What only a human can decide becomes a Question card.

## Assumptions, risks, gotchas
- `plan.md`, `research.md`, `tasks.md` and `contracts/` are unchanged and lag behind the spec: at
  least T072, T079, T088, T093, T100, T102 and the coverage rows `passwd --encryptedPassword`,
  `msgsend -f`, `msgdel -a`, `create -o` need work in the plan phase. New for the plan:
  `conditions` and `excludeModel` of the export become required, `version` or all versions is
  stated for a delete, the user and group import takes the parent group and the overwrite choice.
- Not checked on a real system: how INUBIT answers for the operation id of an export, whether the
  number of matching processes can be read before an export (L-9), the import file formats (L-12)
  and how a directory-managed user is marked (L-13).
- IMC-1 names no preliminary risk class. M1 needs one for IMC-3, IMC-4 and IMC-5; IMC-2 was high.
- The mandate cards IMC-3 to IMC-5 are pinned to `915f2aef` and need a new pin after the merge.
- The live checks T069, T079 and T092 need the owner's approval per command set (FR-026).
- The repository is public: no customer or artifact names.

## Budget
Not tracked by the pilot setup.
