# Handoff — IMC-15 · Planning → Plan review · 2026-12-10 · plan run after plan review round 1 (option B)

## Status
Plan run (APEX Executor, queued by the plan review run after I16, unattended). Plan, tasks, research
and data model revised on branch `027-windows-ci-git-starts-plan`; all findings of
`specs/027-windows-ci-git-starts/reviews/plan-r1.md` resolved (2 major, 9 minor). Mandate cards
IMC-41 – IMC-44 updated (task ranges, Requires, touch set of IMC-43, pinned to the revised commit),
still `Draft`. I15 taken (Planning → Plan review). Next: plan review round 2 →
`reviews/plan-r2.md`.

## Done in this run
- Major 1 (FR-001, class seeds): seeded templates in Mandate C. Five classes commit the same seed in
  every `@BeforeEach` (`RepositoryImportTest`, `RepositoryImportFailureTest`,
  `RepositoryRestoreTest`, `RepositoryStepTest`, `RepositoryChangeSetTest`); they take it from a
  template keyed by harness variant plus seed name (research D-5 "Seeded templates", data-model,
  plan "Template scope (C)" with the reasons why the other `commitAll` uses are no common starting
  state). New task T024 (conversion); T022 covers the seeded variants in the failing equivalence
  test; T023 adds the seeded form. Tasks T024 – T031 renumbered to T025 – T032 (C: T020 – T026,
  D: T027 – T032). D-13 estimate unchanged (it already counted these seeds).
- Major 2 (M-1, cross-Intent order): plan "Implementation order and mandate cut" and tasks.md name
  IMC-45 and IMC-47 as Requires of A and IMC-45 of C; A's baseline (T012) and C's inventory (T022)
  taken on `main` after IMC-34's mandates; 027 branches cut from or rebased onto that `main`.
- Minors: T015 / D-11 / data-model start counts (unborn `HEAD` 1 → 1, no repository 1 → 2
  accepted); D-2 / T005 / T006 report rewritten whole at every root close (`reuseForks`); T014
  timeout and start-failure cases; T004 test first; T010 grep criterion and line numbers; D-7 split
  removed (miss → Question, T031); D-9 count 28 and base `b6ab8c6b`; T019 / T026 record Windows
  total time and slowest class early; plan source tree lists `GitStartsReport`,
  `ImportHarnessTemplateTest` and the five converted classes.

## Next step
Plan review run (APEX Verifier), round 2: `d4ld4r-speckit-duo:plan-reviewer` on
`specs/027-windows-ci-git-starts` with ROUND=2, plus the mandate-ready checklist on IMC-41 – IMC-44.

## Open questions
- None. No finding needed a human decision.

## Decisions received
- Earlier runs (see spec Clarifications): option B, risk class medium, `GitCli` inside only, writes
  unchanged, a reused `show` answer only after confirming its commit.
- IMC-34 (2026-12-10, in session, Daniel): IMC-34 first; IMC-41 blocked by IMC-45 and IMC-47,
  IMC-43 by IMC-45; IMC-15 rebases its test changes afterwards.

## Tried and discarded
- Option (b) of the FR-001 finding (record why class seeds fall outside FR-001): they are the same
  starting state in every test, so FR-001 applies; templating them keeps the D-13 estimate true.
- Reuse store in `GitCli` (D-12): saves no git start once `show` is one start.
- Version history stand-in (D-14): ~7 %, a second implementation of the history semantics.
- `cat-file --batch-command` (git 2.36 > minimum 2.32); `git show <commit>:<path>`.
- Templates for `ExportHarness` classes and the "through the launch" variants.
- Splitting a long class (D-7): no task; a class above 3 min is a miss raised as a Question.

## Assumptions, risks, gotchas
- Checked locally (git 2.56.1): `cat-file --batch` answers `missing` for an unknown commit or
  path, type `tree` for a directory; `log --ignore-missing HEAD` exits 0 with no output on an
  unborn `HEAD`. Behaviour in git 2.32 is settled by T013 (Mandate B's first task).
- `ImportHarness` constructor effects beyond the workspace (audit records, launcher call log) are
  the known unknown of Mandate C (T022); IMC-45 changes the constructor first.
- Seeds checked by reading the code: `repositoryFile` writes only workspace files and `.meta`
  records; the seed commit goes through `exports.history`.
- The worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-027p` holds the branch;
  `.specify/scripts|templates|feature.json` were copied there from the main checkout (gitignored).
- Unrelated local changes in `.claude/skills/speckit-git-*` of the main checkout are not part of
  this feature.
- Jira: cloudId `danieldecker.atlassian.net`.
