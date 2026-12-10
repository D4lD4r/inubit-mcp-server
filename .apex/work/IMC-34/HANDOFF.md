# Handoff — IMC-34 · Plan review → Planning (I16) · 2026-12-10 · run plan-review-1

## Status
Plan review run, round 1 of 3 (account APEX Verifier, independent of the plan run): verdict
CHANGES_REQUESTED with 3 major findings in plan, data model and tasks; no spec gap. Card moved back
to `Planning` (I16). Mandates IMC-45 and IMC-47 stay `Draft`. Next: plan run resolves the findings.

## Done since last handoff
- Review: `specs/028-import-protocol-missing/reviews/plan-r1.md` on branch
  `028-import-protocol-missing-plan` (subagent `d4ld4r-speckit-duo:plan-reviewer`, ROUND=1, at
  `ca871228`), plus the mandate-ready checklist (P2-15) for IMC-45 and IMC-47: met for both, only
  minor card issues c1–c4.
- Owner action IMC-48 (start of this run) is Done.

## Next step
Plan run (account APEX Executor) on branch `028-import-protocol-missing-plan`: resolve the major
findings of `reviews/plan-r1.md`:
- M1 – re-cut T004–T006 so every task compiles and ends green (port/type change first, then the
  classification with the `OwnStaleMarkTest` trigger), or merge them.
- M2 – implementation task, test first, for the normal WARN log line (contracts §4) on the import
  path (T010) and the deployment path (T019/T023); narrow or fold T016.
- M3 – `MissingProtocol.call` (data-model) must carry the `<label>` of contracts §1 for deployment
  rollback/restore re-imports; keep T008/T023 in line.
Fold in minors m1–m11 and card issues c1–c4 where cheap (re-pin IMC-45/IMC-47 to the revised plan
commit, keep touch sets in line with any re-cut task). Commit, push, I15, then plan review round 2.
The review run could not start the plan run (session start refused: this run was started by
another session while Daniel works over Remote Control): owner action IMC-49 "Start plan run for
IMC-34" blocks IMC-34 and holds the prompt; Daniel starts the run by hand and moves IMC-49 to Done.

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
