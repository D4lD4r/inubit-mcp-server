# Live Checks for US5 to US7 and the completion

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
- A command is recorded in the form the server will send it: script mode (`--execCommand`), one client run with its own
  login per command, unless the step says "in a session". The reads `user`, `finger` and
  `dbconnectiontolerance show` run in a session, as the server sends them today.
- After a set: neutralize (`tools/neutralize.py`, `tools/check-identifiers.py`), copy the cases to
  `src/test/resources/fixtures/v8_1/{cli,rest}/` under the prefix named, and write the answers into
  research.md under "Live recording <task> (8.1, <date>)".

## Overview

| Set | Task | Blocks mandate | Checks | Fixture prefix |
|---|---|---|---|---|
| LS-1 Run-time data | T069 | A | L-9, L-10, L-22, L-23 | `admin-runtime-*` |
| LS-2 Objects | T079 | C | L-11 (deletes), L-14, L-20, L-24 | `admin-objects-*`, `admin-model-isconnector*` |
| LS-3 Libraries, EDI rules, keys | T082 | D | L-21, L-25 | `admin-libraries-*` |
| LS-4 Settings | T087 | E | L-11 (configuration), L-16, L-26, L-34 | `admin-settings-change-*` |
| LS-5 Users, groups, roles, passwords | T092 | F | L-15, L-18, L-27, L-28, L-30, L-31, L-32 | `admin-users-change-*` |
| LS-6 Imports and directory | T099 | G | L-12, L-13 | `admin-users-import-*` |
| LS-7 Messages | T101 | H | L-17, L-29, L-33, L-35, L-36 | `admin-messages-*` |
| LS-8 INUBIT 9.0 | T103 | I | every set above on 9.0 | `v9_0`, same prefixes |
| LS-9 Completion and smoke | T103a (steps 1, 2), T107 (steps 3 to 5) | J | L-4, L-19; smoke steps of `quickstart.md` | `admin-model-metadata*`, `admin-tags-*` |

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

**IMC-64** (2026-12-26): L-10 is settled. The feature offers neither the validation nor the import, so step 4, step 7
and the import of step 8 are not run again, also not in LS-8 on 9.0.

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
| 7a | `GET /isconnector?workflowName=L22_ISC&moduleName=<connector>&type=validateWorkflow` with the REST login, once as it is, once with `userType=processEngineUser`, once with `userType=processUser`; then with the end-to-end login of the profile, if it has one | nothing | which login is accepted; answer (L-20) |
| 8 | `POST /isconnector` for `L22_ISC` with a payload built from the vendor page | starts the workflow | accepted with the login of step 7a (L-14)? |

Fallbacks: **L-20** no login accepted: the row `GET /isconnector` is
excluded: `cannot be built from the documentation: authentication not documented`. A login the profile cannot
hold today counts as not accepted.
**L-14** the row is excluded: `cannot be built from the documentation`. The payload is a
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
| 2a | `GET /configurations`, before the values of steps 1 and 2 are set back | nothing | do `SchedulerThreadsCount` and `PrivilegedWorkflowThreadsPercentage` hold the new values (L-26, research D-30)? |
| 3 | `dbconnectiontolerance --help` and the vendor page; `dbconnectiontolerance set …` with the current values | nothing | arguments and answer; the documented limits of fault threshold, drop rate and drop interval (L-34) |
| 4 | `PUT /configurations` with one top-level setting (`TracingMaxBackupIndex`), then `GET /configurations` | one value | are all other settings unchanged (L-11)? |
| 5 | `PUT /configurations` with one nested setting (`AlarmSystem/AlarmSystemInterval`) only, then `GET` | one value | are its siblings unchanged (L-11)? |
| 5a | `PUT /configurations` with the current value of a key that holds a `/` (`MimetypesFileType`, key `application/wsdl+xml`), then `GET` | nothing expected | is the key found, or is a second one created (L-11)? |
| 5b | `PUT /configurations` with the current value of one boolean setting, then `GET`; in the answers of steps 4 and 5 also compare the JSON types (4: a number, 5: a text that holds digits) | nothing expected | does INUBIT keep the JSON type that was sent (L-11)? |
| 6 | `PUT /license` with the license file now installed, if the operator has it | nothing | answer |
| 7 | `startcli --help` and the vendor page for `--backupFile` / `--backupRepository`; one run only if the usage is clear | writes a backup file | what it writes and where (L-16) |

Step 1 is not run with INUBIT's root user, and the server is not restarted for it. Fallbacks: **L-26**
refused: the two rows are excluded: `needs the INUBIT root user`. **Step 2a** `changeConfiguration` refuses these settings
with every answer. If `SchedulerThreadsCount` does not show the new value, or step 1 was refused, the error says that
the setting is probably the number of workflow threads and that this is not verified. **L-11** step 4 changes other settings:
`changeConfiguration` is not offered and a Question card is raised; step 5 changes siblings: only top-level
settings can be changed; step 5a creates a second key: a path with `~1` is refused, and the second key is removed
in the Workbench; step 5b shows another type than the one sent: settings of that type are refused, and the
description says so. **L-34** no limits documented: the rule of data-model.md `DbToleranceChange` applies, and the
description says that INUBIT may refuse a value (outcome `FAILED` with its answer); no usable `set` form: the
row is excluded: `cannot be built from the documentation`. **L-16** unclear: both rows are excluded: `cannot be built from the documentation`.

## LS-5 Users, groups, roles, passwords (T092)

Needs: the credential store with a test entry; no real user is touched.

| # | Command | Changes | Undo | Question |
|---|---|---|---|---|
| 1 | `create -cug L22_GROUP --parentgroup <test group>`; `create -cug L22_SUB --parentgroup L22_GROUP`; `create -cur L22_ROLE --basedon '<role>'`; `create -cur L22_EMPTY`; then `create -cug L22_GROUP …` and `create -cur L22_EMPTY` again | groups, roles | step 8; roles: Workbench | answer; answer for an existing name: refused or changed? |
| 1a | the help of `user`, `finger`, `create` and `delete` (`--help`); every read command it names for groups or roles, once | nothing | – | is there a list of all groups with parent, including `L22_SUB` (L-30), and of all roles, including `L22_EMPTY` (L-31)? |
| 2 | in a session: `create -cu l22user --email 'l22+a_b@example.test' --group L22_GROUP --role L22_ROLE` | user | step 7 | accepted without `--password`? which password then (L-18)? is the quoted address with `+` stored unchanged? |
| 3 | in a session: `create -cu l22pw … --password <test value>`, `passwd --password <test value> l22pw` | user, password | step 7 | does the process list, the session echo or the trace log show the value (L-28)? |
| 4 | `user --setGroup`, `--setAdditionalGroups`, `--addAdditionalGroups`, `--removeAdditionalGroups` for `l22user` | groups | step 7 | answer; does `user l22user` show a row for the additional groups while it has one, and none after the removal (L-32)? |
| 5 | `l22user` gets one workflow, one module, one repository file, and saves a version of an object of another test user | test data | – | – |
| 6 | `DELETE /user/users/l22none` | nothing | – | 200 for an unknown user |
| 7 | `DELETE /user/users/{name}` with `userReferences` false; for a second prepared user true; for a third both true | deletes the test users | import of the export of step 5 | what happens to owned and to only modified objects (L-27)? |
| 8 | `delete --deleteUserGroup L22_GROUP` with a member; after step 7 with the subgroup; then `L22_SUB`, then `L22_GROUP` | groups | – | refusal texts; answer |
| 9 | read the role list and the vendor help for a command that changes a role's rights | nothing | – | L-15 |

Fallbacks: **L-18** `create -cu` refuses a missing password: `secretEntry` becomes required. **L-28** the
value is visible: the password rows are excluded: `secret only on a visible command line`. **L-27** the
objects a cleanup changes cannot be listed: that cleanup choice is refused, because no backup is possible
(FR-018); the fate of owned workflows not shown: the preview says that it is not verified. **L-15** no such
command: the rule "a role change can remove CLI login access" is documented as not reachable. **Step 1** an
existing name is changed instead of refused: `createGroup` and `createRole` are offered only with the list
of L-30 or L-31, and refuse an existing name; without the list their rows are excluded:
`cannot be made safe: an existing name is changed`. This rule also protects additional groups of the login user
that 8.1 may not show (L-32).

Groups and roles that cannot be read (research D-32), per version:

| Check | Fallback |
|---|---|
| **L-30** no group list | `createGroup`: the result says that the group could not be read back. `deleteGroup`, `importUsers` and `importGroups` are not offered; rows excluded: `cannot be made safe: INUBIT does not list the user groups` |
| **L-31** no role list | `createRole`: the result says that the role could not be read back. `importUsers` and `importGroups` are not offered; rows excluded: `cannot be made safe: INUBIT does not list the roles` |
| **L-32** no row for additional groups | they are unknown, not "none": `setGroups`, `addGroups`, `removeGroups`, `deleteGroup`, `importUsers` and `importGroups` are not offered on 8.1; rows excluded: `cannot be made safe: additional groups are not shown`. The directory synchronisation names them as not compared |

## LS-6 Imports and directory (T099)

Steps 1 to 3 are left out if L-30, L-31 or L-32 ended in its fallback: the imports are then not offered.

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

Only while no one but the tester is logged in to the test server. `--who` alone does not prove this: whether it lists a
Workbench login is the question of step 0. The operator therefore confirms in the approval that nobody else uses the server
during the set; if step 0 showed that Workbench logins are listed, `--who` is also run directly before step 1 and must
list no login but the tester's. The forms are those the server will send:
`msgsend` in a stdin session of its own that ends with `exit` (research D-33); `msglist`, `msgread` and `msgdel` after
that session has ended, in script mode, one client run each, with the same login (research D-20). The recording names the
operating system of the StartCLI client. If the prompt does not come back because a quotation mark is still open, the
session is ended and that form counts as failed.

| # | Command | Changes | Question |
|---|---|---|---|
| 0 | the tester logs in to the Workbench with an INUBIT login whose name differs from the operating-system user of that computer, and stays logged in; `startcli.sh … --who <url>`; then the tester logs out | nothing | is the Workbench login listed as a `Toolset` row, and is the name in parentheses the INUBIT login (L-36)? |
| 1 | `msgsend --help`; then in a session `msgsend -s 'L22 test' 'text'` and `exit` | sends a message | who gets it? how is a recipient given (the vendor example puts a group name first; L-29)? |
| 2 | after that session has ended: `msglist`, `msgread <id>`, `msglist` | maybe the read mark | is the message still listed in a later client run (L-35)? row format; does reading mark it (L-17)? |
| 2a | only if step 2 lists no message: the tester logs in to the Workbench with the login of the profile and stays logged in; then steps 1 and 2 again | sends a message | is it listed while another session of its recipient is open (L-35)? |
| 2b | only if step 2a lists no message either: in one session `msgsend -s 'L22 test' 'text'`, `msglist`, `msgread <id>`, `exit` | sends a message | does the message exist inside the sending session at all? Used only to read back steps 3 and 3a |
| 3 | in a session: the same subject and text, `L22 a'b` and `it's`, in three quoting forms, one message each: `'it'\''s'`, `'it\'s'`, `"it's"`; each read back with `msgread` in the way that worked in step 2, 2a or 2b; stop at the first form that comes back unchanged | sends up to three messages | which form carries an apostrophe (L-33)? |
| 3a | in a session, with that form, read back in the same way: subject `-f x`, text `-a "b" \c %PATH% $HOME ü` | sends a message | is every character unchanged, and is a leading `-` not read as an option (L-33)? Once more from a Windows client, if the operator has one |
| 4 | only if step 2 or 2a listed a message: `msgdel <id>`; two more messages as in step 1; `msgdel -a`; `msglist` | deletes the test messages | only the login user's messages, or everyone's (L-29)? |

Fallbacks: **L-36** the Workbench login is not listed, or the name is not the INUBIT login: the preview could not name the
recipients (US7 AS8), so `sendMessage` is not offered on this version; the row `msgsend -s` is excluded: `cannot be made
safe: INUBIT does not list who is logged in` (FR-002, research D-34). Steps 3 and 3a are then left out, because L-33 is
not needed. If step 0 cannot be run, the same holds with the reason `could not be checked: no Workbench login on a test
system`. Steps 1, 2, 2a and 4 still run: the message views and the deletions do not depend on L-36.
**L-29** no form without a recipient: `recipients` becomes a required field (rule in data-model.md) if the vendor's form
is recorded, else `msgsend` is excluded. **L-17** open: the views `messages` and `message`, `deleteMessage` and
`deleteAllMessages` are not offered, because the messages cannot be listed; rows excluded: `could not be
checked: no message to read on a test system`. **L-35** listed only while another session of the recipient is open
(step 2a): offered; the description and an empty list say so. Listed in neither case: the same two views and two
actions are not offered; rows excluded: `cannot be built from the documentation: a later StartCLI run lists no message`;
`sendMessage` does not depend on it. If `msgread` marks a message as read, the description says so
(FR-008). **L-33** no form carries every character of step 3a unchanged, no message can be read back in any way, or
`msgsend` is not a session command:
`sendMessage` is not offered, its rows stay `planned`, and a Question card goes to the Product Engineer,
because refusing characters would narrow FR-020. Not recorded with a Windows client: on Windows a subject or text
with a non-ASCII character is refused before any call as not yet verified there (FR-025); the description says so.

## LS-8 INUBIT 9.0 (T103)

The sets LS-1 to LS-7 on the 9.0 test server, plus the operate forms of T054a. Each set is approved on its
own. A command that behaved differently on 8.1 than documented is run first.

L-32 is answered for 9.0 (T024: a row `Additional user group`). L-30, L-31, L-33, L-35 and L-36 are asked again on 9.0.

**L-36 on 9.0** is the first command of this set (step 0 of LS-7). The 9.0 recording of T028b listed no login, not even
StartCLI's own connection, and no Workbench was connected then. Its answer decides
about 9.0 on its own, whatever 8.1 showed; only an action that A to H did not build needs a Question card first (below):

- **Workbench login listed**: LS-7 runs in full, also if L-36 was answered with no on 8.1. The view `logins` of
  `read_users` is offered on 9.0, and `sendMessage` too if mandate H built it (research D-34).
- **Not listed**: `sendMessage` is not offered on 9.0 and its row is excluded (fallback L-36 of LS-7); the view `logins`
  stays refused as today. Before LS-7 only the operator's confirmation in the approval says that nobody else is logged
  in; without it LS-7 does not run on 9.0, and the message rows get the fallback of L-17.

**Not built on 8.1, possible on 9.0** (research D-34, T103): `sendMessage` if L-36 or L-33 ended in its fallback on 8.1,
`importUsers` and `importGroups` if L-30, L-31 or L-32 did, and every other action or view that A to H left out for its
8.1 answer. If 9.0 answers the check with yes, the commands are still recorded in this set, and a Question card to the
Product Engineer decides whether the action is built for 9.0. Until then its 9.0 rows stay `planned`, and the card blocks mandate J (T104).

## LS-9 Completion and smoke (T103a, T107)

One approval per server covers both parts. Part 1 (steps 1 and 2, task T103a) is the first step of mandate J and
answers the checks left open by US3 and US4. Part 2 (steps 3 to 5) is the smoke test through the tools; it runs
once, in T107, after T105 has built `AdministrationLiveTest`.

Needs: `L22_META_WF`, a throw-away workflow with one metadata entry; for step 2 a test
server with active tagging and a throw-away user `l22tag` with a tag `l22-tag` on one workflow of his own; for
part 2 a throw-away workflow `L22_SMOKE`, a user `l22smoke` created for this set and a secret entry for it.

| # | Command | Changes | Undo | Question |
|---|---|---|---|---|
| 1 | `GET /process/metadata/L22_META_WF` | nothing | – | media type, shape, secret values (L-19) |
| 2 | `tag --tagSetActive 'l22-tag' --tagUser 'l22tag'`, `tag --tagRemoveActive --tagUser 'l22tag'`, each followed by the read of the active tag | the active tag of the test user | the second command | answers; the row of the active tag (L-4) |
| 3 | `operate_server setTraceLevel` to another level (smoke step 5), run by `AdministrationLiveTest` | trace level | set back to the level the preview showed | before and after |
| 4 | `administer_objects deleteWorkflow` of `L22_SMOKE`, all versions (smoke step 7) | deletes the workflow | `restore_backup` on a development node, else import of the backup | backup path; gone in `list_inventory` |
| 5 | `administer_users setPassword` for `l22smoke` with `secretEntry` (smoke step 8) | the password | `administer_users deleteUser` for `l22smoke`, both reference choices false | no password in result, process list and audit |

Steps 3 to 5 run once per version line; each tool shows its preview and asks for its code as for any caller.
The other smoke steps only read or are refused.

Fallbacks: **L-19** no server with metadata: the row `GET /process/metadata/{name}` is excluded: `cannot be built
from the documentation: answer form not recordable`. **L-4** no server with active tagging: `setActiveTag` and `removeActiveTag`
are not offered and their rows are excluded: `could not be checked: no test system with active tagging`.
**Steps 3 to 5** not approved: the smoke test is noted as not run in the validation record and in
`reviews/implementation.md`.
