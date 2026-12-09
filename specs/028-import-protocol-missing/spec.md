# Feature Specification: Imports Verified by Re-export When StartCLI Prints No Protocol

**Feature Branch**: `028-import-protocol-missing`

**Created**: 2026-12-09

**Status**: Draft

**Input**: APEX Intent IMC-34 (Jira): "import_artifacts reports success (with a warning) when
StartCLI prints no import protocol but the import landed", plus three decisions Daniel (Product
Lead) made in the specify runs on 2026-12-09, recorded as comments on IMC-34: `deploy_release` is in
scope; parsing the StartCLI 8.1.16 protocol format is a non-goal; `set_active` and `restore_backup`
(both backup kinds), which share the changed import paths, are in scope.

## Context

**What was observed** (user report, MCP 0.11.0, StartCLI client 8.1.16, INUBIT server 8.1.7,
Windows Server 2022): the `import_artifacts` preview for a new workflow was clean. The import with
the confirmation code returned `IMPORT_FAILED: StartCLI printed no import protocol`. The workflow
existed on the server afterwards (`dev/node1`, inactive, version 1, with its module), and a manual
re-export matched what was sent, apart from the check-in comment INUBIT writes itself. The result
listed the new workflow under "created and not removed". The model told the user the import had
failed and that every later import must be checked by hand. A false failure on a write tool costs
trust and invites a second import.

**Why it happens** (code at `main`, release 0.11.0):

- The CLI import adapter (`CliImportRunner`) treats exit code ≠ 0, a NOK message or truncated
  output as a failed import. Exit code 0 without NOK goes to the protocol parser
  (`ImportProtocolParser`). If the parser finds no protocol table (header `TYPE … DESCRIPTION …
  DIAGRAM/MODULE … GROUP/USER`), no `Total` line, or a `Total` that differs from the number of
  rows, it fails with "StartCLI printed no import protocol" (or the matching message), and the
  adapter turns that into `IMPORT_FAILED`. Callers cannot tell this case from a failed import.
- `import_artifacts` (`ImportService`) runs its verify re-export only when the import step
  succeeded or timed out. A missing protocol is neither, so the import is never verified: the
  result is `IMPORT_FAILED` at step `import`, followed by the rollback.
- `deploy_release` (`NodeDeployer`) imports one archive per step and checks each protocol against
  the sent artifacts. A missing protocol fails the step with `IMPORT_FAILED` and the deployment
  rolls back, although the deployment's own verify re-export would have shown whether the
  artifacts landed.
- The `deploy_release` rollback re-imports the backup through the same call. A missing protocol
  there throws, so the remaining re-imports of that rollback are not sent and the rollback is
  reported as `ROLLBACK_FAILED`. The `import_artifacts` rollback already ignores a failed re-import
  and decides by re-export.
- Both paths are shared with other write tools. `set_active` and `restore_backup` of an import
  backup send through the same import path as `import_artifacts` (`ImportService`), so a missing
  protocol makes them fail with `IMPORT_FAILED` the same way. `restore_backup` of a deployment
  backup re-imports through the same call as the `deploy_release` rollback (`NodeDeployer`), so a
  missing protocol stops it after the first re-import and reports the restore as incomplete.
- The raw StartCLI output of the import is not kept, so the 8.1.16 output format is unknown.
  Recorded fixtures exist only for StartCLI 8.1 protocol output (`fixtures/v8_1/cli/import_*`).
- The tag command (`CliTagRunner`, `tag_artifacts`) parses no import protocol and is not affected.
  The repository import (feature 008) has no protocol and is not affected.

Related: GitHub issue #108 (a false `VERIFY_MISMATCH` caused by how the verify comparison treats
INUBIT's rewrites). It is not fixed here; see Non-Goals.

## Clarifications

### Session 2026-12-09

- Q: Should the spec also cover `deploy_release`, which uses the same import call and rolls back
  on a missing protocol? → A: Yes. In both write paths, exit code 0 without NOK but no readable
  protocol skips the protocol check and relies on the verify re-export; a mismatch fails and rolls
  back as today. (Decided by Daniel in session; recorded on IMC-34.)
- Q: Is parsing the StartCLI 8.1.16 protocol format part of this spec? → A: No, a non-goal for
  now. This feature only keeps the scrubbed raw output for diagnosis; parsing follows in a later
  Intent once a real output is recorded as a fixture. (Decided by Daniel in session; recorded on
  IMC-34.)
- Q (spec review round 1): `set_active` and `restore_backup` share `ImportService`'s import path
  and `NodeDeployer`'s re-import with the two tools above. Are they in scope? → A: Yes, both
  `set_active` and `restore_backup` (import and deployment backups) get the same behaviour: a
  missing protocol is judged by the verify re-export and reported with a warning. (Decided by
  Daniel in session; recorded on IMC-34.)

## User Scenarios & Testing *(mandatory)*

### User Story 1 - A landed import is reported as success (Priority: P1)

An operator imports a workflow with `import_artifacts` through a StartCLI client that prints no
import protocol (or one the server cannot read). INUBIT applies the import. The server re-exports
the changed artifacts, finds them equal to what was sent, and reports success with a warning that
the protocol was missing and the import was verified by re-export.

**Why this priority**: this is the reported defect. A false `IMPORT_FAILED` on a write tool makes
the model and the operator distrust every later import and invites a duplicate import.

**Independent Test**: a fake StartCLI run with exit code 0, no NOK message and no protocol table,
followed by a re-export that equals the sent artifacts; the result is success with the warning,
no rollback runs, and the audit record shows success.

**Acceptance Scenarios**:

1. **Given** a confirmed `import_artifacts` call, **When** StartCLI exits with 0, prints no NOK
   message and no protocol table, and the re-export equals the sent artifacts, **Then** the result
   is the normal success result plus a warning that names the missing protocol, says that the
   import was verified by re-export, and names the file with the raw StartCLI output.
2. **Given** the same call, **When** StartCLI prints a protocol table without a `Total` line, or
   with a `Total` that differs from the number of rows, and the re-export equals the sent
   artifacts, **Then** the result is the same success with warning.
3. **Given** the same call, **When** the re-export differs from the sent artifacts, **Then** the
   result is `IMPORT_FAILED` at step `import`, its message says that StartCLI printed no readable
   protocol and that the re-export differs, the differences are written to a report file that the
   result names, and the rollback runs as for any failed import.
4. **Given** the same call, **When** the re-export itself fails, **Then** the result is
   `IMPORT_FAILED` at step `import` and the rollback runs as for any failed import.

---

### User Story 2 - A landed deployment is not rolled back (Priority: P2)

An operator deploys a release with `deploy_release`. For one or more import steps StartCLI prints
no readable protocol, but INUBIT applies them. The deployment continues with its remaining steps,
its verify re-export finds the node equal to the release, and the result is success with a
warning per affected step.

**Why this priority**: same defect in the second write path that uses the import call (decision
2026-12-09). It costs more than in User Story 1, because the false failure triggers a rollback of
a correct deployment.

**Independent Test**: a fake deployment with two import steps where the first prints no protocol;
both steps are sent, the verify re-export equals the release, and the result is success with one
warning naming the step.

**Acceptance Scenarios**:

1. **Given** a confirmed `deploy_release` call, **When** an import step ends with exit code 0, no
   NOK message and no readable protocol, **Then** the deployment sends its remaining steps and
   runs its verify re-export as usual.
2. **Given** that the verify re-export equals the release, **Then** the result is success with a
   warning per affected step that names the step, the missing protocol, the verification by
   re-export, and the file with the raw StartCLI output.
3. **Given** that the verify re-export differs, **Then** the result is the existing
   `VERIFY_MISMATCH` failure with its report and rollback, plus the same warning per affected
   step.
4. **Given** a step whose protocol is readable, **Then** its protocol is still checked against the
   sent artifacts as today; a protocol that does not name exactly the sent artifacts still fails
   the step with `IMPORT_FAILED` at step `protocol`.

The same situation (no readable protocol, re-export differs) ends as `IMPORT_FAILED` at step
`import` in User Story 1 and as `VERIFY_MISMATCH` at step `verify` here. The difference is
intended: each tool keeps the failure its existing timeout or verify path already reports. The
plan must not harmonise the two.

---

### User Story 3 - A rollback is not cut short by a missing protocol (Priority: P2)

A `deploy_release` rollback re-imports the backup. When StartCLI prints no readable protocol for
one rollback re-import, the rollback sends its remaining re-imports and decides by its re-export,
as the `import_artifacts` rollback already does.

**Why this priority**: with a client that never prints a protocol, every `deploy_release` rollback
that needs more than one re-import would stop after the first one and leave the node half
restored.

**Independent Test**: a fake rollback with a module re-import and a workflow-group re-import,
where the module re-import prints no protocol; both are sent, and the rollback result follows the
re-export comparison.

**Acceptance Scenarios**:

1. **Given** a `deploy_release` rollback, **When** a re-import ends with exit code 0, no NOK
   message and no readable protocol, **Then** the rollback sends its remaining re-imports.
2. **Given** that the re-export after the rollback shows every artifact back in its state before
   the deployment, **Then** the rollback state is `ROLLED_BACK`; otherwise `ROLLBACK_FAILED`, as
   today. The rollback report names the re-import without protocol and the file with its raw
   StartCLI output.

---

### User Story 4 - The raw StartCLI output is available for diagnosis (Priority: P3)

When an import or re-import prints no readable protocol, the operator (or a later Intent that adds
the 8.1.16 format) can read what StartCLI printed, without secrets and in bounded size.

**Why this priority**: the 8.1.16 output format is unknown; without the raw output it cannot be
recorded as a fixture or parsed later.

**Independent Test**: a fake run whose output contains a registered secret and more than the size
limit; the report file holds the scrubbed, cut output with an explicit marker, and the tool result
contains only the file path, not the output itself.

**Acceptance Scenarios**:

1. **Given** an import, activation, restore, deploy step, or rollback or restore re-import that
   prints no readable protocol, **Then** its raw StartCLI output (stdout and stderr, labeled) is
   written to a report file in the workspace reports folder, and the warning, failure, rollback
   or restore report names that file.
2. **Given** output that contains a registered secret, **Then** the file contains the secret only
   in scrubbed form.
3. **Given** output longer than the size limit, **Then** the file holds the first part up to the
   limit followed by an explicit truncation marker that gives the original size.
4. **Given** any of these cases, **Then** the tool result and the log contain the file path, not
   the raw output.

---

### User Story 5 - Activation and restore are judged the same way (Priority: P2)

An operator activates a workflow with `set_active`, or restores a backup with `restore_backup`,
through a StartCLI client that prints no readable protocol. INUBIT applies the import. The tool
judges it by its re-export, as `import_artifacts` and `deploy_release` do after this feature.

**Why this priority**: both tools send through the paths this feature changes (decision
2026-12-09, spec review round 1). Leaving them out would keep the same false failure in two write
tools and force the plan to fork shared logic.

**Independent Test**: one fake run per tool with exit code 0, no NOK message and no protocol
table: `set_active` and `restore_backup` of an import backup with an equal re-export report success
with the warning; `restore_backup` of a deployment backup with two re-imports sends both and
reports the restore as executed.

**Acceptance Scenarios**:

1. **Given** a confirmed `set_active` call, **When** StartCLI prints no readable protocol and the
   re-export equals the sent artifacts, **Then** the result is the normal success result plus the
   warning of User Story 1; when the re-export differs or fails, the result is `IMPORT_FAILED` at
   step `import` and the rollback runs, as in User Story 1.
2. **Given** a confirmed `restore_backup` call for an import backup, **When** StartCLI prints no
   readable protocol and the re-export equals the backup, **Then** the result is the normal
   success result plus the warning of User Story 1; when it differs or fails, the result is
   `IMPORT_FAILED` at step `import` and the rollback runs, as in User Story 1.
3. **Given** a confirmed `restore_backup` call for a deployment backup, **When** a re-import ends
   with exit code 0, no NOK message and no readable protocol, **Then** the restore sends its
   remaining re-imports; the restore is executed when the re-export shows every artifact back in
   its backup state, and incomplete otherwise, as today. The restore report names each re-import
   without protocol and its raw-output file.

---

### Edge Cases

- **Exit code ≠ 0, a NOK message or truncated output**: unchanged. This is a failed import
  (`IMPORT_FAILED`), not a missing protocol; no extra verify runs in `import_artifacts`, and
  `deploy_release` fails the step as today. "Truncated" means output cut by the CLI runner's
  existing output limit; this feature does not change that limit, and it is independent of the
  64 KiB limit of the raw-output file (FR-009).
- **Timeout**: unchanged. `import_artifacts` keeps its timeout handling (verify, then success with
  the existing timeout warning or `IMPORT_FAILED`); `deploy_release` keeps failing the step.
- **Readable protocol that does not match the sent artifacts**: unchanged; a readable protocol is
  still checked and its mismatch still fails.
- **Missing protocol in several `deploy_release` steps**: one warning per affected step; one
  report file per affected step. Rollback re-imports of the same call get files of their own
  (FR-009 naming).
- **A later `deploy_release` step fails** (NOK, timeout, readable protocol that does not match)
  after an earlier step had no protocol: the failure carries the warnings of the earlier steps
  (FR-006).
- **Repository import** (feature 008): unchanged; it has no protocol.
- **Rollback re-import without protocol in `import_artifacts`, `set_active` or `restore_backup`
  of an import backup**: already ignored and decided by re-export; the only change is that its
  raw output is kept as in User Story 4.
- **Empty stdout**: treated as no readable protocol; the report file states that the output was
  empty.
- **Writing the report file fails**: the import result does not change because of it; the warning
  or failure says that the raw output could not be kept, and a log line records why.
- **Read-only, production refusal, confirmation flow, preview**: unchanged; this feature changes
  only how a sent import is judged.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The CLI import adapter MUST distinguish, for an import archive call, between a
  **failed import** (exit code ≠ 0, a NOK message, or truncated output) and a **missing
  protocol** (exit code 0, no NOK message, not truncated, and no readable protocol). A missing
  protocol covers every case in which the protocol parser fails today: no protocol table, no
  `Total` line, or a `Total` that differs from the number of rows.
- **FR-002**: A missing protocol MUST reach the caller as its own outcome, distinct from
  `IMPORT_FAILED` and from a timeout, carrying the reason the parser gave and the reference to the
  kept raw output (FR-009).
- **FR-003**: Every call that sends through the import path of `import_artifacts`
  (`import_artifacts`, `set_active`, `restore_backup` of an import backup) MUST run its verify
  re-export after a missing protocol, as it does after a timeout.
- **FR-004**: When the re-export of FR-003 equals the sent artifacts, the tool MUST return success
  with a warning that names the missing protocol, states that the import was verified by
  re-export, and names the raw-output file. The audit record MUST record success and carry the
  warning.
- **FR-005**: When the re-export of FR-003 differs or fails, the tool MUST return `IMPORT_FAILED`
  at step `import` whose message says that StartCLI printed no readable protocol and why the
  verification failed; a difference MUST be written to a verify report that the result names. The
  rollback MUST run as for any failed import.
- **FR-006**: `deploy_release` MUST, for an import step with a missing protocol, skip that step's
  protocol check, continue with the remaining steps, and decide by its existing verify re-export.
  Every `deploy_release` result, success or any failure, MUST carry one warning per earlier step
  with a missing protocol (step, missing protocol, verified by re-export or not verified because
  the deployment stopped, raw-output file); a differing re-export MUST stay the existing
  `VERIFY_MISMATCH` failure with its report and rollback. The audit record and the backup
  manifest of the deployment MUST carry the same warnings.
- **FR-007**: A re-import through `deploy_release`'s re-import call with a missing protocol (the
  `deploy_release` rollback and `restore_backup` of a deployment backup) MUST NOT stop the
  rollback or restore: the remaining re-imports MUST be sent, and the rollback or restore state
  MUST follow the existing re-export comparison. The rollback or restore report MUST name each
  re-import without protocol and its raw-output file.
- **FR-008**: A readable protocol MUST be checked as today in every tool; failed imports,
  timeouts, truncated output, the confirmation flow, the preview, the version check and the
  rollback rules MUST behave as before.
- **FR-009**: For every import call with a missing protocol (import, activation, restore, deploy
  step, rollback or restore re-import), the server MUST write the raw StartCLI output to a report
  file in the workspace reports folder (`.reports/`): stdout and stderr in two labeled sections,
  scrubbed of registered secrets and cut to at most 64 KiB in total with an explicit marker giving
  the original size. The file name MUST contain the audit id and the import call within the tool
  call (e.g. `cli-output-<auditId>-<step>.txt`), so that every import call of one tool call gets
  its own file. The tool result and the log MUST name the file and MUST NOT contain the raw output.
- **FR-010**: If the report file of FR-009 cannot be written, the import result MUST NOT change
  because of it; the warning, failure or rollback report MUST say that the raw output could not be
  kept, and a log line MUST record the reason.
- **FR-011**: The tool descriptions of `import_artifacts`, `deploy_release`, `set_active` and
  `restore_backup`, and `docs/tools.md`, MUST state that an import without a readable StartCLI
  protocol is judged by the verify re-export and reported with a warning.
- **FR-012**: Tests MUST cover, with fixtures of exit code 0 and no protocol table, no `Total`
  line, and a `Total` mismatch: success with warning on an equal re-export, failure plus rollback
  on a differing or failed re-export (`import_artifacts`, `set_active`, `restore_backup` of an
  import backup, `deploy_release`), the continued `deploy_release` rollback, the continued
  `restore_backup` of a deployment backup, and the scrubbed, cut raw-output file. These fixtures
  are constructed for the adapter's handling of unknown output and are marked as such; they make
  no claim about the 8.1.16 format.

### Key Entities

- **Import outcome**: the result of one import archive call as seen by its caller: protocol read,
  missing protocol (with reason and raw-output reference), or failed import.
- **Raw-output report**: a file under `.reports/` with the scrubbed, size-limited stdout and
  stderr of one import call that printed no readable protocol; named in the warning, failure,
  rollback or restore report.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In the reproduced scenario of IMC-34 (exit code 0, no NOK, no protocol, import
  applied), 100% of `import_artifacts`, `set_active`, `restore_backup` and `deploy_release` calls
  report success (for a deployment backup: restore executed) with a warning instead of a failure;
  0 of them trigger a rollback.
- **SC-002**: When the import did not land as sent, 100% of these calls still fail and roll back;
  no case that fails today on a differing re-export reports success.
- **SC-003**: A `deploy_release` rollback or a `restore_backup` of a deployment backup with a
  missing protocol in its first re-import sends 100% of its re-imports.
- **SC-004**: For every import without a readable protocol, the operator finds the raw StartCLI
  output in one file named in the result, of at most 64 KiB plus the marker, with 0 registered
  secrets in clear text.
- **SC-005**: Every behaviour that exists today for failed imports, timeouts and readable
  protocols passes its existing tests unchanged.

## Assumptions

- The verify re-export is a sufficient safety net for judging an import whose protocol is missing;
  INUBIT's own check-in comment is already ignored by the comparison today (as in the user report).
  The protocol check covers more than the re-export: it also fails on artifacts INUBIT lists but
  that were not sent, and on rows without an action. Without a protocol the server cannot see
  either. This is accepted because the archive contains only the sent artifacts and the re-export
  shows each of them.
- Exit code 0 without a NOK message means StartCLI did not report a failure; whether the import
  landed is decided by the re-export only.
- 64 KiB holds the protocol output of a normal import (one line per artifact) and is small enough
  for the reports folder; longer output is cut with a marker.
- The workspace reports folder is the existing place for files that results name (diff and
  rollback reports); the raw-output file follows its naming with the audit id plus the import
  call (FR-009).
- StartCLI may write part of its output to stderr; the 8.1.16 format is unknown, so the
  raw-output file keeps both streams.
- No live check against StartCLI 8.1.16 is part of this feature; the format is unknown, and the
  constructed fixtures test only the handling of unreadable output.

## Non-Goals

- Parsing the StartCLI 8.1.16 protocol format (decision 2026-12-09; a later Intent once a real
  output is recorded as a fixture).
- Any change to the preview, the confirmation flow, the rollback rules, or the client/server
  version check.
- `tag_artifacts` (parses no import protocol) and the repository import (has no protocol).
- GitHub issue #108 (false `VERIFY_MISMATCH` from INUBIT's rewrites in the verify comparison);
  this feature relies on the comparison as it is.
- Deleting artifacts.
