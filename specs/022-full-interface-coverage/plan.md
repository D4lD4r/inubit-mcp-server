# Implementation Plan: Full Coverage of the StartCLI and REST Interfaces

**Branch**: `022-full-interface-coverage-us5-us7-plan` | **Date**: 2026-11-12, revised 2026-12-22 for
US5 to US7 | **Spec**: [spec.md](spec.md) at `4b4b97ac`

**Input**: Feature specification from `/specs/022-full-interface-coverage/spec.md`. Base: the
head of `021-server-log-download` (0.9.1 + feature 021). Feature 021 is merged before increment 1
is opened. Target `[Unreleased]`; each increment can be released on its own.

## Revision 2026-12-22 (US5 to US7)

US1 to US4 are delivered. The spec of US5 to US7 was revised and approved (`reviews/spec-r6.md`,
PR #142). This revision changes the plan for the open work only. What is new:

- **Live checks first**: eight command sets with undo and fallback in [live-checks.md](live-checks.md),
  one Owner action each (D-28). They settle L-9 to L-18, L-20, L-21 and the new L-22 to L-36;
  LS-9 holds L-4, L-19 and the changing smoke steps of the last mandate.
- **Ten mandates** instead of three increments (section "Mandates", D-27).
- **Unknown outcome** as a result of its own (D-29).
- **Configuration changes send only the changed settings** (D-23). The first plan would have sent the
  whole document back and would have damaged settings INUBIT prints as object texts.
- **Refused configuration settings** by name (D-30).
- **User imports** corrected after the StartCLI help: `importUsers` and `importGroups` with parent group and
  overwrite choice; the former action `overwriteRoles` does not exist (D-25).
- **Remembered archive paths dropped**; the bare file name only (D-4).
- **Plan review r7**: groups and roles have named checks and a fallback per action (D-32); message texts are
  sent in the session form with a recorded quoting (D-33); every input field has a rule (data-model.md).
- **Plan review r8**: a configuration change keeps the path form and the JSON type of the read and refuses list
  elements (D-23); rules for `rename.name`, the tolerance values (L-34) and `recipients`; recipes and touch sets
  completed from the file list of the US4 delivery (c98bd7e3); T103 split per story.
- **Plan review r9** (extra round granted by IMC-59): `changeConfiguration` refuses the settings that have an action of
  their own (D-30); the export result stands beside `ChangeResult`, which is not changed (data-model.md);
  T095 comes before T094; T100 and T102a name port, runner and parser; touch sets G, H and I completed.
- **Plan review r10** (extra round granted by IMC-60): the fix for sessions with exit code 1 moves from mandate F to E
  (T087a, D-31); LS-7 records every message command in the form it is sent in, with the new check L-35 (D-20, D-33); a
  recorded refusal has a type of its own (`InubitRefusal`, D-29); `ExecuteQueuedProcesses` is refused (D-30).
- **Plan review r11** (extra rounds granted by IMC-61): `sendMessage` is offered on a version only where `--who` lists
  the Workbench logins, checked by the new L-36 on 8.1 and on 9.0, else it is excluded (D-34); LS-7 needs the operator's
  confirmation that nobody else is logged in; the contract names L-35 beside L-17; `InubitRefusal` keeps its type when
  the node or warnings are added (D-29); the files of T087a move with it.
- **Plan review r12**: an action or view that A to H did not build because of its 8.1 answer is not built for 9.0 without
  a Question card (`sendMessage`, `importUsers`, `importGroups`; T103, D-34); touch set I gains the session and import file
  classes a 9.0 difference can change; the data model has the transition `Excluded` → `Reachable`.
- **Amendment IMC-64** (2026-12-26, mandate A only): LS-1 showed that `validateExport` reads the archive on the
  StartCLI computer (L-10). The owner decided that `transfer_runtime_data` offers neither `validate` nor `import`; both
  entries are excluded on 8.1 and 9.0 (D-4). T070 to T074 and touch set A are adapted, T067 to T069 are done.
- **Amendment IMC-69** (2026-12-27, mandate A only): LS-1 showed that an archive holds workflows, tags, user and
  configuration data even with `--excludeModel`. The owner decided that the export preview says so and calls the archive
  confidential, with and without model data (US5 AS1, AS12). T072a and the contract are adapted. Touch set A names its
  files instead of three globs.
- Five minor findings of `spec-r6` are planned in their stricter reading (D-14, D-16, D-24); the spec is
  not changed.

## Summary

The feature makes every documented StartCLI command and REST endpoint of INUBIT 8.1 and 9.0 for
operation and administration either reachable through a tool, covered by one, or excluded with a
reason. US1 to US4 came as one increment per story; US5 to US7 come as ten mandates:

- **Coverage list as data** (D-2): a TSV resource lists every documented entry with one state per
  version. It produces `docs/interface-coverage.md`, is checked by tests against everything the
  server can send (FR-003), and gates each tool action at run time. An action is offered for a
  version only once its entries are recorded there (FR-025).
- **9 new tools plus `export_archives` and `find_processes` extended** (D-1, ≤ 10 per FR-006):
  - three reads: `get_server_settings`, `read_users`, `read_model_details`;
  - two operational changes: `operate_server`, `manage_tags`;
  - `transfer_runtime_data`;
  - three administration tools, one per protection: `administer_objects`,
    `change_server_settings`, `administer_users`.
- **REST first** (D-6, D-8): a `RestEndpoint` registry, plus PUT, DELETE and multipart in
  `InubitHttpClient`. StartCLI is used only where REST has no form. Facts `get_health` already reads
  are not read again.
- **StartCLI stdin session for 8.1/9.0** (D-7): generalised from 6.1, for the password commands
  (never on a visible command line) and for batched reads.
- **Protection** (D-12 … D-17):
  - `ChangeGuard` keeps the order of `WriteGuard` and adds the per-group `administration.<area>`
    opt-in (`NOT_CONFIGURED`);
  - `WriteChallengeRegistry` with preview-state comparison and a re-read before sending (FR-017);
  - `ADMINISTRATION` backups in `BackupStore` (FR-018);
  - `OwnAccess` for the login user (FR-019, FR-019b);
  - `ChangeLocks`;
  - audit as for `restart_process`.
- **Inputs from outside the conversation**:
  - upload files only from `uploads.folders`, checked and streamed from one open handle (REST),
    or from a verified private copy (StartCLI), so a swapped file is never sent (D-11);
  - secrets only by `secretEntry` name, in their own namespace of the node's credential store.
    Names that end in a login kind or resolve to any login entry are refused; nodes with an AWS
    source have no secret entries in this feature (D-10).
- **Capabilities per story**: each story adds its own capability (matrix, label, `list_nodes`
  name) with its tool, so `list_nodes` never names a capability whose tool is not delivered yet.
- **Spec corrections from the vendor pages** (spec "Planning"): the run-time data export blocks
  processes and is a change; the archives do not pass through this server; the export filter works on
  user-defined columns; `lls` is excluded.

## Technical Context

**Language/Version**: Java 21 (unchanged; the 020/021 helper stays at `release 17` and is not
touched).

**Primary Dependencies**:

- unchanged: MCP Java SDK, Jackson, logback;
- multipart bodies are built with `java.net.http` and a small `Multipart` body publisher
  (streaming from a file channel);
- XML (license, user list) with the JDK parser and the hardening in `XmlSupport`;
- no new dependency.

**Storage**:

- the coverage list, a classpath resource;
- `ADMINISTRATION` backups in `<home>/.inubit-mcp/<profile>/backups` (existing store, 30-day
  retention);
- audit records in the existing audit log;
- file-producing reads in the caller's folder (`export_archives` rules).

**Testing**:

- JUnit 5, AssertJ;
- WireMock for REST (8.1/9.0 fixtures, now also PUT, DELETE and multipart matching);
- `FakeProcessLauncher` / `ScriptedProcessLauncher` for StartCLI, now with session scripts;
- contract tests per version against recorded, neutralized fixtures (`.origin` for 9.0);
- secret-leak tests per tool that plant known values in every INUBIT answer (SC-005);
- an opt-in `@Tag("live")` `AdministrationLiveTest`, never against production.

**Target Platform**: macOS, Linux, Windows (argument arrays; uploads and links checked with
`NOFOLLOW_LINKS` on every OS).

**Project Type**: single Maven module, shaded JAR.

**Performance Goals**:

- one read call: one REST round trip per REST fact, plus at most one StartCLI run per server (a
  session for batched reads);
- a user page of 25 users: one REST call plus one session;
- every StartCLI run is bounded by `cliTimeout` (reads, simple changes) or `cliExportTimeout`
  (backups, run-time data, imports);
- an upload is limited only by its size limit and the HTTP timeout.

**Constraints**:

- FR-006/SC-007: at most 10 tools; the plan uses 9 new tools and 2 extensions.
- FR-008: reads send only read forms. `CliCommand` and `CliSessionCommand` admit only the options
  the coverage list names (`CliCommandTest`).
- FR-014/SC-003/SC-004: every change goes through `ChangeGuard`; production needs its opt-in;
  `WriteRaceToolsTest` and the new `ChangeToolsProductionRefusalTest` (created in T065) grow by
  every new change tool.
- FR-022/Principle II: no secret in an input, result, argv, environment, log or audit record. The
  `PasswordNeverOnCommandLineTest` inspects every recorded `LaunchSpec`.
- `PackageBoundaryTest`: tools only through `application`, `application` only through ports,
  HTTP only in `adapter/rest`, `Process*` only in `adapter/cli`.
- Customer-neutral artifacts only (`NoCustomerIdentifiersTest`, CONTRIBUTING); no customer or host
  name in commits or PR texts.

**Scale/Scope**:

- 9 new tools, `export_archives` and `find_processes` extended;
- 18 new schemas, and changed schemas for `export_archives`, `find_processes` and `list_nodes`;
- about 70 new production types:
  - domain ≈ 20 (coverage, settings, users, model details, change preview and result, export
    filter, secret rules);
  - application ≈ 22 (services per tool, `ChangeGuard`, `RuntimeReadGuard`, `ChangeLocks`,
    `OwnAccess`, `UploadFiles`, preview-state helpers, audits);
  - adapter ≈ 20 (REST adapters and parsers, StartCLI runners and parsers, session parser,
    `RestEndpoint`, `Multipart`);
  - tools 9;
- ≈ 200 coverage rows.

**Changed**:

- `CliCommand`, `CliSessionCommand`, `CliRunner` (session for 8.1/9.0), `V61SessionParser`
  (generalised), `InubitHttpClient`, all REST adapters (to `RestEndpoint`);
- `Capability`, `CapabilityMatrix`, `NodeOverview`, `VersionGate` (coverage gate);
- `GatewayFactory`, `PortSet`, `RefusingPorts`, `StaleReportingPorts`, `V81Gateway`,
  `AdapterGatewayFactory`;
- `BackupStore` (`ADMINISTRATION`), `ImportService.restore` (accepts it on development nodes);
- `NodeSecrets` (`entry`), `CredentialNames` / `ParameterNames` (entry namespace);
- `PartnerSecretRules` (delegates to `SecretRules`);
- `ExportArchivesTool` and its service;
- `FindProcessesTool`, `DiagnosisService`, `ProcessQuery`/`ProcessInstance`, `QueueLogRowParser`
  and the `find_processes` schemas (`userColumn` from the REST `queueLog` rows, D-21);
- `GroupConfig`, `ProfileConfig`, `Defaults`, `ConfigLoader`, `ConfigValidator`, `ConfigSummary`,
  `EffectiveNodeConfig`;
- `Wiring`;
- docs.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.* Constitution v2.1.0
(re-checked 2026-12-22 for US5 to US7; the later versions add rules for INUBIT 6.1 and
7.4, unverified reads and pinned certificates over StartCLI; US5 to US7 touch none of them).

| Principle | Pre-research | Post-design |
|---|---|---|
| I. Safe by Default | ⚠️ About 60 new changes, some irreversible (deletes, process deletion, license and configuration; tag removal excluded after T055), on operational stages. | ✅ <ul><li>Every change tool is off unless write is enabled for the stage. The administration areas and run-time data each need their own group opt-in, off by default (D-9, D-12). Production needs its opt-in, and `CLIENT` confirmation is refused there.</li><li>All change tools are annotated `destructive`, not idempotent (contracts).</li><li>Every change is previewed and confirmed with a server code (administration and US5 always). The state is re-read before sending, and a change is refused as `CONFLICT` (D-13, D-14).</li><li>A backup is taken before every delete, rename or replace of an exportable object, and nothing is sent if the backup fails (D-15).</li><li>The server's own access is protected (D-16).</li><li>All inputs are validated before any call: schemas, `CliCommand` allowlist, structured filters, upload rules (D-5, D-11). Argument arrays only; nothing reaches a shell.</li><li>Owner-wide tag forms are never admitted (D-18).</li></ul> |
| II. Secrets Stay Out | ⚠️ Password and key commands; configuration, module properties and user records contain secrets. | ✅ <ul><li>Secrets only by `secretEntry` name, in their own namespace, so the login entries cannot be named (D-10).</li><li>StartCLI password commands only in the stdin session, never in argv (D-7). If L-1 fails they are excluded.</li><li>`PUT /keys` gets the key password in the TLS body.</li><li>Configuration, module and user values are masked with the one 018 rule set moved to `SecretRules` (D-19). `ResultMapper` scrubs again, and entry values are registered with `SecretScrubber` first.</li><li>Personal fields are dropped while parsing user listings (FR-011).</li><li>Upload content never enters results, logs or audit (D-11).</li><li>Secret-leak tests per tool.</li></ul> |
| III. Test-First | ✅ | ✅ Every increment starts with failing tests (quickstart table). Safety and scrubbing rules have dedicated tests. Unit tests are offline with fakes and WireMock. Contract tests per version come from recordings. The live test is opt-in and refused on production. |
| IV. Use-Case-Oriented Tools | ⚠️ "All methods" invites one tool per command. | ✅ Nine task tools with `action` enums, one per story and protection, plus one extension. Each has a description, a typed schema and an output shape (contracts). The tool count stays ≤ 10 (FR-006). Every tool states its use case in the spec. |
| V. Adapter Isolation & Version Compatibility | ⚠️ About 200 entries, none recorded yet; 9.0 differs from 8.1 in places (`--who`), and some documented entries are absent on 8.1.17 (`nodeByName`, `fetchXSLT1.0`, T039). | ✅ <ul><li>REST first, StartCLI only without a REST form (D-6).</li><li>New ports behind `GatewayFactory` and `PortSet`; tool logic has no HTTP or process details.</li><li>Version differences live in the coverage list and the adapters, never in tool logic (D-2).</li><li>An entry is offered for a version only after its recording; 6.1 gets nothing new.</li><li>CLI: argument arrays, explicit timeouts, exit code and `n-OK` evaluation, tested parsers. The session form needs L-1.</li></ul> |
| VI. Bounded, Structured Output | ✅ | ✅ Paged lists (`offset`/`nextOffset`, ≤ 25 users, ≤ 100 items); configuration by section; texts ≤ `ItemBounds`; previews list ≤ 50 ids with a count; files through `export_archives`. Errors use `ToolError` with cause and next step. |
| VII. Observability & Auditability | ✅ | ✅ Every change, executed or refused, and the run-time data reads are audited: `REFUSED`, `CHALLENGE_ISSUED`, `PENDING` (forced before sending), then `EXECUTED`, `FAILED` or, for US5 to US7, `UNKNOWN` (D-29). Inputs are sanitized; secret entries appear by name and uploads by path, size and hash (FR-023). |
| Tech constraints: TLS, pins | ✅ | ✅ No certificate pin is changed by this feature (FR-019). `PUT /keys` goes to module keystores only. StartCLI TLS handling (feature 017) is unchanged. |
| Tech constraints: minimal dependencies, single artifact | ✅ | ✅ No new dependency; multipart is built on the JDK HTTP client. |

**Result**: PASS, no deviation. Three items are design weights, not deviations (Complexity
Tracking).

### Decided questions (defaults applied; the merged spec confirms 1 and 3)

1. **US5 changed by the vendor facts** (spec "Planning", D-3, D-4). The run-time data export is a
   change with write enablement and confirmation, and the archives stay on the INUBIT hosts.
   - Default: as written.
   - Alternative: drop US5 from this feature (the flow needs the operator on both hosts anyway).
2. **`get_server_settings` as a new tool** instead of extending `get_health` (D-1).
   - Default: new tool, because `get_health` stays fast and needs no admin role.
   - Alternative: an `includeSettings` flag on `get_health`, saving one tool.
3. **Version deletions** (`DELETE /diagrams/{name}/version/{n}`, `/modules/{id}/version/{n}`) are
   offered within `deleteWorkflow` / `deleteModule` (D-24).
   - Default: offered, under the objects opt-in and with a backup.
   - Alternative: excluded.
4. **Source of the `find_processes` `userColumn` values** (D-21, research "Decided after T039"):
   decided and applied (owner, 2026-11-14): the REST `queueLog` field `userDefined<i>` of the
   rows `find_processes` already reads (REST first, D-6), not a StartCLI `ps -u` run.

## Project Structure

### Documentation (this feature)

```text
specs/022-full-interface-coverage/
├── plan.md
├── research.md                 # D-1…D-34, live checks L-1…L-36
├── live-checks.md              # command sets LS-1…LS-9 for US5 to US7 (Owner actions)
├── data-model.md
├── quickstart.md               # offline table per increment, live checks, smoke, validation record
├── contracts/
│   ├── mcp-tools-delta.md
│   ├── configuration-delta.md
│   └── coverage-list.md
├── checklists/requirements.md
├── reviews/                    # spec, plan and implementation reviews
└── tasks.md                    # /speckit-tasks
```

### Source Code (repository root)

```text
src/main/java/de/dadecker/inubit/mcp/
├── config/              # AdministrationConfig, UploadsConfig (new); GroupConfig, ProfileConfig, Defaults,
│                        # ConfigLoader, ConfigValidator, ConfigSummary, EffectiveNodeConfig,
│                        # CredentialNames/ParameterNames (entry namespace)
├── domain/model/        # InterfaceCoverage, CoverageEntry, CoverageState, SecretRules, ServerSettings,
│                        # ConfigurationView, UserFacts, PersonalField, LoginEntry, Message*, ModuleDetail,
│                        # LibraryEntry, ChangePreview, ChangeResult, InubitRefusal, ExportCondition,
│                        # ExportFilter, Runtime* (new; ProcessMetadata, IsConnectorCheck after L-19/L-20);
│                        # Capability, CapabilityMatrix, ProcessQuery and ProcessInstance (`userColumn`)
├── domain/port/         # ServerSettingsPort, UserDirectoryPort, ModelDetailPort, ServerOperationPort,
│                        # TagAdministrationPort, RuntimeTransferPort, ObjectAdministrationPort,
│                        # SettingsAdministrationPort, UserAdministrationPort (new); Gateway, GatewayFactory
├── application/         # ServerSettingsService, UserReadService, ModelDetailService, ServerOperationService,
│                        # TagAdministrationService, RuntimeTransferService, ObjectAdministrationService,
│                        # SettingsAdministrationService, UserAdministrationService, ChangeGuard,
│                        # RuntimeReadGuard, ChangeLocks, ChangeChallenges, OwnAccess, UserImportCheck,
│                        # UploadFiles, ActionSpec, ActionCatalog, ChangeAudit, AdministrationBackups,
│                        # SendFailure (new); BackupStore, ImportService (restore), VersionGate, NodeOverview,
│                        # ExportArchives service
├── adapter/             # PortSet, V81PortSet, V81Gateway, AdapterGatewayFactory, StaleReportingPorts,
│                        # RefusingPorts, NodeSecrets (entry)
├── adapter/rest/        # RestEndpoint, Multipart, ResponseData (new); InubitHttpClient (put, delete, multipart)
├── adapter/rest/v81/    # V81SettingsAdapter, V81UserAdapter, V81ModelDetailAdapter,
│                        # V81ObjectAdministrationAdapter, V81LibraryAdministrationAdapter,
│                        # V81SettingsAdministrationAdapter, V81UserAdministrationAdapter + parsers
│                        # (LicenseXmlParser, ConfigurationJsonParser, UserListXmlParser,
│                        # ModuleDetailXmlParser, JsonLeafMasker) (new); ProcessMetadataParser and
│                        # IsConnectorCheckParser after L-19/L-20; QueueLogRowParser (`userDefined<i>`)
├── adapter/cli/         # CliCommand (+commands), CliSessionCommand (version-neutral), CliRunner,
│                        # CliSessionParser (from V61SessionParser), CliOutputClassifier (new forms)
├── adapter/cli/admin/   # new: CliSettingsRunner, CliUserRunner, CliOperationRunner, CliTagAdminRunner,
│                        # CliRuntimeTransferRunner, CliLibraryRunner, CliObjectRunner,
│                        # CliUserAdministrationRunner + parsers (Threads, Privileged, UserImportFile,
│                        # DbTolerance, Finger, UserGroups, Who, MsgList, LibraryList,
│                        # RuntimeExportAnswer, BlockedList)
├── adapter/archive/v81/ # PartnerSecretRules delegates to SecretRules
├── mcp/tools/           # GetServerSettingsTool, ReadUsersTool, ReadModelDetailsTool, OperateServerTool,
│                        # ManageTagsTool, TransferRuntimeDataTool, AdministerObjectsTool,
│                        # ChangeServerSettingsTool, AdministerUsersTool (new); ExportArchivesTool,
│                        # FindProcessesTool
└── Wiring.java          # services, ports, announcement conditions
src/main/resources/coverage/interface-coverage.tsv (new)
src/main/resources/schemas/<9 new tools>.{input,output}.json, export_archives.input.json,
    find_processes.{input,output}.json, list_nodes.output.json
src/test/java/…          # tests per quickstart; live/AdministrationLiveTest
src/test/resources/fixtures/{v8_1,v9_0}/{cli,rest}/   # admin-* cases, .origin for 9.0
docs/interface-coverage.md (generated), docs/tools.md, docs/setup.md, docs/research/inubit-interfaces.md,
docs/backlog.md (entry removed at the end), docs/live-tests.md, README.md, SECURITY.md, CHANGELOG.md
```

**Structure Decision**: the same single module. US1 to US4 were increments 1 to 4; US5 to US7 are the
mandates A to J (next section). Each ends with a green
`mvn -o -q clean verify`, a review, and a pull request to `main` (D-27). For US5 to
US7 the live set comes first in its mandate; a mandate can still merge with rows `planned` when a check
could not be run, with the action not offered, as FR-004 allows.

1. **Increment 1 – US1 + coverage foundation**:
   - `RestEndpoint` and the move of every adapter to it (no behaviour change, existing tests
     green);
   - the coverage list with all ≈ 200 rows (existing entries `reachable`, new ones `planned`,
     exclusions with reason), `InterfaceCoverage`, the coverage gate in `VersionGate`, the docs
     page and its tests;
   - the version-neutral session (`CliSessionCommand`, `CliSessionParser`);
   - `SecretRules` extracted (018 tests unchanged);
   - `get_server_settings` (license XML, configuration JSON, threads, privileged, DB tolerance,
     date);
   - L-1, L-5, L-11 (read part) recordings.
2. **Increment 2 – US2**: `read_users` (REST list without personal fields, session per page,
   logins, messages); L-6, L-17.
3. **Increment 3 – US3** (after the 8.1 recording T039, research D-21):
   - `read_model_details` with `module` (XML, by `moduleId`) and `libraries`; `metadata` and
     `checkIsConnector` stay planned (L-19, L-20, owner decision 2026-11-14);
   - the `export_archives` `content` forms `ownerWithoutGroups` (technical workflows only) and
     `metadata` (registry);
     `xslt10Report` dropped (L-7: `fetchXSLT1.0` not found on 8.1.17);
   - `find_processes` `userColumn` from the REST `queueLog` field `userDefined<i>` (`ps -u`
     covered, L-8);
   - the PR delivers 8.1; 9.0 stays "not yet verified" (`waits` `9.0-followup`) and follows in a
     separate 9.0 PR (T039a, T046a, T047a), as for US1 and US2, with T046b and T046c only where
     L-19 or L-20 record a working form (T046d is closed: no `fetchXSLT1.0` on 9.0.10); L-21 is recorded in T082 (US6), after the
     test upload.
4. **Increment 4 – US4**:
   - `ChangeGuard`, `ChangeLocks`, `ChangePreview`/`ChangeResult`, `ChangeAudit`, preview-state
     helpers, `BackupStore.Kind.ADMINISTRATION` (tag lists removed after T055, research D-15);
   - `operate_server` and `manage_tags`;
   - `CliCommand` `trace on|off|-l`, `maintenance`, `triggerMidnightTask` (`debug` removed
     after T054: excluded, research D-2),
     `processdelete error`, the new `tag` options;
   - L-2, L-3, L-4 (approved).

Docs (`docs/tools.md`, `docs/setup.md`, the research note, `CHANGELOG.md`, the generated coverage
page) change in the increment or mandate that changes behaviour (FR-027).

## Mandates

Cut as task ranges of tasks.md, pinned to the merged spec `4b4b97acc67576e5644ba31b5bc16951fbda72bd`;
mandate A from T070 on is pinned to the merge commit of the amendment IMC-69 (named on its card), which includes the
amendment IMC-64.
Accountable human for all: Daniel Decker (Product Engineer).

| Mandate | Tasks | Spec scope | First step (Owner action) | Requires | Risk |
|---|---|---|---|---|---|
| **A – run-time data transfer** (IMC-3) | T067–T074 | US5 AS1, AS2, AS5–AS13 (AS3 and AS4 removed, IMC-64); FR-016a; FR-014–FR-017, FR-020, FR-023–FR-026 for US5 | LS-1 | – | high |
| **B – uploads, secret entries, REST writes** (IMC-52) | T075–T078a | FR-021, FR-022 (inputs; no scenario of its own) | – | A | high |
| **C – objects** (IMC-4) | T079–T081c | US6 AS1, AS2, AS9, AS10, AS12, AS16, AS17; FR-018 | LS-2 | B | high |
| **D – libraries, plug-ins, EDI rules, keys** (IMC-53) | T082–T086 | US6 AS3, AS4, AS8, AS14, AS15, AS20; FR-017, FR-018, FR-022 | LS-3 | C | high |
| **E – server settings** (IMC-54) | T087–T091 | US6 AS5–AS7, AS11, AS13, AS18, AS19, AS21; FR-019, FR-020, FR-022 | LS-4 | D | high |
| **F – users, groups, roles, passwords** (IMC-5) | T092–T098b | US7 AS1–AS5, AS9, AS10, AS14; FR-018, FR-019, FR-022 | LS-5 | E | critical |
| **G – user imports and directory** (IMC-55) | T099–T100c | US7 AS6, AS7, AS11–AS13; FR-017, FR-019b, FR-024 | LS-6 | F | critical |
| **H – messages** (IMC-56) | T101–T102b | US7 AS8; US2 AS6; FR-008, FR-017, FR-020 | LS-7 | G | high |
| **I – INUBIT 9.0** (IMC-57) | T054a, T066a, T103, T103b–T103d | FR-025, FR-026 on 9.0 for US4 to US7 | LS-8 | H | critical |
| **J – completion** (IMC-58) | T103a, T046b, T046c, T104–T107 | FR-002, FR-027; SC-001–SC-009 | LS-9 | I | high |

**Why a chain.** All mandates extend the same registries (list below), so two at a time would collide on
every one of them. Changing these registries first in a contract mandate was rejected: it would announce
capabilities and ports without a user, and each mandate would still edit `CliCommand`, the coverage list
and `docs/tools.md`. The logical needs are smaller than the chain: C needs A and B; D needs C; E needs B;
F needs B, C and T087a of E; G and H need F. If a live set is late, the order of D, E and F may change by moving the
`requires` link (T087a then goes with the first of E and F, and with it, if F comes first, its files `CliSettingsRunner`,
`CliTagAdminRunner`, `CliSessionParser` and `CliSessionParserTest` go to the touch set of F, `CliUserRunner` is in it already);
the touch sets stay sequential. The live sets themselves
can run early, in any order.

**Autonomy** (all): autonomous within the touch set, with offline tests; no contact to an INUBIT server
or a real StartCLI except the approved commands of the named live set. A change of the spec, of the
architecture or of a tool contract beyond `contracts/` needs a Question card. Not night-ready (P2-22).

**Risk** (P2-22, the highest factor wins; IMC-1 names no preliminary class, IMC-2 was `high`):

| Factor | A–E, H, J | F, G, I |
|---|---|---|
| Reversibility | high: the code is reverted by redeploy, but a released tool deletes or changes objects on INUBIT servers; every area is off by default | the same |
| Data | low to medium: backups and audit records | **critical: personal data** (user records) |
| Contracts | high: new tools and actions for every MCP client | high |
| Security | high: write paths, uploads, secrets | high: accounts, passwords |
| Blast radius | medium: one system, shared registries | medium |
| Verification | high: key behaviour only checkable in the live sets, with the operator | high |

I is `critical` because it offers the user administration of F and G on 9.0. J has no write path of its own; it is `high` because it decides the final state of every coverage row.

**Known unknowns** are the checks of the live sets, each with its fallback in `live-checks.md`. L-10 (where an
import reads the archive from) changed the spec and is settled by IMC-64; what an archive holds with `--excludeModel`,
also seen in LS-1, is settled by IMC-69. Two more can change the spec and then lead to a
Question card: L-11 (whether a partial configuration changes other settings) and L-33 (whether a message text can be passed
unchanged). L-30 to L-32 (whether INUBIT lists groups, roles and additional groups) decide which user
actions of F and G exist at all (D-32), and L-35 (whether a later StartCLI run still lists a message) decides about the
message views and deletions of H (D-20). L-36 (whether `--who` lists a Workbench login by its INUBIT login) decides on
each version whether `sendMessage` is offered: on 8.1 in H, on 9.0 in I (D-34). If a check is answered with yes only on
9.0, the action is missing after A to H, and a Question card decides before I works on it (T103); that card blocks J.

### Touch sets

`M` = `src/main/java/de/dadecker/inubit/mcp`, `T` = `src/test/java/de/dadecker/inubit/mcp`, `R` =
`src/main/resources`, `X` = `src/test/resources`, `S` = `specs/022-full-interface-coverage`.

**Shared hotspots**, one by one. Group `base` belongs to every mandate; the others are named per mandate:

```yaml
base:
  - M/adapter/cli/CliCommand.java
  - M/Wiring.java
  - M/domain/model/CapabilityMatrix.java
  - R/coverage/interface-coverage.tsv
  - T/adapter/cli/{CliCommandTest,UnlistedReadCommand,UnlistedSessionCommand,UnlistedTagCommand,UnlistedWriteCommand}.java
  - T/architecture/InterfaceCoverageCheckTest.java
  - T/domain/model/CapabilityMatrixTest.java
  - T/ToolAnnouncementTest.java
  - T/testing/**
  - X/fixtures/v8_1/cli/README.md
  - docs/interface-coverage.md
  - docs/tools.md
  - docs/setup.md
  - docs/backlog.md
  - docs/research/inubit-interfaces.md
  - CHANGELOG.md
  - SECURITY.md
  - S/research.md
  - S/tasks.md
  - S/quickstart.md
  - S/reviews/implementation.md
port:
  - M/domain/port/{Gateway,GatewayFactory}.java
  - M/adapter/{AdapterGatewayFactory,PortSet,V81PortSet,V81Gateway,RefusingPorts,StaleReportingPorts}.java
  - M/adapter/cli/v61/V61PortSet.java
  - M/adapter/cli/v74/V74PortSet.java
  - T/{WiringAuditTest,TestWiring}.java
  - T/adapter/{StaleReportingPortsTest,StaleReportingTestPorts,RefusingPortsTest,AdapterGatewayFactoryTest}.java
  - T/domain/port/PortsTest.java
capability:
  - M/domain/model/Capability.java
  - M/application/{NodeOverview,VersionGate}.java
  - M/config/ConfigSummary.java
  - R/schemas/list_nodes.output.json
  - T/mcp/tools/ListNodesToolTest.java
  - T/domain/model/WritePermitTest.java
  - T/application/{CapabilityExtensionTest,VersionGateTest,VersionLineRegressionTest,V74RefusalTest}.java
  - T/config/ConfigSummaryTest.java
  - T/MainTest.java
tool:
  - M/application/{ActionCatalog,ActionSpec}.java
  - T/mcp/{ToolHintsTest,SchemaResourcesTest,ProcessControlToolsTest,TerminologyRenderingTest}.java
  - T/application/{WriteRaceToolsTest,ChangeToolsProductionRefusalTest}.java
  - T/application/Fake*.java
  - T/architecture/TemplateGrammarTest.java
  - T/config/{ServerLogDocsTest,QueueEntryDocsTest,NodeToolsDocsTest}.java
  - T/mcp/tools/{ArchiveToolReferenceTest,DevelopmentToolsReferenceTest,KnowledgeToolsReferenceTest,ArtifactToolsReferenceTest}.java
config:
  - M/config/{GroupConfig,ProfileConfig,Defaults,ConfigLoader,ConfigValidator,ConfigSummary,EffectiveNodeConfig}.java
  - T/config/{ConfigLoaderTest,ConfigValidatorTest,ConfigSummaryTest,EffectiveNodeConfigTest}.java
  - T/MainTest.java
rest:
  - M/adapter/rest/{RestEndpoint,InubitHttpClient}.java
  - T/adapter/rest/{RestEndpointTest,InubitHttpClientTest,InubitHttpClientAcceptTest}.java
```

**Per mandate**, in addition to `base`:

```yaml
A:
  shared: [port, capability, tool, config]
  without: [T/testing/**, T/application/Fake*.java]   # see "Globs of mandate A"
  modules:
    - M/config/AdministrationConfig.java
    - M/mcp/tools/{ListNodesTool,TransferRuntimeDataTool}.java
    - M/domain/model/{ChangeOutcome,AuditOutcome,CoverageEntry,InubitRefusal,ExportCondition,ExportFilter,RuntimeExport,BlockedProcess,NodeSummary,NotConnectedException}.java
    - M/domain/port/RuntimeTransferPort.java
    - M/application/{ChangeAudit,SendFailure,RuntimeReadGuard,RuntimeTransferService}.java
    - M/adapter/{V81RuntimeTransferAdapter,CredentialGuard}.java
    - M/adapter/cli/CliConcurrencyLimiter.java
    - M/adapter/rest/InubitHttpClient.java
    - M/adapter/cli/admin/{CliRuntimeTransferRunner,RuntimeExportAnswerParser,BlockedListParser}.java
    - T/domain/model/{ChangeRecordsTest,InterfaceCoverageTest,InubitRefusalTest,ExportFilterTest,ToolErrorExceptionTest}.java
    - T/application/{ChangeAuditTest,SendFailureTest,RuntimeReadGuardTest,RuntimeTransferReadTest,RuntimeTransferServiceTest,FakeRuntimeTransfer}.java
    - T/adapter/{RuntimeTransferV81ContractTest,TestNodeConfig,CredentialGuardTest}.java
    - T/adapter/cli/{CliConcurrencyLimiterTest,CliTraceRunnerTest,StartCliPinProbeTest,UnlistedRuntimeDataCommand}.java
    - T/live/{LiveTarget,RuntimeDataLiveTest,ServerLogLiveTestSupport}.java
    - T/adapter/rest/InubitHttpClientTest.java
    - T/adapter/cli/admin/{CliRuntimeTransferRunnerTest,RuntimeExportAnswerParserTest,BlockedListParserTest,CliSettingsRunnerTest}.java
    - T/mcp/tools/TransferRuntimeDataToolTest.java
    - T/security/RuntimeTransferSecretLeakTest.java
  contracts: [R/schemas/transfer_runtime_data.input.json, R/schemas/transfer_runtime_data.output.json]
  data: [X/fixtures/v8_1/cli/admin-runtime-*]
  other: [docs/live-tests.md, docs/migration-001-to-002.md]
  environments: [8.1 test server (LS-1)]
B:
  shared: [config, rest]
  modules:
    - M/config/{UploadsConfig,CredentialNames}.java
    - M/domain/model/SecretEntryName.java
    - M/domain/port/SecretEntryPort.java
    - M/application/{UploadFiles,UploadFile,UploadType,PrivateUploadCopy}.java
    - M/adapter/NodeSecrets.java
    - M/adapter/rest/{Multipart,ResponseData}.java
    - T/config/UploadsConfigTest.java
    - T/domain/model/SecretEntryNameTest.java
    - T/application/UploadFilesTest.java
    - T/adapter/NodeSecretsEntryTest.java
    - T/adapter/rest/{InubitHttpClientWriteTest,ResponseDataTest}.java
  contracts: []
  data: []
  environments: []
C:
  shared: [port, capability, tool, rest]
  modules:
    - M/domain/model/RenameRequest.java
    - M/domain/port/ObjectAdministrationPort.java
    - M/application/{AdministrationBackups,BackupStore,ImportService,RawOutputReport,ObjectAdministrationService}.java
    - M/adapter/rest/v81/V81ObjectAdministrationAdapter.java
    - M/adapter/cli/admin/CliObjectRunner.java
    - M/mcp/tools/AdministerObjectsTool.java
    - T/domain/model/RenameRequestTest.java
    - T/application/{AdministrationBackupsTest,RestoreBackupAdministrationTest,ObjectAdministrationServiceTest}.java
    - T/adapter/ObjectsV81ContractTest.java
    - T/adapter/rest/v81/V81ObjectAdministrationAdapterTest.java
    - T/adapter/cli/admin/**
    - T/mcp/tools/AdministerObjectsToolTest.java
    - T/security/AdministrationSecretLeakTest.java
  contracts: [R/schemas/administer_objects.input.json, R/schemas/administer_objects.output.json]
  data: [X/fixtures/v8_1/cli/admin-objects-*, X/fixtures/v8_1/rest/admin-objects-*, X/fixtures/v8_1/rest/admin-model-isconnector*]
  environments: [8.1 test server (LS-2)]
D:
  shared: [port, tool, rest]
  modules:
    - M/domain/model/AdministrationInputs.java
    - M/domain/port/LibraryAdministrationPort.java
    - M/application/{LibraryAdministrationService,AdministrationBackups,ModelDetailService}.java
    - M/adapter/rest/v81/V81LibraryAdministrationAdapter.java
    - M/adapter/cli/admin/{CliLibraryRunner,LibraryListParser}.java
    - M/mcp/tools/{AdministerObjectsTool,ReadModelDetailsTool}.java
    - T/domain/model/AdministrationInputsTest.java
    - T/application/LibraryAdministrationServiceTest.java
    - T/adapter/LibrariesV81ContractTest.java
    - T/adapter/rest/v81/V81LibraryAdministrationAdapterTest.java
    - T/adapter/cli/admin/**
    - T/mcp/tools/{AdministerObjectsToolTest,ReadModelDetailsToolTest}.java
    - T/security/AdministrationSecretLeakTest.java
  contracts: [R/schemas/administer_objects.input.json, R/schemas/administer_objects.output.json]
  data: [X/fixtures/v8_1/cli/admin-libraries-*, X/fixtures/v8_1/rest/admin-libraries-*]
  environments: [8.1 test server (LS-3)]
E:
  shared: [port, capability, tool, rest]
  modules:
    - M/domain/model/{ProtectedSettings,ConfigurationChange,ConfigurationLeaf,DbToleranceChange}.java
    - M/domain/port/SettingsAdministrationPort.java
    - M/application/SettingsAdministrationService.java
    - M/adapter/rest/v81/{V81SettingsAdministrationAdapter,ConfigurationPatch,ConfigurationJsonParser}.java
    - M/adapter/cli/CliSessionParser.java
    - M/adapter/cli/admin/{CliSettingsRunner,CliUserRunner,CliTagAdminRunner}.java
    - M/mcp/tools/ChangeServerSettingsTool.java
    - T/domain/model/{ProtectedSettingsTest,DbToleranceChangeTest}.java
    - T/application/{SettingsAdministrationServiceTest,ConfigurationChangeTest}.java
    - T/adapter/SettingsChangeV81ContractTest.java
    - T/adapter/rest/v81/{V81SettingsAdministrationAdapterTest,ConfigurationPatchTest}.java
    - T/adapter/cli/CliSessionParserTest.java
    - T/adapter/cli/admin/**
    - T/mcp/tools/ChangeServerSettingsToolTest.java
    - T/security/AdministrationSecretLeakTest.java
  contracts: [R/schemas/change_server_settings.input.json, R/schemas/change_server_settings.output.json]
  data: [X/fixtures/v8_1/cli/admin-settings-change-*, X/fixtures/v8_1/rest/admin-settings-change-*]
  environments: [8.1 test server (LS-4)]
F:
  shared: [port, capability, tool, rest]
  modules:
    - M/domain/model/AdministrationInputs.java
    - M/domain/port/UserAdministrationPort.java
    - M/application/{OwnAccess,UserAdministrationService,AdministrationBackups}.java
    - M/adapter/cli/{CliSessionCommand,CliRunner}.java
    - M/adapter/cli/admin/{CliUserRunner,CliUserAdministrationRunner}.java
    - M/adapter/rest/v81/V81UserAdministrationAdapter.java
    - M/mcp/tools/AdministerUsersTool.java
    - T/domain/model/AdministrationInputsTest.java
    - T/application/{OwnAccessTest,UserAdministrationServiceTest,UserDeletionServiceTest,UserPasswordServiceTest,AdministrationBackupsTest}.java
    - T/adapter/UserAdminV81ContractTest.java
    - T/adapter/cli/{CliSessionCommandTest,CliRunnerSessionTest}.java
    - T/adapter/cli/admin/**
    - T/adapter/rest/v81/V81UserAdministrationAdapterTest.java
    - T/mcp/tools/AdministerUsersToolTest.java
    - T/security/{PasswordNeverOnCommandLineTest,UserAdminSecretLeakTest}.java
  contracts: [R/schemas/administer_users.input.json, R/schemas/administer_users.output.json]
  data: [X/fixtures/v8_1/cli/admin-users-change-*, X/fixtures/v8_1/rest/admin-users-change-*]
  environments: [8.1 test server (LS-5)]
G:
  shared: [port, tool]
  modules:
    - M/domain/port/{UserAdministrationPort,UserImportFilePort}.java
    - M/application/{UserImportCheck,UserImportService,RawOutputReport}.java
    - M/adapter/archive/v81/UserImportFileParser.java
    - M/adapter/cli/admin/{CliUserAdministrationRunner,UserImportAnswerParser}.java
    - M/mcp/tools/AdministerUsersTool.java
    - T/application/{UserImportCheckTest,UserImportServiceTest,DirectorySyncServiceTest}.java
    - T/adapter/UserImportV81ContractTest.java
    - T/adapter/archive/v81/UserImportFileParserTest.java
    - T/adapter/cli/admin/**
    - T/mcp/tools/AdministerUsersToolTest.java
    - T/security/UserAdminSecretLeakTest.java
  contracts: [R/schemas/administer_users.input.json, R/schemas/administer_users.output.json]
  data: [X/fixtures/v8_1/cli/admin-users-import-*]
  environments: [8.1 test server (LS-6)]
H:
  shared: [port, tool]
  modules:
    - M/domain/model/MessageRequest.java
    - M/domain/port/{UserAdministrationPort,UserDirectoryPort}.java
    - M/application/{UserMessageService,UserReadService}.java
    - M/adapter/cli/CliSessionCommand.java
    - M/adapter/cli/admin/{CliUserAdministrationRunner,CliUserRunner,MessageListParser,WhoParser}.java
    - M/mcp/tools/{AdministerUsersTool,ReadUsersTool}.java
    - T/application/{UserMessageServiceTest,UserReadServiceTest}.java
    - T/adapter/MessagesV81ContractTest.java
    - T/adapter/cli/CliSessionCommandTest.java
    - T/adapter/cli/admin/**
    - T/mcp/tools/{AdministerUsersToolTest,ReadUsersToolTest,ReadUsersOutputSchemaTest}.java
    - T/security/{UserAdminSecretLeakTest,ReadUsersSecretLeakTest}.java
  contracts: [R/schemas/administer_users.input.json, R/schemas/administer_users.output.json, R/schemas/read_users.input.json, R/schemas/read_users.output.json]
  data: [X/fixtures/v8_1/cli/admin-messages-*]
  environments: [8.1 test server (LS-7)]
I:
  shared: [port, capability]
  modules:
    - M/application/{UserMessageService,UserReadService}.java
    - M/adapter/cli/{CliSessionCommand,CliSessionParser}.java
    - M/adapter/cli/admin/**
    - M/adapter/archive/v81/UserImportFileParser.java
    - M/adapter/rest/v81/**
    - M/mcp/tools/{OperateServerTool,TransferRuntimeDataTool,AdministerObjectsTool,ChangeServerSettingsTool,AdministerUsersTool,ReadUsersTool,ReadModelDetailsTool}.java
    - T/application/{UserMessageServiceTest,UserReadServiceTest}.java
    - T/adapter/**
    - T/mcp/tools/{OperateServerToolTest,TransferRuntimeDataToolTest,AdministerObjectsToolTest,ChangeServerSettingsToolTest,AdministerUsersToolTest,ReadUsersToolTest,ReadModelDetailsToolTest}.java
    - T/tools/**
  contracts: []
  data: [X/fixtures/v9_0/cli/admin-*, X/fixtures/v9_0/rest/admin-*, 'X/fixtures/v9_0/{README.md,NOT_RECORDABLE.txt}']
  environments: [9.0 test server (LS-8)]
J:
  shared: [port, capability, tool]
  modules:
    - M/domain/model/{ProcessMetadata,IsConnectorCheck}.java
    - M/domain/port/ModelDetailPort.java
    - M/application/ModelDetailService.java
    - M/adapter/rest/v81/**
    - M/adapter/rest/RestEndpoint.java
    - M/adapter/cli/admin/{ActiveTagParser,CliTagAdminRunner}.java
    - M/mcp/tools/ReadModelDetailsTool.java
    - T/adapter/**
    - T/application/**
    - T/mcp/tools/**
    - T/security/ModelDetailsSecretLeakTest.java
    - T/live/AdministrationLiveTest.java
  contracts: [R/schemas/read_model_details.input.json, R/schemas/read_model_details.output.json]
  data: [X/fixtures/v8_1/**, X/fixtures/v9_0/**]
  other: [README.md, docs/live-tests.md]
  environments: [8.1 and 9.0 test servers (LS-9)]
```

**Globs of mandate A** (IMC-69 run, APEX decisions/0031). `without` takes a glob of a shared group out for this mandate only;
the shared groups stay as they are for B to J.

- `T/testing/**`: dropped. No task T070 to T074 names a file there. US4 (c98bd7e3) used the same recipes for two new
  capabilities and tools and only moved `RecordingAuditPort` there; it changed no existing helper.
- `T/application/Fake*.java`: replaced by the one new double, `FakeRuntimeTransfer` (T072).
- `T/adapter/cli/admin/**`: replaced by the tests of the three new classes of T071 and `CliSettingsRunnerTest`, which
  T067 changed.
- `X/fixtures/v8_1/cli/admin-runtime-*` stays a glob: the prefix belongs to this mandate alone (LS-1, one file per stream
  of each recorded case).

**Across Intents.** IMC-12 changes `CliUserRunner` and `CliSettingsRunner` (T087a, mandate E); whichever comes first
makes the other's part void. The mandates of IMC-15 and IMC-34 must be compared with these touch sets when
A is claimed (shared test support, `ImportService.java`, `docs/tools.md`, `CHANGELOG.md`).

### Touch points with other work

- **021** (`trace --download`, `CliTraceRunner`, `ClientHelper`): `trace` keeps `--download` as
  its own builder path; the switches `on|off|-l` are separate options. The helper is not touched.
- **020** (`unsupported.*` pattern, `SecretTextMasker`): the `administration` block follows the
  same config pattern.
- **018** (`PartnerSecretRules`): the rules move to `SecretRules` without behaviour change; the
  018 tests are the guard.
- **015** (`export_archives`): extended with `content`; the default behaviour, folder rules and
  production opt-in are unchanged (`ArchiveToolReferenceTest`).
- **012** (6.1 session): `CliSessionCommand` and the session parser are generalised; the 6.1
  fixtures and tests stay unchanged.
- **010/011** (secret sources) and **017** (clients): reused; secret entries get a namespace of
  their own.
- **004/005** (`BackupStore`, `restore_backup`): new manifest kind; the restore rules for nodes are
  unchanged.

## Complexity Tracking

No constitution deviation. Three design weights:

| Item | Why needed | Simpler alternative rejected because |
|---|---|---|
| Coverage list as runtime data that gates actions (D-2) | FR-001/FR-003/FR-025 need one source for docs, tests and the "only after recording" rule across ≈ 200 entries | a Markdown table cannot gate actions and drifts; one `Capability` per action makes the matrix and `list_nodes` unreadable |
| StartCLI stdin session on 8.1/9.0 (D-7) | Principle II forbids secrets on a visible command line, and user pages need one JVM start, not 25 | `--execCommand` exposes passwords; `--encryptedPassword` needs `--encryptString` with the clear value on a command line |
| Action enums in nine tools instead of one tool per area or command (D-1) | FR-006 caps tools at 10; Principle IV wants tools per task | one tool per command (≈ 60) degrades tool selection; one tool per opt-in area alone would mix US4 operations into administration and break FR-006's "one story per tool" |