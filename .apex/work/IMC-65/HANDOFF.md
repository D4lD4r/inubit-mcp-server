# Handoff — IMC-65 · Planning → Plan review (I15) · 2026-12-24 · plan run for round 2 of 3

## Status
All findings of plan review round 1 (1 major, 7 minor) are worked into the plan, tasks and design documents.
Branch `029-import-new-connector-verify-plan`, plan PR https://github.com/D4lD4r/inubit-mcp-server/pull/146 (documents only). Spec pin
unchanged: bf83171030665af11f017346071c34763fd6add1. No open Question, no flag.

| Mandate | Tasks | Requires | Risk | State |
|---|---|---|---|---|
| IMC-66 (A): the verification accepts what INUBIT adds to new modules (US1 to US3) | T001–T010 | – | high | Draft |
| IMC-67 (B): verify reports without secrets (US4) | T011–T020 | IMC-66 released | high | Draft |

## Done since last handoff
| Finding of plan-r1 | Resolved in |
|---|---|
| Major: a position that shows a placeholder is not recognised as secret | research D-7 (three rules, on either side), data-model "Secret position", contract §2; T011; case 1 in T015, case 2 in T013 and T014 |
| Default mask cannot say "left out" for repository files | `ReportMask.other` returns a `Shown` like `file` (D-6, data-model); T013 |
| Report texts not defined | contract §2 (repository layout, byte counts, equal renderings: note of §3, no line diff), D-6, D-10; T016, T017 |
| T013 too large | split into T013 (positions, unreadable content) and T014 (notes, copies) |
| File missing on one side | D-1; T003, T007 |
| `deploy_release`, `check_artifacts` | T008: test in `V81ReleaseArchivesTest`; reason for `check_artifacts` |
| Wording "every task starts with its failing test" | plan.md Constitution Check III, tasks.md "Tests"; mutation check of the `newModules` gate in T008 |
| Touch sets | `S/reviews/**` in plan.md and on both cards; `V81ReleaseArchivesTest` added to A |

Task numbers of mandate B moved: old T014 to T019 are now T015 to T020. plan-r1.md uses the old numbers.

Added beyond the findings, same leak class: a property without child elements is secret if the other side has a
secret below its path (D-7); a document that neither `module.xml` refers to is left out (D-8).

## Next step
Plan review round 2 (account APEX Verifier). Approved: merge the plan PR, M1 for IMC-66 and IMC-67, then I7.

## Open questions
- None raised as a card.

## Decisions received
- None in this run.

## Tried and discarded
- Forced paths as a plain set in `SecretPaths`: it cannot find a placeholder in a harmless property. A predicate on
  path and value serves the collecting and the masking pass.
- `text(byte[])` returning `Optional`: two shapes for one report. `other` returns a `Shown`.
- Kept from round 1: ignoring `encrypted` and `<WorkflowName>` in the general comparison also loosens the conflict
  check and `deploy_release` (FR-005); masking the finished diff fails, because a keystore spans lines and the diff
  cuts it; one mandate for everything is too much for one review at risk class high.

## Assumptions, risks, gotchas
- No code was changed; no build and no tests ran in this run.
- Touch sets overlap with the mandates of feature 022 (IMC-3 is in Executing) in `docs/tools.md`,
  `CHANGELOG.md` and the glob `T/application/Fake*.java`. The sweep therefore does not start IMC-66 while IMC-3
  is in Executing.
- `.specify/` is git-ignored: it was copied into the worktree, `feature.json` points to this feature.
- Outside this feature: the conflict report (`.reports/conflict-<auditId>.diff`) also prints workspace files
  as they are, secrets included. No spec ID covers it; a candidate for a card of its own.
- Repo is public: no customer or artifact names in plan, tasks, fixtures or commits.
- CI waived (decisions/0028).
