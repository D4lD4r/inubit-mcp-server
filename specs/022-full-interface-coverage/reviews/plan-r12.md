FEATURE: specs/022-full-interface-coverage  ROUND: 12

Round 6 of 7 for this revision (US5 to US7, IMC-1): three rounds (`plan-r7.md` to `plan-r9.md`), one extra round each granted by the answers on IMC-59 and IMC-60, and two granted by the answer on IMC-61 (decisions/0023). One round is left, `plan-r13.md`.

Reviewed: commit 20f791d0 (branch head 1b6d5e96, handoff only) on branch `022-full-interface-coverage-us5-us7-plan` (PR #143), spec at `4b4b97acc67576e5644ba31b5bc16951fbda72bd`. Part 1 is the result of the independent plan reviewer. Part 2 is the check of the ten Draft mandate cards against the mandate-ready checklist (APEX P2-15). Before this file was written, the major finding was checked again:

- T102a builds `sendMessage` "only if L-36 showed on 8.1 that `--who` lists a Workbench login by its INUBIT login".
- D-34 and LS-8 offer `sendMessage` on 9.0 when L-36 is answered with yes there, "whatever 8.1 showed".
- T103 excepts "the two results of L-36" from the rule that a changed action needs a Question card.
- Touch set I does not hold `MessageRequest`, `UserAdministrationPort`, `CliSessionCommand` or the `administer_users` schemas.

# Part 1: plan and tasks

Scope: the open tasks (T054a, T066a, T046b, T046c, T067 to T107; mandates A to J). I checked them against the spec, constitution gates, contracts, data model, coverage TSV, earlier reviews and the code the r11 fixes touch. This was a read-only review: nothing was built or run, and I did not check the mandate cards. The git diff was not available, so I read the current state of the documents.

| r11 finding | State | Evidence |
|---|---|---|
| 1 (recipients on 9.0) | resolved for the case r11 described; the fix leaves one combination open (finding 1) | L-36, D-34, LS-7 step 0, LS-8, T102a, T103d, contract, touch set I |
| 2 (L-35 in the contract) | resolved | `read_users` and `administer_users` name L-17 and L-35, `deleteMessage` is included, and the "another session" sentence is there |
| 3 (`InubitRefusal` loses its type) | resolved | D-29, T068, refusal rule in tasks.md. `ToolErrorException.withWarnings` can be overridden, as `ContactedException` does |
| 4 (files of T087a) | resolved | plan.md "Why a chain" names the four files |

COVERAGE:
- FR-001, FR-003 → delivered; T104
- FR-002 → T046b, T046c, T081c, T086, T089, T091, T098b, T102a, T103a to T103d, T104 (gap for `sendMessage` on 9.0, finding 1)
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
- FR-025, FR-026 → T054a, T066a, T069, T079, T082, T087, T092, T099, T101, T103, T103a to T103d
- FR-027 → delivery recipe, T104, T106
- US2 AS4 on 9.0 → T103d
- US2 AS6 → T102
- US3 AS6 (metadata), AS8 → T046b, T046c, or the fallback in T104
- US4 on 9.0 → T054a, T066a, T103; active tag → T103a
- US5 AS1, AS2, AS4, AS6 to AS9, AS11 to AS13 → T072a
- US5 AS3, AS5 → T072
- US5 AS10 → T072, T072a
- US6 AS1, AS2, AS9, AS10, AS12, AS16, AS17 → T081a
- US6 AS3, AS4, AS20 → T084
- US6 AS8, AS14, AS15 → T085
- US6 AS5, AS7, AS11, AS18, AS19, AS21 → T089
- US6 AS13 → T087a, T088, T089
- US6 AS6 → T090
- US7 AS1 → T096, T098
- US7 AS2, AS3 → T098
- US7 AS4 → T094, T096, T098
- US7 AS5, AS14 → T097
- US7 AS6 → T100, T100a
- US7 AS7, AS12, AS13 → T100b
- US7 AS8 → T102a on 8.1; T103d on 9.0, except the combination in finding 1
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
- contracts/mcp-tools-delta.md `transfer_runtime_data` `conditions`, `excludeModel` ↔ data-model.md `ExportCondition`, `ExportFilter`: ok
- `fileName`, `operationId` ↔ "Validation rules": ok
- `result`, `runtimeExport?`, `runtimeImport?`, `warnings` ↔ `RuntimeTransferService.Response.Completed`, `RuntimeExport`, `RuntimeImport`: ok
- `validation` ↔ `ArchiveValidation`; `page` ↔ `BlockedProcess`: ok
- outcome `UNKNOWN` ↔ `ChangeResult.outcome`, `AuditRecord`: ok
- `administer_objects` fields ↔ "Inputs of US6 and US7", `RenameRequest`: ok
- `setDbConnectionTolerance.*` ↔ `DbToleranceChange`: ok
- `setWorkflowThreads.count`, `setPrivilegedShare.percent` ↔ "Validation rules": ok
- `changeConfiguration.changes[1..20]`, `path`, `value`, `secretEntry` ↔ `ConfigurationChange`, "Type of a configuration value": ok
- `administer_users` fields, `recipients`, `messageId`, `subject`, `text` ↔ "Inputs of US6 and US7", `MessageRequest`: ok
- `read_users` `messages`, `message` ↔ `MessageSummary`, `MessageText`: ok
- `read_users` `logins` ↔ `LoginEntry`: fields ok; the 8.1 description rule of D-34 is missing in the contract (finding 3)
- `file` inputs ↔ `UploadType`; contracts/configuration-delta.md `uploads.*` ↔ `UploadsConfig`: ok
- contracts/configuration-delta.md `administration.*` ↔ `AdministrationConfig`: ok
- `secretEntry` ↔ `SecretEntryName`: ok
- contracts/coverage-list.md `waits` (`L-1` to `L-36`) ↔ `CoverageEntry`, T068: ok
- contracts/coverage-list.md states ↔ `CoverageState`: names ok; the transition D-34 plans for `-who` is not listed (finding 3)
- error codes: no new code; `InubitRefusal` uses `UNEXPECTED_RESPONSE`, `sendMessage` without readable logins uses `UNSUPPORTED_VERSION`: ok
- research.md D-34 ↔ live-checks.md LS-7 step 0 and LS-8 ↔ T102a and T103d: mismatch when 8.1 and 9.0 give different answers (finding 1)

FINDINGS:
- [major] 1. T102a, T103, T103d, LS-8, research D-34 – No task delivers `sendMessage` on 9.0 when L-36 is answered with yes there but not on 8.1.
  - LS-8 says that the 9.0 answer decides "on its own, whatever 8.1 showed", and that `sendMessage` is then offered on 9.0. D-34 says the same per version.
  - T102a builds `sendMessage` only if L-36 showed the login on 8.1. LS-7 also leaves out steps 3 and 3a (L-33) on 8.1 in that case.
  - T103d only adds a sentence to the preview of `UserMessageService`. It assumes, without saying so, that mandate H built the action.
  - The normal safeguard is switched off: T103 asks for a Question card when a difference changes an action, "except the two results of L-36".
  - Touch set I lacks the files this work needs: `MessageRequest`, `CliSessionCommand`, `UserAdministrationPort` and the `administer_users` schemas.
  - The case is possible. On 8.1 it is open whether `--who` shows the INUBIT login or the operating-system user, and the check may not be runnable there. An exclusion on 9.0 would then have no FR-002 reason.
  - Expected change, one of these:
    - Build `sendMessage` in T102a in any case, and let the coverage rows alone decide per version whether it is offered. L-33 must then be recorded on 8.1 as well, or the quoting form is added after LS-8.
    - Limit the exception in T103 to the case that H built `sendMessage`. Otherwise a Question card decides before any 9.0 work on it. State this in D-34, LS-8 and T103d.
  - Use the same rule for `importUsers` and `importGroups`. T100a builds them only if L-30 to L-32 were answered with yes. L-32 is already yes on 9.0 and still open on 8.1. The Question card rule of T103 applies there, but T103d should name the case.
- [minor] 2. plan.md touch set I, T103d – T103b to T103d adapt parser and adapter differences, and LS-8 asks L-33 again on 9.0. A different quoting form changes `M/adapter/cli/CliSessionCommand.java`, and a different import file format changes `M/adapter/archive/v81/UserImportFileParser.java`. Touch set I covers only `M/adapter/cli/admin/**` and `M/adapter/rest/v81/**`. Expected change: add both files, or say that such a difference needs a Question card.
- [minor] 3. data-model.md `CoverageState`, contracts/mcp-tools-delta.md `read_users` – Two documents do not follow D-34 completely.
  - D-34 and T103d move the 9.0 row `-who` from `excluded` to `reachable`. The transition list of the data model has no transition out of `Excluded`. Expected change: add `Excluded` → `Reachable`, allowed only with a new recording that removes the reason.
  - D-34 and T102 change the 8.1 description of the view `logins` if Workbench logins are not listed or carry another name. The contract names only the 9.0 case. Expected change: add the 8.1 sentence.

The constitution check is plausible, and I found no hidden deviation. The planned dependencies point inward: tools use application services, services use ports, and adapters implement the ports. I found no unnecessary layer or new dependency. No finding shows a gap in the spec.

# Part 2: Draft mandate cards against the mandate-ready checklist

| Mandate | Result |
|---|---|
| A IMC-3 | complete |
| B IMC-52 | complete |
| C IMC-4 | complete |
| D IMC-53 | complete |
| E IMC-54 | complete |
| F IMC-5 | complete |
| G IMC-55 | complete |
| H IMC-56 | complete; changes if finding 1 is solved by building `sendMessage` in every case |
| I IMC-57 | not complete: the card says that both results of L-36 need no Question card, but the case "yes on 9.0, not on 8.1" is not covered (finding 1), and the touch set lacks files (findings 1 and 2) |
| J IMC-58 | complete |

Met by all ten cards: spec IDs at the merged commit; executable success criteria; explicit non-goals that exclude no scenario of the own scope; the live set as first step where one is needed; autonomy level and risk class; `requires` as a chain without a cycle, also as links on the board; accountable human. No open Question or Owner action card is linked to IMC-1.

Checked by script: on every card the block of the mandate and the shared groups it names are identical to plan.md; the spec pin is on `main`, and `spec.md` is unchanged since the pin. Nothing was built or run.

VERDICT: CHANGES_REQUESTED (0 blocker, 1 major, 2 minor)
