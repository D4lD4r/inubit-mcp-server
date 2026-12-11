# Research: Imports Verified by Re-export When StartCLI Prints No Protocol

**Feature**: 028-import-protocol-missing | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

Code references are to `main` at 294e30d7 (`M/` = `src/main/java/de/dadecker/inubit/mcp`,
`T/` = `src/test/java/de/dadecker/inubit/mcp`). The spec has no `[NEEDS CLARIFICATION]`; the
decisions below settle the technical detail the spec leaves to the plan, including the six minor
findings of `reviews/spec-r2.md` (m1–m6 below) and the reviewer's note on the verify report.

## D-1 Import outcome as a returned value, failures stay exceptions

**Decision**: `ImportPort.importArchive` returns a new sealed `ImportOutcome` (domain model) instead
of `ImportProtocol`:

- `ImportOutcome.Read(ImportProtocol protocol)` – a readable protocol, as today;
- `ImportOutcome.ProtocolMissing(String reason, RawOutput output)` – exit code 0, no NOK message,
  not truncated, and the parser failed (no table, no `Total`, `Total` ≠ rows); `reason` is the
  parser's message, `output` the scrubbed stdout and stderr (D-3).

A failed import (exit ≠ 0, NOK, truncated) stays `ToolErrorException(IMPORT_FAILED)`, a timeout
stays `ToolErrorException(TIMEOUT)` thrown by `CliRunner`. The Key Entity "Import outcome" of the
spec (protocol read, missing protocol, timeout, failed import; m6) maps to: `Read`,
`ProtocolMissing`, `TIMEOUT` exception, `IMPORT_FAILED` exception.

**Rationale**: FR-002 asks for an outcome distinct from `IMPORT_FAILED` and timeout. A returned value
forces every caller (`ImportService.send`, `ImportService.rollbackArtifacts`, `NodeDeployer.send`,
`NodeDeployer.reimport`) to handle it at compile time; none can mistake it for a failure. Keeping
failures and timeouts as exceptions leaves their paths byte-for-byte unchanged (FR-008, SC-005).

**FR-002** asks for an outcome that carries "the reason the parser gave and the reference to the kept
raw output". The adapter cannot write the file (the report folder and the audit id belong to the
application, D-4), so `ProtocolMissing` carries the reason and the masked output itself; the
application keeps it at once (`MissingProtocol.keep`) and from then on carries the reference
(`MissingProtocol.file`). Every caller of the port sees the outcome only through `keep`, so the
outcome that reaches the result, the audit record and the log is reason plus reference, as FR-002
asks (plan review r1, m11).

**Alternatives considered**: a new `ErrorCode.PROTOCOL_MISSING` exception – every existing
`catch (ToolErrorException)` would swallow it as a failure, which is exactly today's defect, and the
compiler would not point at the call sites; a nullable protocol – loses the reason and the raw output.

## D-2 Where the missing protocol is detected

**Decision**: `CliImportRunner.protocol(CliResult)` (`M/adapter/cli/CliImportRunner.java:249-260`)
keeps its first check (exit ≠ 0, NOK, `truncated` → `IMPORT_FAILED`). The `catch` around
`ImportProtocolParser.parse` no longer maps to `IMPORT_FAILED`; it returns
`ProtocolMissing(e.error().message(), raw)`. `ImportProtocolParser` is unchanged: its three
`UNEXPECTED_RESPONSE` messages (`:48`, `:69`, `:72`) are the reasons. Empty stdout reaches the parser
and gives "StartCLI printed no import protocol"; the raw-output file says that the output was empty
(D-4).

**Rationale**: FR-001 covers exactly the cases in which the parser fails today; the runner's first
check already is the "failed import" definition. "Truncated" stays `CliResult.truncated()` (the
runner's 1 MiB per-stream bound, `ProcessRun.MAX_OUTPUT_BYTES`), independent of the 64 KiB file limit.

## D-3 Scrubbing in the adapter, cutting in the application

**Decision**: `CliImportRunner` masks with the `CliOutputClassifier` it already holds, which carries
the node's `SecretScrubber` (`M/adapter/V81PortSet.java:132`, `classifier(node)`): its private
`masked` (`SecretTextMasker.mask(scrubber.scrub(text))`, `CliOutputClassifier.java:455-457`) becomes
a package-private `mask(String)`. No constructor argument and no construction site changes (plan
review r1, m4). `ProtocolMissing.output` is a domain record
`RawOutput(String stdout, String stderr)` holding the **masked, uncut** streams (each ≤ 1 MiB by the
runner bound). The application cuts them when it writes the file (D-4).

**Rationale**: Principle II – unscrubbed CLI output must not leave the adapter; the import call runs
through `runUnguarded` (`CliRunner.java:310-322`), which does not scrub. Masking before cutting means
a secret on the cut boundary cannot survive half-masked. The application may not import `infra`
(`T/architecture/PackageBoundaryTest.java:46-58`), so the scrubber cannot be called there.
"Registered secrets" are what `SecretScrubber` holds: the node credentials (no import code registers
archive values).

**Residual risk (accepted)**: masking covers registered secrets and secret-looking text. The archive
carries the node's current secret values, which are not registered; if StartCLI echoes archive
content, such a value reaches the gitignored `.reports/` file masked only by the `SecretTextMasker`
heuristic. The spec asks for registered secrets (FR-009, SC-004); the file stays local, in the
workspace, and is never inlined into a result or log (m5).

**Alternatives considered**: a new `UnaryOperator<String> mask` constructor argument wired in
`V81PortSet` – the same masking, but seven construction sites change for nothing; scrub in the
application through an injected `UnaryOperator<String>`
(the `QueueEntryService` pattern) – the raw text would cross the port unscrubbed; cut in the adapter
– the file layout (two sections, markers) is a report concern and belongs next to the writer.

## D-4 Raw-output file: layout, limit and name (m2)

**Decision**: a new application class `RawOutputReport` formats and writes the file; both
`ImportService` and `NodeDeployer` use it.

- Content: a header line (`StartCLI printed no readable import protocol: <reason>`), then
  `--- stdout ---` and the stdout section, then `--- stderr ---` and the stderr section. An empty
  stream is written as `(empty)`.
- Limit: 64 KiB (65 536 bytes, UTF-8) for both sections together. Each stream gets half (32 KiB);
  the share one stream does not use goes to the other. A cut section ends with its own marker line
  `[truncated: <original> bytes, <kept> bytes kept]` on a new line; cuts fall on a UTF-8 character
  boundary. The file holds at most 64 KiB of output plus the header, the two labels and at most two
  markers.
- Name: `.reports/cli-output-<auditId>-<call>.txt`, where `<call>` names the import call within the
  tool call: `import` and `rollback` for `ImportService` (one call each); for `NodeDeployer`
  `<group>-<node>-step<k>`, `<group>-<node>-rollback<k>`, `<group>-<node>-restore<k>` (k = 1-based
  position of the call in its sequence), with `<group>` and `<node>` sanitised as the existing
  deploy reports do. Every import call of one tool call gets its own file (FR-009).
- Write failure: `RawOutputReport.write` never throws; it returns either the relative path or the
  reason it could not write. The caller puts "the raw StartCLI output could not be kept (<reason>)"
  into the warning, failure or report and logs one WARN line (FR-010). The existing `report(...)`
  helpers that throw stay unchanged.
- Log: one WARN line per missing protocol: `StartCLI printed no readable import protocol on {} ({});
  raw output in {}` – node, reason, path; never the output (FR-009).

**Rationale**: answers m2 (order stdout then stderr, one marker per cut section, a fixed split with
hand-over of the unused share so that a short stderr never costs stdout space). Flat names with the
audit id follow FR-009 literally; the deploy reports keep their own folder.

## D-5 Import path of `import_artifacts`, `set_active`, `restore_backup` (import backup)

**Decision** in `ImportService.send` (`:1347-1431`):

1. `ProtocolMissing` → write the raw-output file (D-4), keep `missing` in a local, skip
   `protocolMismatch`, `call.step = "import"`.
2. The verify gate (`:1395`) becomes `failure == null || timedOut || missing != null`.
3. Re-export unreadable and `missing != null` → `IMPORT_FAILED` at `import`: "StartCLI printed no
   readable import protocol (<reason>) and the re-export failed: <re-export failure>".
4. Re-export equal and `missing != null` → `success` with the warning of FR-004 (D-7).
5. Re-export differs and `missing != null` → the differences are written to
   `verify-<auditId>.diff` (as for a plain success path) and the result is `IMPORT_FAILED` at
   `import`: "StartCLI printed no readable import protocol (<reason>) and the re-export differs from
   the sent artifacts; see the verify report". This report is new behaviour for this path; the
   timeout path keeps writing no report (reviewer note on `:1415`).
6. Rollback as for any failed import (`:1425-1430`). Failures (3, 5) carry the missing-protocol
   warning too, so the raw-output file is named in every result.

`setActive` and `restore` (import backup) reach `send` through `execute` and get the behaviour
without own code (FR-003).

**Rollback re-import** (`rollbackArtifacts`, `:1668-1711`, m3): the returned outcome is kept; a
`ProtocolMissing` writes `cli-output-<auditId>-rollback.txt` and the `Rollback` result carries a
warning "The rollback re-import printed no readable StartCLI protocol (<reason>); the rollback was
decided by re-export; raw output in <file>", which `failed(...)` adds to the FAILED result. The
decision by re-export is unchanged.

## D-6 `deploy_release`, its rollback and `restore_backup` (deployment backup)

**Decision** in `NodeDeployer`:

- `send` (`:382-417`): `ProtocolMissing` → raw-output file `<group>-<node>-step<k>`, a
  `MissingProtocol(step label, reason, file)` entry in a list owned by `deploy`, no protocol check
  for that step, continue with the next step. A readable protocol is checked as today (US2 sc. 4).
- `deploy` (`:170-290`): every return path (success, `Failed` from a later step, verify failure,
  `VERIFY_MISMATCH`) turns the list into warnings with the judgement (m1):
  - `re-export equal` → "… was verified by re-export";
  - `VERIFY_MISMATCH` with differences → "… the re-export differs (see the verify report)";
  - re-export failed (`:241-246`) → "… could not be verified: the re-export failed";
  - a later step failed → "… was not judged: the deployment stopped at a later step".
  Each warning names the step (mode and diagram group), the missing protocol and the raw-output file.
  The failure code and step stay as today (`VERIFY_MISMATCH` at `verify`, `IMPORT_FAILED` at
  `import`/`protocol`); the spec's intended difference to `import_artifacts` is kept.
- `reimport` (`:619-684`): a `ProtocolMissing` outcome no longer stops the loop (today it is an
  `IMPORT_FAILED` exception caught at `:677-679`). The call writes its raw-output file
  (`rollback<k>` or `restore<k>`), the report lines gain `re-imported without protocol: <label>, raw
  output: <file>` (or the FR-010 sentence), `Reimported` gets a `missingProtocol` list, and the state
  follows the existing re-export comparison. A real failure (NOK, exit ≠ 0, timeout) still returns
  `ROLLBACK_FAILED` at once (FR-008: rollback rules unchanged).
- `restore` (`:873-929`) and `ImportService.restoreDeployment` (`:874-951`) carry the
  `missingProtocol` entries as warnings into `Restored.warnings` and the result.

## D-7 Warnings in the audit record and the backup manifest (m4)

**Decision**:

- **Audit record**: `AuditRecord.details` (text values allowed, feature 018) carries one entry per
  warning of this feature: key `protocolWarning.<n>` (n = 1, 2, …), value the warning text, bounded
  as `Call.bounded` bounds inputs. Used by `ImportService.appendFinal` (success and failure of the
  import path, FR-004/FR-005), `NodeDeployer.audit` (deploy, FR-006) and the final record of
  `restoreDeployment` (FR-007). The `reason` stays as today.
- **Backup manifest**: `BackupStore.Manifest` gets `List<String> warnings` (last component; empty in
  older manifests; JSON key `warnings` written only when not empty, read as empty when absent).
  Written by `NodeDeployer.updateManifest` for a deployment (FR-006) and for a restore of a
  deployment backup (m4: yes, for Principle VII the restore manifest carries the same warnings as
  its report). The import path does not need it (FR-004 asks for the audit record only).

**Rationale**: m4 is answered "yes" because a restore changes state like a deployment and Principle
VII asks for an auditable outcome; it adds no behaviour visible to the model. `details` exists for
exactly such per-record facts; the `reason` keeps its 500-character bound for the message.

**Alternatives considered**: append warnings to `reason` – would be cut at 500 characters together
with the message; a new `warnings` component on `AuditRecord` – ripples into every audit writer of
every tool for one feature.

## D-8 Feature 017 stale-mark tests (SC-005)

**Finding**: `T/application/OwnStaleMarkTest.java` drives the stale mark (feature 017) with an import
whose protocol has no `Total` line; `T/testing/UnreadableProtocolImports.java` turns that
`IMPORT_FAILED` into `UNEXPECTED_RESPONSE`, which `StaleReportingPorts` reports. After this feature a
missing `Total` is `ProtocolMissing`, not an exception, so the trigger disappears.

**Decision**: the test double throws `UNEXPECTED_RESPONSE` on an explicit trigger of its own, armed
by the test and independent of the protocol's shape (it lets the delegate import first, then
throws, so the import has landed), and `OwnStaleMarkTest` uses it. This change comes before the
classification (tasks T005 before T006), so the build is green after each step (plan review r1, M1). Its stale-mark
assertions stay as they are; only the trigger and the expected failure message change.
`StaleReportingPorts` does not mark a node stale on `ProtocolMissing` – the production adapter never
threw `UNEXPECTED_RESPONSE` for an unreadable protocol (it mapped it to `IMPORT_FAILED`), so this
keeps production behaviour.

## D-9 Fixtures and test classification (m5)

**Decision**: three constructed fixtures in `src/test/resources/fixtures/v8_1/cli/`, each
`.stdout`/`.stderr`/`.exit` plus a `<case>-constructed.README` (the existing naming, e.g.
`admin-settings-threads-reconstructed.README`; m6) starting `CONSTRUCTED – adapter handling of
unreadable output; no claim about the StartCLI 8.1.16 format`, and a row in the fixture `README.md`
marked **constructed**:

- `import_no_protocol` – exit 0, preamble only, no table (the IMC-34 case);
- `import_no_total` – `import_modified` without its `Total` line;
- `import_total_differs` – `import_modified` with `Total: 7` for five rows.

They drive adapter **unit** tests (`CliImportRunnerTest`) and application tests, not version
contract tests: the recorded 8.1 fixtures stay the contract tests for the readable protocol
(Principle III). The secret-and-size case of US4 is built in test code (a registered password echoed
in stdout and stderr, generated output above 64 KiB), not stored as a fixture.

## D-10 Tool descriptions and docs (FR-011)

**Decision**: one sentence added to the `DESCRIPTION` of `ImportArtifactsTool`, `SetActiveTool`,
`RestoreBackupTool` and `DeployReleaseTool`: "If StartCLI prints no readable import protocol, the
import is judged by the verify re-export and reported with a warning that names the raw-output
file." `docs/tools.md` mirrors each description verbatim (pinned by
`T/mcp/tools/DevelopmentToolsReferenceTest.java:62-75`) and its development intro (step 9 and the
failure model, `:4033`, `:4047-4068`) and the `deploy_release` steps (`:4607-4617`) say the same.
`ErrorCode.IMPORT_FAILED` and `ImportPort` Javadoc lose "or an unreadable protocol". `CHANGELOG.md`
`[Unreleased]` gets a Fixed entry.

## D-11 Mandate cut

**Decision**: two mandates, sequenced (B requires A):

- **A – adapter outcome and the import path**: D-1–D-5, D-7 (audit for the import path), D-8, D-9,
  D-10 for `import_artifacts`, `set_active`, `restore_backup`; US1, US4, US5 sc. 1–2.
- **B – deployment path**: D-6, D-7 (deploy audit, manifest), D-10 for `deploy_release` and the
  deployment-backup part of `restore_backup`; US2, US3, US5 sc. 3.

**Rationale**: the port change of A breaks compilation of `NodeDeployer`; A therefore makes the
minimal mechanical adaptation there (a `ProtocolMissing` in `send`/`reimport` behaves exactly as the
`IMPORT_FAILED` it replaces), so the build and every deploy test stay green between the two mandates
and B owns the behaviour change. Shared hotspots (`docs/tools.md`, `CHANGELOG.md`,
`RestoreBackupTool`, `NodeDeployer`) are touched by both, sequenced by `requires`. Risk class medium
for both (the Intent's class; a write tool's success decision changes). One mandate for all would
exceed one review sitting; three (docs apart) would add a third sequenced hand-off for one sentence
per tool.
