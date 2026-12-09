# Handoff — IMC-15 · Spec review → Specifying · 2026-12-09 · spec review run, round 1 (amendment for option B)

## Status
Spec review run (APEX Verifier). Independent reviewer `d4ld4r-speckit-duo:spec-reviewer` (paths
only) reviewed the amended spec at `56d77e06`, round 1: **CHANGES_REQUESTED** (4 major, 6 minor, no
blocker). Review file `specs/027-windows-ci-git-starts/reviews/spec-r1.md`. I13 taken
(Spec review → Specifying); rounds left: 2. PR #124 stays open, not merged.

## Done since last handoff
- Round 1 of the amendment review recorded in `reviews/spec-r1.md` (findings, reviewer notes,
  Intent check).
- Intent check: no business requirement beyond the re-shaped Intent, no architecture change; no
  Question card.

## Next step
Specify run (APEX Executor) on branch `027-windows-ci-git-adapter`: amend `spec.md` for the four
major findings of `reviews/spec-r1.md`, take the minor ones where cheap, push, I12. Then spec
review round 2 → `reviews/spec-r2.md`.

## Open questions
- Two major findings ask a question the spec must answer (`reviews/spec-r1.md`):
  1. May a reused `show` answer outlive removal of its commit or of the workspace (today
     `cat-file -e` catches that on every call)?
  2. May writes (`init`, `commitAll`, `restore`) change at all, or stay untouched?
  Both stay inside `GitCli`; if the specify run cannot decide them under the autonomy matrix, it
  asks Daniel in an attended run or raises a Question card (P2-14 rule 3).
- The Intent card text still says "Risk class: low, test code only"; updating it is the
  Product Lead's.

## Decisions received
- 2026-12-09, Daniel, in session (recorded on IMC-15 and in the spec's Clarifications):
  risk class medium; production change limited to the inside of `GitCli` (callers unchanged);
  review rounds counted afresh, first-shaping reviews in `reviews/shaping-1/`.

## Tried and discarded
- Options A (test-side read cache) and C (lower targets) of IMC-31, rejected by Daniel.
- Changing the callers of `GitCli` to avoid repeated reads, rejected in session.

## Assumptions, risks, gotchas
- `GitCli.show` runs `cat-file -e`, `-t` and `blob` (lines 362-372); failure messages name the git
  subcommand, exit code and stderr (lines 474-494) — relevant to the FR-010 wording finding.
- `GitCli.show` accepts abbreviated commit ids (7 – 40 hex); any reuse of answers must key on the
  full id or resolve again (spec edge cases, FR-011).
- State-dependent reads (`lastServerState`, `localChanges`, `status`, `changedPaths`) must see
  changes made by anyone, also outside the server (FR-011).
- The branch `027-windows-ci-git-adapter` is checked out in the main checkout; worktrees work on a
  detached HEAD and push with `git push origin HEAD:027-windows-ci-git-adapter`.
- `.specify/feature.json` and `.specify/scripts|templates` are gitignored; a fresh worktree needs
  them copied from the main checkout (feature directory `specs/027-windows-ci-git-starts`).
- Unrelated local changes in `.claude/skills/speckit-git-*` of the main checkout are not part of
  this feature; never commit them here.
- Jira: cloudId `danieldecker.atlassian.net`; link direction for Blocks: `inwardIssue` blocks
  `outwardIssue`.
