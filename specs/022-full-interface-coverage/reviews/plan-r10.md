FEATURE: specs/022-full-interface-coverage  ROUND: 10

Round 4 of 4 for this revision (US5 to US7, IMC-1): three rounds (`plan-r7.md` to `plan-r9.md`) and the extra round granted by the answer on IMC-59 (decisions/0023). No round is left.

Reviewed: commit 0ca354b6 on branch `022-full-interface-coverage-us5-us7-plan` (PR #143), spec at `4b4b97acc67576e5644ba31b5bc16951fbda72bd`. Part 1 is the result of the independent plan reviewer. Part 2 is the check of the ten Draft mandate cards against the mandate-ready checklist (APEX P2-15). Before this file was written, both major findings were checked again:

- Finding 1: `CliSettingsRunner.session` accepts an exit code other than 0 only if a block starts with `EXECUTION ERROR`. The fixture `v8_1/cli/admin-tags-user-no-active-tag-session` is a complete 8.1.17 session with exit code 1 and no such block. T093, which corrects this, is in mandate F, after mandate E.
- Finding 2: LS-7 runs all commands in one stdin session. T102 and T102a build `msglist`, `msgread` and `msgdel` as `CliCommand`; only `msgsend` goes through the session.

# Part 1: plan and tasks

Scope: the open tasks (T067 onward, T054a, T066a, T046b, T046c), checked against the spec, constitution, code, coverage TSV and recorded 8.1/9.0 fixtures. I only read files; nothing was built or run. I did not check the mandate cards.

All eight findings of r9 are resolved in the plan documents. Both majors below are new. They concern text that was already there in earlier rounds, not the r9 fixes.

COVERAGE:
- FR-001, FR-003 → delivered; T104
- FR-002 → T046b, T046c, T081c, T086, T089, T091, T098b, T102a, T103a, T104
- FR-004 → T074, T078a, T081c, T086, T091, T098b, T100c, T102b, T104
- FR-005, FR-006, FR-007 → tool recipe; T073, T081b, T086, T091, T098a, T100c, T102b, T107
- FR-008 → T072, T102
- FR-009, FR-011, FR-012, FR-013 → delivered; T102 for the message views
- FR-010 → T090, T100, T102, leak checks
- FR-014, FR-015 → tool recipe, T072a, all change services
- FR-016 → T067
- FR-016a → T072, T072a
- FR-017 → T072a, T084, T100a, T100b, T102a
- FR-018 → T081, T081a, T085, T097
- FR-019 → T090, T094
- FR-019a → delivered; T103a, T104
- FR-019b → T100, T100a, T100b
- FR-020 → T070, T080, T083, T085, T088, T089, T090, T093a, T102a
- FR-021 → T075, T076
- FR-022 → T077, T085, T090, T093a, T098
- FR-023, FR-024 → T068, T072a, all change services
- FR-025, FR-026 → T054a, T066a, T069, T079, T082, T087, T092, T099, T101, T103, T103a to T103d (gap for messages: finding 2)
- FR-027 → delivery recipe, T104, T106
- US2 AS6 → T102 (finding 2)
- US3 AS6 (metadata), AS8 → T046b, T046c, or the fallback in T104
- US4 on 9.0 → T054a, T066a, T103; active tag → T103a
- US5 AS1, AS2, AS4, AS6 to AS9, AS11 to AS13 → T072a
- US5 AS3, AS5 → T072
- US5 AS10 → T072, T072a
- US6 AS1, AS2, AS9, AS10, AS12, AS16, AS17 → T081a
- US6 AS3, AS4, AS20 → T084
- US6 AS8, AS14, AS15 → T085
- US6 AS5, AS7, AS11, AS18, AS19, AS21 → T089
- US6 AS13 → T089 (blocked on 8.1 by finding 1)
- US6 AS6 → T090
- US7 AS1 → T096, T098
- US7 AS2, AS3 → T098
- US7 AS4 → T094, T096, T098
- US7 AS5, AS14 → T097
- US7 AS6 → T100, T100a
- US7 AS7, AS12, AS13 → T100b
- US7 AS8 → T102a (finding 2)
- US7 AS9, AS10 → T096
- US7 AS11 → T100a
- SC-001 → T104
- SC-002 → delivered (US1, US2)
- SC-003, SC-004 → tool recipe
- SC-005 → leak tests
- SC-006 → bounded results in each service and tool task
- SC-007, SC-009 → T107
- SC-008 → T068, all change services

No requirement is without a task. No open task is without a requirement or a justification in the plan.

CROSS-CHECK:
- contracts/mcp-tools-delta.md `transfer_runtime_data` `conditions`, `excludeModel` ↔ data-model.md `ExportCondition`, `ExportFilter`, research D-5: ok
- `fileName`, `operationId` ↔ "Validation rules": ok
- `result`, `runtimeExport?`, `runtimeImport?`, `warnings` ↔ `RuntimeTransferService.Response.Completed`, `RuntimeExport`, `RuntimeImport`: ok (r9 finding 2 resolved; matches the nested `Response.Completed` in `ServerOperationService`)
- presence of the two fields per outcome ↔ `ChangeResult.outcome`: ok
- `validation` ↔ `ArchiveValidation`; `page` ↔ `BlockedProcess`: ok
- outcome `UNKNOWN` ↔ `ChangeResult.outcome`, `AuditRecord`: ok
- `administer_objects` fields ↔ "Inputs of US6 and US7", `RenameRequest`: ok
- `setDbConnectionTolerance.*` ↔ `DbToleranceChange`: ok
- `setWorkflowThreads.count`, `setPrivilegedShare.percent` ↔ "Validation rules": ok
- `changeConfiguration.changes[1..20]`, `path`, `value`, `secretEntry` ↔ `ConfigurationChange`, "Type of a configuration value": ok (r9 finding 3 resolved)
- `administer_users` fields, `recipients`, `messageId`, `subject`, `text` ↔ "Inputs of US6 and US7", `MessageRequest`: ok
- `file` inputs ↔ `UploadType`; contracts/configuration-delta.md `uploads.*` ↔ `UploadsConfig`: ok
- contracts/configuration-delta.md `administration.*` ↔ `AdministrationConfig`: ok
- `secretEntry` ↔ `SecretEntryName`: ok
- `read_users` `messages`, `message` ↔ `MessageSummary`, `MessageText`: ok
- contracts/coverage-list.md states, `waits` (`L-1` to `L-34`) ↔ `CoverageState`, `CoverageEntry`: ok
- error codes: no new code; the use of `PRECONDITION_FAILED` matches T096: ok
- research.md D-30 names ↔ recorded 8.1 and 9.0 `admin-configurations.json`: ok, all exist in both (r9 finding 1 resolved)
- research.md "Live checks" ↔ live-checks.md, ids and sets: ok
- live-checks.md LS-7 command form ↔ T102, T102a command form: mismatch (finding 2)

FINDINGS:
- [major] 1. T093 (mandate F), T088, T089 (mandate E), research D-31 – The fix for sessions that end with exit code 1 comes after the first task that needs it.
  - On 8.1.17 a complete session without any refused command ended with exit code 1 (recorded in T055 run 1, fixture `admin-tags-user-no-active-tag-session`).
  - `CliSettingsRunner.session` accepts exit code 1 only if one block starts with `EXECUTION ERROR`. A session with only `dbconnectiontolerance show` has no such block. The root-only reads are excluded on 8.1, so they are not in the session either.
  - The preview of `setDbConnectionTolerance` must show the current values, and its result re-reads them (US6 AS13, FR-024). On 8.1 both reads would then fail in mandate E, which merges before F.
  - D-31 and the spec assumption name only US7 as affected.
  - Expected change:
    - Move T093, or at least its `CliSettingsRunner` and `CliSessionParser` part, before T088. Keep "skipped if IMC-12 was released before".
    - Add to the touch set of E the files this part changes that are not in it yet, for example `CliSessionParser`, `CliTagAdminRunner` and their tests.
    - Extend D-31 and the "Across Intents" note to mandate E.
    - Add a test in T089 or T093: a session with only the tolerance read and exit code 1 is read.
- [major] 2. live-checks.md LS-7, T102, T102a – Three message commands are recorded in another form than the server will send.
  - LS-7 says that all commands run in one stdin session. T102 and T102a build `msglist`, `msgread`, `msgdel <id>` and `msgdel -a` as `CliCommand`, which means script mode with a new login for each command. Only `msgsend` uses the session.
  - `msgsend` addresses logged-in users. Nobody has checked whether a message is still listed after the session that received it has ended. If it is not, the views `messages` and `message` and both deletions always find nothing, although LS-7 looked successful.
  - The two forms have differed before: `-who` is not a session command on 8.1 (T028). LS-5 names the session form step by step; LS-7 does not separate the forms.
  - This assumption decides whether US2 AS6 and the deletions of US7 AS8 work. No document names it, and FR-025 wants the offered form recorded.
  - Expected change:
    - In LS-7 run only `msgsend` in the session. Run steps 2 and 3 in script mode, after that session has ended.
    - Add the question whether the message is still listed then, to L-17 or as a check of its own. Give it a fallback, for example sending all message commands in one session, or not offering them.
    - Align T102, T102a and research D-20 and D-33 with the chosen form.
- [minor] 3. T068, T078, research D-29 – D-29 maps a recorded refusal text to `FAILED`. T078 turns every 200 answer with an error text in `responsedata` into `UNEXPECTED_RESPONSE`, and `SendFailure` decides per `ErrorCode`. A clear refusal by INUBIT would then be reported as `UNKNOWN`. Expected change: say how a recorded refusal in a 200 answer is told apart from an unreadable one, and add a case to `SendFailureTest` or the adapter tests.
- [minor] 4. research D-30 – The list is meant to hold every setting that another action changes. `ExecuteQueuedProcesses` is in both recorded configurations and looks like the value behind `maintenance -eq` (`operate_server setMaintenance` with `executeQueued`). It is neither listed nor mentioned. Expected change: add it, or say why it stays changeable, as done for `GUIThreadsCount`.

The constitution check is otherwise plausible, and I found no hidden deviation. The planned dependencies point inward: tools use application services, services use ports, and adapters implement the ports. I found no unnecessary layer or new dependency. No finding shows a gap in the spec.

# Part 2: Draft mandate cards against the mandate-ready checklist

| Mandate | Result |
|---|---|
| A IMC-3 | complete |
| B IMC-52 | complete |
| C IMC-4 | complete |
| D IMC-53 | complete |
| E IMC-54 | card complete; tasks and touch set depend on finding 1 |
| F IMC-5 | card complete; loses T093 or a part of it with finding 1 |
| G IMC-55 | complete |
| H IMC-56 | card complete; LS-7 and the command form depend on finding 2 |
| I IMC-57 | complete |
| J IMC-58 | complete |

Met by all ten cards: spec IDs at the merged commit; executable success criteria; explicit non-goals that exclude no scenario of the own scope; known unknowns with the live set as first step where one is needed; autonomy level and risk class; `requires` as a chain without a cycle, also as links on the board; accountable human. No Question card was open on the spec IDs at the time of the review.

Checked by script: the touch set of every card, with its shared groups, is identical to the one in plan.md. Nothing was built or run.

VERDICT: CHANGES_REQUESTED (0 blocker, 2 major, 2 minor)
