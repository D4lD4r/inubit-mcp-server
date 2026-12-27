# Research: Full Coverage of the StartCLI and REST Interfaces

**Feature**: 022-full-interface-coverage | **Date**: 2026-11-12 | **Plan**: [plan.md](plan.md)

Sources: the vendor pages for INUBIT 8.1 and 9.0 (14 StartCLI pages, 85/86 REST pages, retrieved
2026-11-12), `docs/research/inubit-interfaces.md`, `docs/research/spike-development-deployment.md`,
and the code at the base of this branch (0.9.1 + feature 021). Class names refer to
`src/main/java/de/dadecker/inubit/mcp/`.

Every decision has the form Decision / Rationale / Alternatives. The open points that only a test
system can settle are collected as live checks L-1 … L-36 at the end; each names what happens if
the check fails.

## D-1 Tool set (FR-005, FR-006, SC-007)

**Decision**: 9 new tools and 2 extended tools:

| Tool | Story | Kind | Annotation | Replaces / covers |
|---|---|---|---|---|
| `get_server_settings` | US1 | read | readOnly, idempotent | license, threads, privileged workflows, DB connection tolerance, configuration, server time |
| `read_users` | US2 | read | readOnly, idempotent | users, one user, logins, messages |
| `read_model_details` | US3 | read | readOnly, idempotent | module properties, library list (process metadata and the IS Connector check wait for L-19, L-20; D-21) |
| `export_archives` (extended) | US3 | read producing files | localWrite (unchanged) | diagrams of an owner without some groups, metadata registry export |
| `find_processes` (extended) | US3 | read | readOnly (unchanged) | one user-defined Queue Manager column (`ps -u`, D-21) |
| `operate_server` | US4 | write | destructive | maintenance, readiness, trace, midnight task, deleting processes in error |
| `manage_tags` | US4 | write | destructive | active tag of a user, tag removal/deletion in a group or path |
| `transfer_runtime_data` | US5 | write + reads | destructive | export, list, resume, delete blocked (no validation or import, IMC-64) |
| `administer_objects` | US6 | write | destructive | objects area and libraries area |
| `change_server_settings` | US6 | write | destructive | settings area |
| `administer_users` | US7 | write | destructive | users area |

Each tool takes an `action` enumeration; every action belongs to the tool's story and its area.
`administer_objects` checks the opt-in of the action's area (`objects` or `libraries`).

**Rationale**: one tool per task, and one tool per protection, so a model reads one description
per decision. The run-time data reads stay with the tool of the flow they serve (FR-016a). The
file-producing reads go to `export_archives`, which already has the folder rules,
`archives.productionOptIn`, the local-write annotation and the audit they need (FR-012), so no
second tool repeats those rules.

**Alternatives**: extending `get_health` with license and settings (the spec's example in FR-005)
was rejected: `get_health` runs on every server of a stage as the routine status check, needs no
StartCLI and no "System Administrator" role; adding StartCLI runs and the license would slow it
and make it fail for a login user without that role. Separate tools per area (11 or more) exceed
FR-006. One tool for all reads was rejected: its description would mix three stories.

## D-2 Coverage list as runtime data (FR-001, FR-003, SC-001)

**Decision**: the coverage list is a resource `src/main/resources/coverage/interface-coverage.tsv`
loaded at start by `domain/model/InterfaceCoverage`. One row per entry:
`channel` (`CLI` / `REST`), `entry` (`license -td`, `GET /license`), `kind`
(`READ` / `WRITE` / `EXPORT`), `area` (A–E, `portal`, `start`), `story` (`US1`…`US7` or `-`), and
one state per version (`v8_1`, `v9_0`). A state is one of `reachable:<tool>/<action>`,
`covered:<tool>`, `planned`, `undocumented`, `excluded:<reason>`. `docs/interface-coverage.md` is
generated from the file by a test, which fails if they differ.

**Action key** (plan review round 1): the `<action>` part of `reachable:<tool>/<action>` is,
per tool:

- the value of its `action` input, if it has one;
- otherwise the value of `view` (`read_users`) or `content` (`export_archives`, from US3 on);
- otherwise the fixed key `default` (every existing tool, `get_server_settings`, and
  `export_archives` until US3).

When US3 adds `content`, its rows change from `export_archives/default` to
`export_archives/workflows`.

**Gate per call** (plan review round 2): an action does not have one fixed entry set. Its
`ActionSpec` gives `entries(input)`, the coverage entries a concrete call sends. These depend on
the variant: with or without `version`, the `rename` kind, `setGroup` and/or
`setAdditionalGroups`, with or without `secretEntry`, the `content` of `export_archives` and
whether `metadataNames` is given.

- **A call** is admitted only when every entry of `entries(input)` is `reachable` for the node's
  version. Otherwise it is refused with `UNSUPPORTED_VERSION`, naming the variant and either
  "not yet verified", "not documented for this version" or the exclusion reason. A sibling
  variant whose entries are reachable stays offered. Examples:
  - `deleteModule` without `version` works when `/modules/{id}/version/{n}` is excluded;
  - `createUser` without a password works when `create -cu --password` is excluded.
- **Multi-part reads** (`get_server_settings`; `read_users` per view) are not refused for one
  part. Each part has its own entries and channel. A part whose entries are not reachable, or
  whose channel is not available on the node (no StartCLI client), is reported under
  `unavailable` with its reason: "not yet verified", the exclusion reason or `CLI_UNAVAILABLE`.
  The call is refused only when no requested part can be read (FR-013, spec Assumptions: a stage
  without a client gets the REST parts). `CapabilityMatrix` stays at the level of a
capability per tool: a tool's capability is `SUPPORTED` for a version once at least one of its
actions is reachable there.

Tests (FR-003):

- `InterfaceCoverageCheckTest` (`architecture/`): every command and option in `CliCommand.OPTIONS`, every
  `CliSessionCommand`, and every `RestEndpoint` value appears in the list. Every
  `reachable` / `covered` tool exists in `Wiring.toolHandlers()`. Every row has a state for both
  versions. A `planned` row of a story listed in the `delivered-stories` line carries a `waits`
  value naming what it waits for (`L-n`, `9.0-pin` or `9.0-followup`); no other row carries one.
  When all stories are delivered, no row is `planned` and no `waits` value is left (plan review
  round 3).
- `InterfaceCoverageDocsTest`: the generated docs page matches.

**Rationale**: one source for docs, tests and the runtime gate. A recording commit flips one row,
as feature 021 flipped the matrix (constitution, Principle V).

**Alternatives**: a Markdown table only (cannot gate actions, drifts); one `Capability` per
action (some 60 enum values, `list_nodes` would become unreadable).

## D-3 The run-time data export is a change (FR-016a, spec "Planning")

**Decision**: `process export` runs under FR-014/FR-015 with the run-time data opt-in.
The preview names the filter, the number of processes the filter matches as far as
the server can count them (see L-9), and the sentence that the matching processes stay blocked on
the source until `resume` or `deleteBlocked`.

**Rationale**: the vendor page states that processes marked for export are blocked and no longer
executed. FR-016a said that a change of the source makes the export a write.

**Alternatives**: keeping it a read with only the opt-in would let an agent stop processes on
production without the write enablement.

## D-4 Run-time data archives do not pass through this server

**Decision** (revised 2026-12-22, amended 2026-12-26 by IMC-64): the export takes a file name
(`^[A-Za-z0-9][A-Za-z0-9._-]{0,99}\.zip$`), never a path, and send exactly that name. INUBIT writes the
archive to `<install>/ibis_root/ibis_data/backup` of the server it runs on. The result of an export
names the host and the path from INUBIT's answer (`The export file is located at: …`) and the operation
id.

`validate` and `import` are not offered. The vendor page documents the bare name for the export only. LS-1
(T069, L-10) showed on 8.1.17 that `validateExport` reads the archive on the StartCLI computer. `import` was
not run, because the archive also holds workflows, tags, users and configuration, and it is not known whether an
import writes them back. The owner decided (IMC-64, option A) that the operator runs both by hand; their
coverage rows are excluded on 8.1 and 9.0. `listBlocked`, `resume` and `deleteBlocked` also take the operation
id of such an import.

**Rationale**: a path from the caller would reach a command line on the INUBIT host; the archive never
passes through the MCP machine.

**Alternatives**: remembering the absolute path of an earlier export (dropped: it helps only the
validation on the source, and is lost at a restart); copying the archive through the server (no
documented download); reading the archive from a local upload folder (IMC-64, option B: it needs a live check of the
import on a server that can be restored completely; possible later as a mandate of its own); no run-time data
transfer at all (IMC-64, option C).

## D-5 Run-time data export filter grammar (FR-020)

**Decision** (revised 2026-12-22): `conditions` is required: a list of 1–10 entries `{column, equals}` or
`{column, in[]}`. An export without a condition is refused before any call (US5 AS11). `excludeModel` is
a required boolean without a default (AS12). LS-1 (T069) showed on 8.1.17 that an archive written with
`--excludeModel` still holds workflows, tags, user and configuration data, so the preview says so and calls the
archive confidential, with and without the option (IMC-69, option A). Not chosen: no `--excludeModel` at all
(option B); the old statement that the archive holds no model data (option C).

- `column` must match `^[A-Za-z][A-Za-z0-9_]{0,63}$`.
- A value must match `^[A-Za-z0-9]{1,200}$`: the vendor allows only letters and digits in a filter
  value. LS-1 may show that more characters work (`-`, `_`, `.`); they are added only if recorded.
- An `in` list holds 1–50 values.

The server builds `'c1=v1 AND c2 in (a, b)'`, single-quoted as the vendor requires, through the
factory method `CliCommand.processExport`. `inFile` and `--filterProcessIds` are not offered (spec, exclusions).

**Rationale**: the vendor grammar is `AND` plus `=` and `in`. Structured fields keep free text off the
command line.

**Alternatives**: a raw expression checked by a parser (FR-020 forbids raw expressions).

## D-6 Channel per entry: REST first, nothing read twice (FR-002, Principle V)

**Decision**:

| Entry | State | Through |
|---|---|---|
| `license -td`, `license -ts` | covered | `GET /license` (`get_server_settings`) |
| `getBlockingQueueSize`, `-sv`, `-pctmem`, `-maintenanceState` | covered | `get_health` (`/metrics`, `/system/info`, maintenance probe); `get_server_settings` takes these facts from the same `MonitoringPort` calls |
| `-ne`, `-nx`, `-nw`, `-nq` | covered | `get_health` (`processCounts`) |
| `ps -f 'workflow=… AND tag=…'` | covered | `find_processes` (`POST /log/queueLog` filters `workflow`, `tag`) |
| `ps -u` | covered (8.1; 9.0 once recorded) | `find_processes` `userColumn` (`POST /log/queueLog` field `userDefined<i>`; L-8, owner decisions 2026-11-14, D-21) |
| `delete --deleteWorkflow` | covered | `DELETE /diagrams/{name}` |
| `delete --deleteModule` | covered | `DELETE /modules?moduleName=` |
| `delete --deleteUser` | covered | `DELETE /user/users/{name}` |
| `library --upload`, `library --delete` | covered | `PUT /libraries`, `DELETE /libraries/{name}` |
| `library --list`, `library --deleteAll` | reachable | StartCLI (no REST form) |
| `POST /edirules` | covered | `PUT /edirules` (same effect, documented together) |
| `POST /configurations` | covered | `PUT /configurations` |
| `user <name>` | reachable | StartCLI (groups); `finger <login>` for the roles |
| `GET /user/users` | reachable | the login list of `read_users` |

The other entries have one channel only.

**Covered rows before their tool exists** (T007 review, orchestrator decision 2026-11-12): a row
may name only a registered tool (coverage check 3). A "covered" row whose covering tool belongs to
a story not delivered yet therefore stays `planned` with that story, and changes to
`covered:<tool>` (never `reachable`) in the flip task of that story:

| Rows | Becomes | In |
|---|---|---|
| `license -td`, `license -ts` | `covered:get_server_settings` | T025 / T026 (US1) |
| `-nwho` (owner decision 2026-11-13: the `logins` page `total`) | `covered:read_users` | T037 (US2) |
| `delete --deleteWorkflow`, `delete --deleteModule`, `library --upload`, `library --delete`, `POST /edirules` | `covered:administer_objects` | T081c, T086 (US6) |
| `POST /configurations` | `covered:change_server_settings` | T091 (US6) |
| `delete --deleteUser` | `covered:administer_users` | T098b (US7) |

**Entries outside the spec's lists** (classified while building the list, T007):

- `covered:get_health`: `-c`, `maintenance`, `maintenance -s`, `trace` (shows the state), `ps -c`,
  `uname`, `uptime`, `free -i|-k|-m|-p`. `get_health` reads the same facts over REST
  (`maintenanceMode`, `tracingEnabled`, `processCounts`, memory, version).
- `reachable:get_health/default`: `-v` (`get_health` runs `startcli -v`).
- `covered:find_processes`: `-q`, `ps -a|-e|-q|-w|-l|-csv`.
- `covered:deploy_release`: the `deploy --deploy*` options. `covered:query_logs`: `GET /log/{name}`.
  `covered:import_artifacts`: `PUT /model/import`. `covered:export_archives`:
  `GET /task/formProxyServlet` (the spec's "reading a repository resource").
- `reachable:<tool>/default` per option of the commands the server already sends (one tool per
  entry where several send it): `export --exportWorkflowUser|Type|Group` and `--exportFile` →
  `export_archives`; `export --exportModule|ModuleGroup|ModuleUser|RepositoryPath` →
  `export_artifacts`; `export --includeHistory` and `GET /model/export/{name}` →
  `get_inventory_item`; `export --exportTag` → `deploy_release`; the `import` options the server sends
  (`--importFile`, `--importWorkflow`, `--importWorkflowActive`, `--importWorkflowInactive`,
  `--importModule`, `--importUser`, `--importRepositoryPath`, `--returnProtocol`) →
  `import_artifacts` (the other `import` options are `planned` for US6 and US7); `tag --tagMove|WorkflowGroup|WorkflowType|User` → `tag_artifacts`; `kill` →
  `kill_process`; `processErrorStart` → `restart_process`; `GET /model/models` →
  `list_inventory`; `GET /model/modelByName/{name}` → `get_inventory_item`; `GET /system/info` → `get_health`.
- excluded: `-a` (lists the network interfaces of the StartCLI client host, not of the server);
  `--debug` (starts an interactive session with the client-side trace); `backup.sh` and
  `restore.sh` options (offline scripts, area START); `debug on|off` (live-check finding of
  T054/L-3, owner decision 2026-11-18: on 8.1.17 it exits 0 without text and `debug` reads "off"
  before and after, in separate processes and inside one interactive session; the vendor's
  online help describes it as the trace switch of the interactive CLI mode; it has no observable
  server effect and cannot be verified).

**Rationale**: the constitution prefers REST. `get_health` already reads these facts, and FR-002
forbids reading them twice.

**Alternatives**: none; the rule is fixed by the constitution.

## D-7 StartCLI on 8.1/9.0: script mode and a stdin session

**Decision**: two forms.

- **Script mode** (`--execCommand`, as today) is used for every command without a secret.
- **Stdin session**: StartCLI is started without `--execCommand`. The commands go to stdin one
  per line, after the login password, ending with `exit`, as `V61Connection.session` does for
  6.1. The session form is used for:
  - commands that carry a secret: `passwd --password`, `create -cu … --password` (FR-022), and `create -cu`
    without a password as well, so that one recorded form serves both (D-25);
  - batches of reads for one page: `user <name>` and `finger <name>` for up to 25 users, and the
    settings reads of US1 in one run.

`CliSessionCommand` becomes version-neutral. The 6.1 constants stay, and the new commands are
added with the same allowlist and quoting rules as `CliCommand`. `CliRunner.runSession` is reused.
`V61SessionParser.blocks` is generalized into a session parser that splits the output by the
`CLI|<user>@<host>>` prompt echo (format checked by L-1). A secret value is registered with
`SecretScrubber` before the session starts, so an echo of the command is masked.

**Rationale**: `--execCommand` puts the whole command on the process's command line, which other
processes can read. Principle II allows stdin "where the INUBIT CLI permits it". One JVM start per
user would make a page of 25 users take minutes.

**Alternatives**: `--encryptedPassword` (needs `--encryptString` first, which puts the clear value
on a command line; excluded); excluding the password commands outright (only if L-1 fails).

**If L-1 fails** (no stdin session on 8.1/9.0): `passwd` and `create -cu --password` are excluded
with the reason "the secret can only be passed on a visible command line" (FR-022). User listings
then run one script call per user, with a page size of 10.

## D-8 REST client: new methods and an endpoint registry

**Decision**:

- `adapter/rest/InubitHttpClient` gains:
  - `put(path, query, JsonBody | Multipart, …)`;
  - `delete(path, query, …)`;
  - `post` with JSON and with an empty body;
  - multipart parts streamed from a file (`Multipart.file(name, Path, contentType)`) or a field.
- Response bodies keep the 64 MiB cap. Uploads are bounded by D-11, not by the cap.
- A new enum `adapter/rest/RestEndpoint` names every method and path the server sends, existing
  ones included (`GET /healthcheck`, …, `POST /log/{name}`).
- Adapters pass a `RestEndpoint` and the path parameters. A new test in
  `architecture/PackageBoundaryTest` style (`RestEndpointRegistryTest`) fails when a class outside
  `RestEndpoint` contains the literal `/ibis/rest`.
- Error mapping stays in `statusError`. A 200 answer with an error text in `responsedata` (vendor
  pattern for PUT) is mapped by the adapter, with the helper `adapter/rest/ResponseData`: a refusal text recorded for
  that endpoint becomes an `InubitRefusal`, any other error text `UNEXPECTED_RESPONSE` (D-29).

**Rationale**: FR-003 needs a list of what the server can send. Today the paths are literals
spread over the adapters.

**Alternatives**: scanning the bytecode for strings (fragile).

## D-9 Configuration (FR-016, FR-021)

**Decision**:

- **Per group** (`GroupConfig`, like `archives` and `unsupported`): a new block
  `administration: {objects, libraries, settings, users, runtimeData}`. The values are strict
  booleans, default `false`. `ConfigValidator` gives a warning for every area enabled on a
  production group. When an area is enabled while `write.enabled` is false on every node of the
  group, it gives an error, because the opt-in would have no effect. The exception is
  `runtimeData`, which gives a warning, because its one read, `listBlocked`, needs no write enablement (IMC-64 removed the second). Pattern and touched files as for
  `unsupported.serverLogRead` (`Defaults`, `ConfigLoader`, `ConfigValidator`, `ConfigSummary`,
  `EffectiveNodeConfig`, `Wiring`, docs).
- **Per profile** (`ProfileConfig`): `uploads: {folders: [...], maxBytes: {license, keystore,
  userImport, ediRules, metadataImport, isConnectorInput, library}}`. `folders` is empty by
  default. Each folder must be absolute, existing and not a symbolic link, checked at start. Size
  defaults per FR-021 (a value is 1 KiB … 4 GiB).
- `list_nodes` shows for each node which areas are enabled. `--check-config` prints them.

**Rationale**: the administration areas are a property of the stage, like the archive opt-in;
uploads are local to the MCP machine and so belong to the profile.

**Alternatives**: one flag for all areas (the spec wants one per area); node-level opt-ins (the
existing opt-ins are group-only, and a stage is the unit of risk).

**Revision 2026-12-22**: the block arrives with mandate A, before the tools of the other areas. An area
whose tool is not delivered yet is accepted and has no effect; `docs/setup.md` names the delivered ones.

## D-10 Named secret entries (FR-022, Principle II)

**Decision**: inputs that need a secret take `secretEntry` (`^[A-Z][A-Z0-9_]{0,47}$`). The server
resolves it through the node's credential store, in its own namespace
`<PREFIX>_<GROUP>_<NODE>_ENTRY_<NAME>`, then `<PREFIX>_<GROUP>_ENTRY_<NAME>`.

Two rules keep the login entries out of reach (plan review round 1):

- a name equal to a login kind, or ending in `_` plus a login kind (`USERNAME`, `PASSWORD`,
  `TRUSTSTORE_PASSWORD`, `E2E_USERNAME`, `E2E_PASSWORD`), is rejected (`INVALID_INPUT`);
- a resolved name that equals any credential candidate of any configured node
  (`CredentialNames` for every group and node of the profile) is refused (`INVALID_INPUT`), so a
  group or node id containing `ENTRY` cannot make an entry name collide with a login entry.

**AWS Parameter Store**: `ParameterNames` holds a full name per kind and has no prefix from which
an entry path could be built. Secret entries are therefore offered only on nodes whose secrets come
from the credential store. On a node with an AWS source, every action that needs a `secretEntry`
is refused with `NOT_CONFIGURED`, naming the credential store as the requirement. An AWS form (an
optional entries path) is a backlog item, not part of this feature.

The value is registered with `SecretScrubber` before it is used. It is read in `NodeSecrets`
(new `entry(name, bound)`) and is never stored in a record that is logged or audited. The audit
record names the entry. A missing or unreadable entry is refused with `NOT_CONFIGURED` before any
call to INUBIT (US7 AS3).

A configuration value that the rules of D-19 mask is changed only with a `secretEntry`; a plain
value for it is `INVALID_INPUT` (FR-022).

**Rationale**: a separate namespace prevents a caller from using a tool to copy the server's own
login password into an INUBIT setting. It reuses the sources of features 010/011 (spec
assumption).

**Alternatives**: free entry names (a caller could name the login entry); a new kind of source
(out of scope).

## D-11 Upload files (FR-021)

**Decision**: `application/UploadFiles.open(Path, UploadType)` returns an `UploadFile(path, size,
sha256, type)`. Before any call to INUBIT it checks, in this order:

1. the path is absolute;
2. `NOFOLLOW_LINKS`: the file is a regular file and not a symbolic link, and no path element is a
   link;
3. its real path is inside one of `uploads.folders`;
4. its size is ≤ `maxBytes` of its type.

The file is hashed while it is checked. Then:

- **REST uploads** are sent as a stream from the checked file handle, opened once, so a swap after
  the check cannot change what is sent.
- **StartCLI uploads** (`import --importMetadata`, `--importUser`, `--importUserGroup`,
  `--importLDAPDetails`) need a path, and StartCLI opens the file again. Here the checked bytes
  are copied from the open handle into a private file (owner-only directory through
  `OwnerOnlyFolders`, file `rw-------`). The copy's SHA-256 is verified against the check, and
  only that path is passed to StartCLI. Every content check (for example FR-019b in D-16) reads
  the private copy, never the caller's path. The copy is deleted in `finally` and on shutdown.

Refusals use `INVALID_INPUT` with the rule that failed. The content never enters a result or a
log.

**Rationale**: the spec edge case lists exactly these refusals. One open handle avoids a gap
between the check and the read.

**Upload types** (`application/UploadType`): each type names its key of `uploads.maxBytes`; the values are in
data-model.md "UploadType". The file with directory server details uses the limit `userImport`: it is a
user administration import as well, and a key of its own would add a setting for one rare action.

**Alternatives**: for REST uploads, a private copy first was rejected: it doubles the I/O for
200 MiB libraries without a gain over the open handle. For StartCLI uploads the private copy is
the decision above, because StartCLI opens the file again by path.

## D-12 Guards and protection order (FR-014, FR-015, FR-016)

**Decision**: a new `application/ChangeGuard.admit(tool, nodeId, ActionSpec, input)` reuses the
order of `WriteGuard`. Step 4 takes the area from `ActionSpec`. Step 5 passes the call's entries
`ActionSpec.entries(input)` and the capability `ActionSpec.capability()` to
`VersionGate.admitCall`:

1. group id → `INVALID_INPUT`, unknown → `TARGET_UNKNOWN`;
2. production without opt-in, or production with `CLIENT` → `PRODUCTION_PROTECTED`;
3. write not enabled → `WRITE_DISABLED`;
4. **area opt-in missing → `NOT_CONFIGURED`**, next step naming `administration.<area>` (not for
   US4);
5. version gate and coverage gate (D-2) → `UNSUPPORTED_VERSION`;
6. channel availability → `CLI_UNAVAILABLE` / `AUTH_FAILED`.

`Area` = `OPERATION` (US4, no opt-in), `OBJECTS`, `LIBRARIES`, `SETTINGS`, `USERS`,
`RUNTIME_DATA`. Every refusal is audited as `REFUSED`.

The run-time data read (`listBlocked`) uses `RuntimeReadGuard`: the opt-in plus
steps 1, 5 and 6, no write enablement, audited.

**Rationale**: the same order as the existing write tools, so `WriteRaceToolsTest` and the
production tests extend naturally. `NOT_CONFIGURED` is the code already used for a missing
opt-in (features 020 and 021).

**Alternatives**: a new error code `AREA_DISABLED` (one more code to document for the same
meaning).

## D-13 Confirmation (FR-015)

**Decision**: every change uses `WriteChallengeRegistry.issue(tool, NodeId, inputFingerprint,
previewState, ttl)`. This is a new overload keyed by the tool name (`String`) and a node, next to
the existing `issue(Operation, NodeId, …)` (keyed by `DevelopmentGuard.Operation`) and
`issue(String tool, GroupId, …)` (deployments). The new tools add no `Operation` values, because
`Operation` belongs to the development guard. The fingerprint is SHA-256 over the canonical inputs, without
`confirmationCode` and `reason`. `previewState` is the state the preview showed (D-14). The
validity is `confirmationTtl`.

- US4 follows the node's `write.confirmation`. With `CLIENT` (not allowed on production), the first
  call executes, as for `restart_process`.
- The administrative areas and US5 always issue a server code, as `forRepositoryWrite` does.

**Rationale**: the registry already binds tool, node and input. `ConfirmationRegistry` is specific
to process ids.

## D-14 Preview state and re-read (FR-017, FR-024, edge case "state changed")

**Decision**: every action defines its `previewState` as a canonical string:

- a single object: name, version, active flag, checksum of the backup export, or the current
  value;
- a bulk set: the sorted id list (`processdelete error`: the process ids in state `ERROR` from
  `POST /log/queueLog`; libraries of a type: the file names from `library --list`; blocked
  processes: the ids from `process listBlocked`); where INUBIT gives no ids, the count. While
  L-21 is open (`rowFormatVerified: false`, D-21), `deleteAllLibraries` uses the count of listed
  lines, and its preview shows the count only, with the sentence that the format of the library
  list is not verified.

On redeem, the server reads the state again right before sending. A different state is
`CONFLICT` with a new preview and a new code in the error details. After execution the affected
state is read again and returned (`after`), or the result says `reReadFailed` with the reason.

**Rationale**: FR-017 defines "differs" this way; `WriteChallengeRegistry.redeem` already returns
the stored state for this comparison.

**Revision 2026-12-22** (spec FR-017, FR-024), the preview state of the changes of US5 to US7:

| Change | Compared before sending |
|---|---|
| run-time data export | the number of matching processes; where INUBIT does not report it, only the inputs |
| resume, delete blocked processes | the ids; above 10,000 the count |
| user or group import | the checksum of the file, and which of its names exist |
| directory synchronisation | login, group, additional groups and roles of every user; a part that cannot be read for all users is named |
| threads, privileged share without root | the new value only (the current one cannot be read) |
| message | subject and text; not the logged-in users, who change all the time (minor finding of `spec-r6`) |
| all messages | the message ids |

## D-15 Backups (FR-018)

**Decision**: `BackupStore` gets `Manifest.Kind.ADMINISTRATION` with `scope` (node, object kind,
name) and the audit id.

| Change | Backup |
|---|---|
| delete, rename, delete a version of a workflow | StartCLI export of its diagram group with the history (`CliExportRunner.exportWorkflowGroupWithHistory`) |
| the same for a module | StartCLI export of the module (`exportModule`); no form with history is recorded (T079) |
| metadata import | `export --exportMetadata` (the whole metadata registry; T039) |
| metadata rename | `export --exportMetadata --exportMetadataNames <name>` (the named registry entry; T039) |
| repository file or directory delete or rename, EDI rule overwrite | `export --exportRepositoryPath` |
| keystore to a module | export of the module |

**Limit (T081, 2026-12-27)**: the history lists the versions (number, user, comment, time, tags), not their
content. The backup taken before one version is deleted therefore does not hold the content of that version;
the preview of T081a says so.

If the backup fails, nothing is sent (FR-018). Retention and sweep are unchanged (30 days, newest
per scope kept). Tag removal and deletion have no backup: they are excluded after T055 (D-18), and
the tag list backup T053 built for them (`BackupStore.writeTagList`, object kind `TAG_LIST`) was
removed with them.

`restore_backup` accepts an `ADMINISTRATION` manifest only on development nodes and only for
workflow and module exports, through the existing import path. Its node rules do not change.
Other administration backups are listed in the result with their path for a manual import.

**Rationale**: reuses the export runners and the manifest. The spec forbids widening
`restore_backup` to other stages.

**Revision 2026-12-22**: the deletion of a user backs up the user's workflows, modules and repository
folder first (`export --exportWorkflowUser`, `--exportModuleUser`, `--exportRepositoryPath`). A cleanup
choice (`userReferences`, `userRepoReferences`) also changes objects of other owners. It is offered only
if L-27 shows that the server can list them; otherwise the choice is refused, because no backup is
possible (FR-018).

## D-16 The server's own access (FR-019, FR-019b)

**Decision**: `application/OwnAccess` reads the login user (`WritePolicy.account`), its group and
additional groups (`user <login>`) and its roles (`finger <login>`). It does so at preview time
and again right before sending. It refuses:

- deleting, regrouping or re-passwording the login user;
- removing one of its groups;
- deleting its primary group or a role it holds;
- removing "CLI login access" from its role (if a change can express that; see L-15).

File imports (`--importUser`, `--importUserGroup`, `--importLDAPDetails`) are parsed
before sending. The file format comes from L-12; an unparsable file is refused. A file that names
the login user, its group or one of its roles is refused, naming which.

`--syncLDAPUsers` is refused unless the login user's record shows an internal user (L-13); when
this cannot be determined, it is refused.

**Rationale**: the spec's rules; reading twice closes the gap between preview and execution.

**Revision 2026-12-22**: adding an additional group to the login user is refused too. FR-019 refuses
regrouping it, and Out of Scope excludes granting it rights (minor finding of `spec-r6`). If its groups or
roles cannot be read, the change is refused. The import of directory server details follows the rule of the
synchronisation. An import file is read by `UserImportFilePort` (adapter), judged by `UserImportCheck`
(application).

**Additional groups that INUBIT does not show** (plan review r7): a missing row counts as "no additional
group" only where a recording showed that INUBIT prints the row for a user who has one (9.0: T024; 8.1:
L-32). Otherwise the additional groups are unknown, and `OwnAccess` refuses every change that depends on
them (D-32). Creating a group or a role with the name of a known group or role of the login user is refused too.
This comparison is an extra guard. The creation does not depend on it: an existing group or role, also an
additional group 8.1 does not show, is protected by the condition of D-32 for `createGroup` and `createRole`.

## D-17 Change locks (edge case "second change")

**Decision**: `application/ChangeLocks` holds a set of keys `node|area|object` (object = name, path,
operation id, or `*` for a bulk action). A key already taken is `PRECONDITION_FAILED`; the key is
released in `finally`. This generalises the key set of `ProcessControlService`.

Every change also runs inside `WriteLock.handOff(permit, …)`, so a version change between
admission and sending refuses it, as for the existing write tools (`WriteRaceToolsTest`).

## D-18 Tags (FR-019a, US4 AS12–AS14)

**Decision** (owner, Question IMC-7, option 3 "rest planned", 2026-11-19, from T055 runs 2–4 on
8.1.17, recorded below): `manage_tags` offers only the active-tag actions, `setActiveTag {user,
tag}` and `removeActiveTag {user}` (`tag --tagSetActive|--tagRemoveActive --tagUser`). Their rows
stay `planned` ("not yet verified"): active tagging is off on the test node, `--tagSetActive`
answered `TagNameWasNotFound` although g1 carried the tag, and `--tagRemoveActive` answered
without text (run 4).

Tag removal is not offered; its rows are excluded on both lines (the 9.0 CLI is the same):

- `removeTag` (`tag --tagRemove`, `tag --tagRepositoryPath`): a group-scoped `--tagRemove` does
  not exist (8.1.17: "tagRepositoryPath is needed", run 2), and the repository-path form cannot be
  previewed or backed up (FR-018): tagging a diagram group tags no repository file (runs 2 and 3),
  so no tagged repository file could be produced to check it, and no StartCLI form that lists the
  tagged repository files is recorded.
- `deleteTag` (`tag --tagDelete`): it acts on the whole owner. `--tagDelete … --tagUser <owner>`
  in one diagram group deleted the tag owner-wide: the other group lost it, and afterwards the tag
  no longer existed (run 3).

`removeTag` and `deleteTag` are unknown actions (the input schema refuses them, the service
answers `INVALID_INPUT`; nothing is read or sent), as `setDebug` of `operate_server` after T054.
`CliCommand.OPTIONS["tag"]` gains only `--tagSetActive` and `--tagRemoveActive`; `--tagDelete`,
`--tagRemove`, `--tagRepositoryPath`, `--tagDiagram` and `--tagWorkflowGroupExclude` are never
admitted (`CliCommandTest`). The removal forms the live check sends are test code only
(`UnlistedTagCommand`). This is the T066 exclusion of the rows `tag --tagDelete`,
`tag --tagRemove` and `tag --tagRepositoryPath`.

Before the decision, T063/T064 built the removal path this check was to open: a preview of the
versions carrying the tag in one diagram group (history export, as `tag_artifacts` reads it) and
the count outside it, a tag list backup (T053: `BackupStore.writeTagList`, object kind
`TAG_LIST`), and a re-read of both. All of it, the tag list backup included, was removed with the
decision; `TaggedVersion` stays as test code of the live check only. The records below keep what
the path was built on.

**Port (T063)**: `TagAdministrationPort`, in the 8.1 port set (9.0 reuses it) as
`V81TagAdministrationAdapter` with `CliTagAdminRunner`, capability `TAG_ADMINISTRATION` (StartCLI,
"not yet verified"; T055 did not verify it, decision above). The port holds the active tag only:
its read, set and removal. Until L-4 these are assumptions:
- the active tag is read with `user '<user>'` in a session, the recorded rows plus a RECONSTRUCTED
  row `Active tag <tag>` (fixture `admin-tags-user-active-tag-reconstructed`); without it the user
  has none. The export by tag also holds `usertags.xml` with an `ActiveTag` element (empty in
  `export_release.zip`), a possible other source for L-4 to check;
- a tag form is done when StartCLI exits with 0 without `n-NOK`, as `tag --tagMove` (`tag_ok`).

**Recorded in T055 run 1 (2026-11-19, 8.1.17)**: the `user '<login>'` session for the profile
account (no active tag set) answers in the recorded session form (preamble, `CLI|<user>@<host>>
user '<login>'`, the rows `User name`, `User group`, `Super group` in CRLF with trailing spaces, a
`\r` line, `CLI|<user>@<host>> exit`) with **no `Active tag` row**, so the user has none; the
process exits with **1** although no command was refused (fixture
`admin-tags-user-no-active-tag-session`). Each earlier 8.1 session with exit 1 had a command that
failed: `admin-settings-session` (T014) three answered `EXECUTION ERROR`, `admin-users-session`
(T028: `-who`, `-nwho`) and `admin-model-session` (US3: `fetchXSLT1.0`) answered
`Command not found.`, so their exit 1 was read as caused by those. `CliTagAdminRunner.activeTag`
judged the session like `CliSettingsRunner` (an exit code other than 0 fails unless a block starts
with `EXECUTION ERROR`) and threw `UNEXPECTED_RESPONSE`; it now judges a session that ran to its
`exit` prompt (one block per command, empty `exit` block) by its block alone and fails on the exit
code only for a session cut off before it or with output after it. Login failure, cut output,
`EXECUTION ERROR` (`NOT_FOUND`) and unknown rows still fail. The `Active tag <tag>` row stays
RECONSTRUCTED until a user with an active tag is recorded.

**Recorded in T055 run 2 (2026-11-19, 8.1.17)**:
- `tag --tagMove <tag> --tagWorkflowGroup <g> --tagWorkflowType technical --tagUser <owner>`
  exits with 0 and prints no result line, and tags the group's workflow **and the modules it
  uses** (the history export of the group shows the workflow version and one version of each
  module carrying the tag: g1 a workflow and 2 modules, g2 a workflow and 3 modules). The owner's
  export by the tag held no repository file with the tag.
- `tag --tagRemove <tag> --tagWorkflowGroup <g> --tagWorkflowType technical` exits with 1:
  `EXECUTION ERROR` / `Internal INUBIT error!` / `Insufficient options provided for action remove
  tag: tagRepositoryPath is needed`. `--tagRemove` works only with `--tagRepositoryPath`, so
  `removeTag` takes only `{repositoryPath}`.
- `tag --tagDelete <tag> --tagWorkflowGroup <g> --tagWorkflowType technical` (no `--tagUser`)
  exits with 1: `EXECUTION ERROR` / `Internal INUBIT error!` / `Missing user name.`. `deleteTag`
  in a diagram group therefore sends `--tagUser <inventory.owner>`, the owner the preview, backup
  and re-read read. `--tagDelete` with `--tagRepositoryPath` sends no `--tagUser` (the spike saw
  StartCLI refuse `--tagUser` with `--tagRepositoryPath`); not recorded yet.
- Whether `--tagDelete … --tagUser <owner>` in g1 leaves the tag in g2 (and on modules g2 shares)
  is still open: the next run starts from this state (the tag on both test groups) with the
  approved list `W15,X1,X2,W17,W18` (docs/live-tests.md "Tags of L-4").

**Recorded in T055 run 3 (2026-11-19, 8.1.17)**, list `W15,X1,X2,W17,W18` from the tag on both
test groups:
- No repository file carried the tag (`tag --tagMove` with a group tagged the workflow and its
  modules only), so W15 had no folder; the repository-path forms are still not exercised.
- `tag --tagDelete <tag> --tagWorkflowGroup <g1> --tagWorkflowType technical --tagUser <owner>`
  exits with 0 and deletes the tag **owner-wide**: g2 lost it too, and afterwards StartCLI
  answers that the specified tag does not exist. `deleteTag` in a diagram group is not limited to
  its scope, so it is excluded (decision above).
- W17 `tag --tagSetActive <tag> --tagUser <user>` then found no tag: `EXECUTION ERROR`,
  `TagNameWasNotFound`. The active-tag pair is still open; run 4 sends it while g1 carries the tag,
  with the approved list `S1,W17,W18,X1` (docs/live-tests.md "The active-tag pair (run 4)"). The
  owner says active tagging is not enabled on the test node, so INUBIT's refusal of W17/W18 is
  recorded as their answer, not a stop.

**Recorded in T055 run 4 (2026-11-19, 8.1.17)**, list `S1,W17,W18,X1` from a tag on nothing: S1
tagged g1; W17 `tag --tagSetActive <tag> --tagUser <user>` was refused with `TagNameWasNotFound`
although g1 carried the tag (active tagging is off on the test node); W18 `tag --tagRemoveActive
--tagUser <user>` exited with 0 without text; X1 deleted the tag, and the server was left clean.
The active-tag pair is not verified on this node, so its rows stay `planned` (decision above).

**Follow-up, not fixed in T055**: `CliUserRunner.session` and `CliSettingsRunner.session` still use
the old rule (their `commandRefused` looks only for `EXECUTION ERROR`). On a real 8.1.17 session in
which no command is refused (`read_users` with only `user`/`finger`; `get_server_settings` without
the root-only reads) they will most likely fail the same way with `UNEXPECTED_RESPONSE`.

The removed removal path read the versions in a diagram group from the group's history export of
the owner, and the count outside it from the owner's export by the tag (`--exportTag`, feature 005
D-4: no check-in comment is appended, unlike an owner-wide history export), fixed to technical
diagram groups. For a repository path no form that lists the tagged repository files with their
versions was recorded (candidate `export --exportRepositoryPath <path> --exportTag <tag>`, reading
`tagName` and `version` of each file's metadata, spike-development-deployment "Tags"); the live
check could not exercise it, because no repository file carried the tag. StartCLI's help says
`--tagDelete` "Removes the tag from diagram, modules and repository if it is available" and
`--tagRemove` "Removes the tag only from repository" (`win_help.stdout`).

**Service and tool (T064, after the decision)**: `TagAdministrationService` and `manage_tags`
take `setActiveTag` and `removeActiveTag` only; any other action is `INVALID_INPUT` before
anything is read, audited `REFUSED`. The gate refuses each action while its rows are not
`reachable`. The preview names the user's current and requested active tag (no backup: an active
tag is a setting of the user, FR-018), and the result re-reads it. Lock (D-17):
`node|OPERATION|activeTag:<user>`.

## D-19 Secret rules for configuration, modules and users (FR-010)

**Decision**: the feature-018 rules move from `adapter/archive/v81/PartnerSecretRules` into a
public `domain/model/SecretRules`:

- `isSecretName(String)`;
- `isSecretValue(type, encryptedFlag, value)`;
- key-material detection through `KeyMaterial`.

`PartnerSecretRules` delegates to it and its tests stay unchanged. The configuration JSON, module
properties and user records are walked leaf by leaf; a leaf is masked when its name or path, its
`encrypted` flag or its value matches. Results carry `maskedCount`. `ResultMapper` scrubs known
values again.

A module property value that is shown goes through `SecretTextMasker` before it is bounded, so a
credential inside the text (`;password=…` or `?password=…` in a JDBC `dbURL`) becomes its
`${secret:…}` placeholder while the rest stays; such a property is not masked as a whole and does
not count in `maskedCount` (T040 review round 1). Each line of a library list (`library --list
--type`) that is taken for a file name goes through the same `SecretTextMasker` first; a line it
changed is still listed, with the placeholder (T043 round 2).

**Rationale**: FR-010 asks for one rule. The 018 rules are the strictest ones the project has.

## D-20 Users and logins read (US2, FR-011)

**Decision**:

- **Listing**: `GET /user/users?type=processEngineUser` gives the logins, sorted by login and paged
  with `offset` / `limit` (≤ 25). The parser reads only `id` and `type`; `email`, `firstName` and
  `lastName` are dropped while parsing (FR-011, SC-005). For the logins of the page one session
  (D-7) runs `user <login>` (groups) and `finger <login>` (roles).
- **One user**: the same session, plus `email` from `finger` / REST. An account state is reported
  only if INUBIT shows one (L-6).
- **Logins**: one client run, `startcli.sh … --who <url>`, a StartCLI run of its own (T028a).
  `--nwho` is not run: it counts every connected system, not users; owner decision 2026-11-13,
  row `covered:read_users` (the `logins` page `total` is the number of logged-in users). Neither
  is a session command: in the session 8.1 answers `Command not found.`, and `--execCommand -who`
  fails because the client takes `-who` as its own option (T028). `CliSessionCommand.SESSION_OPTIONS` therefore admits neither form; the
  coverage entries keep their keys `-who` / `-nwho`. `--who` shows no login time, only an idle
  time per row (see "Live recording T028a").
- **Messages**: `msglist`, then `msgread <id>`, each in script mode as a client run of its own (`CliCommand`; T028
  ran `msglist` in this form). The text is masked and limited to `ItemBounds.MAX_ITEM_CHARS`. A message goes to
  logged-in users, so it is open whether a later run still lists it once the session that received it has ended:
  L-35, recorded in LS-7 in the same form.

The spec's "cursor" (US2 AS1) is the project's `nextOffset`, the paging form of every other tool.

**Rationale**: REST has no groups or roles; one session per page keeps one JVM start per page.
The logins cost one JVM start per form, because the 8.1 client offers them only as its own options.

## D-21 Model details and file-producing reads (US3, FR-012)

**Decision** (after the 8.1 recording T039; see "Live recording T039" and "Decided after T039"):

- **`read_model_details` actions**:
  - `module`: `GET /model/nodeByModel/{diagram}/{moduleId}` on 8.1 and 9.0.
    - The answer is XML, also for Accept JSON: root `ns4:Node` (`name`, `type`, `id`, optional
      `parentId`), `ns4:Connection targetId= id=` per outgoing connection, then
      `ns2:Properties` with `ns2:Property name= type=` and the value as text.
      `ModuleDetailXmlParser` reads it with the hardening of `XmlSupport`.
    - A property is masked by D-19 when its name is a secret name or its `type` is `Password`
      (also when its value is empty); key material is masked by value.
    - An unknown id is a `500` `text/html` status page whose `@Start@…@End@` message says that
      the module could not be found: `NOT_FOUND`. Any other answer is `UNEXPECTED_RESPONSE` with
      a masked, bounded excerpt.
  - `GET /model/nodeByName/{diagram}/{module}` is not offered: `404` on 8.1.17 (row
    `excluded:` on 8.1), `undocumented` on 9.0. There is no `moduleName` input.
  - `libraries`: `library --list --type driver|plugin`. Only the empty answer is recorded; each
    non-empty line is read as one file name, and the result says that the row format is not
    verified (`rowFormatVerified: false`) until L-21 records a listed library (T082, after the
    test upload; the parser follows in T083).
  - Not built in US3 (owner decision 2026-11-14); the rows stay `planned`:
    - `metadata` (`GET /process/metadata/{name}`): no positive answer recorded, L-19;
    - `checkIsConnector` (`GET /isconnector?…type=validateWorkflow`): the profile's Basic auth
      gets `401`, L-20.

    If L-19 or L-20 records a working form, T046b / T046c build the action; otherwise T104
    applies the fallback.
- **`export_archives` new optional `content`**:
  - `workflows` is the default and today's behaviour.
  - `ownerWithoutGroups` with `excludeGroups[1..20]` gives one archive of the owner's technical
    workflows only (owner decision 2026-11-14): `export --exportWorkflowUser '<owner>'
    --exportWorkflowType 'technical' --exportWorkflowGroup '' --exportWorkflowGroupExclude
    '<g1,…>' --exportFile '<zip>'`.
    Without the type and the empty group INUBIT answers `2-NOK: Missing export option.` It needs
    `acknowledgeClearTextSecrets` like today (the module files hold clear-text secrets).
  - `metadata` exports the metadata registry: `export --exportMetadata`, and with the optional
    `metadataNames[1..50]` also `--exportMetadataNames <n1,…>` (comma separated) for the named
    registry entries only. The names are metadata names, not workflow names; INUBIT accepts names
    that do not exist. T039 recorded the list unquoted (`--exportMetadataNames Example1,Example2`);
    the server sends it single-quoted like every other value (`'Example1,Example2'`, R-11), the
    form the group exclusion list was recorded with. The quoted metadata form is confirmed on
    9.0.10 (T039a: `--exportMetadataNames 'Example1,Example2'` → `1-OK: Metadata Names exported
    successfully.`); on 8.1 only the unquoted form is recorded.
  - The schema uses `if`/`then` per `content`; `diagramGroup` is required only for `workflows`.
  - The check-in comment trace of StartCLI exports is named in the description (FR-008).
- **`xslt10Report` is not offered** (L-7 fallback): `fetchXSLT1.0` does not exist on 8.1.17
  (`Command not found.`). Its rows are `excluded:command not found on INUBIT 8.1.17` on 8.1. On
  9.0 the command is absent too (T039a, "Live recording T039a": `Command not found.` on 9.0.10),
  so its 9.0 rows are `excluded:command not found on INUBIT 9.0.10` and T046d does not apply.
- **`find_processes` `userColumn`** (`ps -u`, L-8, owner decisions 2026-11-14):
  - optional integer `1..5`; the result shows that one user-defined Queue Manager column;
  - the values come from the REST `queueLog` rows that `find_processes` already reads: the field
    `userDefined<i>` of each row (as `read_queue_entry` reads `userDefined1..5` through
    `QueueEntryRowParser`). No StartCLI run and no join: StartCLI `ps -u` shows the same data cut
    to 15 characters, so its row is `covered:find_processes` (REST first, D-6, Principle V);
  - the value is not cut to StartCLI's 15 characters; it is bounded and masked like the other
    texts of the row (`QueueLogRowParser`: 200 characters with the truncation marker, then the
    row size bound; FR-010);
  - the T039 `ps -u` fixtures stay as the recording that justifies the coverage state;
  - the gate: `VersionGate.admitOption` admits `userColumn` when the row `CLI ps -u` is
    `Covered("find_processes")` or `Reachable` for the node's line (`InterfaceCoverage.servedBy`);
    a missing line (6.1) or `planned` gives `UNSUPPORTED_VERSION` "not yet verified". The
    existing `admitCall` treats `Covered` as "not sent by this server" and is not used here;
  - the row `ps -u` is `covered:find_processes` on 8.1; 9.0 stays `planned` ("not yet
    verified") until the US3 9.0 follow-up flips it (T046a, on the recorded 9.0 row
    `fixtures/queue-entry/v9_0/error_entry.rows.json`); the flip admits 9.0 without a code
    change. 6.1 gets nothing new.

**Rationale**: the recording settles the answer forms; only recorded forms are parsed (FR-025).
The two REST reads without a working form stay planned rather than guessed.

## D-22 Operating a server (US4)

**Decision**: `operate_server` actions:

| Action | Command | Notes |
|---|---|---|
| `setMaintenance` | `maintenance on\|off [-eq true\|false]` | `-eq` only with `on`; the state is read before and after with `maintenance -s` |
| `setReadiness` | `POST /ready/{on\|off}` | before and after from `GET /ready`; the preview carries the vendor sentence on maintenance mode; `off` is answered 503 `No Service.` when it succeeds (T054) |
| `setTrace` | `trace on\|off` | before and after from `/system/info` `TracingIsActive` |
| `setTraceLevel` | `trace -l <level>` | levels from the vendor's fixed list, L-3; before and after from `/system/info` `TracingLevel` (T054) |
| `triggerMidnightTask` | `triggerMidnightTask` | the configured start time is shown if `GET /configurations` holds it |
| `deleteErrorProcesses` | `processdelete error` | set and re-read by D-14; INUBIT's answer names no count (T054) |

`setDebug` (`debug on|off`) was removed after T054 (L-3): the command has no observable server
effect, and its row is excluded (D-2, owner decision 2026-11-18).

`CliCommand.OPTIONS["trace"]` keeps `--download` (feature 021) and gains `on`, `off` and `-l`. The
`trace --download` path stays a separate builder method.

Implemented in T056: every operation form is its own factory method of `CliCommand`
(`maintenance`, `maintenanceState`, `maintenanceSwitch`, `traceSwitch`, `traceLevel`,
`triggerMidnightTask`, `processDeleteError`), never built option by option and never combined
with `--download`. `OPTIONS` lists the forms as the coverage list writes them (`trace on|off`,
`trace -l`, `maintenance -s`, `maintenance on|off`, `maintenance -eq true|false`,
`triggerMidnightTask`, `processdelete error`), so check 1 of the coverage list sees them.
`debugSwitch` and the `debug` entry were removed after T054.

**Trace levels**: `TraceLevel` holds `error|warn|info|debug`, the vendor list of T056, sent in
lower case. L-3 (T054) could not record the list: `trace --help` is no option on 8.1.17 (exit 1,
`Unrecognized option: --help`). `trace -l debug` and `trace -l info` were recorded, and
`/system/info` reports the level as `TracingLevel` (`debug`, `info`); `error` and `warn` stay the
vendor list.

**Answer forms (recorded, T054)**: `CliOperationRunner` runs each form once in script mode (the
changes inside `WriteLock.handOff`) and reads its answer with a parser of the recorded 8.1.17 form;
any other answer is `UNEXPECTED_RESPONSE`, never guessed:

| Form | Answer (after the client's preamble), exit 0 |
|---|---|
| `maintenance -s` | one line `on` or `off` |
| `maintenance on -eq false`, `maintenance off` | `Updated Successfully` |
| `trace on`, `trace off` | no text |
| `trace -l <level>` | `Successfully changed level to <LEVEL>` (upper case, e.g. `DEBUG`) |
| `triggerMidnightTask` | no text; `MidnightTaskTriggerTime` of `/configurations` stays as it was |
| `processdelete error` | `Process with status [error] has been deleted.`, no count |

Not used by `operate_server`: `maintenance` without option answers the cluster node table and
`Cluster maintenance mode is currently off.`; `trace` answers `Trace is currently on.`. The switch
answers name no state, so the result's state after the change is always the re-read (FR-024).
Fixtures `fixtures/v8_1/cli/admin-operate-*` (recorded T054, neutralized).

The readiness switch is `RestEndpoint.READY_SWITCH`, `POST /ready/{status}` as the coverage list
writes it. On 8.1.17 `POST /ready/on` answers 200 `{"status":"READY","message":"Ready to serve."}`;
`POST /ready/off` answers **503** although the switch takes effect, with and without maintenance
mode (the body's message `No Service.`; `GET /ready` then answers 503
`{"status":"NOT READY","message":"No Service."}` and stays so after `maintenance off` until
`POST /ready/on`; in maintenance mode `GET /ready` answers 503 with the message
`No Service - Maintenance mode active.`). The live test kept only the client's excerpt of that
body, `No Service.`, which is the JSON `message` or the whole body; the fixture
`rest/admin-operate-ready-off-reconstructed` reconstructs a JSON envelope from the `GET /ready` and
`POST /ready/on` answers. Until a live run records the full body, the write request of `off`
accepts a 503 as the switch done in every form that matches the recording: the plain text
`No Service.`, a JSON `message` `No Service.`, or a JSON `status` `NOT READY` without a message.
Any other 503 is `UNEXPECTED_RESPONSE`, the maintenance message
`No Service - Maintenance mode active.` and proxy or HTML pages included, and every other non-2xx
keeps the REST client's error.

Concurrent `POST /log/queueLog` reads (the `find_processes` query) can be answered HTTP 500
`MonitoringLockedByOtherClient` ("Cannot request data because monitoring is locked by other
client", T054). Since the fix of 2026-11-27 the log queries of one node wait for each other
across calls (`InubitHttpClient.oneLogQueryAtATime`), and a refusal because another client of the
same user holds the lock is retried four times (0.25, 0.5, 1, 2 s) before it fails with
`UNEXPECTED_RESPONSE`.

Switching maintenance off uses StartCLI over the SOAP servlet, which the vendor does not list
among the answers blocked in maintenance mode (L-2). The read before the change accepts
`MAINTENANCE_MODE` from REST as "on".

**Version gate in maintenance mode** (Decided in T059 round 2, execution agent): on
`versionLine: AUTO`, the write re-detection reads REST `GET /system/info`, which answers 503 in
maintenance mode. When that detection failed with `MAINTENANCE_MODE`, `setMaintenance` with
`on: false`, and no other action or error code, is judged on the node's last detected or observed
version, however old, under every other gate rule (`VersionGate.admitCall(…, leavingMaintenance)`);
if no version of the node was ever known, it is refused `UNSUPPORTED_VERSION` with the next step
to pin `versionLine` for the node.

**Port (T058)**: `ServerOperationPort`, in the 8.1 port set (9.0 reuses it) as
`V81ServerOperationAdapter`, capability `SERVER_OPERATION` (REST and StartCLI, "not yet verified"
until T054; supported on 8.1 since the contract tests T066, `OperateV81ContractTest`, which flip the
operate rows to `reachable:operate_server/<action>` on 8.1; 9.0 stays "not yet verified", its rows
`planned` with `waits` `9.0-followup`). The states before and after come from the port
(`maintenance -s`) and from `MonitoringPort`, the source of `get_health`: readiness `GET /ready`,
trace on/off `tracingEnabled` and the trace level `TracingLevel` of `/system/info` (a value outside
`TraceLevel` is shown as unknown), maintenance `healthcheck`. `POST /ready/{status}` is handed off
under the node's write lock like the StartCLI writes
(`InubitHttpClient.post(…, WritePermit, WriteLock, acceptedStatuses)`, `sendAsync` inside the
hand-off, the answer awaited outside); of its answer only the 503 of `off` is read, as above. The
set of `processdelete error` is the `find_processes` query of state `ERROR`, 1,000 rows per request
up to 10,000 rows, its ids and workflows distinct and sorted; with more rows the count only (D-14).

## D-23 Settings changes (US6, settings area)

**Decision**: `change_server_settings` actions:

| Action | Command | Check |
|---|---|---|
| `setWorkflowThreads` | `threads setNumberOfWorkflowThreads n` | 1 … the licensed threads from `/metrics` (`licensedThreads`, the source `get_health` uses), fallback `GET /license` when `/metrics` is not licensed; refused otherwise |
| `setPrivilegedShare` | `privilegedWorkflows setThreadsPercentage p` | 0 … 99, as documented |
| `setDbConnectionTolerance` | `dbconnectiontolerance set …` | fault threshold, drop rate, drop interval as positive whole numbers and a percentage (FR-020); limits from L-34 (L-5 recorded only the output of `show`) |
| `changeConfiguration` | `PUT /configurations` | `changes[1..20]` of `{path, value \| secretEntry}`; only the changed settings are sent, never the document read before (revision below, L-11) |
| `uploadLicense` | `PUT /license` | multipart `licenseFile` |
| `setBackupStartOption` | `--backupFile`, `--backupRepository` | settings area; arguments and checks per L-16; the action is offered only when its rows are `reachable`, and the rows are excluded if L-16 fails |

Every result says whether a restart is needed: threads and the privileged share always need one
(vendor), other settings per L-11.

The `SeverConfiguration` root key of the documented GET answer (sic) and `ServerConfiguration` of
PUT are both accepted by the parser. The PUT uses the root key that GET returned.

**Revision 2026-12-22**, `changeConfiguration` sends only the changed settings, never the document it
read. Two facts decide this:

- the vendor's PUT example holds eight settings and answers "Deployed properties count: 8", so a partial
  document is the documented use;
- the recorded GET answer holds values that are not settings but Java object texts
  (`PortalDeployment/Tasklists`: `org.dom4j.tree.DefaultElement@…`) and clear-text passwords. Sending the
  document back would destroy the first and move the second.

LS-4 checks that the other settings stay unchanged, first for a top-level setting, then for a nested one.
The fallbacks are in `live-checks.md`. Sending the full document is not one of them.

**From path and value to the document** (plan review r8). `ConfigurationPatch` (`adapter/rest/v81`) builds the
partial document from the document just read, before masking:

- **Path**: the form the read shows, a JSON pointer with `~0` and `~1` below the section name. The recorded
  answers hold keys such as `application/wsdl+xml`, which the read shows as `application~1wsdl+xml`. The path is
  resolved against the document; the sent document holds the original key and only the objects on the way to it.
- **Type**: the JSON type of the current value is kept. The recorded answers mix numbers
  (`TracingMaxBackupIndex`: 50) and texts that hold digits (`AlarmSystemInterval`: "120") or `False`; a changed type could
  make the setting unreadable for INUBIT. A value that does not fit is refused; `null` has no type and is refused.
- **Lists**: an element of a list is refused, and so is a whole list. Both recorded versions hold 14 lists (TLS
  versions, ciphers, cluster nodes). A partial document with one element could replace the list, and sending the
  whole list would change elements the operator did not confirm. The description points to the Workbench.

**Alternatives** for lists: a named check with one element (rejected: the risk of a cut-off SSH or TLS setting is
not worth it, and US6 AS6 asks for settings, not for list elements).

Without INUBIT's root user the current thread number and share cannot be read (T014). The new value can
still be set if L-26 shows that INUBIT accepts it (US6 AS18, AS19).

## D-24 Objects and libraries (US6)

**Decision**: `administer_objects` actions:

- **Objects area**:
  - `deleteWorkflow {name[, version]}` → `DELETE /diagrams/{name}` or `/diagrams/{name}/version/{n}`;
  - `deleteModule {name[, version]}` → `DELETE /modules?moduleName=` or
    `/modules/{id}/version/{n}`, with the id from the inventory;
  - `deleteRepositoryPath` → `DELETE /repository`;
  - `rename` (kind workflow, module, metadata, file or directory) → `rename --rename…`, names
    checked as in data-model.md `RenameRequest`;
  - `importMetadata` → `import --importMetadata <upload>`;
  - `startIsConnector` → `POST /isconnector`, `planned` until L-14.
- **Libraries area**:
  - `uploadLibrary` → `PUT /libraries`;
  - `deleteLibrary` → `DELETE /libraries/{name}`;
  - `deleteAllLibraries {type}` → `library --deleteAll --type`;
  - `registerPlugin` / `deregisterPlugin` → `plugin --register|--deregister`, with the arguments
    the vendor documents;
  - `deployEdiRules` → `PUT /edirules`;
  - `deployKeys` → `PUT /keys` with `privateKeyPassword` from `secretEntry` (multipart field over
    TLS, never logged).

The preview of a delete names the users of the object as far as the inventory can read them
(`list_inventory`, `get_inventory_item`).

The version deletions (`…/version/{n}`) are offered because the coverage list must give every
documented entry a state, and they need no protection beyond the objects area and the backup.

**Revision 2026-12-22**:

- `deleteWorkflow` and `deleteModule` take exactly one of `version` and `allVersions: true` (US6 AS2,
  AS17). The vendor refuses the first, the latest and the active version and offers the version endpoints
  from 8.1.6 on; the server refuses both cases before any call.
- `uploadLibrary` says whether a file of that name exists and is replaced without a backup;
  `deleteLibrary` is not offered until the list format is recorded; the `startIsConnector` preview names
  workflow, owner, connector and file and says that the workflow runs at once (minor findings of
  `spec-r6`, stricter reading).
- `plugin --icon` is not offered: it is a file path on the host of the command. The row is excluded.
- `rename` of a repository file or directory takes the full path and a new name without a path (vendor). The
  new name follows the name pattern: `.` and `..` and a leading `-` are refused, because StartCLI could read them
  as a path or an option, and no other command of this server could address such an object.

## D-25 User administration (US7)

**Decision**: `administer_users` actions:

- `createUser` (`create -cu` with group, role, optional `secretEntry` for `--password`; always in
  session form, with and without a password; LS-5 records only this form). A login that exists already is refused:
  INUBIT's answer for it is not documented, and an existing user must not be changed by a creation;
- `createGroup` (`-cug` with parent) and `createRole` (`-cur --basedon`);
- `setGroups`, `addGroups`, `removeGroups` (`user --set…|--add…|--remove…`);
- `setPassword` (`passwd --password`, session form);
- `deleteUser` (`DELETE /user/users/{name}` with both reference choices required; the result
  re-reads the list, because INUBIT always answers 200);
- `deleteGroup` (`delete --deleteUserGroup`);
- `importUsers`, `importGroups`, `importLdapDetails` (file from an upload folder, D-16);
- `syncLdapUsers`;
- `sendMessage` (`msgsend -s <subject> <text>`, session form, limits of FR-020, quoting per D-33) and `deleteMessage` (`msgdel <id>`).

Group lists for `--set…` are joined with commas, as documented. Each name is checked against the
user-name pattern, which excludes commas.

**Revision 2026-12-22**, corrected after the StartCLI help and the vendor page:

- `--overwriteUserRoles` is not an import of its own. It takes `true` or `false` and belongs to
  `--importUser <parent group>` and `--importUserGroup <parent group>`. The actions are therefore
  `importUsers` and `importGroups`, both with the required fields `parentGroup` and `overwriteRoles`
  (US7 AS11). `overwriteRoles` as an action is dropped.
- The vendor calls every option of `create -cu` but `--processrole` mandatory, so `email` and `role` are
  required. L-18 shows whether `--password` may be left out.
- `deleteAllMessages` (`msgdel -a`) is a bulk change over the listed messages. `msgsend -f` is excluded: it
  reads a file on the StartCLI client.
- `passwd --encryptedPassword` is excluded (FR-022). `create -o` and `passwd` without an option are
  interactive only.
- `deleteGroup` is refused for a group with members, subgroups or owned objects (AS14).

## D-26 Versions, recordings and live checks (FR-025, FR-026)

**Decision**: every row of the coverage list starts `planned` for 8.1 and 9.0, or `undocumented`
for a version the vendor does not document. It becomes `reachable` only in the commit that adds
the neutralized recording of that version (fixtures `src/test/resources/fixtures/{v8_1,v9_0}/
{cli,rest}/admin-<entry>.*` with `.origin`, through `tools/neutralize.py` and the 9.0 catalogue).

State-changing commands are recorded only on a non-production server, after the operator has
approved the command (FR-026, `quickstart.md`). The 9.0 recordings wait for the decision on the
changed certificate of the 9.0 test server (feature 021).

## D-27 Delivery (FR-004)

**Decision**: US1 to US4 were delivered as one pull request per story. US5 to US7 are delivered as ten
mandates (plan.md "Mandates"), one branch from `main` and one pull request each, merged in order.

- Mandate A carries the `administration` block and the unknown outcome.
- Mandate B carries uploads, secret entries and the REST write methods. It offers no tool; it is
  separate because it is the security-relevant input path and needs a review of its own.
- US5 and US6 are added to `delivered-stories` by their last mandate. US7 is added in T104, because the
  coverage check allows no `planned` row once every story is delivered.

Each mandate updates `docs/tools.md`, `docs/setup.md`, the research note, the coverage list and
`CHANGELOG.md` (FR-027).

## D-28 Live checks as sets with an Owner action

**Decision**: the live checks of US5 to US7 are eight sets, LS-1 to LS-8, in
[live-checks.md](live-checks.md), with exact commands, undo, question and fallback. LS-9 holds L-4 and
L-19, still open from US4 and US3, and the smoke steps of the last mandate. Each set is one Owner action card and
blocks its mandate.

**Rationale**: US4 showed that recordings change the design (T054: `debug` excluded; T055: tag removal
excluded). Building parsers and services before the recording would be thrown away. APEX P2-15 wants the
checks that settle known unknowns first.

**Alternatives**: offline work on reconstructed output first, recording later (the way of the first plan:
faster start, but the reconstructed forms of T054 and T055 were wrong in several places).

## D-29 Unknown outcome (edge case "gets no answer in time", FR-023, FR-024)

**Decision**: the new outcome `UNKNOWN` in `ChangeOutcome` and `AuditOutcome`, used by the tools of US5 to
US7. `SendFailure` maps the error of a sent change:

| Error of the send | Outcome |
|---|---|
| a refusal before contact, or a connection that was never opened | `FAILED` |
| INUBIT answered with a refusal (`AUTH_FAILED`, `FORBIDDEN`, `NOT_FOUND`, `MAINTENANCE_MODE`, or an `InubitRefusal`) | `FAILED` |
| `TIMEOUT`, a connection that broke after sending, an answer the parser does not know (every other `UNEXPECTED_RESPONSE`), an unexpected error | `UNKNOWN` |

**Refusal or unreadable answer** (plan review r10). Both can arrive as a 200 answer with an error text, or as a StartCLI
block that starts with `EXECUTION ERROR`, and the error code alone does not tell them apart. The adapter or runner that
knows the command decides: only a refusal text its live set recorded for that endpoint or command becomes
`domain/model/InubitRefusal`, a `ToolErrorException` of its own type (like `InubitHttpClient.EndpointMissing`) with the
code `UNEXPECTED_RESPONSE` and the masked text. `SendFailure` looks at the type first, then at the code. The type must
survive on the way there (plan review r11): the StartCLI runners rebuild every error as a plain `ToolErrorException` to add
the node (`failed(e.error())`). `InubitRefusal` therefore has a `withNode` of its own and overrides `withWarnings`, both
returning an `InubitRefusal` (like `ContactedException`), and a runner that catches one adds the node with it instead of
rebuilding the error. Every other
error text stays a plain `UNEXPECTED_RESPONSE` and gives `UNKNOWN`, because INUBIT may have changed something before it
failed. No new error code is needed.

A failure before INUBIT was reached is told apart by a type too: a runner throws
`domain/model/NotConnectedException` (a wait for a login, the pin check, a login that cannot connect),
and `SendFailure` maps it to `FAILED`, whatever its code.

After `UNKNOWN` the state is read again where a read exists. The result names that read, or says that there
is none. The server never sends the change again. For a run-time data export the text of US5 AS13
applies, with the way to find the operation id that L-22 showed.

`operate_server` and `manage_tags` keep `FAILED` as today (the edge case names US5 to US7; SC-009).

**Alternatives**: keeping `FAILED` with a warning text (an agent acts on the outcome field and would
repeat the call before the state is clarified).

## D-30 Refused configuration settings (FR-019)

**Decision**: `ProtectedSettings` refuses a change of these settings of `ServerConfiguration` (names from
the recorded 8.1 answer). `/**` means the whole section.

| Setting | Why |
|---|---|
| `UserClientPortFilter`, `UserClientPortAllowed` | the ports clients may use |
| `LDAPProperties/**`, `KeycloakProperties/**` | authentication and automatic synchronisation of users |
| `UserFailedLoginLimit`, `UserInactiveLock`, `UserInactiveLockLimit`, `UserInactiveDeletion`, `UserInactiveDeletionLimit`, `UserPasswordTimeout`, `UserPasswordTimeoutValue` | can lock, delete or expire the login user |
| `ServerMaintenanceMode`, `NodeMaintenanceModeMap/**` | REST answers 503; `operate_server` does this |
| `PrivilegedWorkflowThreadsPercentage`, `PrivilegedWorkflowThreadsAbsolute`, `PrivilegedWorkflowThreadsSelectionType` | an action of its own with a limit: `setPrivilegedShare`, 0 … 99 (US6 AS11) |
| `SchedulerThreadsCount` | probably the number of workflow threads: `setWorkflowThreads`, limited by the license (US6 AS5) |
| `ExecuteQueuedProcesses` | probably the value of `maintenance -eq`: `operate_server` (`setMaintenance` with `executeQueued`) |
| `TracingIsActive`, `TracingLevel` | an action of its own: `operate_server` (`setTrace`, `setTraceLevel`) |

**Settings with an action of their own** (plan review r9). The list holds two kinds of settings: those that can cut off
the server's own access (FR-019), and those another action changes. `changeConfiguration` checks a number only for its
JSON type, so it would accept a privileged share of 120 or more threads than licensed (FR-020). It therefore refuses
these settings, and the error names the action to use. An absolute number of privileged threads is not offered by any
action (the documented command sets a percentage); the error says so and points to the Workbench.

`SchedulerThreadsCount` is 401 in the recorded 8.1 configuration, and `NumberSchedulerThreads` of `/system/info` is 401
as well. No document says that it is the value `threads setNumberOfWorkflowThreads` changes. LS-4 step 2a reads it after
that command. The setting is refused in every case; the answer decides only the text of the error. `GUIThreadsCount` is
not a workflow thread number and stays changeable.

`ExecuteQueuedProcesses` is `false` in both recorded configurations. By its name it is the value `maintenance -eq` sets;
no document says so, and the error says that this is not verified. `setMaintenance` takes `executeQueued` only when it
switches the maintenance mode on; to change the setting alone, the error points to the Workbench.

**Alternative**: the same limits inside `changeConfiguration` (rejected: two ways to one setting, with the license read
and the restart notice built twice).

The port and the TLS protocol of REST and StartCLI are not in this configuration; they are in the web
server's files, which no tool of this feature changes. The recorded 9.0 answer holds the same
names; T090 tests the list against both fixtures. For every other setting the preview carries the warning of US6 AS6.

## D-31 IMC-12 (sessions with exit code 1)

**Decision**: fixed in mandate E, before its first change method (T087a), unless IMC-12 is released before. Mandate E is
the first one that needs it: on 8.1 the preview and the re-read of `setDbConnectionTolerance` (US6 AS13) are a session
with `dbconnectiontolerance show` alone. Such a session is complete, has no refused command and can still end with exit
code 1; today `CliSettingsRunner` takes that for a failure. The previews and re-reads of US7 (mandates F to H) use the
same sessions through `CliUserRunner`. Mandates A to D start no such session. The session runs of `CliUserAdministrationRunner`
(F and H) judge a session by the same rule. The spec names only US7; it allows the fix before that story, so it does not
change. The pattern exists in `CliTagAdminRunner` (`ranToExit`).

## D-32 Reading groups and roles (US7 AS9 to AS11, AS14)

**Facts**: INUBIT documents no command that lists groups or roles. Recorded are only the rows of
`user <login>` (main group, its parent group, on 9.0 also additional groups) and the roles of
`finger <login>`. A group without members and a role nobody holds are therefore not visible, and on 8.1 it is
open whether additional groups are shown at all.

**Decision**: three named checks in LS-5: L-30 (is there a group list with parent groups), L-31 (is there a
role list), L-32 (does `user <login>` on 8.1 show additional groups). What each action needs:

| Action | Needs | Without it |
|---|---|---|
| `createGroup` | L-30 for the re-read; INUBIT refuses an existing name (LS-5 step 1), or L-30 to check the name | re-read missing: offered, the result says that the group could not be read back, and why (FR-024); neither refusal nor list: not offered. It does not need L-32 |
| `createRole` | L-31 for the re-read; INUBIT refuses an existing name (LS-5 step 1), or L-31 to check the name | the same with the role list |
| `setGroups`, `addGroups`, `removeGroups` | L-32 | not offered on 8.1 (the preview could not show the groups before) |
| `deleteGroup` | L-30 (subgroups, parent) and L-32 (members) | not offered |
| `importUsers`, `importGroups` | L-30, L-31 (new or existing) and L-32 (the login user's groups) | not offered |
| `syncLdapUsers` | L-32 | offered; preview and result name the additional groups as not compared (FR-017) |

"Not offered" means that the coverage rows become `excluded:cannot be made safe: <reason>` (FR-002). Members
of a group come from `user <login>` of every login of `GET /user/users`, in sessions of 25.
`UserAdministrationPort.additionalGroupsShown()` tells `OwnAccess` which case applies to the server. `read_users`
stays as it is: it already leaves the field out when INUBIT prints no row.

**Alternatives**: deriving the group and role lists from the user records (rejected: a group without
members or an unassigned role would be reported as new, and `deleteGroup` would miss empty subgroups).

## D-33 Free text of a message (US7 AS8, FR-020)

**Decision**:

- `subject` and `text` have one rule: their length and no control characters. An apostrophe, a quotation
  mark, a backslash and a leading `-` are allowed, because FR-020 forbids only control characters.
- `msgsend` is sent as a line of the stdin session (D-7), not as an argument of the client. The text then
  never reaches a process list or the Windows batch file of the client.
- Only `msgsend` uses the session. `msglist`, `msgread` and `msgdel` carry no free text and run in script mode (D-20);
  LS-7 records every command in the form in which it is sent.
- `CliSessionCommand` gets one method for this command that quotes both values. The quoting form is the one
  L-33 records in LS-7; it is not guessed from other shells.
- If no form carries every allowed text unchanged, `sendMessage` is not offered, its rows stay `planned`,
  and a Question card goes to the Product Engineer: refusing some characters would narrow FR-020, and that
  is a spec change.
- On Windows, `CliRunner` already refuses non-ASCII passwords, because it is not known whether they reach StartCLI
  unchanged. The same holds for a subject or text with a non-ASCII character until L-33 was recorded with a
  Windows client: refused before any call as not yet verified there. This is the rule of FR-025 for an unverified
  environment, not a narrower rule for the text; on macOS and Linux nothing changes.

**Rationale**: with a wrong quoting form, an apostrophe ends the argument and the rest of the text is read as
further command input.

**Alternatives**: refusing `'` in the subject only (first plan; the text had the same gap); replacing the
apostrophe by a similar character (changes what the operator confirmed).

## D-34 Recipients in the preview of a message (US7 AS8, plan review r11)

**Facts**: a message goes to everyone logged in, and the preview must name them. The only source is `--who`. On 8.1 it
listed StartCLI's own connection as a `Toolset` row; no Workbench login was recorded, and it is open whether the name in
parentheses is the INUBIT login or the operating-system user (T028a). On 9.0 it listed no login at all, and no Workbench
was connected (T028b).

**Decision**: `sendMessage` is offered on a version only if L-36 showed there that `--who` lists a Workbench login by its
INUBIT login. L-36 is answered per version, in step 0 of LS-7 and again on 9.0 as the first command of LS-8. Mandate H
builds the action only after a yes on 8.1; for a yes on 9.0 alone see "Yes on 9.0 only" below.

| L-36 | `sendMessage` | View `logins` of `read_users` |
|---|---|---|
| Workbench login listed with the INUBIT login | offered; on 9.0 only if mandate H built it, else a Question card first | 8.1: as today. 9.0: offered, the row `-who` becomes `reachable:read_users/logins` |
| not listed | not offered, row `msgsend -s` `excluded:cannot be made safe: INUBIT does not list who is logged in` | 8.1: offered as today, its description says that Workbench logins are not listed. 9.0: refused as today |
| could not be checked (no Workbench login on a test system) | not offered, row `msgsend -s` `excluded:could not be checked: no Workbench login on a test system` | as today on both versions |
| listed, but with another name than the INUBIT login | not offered, the same reason | 8.1: offered as today, its description says what the name is. 9.0: refused; the reason in the row `-who` names what was found |

- The action declares two entries, `msgsend -s` and `-who` (`ActionSpec.callEntries`). The gate then refuses it before any
  call on every version whose row `-who` is not reachable, which on 9.0 is so until L-36 is recorded.
- `UserMessageService` reads the logins with `UserDirectoryPort.loggedIn()` for the preview. If that read fails, there is no
  preview, no confirmation code and no message; the error names the read. An empty list is shown as "no login is
  listed", never left out.
- On 9.0 StartCLI's own connection is not listed. The preview then says that the list leaves out the login of this call.
- The names are not part of the confirmation (D-14), because logins change all the time.

**Yes on 9.0 only (plan review r12).** If L-36 is answered with yes on 9.0 but not on 8.1, mandate H has not built
`sendMessage`. Mandate I then does not build it on its own: a Question card asks the Product Engineer, with the 9.0
recording of LS-7 as evidence, whether the action is built for 9.0 (in a mandate with its own touch set) or its 9.0 row
is excluded, which FR-002 does not cover today and which is therefore a spec decision. Until the answer the 9.0 row
`msgsend -s` stays `planned` with `waits` `L-36`, and the card blocks mandate J, whose T104 allows no `planned` row. The view `logins` does not wait: mandate I offers it. The same rule holds
for every action or view that A to H left out for its 8.1 answer, above all `importUsers` and `importGroups` (L-30 to
L-32; L-32 is already yes on 9.0). Rejected: building `sendMessage` in H in any case. The action would then stand in the
code without a version that offers it if 9.0 also says no, and LS-7 would send the messages of L-33 on 8.1 for nothing.

**The view `logins` on 9.0.** The owner decided on 2026-11-14 to refuse it, because the listing showed no client connection
at all. If L-36 shows a Workbench login on 9.0, that reason is gone, and FR-002 leaves no other one for an exclusion.
`WhoParser` then takes the column widths from the header line instead of fixed ones (64 on 8.1, 65 on 9.0, "Live
recording T024/T028b").

**Alternatives**: a preview that says the recipients are unknown (rejected: it deviates from US7 AS8 and would need a spec
change; option C of IMC-61, not chosen); all users of `GET /user/users` as possible recipients (rejected: it names people
who get no message).

## Live checks

The table names each check. For the checks of US5 to US7 the fallback stands only in
[live-checks.md](live-checks.md), in the set named here.

Each check runs on a non-production server of 8.1 and of 9.0. Read checks need no approval; a
check marked (W) changes the server and runs only after the operator's approval for that command
(FR-026).

| Id | Check | If it fails |
|---|---|---|
| L-1 | Stdin session on 8.1/9.0: prompt format, command echo, `exit` | D-7 fallback: password commands excluded, user pages of 10 |
| L-2 (W) | `maintenance on/off`, `-s`, `-eq`; StartCLI and `POST /ready` while maintenance is on | readiness during maintenance reported as not switchable |
| L-3 (W) | `trace on/off`, `trace -l` levels, `debug on/off` outputs | entry excluded with the reason found (T054: `debug on\|off` excluded, no observable server effect) |
| L-4 (W) | `tag --tagRemove/--tagDelete` with a group or path scope: is another group's tag kept? The active-tag pair `--tagSetActive/--tagRemoveActive` on a node with active tagging | `removeTag` / `deleteTag` excluded (acts on the whole owner) (T055: `deleteTag` acts on the whole owner, `removeTag` exists only for a repository path that cannot be backed up; both excluded, IMC-7); no node with active tagging: `setActiveTag` / `removeActiveTag` not offered, rows `excluded:` with an FR-002 reason, applied in T104 |
| L-5 | Output of `threads`, `privilegedWorkflows`, `dbconnectiontolerance show`, `license -td`, `date` | parser per recorded form |
| L-6 | `user <name>`, `finger`, `-who`, `GET /user/users`: fields, account state | no account state in the result |
| L-7 | `fetchXSLT1.0 -ef`: where the file is written (8.1: the command does not exist, T039; 9.0 open, T039a) | entry excluded (file on the INUBIT host, or command not found) |
| L-8 | `ps -u` output (8.1: answered by T039, covered through the REST `queueLog` field `userDefined<i>`; 9.0 open, T039a) | `covered` by `find_processes`, or excluded |
| L-9 | Can the number of processes a run-time export filter matches be read before the export? (8.1: no way found, T069) | LS-1 |
| L-10 (W) | `process export <name>`, `validateExport`, `import` with a bare file name (8.1: `validateExport` reads the file on the StartCLI client; `import` not run, T069) | LS-1 |
| L-11 (W) | `GET`/`PUT /configurations`: root key, partial document, restart notice | LS-2 (deletes), LS-4 (configuration) |
| L-12 | Format of user, group and role import files | LS-6 |
| L-13 | How `finger` / `user` mark a directory-managed user | LS-6 |
| L-14 (W) | `POST /isconnector` payload from the documentation, with the authentication L-20 finds (else the profile's) | LS-2 |
| L-15 | Whether a role change can remove "CLI login access" through these commands | LS-5 |
| L-16 | `--backupFile`, `--backupRepository` usage text | LS-4 |
| L-17 | `msglist` and `msgread` with a message present: row format; does `msgread` mark the message as read? | LS-7 |
| L-18 (W) | `create -cu` without `--password`: what INUBIT sets | LS-5 |
| L-19 | `GET /process/metadata/{name}` for a workflow that has metadata (positive answer: media type, shape, secret values) | `metadata` not offered; the row `excluded:cannot be built from the documentation: answer form not recordable` (FR-002); applied in Phase 10 (T104) at the latest; a working form is built in T046b |
| L-20 | Authentication of `GET /isconnector`: which user store or credential form INUBIT accepts (the profile's Basic auth gets `401` on 8.1.17) | `checkIsConnector` not offered; the row `excluded:cannot be built from the documentation: authentication not documented` (FR-002); applied in Phase 10 (T104) at the latest; a working form is built in T046c |
| L-21 | `library --list --type driver\|plugin` on a server with an uploaded driver and plug-in: the row format (recorded in T082 after `PUT /libraries`) | LS-3 |
| L-22 (W) | How can the operation id of a run-time data export or import be found without INUBIT's answer (archive, server log, queue log, `listBlocked`)? (8.1: trace log and `archive.properties`, T069) | LS-1 |
| L-23 (W) | What does `process export` do with an existing archive name? (8.1: overwrites it without a notice, T069) | LS-1 |
| L-24 (W) | Does INUBIT update references when an object is renamed? | LS-2 |
| L-25 (W) | What do `PUT /libraries` and `PUT /edirules` do with an existing name, and where is the rule file written? | LS-3 |
| L-26 (W) | Does INUBIT accept `threads set…` and `privilegedWorkflows set…` from a login other than root? | LS-4 |
| L-27 (W) | What happens to owned and to only modified objects of a deleted user, for each reference choice? Can the server list them? | LS-5 |
| L-28 (W) | Is a password of `create -cu` or `passwd` in a session visible in the process list, the echo or the trace log? | LS-5 |
| L-29 (W) | Who receives `msgsend`, with and without a recipient, and whose messages does `msgdel -a` delete? | LS-7 |
| L-30 (W) | Is there a command that lists all user groups with their parent group, also groups without members? | LS-5 |
| L-31 (W) | Is there a command that lists all roles, also roles nobody holds? | LS-5 |
| L-32 (W) | Does `user <login>` on 8.1 show the additional groups of a user who has some (9.0: yes, T024)? | LS-5 |
| L-33 (W) | Which quoting form carries an apostrophe, a quotation mark, a backslash, a leading `-` and a non-ASCII letter unchanged through `msgsend` in a session? | LS-7 |
| L-34 | Arguments of `dbconnectiontolerance set` and the documented limits of its three values | LS-4 |
| L-35 (W) | Is a message still listed by a later StartCLI run after the session that received it has ended, or only while another session of the recipient is open? | LS-7 |
| L-36 | Does `--who` list a login of the Workbench as a `Toolset` row, and is the name in parentheses the INUBIT login or the operating-system user? Open on 8.1 (T028a: only StartCLI's own connection, both names equal) and on 9.0 (T028b: no login at all) | LS-7, on 9.0 first in LS-8 |

L-9 to L-18 and L-21 to L-36 are recorded as the sets LS-1 to LS-7, L-20 with LS-2, L-4 and L-19 with LS-9 (D-28).

## Live recording T014 (8.1, 2026-11-13)

Read-only recordings on an 8.1.17 development server with the profile's account, which is not the
INUBIT root user: one stdin session with the seven US1 reads and `exit`, the same seven reads once
each in script mode, `GET /license` and `GET /configurations`. Fixtures:
`fixtures/v8_1/cli/admin-settings-*` and `fixtures/v8_1/rest/admin-license.*`,
`admin-configurations.*` (neutralization in `fixtures/v8_1/cli/README.md`).

**L-1 (stdin session on 8.1): works.**

- Without `--execCommand`, the 8.1 client reads the password line from stdin and then one command
  per line; the whole input can be written up front (as `CliRunner.stdinBytes` does).
- Before the first command, stdout holds the client's lines: `JAVA_HOME is set`,
  `Connecting as '<user>' to <cliUrl> with hostname verification OFF` (session only, script mode
  does not print it), `Password: ` followed by a line break (LF, no CR), the hostname-verification warning, an
  empty line, `Connection to inubit Process Engine 8.1.17 established.`, `<TAB> shows command
  list` and `[COMMAND] with option -h or --help shows help for this command` (CRLF).
- Each command is echoed as `CLI|<user>@<host>> <command>` (LF), where `<host>` is the server's
  host name, not the node name of the profile. The answer follows up to the next echo; most
  answer lines end in CRLF. The echo is the only block separator.
- The session was ended with `exit`; its echo `CLI|<user>@<host>> exit` is the last line. A
  session without `exit` was not tried; the runner always ends the session with
  `CliSessionCommand.EXIT`, so the question does not affect the design.
- A refused command does not end the session: the session answers `EXECUTION ERROR` and the
  reason (no stack trace, unlike script mode) and goes on with the next command; the exit code
  of the whole session is then 1. stderr holds only the JVM's `Picked up JAVA_TOOL_OPTIONS` line.
- The output was English with `-Duser.language=en -Duser.country=US`; another locale was not
  recorded.

**L-5 (output forms).**

| Command | Answer (script mode; the session block is the same unless noted) |
|---|---|
| `threads showNumberOfWorkflowThreads` | refused for a non-root account (below) |
| `privilegedWorkflows showThreadsPercentage` | refused for a non-root account |
| `privilegedWorkflows showWorkflowList` | refused for a non-root account |
| `dbconnectiontolerance show` | `Error level: \t\t<n>%`, an empty line, `Fault threshold: \t<n>`, `Drop rate: \t\t<n>%`, `Drop interval (s): \t<n> seconds`; label and value are separated by tabs (one or two), not by a single space as in the reconstructed case. Script mode ends with an empty line, the session block with a line holding only `\r` |
| `date` | `Fri Nov 13 05:52:06 CET 2026`: Java `Date.toString` in the server's time zone |
| `license -td` | a bare integer: the days until the license expires |
| `license -ts` | a bare integer: the seconds until the license expires (it fell by about the elapsed time between the session and the script run) |

- Refusal in script mode: an `ERROR <time> [main] CLI ERROR` record, the line
  `com.inubit.ibis.utils.InubitException: @Start@IError@@@Internal INUBIT error!@End@@Start@Only
  root user can use this command.@@@Only root user can use this command.@End@`, the stack trace,
  then `EXECUTION ERROR`, `Internal INUBIT error!`, `Only root user can use this command.`; exit 1.
- The days of `license -td` (rounded up from `license -ts`) count to a date exactly one month
  after the `ExpirationDate` of `GET /license`. The cause is not known (a month offset in the
  client's calculation is possible); the fixtures keep this relation.

**L-11, read part (`GET /configurations`).**

- The root key is `ServerConfiguration`. The vendor documentation (and the reconstructed case)
  spell it `SeverConfiguration`.
- No leaf has a sibling `type` or `encrypted` field, and the answer holds no secret leaf at all:
  no password field of the proxy, SMTP, LDAP or portal sections appears, and
  `ProcessUserImTenantAdminCredentials` is an empty object. The secret rules still apply; the
  fixture plants three test secrets (two by name, one by path).
- The body is one compact JSON line without a trailing line break. Values mix types: some numbers
  are JSON numbers, others strings (`"25"`, `"100MB"`); lists occur (`ClusterKnownNodes`, SSH
  algorithm lists).
- Some values are Java `toString` output rather than data (`org.dom4j.tree.DefaultElement@…
  [Element: <Tasklists …/>]`, dates as `Sat Oct 31 00:00:00 CET 2026`).
- `NodeMaintenanceModeMap` uses the cluster node names as keys and `ClusterKnownNodes` lists host
  names, so both are server identifiers.
- The answer's content type is `application/json;charset=UTF-8`.

**`GET /license`.** `200` with `text/xml;charset=UTF-8` (not `application/xml`). Root `<license>`
with `LicenseInformation` (`Version` = edition, `CustomerNumber`, `CompanyName`, `ContactPerson`,
`Comment`, `keytype`, `RequestID`, `KeyID`, `LicenseGenerationDate` as `dd.MM.yyyy`,
`SystemID`), `inubit` (`AllowedIPs`, `AllowedMACs/MAC`, `LicenseType` with `ExpirationDate` as
`yyyy-MM-dd`, `Version`, `ConnectorsCount`, `MaxUserCount`, `ConcurrentPortalUser`,
`ThreadCount`, `RuntimeLicense`, `ServiceContract`, `ClientServerMode`; `Features` with
`UserManagement` and `Plugins type="…"` lists of `Plugin`) and an XML-DSig `Signature` whose
base64 values are broken by `&#xD;` and a line break. None of the element names of the
reconstructed case (`licensee`, `expiryDate`, `licensedThreads`) exist.

**Owner decision (2026-11-13).** The profile account is kept; only the refusal is recorded. The
three root-only reads (`threads showNumberOfWorkflowThreads`, `privilegedWorkflows
showThreadsPercentage`, `privilegedWorkflows showWorkflowList`) cannot be recorded with the
profile account. T025 sets their coverage rows to `excluded:needs the INUBIT root user`, and
`get_server_settings` reports those parts unavailable with that reason.

**Applied in T025.** `CliSessionParser.STANDARD` drops the echoed command after each prompt and
accepts the echoed `exit`; `CliSettingsRunner` reads a session that exits with 1 block by block
when a block starts with `EXECUTION ERROR` (a refused command costs only its part); the
`dbconnectiontolerance show` parser accepts the tabs; `LicenseXmlParser` reads
`inubit/LicenseType/ExpirationDate`, `inubit/LicenseType/ThreadCount` and
`LicenseInformation/CompanyName`; `ConfigurationJsonParser` takes `ServerConfiguration` first and
still accepts `SeverConfiguration`. The parts `threads` and `privilegedWorkflows` and their
parsers stay: the parts and their entries stay declared in `ServerSettingsService.SPEC`, which is
where the gate's reason "excluded for INUBIT 8.1: needs the INUBIT root user" comes from, and the
runner reads every declared StartCLI part a coverage list admits. Their `*-reconstructed` fixtures
stay SYNTHETIC; the other `*-reconstructed` cases of US1 are replaced by the recordings. The
refusal for a missing "CLI login access" right is still not recorded (the profile's account has
the right), so `CliOutputClassifier.MISSING_CLI_RIGHT` stays SYNTHETIC.

## Live recording T028 (8.1, 2026-11-13)

Read-only recordings on the same 8.1.17 development server and account as T014: `GET
/user/users?type=processEngineUser`, one stdin session with `user '<login>'` and `finger '<login>'`
for three logins of that list (the profile's account, the first other login with a hyphen, the
first other login with an underscore), `-who`, `-nwho`, `msglist` and `exit`, and the same commands
once each in script mode. Script-mode `msglist` ran first: the session's input is written up
front, so the message id had to be known before the session. Fixtures:
`fixtures/v8_1/cli/admin-users-*` and `fixtures/v8_1/rest/admin-users.*` (neutralization in
`fixtures/v8_1/cli/README.md`). 9.0 was not recorded: the approval covered the 8.1 server
only.

**L-6 (fields, account state): no account state anywhere.**

- `GET /user/users`: `200`, `application/xml;charset=UTF-8`, one line without a trailing line
  break. Root `UserList` in the default namespace `inubit.com/ibis/external/user`, with an unused
  `xmlns:ns2="inubit.com/ibis/external/base"`; the feature-004 recording of the same endpoint had
  `ns2:UserList` with `ns2` bound to the user namespace. Same namespace URI, different prefixes:
  a reader that ignores prefixes reads both. `UserListXmlParser` (T030) matches local names only,
  as `XmlSupport` does everywhere: the endpoint is fixed and only `id` and `type` are read. Each `User` has `id`, `email`,
  `type="ProcessEngineUser"` and, for 26 of 58, `firstName` and `lastName`; no state, group or
  role attribute. The list is not sorted by `id`.
- `user '<login>'`: three rows, `User name`, `User group` (one group) and `Super group` (the
  parent group). Labels are padded to 13 characters, values to the longest value plus one space.
  No row for additional groups appeared; whether one appears for a user with additional groups
  was not recorded (none of the three has one, or the command does not show them). No roles.
- `finger '<login>'`: `Login: ` with the login padded to 15 characters, then `Name: <last name>,
  <first name>` only if the user has both names (the user without names in the REST list has no
  `Name:`); `Email: ` (the same value as the REST `email`); `Role: <role>`, one line per user in
  all three recordings. Whether several roles give several lines was not recorded. Neither
  `finger` nor `user` shows a locked, disabled or directory-managed state (L-13 not answered).
- Single-quoted logins with a hyphen or an underscore work in both modes.
- Line ends: in the session every answer line ends in CRLF and the `user` block ends with an
  empty `\r` line; in script mode the last line of `finger` ends in LF only and the `user` block
  ends with an empty LF line.

**`-who`, `-nwho`: not session commands on 8.1.**

- In the session both answer `Command not found.` (CRLF); the session goes on, and its exit code
  is 1 although no other command failed: an unknown command counts as a failure like a refused
  one (T014).
- In script mode `--execCommand -who` (and `-nwho`) fails before connecting: the client's option
  parser takes `-who` as its own option, so `--execCommand` has no argument: `EXECUTION ERROR`,
  `Missing argument for option: execCommand`, exit 1, no `Password:` line.
- The client's help, `startcli.sh -h` (no server contact), lists `--who` ("List logged in
  users") and `--nwho` ("Number logged in users") as options of the client itself, beside `--maintenance` and `-x`. The logins are
  therefore read with `startcli.sh … --who <url>` as a run of its own, neither in the session nor
  with `--execCommand`. That form was not part of the approval and was not run: L-6 stays open
  for the logins (the output of `--who` and `--nwho` is unknown), and D-20's "logins: `-who`" in
  the session does not work as planned on 8.1.

**L-17 (`msgread`): still open.** `msglist` showed no message for the profile's account in both
modes: only the header `ID   Subject … Sender … Date` (columns 5, 40 and 15 characters wide,
CRLF) and an empty line. `msgread` was skipped, so whether it marks a message as read, and the
row layout of `msglist`, are not recorded.

## Live recording T028a (8.1, 2026-11-13)

Read-only recordings on the same 8.1.17 development server and account as T028, approved by the
owner on 2026-11-13: one client run each of `startcli.sh -u <user> --trustStoreFilePath <store>
--disableHostNameVerification --who <cliUrl>` and the same with `--nwho`, the password on stdin.
Fixtures: `fixtures/v8_1/cli/admin-users-who.*` and `admin-users-nwho.*` (neutralization in
`fixtures/v8_1/cli/README.md`). 9.0 was not recorded.

**L-6 (logins): answered for 8.1.**

- Both forms ask for the password like script mode and print the script-mode preamble:
  `JAVA_HOME is set`, `Password: ` followed by a line break, the hostname-verification warning
  (LF). No `Connecting as` line and no `Connection to inubit Process Engine … established.` line.
  stderr holds only the JVM's `Picked up JAVA_TOOL_OPTIONS` line. Exit code 0 for both.
- `--who` prints a table, not a list of users: the header `SYSTEM-ID`, `SYSTEM TYPE`, `STATE`,
  `VERSION`, `IDLE`, the first four columns 64, 30, 10 and 15 characters wide, the fifth, `IDLE`, unpadded, header
  and rows ending in CRLF, then an empty line (LF). One row per connected system:
  - the three database connections, `SYSTEM-ID` the JDBC URL, `SYSTEM TYPE` `Log DB
    (PostgreSQL)`, `Repository DB (PostgreSQL)` or `Cache DB (PostgreSQL)`, `VERSION` the JDBC
    driver version;
  - `Portal (BPC)` with its URL, and `Process User Server (inubit)` with an empty `SYSTEM-ID`;
  - one `Toolset` row for the client connection: `SYSTEM-ID` `<client host> (<login>)`, `STATE`
    `OK`, `VERSION` the client's version `8.1.17`. Only this row had a `STATE`.
- No login time and no session data (no session id, no start time). `IDLE` is a duration
  `<hours>:<mm>:<ss>s`; the five system rows showed the same value of several days, the client
  row 2 seconds.
- The user's own login is listed: the run's own connection is the `Toolset` row, with the host the
  client ran on and the profile account in parentheses. No other `Toolset` row appeared, so how
  other Workbench or StartCLI connections look was not recorded. The profile account and the
  operating-system user of the client host have the same name in this recording, so whether the
  parentheses hold the INUBIT login or the client's operating-system user is not settled.
- `--nwho` prints a bare number and a line break (LF): `6`, the number of rows `--who` listed,
  systems included. It is therefore not the number of logged-in users.

**Consequence.** D-20 "Logins" and T032 read the logins with a client run of their own, not in the
session; `CliSessionCommand.SESSION_OPTIONS` stays without `-who` / `-nwho`. The coverage entries
keep their keys `-who` / `-nwho`. How `--who` rows become `LoginEntry` values (only `Toolset`
rows, `since` empty) and what `--nwho` is reported as is left to T031 and T034. Decided in T034
and by the owner (2026-11-13): only `Toolset` rows become `LoginEntry` values; `--nwho` is not run,
and its row is `covered:read_users`.

**Open point (T031).** The JDBC URLs in this recording are 60–62 characters, close to the 64-wide
`SYSTEM-ID` column. How `--who` prints a longer `SYSTEM-ID` (cut, or the row shifted) is not
recorded; `WhoParser` treats such a table as unknown output, so the `logins` view then fails as a
whole. A recording from a server with a longer database URL decides whether the parser can read
the overflow form.

## Live recording T024/T028b (9.0, 2026-11-13)

Read-only recordings on the 9.0.10 test node (non-production) with the profile's account, which is
not the INUBIT root user, approved by the owner on 2026-11-13 after the renewed certificate was
confirmed (the leaf fingerprint was checked against the profile's pin and the trust store before
the first request). StartCLI: the profile's 9.0.10 client on Java 21, against the base URL (no
servlet path, D-3). Every command ran once:

- T024 (the commands of T014): one stdin session with the seven US1 reads and `exit`, the same
  seven reads once each in script mode, `GET /license`, `GET /configurations`;
- T028b (the commands of T028 and T028a): `GET /user/users?type=processEngineUser`, `msglist` in
  script mode, one stdin session with `user '<login>'` and `finger '<login>'` for three logins and
  `msglist`, `exit`, the six `user`/`finger` reads in script mode, and one client run each of
  `startcli.sh … --who <url>` and `--nwho <url>`. No login on the 9.0 node has a hyphen; the
  three logins are the profile's account and the two other logins with an underscore (one with a
  capital initial). `-who`/`-nwho` were not sent in the session or with `--execCommand`: the 9.0
  client's help (`startcli.sh -h`, no server contact) lists `--who` and `--nwho` as client options,
  as on 8.1.

Fixtures: `fixtures/v9_0/cli/admin-settings-*`, `admin-users-*` and `fixtures/v9_0/rest/
admin-license.*`, `admin-configurations.*`, `admin-users.*`, each with `.origin`
(`recorded 2026-11-13 9.0.10 neutralized`) and registered in `V90Cases` and `NOT_RECORDABLE.txt`
(neutralization in `fixtures/v9_0/README.md`). The root-only reads were refused; as decided for
8.1, only the refusal is recorded.

**Differences from 8.1.**

| Aspect | 8.1 (T014, T028, T028a) | 9.0 |
|---|---|---|
| StartCLI address | `<baseUrl>/ibis/servlet/IBISSoapServlet` | `<baseUrl>`; the client prints it as `<baseUrl>?isCli` |
| Session preamble | `JAVA_HOME is set`, `Connecting as '<user>' to <cliUrl> with hostname verification OFF`, `Password: `, the hostname warning, an empty line, `Connection to inubit Process Engine 8.1.17 established.`, two help lines (CRLF) | `JAVA_HOME is set`, the warning, a Netty line `ERROR <time> [main      ] DnsServerAddressStreamProviders Unable to load io.netty.resolver.dns.macos.MacOSDnsServerAddressStreamProvider …` (the client ran on macOS; whether it appears on Linux is not recorded), the warning, `Password: `, the warning, `Connecting as '<user>' to <baseUrl>?isCli` (after the password, without "with hostname verification OFF"), an empty line, `Connection to inubit Process Engine 9.0.10 established.`, two help lines; all LF |
| Script-mode, `--who`, `--nwho` preamble | `JAVA_HOME is set`, `Password: `, the warning | `JAVA_HOME is set`, the warning, the Netty line, the warning, `Password: `, the warning; no `Connecting as` line |
| stderr | only `Picked up JAVA_TOOL_OPTIONS` | the same |
| Echo | `CLI\|<user>@<host>> <command>` (LF), `<host>` the server's host name | the same |
| Settings answers in the session | mostly CRLF | LF |
| End of a script-mode answer | as the session block | one more empty line (LF) after every answer |
| Refusal in the session | `EXECUTION ERROR`, the reason; the session goes on; exit 1 | the same lines (LF); the session goes on; **exit 0**: a refused command no longer sets the exit code |
| Refusal in script mode | `ERROR … CLI ERROR` record, `InubitException: @Start@IError@@@…` line, stack trace, `EXECUTION ERROR`, `Internal INUBIT error!`, `Only root user can use this command.`; exit 1 | `EXECUTION ERROR`, then only the `InubitException: @Start@IError@@@…` line; no record, no stack trace; exit 1 |
| `dbconnectiontolerance show` | labels and tabs as in T014; the session block ends with a `\r` line | the same labels and tabs; the session block ends with an empty line |
| `date`, `license -td`, `license -ts` | `Date.toString`, bare integers | the same; the days still count to one month after `ExpirationDate` |
| `GET /license` | `text/xml;charset=UTF-8`, indented by two spaces | `application/xml;charset=UTF-8`, indented by three; `LicenseInformation` has two new elements, `LicenseName` and `Environment`; otherwise the same elements and signature layout |
| `GET /configurations` | `application/json;charset=UTF-8`, root `ServerConfiguration`, one compact line | content type **`application/xml;charset=UTF-8`** although the request accepts JSON and the body is the same compact JSON line; root `ServerConfiguration`; 255 leaves instead of 276: no `GUIThreadPriority`, `GUIThreadsCount`, `PortalDeployment/AllowGenericProxyUrls`, `SystemProperties/com.sun.xml.ws.transport.http.HttpAdapter.dump`, no `TracingCustom` loggers of the FTP and JMS plugins and ActiveMQ; new `MimetypesFileType/application/json`. Still no `type`/`encrypted` field and no secret leaf (`ProcessUserImTenantAdminCredentials` `{}`) |
| `GET /user/users` | one line, root `UserList` in the default namespace, unused `ns2`, no trailing line break | XML declaration with `standalone="yes"`, root `ns2:UserList` (`ns2` = the user namespace, `ns1` = the base namespace; the feature-004 form), one `ns2:User` per line, trailing line break; the same attributes; two users share one e-mail |
| `user '<login>'` | three rows (CRLF); the session block ends with an empty `\r` line | a fourth row `Additional user group` for a user with an additional group; labels padded to the longest label plus two (13, or 23 with the fourth row), values to the longest value plus one; rows CRLF; the session block ends with an empty LF line |
| `finger '<login>'` | `Login:` padded to 15, `Name:` only with both names, `Email:`, one `Role:` line; every line CRLF in the session, the last LF in script mode | the same lines; the `Role:` line ends in LF in both modes |
| `msglist` without messages | the header (CRLF) and an empty line (`\r` in the session) | the header and an empty line, LF only |
| `--who` | `SYSTEM-ID` column 64 wide; a `Toolset` row for the client's own connection | `SYSTEM-ID` column **65** wide; **no `Toolset` row**: the client's own run is not listed; no row has a `STATE`; the other rows and columns as on 8.1 |
| `--nwho` | `6` | `5`: again the number of rows `--who` lists |
| Exit codes | session 1 (refusals, unknown commands), script reads 0, refusals 1, `--who`/`--nwho` 0 | sessions 0, script reads 0, refusals 1, `--who`/`--nwho` 0 |

**L-1 (stdin session on 9.0): works** as on 8.1: the whole input written up front, one echo per
command, the session ended with `exit`.

**L-5 on 9.0:** the forms of `dbconnectiontolerance show`, `date`, `license -td` and `license -ts`
are those of 8.1; the three root-only reads are refused for a non-root account on 9.0 too.

**L-6 on 9.0.** Fields as on 8.1 (REST `id`, `email`, `type`, names; `user` groups; `finger`
role), plus the `Additional user group` row; no account state anywhere (L-13 still not answered).
Logins: `--who` lists the five systems only. The StartCLI run's own connection does not appear,
so on 9.0 `--who` showed no login at all; whether a Workbench connection appears as a `Toolset`
row on 9.0 is not recorded (none was connected).

**`--who` column width (open point of T028a).** The longest `SYSTEM-ID` was 62 characters on 8.1
and 63 on 9.0, and the column 64 and 65 wide: the column is the longest `SYSTEM-ID` plus two,
not a fixed 64, so a longer database URL widens the column instead of being cut (two
recordings; `SYSTEM TYPE` is 30 in both, its longest value plus two; `STATE` 10 and `VERSION` 15
in both).

**L-17 (`msgread`): still open on 9.0.** `msglist` showed no message for the profile's account in
both modes, so `msgread` was not run.

**For T026 and T037a (not applied here).** The session preamble (Netty line, `Connecting as` after
the password, `?isCli`), the session exit code 0 with refusals, the shorter script-mode refusal,
the extra empty line after script-mode answers, the `application/xml` content type of the JSON
configuration, the `Additional user group` row with its wider label padding, and `--who` without
a `Toolset` row and with a 65-wide first column all meet parsers that were written against the 8.1
recordings (`WhoParser` assumes fixed columns of 64, 30, 10 and 15). The contract tests also meet
the 9.0 license shape (`application/xml`, new `LicenseName` and `Environment`, 3-space indent),
the `/user/users` form (XML declaration, `ns2:UserList`, one user per line; the parsers match
local names) and the 21 configuration leaves 9.0 no longer has.

**Decided in T037a (owner decision 2026-11-14).** On 9.0 the `logins` view is refused, not
answered with an empty page: `--who` lists no `Toolset` row, so the row `-who` is
`excluded:<reason>` for 9.0 (a live check that failed, data-model "Transitions") and the gate
refuses the view with that reason before `--who` runs; `WhoParser` keeps its 8.1 columns. `-nwho`
is `covered:read_users` on 9.0 as on 8.1. The `Additional user group` row is read into
`additionalGroups` (one group per row). `msglist` and `msgread` stay `planned`, waiting for L-17
only.

## Live recording T039 (8.1, 2026-11-14)

Read-only recordings on an 8.1.17 non-production server with the profile's account, which is not
the INUBIT root user, approved by the owner on 2026-11-14. Every command ran once:

- REST: `GET /model/nodeByModel/{d}/{id}` with Accept JSON and with Accept XML for a Database
  Connector module, once for an IS Connector module and once with an unknown id `999999`;
  `GET /model/nodeByName/{d}/{m}` (with and without `?user=`); `GET /process/metadata/{wf}` with
  Accept JSON and XML; `GET /isconnector?workflowName&moduleName&type=validateWorkflow` for an IS
  Connector module and for another module;
- StartCLI in script mode: `library --list --type driver|plugin`; `ps -l 5 -u 1`,
  `ps -a -l 3 -u 1`, `ps -l 5 -u`, `ps -a -l 3 -u 1,2`; `fetchXSLT1.0 -ef xslt10-report.txt`;
  `export --exportMetadata`, `export --exportMetadata --exportMetadataNames Example1,Example2`,
  `export --exportWorkflowGroupExclude` twice (without and with type and group, below), each with
  `--exportFile` into the private recording folder;
- one stdin session with `library --list --type driver|plugin`, `ps -a -l 3 -u 1`,
  `fetchXSLT1.0 -ef xslt10-report.txt` and `exit`, and one with the help of `export`, `library`,
  `ps` and `fetchXSLT1.0`.

Fixtures: `fixtures/v8_1/cli/admin-model-*` and `fixtures/v8_1/rest/admin-model-*`
(neutralization and planted values in `fixtures/v8_1/cli/README.md`). The workflow-group archive
holds clear-text module secrets and is not committed. 9.0 was not recorded.

**Module detail (`GET /model/nodeByModel`): XML, not JSON.**

- `200` with `application/xml;charset=UTF-8` for Accept JSON as well as Accept XML; the two bodies
  are identical. One line without a trailing line break, XML declaration with `standalone="yes"`.
- Root `ns4:Node` with `name`, `type` (`twDatabaseConnector`, `twinubitISConfiguration`), `id`
  and, for the IS Connector module only, `parentId`; namespaces `ns2` =
  `inubit.com/ibis/external/base`, `ns4` = `inubit.com/ibis/external/model`, `ns3` =
  `inubit.com/ibis/external/organigram` (unused).
- Children: `ns4:Connection targetId= id=` (one per outgoing connection), then `ns2:Properties`
  with `ns2:Property name= type=` and the value as text. Types seen: `Boolean`, `Integer`,
  `String`, `Password`. In this recording the order is a fixed head (`SCHEDULER`, `InputConnector`,
  `OutputConnector`, `IsActive`, `ListenerConnector`, `Retry…`, `TimeoutInterval`), then the
  others in ASCII order.
- The Database Connector module has a `Password`-typed property `Password` and the plain `String`
  properties `dbURL`, `user`, `driverClass` and `staticQuery`. All of `Password`, `dbURL`, `user`
  and `driverClass` were empty in the recording (the module uses the IS log database), so whether
  a set password is sent in clear text, encrypted or left out is not recorded. The fixture plants
  a clear-text value (the worst case) and a secret found only by its property name.
- An unknown id gives `500`, `text/html;charset=UTF-8`, Tomcat's "Status page" with the
  message `@Start@The module with the id '<id>' in the model '<wf>'could not be
  found!@@@<same>@End@` (HTML-escaped quotes, no space before `could`) and a timestamp "Please look at inubit system log
  at time stamp : <yyyy-MM-dd HH:mm:ss>".

**`GET /model/nodeByName`: absent on 8.1.17.** `404`, `text/html`, the status page "Not Found" /
"The server has not found anything matching the request URI", with and without `?user=`. The
request named the existing diagram and the name of the module that `nodeByModel` returned, so
the 404 is not a "module not found" (that answer is a `500` with an `@Start@…@End@` message, see
above). The vendor documents the endpoint for 8.1, but this 8.1.17 server does not offer it.

**`GET /process/metadata/{wf}`: no positive answer on this server.** `500`, `text/html`, the
status page with `@Start@Workflow details not found for <wf>@@@<same>@End@`, for Accept JSON and
XML and for every workflow tried (a technical workflow with and without `?user=`, and one BPD). Probably because
the server's metadata registry is empty (the metadata export below) no workflow has metadata; the
parameter form was not varied further. The answer for a workflow with metadata could not be
recorded.

**`GET /isconnector`: the profile's Basic auth is refused.** `401`, `text/plain;charset=UTF-8`,
`Authentication failed. Please check the username and password.` (no line break, no
`WWW-Authenticate` header) for both modules, with the same Basic auth that every other REST call
of the recording accepted. The endpoint uses another authentication (another user store or
another credential form); which one is not known.

**`library --list --type driver|plugin`: empty on this server.** Script mode prints the preamble
and one empty line (LF), the session block is one `\r` line; exit 0. No library was uploaded, so
the row format of a listed library is not recorded.

**L-8 (`ps -u`): answered for 8.1.**

- `ps … -u <index>` adds one column `USER_DEFINED_<index>` after `TAG`. Every column except the
  last is its longest value (or its header) plus two characters wide; the last header has one
  trailing space, its values none; rows CRLF, `Total: <n>` CRLF, then an empty line. With no rows
  the header columns are separated by one space and `Total: 0` follows.
- Both recorded values were cut to 13 characters plus `..` (15 in all); whether shorter values
  are shown whole was not recorded.
- Only a single index works: `-u` without an index (the help: "Leave blank to show all") and a
  list `-u 1,2` are refused with `ERROR … CLI`, `InubitException: …@Start@<message key
  cli.process.option.filter.argument.expression.invalidFilterExpression>@@@Invalid filter
  expression!@End@`, stack trace, `EXECUTION ERROR`, `Internal INUBIT error!`, `Invalid filter expression!`; exit 1.
  The help gives the indices `1..5`.
- `ps -h` also names `-csv` ("Use CSV output format instead of a table").

**L-7 (`fetchXSLT1.0 -ef`): the command does not exist on 8.1.17.** Script mode answers
`ERROR … CLI`, `InubitException: @Start@IError@@@Internal INUBIT error!@End@Command not found.`,
the stack trace, `EXECUTION ERROR`, `Internal INUBIT error!`, `Command not found.` (exit 1); in the
session `Command not found.` and the session goes on (exit 1). `fetchXSLT1.0 -h` gives `Command
not found.` too. The command did not run, so no file was written; where its file would be
written cannot be answered on 8.1.17.

**`export --exportMetadata` exports the metadata registry, not workflow metadata.**

- The help: `--exportMetadata` "Export metadata registry", `--exportMetadataNames <arg>` "Metadata
  names to export, comma separated".
- `export --exportMetadata --exportFile <zip>`: `1-OK: Metadata exported successfully.`, exit 0;
  with `--exportMetadataNames Example1,Example2` added: `1-OK: Metadata Names exported
  successfully.` (names that exist nowhere on the server are accepted). Whether
  `--exportMetadataNames` works without `--exportMetadata` was not tried.
- The archive holds `MetadataRegistry.xml` and `MetadataAllocations.xml` (an XML declaration, an
  empty line and an empty root with `version="4.1"`, as the registry is empty) and a ZIP comment
  in properties form: `#<date>`, `Type=MetadataExport`, `User=<login>`, `Version=6.0.0`,
  `Date=<yyyy-MM-ddTHH\:mm\:ss>`. The names are metadata names (registry entries), not workflow
  names.

**`export --exportWorkflowGroupExclude`.**

- With only `--exportWorkflowUser`, `--exportWorkflowGroupExclude` and `--exportFile`:
  `2-NOK: Missing export option.` in the usual refusal form; exit 1.
- With `--exportWorkflowUser '<owner>' --exportWorkflowType 'technical' --exportWorkflowGroup ''
  --exportWorkflowGroupExclude '<g1,…,g6>' --exportFile '<zip>'` (the help names `""` for
  all groups; `''` was used and works): `1-OK: Workflow group exported successfully.`, exit 0. Six groups joined with commas in one
  single-quoted argument work.
- The archive has the layout of a workflow export: `archive.properties` (`sourceVersion`,
  `operationId`), `Repository.zip`, `workflow/workflow.xml` with one `WorkflowGroup` /
  `WorkflowGroupName` per exported group, `module/module.xml` and the module files. The excluded
  groups are absent, the owner's other groups present. Module files hold clear-text secrets, so
  `acknowledgeClearTextSecrets` stays required.

**Consequences for the plan (decided and applied 2026-11-14, see below).**

| Point | Planned | Recorded on 8.1.17 | Consequence |
|---|---|---|---|
| L-7 `fetchXSLT1.0 -ef` | entry excluded if the file is written on the INUBIT host | the command does not exist | L-7 fallback: `xslt10Report` dropped (T044), the row `excluded:` with a reason such as "command not found on INUBIT 8.1.17" instead of "file written on the INUBIT host"; 9.0 open |
| L-8 `ps -u` | `covered:find_processes` or excluded | one user-defined column per call, only a single index | T045 decides between `covered:find_processes` (with one index `1..5`) and `excluded:<reason>` |
| `nodeByName` | 8.1 only, `moduleName` input | `404` on 8.1.17 | the 8.1 row cannot become `reachable`; `moduleName` would be refused on 8.1 as on 9.0 |
| module detail | `ModuleDetailJsonParser` | XML only | an XML parser over `ns2:Property name/type`, masking by name and by `type="Password"` (D-19) |
| `metadata` action | `GET /process/metadata/{name}` | `500` for every workflow; no positive form | the action's answer shape is unrecorded; the not-found page is the only contract |
| `checkIsConnector` | `GET /isconnector` with the profile's REST auth | `401` | the action cannot work with the profile's credentials; excluded or planned until the authentication is known |
| `export_archives` `metadata` | `workflows[1..50]`, `--exportMetadata` per workflow | a registry export, `--exportMetadataNames` names registry entries | the input becomes optional metadata names, not workflows |
| `ownerWithoutGroups` | `excludeGroups[1..20]` | needs `--exportWorkflowType` and `--exportWorkflowGroup ''` as well | the builder adds both |
| `libraries` | `LibraryListParser` | empty answer only | the row format is unrecorded; the parser knows only "no libraries" |

**Decided after T039 (owner, 2026-11-14).**

1. `ps -u`: `find_processes` gets an optional input `userColumn` (integer `1..5`); the result
   shows that one user-defined column. The values come from the REST `queueLog` field
   `userDefined<i>` (second answer of the same day, below). The row `ps -u` becomes
   `covered:find_processes` on 8.1; 9.0 follows the 9.0 rules (`planned` until recorded).
2. `read_model_details` `metadata` (`GET /process/metadata/{name}`) is not built in US3. The row
   stays `planned` and waits for L-19 (a server where a workflow has metadata). The action stays
   documented as planned.
3. `checkIsConnector` (`GET /isconnector`) is not built in US3. The row stays `planned` and waits
   for L-20 (the authentication of `/isconnector`).
4. `libraries` (`library --list --type driver|plugin`) is built. The empty answer is recorded;
   non-empty lines are read as one file name per line, and the result marks the row format as not
   verified (`rowFormatVerified: false`) until L-21 records a listed library.

The other rows of the table are applied without a decision: `ModuleDetailXmlParser` (masking by
secret name and by `type="Password"`), no `moduleName` input and the 8.1 row of
`GET /model/nodeByName` `excluded:` (9.0 stays `undocumented`), `xslt10Report` dropped (L-7
fallback, 9.0 open), `metadata` export of the registry with optional metadata names, and
`ownerWithoutGroups` with `--exportWorkflowType 'technical'` and `--exportWorkflowGroup ''`.
Spec, plan, data model, contracts, quickstart, D-21 and tasks T040–T047 follow these points.

Decided on the open points found while applying (owner, 2026-11-14, second answer):

5. The `userColumn` values come from the REST `queueLog` field `userDefined<i>`, which the rows
   `find_processes` reads on 8.1 already carry uncut (`fixtures/v8_1/rest/log_queueLog.json`;
   `read_queue_entry` reads them). No StartCLI run, no join by process id; `ps -u` is
   `covered:find_processes` because REST brings the same data (REST first, D-6, Principle V).
6. The 9.0 part of US3 is a follow-up PR after the US3 PR, as for US1 and US2: the US3 PR
   delivers 8.1, and 9.0 stays "not yet verified". Its `planned` 9.0 rows carry the `waits`
   value `9.0-followup` until then (`contracts/coverage-list.md`).
7. `ownerWithoutGroups` exports the owner's technical workflows only
   (`--exportWorkflowType 'technical'`), as recorded.
8. If L-19 or L-20 is not settled before Phase 10, its fallback applies (the row `excluded:`
   with the FR-002 reason "cannot be built from the documentation: answer form not recordable"
   or "…: authentication not documented"), so that no row stays `planned` (SC-001); a working
   form is built in T046b / T046c.

## Live recording T039a (9.0, 2026-11-14)

Read-only recordings on the 9.0.10 test node (non-production) with the profile's account, which is
not the INUBIT root user, approved by the owner on 2026-11-14. StartCLI: the profile's 9.0.10
client on Java 21, against the base URL (D-3). Every command ran once:

- REST: `GET /model/nodeByModel/{d}/{id}` with Accept XML and with Accept `application/json` for
  the Database Connector module of T039, with Accept XML for the IS Connector module of T039 and
  with the unknown id `999999`; `GET /model/nodeByName/{d}/{m}` with the diagram and the name of
  the module `nodeByModel` returned; `GET /process/metadata/{wf}` for that workflow;
  `GET /isconnector?…type=validateWorkflow` once;
- StartCLI in script mode: `library --list --type driver|plugin`; `fetchXSLT1.0 -h`;
  `export --exportMetadata`, `export --exportMetadata --exportMetadataNames 'Example1,Example2'`
  and the T041 form `export --exportWorkflowUser '<owner>' --exportWorkflowType 'technical'
  --exportWorkflowGroup '' --exportWorkflowGroupExclude '<g1,…,g6>'`, each with `--exportFile`
  into the private recording folder;
- one stdin session with `library --list --type driver|plugin`, `fetchXSLT1.0 -h` and `exit`;
- no new `queueLog` recording: the recorded 9.0 row with `userDefined1` set
  (`fixtures/queue-entry/v9_0/error_entry.rows.json`) serves the `userColumn` case (L-8 on 9.0).

Fixtures: `fixtures/v9_0/rest/admin-model-*` and `fixtures/v9_0/cli/admin-model-*`, each with
`.origin` (`recorded 2026-11-14 9.0.10 neutralized`) and registered in `V90Cases` and
`NOT_RECORDABLE.txt` (neutralization and the planted values `synthetic-secret-3901`/`-3902` in
`fixtures/v9_0/README.md`). The workflow-group archive holds clear-text module secrets and is not
committed.

**Differences from 8.1 (T039).**

| Aspect | 8.1.17 (T039) | 9.0.10 |
|---|---|---|
| `nodeByModel`, Accept XML | `200`, `application/xml;charset=UTF-8`, one line without a trailing line break; root `ns4:Node`, `ns2` = base, `ns4` = model, unused `ns3` = organigram | `200`, `application/xml;charset=UTF-8`, indented by four spaces per level, one element per line, trailing line break; root `ns2:Node` with `ns2` = model and `ns1` = base, no `ns3`; the same attributes, connection and property names, types and order (37 properties for the Database Connector module, among them `Password` with type `Password`, empty as on 8.1) |
| `nodeByModel`, Accept JSON | the same XML as for Accept XML | **`406`**, `application/json;charset=UTF-8`, `{"statusCode":406,"message":"The requested media type is not acceptable.","path":…,"timestamp":…}` |
| `nodeByModel`, unknown id | `500`, `text/html`, the status page with `@Start@The module with the id '<id>' in the model '<wf>'could not be found!@@@…@End@` | `500`, `application/xml` (no charset), `<ApiError><statusCode>500</statusCode><message>Error while getting node by model</message><path>…</path><timestamp>…</timestamp></ApiError>` in one line: a **generic** message that does not name the module |
| `nodeByName` | `404`, `text/html` status page "Not Found" | `404`, `application/xml;charset=UTF-8`, `<ApiError>` `Resource Not Found` for an existing diagram and module name: the endpoint does not exist on 9.0.10 either |
| `GET /process/metadata/{wf}` | `500`, `text/html`, `@Start@Workflow details not found for <wf>@@@…@End@` | `500`, `application/xml`, `<ApiError>` `An unexpected error occurred for workflow: <wf>`; the registry is empty here too (metadata export below) |
| `GET /isconnector` | `401`, `text/plain`, `Authentication failed. Please check the username and password.`, no `WWW-Authenticate` | `401`, `application/xml;charset=UTF-8`, `<ApiError>` `Authentication failed: The credentials entered are incorrect.`, with `WWW-Authenticate: Basic realm="inubit REST interface"` (seen in the raw recording, not kept in the fixture), for the Basic auth every other REST call accepts |
| `library --list --type driver\|plugin` | script mode: the preamble and one empty line; session block one `\r` line; exit 0 | script mode: the preamble and two empty lines (the extra 9.0 script-mode line, T024); session block one empty LF line; exit 0. Empty on this node too, so the row format is still unrecorded (L-21) |
| `fetchXSLT1.0` | `Command not found.` (script mode with record and stack trace; exit 1) | **`Command not found.`** too: script mode `fetchXSLT1.0 -h` answers `EXECUTION ERROR` and `InubitException: @Start@IError@@@Internal INUBIT error!@End@Command not found.` (the short 9.0 refusal, T024), exit 1; in the session `Command not found.` and the session goes on |
| `export --exportMetadata` | `1-OK: Metadata exported successfully.`; archive with the two empty registry files and a properties comment | the same answer (and the extra empty line); the same two files, the root without a space before `/>`; the comment keys in the order `Date`, `Type`, `User`, `Version` (8.1: `Date` last), `Version=6.0.0` on both |
| `--exportMetadataNames` | recorded unquoted only (`Example1,Example2`) | recorded **single-quoted** (`'Example1,Example2'`, the form the server sends, R-11): `1-OK: Metadata Names exported successfully.`; names that exist nowhere are accepted |
| `--exportWorkflowGroupExclude` (T041 form) | `1-OK: Workflow group exported successfully.` | the same; the archive again holds clear-text module secrets |
| Exit codes | session 1 (`Command not found.`) | session 0 with the refused command (as in T024) |

**L-7 on 9.0: the command does not exist on 9.0.10.** No file was written, so where it would be
written cannot be answered on 9.0 either; T046d (`xslt10Report` on 9.0) does not apply.

**L-19 and L-20: still open.** The 9.0 metadata registry is empty (the archive above), so no
workflow has metadata to read; `/isconnector` refuses the profile's Basic auth on 9.0 as on 8.1
(the raw answer named the realm `inubit REST interface`, not kept in the fixture; which credential store or form the endpoint
expects is still not known).

**Consequences for T046a (not applied here; the decisions are T046a's).**

- Module detail on 9.0: only the XML form answers; Accept JSON gets `406`. The adapter already
  asks for XML; `ModuleDetailXmlParser` matches local names, so the other prefixes and the
  indentation should parse (to be shown by `ModelDetailsV90ContractTest`).
- Unknown module id on 9.0: a `500` `ApiError` with the generic text `Error while getting node by
  model`. It does not say that the module is missing, so `NOT_FOUND` cannot be told apart from
  any other `500` of this endpoint by its text; whether 9.0 maps it to `NOT_FOUND` or to
  `UNEXPECTED_RESPONSE` (masked, bounded excerpt) is T046a's decision.
- `GET /model/nodeByName`: `404` `ApiError` on 9.0.10, so the 9.0 row can leave `undocumented`
  with the same reason as on 8.1 (absent, `404`).
- `fetchXSLT1.0` and `fetchXSLT1.0 --exportFilename` on 9.0:
  `excluded:command not found on INUBIT 9.0.10` (the reason T039a names for "command absent").
- `libraries`: the empty answer on 9.0 (two empty lines in script mode) is the only recorded form;
  `rowFormatVerified: false` as on 8.1.
- `export_archives` `metadata`: the quoted `--exportMetadataNames` form the server sends is
  confirmed on 9.0; `ownerWithoutGroups` works on 9.0 in the T041 form.
- `ps -u` on 9.0: no StartCLI recording needed; the `userColumn` case uses
  `fixtures/queue-entry/v9_0/error_entry.rows.json`.
- `GET /process/metadata/{name}` (L-19) and `GET /isconnector` (L-20) stay `planned` on 9.0.

## Live recording T069 (8.1, 2026-12-23)

Live set LS-1 on an INUBIT 8.1.17 development node (non-production), StartCLI 8.1.17 in script mode
from another computer than the INUBIT host, with the profile's account. The owner approved the reads
as a set and each changing command with its own line. Test data: a throw-away workflow that sets the
variable `l22Key`, the name typed for the user-defined Queue Manager column 3, and then waits; two
processes with the value `l22test`, one with `l22other`. Each command ran once.

| Step | Command | Answer (after the usual preamble) | Exit | Fixture `admin-runtime-…` |
|---|---|---|---|---|
| 1 | `process --help` | `Unrecognized option: --help`, although the vendor page names it | 1 | `help-refused` |
| 2 | `process export l22a.zip --excludeModel --filterExpression 'l22Key=l22test'` | `Runtime data export was successful! …`, `cluster:`, `node:`, `file path:`, `Operation ID is: <uuid>`; no number of processes | 0 | `export` |
| 3 | `process listBlocked <op>` | `Processes currently blocked:` and one process id per line | 0 | `list-blocked` |
| 4 | `process validateExport l22a.zip` | `The export archive file could not be found in path specified.` | 1 | `validate-name-not-found` |
| 4 | the same with the `file path` step 2 printed | the same refusal | 1 | `validate-server-path-not-found` |
| 4 (added) | the same with the path of a copy on the StartCLI computer | `Archive source version: 8.1.17`, `Validation Errors:`, one line per process | **0** | `validate-problems` |
| 5 | `process resume <op>` | `Resume of processes successful`; no number | 0 | `resume` |
| 6 | the command of step 2 again, the archive exists, two new processes | the same answer as step 2 with a new operation id, no notice | 0 | `export-existing-name` |
| 7 | `process import …` | **not run**, see below | | |
| 8 | `process listBlocked <unknown uuid>` | `There are no blocked processes for operation ID <uuid>.` | 1 | `list-blocked-unknown` |
| 8 | `process import l22missing.zip` | **not run** | | |
| 9 | `process deleteBlocked <op>` | `Deleting blocked processes successful for operation id: <uuid>`; no number | 0 | `delete-blocked` |

**L-9: no way found to count the matches before the export.** There is no usage text (step 1) and the
export answer has no number. The fallback applies: the preview says that the number is unknown.
`listBlocked` gives the number after the export.

**L-10: `validateExport` reads the archive on the computer StartCLI runs on**, not on the INUBIT host.
A bare name and the server's absolute path are not found; the path of a local copy is. This
contradicts D-4 (the archive never passes through the MCP machine). For `import` it is **not
recorded**: the owner left step 7 out because of the archive's content (below). By the rule of
`live-checks.md`, `validate` and `import` are not offered until the Question card is answered.

**L-22: the operation id is in two places.** The trace log has, at level INFO, `RuntimeDataServiceImpl
Starting export of runtime data. Operation ID: <uuid>`; `archive.properties` in the archive has
`operationId=<uuid>` and `sourceVersion=8.1.17`. The `queueLog` rows of the blocked processes do not
hold it. The line of an import is not recorded.

**L-23: an existing archive is overwritten without a notice.** After step 6 the backup folder held one
`l22a.zip` with a new time, size and checksum.

**Also seen**

- The filter name is the name typed for the user-defined column, which is also the name of the
  workflow variable.
- A blocked process still shows as `Waiting` in the `queueLog`, without any mark. Its wait time
  passed while it was blocked and it did not go on; after `resume` it ended at once. The process with
  `l22other` was not touched and ended on time.
- `validateExport` exits 0 although it reports validation errors: the text decides, not the exit
  code. Whether the reported error comes from `--excludeModel` is not known.
- `--excludeModel` does not keep model and configuration data out of the archive. It held, among
  others, `workflow.xml`, `usertags.xml` and `user.xml` of the owner **and of its user group**,
  `conf/logsDBConfig.xml` and `conf/deploy/ibis.jar` (37 MB for two processes). Whether an import
  writes any of it back is not known. The archive is confidential and is not committed.
