# Tasks: Imports Verified by Re-export When StartCLI Prints No Protocol

**Input**: Design documents from `specs/028-import-protocol-missing/` (spec approved in review round 2,
plan, research D-1…D-11, data-model, contracts/protocol-missing.md, quickstart)

**Tests**: mandatory (constitution Principle III, TDD): each implementation task starts with its
failing test in the same task, observed red, and every task ends with a green build. No test contacts
INUBIT or a real StartCLI; the CLI is replayed with `ScriptedProcessLauncher`, the application runs
on `ImportHarness` / `DeployHarness`.

**Build**: `mvn -B -q verify` (never two builds in parallel); Python:
`python3 -I -m unittest discover -s tools/tests`. Paths below are relative to
`src/main/java/de/dadecker/inubit/mcp/` (main) and `src/test/java/de/dadecker/inubit/mcp/` (test)
unless they start with `src/`, `docs/`, `specs/`, `CHANGELOG.md`.

**Secrets (Constitution II, SC-004)**: every task that adds a warning, failure text, report line or
log line asserts that the registered test password never appears in clear text in it — named below
as "leak check".

**Identifiers**: fixtures and texts use only the names already in the recorded 8.1 fixtures
(`SPIKE_*`, `jdoe`); no customer or real artifact names (public repository).

**Reviews**: each task goes through the duo implementer → task-reviewer loop
(`/d4ld4r-speckit-duo:implement`); decisions go to `specs/028-import-protocol-missing/reviews/`.

**Mandates** (plan.md "Mandates"): **A** (IMC-45) = T001–T018 (phases 1–4), **B** (IMC-47) =
T019–T029 (phases 5–7), B requires A released. Each mandate is one PR. IMC-15's IMC-41 and IMC-43
wait for these mandates on shared test files (plan.md "Mandates", decision 2026-12-10).

## Format: `[ID] [P?] [Story] Description`

---

## Phase 1: Setup (mandate A)

- [ ] T001 Baseline: the build is green on the mandate branch; note the test count in
  `specs/028-import-protocol-missing/reviews/implementation.md` ("Baseline").
- [ ] T002 [P] Constructed fixtures (research D-9) in `src/test/resources/fixtures/v8_1/cli/`, each
  `.stdout`/`.stderr`/`.exit` plus `<case>.README` starting `CONSTRUCTED – adapter handling of
  unreadable output; no claim about the StartCLI 8.1.16 format`:
  `import_no_protocol` (exit 0, the preamble of `import_modified.stdout` only, no table),
  `import_no_total` (`import_modified` without its `Total:` line), `import_total_differs`
  (`import_modified` with `Total: 7`); stderr as in `import_modified.stderr`. Add three rows marked
  **constructed** to `src/test/resources/fixtures/v8_1/cli/README.md` and register the cases where
  `adapter/cli/ImportFixturesTest.java` enumerates import cases (preamble and stderr checks).

---

## Phase 2: Foundational (mandate A, blocks every story)

- [ ] T003 [P] Domain types `domain/model/ImportOutcome.java` (sealed: `Read`, `ProtocolMissing`) and
  `domain/model/RawOutput.java` per data-model.md `ImportOutcome.Read.protocol`,
  `ImportOutcome.ProtocolMissing.reason`, `ImportOutcome.ProtocolMissing.output`, `RawOutput.stdout`,
  `RawOutput.stderr` (non-blank reason; `RawOutput.toString` gives sizes only). Tests first in
  `domain/model/ImportOutcomeTest.java`.
- [ ] T004 `adapter/cli/CliImportRunner.java`: constructor takes `UnaryOperator<String> mask`;
  `protocol(CliResult)` returns `ImportOutcome.Read` or, when `ImportProtocolParser.parse` throws,
  `ImportOutcome.ProtocolMissing(parser message, RawOutput(mask(stdout), mask(stderr)))` (research
  D-2, D-3). Exit ≠ 0, NOK, `truncated` and timeout stay unchanged. Tests first in
  `adapter/cli/CliImportRunnerTest.java`: replace `anUnreadableProtocolIsAnImportFailure` by one test
  per constructed fixture of T002 (reason text of `ImportProtocolParser` `:48`, `:69`, `:72`), an
  empty-stdout case, a case whose stdout and stderr echo the registered password (masked in
  `RawOutput`), and keep the NOK, timeout and truncated tests unchanged. Update every constructor
  call: `adapter/V81PortSet.java:132` (mask = `SecretTextMasker.mask(node.scrubber().scrub(text))`),
  `adapter/cli/CliRepositoryImportTest.java`, `adapter/cli/SecretInspectionCases.java`,
  `adapter/cli/v81/V81ImportAdapterTest.java`, `application/ImportHarness.java`,
  `application/DeployHarness.java`.
- [ ] T005 Port change (data-model.md `ImportPort.importArchive`): `domain/port/ImportPort.java`
  returns `ImportOutcome` (Javadoc: an unreadable protocol is no longer `IMPORT_FAILED`);
  `adapter/cli/v81/V81ImportAdapter.java`, `adapter/StaleReportingPorts.java` (no stale mark on
  `ProtocolMissing`, research D-8), `adapter/RefusingPorts.java`. **Mechanical** adaptation of the
  callers, behaviour unchanged: `application/ImportService.java` (`send`, `rollbackArtifacts`) and
  `application/NodeDeployer.java` (`send`, `reimport`) treat `ProtocolMissing` exactly as the
  `IMPORT_FAILED` it replaces, with the same message text as today
  (`<parser message> (import on <node>)`). The full suite stays green except the stale-mark tests
  handled in T006.
- [ ] T006 Feature 017 stale-mark trigger (research D-8): `testing/UnreadableProtocolImports.java`
  throws `UNEXPECTED_RESPONSE` on an explicit trigger of its own instead of "The import protocol has
  no Total line"; `application/OwnStaleMarkTest.java` (`withoutTotal`, `importAppliedWithoutTotal`
  and the import and deploy tests that use them) uses that trigger; its stale-mark assertions stay
  unchanged, only the trigger and the expected failure message change. Record the changed test
  names in `reviews/implementation.md` (SC-005 evidence).
- [ ] T007 [P] `application/RawOutputReport.java` per data-model.md `RawOutputReport.write`,
  `RawOutputReport.format` and contracts/protocol-missing.md §3 (research D-4). Tests first in
  `application/RawOutputReportTest.java`: header and section order; `(empty)`; stdout alone above
  64 KiB with short stderr (stdout gets the unused share); both above 32 KiB (two markers, ≤ 65 536
  bytes of output); a multi-byte character on the cut; marker gives original and kept size; write
  into a read-only folder returns `NotKept` and does not throw (FR-010).
- [ ] T008 [P] `application/MissingProtocol.java` per data-model.md `MissingProtocol.call`,
  `MissingProtocol.reason`, `MissingProtocol.file` and `Judgement`: `warning(Judgement)` renders the
  texts of contracts/protocol-missing.md §1, with the FR-010 form when `file` is `NotKept`. Tests
  first in `application/MissingProtocolTest.java` (one per row of §1).
- [ ] T009 `RawOutputReport` into `ImportService.Dependencies` and `NodeDeployer.Dependencies`
  (data-model.md "ImportService", "NodeDeployer"): `application/ImportService.java`,
  `application/NodeDeployer.java`, `Wiring.java` (`:713-718`, `:734-744`), both harnesses; the
  secondary constructors build it from `root`. Build green.

**Checkpoint**: the port returns `ImportOutcome`; behaviour of every tool is still today's.

---

## Phase 3: User Story 1 + User Story 5 (import paths) — a landed import is reported as success (P1, mandate A)

**Goal**: `import_artifacts`, `set_active` and `restore_backup` of an import backup judge a missing
protocol by the verify re-export (FR-003–FR-005).

**Independent test**: quickstart V-3 … V-6.

- [ ] T010 [US1] Tests first in new `application/ImportProtocolMissingTest.java`, then
  `ImportService.send` (`:1347-1431`, research D-5 steps 1, 2, 4): on `ProtocolMissing` write
  `cli-output-<auditId>-import.txt` with `RawOutputReport`, skip `protocolMismatch`, run the verify
  re-export; equal → `success` with the FR-004 warning (contracts §1, `Judgement.VERIFIED`), no
  rollback. Each constructed fixture of T002 once (US1 sc. 1–2). Assert result warning, `reports`
  unchanged, the file content, and the audit record (success, `details` key
  `protocolWarning.1` per data-model.md `AuditRecord.details`, written in `appendFinal`). Leak check.
- [ ] T011 [US1] Tests first, then `ImportService.send` research D-5 steps 3, 5, 6: re-export differs
  → `verify-<auditId>.diff` written and listed, `IMPORT_FAILED` at `import` with the contracts §2
  message, warning with "was not verified", rollback runs; re-export fails → `IMPORT_FAILED` at
  `import` with the §2 message, rollback runs (US1 sc. 3–4, SC-002). The timeout path keeps writing
  no verify report (assert the existing `ImportRollbackTest.aTimeoutIsDecidedByTheReExport`
  unchanged). Audit record FAILED with `protocolWarning.1`.
- [ ] T012 [US1] Rollback re-import without protocol (m3, research D-5 last paragraph): tests first
  (an import that fails at `protocol` or with a differing re-export, whose rollback re-import replays
  `import_no_protocol`), then `ImportService.rollbackArtifacts` keeps the outcome, writes
  `cli-output-<auditId>-rollback.txt`, and the private `Rollback` result carries the
  `MissingProtocol` (data-model.md "ImportService"); `failed(...)` adds its warning
  (contracts §1 rollback row). Rollback state still decided by re-export.
- [ ] T013 [P] [US5] `set_active` and `restore_backup` of an import backup (US5 sc. 1–2): tests in
  `application/SetActiveTest.java` and `application/RestoreServiceTest.java` for equal, differing and
  failed re-export after `import_no_protocol`; no production change expected (shared `execute` →
  `send`); if one is needed, name it in the task review.
- [ ] T014 [US1] FR-010: tests first (reports folder not writable), then the import path uses
  `RawOutputReport.Written.NotKept`: result unchanged apart from the warning's FR-010 form, one WARN
  log line with the reason (contracts §4).

**Checkpoint**: SC-001 and SC-002 hold for the three import-path tools.

---

## Phase 4: User Story 4 — raw output available for diagnosis; import-path docs (P3, mandate A)

**Goal**: the raw output is kept, scrubbed and bounded, named but never inlined (FR-009, FR-011 for
three tools).

**Independent test**: quickstart V-2, V-12, V-13.

- [ ] T015 [P] [US4] `security/ImportSecretLeakTest.java`: a missing-protocol import whose stdout and
  stderr echo the registered password and exceed 64 KiB: no clear-text password in the result, the
  log, `.reports/cli-output-*` and `.reports/verify-*`; the file holds markers (US4 sc. 2–3,
  SC-004).
- [ ] T016 [P] [US4] Log assertion (US4 sc. 4, contracts §4) in `application/ImportProtocolMissingTest.java`:
  exactly one WARN line per missing protocol with node, reason and file path; no line contains
  stdout or stderr content.
- [ ] T017 [US4] Descriptions and docs (research D-10, contracts §6): sentence appended to
  `DESCRIPTION` in `mcp/tools/ImportArtifactsTool.java`, `mcp/tools/SetActiveTool.java`,
  `mcp/tools/RestoreBackupTool.java` (covers both backup kinds); `docs/tools.md` mirrors them
  verbatim and its development intro (step 9 `:4033`, failure model `:4047-4068`) and the
  `import_artifacts`, `set_active`, `restore_backup` sections say how a missing protocol is judged;
  `domain/model/ErrorCode.java` Javadoc of `IMPORT_FAILED`; `CHANGELOG.md` `[Unreleased]` Fixed
  entry for the import path. Tests first: pinned description tests in
  `mcp/tools/{ImportArtifactsToolTest,SetActiveToolTest,RestoreBackupToolTest}.java`,
  `mcp/tools/DevelopmentToolsReferenceTest.java` green.
- [ ] T018 Mandate A gate: `mvn -B clean verify` and the Python tests green; test count ≥ baseline
  of T001 plus the new tests; quickstart V-1 … V-6, V-12 (import part), V-13 (three tools), V-14
  run and recorded in `reviews/implementation.md`.

**Checkpoint (end of mandate A)**: the reported defect (IMC-34) is fixed for `import_artifacts`,
`set_active` and `restore_backup` of import backups.

---

## Phase 5: User Story 2 — a landed deployment is not rolled back (P2, mandate B)

**Goal**: `deploy_release` continues after a step without protocol and decides by its verify
re-export; every result carries the per-step warnings (FR-006).

**Independent test**: quickstart V-7 … V-9.

- [ ] T019 [US2] Tests first in new `application/DeployProtocolMissingTest.java` (two import steps,
  the first replays `import_no_protocol`), then `NodeDeployer.send` (`:382-417`) and `deploy`
  (`:170-290`) per research D-6: raw-output file `<group>-<node>-step<k>`, no protocol check for that
  step, next step sent, verify re-export as usual; equal → success with one `Judgement.VERIFIED`
  warning naming the step (US2 sc. 1–2). Readable protocols of other steps are still checked
  (assert with `import_protocol_mismatch` in step 2 → `IMPORT_FAILED` at `protocol`, US2 sc. 4).
  Revert the mechanical T005 behaviour in `send`. Leak check.
- [ ] T020 [US2] Tests first, then every failure return of `deploy` carries the warnings with their
  judgement (m1, contracts §1): `VERIFY_MISMATCH` with differences → `DIFFERS`; re-export failed
  (`:241-246`) → `REEXPORT_FAILED`; a later step fails (NOK, timeout, protocol mismatch) →
  `NOT_JUDGED`. Failure code and step unchanged (`VERIFY_MISMATCH` at `verify`, `IMPORT_FAILED` at
  `import`/`protocol`); rollback as today (US2 sc. 3, edge cases "several steps", "a later step
  fails").
- [ ] T021 [P] [US2] `application/BackupStore.java` `Manifest.warnings` per data-model.md
  `BackupStore.Manifest.warnings` (research D-7): new last component, a secondary constructor with
  the old components (empty warnings) so existing construction sites stay unchanged, JSON key
  written only when not empty, absent key reads empty. Tests first in
  `application/BackupStoreTest.java` (round trip, old manifest without the key).
- [ ] T022 [US2] Tests first, then `NodeDeployer.updateManifest` writes the warnings of T019/T020 to
  the deployment manifest, and `NodeDeployer.audit` writes `protocolWarning.<n>` into `details`
  (data-model.md `AuditRecord.details`) for success and failure; `application/DeployService.java`
  passes them through unchanged into `DeploymentResult.warnings` (assert in
  `application/DeployProtocolMissingTest.java`).

**Checkpoint**: SC-001 and SC-002 hold for `deploy_release`.

---

## Phase 6: User Story 3 + User Story 5 (deployment backup) — rollback and restore are not cut short (P2, mandate B)

**Goal**: a re-import without protocol no longer stops a deployment rollback or the restore of a
deployment backup (FR-007, SC-003).

**Independent test**: quickstart V-10, V-11.

- [ ] T023 [US3] Tests first in `application/DeployProtocolMissingTest.java` (a deployment that fails
  verification; its rollback has a module re-import replaying `import_no_protocol` and a workflow
  re-import), then `NodeDeployer.reimport` (`:619-684`, research D-6): a `ProtocolMissing` writes
  `<group>-<node>-rollback<k>`, adds the report line `re-imported without protocol: <label>, raw
  output: <file>`, continues; `Reimported.missingProtocol` (data-model.md "NodeDeployer"); state
  `ROLLED_BACK` or `ROLLBACK_FAILED` by the existing comparison; the warning (contracts §1
  rollback/restore row) in the result. A real failure (NOK) still returns `ROLLBACK_FAILED` at once
  (assert the existing `DeployFailureTest` failing-rollback case unchanged). Revert the mechanical
  T005 behaviour in `reimport`.
- [ ] T024 [US5] Tests first in `application/RestoreDeploymentTest.java` (US5 sc. 3: two re-imports,
  the first without protocol), then `NodeDeployer.restore` (`:873-929`) and
  `ImportService.restoreDeployment` (`:874-951`): both re-imports sent, files `<group>-<node>-restore<k>`,
  executed or incomplete by re-export as today, warnings in `Restored.warnings` and the result.
- [ ] T025 [US5] Tests first, then the restore of a deployment backup writes the warnings to its
  manifest (`Manifest.warnings`, m4) and `protocolWarning.<n>` into the final audit record of
  `restoreDeployment` (research D-7).

**Checkpoint**: SC-003 holds.

---

## Phase 7: Polish & cross-cutting (mandate B)

- [ ] T026 [P] `security/DeploySecretLeakTest.java`: a deployment step and a rollback re-import
  without protocol whose output echoes the registered password: no clear-text password in result,
  log, `.reports/cli-output-*`, the deploy reports and the manifest (SC-004).
- [ ] T027 Descriptions and docs for the deployment path (research D-10, contracts §6): sentence in
  `mcp/tools/DeployReleaseTool.java` `DESCRIPTION`; `docs/tools.md` `deploy_release` section (steps
  3–5, `:4607-4617`) and the deployment-backup part of `restore_backup`; `CHANGELOG.md` entry
  extended to `deploy_release` and deployment backups. Tests first:
  `mcp/tools/DeployReleaseToolTest.java`, `mcp/tools/DevelopmentToolsReferenceTest.java`.
- [ ] T028 [P] FR-010 for the deployment path: tests first (reports folder not writable during a
  deployment and its rollback), then the warnings use the FR-010 form, the deployment result is
  unchanged otherwise, one WARN log line.
- [ ] T029 Mandate B gate: `mvn -B clean verify` and the Python tests green; quickstart V-7 … V-14
  run and recorded in `reviews/implementation.md`; spec FR-001 … FR-012 and SC-001 … SC-005 each
  mapped to their tests in the same file.

---

## Dependencies & execution order

- **Phase 1 → Phase 2 → Phase 3 → Phase 4** (mandate A). T002 ∥ T001. In phase 2: T003 first; T004
  needs T003 (and T002); T005 needs T004; T006 needs T005; T007 and T008 need only T003 and run in
  parallel with T004–T006; T009 needs T005 and T007.
- Phase 3: T010 → T011 → T012 → T014 (same method `send`); T013 after T011, parallel to T012/T014.
- Phase 4: T015, T016 after T014, in parallel; T017 after T011; T018 last.
- **Mandate B requires mandate A released** (port type, `RawOutputReport`, `MissingProtocol`,
  shared files `ImportService.java`, `NodeDeployer.java`, `RestoreBackupTool.java`,
  `docs/tools.md`, `CHANGELOG.md`).
- Phase 5: T021 ∥ T019; T019 → T020 → T022 (T022 also needs T021).
- Phase 6: T023 → T024 → T025 (T025 also needs T021).
- Phase 7: T026, T028 after T023; T027 after T022; T029 last.

## Parallel opportunities

```text
Mandate A:  T001 ∥ T002;  T007 ∥ T008 ∥ (T004 → T005 → T006);  T015 ∥ T016;  T013 ∥ T012
Mandate B:  T019 ∥ T021;  T026 ∥ T028
```

## Implementation strategy

1. **MVP = mandate A** (phases 1–4): fixes the reported defect for `import_artifacts` and the two
   tools that share its path; deploys still behave as today, verified by their unchanged tests.
2. **Mandate B** (phases 5–7): the deployment path, its rollback and the deployment-backup restore.
3. Each mandate is one PR; each task is one commit after its review.
