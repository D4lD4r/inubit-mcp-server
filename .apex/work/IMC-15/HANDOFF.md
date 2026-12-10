# Handoff — IMC-15 · Plan review → Planning · 2026-12-10 · plan review round 1 (option B)

## Status
Plan review run (APEX Verifier, queued by the board sweep, unattended). Round 1 of 3 on branch
`027-windows-ci-git-starts-plan` at `da6039fc`: **CHANGES_REQUESTED** (no blocker, 2 major,
9 minor). Review file: `specs/027-windows-ci-git-starts/reviews/plan-r1.md`. I16 taken (Plan review →
Planning). Mandate cards IMC-41 – IMC-44 stay `Draft` (no M1). Next: plan run resolves the two
majors, then I15 and plan review round 2 → `reviews/plan-r2.md`.

## Done in this run
- Independent `d4ld4r-speckit-duo:plan-reviewer`, given paths only (FEATURE_DIR, ROUND=1).
- Mandate-ready checklist (P2-15) checked for IMC-41 – IMC-44 against the cards in Jira.
- `reviews/plan-r1.md` committed and pushed; I16 with comment on IMC-15.

## Next step
Plan run (APEX Executor) on `027-windows-ci-git-starts-plan`: resolve the majors of
`reviews/plan-r1.md`, take the minors where cheap, update the four cards, commit, push, I15.
1. FR-001: the per-test seed commits of the `Repository*` classes (`history.commitAll` in
   `@BeforeEach`, 10 classes) — either class-level seed templates in `GitTemplates` (new failing
   equivalence test and conversion task in Mandate C, class table, IMC-43 touch set) or a recorded
   reason why they fall outside FR-001, with their starts taken out of the D-13 estimate.
2. M-1: the cross-Intent requires decided by Daniel on IMC-34 (2026-12-10): IMC-41 requires
   IMC-45 and IMC-47, IMC-43 requires IMC-41 and IMC-45; into plan.md, tasks.md and the Requires
   lines of IMC-41 and IMC-43; baseline (A) and T022 (C) taken on `main` after IMC-34's mandates.
3. Re-pin the cards to the revised plan commit (M-2).

## Open questions
- None. No finding needs a human decision.
- Owner action IMC-46 (start of this run) is Withdrawn; this run was queued by the board sweep.

## Decisions received
- Earlier runs (see spec Clarifications): option B, risk class medium, `GitCli` inside only, writes
  unchanged, a reused `show` answer only after confirming its commit.
- IMC-34 (2026-12-10, in session, Daniel): IMC-34 first; IMC-41 blocked by IMC-45 and IMC-47,
  IMC-43 by IMC-45; IMC-15 rebases its test changes afterwards.

## Tried and discarded
- Reuse store in `GitCli` (D-12): saves no git start once `show` is one start.
- Version history stand-in (D-14): ~7 %, a second implementation of the history semantics.
- `cat-file --batch-command` (git 2.36 > minimum 2.32); `git show <commit>:<path>`.
- Templates for `ExportHarness` classes and the "through the launch" variants.

## Assumptions, risks, gotchas
- Checked locally (git 2.56.1): `cat-file --batch` answers `missing` for an unknown commit or
  path, type `tree` for a directory; `log --ignore-missing HEAD` exits 0 with no output on an
  unborn `HEAD`. Behaviour in git 2.32 is settled by T013 (Mandate B's first task).
- `ImportHarness` constructor effects beyond the workspace (audit records, launcher call log) are
  the known unknown of Mandate C (T022); IMC-45 changes the constructor first.
- The worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-027p` holds the branch;
  `.specify/scripts|templates|feature.json` were copied there from the main checkout (gitignored).
- Unrelated local changes in `.claude/skills/speckit-git-*` of the main checkout are not part of
  this feature.
- Jira: cloudId `danieldecker.atlassian.net`; link direction for Blocks: `inwardIssue` blocks
  `outwardIssue`.
