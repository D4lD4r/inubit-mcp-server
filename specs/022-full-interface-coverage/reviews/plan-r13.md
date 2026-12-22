FEATURE: specs/022-full-interface-coverage  ROUND: 13

Round 7 of 7 for this revision (US5 to US7, IMC-1): three rounds (`plan-r7.md` to `plan-r9.md`), one extra round each granted by the answers on IMC-59 and IMC-60, and two granted by the answer on IMC-61 (decisions/0023). This is the last granted round.

Reviewed: commit e38bdcb6 (branch head 118c59a6, handoff only) on branch `022-full-interface-coverage-us5-us7-plan` (PR #143), spec at `4b4b97acc67576e5644ba31b5bc16951fbda72bd`. Part 1 is the result of the independent plan reviewer. Part 2 is the check of the ten Draft mandate cards against the mandate-ready checklist (APEX P2-15). Finding 1 was checked again in the code: `InterfaceCoverage.checkDelivery` rejects a `waits` value on a row whose story is not delivered, and `msgsend -s` is a US7 row with `waits` `-`. The finding stays minor: the case is conditional, and the build fails before anything is merged.

# Part 1: plan and tasks

Scope: the open tasks (T054a, T066a, T046b, T046c, T067 to T107; mandates A to J). This was a read-only review: nothing was built or run. I had no git diff, so I read the current state of the documents. I checked the r12 fixes against `InterfaceCoverage`, `UserReadService`, `WhoParser`, `CliSessionCommand` and the coverage TSV. I did not re-read the spec sections of US1 to US4 or check the mandate cards. I received no `RULES` paths.

| r12 finding | State | Evidence |
|---|---|---|
| 1 (`sendMessage` with yes on 9.0 only) | resolved; two wording errors remain in the new rule (findings 1 and 2) | D-34 "Yes on 9.0 only", LS-8 "Not built on 8.1", T103, T103d, T104, contract, plan "Known unknowns". `importUsers` and `importGroups` are named too |
| 2 (touch set I) | resolved | `CliSessionCommand`, `CliSessionParser` and `UserImportFileParser` are in touch set I. T103d names each case and asks for a Question card for any other file |
| 3 (transition, 8.1 description of `logins`) | resolved | data-model.md has `Excluded` → `Reachable`; the `read_users` contract has the 8.1 sentence |

COVERAGE:
- FR-001, FR-003 → delivered; T104
- FR-002 → T046b, T046c, T081c, T086, T089, T091, T098b, T102a, T103a to T103d, T104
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
- US7 AS8 → T102a on 8.1; T103d on 9.0, with a Question card if the action was not built on 8.1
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
- `read_users` `logins`, `messages`, `message` ↔ `LoginEntry`, `MessageSummary`, `MessageText`: ok
- `file` inputs ↔ `UploadType`; contracts/configuration-delta.md `uploads.*` ↔ `UploadsConfig`: ok
- contracts/configuration-delta.md `administration.*` ↔ `AdministrationConfig`: ok
- `secretEntry` ↔ `SecretEntryName`: ok
- contracts/coverage-list.md states ↔ `CoverageState`, with the new transition: ok
- contracts/coverage-list.md `waits` ↔ `CoverageEntry.waits` and the loader rules: ok with each other. T103 and D-34 do not follow them for US7 rows (finding 1)
- error codes: no new code. The code for an action that was not built is unclear (finding 2)
- research.md D-34 ↔ live-checks.md LS-7 step 0 and LS-8 ↔ T102a, T103, T103d: ok on when `sendMessage` is offered

FINDINGS:
- [minor] 1. T103, research D-34 – The `waits` value they ask for is not allowed on US7 rows in mandate I.
  - T103 says that the 9.0 rows of an action not built on 8.1 "stay `planned` with the check in `waits`". D-34 names `msgsend -s` with `waits` `L-36`.
  - `msgsend -s` and the import rows belong to US7, which joins `delivered-stories` only in T104 (D-27). data-model.md and contracts/coverage-list.md allow `waits` only on rows of a delivered story.
  - `InterfaceCoverage.checkDelivery` throws in that case. `InterfaceCoverage.production()` runs at start, so the server would not start and the build would be red.
  - I rate this minor because the case is conditional, the build shows it at once, and the rows are already in the right state (`planned`, `-`).
  - Expected change: for US7 rows, `waits` stays `-`. The open check is named in the comment line of the coverage list and on the Question card. The `waits` value applies only to rows of US2, US5 and US6.
- [minor] 2. T103, T103d, contracts/mcp-tools-delta.md `administer_users` – It is not clear how a call for an action that was not built is refused.
  - T103 says that "the gate refuses it". For the result "not listed", T103d expects `UNSUPPORTED_VERSION` with the reason. The contract says the same.
  - If mandate H did not build `sendMessage`, it has no `ActionSpec` and is not in the `action` enum. The call never reaches the gate and is an unknown action (`INVALID_INPUT`), as `removeTag` is today.
  - Expected change, one of these:
    - Limit the `UNSUPPORTED_VERSION` test and sentence to the case that H built the action, and name `INVALID_INPUT` for the other case.
    - Keep the action name in the schema with its `ActionSpec`, so that the gate gives the reason.
- [minor] 3. T103d – One row of the D-34 table has no step.
  - If 9.0 lists the Workbench login under another name than the INUBIT login, D-34 says that the reason in the 9.0 row `-who` names what was found.
  - The "otherwise" branch of T103d only keeps the view refused. The old reason ("has no Toolset row, not even for StartCLI's own connection") would then be wrong.
  - Expected change: add the new reason text of the row `-who` to that branch, with `UsersV90ContractTest`.

The constitution check is plausible, and I found no hidden deviation. The planned dependencies point inward: tools use application services, services use ports, and adapters implement the ports. I found no unnecessary layer or new dependency. The live sets come before the tasks that depend on them, and the open checks are named with their fallbacks. No finding shows a gap in the spec.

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
| H IMC-56 | complete |
| I IMC-57 | complete; the open points of r12 are resolved. Findings 1 to 3 concern this mandate and are resolved while it is worked on |
| J IMC-58 | complete |

Met by all ten cards: spec IDs at the merged commit; executable success criteria; explicit non-goals that exclude no scenario of the own scope; known unknowns with their fallbacks, and the live set as first step where one is needed; autonomy level and risk class (high or critical; IMC-1 names no preliminary class); `requires` as a chain without a cycle, also as links on the board; touch set; accountable human. The Questions IMC-59, IMC-60 and IMC-61 are Applied and the Owner action IMC-62 is Done; no other Question or Owner action card is linked to IMC-1 or the mandates.

Checked by script: on every card the block of the mandate and the shared groups it names are identical to plan.md, and the card names e38bdcb6; the spec pin is on `main`, and `spec.md` is unchanged since the pin. Nothing was built or run, and no INUBIT system was contacted.

VERDICT: APPROVED (0 blocker, 0 major, 3 minor)
