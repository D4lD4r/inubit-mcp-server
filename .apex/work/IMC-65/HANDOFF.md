# Handoff — IMC-65 · Plan revised after round 3, ready for round 4 · 2026-12-25 · plan run

## Status
All findings of plan-r3 (1 major, 3 minor) are worked into the plan. IMC-65 goes to Plan review (I15) for round 4, the
extra round granted by IMC-68 (`decisions/0023`, N = 4). Plan PR https://github.com/D4lD4r/inubit-mcp-server/pull/146
stays open. Spec pin unchanged: bf83171030665af11f017346071c34763fd6add1, which is also the head of `main`. IMC-65 has no
predecessor, so there is no base to check.

| Mandate | Tasks | Requires | Risk | State |
|---|---|---|---|---|
| IMC-66 (A): the verification accepts what INUBIT adds to new modules (US1 to US3) | T001–T010 | – | high | Draft |
| IMC-67 (B): verify reports without secrets (US4) | T011–T022 | IMC-66 released | high | Draft |

## Done since last handoff
- Major: every differing property is named. New neutral note "some of the lines above belong to it" (contract §2 and §3,
  D-8), tests in T015 (file level) and T017 (whole calls). It also covers assignments and variable defaults, whose name
  stands on another line than the value; round 3 did not name these.
- Minor: a secret place that was sent empty is a secret position by its mark (D-7 rule 4, T011, T013); every `@file:` row
  of the state table has a test (T016); the former T016 is split into T017 and T018.
- From a pre-check by a plan-reviewer subagent of this run (approved, 3 minor): the mask is built only after the first
  difference and cannot change a verdict if it throws (D-6, T017, T019); a secret that equals a name in a path is an
  accepted residual risk (D-9); the former T014 is split into T014 and T015.
- Task numbers from the former T015 on moved. Mandate A (T001–T010) is unchanged.
- Touch sets without globs (`decisions/0031`); entries for work state dropped; overlap of IMC-4 in `ImportService.java`
  named.

## Next step
Plan review round 4, the last granted round: it ends with an approval (M1 for both mandates, I7) or with a new Question.

## Open questions
- None.

## Decisions received
- IMC-68 (Daniel, 2026-12-25): option A, one extra plan review round. Procedural; the spec does not change.

## Tried and discarded
- Context lines in `LineDiff`: other reports use it too, and no fixed number reaches the name of a long value.
- Looking for the name in the printed lines in the application: needs XML knowledge there (constitution V).
- Kept from earlier rounds: a `=== ` block for an equal document raises the number of files in the failure message; a
  line in the list of differences turns a successful import into a failure; whole-call tests with a plain value at a
  password position in the re-export do not work, because the export redacts it; ignoring `encrypted` and
  `<WorkflowName>` in the general comparison (FR-005); masking the finished diff; one mandate for everything.

## Assumptions, risks, gotchas
- No code was changed; no build and no tests ran in this run.
- Touch sets overlap with the mandates of feature 022 (IMC-3 is in Executing) in `docs/tools.md` and `CHANGELOG.md`, with
  IMC-4 also in `ImportService.java`. The sweep therefore does not start IMC-66 while IMC-3 is in Executing.
- `.specify/` is git-ignored: it was copied into the worktree, `feature.json` points to this feature.
- Outside this feature: the conflict report (`.reports/conflict-<auditId>.diff`) also prints workspace files
  as they are, secrets included. No spec ID covers it; a candidate for a card of its own.
- Repo is public: no customer or artifact names in plan, tasks, fixtures or commits.
- CI waived (decisions/0028).
