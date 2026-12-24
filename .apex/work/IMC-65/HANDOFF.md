# Handoff — IMC-65 · Specifying → Spec review (I12) · 2026-12-24 · specify run, after review round 1

## Status
All findings of `specs/029-import-new-connector-verify/reviews/spec-r1.md` (4 major, 7 minor) are worked
into the spec. Branch `029-import-new-connector-verify`, spec PR
https://github.com/D4lD4r/inubit-mcp-server/pull/145 stays open. No open Question, no flag.

## Done since last handoff
- Major 1 (retry after a failed import): the accepted changes also apply to a module that is new in the
  workspace but already on the server. Definition "New module", User Story 2 scenarios 5 and 6, User
  Story 3 scenario 5, Edge Cases, FR-005, FR-006, FR-010.
- Major 2 (SC-001 and SC-005 against the Non-Goals): both limited to O1 to O3; the Non-Goals stay.
- Major 3 (masking against readable names): masked by position on both sides; copies elsewhere from eight
  characters on; names stay readable. FR-007, FR-008, FR-013, User Story 4 scenarios 5 to 8.
- Major 4 (server secrets that were not sent): covered by FR-007, SC-003, User Story 4 scenario 3.
- Minors: outcome and rollback values in the new FR-012; protocol-missing code; FR-004, FR-005, FR-006,
  FR-009 wording; an empty `<WorkflowName/>` counts as a sent value.

## Next step
Spec review round 2 of 3 (account APEX Verifier).

## Open questions
- None. Major 1 stays within the Intent: the observed import that IMC-65 describes was such a retry.

## Decisions received
- None in this run.

## Tried and discarded
- Keeping the accepted changes to modules that are not on the server: the import that raised the Intent
  would still have failed, since its key-bearing modules were left there by an earlier failed import.
- Masking every occurrence of a secret value whatever its length: a value such as `true` would hide names
  and point to the secret.

## Assumptions, risks, gotchas
- Evidence for major 1: the local backup of the observed import (audit b4fba399) lists the modules the call
  created and holds the state of the others before it. Only names and attributes were read, no values.
- The limit of eight characters (FR-013) is a choice of the spec.
- Verify reports and backups in the local workspace hold secrets; do not copy them into the repo or a card.
- `.specify/` is git-ignored: it was copied into the worktree, and `.specify/feature.json` there
  points to this feature.
- Repo is public: no customer or artifact names in spec, plan, fixtures or commits.
- CI waived (decisions/0028).
