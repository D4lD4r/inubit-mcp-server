# Handoff — IMC-65 · Specifying → Spec review (I12) · 2026-12-24 · specify run, after review round 2

## Status
All findings of spec review round 2 (1 major, 4 minor) are worked into the spec. Branch
`029-import-new-connector-verify`, spec PR https://github.com/D4lD4r/inubit-mcp-server/pull/145. No open
Question, no flag. Round 3 is the last round without an extra grant.

## Done since last handoff
- Major: new term "Workflow of the import" (new or changed workflow of the scope, sent or listed in
  `identical`), used in FR-001, User Story 1 (new scenario 5), User Story 2 scenario 5, Edge Cases and
  FR-006. The Context and the Assumptions say that a retry with an unsent workflow was not observed.
- Minor: a masked value "differs" only if the re-export shows something other than the placeholder
  (FR-007, User Story 4 scenarios 8 and 9).
- Minor: a document behind an `@file:` reference at a secret position counts as a secret value; the
  report leaves its content out (term "Secret position", FR-007, User Story 4 scenario 10).
- Minor: "Verify report" is limited to `import_artifacts`, `set_active` and `restore_backup`; the report
  of `deploy_release` is a Non-Goal with its reason.
- Minor: the Assumption on `set_active` and `restore_backup` names FR-013.

## Next step
Spec review run (account APEX Verifier), round 3: review `specs/029-import-new-connector-verify/spec.md`.

## Open questions
- None raised as a card.

## Decisions received
- None in this run.

## Tried and discarded
- Keeping the accepted changes to modules that are not on the server: the import that raised the Intent
  would still have failed, since its key-bearing modules were left there by an earlier failed import.
- Masking every occurrence of a secret value whatever its length: a value such as `true` would hide names
  and point to the secret.
- Accepting `<WorkflowName>` for an import of single modules when a workflow on the server uses the
  module: not observed, so it stays a mismatch.

## Assumptions, risks, gotchas
- Read in the code: the import embeds any document behind `@file:`, also at a secret position, and the
  comparison leaves such a reference as it is, so a placeholder in the re-export is a mismatch today.
- Evidence for the retry case: the local backup of the observed import (audit b4fba399) lists the modules
  the call created and holds the state of the others before it. Read names and attributes only, no values.
- The limit of eight characters (FR-013) is a choice of the spec.
- Verify reports and backups in the local workspace hold secrets; do not copy them into the repo or a card.
- `.specify/` is git-ignored: it was copied into the worktree, and `.specify/feature.json` there
  points to this feature.
- Repo is public: no customer or artifact names in spec, plan, fixtures or commits.
- CI waived (decisions/0028).
