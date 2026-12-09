# Handoff — IMC-34 · Specifying → Spec review (I12) · 2026-12-09 · run specify-1

## Status
Spec written: `specs/028-import-protocol-missing/spec.md` on branch `028-import-protocol-missing`
(own worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-028`, because another session
had switched the main checkout to `027-windows-ci-git-adapter`). Spec PR opened, card moves to
`Spec review` (I12), spec review run handed over (P2-14 rule 7).

## Done since last handoff
- I6 taken (Intent ready → Specifying) with the executor account; read back: status Specifying,
  assignee Daniel (accountable Product Engineer).
- Code reading on `main` (c365613e): `CliImportRunner.protocol` → `ImportProtocolParser.parse`
  turns a missing table / no `Total` / `Total` mismatch into `IMPORT_FAILED`; `ImportService.send`
  verifies only on success or timeout; `NodeDeployer.send` fails the step; `NodeDeployer`
  rollback re-imports (`reimport`, around line 650) abort on the first throw. `CliTagRunner`
  parses no protocol.
- Spec with 4 user stories, FR-001..FR-012, SC-001..SC-005; quality checklist all pass.

## Next step
Spec review run (account APEX Verifier) on branch `028-import-protocol-missing`, ROUND=1.

## Open questions
- None for a human.

## Decisions received
- Decision (in session, Daniel): `deploy_release` is in scope (same rule; rollback re-imports
  included as FR-007). Alternatives: import_artifacts only; Question card.
- Decision (in session, Daniel): parsing the StartCLI 8.1.16 protocol format is a non-goal.
  Alternatives: optional requirement; Question card.
Both recorded as comments on IMC-34 and in the spec's Clarifications.

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- FR-007 (deploy_release rollback continues after a missing protocol) was found while reading the
  code, not named in the Intent; it follows from the decision to include deploy_release and does
  not change the rollback rules (decision by re-export stays).
- FR-005 keeps `IMPORT_FAILED` at step `import` for a differing re-export in `import_artifacts`
  (as the Intent says, mirrors the timeout case); `deploy_release` keeps `VERIFY_MISMATCH`.
- Fixtures for "no protocol" are constructed, not recorded (8.1.16 output unknown); FR-012 marks
  them as such.
- Repo is public: no customer or artifact names in spec or fixtures.
- Owner action IMC-35 ("Start specify run for IMC-34") is still Open: OA2 is Daniel's move.
- Jira: cloudId `danieldecker.atlassian.net`.
