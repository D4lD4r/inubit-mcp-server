# Data Model: Full Coverage of the StartCLI and REST Interfaces

**Feature**: 022-full-interface-coverage | **Plan**: [plan.md](plan.md) |
**Research**: [research.md](research.md)

Records are Java records in `domain/model` unless noted. "New" means added by this feature;
everything else is reused or extended.

## Coverage

### CoverageEntry (new)

| Field | Type | Rule |
|---|---|---|
| `channel` | `CLI` \| `REST` | |
| `entry` | String | CLI: command + one option (`threads setNumberOfWorkflowThreads`); REST: method + path template (`DELETE /diagrams/{name}`) |
| `kind` | `READ` \| `WRITE` \| `EXPORT` | |
| `area` | `A`…`E` \| `PORTAL` \| `START` | |
| `story` | `US1`…`US7` \| none | none only for `covered`, `excluded` or `undocumented` rows |
| `states` | `Map<MajorMinor, CoverageState>` (the existing version-line type) | exactly 8.1 and 9.0 |
| `waits` | `-`, or one or more of `L-n`, `9.0-pin` and `9.0-followup` joined by `+` (e.g. `L-1+9.0-pin`) | what a `planned` row of a delivered story waits for, one item per reason; `-` on every other row |

Unique key: (`channel`, `entry`).

### CoverageState (new, sealed)

- `Reachable(tool, action)`
- `Covered(tool)`
- `Planned`
- `Undocumented`
- `Excluded(reason)`

Transitions: `Planned` → `Reachable` (in the commit with the recording, D-26), `Planned` →
`Excluded` (live check failed, reason recorded), `Planned` → `Covered`, `Excluded` → `Reachable` (only in the
commit with a new recording that removes the recorded reason; planned for the 9.0 row `-who`, research D-34).
No transition leaves `Reachable` or `Covered` except by a spec change.

### InterfaceCoverage (new)

Loaded from `coverage/interface-coverage.tsv`:

- `entries()`
- `state(channel, entry, line)`
- `offered(Set<CoverageKey> entries, line)`: true only when every given entry is `Reachable`
  for that line. Callers pass the entries of a concrete call (`ActionSpec.entries(input)`) or of
  one part (D-2, "gate per call").
- `refusal(Set<CoverageKey> entries, line)`: the first entry that is not `Reachable`, with its
  state, for the error text.
- `servedBy(CoverageKey entry, line, tool)` (US3, T045): true when the entry is `Covered(tool)`
  or `Reachable(tool, …)` for that line; false for a missing line, `Planned`, `Undocumented`,
  `Excluded` or another tool. `VersionGate.admitOption` uses it for an option of an existing tool
  that a covered entry serves (`find_processes` `userColumn`, `CLI ps -u`).

Parsing fails at start on:

- a duplicate key;
- a missing state;
- an unknown state word;
- a reason over 120 characters;
- `planned` without `story`;
- a `waits` value other than `-` on a row that is not `planned` for any version, or an unknown
  `waits` value;
- a `planned` row of a story listed in `delivered-stories` with `waits` = `-`;
- a `waits` value other than `-` on a row whose story is not listed in `delivered-stories`.

Unknown tool names and actions are not checked by the loader; `InterfaceCoverageCheckTest`
checks them against the registered tools (coverage-list check 3).

### ActionSpec (new, application)

Per tool action: `tool`, `action`, `capability` (the tool's `Capability`, for the existing
capability admission of `VersionGate`), `area` (`Area`), `entries(input)` (the coverage keys a
concrete call sends, depending on its variant), `parts` (for multi-part reads: per part its
entries and channel, empty otherwise), `declaredEntries()` (the union of all variants and parts,
for coverage check 6),
`kind` (`READ`, `CHANGE`, `RUNTIME_READ`), `bulk` (boolean), `backup` (`BackupKind` or none),
`restartNotice` (none, always, or by setting).

`Area` = `OPERATION`, `OBJECTS`, `LIBRARIES`, `SETTINGS`, `USERS`, `RUNTIME_DATA`, `READ`.

## Configuration

### AdministrationConfig (new, config; per group)

| Field | Type | Default |
|---|---|---|
| `objects` | Boolean | false |
| `libraries` | Boolean | false |
| `settings` | Boolean | false |
| `users` | Boolean | false |
| `runtimeData` | Boolean | false |

Strict booleans (as `unsupported.*`). `EffectiveNodeConfig.administration()` exposes
`enabled(Area)`; `OPERATION` and `READ` are always true.

### UploadsConfig (new, config; per profile)

| Field | Type | Default / rule |
|---|---|---|
| `folders` | List<Path> | empty → uploads off; absolute, existing, no symbolic link |
| `maxBytes.license` | long | 1 MiB |
| `maxBytes.keystore` | long | 1 MiB |
| `maxBytes.userImport` | long | 10 MiB |
| `maxBytes.ediRules` | long | 50 MiB |
| `maxBytes.metadataImport` | long | 50 MiB |
| `maxBytes.isConnectorInput` | long | 50 MiB |
| `maxBytes.library` | long | 200 MiB |

Each `maxBytes` value must be 1 KiB … 4 GiB.

### UploadFile (new, application)

`path` (real path), `type` (`UploadType`), `size`, `sha256`, and an open `SeekableByteChannel`
owned by the call. Created only by `UploadFiles.open` (D-11).

`privateCopy()` gives a `PrivateUploadCopy(path, sha256)`. The copy is written from the open
channel into an owner-only directory, the file is `rw-------`, and its hash is verified. It is
deleted when the call ends. StartCLI uploads and content checks use only this copy.

### SecretEntryName (new)

A value type over `^[A-Z][A-Z0-9_]{0,47}$`. A name equal to a login kind (`USERNAME`, `PASSWORD`,
`TRUSTSTORE_PASSWORD`, `E2E_USERNAME`, `E2E_PASSWORD`), or ending in `_` plus one, is rejected.

It is resolved by `NodeSecrets.entry(name, bound)` to a `Secret`, credential store only (D-10):

- a resolved name equal to a login credential name of any configured node is refused;
- on a node with an AWS source the call is `NOT_CONFIGURED`.

The `Secret` is registered with `SecretScrubber` and never put into a `toString`, a log or an
audit record.

## Reads

### ServerSettings (new, US1)

One per server:

- `node`;
- `license`: `expiryDate`, `licensedThreads`, `licensee` (masked by D-19). `licensedThreads`
  comes from `/metrics`, the source `get_health` uses (US1 AS7). Only when `/metrics` is not
  licensed does it come from `GET /license`. `sources` maps each field to its channel (FR-009),
  so `licensedThreads` is `REST` in both cases; the endpoint is not shown (orchestrator decision
  during T021). `expiryDate` and `licensee` always come from `GET /license`;
- `workflowThreads`;
- `privilegedWorkflows`: `percentage`, `workflows[]` (≤ 200 names, truncation marker);
- `dbConnectionTolerance`: `faultThreshold`, `dropRatePercent`, `dropIntervalSeconds`;
- `blockingQueueSize`, `version`, `memoryUsedPercent`, `maintenanceMode` (the same `MonitoringPort`
  calls as `get_health`);
- `serverTime`;
- `configuration` (see below);
- `sources`: `Map<field, CLI|REST>`;
- `unavailable`: a list of `UnavailablePart`, using the parts `license`, `threads`,
  `privilegedWorkflows`, `dbConnectionTolerance`, `configuration` and `serverTime`, with the reason
  (for example `FORBIDDEN: role System Administrator`). A failed monitoring read is reported under
  `get_health`'s part names: `status` (healthcheck), `version` (system info), `load` (metrics,
  including `METRICS_NOT_LICENSED`), so FR-013 holds for those facts too (decision during T021).

`ConfigurationView`:

- `sections` (names only) when no section was asked for;
- otherwise `section` (name) and `values`: a list of `{path, value | masked: true}`, bounded by
  `ResultLimiter`, with `truncated`;
- `maskedCount`.

### UserSummary, UserDetail (new, US2)

The shapes of `read_users` (T035), each user flat (`user.login`):

- `UserSummary` (view `users`): `login`, `group` (optional), `additionalGroups[]` (optional),
  `roles[]` (optional), `unavailable[]`. It has no personal field: its schema admits no other
  property.
- `UserDetail` (view `user`): `login`, `group` and `superGroup` (optional together),
  `additionalGroups[]` (optional), `roles[]` (optional), `email` (optional), `personal[]`
  (optional; `PersonalField` `{name, value}` or `{name, masked: true}`, masked by `SecretRules`),
  `unavailable[]`.
- `unavailable[]`: `{part, reason, likelyCause?, nextStep?}` as in `get_server_settings`
  (FR-013). An answer that could not be read leaves out its fields and names its parts: `groups`
  (`group`, `superGroup`, `additionalGroups`; from `user <login>`), `roles` (from `finger <login>`), and in
  `UserDetail` also `email` and `personal` (from the same `finger` answer). The user stays in the
  listing.
- `additionalGroups` (T037a, research "Live recording T024/T028b"): the 9.0 row `Additional user
  group` of `user <login>`, one group per row (only one additional group was recorded); absent
  when the answer has no such row. No 8.1 recording showed it. A `user` answer with any other row
  makes `groups` unavailable instead of dropping it.
- `accountState` is not shown (research "Live recording T028", L-6): no account state shows
  anywhere on 8.1 or 9.0. It is added once a recording shows one.

`LoginEntry`: `login`, `since` (optional).

`MessageSummary`: `id`, `sender`, `time`, `subject`. `MessageText`: `id`, `text` (masked,
bounded), `truncated`.

### ModuleDetail, LibraryEntry (new, US3) and the `userColumn` view

The shapes follow the 8.1 recordings of T039 (research "Live recording T039", D-21).

- `ModuleDetail` (from the XML `ns4:Node`):
  - `diagram`, `moduleId`, `name`, `type` (INUBIT's module type, for example
    `twDatabaseConnector`), `parentId` (optional);
  - `connections[]`: `{id, targetId}` per outgoing connection;
  - `properties[]`: `{name, type, value}` or `{name, type, masked: true}` in INUBIT's order, each
    value ≤ `ItemBounds.MAX_ITEM_CHARS` with `truncated`. A property is masked when
    `SecretRules` matches its name, when its `type` is `Password` (also when the value is empty)
    or when its value is key material (D-19);
  - `maskedCount`.
- `LibraryEntry`: `file`, `type` (`driver` / `plugin`). The page that holds them carries
  `rowFormatVerified` (boolean): `false` while only the empty answer is recorded (L-21); each
  non-empty line of the answer is then one `file`. A line over 255 characters or with a control
  character makes the answer `UNEXPECTED_RESPONSE`.
- The `userColumn` view (`find_processes` with `userColumn`, `ps -u`) is an output view of
  `find_processes`, not a domain record of its own: `ProcessQuery` carries the optional `userColumn`
  and `ProcessInstance` the optional `userColumnValue` (T040a). The output has `userColumn: {index}`
  (1–5) and per process of the page `userColumnValue` (optional; absent when blank), read from the
  REST `queueLog` field `userDefined<index>` of the row `find_processes` already reads (not cut to
  the 15 characters StartCLI shows), bounded like the row's other texts by `QueueLogRowParser` and
  masked (FR-010).

Parked until their live check (not built in US3; owner decision 2026-11-14):

- `ProcessMetadata` (`GET /process/metadata/{name}`, L-19): the shape follows the first positive
  recording; masked by D-19.
- `IsConnectorCheck` (`GET /isconnector?…type=validateWorkflow`, L-20): `workflow`, `module`,
  `valid`, `message` (masked, ≤ 2,000 characters), once the authentication is known.

## Changes

### ChangePreview (new; generalises WritePreview)

| Field | Content |
|---|---|
| `node` | one server |
| `tool`, `action` | |
| `area` | |
| `target` | object kind and name, path, user, operation id, or `bulk` |
| `before` | the current state as shown (masked) |
| `requested` | the requested state (masked) |
| `affected` | for bulk actions: `count` and up to 50 ids or names, plus `truncated` |
| `effects` | fixed sentences (blocking on export, restart needed, maintenance and readiness) |
| `backup` | what will be stored first, or `none: <reason>` |
| `confirmation` | `ConfirmationChallenge` (code, expiry) or none (`CLIENT` mode) |
| `warnings` | |

`previewState` (not returned) is a canonical string of `before` + `affected` (D-14).

### ChangeResult (new)

| Field | Content |
|---|---|
| `node`, `tool`, `action`, `target` | |
| `outcome` | `EXECUTED`, `NOTHING_TO_DO` or `FAILED`; for the changes of US5 to US7 also `UNKNOWN` (research D-29) |
| `inubitAnswer` | masked, ≤ 2,000 characters |
| `before`, `after` | the re-read state, or `reReadFailed: <reason>` |
| `affectedCount` | the number INUBIT reports, for bulk actions |
| `backup` | path and manifest id, or none |
| `restartNeeded` | true, false or unknown |
| `auditId` | |

### RuntimeTransfer results (new, US5)

| Entity | Field | Content |
|---|---|---|
| `RuntimeExport` | `operationId` | UUID, or empty: then the outcome is `UNKNOWN` |
| | `host`, `fileName` | the INUBIT host that ran the export; the name of the call |
| | `archivePath` | from INUBIT's answer, ≤ 500 characters, or empty |
| `RuntimeImport` | `operationId` | as above |
| | `blockedCount` | from `listBlocked` after the import, or empty with the reason |
| `BlockedProcess` | `processId`, `workflow?`, `state?` | paged, ≤ 100 |
| `ArchiveValidation` | `accepted` | boolean |
| | `problems` | masked, ≤ 50, each ≤ 500 characters |

The answer of a change is `RuntimeTransferService.Response.Completed`: `result` (`ChangeResult`, unchanged),
`runtimeExport?` (`RuntimeExport`), `runtimeImport?` (`RuntimeImport`) and `warnings`. At most one of the two optional
fields is set, by the rule in the contract. The record is nested in the service, like `Response.Completed` of
`ServerOperationService`. `ChangeResult`, `operate_server` and `manage_tags` do not change.

### ExportCondition, ExportFilter (new, US5)

| Entity | Field | Rule (research D-5) |
|---|---|---|
| `ExportCondition` | `column` | `^[A-Za-z][A-Za-z0-9_]{0,63}$` |
| | `equals` | one value, `^[A-Za-z0-9]{1,200}$`; exactly one of `equals` and `in` |
| | `in` | 1–50 such values |
| `ExportFilter` | `conditions` | 1–10; never empty (US5 AS11) |

### Inputs of US6 and US7 (new)

| Entity | Field | Rule |
|---|---|---|
| `RenameRequest` | `kind` | `workflow`, `module`, `metadata`, `file` or `directory` |
| | `name` | per `kind`: `workflow`, `module` and `metadata` the name pattern; `file` and `directory` the full path, `CliCommand.REPOSITORY_PATH` |
| | `newName` | the name pattern, and not `.` or `..`; never a path. The pattern refuses a leading `-` or space, as for every other name |
| `ConfigurationChange` | (list) | 1 … 20 changes per call; each `path` once, a repeated path is refused before any call |
| | `path` | the configuration path rule below; a leaf of the document just read, not inside a list; not in research D-30 |
| | `value` / `secretEntry` | exactly one; ≤ 2,000 characters, no control characters; a masked setting takes `secretEntry` only; the value must fit the JSON type of the current value ("Type of a configuration value" below) |
| `DbToleranceChange` | `faultThreshold`, `dropIntervalSeconds` | whole number 1 … 2,147,483,647, or the narrower documented limits that L-34 records |
| | `dropRatePercent` | whole number 0 … 100, or the narrower documented limits that L-34 records |
| `MessageRequest` | `subject` | 1 … 200 characters, no control characters; every other character is allowed and quoted per research D-33 |
| | `text` | 1 … 1,000 characters, the same rule |

`domain/model/AdministrationInputs` holds the rules of the single fields; every rule is checked before any call
to INUBIT. "Name pattern" is `CliCommand.VALUE` (see "Validation rules").

| Tool | Field | Rule |
|---|---|---|
| `administer_objects` | `name` (workflow, module), `workflow`, `module`, `owner` | name pattern |
| | `version` | whole number 1 … 999,999,999 |
| | `path` | `CliCommand.REPOSITORY_PATH` |
| | `name` for `deleteLibrary` | `^[A-Za-z0-9_][A-Za-z0-9_.+ -]{0,199}$`, no path; it must be in the library list |
| | `libraryType` | `driver` or `plugin` |
| | `pluginName`, `pluginGroup` | name pattern |
| | `serverClass`, `clientClass` | a Java class name: `^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)*$`, ≤ 200 characters |
| | `ruleFileName` | `^[A-Za-z0-9_][A-Za-z0-9_. -]{0,199}$`, no path |
| | `alias` | 1 … 200 characters, no control characters (multipart field, never on a command line) |
| | `propertyName` | name pattern (multipart field) |
| `administer_users` | `login`, `group`, `groups`, `additionalGroups`, `role`, `processRole`, `parentGroup`, `basedOn`, `name` | name pattern; lists 1 … 20 names |
| | `email` | `^[A-Za-z0-9][A-Za-z0-9._+-]{0,63}@[A-Za-z0-9][A-Za-z0-9.-]{0,189}$`; sent in single quotes |
| | `messageId` | whole number of up to 19 digits, unless LS-7 records another form |
| | `recipients` | in the schema only if L-29 shows that INUBIT needs a recipient; then required: 1 … 20 names (exactly 1 if the recorded form takes one), each the name pattern; the description says whether they are users or groups, as recorded |
| all | `secretEntry` | `SecretEntryName` (research D-10) |
| | `file` | `UploadFiles` (research D-11) with the type below |

### UploadType (new, US6 and US7)

| Value | Used by | Limit key in `uploads.maxBytes` | Default |
|---|---|---|---|
| `LICENSE` | `uploadLicense` | `license` | 1 MiB |
| `KEYSTORE` | `deployKeys` | `keystore` | 1 MiB |
| `USER_IMPORT` | `importUsers`, `importGroups` | `userImport` | 10 MiB |
| `LDAP_DETAILS` | `importLdapDetails` | `userImport` | 10 MiB |
| `EDI_RULES` | `deployEdiRules` | `ediRules` | 50 MiB |
| `METADATA_IMPORT` | `importMetadata` | `metadataImport` | 50 MiB |
| `IS_CONNECTOR_INPUT` | `startIsConnector` | `isConnectorInput` | 50 MiB |
| `LIBRARY` | `uploadLibrary` | `library` | 200 MiB |

### Backup manifest (extended)

`BackupStore.Manifest.Kind.ADMINISTRATION` with:

- `scope`: node, object kind (`WORKFLOW`, `MODULE`, `METADATA`, `REPOSITORY`), name;
- `auditId`;
- `contents` (the file names).

Retention unchanged.

### AuditRecord (reused)

`capability` = tool name; `inputs` = sanitized inputs. The inputs never hold a secret value, an
upload's content or message text beyond 200 characters; a `secretEntry` is stored by name and an
upload by path, size and SHA-256. Outcomes:

- `CHALLENGE_ISSUED` (preview);
- `PENDING` (forced before sending);
- `EXECUTED` / `FAILED`, and `UNKNOWN` for US5 to US7 (research D-29); a run-time data export or import
  names the operation id, or that it is unknown (FR-023);
- `REFUSED`.

`NOTHING_TO_DO` is recorded as `EXECUTED` with details `nothing-to-do` (spec edge case).

## Validation rules (FR-020)

| Input | Rule |
|---|---|
| server ids | the existing `target` / `node` patterns; changes take exactly one server |
| workflow, module, group, role, user, tag names | the existing name patterns (`^[A-Za-z0-9_.][A-Za-z0-9_.\- ]{0,199}$`); rename targets the same, without `.` and `..` |
| repository paths | `CliCommand.REPOSITORY_PATH` |
| numbers | threads 1 … licensed; privileged share 0 … 99; tolerance per `DbToleranceChange` (limits: L-34) |
| enumerations | fixed lists in the input schemas |
| fields of `administer_objects` and `administer_users` | the table in "Inputs of US6 and US7" |
| message text | 1 … 1,000 characters, no control characters |
| subject | 1 … 200 characters, no control characters |
| process ids | `CliCommand.PROCESS_ID` |
| module id (`read_model_details` `module`) | `^[0-9]{1,10}$` (the `id` of `ns4:Node`, T039) |
| user-defined column (`find_processes` `userColumn`) | integer 1 … 5 (`userDefined1..5` of the `queueLog` row) |
| metadata names (`export_archives` `metadataNames`) | 1 … 50 names, each `^[A-Za-z0-9_.][A-Za-z0-9_.\- ]{0,199}$`, joined with commas |
| excluded diagram groups (`excludeGroups`) | 1 … 20 group names (the name pattern), joined with commas |
| operation id | UUID |
| archive file name | D-4 |
| configuration path | the section name, followed by the path `get_server_settings` shows for the leaf (`AlarmSystem/AlarmSystemInterval`, `MimetypesFileType/application~1wsdl+xml`; for a section that is a single value only its name). 1 … 10 segments joined by `/`, each of 1 … 200 characters without control characters; `/` and `~` in a key are written `~1` and `~0`, any other `~` is refused |

### Type of a configuration value (`changeConfiguration`, research D-23)

The format rules above are checked before any call. The rules of this table need the current document; they are
checked right after it is read, for the preview and again before sending, and nothing is sent if one fails.

| Current value in the document (before masking) | Accepted `value` | Sent as |
|---|---|---|
| number | `-?[0-9]{1,18}`; with a fraction only if the current value has one | JSON number |
| boolean | `true` or `false` | JSON boolean |
| text, also a text that holds digits or `True` | every text within the length rule | JSON text |
| `null` | refused: the type is not known | – |
| an element of a list, or a path through a list | refused: a list is changed in the Workbench | – |
| an object, or a path the document does not hold | refused as unknown | – |

A value from a `secretEntry` follows the same table; the error names the entry and the expected type, never the value.