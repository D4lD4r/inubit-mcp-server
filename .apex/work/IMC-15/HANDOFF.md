# Handoff — IMC-15 · Specifying → Spec review · 2026-12-09 · run specify-4 (amendment for option B)

## Status
Attended specify run (APEX Executor, started by Daniel by hand, owner action IMC-36). I6 taken
(Intent ready → Specifying). Spec 027 amended for option B of Question IMC-31 on branch
`027-windows-ci-git-adapter`; spec PR opened; I12 taken (Specifying → Spec review). Next: the
independent spec review of the amendment, round 1 → `specs/027-windows-ci-git-starts/reviews/spec-r1.md`.

## Done since last handoff
- IMC-31 answered B (production `GitCli` with fewer git starts per read); Daniel moved IMC-15
  Planning → Shaping (I8, 2026-12-08) and back to Intent ready (I2, 2026-12-08).
- Spec amended (`specs/027-windows-ci-git-starts/spec.md`): Clarifications session 2026-12-09,
  background with the D-8 measurement, Story 2 scenario 4 and FR-003 (`Wiring` classes keep the
  production `GitCli`), new Story 5 (same answers with fewer starts), edge cases for reused and
  combined reads, FR-008 amended (only the inside of `GitCli` may change), new FR-010 – FR-013,
  key entity "Read of the git adapter", SC-006, Out of Scope and Assumptions (risk class medium).
- Reviews of the first shaping moved to `reviews/shaping-1/` (fresh review count, decided by Daniel).
- Quality checklist re-validated (`checklists/requirements.md`).

## Next step
Spec review run (APEX Verifier) on branch `027-windows-ci-git-adapter`, round 1 of the amendment.
After approval and merge: plan run, which continues from the draft plan, research D-1 – D-9 and
measurements on branch `027-windows-ci-git-starts-plan` (commit `7f2e7e71`).

## Open questions
- None. The Intent card text still says "Risk class: low, test code only"; updating it is the
  Product Lead's (noted on IMC-15).

## Decisions received
- 2026-12-09, Daniel, in session (recorded on IMC-15 and in the spec's Clarifications):
  risk class medium; production change limited to the inside of `GitCli` (callers unchanged);
  review rounds counted afresh, first-shaping reviews in `reviews/shaping-1/`.

## Tried and discarded
- Options A (test-side read cache) and C (lower targets) of IMC-31, rejected by Daniel.
- Changing the callers of `GitCli` to avoid repeated reads, rejected in session.

## Assumptions, risks, gotchas
- `GitCli.show` accepts abbreviated commit ids (7 – 40 hex); any reuse of answers must key on the
  full id or resolve again (spec edge cases, FR-011).
- State-dependent reads (`lastServerState`, `localChanges`, `status`, `changedPaths`) must see
  changes made by anyone, also outside the server (FR-011).
- `.specify/feature.json` and `.specify/scripts|templates` are gitignored; a fresh worktree needs
  them copied from the main checkout (feature directory `specs/027-windows-ci-git-starts`).
- Unrelated local changes in `.claude/skills/speckit-git-*` of the main checkout are not part of
  this feature; never commit them here.
- Jira: cloudId `danieldecker.atlassian.net`; link direction for Blocks: `inwardIssue` blocks
  `outwardIssue`.
