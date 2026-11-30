# Handoff — IMC-15 · Specifying → Spec review (I12) · 2026-11-30 · run specify-2 (rework)

## Status
Spec rework after spec review round 1 (CHANGES_REQUESTED, `reviews/spec-r1.md`) is done. All
3 major and 8 minor findings are addressed in `specs/027-windows-ci-git-starts/spec.md`. The card
goes to `Spec review` (I12) for round 2 (`reviews/spec-r2.md`). Spec PR
https://github.com/D4lD4r/inubit-mcp-server/pull/120 stays open, not merged.

## Done since last handoff
- Major 1 (FR-003 vs FR-004): FR-004 takes precedence — any assertion on git history or the git
  adapter keeps real git. Classes that get their version history from a test harness
  (`ExportHarness` and the import/deploy harnesses built on it) MAY use the stand-in; classes that
  get git through production `Wiring` keep it (FR-008). The plan lists the decision per class.
  Story 2 scenarios 2–4 aligned.
- Major 2 (FR-006 / Story 4): the counter counts git starts through launchers created in test
  code (harnesses, test helpers running `git` themselves); production-`Wiring` starts are not
  counted and the report says so; one line per class to `target/git-starts/`, printed in the CI
  log of both jobs; counter first, measured on unchanged tests (Story 4 scenario 3).
- Major 3 (FR-007): test JVM count stays (Windows `-DforkCount=3`, Linux default); only order and
  distribution may change.
- Minors: FR-005 points to SC-004 and forbids weakening assertions / raising thresholds; SC-005
  names the plan's list from the branch base; FR-009 template locations; serial-group edge case made
  testable; hung run / missed `main` target edge cases; table column renamed to "unit run".
- Spec quality checklist notes updated. Decisions recorded in the spec's Clarifications section.

## Next step
Spec review round 2 by an independent review run (account APEX Verifier) → `reviews/spec-r2.md`.

## Open questions
- None for a human. The three majors were spec choices within the Intent (no business rule,
  priority or scope change), so no Question card.

## Decisions received
- None in this run.

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- Facts checked in code for the rework: `ExportHarness` builds `GitCli` with its own
  `SystemProcessLauncher`; `ImportHarness` and `DeployHarness` build on `ExportHarness`; GitCli
  in `Wiring` uses `new SystemProcessLauncher()` (not injectable from tests); test helpers that run
  `git` via `ProcessBuilder` directly: GitCliTest, TwoProfilesTest, the SecretLeak tests,
  IdentifierScanner.
- From earlier handoffs, still valid: Linux limit 10:50 min; measured runs = PR run and first main
  run after merge; Windows run of `6f46ea68` never finished (out of scope, a recurrence is now a
  recorded finding per the edge cases); test class count 41 (Intent) vs 43 git-referring sources,
  the plan pins the list.
- Jira: use the site hostname `danieldecker.atlassian.net` as cloudId.
- Unrelated local edits in `.claude/skills/speckit-git-*/SKILL.md` on the main checkout are not
  part of this branch and stay uncommitted. This run worked in a scratch worktree.
