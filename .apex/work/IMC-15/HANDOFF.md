# Handoff — IMC-15 · Spec review → Specifying (I13) · 2026-11-30 · run spec-review-2

## Status
Spec review round 2 is done: verdict **CHANGES_REQUESTED** (1 major, 3 minor, no blocker),
recorded in `specs/027-windows-ci-git-starts/reviews/spec-r2.md` (spec at `cd136383`). The card
goes back to `Specifying` (I13) for the rework. Spec PR
https://github.com/D4lD4r/inubit-mcp-server/pull/120 stays open, not merged. One review round
is left (round 3); after a third round without approval the review run raises a Question card.

## Done since last handoff
- Independent spec reviewer (`d4ld4r-speckit-duo:spec-reviewer`, given paths only) ran round 2.
- All 3 major and 8 minor findings of `reviews/spec-r1.md` confirmed resolved.
- New findings (see `reviews/spec-r2.md`):
  - Major: FR-003 / FR-004 / Story 2 scenario 2 / SC-005 — say whether a per-test file copy of a
    template repository prepared by real `git` counts as a real git repository for classes that
    assert on git history. Strict reading bans template copies for exactly the import/history
    classes the Intent targets (`RepositoryImportTest`).
  - Minor: FR-003 "keeps real git unchanged" vs FR-001 for `Wiring` classes with their own
    test-side git setup (e.g. `TwoProfilesTest`).
  - Minor: FR-006 / Story 4 — which line gets per-JVM template git starts, and which of the three
    test runs (main unit, serial unit, integration) write counts.
  - Minor: Story 4 scenario 3 — location of the validation evidence (e.g. `validation.md`).

## Next step
Specify run (account APEX Executor) resolves the major finding (and the minors) of
`reviews/spec-r2.md`, commits, takes I12 → spec review round 3 (`reviews/spec-r3.md`).

## Open questions
- None for a human. The major finding is a spec wording choice within the Intent (no business
  rule, priority, scope or architecture change), so no Question card.

## Decisions received
- None in this run.

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- Round 3 is the last round (P2-14 review gate): CHANGES_REQUESTED there → Question card, card
  flagged, nothing approved.
- Owner action IMC-28 (start of this review run) is still Open; Daniel closes it (OA2).
- From earlier handoffs, still valid: Linux limit 10:50 min; measured runs = PR run and first main
  run after merge; test helpers that run `git` via `ProcessBuilder` directly: GitCliTest,
  TwoProfilesTest, the SecretLeak tests, IdentifierScanner; test class count 41 (Intent) vs 43
  git-referring sources, the plan pins the list.
- Jira: use the site hostname `danieldecker.atlassian.net` as cloudId. IMC-15 transitions:
  I13 = id 211, I14 = id 221.
- Unrelated local edits in `.claude/skills/speckit-git-*/SKILL.md` on the main checkout are not
  part of this branch and stay uncommitted. This run worked in a scratch worktree.
