# Handoff — IMC-34 · Spec review → Specifying (I13) · 2026-12-09 · run spec-review-1

## Status
Spec review round 1 of 3: CHANGES_REQUESTED (1 major, 9 minor). Review file
`specs/028-import-protocol-missing/reviews/spec-r1.md` (commit 6d51c65f) on branch
`028-import-protocol-missing` (worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-028`).
Card moved back to `Specifying` (I13) with the verifier account. Spec PR #125 stays open, not merged.
The next specify run could not be started from this run (start_session refused in a run started by
another session): start owner action IMC-38 blocks IMC-34.

## Done since last handoff
- Independent reviewer `d4ld4r-speckit-duo:spec-reviewer` run with FEATURE_DIR and ROUND=1, paths only.
- Review saved, committed and pushed; I13 taken and read back (status Specifying); comment with
  verdict, round, review file and findings.
- Owner action IMC-38 "Start specify run for IMC-34" created (Daniel, due 2026-12-09), linked
  "blocks IMC-34", read back; comment "Handover: run start not possible" on IMC-34.

## Next step
Specify run (account APEX Executor), started by hand from IMC-38, on branch
`028-import-protocol-missing`: resolve the major finding of spec-r1.md, then I12 and spec review
round 2.

## Open questions
- Major finding = scope decision for a human: are `set_active` and `restore_backup` (import and
  deployment backups) in scope? They share `ImportService.send()` / `NodeDeployer.reimport()` with
  the two tools in the spec. In scope → extend FR-003/FR-005/FR-007/FR-011/FR-012 plus acceptance
  scenarios; out of scope → Non-Goals plus an FR that they keep `IMPORT_FAILED` on a missing
  protocol. The specify run asks Daniel in session (attended) or raises a Question card.

## Decisions received
- From the specify run (in session, Daniel): `deploy_release` in scope; 8.1.16 protocol parsing is a
  non-goal. No new decisions in this run.

## Tried and discarded
- Handover by start_session: refused (automated turn, no user words in this session).

## Assumptions, risks, gotchas
- Not escalated as "spec changes business requirements beyond the Intent": the spec does not change
  them, it is silent on shared code paths; the gap is a major finding for the next round (I13).
- Owner actions IMC-35 (round 1 start, done by hand) and IMC-38 both read "Start specify run for
  IMC-34" and both block IMC-34; IMC-35 is still Open — OA2 (to Done) is Daniel's move for both.
- Repo is public: no customer or artifact names in spec, reviews or fixtures.
- Jira: cloudId `danieldecker.atlassian.net`.
