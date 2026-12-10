# Contract: Missing StartCLI Import Protocol

**Feature**: 028-import-protocol-missing | Decisions: [../research.md](../research.md)

No tool gains or loses a parameter, an output field or an error code. The output schemas are
unchanged: warnings and report paths use the existing `warnings` and `reports` lists of each tool's
result. This contract fixes the texts and files that tests pin.

## 1. Warnings (user-visible, in the result's `warnings`)

`<reason>` is the parser's message; `<file>` the relative path of the raw-output file, or the
FR-010 form "the raw StartCLI output could not be kept (<why>)" in place of "raw output in <file>".

| Situation | Warning |
|---|---|
| Import path, re-export equal (FR-004) | `StartCLI printed no readable import protocol (<reason>); the import was verified by re-export; raw output in <file>` |
| Import path, re-export differs or failed (FR-005) | `StartCLI printed no readable import protocol (<reason>); the import was not verified; raw output in <file>` |
| Import path, rollback re-import (m3) | `The rollback re-import printed no readable StartCLI protocol (<reason>); the rollback was decided by re-export; raw output in <file>` |
| `deploy_release` step, re-export equal | `The <mode> step of <group> printed no readable StartCLI protocol (<reason>); it was verified by re-export; raw output in <file>` |
| `deploy_release` step, re-export differs | `… (<reason>); the re-export differs (see the verify report); raw output in <file>` |
| `deploy_release` step, re-export failed | `… (<reason>); it could not be verified: the re-export failed; raw output in <file>` |
| `deploy_release` step, a later step failed | `… (<reason>); it was not judged: the deployment stopped at a later step; raw output in <file>` |
| Deployment rollback or restore re-import (FR-007) | `The <rollback|restore> re-import <k> (<label>) printed no readable StartCLI protocol (<reason>); the <rollback|restore> was decided by re-export; raw output in <file>` |

`<mode>` is `module`, `inactive workflow` or `active workflow`; `<group>` the diagram group (for the
module step: `modules`); `<label>` what the re-import sent (`modules` or the diagram group). The
application carries `<k> (<label>)` in `MissingProtocol.call` (data-model.md).

## 2. Failure messages (import path, FR-005)

| Situation | `code` at `step` | `message` |
|---|---|---|
| Re-export differs | `IMPORT_FAILED` at `import` | `StartCLI printed no readable import protocol (<reason>) and the re-export differs from the sent artifacts; see the verify report` |
| Re-export failed | `IMPORT_FAILED` at `import` | `StartCLI printed no readable import protocol (<reason>) and the re-export failed: <re-export failure>` |

The verify report `.reports/verify-<auditId>.diff` is listed in `reports` for the "differs" case.
`deploy_release` keeps `VERIFY_MISMATCH` at `verify` (spec, User Story 2, intended difference).

## 3. Raw-output file

Path: `.reports/cli-output-<auditId>-<call>.txt` (relative to the workspace).

| Tool | `<call>` |
|---|---|
| `import_artifacts`, `set_active`, `restore_backup` (import backup) | `import`; `rollback` |
| `deploy_release` | `<group>-<node>-step<k>`; `<group>-<node>-rollback<k>` |
| `restore_backup` (deployment backup) | `<group>-<node>-restore<k>` |

Content (UTF-8):

```text
StartCLI printed no readable import protocol: <reason>
--- stdout ---
<masked stdout, or (empty)>
[truncated: <original> bytes, <kept> bytes kept]     ← only if cut
--- stderr ---
<masked stderr, or (empty)>
[truncated: <original> bytes, <kept> bytes kept]     ← only if cut
```

Limit: 65 536 bytes of output for both sections; 32 768 each, the unused share of one goes to the
other. No registered secret in clear text. Neither the tool result nor the log contains the output.

## 4. Log line (stderr, structured)

`WARN StartCLI printed no readable import protocol on <node> (<reason>); raw output in <file>` – once
per import call without protocol, in every path (import, its rollback, deployment step, deployment
rollback and restore re-import); written by `MissingProtocol.keep` (data-model.md), the only place
that keeps a missing protocol. No log line of any level contains stdout or stderr text. With FR-010: `WARN The raw StartCLI output of <call> on <node> could not be kept:
<why>`.

## 5. Audit record and manifest

- `details`: `protocolWarning.1`, `protocolWarning.2`, … → the warnings of section 1 for the tool
  call; `outcome` as the result (success for an equal re-export).
- Backup manifest of a deployment or a deployment-backup restore: `warnings` array with the same
  texts.

## 6. Tool descriptions (FR-011)

Appended to the `DESCRIPTION` of `import_artifacts`, `set_active`, `restore_backup`,
`deploy_release`, and mirrored verbatim in `docs/tools.md`:

> If StartCLI prints no readable import protocol, the import is judged by the verify re-export and
> reported with a warning that names the raw-output file.
