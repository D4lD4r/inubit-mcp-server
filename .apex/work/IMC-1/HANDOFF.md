# Handoff — IMC-1 · Specifying → Spec review (I12) · 2026-12-22 · specify run 2

## Status
Findings of spec review r4 (3 major, 9 minor) worked into the spec, commit `0ae38e45`, branch
`022-full-interface-coverage-us5-us7`, PR #142 (open, not merged). The changes are listed in the
Clarifications section "Spec review round 4".

## Round count
`spec-r4.md` was round 1 of 3 of this revision. The next review writes `spec-r5.md` and is round 2;
r6 is round 3, the last one without a granted extra round. `spec-r1.md` to `spec-r3.md` belong to the
first specification of November 2026.

## Where the findings are resolved
- Major 1 (source side of a transfer): US5 intro, flow paragraph, AS5 to AS10.
- Major 2 (export without a filter, extent, `--excludeModel`): US5 AS1, AS11, AS12, FR-017.
- Major 3 (imports, synchronisation, group deletion): US7 AS11 to AS14, FR-017, FR-019b.
- Minor: US1 intro, SC-002, FR-025, FR-016, US5 AS3 and AS4, US6 AS2, AS6 and AS17, US7 AS8,
  FR-019, FR-020, Assumptions.

## Next step
Spec review of the revised spec (round 2). Approved: merge PR #142, I14.

## Open questions
- None. All decisions stay within the Intent; the owner may override them.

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
