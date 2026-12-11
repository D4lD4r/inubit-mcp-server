# Plan review – round 2

- Feature: `specs/028-import-protocol-missing` (Intent IMC-34)
- Branch: `028-import-protocol-missing-plan`, reviewed at `ad2c907e` (plan artifacts last changed in `ea47ed43`)
- Reviewed: `plan.md`, `research.md`, `data-model.md`, `contracts/protocol-missing.md`,
  `quickstart.md`, `tasks.md` against `spec.md` (main `294e30d7`), `reviews/plan-r1.md` and the
  constitution; Draft mandate cards IMC-45 and IMC-47 against the mandate-ready checklist (APEX P2-15)
- Reviewer: independent review run (APEX Verifier account), subagent
  `d4ld4r-speckit-duo:plan-reviewer`, round 2 of 3
- Date: 2026-12-10

**Verdict: APPROVED** (0 blocker, 0 major; 6 minor logged)

Round 1 majors M1–M3 are fixed; minors m1–m11 and card issues c1–c4 are folded in. No finding
shows a gap in the spec. Statements about the code were checked against the current tree:
`CliImportRunner.java:249-279`, `ImportService.send :1347-1431`, `rollbackArtifacts :1668-1711`,
`restoreDeployment :874-951`, `NodeDeployer :165-290/:382-417/:619-684/:873-929/:1107`,
`UnreadableProtocolImports`, `OwnStaleMarkTest:100,207`, both `Dependencies` records and every
implementation and caller of `ImportPort.importArchive`.

## Coverage

- FR-001 → T002, T006
- FR-002 → T003, T004, T006, T008 (`keep` turns the masked output into a file reference; research D-1 states how FR-002 is met)
- FR-003 → T010, T011, T013
- FR-004 → T010, T013
- FR-005 → T011, T013
- FR-006 → T019, T020, T021, T022
- FR-007 → T023, T024, T025
- FR-008 → T004, T005, T006 (NOK, timeout and truncated tests unchanged), T011 (timeout path unchanged), T019 (readable protocol still checked), T023 (a NOK rollback stays as today), T018, T029
- FR-009 → T007, T008, T010, T012, T015, T019, T023, T024, T026 (the log part is now in T008, T010, T012, T019, T023 and T024; round 1 M2 fixed)
- FR-010 → T007, T008, T014, T028
- FR-011 → T017, T027
- FR-012 → T002, T006, T010–T013, T019–T024, T026, T029 (the reasoning for m9 is in T029)
- US1 sc. 1–2 → T010; sc. 3–4 → T011
- US2 sc. 1–2 → T019; sc. 3 → T020; sc. 4 → T019, plus the existing `DeployFailureTest` (V-9)
- US3 sc. 1–2 → T023
- US4 sc. 1 → T010, T012, T019, T023, T024; sc. 2–3 → T007, T015, T026; sc. 4 → T008, T010, T012, T014, T019, T023, T024 (test first, inside each task)
- US5 sc. 1–2 → T013; sc. 3 → T024, T025
- Edge cases: empty stdout → T006, T007; report write fails → T014, T028; several deploy steps or a later step fails → T020; rollback re-import on the import path → T012; NOK, timeout and truncated output unchanged → T006, T011, T023
- SC-001 → T010, T013, T019, T024; SC-002 → T011, T013, T020; SC-003 → T023, T024; SC-004 → T015, T026; SC-005 → T004–T006, T018, T029
- Tasks without a requirement: T001, T009, T018 and T029 are infrastructure or gates the plan justifies. T016 is removed and its ID kept. No scope creep.

## Cross-check

- contracts §1 `<reason>` ↔ data-model `ImportOutcome.ProtocolMissing.reason` / `MissingProtocol.reason` (the three parser messages, `ImportProtocolParser.java:48,69,72`): ok
- contracts §1 `<file>` and the FR-010 form `<why>` ↔ data-model `RawOutputReport.Written` = `Kept(relativePath)` | `NotKept(why)`: ok
- contracts §1 import-path rows (verified / not verified) ↔ `Judgement` `VERIFIED`, `DIFFERS`, `REEXPORT_FAILED`: ok
- contracts §1 import-path rollback row ↔ `MissingProtocol.call` `rollback re-import`, `Judgement.DECIDED_BY_REEXPORT`: ok
- contracts §1 deploy step rows ↔ `MissingProtocol.call` `<mode> step of <group>`, `Judgement` `VERIFIED`/`DIFFERS`/`REEXPORT_FAILED`/`NOT_JUDGED`: ok
- contracts §1 deployment rollback/restore row "`<rollback|restore>` re-import `<k>` (`<label>`)" ↔ `MissingProtocol.call`, factory `reimport(Operation, k, label)`: ok (round 1 M3 fixed)
- contracts §1 `<mode>` values ↔ data-model `deployStep(mode, group)`: ok
- contracts §2 `IMPORT_FAILED` at `import` messages ↔ data-model state rules: ok
- contracts §2 `.reports/verify-<auditId>.diff` ↔ data-model `ImportService.send`: ok
- contracts §3 file name `cli-output-<auditId>-<call>.txt` ↔ `RawOutputReport.write(fileName, …)`, research D-4: ok
- contracts §3 content layout, 65 536 / 32 768 split, markers, `(empty)` ↔ `RawOutputReport` format rules: ok
- contracts §3 "masked" ↔ `RawOutput.stdout` / `stderr` invariant: ok
- contracts §4 normal and FR-010 log lines ↔ `MissingProtocol.keep(report, fileName, call, node, outcome)`: ok
- contracts §5 `details.protocolWarning.<n>` ↔ data-model `AuditRecord.details`: ok
- contracts §5 manifest `warnings` ↔ `BackupStore.Manifest.warnings`: ok
- contracts §5 deployment-backup restore audit and manifest ↔ `NodeDeployer.Restored.missingProtocol`: ok at field level; who writes the manifest is wrong, see minor 2
- contracts §6 description sentence ↔ research D-10: ok
- data-model `ImportPort.importArchive` implementations ↔ code (`V81ImportAdapter`, `StaleReportingPorts.Imports`, `RefusingPorts`, `UnreadableProtocolImports`): ok, matches the T004 list

## Findings

No blocker or major finding. Minors (logged; fix during implementation where cheap, inside the touch sets):

1. **[minor] data-model.md `MissingProtocol` table** – the `call` row ends with `||` and the `reason` row is on the same line, so `reason` does not render as its own row. Put the `reason` row on its own line.
2. **[minor] data-model.md `NodeDeployer` "Restored" bullet, T025** – the bullet says `ImportService.restoreDeployment` fills the manifest's `warnings`. The restore manifest is written inside `NodeDeployer.restore` (`updateManifest(...)` at `NodeDeployer.java:910`) before `Restored` is returned; research D-7 already says `NodeDeployer`. The `warnings` argument of `updateManifest` is only an out-list for update failures. Say that `NodeDeployer.restore` writes the rendered `missingProtocol` warnings into the manifest and `ImportService.restoreDeployment` writes only the audit `protocolWarning.<n>` keys; name both classes in T025.
3. **[minor] tasks.md T012, T020, T022, T025, T028** – these tasks do not name their test file; T028 names no file at all. Name them (e.g. T012 → `application/ImportProtocolMissingTest.java` per V-6; T020/T022 → `DeployProtocolMissingTest.java`; T025/T028 → `RestoreDeploymentTest.java` / `DeployProtocolMissingTest.java`, plus `NodeDeployer.java` for T028). All of these files are in the mandates' touch sets.
4. **[minor] contracts §3 and §4** – `<call>` means two things: the file-name segment in §3 (`import`, `<group>-<node>-step<k>`) and `MissingProtocol.call` in the §4 FR-010 log line. Rename one, e.g. `<callId>` in §3.
5. **[minor] research D-4 / contracts §1, §3** – `<k>` is the "1-based position of the call in its sequence"; it is not said whether a repository re-import (`importRepository`, no protocol) counts in rollback and restore re-imports. Define it (e.g. "counts archive re-imports only") so warning text, file name and tests agree.
6. **[minor] T017 / mandate split** – Mandate A adds the `restore_backup` description sentence "covers both backup kinds", but the deployment-backup behaviour only arrives with Mandate B (T024). If A is released on its own, the description overstates for deployment backups. Either state in T017 that A and B ship in one product release (CHANGELOG `[Unreleased]`), or add the deployment-backup wording in T027.

## Mandate cards against the mandate-ready checklist (P2-15)

Checked by the review run on the board (IMC-45, IMC-47 descriptions and links, 2026-12-10). Touch
sets compared task by task with the paths named in tasks.md T001–T029.

| Checklist item | IMC-45 (Mandate A, T001–T018) | IMC-47 (Mandate B, T019–T029) |
|---|---|---|
| Merged spec IDs at a fixed commit | ok – US1, US4, US5 sc. 1–2, FR/SC listed, spec at main `294e30d7`; plan pinned at `ea47ed43` | ok – US2, US3, US5 sc. 3, FR/SC listed, spec at main `294e30d7`; plan pinned at `ea47ed43` |
| Success criteria executable | ok – tests of T002–T017 red first, quickstart V-1–V-6, V-12–V-14, full build, every task ends green | ok – tests of T019–T028, quickstart V-7–V-14, `DeployFailureTest` unchanged, T029 mapping |
| Bounded: touch set, non-goals with spec IDs, none excluding in-scope scenarios | ok – non-goals name FR-006, FR-007, US2, US3, US5 sc. 3 and spec Non-Goals; none excludes US1, US4, US5 sc. 1–2 | ok – non-goals name the import path (Mandate A) and spec Non-Goals; none excludes US2, US3, US5 sc. 3 |
| No unresolved Question cards on the spec IDs | ok | ok |
| Known unknowns listed, checks first | ok – 8.1.16 output format, does not decide scope, no live check needed | ok – same |
| Autonomy level and risk class | ok – autonomous within touch set, offline only; medium = Intent's class | ok – same |
| `requires` and touch set; no cycle; sequencing | ok – `**Requires:**` none; touch set covers every file T001–T018 name (incl. `SecretInspectionCases`, `ImportFixturesTest` via `T/adapter/cli/**`, `StaleReportingPortsTest`, `CliOutputClassifier`, `AuditRecord`); shared hotspots listed; blocks IMC-45 → IMC-47, IMC-41, IMC-43 | ok – `**Requires:**` IMC-45 ("is blocked by" link); touch set covers every file T019–T029 name; hotspots listed; no cycle |
| Accountable human named | ok – Daniel Decker | ok – Daniel Decker |

Round 1 card issues: c1 re-pinned to `ea47ed43` (later commit `ad2c907e` changes only the handoff),
c2 state text dropped, c3 `RestoreBackupTool.java` is Mandate A only (tasks.md line 298), c4
`**Requires:**` bold — all fixed. Checklist met for both cards.

## Outcome

APPROVED, round 2 of 3 → M1 for IMC-45 and IMC-47 (Draft → Mandate ready), then I7 for IMC-34
(Plan review → In execution).
