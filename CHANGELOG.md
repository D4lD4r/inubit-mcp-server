# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.12.0] - 2026-12-27

New connector modules with new passwords and keystores can be imported with `import_artifacts`,
its verify reports show placeholders instead of secrets, and `transfer_runtime_data` exports
run-time data and repairs blocked processes.

### Added

- `transfer_runtime_data` (feature 022) moves the run-time data of running processes and repairs
  what that leaves blocked, on ONE node: `export` (file name, filter conditions and
  `excludeModel`) writes an archive into the backup folder of the INUBIT host and blocks the
  exported processes, `listBlocked` lists them, `resume` and `deleteBlocked` resume or delete
  them, also after an import run by hand. It does **not** validate or import an archive; the
  operator runs `process validateExport` and `process import` by hand. The changes need write
  access and two calls, every action needs the group opt-in `administration.runtimeData`, and
  every call is audited. The archive can hold workflows, tags, user and configuration data, also
  with `excludeModel`, and must be treated as confidential. **Supported on INUBIT 8.1**, verified
  against the recorded, neutralized answers of a non-production 8.1.17 node; "not yet verified" on
  9.0.
- The administration opt-ins `administration.*` per group, shown by `list_nodes` and
  `--check-config`; only `runtimeData` has an effect so far.
- The profile setting `uploads` (feature 022): the folders a file to upload may come from (none by
  default, so uploads are off) and a size limit per file type; `--check-config` shows them.
- Named secret entries (feature 022): a call names an entry of the credential store instead of
  passing a secret. Nodes whose credentials come from the AWS Parameter Store have none.
- No tool uses uploads or secret entries yet. The first tool with uploads comes with the next part
  of feature 022, secret entries follow later.

### Fixed

- `import_artifacts` no longer reports a false `CONFLICT` for an artifact whose local change is
  already on the server and was confirmed by a later `export_artifacts`. The export did not change
  the file, so the state before the local change stayed its base. The export now records such files
  as confirmed (git trailer `Server-State-Confirms`), and they are the base of later imports. A
  colleague's return to the state before the local change, which the old base hid, is now a
  `CONFLICT`. In existing workspaces, export the scope once more.
- `import_artifacts` no longer answers `VERIFY_MISMATCH` for new modules that INUBIT changes while
  it imports them: the `<WorkflowName>` it writes into the `index.xml` of a module, and the
  `encrypted="true"` it adds to a new password property. This also holds for a retry after a failed
  import, without an export in between. Every other difference fails as before.
- The verify reports of `import_artifacts`, `set_active` and `restore_backup`
  (`.reports/verify-<auditId>.diff`) show placeholders instead of secrets, also for copies of a
  secret of eight or more characters elsewhere and in repository files. Content whose secret
  positions cannot be determined is left out, and notes name the properties whose difference the
  shown lines do not show. Reports written by older versions keep their content, which can include
  secrets: delete those you do not need.

## [0.11.2] - 2026-12-18

The XSLT stand-ins of `check_artifacts` follow the INUBIT xsltext documentation, and dependency
updates come from Renovate instead of Dependabot.

### Changed

- Dependency updates are proposed by Renovate (`renovate.json`, shared preset
  `github>D4lD4r/renovate-config`) instead of Dependabot. The rules carry over unchanged: Jackson 3,
  Logback and Saxon get patch releases only, the versions coupled to the MCP Java SDK and
  `slf4j-api` are aligned by hand, and the groups `mcp-sdk`, `logging`, `jackson`,
  `test-and-build` and `github-actions` stay. Other minor and patch updates now come in one
  grouped pull request per week.

### Fixed

- The XSLT stand-ins of `check_artifacts` now follow the INUBIT plugin API documentation of
  `com.inubit.ibis.xsltext` (INUBIT 7.4) instead of guessed signatures:
  `Misc:setVariable(storage, name, value)` and `Misc:getVariable(storage, name)` take the storage
  first and return the value (`getVariable` answers `null` with a fallback warning for a variable
  not set in the run, `setVariable` answers an empty string for a storage not created in the run),
  `Misc:setVariableStorage` returns the storage name, `Formatter:convertDateString` takes
  (date, input format, output format, locale), adds an output locale with five arguments and
  (date, input format, input time zone, input offset in hours, input locale, output format,
  output time zone, output offset in hours, output locale) with nine, and
  `Formatter:formatNumber(number, source, target)` converts between locales and the datatypes
  `int`, `long` and `double`. `Formatter:getDateAsString(milliseconds)` formats the instant as
  `ddMMyyyy_HHmmss` instead of formatting "now" in a pattern. `Misc:encodeWithCompression` and
  `ISFunctions:encode` accept the optional encoding argument, `Formatter:getDateTime` the optional
  locale and time zone, and `Formatter:cr` is served. A date with trailing text is no longer read
  as a date. `XSLT_STANDIN_ASSUMED` is now raised only for `Formatter:parseSchemaDateToSQLTimestamp`,
  `Formatter:getDateAsString` (time zone assumed UTC), a time zone offset other than 0 in
  `convertDateString`, and `formatNumber` rounding beyond the documented examples (a negative
  fraction cut off for `int` or `long`, more than five fraction digits for `double`, more than
  three for a locale).

## [0.11.1] - 2026-12-12

Feature 028: imports and deployments no longer fail when StartCLI imports the archive but
prints no readable import protocol; they are judged by their verify re-export.

### Fixed

- `import_artifacts`, `set_active`, `restore_backup`, `deploy_release` and the restore of a
  deployment backup no longer fail with `IMPORT_FAILED` when StartCLI imports the archive but prints no readable
  import protocol (exit code 0, but no protocol table, no `Total` line, or a `Total` that differs from the number
  of rows; reported with client 8.1.16 against an 8.1.7 server, IMC-34). The call is now judged by
  its verify re-export: an equal re-export is a success with a warning, a differing or failed one
  is `IMPORT_FAILED` at step `import` with the usual rollback. The raw StartCLI output of such an
  import or rollback re-import is kept, masked and cut to 64 KiB, in
  `.reports/cli-output-<auditId>-<import|rollback>.txt`, which the warning names.
  `deploy_release` and the restore of a deployment backup are judged the same way: an import
  step without a readable protocol is verified by the re-export of the node (a differing one is
  `VERIFY_MISMATCH` at `verify` with the usual rollback), and the re-imports of a deployment
  rollback or of the restore of a deployment backup are decided by re-export, each with a warning
  that names its raw-output file `.reports/cli-output-<auditId>-<group>-<node>-<step|rollback|restore><k>.txt`.

## [0.11.0] - 2026-11-28

Feature 022, fourth increment (user story 4): the first change tools of the feature.
`operate_server` switches maintenance mode, readiness, trace or trace level of one node, triggers
its midnight task or deletes its processes in state ERROR. It is **supported on INUBIT 8.1**,
verified against the recorded, neutralized answers of a live non-production 8.1.17 node; on 9.0
it is refused as "not yet verified" until its 9.0 recordings. `manage_tags` sets or removes the
active tag of an INUBIT user; it is **not yet verified on any version** and refuses every call,
as active tagging was off on the test node. Removing or deleting a tag is not offered: INUBIT
deletes a tag for the whole owner even when one diagram group is named, and removes it only in a
repository path whose tagged files cannot be listed for a backup.

Feature 025, first increment: INUBIT 7.4 nodes are **recognised by pin and refused clearly**.
A node pinned with `versionLine: V7_4` (or a concrete 7.4 version such as `"7.4.0.90"`) is
reached through StartCLI only; every tool that would contact it, except the two of the second
increment, refuses it before any contact. The Windows recorder gained a session mode and the 7.4
cases for recording a non-production 7.4 node later.

Feature 025, second increment: `get_health` and `find_processes` run on nodes pinned to
**INUBIT 7.4 and INUBIT 6.1** through StartCLI, **untested** (unverified): no real 7.4 or 6.1
output has been checked, so every result of these nodes carries the warning `INUBIT <version> on
<node> is not verified for <capability>; results may be incomplete`. The 6.1 fixtures are
reconstructed from the 6.1 vendor documentation; the 7.4 fixtures are reconstructed from 6.1 and
checked against the real help output of a 7.4 client. Every other tool keeps refusing 7.4 and 6.1
nodes.

Feature 026: modules managed by a system diagram. An external system element of a system diagram
can manage the connection settings of connector modules centrally; a module result now says
whether, by which element and with which settings, so an agent no longer trusts a module's own
connection properties that INUBIT does not use. **Supported on INUBIT 8.1**; on 9.0 the check is
"not yet verified" and reports `unknown` until a 9.0 recording exists.

### Added

- Module management (feature 026): every found module of `get_inventory_item` and the module of
  `read_model_details` (`action: module`, not a system diagram element) carry a `management`
  section: `status` `managed`, `not_managed` or `unknown`, whether every system diagram of the
  owner was read (`complete`, `firstNotRead`), the managing elements with their system diagram,
  connector type, masked central settings and the settings that differ from the module's own
  properties, warnings for shared names, a type mismatch or an incomplete index, and the
  `reason` of an `unknown`. Example: `Demo-HTTP-Out-A`, managed by the element
  `Central-Backend` of `SD-HTTP`, whose `ServerName` `https://central.example.test` differs from
  the module's own. The detail of a system diagram lists in `managedModules` each external
  system with its settings and the modules it links, marked `found` against a cached module
  list. The check reads the owner's system diagrams over REST (`modelByName`, `nodeByModel`),
  caches the index per server and owner for `inventory.cacheTtl`, waits at most `4 × timeout`
  (a longer read goes on and fills the cache) and never starts the StartCLI module export. It
  is not audited.
- The capability `module_management` (`checking module management`; supported on INUBIT 8.1,
  not yet verified on 9.0, refused on every other version) in `list_nodes` and
  `--check-config`. A refusal makes the section `unknown`; the tools still answer.
- The descriptions of `get_inventory_item` and `read_model_details` point to `management` and
  `managedModules`.
- `operate_server` (feature 022) changes the operating state of ONE node with one `action`:
  `setMaintenance` (`maintenance on|off`, with `on` optionally `-eq` as `executeQueued`),
  `setReadiness` (`POST /ready/on|off`), `setTrace` (`trace on|off`), `setTraceLevel`
  (`trace -l error|warn|info|debug`), `triggerMidnightTask` and `deleteErrorProcesses`
  (`processdelete error`). Every call needs a `reason`. Under `write.confirmation: SERVER` the
  first call returns a preview (state before, requested state, the effects; for
  `deleteErrorProcesses` the count, up to 50 process ids and the workflows concerned) and a
  one-time code; the call with the code re-reads the state and is refused with `CONFLICT` and a
  fresh preview if it changed. Under `CLIENT` (non-production only) the first call executes. The
  result re-reads the state; INUBIT 8.1.17 answers a successful `POST /ready/off` with 503
  `No Service.`, which counts as done, and names no count for `processdelete error`. A second
  change of the same action on the node while one runs is `PRECONDITION_FAILED`. Every call is
  audited (`capability: operate_server`). StartCLI's `debug on|off` is not offered: it had no
  observable server effect on 8.1.17.
- `manage_tags` (feature 022) sets (`setActiveTag`) or removes (`removeActiveTag`) the active tag
  of an INUBIT user on ONE node, previewed, confirmed and audited like `operate_server`; refused
  with `UNSUPPORTED_VERSION` ("not yet verified") on every version until the active-tag forms are
  recorded on a node with active tagging.
- Both tools are announced when a node has effective write access (`write.enabled`, and
  `write.productionOptIn` on production), annotated destructive.
- The capabilities `server_operation` (`operating the server`; supported on INUBIT 8.1, not yet
  verified on 9.0) and `tag_administration` (`managing tags`; not yet verified on 8.1 and 9.0) in
  `list_nodes`.
- `versionLine: V7_4` and concrete 7.4 pins (feature 025). Every capability except monitoring
  and process diagnosis is "not yet verified" on 7.4: each tool that would contact a node (all
  but `list_nodes`, `read_knowledge`, `record_knowledge`, the offline checks of `check_artifacts`,
  `get_health` and `find_processes`) refuses a 7.4 node with `UNSUPPORTED_VERSION` (`<tool>:
  INUBIT 7.4 on <node>: <capability> is not yet verified for INUBIT 7.4; nothing was sent`) and
  sends nothing: no StartCLI run, no client probe, no request. In a group only the 7.4 node is
  refused. `AUTO` never selects 7.4. A profile of 7.4 nodes only offers `list_nodes`,
  `get_health`, `find_processes`, `check_artifacts`, `read_knowledge` and `record_knowledge`.
- `list_nodes` shows a 7.4 node as `cli_only` and `partially_supported` with monitoring and
  process diagnosis usable; `--check-config` shows it as `INUBIT 7.4, StartCLI only; available:
  monitoring, process diagnosis; refused: …`, with its client choice and the client's options,
  and warns about a 7.4 node without its own client, naming `defaults.cliClients."7.4"`. Neither
  a `"7.4"` entry nor a 7.4 node gets a JDK warning.
- `tools/record-fixtures.ps1`: a case table as the only place for arguments and commands, a
  session mode (one `startcli.bat` run, the password line, the commands and `exit` on stdin; the
  password never on the command line) and 13 `v74_*` cases (help, version, health, process
  listings, login failure, unreachable server) that write to `fixtures/v7_4/cli/`, after the group
  and host allowlists are checked.
- Test fixtures `fixtures/v7_4/cli/`: the recorded `help` output of a 7.4 client and cases
  reconstructed from 6.1, listed in `RECONSTRUCTED.txt` until they are recorded.
- `get_health` and `find_processes` on INUBIT 7.4 and 6.1 nodes (feature 025, second increment;
  **untested**): one StartCLI session per call and node, as the 6.1 reads of feature 012, with
  the unverified warning in every entry of such a node after the version check, also beside an
  error from the attempt (`UNEXPECTED_RESPONSE`, a rejected login, an unreachable node,
  `TLS_ERROR` from the handshake, `TIMEOUT`); a refusal before any contact (`CLI_UNAVAILABLE`,
  missing credentials, `tag`) carries none. `get_health` on 7.4 lists readiness, threads and the
  blocking queue as unavailable (`NOT_AVAILABLE_ON_7_4`). Only pinned nodes are served; `AUTO`
  never selects 7.4 or 6.1.
- StartCLI on a 7.4 node uses the node's or group's `cli.home`, else `defaults.cliClients."7.4"`
  with its `javaHome`, never the version-less `defaults.cliHome`; the client's `-v` must report
  7.4, otherwise (also when it cannot be read) health and processes refuse the node with
  `CLI_UNAVAILABLE`.

### Changed

- The hint after a version detection answered with HTTP 404 names both pins: `…; if <node> runs
  INUBIT 6.1, pin V6_1; if it runs INUBIT 7.4, pin V7_4; …` (feature 025). The `versionLine`
  load error lists `V7_4`.
- The fourth part of a concrete version (`"6.1.0.89"`, `"7.4.0.90"`) is kept and shown in
  `list_nodes`, `--check-config` and the refusal texts. The StartCLI client check compares it on
  7.4 (a 7.4.0.80 client at a 7.4.0.90 node is a `mismatch`); on every other version it still
  compares major, minor and patch.
- A 6.1 node now offers monitoring and process diagnosis (feature 025, untested): `list_nodes`
  shows it as `partially_supported` with both usable, `--check-config` as `available: monitoring,
  process diagnosis`, and a profile of 6.1 nodes only offers `find_processes`. Every other 6.1
  capability keeps its refusal of feature 012.
- A failed `find_processes` entry may carry `warnings` beside its `error`.

### Documentation

- `docs/tools.md`: sections `operate_server` and `manage_tags`; `docs/setup.md`: the write
  settings and `CLIENT` confirmation for the two tools; `docs/research/inubit-interfaces.md`: the
  recorded 8.1.17 answers of the maintenance, readiness, trace, midnight task, `processdelete` and
  tag forms; `docs/interface-coverage.md`: the operate rows reachable on 8.1, the active-tag rows
  planned (live check L-4), the tag removal rows excluded.
- Feature 025: `docs/setup.md` section "INUBIT 7.4 nodes (`V7_4`)", the `versionLine` table, the
  404 hint and the `--check-config` output; `docs/tools.md` the 7.4 column of the capability
  table, section "INUBIT 7.4" with the refusal texts and a `list_nodes` example; README the
  supported versions; `docs/research/inubit-interfaces.md` the facts of the 7.4 help output, what
  is unknown and the recording plan.
- Feature 025, second increment: README, `docs/setup.md` (sections "INUBIT 6.1 nodes" and
  "INUBIT 7.4 nodes" with `defaults.cliClients."7.4"`, its JDK and the client order), `docs/tools.md`
  (the 6.1 and 7.4 columns, the warning table, `get_health` and `find_processes` on 6.1 and 7.4)
  and the research notes mark `get_health` and `find_processes` on 7.4 and 6.1 as **untested**
  (unverified); the recording kit is kept as an optional later verification.
- IMC-20 (verifier minors of feature 025): the README credentials link points to setup section
  "4. Credentials: sources"; README no longer says 6.1 nodes are not served on Windows; README and
  setup say `record_knowledge` is offered in a 6.1/7.4-only profile unless
  `knowledge.recording: false`; the 025 data model lists the recorder kind `export-backslash`.
- Feature 026: `docs/tools.md` section "Module management" with the `management` and
  `managedModules` fields, the rows in the `get_inventory_item` and `read_model_details` tables
  and `module_management` in the capability table; `docs/setup.md` the `--check-config` output.

### Fixed

- `tools/record-fixtures.ps1` also refuses a recording whose output echoes the password in
  UTF-16 LE, not only in UTF-8 (IMC-20).
- StartCLI result lines prefixed with `null` (e.g. `null1-OK: …`) are read as results again
  instead of failing as `UNEXPECTED_RESPONSE`. A newer 8.1 client prints this prefix against an
  older 8.1 server (reported with client 8.1.16 and server 8.1.7), which broke
  `export_artifacts` and the version history.
- Log queries of parallel tool calls on the same node no longer collide. INUBIT (8.1 and 9.0) runs
  one log query of a user at a time and refused the overlapping one with HTTP 500
  `MonitoringLockedByOtherClient`, so an agent calling `find_processes`, `query_logs` or
  `read_queue_entry` in parallel got `UNEXPECTED_RESPONSE`. The log queries of one node now wait
  for each other (other nodes still run in parallel; the wait counts against the call's
  deadline). A refusal because another client of the same INUBIT user, e.g. the Workbench, holds
  the lock is sent again up to four times within about four seconds and then reported as
  `UNEXPECTED_RESPONSE` naming the lock.
- `read_model_details` reads a module with a `Map` or `List` property instead of failing as
  `UNEXPECTED_RESPONSE` ("has a property whose value is not text"). Such a property now lists its
  `entries`, each masked on its own and counted in `maskedCount`. This makes system diagram
  elements readable, e.g. an external system (`sdExtSystem`) with the connection settings it
  manages centrally (`ResourceSettings`) and the modules it manages (`ResourcesLinked`). A value
  named `client_assertion` (an OAuth client assertion) is now masked as a secret.

### Tests

- IMC-20: the `--check-config` local probe of a 7.4 entry (FR-013) runs on the Windows CI job
  too; the launch of the recorder case `v74_login_failed` is pinned; the 6.1 client comparison in
  `list_nodes` is tested on a 6.1 pin.

### Dependencies

- MCP Java SDK 2.2.0 (Dependabot #106), with `jspecify` 1.0.0 as a new dependency of it. The SDK
  declares `reactor-core` 3.9.0-RC1; `pom.xml` pins the final `reactor-core` 3.9.0 instead, so no
  release candidate is bundled.
- AWS SDK 2.59.5 (Dependabot #107).
- `THIRD-PARTY-NOTICES.md` lists the new versions and `jspecify`.

## [0.10.2] - 2026-11-16

Documentation for installing on Windows and a watched Windows CI job; no change to the server.

### Documentation

- README and `docs/setup.md`: installing a Java 21 runtime and git on Windows with `winget`
  (with a native ARM64 JDK on Windows on ARM), restarting the client after installing git,
  registering without the `claude` command (`mcpServers` in `~/.claude.json`), and configuring the
  Java runtime the INUBIT Workbench installation brings (`<installation>\_jvm`) as
  `cliJavaHome`, since its `startcli.bat` sets `JAVA_HOME` through `java_home_path_setter.cmd`.

### CI

- The Windows job runs under `.github/scripts/windows-build.ps1` with a time limit of 75 minutes:
  time-stamped Maven output, a status line per minute (free memory, CPU, Java processes), and a
  stop with the largest processes listed when memory runs low, so that a lost runner leaves a log.
- A test that exceeds its time limit prints a thread dump of the test JVM
  (`src/test/resources/junit-platform.properties`).

## [0.10.1] - 2026-11-16

Fix for StartCLI on Windows with INUBIT 8.1 clients, found in the Windows live check of
feature 013.

### Fixed

- Windows: StartCLI-backed tools on INUBIT 8.1 nodes no longer end in `TIMEOUT` at the password
  prompt. Client 8.1 reads the password through jline 2, whose default Windows terminal ignored
  the redirected standard input; the server now starts StartCLI with
  `-Djline.terminal=jline.UnsupportedTerminal`. Clients from 9.0 were not affected.

### Added

- Windows: `--check-config` warns when the `java_home_path_setter.cmd` of an INUBIT client sets
  another `JAVA_HOME` than the configured `cliJavaHome` / `javaHome`; `startcli.bat` uses that
  runtime.

## [0.10.0] - 2026-11-15

New read tools and options from features 021, 022 (user stories 1–3) and 024, and masking of
free-text secrets in every error text built from INUBIT output.

Feature 021: download the trace log or the web service log of one node into a local folder, with
a masked excerpt in the result. The trace log is read through StartCLI's supported trace download,
the web service log through an **unsupported, undocumented INUBIT interface**, off unless a group
opts in. Verified on INUBIT 8.1 and 9.0 against recorded, neutralized downloads of a live
non-production node of each version: the 8.1 trace log, the 8.1 web service log and the 9.0 trace
log with content; the 9.0 web service log only against a recorded answer of 0 bytes (no non-empty
9.0 web service log could be recorded), so on 9.0 an empty and a missing web service log cannot be
told apart from the answer alone.

Feature 022, first increment (user story 1): `get_server_settings` reads a node's license,
workflow threads, privileged workflows, DB connection tolerance, server time and configuration.
It is **supported on INUBIT 8.1 and 9.0**, verified against the recorded, neutralized answers of a
live node of each version. Workflow threads and privileged workflows are always reported
unavailable: StartCLI answers them only to the INUBIT root user. The new coverage page lists every
documented StartCLI command and REST endpoint with its state per version.

Feature 022, second increment (user story 2): `read_users` reads the users of one node: a page of
users with their user group and roles, one user with e-mail and personal fields, or the users logged
in with a client. It is **supported on INUBIT 8.1 and 9.0**, like `get_server_settings`; on 9.0 the
logged-in users are refused, as StartCLI's `--who` lists no client connection there. The messages of
the INUBIT message box are not offered yet: how `msglist` lists a message and whether `msgread`
marks it as read have not been recorded.

Feature 022, third increment (user story 3): `read_model_details` reads one module of a diagram
with its secrets masked, or the uploaded libraries of a node. `export_archives` exports the
owner's technical workflows without some diagram groups, or the metadata registry, as one archive.
`find_processes` shows one user-defined Queue Manager column. All three are **supported on
INUBIT 8.1 and 9.0**, verified against the recorded, neutralized answers of a live node of each
version; on 9.0 an unknown module id gives `UNEXPECTED_RESPONSE`, as INUBIT answers it with a
generic error there. The process metadata of a workflow and the IS Connector check are not offered
yet: no metadata answer could be recorded, and `/isconnector` refuses the REST login. The XSLT 1.0
report is not offered: `fetchXSLT1.0` does not exist on INUBIT 8.1.17 and 9.0.10.

Feature 024: five tools for one INUBIT node through **unsupported INUBIT functionality**, each off
unless a group opts in: the cluster's node list, the input/output logging of modules, node
configuration values, and a temporary log level with an automatic reset. Verified against
recorded, neutralized answers of a live non-production node: on INUBIT 8.1 and 9.0
`list_cluster_nodes`, `get_node_config` and the log-level tools. Not yet verified, and refused
there with `UNSUPPORTED_VERSION` ("not yet verified"): `read_io_log` on INUBIT 8.1 and 9.0.
`read_io_log` is therefore not offered yet: no recording of its listing exists, as no test account
with INUBIT's right for it was available.

### Added

- `download_server_log` (feature 021) downloads ONE log of ONE node into a local folder
  (`targetFolder`) and returns a masked excerpt of it: the newest lines (`tailLines`, default 200,
  at most 2,000) or, with `contains`, the newest lines containing a text, at most `maxChars`
  characters (default 20,000, at most 100,000), with their line numbers in the file, taken from its last 50 MiB.
  - `log: trace` downloads `trace.log` through StartCLI's supported trace download
    (`trace --download`) on the node's StartCLI client; the trace settings stay as they are.
  - `log: webservice` downloads `webservice.log` with the internal download the Workbench's
    Cluster Manager uses, an INUBIT interface without documentation, vendor support or stability
    guarantee that may stop working after any INUBIT update; **for diagnosis only**. The helper of
    `read_queue_entry` runs it on the INUBIT client installation of the node's version.
  - The file is the verbatim log **in clear text** and may hold business data and credentials;
    only the excerpt is masked: secrets by name as in `read_queue_entry`, and the known
    credentials of every configured node. While the credentials of some node are not read yet,
    the excerpt is withheld; the file is still written.
  - The file is named `<group>-<node>-<log>-<yyyyMMdd-HHmmss>[-n].log` and never replaces an
    existing file; the folder rules, owner-only permissions and the cloud-sync warning are those
    of `export_archives`. The tool is annotated as not read-only, so that clients ask before it
    writes. Nothing on INUBIT is changed.
  - A call is bounded by the node's `cliExportTimeout`, which large logs may need raised. The
    server builds one excerpt at a time (≈ 250 MiB of memory at its peak). Calls are audited
    (`capability: download_server_log`; never log content or the `contains` text).
- The group setting `unsupported.serverLogRead` (default `false`): only nodes of an opted-in group
  download the web service log; a node of another group is refused with `NOT_CONFIGURED`. The
  tool is announced only if a node has an INUBIT client home and either is not pinned to a version
  that refuses the trace log download, or belongs to an opted-in group and is not pinned to a
  version that refuses the web service log download. An opt-in on a `production: true` group
  starts the server with a warning.
- The capabilities `trace_log_read` (for nodes with an INUBIT client home) and
  `webservice_log_read` (only for nodes of opted-in groups with an INUBIT client home) in
  `list_nodes`: both supported on INUBIT 8.1 and 9.0, refused on 6.1, on other lines (9.1,
  `V9_X`) and on undeclared versions. The `--check-config` summary of a 6.1 node lists
  `downloading the trace log` among its refused capabilities, and for an opted-in group also
  `downloading the web service log`.
- `--check-config` ends every group line with `serverLogRead: enabled (unsupported)` or
  `serverLogRead: off`, but only when some group of the profile has the opt-in; otherwise its
  group lines are unchanged.
- `get_server_settings` (feature 022) reads the settings of one node or of every node of a group,
  one entry per node: the license (expiry date, licensed threads; the licensee always masked) over
  REST, the workflow threads, privileged workflows, DB connection tolerance and server time in one
  StartCLI session, and on request the configuration over REST, by section names or one section's
  values with secrets masked. Version, memory share, blocking queue size and maintenance mode come
  from the same calls as `get_health`. Every fact names its channel in `sources`; a part that
  cannot be read (a missing "System Administrator" role for license and configuration, no
  StartCLI client, a part not verified for the node's version) is listed under `unavailable` and
  the other parts are returned. Supported on INUBIT 8.1, where the workflow threads and privileged
  workflows are excluded (StartCLI answers them only to the INUBIT root user, so these parts are
  always `unavailable`), and on INUBIT 9.0 with the same exclusions.
- The capability `server_settings` in `list_nodes` (`reading server settings` in messages and
  among the refused capabilities of a 6.1 node in `--check-config`): supported on INUBIT 8.1 and
  9.0, refused on every other version.
- `read_users` (feature 022) reads the users of ONE node, read-only, in three views. `users` lists
  the users sorted by login, at most 25 per page with `offset`, `limit` and `nextOffset`: the logins
  from the REST user list, the user group and roles from one StartCLI session per page (`user` and
  `finger`). E-mail and the other personal fields are never part of the listing, only of the view
  `user`, which shows one named user with its user group, the parent group, roles, e-mail and
  personal fields (secrets masked); an unknown login gives `NOT_FOUND`. `logins` lists the users
  logged in with a client, the `Toolset` rows of the StartCLI client option `--who` (this call's own
  connection included), without a login time on INUBIT 8.1. A user with an additional user group
  (the `Additional user group` row of `user`, read on any version, recorded only on 9.0) shows it in
  `additionalGroups`. A user whose user group or roles cannot be read is still listed, with the part
  under its own `unavailable`; a node without a StartCLI client still lists its users (the view
  `logins` then fails with `CLI_UNAVAILABLE`). Supported on INUBIT 8.1 and 9.0; on 9.0 the view
  `logins` is refused with `UNSUPPORTED_VERSION` and the reason: the 9.0 `--who` listing has no
  `Toolset` row, not even for the call's own connection, so `--who` is not run there.
- The capability `user_directory` in `list_nodes` (`reading users` in messages and among the
  refused capabilities of a 6.1 node in `--check-config`): supported on INUBIT 8.1 and 9.0,
  refused on every other version.
- `read_model_details` (feature 022) reads the model details of ONE node, read-only, in two
  actions. `module` reads one module of a diagram by its numeric id over REST
  (`GET /model/nodeByModel`): its type, parent, outgoing connections and properties in INUBIT's
  order. A property with a secret name, of type `Password` or with key material as value is shown
  as masked and counted in `maskedCount`; a credential inside a shown value is replaced by a
  placeholder; a value over 4,000 characters is cut. An unknown module id gives `NOT_FOUND` on
  INUBIT 8.1 and `UNEXPECTED_RESPONSE` with a hint on 9.0, whose generic error does not name the
  module. `libraries` lists the uploaded drivers and plug-ins with StartCLI (`library --list
  --type`), one run per type, at most 100 per page. Only the empty library list has been recorded,
  so each line is read as one file name and the result says `rowFormatVerified: false`. There is no
  module name input: `GET /model/nodeByName` answers 404 on INUBIT 8.1.17 and 9.0.10. Supported on
  INUBIT 8.1 and 9.0.
- The capability `model_details` in `list_nodes` (`reading model details` in messages and among
  the refused capabilities of a 6.1 node in `--check-config`): supported on INUBIT 8.1 and 9.0,
  refused on every other version.
- `export_archives` (feature 022) has the optional input `content`. `workflows` (default) is the
  export as before. `ownerWithoutGroups` with `excludeGroups` (1–20 diagram groups) exports the
  owner's technical workflows without those groups as one archive `<owner>.workflows.zip`, in
  clear text like the workflow archives (`acknowledgeClearTextSecrets` required). `metadata`
  exports the metadata registry, whole or only the registry entries `metadataNames` (1–50; names
  that do not exist are accepted), as one archive `metadata-registry.zip`, without owner and
  acknowledgement. An existing file of that name is refused before StartCLI runs. The result
  carries `source: "CLI"`; the audit records `content` and the excluded groups or metadata names.
  Both forms are verified on INUBIT 8.1 and 9.0.
- `find_processes` (feature 022) has the optional input `userColumn` (1–5): the result names the
  column, and each process carries `userColumnValue`, the field `userDefined<i>` of the REST
  `queueLog` row the search reads anyway (the data of StartCLI `ps -u`, not cut to its 15
  characters, masked and bounded like the row's other texts). Offered on INUBIT 8.1 and 9.0; a node
  of another version (e.g. 9.1) is searched without the column, with a warning that names the
  reason (a call for that node alone gets the refusal as its `error`).
- The coverage list of every documented StartCLI command and REST endpoint of INUBIT 8.1 and 9.0
  with its state per version (`reachable`, `covered`, `planned` with what it waits for,
  `undocumented`, `excluded` with the reason), published as `docs/interface-coverage.md`. A new
  tool part is sent to a node only when its entries are `reachable` for the node's version.

- Three read-only tools for ONE node (feature 024), each through internal, undocumented interfaces
  the Workbench uses, without vendor support or stability guarantee, that may stop working after
  any INUBIT update; **for diagnosis only**. The helper of `read_queue_entry` runs them on the
  INUBIT client installation of the node's version. Nothing on INUBIT is changed.
  - `list_cluster_nodes` lists every INUBIT node the cluster knows, as the Workbench's Cluster
    Manager shows it, also nodes the profile does not configure: name, status (`ACTIVE`,
    `MAINTENANCE`, `OFFLINE`, or `UNKNOWN` for a node that does not answer), INUBIT version, zone,
    node ID and uptime; with `nodeName` also that node's details (server, JDK, operating system,
    memory, cluster and zone names, internal addresses and file paths).
  - `read_io_log` lists the logged input and output messages of the System Connector and Message
    Logger Utility modules of one process run (`workflow` and `processId` from `query_logs`,
    optionally one `module`), and with `message` set to a listed `ref` returns that message's
    text, cut at `maxChars` (default 20,000, at most 100,000), binary messages only by size and
    type. Input/output logging must be switched on in INUBIT, and INUBIT requires a right of the
    configured user for the listing (`FORBIDDEN` without it). Messages can contain business and
    personal data that masking does not cover.
  - `get_node_config` returns configuration values from a fixed list of 20 names that matter for
    diagnosis and hold no secrets (e.g. `OperationMode`, `ClusterName`, `NodeName`,
    `LocalMaintenanceMode`, the data source locations), with type, display name, description,
    category and whether a value is editable or deprecated; any other name is refused.
  - Every result names the INUBIT node that answered (`inubitNode`) and carries the warning
    `Read through an unsupported, undocumented INUBIT interface; diagnosis only`; every value is
    masked: secrets by name as in `read_queue_entry`, and the known credentials of every
    configured node. INUBIT checks no right beyond the login for `list_cluster_nodes` and
    `get_node_config`. Address cluster nodes directly, not through a load balancer.
  - A call is bounded by the node's `cliTimeout`, reading one I/O message by `cliExportTimeout`.
    Reads are not audited.
- `set_temporary_log_level` and `reset_temporary_log_level` (feature 024), write tools: they need
  `write.enabled` (and `write.productionOptIn` on production), follow the node's confirmation mode
  as `restart_process` and are annotated as destructive.
  - `set_temporary_log_level` raises the level (`TRACE` to `ERROR`) of one to five loggers below
    `com.inubit.ibis` on the node the address reaches, through StartCLI's documented
    `trace --nodelevel`, for `durationMinutes` (default 10, at most 60). Only the exactly named
    logger changes; the persistent trace settings are never changed. The trace log is then
    downloaded with `download_server_log`.
  - `reset_temporary_log_level` runs StartCLI's `trace --reset`, which restores **every temporary
    log level on that node, also those other users set**, and ends the lease; it works also without
    a lease. With `leaseId` and `forget: true` it ends a lease whose automatic reset failed, without
    contacting INUBIT.
  - **Automatic reset.** Every change is recorded as a lease in
    `~/.inubit-mcp/<profile>/log-levels/` (owner-only). The server resets the node within a minute
    after the lease expires, before it shuts down and at its next start; a failed reset is shown
    in `get_health` and the startup log and retried every minute. Another running instance of the
    same profile takes over leases whose instance no longer runs; a lease of a server removed from
    the configuration ends automatically 7 days after its expiry.
  - **Cleanup resets run also when write access is off**: if `write.enabled`,
    `write.productionOptIn` or `unsupported.logLevelWrite` is removed while a lease is open, the
    tools are no longer offered, but the server still resets the recorded nodes (a deliberate
    exception to the read-only default, so that a raised level never stays without limit).
  - Before every change and reset the server asks which INUBIT node answers, through an internal,
    undocumented INUBIT interface (the helper), and refuses when another node answers than the
    open lease names; address cluster nodes directly. Levels live in the node's memory only and can
    be lost earlier (INUBIT restart, log configuration reload).
  - Every set, reset and automatic reset is written to the audit log.
- The group settings `unsupported.nodeStatusRead`, `unsupported.ioLogRead`,
  `unsupported.nodeConfigRead` and `unsupported.logLevelWrite` (default `false`, independent of
  each other and of the other `unsupported.*` keys): only nodes of an opted-in group offer the
  tool; a node of another group is refused with `NOT_CONFIGURED`. A tool is announced only if such
  a node has an INUBIT client home and is not pinned to a version that refuses it, the log-level
  tools only where the node also has write access; without any of these opt-ins the tool list is
  unchanged. An opt-in on a `production: true` group starts the server with a warning, and
  `logLevelWrite` on a group without write access with a warning that it has no effect there
  (cleanup resets still run).
- `get_health` lists a node's open temporary log levels in `temporaryLogLevels` (lease, loggers,
  times, state and the last reset attempt), also while write tools are off; an unreadable lease
  store is a warning, never an error.
- The capabilities `cluster_nodes_read`, `io_log_read`, `node_config_read` and `log_level_write`
  in `list_nodes` (each only for nodes of groups with its opt-in and an INUBIT client home,
  `log_level_write` also only with write access): on INUBIT 8.1 and 9.0 `cluster_nodes_read`,
  `node_config_read` and `log_level_write` supported, `io_log_read` refused as not yet verified;
  refused on 6.1, on other lines (9.1, `V9_X`) and on undeclared versions. An
  8.1 node with such a capability is listed `partially_supported` instead of `supported` (9.0
  nodes already are). The `--check-config` summary of a 6.1 node lists `reading the cluster's node
  list`, `reading module input/output logging`, `reading node configuration values` or `changing
  temporary log levels` among its refused capabilities for a group with the opt-in.
- `--check-config` ends every group line with `<key>: enabled (unsupported)` or `<key>: off` for
  each of the four keys some group of the profile sets (after `queueEntryRead` and
  `serverLogRead`); otherwise the group lines are unchanged. While the lease store holds a lease
  that has not ended, a section `Temporary log levels:` follows with one line per lease (server,
  INUBIT node, number of loggers, expiry, state; for a server no longer configured the day the
  lease is forgotten). `--check-config` only reads the store; it never resets a node or takes over
  a lease.

  See `docs/setup.md` ("Unsupported functions") and `docs/tools.md`.

### Changed

- Internal, no behaviour change: the helper on the INUBIT client, which `read_queue_entry` uses
  and now also `download_server_log`, is renamed `ClientHelper`; the helper classes both tools
  share moved to `adapter/cli/helper`.
- Internal, no behaviour change (feature 024): the shaping of an entry's text (classify, clear the
  known credentials, mask, then cut) moved from `read_queue_entry` into `EntryText`, which
  `read_io_log` shares; `WriteGuard` and `WriteChallengeRegistry` gained overloads for write tools
  other than the process actions (texts naming the tool, the group's opt-in before the version
  gate, confirmation codes bound to tool and node).
- `docs/tools.md` describes thirty tools.
- `docs/setup.md` names the INUBIT role "System Administrator" that `get_server_settings` needs for
  the license and the configuration.
- `docs/setup.md` lists the StartCLI reads of `read_users` among the CLI-backed tools and under
  `cliTimeout`, and likewise the library list of `read_model_details`.

### Fixed

- Tests and live tests no longer write into `~/.inubit-mcp`; the server's state locations are
  unchanged.
- The `excerpt` of every tool error built from StartCLI output or an INUBIT REST error body, and
  the StartCLI text a tool error message quotes (e.g. an `n-NOK` line), now also mask free-text
  secrets (values under secret names such as `password=` or `pwd=`, `Basic`/`Bearer`
  credentials) before the excerpt is cut; before, only the configured credentials were removed
  there, e.g. for `export_archives` with `content: workflows` or `list_inventory`. A secret cut
  at the end of the read part of a long REST error body no longer remains in part.
- Masking also replaces the password of a URL with user-info (`scheme://user:password@host`,
  e.g. a JDBC URL) by `${secret:authorization}`, keeping scheme, user and host, in every masked
  result: error excerpts and messages, `read_queue_entry`, `download_server_log`,
  `read_model_details` values and library lines, and the failure details of the INUBIT client
  helper.

## [0.9.1] - 2026-11-11

A fix for imports of new workflows.

### Fixed

- `import_artifacts` no longer rolls back an import with `VERIFY_MISMATCH` because a workspace
  file holds a plain value at a path the redaction treats as secret, e.g. a variable name in a
  workflow module's map entry named like a certificate (`…Certificate`). Such a value cannot be
  a placeholder while the node has no value for it (a new workflow), and the re-export always
  shows it as its placeholder. The verify now compares the sent file with its secrets in the
  redacted form of the re-export; a placeholder in the workspace still comes back as itself, and
  every other difference still fails the verify.

## [0.9.0] - 2026-11-11

Feature 018: read the INUBIT Partner Management. Derived from INUBIT 8.1 exports and tested
against fixtures; on INUBIT 9.0 it runs unverified.

Feature 019: a local knowledge per profile. Checked live against the server with a scripted MCP
client (the live check of `specs/019-local-knowledge/quickstart.md`); the conversation with an
assistant was simulated.

Feature 020: read the content of one Queue Manager entry in `ERROR` through an **unsupported,
undocumented INUBIT interface**, off unless a group opts in. Verified on INUBIT 8.1 and 9.0
against recorded, neutralized entries of a live non-production node of each version.

### Added

- `find_partners` (feature 018), a read-only tool for the partners of the INUBIT Partner
  Management in the owner's system diagrams, on one node, one group or two targets
  (`compareWith`). It reads each system diagram with one REST model export, in memory only, and
  never writes to INUBIT or to disk.
  - With `search`: the partners whose `Id`, name or another non-secret field contains the term,
    each in full (fields, and per protocol entry the referenced technical workflow, the protocol
    settings and the additional parameters); without it: every partner as a summary (per entry
    `protocol`, `workflow`, `ServerName`, `Login`). `systemDiagram`, `protocol` and `workflow`
    narrow both; paging with `total`, `nextOffset` and `truncated`; similar Ids and names when a
    search matches nothing; the system diagrams read with their communication clouds.
  - A comparison across nodes matches partners by system diagram, communication cloud and partner
    key and shows each value once if equal, else per node (`differs`), with `onlyOn`,
    `notCompared` and `incomplete` for failed nodes and system diagrams that could not be read.
  - Secrets (passwords, fields whose `fieldType` is not `String`, encrypted values, key material)
    are shown only as set or not set; on INUBIT 8.1 `sameOn` says which nodes store the same
    value, from a keyed fingerprint held in memory only. The same secret stored in different
    forms is reported as differing.
  - Every call is audited: one record per node with the new audit fields `callId` and `details`
    (counts only); without its audit record the call returns no partner data. Records of the
    other tools are unchanged.
- `get_inventory_item` shows for a technical workflow its `partnerUsage`: the partner variables
  it uses, whether it has a `PartnerManagement` module and the communication clouds of the owner's
  system diagrams that reference it (names only, not audited), or in `unavailable` why they were
  not read.
- The capability `partner_management` in `list_nodes` (and, as `partner management`, among the
  refused capabilities of a 6.1 node in `--check-config`): supported on INUBIT 8.1, unverified on
  9.0 and later versions (runs with a warning), refused on 6.1.

- A **local knowledge** per profile (feature 019): Markdown notes with operating knowledge and
  research results in a folder on this computer, `knowledge.directory` (default
  `~/.inubit-mcp/<profile>/knowledge`), written by hand or by the assistant. Neither tool contacts
  INUBIT; both are offered for every profile, also without nodes or write switches.
  - `read_knowledge` (read-only): lists the notes newest first, searches them by text and topic
    (paged, with excerpts), and reads one note by name or by the `ref` of a hit, paged by
    character offset.
  - `record_knowledge` (not read-only, not destructive): creates a note, appends a section or
    replaces a note's content (with the `versionToken` read last). The description and the
    instructions tell the assistant to propose the note first and to record only after the
    operator agreed. No mode deletes or renames a note; the previous version is kept in
    `.history/` (10 versions per note, restored by hand). Every call is audited (capability
    `record_knowledge`, the masked note name, mode and sizes; never content).
    `knowledge.recording: false` makes the knowledge read-only and leaves the tool out.
  - The server instructions get a paragraph on the knowledge with the list of notes (newest
    first, at most 4,000 characters), after the profile paragraph and before the update notice.
  - Secrets in notes — the profile's configured credentials, key material, INUBIT encrypted
    values and password assignments — are shown as `***` in every result, error, log and audit
    record, and text holding one is refused for writing. The check is pattern-based; a secret in
    plain prose is not recognized.
  - Bounds: 256 KiB per note after a write, notes over 4 MiB not read, 100 MiB for the folder
    with history, 20,000 characters per page, a lock of at most 10 s between writers.
  - The folder must not overlap the workspace, the audit, backup, ledger or package directory,
    the configuration directory or folder, or another profile's directories (a configuration
    error). The server warns when group or others may access it; what it creates is owner-only.
  - `--check-config` prints `Knowledge: <folder> (ok|absent|<problem>), recording on|off,
    <n> notes`.

  See `docs/setup.md` ("Local knowledge") and `docs/tools.md` ("The local knowledge").

- `read_queue_entry` (feature 020), a read-only tool for ONE Queue Manager entry in `ERROR` on
  ONE node: the entry's metadata and error texts, the data stream that ended in the queue (text
  cut at `maxChars`, default 20,000; binary content only as size and detected kind) and the
  workflow variables (at most 200; 2,000 characters per value, 40,000 in total).
  - It uses the read request of the Workbench's Queue Manager action "View file", an INUBIT
    interface without documentation, vendor support or stability guarantee that may stop working
    after any INUBIT update; **for diagnosis only**. A small helper runs it on the INUBIT client
    installation of the node's version (SOAP on 8.1, the internal REST interface on 9.0); the
    entry is found through the documented Queue Manager view, as with `find_processes`. Nothing on
    INUBIT is changed.
  - It returns business data. Credentials are masked by name (variables, XML elements and
    attributes, JSON keys, `name=value` pairs, header lines, `Authorization` values); credentials
    under neutral names or in encoded content may still appear.
  - Candidate rules: with several `ERROR` entries of the process, `fileName` chooses one; an entry
    not in `ERROR` is never read; `ERROR` rows without a queue file (`fileSize` 0) are ignored,
    and if the process has only such rows the result is `INVALID_INPUT` pointing to
    `query_logs`. A part that cannot be read while the entry exists is a partial result.
  - Reads are not audited; the data stream and variable values are never logged.
- The group setting `unsupported.queueEntryRead` (default `false`): only nodes of an opted-in
  group offer `read_queue_entry`; a node of another group is refused with `NOT_CONFIGURED`. The
  tool is announced only if such a node is not pinned to a version that refuses it and has an
  INUBIT client home; without any opt-in the tool list is unchanged. An opt-in on a
  `production: true` group starts the server with a warning.
- The capability `queue_entry_read` in `list_nodes` (only for nodes of opted-in groups):
  supported on INUBIT 8.1 and 9.0, refused on 6.1, on other lines (9.1, `V9_X`) and on
  undeclared versions.
- `--check-config` ends every group line with `queueEntryRead: enabled (unsupported)` or
  `queueEntryRead: off`, but only when some group of the profile has the opt-in; otherwise its
  output is unchanged.

### Changed

- `list_nodes` reports an INUBIT 9.0 node as `partially_supported` instead of `supported`,
  because partner management is not verified on INUBIT 9.0.
- `cliExportTimeout` also bounds the Partner Management read of one node (its system diagram
  exports share it); raise it for owners with many system diagrams.
- An error of a Partner Management export carries no `excerpt` of INUBIT's answer, which could
  quote partner data; its next step points to the INUBIT system log.
- **Credential reads for the local knowledge** (feature 019, decided as "fail closed"): to mask
  the profile's own credentials in notes, the first `read_knowledge` or `record_knowledge` call
  reads the credentials of every node of the profile, so access dialogs of nodes the session does
  not otherwise contact may appear. In a profile whose knowledge holds at least one note, these
  reads start already at server start (which waits up to 5 s for them before listing the notes;
  until then the list is withheld). This changes the rule of 0.7.0 that no credential is read at
  start, for profiles with notes. While a credential cannot be read (dialog denied, Parameter
  Store unreachable), both knowledge tools refuse with `PRECONDITION_FAILED`.
- Internal: the StartCLI process pipeline (launch, bounded output, stdin, timeout, kill) moved
  into `ProcessRun`, which the queue-entry helper shares; StartCLI behaviour and texts are
  unchanged.
- `docs/tools.md` describes twenty-one tools.

### Fixed

- The model export of INUBIT 9.0 (`get_inventory_item` of a diagram, `find_partners`) failed
  with `UNEXPECTED_RESPONSE` "not a ZIP archive": INUBIT 9.0.10 sends it with
  `Content-Encoding: gzip`, although no `Accept-Encoding` is requested, and Java's HTTP client
  does not decode it. The REST client now removes a `gzip` content encoding; the body limit of
  64 MB applies to the decoded size. Found in the INUBIT 9.0 live check (feature 017, T047, F-3).
- `find_processes` with `hangingOnly` or several `states` failed with HTTP 500
  `MonitoringLockedByOtherClient` or a TIMEOUT: INUBIT (8.1 and 9.0) runs one log query of a user
  at a time, and the requests of such a query (one per raw status) were sent in parallel. They
  are now sent one after the other, as are those of `query_logs` with several severities. Two tool calls that query the logs of the same
  node at the same time can still collide; INUBIT then answers one of them this way. Found in the
  INUBIT 9.0 live check (feature 017, T047, F-4).
- `find_partners` (found by the live check of feature 018): one system diagram whose export holds
  no readable diagram, e.g. with a communication cloud without `ModuleName`, no longer fails the
  whole node; it is listed in `unreadableDiagrams` (`UNEXPECTED_RESPONSE`, naming the part) and
  the node's other system diagrams are answered. A node whose read fails keeps the version
  warning ("not verified for partner management") in `warnings`.

## [0.8.1] - 2026-11-11

Fixes from the first INUBIT 9.0 live check and from imports on 8.1.

### Changed

- AWS SDK for Java v2 2.57.7 → 2.57.10 (the same artifacts). `THIRD-PARTY-NOTICES.md` is
  updated.

### Fixed

- StartCLI on INUBIT 9.0 with a configured `tls.trustStore`: the 9.0.10 client ignores
  `--trustStoreFilePath` for its login connection, so every StartCLI call (module inventory,
  `export_artifacts`, process and write tools) failed with `PKIX path building failed`. The trust
  store now also reaches StartCLI as `-Djavax.net.ssl.trustStore`/`-Djavax.net.ssl.trustStoreType`
  in `JAVA_TOOL_OPTIONS` (not for a path with whitespace, `'` or `"`, which only the argument can
  carry: Java reads `'` and `"` there as quotes, and an unpaired one stops the JVM).
  Found in the INUBIT 9.0 live check (feature 017, T047).
- The 9.0 client's TLS failure (`Authentication failed: Could not establish a secure connection
  to the process engine.` with a TLS cause) is reported as `TLS_ERROR` instead of
  `UNEXPECTED_RESPONSE`.
- `import_artifacts` no longer rolls back a successful import because of what INUBIT normalizes
  when it stores a workflow or a stylesheet; the verify refused these as `VERIFY_MISMATCH` and
  rolled the import back (all observed on 8.1):
  - INUBIT keeps the variables of a workflow in hash order, so a variable added at the end can
    come back behind another one. The `Variable` elements of a workflow's `Variables` are now
    compared by name in any order.
  - INUBIT drops a namespace declaration on `Variables` that no variable uses (e.g. `xmlns:is`
    without an `is:` type). Such a declaration no longer counts; a used one still does.
  - INUBIT re-serializes an XSLT stylesheet (and WSDL): start tags on one line, no line break
    between a leading comment and the root element, line breaks in attribute values as spaces.
    Such files now also count as equal when they are the same XML with every text node,
    whitespace between elements and in `xsl:text` included.
  - INUBIT gives a workflow module sent without a `Comment` the comment of the module it uses
    (seen for a globally used Throw module). The verification of an import and of its rollback
    accept that added comment; a sent comment that comes back changed or missing still counts.

  The first three also apply to the change and conflict checks of the development tools. The
  order of everything else (modules, properties, assignments) stays significant, fingerprints
  (confirmation codes, backups, the deployment ledger) and `deploy_release` are unchanged.

## [0.8.0] - 2026-11-07

Feature 012: read-only INUBIT 6.1 nodes, reached through StartCLI only. Feature 013: the
StartCLI-backed tools on Windows. Feature 016: update check against the GitHub releases and
`Implementation-Version` in the JAR manifest. Feature 017: INUBIT 9.0 support. Released without
a live check; see "Known limitations / not live-verified".

The recordings of a real 6.1 node have not been made yet, so every capability is still declared
unsupported for 6.1: on a 6.1 node only `list_nodes` and the offline checks of `check_artifacts`
run, and every other tool (`export_archives` included) refuses it. INUBIT 9.0 support is derived
from documentation and has not yet been checked against a live INUBIT 9.0 node.

### Known limitations / not live-verified

This release has not been checked against a live system; the maintainer accepted that risk. The
open live checks are listed in `docs/live-test-0.8.0.md`.

- StartCLI on Windows (feature 013) is tested offline only: unit tests with fakes and the Windows
  CI job. Password over stdin, ACLs and code pages on a real Windows machine are not checked.
- INUBIT 9.0 (feature 017) is derived from documentation and tested against fixtures only; no
  live INUBIT 9.0 node has been checked.
- The update check (feature 016) is tested offline only: the real query against the GitHub API
  and the elicitation dialog in Claude Code have not been checked live.
- INUBIT 6.1 nodes (feature 012) stay refused by every tool that would contact them until the
  recordings of a real 6.1 node are made and verified.

### Added

- Read-only INUBIT 6.1 nodes (feature 012), reached through StartCLI only: the server sends a 6.1
  node no REST or SOAP request (also no version detection) and never writes to it. A capability
  is declared supported for 6.1 only once its StartCLI outputs are verified against recordings of
  a real 6.1 node. These recordings are not made yet, so in this version every tool that would
  contact a 6.1 node, `get_health` included, refuses it with `UNSUPPORTED_VERSION` before any
  contact. The StartCLI health check and process listing for 6.1 (`get_health`,
  `find_processes`) are built and become available with that verification; logs, the inventory,
  the workspace export and every write stay refused on 6.1. What changes for existing profiles is
  listed under "Changed".
  - `versionLine: V6_1`, or a concrete 6.1 version such as `"6.1.0"` or `"6.1.0.89"` (a fourth
    version part is kept for display and ignored for matching). `AUTO` never selects 6.1.
  - A refusal on a 6.1 node names the tool, the version, the node and the capability, with a next
    step per capability (e.g. `read the logs of INUBIT 6.1 in the Workbench` for `query_logs`);
    `find_processes` with `tag` is refused because the 6.1 process listing has no tag. Tools
    with one entry per node refuse the 6.1 node in its own entry and still serve the other nodes.
    `check_artifacts` skips the module lookup on a 6.1 node and reports the modules as
    `MODULE_UNVERIFIED`.
  - `list_nodes` reports how a node is reached in the new field `version.access`
    (`rest_and_cli`, or `cli_only` for a 6.1 node).
  - `--check-config` shows a 6.1 node as `(INUBIT 6.1, StartCLI only; available: …; refused: …)`
    and the options of its StartCLI client (`options: [no ]trust-store option, [no ]host-name
    option`), and warns about a 6.1 node without StartCLI installation and about a trust-store or
    host-name setting that the node's client cannot be given.
  - StartCLI client options of a 6.1 node: the server runs `startcli.sh -h` locally (no server
    URL, no credentials) and reads the Java version of the client's runtime. A client without
    `--trustStoreFilePath` gets the trust store through `JAVA_TOOL_OPTIONS`; a PKCS12 trust store
    with a runtime older than Java 8, a trust-store path with spaces on that route and
    `disableHostnameVerification` with a client without `--disableHostNameVerification` are
    refused with `TLS_ERROR`.
  - Once a capability is available on 6.1, each StartCLI session on a 6.1 node is preceded by
    the server's own TLS handshake against the trust store and the pin (on failure no StartCLI
    process starts, so no login is attempted), the password reaches StartCLI only on its
    standard input, and at most two StartCLI sessions run at once per 6.1 node.

  See `docs/setup.md` ("INUBIT 6.1 nodes (`V6_1`)") and `docs/tools.md` ("INUBIT 6.1
  (feature 012)").

- Feature 013, StartCLI-backed tools on Windows: process restart and kill, the module list and
  version histories of the inventory, `export_artifacts`, `export_archives`, the development tools
  and `deploy_release` now run on Windows with the INUBIT client's `bin\startcli.bat`, started
  through the command interpreter of the system directory (setup.md "StartCLI on Windows").
  - Values passed outside the StartCLI command that the interpreter would interpret (`"` `%` `!`
    `^` `&` `|` `<` `>`, control characters, non-ASCII) are refused before any process starts: a
    setting with `CLI_UNAVAILABLE` and a warning in `--check-config`, a username with
    `AUTH_FAILED`; a `cli.home` on a network path is refused; a password outside ASCII is refused
    until the live check has shown that it reaches the client unchanged. For an INUBIT 6.1
    node these are refused before the TLS pre-check, so the node is not contacted.
  - The password reaches StartCLI only through its standard input; StartCLI gets an allowlisted
    environment with a fixed `PATH`, English messages and UTF-8 output, which is decoded
    independently of the console code page and of CRLF line endings.
  - File paths inside the command follow a drive-letter rule with `/` separators (at most 259
    characters, 8.3 names expanded); command lines over 6143 characters are refused.
  - Every StartCLI process tree is bound to the server through a Windows job and ends with a
    timeout, an interrupted call or the server.
  - What the server creates privately (temporary data, backups, packages, deployment lock and
    ledger, workspace and its history, git hooks directory, audit directory and log) gets an
    access list for the account and SYSTEM only, without inherited entries; existing files with
    broader access are reported with an `icacls` command instead of being changed.
  - git runs with `core.longpaths=true`.
  - The offline suite runs on Windows in CI, including every StartCLI-backed, safety and secret
    test against a substitute of `startcli.bat`.

- Feature 016, update check: at start and then every 24 hours the server asks the public GitHub
  API for the latest release of this project (one anonymous request with the user agent
  `inubit-mcp-server/<version>`; no profile, node, host name or credential is sent) and only tells
  about a newer one; it never downloads or installs anything. A newer release shows up as a WARN
  line on stderr, as the new field `serverUpdate` of `get_health`, as a note block in the first
  successful tool result of a session, in the server instructions after a restart (from the cache
  `~/.inubit-mcp/update-check.json`, also offline), and in clients that support MCP elicitation
  as a dialog with "Do not remind me of this version again". The check never delays the start or a
  tool call; failures are logged at DEBUG only. It honours the JVM's proxy settings
  (`-Dhttps.proxyHost`/`-Dhttps.proxyPort`, `-Djava.net.useSystemProxies=true`) and is switched off
  with `updateCheck.enabled: false` in the profile or `INUBIT_MCP_UPDATE_CHECK=off`; then it sends
  nothing and reads or writes no cache. `--version` and `--check-config` never check.
- INUBIT 9.0 support (feature 017). INUBIT 9.0 support is derived from documentation and has not
  yet been checked against a live INUBIT 9.0 node.
  - A node running INUBIT 9.0.x (`versionLine: V9_0`, a 9.0 pin such as `"9.0.7"`, or `AUTO`
    detected as 9.0) gets every capability of 8.1 — reads without the "not verified" warning, the
    write tools and `deploy_release` (9.0 → 9.0 only) — when the StartCLI client check passes.
    `V9_X`, INUBIT 9.1 and later keep reads unverified and writes refused.
  - One StartCLI client per INUBIT version: `defaults.cliClients` maps a major.minor (`"8.1"`,
    `"9.0"`) to a client `home` and optional `javaHome`. A node uses the entry of its pinned or
    detected major.minor (precedence: `cli.home` of node and group, then the entry, then
    `cliHome`); an `AUTO` node switches its client when it is found to run another version, and the
    new client is checked before its first use. INUBIT 8.1 clients run on JDK 17, INUBIT 9.0
    clients on JDK 21; `--check-config` warns about another JDK or none, a `home` or `javaHome`
    that does not exist, a `home` without `bin/startcli.sh` (`bin\startcli.bat` on Windows), a
    client range that excludes its key, an undeclared key such as `"9.1"` and `versionLine: V9_X`
    ("does not select 9.0 support; use V9_0 (INUBIT 9.0.x) or AUTO").
  - The default StartCLI address depends on the major version: INUBIT 9.x uses the base URL
    without `/ibis/servlet/IBISSoapServlet`, which INUBIT 9.0.2 removed; 6.x, 8.x and unknown
    versions keep the servlet path. An explicit `cli.url` with the servlet path on a 9.x node
    gives a warning in `--check-config` and in the results of StartCLI-backed tools.
  - `list_nodes` shows per node the StartCLI choice as `startCli` (`clientDirectory`, `source`,
    `versionEntry`, `address`, `final`); `clientDirectory` shows the local client path on
    purpose, a URL is never shown. `--check-config` names the chosen client and address on the
    lines of nodes whose client depends on their version, and one line per checked client.
  - `CLI_UNAVAILABLE` for a missing client names the version and, e.g. on a 9.0
    node, the hint to add `defaults.cliClients."9.0"`; a call caught by a client change between
    its admission and the start of StartCLI launches nothing and reports `CLI_UNAVAILABLE` with
    the next step "Call the tool again". On INUBIT 9,
    the `AUTH_FAILED` next step of a StartCLI login failure says that the user must exist in the
    internal user management (OAuth-only users cannot use StartCLI).
  - Migration 8.1 → 9.0 in [docs/setup.md](docs/setup.md#migration-from-inubit-81-to-90).

### Changed

- Deliberate changes of feature 012 for existing profiles; otherwise 8.1 and 9.x nodes behave as
  before, and the `AUTO` detection stays REST-based:
  - The capability `diagnosis` is split into `process_diagnosis` (`find_processes`) and
    `log_diagnosis` (`query_logs`), with the same states as before on every version other than
    6.1. `list_nodes` (`capabilities`) and the 6.1 part of `--check-config` show the two names;
    refusal and warning texts name them in words, e.g. "INUBIT 9.1.0 on dev/node1 is not
    verified for process diagnosis; results may be incomplete" (before: "… for diagnosis …").
  - When the `AUTO` detection request was answered with HTTP 404, the unknown-version warning
    adds a conditional hint: "the INUBIT version of dev/node1 is unknown (UNEXPECTED_RESPONSE at
    …); if dev/node1 runs INUBIT 6.1, pin V6_1; results are unverified".
  - The read tools `find_processes`, `query_logs`, `list_inventory`, `get_inventory_item`,
    `export_artifacts` and `export_archives` are no longer announced when every node that could
    run them is pinned to a version that does not support their capability (e.g. a profile of
    INUBIT 6.1 nodes only), as write tools already are since feature 009. `list_nodes`, `get_health` and
    `check_artifacts` are always offered; `AUTO` nodes count as capable.
  - The `versionLine` error message lists `V6_1` among the accepted values.

- Feature 016: the JAR manifest carries `Implementation-Title` and `Implementation-Version`, so
  the version of a JAR can be read without starting it and independent of its file name; the
  server (`--version`, `serverInfo.version`) takes its version from there. The JAR may be renamed,
  e.g. to `inubit-mcp-server.jar`, so the MCP registration stays the same across updates.

- Feature 017:
  - REST requests now send an `Accept` header per request that names the format the server
    parses (`application/xml, */*;q=0.1` for `/system/info` and the model endpoints,
    `application/json, */*;q=0.1` for the healthcheck, readiness, metrics and logs, `*/*` for the
    model export) instead of the fixed `application/json, application/xml;q=0.9, */*;q=0.8` —
    also on INUBIT 8.1, where the answers stay the same. A JSON error body with a `message` gives
    that message as the scrubbed `excerpt`; the error codes stay status-based.
  - INUBIT 9.0 is no longer refused for writes and no longer read with the "not verified"
    warning; examples of an unsupported version now use INUBIT 9.1.
  - The `versionLine` error message lists `V9_0` among the accepted values.
  - `list_nodes.cliAvailable` refers to the client currently chosen for the node.
  - The next step of the `CLI_UNAVAILABLE` refusal "No JDK for StartCLI on <node>" names both
    JDKs on every node: "Set cli.javaHome to the JDK the INUBIT client needs (8.1: JDK 17, 9.0:
    JDK 21)".

### Removed

- The statement and the `CLI_UNAVAILABLE` "CLI tools are not supported on Windows in this
  version", and the matching warning of `--check-config`.

### Fixed

- A write is no longer sent after a parallel call found another INUBIT version: a write
  (`restart_process`, `kill_process`, `import_artifacts`, `set_active`, `restore_backup`,
  `tag_artifacts`, `run_e2e_test`, `deploy_release`) admitted for one INUBIT major.minor is refused
  with `UNSUPPORTED_VERSION` ("INUBIT on test/node1 changed from 8.1.17 to 9.0.7 during this call;
  the write was admitted for INUBIT 8.1; nothing was sent") when a parallel call finds another
  major.minor — also for a change from 8.1 to 9.0, where both versions are supported — or, on an
  `AUTO` node, marks the version as possibly changed. A patch change does not refuse. Steps of a multi-step write
  that were already sent stay sent; a `deploy_release` rollback that cannot be sent says on which
  INUBIT version its backup was taken.

## [0.7.1] - 2026-11-06

The manual checks left open in 0.7.0 have run; no functional change.

### Changed

- Feature 015, Workbench import (SC-001) checked by hand on 2026-11-06 against INUBIT 8.1.14:
  archives written by `export_archives` on a development stage imported in the Workbench without
  error; workflow, modules and repository files equal to the original. The plug-in type string
  `Workflow Connector` (`ModuleGroupName` in `module/module.xml`) is confirmed; only the comment of
  `V81WorkflowArchives` changes.
- Feature 014, start-up dialogs and live step checked by hand on 2026-11-06: one dialog per server,
  rejection memory per server, `--forget STAGE/SERVER`, migration of stage-keyed rejections, an
  `--accept` from a terminal while a dialog holds the profile lock, and on a real stage marked with
  `tls.pinPerServer` a per-server adoption and prune. A real `TLS_ERROR` inside a Claude session
  did not occur, so the in-session rule was not exercised.
- `docs/setup.md` "Converting a stage": before marking a stage, install the `inubit-cert-check` of
  the release and set the profile's `serverJar` to 0.7.0 or later; an older tool refuses
  `pinPerServer`, and an older `serverJar` makes every adoption roll back.

## [0.7.0] - 2026-11-06

Feature 011: credentials only from the credential store of the system or from AWS Parameter
Store. Feature 014: stages whose servers present different certificates (`tls.pinPerServer`).
Feature 015: Workbench archives (`export_archives`). Contains the fixes of 0.6.3 and 0.6.4. The
live check against the real credential store (`docs/live-tests.md`) ran on macOS: entries read, a
value with non-ASCII characters decoded, a missing entry "not found", a denied access dialog
`ACCESS_DENIED`. It has not run on Windows and Linux; there the adapters are covered by tests with
fakes only. The manual live check of feature 014 against stages with different certificates and
its start-up dialogs have not run yet.

### Breaking

- **Environment variables are no longer read for INUBIT credentials.** Every node reads its
  credentials from the credential store of the system the server runs on (macOS Keychain, Windows
  Credential Manager, Linux Secret Service; the default) or from AWS Systems Manager Parameter
  Store. The entries use the former variable names as account and the service `inubit-mcp`, so
  entries created for the macOS start script of 0.6.x keep working; the start script is no longer
  needed. Upgrading: [docs/migration-environment-variables.md](docs/migration-environment-variables.md).
- `credentials.source: { type: environment }` is refused at startup with a hint to the
  replacement (`type: credentialStore`, the default, or `awsParameterStore`).
- Credentials are read on a node's first use, no longer at startup: a missing entry no longer
  stops the server but fails the first call on that node with `AUTH_FAILED` (and is reported by
  `--check-config`).
- Only one of the two end-to-end entries (`_E2E_USERNAME` / `_E2E_PASSWORD`) now fails
  `run_e2e_test` naming the missing entry; before, one variable alone silently meant no basic
  authentication.

### Added

- Credential store adapters: `/usr/bin/security` on macOS, `CredReadW` on Windows (new dependency
  JNA 5.19.1, Apache-2.0 option of its dual license, see `THIRD-PARTY-NOTICES.md`), `secret-tool`
  on Linux (needs `libsecret-tools`/`libsecret` and a Secret Service). One entry is read at a
  time (at most one access dialog), 60 s per node, 30 s back-off after a failure.
- `credentials.prefix` as the name of the profile-wide entry prefix (`envPrefix` still works, with
  a warning).
- `--check-config` reads every credential store entry once and shows per node the entry found and
  its outcome (`ok`, `not found`, `invalid value`, `access denied`, `not checked`); a store that
  cannot be asked is a warning.
- A warning names (never shows) environment variables that earlier versions read as credentials.
- Opt-in live check of the credential store (`mvn verify -Plive-store` with
  `INUBIT_LIVE_STORE=1`).
- Feature 014, stages whose servers present different certificates:
  - `tls.pinPerServer: true` on a group marks a stage whose nodes each present their own
    certificate. Each https node then needs its own `tls.pinnedCertificateSha256`, and REST calls
    check that node's pin; `--check-config` refuses a marked stage with a stage-wide pin, without
    a stage trust store, without a pin per https node, or, in a stage with more than one node, a
    node that inherits `cli.url` / `e2e.soap.baseUrl` from the stage. Stages without the setting
    are unchanged.
  - In a marked stage every StartCLI call to an https `cli.url` is preceded by a TLS handshake to
    that address that checks the server's own pin. A mismatch or failure refuses the call with
    `TLS_ERROR`, `TIMEOUT` or `UNREACHABLE` before StartCLI starts and before credentials are
    used.
  - `inubit-cert-check` works per server in marked stages: `--check` reports each server,
    `--accept STAGE/SERVER` adopts one server's new certificate, `--prune` keeps every
    certificate a server of the stage expects, `--forget STAGE[/SERVER]` clears remembered
    rejections, and `--interactive` shows one dialog per changed server. A certificate that
    another server of the stage expects is flagged with an `expectedBy` note (dialog warning
    "this is the certificate expected for server …").
- Feature 015, Workbench archives (#56):
  - New tool `export_archives`: exports the technical workflows of one diagram group as one
    Workbench-importable archive per workflow (`<name>.diagram.zip`) into a local folder, from one
    StartCLI `export` (read-only for INUBIT; the workspace is not touched). The archives hold the
    workflows' secrets (passwords, keys, certificates, saved test messages) **in clear text**, as
    the Workbench needs them; nothing is redacted.
  - No archive is written without `acknowledgeClearTextSecrets: true`, and the tool is annotated as
    not read-only so that clients ask before calling it (the client confirmation; the
    acknowledgement does not replace it). Existing files are never replaced.
  - Folder rules: the target folder must be an absolute local path and must not be a network share
    (UNC path or mapped network drive), nor lie inside `~/.inubit-mcp`, the workspace, the audit
    directory, the configuration directory, the folder of the configuration file in use or a git
    working tree. A folder below a known cloud-synchronized root (iCloud Drive, OneDrive, …) is
    accepted with a warning.
  - On POSIX the archives are `rw-------` and created folders `rwx------`; on Windows the archives
    and folders inherit the target folder's ACLs, so choose a folder only you can read.
  - A production group is refused with `PRODUCTION_PROTECTED` unless it sets the new group setting
    `archives.productionOptIn` to `true` (default `false`, independent of `write.*`); `--check-config`
    shows the archive state per group and warns about the setting on a non-production group.
  - Every call that passes the input schema is audited (as `export_archives`). A failure while
    writing the archives (after all checks passed) ends as `PARTIALLY_COMPLETED`, also when none
    was written, and names the archives written, the failed one and the ones not written; an
    existing file or another refusal before writing is `REFUSED` and writes nothing.

### Changed

- A changed password needs no restart for any source: after INUBIT rejects a login the server
  reads the node's credentials once more (at most two failed logins per node per 60 s). Messages
  name the entries or parameters to correct and no longer ask to restart the MCP client.
- Within calls over several nodes, a node's part gets the read time (61 s credential store, 11 s
  Parameter Store) on top of its deadline only while its credentials are not read yet; a timeout
  during a pending credential store read names a possibly open access dialog.
- `query_logs` and `find_processes` check their input for every node before any node is contacted
  and without reading credentials.
- The audit `account` of a node before its first read is `(credential store <entry> or <entry>)`.
- AWS SDK for Java v2 2.57.3 → 2.57.7 (the same artifacts). `THIRD-PARTY-NOTICES.md` is
  updated.
- Feature 014, for marked stages (`tls.pinPerServer`) only: change-log lines of
  `inubit-cert-check` carry `server=`, and rejections are remembered per server (a leftover
  stage-wide entry is removed). For all stages, the rule for running Claude sessions in
  `docs/setup.md` also fires on a pin mismatch (`CertificateException`) and on
  `SunCertPathBuilderException`, and adopts with `--accept <target>`. Stages without the setting
  otherwise behave as before.

### Fixed

- An end-to-end test password shorter than 4 characters is refused, like the password and the
  `e2ePassword` parameter; before, a short `_E2E_PASSWORD` variable was accepted although it
  cannot be scrubbed reliably (since 0.7.0 checked when the entry is read).
- `SECURITY.md` names AWS Systems Manager Parameter Store as a credential source (feature 010)
  and its bound of two failed logins per node per 60 s.
- `import_artifacts` (and the import step of `deploy_release`) no longer rolls back a successful
  import of an artifact that has a Workbench user comment. The export appends the user comment to
  the check-in comment as one more `###` segment; the verification read it as part of the
  check-in comment and reported `VERIFY_MISMATCH` ("the check-in comment does not carry exactly
  the reason"). The appended user comment is now removed before the reason is compared.
- `import_artifacts` and `deploy_release` no longer report `VERIFY_MISMATCH` and a failed
  rollback when INUBIT rewrites the `xslt.transformer` of an imported XSLT Converter module from
  the plain Saxon factory (`net.sf.saxon.TransformerFactoryImpl`) to its Saxon-EE factory of
  `com.saxonica.config` (seen on 8.1.17, #55). The verification of the import or deployment, of
  its rollback and of `restore_backup` accept this rewrite and nothing else; after a successful
  import the workspace holds the server's value, as for every verified import. The preview of
  `deploy_release` lists a module that differs from the target only in this rewrite as
  `UNCHANGED`, so redeploying such a release no longer imports it again.

## [0.6.4] - 2026-11-04

Bug fix release from the 0.6.x line (branch `release/0.6.x`, based on 0.6.3); it does not contain
the credential store changes planned for 0.7.0. Live checks are unchanged since 0.6.1.

### Fixed

- `import_artifacts` (and the import step of `deploy_release`) no longer rolls back a successful
  import of an artifact that has a Workbench user comment. The export appends the user comment to
  the check-in comment as one more `###` segment; the verification read it as part of the
  check-in comment and reported `VERIFY_MISMATCH` ("the check-in comment does not carry exactly
  the reason"). The appended user comment is now removed before the reason is compared.

## [0.6.3] - 2026-11-02

Bug fix release from the 0.6.x line (branch `release/0.6.x`, based on 0.6.2); it does not contain
the credential store changes planned for 0.7.0. Live checks are unchanged since 0.6.1.

### Fixed

- Secret redaction of exported modules no longer replaces the routing settings of a
  demultiplexer. A demultiplexer names each output by its target module, so for a target whose
  name contains "certificate" (e.g. a `GetCertificate` module) the properties ending in
  `@@@DeMuxInput`, `@@@ProcessingOrder` and `@@@Description` were redacted as a private key. They,
  `DefaultOutput` and the `namespacesMap` subtree are now emitted verbatim; inside
  `xslt.sourceVariables` everything is still treated as a secret.

## [0.6.2] - 2026-10-28

Dependency update; no change to tools, configuration or output. Live checks are unchanged since
0.6.1: the INUBIT version detection (feature 009) has been checked read-only against one
development node of a real INUBIT installation; the write steps of feature 008 and the AWS
Parameter Store of feature 010 have not been checked live.

### Changed

- Jackson 3 (`jackson-core`, `jackson-databind`, `jackson-dataformat-yaml`) 3.1.7 → 3.1.8.
- AWS SDK for Java v2 2.54.3 → 2.57.3. The SDK now brings its own
  `software.amazon.awssdk:eventstream` in place of `software.amazon.eventstream:eventstream` 1.0.1;
  its repackaged jackson-core is 2.21.8. `THIRD-PARTY-NOTICES.md` is updated.
- Build: maven-surefire-plugin 3.6.0 → 3.6.1.

## [0.6.1] - 2026-10-27

Dependency update. Since 0.6.0 the INUBIT version detection (feature 009) has been checked live,
read-only, against one development node of a real INUBIT installation (see the "Live check
record" in `specs/009-inubit-version-detection/quickstart.md`). The write steps of feature 008 and
the AWS Parameter Store of feature 010 have still not been checked live.

### Changed

- MCP Java SDK 2.0.1 → 2.1.0 (`mcp`, `mcp-core`, `mcp-json-jackson3`). For this server's STDIO
  transport the relevant change is that sending a message is now thread-safe. No change to tools,
  configuration or output.

## [0.6.0] - 2026-10-23

Features 008 (repository files on a development stage), 009 (INUBIT version detection) and 010
(configurable secret sources). Verified by the offline test suite only: the live checks against a
real INUBIT node and a real AWS Parameter Store have not been run for this release.

### Added

- Repository files on a development stage (feature 008): schemas, stylesheets, WSDLs and other XML
  files below `/Root/<owner>/` can be brought from the workspace into a development node, not only
  read:
  - Setting `development.repository` (`READ_ONLY` by default, or `WRITE`; defaults, group, node),
    effective only on a development stage. An explicit `WRITE` on a node that is not a development
    stage, or on a production group or its nodes, is a startup error; on a non-production group
    without a development node it is a warning. `--check-config` adds
    `, repository: write | read-only` to the development part of a node's line, and `list_nodes`
    reports `repositoryWrite`.
  - `import_artifacts` takes the new scope `repositoryPaths` (1–50 paths relative to the owner's
    repository root). A diagram-group or module import also carries the new and changed
    repository files that the modules reach, also through other repository files; a diagram group
    with only repository changes is a valid import. Every call that would send a repository file
    returns a preview with a server code first, also on a node with
    `development.confirmation: CLIENT`. The preview lists the files in `create`, `modify`,
    `existing` and `identical`, the workspace artifacts outside the scope that use them
    (`repositoryReferences`), a diff (`repositoryDiff`) and the shared-use warnings. The
    repository files are imported before the workflows and modules, verified byte for byte and
    written back to the workspace; on a failure they are rolled back from the backup first, and a
    failed repository rollback names the files and points to `restore_backup` or the Workbench
    (only to the Workbench and the backup's repository exports if the last re-export of the
    repository files failed).
    Created files are never removed (`createdNotRemoved`). The result's `tag` lists the imported
    repository files the group tag covers (`tag.repositoryFiles`); audit records name every file
    with its operation and hash, never its content.
  - `export_artifacts` takes the new scope `repositoryPaths` (1–20 files or folders, folders
    recursively, at most 500 files and 100 MiB); if any path is missing on the node, the whole
    call is `NOT_FOUND` and nothing is written. Two paths that differ only in letter case are
    refused with `INVALID_INPUT`.
  - `restore_backup` also restores the previous content of the repository files the backed-up
    development call changed, repository files first, with conflict check, verification and
    rollback, and always with a server code. Files that call created stay
    (`createdNotRemoved`); a file changed on the node since is a `CONFLICT`. Backups of
    deployments are restored as before, whatever the switch says.
  - Error code `REPOSITORY_WRITE_DENIED`: on a node whose `development.repository` is
    `READ_ONLY`, an import or restore that would create or change a repository file is refused as
    a whole, naming the paths, before anything is sent.

  See `docs/setup.md` ("Development settings", "Artifact workspace") and `docs/tools.md`
  ("Repository files (feature 008)", `restore_backup`).
- INUBIT version detection and version-dependent capabilities (feature 009): every tool needs a
  capability (`monitoring`, `diagnosis`, `inventory`, `workspace_export`, `development_writes`,
  `deployment`, `e2e_test`, `process_control`), and the server declares per INUBIT version which
  of them are supported. INUBIT 8.1.x supports all of them; any version other than 8.1.x (9.0,
  later or earlier versions), `V9_X` and an unknown version run reads unverified (with a warning)
  and refuse writes. No 9.0-specific access is part of this version. What changes for existing
  profiles is listed under "Changed".
  - `versionLine` also accepts a concrete version such as `"8.1.17"` or `"9.0.7-HF1"` (major,
    minor and patch; a suffix is kept and ignored for matching; quote it). Any other value is a
    configuration error that names the key.
  - StartCLI client check: for each node with a StartCLI installation the server runs
    `startcli.sh -v` locally (no credentials, no INUBIT contact) in `get_health`, before the first
    StartCLI-backed call on the node and in `--check-config`, and compares the client version and
    the INUBIT range it declares with the node's version. A different version gives a warning; a
    failed or timed-out check is retried at most once per 60 s.
  - `list_nodes` reports a `version` block per node: the setting, the last known server version
    with its source and time (or `not_yet_detected` / `unknown` with the reason), the StartCLI
    client, a support status (`supported`, `partially_supported`, `unsupported`, `unknown`) and
    the usable and not usable capabilities. It still contacts no node.
  - `get_health` reports the StartCLI client per node (`client`: version, declared range and
    comparison with the server version, or `not_available`); a check that fails or does not
    finish within the health time budget is the new part `client` in `unavailable`.
  - Optional `warnings` in the results of `find_processes`, `query_logs`, `list_inventory`,
    `get_inventory_item`, `restart_process` and `kill_process`, and at the top level of the
    `deploy_release` preview: version and client warnings of the node. They also go into the
    existing `warnings` of `export_artifacts` and of the `deploy_release` result. A version
    warning of the `check_artifacts` module lookup becomes the new finding
    `MODULE_LOOKUP_WARNING`; a refused lookup turns the modules into `MODULE_UNVERIFIED` with the
    reason.
  - `--check-config` adds `inubit: <versionLine>` to each node's line and, after a successful
    client check, `client: <version> (<from>–<to>)` with `client vs pin: …` for a concrete pin or
    `server version: determined at runtime` otherwise. The existing warning per `V9_X` node now
    reads "versionLine V9_X: write tools are refused on this node (…); read tools run unverified"
    (before: "… the 8.1 adapters are used"); new is one warning per failed client check (not an
    error).

  See `docs/setup.md` ("INUBIT version (`versionLine`)", "StartCLI client check") and
  `docs/tools.md` ("INUBIT versions and capabilities (feature 009)", `UNSUPPORTED_VERSION`).
- Configurable secret sources (feature 010): a node's INUBIT credentials come from environment
  variables (the default, as before) or from AWS Systems Manager Parameter Store. A profile
  without the new settings behaves as before. No tool, parameter, result field or error code is
  new. What changes for existing profiles is listed under "Changed".
  - `credentials.source` at the top level, on a group or on a node (node before group before
    profile): `type: environment` (optional `prefix`) or `type: awsParameterStore` with `region`
    and an optional `awsProfile` of the local AWS configuration. `credentials.parameters` on a
    group or node names the full Parameter Store name per kind (`username`, `password`,
    `trustStorePassword`, `e2eUsername`, `e2ePassword`); a node's own name wins over its group's,
    and the group's names apply only to nodes without their own `source`. The profile holds names
    only, never a value or an AWS key; a value that is not a valid parameter name is refused
    without being echoed.
  - The server starts without contacting AWS. A node's username, password and (if named) trust
    store password are fetched together on the node's first use (one `GetParameters` request with
    decryption, bounded by 10 s), shared by concurrent calls and kept in memory for the life of
    the process; its end-to-end credentials on its first `run_e2e_test`. A failed fetch is not
    repeated for 30 s. AWS access uses the standard AWS credential chain, or the named AWS
    profile (SSO and assume-role profiles included). Fetched values pass the same checks as
    environment variables; a `StringList` is refused, a plain `String` is accepted with a
    warning in the log.
  - Rotation: when INUBIT rejects the login of a Parameter Store node, its credentials are read
    once more; changed values are used from the next call on, without a restart, with exactly one
    further login, otherwise the node pauses for 60 s as before.
  - A failed fetch is `AUTH_FAILED` (parameter missing or empty, access denied, invalid value,
    unknown AWS profile, no AWS credentials) or `UNREACHABLE` (store unreachable, throttled or
    not answering within 10 s), naming node, region, AWS profile, parameter and failure, never a
    value or AWS's own message (that goes to the scrubbed log; one `secret.fetch` record per
    fetch). `AUTH_FAILED` after a rejected login names the parameters ("… in Parameter Store
    (…); no restart is needed"), and `TLS_ERROR` about the trust store password names its
    parameter.
  - `get_health` keeps its time budget: a node whose first fetch does not finish within it is
    reported as `TIMEOUT` "<node>: credentials not yet available (still fetching from AWS
    Parameter Store); call get_health again shortly", without any request to that node. The
    per-node deadlines of `find_processes`, `query_logs`, `list_inventory` and
    `get_inventory_item` are 11 s longer for Parameter Store nodes, so a slow store fails only
    that node.
  - The audited `account` of a Parameter Store node is the fetched username (after a rotation the
    current one), or `(Parameter Store <username parameter>)` on records written before the first
    fetch.
  - `--check-config` reads and validates every configured parameter, never printing a value, and,
    once the profile uses `credentials.source`, shows per node `secrets: environment` or
    `secrets: awsParameterStore (<region>[, profile <awsProfile>])` with each name and its outcome
    (`ok`, `not encrypted`, `not found`, `access denied`, `invalid value`, `not checked`).

  See `docs/setup.md` ("4. Credentials: sources", "The `secrets:` part") and `docs/tools.md`
  ("Credentials from AWS Parameter Store (feature 010)").

### Changed

- Exports write the repository files the exported workflows and modules reach **transitively**:
  also files that only another repository file includes or imports, and the message-type schemas
  of the module index (`InputMessageTypeSchema`, `OutputMessageTypeSchema`). An export can
  therefore write more files than before. A URI in a string literal (e.g. in an `xsl:variable`)
  no longer counts as a reference. Repository files below another owner's root are no longer
  written; a warning counts them.
- `check_artifacts` also checks these references, including inside repository files (and still
  reports every `inubitrepository:` URI): a missing included schema or stylesheet, or a missing
  message-type schema, is `REPOSITORY_REF_MISSING`; one in another owner's root is
  `REPOSITORY_REF_UNVERIFIED`.
- The workspace history entry that records the verified state after `import_artifacts`,
  `restore_backup` or `set_active` carries the call's reason as a `Reason: <reason>` trailer next
  to `Server-State`.
- Backup manifests of development calls name the repository files the backup holds
  (`repositoryPaths`) and keep them, and their `kind`, when the call's outcome is recorded.
  Manifests of earlier versions stay readable.
- Deliberate behaviour changes of feature 009. Before, every tool ran with the 8.1 adapters and
  at most a warning, whatever the version; now the error code `UNSUPPORTED_VERSION` (reserved
  until now) is returned, before anything but the version detection and the local client check
  is sent, and refusals of write tools are audited:
  - Write tools (`restart_process`, `kill_process`, the development writes, `run_e2e_test`,
    `deploy_release`, `restore_backup`) are refused on an unknown version, also after a failed
    `AUTO` detection, which used to fall back to 8.1 with the warning "INUBIT version could not
    be detected (…); assuming 8.1". The remedy is to fix the cause or to pin the version the node
    runs (`V8_1` or a concrete version).
  - Write tools are refused on `V9_X` nodes and on nodes detected as INUBIT 9.x (or any version
    other than 8.1), which used to run them with an "unsupported" warning.
  - A pin that `get_health` contradicts (a different major.minor) refuses writes on that node
    until a later `get_health` reads a matching version or the server restarts with a corrected
    pin; a different patch only gives a warning.
  - StartCLI-backed tools, reads included, are refused on a node whose StartCLI client declares an
    INUBIT range that excludes the node's major.minor (e.g. an 8.1 client at a 9.0 node);
    `get_inventory_item` for a diagram then returns its REST data with the version history in
    `unavailable`.
  - `deploy_release` checks every source and target node in the preview and again before the
    execution, and is refused as a whole if any node is refused or unknown or the nodes run
    different minor versions (8.1.x → 8.1.y is allowed). `restore_backup` of a deployment backup
    follows the deployment rules.
  - A write tool is no longer announced when every node that could run it by configuration is
    pinned to a version that does not support it (e.g. only `V9_X` nodes have `write.enabled`);
    `deploy_release` (and `restore_backup` for deployment backups) only when a node of a target
    group may deploy. `AUTO` nodes count as capable.
- Before a write, the version of an `AUTO` node is detected again (one `/system/info` request)
  if it is older than `inventory.cacheTtl` or was marked stale. A response the 8.1 adapters did
  not expect marks it stale.
- An HTTP 404 from a fixed endpoint (`/system/info`, the diagram list, the log query) is
  `UNEXPECTED_RESPONSE` ("the node may run another INUBIT version") instead of `NOT_FOUND`; a 404
  for a requested process or diagram stays `NOT_FOUND`.
- `list_nodes` reports `versionLine` as the configured string (also a concrete version) instead
  of an enum value.
- The version warnings of `get_health` and the read tools read "INUBIT 9.0.7 on <node> is not
  verified for <capability>; results may be incomplete" and "the INUBIT version of <node> is
  unknown (<code> at <time>); results are unverified", instead of "… is unsupported in this
  version; the 8.1 adapters are used" and "… assuming 8.1".
- Deliberate behaviour changes of feature 010:
  - A `credentials` section on a group or node, refused before as a credential key, now sets
    `source` and `parameters`. Inside every `credentials` section only the documented keys are
    accepted (top level `envPrefix` and `source`; group and node `source` and `parameters`); any
    other key, an AWS access key included, is a startup error naming its path. The error for a
    credential key in the file now names both sources ("… set the value in the environment
    variable (…) or store it in AWS Parameter Store and name it in credentials.parameters").
  - `--check-config` exits 1 also for a configured Parameter Store parameter that is missing,
    empty, denied or invalid, and for an unknown AWS profile; missing AWS credentials and an
    unreachable store are warnings ("resolvability not checked"). It may now access the network,
    but only to read these parameters (and what the AWS credential chain contacts for a login).
  - The checks of the environment variables (collisions, variables shared with another profile,
    `<PREFIX>_*_PASSWORD` variables that match no group or node) consider only nodes that read
    environment variables. A password variable left over for a node that now reads Parameter
    Store is therefore warned about as matching no configured group or node.
  - `find_processes` and `query_logs`: for a Parameter Store node whose credentials are not
    fetched yet, an `INVALID_INPUT` of the node's adapter checks (an unsupported log filter, an
    unsendable character) is that node's `error`; before, it failed the whole call. Checks that
    need no node (time format and range, paging, the `processId` pattern) still fail the whole
    call.
  - A Parameter Store node allows up to two failed logins per 60 s (the re-read after a rejection
    allows one further login with changed values); a node with environment variables keeps one.

### Fixed

- `check_artifacts` decodes percent-escaped repository paths before the existence check, so a
  reference to e.g. `a%20b.xsd` no longer gives a false `REPOSITORY_REF_MISSING`; its messages
  show the decoded path.

### Dependencies

- AWS SDK for Java v2 `2.54.3` (Apache-2.0, pinned by its BOM) for Parameter Store: `ssm`, `sso`,
  `ssooidc`, `sts` and `url-connection-client` as the only HTTP client (the Netty and Apache
  HTTP clients are excluded), used only in `adapter/aws`; the modules are listed in
  `THIRD-PARTY-NOTICES.md`. The executable JAR grows from about 14 MB to about 26 MB.

## [0.5.3] - 2026-10-17

### Fixed

- A repository import that INUBIT carried out is no longer taken for a failure. StartCLI prints
  the import's progress text `Completed = … MB / … MB` without a line break, so its `1-OK`
  message follows on the same line; the output parser now reads it there. Before, every
  repository import of `deploy_release` (the new and changed repository files a release brings
  along) ended as a failure although the node had taken the files.

## [0.5.2] - 2026-10-09

### Fixed

- The automatic git maintenance (`gc --auto` or geometric repack) that a commit in the workspace
  triggers now runs in the foreground of that commit instead of detaching. A detached
  maintenance outlived the call and kept writing packs while the next git call or the cleanup of
  the workspace ran (seen as a sporadic test failure "Failed to delete temp directory …
  .git/objects/pack"). Such a commit now takes a few seconds longer roughly every 6700 new
  objects.

## [0.5.1] - 2026-10-09

### Fixed

- INUBIT writes the outgoing connections of a workflow module in a non-deterministic order. Every
  comparison now ignores that order: `import_artifacts`, `set_active` and `restore_backup` no
  longer end in a false `VERIFY_MISMATCH`, a needless rollback, a false `rollback: FAILED` or a
  false `CONFLICT`; `deploy_release` classifies such workflows as `UNCHANGED` (or `LAYOUT_ONLY`
  if their layout differs as well), finds the source nodes consistent and verifies and rolls back
  without a false mismatch. Fingerprints of previews, backups and the deployment ledger are
  computed with the connections in one order.
- Real differences are still found: a connection added, removed or changed (target, id, label
  position), any other content change and a different order of the workflow modules themselves.
  What is imported, deployed, restored or stored is unchanged, and difference reports still show
  the renderings as the server wrote them.
- Fingerprints that 0.5.0 or earlier recorded in backups and in the deployment ledger are still
  recognised, so restoring such a backup or the next deployment preview is not refused or warned
  about for content that is unchanged. Known limitation: a fingerprint recorded by 0.5.0 or
  earlier while the server showed one connection order is not recognised after the order
  flipped, so restoring such an old backup is refused with `CONFLICT` (nothing is changed) and
  the next deployment preview may warn `OUTSIDE_CHAIN` for that workflow.
- `export_artifacts`, and the write-back after an import or a deployment, keep a workspace
  workflow file that differs from the server's new rendering only in that order: no rewritten
  file, no commit and no `MODIFIED` entry for it. The workspace still holds only renderings as
  the server wrote them.

## [0.5.0] - 2026-10-09

### Added

- `tools/inubit-cert-check.py` (feature 006): an operator tool for changed server certificates of
  a stage. `--check` compares the certificate every server presents with the stage's pin (text or
  `--json`; exit 0, 10 changed, 20 unreachable). `--accept STAGE FINGERPRINT` adopts a certificate
  only after re-verifying it on every server of the stage: backups, trust-store import, single-line
  pin change, validation with the server's `--check-config`, rollback on any failure or interrupt,
  one audit line. `--interactive` (for the launcher) asks in a desktop dialog when the server
  starts and never writes to stdout; `--prune` removes superseded trust-store entries and
  `--forget` drops a remembered rejection. Python 3.9 standard library only, tests in `tools/tests`
  (also run in CI). See `docs/setup.md`, section 5 "Certificate changes".

## [0.4.3] - 2026-10-08

### Fixed

- `import_artifacts`: the preview now lists, under `identical`, an unchanged workspace module that a
  changed workflow references but that the diagram group's export lacks (e.g. a module exported on
  its own, or left by a rolled-back import). Before, the import bound the workflow to that module
  without the preview saying so. Such a module is exported on its own and compared with its
  exported base. If it changed on the node since that export, the import is a `CONFLICT`.
  Unchanged modules inside the group's export are not listed.

### Changed

- The result of `import_artifacts` carries `identical` as well. The tool description, README and
  `docs/tools.md` explain `existing` and `identical`.

## [0.4.2] - 2026-10-08

Not tagged or released on its own; its changes are part of the 0.4.3 release.

### Fixed

- `import_artifacts`: an embedded stylesheet or WSDL that ends with a line break (as an editor
  saves it) no longer fails the verification with `VERIFY_MISMATCH`. INUBIT stores embedded XML
  documents without trailing whitespace: the archive is built that way, and the change set, the
  conflict check and the verification compare `.xsl` and `.wsdl` files without trailing
  whitespace and with either line end.
- `import_artifacts`: after a rolled-back import, the next import of the same diagram group is no
  longer a `CONFLICT`. The conflict check compares reviewed content, so the check-in comment and
  last update a rollback wrote are no change; a new artifact the node has already (e.g. a module
  the rollback left, `createdNotRemoved`) is not sent if identical, otherwise updated as a new
  version and shown as such in the preview (`existing`, `identical`). A module of the change set
  that the diagram group's export lacks is exported on its own, and a module file that an export
  wrote unchanged no longer counts as a local change. Content changes on the node and workflows
  open in the Workbench are still conflicts.
- The conflict and verification difference reports note differences the lines do not show
  (missing trailing newline, line ends, trailing whitespace, a missing file).

### Changed

- `list_nodes` reports `developmentEnabled` (`development.enabled && !production`); the
  description of `writeEnabled` says that it governs restart and kill only.

## [0.4.1] - 2026-10-08

### Changed

- Documentation brought up to date for 0.4.0: README, SECURITY.md, CONTRIBUTING.md,
  `docs/setup.md`, `docs/tools.md` and `docs/live-tests.md` (offered tools, requirements, audit,
  workspace lock, `--check-config` output, error codes and the `deploy_release` challenge).
- The titles of `restore_backup` ("Restore a development or deployment backup on an INUBIT node")
  and `run_e2e_test` ("Send a SOAP test message to an INUBIT node") cover deployment targets too.

## [0.4.0] - 2026-10-07

### Added

- Stage chain and deployments (feature 005): a group with a `deploy` record (`from`, `mode`
  `EXECUTE | PACKAGE_ONLY`, `exclude`) receives releases from exactly one source group;
  `--check-config` shows the chains and each node's `deploy` line.
- `deploy_release`: deploys every diagram group that carries a tag on the source into ONE target
  group, node by node. The first call is always a preview per node (new, changed, layout-only,
  unchanged, excluded, active flags, warnings such as `OUTSIDE_CHAIN`, `SHARED_MODULE`,
  `STAGE_SPECIFIC_VALUE`) with a server code valid `deployConfirmationTtl`; the call with the code
  re-checks, backs up, imports only what changed (repository files, modules, workflows per active
  flag) with each node's own secret values, verifies, rolls back a failing node and stops there,
  then tags the deployed groups, records the ledger and commits the verified state. Package-only
  groups (e.g. production) get owner-only import packages (archives, `diff.txt`,
  `warnings.txt`, `README.md` with the StartCLI commands) and never an import or a tag.
- Error codes `CHAIN_VIOLATION`, `SOURCE_INCONSISTENT` and `DEPLOY_LOCKED`; audit outcome
  `PACKAGED`.
- Deployment live test (`live/DeploymentLiveTest`, opt-in, never production or package-only).

### Changed

- `restore_backup` also restores a deployment backup on the node of the target group it was taken
  on (always with preview and server code); it is offered with an `EXECUTE` target even without a
  development node.
- `run_e2e_test` also runs on non-production nodes of groups that receive deployments, as their
  `e2eTests` allows; it is offered where such a node allows it.

### Fixed

- `import_artifacts` (and deployments): a newly created module was reported as `VERIFY_MISMATCH`
  and rolled back, because INUBIT puts one more `DefaultCommitCommentImport###` in front of the
  check-in comment of a created module; the reason check accepts that form.

## [0.3.0] - 2026-10-07

### Added

- Development on a development stage (feature 004), offered only if a node has
  `development.enabled: true` (never on production groups) and refusing every other node with
  `NOT_DEVELOPMENT`:
  - `import_artifacts`: imports the changed workflows of one diagram group (with their changed or
    new modules), or changed modules, from the workspace. The server enforces the sequence: checks
    of `check_artifacts`, conflict detection against the last verified server state (changed on
    the server, Workbench edit mode), server-side confirmation by default (preview and one-time
    code bound to inputs, workspace and server state, re-checked before sending), a backup,
    an archive with only the changed artifacts and the target's current secret values (in
    memory), protocol matching, verification by re-export with the reason in the check-in
    comment, then the commit with a `Server-State` trailer — or a rollback from the backup.
    Created artifacts are never removed (listed instead).
  - `restore_backup`: re-imports the backup of an earlier development call, limited to the
    artifacts that call changed, with its own backup, conflict check against the state the call
    left, verification and rollback.
  - `set_active`: activates or deactivates one workflow, built from the server's current state.
  - `tag_artifacts`: tags the head versions of whole named diagram groups and their modules
    (INUBIT tags only whole groups). Pre-check and verification export only the requested groups
    (never owner-wide); an existing tag name is reused — it moves to the current versions within
    the requested groups and stays elsewhere; a mismatch or a failing tag command is reported as
    `FAILED` and nothing is removed (a tag removal would act owner-wide).
  - `import_artifacts` takes an optional `tag` for a diagram-group import: the group is tagged
    after the verified import in the same audited call; a tag failure keeps the import
    (`EXECUTED`, `tag.applied: false`, warning to retry `tag_artifacts`); a module import with a
    tag is refused before anything is sent.
  - `run_e2e_test`: sends a SOAP envelope from the workspace (`e2eTests: FREE | CONFIRM`) with a
    test-id header and reports the response, process instances, errors and log entries, found by
    the test id or, marked uncertain, by workflow and time window.
- Settings `development.enabled`, `development.confirmation`, `e2eTests` and `e2e.soap.baseUrl`;
  optional end-to-end basic authentication from `<PREFIX>_<GROUP>[_<NODE>]_E2E_USERNAME` /
  `_E2E_PASSWORD`; `--check-config` shows the development and end-to-end settings per node.
- Backups in `~/.inubit-mcp/<profile>/backups`, kept 30 days (the newest per scope always);
  removals are audited. Every call of the development tools is audited.
- Writes work for user and user-group owners alike: every import names the owner with
  `--importUser` (INUBIT 8.1 refuses `--importUserGroup`). There is no owner-kind lookup and no
  `owners` setting; such a section in a profile is a startup error (unknown key).

## [0.2.0] - 2026-10-06

### Added

- `export_artifacts` (feature 003): exports technical workflows by diagram group, or single
  modules, through StartCLI into a local **workspace** as readable files — one file per workflow,
  per module the module and index files plus every embedded document (stylesheets, WSDLs,
  schemas), the referenced repository files, volatile values under `.meta/` — and records the
  export in the workspace's own git history (never pushed). Uncommitted changes are recorded
  first as `local changes`; an unchanged re-export records nothing. Every secret is replaced by
  `${secret:<property path>}` in memory before anything is written. Offered only if a node has a
  StartCLI installation.
- `check_artifacts`: offline checks of workspace files — workflow structure (edges, ids,
  Demultiplexer keys, parent references, referenced modules with a module-list lookup,
  variables, repository references, derived checksums), stylesheet runs on Saxon-HE 10 with
  deterministic stand-ins for INUBIT's XSLT functions (fixed GUIDs and time, 60 s deadline, no
  access to the server's environment or files outside the workspace), well-formedness and XSD
  validation; findings bounded by `resultLimits` with a full report under `.reports/`.
- Setting `workspace` (default `~/.inubit-mcp/<profile>/workspace`, created `rwx------`);
  `--check-config` shows `Workspace: <path> (ok | created | <problem>)`; two profiles may not
  share or nest their workspaces.
- Requirement for the workspace: `git` 2.32 or newer.

### Dependencies

- `net.sf.saxon:Saxon-HE:10.9` (MPL-2.0) for local stylesheet runs; listed in
  `THIRD-PARTY-NOTICES.md`.

## [0.1.1] - 2026-10-05

### Added

- `tools/check-identifiers.py`: checks the staged changes (`--staged`) or the whole working tree
  (`--all`) against the local identifier lists and reports findings as
  `file:line: <list> rule <n>: <masked match>`, never the full value.
- Git hooks in `.githooks/` that run this check; install them with
  `git config core.hooksPath .githooks`. `pre-commit` checks the staged changes; `pre-push` checks
  what the push publishes (`--push`: diffs, file names, messages and author/committer of the
  commits the push target does not have yet, annotated tags and the names of the pushed refs)
  and the working tree (`--all`).
- An optional local allowlist of exact values (generic words) that the check does not report.
- Setup guide: how to run the server from the Claude desktop app and other GUI clients on macOS,
  which do not read `~/.zshrc`, with a start script that loads the credentials from the Keychain.

### Changed

- The guard test `NoCustomerIdentifiersTest` also uses the regular expressions of the neutralize
  map and the synthetic map as forbidden patterns, not only the denylist.
- The identifier lists are also found in the default directory `~/.config/inubit-mcp/`
  (`%APPDATA%\inubit-mcp\` on Windows), so a local `mvn verify` runs the guard test; new variable
  `INUBIT_MCP_SYNTHETIC_MAP`. Without any list the test is still skipped, and the skip message
  names the lists it looked for.
- Findings of the guard test name the list and the rule number and show the match masked.
- Dependabot proposes Jackson 3 patch releases (security fixes); minor and major updates are still
  aligned by hand together with an MCP SDK update.

### Security

- Jackson 3 (`jackson-core`, `jackson-databind`, `jackson-dataformat-yaml`) 3.1.4 → 3.1.7, which
  fixes GHSA-7hhh-6rmp-j9qf, GHSA-p6pp-m3f8-5c89, GHSA-cxp5-3px4-pw24, GHSA-wv8q-qhhj-9h54,
  GHSA-gx83-3vf8-gh7j, GHSA-q4xh-88c3-wmh7, GHSA-wjgm-6hv5-3cvf, GHSA-vvgp-rfg2-7rr6 and
  GHSA-5gvw-p9qm-jgwh.

## [0.1.0] - 2026-10-05

First public release.

### Added

- Local MCP server over stdio for INUBIT 8.1, packaged as one executable JAR (Java 21).
- Read-only tools: `list_nodes`, `get_health`, `find_processes`, `query_logs`, `list_inventory`
  and `get_inventory_item` (health and readiness, failed, waiting or hanging process instances,
  log queries, diagram and module inventory with version histories and module usage).
- Write tools `restart_process` and `kill_process` for exactly one process instance on one node,
  off by default, with a production lock, server-side two-step confirmation bound to the instance
  state, and an append-only audit log per profile.
- Profiles: one YAML file per customer or project (`--profile <name>`), configurable terminology
  for the two levels (groups and nodes), per-profile credential prefixes, audit directories and
  temporary data; several profiles run side by side.
- Credentials only from environment variables, secret scrubbing of all output, a 60-second login
  back-off against account lockout, TLS with a dedicated trust store and certificate pinning.
- `--check-config` to validate a profile without starting the server, and `--version`.
- Version-specific REST and StartCLI adapters; an offline test suite with recorded fixtures.
- Migration guide for configuration files of the earlier `stages`/`servers` format.

[Unreleased]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.12.0...HEAD
[0.12.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.11.2...v0.12.0
[0.11.2]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.11.1...v0.11.2
[0.11.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.11.0...v0.11.1
[0.11.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.10.2...v0.11.0
[0.10.2]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.10.1...v0.10.2
[0.10.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.10.0...v0.10.1
[0.10.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.9.1...v0.10.0
[0.9.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.9.0...v0.9.1
[0.9.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.8.1...v0.9.0
[0.8.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.8.0...v0.8.1
[0.8.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.7.1...v0.8.0
[0.7.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.7.0...v0.7.1
[0.7.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.6.4...v0.7.0
[0.6.4]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.6.3...v0.6.4
[0.6.3]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.6.2...v0.6.3
[0.6.2]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.6.1...v0.6.2
[0.6.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.6.0...v0.6.1
[0.6.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.5.3...v0.6.0
[0.5.3]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.5.2...v0.5.3
[0.5.2]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.5.1...v0.5.2
[0.5.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.5.0...v0.5.1
[0.5.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.4.3...v0.5.0
[0.4.3]: https://github.com/D4lD4r/inubit-mcp-server/compare/983fa42dc6ebcdd8fe32e6a2b5b5aefeef1296fc...v0.4.3
[0.4.2]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.4.1...983fa42dc6ebcdd8fe32e6a2b5b5aefeef1296fc
[0.4.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.4.0...v0.4.1
[0.4.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.1.1...v0.2.0
[0.1.1]: https://github.com/D4lD4r/inubit-mcp-server/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/D4lD4r/inubit-mcp-server/releases/tag/v0.1.0
