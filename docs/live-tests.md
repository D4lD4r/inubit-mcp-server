# Live tests

The default build (`mvn verify`) is fully offline: the REST and CLI adapters are tested against
recorded fixtures and WireMock, and no INUBIT server is contacted. Tests tagged `@Tag("live")`
are excluded from it (`surefire.excludedGroups=live`).

Live tests are **opt-in** and **never run against production** (Constitution III). All of them are
read-only except the development live test of feature 004 (see
[Development live test](#development-live-test-feature-004)), which writes to dedicated test
workflows of a personal diagram group on a development node only, and with its repository case
(see [Repository files](#repository-files-feature-008)) to one probe file in a personal test
repository folder of that node, the deployment live test of
feature 005 (see [Deployment live test](#deployment-live-test-feature-005)), which deploys one
test diagram group into an approved, non-production test target group, and the write part of the
node tools live test of feature 024 (see
[Unsupported node tools](#unsupported-node-tools-feature-024)), which raises one INUBIT logger on
a test node for one minute, only with the owner's approval of that run.

## Run

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 mvn verify -Plive
```

- The profile `live` runs **only** the `@Tag("live")` tests.
- `INUBIT_LIVE_NODE` names one configured node (`<group>/<node>`, e.g. `test/node1`). Without it
  the live tests are skipped. Run them once per node you want to check (e.g. `test/node1`,
  `test/node2`).
- `INUBIT_LIVE_SERVER`, the variable of feature 001, is **refused**: a live test fails with
  "INUBIT_LIVE_SERVER is no longer supported; use INUBIT_LIVE_NODE=<group>/<node> instead, and
  select the profile with INUBIT_MCP_PROFILE=<profile>". Unset it in your shell.
- A single test: add `-Dtest=HealthLiveTest` (or `DiagnosisLiveTest`, `InventoryLiveTest`,
  `ArtifactExportLiveTest`, `QueueEntryLiveTest`).
- `INUBIT_LIVE_DIAGRAM_GROUP` (optional) names a diagram group of the node's `inventory.owner`
  for `ArtifactExportLiveTest`; without it that test is skipped. Choose a small group.
- `INUBIT_LIVE_GROUP` (optional, `InventoryLiveTest` only) names the diagram group whose version
  history is exported; without it the group of the first technical diagram is used.
- `InventoryLiveTest` and `ArtifactExportLiveTest` need the StartCLI settings (`cliHome`,
  `cliJavaHome`, setup.md section 3) and an `inventory.owner` for the node; each runs two
  StartCLI exports (`InventoryLiveTest` about 30–60 s); `HealthLiveTest` and `DiagnosisLiveTest`
  need REST only.
- The configuration is the real one, found like the server finds it without `--config` or
  `--profile` ([setup.md](setup.md), section 3): `INUBIT_MCP_CONFIG` (a path), then
  `INUBIT_MCP_PROFILE` (a profile name for `~/.config/inubit-mcp/<name>.yaml`, which must declare
  that `profile.name`), then `~/.config/inubit-mcp/config.yaml`. So `INUBIT_MCP_PROFILE` selects
  the customer. The file must validate without errors, exactly as with
  `java -jar … --profile <name> --check-config` (including the comparison with the other profile
  files in the default configuration directory).
- Credentials are read exactly as the server reads them (feature 011): from the credential store
  of this system (the profile's entries, setup.md section 4) or from AWS Parameter Store for
  nodes with that source (log in to AWS first). They are never passed on the command line or as
  environment variables. On macOS the first read may show a Keychain access dialog.
- The server state a live test writes stays out of `~/.inubit-mcp` (feature 023): every
  `LiveTarget` keeps it in one temporary **live state directory**, printed at the start of the run
  as `[live] state directory: <path>` and deleted at JVM exit. It holds `home/` (the backups, the
  deployment ledger and lock files and the packages below `home/.inubit-mcp/<profile>/`),
  `audit/` (the audit records), `workspace/` (unless the test uses its own temporary workspace)
  and `knowledge/`. Configuration and credentials are still read from the real home.
- The selection logic itself (old variable refused, node parsed, location order, production
  refusal) is covered offline by `live/LiveTargetTest`, which runs in the default build.

## Production refusal

If the group of `INUBIT_LIVE_NODE` is configured with `production: true`, the test **fails
before any request is sent**:

```text
Refusing to run live tests against prod/node1: its group is production: true (Constitution III)
```

Only non-production groups (e.g. development or test stages) may be used.

## Tests

| Test | What it checks | Calls |
|---|---|---|
| `live/DiagnosisLiveTest` (T078) | `find_processes(states=[ERROR], since=PT24H, limit=20)` and `query_logs(logType=systemLog, limit=5)` for `INUBIT_LIVE_NODE` with the production wiring: no error, `total` ≥ page size, processIds are digits, state `ERROR`, `since` within 24 h, both pages newest first | `POST /ibis/rest/log/queueLog?format=json`, `POST /ibis/rest/log/systemLog?format=json` (read-only queries) |
| `live/InventoryLiveTest` (T098) | `list_inventory(kind=DIAGRAM, type=technical)`, the number of diagrams in group `GRP-41`, the technical diagrams of one group (`INUBIT_LIVE_GROUP`, else the group of the first technical diagram), `list_inventory(kind=MODULE)` twice (the second from the cache: same `collectedAt` and `total`), `get_inventory_item` of the first diagram of that group: versions newest first, `active` present, no `activeVersion`, nothing `unavailable`; and (T126) `list_inventory(kind=MODULE, type=XSLT Converter)`: `usageComplete`, at least one module with `workflowCount` ≥ 1, whose `get_inventory_item` has versions and nothing `unavailable` | `GET /ibis/rest/model/models`, `/model/modelByName/…` (also for every technical workflow: the module usage index), `/model/export/…` (read-only); StartCLI `export --exportModule '' …` and `export … --includeHistory` of one or two diagram groups into a private temporary directory that is deleted afterwards (read-only exports) |
| `live/ArtifactExportLiveTest` (feature 003, T038) | runs only with `INUBIT_LIVE_DIAGRAM_GROUP` (one diagram group of the node's `inventory.owner`): `export_artifacts` of that group twice into a **temporary** workspace (never the configured one) — the second export is `unchanged`; no `AES-` value and no `type="Password"` value other than a `${secret:…}` placeholder in the workspace; `check_artifacts` on the exported workflows reports no ERROR | StartCLI `export --exportWorkflowType 'technical' --exportWorkflowGroup '<group>'` twice into a private temporary directory that is deleted afterwards (read-only exports); the module list only if a module is missing in the workspace |
| `live/HealthLiveTest` (T063) | `get_health` for `INUBIT_LIVE_NODE` through the real MCP server with the production wiring (`Wiring`, via the test helper `TestWiring`): `reachable`, `ready`, `version` starting with `8.1`, answer within 5 s (SC-002) | `GET /healthcheck`, `/ready`, `/system/info`, `/metrics?format=json` (read-only) |
| `live/QueueEntryLiveTest` (feature 020, T033) | runs only with `INUBIT_LIVE_QUEUE_ENTRY` (an existing ERROR entry) on a node whose group sets `unsupported.queueEntryRead: true`: `read_queue_entry` through the real MCP server with the production wiring; the entry's queue row has the same state, `startTime`, `fileSize` and `fileName` before and after (SC-004); data and variables are available; neither the captured log nor the result contains an original masked value or a known secret, and the log contains none of the returned values (SC-003). See [Queue entry read](#queue-entry-read-feature-020) | `POST /ibis/rest/log/queueLog?format=json` before and after (read-only queries); the version detection (`/system/info`); one run of the queue-entry helper, which logs in with the INUBIT client of the node's version (8.1: SOAP servlet, 9.0: REST) and downloads the entry's data and variables into a private temporary directory that is deleted afterwards (read-only); with `INUBIT_LIVE_RECORD_DIR` a second helper run for a fictitious file name |
| `live/ServerLogLiveTest` (feature 021, T054) | runs only with `INUBIT_LIVE_LOG_FOLDER` (a private folder outside every repository): `download_server_log` with `log: trace` and, if the node's group sets `unsupported.serverLogRead: true`, with `log: webservice`, through the real MCP server with the production wiring; each result matches the output schema and its file lies in the folder with the reported size and `rw-------`; a trace download through a copy of the configuration with a closed loopback port fails and leaves no file in the folder; the captured log contains no excerpt line. See [Server log download](#server-log-download-feature-021) | the version detection (`/system/info`); StartCLI `trace --download '<private dir>/trace.log'` (downloads the trace log without switching the trace state); with the opt-in one run of the INUBIT client helper that downloads `webservice.log`; both into a private temporary directory that is deleted after the file was placed in the folder (read-only); the forced failure contacts only `127.0.0.1` |
| `live/NodeToolsLiveTest` (feature 024, T067) | on a node whose group sets `unsupported.nodeStatusRead` and `unsupported.nodeConfigRead`: `list_cluster_nodes` through the real MCP server with the production wiring within 10 s (SC-001), naming the answering node among the listed ones, then with `nodeName` the details of that node; `get_node_config` with all 20 allowed names in list order; each result matches its output schema, and no detail or value contains a known secret. Only with `INUBIT_LIVE_IO_PROCESS` (and `unsupported.ioLogRead`): `read_io_log` lists that run and reads its first message, masked. Only with `INUBIT_LIVE_LOG_LEVEL=approved` (write access and `unsupported.logLevelWrite`): `set_temporary_log_level` for one logger at `INFO` for 1 minute, `get_health` shows the lease, the automatic reset within 2 minutes, the lease `RESET`, the audit records of the set and of the reset. See [Unsupported node tools](#unsupported-node-tools-feature-024) | the version detection (`/system/info`); runs of the INUBIT client helper that read the cluster's node list, the node details, the configuration values and the input/output logging (read-only); with the approval StartCLI `trace --nodelevel INFO --package 'com.inubit.ibis.cli'` and, at expiry, `trace --reset`, each after a helper lookup of the answering node |
| `live/OperateServerReadsLiveTest` (feature 022, T054 read set) | runs only with `INUBIT_LIVE_T054_READS=approved` and `INUBIT_LIVE_RECORD_DIR`, on an INUBIT 8.1 node: the nine owner-approved reads R1–R9 of the live checks L-2 and L-3, each once, in order, their raw output recorded owner-only. See [Read set of L-2 and L-3](#read-set-of-l-2-and-l-3-t054) | the version read (`/system/info`) before R1; StartCLI `maintenance -s`, `maintenance`, `trace`, `trace --help`, `debug`, `debug --help`; `GET /ready`, `/system/info`, `/configurations` (read-only: nothing is switched) |
| `live/OperateServerWritesLiveTest` (feature 022, T054 write set) | runs only with `INUBIT_LIVE_T054_WRITES` set to the full step list (or to W5–W10 alone, or to W11, W12 or W11,W12) and `INUBIT_LIVE_RECORD_DIR`, on an INUBIT 8.1 node whose profile enables writes, after the owner approved each command: the writes W1–W10 of the live checks L-2 and L-3, each once, in order, with the state read after each; stops at the first error or deviation and restores the baseline. The owner-gated W11 and W12 run alone, without restore; W12 also needs `INUBIT_LIVE_T054_ERROR_IDS` and deletes nothing if the ERROR set changed. See [Write set of L-2 and L-3](#write-set-of-l-2-and-l-3-t054) | the version read (`/system/info`); StartCLI `maintenance on -eq false`, `maintenance off`, `trace on`, `trace off`, `trace -l debug`, `trace -l info`, `debug on`, `debug off`; `POST /ready/off`, `POST /ready/on`; the state reads `maintenance -s`, `debug`, `GET /ready`, `GET /system/info`. **Changes the node** and brings it back to the baseline. W11: StartCLI `triggerMidnightTask` and `GET /configurations`; W12: StartCLI `processdelete error` (**deletes every process in state ERROR**, no undo) and the `find_processes` query `POST /ibis/rest/log/queueLog` |
| `live/OperateServerDebugSessionLiveTest` (feature 022, T054 debug clarification) | runs only with `INUBIT_LIVE_T054_DEBUG_SESSION=approved` and `INUBIT_LIVE_RECORD_DIR`, on an INUBIT 8.1 node: one interactive StartCLI session with `debug`, `debug on`, `debug`, `debug off`, `debug`, `exit`, then one `debug` read in a new process, to tell whether `debug on|off` switches the session or the server; transcripts recorded owner-only. See [Debug session of L-3](#debug-session-of-l-3-t054) | the version read (`/system/info`); one StartCLI session `debug`, `debug on`, `debug`, `debug off`, `debug`, `exit`; StartCLI `debug`. Switches debug on and off within the session |

Each test prints one summary line without secrets or business data to stderr, e.g.
`[live] test/node1: version 8.1.17, status OK, maintenanceMode false, load 51.7% memory, unavailable [], 699 ms`
and `[live] test/node1: find_processes(ERROR, PT24H) total 244, page 20, 311 ms; query_logs(systemLog, 5) total 42380, page 5, 158 ms`.
`InventoryLiveTest` prints only counts and timings, never workflow, module or group names (except
the fixed group `GRP-41`).
Configuration loading, the target selection and the production refusal are shared
(`live/LiveTarget`).

## Development live test (feature 004)

`live/DevelopmentLiveTest` exercises the development tools against a real **development** node.
It **writes to INUBIT**, so it runs only when started explicitly — starting it is the approval of
exactly this scenario — and only on a dedicated, disposable test diagram group with a dedicated
test workflow (never production). The owner may be a user or a user group (research D-26: every
import uses `--importUser`); a user group's diagram groups are shared, so nothing is chosen by
default:

```bash
INUBIT_MCP_CONFIG=/path/to/acme-live-copy.yaml INUBIT_LIVE_DEV_NODE=dev/node1 \
  INUBIT_LIVE_DEV_OWNER=OWNERS INUBIT_LIVE_DEV_DIAGRAM_GROUP=GRP-01 \
  INUBIT_LIVE_DEV_WORKFLOW=Workflow-0001 \
  mvn verify -Plive -Dtest=DevelopmentLiveTest
```

- Without `INUBIT_LIVE_DEV_NODE`, `INUBIT_LIVE_DEV_OWNER`, `INUBIT_LIVE_DEV_DIAGRAM_GROUP` **and**
  `INUBIT_LIVE_DEV_WORKFLOW` the test is skipped: the diagram group and the workflow to change are
  always named explicitly (there is no "first workflow of the group" default any more). The tag
  step always covers the whole diagram group (INUBIT tags per group).
- It **fails before anything is written** unless the node is a development node
  (`development.enabled: true`; the selection is covered offline by `LiveTargetTest`). A
  production group is refused as for every live test.
- Use a temporary copy of the profile if it needs `development.enabled: true`; never edit the
  real file under `~/.config/inubit-mcp/` for a test run. Keep the copy outside that directory and
  point the run at it with `INUBIT_MCP_CONFIG` as above (it comes before `INUBIT_MCP_PROFILE`); the
  copy keeps the `profile.name`, so the validation only warns that it shares the name with the real
  file. The test works in a **temporary workspace**; the audit records and the backups go to the
  live state directory (see [Run](#run)) and are deleted with it at JVM exit.
- Scenario (research D-23): `export_artifacts` of the group → one layout value (`xPos`) of the
  named workflow +10 → `import_artifacts` (preview confirmed with its code) → the workspace shows
  the verified change → `restore_backup` of that import → the original value is back →
  `set_active` to the other state and back → `tag_artifacts` of the whole diagram group with the
  fixed tag `LIVE-TEST`. The tag is **never removed** (StartCLI removes a tag only for the whole
  owner, research D-26): it stays as a harmless label on the group's current versions, and the
  next run reuses the name, which moves it to the then current versions.
- Each write creates new versions of the test workflow in INUBIT, and every export appends to
  its check-in comment (INUBIT behaviour). Only counts and timings are printed, e.g.
  `[live] dev/node1: import, restore, set_active x2 and tag of one test diagram group: 1 workflow(s), 4 module(s) carry LIVE-TEST, 212 s`.

### Repository files (feature 008)

The repository case of `live/DevelopmentLiveTest`
(`importAndRestoreAProbeFileInThePersonalTestRepositoryFolder`) exercises repository files against
the same development node. It **writes to INUBIT**, so the same rules apply: it runs only when
started explicitly — starting it is the approval of exactly this scenario in exactly the named
folder — and never on production:

```bash
INUBIT_MCP_CONFIG=/path/to/acme-live-copy.yaml INUBIT_LIVE_DEV_NODE=dev/node1 \
  INUBIT_LIVE_DEV_OWNER=jdoe INUBIT_LIVE_DEV_REPOSITORY_FOLDER=live-test \
  mvn verify -Plive -Dtest='DevelopmentLiveTest#importAndRestoreAProbeFileInThePersonalTestRepositoryFolder'
```

Prerequisites:

- A **temporary copy** of the profile in which the development node has
  `development.repository: WRITE` (setup.md, `development.repository`); never edit the real file
  under `~/.config/inubit-mcp/` for a test run. Point the run at the copy with `INUBIT_MCP_CONFIG`
  as above (outside that directory; see the feature-004 section). Without `WRITE` on the node the
  test **fails before anything is written**.
- Your **personal test repository folder** on that node, below `/Root/<owner>/`, which already
  exists. `INUBIT_LIVE_DEV_REPOSITORY_FOLDER` names it relative to the owner's repository root
  (`live-test` stands for `/Root/jdoe/live-test`). Never name a shared folder or the owner's root.
- Without `INUBIT_LIVE_DEV_NODE`, `INUBIT_LIVE_DEV_OWNER` **and**
  `INUBIT_LIVE_DEV_REPOSITORY_FOLDER` the case is skipped; no folder is chosen by default. The
  diagram-group case of the same class needs its own variables, so either case runs alone.

The test writes only one file, `inubit-mcp-live-probe.xsd` in that folder: a small synthetic
schema with the run's time stamp. Scenario (quickstart.md of feature 008, "Live"), in a
**temporary workspace**:

1. `export_artifacts(repositoryPaths: [<folder>])`: the folder's files below
   `repository/Root/<owner>/<folder>/` of the workspace.
2. The probe is changed in the workspace (created on the first run) and imported alone with
   `import_artifacts(repositoryPaths: [<folder>/inubit-mcp-live-probe.xsd])`: the preview lists it
   under `modify` (`create` on the first run), names the `repositoryDiff` report and carries a
   server code; the call with the code is `EXECUTED` with a `backupRef`.
3. The same node with `development.repository: READ_ONLY` (an in-memory copy of the
   configuration and a new server, as after editing the copy and restarting) refuses another
   change of the probe with `REPOSITORY_WRITE_DENIED`; nothing is sent.
4. Back on `WRITE`, `restore_backup` with the `backupRef` of step 2 re-imports the previous
   content, confirmed with its server code and verified. On the first run the probe was created:
   the restore cannot delete it and lists it in `createdNotRemoved`.
5. A second export of the folder shows every other file of the folder byte for byte as in step 1
   and the probe with its previous content (or, after the first run, with the content of step 2).

What stays: the probe file in your test folder (never deleted; every run creates new versions of
it in INUBIT). The backups of the import and the restore and the audit records of
`import_artifacts` and `restore_backup` (the refused call as `REFUSED`) go to the live state
directory (see [Run](#run)) and are deleted with it at JVM exit. Only counts and timings are
printed, e.g.
`[live] dev/node1: repository probe modified, refused read-only, restored; 3 file(s) in the test folder, 95 s`.

## Deployment live test (feature 005)

`live/DeploymentLiveTest` exercises `deploy_release` against a real chained **test target group**.
It **writes to INUBIT** on every node of that group, so it runs only when started explicitly —
starting it is the approval of exactly this scenario on exactly the named group, diagram group,
tag and owner — and the user must have approved that target group beforehand:

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_DEPLOY_TARGET=int INUBIT_LIVE_DEPLOY_DIAGRAM_GROUP=GRP-01 \
  INUBIT_LIVE_DEPLOY_TAG=LIVE-DEPLOY INUBIT_LIVE_DEPLOY_OWNER=OWNERS \
  mvn verify -Plive -Dtest=DeploymentLiveTest
```

- `INUBIT_LIVE_DEPLOY_TARGET` is the id of ONE group with a `deploy` record in mode `EXECUTE`;
  without it (or without `INUBIT_LIVE_DEPLOY_DIAGRAM_GROUP`, `INUBIT_LIVE_DEPLOY_TAG` and
  `INUBIT_LIVE_DEPLOY_OWNER`) the test is skipped. A node id, a group without `deploy`, a
  **package-only** group and any **production** group are refused before anything is contacted
  (covered offline by `LiveTargetTest`).
- The release is the diagram group `INUBIT_LIVE_DEPLOY_DIAGRAM_GROUP` with the tag
  `INUBIT_LIVE_DEPLOY_TAG` on the source group (`deploy.from`). If the source group has exactly one
  node and it is a development node, the test tags the group there itself (`tag_artifacts`);
  otherwise tag it on every source node before. The preview must show exactly that diagram group
  — use a tag that no other diagram group of the owner carries.
- Scenario: (tag) → preview (executable) → execute with the code (every node `DEPLOYED` or
  `UNCHANGED`) → a second preview and execution find every node `UNCHANGED` (only the tag) →
  `restore_backup` of the first written node with its deployment backup → on every target node
  no diagram outside the test group appeared or disappeared, and no module that was not deployed
  changed (`list_inventory`). The restored node keeps the state before the deployment; deploy
  again to bring it to the release.
- The test works in a **temporary workspace**; the audit records, backups and the ledger go to the
  live state directory (see [Run](#run)) and are deleted with it at JVM exit. Only counts and
  timings are printed, e.g.
  `[live] int: deploy, redeploy (unchanged) and restore of one test diagram group on 2 node(s): 5 artifact(s) imported, 340 s`.

### What stays after the deployment live test

- **On the target nodes**: the new versions the deployment and the restore created, and every
  artifact the deployment **created** (new workflows, modules, repository files) — nothing is
  ever deleted, and `restore_backup` keeps created artifacts (it lists them). The restored node
  holds the state before the deployment, the other nodes the release.
- **The tag** on the source (if the test tagged it) and on every target node's deployed diagram
  group — never removed (StartCLI removes tags only owner-wide); the next run with the same tag
  moves it.
- **Nothing under `~/.inubit-mcp`**: the `DEPLOYMENT` backups of every written node and of the
  restore, the ledger and lock file of the target group (`deployments/<group>.ledger.json`,
  `deployments/<group>.lock`) and the audit records of every call (`deploy_release` with group and
  node records, `tag_artifacts`, `restore_backup`) go to the live state directory (see
  [Run](#run)) and are deleted with it at JVM exit.
- The temporary workspace is removed; the reports below it go with it.

## Queue entry read (feature 020)

`live/QueueEntryLiveTest` reads one existing ERROR entry of the Queue Manager with
`read_queue_entry` and checks that reading leaves it untouched (SC-004). It is **read-only**; run
it once per INUBIT version (8.1 and 9.0 test servers):

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 INUBIT_LIVE_QUEUE_ENTRY=1234 \
  mvn verify -Plive -Dtest=QueueEntryLiveTest
```

- `INUBIT_LIVE_QUEUE_ENTRY=<processId>[/<fileName>]` names the entry: the decimal `processId`
  (from `find_processes` or `query_logs` with `logType: queueLog`) and, if the process has several
  ERROR entries, its `fileName` after a `/` (as `read_queue_entry` accepts it: 1 to 255
  characters, no `/`, `\` or control characters). Without it the test is skipped; a malformed
  value fails naming the variable, never echoing the file name.
- The group of `INUBIT_LIVE_NODE` must set `unsupported.queueEntryRead: true`
  ([setup.md](setup.md)); otherwise the test fails before anything is contacted. Production groups
  are refused as for every live test. The node needs the StartCLI client settings (`cliHome`,
  `cliJavaHome` or `defaults.cliClients`, setup.md section 3) and its credentials.
- The test reads the process's queue rows (REST), calls `read_queue_entry` through the wired
  server, and reads the rows again: the row with the returned `fileName` keeps its state,
  `startTime` and `fileSize`; a row that is gone fails as "left the Queue Manager or was renamed".
  The result must have data and variables. The server log (logger `de.dadecker.inubit` at
  `DEBUG`) is captured during the test, and three leak checks run on it (SC-003); failure
  messages name fields and counts, never values:
  - **Returned values**: the log contains none of the stripped lines of the data text with at
    least 10 characters, nor of the unmasked, non-system variable values: those with at least 10
    characters anywhere, those with 4 to 9 characters as a whole token (not next to a letter,
    digit or underscore). Shorter lines such as closing tags or numbers also occur in unrelated
    log text and are not checked. Neither is a value that occurs within the entry's `processId` or
    `fileName` (for example a variable holding the process id): the INFO log names both by
    design (FR-018).
  - **Masked values**: the test keeps the raw `.wfsp` the helper wrote (also without
    `INUBIT_LIVE_RECORD_DIR`) and parses it. For every variable the result reports as
    `masked: true` (the result lists the variables in file order), the original value, stripped,
    must occur neither in the log nor in any text of the result, whatever its length: from 4
    characters anywhere, shorter ones as a whole token (a plain search for one to three characters
    would hit unrelated words). Only a blank value is skipped. If the result has masked variables
    but the helper wrote no parseable `.wfsp` with as many variables as the result reports, the
    test fails.
  - **Known secrets**: no log line and no text of the result contains a secret registered in the
    live scrubber (the node password, the trust-store password and their encoded forms), whatever
    its length.
- It runs on 8.1 and 9.0 nodes alike: the production declaration supports `read_queue_entry` on
  both since the 9.0 recording (tasks.md T038).
- A read that started no queue-entry helper fails (nothing to check the masked values against,
  nothing to record).
- It prints one line, e.g.
  `[live] read_queue_entry test/node1 process 1234: data 2048 bytes (text), 12 variables, entry unchanged`.

### Recording the helper output (`INUBIT_LIVE_RECORD_DIR`)

To produce the fixture recording of research D-18 (quickstart "Live check" step 5), add
`INUBIT_LIVE_RECORD_DIR=<private directory outside the repository>`:

- The path is resolved to its real path: its nearest existing ancestor with symbolic links and
  the file system's letter case resolved, plus the rest. A relative path, one with `..`
  segments (after a symbolic link, `..` leads to the link target's parent), one inside the
  repository (also resolved, so a link into it or a different letter case on a case-insensitive
  file system is caught) and one inside any git working tree (a directory or a parent with a
  `.git` entry) are refused; the recording is written below the real path. Each run creates a
  new owner-only
  directory `queue-entry-…` below it (POSIX `rwx------`, files `rw-------`; on Windows an access
  list for the current user and SYSTEM only). On a file system with neither, the test fails and
  records nothing.
- The run writes, owner-only, the raw output of the queue-entry helper as case files:
  `error_entry.frames` (the helper's stdout), `error_entry.exit` (its exit code),
  `error_entry.data` and `error_entry.wfsp` (the raw data and variables). The request on stdin,
  which carries the password, is never recorded. The files hold **raw entry content**: neutralize
  them as in research D-18 before anything is copied into the repository, and delete them
  afterwards.
- It also runs one negative case directly on the adapter: the entry's workflow with the
  fictitious file name `Module-0000(0)@0@00000000`. The login succeeds, so it causes no
  `AUTH_FAILED` back-off; nothing is changed. Its helper output is recorded as
  `not_found_file.*`, and the summary line ends with the outcome per part, e.g.
  `; not-found case data NotFound, variables NotFound; recorded`.

## Server log download (feature 021)

`live/ServerLogLiveTest` downloads the server logs of one node with `download_server_log` and
checks the files it writes (research D-24, quickstart "Live check"). It is **read-only**: the
trace log is downloaded without switching the trace state. Run it once per INUBIT version (8.1
and 9.0 test servers), only after the concrete run was approved:

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 \
  INUBIT_LIVE_LOG_FOLDER=~/inubit-logs/021-live \
  mvn verify -Plive -Dtest=ServerLogLiveTest
```

- `INUBIT_LIVE_LOG_FOLDER` is the target folder of the downloads, a private folder outside every
  repository; the tool creates it owner-only if it is missing. It is resolved and refused like
  `INUBIT_LIVE_RECORD_DIR` (see [Recording the helper output](#recording-the-helper-output-inubit_live_record_dir)):
  a relative path, one with `..` segments, one inside this repository and one inside any git
  working tree fail naming the variable. Without it (or without `INUBIT_LIVE_NODE`) the test is
  skipped. The downloaded files stay in the folder for the checks by hand; they hold clear-text
  server logs, so delete them afterwards.
- The trace log is always downloaded. The web service log is downloaded too if the group of
  `INUBIT_LIVE_NODE` sets `unsupported.serverLogRead: true` ([setup.md](setup.md)). Production
  groups are refused as for every live test. The node needs the StartCLI client settings (setup.md
  section 3) and its credentials. A log the node's INUBIT version does not support fails the test
  with the tool's error.
- Per log, the result must match the output schema of `download_server_log`, name the node and
  the log (for `webservice` also the INUBIT node), and its `file` must be a regular file directly
  in the folder with `sizeBytes` bytes and the permissions `rw-------` (on Windows an access list
  for the current user and SYSTEM only).
- **Forced failure**: one more trace download runs through an in-memory copy of the configuration
  in which the node's `baseUrl` and explicit StartCLI address point at a closed port on
  `127.0.0.1`. It must fail, and the folder must hold the same entries before and after it. Nothing
  but `127.0.0.1` is contacted; the real configuration file is never changed.
  With `versionLine: AUTO` the call usually fails already at the version detection, before any
  temporary or target file exists; with a pinned `versionLine` it fails at the StartCLI download.
- The server log (logger `de.dadecker.inubit` at `DEBUG`) is captured during the test; it must
  contain none of the stripped excerpt lines with at least 10 characters (shorter lines such as
  brackets also occur in unrelated log text). The failure message counts, never quotes.
- It prints one line per log, e.g.
  `[live] download_server_log test/node1 trace: 52341 bytes, window 200` and
  `[live] download_server_log test/node1 webservice: 1874 bytes, window 23, INUBIT node node1`;
  without a text excerpt `window none (<kind>)`.
- To be checked by hand afterwards (quickstart "Live check" step 3): the Workbench shows the same
  trace state as before (SC-005).

### Recording the StartCLI and helper output (`INUBIT_LIVE_RECORD_DIR`)

For the fixture recordings of research D-21, add `INUBIT_LIVE_RECORD_DIR=<private directory
outside every repository>`, resolved and refused as for the queue entry recording. Each run
creates a new owner-only directory `server-log-…` below it and writes, owner-only, per log the
raw output of the process that downloaded it, before the result is checked:
`trace/<case>.stdout`, `.stderr` and `.exit` (StartCLI) and `webservice/<case>.frames` (the
helper's stdout) and `.exit`. `<case>` is `ok`, `empty` (a 0-byte log) or `error` (the call
failed). The stdin of either process, which carries the password, is never recorded. The files
hold **raw server output**: neutralize them as in research D-21 before anything is copied into
the repository, and delete them afterwards.

## Unsupported node tools (feature 024)

`live/NodeToolsLiveTest` calls the five unsupported node tools of one node through the real MCP
server (quickstart "Live check"). Run it once per INUBIT version (8.1 and 9.0 test servers), only
after the concrete run was approved:

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 \
  INUBIT_LIVE_IO_PROCESS='Orders-Inbound/4711' \
  mvn verify -Plive -Dtest=NodeToolsLiveTest
```

- **Reads** (always with `INUBIT_LIVE_NODE`; the node's group must set
  `unsupported.nodeStatusRead: true` and `unsupported.nodeConfigRead: true`, [setup.md](setup.md)
  "Unsupported functions", and the node needs a client home for its version): `list_cluster_nodes`
  must answer within 10 s (SC-001) and name the answering INUBIT node among the listed nodes; with
  `nodeName` set to that node, its details must be available; `get_node_config` without `names`
  must return the 20 allowed names in list order with at least one present. Each result must match
  its output schema, carry the unsupported-interface warning, and no detail or configuration value
  may contain a secret the scrubber knows (the credentials read for the run).
- **I/O logging**, only with `INUBIT_LIVE_IO_PROCESS=<workflow>/<processId>` (as `query_logs`
  returns them, of a run whose process and modules have input/output logging switched on; split
  at the last `/`) and `unsupported.ioLogRead: true`: `read_io_log` lists that run, which must have
  at least one entry, then reads the first entry's message; its text may contain no known secret.
  A malformed value fails naming the variable, without echoing it. Without the variable this part
  is skipped.
- **Write part**, only with `INUBIT_LIVE_LOG_LEVEL=approved`, set only after the owner approved
  exactly this run. Without the variable this part is skipped before the configuration is even
  read; any other value fails. Production nodes are refused as for every live test; the node needs
  write access (`write.enabled: true`) and `unsupported.logLevelWrite: true`, best in a private
  copy of the profile. The test starts the lease scheduler as the server does, raises the logger
  `com.inubit.ibis.cli` to `INFO` for 1 minute (the preview must name exactly that logger, level
  and duration; then the confirmation, whose `expiresAt` must be 1 minute after the set, ± 2 s),
  checks that `get_health` shows the lease as `ACTIVE` with that one logger, waits until the
  scheduler has reset it (at most 2 minutes after the set, SC-004), then checks that the lease is
  `RESET` in the lease store of the live state directory, that `get_health` shows no lease any
  more, and that the audit holds a `PENDING` and an `EXECUTED` record of the set and of the
  automatic reset (trigger `expiry`; polled within the same 2 minutes, because the reset record is
  written after the lease state). If the test fails before, closing the wiring resets the open
  lease. The reset restores
  every temporary log level on that INUBIT node, also those other users set.
- It prints counts and timings only, never a node detail, value, workflow, logger or message text,
  e.g. `[live] list_cluster_nodes test/node1: 2 node(s) in 1.8 s, details 37 pair(s)`,
  `[live] get_node_config test/node1: 20 values, 18 present, 2 absent, 0 failed`,
  `[live] read_io_log test/node1: 4 entries, one message: text, 1834 bytes` and
  `[live] set_temporary_log_level test/node1: 1 logger at INFO for 1 min; automatic reset after
  83 s, lease RESET, 4 audit records`.
- To be checked by hand afterwards (quickstart "Live check" step 4): the persistent trace state is
  unchanged (`get_health` with `includeSystemInfo`), and the MCP server log contains no value or
  message text.
- The parsing of the variables, the refusal without the approval and on production, and the
  checks themselves are covered offline by `live/NodeToolsLiveTestSupportTest`, which runs in the
  default build.

## Credential store live check (feature 011)

`CredentialStoreLiveTest` reads entries of the fictitious profile `livetest` from the real
credential store of the machine it runs on (macOS Keychain, Windows Credential Manager, Linux
Secret Service), through the adapter the server uses. It never contacts INUBIT and never prints a
value; it prints only what kind of answer each entry gave. It runs only with the profile
`live-store` **and** `INUBIT_LIVE_STORE=1` (it is excluded from the default build and from
`-Plive`).

1. Create two entries with a test username and a test password that contains `ä€` (to cover the
   encoding); the commands prompt for the value (setup.md section 4):

   ```bash
   # macOS
   security add-generic-password -U -s inubit-mcp -a INUBIT_LIVETEST_DEV_USERNAME -w
   security add-generic-password -U -s inubit-mcp -a INUBIT_LIVETEST_DEV_PASSWORD -w
   ```

   ```bat
   :: Windows
   cmdkey /generic:inubit-mcp:INUBIT_LIVETEST_DEV_USERNAME /user:INUBIT_LIVETEST_DEV_USERNAME /pass
   cmdkey /generic:inubit-mcp:INUBIT_LIVETEST_DEV_PASSWORD /user:INUBIT_LIVETEST_DEV_PASSWORD /pass
   ```

   ```bash
   # Linux
   secret-tool store --label='inubit-mcp INUBIT_LIVETEST_DEV_USERNAME' service inubit-mcp account INUBIT_LIVETEST_DEV_USERNAME
   secret-tool store --label='inubit-mcp INUBIT_LIVETEST_DEV_PASSWORD' service inubit-mcp account INUBIT_LIVETEST_DEV_PASSWORD
   ```

   The entry `INUBIT_LIVETEST_DEV_NODE9_PASSWORD` must not exist.
2. Compute the SHA-256 of the test password's UTF-8 bytes; each command reads the password from a
   prompt, so it appears neither on the command line nor in the history:

   ```bash
   # macOS
   read -rs PW && printf '%s' "$PW" | shasum -a 256 | cut -d' ' -f1; unset PW
   ```

   ```bash
   # Linux
   read -rs PW && printf '%s' "$PW" | sha256sum | cut -d' ' -f1; unset PW
   ```

   ```powershell
   # Windows (PowerShell 7)
   $pw = Read-Host -MaskInput; [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($pw))); Remove-Variable pw
   ```

3. Run, with the username and that hash as the expectation (the password itself is never passed):

   ```bash
   INUBIT_LIVE_STORE=1 INUBIT_LIVE_STORE_USERNAME='<test username>' \
     INUBIT_LIVE_STORE_PASSWORD_SHA256='<hash from step 2>' mvn -q verify -Plive-store
   ```

   The test checks that both entries are found, the username matches, the password's hash matches
   and contains a non-ASCII character, and that the missing entry is "not found". A failure names
   only the entry or variable, never a value. Entries created with `security add-generic-password`
   (step 1) trust `/usr/bin/security`, the program the server reads with, so macOS shows no access
   dialog here.
4. **Access denied (manual):**
   - macOS: make the Keychain ask first. In Keychain Access open the item `inubit-mcp` with the
     account `INUBIT_LIVETEST_DEV_PASSWORD`, tab "Access Control", remove `security` from "Always
     allow access by these applications" and keep "Confirm before allowing access"; save. (Or
     create that entry with `security add-generic-password -U -s inubit-mcp -a
     INUBIT_LIVETEST_DEV_PASSWORD -T "" -w`, which trusts no application.) Repeat step 3 and
     choose "Deny": the line shows `failed (ACCESS_DENIED)` for that entry and the test fails.
   - Linux: lock the collection that holds the entries (e.g. Seahorse → the keyring → Lock, or
     log out of and back into the keyring), repeat step 3 and dismiss the unlock prompt. Record
     what the line shows; it may be "not found" (setup.md section 4).
   - Windows: the Credential Manager has no per-entry access control for the user's own
     credentials, so there is no such step.
5. Record the outcome per system (counts and answer kinds only) in
   `specs/011-os-credential-stores/quickstart.md`, then delete the two entries.

The selection of the stores by the live tests is covered offline by `live/LiveTargetTest`
(`theWiringReadsEachNodeFromItsOwnSourceLikeTheServer`); the opt-in gate by
`live/CredentialStoreLiveOptInTest`.

## Partner Management live check (feature 018)

`find_partners` and the `partnerUsage` of `get_inventory_item` have no automated live test. The
operator check (018 quickstart.md section 3, task T034) is read-only: it contacts the stages
named below through the REST model export only, never a production stage, and writes nothing to
INUBIT. Record the result here in neutralized form only (ACME, `*.example.test`, no real partner,
host, login or diagram names).

Result of 2026-11-11, with a jar built from `main` at 97c697a (version string 0.8.1; the release
0.8.1, cut from `release/0.8.x`, does not contain feature 018), owner of the system diagrams as
configured (`inventory.owner`):

1. `find_partners` with `target: qa` (one server, INUBIT 8.1) and `search: ACME-0001` (a partner
   that exists on `qa` and `int/node1`): **passed**. The partner is returned once, in full, with
   its server URLs, logins, protocol and authentication settings in clear; `Password`,
   `WSSecurityPassword` and `SSLKeyStore` show only `masked` and `set`. List mode on `qa` and
   `int/node1` read 9 and 7 system diagrams and answered within 1.5 s each.
2. The same with `compareWith: int/node1`: **passed**. `Request.URI` and its overrides are
   reported per server (`differs`: `https://api.acme.example.test/…` on `qa`,
   `https://inubit.int.example.test:8443/…` on `int/node1`), `Login` once (`equal`), the REST
   `Password` with `sameOn: [["qa/node1","int/node1"]]`; an entry configured on `qa` only carries
   `onlyOn: ["qa/node1"]`. The repeated call came from the cache (`fromCache: true`, about 20 ms).
3. `get_inventory_item` of the technical workflow the REST entry references (`Workflow-0001` on
   `qa`): **passed**. `partnerUsage` lists its four `ISPartnerProtocol.*` variables,
   `partnerManagementNode: true` and the cloud of `SystemDiagram-01` that references it.
4. Audit log: **passed**. One record per server and call, sharing the `callId`; `details` holds
   the counts only (`fromCache`, `systemDiagramsRead`, `partnersReturned`, `valuesMasked`), a
   failed server is `FAILED`; no setting value appears in the audit file.

Findings (follow-ups, not regressions of the checked steps):

- On `dev` (INUBIT 8.1) one system diagram holds a communication cloud without `ModuleName`; the
  reader rejects it, so the **whole server** fails with `UNEXPECTED_RESPONSE` ("A communication
  cloud has no ModuleName") and no partner of the other system diagrams is returned (documented
  behaviour, docs/tools.md, but a single odd diagram should rather be one `unreadableDiagrams`
  entry).
- On `int/node2` (INUBIT 9.0) the REST model export is not a ZIP archive, so the server fails with
  `UNEXPECTED_RESPONSE` ("The diagram export … is not a ZIP archive"): reading the Partner
  Management does not work on INUBIT 9.0 as it is. The failed server's `warnings` are empty: the
  version warning ("not verified for partner management") is dropped when the read fails.

Both findings are fixed for 0.9.0. A system diagram without a readable Partner Management is now
one `unreadableDiagrams` entry and a failed server keeps its version warning (#78). The INUBIT 9.0
export was not a ZIP archive because INUBIT 9.0.10 sends it with `Content-Encoding: gzip`; the REST
client decodes it since #77 (feature 017, F-3), so `find_partners` on INUBIT 9.0 needs that fix.
With it, `find_partners` read every system diagram of the owner on the 9.0.10 node
(`specs/017-inubit-9-support/quickstart.md`, re-check of 2026-11-11).

## Network drive check on Windows (feature 015)

`export_archives` refuses a target folder on a mapped network drive (research R-10, FR-008): the
server asks Windows for the drive type (`GetDriveTypeW("<X>:\")` of `kernel32`, through JNA) and
refuses `DRIVE_REMOTE`. The offline build covers this only through a fake drive-type API
(`adapter/os/WindowsNetworkPathsTest`) and a fake probe (`application/TargetFolderRulesTest`); the
native call itself is checked by hand on a Windows machine. The refusal happens before StartCLI
runs, so no archive is exported and no secret is read from INUBIT. If the native call cannot be
loaded, the check answers "local" for every drive letter and the server logs one warning ("The
Windows drive-type API could not be loaded …"); look for it in the server log during this check.

1. Map a share as a network drive that is not otherwise in use, e.g. `Z:` (any share you may
   write to; the folder is never created):

   ```bat
   net use Z: \\fileserver.example.test\share
   ```

2. Start the server on that machine with a configuration that has a non-production group, and
   call `export_archives` for one of its nodes with `acknowledgeClearTextSecrets: true` and, in
   turn, `targetFolder` `Z:\inubit-archives`, `z:/inubit-archives` and
   `\\fileserver.example.test\share\inubit-archives`. Each call must end with `INVALID_INPUT`
   naming the network-path rule ("is a network path (Z: is a mapped network drive)", for the UNC
   path "is a network path (a UNC path)"), not "relative"; the audit file holds a `REFUSED` record
   per call, and nothing appears on the share.
3. Counter-check: the same call with a new folder on a local disk (e.g. `C:\Temp\inubit-archives`)
   is not refused by the network-path rule. A `subst` of a local folder (`subst Y: C:\Temp`, then
   `Y:\inubit-archives`) counts as local; a `subst` of a UNC path counts as remote, as Windows
   reports it.
4. Remove the mapping (`net use Z: /delete`, `subst Y: /d`) and record the outcome (refused or
   not, per path form; no paths of the real share) in `specs/015-workbench-archives/quickstart.md`.

## StartCLI live check on Windows (feature 013)

The offline build runs every StartCLI-backed tool on Windows in CI against a substitute of
`startcli.bat` (`WindowsReadOnlyToolsTest`, `WindowsWriteToolsTest` and the other Windows-only
tests). What only the real Windows client shows is checked by hand by a Windows user, on a
non-production node and with the person's approval in the chat for each step:

- whether the client reads the password from standard input (if it waits at its password prompt
  instead, the call ends with a `TIMEOUT` naming the password prompt; stop and report it, a
  password argument is never a fallback);
- how `startcli.bat` forwards arguments, how StartCLI treats `\` inside a quoted command value,
  and how many characters `startcli.bat` adds to the command line;
- the encoding of the output in the console code page of the machine (`chcp`).

`tools\record-fixtures.ps1` records these facts read-only (`-List` prints its cases; the
recording call is in `specs/013-windows-startcli/quickstart.md`). It starts `startcli.bat` the way
the server does, only for the groups in `RECORD_ALLOWED_GROUPS` and the hosts in
`RECORD_ALLOWED_HOSTS`, and writes neutralised files to `src/test/resources/fixtures/windows/`.
Its `v74_*` cases (feature 025) record an INUBIT 7.4 node, partly in a session (the password on
standard input only), and write to `src/test/resources/fixtures/v7_4/cli/`; their plan is in the
[research notes](research/inubit-interfaces.md#73-recording-plan).

Steps, in PowerShell:

1. `java -jar inubit-mcp-server-<version>.jar --profile acme --check-config`: the node line shows
   `cli: available` and the client version, with no Windows warning.
2. Read-only first: `InventoryLiveTest` and `ArtifactExportLiveTest`, with `INUBIT_MCP_PROFILE`
   and `INUBIT_LIVE_NODE` set as in [Run](#run):

   ```powershell
   $env:INUBIT_MCP_PROFILE = 'acme'; $env:INUBIT_LIVE_NODE = 'test/node1'
   mvn verify -Plive "-Dtest=InventoryLiveTest,ArtifactExportLiveTest"
   ```

   `ArtifactExportLiveTest` needs `INUBIT_LIVE_DIAGRAM_GROUP`. Then `CredentialStoreLiveTest` as
   in [Credential store live check](#credential-store-live-check-feature-011). Afterwards no
   `inubit-mcp-export-*` directory is left below `java.io.tmpdir`.
3. Only on a development node or an approved target, with approval: `DevelopmentLiveTest` and
   `DeploymentLiveTest` ([Development live test](#development-live-test-feature-004),
   [Deployment live test](#deployment-live-test-feature-005)). The backups of the run lie in the
   live state directory, below `<live state directory>\home\.inubit-mcp\<profile>\backups` (path
   from the `[live] state directory:` line), and are deleted at JVM exit, so check them while the
   run is still going: debug `DeploymentLiveTest` in the IDE with a breakpoint on its
   `restore_backup` call, check the access list of a backup there with `icacls` (the account of
   the server and SYSTEM only, no inherited entries), then let the test finish.
4. Record per step the Windows version, the client version, the code page and the outcome kind
   (no customer data) in the "Validation record" of
   `specs/013-windows-startcli/quickstart.md`. If the separator, the handling of `\`, the
   encoding or the length margin differ from the defaults, a follow-up task adjusts the rules.

## Manual write checks (approval only)

There is **no automated live test for `restart_process` / `kill_process`**: every state-changing
StartCLI command (`processErrorStart`, `kill`) against a real server needs the explicit approval
of the user, given per command (tasks.md, live-system rules). The offline tests use a fake
StartCLI; the success fixtures `cli/processErrorStart_ok.*` and `cli/kill_ok.*` are
**synthetic** (their `.README` says "SYNTHETIC – verify in T115") until the manual check below
replaces them with recordings.

Procedure (001-T115, only on a development node, only with approval for each action):

1. The user names a process instance in `ERROR` on that node that may be restarted, and one that
   may be killed.
2. Temporarily set `write.enabled: true` for that group (e.g. `dev`) in the profile file
   `~/.config/inubit-mcp/<profile>.yaml` (confirmation stays `SERVER`) and reconnect the server
   (`/mcp`).
3. Run the 001 quickstart V9–V12 with the MCP tools: preview, then — after approval — the call with the
   code; reuse of a code and a restart of an instance not in `ERROR` must be refused.
4. Check the audit file `~/.inubit-mcp/<profile>/audit/audit-YYYY-MM.jsonl`: `CHALLENGE_ISSUED`,
   `PENDING`, `EXECUTED` per action, `REFUSED` for the refusals, no secret.
5. Record the real StartCLI outputs of the approved `processErrorStart <pid>` and `kill <pid>`
   with `tools/record-fixtures.sh` (one approved run each), replace the synthetic fixtures, delete
   their `.README` files, and re-run `V81ProcessControlAdapterTest` and `CliOutputClassifierTest`.
6. Revert the configuration (`write.enabled` back to `false`) and record the outcome in
   the 001 research.md → Spike results.

Related offline checks run in the default build: `performance/HealthOverviewPerformanceTest`
(SC-002: ten HTTPS WireMock servers, one hanging, overview within 10 s),
`security/NoSecretLeakTest` (SC-006) and `mcp/ProcessControlToolsTest` (write refusals, audit).

V13 (production refusal) needs no server contact: a call on a `production: true` group without
`write.productionOptIn` is refused with `PRODUCTION_PROTECTED` before anything is read.

## Recording administration commands (feature 022)

The live checks L-1 … L-21 of feature 022 (`specs/022-full-interface-coverage/research.md`,
"Live checks") record administration commands on non-production servers of 8.1 and 9.0. Tasks
marked [LIVE] run against such a server; [LIVE-W] marks a command that changes it.

### Raw outputs

- Every raw output of a [LIVE] task goes to `~/inubit-mcp-recordings/022/`: StartCLI stdout,
  stderr and exit code, REST responses, the before and after state of a (W) check, and the
  `INUBIT_LIVE_RECORD_DIR` of a live test.
- The folder is outside every repository and every git working tree. Create it owner-only:

  ```bash
  mkdir -p ~/inubit-mcp-recordings/022
  chmod 700 ~/inubit-mcp-recordings ~/inubit-mcp-recordings/022
  ```

- Raw files never enter a repository or a commit. Only the neutralized case files
  (`tools/neutralize.py`, then `tools/check-identifiers.py`) are copied to
  `src/test/resources/fixtures/{v8_1,v9_0}/{cli,rest}/` as `admin-<entry-slug>[-<variant>].*`
  (layout in the fixture READMEs, section "Administration cases (feature 022)").
- `tools/record-fixtures.sh` is the exception: it keeps its raw output in its own temporary
  directory and writes only anonymized output straight into the fixture folders. The private
  folder is for everything else: StartCLI or REST output captured by hand, the before and after
  states of a [LIVE-W] command, and `INUBIT_LIVE_RECORD_DIR`.

### Approval of a [LIVE-W] command

Before each [LIVE-W] command (FR-026), the operator writes one approval line in the chat. One
line approves exactly one command on one server:

```text
APPROVE <group>/<node> | <command> | change: <expected change> | undo: <how to undo it>
```

- `<group>/<node>`: the server, a node of a non-production group.
- `<command>`: the complete command as it runs (StartCLI command with its options, or HTTP
  method and path), never a password.
- `change:` what the command changes on the server, as the before and after state should show.
- `undo:` the command or step that restores the previous state.

Example:

```text
APPROVE test/node1 | trace on | change: server trace switches from off to on | undo: trace off
```

- The agent runs only the command of the line, only on that server. Another command, another
  server or a second run needs a new line. The approval is noted in the "Validation record" of
  `specs/022-full-interface-coverage/quickstart.md`.
- A [LIVE] task that only reads needs no undo. When the agent runs it, the operator's approval
  names the server, the command and the output folder below `~/inubit-mcp-recordings/022/`.

### Read set of L-2 and L-3 (T054)

`live/OperateServerReadsLiveTest` runs the read-only part of T054 that the owner approved as one
set, on one non-production INUBIT 8.1 node, each read once and in this order:

| Read | Command | Case files |
|---|---|---|
| R1 | StartCLI `maintenance -s` | `R1-maintenance-s.*` |
| R2 | StartCLI `maintenance` | `R2-maintenance.*` |
| R3 | `GET /ready` (without credentials, as `get_health`) | `R3-get-ready.*` |
| R4 | StartCLI `trace` | `R4-trace.*` |
| R5 | StartCLI `trace --help` | `R5-trace-help.*` |
| R6 | StartCLI `debug` | `R6-debug.*` |
| R7 | StartCLI `debug --help` | `R7-debug-help.*` |
| R8 | `GET /system/info` | `R8-get-system-info.*` |
| R9 | `GET /configurations` | `R9-get-configurations.*` |

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 INUBIT_LIVE_T054_READS=approved \
  INUBIT_LIVE_RECORD_DIR=~/inubit-mcp-recordings/022 \
  mvn verify -Plive -Dtest=OperateServerReadsLiveTest
```

- Without `INUBIT_LIVE_NODE`, `INUBIT_LIVE_T054_READS` or `INUBIT_LIVE_RECORD_DIR` the test is
  skipped; `INUBIT_LIVE_T054_READS` other than `approved` fails. Production groups are refused as
  for every live test. `INUBIT_LIVE_RECORD_DIR` is resolved and refused as for the
  [queue entry recording](#recording-the-helper-output-inubit_live_record_dir).
- The test creates `<INUBIT_LIVE_RECORD_DIR>/T054/` owner-only (`rwx------`) and fails, before
  anything is contacted, if it exists: move an earlier recording away first.
- Before R1 it reads the node's version from `/system/info` as the version detection does; a node
  that is not INUBIT 8.1, or a failed read, fails the test and nothing else runs.
- The StartCLI reads run through the production StartCLI runner: the client chosen for the
  detected 8.1 version, the allowlisted environment, the password on stdin (never an argument,
  never recorded), the node's `cliTimeout` and trust store. R1 and R2 are the production command
  forms; `trace`, `trace --help`, `debug` and `debug --help` are deliberately not in the
  allowlist of the tools and are built for this test only. The REST reads use the production
  REST client of the node (base URL, trust store or pin, credentials from the credential store)
  and record any status.
- Per read, owner-only (`rw-------`): StartCLI `<R#>-<slug>.stdout`, `.stderr` and `.exit`; REST
  `<R#>-<slug>.status` and `.body`; a read that ended in an error (with or without output) also
  `<R#>-<slug>.error` with the error code. A read that ended in an error is not retried; the test
  fails at the end naming the reads and codes.
- The console shows one line per read with the exit code or status and byte counts only, e.g.
  `[live] T054 R5 trace --help on test/node1: exit 0, stdout 812 bytes, stderr 0 bytes`. The case
  files hold **raw server output**, R9 the configuration values: neutralize them as above before
  anything is copied into the repository, and delete them afterwards.

### Write set of L-2 and L-3 (T054)

`live/OperateServerWritesLiveTest` runs the write part of T054 on one non-production INUBIT 8.1
node whose profile enables writes. The tool `operate_server` still refuses 8.1 until T066 flips
the coverage rows, so the test sends the commands raw: the StartCLI writes are the production
command forms through the production StartCLI runner with a write permit, `POST /ready/on|off` is
the production write request of the REST client. `debug on|off` (W9, W10, and the restore
`debug off`) is excluded from `operate_server` since T054 and is built for this test only. Each
step runs once, in this order:

| Step | Command | Expected after-state | Case files |
|---|---|---|---|
| W1 | StartCLI `maintenance on -eq false` | maintenance on | `W1-maintenance-on-eq-false.*` |
| W2a | `GET /ready` (while maintenance is on) | recorded only | `W2a-get-ready.*` |
| W2b | `POST /ready/off` (2xx or 503, see below) | not READY, with another message than at W2a | `W2b-post-ready-off.*` |
| W3 | StartCLI `maintenance off` | maintenance off | `W3-maintenance-off.*` |
| W2u | `POST /ready/on`, only if `GET /ready` is not READY after W3 (expected: run 1 showed the readiness stays off after `maintenance off`) | READY | `W2u-post-ready-on.*` |
| W4 | `POST /ready/off` | not READY | `W4-post-ready-off.*` |
| W5 | `POST /ready/on` | READY | `W5-post-ready-on.*` |
| W6 | StartCLI `trace on` | trace on, level info (no change) | `W6-trace-on.*` |
| W7 | StartCLI `trace off` | trace off | `W7-trace-off.*` |
| W7b | StartCLI `trace on` | trace on | `W7b-trace-on.*` |
| W8 | StartCLI `trace -l debug` | level debug | `W8-trace-l-debug.*` |
| W8b | StartCLI `trace -l info` | level info | `W8b-trace-l-info.*` |
| W9 | StartCLI `debug on` | debug on | `W9-debug-on.*` |
| W10 | StartCLI `debug off` | debug off | `W10-debug-off.*` |

The state is read with the reads of the read set: maintenance with `maintenance -s` (R1, answer
`on` or `off`), readiness with `GET /ready` (R3: 200 with status `READY` is READY, 503 is not
READY), trace and level with `GET /system/info` (R8: `TracingIsActive`, `TracingLevel`), debug
with `debug` (R6: `Debug mode is currently on.` or `off.`). Any other answer is "unknown".

W2b is the one step that also counts an HTTP 503. In run 1 (INUBIT 8.1.17) INUBIT answered
`POST /ready/off` during maintenance in a way the client reported as `UNREACHABLE`, yet the switch
took effect: `GET /ready` then answered 503 `No Service.` instead of the maintenance message
`No Service - Maintenance mode active.` seen at W2a, and stayed so after `maintenance off` until
`POST /ready/on`. The write request as the test sends it accepts no other status than 2xx (since
T054 `operate_server` accepts this 503, research D-22), so the test reads
an answered 503 from the client's error (its `UNREACHABLE` whose likely cause is the 503); a
connection failure or any other error stays a step error. W2b counts as done if it was answered
with 2xx or 503 and `GET /ready` afterwards is not READY with a `message` other than the one W2a
saw; otherwise (503 or 2xx without that effect) it is a deviation and the sequence stops and
restores as below. `W2b-post-ready-off.state` notes the case: `answer 2xx` or `answer 503`, and
`message changed: yes` or `no`. The messages themselves are only compared, never shown. W4, W5,
W2u and the restore count a 2xx only.

Before the run the owner approves each raw command in the chat with one `APPROVE` line (see
[Approval of a [LIVE-W] command](#approval-of-a-live-w-command)), one line per row of the table,
on the node of the run. `INUBIT_LIVE_T054_WRITES` is the operator's statement that all of them are
approved:

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 \
  INUBIT_LIVE_T054_WRITES=W1,W2a,W2b,W3,W2u,W4,W5,W6,W7,W7b,W8,W8b,W9,W10 \
  INUBIT_LIVE_RECORD_DIR=~/inubit-mcp-recordings/022 \
  mvn verify -Plive -Dtest=OperateServerWritesLiveTest
```

The owner may instead approve W5–W10 alone (runs 1 and 2 covered W1 to W2u; W4 stopped run 2).
`INUBIT_LIVE_T054_WRITES=W5,W6,W7,W7b,W8,W8b,W9,W10` then runs only these steps, from the same
baseline and with the same checks, stop, restore and final check. W5 then finds the node READY
and must leave it READY (no change); its answer is recorded and it counts a 2xx only. The restore
sends only commands of this list (`POST /ready/on`, `trace on`, `trace -l info`, `debug off`).
`maintenance off` is not one of them: if the restore finds maintenance on or unknown, it does not
send it but reports `DEVIATION maintenance on not restored: ...` among the restore commands, and
the owner must switch maintenance off. Run 3, for example:

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 \
  INUBIT_LIVE_T054_WRITES=W5,W6,W7,W7b,W8,W8b,W9,W10 INUBIT_LIVE_T054_RUN=3 \
  INUBIT_LIVE_RECORD_DIR=~/inubit-mcp-recordings/022 \
  mvn verify -Plive -Dtest=OperateServerWritesLiveTest
```

The owner-gated writes W11 and W12 (Jira IMC-10) run only as their own list,
`INUBIT_LIVE_T054_WRITES=W11`, `W12` or `W11,W12` (in this order), never together with the steps
above. Neither has an undo, so nothing is restored. No baseline is required beyond the 8.1 gate:
the full state is read before (`B0-*`) and after (`B1-*`) as information only and never fails the
test. Each runs once, not retried; if W11 fails, W12 does not run.

| Step | Command | Before and after | Case files |
|---|---|---|---|
| W11 | StartCLI `triggerMidnightTask` (runs the midnight task now), only with its own `APPROVE` line | `MidnightTaskTriggerTime` read from `GET /configurations` (R9) before and after; recorded, not judged | `W11-before-R9-get-configurations.*`, `W11-trigger-midnight-task.*`, `W11-after-R9-get-configurations.*` |
| W12 | StartCLI `processdelete error` (deletes **every** process in state ERROR on the node) | the ERROR set read before and after | `W12-before-find-processes-error.*`, `W12-processdelete-error.*`, `W12-after-find-processes-error.*` |

- W11 is done with exit 0; any other exit code or error is a step error. Of the
  `/configurations` answer only `MidnightTaskTriggerTime` is read (a timestamp such as
  `Sat Oct 31 00:00:00 CET 2026`); the body goes to the owner-only `.body` file only, as for the
  read set. `W11-trigger-midnight-task.state` holds `MidnightTaskTriggerTime before <time>; after
  <time>` (`unknown` if not shown).
- W12 needs `INUBIT_LIVE_T054_ERROR_IDS`: the ids of the processes in state ERROR the owner saw
  in the preview (`find_processes` with `states=[ERROR]`, ids and count) and approved,
  comma-separated, or `none` for an empty set. Without it, or with an id listed twice or anything
  that is not a process id, the test fails before anything is contacted.
- W12 reads the ERROR set through the production 8.1 process query of `find_processes`
  (`states=[ERROR]`, pages of 100 within its window of 10000 rows) and takes the distinct process
  ids. The total counts rows (a process with sub-workflows has several rows with its id), so every
  page must report the same total and the rows of all pages together must be exactly that total;
  otherwise the set counts as not read whole. Only if the ids are exactly the approved ids does it
  run `processdelete error`, once. If the set changed, it does not delete: it records the current
  ids and count and fails with `ERROR set changed: approved <n>, now <m>; new preview needed`; the
  owner then sees a new preview and approves again. A set that cannot be read whole is not
  deleted either. An approved `none` with an empty set is recorded as `nothing to delete` and
  `processdelete error` is not run.
- `processdelete error` has no id filter: it deletes every process in ERROR when it runs. A
  process that enters ERROR between the `W12-before` read and the command is deleted too, and the
  read after the command cannot show it. INUBIT 8.1.17 answers
  `Process with status [error] has been deleted.` without a number (run 4), so the test records
  no deleted count and judges the deletion by the ERROR set read afterwards.
- After `processdelete error` the ERROR set is read again. An approved id still in ERROR is a
  deviation; ids in ERROR after the command (they entered ERROR after it ran) are reported
  (`new in ERROR after the delete`), and the test does not delete them. `W12-processdelete-error.state`
  holds the before ids and count and the after ids and count; each read writes
  its ids to `<label>-find-processes-error.ids`.
- The console shows the trigger times and the process ids with their count,
  besides exit codes, statuses and byte counts; never output.

Run 4, for example (W12 with the ids the owner approved):

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 \
  INUBIT_LIVE_T054_WRITES=W11,W12 INUBIT_LIVE_T054_ERROR_IDS=1001,1002 INUBIT_LIVE_T054_RUN=4 \
  INUBIT_LIVE_RECORD_DIR=~/inubit-mcp-recordings/022 \
  mvn verify -Plive -Dtest=OperateServerWritesLiveTest
```

- Without `INUBIT_LIVE_NODE`, `INUBIT_LIVE_T054_WRITES` or `INUBIT_LIVE_RECORD_DIR` the test is
  skipped. `INUBIT_LIVE_T054_WRITES` must list exactly the steps above, or exactly W5–W10, or
  exactly W11, W12 or W11,W12, in this order; anything else (another subset, another order) fails
  before anything is contacted. Production groups are refused as for every live test,
  and so is a node whose profile does not enable writes (`write.enabled`).
- The test creates `<INUBIT_LIVE_RECORD_DIR>/T054-writes/` owner-only (`rwx------`) and fails,
  before anything is contacted, if it exists. The read set's `T054/` is not touched. A later run
  sets `INUBIT_LIVE_T054_RUN=<n>` (a number from 2) and records in `T054-writes-<n>/` instead
  (run 2: `T054-writes-2/`, run 3: `T054-writes-3/`), refused in the same way if it exists; the earlier recording stays as
  it is. Any other value fails before anything is contacted.
- Before W1 it reads the node's version from `/system/info`; a node that is not INUBIT 8.1, or a
  failed read, fails the test and nothing else runs.
- Baseline: maintenance off, READY, trace on at level info, debug off. The test reads it first
  (`B0-*`); if it does not hold, the test fails and nothing is written. The same baseline holds
  for W5–W10 alone. W11 and W12 read it as information only (see above); the stop, restore and
  final check below apply to the other lists.
- After each step it reads the properties of the step's expected after-state (`<step>-after-*`)
  and writes `<step>-<slug>.state` with the before, after and expected state. Before W2u it reads
  `GET /ready` (`W2u-check-*`); if that is READY, W2u is recorded as not needed.
- No step is retried. At the first error (an error code, or a StartCLI exit code other than 0) or
  deviation from the expected after-state, the sequence stops. The test then reads maintenance
  (`X1-*`) and, after restoring it, the other properties (`X2-*`), and runs for each property
  that is not at the baseline, or unknown, its restore command once: `maintenance off`,
  `POST /ready/on`, `trace on`, `trace -l info`, `debug off` (`restore-<slug>.*`), each only if
  it is a command of the approved list (see W5–W10 above). A restore command can be the same command as the failed step (e.g. `maintenance off` after W3 timed out); it is still sent at most once. Nothing
  outside the table runs. The test then fails naming the step, its code and the restore commands.
- At the end it reads the full state again (`B1-*`) and fails if the baseline does not hold. If
  that read itself fails, the end state counts as unknown, and the test still fails naming the
  stop and the restore commands.
- Per command, owner-only (`rw-------`): StartCLI `.stdout`, `.stderr` and `.exit`; REST
  `.status` and `.body`; a command that ended in an error also `.error` with the code. A
  `POST /ready/on|off` answered with 503 has `.error`, `.status` (`503`) and, if the client kept
  one, `.excerpt` (its scrubbed excerpt of the body) instead of `.body`. The
  password goes to StartCLI on stdin, never as an argument, and is never recorded.
- The console shows one line per command with the exit code or status and byte counts, and one
  line per state read with the derived states only, e.g.
  `[live] T054 W1-after state on test/node1: maintenance on`. Neutralize the case files as above
  before anything is copied into the repository, and delete them afterwards.

### Debug session of L-3 (T054)

In write run 3 on 8.1.17 `debug on` (W7, one StartCLI process per command) exited 0 without
text, and the next process's `debug` still read `Debug mode is currently off.` The vendor's
online help describes `debug {on|off}` as the trace switch of the interactive CLI mode, i.e. of
the client session, while research.md takes it as a server switch.
`live/OperateServerDebugSessionLiveTest` records the evidence on one non-production INUBIT 8.1
node, after the owner approved it:

| Case | Command | Case files |
|---|---|---|
| S1 | one interactive StartCLI session: `debug`, `debug on`, `debug`, `debug off`, `debug`, `exit` | `S1-debug-session.*` |
| R6 | StartCLI `debug` in a new process, after the session | `R6-debug.*` |

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 INUBIT_LIVE_T054_DEBUG_SESSION=approved \
  INUBIT_LIVE_RECORD_DIR=~/inubit-mcp-recordings/022 \
  mvn verify -Plive -Dtest=OperateServerDebugSessionLiveTest
```

- Without `INUBIT_LIVE_NODE`, `INUBIT_LIVE_T054_DEBUG_SESSION` or `INUBIT_LIVE_RECORD_DIR` the
  test is skipped; `INUBIT_LIVE_T054_DEBUG_SESSION` other than `approved` fails before anything
  is contacted. Production groups are refused as for every live test.
- The test creates `<INUBIT_LIVE_RECORD_DIR>/T054-debug-session/` owner-only (`rwx------`) after
  the 8.1 check and fails, before anything is contacted, if it exists. `T054/` and
  `T054-writes*/` are not touched.
- Before the session it reads the node's version from `/system/info`; a node that is not
  INUBIT 8.1 fails the test and nothing else runs.
- The session runs once on the production session path (as `get_server_settings` on 8.1): the
  client chosen for the detected version, the password on stdin (never an argument, never
  recorded), the node's `cliTimeout` and trust store. `debug` and `debug on|off` are not session
  commands of any tool; they are built for this test only. Nothing is retried. If the session
  ends in an error or its login fails, R6 is not sent and the test fails naming the code. A session that ends with a non-zero exit code (without an error code or a failed login) is only recorded; R6 still runs.
- Owner-only (`rw-------`): `S1-debug-session.stdout` (the raw transcript), `.stderr`, `.exit`,
  `R6-debug.*` as in the read set, and `debug-states.state` with the derived states.
- The test records, it does not assert what INUBIT answers: it passes when the session and R6
  ran. The console shows per run the exit code and byte counts, and one line with the states of
  the three `debug` reads in the session and of R6 (`on`, `off`, or `unknown` for any other
  answer), e.g.
  `[live] T054 debug states on test/node1: in session: off → on → off; after session: off`. R6
  shows the state a new StartCLI process reads after the session. Neutralize the case files as
  above before anything is copied into the repository, and delete them afterwards.

Result on 8.1.17: `in session: off → off → off; after session: off`. `debug on|off` has no
observable server effect; the owner excluded it from `operate_server` (2026-11-18, research D-22).

### Tags of L-4 (T055)

`live/ManageTagsLiveTest` runs the tag check L-4 (research D-18) on one non-production INUBIT 8.1
development node whose profile enables writes (`write.enabled`, `development.enabled`) and sets
`inventory.owner`. The tool `manage_tags` still refuses 8.1 until T066 flips the coverage rows, so
the test sends the commands raw: `tag --tagMove` through the runner of `tag_artifacts`, the
active-tag forms through the runner of `manage_tags`, the reads through the history export and the
export by the tag. The removals have no production form since tag removal was excluded after the
check (research D-18, owner decision IMC-7): they are built for this test only and judged as the
runner of `manage_tags` judges a tag form. W13, W14 and W16 of the first list (group forms 8.1.17
refused in run 2: `--tagRemove` in a group, `--tagDelete` without `--tagUser`) are built for this
test only too; the folder read is the allow-listed candidate form of D-18 without a production
runner and is recorded only.

There are three approved step lists. The first (`S1,…,W18`) starts from a tag on nothing; it ran
twice and is not run again (a re-run would need a fresh approval: its cleanup now sends
`--tagUser`): in run 2, 8.1.17 refused W13 and the cleanup's `--tagDelete` without
`--tagUser` (research D-18), so the test tag stayed on both test groups. The second
(`W15,X1,X2,W17,W18`, [below](#from-the-tagged-state-run-3)) starts from that state; in run 3
X1 deleted the tag owner-wide, so W17 found no tag. The third (`S1,W17,W18,X1`,
[below](#the-active-tag-pair-run-4)) starts from a tag on nothing again and sends the active-tag
pair while g1 carries the tag.

Inputs (all required, checked before anything is contacted; values are never printed):

| Variable | Value |
|---|---|
| `INUBIT_LIVE_T055_STEPS` | exactly `S1,W17,W18,X1` (or `W15,X1,X2,W17,W18`, or the first list `S1,S2,W13,S3,W14,S4,W15,W16,W17,W18`), the operator's statement that the owner approved every command of that list and the cleanup |
| `INUBIT_LIVE_T055_TAG` | first and third list: a test tag on nothing, e.g. `l4-test` (run 3 deleted it); second list: the tag run 2 left on the two groups; B0 checks only what its reads see |
| `INUBIT_LIVE_T055_GROUPS` | `<g1>,<g2>`: two technical diagram groups of the inventory owner with at least one workflow each (test objects of the operator) |
| `INUBIT_LIVE_T055_REPOSITORY_PATH` | `derived`, or the folder W15 must use: strictly below the owner's repository root `/Root/<owner>/` (see W15) |
| `INUBIT_LIVE_T055_USER` | `login` (the StartCLI login of the node's credentials) or a login name: the user of W17/W18 |
| `INUBIT_LIVE_RECORD_DIR` | the private recording folder, as for T054 |
| `INUBIT_LIVE_T055_RUN` | optional run number from 2 (`T055-<n>/`) |

Each step of the first list runs once, in this order (`<tag>`, `<g1>`, `<g2>`, `<owner>`, `<user>`,
`<folder>` as above). After every group step the round is read: the history export of g1 and of g2 (`H1`,
`H2`, the versions carrying the tag), the owner's export by the tag (`T`: groups, number of
tagged versions, repository files carrying the tag) and, once W15 has a folder, the folder export
(`P`). After W17 and W18 the user is read (`A`).

| Step | Command | Question | Read after |
|---|---|---|---|
| B0 | reads only | the tag is on nothing the reads see (the two groups and the owner's export by the tag; repository files only through that export), each group has a workflow, the user has no active tag; else nothing is written | — |
| S1 | `tag --tagMove '<tag>' --tagWorkflowGroup '<g1>' --tagWorkflowType 'technical' --tagUser '<owner>'` | g1 must carry the tag | H1, H2, T |
| S2 | the same for `<g2>` | g2 must carry the tag | H1, H2, T |
| W13 | `tag --tagRemove '<tag>' --tagWorkflowGroup '<g1>' --tagWorkflowType 'technical'` (test-only form) | does g2 keep it? which repository files lost it? | H1, H2, T |
| S3 | as S1 | g1 must carry the tag | H1, H2, T |
| W14 | `tag --tagDelete '<tag>' --tagWorkflowGroup '<g1>' --tagWorkflowType 'technical'` (test-only form) | does g2 keep it? | H1, H2, T |
| S4 | as S1, always (W15 needs the tagged repository files, W16 a tagged g1) | g1 must carry the tag | H1, H2, T |
| W15 | `tag --tagRemove '<tag>' --tagRepositoryPath '<folder>'` | do the folder's files lose it, does g2 keep it? | `W15-before-P`, then H1, H2, T, P |
| W16 | `tag --tagRemove '<tag>' --tagWorkflowGroup '<g1>' --tagWorkflowType 'technical' --tagUser '<owner>'` (test-only form) | accepted? effect on g2? | H1, H2, T, P |
| W17 | `tag --tagSetActive '<tag>' --tagUser '<user>'` | the active-tag row of `user '<user>'` | A |
| W18 | `tag --tagRemoveActive --tagUser '<user>'` | the row is gone | A |

- W15's folder comes from the read `T` right before it (after S4): the folders of the repository
  files carrying the tag, and of them only those strictly below the owner's repository root
  `/Root/<owner>/`. W15 never acts on the owner root itself or on another owner's folder, which
  other objects may share. With `derived` it is the deepest such folder (the first in path order
  among equally deep ones); a stated folder must be one of them, else the sequence stops before
  W15 (a stated folder that is not below the owner root fails already before contact). If no
  repository file carries the tag, or none lies in such a folder, W15 is recorded as `not
  applicable: …` and nothing is sent. `W15-folder.state` and its console line name the folder
  relative to the owner root (e.g. `folder ~/xsd (derived: …)`) and how it was chosen, or why
  W15 did not run; the owner sees it before the cleanup.
- The folder read `export --exportRepositoryPath '<folder>' --exportTag '<tag>' --exportFile
  '<task folder>/<stem>.zip'` writes its archive into the owner-only task folder (made
  `rw-------`); the archive is deleted once its values are derived, also if that fails. The
  folder of `INUBIT_LIVE_RECORD_DIR` must be a path StartCLI can take, else the test fails before
  contact. Its outcome never stops the sequence: an error, an unreadable archive or a failure to
  record it is `unknown`.
- No step is retried. A step stops the sequence when it ends in an error (an error code, e.g.
  `IMPORT_FAILED` for a tag form StartCLI did not complete), when a read `H1`, `H2` or `T` of its
  round ends in an error, or when S1–S4 leave their group without a tagged version
  (`DEVIATION`). W13, W14 and W16 (the test-only forms) and W17, W18 count INUBIT's refusal (a
  completed StartCLI run with an exit code other than 0 or an `n-NOK` message; for W17/W18 an
  answer the classifier does not recognize, `UNEXPECTED_RESPONSE`, of a run that exited with
  output below the bound and shows no failed login) as their answer, noted as e.g. `W16 refused
  by INUBIT (...)`. For W17 and W18 the note holds `exit <n>` (`n-NOK` for exit 0) and INUBIT's
  output lines joined by ` / ` (no log records), the inputs masked in any case as `<tag>`,
  `<g1>`, `<g2>`, `<owner>`, `<user>`, e.g. `exit 1: EXECUTION ERROR / Internal INUBIT error! /
  TagNameWasNotFound`. A timeout, a login or connection failure (`Login to the server failed.`,
  a `LoginFailed`/`LoginFailure` marker) or cut output stays an error and stops.
- Cleanup, after the last step or the stop, each command at most once and only these, C4 first
  (the active tag goes before the tag, as W18 before X1), then C1, C2, C3: C1
  `tag --tagDelete '<tag>' --tagWorkflowGroup '<g1>' --tagWorkflowType 'technical' --tagUser
  '<owner>'` and C2 the same for `<g2>` (the `manage_tags` form; 8.1.17 refuses `--tagDelete`
  without `--tagUser` with `Missing user name.`), if the latest round shows the group carrying the tag, names it in `T` or could
  not read it; C3 `tag --tagRemove '<tag>' --tagRepositoryPath '<folder>'` if W15 had a folder and
  the latest round shows a file there carrying the tag or could not read it; C4
  `tag --tagRemoveActive --tagUser '<user>'` if W17 was sent and the latest read of the active
  tag is not `none` (the test tag, another tag, an unrecognized answer, or unknown: an error
  before the read). A cleanup
  command may be the same command as the failed step; it is still sent once. If a step ends in
  an exception after it may have been sent, every part counts as unknown, so C1 and C2 (and C3,
  C4 as above) run. Then round `V` (H1, H2, T, and `A` if W17 was sent) checks that nothing
  carries the tag, and the folder export by the tag (`V-F<n>-P`, read-only) checks every folder
  in which a read of the run showed a file carrying the tag, the W15 folder included. Repository
  files are seen only through `T` (while a group carries the tag) and the folder reads, so a file
  tagged through a group in a folder no read showed stays unchecked.
- The test fails if the sequence stopped or `V` shows the tag (or cannot read a group or `T`),
  or a folder read in `V` shows a file carrying it, naming the step, its code, the cleanup
  commands and what remains for the owner to remove. An unreadable folder export in `V` is a note
  (`not verified`), not a failure.
- Per command, owner-only (`rw-------`): `.stdout`, `.stderr`, `.exit` and, after an error,
  `.error`; per history export also `<stem>.versionHistory.xml`; per step and round `.state` with
  the derived values (`V-F<n>.state` per folder checked in `V`). The export by the tag holds whole
  workflows and module configurations and is not kept, nor is the folder export's archive; only
  their derived values are.
- The console shows per command the id, exit code and byte counts, and per step and round what
  the reads derive: the groups only as `g1` and `g2` (others as a count), the names and versions
  of the workflows and modules carrying the test tag, the repository files carrying it relative
  to the owner root (`~/xsd/release.xsl`; another owner's as `/Root/<other>/…`), counts, and the
  active
  tag as `none`, `the test tag`, `another tag` or `unrecognized answer` (then
  `<id>-A-user.state` and its line name the answer's row labels, never a value, e.g.
  `unrecognized answer, rows: User name, User group, Super group, Active Tag`; the answer itself
  is in `.stdout`), e.g.
  `[live] T055 W13-tag-remove-g1: answer done; before: g1 1 workflow, 1 tagged: workflow
  Workflow-0001 v3; …`. Neutralize the case files as above before anything is copied into the
  repository, and delete them afterwards.

#### From the tagged state (run 3)

The second list starts from the state run 2 left. B0 (H1, H2, T, A) must show: both groups hold
a workflow and carry the tag, the owner's export by the tag names exactly g1 and g2 (no other
group), and the user has no active tag; else nothing is written. Every command was a production
form of `manage_tags` in run 3 (X1, X2 the former `deleteTag` form in a group with its owner).

| Step | Command | Question | Read after |
|---|---|---|---|
| W15 | `tag --tagRemove '<tag>' --tagRepositoryPath '<folder>'`, folder from B0's `T` as above; not applicable (nothing sent) if no repository file carries the tag | do the folder's files lose it, do g1 and g2 keep it? | `W15-before-P`, then H1, H2, T, P |
| X1 | `tag --tagDelete '<tag>' --tagWorkflowGroup '<g1>' --tagWorkflowType 'technical' --tagUser '<owner>'` | is g1 clear? does g2 keep it, also on the modules it shares with g1 (the L-4 scope question)? | H1, H2, T (P once W15 had a folder) |
| X2 | the same for `<g2>`, only if the round after X1 shows g2 carrying the tag (or names it in `T`); else `not needed`, nothing sent | is g2 clear? | H1, H2, T (P) |
| W17 | `tag --tagSetActive '<tag>' --tagUser '<user>'` | the active-tag row of `user '<user>'` | A |
| W18 | `tag --tagRemoveActive --tagUser '<user>'` | the row is gone | A |

- W15 runs first: `--tagDelete` may take the tag from repository files too, and `T` shows them
  only while a group carries the tag. Run 2's `T` showed no repository file with the tag, so W15
  is most likely `not applicable`.
- After a failed X1 (an error such as a timeout), C1 sends X1's form once more; that second send
  is the cleanup, not a retry.
- X1 and X2 have no expected outcome: their rounds and `.state` files are the answer, and a
  group still carrying the tag afterwards is cleaned by C1/C2. A stop, the cleanup (C1/C2 as
  above, C3 and C4 as above), `V` and the failure rules are those of the first list. A stop
  before X1 also runs C1 and C2, since both groups carry the tag from the start.

Before the run the owner approves each command of the list and of the cleanup in the chat with
one `APPROVE` line (see [Approval of a [LIVE-W] command](#approval-of-a-live-w-command)):

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 \
  INUBIT_LIVE_T055_STEPS=W15,X1,X2,W17,W18 INUBIT_LIVE_T055_RUN=3 \
  INUBIT_LIVE_T055_TAG=l4-test INUBIT_LIVE_T055_GROUPS=GRP-T1,GRP-T2 \
  INUBIT_LIVE_T055_REPOSITORY_PATH=derived INUBIT_LIVE_T055_USER=login \
  INUBIT_LIVE_RECORD_DIR=~/inubit-mcp-recordings/022 \
  mvn verify -Plive -Dtest=ManageTagsLiveTest
```

- Without `INUBIT_LIVE_NODE`, `INUBIT_LIVE_T055_STEPS` or `INUBIT_LIVE_RECORD_DIR` the test is
  skipped; any step list other than the three fails before contact, and so does a missing or
  invalid input, a node without write or development enablement or without `inventory.owner`. Production groups
  are refused as for every live test. The test creates `<INUBIT_LIVE_RECORD_DIR>/T055/`
  owner-only after the 8.1 check and fails, before contact, if it exists.
- The history exports are those `tag_artifacts` and the `manage_tags` preview send for a group;
  they run only in the two test groups.

#### The active-tag pair (run 4)

The third list starts from a tag on nothing, as the first: B0 (H1, H2, T, A) must show that the
tag is on nothing the reads see, that both groups hold a workflow and that the user has no
active tag; else nothing is written. Every command was a production form in run 4 (X1 the former
`deleteTag` form); g2 is only read. The owner said active tagging is not enabled on the test node,
so W17 and W18 may be refused or have no effect: that is the answer to record.

| Step | Command | Question | Read after |
|---|---|---|---|
| S1 | `tag --tagMove '<tag>' --tagWorkflowGroup '<g1>' --tagWorkflowType 'technical' --tagUser '<owner>'` (the `tag_artifacts` form) | g1 must carry the tag | H1, H2, T |
| W17 | `tag --tagSetActive '<tag>' --tagUser '<user>'` | accepted or refused (INUBIT's message)? does `user '<user>'` show an `Active tag` row, in which form? | A |
| W18 | `tag --tagRemoveActive --tagUser '<user>'` | accepted or refused? is the row gone? | A |
| X1 | `tag --tagDelete '<tag>' --tagWorkflowGroup '<g1>' --tagWorkflowType 'technical' --tagUser '<owner>'` (the former `deleteTag` form) | the tag is gone (owner-wide, run 3) | H1, H2, T |

- INUBIT's refusal of W17 or W18 is recorded as the answer (above), never a stop, so X1 runs
  after them. An error of W17/W18 (e.g. a timeout) or an unknown read stops; the cleanup then
  sends X1's form as C1.
- Cleanup, each at most once: C4 as above first, then C1 (X1's form) if the latest round shows
  the tag anywhere (g1, g2 or `T`) or could not read it, since `--tagDelete` acts owner-wide
  (run 3). C2 and C3 are not part of this list. Then `V` as above; it fails loudly if anything remains.
- The owner approves S1, W17, W18, X1, C1 and C4 with one `APPROVE` line.

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 \
  INUBIT_LIVE_T055_STEPS=S1,W17,W18,X1 INUBIT_LIVE_T055_RUN=4 \
  INUBIT_LIVE_T055_TAG=l4-test INUBIT_LIVE_T055_GROUPS=GRP-T1,GRP-T2 \
  INUBIT_LIVE_T055_REPOSITORY_PATH=derived INUBIT_LIVE_T055_USER=login \
  INUBIT_LIVE_RECORD_DIR=~/inubit-mcp-recordings/022 \
  mvn verify -Plive -Dtest=ManageTagsLiveTest
```

### Live set LS-1, run-time data (T069)

`live/RuntimeDataLiveTest` runs **one** `process` command of the set once and records it in
`<INUBIT_LIVE_RECORD_DIR>/t069-v81/`; a step that has a recording is not run again. The variable
`INUBIT_LIVE_T069_APPROVED` repeats server and command of the approval line; a difference fails
before anything is contacted. Only for a non-production INUBIT 8.1 node.

```bash
INUBIT_MCP_PROFILE=acme INUBIT_LIVE_NODE=test/node1 \
  INUBIT_LIVE_RECORD_DIR=~/inubit-mcp-recordings/022 INUBIT_LIVE_T069_STEP=4a \
  INUBIT_LIVE_T069_APPROVED='test/node1 | process validateExport l22a.zip' \
  mvn test -Plive -Dtest=RuntimeDataLiveTest
```

`INUBIT_LIVE_T069_ARGUMENT` gives the operation id, the column name or the path where a step needs
one. An archive of `process export` holds model, user and configuration data even with
`--excludeModel`: keep it private and delete it after the check.
