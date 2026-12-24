# Handoff — IMC-65 · Planning → Plan review (I15) · 2026-12-24 · plan run, for review round 3 of 3

## Status
Both findings of plan review round 2 (1 major, 1 minor) are worked into the plan. Branch
`029-import-new-connector-verify-plan`, plan PR https://github.com/D4lD4r/inubit-mcp-server/pull/146 stays open. Spec pin unchanged:
bf83171030665af11f017346071c34763fd6add1. No open Question, no flag. **Round 3 is the last round.**

| Mandate | Tasks | Requires | Risk | State |
|---|---|---|---|---|
| IMC-66 (A): the verification accepts what INUBIT adds to new modules (US1 to US3) | T001–T010 | – | high | Draft |
| IMC-67 (B): verify reports without secrets (US4) | T011–T020 | IMC-66 released | high | Draft |

Tasks, touch sets, risk class and `requires` of both mandates are unchanged.

## Done since last handoff
- Major (plan-r2): equal shown content drops only the line diff; all notes that name a property stay. Two neutral
  notes are new: "the server shows a placeholder" and "masked copy". The state table in data-model.md covers every
  pair of states. Tests with the masked place as the only difference: T014 (file level), T016 (whole calls).
- Minor (plan-r2): a document behind a secret position that is equal on both sides is named by one line at the
  end of the report (`ReportMask.secretDocuments`). It does not raise the file count and never fails a verification.
- T018 has a mutation check of its leak tests.

## Next step
Plan review run, round 3 (account APEX Verifier). Approved: merge the plan PR, M1 for IMC-66 and IMC-67, then I7.

## Open questions
- None raised as a card.

## Decisions received
- None in this run.

## Tried and discarded
- A `=== ` block for an equal document: raises the number of files in the failure message. A line in the list of
  differences: turns a successful import into a failure.
- Splitting T016: it would renumber the tasks again; its parts share one test class and one change of `verify()`.
- Whole-call tests with a plain value at a password position in the re-export: the export redacts it, so T016 uses
  an emptied password and key material in a harmless-looking property.
- Kept from rounds 1 and 2: I17 (the spec covers the findings); ignoring `encrypted` and `<WorkflowName>` in the
  general comparison (FR-005); masking the finished diff; one mandate for everything.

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
