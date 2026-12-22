FEATURE: specs/022-full-interface-coverage  ROUND: 9

Round 3 of 3 for this revision (US5 to US7, IMC-1). `plan-r7.md` is round 1, `plan-r8.md` is round 2. No Question card of IMC-1 grants an extra round.

Reviewed: commit 8fc6e0ba on branch `022-full-interface-coverage-us5-us7-plan` (PR #143), spec at `4b4b97acc67576e5644ba31b5bc16951fbda72bd`. Part 1 is the result of the independent plan reviewer. Part 2 is the check of the ten Draft mandate cards against the mandate-ready checklist (APEX P2-15). Before this file was written, both major findings were checked again: the four settings of finding 1 are in the recorded 8.1 and 9.0 `admin-configurations.json` and not in the list of research D-30; `ChangeResult` has no component for the export or import result, neither in data-model.md nor in the code.

# Part 1: plan and tasks

Only the open tasks were reviewed: T067 onward, T054a, T066a, T046b and T046c. I checked them against the spec, constitution 2.1.0, the existing code, the coverage TSV and the recorded 8.1 and 9.0 configuration fixtures. This was a read-only review; nothing was built or run.

Findings 1 to 11 of r8 are resolved in the plan documents. The mandate cards were not part of this pass (see part 2).

COVERAGE:
- FR-001, FR-003 → delivered; T104
- FR-002 → T046b, T046c, T089, T098b, T102a, T103a, T104. Every row still `planned` in `interface-coverage.tsv` has a task or a named fallback.
- FR-004 → T074, T078a, T081c, T086, T091, T098b, T100c, T102b, T104
- FR-005, FR-006, FR-007 → tool recipe; T073, T081b, T086, T091, T098a, T100c, T102b, T107 (gap in finding 2)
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
- FR-019b → T100, T100b
- FR-020 → T070, T080, T083, T085, T088, T089, T090, T093a, T102a (gap in finding 1)
- FR-021 → T075, T076
- FR-022 → T077, T085, T090, T093a, T098
- FR-023, FR-024 → T068, T072a, all change services
- FR-025, FR-026 → T054a, T066a, T069, T079, T082, T087, T092, T099, T101, T103, T103a to T103d
- FR-027 → delivery recipe, T104, T106
- US2 AS6 → T102
- US3 AS6 (metadata), AS8 → T046b, T046c, or the fallback in T104
- US4 on 9.0 → T054a, T066a, T103; active tag → T103a
- US5 AS1, AS2, AS4, AS6 to AS9, AS11 to AS13 → T072a
- US5 AS3, AS5 → T072
- US5 AS10 → T072, T072a
- US6 AS1, AS2, AS9, AS10, AS12, AS16, AS17 → T081a
- US6 AS3, AS4, AS20 → T084
- US6 AS8, AS14, AS15 → T085
- US6 AS5, AS11 → T089 (can be bypassed through T090, finding 1)
- US6 AS7, AS13, AS18, AS19, AS21 → T089
- US6 AS6 → T090
- US7 AS1 → T096, T098
- US7 AS2, AS3 → T098
- US7 AS4 → T094, T096, T098
- US7 AS5, AS14 → T097
- US7 AS6 → T100, T100a
- US7 AS7, AS12, AS13 → T100b
- US7 AS8 → T102a
- US7 AS9, AS10 → T096
- US7 AS11 → T100a
- SC-001 → T104
- SC-003, SC-004 → tool recipe
- SC-005 → leak tests
- SC-007, SC-009 → T107

No requirement is without a task. No open task is without a requirement or a justification in the plan.

CROSS-CHECK:
- contracts/mcp-tools-delta.md `transfer_runtime_data` `conditions`, `excludeModel` ↔ data-model.md `ExportCondition`, `ExportFilter`: ok
- `fileName` ↔ "Validation rules" (D-4); `operationId` ↔ UUID: ok
- `export`, `import` results "inside `ChangeResult`" ↔ `ChangeResult`: mismatch (finding 2)
- `validate` ↔ `ArchiveValidation`: ok
- `listBlocked` ↔ `BlockedProcess`: ok
- outcome `UNKNOWN` ↔ `ChangeResult.outcome`, `AuditRecord`: ok
- `administer_objects` fields ↔ "Inputs of US6 and US7": ok
- `rename.kind`, `name`, `newName` ↔ `RenameRequest`; name pattern ↔ `CliCommand.VALUE`, `REPOSITORY_PATH` in the code: ok
- `setDbConnectionTolerance.*` ↔ `DbToleranceChange`: ok
- `setWorkflowThreads.count`, `setPrivilegedShare.percent` ↔ "Validation rules": ok for these actions
- `changeConfiguration.changes[].path`, `value`, `secretEntry` ↔ `ConfigurationChange`, "Type of a configuration value": names, types and path form ok; the list limit is missing (finding 3)
- `administer_users` fields, including `recipients` and `messageId` ↔ "Inputs of US6 and US7": ok
- `sendMessage.subject`, `text` ↔ `MessageRequest`: ok
- `file` inputs ↔ `UploadType`; contracts/configuration-delta.md `uploads.*` ↔ `UploadsConfig`: ok
- contracts/configuration-delta.md `administration.*` ↔ `AdministrationConfig`: ok
- `secretEntry` ↔ `SecretEntryName`: ok
- `read_users` `messages`, `message` ↔ `MessageSummary`, `MessageText`: ok
- contracts/coverage-list.md states, `waits` (`L-1` to `L-34`) ↔ `CoverageState`, `CoverageEntry`: ok
- error codes: no new code; `PRECONDITION_FAILED` for an existing login matches T096: ok
- research.md D-30 names ↔ recorded 8.1 and 9.0 `admin-configurations.json`: ok, all exist in both
- research.md "Live checks" ↔ live-checks.md: ok

FINDINGS:
- [major] 1. research D-30, T090 (`ProtectedSettings`), contract `changeConfiguration` – The generic configuration change bypasses the limits of the dedicated actions.
  - Both recorded configurations hold `PrivilegedWorkflowThreadsPercentage`, `PrivilegedWorkflowThreadsAbsolute`, `PrivilegedWorkflowThreadsSelectionType` and `SchedulerThreadsCount`. None is in the list of D-30.
  - `changeConfiguration` checks a number only for its JSON type. A privileged share of 120 would be accepted, although US6 AS11 and FR-020 limit it to 0 … 99.
  - `SchedulerThreadsCount` looks like the number of workflow threads: the 8.1 recording has 401 there and 401 in `NumberSchedulerThreads` of `/system/info`. If it is, a value above the license is accepted too, against AS5. No document names this question.
  - Expected change:
    - Refuse these settings in `changeConfiguration` before any call and name `setPrivilegedShare` or `setWorkflowThreads` as the way, or apply the same limits there.
    - Add a read of `GET /configurations` after LS-4 steps 1 and 2, to settle whether these are the same values. Until then `SchedulerThreadsCount` is refused.
    - Say in D-30 that the list also holds settings with an action of their own, and add one test case per setting to `ProtectedSettingsTest`.
- [major] 2. contracts/mcp-tools-delta.md `transfer_runtime_data` "Result" ↔ data-model.md `ChangeResult`; T068, T071, T072a; plan.md touch set A – There is no place defined for the export and import results.
  - The contract puts `RuntimeExport` and `RuntimeImport` "inside `ChangeResult`". The data model gives `ChangeResult` no such field, and neither does the existing record. The contract names no output field either, although it does for `validation` and `page`.
  - Operation id, host and archive path are the core of US5 AS1 and AS4, and Principle IV requires a documented output shape.
  - The choice affects the scope. A new record component changes `ChangeResult.java`, `ServerOperationService`, `TagAdministrationService`, `OperateServerToolTest` and `ManageTagsToolTest`. None of them is in touch set A.
  - Expected change: name the output fields in contract and data model, for example `runtimeExport?` and `runtimeImport?` beside the change result in a result type of this tool. Name the type in T071 or T072a. If `ChangeResult` itself is extended, add the files above to the touch set and keep the output of `operate_server` and `manage_tags` unchanged.
- [minor] 3. contract `changeConfiguration`, data-model.md `ConfigurationChange` – The limit of 1 to 20 changes, each path once, stands only in D-23 and T090. FR-007 asks for documented limits. Expected change: write `changes[1..20]` and the rule for a repeated path into both documents.
- [minor] 4. T094, T095 – T094 uses `UserAdministrationPort.additionalGroupsShown()`, but T095 creates that port. In the given order T094 does not compile. Expected change: put T095 first, or create the port interface in T094.
- [minor] 5. T100 to T100b, T102a – No task names the adapter methods that send the imports, the synchronisation and the messages. Touch sets G and H list `CliUserAdministrationRunner` and `UserAdministrationPort`, but the tasks name only the `CliCommand` and `CliSessionCommand` forms. Expected change: name runner, port methods, the parser of the import protocol and `CliUserAdministrationRunnerTest` in T100 and T102a.
- [minor] 6. T102, touch set H – The leak check for message texts belongs to `read_users`, whose test is `security/ReadUsersSecretLeakTest`. The touch set holds only `UserAdminSecretLeakTest`. Expected change: add the file to T102 and to touch set H.
- [minor] 7. T103b to T103d, touch set I – Differences on 9.0 can change tool descriptions: `ReadUsersTool` and `ReadModelDetailsTool` already hold sentences about 9.0, and their tests check them. Touch set I has neither `M/mcp/tools` nor `T/mcp/tools`, and the tasks do not mention descriptions. Expected change: add the tool classes and tests of US4 to US7, or state that such a difference needs a Question card.
- [minor] 8. research D-11, D-16, first part of D-25 – They still name `--overwriteUserRoles` as an import of its own and leave out `--importUser`. The revision in D-25 corrects this, but an implementer who follows the reference to D-11 or D-16 reads the old form. Expected change: correct the lists in place.

The constitution check is otherwise plausible, and no deviation is hidden. The planned dependencies point inward: tools use application services, services use ports, and adapters implement the ports. I found no unnecessary layer or dependency.

# Part 2: Draft mandate cards against the mandate-ready checklist

| Mandate | Result |
|---|---|
| A IMC-3 | card complete; touch set depends on finding 2 |
| B IMC-52 | complete |
| C IMC-4 | complete |
| D IMC-53 | complete |
| E IMC-54 | card complete; scope depends on finding 1 (settings refused in `changeConfiguration`, LS-4) |
| F IMC-5 | complete |
| G IMC-55 | complete |
| H IMC-56 | card complete; touch set gains one test file with finding 6 (minor) |
| I IMC-57 | card complete; touch set or a rule for descriptions with finding 7 (minor) |
| J IMC-58 | complete |

Met by all ten cards: spec IDs at the merged commit; executable success criteria; explicit non-goals that exclude no scenario of the own scope; known unknowns with the live set as first step where one is needed; autonomy level and risk class; `requires` as a chain without a cycle; accountable human. No Question card is open on the spec IDs.

Checked by script: the touch set of every card is identical to the one in plan.md; every open task belongs to exactly one mandate; the class names in the tasks were compared with the touch sets. Existing files found outside a touch set are only used by the tasks, not changed. Finding 11 of r8 is resolved. Nothing was built or run.

No finding shows a gap in the spec.

VERDICT: CHANGES_REQUESTED (0 blocker, 2 major, 6 minor)
