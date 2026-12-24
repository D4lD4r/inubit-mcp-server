# Handoff — IMC-65 · Spec review → Specifying (I13) · 2026-12-24 · spec review run, round 2

## Status
Spec review round 2 of 3: **CHANGES_REQUESTED** (1 major, 4 minor, no blocker). Review file:
`specs/029-import-new-connector-verify/reviews/spec-r2.md`. Branch `029-import-new-connector-verify`,
spec PR https://github.com/D4lD4r/inubit-mcp-server/pull/145 stays open. No open Question, no flag.

## Done since last handoff
- Independent review of the spec at 8d98f712 (account APEX Verifier, unattended run). Spec not changed.
- All 11 findings of round 1 are resolved.
- The major finding was checked against `docs/tools.md` ("New, but on the node already"): an artifact
  that is new in the workspace and identical on the node is not sent, only listed in `identical`.

## Next step
Specify run (account APEX Executor): resolve the major finding in the spec, then I12 for round 3, the
last round without an extra grant.
1. FR-001, User Story 1 scenarios 1 and 2, User Story 2 scenario 5, SC-005: define whether a workflow
   counts as "in the same import" when it is identical on the server and therefore not sent, while its
   new connector modules are sent. The review file proposes a term and a scenario.
2. The four minor findings do not block: when a masked value "differs", `@file:` references at secret
   positions, the verify report of `deploy_release`, FR-013 missing in an assumption.

## Open questions
- None raised as a card.

## Decisions received
- None in this run.

## Tried and discarded
- Keeping the accepted changes to modules that are not on the server: the import that raised the Intent
  would still have failed, since its key-bearing modules were left there by an earlier failed import.
- Masking every occurrence of a secret value whatever its length: a value such as `true` would hide names
  and point to the secret.

## Assumptions, risks, gotchas
- Evidence for the retry case: the local backup of the observed import (audit b4fba399) lists the modules
  the call created and holds the state of the others before it. Read names and attributes only, no values.
- The limit of eight characters (FR-013) is a choice of the spec.
- Verify reports and backups in the local workspace hold secrets; do not copy them into the repo or a card.
- `.specify/` is git-ignored: it was copied into the worktree, and `.specify/feature.json` there
  points to this feature.
- Repo is public: no customer or artifact names in spec, plan, fixtures or commits.
- CI waived (decisions/0028).
