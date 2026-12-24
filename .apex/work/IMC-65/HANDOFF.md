# Handoff — IMC-65 · Spec review → Specifying (I13) · 2026-12-24 · spec review run, round 1

## Status
Spec review round 1 of 3: **CHANGES_REQUESTED** (4 major, 7 minor, no blocker). Review file:
`specs/029-import-new-connector-verify/reviews/spec-r1.md`. Branch `029-import-new-connector-verify`,
spec PR https://github.com/D4lD4r/inubit-mcp-server/pull/145 stays open. No open Question, no flag.

## Done since last handoff
- Independent review of the spec at a04213ca (account APEX Verifier, unattended run). Spec not changed.
- Finding 1 checked against `docs/tools.md` (Conflicts, "New, but on the node already"): the documentation
  says that a rolled-back import needs no new export; the spec refers to it for the opposite.

## Next step
Specify run (account APEX Executor): resolve the major findings in the spec, then I12 for round 2.
1. Retry after a failed import: new modules stay on the server, so O1 and O2 no longer apply to them.
   Extend the accepted changes to that case, or keep the mismatch and describe the recovery.
2. SC-001 and SC-005 contradict the Non-Goals (`<Variables>`, Web Services Connector address).
3. FR-007 against FR-008: masking by position or by every occurrence; short values, escaped and
   re-wrapped values.
4. FR-007 and SC-003 leave out secrets of the server that were not sent.

## Open questions
- None raised as a card. If finding 1 or 2 needs a change of the Intent's scope, raise a Question.

## Decisions received
- None in this run.

## Tried and discarded
- None in this run.

## Assumptions, risks, gotchas
- Verify reports in the local workspace hold demo passwords and keystores in plain text; do not copy
  them into the repo or a card.
- `.specify/` is git-ignored: it was copied into the worktree, and `.specify/feature.json` there
  points to this feature.
- Repo is public: no customer or artifact names in spec, plan, fixtures or commits.
- CI waived (decisions/0028).
