# Feature Specification: Full Coverage of the StartCLI and REST Interfaces

**Feature Branch**: `022-full-interface-coverage`

**Created**: 2026-11-12

**Status**: Draft

## Clarifications

### Session 2026-11-12

- The owner decided: "all" means the functions for operation and administration. The portal
  functions (Tasks, Webapps, Reports, process documentation) are not part of the feature; they
  are entered in the coverage list as excluded.
- The owner decided: this is one feature that delivers all areas, story by story in the order of
  the priorities.
- The owner decided: a new password or key password comes from a named entry of a configured
  secret source. A tool takes the name of the entry, never the value.
- Decisions taken by the creator (owner may override): every user story is mergeable and
  releasable on its own, through its own pull request from the feature branch, so that reading is
  available before the changes are finished; the administrative areas each need their own opt-in
  per stage in addition to the write enablement (FR-016); a command that can take its secret only
  on a command line visible to other processes is excluded (FR-022).

### Spec review round 1, 2026-11-12

Decisions taken by the creator (owner may override):

- Every entry of the Background table belongs to exactly one user story; entries no story covered
  were assigned to one.
- The tool limit is a total of 10 new tools; each serves exactly one user story (FR-006).
- Where REST and StartCLI offer the same function for a version, REST is used (constitution,
  Principle V); facts that `get_health` already returns are not read again (FR-002).
- A bulk change re-reads its set right before sending and is refused with a new preview if the
  set changed (FR-017).
- The run-time data export does not change the source; it is governed like `export_archives`
  plus the run-time data opt-in, not by the write enablement (FR-016a). If a check on a test
  system shows that it changes the source, it becomes a write under FR-014.
- Filters are structured fields, never a raw expression (FR-020).
- Upload files come only from folders listed in a new profile setting, empty by default, with a
  size limit per file type (FR-021).
- `PUT /keys` deploys keys to a module keystore, not to the server's own TLS certificate; the
  certificate pin of feature 006 is not touched by this feature (FR-019).
- The administrative areas always use the server-side preview, even where a stage uses
  `write.confirmation: CLIENT` (FR-015).

Owner's answers after review round 1:

- Tags on operational stages get a tool of their own with write enablement and production opt-in;
  every tag operation names an explicit diagram group or repository path, and the owner-wide
  forms are excluded (FR-019a). `tag_artifacts` stays as it is.
- File-based user, group and role imports are refused when the file contains the server's login
  user, its group or its role; a directory synchronisation is allowed only when the login user is
  an internal user of INUBIT (FR-019b).

### Spec review round 2, 2026-11-12

Facts from the project's own spike (`docs/research/spike-development-deployment.md`) applied to
the owner's tag decision; decisions taken by the creator (owner may override):

- `--tagSetActive` sets the *active tag of a user*, not the active version of a workflow; the
  tag scenarios say so. `--tagDiagram` is ignored by INUBIT, `--tagWorkflowGroupExclude` is an
  owner-wide form, and tag removal (`--tagDelete`, `--tagRemove`) was seen working only
  owner-wide: the first two are excluded; removal is offered only if a check on a test system
  shows that INUBIT limits it to the named diagram group or repository path (FR-019a).
- All tag operations belong to User Story 4 and one tool, protected as the owner decided (write
  enablement and production opt-in), without an administration opt-in.
- Every write entry names its protection in the Background table; the administration opt-ins
  have a fixed list of entries (FR-016).
- Rename, metadata import and keystore deployment take a backup first (FR-018); EDI rule files
  are repository files and are backed up as such.

### Planning, 2026-11-12

Facts from the vendor pages, found while planning; decisions taken by the creator (owner may
override), details in `research.md` (D-3, D-4, D-5):

- `process export` blocks the exported processes on the source until they are resumed or deleted
  ("Processes, whose run time data are marked for exporting are blocked"). Under FR-016a's own
  rule the export is therefore a change under FR-014 with the run-time data opt-in.
- The run-time data archive is written on the INUBIT host (its `ibis_data/backup` folder), and
  `process import` and `process validateExport` read an archive by a path on the INUBIT host. The
  server cannot move a file between INUBIT hosts; the archive is named by its file name in the
  backup folder of the server, and the operator moves it. Upload folders do not apply to it.
- The export filter works on the user-defined Queue Manager columns (`<column>=<value>`,
  `<column> in (…)`, joined by `AND`), not on workflow and tag; `inFile` and
  `--filterProcessIds` read a file on the INUBIT host and are not offered.
- `lls` lists the local directory of the StartCLI client, which is the MCP server's own machine,
  not the server's log files; it is excluded.

### Live recording T039, 2026-11-14

Facts from the 8.1 recordings of User Story 3 and the owner's decisions, details in `research.md`
("Live recording T039", "Decided after T039", D-21):

- The owner decided: the user-defined Queue Manager columns of `ps -u` are shown by the process
  search, one column per call, from the REST rows it already reads (`covered`); the export of an
  owner without some groups holds technical workflows only; the 9.0 part of User Story 3 comes
  in a follow-up pull request; reading a workflow's metadata and the IS Connector check are not
  built until a check on a test system records a working form; the library list is built from
  the empty answer and says that its row format is not verified.
- The owner decided: if those two checks are not settled before the end of the feature, their
  entries are excluded with the FR-002 reasons "cannot be built from the documentation: answer
  form not recordable" (workflow metadata) and "cannot be built from the documentation:
  authentication not documented" (IS Connector check), so that no entry stays planned
  (SC-001).
- `GET /model/nodeByName` and `fetchXSLT1.0` do not exist on 8.1.17; they are excluded on 8.1.
  The module detail is XML; `export --exportMetadata` exports the metadata registry.

### Live check T054, 2026-11-18

- On 8.1.17 `debug on` and `debug off` exit 0 without text, and `debug` reads "off" before and
  after, in separate processes and inside one interactive session. The vendor's online help
  describes `debug {on|off}` as the trace switch of the interactive CLI mode. The owner decided:
  `debug on|off` is excluded and `operate_server` has no debug action (research D-2, D-22).
- The switches answer without the state (`Updated Successfully`, no text, or
  `Successfully changed level to <LEVEL>`), so every result takes the state after from the
  re-read; the trace level is read from the system information (`TracingLevel`). `POST /ready/off`
  answers HTTP 503 `No Service.` when it succeeds, which counts as success. `processdelete error`
  answers `Process with status [error] has been deleted.` without a number, and
  `triggerMidnightTask` answers no text (research D-22).

### Live check T055, 2026-11-19

- On 8.1.17 `tag --tagRemove` exists only with `--tagRepositoryPath` ("tagRepositoryPath is
  needed" with a diagram group), and tagging a diagram group tags no repository file, so the
  repository-path form could not be checked, and its preview and backup (FR-018) cannot list the
  tagged repository files. `tag --tagDelete … --tagUser <owner>` in one diagram group deleted the
  tag owner-wide: the other group lost it and the tag no longer existed. On the test node active
  tagging is off: `--tagSetActive` answered `TagNameWasNotFound` although the group carried the
  tag, and `--tagRemoveActive` answered without text. The owner decided (Question IMC-7, option 3):
  tag removal and deletion are excluded, `manage_tags` keeps only the active-tag actions, and
  their entries stay planned as not yet verified (research D-18).

### Resumption with User Stories 5 to 7, 2026-12-22

The owner moved the Intent IMC-1 back to work. User Stories 1 to 4 are delivered; the open scope is
in "Delivery state" (Background). Facts found since the planning, and decisions taken by the
creator (owner may override):

- The reads `threads showNumberOfWorkflowThreads`, `privilegedWorkflows showThreadsPercentage` and
  `showWorkflowList` are refused for every login but the INUBIT root user (recorded on 8.1.17 and
  9.0.10; the owner decided on 2026-11-13 to keep the profile's account). They are excluded with
  that reason. User Story 6 therefore cannot read the current thread number or privileged share:
  the preview says so, and the result does not claim a value (US6 AS5, AS18). If INUBIT refuses the
  matching change for the same reason, its entry is excluded (US6 AS19).
- The active tag entries stay planned until a server with active tagging is available (IMC-7). If
  there is none at the end of the feature, they are excluded with an FR-002 reason, as the
  reviewed plan already provides (SC-001).
- `passwd --encryptedPassword` is excluded: its value can be made only with `--encryptString`,
  which takes the clear secret on a command line (FR-022).
- Above 10,000 processes in error state only their number is compared, not their ids; the delivered
  tool does this and the preview says it (FR-017).
- INUBIT 7.4, supported read-only since feature 025, gets nothing new from this feature.
- A StartCLI import that prints no readable protocol is judged by reading the result back, the rule
  of feature 028; it applies to the metadata import and the user, group and role imports (FR-024).

### Spec review round 4, 2026-12-22

Round 4 is the first review of the revision above. Decisions taken by the creator (owner may
override):

- The operation id of an export and that of an import are treated alike: listing, resuming and
  deleting work on the source and on the target (US5 AS5 to AS10). The server sees only the server
  a call names, so the previews say what it cannot know about the other system.
- A run-time data export without a condition is refused, because it would block every process of
  the server; `--excludeModel` is a stated choice of the caller (US5 AS1, AS11, AS12).
- The preview of a file import lists what the file holds and what of it exists on the server; the
  caller says whether existing roles are overwritten (US7 AS11, AS12).
- A directory synchronisation cannot be previewed user by user; the preview says so, and the result
  compares the user list before and after (US7 AS13).
- A user group that still has members, subgroups or owned objects is not deleted (US7 AS14).
- A state-changing capability is offered only after its recording (FR-025, constitution,
  Principle V).

### Spec review round 5, 2026-12-22

Decisions taken by the creator (owner may override):

- The operation id of a run-time data export or import is known only from INUBIT's answer. If the
  answer is lost, the result says so, warns against repeating the call and names the way to find
  the id that a check on a test system showed, or says that there is none (US5 AS13). The preview
  states this risk before the change (US5 AS1, AS4), and the audit record holds a known id
  (FR-023).
- Workflows that the deletion of their owner deletes or changes are backed up first (US7 AS5,
  FR-018).
- The comparison around a directory synchronisation covers login, group, additional groups and
  roles (FR-017); the configuration settings that are refused are a named list (FR-019).
- A message has a subject and a text, both given by the caller (US7 AS8, FR-020).
- The deletion of one library, the start options and setting the groups of a user have scenarios
  of their own (US6 AS20, AS21, US7 AS10).

### Amendment IMC-64, 2026-12-26

The live set LS-1 (T069, INUBIT 8.1.17, 2026-12-23) showed that `process validateExport` reads the
archive on the computer StartCLI runs on, not in the backup folder of the INUBIT server.
`process import` was not run: it is not known whether an import also writes back the workflows, tags,
users and configuration the archive holds.

- The owner decided (Question IMC-64, option A): this feature offers neither the validation nor the
  import of a run-time data archive. The operator runs `process validateExport` and `process import`
  by hand. Both entries are excluded on 8.1 and 9.0. US5 AS3 and AS4 are removed, their numbers are
  not used again, and FR-016a is changed.
- The export and the list, resumption and deletion of blocked processes stay. The last three also
  work with the operation id of an import the operator ran by hand (US5 AS5 to AS7).
- This replaces what "Planning, 2026-11-12", "Spec review round 4" and "Spec review round 5" say
  about a validation or an import by this server.

### Amendment IMC-69, 2026-12-27

The live set LS-1 (T069, INUBIT 8.1.17, 2026-12-23) showed that `--excludeModel` does not keep all
model data out of the archive of a run-time data export: it still held the workflows, tags and user
data of the owner and of its user group, and configuration files. US5 AS12 let the preview say that
such an archive holds no model data.

- The owner decided (Question IMC-69, option A): the preview says what was seen. INUBIT is asked to
  leave out model data, the archive can still hold workflows, tags, user and configuration data of
  the whole user group, and it must be treated as confidential. The preview says what the archive can
  hold and that it is confidential in every case, with and without `--excludeModel`. The sentence that
  the target needs the matching diagrams and modules stays. US5 AS1 and AS12 are changed.
- `--excludeModel` stays a stated choice of the caller.

**Input**: User description: "I would like to add all missing methods of StartCLI and REST, both
reading and writing, to the MCP."

## Background

A comparison of the vendor documentation for INUBIT 8.1 and 9.0 (14 StartCLI pages, the REST API
reference) with the commands and endpoints the server sends today (2026-11-12, summarised in
`docs/backlog.md`, "Further read access to INUBIT") showed that the server uses 8 REST endpoints
and 6 StartCLI commands. Everything else that INUBIT documents is not reachable through any tool.
An operator who needs one of these functions still has to open the Workbench or a shell with
StartCLI.

The missing functions for operation and administration fall into five areas. The table is the
scope of this feature; commands are named as the vendor documents them, and each row belongs to
exactly one user story.

| Area | Kind | Entries | Story | Protection |
|---|---|---|---|---|
| A. Server state and settings | read | `license -td\|-ts`, `GET /license`, `threads showNumberOfWorkflowThreads`, `privilegedWorkflows showThreadsPercentage\|showWorkflowList`, `dbconnectiontolerance show`, `getBlockingQueueSize`, `GET /configurations`, `date`, `-sv`, `-pctmem`, `-maintenanceState` (the `threads` and `privilegedWorkflows` reads are excluded: they need the INUBIT root user) | US1 | none (read) |
| A. Server state and settings | write | `maintenance on\|off [-eq true\|false]`, `POST /ready/{on\|off}`, `trace on\|off`, `trace -l <level>`, `triggerMidnightTask` | US4 | write enablement |
| A. Server state and settings | write | `threads setNumberOfWorkflowThreads`, setting the share of threads for privileged workflows, `dbconnectiontolerance set`, `PUT\|POST /configurations`, `PUT /license` | US6 | write enablement + settings opt-in |
| B. Users and groups | read | `finger <login>`, `user <name>`, `-who`, `-nwho`, `GET /user/users`, `msglist`, `msgread` | US2 | none (read) |
| B. Users and groups | write | `create -cu\|-cug\|-cur`, `user --setGroup\|--setAdditionalGroups\|--addAdditionalGroups\|--removeAdditionalGroups`, `passwd`, `delete --deleteUser\|--deleteUserGroup`, `DELETE /user/users/{name}`, `import --importUserGroup\|--overwriteUserRoles\|--importLDAPDetails\|--syncLDAPUsers`, `msgsend`, `msgdel` | US7 | write enablement + users opt-in |
| C. Libraries, plug-ins, EDI rules, keys | read | `library --list` | US3 | none (read) |
| C. Libraries, plug-ins, EDI rules, keys | write | `library --upload\|--delete\|--deleteAll`, `plugin --register\|--deregister`, `PUT /libraries`, `DELETE /libraries/{name}`, `PUT\|POST /edirules`, `PUT /keys` | US6 | write enablement + libraries opt-in |
| D. Processes and run-time data | read | `ps -f '<filter>'`, `ps -u`, `-ne`, `-nx`, `-nw`, `-nq` on 8.1 and 9.0 | US3 | none (read) |
| D. Processes and run-time data | read | `process listBlocked` | US5 | run-time data opt-in (FR-016a) |
| D. Processes and run-time data | write | `processdelete error` | US4 | write enablement |
| D. Processes and run-time data | write | `process export [--excludeModel] [--filterExpression]`, `process resume\|deleteBlocked` | US5 | write enablement + run-time data opt-in |
| E. Diagrams, modules, repository, tags | read | `GET /model/nodeByModel/…`, `GET /model/nodeByName/…` (documented for 8.1 only; absent on 8.1.17, T039), `export --exportMetadata\|--exportMetadataNames`, `export --exportWorkflowGroupExclude`, `GET /process/metadata/{name}`, `GET /isconnector?…type=validateWorkflow`, `fetchXSLT1.0` (absent on 8.1.17, T039) | US3 | none (read); files under the export rules (FR-012) |
| E. Diagrams, modules, repository, tags | write | `tag --tagSetActive\|--tagRemoveActive` (tag removal and deletion excluded after T055, FR-019a) | US4 | write enablement |
| E. Diagrams, modules, repository, tags | write | `delete --deleteWorkflow\|--deleteModule`, `DELETE /diagrams/…`, `DELETE /modules/…`, `DELETE /repository`, `rename --renameWorkflow\|--renameModule\|--renameMetadata\|--renameFile\|--renameDirectory`, `import --importMetadata`, `POST /isconnector` | US6 | write enablement + objects opt-in |
| Start options | write | `--backupFile`, `--backupRepository` (documented by name only) | US6 | write enablement + settings opt-in |


Five groups of documented functions get no new access:

- **Already covered by a tool with the same effect**: `GET /log/{name}` (the `POST` form is used),
  the `deploy` command and `PUT /model/import` (`deploy_release`, `import_artifacts`), `uname`,
  `uptime` and `free` on 8.1 and 9.0 (`get_health` reads the same facts over REST), reading a
  repository resource (the only documented endpoint is the portal's form proxy under `/task/…`;
  repository files are read with `export_archives`), setting or moving a tag (`tag --tagMove`:
  `tag_artifacts` on development stages, `deploy_release` on the stage it deploys to; the tag
  tool of this feature does not set tags).
- **Not usable from a server process**: the cache mode (the vendor reserves it for its support
  and calls it dangerous), `validateMigrationBackup` (interactive only), `--encryptString` (takes
  a secret on the command line and prints the result), the offline scripts `backup.sh` and
  `restore.sh` (they need a stopped process engine on the INUBIT host), `lls` (lists the local
  directory of the StartCLI client, not of the server), the export filter forms `inFile` and
  `--filterProcessIds` (they read a file on the INUBIT host), `debug on|off` (the trace switch of
  the interactive CLI mode; no observable server effect on 8.1.17, T054).
- **Run-time data archives, validated and imported by hand** (owner's decision IMC-64, see
  Clarifications): `process validateExport` (reads the archive on the StartCLI computer, not on the
  INUBIT host) and `process import` (it is not known what else of the archive it writes).
- **Broken on the vendor side**: the log `processLog` fails on 8.1.17.
- **Tag forms that act on the whole owner** (owner's decision, see Clarifications):
  `--tagDiagram` (ignored by INUBIT, so the command tags every diagram of the owner; seen in the
  project's spike), `--tagWorkflowGroupExclude` (all groups but some), and any `tag` call without
  a diagram group or repository path. After the live check T055 also tag removal and deletion
  (FR-019a): `--tagDelete` deleted the tag owner-wide although one diagram group was named, and
  `--tagRemove` exists only for a repository path (`--tagRepositoryPath`), whose tagged files
  cannot be listed for the preview and backup.
- **Portal functions** (owner's decision, see Clarifications): the process documentation
  (`/process/processes/…`, `/process/search`, on 9.0 also `/process/tree`, `…/history`,
  `/process/tags/{tag}`), the reports (`/report/…`) and all endpoints under `/task/…` and
  `/webapp/…`. They serve business users of the portal and need portal users instead of the
  administration login. `GET /process/metadata/{name}` stays in area E because it describes a
  workflow for operation.

**Delivery state** (2026-12-22):

| Story | State | Open |
|---|---|---|
| US1, US2, US3 | delivered on 8.1 and 9.0 | `msglist` and `msgread`, `GET /process/metadata/{name}` and `GET /isconnector` wait for their checks on a test system |
| US4 | delivered on 8.1; the active tag actions refuse every call until they are checked | 9.0 recordings; active tag on a server with active tagging |
| US5, US6, US7 | not started | everything |

The commands of User Stories 5 to 7 have not been run against a real system for this feature. Their
output formats, exit codes and required roles are known from the documentation only, so each one is
offered only after its check (FR-025).

The project constitution sets the frame: write access is off by default and protected on
production (Principle I), secrets never pass through tool parameters or results (Principle II),
tools are built around tasks and are not a 1:1 mirror of commands (Principle IV), results are
bounded (Principle VI), every change is audited (Principle VII).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Read the server's state and settings (Priority: P1)

An operator (or an agent working for them) wants to know how a server is set up without opening
the Workbench: when the license expires and how many threads it allows, how many workflow threads
are configured and how many are reserved for privileged workflows, which workflows are
privileged (these three as far as INUBIT gives them to the login user, AS1), the tolerance for
database connection errors, the size of the blocking queue, and the server configuration; and the small facts StartCLI shows about the server (server time, version
string, memory share, maintenance state).

**Why this priority**: read only, no risk, and these are the facts asked for most often in support
cases. It needs no write enablement.

**Independent Test**: With recorded StartCLI outputs and REST responses, ask for the settings of
one server: the result contains each fact as a named field with its source. Testable offline.

**Acceptance Scenarios**:

1. **Given** a server with a configured StartCLI client, **When** the settings of that server are
   requested, **Then** the result contains the license expiry date, the licensed threads, the
   database connection tolerance and the blocking queue size, each as a typed field; the
   configured workflow threads and the share and list of privileged workflows are reported as
   unavailable, because INUBIT gives them to its root user only (FR-013).
2. **Given** the server configuration contains passwords or other secret values, **When** the
   configuration is requested, **Then** every secret value is replaced by the mask token and the
   result says how many values were masked.
3. **Given** a server configuration larger than the result limit, **When** it is requested without
   a section name, **Then** the result lists the section names only; a call that names a section
   returns that section within the limit.
4. **Given** the login user lacks the role an item needs, **When** the settings are requested,
   **Then** the other items are returned and the missing one is reported with the role it needs.
5. **Given** a stage id as target, **When** the settings are requested, **Then** the result
   contains one entry per server of that stage.
6. **Given** a server with a configured StartCLI client, **When** the settings are requested,
   **Then** the result also contains the server time, the version string and the memory share in
   use; `-maintenanceState` is covered by the maintenance mode `get_health` reads (AS7).
7. **Given** `get_health` already returns the licensed threads, the maximum blocking queue size
   and the maintenance mode over REST, **When** the settings are requested, **Then** these facts
   come from the same REST source and are not read a second time over StartCLI.

---

### User Story 2 - Read users, groups and logins (Priority: P1)

An operator wants to know which users exist on a server, which groups and roles one user has, and
who is logged in right now, for example to check why a login fails or before a maintenance
window.

**Why this priority**: read only and frequently needed; it is the base for the user changes in
User Story 7.

**Independent Test**: With recorded outputs, list the users of a server, read one user and list
the logins: the results are bounded pages with stable fields. Testable offline.

**Acceptance Scenarios**:

1. **Given** a server with 500 users, **When** the users are listed, **Then** the result is a page
   with the login name, group, additional groups and roles of each user and a cursor for the next
   page.
2. **Given** a login name, **When** that user is read, **Then** the result contains the user's
   group, additional groups, roles and the account state INUBIT reports (for example locked or
   inactive; absent if INUBIT reports none), plus the personal fields INUBIT reports for that
   user (for example the e-mail address); a password hash or any other secret field of the INUBIT
   answer is never part of the result.
3. **Given** a login name that does not exist, **When** that user is read, **Then** the result is
   an error that says so and names the listing as the next step.
4. **Given** three users are logged in, **When** the logins are requested, **Then** the result
   names them with the login time INUBIT reports.
5. **Given** a listing of users, **When** it is returned, **Then** it contains no e-mail address
   or other personal field of any user.
6. **Given** messages for the login user on the server, **When** the messages are listed, **Then**
   the result is a bounded page with id, sender, time and subject; reading one message by id
   returns its text, masked and bounded.

---

### User Story 3 - Read processes, run-time data and model details (Priority: P2)

An operator wants to filter the running processes of an 8.1 or 9.0 server by workflow and tag as
the Queue Manager does and see one of its user-defined columns, count them by state, read one
module of a diagram without exporting the whole diagram, export the metadata registry, export
diagrams while leaving out some groups, and list the installed drivers and plug-ins. Reading a
workflow's metadata and checking an IS Connector wait for a check on a test system; the list of
XSLT 1.0 usages does not exist on 8.1.17 (T039).

**Why this priority**: read only, but each item serves a narrower question than User Stories 1
and 2, and several overlap with existing tools.

**Independent Test**: With recorded outputs, each item returns its documented shape; an item that
an existing tool can answer is reached through that tool. Testable offline.

**Acceptance Scenarios**:

1. **Given** an 8.1 server with processes of several workflows, **When** processes are searched
   with a workflow name and a tag, **Then** only the matching processes are returned, with the
   same fields as the existing process search.
2. **Given** a diagram and the id of one of its modules, **When** that module is read, **Then** the
   result contains the module's type and properties with secret values masked, by secret name and
   by the property type `Password`; an unknown id gives an error that says the module was not
   found (T039).
3. **Given** a server with installed drivers and plug-ins, **When** the libraries are listed,
   **Then** the result names each file with its type; without libraries the list is empty. Until
   a listed library is recorded, each line is read as one file name and the result says that the
   row format is not verified (T039).
4. **Given** an 8.1 server, **When** the XSLT 1.0 usage is asked for, **Then** no tool offers it,
   and the coverage list names `fetchXSLT1.0` excluded on 8.1 because the command is not found on
   INUBIT 8.1.17; 9.0 is decided by its recording (T039).
5. **Given** an 8.1 or 9.0 server, **When** the process counts are requested, **Then** the result
   names the number of processes in error, executing, waiting and queued state; counts that the
   existing process search or `get_health` already returns come from there (FR-002). The process
   search takes one user-defined column index (1–5) and shows that column for each process from
   the same REST source it already reads; `ps -u` is covered by the process search (T039).
6. **Given** a server's metadata registry, **When** it is exported, whole or limited to named
   metadata entries, **Then** the archive is written as a new file into a folder the caller names
   (FR-012). Reading the metadata of one workflow is not offered: its entry stays planned until
   its check records a positive answer, otherwise it is excluded at the end of the feature
   (Clarifications, T039).
7. **Given** an owner with five diagram groups, **When** diagrams are exported while two groups
   are left out, **Then** the archive holds the technical workflows of the other three groups only
   and is written under the rules of `export_archives`, including `archives.productionOptIn`
   (FR-012; technical workflows only, T039).
8. **Given** a workflow with an IS Connector module, **When** the connector is checked, **Then**
   the result says whether INUBIT considers the workflow valid for remote calls, with INUBIT's
   message. Not offered until the authentication of `/isconnector` is known (INUBIT 8.1.17
   refuses the profile's REST login there, `401`): the entry stays planned until its check,
   otherwise it is excluded at the end of the feature (Clarifications, T039).

---

### User Story 4 - Operate a server (Priority: P2)

An operator prepares and finishes a maintenance window through the agent: switch the maintenance
mode and the readiness state, delete the processes that are in error state, set or remove the
active tag of a user, change the trace level or switch tracing on for a diagnosis and back off,
trigger the midnight task. Removing a tag is not offered: the live check T055 found no form that
INUBIT limits to one diagram group and can be backed up (FR-019a).

As the vendor documents them: in **maintenance mode** the process engine executes no processes
(queued processes only if `-eq true` is set) and the REST API answers every request with "service
unavailable"; the **readiness state** is what the readiness probe reports to a load balancer
(READY or NOT READY) without stopping the engine, and it is always NOT READY while maintenance
mode is on. Both are offered; `-eq` is offered as an optional part of switching maintenance mode
on. The **active tag** of a user (`--tagSetActive`) names the tag whose versions INUBIT uses for
that user; it does not activate or deactivate a workflow. The **midnight task** is the daily task
INUBIT otherwise starts at its configured start time; the vendor documents its settings together
with the system log configuration and does not document what the task does, so the tool
description says that; triggering it runs it at once.

**Why this priority**: these are the changes operators make routinely and they use the write
protection that already exists. Most are reversible; deleting processes in error state is not,
and is previewed (FR-017).

**Independent Test**: With a fake StartCLI and REST server, each change is refused by default,
shows a preview when enabled and is executed only with the confirmation; each step leaves an
audit record. Testable offline.

**Acceptance Scenarios**:

1. **Given** a stage without write enablement, **When** the maintenance mode is to be switched on,
   **Then** the call is refused with the code of the existing write tools and the next step names
   the setting.
2. **Given** a stage with write enablement and `write.confirmation: SERVER`, **When** the
   maintenance mode is to be switched on, **Then** the first call returns a preview (server, current state, requested state, number of
   running and queued processes) and a confirmation code; the second call with the code switches
   the mode and returns the state read afterwards.
3. **Given** a production stage without the production opt-in, **When** any change of this story
   is requested, **Then** it is refused, whatever the write enablement says.
4. **Given** 40 processes in error state, **When** their deletion is requested, **Then** the
   preview names the number 40 and the workflows concerned; the execution re-reads the set right
   before sending and reports INUBIT's answer, which names no number on 8.1.17, and the set read
   afterwards (FR-017).
5. **Given** the trace level is `error`, **When** it is set to `debug`, **Then** the result names
   the level before and after, and the tool description says that the level stays until it is
   set back.
6. **Given** the maintenance mode is on, **When** it is to be switched off, **Then** the change
   works although INUBIT answers every other REST request with "service unavailable".
7. **Given** maintenance mode is to be switched on with queued processes still executing,
   **When** the preview is shown, **Then** it names the `-eq` value that will be sent and what it
   means.
8. **Given** a call with the action `setDebug`, **When** it is made, **Then** it is refused as an
   unknown action and nothing is sent: `debug on|off` is excluded (Clarifications, T054).
9. **Given** the readiness state is READY, **When** it is to be set to NOT READY, **Then** the
   preview names the current and the requested state and says that readiness stays NOT READY
   while maintenance mode is on; the result re-reads the state.
10. **Given** tracing is off, **When** it is switched on, **Then** the result names the state
    before and after, and the description says that it stays on until it is switched off.
11. **Given** the midnight task is to be triggered, **When** the preview is shown, **Then** it says
   that the daily task runs at once instead of at its configured start time, and names that start
   time if INUBIT reports it; the result names INUBIT's answer (none on 8.1.17) and the time it
   was sent.
12. **Given** a test stage with write enablement, **When** the active tag of a user is set,
    **Then** the call names the user and the tag, the preview names the user's current active
    tag and the new one, and the result re-reads it (FR-019a).
13. **Given** a call with the action `removeTag`, with or without a diagram group or repository
    path, **When** it is made, **Then** it is refused as an unknown action and nothing is read or
    sent: INUBIT 8.1.17 accepts `--tagRemove` only with a repository path, and the tagged
    repository files cannot be listed for its preview and backup (FR-018), so tag removal is
    excluded (T055, FR-019a).
14. **Given** a call with the action `deleteTag`, **When** it is made, **Then** it is refused as
    an unknown action and nothing is read or sent: the check on a test system showed that
    `--tagDelete` acts on the whole owner (on 8.1.17 it deleted the tag in every diagram group
    although one was named, T055), so tag deletion is not offered and its entries are excluded
    with that reason.

---

### User Story 5 - Transfer and repair run-time data (Priority: P3)

An operator exports the run-time data of running processes on one system to move it to another,
lists the processes the export left blocked on the source or an import run by hand left blocked on
the target, and resumes or deletes them. The validation and the import of the archive are not
offered; the operator runs `process validateExport` and `process import` by hand (IMC-64).

**Why this priority**: rare (migrations), with large files and a multi-step flow, but there is no
other way than the CLI.

The export writes the archive into the backup folder of the source server. Moving, validating and
importing the file are the operator's steps; the server names the file and the host.

The usual flow is: export on the source, move the archive, import it by hand on the target, resume on
the target, delete the blocked processes on the source. If the transfer is given up, the operator
resumes them on the source instead. The server sees only the server a call names. It cannot tell
whether the same processes were already resumed on the other system, where they would then run
twice.

**Independent Test**: With a fake StartCLI, an export names the archive file and returns the
operation id and the host; the blocked processes of an operation id are listed, resumed and
deleted, also when the id comes from an import run by hand; every change needs the confirmation.
Testable offline.

**Acceptance Scenarios**:

1. **Given** a source server with write enablement and the run-time data opt-in, **When** the
   run-time data is exported with a file name and a filter given as structured conditions on the
   user-defined Queue Manager columns (equals one value or is one of several values, all
   conditions joined), **Then** the preview names the conditions, the number of matching processes
   (or says that INUBIT does not report it before the export), whether INUBIT is asked to leave out
   model data, and what the archive can hold (AS12), and says that every matching process is blocked
   on the source until it is resumed or deleted, and what a lost answer means (AS13); after the confirmation the result names the
   archive's path on the INUBIT host, the host and the operation id.
2. **Given** a production source without the production opt-in, **When** the export is requested,
   **Then** it is refused as every change is (FR-014).
3. *Removed (IMC-64): validating an archive.*
4. *Removed (IMC-64): importing an archive.*
5. **Given** a stage with the run-time data opt-in and the operation id of an earlier run-time
   data export on that server, or of an import the operator ran there by hand, **When** the
   blocked processes are listed, **Then** the result is a bounded page of those processes.
6. **Given** that operation id, **When** the blocked processes are to be resumed, **Then** the
   preview names the server and their number and says that the same processes run twice if they are
   also resumed on the other system of the transfer, which the server cannot check; the execution
   reports how many were resumed and re-reads the list.
7. **Given** that operation id, **When** the blocked processes are to be deleted, **Then** the
   preview names the server and their number, says that they are removed from this server only and
   that there is no backup, and the execution reports how many were deleted and re-reads the list.
8. **Given** an export whose archive the operator imported on the target, **When** the blocked
   processes on the source are to be deleted with the operation id of the export, **Then** AS7 applies and the
   preview also says that the server cannot check whether the import on the target succeeded.
9. **Given** an export whose transfer was given up, **When** the blocked processes on the source are
   to be resumed with the operation id of the export, **Then** AS6 applies.
10. **Given** an operation id the named server does not know, or one without blocked processes,
    **When** its processes are to be listed, resumed or deleted, **Then** the result says that this
    server reports no blocked processes for that id, and nothing is changed.
11. **Given** an export without a condition, **When** it is requested, **Then** it is refused before
    any call to INUBIT, with the reason that it would block every process of the server.
12. **Given** an export request, **When** it does not say whether model data (the diagrams and
    modules of the processes) goes into the archive, **Then** it is refused as incomplete. When it
    says so, the preview says, with and without model data, that the archive can hold workflows, tags,
    user and configuration data of the whole user group and must be treated as confidential. If model
    data is to be left out (`--excludeModel`), the preview also says that INUBIT is asked to leave it
    out, that the archive can hold the data named above all the same, and that the target must already
    have the matching diagrams and modules.
13. **Given** a confirmed run-time data export whose answer was lost or holds no readable operation
    id, **When** the call ends, **Then** the result says that the outcome and the operation id are
    unknown, that processes may be blocked on this server, that the archive may be missing or
    incomplete, and that the call must not be repeated before this is clarified. The result names
    the way to find the operation id that a check on a test system showed; with the id found, AS5
    to AS10 apply. If the check showed no way, the result says that this server cannot list, resume
    or delete these processes and that the operator must clarify them in INUBIT itself. The preview
    of the export states the same risk and the same way, or that there is none, before the
    confirmation.

---

### User Story 6 - Administer objects, libraries and settings (Priority: P3)

An administrator removes what is no longer needed and changes how a server is set up: delete or
rename a workflow, a module or a repository file, import metadata, upload or delete
a driver or a plug-in, register a plug-in, upload EDI rules, deploy keys to a module keystore,
start a workflow through an IS Connector, change the number of workflow threads, the share of
threads for privileged workflows, the database connection tolerance or a configuration value,
upload a new license.

**Why this priority**: these changes are rare and mostly irreversible. A mistake stops business
processes, so they need the strictest protection of this feature.

**Independent Test**: With fakes, each change is refused unless its area is enabled for the
stage, previews what it will change, and where INUBIT can export the object a backup exists
before the deletion. Testable offline.

**Acceptance Scenarios**:

1. **Given** a stage with write enablement but without the administration opt-in for objects,
   **When** a workflow is to be deleted, **Then** the call is refused and the next step names the
   opt-in.
2. **Given** the opt-in is set, **When** a workflow is to be deleted, **Then** the preview names
   the workflow, its owner, its versions and tags and whether it is active. The call names either
   one version or all versions, with no default, and the preview says which are deleted; for an
   active workflow it adds that the workflow stops being available and names the number of its
   running processes as far as the server can read it. The execution first
   stores an export of the workflow in the backup location and then deletes it; the result names
   the backup.
3. **Given** a library file in an allowed local folder, **When** it is uploaded as a driver,
   **Then** the result names the file, its size and checksum, and says whether a restart of the
   process engine is needed for it to take effect.
4. **Given** all libraries of one type are to be deleted, **When** the preview is requested,
   **Then** it lists every file that will be deleted; the confirmation is valid only for that
   list. Until the format of the library list is recorded with libraries present, the preview
   names only their number and says that the list format is not verified, and the confirmation
   is valid only for that number (FR-017).
5. **Given** the license allows 50 threads, **When** the number of workflow threads is to be set
   to 80, **Then** the call is refused before any change, with the licensed number in the message;
   the same holds when the licensed number cannot be read, with that reason.
6. **Given** a configuration change, **When** it is previewed, **Then** the preview shows the
   current and the new value of each changed setting, with secret values masked on both sides, and
   says that a wrong value can cut off the server's own access and that the server cannot detect
   this for every setting (FR-019).
7. **Given** a license file in an allowed upload folder, **When** it is uploaded, **Then** the
   preview shows the current expiry date and licensed threads and the file's name, size and
   checksum; the result shows the expiry date and licensed threads read after the upload.
8. **Given** a keystore file in an allowed upload folder and a named entry of a secret source for
   its private key password, **When** it is deployed to a module, **Then** the preview names the
   module, its owner and the alias; the password is passed as FR-022 requires.
9. **Given** a workflow to be renamed, **When** the preview is shown, **Then** it names the old
   and the new name (checked against INUBIT's documented characters: letters, digits, `-`, `_`,
   `.` and space) and the objects that reference it as far as the server can read them; the
   execution first stores a backup of the object (FR-018). The tool description says whether
   INUBIT updates references, as a check on a test system showed. The same holds for a module,
   metadata, a repository file or a repository directory.
10. **Given** a workflow with an IS Connector and an input file in an allowed upload folder,
    **When** the workflow is started through the connector, **Then** the result names INUBIT's
    answer; if a check on a test system shows the call cannot be built from the documentation,
    the entry is excluded with that reason (FR-002).
11. **Given** the share of threads for privileged workflows is to be set to 120 %, **When** the
    call is made, **Then** it is refused before any change.
12. **Given** a metadata import file in an allowed upload folder, **When** it is previewed,
    **Then** the preview lists the metadata it replaces; the execution first stores an export of
    that metadata (FR-018).
13. **Given** the database connection tolerance (fault threshold, drop rate, drop interval),
    **When** a new value is previewed, **Then** the preview shows current and new values and says
    that INUBIT shuts the node down when the fault threshold is exceeded within the drop
    interval.
14. **Given** an uploaded plug-in library, **When** it is registered (with the names and classes
    the vendor documents) or deregistered, **Then** the preview names the plug-in and the result
    re-reads the library list.
15. **Given** an EDI rule file in an allowed upload folder, **When** it is deployed, **Then** the
    preview names the repository path INUBIT writes it to and whether a file with that name
    already exists there; an existing file is backed up first (FR-018).
16. **Given** a repository file or directory to delete, **When** the preview is shown, **Then** it
    names the path and, for a directory, the number of files in it; a backup is stored first.
17. **Given** a module to delete, **When** the preview is shown, **Then** it names the workflows
    that use the module as far as the server can read them; the call names one version or all
    versions as in AS2; a backup is stored first.
18. **Given** the login user is not the INUBIT root user, **When** the number of workflow threads
    or the share for privileged workflows is to be set to an allowed value, **Then** the preview
    names the new value and says that the current one cannot be read and why; the confirmation is
    valid only for that new value, and the result names INUBIT's answer, says that the value could
    not be read back, and says that a restart of the process engine is needed.
19. **Given** the check on a test system shows that INUBIT refuses such a change for every login but
    its root user, **When** the change is requested, **Then** it is refused as excluded with that
    reason and nothing is sent.
20. **Given** one library file on the server, **When** it is to be deleted, **Then** the preview
    names the file and its type and says that there is no backup; the result re-reads the library
    list and says whether a restart of the process engine is needed. A file that is not in the
    library list is refused.
21. **Given** the start options `--backupFile` and `--backupRepository`, **When** one is requested
    before its check on a test system, **Then** the call is refused as not yet verified and nothing
    is sent (FR-025). After the check the option is either offered with a preview that names the
    server and what the option does there, or excluded with the reason found (FR-002).

---

### User Story 7 - Administer users and groups (Priority: P4)

An administrator creates a user, a group or a role, changes the groups of a user, sets a
password, deletes a user or a group, imports users, groups or roles from a file or a directory
service, or sends and deletes messages to logged-in users.

**Why this priority**: user administration is done seldom and usually through the Workbench or a
directory service; it touches credentials, which the constitution keeps out of the conversation.

**Independent Test**: With fakes, a user is created and deleted with preview and confirmation; no
call accepts or returns a password; the server's own login user cannot be changed. Testable
offline.

**Acceptance Scenarios**:

1. **Given** the opt-in for user administration, **When** a user is created, **Then** the preview
   names login, group and roles, and the result confirms the creation without any password. The
   call may name a secret-source entry for the initial password (FR-022); without one, the user
   is created as INUBIT creates it without `--password`, which a check on a test system records
   and the tool description names.
2. **Given** a secret source that holds an entry for the new password, **When** the password of
   a user is set with the name of that entry, **Then** the server reads the value from the secret
   source and passes it to INUBIT; the value never appears in the call, the result, the audit
   record or the process list, and the audit record names the entry.
3. **Given** the named entry does not exist or cannot be read, **When** the password is to be
   set, **Then** the call is refused before any call to INUBIT and the error names the entry and
   the secret source, not a value.
4. **Given** the login user of the MCP server itself, **When** it is to be deleted, moved to
   another group or given a new password, **Then** the call is refused.
5. **Given** a user who owns workflows, **When** the user is to be deleted, **Then** the call
   names for each of INUBIT's two documented choices (remove the user's references in diagrams
   and modules; remove them in the repository) yes or no, with no default; the preview names the
   number of owned workflows and repository entries and which of them will be cleaned up, and says
   what happens to the owned workflows (they stay without an owner, move or are deleted), as a
   check on a test system showed. Workflows, modules and repository entries that the deletion or a
   chosen cleanup deletes or changes are backed up first (FR-018); the user record itself has no
   backup, and the preview says so. INUBIT answers success even for
   an unknown user, so the result comes from re-reading the user list (FR-024).
6. **Given** a user, group or role import file that contains the server's login user, its group
   or its role, **When** the import is requested, **Then** it is refused before any call to
   INUBIT and the error names which of the three the file contains (FR-019b).
7. **Given** the server's login user is managed by a directory service, **When** a directory
   synchronisation is requested, **Then** it is refused; **Given** the login user is an internal
   INUBIT user, **Then** the synchronisation is previewed and executed as other changes.
8. **Given** a message subject and text, **When** the message is sent to the logged-in users,
   **Then** the preview names the recipients, the subject and the text; one message is deleted by its
   id, and all messages the message list shows (US2 AS6) are deleted as a bulk change (FR-017). A message goes to all logged-in users; a
   choice of recipients is offered only if a check on a test system shows that the command has one.
   A missing subject, a subject longer than 200 characters, a text longer than 1,000 characters, or
   control characters in either are refused (FR-020).
9. **Given** a new user group with a parent group, or a new role based on an existing role,
   **When** it is created, **Then** the preview names the parent group or base role and the
   result re-reads the group or role list.
10. **Given** a user, **When** the main group is set, all additional groups are replaced, or an
    additional group is added or removed, **Then** the preview names the main group and the
    additional groups before and after, and the result re-reads them; for the login user, setting
    the main group and every change that takes away one of its groups are refused (FR-019).
11. **Given** a user or group import file in an allowed upload folder that does not touch the
    server's own access (AS6), **When** the import is requested, **Then** the call names the parent
    group and says whether roles that exist on the server are overwritten by those in the file, with
    no default; the preview names the parent group, that choice, the numbers of users, groups and
    roles in the file and their names, each marked as new or existing, with the existing ones that
    will be changed first. After the confirmation the result names INUBIT's answer and the re-read
    state of the names in the file.
12. **Given** a file with directory server details, **When** its import is requested, **Then** the
    preview names the directory servers in the file with secret values masked, and says whether the
    server has such details already or that this cannot be read; it is refused under the same
    condition as the synchronisation (AS7, FR-019b).
13. **Given** a directory synchronisation that AS7 allows, **When** it is previewed, **Then** the
    preview names the number of users on the server and, where INUBIT reports it, how many of them
    the directory manages; it says that the affected users cannot be known beforehand and that there
    is no backup. After the confirmation the result names INUBIT's answer and the users added,
    removed or changed in group or role, from the user list read before and after.
14. **Given** a user group, **When** it is to be deleted, **Then** the call is refused if the group
    has members, subgroups or owned workflows or repository entries, and the error names their
    numbers; it is also refused if one of these cannot be read, with that reason. For an empty group
    the preview names the group and its parent group and says that there is no backup; the result
    comes from re-reading the group list.

### Edge Cases

- A command exists in 8.1 but not in 9.0 or the other way round (`/model/nodeByName` is gone
  from the 9.0 documentation), or is documented but absent on a recorded server
  (`/model/nodeByName` and `fetchXSLT1.0` on 8.1.17, T039): the capability is offered only for
  the versions that have it; an absent entry is excluded for that version with the reason found,
  and a call for another version is refused with the existing version error.
- INUBIT 6.1 and 7.4: no new write access. New read access on them is not part of this feature.
- The login user lacks the role "System Administrator" or the right "CLI login access": the
  refusal names the missing role and is not reported as a login failure.
- A change is confirmed after the state shown in the preview has changed (another person deleted
  the object, the list of libraries differs): the execution is refused and a new preview is
  needed.
- Maintenance mode is on: REST calls fail with "service unavailable"; read results say that the
  server is in maintenance mode, and switching it off still works.
- A bulk change finds nothing to do (no process in error state): the result says so, nothing is
  executed, and the call is still audited.
- A change needs a restart of the process engine to take effect (libraries, some configuration
  values): the result says so; the server cannot restart the engine.
- The server's own access depends on the change (own user, own group, the role that grants CLI
  access): the change is refused (FR-019).
- A file to upload is missing, outside the allowed upload folders, a symbolic link, not a regular
  file or larger than the limit for its type: refused before any call to INUBIT (FR-021).
- A change of User Stories 5 to 7 gets no answer in time, or the connection breaks after it was
  sent: the result says that the outcome is unknown, never that the change failed or succeeded; it
  names the read that shows the state, or says that there is none (for a run-time data export:
  US5 AS13), the audit record holds the same outcome, and the server does not send the
  change again by itself.
- A run-time data export names a file that already exists in the backup folder: the server cannot
  see that folder. What INUBIT does then is found by a check on a test system and named in the
  tool description; if it overwrites the file, the preview says so.
- A command prints a text the parser does not know (new patch level): the result is an error that
  says the output was not understood, with a masked and bounded excerpt, never a guessed value.
- A stage id is given for a change: refused; a change always names exactly one server.
- A second state-changing call against the same server and the same object (or the same bulk
  set) while one runs: refused with `PRECONDITION_FAILED`, as for `restart_process`.
- `POST /isconnector` starts a workflow with a payload in a vendor-internal format: if a check on
  a test system shows that the payload cannot be built from the documentation, the entry goes to
  the exclusion list with that reason.

## Requirements *(mandatory)*

### Functional Requirements

**Coverage**

- **FR-001**: The project MUST keep a coverage list of the StartCLI commands and REST endpoints
  documented on the vendor's pages "Command Line Interface" (administration guide, with its
  subpages) and "REST API" (with every endpoint page) for INUBIT 8.1 and 9.0, as retrieved on
  2026-11-12. An entry is one StartCLI command with one option (or one set of mutually exclusive
  values of an option, such as `on|off`), or one HTTP method with one path. Each entry has one
  state per INUBIT version: reachable through a named tool, covered by a named tool with the same
  effect, planned (with the number of the user story), not documented for that version, or
  excluded with a stated reason.
- **FR-002**: When the feature is complete, every entry of the Background table MUST be reachable
  through a tool, or covered by one, or excluded. An exclusion reason comes from the documentation
  (the command is interactive only, the portal functions) or from a check on a test system (the
  command does not exist in that version, cannot be built from the documentation, cannot be
  made safe, needs the INUBIT root user, or could not be checked because no test system has what
  it needs). An option the Background table does not name belongs to the story of its command and
  gets its state the same way. Where REST and StartCLI offer the same function for a version, the
  capability uses REST and the StartCLI entry gets the state "covered by" that tool. Facts that `get_health`
  already returns are not fetched again by another channel.
- **FR-003**: A test MUST fail when a command or endpoint the server can send is missing from the
  coverage list, and when an entry names a tool that does not exist.
- **FR-004**: The feature MUST be delivered story by story in the order of the priorities (User
  Story 1 first). Each user story MUST be usable, mergeable and releasable without the later
  ones; the coverage list shows at every point which entries are reachable and which are still
  open.

**Tool design**

- **FR-005**: New capabilities MUST be grouped by the task they serve, not offered as one tool per
  command. Where an existing tool serves the same task, it is extended (for example process
  search for the `ps` filters, the health view for license and threads) instead of adding a tool.
  An extended tool keeps the protection it has; a capability that needs a different protection
  (for example a change on an operational stage added to a development tool) gets a tool of its
  own.
- **FR-006**: The feature MUST add at most 10 tools in total. Each new tool serves exactly one
  user story, and the plan names that story for each tool.
- **FR-007**: Every new tool and every extended tool MUST have a description, a typed input with
  documented limits and a documented result shape, in the same form as the existing tools.

**Reading**

- **FR-008**: Read capabilities MUST work without write enablement and MUST NOT send any command
  form that changes the server, apart from side effects INUBIT itself attaches to a read, which
  the tool description names (the check-in comment trace of StartCLI exports, as for
  `export_archives`). Whether `msgread` marks a message as read is checked on a test system and
  named the same way. Each read command is allowed with exactly the read options this
  feature names.
- **FR-009**: Read results MUST be bounded and paged like the existing read tools, and MUST name
  the server and the channel (StartCLI or REST) each fact came from.
- **FR-010**: Every text taken from INUBIT MUST pass the existing masking before it is returned.
  Configuration values, module properties and user records MUST additionally mask every value
  that the secret rules of feature 018 (FR-008 there: secret types, `encrypted` flags, the secret
  name pattern, key material) would mask; there is one rule, not a second one.
- **FR-011**: User listings MUST return login name, group, additional groups, roles and the
  account state INUBIT reports only. E-mail addresses and other personal fields are returned only when the caller asks for one
  named user.
- **FR-012**: A read that produces a file (metadata registry export, diagram export with
  excluded groups) MUST write it as a new file into a folder the caller names, under the folder
  rules of `export_archives` including `archives.productionOptIn`, and return path and size.
- **FR-013**: When a read item is not available (missing role, missing license, command unknown
  in that version), the other items of the same call MUST still be returned and the missing one
  reported with its reason.

**Writing**

- **FR-014**: Every state-changing capability of this feature MUST be refused unless write access
  is enabled for the stage, MUST be refused on a production stage without the production opt-in,
  MUST target exactly one server, and MUST be marked as destructive and not idempotent for the
  client.
- **FR-015**: Every state-changing capability MUST use the existing two-step confirmation: the
  first call returns a preview of what will change and a one-time code bound to that server,
  action and target; only a second call with the code executes. The operational changes of User
  Story 4 follow the stage's `write.confirmation` setting as `restart_process` does (`CLIENT` is
  not allowed on production); the administrative areas of FR-016 always use the server-side
  preview, whatever that setting says.
- **FR-016**: The administrative areas MUST each need their own opt-in per stage, off by default,
  in addition to the write enablement. The column "Protection" of the Background table assigns
  every write entry: **objects** (delete, rename, metadata import, repository delete, IS Connector
  start), **libraries** (libraries, plug-ins, EDI rules, module keys), **settings** (threads,
  privileged share, database connection tolerance, configuration, license, backup start
  options), **users** (users, groups, roles, imports, messages), **run-time data** (run-time data
  export, resume, delete). The operational changes of User Story 4, the tag operations
  included, need the write enablement only.
- **FR-016a**: The run-time data export (User Story 5) blocks the exported processes on the source
  (vendor documentation), so it is a change under FR-014 and FR-015 with the run-time data opt-in.
  The archive is named by a file name only (no path), and the export writes it into the backup
  folder of the source server. The feature MUST NOT offer the validation (`process validateExport`)
  or the import (`process import`) of an archive; the operator runs both by hand (IMC-64). Listing
  blocked processes (`process listBlocked`) is a read; it runs on one server the caller names, needs
  that stage's run-time data opt-in but not the write enablement, and is audited. Listing, resuming
  and deleting take the operation id of an export or of an import run by hand.
- **FR-017**: A bulk change (`processdelete error`, deleting all libraries of a type, resuming or
  deleting the blocked processes of an operation, the run-time data export, a user or group import,
  a directory synchronisation) MUST show in its preview what and how many
  objects it will affect. The execution re-reads the set right before sending; if it differs from
  the preview (a different set of ids, or a different count where INUBIT reports no ids),
  the call is refused with a new preview. Where the set holds more than 10,000 processes, the count
  is compared instead of the ids and the preview says that no ids are listed. A call that deletes
  more than one message (`msgdel -a`) is a bulk change too. The result names the number INUBIT
  reports as affected, which may include objects that entered the set after the re-read; where INUBIT
  reports no number (`processdelete error` on 8.1.17), the result names INUBIT's answer and the
  set read afterwards, and no number. Three of these changes have a rule of their own for what is
  compared:
  - the run-time data export compares the number of matching processes; where INUBIT does not report
    it before the export, the preview says that the number is unknown and that every matching process
    will be blocked, and the confirmation is valid only for the same conditions;
  - a user or group import compares the checksum of the file and which of its names exist on the
    server;
  - a directory synchronisation compares login, group, additional groups and roles of every user of
    the server; if one of these cannot be read for all users, the preview and the result say which
    part was not compared.
  Where a preview cannot name every object within the result limit, it names the total and the number
  left out.
- **FR-018**: Before an object that INUBIT can export (workflow, module, metadata, repository file
  or directory) is deleted, renamed or replaced, the server MUST store an export in the existing
  backup location; replacing includes a metadata import, an EDI rule file deployed over an
  existing repository file, and a keystore deployed to a module (the module is backed up). The same
  holds for objects that the deletion of a user deletes or changes (US7 AS5). The
  backup keeps the existing retention (30 days, the newest of its scope kept), and the result
  names it. If the backup fails, nothing is changed. Tag removal and deletion are not offered
  (FR-019a), so no tag is backed up. `restore_backup` restores these backups only where its
  own rules allow it (development nodes); this feature does not widen `restore_backup`, and on
  other stages the backup is imported by hand. Objects INUBIT cannot export (libraries, license,
  configuration values, users, groups, blocked run-time data) get no backup; their preview shows
  the current state instead (file name and checksum, expiry date, current value), or says why it cannot be read.
- **FR-019**: The server MUST refuse every change that would remove its own access: deleting,
  regrouping or re-passwording its login user, deleting that user's group, and removing the role
  or right that grants it CLI access. `PUT /keys` deploys keys to a module keystore and does not
  touch the server's own TLS certificate; this feature changes no certificate pin (feature 006
  stays the only way to rotate a pin). A configuration change that the server recognises as a change
  of the REST or StartCLI access it uses is refused. The plan names these settings, at least the
  port, protocol and authentication settings of the interfaces the profile uses, where the
  configuration holds them, and a test covers each one; for every other setting the
  preview carries the warning of US6 AS6.
- **FR-019a**: All tag operations of this feature (setting or removing the active tag of a user)
  MUST be offered by one tool of their own for User Story 4, governed by FR-014 (write enablement,
  production opt-in), not by the development-stage rules of `tag_artifacts`, which is not changed.
  Tag removal and deletion MUST NOT be offered; a call for them is refused as an unknown action,
  and nothing is read or sent. Their entries are excluded with the reasons the check on a test
  system found (T055, owner decision IMC-7): `--tagDelete` acts on the whole owner (8.1.17 deleted
  the tag in every diagram group although one was named), and `--tagRemove` exists only with
  `--tagRepositoryPath`, whose tagged files cannot be listed for the preview and backup (FR-018).
  `--tagDiagram` and `--tagWorkflowGroupExclude` are excluded (Background).
- **FR-019b**: A file-based import of users, groups or roles MUST be refused when the file
  contains the server's login user, its group or any of its roles; the server reads the file
  before sending it. (`--overwriteUserRoles` replaces the rights of the roles that are in the
  file, as the vendor documents it, so a role missing from the file is not changed.) A directory
  synchronisation MUST be refused when the user record INUBIT reports for the login user marks it
  as managed by the directory service, and also when this cannot be determined; it is allowed
  when the login user is an internal INUBIT user. The import of directory server details follows the
  rule of the synchronisation. An import file the server cannot read completely is refused.
- **FR-020**: Values MUST be validated before any call to INUBIT: numbers against the limits
  INUBIT reports (threads against the license) or documents (the share for privileged workflows is
  0 to 99 percent; the drop rate is a percentage; the fault threshold and the drop interval are
  positive whole numbers within the documented limits), names against the patterns of the existing
  tools, enumerations against fixed lists. Filters (the `ps` filter, the run-time data export filter) are
  given as structured fields; the server builds the filter expression from validated values only
  and never accepts a raw expression. A message (`msgsend`) has a subject of 1 to 200 characters
  and a text of 1 to 1,000 characters, both without control characters and each passed as one
  argument. No free text of the caller reaches a
  command line unchecked.
- **FR-021**: Files to upload (license, library or plug-in, EDI rules, keystore, metadata import
  file, user, group or role import file, IS Connector input) MUST be read from a local path the
  caller names.
  The path must be a regular file, not a symbolic link, inside one of the upload folders listed
  in a new profile setting; the list is empty by default, so uploads are off until it is set.
  Each file type has a size limit with a default (license and keystore 1 MiB; user, group or role
  import file 10 MiB; EDI rules, metadata import file and IS Connector input 50 MiB; library or
  plug-in 200 MiB) that the profile can lower or raise. The run-time data archive is not
  uploaded (FR-016a). File content never passes through the conversation.
- **FR-022**: The tools of this feature MUST NOT accept a password, key password or other secret
  as a parameter and MUST NOT return one. A command that needs a secret (setting a password,
  creating a user with a password, uploading a keystore) takes the name of an entry of a
  configured secret source; the server reads the value and passes it to INUBIT in a way that no
  other process can see. A missing or unreadable entry is refused before any call to INUBIT. If
  INUBIT accepts the secret of a command only on a visible command line, that command is excluded
  with this reason; `passwd --encryptedPassword` is excluded, because its value can be made only
  that way. A configuration value that FR-010 masks can be changed only through a named
  secret-source entry; a plain value for it is refused.
- **FR-023**: Every state-changing call, executed or refused, MUST leave one audit record with
  time, stage and server, tool, action, cleaned parameters, the reason the caller gave and the
  outcome; for a run-time data export the outcome includes the operation id, or says that
  it is unknown (US5 AS13).
- **FR-024**: After an executed change the server MUST read the affected state again and return
  it, or say that the re-read failed or is not possible, with the reason. An import over StartCLI
  that ends without an error but prints no readable protocol is judged by this re-read and
  reported with a warning; if the re-read cannot show the imported state either, the result says
  that the outcome is unknown. A change of User Stories 5 to 7 without an answer is reported as the
  edge case "gets no answer in time" says; for a run-time data export US5 AS13 applies.

**Versions and evidence**

- **FR-025**: The feature covers INUBIT 8.1 and 9.0, each where the vendor documents the function
  for that version. A capability is offered for a version only after its command output or response
  has been recorded on a non-production system of that version; until then a call is refused as not
  yet verified and nothing is sent.
- **FR-026**: Recordings of state-changing commands MUST be made only on a non-production system
  and only with the operator's approval for that command.
- **FR-027**: The tool reference, the setup guide and the interface research note MUST be updated
  in the same change that adds a capability; the backlog entry "Further read access to INUBIT" is
  removed when its candidates are delivered.

### Key Entities

- **Coverage entry**: one documented StartCLI command with one option, or one HTTP method with
  one path; its kind (read or write), its area, its user story and its state per INUBIT version
  (reachable through, covered by, planned, not documented, excluded because).
- **Server settings**: the facts of User Story 1 for one server, each with value, source channel
  and, if missing, the reason.
- **User record**: login name, group, additional groups, roles, account state; personal fields
  only for a single named user.
- **Change preview**: what a state-changing call will do, the state it was computed from, the
  confirmation code and its expiry.
- **Administration opt-in**: a per-stage setting that enables one administrative area.
- **Upload folder list**: a profile setting naming the local folders upload files may come from,
  with the size limit per file type.
- **Change result**: action, target, state before and after, backup (if one was taken), audit id.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100 % of the entries of the documentation pages named in FR-001 appear in the
  coverage list with one state per INUBIT version; when the feature is complete, no entry is
  without a state or still "planned".
- **SC-002**: An operator gets each fact of User Stories 1 and 2 (license expiry, licensed
  threads, users of a server, logins) with one request to the agent and without opening the
  Workbench or a shell.
- **SC-003**: With a profile that enables no write access, none of the new state-changing
  capabilities can be executed; this is shown by a test for each of them.
- **SC-004**: On a production stage without the production opt-in, 0 of the new state-changing
  capabilities can be executed, whatever else is configured.
- **SC-005**: In tests that plant known secret values in every INUBIT answer the new capabilities
  read, 0 of these values appear in a result, an error text, a log line or an audit record.
- **SC-006**: Every new result stays within the size limits of the existing tools; no call
  returns an unbounded list or text.
- **SC-007**: The number of tools grows by at most 10, each serving one user story.
- **SC-008**: Every executed or refused change can be found afterwards by its audit record with
  who, where, what and why.
- **SC-009**: The tools that exist before this feature behave as before; their tests pass
  unchanged except where a tool is deliberately extended.

## Assumptions

- "All missing methods" means every function the vendor documents for StartCLI and the REST API of
  INUBIT 8.1 and 9.0. Internal interfaces of the Workbench are not part of this feature; they
  stay with the `unsupported` opt-ins of features 020 and 021.
- The existing write protection is reused as it is: write enablement per stage, production
  opt-in, two-step confirmation, audit records.
- StartCLI commands need a configured INUBIT client for the server's version, as today. A stage
  without a client gets only the REST-based capabilities.
- Reading the license and changing settings over REST needs the role "System Administrator" for
  the login user. The feature reports a missing role; it does not grant roles.
- INUBIT 6.1 and 7.4 stay read-only and get no new capabilities from this feature.
- User Stories 1 to 4 added five tools; User Stories 5 to 7 add four (run-time data; objects and
  libraries; settings; users), nine in total, within the limit of FR-006.
- User Story 7 reads users the way `read_users` does. The defect IMC-12 (a complete StartCLI
  session on 8.1 that ends with exit code 1 is taken for a failure) must not affect the previews
  and re-reads of User Story 7, whether it is fixed before or with that story.
- `processLog` stays excluded until a version exists on which the endpoint works.
- The start options `--backupFile` and `--backupRepository` are documented only by name. They
  belong to User Story 6 and are classified (reachable or excluded) after a check on a
  non-production system.
- Secret sources are those of features 010 and 011; this feature adds no new kind of source.
- Feature 021 is merged; the trace download of
  021 and the trace switches of this feature stay separate capabilities.

## Out of Scope

- A tool per command or per endpoint (Principle IV of the constitution).
- The portal functions: Tasks, Webapps, Reports and the process documentation.
- Starting or stopping the process engine, and the offline scripts `backup.sh` and `restore.sh`.
- The cache mode of StartCLI and `validateMigrationBackup`.
- Granting roles or rights to the login user so that a capability works.
- Changes on INUBIT 6.1 and 7.4.
- Running the server with the INUBIT root user so that a root-only command works.
- New access through internal Workbench interfaces.
