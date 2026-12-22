# Handoff — IMC-1 · Spec review → Planning (I14) · 2026-12-22 · spec review run 3

## Status
Spec review round 3 of 3 of this revision (`reviews/spec-r6.md`): **APPROVED**, 0 blocker, 0 major,
5 minor findings. The spec revision is merged with PR #142 (squash); the card moves to `Planning`
after the merge. The merge commit is named in the I14 comment on IMC-1.

## Next step
Plan run: revise `plan.md` and `tasks.md` for US5 to US7 on a new branch from main, adapt the
mandate cards IMC-3, IMC-4 and IMC-5 and pin them to the merge commit, then I15.

## Minor findings of r6, logged and not fixed
- US7 AS10 vs FR-019: may the login user be given an additional group? The spec does not say it
  outright. If allowed, the server could widen its own rights.
- US6 AS3: the upload preview does not say what happens to a library with the same name.
- US6 AS20 vs AS4: is deleting one library refused until the list format is recorded?
- US6 AS10: the content of the preview for `POST /isconnector` is not described.
- US7 AS8: does a changed set of logged-in users invalidate the confirmation of a message?

## Open questions
- None.

## Assumptions, risks, gotchas
- `plan.md`, `research.md`, `tasks.md` and `contracts/` lag behind the spec: at least T072, T079,
  T088, T093, T100, T102 and the coverage rows `passwd --encryptedPassword`, `msgsend -f`,
  `msgdel -a`, `create -o` need work. New for the plan: `conditions` and `excludeModel` of the
  export become required, `version` or all versions is stated for a delete, the user and group
  import takes the parent group and the overwrite choice, the refused configuration settings are
  listed by name.
- New live checks for the plan: how the operation id of a run-time data export or import can be found
  without INUBIT's answer (for example the archive, the server log or `listBlocked` without an id);
  what happens to the workflows of a deleted user.
- Not checked on a real system: how INUBIT answers for the operation id of an export, whether the
  number of matching processes can be read before an export (L-9), the import file formats (L-12)
  and how a directory-managed user is marked (L-13).
- IMC-1 names no preliminary risk class. M1 needs one for IMC-3, IMC-4 and IMC-5; IMC-2 was high.
- The mandate cards IMC-3 to IMC-5 are still pinned to `915f2aef`.
- The live checks T069, T079 and T092 need the owner's approval per command set (FR-026).
- The repository is public: no customer or artifact names.

## Budget
Not tracked by the pilot setup.
