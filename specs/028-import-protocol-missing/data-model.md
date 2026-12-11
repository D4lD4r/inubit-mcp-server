# Data Model: Imports Verified by Re-export When StartCLI Prints No Protocol

**Feature**: 028-import-protocol-missing | **Date**: 2026-12-09 | Decisions: [research.md](research.md)

## Domain (`M/domain/model`, `M/domain/port`)

### `ImportOutcome` (new, sealed interface) – D-1

The result of one import archive call that INUBIT did not refuse.

| Variant | Fields | Meaning |
|---|---|---|
| `Read` | `ImportProtocol protocol` | StartCLI printed a readable protocol; callers check it as today |
| `ProtocolMissing` | `String reason`, `RawOutput output` | exit code 0, no NOK message, not truncated, and no readable protocol |

- `reason` is one of the parser's messages: "StartCLI printed no import protocol", "The import
  protocol has no Total line", "The import protocol lists <n> rows but Total: <m>". Never blank.
- Not variants (stay exceptions, unchanged): `IMPORT_FAILED` (exit ≠ 0, NOK, truncated) and
  `TIMEOUT`.

### `RawOutput` (new record) – D-3

| Field | Type | Rule |
|---|---|---|
| `stdout` | `String` | masked (registered secrets and secret-looking text), uncut; ≤ the runner's 1 MiB bound |
| `stderr` | `String` | same |

Invariant: built only by the adapter after masking; no unmasked text reaches the domain. `toString`
gives sizes only, never content (keeps it out of logs).

### `ImportPort.importArchive` (changed signature)

`ImportOutcome importArchive(byte[] archive, Mode mode, String owner, WritePermit permit)` – throws
`INVALID_INPUT`, `CLI_UNAVAILABLE`, `AUTH_FAILED` before sending; `IMPORT_FAILED` (failed import) or
`TIMEOUT` after. Implementations: `V81ImportAdapter`, `StaleReportingPorts.Imports`,
`RefusingPorts`, test double `UnreadableProtocolImports` (D-8).

### `BackupStore.Manifest` (extended) – D-7

New last component `List<String> warnings`: the warnings of the deployment or restore that wrote or
updated the manifest; empty in older manifests and for import backups. JSON key `warnings` is written
only when not empty; a missing key reads as empty.

### `AuditRecord.details` (new keys, no type change) – D-7

`protocolWarning.<n>` (n = 1, 2, …) → warning text, bounded like audited inputs. Present only when an
import call of the record's tool call printed no readable protocol. The Javadoc of
`AuditRecord.details` ("empty for other tools") is updated to name these keys (m10).

## Application (`M/application`)

### `RawOutputReport` (new) – D-4

| Member | Purpose |
|---|---|
| `RawOutputReport(Path root)` | workspace root; files go to `<root>/.reports/` |
| `Written write(String fileName, String reason, RawOutput output)` | formats and writes; never throws |
| `static String format(String reason, RawOutput output)` | pure formatting, for unit tests |

`Written` is `Kept(String relativePath)` (e.g. `.reports/cli-output-<auditId>-import.txt`) or
`NotKept(String why)` (not `Path`, which would clash with `java.nio.file.Path` in the same class; m3).

Format rules (FR-009, m2): header line with the reason; `--- stdout ---` section, then `--- stderr
---` section; empty stream → `(empty)`; 65 536 bytes for both sections, 32 768 each, the unused share
of one stream goes to the other; a cut section ends with `[truncated: <original> bytes, <kept> bytes
kept]`; cuts on UTF-8 character boundaries.

### `MissingProtocol` (new record, package-private, shared by `ImportService` and `NodeDeployer`)

| Field | Type | Meaning |
|---|---|---|
| `call` | `String` | the import call as the warning names it: `import`, `rollback re-import` (import path); `<mode> step of <group>`, `rollback re-import <k> (<label>)`, `restore re-import <k> (<label>)` (deployments; `<label>` = `modules` or the diagram group the re-import sent, contracts §1) || `reason` | `String` | `ProtocolMissing.reason` |
| `file` | `RawOutputReport.Written` | where the raw output is, or why it could not be kept |

`String warning(Judgement)` renders the user-visible warning (contract in
[contracts/protocol-missing.md](contracts/protocol-missing.md)): `The <call> printed no readable
StartCLI protocol …` for re-imports, whose closing clause names the operation (`rollback` or
`restore`, the first word of `call`, set only by the factories below).

`static MissingProtocol keep(RawOutputReport report, String fileName, String call, String node,
ImportOutcome.ProtocolMissing outcome)` – the one place that keeps a missing protocol: writes the
raw-output file (D-4) and logs exactly one WARN line of contracts §4 (normal form with the file, or
the FR-010 form with `NotKept.why`); never logs stdout or stderr. Both `ImportService` and
`NodeDeployer` create `MissingProtocol` only through `keep` (plan review r1, M2). Factories for
`call`: `importCall()`, `rollbackCall()`, `deployStep(mode, group)`, `reimport(Operation op, int k,
String label)` with `Operation` = `ROLLBACK`, `RESTORE` (M3).

`Judgement` (enum): `VERIFIED` (re-export equal), `DIFFERS` (re-export differs), `REEXPORT_FAILED`,
`NOT_JUDGED` (a later deployment step failed), `DECIDED_BY_REEXPORT` (rollback and restore
re-imports, whose state follows the existing comparison).

### `ImportService` (changed)

- `send`: local `Optional<MissingProtocol> missing`; verify gate extended; new failure texts; verify
  report on a differing re-export after a missing protocol (D-5).
- `Rollback` result (private): gains `Optional<MissingProtocol> missingProtocol` for the rollback
  re-import (m3).
- `Dependencies`: gains `RawOutputReport rawOutput` (built from `root` in the secondary constructor
  and `Wiring`).

### `NodeDeployer` (changed)

- `send`: takes the deployment's `List<MissingProtocol>` and adds to it.
- `Reimported`: gains `List<MissingProtocol> missingProtocol`.
- `Deployed` warnings carry the rendered warnings (D-6); manifest and audit carry them too (D-7).
- `Restored`: gains its own `List<MissingProtocol> missingProtocol`, apart from `warnings` (which
  also holds "incomplete" and ledger warnings). `ImportService.restoreDeployment` fills
  `protocolWarning.<n>` and the manifest's `warnings` from this list only; the result gets the
  rendered warnings in addition to the other `warnings` (m2).
- `Dependencies`: gains `RawOutputReport rawOutput`.

## State rules (unchanged states, new inputs)

| Tool | Outcome of the import call | Re-export | Result (code at step) | Rollback / restore state |
|---|---|---|---|---|
| `import_artifacts`, `set_active`, `restore_backup` (import backup) | `ProtocolMissing` | equal | success + warning | none |
| same | `ProtocolMissing` | differs | `IMPORT_FAILED` at `import`, verify report, warning | rollback as today |
| same | `ProtocolMissing` | failed | `IMPORT_FAILED` at `import`, warning | rollback as today |
| `deploy_release` | `ProtocolMissing` in step k | equal | success + one warning per such step | none |
| same | same | differs | `VERIFY_MISMATCH` at `verify` + warnings | rollback as today |
| same | same | failed | `VERIFY_MISMATCH` at `verify` + warnings | rollback as today |
| same | same, later step fails | – | that step's failure + `NOT_JUDGED` warnings | rollback as today |
| `deploy_release` rollback, `restore_backup` (deployment backup) | `ProtocolMissing` in re-import k | – | remaining re-imports sent | `ROLLED_BACK`/executed or `ROLLBACK_FAILED`/incomplete by the existing comparison |
| every tool | `Read` | – | as today | as today |
| every tool | `IMPORT_FAILED` or `TIMEOUT` exception | – | as today | as today |
