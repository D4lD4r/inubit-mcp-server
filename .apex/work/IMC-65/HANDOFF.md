# Handoff — IMC-65 · Specifying → Spec review (I12) · 2026-12-24 · specify run 1

## Status
Spec written on branch `029-import-new-connector-verify` (account APEX Executor, unattended run), spec PR   - See `gh event listen --help` for other event types..
No open Question, no flag. No code changed.

## Done since last handoff
- I6 taken and read back; Intent, IMC-51 and the comparison code of release 0.11.2 read.
- `specs/029-import-new-connector-verify/spec.md` (4 user stories, FR-001..FR-011, SC-001..SC-005) and
  its quality checklist.
- The observed changes checked in the verify report of 2026-12-22 (secrets masked while reading) and,
  on minimal files, against the compiled comparison (0.11.2): keystore placeholder verifies already;
  the added `encrypted` attribute and the added `<WorkflowName>` do not.

## Next step
Spec review run (account APEX Verifier), round 1.

## Open questions
- None.

## Decisions received
- None in this run.

## Tried and discarded
- Accepting the changes for modules that already exist on the server as well: not observed, and the
  Intent speaks of new modules only. Listed as a Non-Goal.

## Assumptions, risks, gotchas
- The same report shows one more mismatch that the Intent does not name: an empty `<Variables>` of a
  workflow, sent with a line break inside, comes back self-closed. Listed as a Non-Goal; the module
  set behind IMC-65 does not have it.
- Verify reports in the local workspace hold demo passwords and keystores in plain text; do not copy
  them into the repo or a card.
- `.specify/` is git-ignored: it was copied into the worktree, and `.specify/feature.json` there
  points to this feature.
- Repo is public: no customer or artifact names in spec, plan, fixtures or commits.
- CI waived (decisions/0028).
