# Plan review – round 1

- Feature: `specs/028-import-protocol-missing` (Intent IMC-34)
- Branch: `028-import-protocol-missing-plan`, reviewed at `ca871228`
- Reviewed: `plan.md`, `research.md`, `data-model.md`, `contracts/protocol-missing.md`,
  `quickstart.md`, `tasks.md` against `spec.md` (main `294e30d7`) and the constitution;
  Draft mandate cards IMC-45 and IMC-47 against the mandate-ready checklist (APEX P2-15)
- Reviewer: independent review run (APEX Verifier account), subagent
  `d4ld4r-speckit-duo:plan-reviewer`, round 1 of 3
- Date: 2026-12-10

**Verdict: CHANGES_REQUESTED** (3 major, 0 blocker; minors logged)

No finding shows a gap in the spec that needs a spec change: the only spec-related finding
(m11, FR-002 wording) is minor and is met by the plan as written.

## Coverage

- FR-001 → T002, T004
- FR-002 → T003, T004, T005 (see m11 on the "reference" wording)
- FR-003 → T010, T011, T013
- FR-004 → T010, T013
- FR-005 → T011, T013
- FR-006 → T019, T020, T021, T022
- FR-007 → T023, T024, T025
- FR-008 → T004 (NOK/timeout/truncated kept), T011 (timeout path unchanged), T019 (readable
  protocol still checked), T023 (NOK rollback unchanged), T018/T029 (full suite)
- FR-009 → T007, T010, T012, T015, T019, T023, T024, T026. The log part ("the log MUST name the
  file") has no implementation task in either path; see M2
- FR-010 → T007, T014, T028
- FR-011 → T017, T027
- FR-012 → T002, T004, T010–T013, T015, T019–T024, T026
- US1 sc. 1–2 → T010; sc. 3–4 → T011
- US2 sc. 1–2 → T019; sc. 3 → T020; sc. 4 → T019 (plus existing `DeployFailureTest`, V-9)
- US3 sc. 1–2 → T023
- US4 sc. 1 → T010, T012, T019, T023, T024; sc. 2–3 → T007, T015, T026; sc. 4 → T016 (import
  path only, test after implementation; see M2)
- US5 sc. 1–2 → T013; sc. 3 → T024, T025
- Edge cases: empty stdout → T004, T007; report write fails → T014, T028; several deploy steps /
  later step fails → T020; import-path rollback re-import → T012; NOK/timeout/truncated unchanged
  → T004, T011, T023
- SC-001 → T010, T013, T019, T024; SC-002 → T011, T013, T020; SC-003 → T023, T024; SC-004 → T015,
  T026; SC-005 → T006, T018, T029
- Tasks without a requirement: T001, T009, T018, T029 are infrastructure or gates, justified by the
  plan. No scope creep.

## Cross-check of design artifacts

- contracts §1 `<reason>` ↔ data-model `ImportOutcome.ProtocolMissing.reason` /
  `MissingProtocol.reason`: ok
- contracts §1 `<file>` / FR-010 form `<why>` ↔ data-model `RawOutputReport.Written` =
  `Path(relativePath)` | `NotKept(why)`: ok
- contracts §1 import-path rows ↔ data-model Judgement `VERIFIED`, `DIFFERS`, `REEXPORT_FAILED`: ok
- contracts §1 import-path rollback row ↔ Judgement `DECIDED_BY_REEXPORT`, `call` = `rollback`: ok
- contracts §1 deploy step rows ↔ `MissingProtocol.call` `<mode> step of <group>`, Judgement
  `VERIFIED`/`DIFFERS`/`REEXPORT_FAILED`/`NOT_JUDGED`: ok
- contracts §1 deployment rollback/restore row `re-import <k> (<label>)` ↔ `MissingProtocol.call`
  `rollback re-import <k>` / `restore re-import <k>`: **mismatch** (M3)
- contracts §2 `IMPORT_FAILED` at `import` messages ↔ data-model state rules: ok
- contracts §2 `.reports/verify-<auditId>.diff` ↔ data-model `ImportService.send`: ok
- contracts §3 file name `cli-output-<auditId>-<call>.txt` ↔ `RawOutputReport.write`, research
  D-4: ok
- contracts §3 content layout, 65 536 / 32 768 split, markers ↔ `RawOutputReport` format rules: ok
- contracts §3 "masked" ↔ `RawOutput.stdout` / `stderr`: ok
- contracts §4 log lines ↔ research D-4: ok (no data-model element needed)
- contracts §5 `details.protocolWarning.<n>` ↔ `AuditRecord.details` keys: ok
- contracts §5 audit details of a deployment-backup restore ↔ `NodeDeployer.Restored`: gap (m2)
- contracts §5 manifest `warnings` ↔ `BackupStore.Manifest.warnings`: ok
- contracts §6 description sentence ↔ research D-10: ok
- data-model deploy "re-export failed → `VERIFY_MISMATCH` at verify" ↔ `NodeDeployer.java:241-246`: ok

## Findings

### Major (send the plan back)

- **M1 – tasks.md T004–T006: the chain cannot end each task with a green build.** The tasks.md
  header requires every task to end green. T004 makes `CliImportRunner.protocol` (and so
  `importArchive`) return `ImportOutcome`, which breaks compilation of `V81ImportAdapter` (changed
  only in T005) and of the return-value uses in `CliImportRunnerTest:111,221`,
  `SecretInspectionCases:123` and `V81ImportAdapterTest:82`; T004 edits those test files only for
  the constructor. T005 changes the `ImportPort` signature without
  `testing/UnreadableProtocolImports.java`, which implements `ImportPort` and changes only in T006,
  so the test sources do not compile after T005; T005 itself says the stale-mark tests stay red
  until T006. *Fix:* re-cut so each task compiles and is green: (a) port and type change
  (`ImportOutcome` returned by `ImportPort`, `CliImportRunner`, `V81ImportAdapter`,
  `StaleReportingPorts`, `RefusingPorts`, `UnreadableProtocolImports`, all callers and test call
  sites; the runner still maps a parse failure to `IMPORT_FAILED`, no behaviour change);
  (b) classification (runner returns `ProtocolMissing` with the mask, callers adapt, the
  `OwnStaleMarkTest` trigger changes in the same task). Or merge T004–T006 into one larger
  mechanical task.
- **M2 – tasks.md T010/T016/T019/T023, contracts §4, FR-009: the normal WARN log line has no
  implementation task.** `StartCLI printed no readable import protocol on <node> (<reason>); raw
  output in <file>` is implemented nowhere; T014 and T028 cover only the FR-010 log line. T016 adds
  only a test after T010–T014 implemented the path, against the test-first rule. The deployment
  path has neither implementation nor test of this line, so "the log MUST name the file and MUST
  NOT contain the raw output" is uncovered for `deploy_release`, its rollback and the
  deployment-backup restore. *Fix:* put the log line, test first, into T010 (import path) and
  T019/T023 (deploy step, rollback/restore re-import); narrow T016 to the negative assertion or
  fold it into T010; add the log assertion for the deployment path (T019 or T026).
- **M3 – data-model.md `MissingProtocol.call` ↔ contracts §1 deployment rollback/restore row.**
  The contract renders `The <rollback|restore> re-import <k> (<label>) …` with `<label>` =
  `modules` or the diagram group. `MissingProtocol` has no field for it and its `call` format
  `rollback re-import <k>` / `restore re-import <k>` leaves it out. *Fix:* add the label to the
  documented `call` format (e.g. `rollback re-import <k> (<label>)`) or add a `label` field; keep
  T008/T023 in line.

### Minor (logged, fix where cheap)

- **m1 – T007/T008 and "Dependencies":** T008 is [P] with T007 and "needs only T003", but
  `MissingProtocol.file` has type `RawOutputReport.Written`, so T008 does not compile without T007.
  Make T008 depend on T007, or move `Written` into its own file created by T008.
- **m2 – data-model `NodeDeployer.Restored` / T025:** `ImportService.restoreDeployment` gets only
  `Restored.warnings`, which also holds "incomplete" and ledger warnings, so it cannot fill
  `protocolWarning.<n>` with exactly the §1 texts. Give `Restored` a separate list of protocol
  warnings (or `MissingProtocol` entries) in the data model and T024/T025.
- **m3 – data-model `RawOutputReport.Written`:** variant `Path` clashes with `java.nio.file.Path`
  used in the same class. Rename, e.g. `Kept(String relativePath)`.
- **m4 – research D-3 / T004:** `CliImportRunner` already holds a `CliOutputClassifier` with the
  node's scrubber; its private `masked()` (`CliOutputClassifier.java:455-457`) does the needed
  masking. A new `UnaryOperator<String> mask` constructor argument touches seven construction
  sites. Consider exposing the classifier's masking in the package, or say in research why not.
- **m5 – research D-3 (residual risk):** masking covers registered secrets and secret-looking text.
  The archive carries the node's unregistered current secret values; if StartCLI 8.1.16 echoes
  archive content, they reach the gitignored `.reports/` file, masked only by the
  `SecretTextMasker` heuristic. Does not decide scope (the spec asks for registered secrets). State
  it as accepted residual risk in D-3 or the plan's Principle II row.
- **m6 – T002 / research D-9:** existing convention for such fixtures is
  `<case>-reconstructed.README` (e.g. `admin-settings-threads-reconstructed.README`); the plan
  introduces `<case>.README` with a "CONSTRUCTED" marker. Follow the existing naming (e.g.
  `import_no_protocol-constructed.README`) or say why it differs.
- **m7 – quickstart V-5 ↔ T013:** V-5 names `ImportProtocolMissingTest`, T013 puts the tests into
  `SetActiveTest` and `RestoreServiceTest`. Align.
- **m8 – T028:** the FR-010 deployment-path test covers a deployment and its rollback, not the
  restore of a deployment backup (`NodeDeployer.restore` via `ImportService.restoreDeployment`).
  Add one restore case.
- **m9 – T010/T019–T024 vs FR-012:** only T004 and T010 use all three constructed fixtures; the
  other tools use `import_no_protocol`. Sufficient because classification sits in the adapter;
  write this reasoning into the FR-012 mapping of T029.
- **m10 – plan "Changed" / `AuditRecord.java`:** the Javadoc of `AuditRecord.details` says "empty
  for other tools, never results"; this feature fills it for four more tools. Add `AuditRecord.java`
  (Javadoc only) to T010 and touch set A, or say why it stays.
- **m11 – spec FR-002 (wording only, no spec change needed):** FR-002 asks for an outcome carrying
  "the reference to the kept raw output"; per research D-1/D-3 the adapter outcome carries the
  masked output and the caller creates the reference. Say in research D-1 how FR-002 is met.

### Reviewer notes

- The Constitution Check is honest; Complexity Tracking is empty and nothing needs it.
- The known unknown (StartCLI 8.1.16 format) is named in plan "Mandates" and in the spec and does
  not decide scope.
- Code references checked against `main`: `CliImportRunner.java:249-260`,
  `ImportService.send :1347-1431`, `rollbackArtifacts :1668-1711`, `restoreDeployment :874-951`,
  `NodeDeployer :170-290/:382-417/:619-684/:873-929`, `AuditRecord.details`,
  `BackupStore.Manifest` (16 components), `UnreadableProtocolImports`,
  `OwnStaleMarkTest.withoutTotal`.
- `.reports/` is gitignored (`GitCli.java:80`).
- `DeployService` already passes `deployed.warnings()` through (`DeployService.java:248`), so T022
  probably needs no production change there.

## Mandate cards against the mandate-ready checklist (P2-15)

Checked by the review run on the board (IMC-45, IMC-47 descriptions and links, 2026-12-10).

| Checklist item | IMC-45 (Mandate A, T001–T018) | IMC-47 (Mandate B, T019–T029) |
|---|---|---|
| Merged spec IDs at a fixed commit | ok – US1, US4, US5 sc. 1–2, FR/SC listed, spec at main `294e30d7` | ok – US2, US3, US5 sc. 3, FR/SC listed, spec at main `294e30d7` |
| Success criteria executable | ok – tests of T002–T017 red first, quickstart V-1…V-6, V-12–V-14, full build | ok – tests of T019–T028, quickstart V-7…V-14, `DeployFailureTest` unchanged, T029 mapping |
| Bounded: touch set, non-goals with spec IDs, none excluding in-scope scenarios | ok – non-goals name FR-006, FR-007, US2, US3, US5 sc. 3 and spec Non-Goals; none excludes US1, US4, US5 sc. 1–2 | ok – non-goals name the import path (Mandate A) and spec Non-Goals; none excludes US2, US3, US5 sc. 3 |
| No unresolved Question cards on the spec IDs | ok – no open Question in IMC | ok |
| Known unknowns listed, checks first | ok – 8.1.16 output format, does not decide scope, no live check needed | ok – same |
| Autonomy level and risk class | ok – autonomous within touch set, offline only; medium = Intent's class | ok – same |
| `requires` and touch set; no cycle; sequencing | ok – requires none; touch set covers every file the tasks name (checked file by file); shared hotspots listed; cross-Intent order with IMC-41/IMC-43 set by links | ok – requires IMC-45 ("is blocked by" link); touch set covers every file of T019–T029; hotspots listed |
| Accountable human named | ok – Daniel Decker | ok – Daniel Decker |

Checklist met for both cards. Small card issues (minor, fix with the plan revision):

- **c1** – both cards pin the plan at `bc0ec07c`; plan.md and tasks.md changed afterwards
  (`ae8ff8a2`, mandate keys and sequencing note only). Re-pin to the revised plan commit.
- **c2** – both cards still say "Intent: IMC-34 (Planning)"; drop the state or keep it current.
- **c3** – tasks.md "Dependencies" lists `RestoreBackupTool.java` as a file shared by A and B, but
  no B task names it and IMC-47's touch set does not list it. Remove it from the shared list, or
  add it to IMC-47 if a B task will change it.
- **c4** – the requires line is plain `Requires:`; the board sweep reads a `**Requires:**` line.
  The "is blocked by" link covers IMC-47 today; make the line bold for consistency.
- Any task re-cut from M1 or new log tasks from M2 must stay inside the cards' touch sets or the
  touch sets must be updated with it.

## Outcome

CHANGES_REQUESTED, round 1 of 3 → I16 (Plan review → Planning). The plan run resolves M1–M3 and
updates the mandate cards; minors m1–m11 and c1–c4 are logged and folded in where cheap.
