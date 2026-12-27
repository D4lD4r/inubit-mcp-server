# INUBIT Remote Interfaces — Research Notes (8.1, with 9.0 differences)

Source: official Virtimo documentation, retrieved 2026-10-01. Baseline in use: INUBIT 8.1.17 (verified 2026-10-01 against a non-production installation)
(latest documented 8.1 patch: 8.1.18; latest 9.x: 9.0.8). Everything below is as documented;
items marked **UNVERIFIED** must be confirmed against a real system before relying on them.

URL note: `https://docs.virtimo.net/en/inubit/<ver>/...` redirects to
`https://docs.virtimo.net/en/inubit-docs/<ver>/...`.

## 1. REST API (8.1)

### 1.1 General

- Base URL: `https://<server>:<port>/ibis/rest/<resource>` — one API, no separate admin API.
- Resource groups: Data Models, EDI Rules, Library, Monitoring, Process Documentation, Reports,
  Repository, Server, System Connectors (IS Connector), Tasks, Users & Roles, Webapps.
- Authentication: HTTP Basic per request; no login/session endpoint.
  - `?userType=processEngineUser` forces validation against INUBIT user management.
  - External frontend users (needed for Tasks, Webapps, Models, Reports): Basic or
    `X-AUTH-TOKEN: Bearer <token>` (token only with BPC/Keycloak as Process User Server);
    `?userType=processUser`.
  - Unauthenticated: `/healthcheck`, `/ready`.
  - Many write/delete endpoints require role `System Administrator`.
- Response format: per endpoint XML **or** JSON — no uniform format.
- Errors: 401 returns a Tomcat HTML page; 500 server error; 503 for all endpoints in maintenance
  mode; log endpoint returns 404 with details on invalid parameters (since 8.1.6).
- **No OpenAPI/Swagger in 8.1** (arrives in 9.0.2).

### 1.2 Endpoints (relative to `/ibis/rest`)

**Server / Monitoring / Library / Repository / Users**

| Method | Path | Auth | Parameters | Response |
|---|---|---|---|---|
| GET | `/healthcheck` | none | – | JSON `{status OK/ERROR, maintenancemode 0/1, timestamp}` |
| GET | `/ready` | none | – | JSON `{status READY/NOT READY, message}`; 200 / 503 |
| POST | `/ready/{on\|off}` | SysAdmin | – | JSON; on 8.1.17 `on` answers 200 `{"status":"READY","message":"Ready to serve."}`, a successful `off` answers **503** with the message `No Service.` (also without maintenance mode); `GET /ready` then stays NOT READY, also after `maintenance off`, until `POST /ready/on` (recorded in feature 022; sent by `operate_server` `setReadiness`) |
| GET | `/metrics` | auth + "inubit Metrics" license | `format=json\|xml\|prometheus` | memory, threads, blocking queue, maintenance, per-user/group status counts; Prometheus names `is_*` |
| GET | `/log/{logName}` | auth | `logName`: systemLog, queueLog, processLog, keyManagerLog, connectionLog, schedulerLog, webserviceManager, auditLog. Query: `startIndex`, `noOfItems`, `sorting` (`field:ASC\|DESC`,…), `filtering` (`field:value`; dates `lastDay\|last7Days\|last30Days`), `lang`, `format=json\|xml` | JSON/XML |
| POST | `/log/{logName}` | auth | XML `<logRequest>` with filtering (EQUAL, LIKE, LESSER, GREATER, BETWEEN) and sorting | JSON `{<logName>:{total,success,count,row[]}}` / XML |
| GET | `/system/info` | auth | `user` (cluster only) | XML `SystemInformationList` (version, memory, JDK, OS, tracing, …) |
| GET | `/license` | SysAdmin | – | XML |
| PUT | `/license` | SysAdmin | multipart `licenseFile` | JSON |
| GET | `/configurations` | auth | – | large JSON (doc example root key misspelled `SeverConfiguration`) |
| PUT/POST | `/configurations` | SysAdmin | JSON `{"ServerConfiguration":{…}}` | JSON |
| PUT | `/keys` | SysAdmin | multipart keystore + module/alias data | JSON |
| PUT | `/libraries` | SysAdmin | multipart `libraryFile`, `libraryType=Driver\|Plugin`, `libraryFileName` | JSON |
| DELETE | `/libraries/{name}?libraryType=` | SysAdmin | – | JSON |
| PUT/POST | `/edirules` | SysAdmin | multipart `ruleFile`, `ruleFileName` | JSON |
| DELETE | `/repository?repositoryFilePath=` | SysAdmin | – | JSON |
| GET | `/user/users?type=processEngineUser\|processUser` | auth | – | XML `UserList` |
| DELETE | `/user/users/{username}` | SysAdmin | `userReferences`, `userRepoReferences` | JSON |

**Data Models** (read supports Process Maps, BPDs, Business Object, Organization, System
diagrams, Technical Workflows)

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/model/models` | auth | optional `businessUser`, `user`, `views`, `deep`, `version`, `tag`; XML `ModelList` |
| GET | `/model/modelByName/{diagramName}` | auth | XML; encode spaces as `%20` |
| GET | `/model/nodeByModel/{modelName}/{nodeId}` | auth | XML (also for Accept JSON); read by `read_model_details` `module`; an unknown id is a `500` page saying the module could not be found (recorded on 8.1.17, feature 022). 9.0.10: XML only (indented, root `ns2:Node`, the same attributes, connections and properties), Accept JSON gets `406`; an unknown id is a `500` `ApiError` with the generic `Error while getting node by model`, which names no module, so `read_model_details` reads it as `UNEXPECTED_RESPONSE` with a hint (recorded in feature 022) |
| GET | `/model/nodeByName/{diagramName}/{moduleName}` | auth | XML; removed from 9.0 docs; absent on 8.1.17: `404` "Not Found" for an existing diagram and module, and on 9.0.10 a `404` `ApiError` `Resource Not Found` (recorded in feature 022) |
| GET | `/model/export/{diagramName}` | auth | ZIP stream (`.diagram.zip`); 9.0.10 sends it as `Content-Type: application/zip` with `Content-Encoding: gzip` (even with `Accept-Encoding: identity`), 8.1 plain without `Content-Type` |
| PUT | `/model/import` | auth | XML `<Protocol>`; **UNVERIFIED** how the ZIP is transmitted |
| DELETE | `/diagrams/{id}`, `/diagrams/{id}/version/{v}` | SysAdmin | version delete since 8.1.6 |
| DELETE | `/modules?moduleName=`, `/modules/{id}`, `/modules/{id}/version/{v}` | SysAdmin | |

**Process Documentation** (GET, external frontend credentials)

`/process/processes?diagramType=…`, `/process/processes/{type}`, `/process/processes/{type}/{group}`,
`/process/processes/{type}/{group}/{name}` (PNG), `/process/search?searchText=` (JSON),
`/process/metadata/{diagramName}` (XML `IBISWorkflow`). On 8.1.17 every workflow tried got a `500`
page `Workflow details not found for <workflow>`, probably because the server's metadata registry
was empty; on 9.0.10 a `500` `ApiError` `An unexpected error occurred for workflow: <workflow>`,
with the registry empty there too. The answer for a workflow with metadata is not recorded on
either version (feature 022, live check L-19).

**Reports**: `GET /report/reportdata[/{id}]` (JSON), `GET /report/reports[/{folder}/{sub}]` (XML),
`PUT /report` (SysAdmin, multipart).

**System Connectors**: `GET /isconnector?workflowName&moduleName&type=validateWorkflow`;
`POST /isconnector` executes a remote workflow, but the payload is XStream-serialized CXF
attachments (Java-specific). On 8.1.17 `GET /isconnector` refuses the REST login that every other
REST call accepts: `401`, `Authentication failed. Please check the username and password.`, no
`WWW-Authenticate` header. On 9.0.10 likewise `401`, an `ApiError` `Authentication failed: The
credentials entered are incorrect.` with `WWW-Authenticate: Basic realm="inubit REST interface"`.
Which authentication it expects is not known (feature 022, live check L-20).

**Tasks** (`/task/...`) and **Webapps** (`/webapp/...`): portal/human-task oriented — task lists,
filters, claim/submit, ad-hoc processes. Low priority for an operations-focused MCP server.

### 1.3 REST gaps in 8.1

No documented REST endpoints for: Queue Manager process control (restart/kill/list running
processes), workflow activation/publishing, switching maintenance mode, user creation, tag
management, generic Technical Workflow start (except IS Connector or user-defined REST Connector
listeners under `/ibis/rest/rc/...`). → covered by the CLI.

Since feature 022 every documented REST endpoint and StartCLI command is listed with its state on
INUBIT 8.1 and 9.0 (reachable through which tool, covered by another entry, planned, undocumented
or excluded with the reason) in the coverage page [interface-coverage.md](../interface-coverage.md).

## 2. CLI — StartCLI (8.1)

### 2.1 Invocation

- Scripts `startcli.sh` / `startcli.bat` in `<SUITE-INSTALL-DIR>/inubit/server/process_engine/bin`
  or `<SUITE-INSTALL-DIR>/inubit/client/bin/`. Part of the INUBIT installation; no standalone JAR
  documented. Bundled JDK: Temurin 17 (8.1), JDK 21 (9.0).
  → **The MCP server host needs a local INUBIT client installation for CLI features.**
- Requires role System Administrator or the right "CLI login access".
- Script mode: `startcli.sh [-u <user>] [-p <password>] --execCommand "<command> <opts> <args>" [URL]`
  — command in double quotes; exits after each call.
  - Default user `root`; default URL `https://<server>:<port>/ibis/servlet/IBISSoapServlet`.
  - Without `-p` the CLI prompts for the password interactively. No env-var or password-file
    option is documented. → `-p` exposes the password in the process list (conflicts with
    Constitution Principle II); **UNVERIFIED** whether the prompt can be fed via stdin.
- Direct option mode: `startcli [-u] [-p] -<option> [URL]` (e.g. `-ne`, `-sv`). The documented
  `-who` and `-nwho` are client options with two dashes on 8.1, `--who` and `--nwho`
  (`startcli.sh -h`; recorded in feature 022): neither a session command nor an `--execCommand`
  argument, each a client run of its own.
- Transport: the CLI talks to the SOAP servlet `/ibis/servlet/IBISSoapServlet`, not to REST.
- TLS: `--trustStoreFilePath`, `--keyStoreFilePath` + `--keyStoreFilePwd`,
  `--disableHostNameVerification` (8.1.1+). Hostname verification on by default.
- Other options: `-h`, `-v`, `-a`, `-c/--check` (server alive), `--debug`,
  `--encryptString <s>`, `--backupFile`, `--backupRepository`; full option list truncated in docs.
- Output: human-readable text; only `ps -csv` gives CSV. Some commands print fixed phrases
  (e.g. "Operation ID is: <uuid>").
- **Exit codes: not documented** → must be determined empirically.
- Cache mode: support-only, dangerous — must never be exposed.

### 2.2 Commands

| Area | Commands |
|---|---|
| Users & groups | `create -cu/-cug/-cur …`, `finger <login>`, `user [--setGroup …]`, `passwd`, `delete --deleteUser/--deleteUserGroup` |
| Objects & processes | `delete --deleteWorkflow/--deleteModule`, `rename …`, `processErrorStart <pid>` (restart process in Error), `kill <pid>`, `processdelete error` (8.1.17: `Process with status [error] has been deleted.`, no count; sent by `operate_server` `deleteErrorProcesses`), `tag --tagMove/--tagDelete/--tagSetActive/…` (8.1.17, feature 022: `--tagDelete` with one diagram group and `--tagUser` deletes the tag in every diagram group of the owner; `--tagRemove` works only with `--tagRepositoryPath`; `--tagSetActive` answered `TagNameWasNotFound` on a node without active tagging, so the active-tag pair is not verified) |
| Export/import/deploy | `export` (diagrams, metadata, repository, modules; `--exportTag`, `--includeHistory`; `--exportMetadata` exports the metadata registry, not workflow metadata, and `--exportMetadataNames` names registry entries, accepting names that do not exist; `--exportWorkflowGroupExclude` works only with `--exportWorkflowType` and an empty `--exportWorkflowGroup` (8.1.17: otherwise `2-NOK: Missing export option.`); recorded on 8.1.17 in feature 022; 9.0.10 recorded the same working forms (the group exclusion with `--exportWorkflowType` and the empty group, the metadata export), with the single-quoted `--exportMetadataNames 'a,b'`, which 8.1.17 recorded only unquoted), `import` (`--importWorkflow[Active]`, `--importModule`, `--returnProtocol`, …), `deploy` (staging: `--deployWorkflowArchive`, `--deploySystemName`, `--deployConfiguration`, merged properties/archive) |
| Runtime data | `process export|import|listBlocked|resume|deleteBlocked|validateExport`. Recorded on 8.1.17 (feature 022): `export` names cluster, node, file path and operation id, no count, and overwrites an existing archive without a notice; `listBlocked` prints one process id per line and refuses an id without blocked processes; `resume` and `deleteBlocked` name no number; `validateExport` reads the archive on the StartCLI computer and exits 0 although it reports validation errors; `--excludeModel` leaves workflow, tag, user and configuration data in the archive; `process --help` is no option. Sent by `transfer_runtime_data`: `export`, `listBlocked`, `resume`, `deleteBlocked`; `import` was not run and, like `validateExport`, is not sent |
| Libraries & plug-ins | `library --upload/--list/--delete/--deleteAll -t driver|plugin` (`library --list --type` read by `read_model_details` `libraries`; only the empty answer is recorded, on 8.1.17 and 9.0.10, live check L-21), `plugin --register/--deregister` |
| Configuration & ops | `threads`, `privilegedWorkflows`, `maintenance [on|off|-s|-eq]` (8.1.17: `-s` answers `on` or `off`, `on -eq false` and `off` answer `Updated Successfully`), `triggerMidnightTask` (8.1.17: no answer text), `dbconnectiontolerance`, `trace` (8.1.17: `on`/`off` answer no text, `-l <level>` answers `Successfully changed level to <LEVEL>`, `/system/info` reports the level as `TracingLevel`; `--help` is no option), `debug` (8.1.17: `on`/`off` without observable server effect, the trace switch of the interactive CLI mode; not sent); the maintenance, trace, midnight task and `processdelete` forms recorded in feature 022 and sent by `operate_server`, `getBlockingQueueSize`, `validateMigrationBackup` (interactive only), `fetchXSLT1.0` (not found on 8.1.17 and 9.0.10: `Command not found.`, also for `-h`; recorded in feature 022; both coverage rows `excluded` on 8.1 and 9.0, the XSLT 1.0 report is not offered) |
| Diagnosis & monitoring | `ps -a|-c|-csv|-e|-q|-w|-l n|-u|-f 'workflow=… AND tag=…'` (columns NODE, UID, PID, PRIO, STATE, DATE, WORKFLOW, MODULE, TAG; `-u <1..5>` adds one column `USER_DEFINED_<i>` cut to 15 characters, a single index only; covered by `find_processes` `userColumn` through the `queueLog` field `userDefined<i>`), direct options `-ne -nx -nw -nq -q -sv -pctmem -maintenanceState`, client options `--who` (read by `read_users`, view `logins`) and `--nwho` (the number of all connected systems; covered by `logins`), `uname`, `uptime`, `date`, `free`, `lls`, `msgsend/msglist/msgread/msgdel`, `license -td|-ts` |

Offline scripts (engine stopped, not StartCLI): `backup.sh`, `restore.sh`,
`start_process_engine.sh`, `stop_process_engine.sh`. The CLI has no start/stop command.

The state of each command and option on INUBIT 8.1 and 9.0 (which tool sends it, or why it is
not sent) is in the coverage page [interface-coverage.md](../interface-coverage.md) (feature 022).

## 3. Other interfaces

- SOAP servlet `/ibis/servlet/IBISSoapServlet`: used by Workbench/CLI in 8.1, not a documented
  public API; removed in 9.0.
- JMX: MBeans `IBIS/Server`, `IBIS/DataStore.Binary`; no full reference.
- REST Connector listeners `/ibis/rest/rc/...`: user-defined, per module.

## 4. Differences in 9.0 relevant to this project

- SOAP API removed (9.0.0), SOAP servlet removed (9.0.2). CLI URL is just
  `https://host:port`, given as the last parameter. (9.0 CLI pages still show the old URL —
  trust the breaking-changes page.)
- Workbench/CLI auth via OAuth (Keycloak); Basic auth deprecated fallback; CLI supports
  browserless OAuth; internal user/password still works.
- CLI help requires explicit `-h/--help`.
- REST: `Accept` header mandatory (default XML; JSON on many endpoints; JSON to XML-only endpoint
  → 406, use `*/*`). Errors as JSON `{statusCode, message, path, timestamp}`.
- REST URL strictness: `/./`, `/../`, `//` rejected (400); trailing-slash handling changed in
  9.0.2 / 9.0.7.
- `userType=processUser` removed on several endpoints; `/user/users` takes `userType`.
- New: `GET /process/tree`, `/process/processes/{type}/{group}/{name}/history`,
  `/process/tags/{tag}`, diagram image by version, JSON output on process endpoints.
- OpenAPI (9.0.2+, opt-in via `-Dfeature.enable.openapi.support=true`, anonymous):
  `/ibis/swagger-ui/index.html`, `/ibis/v3/api-docs`.

### 4.1 What feature 017 relies on (documentation-derived, not yet checked live)

INUBIT 9.0 support (feature 017, see `specs/017-inubit-9-support/research.md`) rests on the
documentation above and on reconstructed 9.0 fixtures, not on a live INUBIT 9.0 node. Each point
below is still to be checked against a real 9.0 system.

- **`Accept` per request (D-11).** The REST client sends the media range its parser expects
  instead of the former fixed `application/json, application/xml;q=0.9, */*;q=0.8`: JSON
  (`application/json, */*;q=0.1`) for `/healthcheck`, `/ready`, `/metrics?format=json` and the
  log POST; XML (`application/xml, */*;q=0.1`) for `/system/info`, `/model/models` and
  `/model/modelByName/{name}`; `*/*` for `/model/export/{name}`. The `*/*;q=0.1` fallback avoids
  a 406 from an endpoint that offers only the other format. The header is the same on 8.1, where
  each endpoint returns one format anyway.
- **JSON error bodies (D-12).** The mapping to error codes stays status-based. A JSON error body
  with a string `message` gives that message as the (scrubbed, length-capped) `excerpt` instead of
  the raw body; a 401 body is still ignored.
- **Servlet removal → base URL.** With the SOAP servlet removed in 9.0.2, StartCLI on a 9.x node
  is addressed at the base URL `https://host:port` (no `/ibis/servlet/IBISSoapServlet`), unless
  `cli.url` is set; an explicit `cli.url` with the servlet path on 9.x gives a warning.
- **JDK 21.** INUBIT 9.0 ships with Java 21 (8.1: Java 17); the 9.0 client runs on a JDK 21,
  configured per version with `defaults.cliClients`; `--check-config` warns about another JDK
  major version.
- **URL strictness (D-13).** No change needed: request paths never contain `//`, `/./` or `/../`.
- **StartCLI version output (D-15).** The range line ("Supported inubit Process Engine versions
  from … to …") is read case-insensitively.
- **Login (D-16).** Unchanged mechanics (password on stdin, Basic for REST); on 9.x the
  `AUTH_FAILED` next step says that the StartCLI user must exist in the internal user management,
  since users that log in only through OAuth cannot use StartCLI.

## 5. Open points to verify against a real 8.1.17 system

1. CLI exit codes per command (success, auth failure, unknown command, server unreachable).
2. Whether StartCLI accepts the password via stdin when `-p` is omitted.
3. Wire format of `PUT /model/import`.
4. Full StartCLI option list (`startcli.sh -h`).
5. Actual JSON/XML shapes of `/log/processLog`, `/metrics`, `/system/info` (for fixtures).
6. Whether `/metrics` is licensed on a given installation.

## 6. Sources

- REST overview: https://docs.virtimo.net/en/inubit-docs/8.1/rest-api/rest-api.html
- REST auth: https://docs.virtimo.net/en/inubit-docs/8.1/rest-api/rest-authentication.html
- REST endpoint pages: `https://docs.virtimo.net/en/inubit-docs/8.1/rest-api-<group>/<page>.html`
- CLI: https://docs.virtimo.net/en/inubit-docs/8.1/administration-guide/command-line-interface.html
  and subpages under `.../8.1/administration-guide/cli/`
- Backup/restore: https://docs.virtimo.net/en/inubit-docs/8.1/administration-guide/backup-and-restore.html
- 8.1 changelog / breaking changes: https://docs.virtimo.net/en/inubit-docs/8.1/changelog.html,
  https://docs.virtimo.net/en/inubit-docs/8.1/breaking-changes.html
- 9.0: https://docs.virtimo.net/en/inubit-docs/9.0/rest-api/rest-api.html,
  https://docs.virtimo.net/en/inubit-docs/9.0/administration-guide/command-line-interface.html,
  https://docs.virtimo.net/en/inubit-docs/9.0/breaking-changes.html,
  https://docs.virtimo.net/en/inubit-docs/9.0/changelog.html

## 7. INUBIT 7.4 (feature 025)

Source: the output of `startcli.sh -h` of a 7.4 client, kept byte for byte in
[evidence/startcli-7.4-help.txt](../../specs/025-inubit-74-support/evidence/startcli-7.4-help.txt)
and in the fixture `src/test/resources/fixtures/v7_4/cli/help.*` (exit code and stderr assumed). No vendor
documentation of 7.4 is available. Everything else about 7.4 is **UNVERIFIED**: no 7.4 output has
been recorded, and every other 7.4 behaviour is assumed to be the one of 6.1 (feature 012). On
that basis the server runs `get_health` and `find_processes` on pinned 7.4 nodes as **untested**
(unverified, with the warning in every result), with the 6.1 commands and parsers, against test
fixtures reconstructed from the 6.1 ones; every other tool refuses 7.4 nodes
([setup.md, INUBIT 7.4 nodes](../setup.md#inubit-74-nodes-v7_4)). The 6.1 health and process
reads are untested in the same way: their fixtures are reconstructed from the 6.1 vendor
documentation.

### 7.1 Facts of the help output

- Usage `CLI [OPTIONS] [Url]`; default URL `http://localhost:8000/ibis/servlet/IBISSoapServlet`,
  so a 7.4 node is addressed at the servlet path, as 8.1.
- Script mode `--execCommand "[Command] [option(s)] [arg(s)]"`, with `--execMode` (`CACHE` or
  default); an interactive mode after login (`<command> <options> <args>`).
- Client options: `-a`, `-c/--check`, `--debug`, `--encryptString`, `-h`, `-l <rows>`,
  `--licenseTimeout`, `--maintenance on|off`, `--maintenanceState`, `-n`, `-ne`, `-nq`, `-nw`,
  `-nx`, `--who`, `--nwho`, `-p/--password`, `--pctmem`, `-q`, `-r/--rvs` with `--rhost`,
  `--rlogin`, `--rmwname`, `--rpassword`, `--searchClass`, `-sv`, `-t/--timeout` (default 300 s),
  `-u/--user`, `-v/--version`, `-x`.
- **No TLS option**: no trust-store, key-store or host-name verification option (8.1:
  `--trustStoreFilePath`, `--disableHostNameVerification`). The recorder passes a trust store as
  the Java system properties `javax.net.ssl.trustStore` and `javax.net.ssl.trustStoreType`.
- Batch commands listed with their options: `tag`, `rename`, `delete`, `export`, `import`,
  `backup`, `deploy`, `restore`, `process` (`export`, `import`, `deleteBlocked`, `listBlocked`,
  `resume`, `validateExport`).

### 7.2 Unknown

Until recorded, the server assumes the 6.1 behaviour for each of these points.

- The interactive commands (e.g. `ps`, `uptime`, a health check) and their output formats.
- Exit codes and stderr of every command, also of `-h`.
- Whether the password prompt can be fed through stdin without `-p`.
- The node's exact version text and the client's version and range output (`-v`), the JDK the 7.4
  client ships with.
- The REST endpoints of 7.4, if any; the server sends a 7.4 node no REST request.

### 7.3 Recording plan (optional later verification)

No recording is made in feature 025 (owner decision, 2026-11-26). The recording kit stays for a
later mandate that may raise 7.4 (or 6.1) health and processes from unverified to supported. The
Windows recorder `tools/record-fixtures.ps1` has 13 `v74_*` cases and a session mode (one
`startcli.bat -u <user> <url>` run; the password line, the commands and `exit` on stdin; the
password never on the command line). The recordings are made by hand, with the owner's approval,
against a **non-production** 7.4.0.90 node with the 7.4 client and its JDK
([quickstart, Mandate B](../../specs/025-inubit-74-support/quickstart.md)):

1. Set `RECORD_ALLOWED_GROUPS` and `RECORD_ALLOWED_HOSTS` for the run.
2. The research cases: `v74_help`, `v74_version`, `v74_exec_help`, `v74_exec_ps_help`,
   `v74_direct_health`.
3. If the 7.4 commands differ from the recorder's case table, adjust the 7.4 cases there.
4. The session and failure cases: `v74_health_session`, `v74_ps_all`, `v74_ps_error`,
   `v74_ps_waiting`, `v74_ps_queued`, `v74_ps_limit5`, `v74_login_failed`, `v74_failure`.
5. Run `NoCustomerIdentifiersTest`, review and commit the recordings.
6. Live check with a `V7_4` node and an `AUTO` node.

A 7.4 capability is declared supported only after its parser has passed against these recordings
and a live check against a non-production 7.4 node.
