# Handoff — IMC-1 · Spec review → Specifying (I13) · 2026-12-22 · spec review run 1

## Status
Spec review of the revision for US5–US7: **CHANGES_REQUESTED**, 0 blocker, 3 major, 9 minor.
Reviewed commit `4db2e001`, branch `022-full-interface-coverage-us5-us7`, PR #142 (open, not merged).
Review file: `specs/022-full-interface-coverage/reviews/spec-r4.md`.

## Round count
`spec-r4.md` is **round 1 of 3** of this revision. `spec-r1.md` to `spec-r3.md` belong to the first
specification of November 2026, which ended with APPROVED in r3 and was merged. So r5 is round 2 and
r6 is round 3, the last one without a granted extra round.

## Next step
Specify run: resolve the three major findings in `spec.md`, then I12 again.
1. US5 AS5–AS7: list, resume and delete of the processes an export left blocked on the source.
2. US5 AS1, FR-017: export without a filter, extent in the preview, meaning of `--excludeModel`.
3. US7 AS6–AS7, FR-017: success scenarios for file imports, directory synchronisation and deletion
   of a user group.

The minor findings are logged in the review file; they do not block.

## Open questions
- None raised by the review. What only a human can decide becomes a Question card.

## Assumptions, risks, gotchas
- `plan.md`, `research.md`, `tasks.md` and `contracts/` are unchanged and lag behind the spec: at
  least T079, T088, T093, T100, T102 and the coverage rows `passwd --encryptedPassword`,
  `msgsend -f`, `msgdel -a`, `create -o` need work in the plan phase.
- IMC-1 names no preliminary risk class. M1 needs one for IMC-3, IMC-4 and IMC-5; IMC-2 was high.
- The mandate cards IMC-3 to IMC-5 are pinned to `915f2aef` and need a new pin after the merge.
- The live checks T069, T079 and T092 need the owner's approval per command set (FR-026).
- The repository is public: no customer or artifact names.

## Budget
Not tracked by the pilot setup.
