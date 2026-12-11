# Handoff — IMC-34 · Plan review → In execution (I7) · 2026-12-10 · plan review run 2

## Status
Plan review round 2 (account APEX Verifier) on branch `028-import-protocol-missing-plan` (reviewed
at `ad2c907e`): **APPROVED**, 0 blocker, 0 major, 6 minor logged in
`specs/028-import-protocol-missing/reviews/plan-r2.md`. Mandate cards IMC-45 and IMC-47 meet the
mandate-ready checklist (P2-15). Moves: M1 IMC-45, M1 IMC-47 (Draft → Mandate ready), then I7 IMC-34
(Plan review → In execution).

## Done since last handoff
- Plan review round 2 by `d4ld4r-speckit-duo:plan-reviewer` (paths only, ROUND=2); round 1 majors
  M1–M3, minors m1–m11 and card issues c1–c4 confirmed fixed.
- Mandate cards checked against the checklist; touch sets compared with every path tasks.md names.

## Next step
No handover run (I7 and M1 start nothing, P2-14 rule 7). The board sweep claims IMC-45 (M3,
`requires` none) with an execution run. IMC-47 waits until IMC-45 is released (`**Requires:**`,
"is blocked by" link). The execution run of IMC-45 should pick up the plan-r2 minors 1–6 where
cheap (all inside the touch sets; minor 6 decides the CHANGELOG/description wording between A and B).

## Open questions
- None.

## Decisions received
- Specify runs (in session, Daniel): `deploy_release`, `set_active`, `restore_backup` in scope;
  8.1.16 protocol parsing is a non-goal.
- Plan run (in session, Daniel): IMC-34's mandates before IMC-15's on the shared test files.

## Tried and discarded
- One mandate for the whole feature (too large for one review sitting); three mandates with docs
  apart (a third sequenced hand-off for one sentence per tool). See research D-11.
- A new `ErrorCode.PROTOCOL_MISSING` exception instead of a returned outcome (research D-1).

## Assumptions, risks, gotchas
- The mandates point to plan and tasks on branch `028-import-protocol-missing-plan` at `ea47ed43`;
  the branch is not merged to main. The execution run works from that branch or merges it first.
- `.specify/feature.json` is local and may point to another feature; set it to
  `specs/028-import-protocol-missing` before running Spec Kit scripts for this feature.
- Mandate A changes the `ImportPort` signature; `NodeDeployer` is adapted mechanically there so all
  deploy tests stay green until Mandate B (research D-11, tasks T004).
- The feature 017 stale-mark tests (`OwnStaleMarkTest`) need a trigger of their own (D-8).
- Repo is public: no customer or artifact names in plan, tasks, fixtures or commits.
- Jira: cloudId `danieldecker.atlassian.net`. Large tool results are cut in this environment; read
  cards with narrow `fields`.
