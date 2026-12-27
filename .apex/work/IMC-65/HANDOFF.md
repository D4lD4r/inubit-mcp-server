# Handoff — IMC-65 · Plan approved in round 4 · 2026-12-25 · plan review run

## Status
Plan review round 4 of 4 (three, plus the extra round granted by IMC-68): **APPROVED**, no blocker, no major, 4 minor.
Review file `specs/029-import-new-connector-verify/reviews/plan-r4.md`, reviewed plan ee912097. Both mandates go to
Mandate ready (M1), then IMC-65 goes to In execution (I7). Plan PR
https://github.com/D4lD4r/inubit-mcp-server/pull/146 may be merged now. Spec pin unchanged:
bf83171030665af11f017346071c34763fd6add1. IMC-65 has no predecessor, so there is no base to check.

| Mandate | Tasks | Requires | Risk |
|---|---|---|---|
| IMC-66 (A): the verification accepts what INUBIT adds to new modules (US1 to US3) | T001–T010 | – | high |
| IMC-67 (B): verify reports without secrets (US4) | T011–T022 | IMC-66 released | high |

## Next step
The board sweep claims IMC-66 (M3) once no mandate in Executing holds a path of its touch set; IMC-3 is in Executing and
shares `docs/tools.md` and `CHANGELOG.md`. IMC-67 follows after IMC-66 is Released. The mandate branch needs the plan
documents: start from `main` after PR #146 is merged.

## Minor findings for the execution of mandate B (IMC-67)
- D-8, T015: the note "belong to it" should also appear for a `Property` with child elements other than `Property`; add
  one case to T015.
- quickstart.md V-8 and the success criteria of IMC-67: cases run together without commas; read them as separate cases.
- Touch set: `FakeInubit.java` and `ImportHarness.java` are named by no task of B; drop them at the claim if not needed.

## Open questions
- None.

## Decisions received
- IMC-68 (Daniel, 2026-12-25): option A, one extra plan review round; used up by round 4.

## Assumptions, risks, gotchas
- No code was changed; no build and no tests ran in this run.
- Risk class high: a human approves each mandate before its merge (M8).
- `.specify/` is git-ignored: copy it into the mandate worktree; `feature.json` must point to this feature.
- Outside this feature: the conflict report (`.reports/conflict-<auditId>.diff`) also prints workspace files as they are,
  secrets included. No spec ID covers it; a candidate for a card of its own.
- Repo is public: no customer or artifact names in plan, tasks, fixtures or commits.
- CI waived (decisions/0028).
