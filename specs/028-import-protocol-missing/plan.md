# Implementation Plan: Imports Verified by Re-export When StartCLI Prints No Protocol

**Branch**: `028-import-protocol-missing-plan` | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/028-import-protocol-missing/spec.md` (approved in spec
review round 2, merged at 294e30d7). Intent IMC-34, risk class medium.

## Summary

No new tool, parameter, output field or error code. A missing StartCLI import protocol becomes its
own outcome and is judged by the verify re-export in every write path that imports.

- **Outcome** (research D-1, D-2): `ImportPort.importArchive` returns a sealed `ImportOutcome`:
  `Read(protocol)` or `ProtocolMissing(reason, raw output)`. Failed imports and timeouts stay
  exceptions, unchanged.
- **Secrets and size** (D-3, D-4): the adapter masks stdout and stderr; a new `RawOutputReport`
  writes `.reports/cli-output-<auditId>-<call>.txt` (stdout then stderr, 64 KiB with a marker per cut
  section) and never throws.
- **Import path** (D-5): `ImportService.send` runs the verify re-export after a missing protocol:
  equal → success with warning; differs → `IMPORT_FAILED` at `import` with a verify report; failed →
  `IMPORT_FAILED` at `import`; rollback as today. `set_active` and `restore_backup` of an import
  backup follow through the shared `execute`/`send`. The rollback re-import names its file (m3).
- **Deployment path** (D-6): `NodeDeployer` skips the protocol check of a step without protocol,
  continues, and attaches one warning per such step with its judgement (m1) to every result; its
  rollback and the restore of a deployment backup no longer stop at a re-import without protocol.
- **Audit and manifest** (D-7): `AuditRecord.details` `protocolWarning.<n>`; `BackupStore.Manifest`
  gains `warnings` for deployments and deployment-backup restores (m4).
- **Tests** (D-8, D-9): three constructed fixtures for adapter unit tests (m5); the feature 017
  stale-mark tests get a trigger of their own.
- **Docs** (D-10): one sentence in four tool descriptions, mirrored in `docs/tools.md`; CHANGELOG.

## Technical Context

**Language/Version**: Java 21 (unchanged).

**Primary Dependencies**: unchanged (MCP Java SDK, Jackson, logback). No new dependency.

**Storage**: files in the workspace `.reports/` folder (existing place for reports); backup manifest
JSON gains an optional `warnings` array.

**Testing**:
- JUnit 5, AssertJ; `ScriptedProcessLauncher` for the adapter (`CliImportRunnerTest`);
  `ImportHarness` and `DeployHarness` with `FakeInubit`/`FakeServer` for the application;
- constructed fixtures `import_no_protocol`, `import_no_total`, `import_total_differs` (D-9), marked
  as adapter unit-test fixtures, not version contract tests;
- secret-leak tests in `security/` (`ImportSecretLeakTest`, `DeploySecretLeakTest`): result, log,
  every `.reports/` file;
- `DevelopmentToolsReferenceTest` pins descriptions against `docs/tools.md`;
  `PackageBoundaryTest` keeps `infra` out of `application`; `NoCustomerIdentifiersTest` over fixtures.

**Target Platform**: macOS, Linux, Windows (CLI adapter).

**Project Type**: single Maven module, shaded JAR.

**Performance Goals**: none new; one extra file write per import call without protocol.

**Constraints**:
- no unmasked StartCLI output outside the adapter (Principle II);
- a readable protocol, failed imports, timeouts, truncated output, preview, confirmation, version
  check and rollback rules behave as before (FR-008, SC-005);
- each tool keeps its failure code for "no protocol, re-export differs" (`IMPORT_FAILED` at `import`
  vs `VERIFY_MISMATCH` at `verify`; spec User Story 2) – not harmonised;
- no customer or artifact names in code, fixtures, docs or commits (public repository).

**Scale/Scope**:
- 0 new tools; 4 tool descriptions changed (`import_artifacts`, `set_active`, `restore_backup`,
  `deploy_release`).
- New types: `ImportOutcome` (with `Read`, `ProtocolMissing`), `RawOutput` (domain);
  `RawOutputReport`, `MissingProtocol` (application).
- Changed: `ImportPort`, `CliImportRunner`, `CliOutputClassifier` (masking package-private),
  `V81ImportAdapter`, `StaleReportingPorts`, `RefusingPorts`, `ImportService`, `NodeDeployer`,
  `DeployService` (pass-through), `BackupStore`, `Wiring`, `ErrorCode` and `AuditRecord` (Javadoc),
  the four tool classes, `docs/tools.md`, fixture `README.md`, `CHANGELOG.md`.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Pre-research | Post-design |
|---|---|---|
| I. Safe by Default | ✅ no new write capability; only the judgement of a sent import changes | ✅ <ul><li>Write gating, production refusal, confirmation flow, preview, version check unchanged (FR-008).</li><li>A success needs an equal re-export – the existing safety net; a differing or failing re-export still fails and rolls back (SC-002).</li><li>Accepted gap (spec Assumptions): without a protocol the server cannot see extra rows or rows without action; the archive holds only sent artifacts.</li></ul> |
| II. Secrets Stay Out | ⚠️ raw StartCLI output is new data that leaves the adapter | ✅ <ul><li>Masked in the adapter with `SecretScrubber` + `SecretTextMasker` before it crosses the port (D-3); masked before cut.</li><li>Accepted residual risk (D-3): unregistered secret values of the archive, if StartCLI echoes them, are masked only heuristically in the local, gitignored report file.</li><li>Result and log name only the file (FR-009).</li><li>Dedicated leak tests for result, log and every report file (V-12).</li></ul> |
| III. Test-First | ⚠️ the 8.1.16 format is unknown, no recording | ✅ <ul><li>Every task test-first.</li><li>The three fixtures are constructed and marked; they drive adapter unit tests of unreadable-output handling and make no claim about 8.1.16 (D-9, m5). The recorded 8.1 fixtures stay the contract tests for the readable protocol.</li><li>No version is declared supported or unverified by this feature, so no recording or live check is required.</li></ul> |
| IV. Use-Case-Oriented Tools | ✅ no new tool | ✅ Descriptions of four tools say how a missing protocol is judged (FR-011, D-10). |
| V. Adapter Isolation & Version Compatibility | ✅ | ✅ <ul><li>Classification stays in the CLI adapter; tool logic sees only the domain `ImportOutcome`.</li><li>Argument arrays, timeouts, exit-code evaluation and the tested parser unchanged.</li><li>No version branching in application code.</li></ul> |
| VI. Bounded, Structured Output | ⚠️ raw output can be 2 MiB | ✅ File, not result; 64 KiB with explicit markers; results keep their shape (`warnings`, `reports`). |
| VII. Observability & Auditability | ✅ | ✅ <ul><li>Audit record records the real outcome and carries the warnings (`details`, D-7).</li><li>Deployment and deployment-restore manifests carry them (m4).</li><li>One WARN log line per missing protocol, with path, never content, written in one place (`MissingProtocol.keep`) for every path.</li></ul> |
| Tech constraints | ✅ | ✅ No new dependency; English artifacts. |

No violation; Complexity Tracking stays empty.

## Project Structure

### Documentation (this feature)

```text
specs/028-import-protocol-missing/
├── spec.md
├── plan.md                         # this file
├── research.md                     # D-1 … D-11
├── data-model.md                   # domain and application types, state rules
├── quickstart.md                   # validation scenarios V-1 … V-14
├── contracts/
│   └── protocol-missing.md         # warnings, failure texts, file layout, audit, descriptions
├── checklists/requirements.md
├── reviews/                        # spec-r1, spec-r2; plan-r<n> from the plan review
└── tasks.md                        # /speckit-tasks
```

### Source Code (repository root)

```text
src/main/java/de/dadecker/inubit/mcp/
├── domain/model/
│   ├── ImportOutcome.java                 # new: Read | ProtocolMissing
│   ├── RawOutput.java                     # new
│   └── ErrorCode.java                     # Javadoc of IMPORT_FAILED
├── domain/port/ImportPort.java            # returns ImportOutcome
├── adapter/
│   ├── cli/CliImportRunner.java           # masks via its classifier, ProtocolMissing instead of IMPORT_FAILED
│   ├── cli/CliOutputClassifier.java       # masking package-private
│   ├── cli/v81/V81ImportAdapter.java
│   ├── StaleReportingPorts.java, RefusingPorts.java
├── application/
│   ├── RawOutputReport.java               # new
│   ├── MissingProtocol.java               # new
│   ├── ImportService.java                 # send, rollbackArtifacts, restoreDeployment, audit details
│   ├── NodeDeployer.java                  # send, deploy, reimport, restore, manifest, audit
│   ├── DeployService.java                 # passes warnings through
│   └── BackupStore.java                   # Manifest.warnings
├── mcp/tools/
│   ├── ImportArtifactsTool.java, SetActiveTool.java, RestoreBackupTool.java, DeployReleaseTool.java
└── Wiring.java                            # RawOutputReport into both Dependencies
src/test/java/de/dadecker/inubit/mcp/
├── adapter/cli/CliImportRunnerTest.java, ImportFixturesTest.java, SecretInspectionCases.java, v81/V81ImportAdapterTest.java
├── adapter/StaleReportingPortsTest.java
├── application/RawOutputReportTest.java, ImportProtocolMissingTest.java, DeployProtocolMissingTest.java  # new
├── application/RestoreDeploymentTest.java, OwnStaleMarkTest.java, BackupStoreTest.java, DeployFailureTest.java
├── domain/model/ImportOutcomeTest.java
├── testing/UnreadableProtocolImports.java
├── application/ImportHarness.java, DeployHarness.java, MissingProtocolTest.java, SetActiveTest.java, RestoreServiceTest.java
├── security/ImportSecretLeakTest.java, DeploySecretLeakTest.java
└── mcp/tools/*ToolTest.java, DevelopmentToolsReferenceTest.java
src/test/resources/fixtures/v8_1/cli/
├── import_no_protocol.*, import_no_total.*, import_total_differs.*   # new, constructed (+ <case>-constructed.README)
└── README.md
docs/tools.md, CHANGELOG.md
```

**Structure Decision**: single project, as all earlier features. The outcome type sits next to
`ImportProtocol` in `domain/model`; the report writer in `application` because the application owns
`.reports/` and the audit id.

## Implementation order

1. **Foundation** (mandate A), each step ending with a green build (plan review r1, M1):
   `ImportOutcome`, `RawOutput`; the port type change through every implementation, caller and
   test call site with no behaviour change (`ImportService` and `NodeDeployer` turn a
   `ProtocolMissing` into the `IMPORT_FAILED` it replaces); `UnreadableProtocolImports` and
   `OwnStaleMarkTest` on their own trigger (D-8); then `CliImportRunner` classifies an unreadable
   protocol as `ProtocolMissing` with masked output; `RawOutputReport`; `MissingProtocol` with
   `keep` (file and WARN log line, contracts §4).
2. **US1 + US5 sc. 1–2 + US4** (mandate A, P1): `ImportService.send` verify gate, success with
   warning, failure texts and verify report, rollback re-import (m3), audit details; `set_active`
   and import-backup `restore_backup` tests; leak tests.
3. **US1 docs** (mandate A): descriptions of `import_artifacts`, `set_active`, `restore_backup`,
   `docs/tools.md`, CHANGELOG.
4. **US2** (mandate B, P2): `NodeDeployer.send`/`deploy` warnings with judgement, audit details,
   `Manifest.warnings`.
5. **US3 + US5 sc. 3** (mandate B, P2): `reimport` continues; `restore`/`restoreDeployment` warnings,
   manifest and audit.
6. **US2 docs** (mandate B): `deploy_release` description, `docs/tools.md` deploy and restore
   sections, CHANGELOG; leak test for deployments.

## Mandates

Cut as task ranges of tasks.md (research D-11). Both: risk class **medium** (the Intent's class;
P2-22: changes how write tools decide success, the re-export stays the safety net; reversible by
redeploy), autonomy **autonomous within the touch set, offline tests only, no INUBIT or StartCLI
contact**; accountable human Daniel Decker (Product Engineer).

| Mandate | Tasks | Stories / FR | Requires |
|---|---|---|---|
| **A – adapter outcome and import path** (IMC-45) | T001–T018 (phases 1–4) | US1, US4, US5 sc. 1–2; FR-001–FR-005, FR-008–FR-012 for the import path | – |
| **B – deployment path** (IMC-47) | T019–T029 (phases 5–7) | US2, US3, US5 sc. 3; FR-006–FR-012 for the deployment path | A (IMC-45) released |

Touch sets (P2-18; paths and globs covering every file the tasks name; `M` =
`src/main/java/de/dadecker/inubit/mcp`, `T` = `src/test/java/de/dadecker/inubit/mcp`):

```yaml
A:
  modules:
    - M/domain/model/ImportOutcome.java
    - M/domain/model/RawOutput.java
    - M/domain/model/ErrorCode.java
    - M/domain/model/AuditRecord.java         # Javadoc of details only (m10)
    - M/domain/port/ImportPort.java
    - M/adapter/cli/CliImportRunner.java
    - M/adapter/cli/CliOutputClassifier.java  # masking package-private (m4)
    - M/adapter/cli/v81/V81ImportAdapter.java
    - M/adapter/StaleReportingPorts.java
    - M/adapter/RefusingPorts.java
    - M/application/RawOutputReport.java
    - M/application/MissingProtocol.java
    - M/application/ImportService.java
    - M/application/NodeDeployer.java        # mechanical port adaptation only (T004, T009)
    - M/mcp/tools/ImportArtifactsTool.java
    - M/mcp/tools/SetActiveTool.java
    - M/mcp/tools/RestoreBackupTool.java
    - M/Wiring.java
    - T/domain/model/ImportOutcomeTest.java
    - T/adapter/cli/**                      # CliImportRunnerTest, ImportFixturesTest, SecretInspectionCases, v81/V81ImportAdapterTest
    - T/adapter/StaleReportingPortsTest.java
    - T/application/{ImportProtocolMissingTest,RawOutputReportTest,MissingProtocolTest,SetActiveTest,RestoreServiceTest,OwnStaleMarkTest,ImportHarness,DeployHarness}.java
    - T/testing/UnreadableProtocolImports.java
    - T/security/ImportSecretLeakTest.java
    - T/mcp/tools/{ImportArtifactsToolTest,SetActiveToolTest,RestoreBackupToolTest,DevelopmentToolsReferenceTest}.java
  contracts: [M/domain/port/ImportPort.java, docs/tools.md]
  data: [src/test/resources/fixtures/v8_1/cli/import_no_protocol*, src/test/resources/fixtures/v8_1/cli/import_no_total*, src/test/resources/fixtures/v8_1/cli/import_total_differs*, src/test/resources/fixtures/v8_1/cli/README.md]
  other: [CHANGELOG.md, specs/028-import-protocol-missing/reviews/implementation.md]
  environments: []
B:
  modules:
    - M/application/NodeDeployer.java
    - M/application/ImportService.java      # restoreDeployment only
    - M/application/BackupStore.java
    - M/application/MissingProtocol.java
    - M/application/DeployService.java
    - M/mcp/tools/DeployReleaseTool.java
    - T/application/{DeployProtocolMissingTest,RestoreDeploymentTest,BackupStoreTest,DeployFailureTest,DeployHarness}.java
    - T/security/DeploySecretLeakTest.java
    - T/mcp/tools/{DeployReleaseToolTest,DevelopmentToolsReferenceTest}.java
  contracts: [docs/tools.md]
  data: [M/application/BackupStore.java]       # manifest JSON gains warnings
  other: [CHANGELOG.md, specs/028-import-protocol-missing/reviews/implementation.md]
  environments: []
```

Shared hotspots, listed one by one: `M/application/ImportService.java`,
`M/application/NodeDeployer.java`, `M/application/MissingProtocol.java`,
`T/application/DeployHarness.java`, `T/mcp/tools/DevelopmentToolsReferenceTest.java`,
`docs/tools.md`, `CHANGELOG.md`, `specs/028-import-protocol-missing/reviews/implementation.md` – all
sequenced by B requires A; no parallel mandate on the same file, no cycle.

Across Intents (DAG over all ready and drafted mandates): the Draft mandates of IMC-15 (feature 027)
change files of this touch set – IMC-43 the `ImportHarness` constructor (`T/application/ImportHarness.java`),
IMC-41 `T/security/ImportSecretLeakTest.java` and `T/security/DeploySecretLeakTest.java`. Decision
in session (Daniel, 2026-12-10, comment on IMC-34): IMC-34 first – IMC-41 is blocked by IMC-45 and
IMC-47, IMC-43 by IMC-45; IMC-15 rebases its test changes afterwards. Known unknowns: the
StartCLI 8.1.16 output format – it does not decide scope (the feature handles any unreadable output;
parsing is a non-goal), so no live check comes first.

## Complexity Tracking

No constitution violations; nothing to justify.
