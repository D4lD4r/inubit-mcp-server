# Handoff — IMC-15 · Planning, Blocked (Question IMC-31) · 2026-11-30 · run plan-1

## Status
Plan run (APEX Executor) stopped before I15: planning shows the success criteria cannot be met
within the spec (P2-23 I8). Question **IMC-31** raised (blocks IMC-15), IMC-15 flagged, still in
`Planning`. Draft plan on branch `027-windows-ci-git-starts-plan`; no `tasks.md`, no mandate
cards.

## Done since last handoff
- Inventory of every non-live test class that starts git (51 classes, research D-9).
- Measured with a logging git shim (research D-8): 15 slowest classes start 23578 git processes;
  ~9 % from test setup (templates), the rest from production code under test; `GitCli.show`
  starts 3 processes per read (61 % of starts in `RepositoryImportTest`); 56 % of all starts are
  exact repeats of reads that cannot have changed.
- Within FR-004/FR-008 an estimated 15–17 % of starts can go: Windows ~18 min vs target 12 min.
- Draft `plan.md`, `research.md` (D-1 – D-9), `data-model.md`, `quickstart.md`.

## Next step
Daniel answers IMC-31 (options A test-side read cache / B production `GitCli` with fewer starts /
C re-shape targets; recommendation B), then:
- A: spec amendment of FR-004 → Specifying (spec run), then plan run again.
- B: I8 → Shaping (Intent widens to the git adapter, risk class re-assessed), then Specify.
- C: I8 → Shaping (success criteria re-shaped), then plan run on this branch.
The decisions D-1 – D-7 (counter, CI print, templates below `target/`, equivalence test, order)
hold for every option.

## Open questions
- IMC-31 (Daniel, Product Lead).

## Decisions received
- None.

## Tried and discarded
- Stand-in for every class without git assertions: the `ImportService`-driven classes compute the
  change set from `lastServerState`, `localChanges` and `show`; a stand-in would have to model that
  logic (research D-9), and these classes are a small share of the starts anyway.

## Assumptions, risks, gotchas
- Shim measurement on macOS; counts are platform-independent, times are not.
- Spec review r3 minors are taken into account in D-2 (0-lines), D-5 (templates below `target/`)
  and quickstart (PR run selection).
- `.specify/feature.json` and `.specify/scripts|templates` are gitignored; a fresh worktree needs
  them copied from the main checkout (feature directory `specs/027-windows-ci-git-starts`).
- Jira: cloudId `danieldecker.atlassian.net`; link direction for Blocks: `inwardIssue` blocks
  `outwardIssue`.
