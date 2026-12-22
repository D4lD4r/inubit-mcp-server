# Live Checks for US5 to US7

**Feature**: 022-full-interface-coverage. Decision: research D-26, D-28. This file is the exact
request behind each Owner action: the commands, what they change and how to undo them.

## Rules

- Only on a non-production server. The operator approves each set for one named server (FR-026,
  APEX P2-04); the procedure, the approval line and the private recording folder are those of
  [docs/live-tests.md](../../docs/live-tests.md), "Recording administration commands (feature 022)".
- One set is one Owner action card. It blocks the mandate named here. The mandate starts when the
  set has run, or when the operator says that a check cannot be run; then its fallback applies.
- Commands run once, in the order given. A command that ends without an answer is not sent again;
  the state is read first.
- Only throw-away objects with fictitious names (`L22_*`, `l22test*`). Before a set starts, the
  read commands show that no object of these names exists.
- Passwords are test values, typed at the prompt or read from the credential store, never written
  into the approval, a card or a fixture. On a shared host no secret goes on a command line; LS-5
  says how the check for a visible secret is done.
- StartCLI commands are written without `--execCommand`. `<…>` is filled in by the operator.
- After a set: neutralize (`tools/neutralize.py`, `tools/check-identifiers.py`), copy the cases to
  `src/test/resources/fixtures/v8_1/{cli,rest}/` under the prefix named, and write the answers into
  research.md under "Live recording <task> (8.1, <date>)".

## Overview

| Set | Task | Blocks mandate | Checks | Fixture prefix |
|---|---|---|---|---|
| LS-1 Run-time data | T069 | A | L-9, L-10, L-22, L-23 | `admin-runtime-*` |
| LS-2 Objects | T079 | C | L-11 (deletes), L-14, L-24 | `admin-objects-*` |
| LS-3 Libraries, EDI rules, keys | T082 | D | L-21, L-25 | `admin-libraries-*` |
| LS-4 Settings | T087 | E | L-11 (configuration), L-16, L-26 | `admin-settings-change-*` |
| LS-5 Users, groups, roles, passwords | T092 | F | L-15, L-18, L-27, L-28 | `admin-users-change-*` |
| LS-6 Imports and directory | T099 | G | L-12, L-13 | `admin-users-import-*` |
| LS-7 Messages | T101 | H | L-17, L-29 | `admin-messages-*` |
| LS-8 INUBIT 9.0 | T103 | I | every set above on 9.0 | `v9_0`, same prefixes |

## LS-1 Run-time data (T069)

Needs: a test workflow that reaches `WAITING` or `ERROR` and sets one user-defined Queue Manager
column; two processes of it with the value `l22test`, and one with the value `l22other`. Connect to
one node, not to a load balancer (the vendor recommends it: the archive lies on the node that ran the
export).

| # | Command | Changes | Undo | Question |
|---|---|---|---|---|
| 1 | `process --help` | nothing | – | usage text; is there a way to count matches or to list operations without an id (L-9, L-22)? |
| 2 | `process export l22a.zip --excludeModel --filterExpression '<col>=l22test'` | blocks the two test processes, writes an archive | step 5 or 6 | answer form; which states are blocked |
| 3 | `process listBlocked <op>` | nothing | – | row format; ids and count |
| 4 | `process validateExport l22a.zip`, then with the absolute path of step 2 | nothing expected | – | is a bare file name read from the backup folder of the server (L-10)? does the validation change anything? |
| 5 | `process resume <op>` | the two processes run on | – | answer form; is a number reported? |
| 6 | `process export l22a.zip …` again (the name exists now) | blocks the processes | step 9 | is the archive overwritten, refused or renamed (L-23)? |
| 7 | `process import l22a.zip` on a second test server, else on the same one | creates blocked processes | step 9 there | bare name (L-10); answer form; id equal to the one of the export? |
| 8 | `process listBlocked <random uuid>`; `process import l22missing.zip` | nothing | – | answer for an unknown id and a missing file |
| 9 | `process deleteBlocked <op>` for every open id | deletes the test processes | none: test data | answer form; is a number reported? |
| 10 | read only: file names inside the archive, the trace log lines of steps 2 and 7, `queueLog` rows of the blocked processes | nothing | – | does one of them hold the operation id (L-22)? |

Fallbacks: **L-9** the preview says the number is unknown. **L-10** if the import or the validation reads
a bare name from another place than the server's backup folder (the vendor page can be read as "a path
the StartCLI client sees"), the two actions are not offered, their rows stay `planned`, and a Question
card goes to the Product Engineer, because the spec would change. **L-22** no way found: the texts say so
(US5 AS13). **L-23** unknown: the preview says that an existing archive may be overwritten.

## LS-2 Objects (T079)

Needs: throw-away workflows `L22_WF` (three versions, the middle one neither tagged nor active) and
`L22_REF` (references `L22_WF`), a module `L22_MOD` with three versions, a metadata entry `L22_META`,
the repository folder `/Root/<owner>/l22` with two files, and a workflow `L22_ISC` with an IS Connector.
All are exported first; that export is the undo.

| # | Command | Changes | Question |
|---|---|---|---|
| 1 | `rename --renameWorkflow L22_WF --renameTo L22_WF2`, then read `L22_REF` | name | are references updated (L-24)? answer form |
| 2 | `rename --renameModule`, `--renameMetadata`, `--renameFile <full path>`, `--renameDirectory <full path>`, each `--renameTo` | name | the same (L-24) |
| 3 | `DELETE /diagrams/L22_WF2/version/<middle>`, `DELETE /modules/{id}/version/<middle>` | one version | is `{id}` the name or the number? (L-11) |
| 4 | the same for the latest version | nothing expected | the refusal text (vendor: first, latest and active version cannot be deleted) |
| 5 | `DELETE /diagrams/L22_WF2`, `DELETE /modules?moduleName=`, `DELETE /modules/{id}` | all versions | answer; answer for an unknown name |
| 6 | `DELETE /repository?repositoryFilePath=` for a file, then the folder | file, folder | does it take a folder? |
| 7 | `import --importMetadata --importFile <registry export with L22_META changed>` | the metadata registry | replaces only the entries in the file, or the whole registry? protocol printed? |
| 8 | `POST /isconnector` for `L22_ISC` with a payload built from the vendor page | starts the workflow | accepted, and with which login (L-14, L-20)? |

Fallbacks: **L-14** the row is excluded: `cannot be built from the documentation`. The payload is a
serialized Java object of a vendor library; one attempt is enough. **L-24** the description says that
references may break. **Step 6** folder refused: only files are offered. **Step 7** if the whole registry
is replaced, the preview says so.

## LS-3 Libraries, EDI rules, keys (T082)

Needs: a self-built empty test jar as `l22-driver.jar` and `l22-plugin.jar`, a test EDI rule file
`l22-rule.xml`, a self-signed test keystore, and a throw-away module with a keystore property.

| # | Command | Changes | Undo | Question |
|---|---|---|---|---|
| 1 | `PUT /libraries` (driver, then plugin) | uploads the jar | step 6 | answer; restart notice |
| 2 | `library --list --type driver`, `--type plugin` | nothing | – | the row format with files present (L-21) |
| 3 | `PUT /libraries` with the same name | replaces the file | step 6 | overwritten or refused (L-25)? |
| 4 | `plugin --help`; `plugin --register --pluginName L22 --pluginGroup L22 --serverClass l22.Test`; `plugin --deregister --pluginName L22` | registers, deregisters | the second command | accepted without a license? answer |
| 5 | `PUT /edirules` with `l22-rule.xml`, twice | writes a repository file | `DELETE /repository` | the path written; overwritten? (L-25) |
| 6 | `DELETE /libraries/l22-driver.jar?libraryType=Driver`; `library --deleteAll --type plugin` only if step 2 shows no other plug-in | deletes the test files | none: test files | answer; answer for an unknown name |
| 7 | `PUT /keys` for the throw-away module | the module's keystore | delete the module | answer; new module version? |

Fallbacks: **L-21** open: `deleteLibrary` is not offered and `deleteAllLibraries` previews the count only.
**L-25** unknown: the preview says that a file of the same name may be replaced without a backup. **Step 4**
refused for a missing license: the plug-in rows are excluded: `could not be checked: needs a licensed
plug-in`.

## LS-4 Settings (T087)

The operator notes every current value first; the undo of each change is setting it back.

| # | Command | Changes | Question |
|---|---|---|---|
| 1 | `threads setNumberOfWorkflowThreads <current + 1>` with the profile's login | thread number after a restart | allowed for a login other than root (L-26)? answer |
| 2 | `privilegedWorkflows setThreadsPercentage <current + 1>` | share after a restart | the same (L-26) |
| 3 | `dbconnectiontolerance --help`; `dbconnectiontolerance set …` with the current values | nothing | arguments, ranges, answer |
| 4 | `PUT /configurations` with one top-level setting (`TracingMaxBackupIndex`), then `GET /configurations` | one value | are all other settings unchanged (L-11)? |
| 5 | `PUT /configurations` with one nested setting (`AlarmSystem/AlarmSystemInterval`) only, then `GET` | one value | are its siblings unchanged (L-11)? |
| 6 | `PUT /license` with the license file now installed, if the operator has it | nothing | answer |
| 7 | `startcli --help` and the vendor page for `--backupFile` / `--backupRepository`; one run only if the usage is clear | writes a backup file | what it writes and where (L-16) |

Step 1 is not run with INUBIT's root user, and the server is not restarted for it. Fallbacks: **L-26**
refused: the two rows are excluded: `needs the INUBIT root user`. **L-11** step 4 changes other settings:
`changeConfiguration` is not offered and a Question card is raised; step 5 changes siblings: only top-level
settings can be changed. **L-16** unclear: both rows are excluded: `cannot be built from the documentation`.

## LS-5 Users, groups, roles, passwords (T092)

Needs: the credential store with a test entry; no real user is touched.

| # | Command | Changes | Undo | Question |
|---|---|---|---|---|
| 1 | `create -cug L22_GROUP --parentgroup <test group>`; `create -cur L22_ROLE --basedon '<role>'`; `create -cur L22_EMPTY` | group, roles | step 8; roles: Workbench | answer; how are groups and roles read back? |
| 2 | in a session: `create -cu l22user --email l22@example.test --group L22_GROUP --role L22_ROLE` | user | step 7 | accepted without `--password`? which password then (L-18)? |
| 3 | in a session: `create -cu l22pw … --password <test value>`, `passwd --password <test value> l22pw` | user, password | step 7 | does the process list, the session echo or the trace log show the value (L-28)? |
| 4 | `user --setGroup`, `--setAdditionalGroups`, `--addAdditionalGroups`, `--removeAdditionalGroups` for `l22user` | groups | step 7 | answer; does `user l22user` show them? |
| 5 | `l22user` gets one workflow, one module, one repository file, and saves a version of an object of another test user | test data | – | – |
| 6 | `DELETE /user/users/l22none` | nothing | – | 200 for an unknown user |
| 7 | `DELETE /user/users/{name}` with `userReferences` false; for a second prepared user true; for a third both true | deletes the test users | import of the export of step 5 | what happens to owned and to only modified objects (L-27)? |
| 8 | `delete --deleteUserGroup L22_GROUP` once with a member, once empty | group | – | refusal text; answer |
| 9 | read the role list and the vendor help for a command that changes a role's rights | nothing | – | L-15 |

Fallbacks: **L-18** `create -cu` refuses a missing password: `secretEntry` becomes required. **L-28** the
value is visible: the password rows are excluded: `secret only on a visible command line`. **L-27** the
objects a cleanup changes cannot be listed: that cleanup choice is refused, because no backup is possible
(FR-018).

## LS-6 Imports and directory (T099)

| # | Command | Changes | Undo | Question |
|---|---|---|---|---|
| 1 | an export of one test user, one group and one role in the Workbench | nothing | – | the file format (L-12) |
| 2 | `import --importUser <parent> --importFile <file> --overwriteUserRoles false`, then `true` with a changed role | test users, role | `DELETE /user/users/{name}` | protocol; what `true` replaces |
| 3 | `import --importUserGroup <parent> --importFile <file> --overwriteUserRoles false` | test group | `delete --deleteUserGroup` | the same |
| 4 | `finger` and `user` of a directory-managed user, and that user in `GET /user/users` | nothing | – | how it is marked (L-13) |
| 5 | `import --importLDAPDetails --importFile <file>`, `import --syncLDAPUsers`: only on a test server with its own test directory | directory details, users | operator restores the server | format, answer |

Fallbacks: **L-12** login, group or role cannot be found reliably in the file: the import rows are excluded:
`cannot be made safe`. **L-13** no marker: `syncLdapUsers` and `importLdapDetails` are always refused and
their rows are excluded: `cannot be made safe`. **Step 5** no test directory: excluded: `could not be
checked: no test system with a directory service`.

## LS-7 Messages (T101)

Only while no one but the tester is logged in to the test server (`--who`).

| # | Command | Changes | Question |
|---|---|---|---|
| 1 | `msgsend --help`; `msgsend -s 'L22 test' 'text'` | sends a message | who gets it? how is a recipient given (the vendor example puts a group name first; L-29)? |
| 2 | `msglist`, `msgread <id>`, `msglist` | maybe the read mark | row format; does reading mark it (L-17)? |
| 3 | `msgdel <id>`; two more messages; `msgdel -a` | deletes the test messages | only the login user's messages, or everyone's (L-29)? |

Fallbacks: **L-29** no form without a recipient: `recipients` becomes a required field if the vendor's form
is recorded, else `msgsend` is excluded. **L-17** open: `deleteAllMessages` is not offered, because the
preview cannot list the messages.

## LS-8 INUBIT 9.0 (T103)

The sets LS-1 to LS-7 on the 9.0 test server, plus the operate forms of T054a. Each set is approved on its
own. A command that behaved differently on 8.1 than documented is run first.
