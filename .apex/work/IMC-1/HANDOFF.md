# Handoff — IMC-1 · Specifying → Spec review (I12) · 2026-12-22 · specify run 3

## Status
The major finding of `spec-r5.md` is resolved in `spec.md`, the five minor ones as well. Branch
`022-full-interface-coverage-us5-us7`, PR #142 (open, not merged). Decisions of the creator:
Clarifications, section "Spec review round 5".

- Major: US5 AS13 says what an export or import reports when its answer is lost or holds no readable
  operation id; the previews (AS1, AS4), the edge case, FR-023 and FR-024 refer to it.
- Minor: US7 AS5 and FR-018 (owned workflows), FR-017 (directory synchronisation), FR-019 (named
  configuration settings), US7 AS8 and FR-020 (message subject), US6 AS20 and AS21, US7 AS10.

## Round count
The next review writes `spec-r6.md`. It is **round 3 of 3** of this revision (r4 was round 1, r5
round 2), the last one without a granted extra round. `spec-r1.md` to `spec-r3.md` belong to the
first specification of November 2026, which was approved in r3 and merged.

## Next step
Spec review run (I14, or a Question card if round 3 ends without approval).

## Open questions
- None.

## Assumptions, risks, gotchas
- `plan.md`, `research.md`, `tasks.md` and `contracts/` are unchanged and lag behind the spec: at
  least T072, T079, T088, T093, T100, T102 and the coverage rows `passwd --encryptedPassword`,
  `msgsend -f`, `msgdel -a`, `create -o` need work in the plan phase. New for the plan:
  `conditions` and `excludeModel` of the export become required, `version` or all versions is
  stated for a delete, the user and group import takes the parent group and the overwrite choice,
  the refused configuration settings are listed by name.
- New live checks for the plan: how the operation id of a run-time data export or import can be found
  without INUBIT's answer (for example the archive, the server log or `listBlocked` without an id);
  what happens to the workflows of a deleted user.
- Not checked on a real system: how INUBIT answers for the operation id of an export, whether the
  number of matching processes can be read before an export (L-9), the import file formats (L-12)
  and how a directory-managed user is marked (L-13).
- IMC-1 names no preliminary risk class. M1 needs one for IMC-3, IMC-4 and IMC-5; IMC-2 was high.
- The mandate cards IMC-3 to IMC-5 are pinned to `915f2aef` and need a new pin after the merge.
- The live checks T069, T079 and T092 need the owner's approval per command set (FR-026).
- The repository is public: no customer or artifact names.

## Budget
Not tracked by the pilot setup.
