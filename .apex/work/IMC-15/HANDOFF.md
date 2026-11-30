# Handoff — IMC-15 · Specifying → Spec review (I12) · 2026-11-30 · run specify-3

## Status
The spec rework after review round 2 is done and pushed to the spec PR
https://github.com/D4lD4r/inubit-mcp-server/pull/120 (branch `027-windows-ci-git-starts`). The
card goes to `Spec review` (I12) for round 3, the last round of the review gate.

## Done since last handoff
- Resolved the major finding of `reviews/spec-r2.md`: FR-004, FR-003 and Story 2 scenario 2 now
  say that a per-test copy of a template repository prepared by real `git` commands counts as a
  real git repository; FR-003 lists "real git as today / real git on a template copy / stand-in".
- Resolved the three minor findings: FR-003 and Story 2 scenario 4 (`Wiring` classes keep only the
  `Wiring` git starts; their own test-side setup falls under FR-001); FR-006, Story 4 and the Git
  start count entity (per-JVM template git starts on a line of their own; every test JVM of the
  unit, serial unit and integration run writes counts); Story 4 scenario 3 (comparison recorded in
  `specs/027-windows-ci-git-starts/validation.md`).
- Recorded the four answers as Clarifications session "spec review round 2" in `spec.md` and in
  the Notes of `checklists/requirements.md`.

## Next step
Spec review run (account APEX Verifier), round 3 → `specs/027-windows-ci-git-starts/reviews/spec-r3.md`.

## Open questions
- None for a human. All findings were spec wording within the Intent (no business rule, priority,
  scope or architecture change), so no Question card.

## Decisions received
- None in this run.

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- Round 3 is the last round (P2-14 review gate): CHANGES_REQUESTED there → Question card, card
  flagged, nothing approved.
- From earlier handoffs, still valid: Linux limit 10:50 min; measured runs = PR run and first main
  run after merge; test helpers that run `git` via `ProcessBuilder` directly: GitCliTest,
  TwoProfilesTest, the SecretLeak tests, IdentifierScanner; test class count 41 (Intent) vs 43
  git-referring sources, the plan pins the list.
- Jira: use the site hostname `danieldecker.atlassian.net` as cloudId. IMC-15 transitions:
  I12 = "I12 Spec drafted" (id 201), I13 = id 211, I14 = id 221.
- Unrelated local edits in `.claude/skills/speckit-git-*/SKILL.md` on the main checkout are not
  part of this branch and stay uncommitted. This run worked in a scratch worktree.
