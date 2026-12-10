# Handoff — IMC-34 · Planning → Plan review (I15) · 2026-12-10 · run plan-2

## Status
Plan run 2 (account APEX Executor) resolved the findings of plan review round 1 on branch
`028-import-protocol-missing-plan` (commit `ea47ed43`) and moved IMC-34 to `Plan review` (I15).
Mandates IMC-45 (A, T001–T018) and IMC-47 (B, T019–T029) stay `Draft`, re-pinned to `ea47ed43`.
Next: plan review round 2.

## Done since last handoff
- M1: phase 2 re-cut so each task ends green — T004 port/type change without behaviour change
  (callers map `ProtocolMissing` to today's `IMPORT_FAILED`), T005 stale-mark trigger of its own
  (before classification), T006 classification in `CliImportRunner`.
- M2: `MissingProtocol.keep` (T008, test first) writes the raw-output file and the contracts §4 WARN
  line; asserted per path in T010, T012, T014, T019, T023, T024, T028. T016 removed (ID kept).
- M3: `MissingProtocol.call` carries `<k> (<label>)` for deployment re-imports; factories in the
  data model.
- Minors: m1 (T008 after T007), m2 (`Restored.missingProtocol`), m3 (`Written.Kept`), m4 (mask via the
  classifier, no constructor change, `V81PortSet` out of the touch set), m5 (residual risk in D-3 and
  Principle II row), m6 (`<case>-constructed.README`), m7 (quickstart V-5), m8 (FR-010 restore case
  in T028), m9 (FR-012 note in T029), m10 (`AuditRecord` Javadoc, touch set A), m11 (FR-002 in D-1).
- Cards: c1 re-pinned to `ea47ed43`, c2 state text dropped, c3 `RestoreBackupTool.java` removed from
  the shared list (A only), c4 `**Requires:**` bold. Touch set A gains `CliOutputClassifier.java`,
  `AuditRecord.java`, `T/adapter/StaleReportingPortsTest.java`, fixture glob incl. README.

## Next step
Plan review run, round 2 (account APEX Verifier) on branch `028-import-protocol-missing-plan`:
`d4ld4r-speckit-duo:plan-reviewer` with ROUND=2 plus the mandate-ready checklist for IMC-45 and
IMC-47. Queued for the run launcher as `IMC-34-plan-review` (see the handover comment on IMC-34).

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
