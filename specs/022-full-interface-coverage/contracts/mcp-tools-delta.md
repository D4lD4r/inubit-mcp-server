# Contract: MCP Tools Delta

**Feature**: 022-full-interface-coverage. Schemas go to
`src/main/resources/schemas/<tool>.{input,output}.json`; descriptions are asserted in full by
each tool's test, as for the existing tools. Types and validation: [data-model.md](../data-model.md).

## Common rules

- **Targets**: read tools take `target` (a stage or a server). Change tools take `node`, exactly
  one server; a stage id gives `INVALID_INPUT` (FR-014).
- **Change inputs**:
  - `action` (enum);
  - the action's fields;
  - `reason` (`^[^\r\n]{1,500}$`, required);
  - `confirmationCode` (`^[A-Za-z0-9_-]{22}$`, second call only).
- **Two calls**: the first call returns a `ChangePreview` with the code. The second call, with the
  same inputs and the code, returns a `ChangeResult`.
- **`CLIENT` confirmation**: allowed only for `operate_server` and `manage_tags` on
  non-production stages. The first call returns the `ChangeResult` directly (D-13).
- **Errors** (`ToolError`, existing shape): `INVALID_INPUT`, `TARGET_UNKNOWN`,
  `PRODUCTION_PROTECTED`, `WRITE_DISABLED`, `NOT_CONFIGURED` (area opt-in, upload folders, secret
  entry), `UNSUPPORTED_VERSION` (note "not yet verified" while the coverage row is `planned`),
  `CLI_UNAVAILABLE`, `AUTH_FAILED`, `FORBIDDEN` (missing INUBIT role, named), `NOT_FOUND`
  (unknown user, object, message or operation id),
  `CONFIRMATION_INVALID`, `CONFLICT` (state changed; details carry the new preview),
  `PRECONDITION_FAILED` (a second change on the same object; a login to create that exists), `MAINTENANCE_MODE`,
  `UNEXPECTED_RESPONSE` (masked excerpt), `TIMEOUT`. No new error code.
- **Annotations**: `destructive(title)` for every change tool (`readOnlyHint: false`,
  `destructiveHint: true`, `idempotentHint: false`). `readOnly(title, true)` for the three read
  tools. `export_archives` stays `localWrite`.
- **Announcement**: a tool is announced only when at least one node could use it:
  - `get_server_settings`, `read_users`, `read_model_details`: some node is 8.1/9.0 or `AUTO`;
  - `operate_server`, `manage_tags`: some node has write enabled;
  - `transfer_runtime_data`: some group has `administration.runtimeData`;
  - `administer_objects`: some group has `objects` or `libraries`;
  - `change_server_settings`: some group has `settings`;
  - `administer_users`: some group has `users`.

  `ToolAnnouncementTest` gets the new ordered lists.

## `get_server_settings` (US1)

- **Input**:
  - `target` (required);
  - `parts` (optional subset of `license`, `threads`, `privilegedWorkflows`,
    `dbConnectionTolerance`, `configuration`, `serverTime`; default: all but `configuration`);
  - `configurationSection` (optional, implies `configuration`).
- **Output**: `{ settings: [ServerSettings], serverUpdate? }`. Each `ServerSettings` carries
  `unavailable` for parts that failed (FR-013). A stage target gives one entry per server
  (US1 AS5).
- **Description**:
  - reads only, needs the role "System Administrator" for license and configuration;
  - facts `get_health` already shows are taken from the same source;
  - without a section the configuration is listed by section names.

## `read_users` (US2)

- **Input**:
  - `target` (one server);
  - `view`: `users` | `user` | `logins` | `messages` | `message`;
  - `login` (for `user`);
  - `messageId` (for `message`);
  - `offset` (0–9999), `limit` (1–25, default 25).

  `messages`, `message` and `messageId` are offered once L-17 is recorded (owner decision
  2026-11-13) and L-35 showed that a later StartCLI run lists a message (LS-7).
- **Output**: `{ node, view, sources, page?: Page<UserSummary | LoginEntry | MessageSummary>,
  user?: UserDetail, message?: MessageText, warnings }`. `sources` maps each fact to its channel
  (FR-009):
  - `logins`: REST (`GET /user/users`);
  - `groups`, `roles`, `email`, `personal`, `loggedIn`: CLI;
  - `accountState` once a recording shows one (L-6), `messages` once L-17 and L-35 are recorded: CLI.

  The user shapes are in data-model.md "UserSummary, UserDetail": flat (`user.login`), without
  `accountState`; `additionalGroups` in both views when INUBIT shows them (9.0, T037a). A user
  whose group or roles could not be read is still listed; the missing part is under its
  `unavailable` (`{part, reason}`, as in `get_server_settings`; FR-013).
- **Rules**:
  - `users` never contains `email` or other personal fields (FR-011, AS5);
  - an unknown login gives `NOT_FOUND`, with the next step "list the users" (AS3);
  - `logins` on 9.0 is refused with `UNSUPPORTED_VERSION` and the exclusion reason of the row
    `-who`, never answered with an empty page: the 9.0 `--who` lists no client connection (owner
    decision 2026-11-14). If L-36 shows on 9.0 that a Workbench login is listed by its INUBIT login, the view is offered
    there; the description then says that StartCLI's own connection is not listed (research D-34);
  - `logins` on 8.1 stays offered whatever L-36 shows. If it shows there that Workbench logins are not listed, or that the
    listed name is not the INUBIT login, the description says so (research D-34);
  - the description names the `msgread` side effect found by L-17 once the message views are
    offered; until then it says that the messages are not offered yet. If L-35 found a message listed only while
    another session of its recipient is open, the description and an empty page of `messages` say so.

## `read_model_details` (US3)

- **Input**:
  - `target` (one server);
  - `action`: `module` | `libraries`;
  - fields per action:
    - `module`: `diagram` + `moduleId` (`^[0-9]{1,10}$`);
    - `libraries`: `libraryType` (optional, `driver` | `plugin`; without it both types are listed,
      drivers first, with one StartCLI script-mode run per type), `offset` (0–9999), `limit`
      (1–100, default 100).
- **Output**: `{ node, action, source, module?: ModuleDetail, page?: Page<LibraryEntry>,
  rowFormatVerified?, warnings }`: `module` for `module`, `page` with `rowFormatVerified` for
  `libraries`; `source` is `REST` for `module`, `CLI` for `libraries`.
- **Rules** (research D-21, "Live recording T039"):
  - `module` reads `GET /model/nodeByModel/{diagram}/{moduleId}` as XML; an unknown id gives
    `NOT_FOUND` on 8.1 (the `500` page with the "could not be found" message) and on 9.0
    `UNEXPECTED_RESPONSE` with a masked excerpt and the hint that the module id probably does not
    exist (the generic `500` `ApiError` names no module; owner decision 2026-11-14), any other
    answer `UNEXPECTED_RESPONSE` with a masked excerpt;
  - there is no `moduleName` input: `GET /model/nodeByName` is absent on 8.1.17 (`excluded:`)
    and `undocumented` on 9.0;
  - `libraries` carries `rowFormatVerified: false` until L-21 records a listed library; the
    description says that each line is read as one file name until then.
- **Planned, not offered in US3** (owner decision 2026-11-14): `metadata` (`workflow`;
  `GET /process/metadata/{name}`, L-19) and `checkIsConnector` (`workflow` + `module`;
  `GET /isconnector?…type=validateWorkflow`, L-20). If their live check records a working form,
  T046b / T046c add them to the `action` enum with their output shapes (`ProcessMetadata`,
  `IsConnectorCheck`; the checks are in LS-9 and LS-2 of `live-checks.md`); otherwise their rows are
  excluded in T104 with the FR-002 reasons
  "cannot be built from the documentation: answer form not recordable" and "…: authentication
  not documented".

## `export_archives` (extended, US3)

- **New optional input**: `content`:
  - `workflows` (default, unchanged behaviour);
  - `ownerWithoutGroups` (`excludeGroups[1..20]` required, `diagramGroup` not allowed): the
    owner's technical workflows only (owner decision 2026-11-14), without the named groups
    (`--exportWorkflowType 'technical' --exportWorkflowGroup '' --exportWorkflowGroupExclude
    '<g1,…>'`);
  - `metadata` (`metadataNames[1..50]` optional, `diagramGroup` not allowed): the metadata
    registry, whole or only the named registry entries (`--exportMetadataNames`, comma
    separated). The names are metadata names, not workflow names.
- **Unchanged**: `targetFolder`, the folder rules, `archives.productionOptIn` and
  `acknowledgeClearTextSecrets` (required for `workflows` and `ownerWithoutGroups`).
- **Output**: the existing archive list, plus `source: "CLI"` (FR-009; all three forms use
  StartCLI).
- **Description**: adds the two forms, that `ownerWithoutGroups` exports technical workflows only,
  that `metadata` exports registry entries and accepts unknown names, and the check-in comment
  trace (FR-008).
- **Not offered**: `xslt10Report` (`fetchXSLT1.0 -ef`): the command is not found on INUBIT
  8.1.17 (T039) or on 9.0.10 (T039a); its rows are excluded.

## `find_processes` (extended, US3)

- **New optional input**: `userColumn` (integer 1–5): show that one user-defined Queue Manager
  column (the data of `ps -u <index>`; owner decisions 2026-11-14).
- **Output**: unchanged without `userColumn`. With it, `userColumn: {index}` and per process
  `userColumnValue` (optional; absent when blank): the REST `queueLog` field
  `userDefined<index>` of the row, not cut to StartCLI's 15 characters, bounded like the row's
  other texts and masked (FR-010).
- **Rules**:
  - 8.1: no extra call; the value comes from the `POST /log/queueLog` rows the search already
    reads (REST first, D-6). `ps -u` is `covered:find_processes`;
  - the gate is `VersionGate.admitOption("find_processes", node, CLI ps -u)`: admitted when the
    row is `Covered("find_processes")` or `Reachable` for the node's line; a missing line (6.1)
    or a `planned` row (9.0 until the US3 9.0 follow-up) gives `UNSUPPORTED_VERSION` "not yet
    verified", an `excluded` row its reason. A server that is not admitted gets `userColumn`
    reported unavailable in the warnings with that error; a call for one such server alone is
    refused with it. Flipping the 9.0 row admits 9.0 without a code change;
  - the annotation (read-only) and every other input are unchanged (SC-009).

## `operate_server` (US4)

- **Actions**:
  - `setMaintenance {on: boolean, executeQueued?: boolean}` (`executeQueued` only with `on`);
  - `setReadiness {ready: boolean}`;
  - `setTrace {on: boolean}`;
  - `setTraceLevel {level: enum}`;
  - `triggerMidnightTask {}`;
  - `deleteErrorProcesses {}`.

  `debug on|off` is not offered: excluded after T054 (no observable server effect, research
  D-2, D-22).
- **Preview**: `before` / `requested` per action. `deleteErrorProcesses` gives `affected` (count,
  ≤ 50 process ids, `truncated`); its `before` names the workflows concerned (up to 50, then "and
  N more"), and above 10,000 rows the count only (D-14; owner decision IMC-8). `effects`:
  - maintenance: no processes run, REST answers "service unavailable", the meaning of `-eq`;
  - readiness: stays NOT READY while maintenance is on;
  - level and trace: stay until set back;
  - midnight task: runs now instead of at its start time, its effect not documented by the
    vendor.
- **Result**: `ChangeResult` with the re-read state. `deleteErrorProcesses` gives
  `NOTHING_TO_DO` when the set is empty (edge case).

## `manage_tags` (US4)

- **Actions**:
  - `setActiveTag {user, tag}`;
  - `removeActiveTag {user}`.

  Tag removal and deletion are not offered: excluded after T055 (owner decision IMC-7, research
  D-18, spec FR-019a). `removeTag` and `deleteTag` are unknown actions (the input schema refuses
  them, the service answers `INVALID_INPUT`; nothing is read or sent, AS13, AS14): `--tagDelete`
  acts on the whole owner, and `--tagRemove` exists only with `--tagRepositoryPath`, whose tagged
  files cannot be listed for the preview and backup.
- **Preview**: the user's current and new active tag; `backup` = none (an active tag is a setting
  of the user).
- **Result**: the re-read active tag.
- **Description**: names the two actions and says that tag removal and deletion are not offered
  and why.

## `transfer_runtime_data` (US5)

- **Change actions** (write enablement, opt-in, code):
  - `export {fileName, conditions[1..10], excludeModel}`: all three required; without a condition the
    call is refused, because it would block every process of the server (AS11, AS12);
  - `resume {operationId}`, `deleteBlocked {operationId}`: the id of an export on this server, or of an
    import the operator ran there by hand.
- **Read action** (opt-in only, no code, audited):
  - `listBlocked {operationId, offset, limit}`.
- **Preview**:
  - `export`: the conditions, the count or "unknown" (L-9), every matching process is blocked until it
    is resumed or deleted, what happens to an existing archive name (L-23), what a lost answer means (AS13);
    always: the archive can hold workflows, tags, user and configuration data of the whole user group and must be
    treated as confidential; with `excludeModel` also: INUBIT is asked to leave out model data, the archive can hold the
    data named above all the same, and the target needs the matching diagrams and modules (AS12, IMC-69);
  - `resume`: server and number, the processes run twice if they are also resumed on the other system,
    which this server cannot check;
  - `deleteBlocked`: server and number, removed from this server only, no backup, and this server cannot
    check whether an import on the target succeeded.
- **Result**:
  - every change action → `{result: ChangeResult, warnings}`, as for `operate_server`; `ChangeResult` itself gets no new
    field. One optional field stands beside `result`: `runtimeExport: RuntimeExport` for `export`. It is
    present when the outcome is `EXECUTED` or `UNKNOWN`, and absent
    for `FAILED` and for every other action;
  - `resume`, `deleteBlocked` → `ChangeResult` with the number INUBIT reports, or its answer, and the
    re-read list;
  - `listBlocked` → `{node, operationId, page: Page<BlockedProcess>, source: "CLI"}`: `processId`, `workflow?`,
    `state?`, `limit` 1–100 (default 100), `nextOffset` while more follow;
  - an id without blocked processes → "this server reports no blocked processes for that id" (AS10);
  - no answer or no readable id → `outcome: UNKNOWN` with the text of AS13.
- **Not offered** (IMC-64): `validate` and `import`; the operator runs `process validateExport` and
  `process import` by hand.
- **Description**: this server does not move, validate or import the archive, the operator does; the order export →
  move → import by hand → resume (target) → deleteBlocked (source), or resume on the source if given up; the way
  to find a lost operation id, or that there is none.

## `administer_objects` (US6, areas objects and libraries)

The rules of the fields of this tool and of `administer_users` are in data-model.md "Inputs of US6 and US7";
a value that breaks one is refused before any call to INUBIT (FR-020).

**Objects area**:

| Action | Fields |
|---|---|
| `deleteWorkflow` | `name`, exactly one of `version` and `allVersions: true` |
| `deleteModule` | `name`, exactly one of `version` and `allVersions: true` |
| `deleteRepositoryPath` | `path` |
| `rename` | `kind` (`workflow`, `module`, `metadata`, `file`, `directory`), `name` (the full path for `file` and `directory`), `newName` (never a path) |
| `importMetadata` | `file` |
| `startIsConnector` | `workflow`, `module`, `file` |

**Libraries area**:

| Action | Fields |
|---|---|
| `uploadLibrary` | `file`, `libraryType` |
| `deleteLibrary` | `name`, `libraryType` |
| `deleteAllLibraries` | `libraryType` |
| `registerPlugin` | `pluginName`, `pluginGroup`, `serverClass`, `clientClass?` |
| `deregisterPlugin` | `pluginName` |
| `deployEdiRules` | `file`, `ruleFileName` |
| `deployKeys` | `file`, `module`, `owner`, `alias`, `propertyName`, `secretEntry` |

- **Preview**:
  - deletes name owner, versions, tags, the active flag, the users of the object as far as they can be
    read, and which versions are deleted; an active workflow adds that it stops being available and the
    number of its running processes, or why it cannot be read (AS2, AS17);
  - `backup` per D-15; libraries: none, and the preview says so;
  - uploads name the file, its size and SHA-256; `uploadLibrary` and `deployEdiRules` also whether a file
    of that name exists (AS3, AS15);
  - `deleteLibrary` names file and type; it is offered once L-21 is recorded; a file that is not in the
    list is refused (AS20);
  - `deleteAllLibraries` lists every file; while L-21 is open it shows the count only and says that the
    list format is not verified (AS4);
  - `startIsConnector` names workflow, owner, connector and file, and says that the workflow runs at once
    and cannot be undone.
- **Refused before any call**: neither or both of `version` and `allVersions`; the first, the latest or
  the active version; a version delete below 8.1.6.
- **Result**: `ChangeResult` with the re-read state; `restartNeeded` for libraries.

## `change_server_settings` (US6, area settings)

- **Actions**:
  - `setWorkflowThreads {count}`;
  - `setPrivilegedShare {percent}`;
  - `setDbConnectionTolerance {faultThreshold, dropRatePercent, dropIntervalSeconds}`;
  - `changeConfiguration {changes[1..20]: {path, value | secretEntry}}`: each path once, a repeated path is refused
    before any call; only the changed settings are sent (D-23). `path` is the section name followed by the path `get_server_settings` shows; the JSON type of the
    current value is kept;
  - `uploadLicense {file}`;
  - `setBackupStartOption`: in the schema only if L-16 finds a usable form; until then its rows are
    `planned` and a call is refused as not yet verified (AS21).
- **Refused before any call**:
  - a thread count above the licensed number, or when that number cannot be read (AS5);
  - a percentage outside 0 … 99 (AS11);
  - a plain value for a masked setting (FR-022);
  - a setting of the list in research D-30 (FR-019, FR-020); for a setting with an action of its own the error names it
    (`setPrivilegedShare`, `setWorkflowThreads`, `operate_server`);
  - tolerance values outside the limits of data-model.md `DbToleranceChange`.
- **Refused after the read of the current configuration, nothing sent**: a path the document does not hold; an
  element of a list (the description says that lists are changed in the Workbench); a value that does not fit
  the JSON type of the current one (data-model.md "Type of a configuration value").
- **Preview**: current and new value per setting, masked on both sides, with the warning that a wrong
  value can cut off the server's own access (AS6). Threads and share without root: the new value only, and
  why the current one cannot be read (AS18). License: current expiry and threads, file, size, checksum
  (AS7). Tolerance: the shut-down sentence (AS13).
- **Result**: the re-read values, or that they could not be read back; `restartNeeded`.

## `administer_users` (US7, area users)

- **Actions**:
  - `createUser {login, email, group, role, processRole?, secretEntry?}` (`secretEntry` required if L-18
    shows that INUBIT needs a password);
  - `createGroup {name, parentGroup}`, `createRole {name, basedOn?}`;
  - `setGroups {login, group?, additionalGroups?}` (at least one), `addGroups {login, groups}`,
    `removeGroups {login, groups}`;
  - `setPassword {login, secretEntry}`;
  - `deleteUser {login, removeDiagramReferences, removeRepositoryReferences}` (both required);
  - `deleteGroup {name}`;
  - `importUsers {file, parentGroup, overwriteRoles}`, `importGroups {file, parentGroup,
    overwriteRoles}` (all required);
  - `importLdapDetails {file}`, `syncLdapUsers {}`;
  - `sendMessage {subject, text}` (`recipients` only if L-29 shows that INUBIT needs one; then required, rule in
    data-model.md; offered on a version only if L-36 showed there that `--who` lists the Workbench logins; if only
    9.0 lists them, a Question card decides first, research D-34),
    `deleteMessage {messageId}`, `deleteAllMessages {}` (both once L-17 and L-35 are recorded, as the view `messages`).
- **Refused before any call**:
  - every change of the login user, its password, its groups (adding one included) or its roles (D-16);
  - an import file with the login user, its group or one of its roles, naming which; a file that cannot be
    read completely;
  - `syncLdapUsers` and `importLdapDetails` when the login user is directory-managed or this cannot be
    determined;
  - `createUser` for a login that is in `GET /user/users`, compared without regard to case
    (`PRECONDITION_FAILED`);
  - a change that needs the additional groups while INUBIT does not show them (research D-32); a new group or
    role with the name of a known group or role of the login user;
  - a group with members, subgroups or owned objects, with the numbers, or when one cannot be read (AS14);
  - a cleanup choice whose affected objects cannot be listed (D-15);
  - a subject or text outside the limits of FR-020; an apostrophe, a quotation mark or a leading `-` is
    allowed (research D-33). On Windows a non-ASCII character in either is refused as not yet verified there,
    until L-33 was answered with a Windows client.
- **Preview**: per AS1, AS5 and AS8 to AS14. `sendMessage` names the logged-in users and says that the
  message goes to everyone logged in when it is sent. If the logins cannot be read, there is no preview and nothing is
  sent; on 9.0 the preview says that the login of this call is not in the list. Where INUBIT does not list the logins,
  `sendMessage` is refused with `UNSUPPORTED_VERSION` and the exclusion reason (research D-34).
- **Result**: no password field anywhere. The state comes from a re-read (AS5, AS9 to AS14); a new group or role
  that INUBIT cannot list is reported as "could not be read back" with the reason. The audit names
  the `secretEntry`.
