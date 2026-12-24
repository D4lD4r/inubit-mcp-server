# Handoff — IMC-65 · Spec review → Planning (I14) · 2026-12-24 · spec review run, round 3

## Status
Spec review round 3 of 3: **APPROVED** (no blocker, no major, 4 minor). Review file:
`specs/029-import-new-connector-verify/reviews/spec-r3.md`. The spec PR
https://github.com/D4lD4r/inubit-mcp-server/pull/145 is merged by this run; I14 follows the merge. No open
Question, no flag.

## Done since last handoff
- Independent review of the spec at d90df0fd (account APEX Verifier, unattended run). Spec not changed.
- The major and the four minor findings of round 2 are resolved.

## Next step
Plan run (account APEX Executor): plan.md and tasks.md on a feature branch from `main`, then the mandate
drafts and I15. Pin the mandates to the merge commit of the spec PR (named in the I14 comment).

The four minor findings of round 3 are open in the spec. They do not block, but the plan and the tests
must not read the spec against them:
1. FR-007 and the Edge Case on `@file:`: an `@file:` reference whose re-export shows the placeholder is a
   mismatch, yet FR-007 read literally would keep the report from naming it.
2. User Story 4 scenario 1 has no limit for short secret values; scenario 5 and FR-013 have one.
3. SC-003 lacks the exception for the `@file:` rule of FR-007.
4. FR-013 does not say in which form the eight characters are counted.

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
- FR-003 (keystore placeholder) is expected to hold already; its test comes before any change for it.
- Evidence for the retry case: the local backup of the observed import (audit b4fba399) lists the modules
  the call created and holds the state of the others before it. Read names and attributes only, no values.
- The limit of eight characters (FR-013) is a choice of the spec.
- Verify reports and backups in the local workspace hold secrets; do not copy them into the repo or a card.
- `.specify/` is git-ignored: it was copied into the worktree, and `.specify/feature.json` there
  points to this feature.
- Repo is public: no customer or artifact names in spec, plan, fixtures or commits.
- CI waived (decisions/0028).
