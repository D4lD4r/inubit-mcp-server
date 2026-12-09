# Handoff — IMC-15 · Planning → Plan review · 2026-12-09 · run plan-1 (option B)

## Status
Attended plan run (APEX Executor, started by Daniel by hand, owner action IMC-39). Plan and tasks
for the amended spec (option B) on branch `027-windows-ci-git-starts-plan` (merged `main` at
`b6ab8c6b` into the old draft branch). Four Outcome Mandate cards in `Draft`, linked to IMC-15
(Relates) and to each other (Blocks = requires). I15 taken (Planning → Plan review). Next: plan
review round 1 → `specs/027-windows-ci-git-starts/reviews/plan-r1.md`.

## Done in this run
- `plan.md` rewritten for option B: summary, technical context, constitution check, class decision
  table (51 classes, 28 with FR-004 "yes", 29 template copies through `ImportHarness`), mandate cut.
- `research.md`: D-8 marked resolved; new D-10 (`show` in one `cat-file --batch` start), D-11
  (`lastServerState`/`localChanges` in one `log --ignore-missing … HEAD` start, `rev-parse`
  fallback only on a non-zero exit), D-12 (no reuse store; FR-012 met by keeping nothing; Wiring
  creates 3 `GitCli` per profile, lines 599, 727, 737), D-13 (estimate ~60 %, order of the work),
  D-14 (no stand-in).
- `data-model.md` (stand-in removed, reads of `GitCli` added), `quickstart.md` (§2b for Story 5).
- `tasks.md`: T001 – T031 cut into Mandates A – D.
- Cards: IMC-41 (A, T001 – T012), IMC-42 (B, T013 – T019, requires A), IMC-43 (C, T020 – T025,
  requires A), IMC-44 (D, T026 – T031, requires B and C). All risk class medium, accountable
  Daniel.
- The four minor findings of `reviews/spec-r2.md`: 1 (abbreviated ids) — the batch line
  `<commit>^{commit}` resolves in the same start, no key needed (D-10, D-12); 2 (reuse store only
  with a gain) — none, D-12; 3 (FR-012 numbers) — D-12; 4 (baseline before any change) — Mandate A
  first, D-13, T012.

## Next step
Plan review run (APEX Verifier) on branch `027-windows-ci-git-starts-plan`: `plan.md`, `tasks.md`,
`research.md` D-10 – D-14 and the four mandate cards against the spec at `0172ccce` and the
mandate-ready checklist (P2-15). Approved → I7, the mandates become `Mandate ready` (M1).

## Open questions
- None. No decision in this run needed a human.
- Owner action IMC-39 (start this plan run) is Done.
- The plan review run could not be started by this run (session start refused); owner action
  IMC-46 (blocks IMC-15, assigned to Daniel, due 2026-12-09) holds the prompt.

## Decisions received
- Earlier runs (see spec Clarifications): option B, risk class medium, `GitCli` inside only, writes
  unchanged, a reused `show` answer only after confirming its commit.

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
  the known unknown of Mandate C (T022).
- The worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-027p` holds the branch;
  `.specify/scripts|templates|feature.json` were copied there from the main checkout (gitignored).
- Unrelated local changes in `.claude/skills/speckit-git-*` of the main checkout are not part of
  this feature.
- Jira: cloudId `danieldecker.atlassian.net`; link direction for Blocks: `inwardIssue` blocks
  `outwardIssue`.
