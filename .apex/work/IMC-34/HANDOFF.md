# Handoff — IMC-34 · Planning → Plan review (I15) · 2026-12-10 · run plan-1

## Status
Plan run (account APEX Executor, attended by Daniel) wrote plan and tasks for feature 028 on branch
`028-import-protocol-missing-plan` and cut two Draft mandates. Card moved to `Plan review` (I15).
Next: plan review run, round 1.

## Done since last handoff
- `/speckit-plan`: `specs/028-import-protocol-missing/plan.md`, `research.md` (D-1 … D-11),
  `data-model.md`, `contracts/protocol-missing.md`, `quickstart.md` (V-1 … V-14).
- `/speckit-tasks`: `tasks.md`, T001 … T029, test-first.
- The six minor findings of `reviews/spec-r2.md` folded in: m1 FR-006 judgement per step (research
  D-6, contracts §1); m2 64 KiB split, stdout then stderr, one marker per cut section (D-4); m3
  rollback re-import of the import path names its file (D-5); m4 restore manifest and audit carry
  the warnings – answered "yes" as a technical detail (D-7, Principle VII); m5 constructed fixtures
  are adapter unit tests, not contract tests (D-9); m6 timeout in the outcome mapping (D-1). The
  reviewer's note on the verify report (ImportService ~1415) is D-5 step 5.
- Mandates (Draft, linked to IMC-34 with "Relates"):
  - IMC-45 Mandate A – adapter outcome and import path, T001–T018, requires none.
  - IMC-47 Mandate B – deployment path, T019–T029, requires IMC-45 ("is blocked by").
  Both risk class medium (the Intent's), autonomous within the touch set, offline only, accountable
  Daniel Decker.
- Decision in session (Daniel, comment 10131 on IMC-34): cross-Intent overlap with IMC-15's Draft
  mandates (IMC-43 `ImportHarness`, IMC-41 `ImportSecretLeakTest`/`DeploySecretLeakTest`) – IMC-34
  first: IMC-41 is blocked by IMC-45 and IMC-47, IMC-43 by IMC-45. Recorded in plan.md "Mandates".

## Next step
Plan review run (account APEX Verifier): `d4ld4r-speckit-duo:plan-reviewer` with FEATURE_DIR
`specs/028-import-protocol-missing`, ROUND=1, on branch `028-import-protocol-missing-plan`; check
IMC-45 and IMC-47 against the mandate-ready checklist (P2-15). APPROVED: M1 for both, then I7.
The plan run could not start it (session start refused in a turn resumed by a background event):
owner action IMC-48 "Start plan review run for IMC-34" blocks IMC-34 and holds the prompt; Daniel
starts the run by hand and moves IMC-48 to Done (OA2).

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
- `.specify/feature.json` is local and pointed to 027 when this run started; `setup-plan.sh` then
  copied the template into `specs/027-…`. Set it to `specs/028-import-protocol-missing` before
  running Spec Kit scripts for this feature (it is not committed).
- Mandate A changes the `ImportPort` signature; `NodeDeployer` is adapted mechanically there so all
  deploy tests stay green until Mandate B (research D-11, tasks T005).
- The feature 017 stale-mark tests (`OwnStaleMarkTest`) need a trigger of their own (D-8); only
  their trigger and expected message change.
- Repo is public: no customer or artifact names in plan, tasks, fixtures or commits.
- Jira: cloudId `danieldecker.atlassian.net`. Large tool results are cut in this environment; read
  cards with narrow `fields`.
