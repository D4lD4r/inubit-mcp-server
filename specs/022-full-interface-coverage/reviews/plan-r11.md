FEATURE: specs/022-full-interface-coverage  ROUND: 11

Round 5 of 5 for this revision (US5 to US7, IMC-1): three rounds (`plan-r7.md` to `plan-r9.md`) and the two extra rounds granted by the answers on IMC-59 and IMC-60 (decisions/0023). No round is left.

Reviewed: commit 50a15286 on branch `022-full-interface-coverage-us5-us7-plan` (PR #143), spec at `4b4b97acc67576e5644ba31b5bc16951fbda72bd`. Part 1 is the result of the independent plan reviewer. Part 2 is the check of the ten Draft mandate cards against the mandate-ready checklist (APEX P2-15). Before this file was written, the major finding was checked again:

- The coverage row `CLI -who` is `excluded` for 9.0: "the 9.0 listing has no Toolset row, not even for StartCLI's own connection, so no login can be read".
- research.md (L-6 on 9.0) says that it is not recorded whether a Workbench connection appears on 9.0, because none was connected.
- US7 AS8 and the contract `administer_users` require the preview of `sendMessage` to name the logged-in users.
- LS-8 asks only L-30, L-31, L-33 and L-35 again on 9.0. T103d does not name the recipients, and touch set I holds no application file.

# Part 1: plan and tasks

Scope: the open work for US5 to US7 and the completion (T054a, T066a, T046b, T046c, T067 to T107; mandates A to J). It was checked against the spec, constitution gates, contracts, data model, coverage TSV, the recorded configuration fixtures and the code the r10 fixes touch. This was a read-only review: nothing was built or run.

All four findings of r10 are resolved. One new major finding concerns `sendMessage` on INUBIT 9.0. The text behind it is older than the r10 fixes, and earlier rounds did not name it.

| r10 finding | State | Evidence |
|---|---|---|
| 1 (exit code 1) | resolved | T087a is in mandate E, before T088. D-31, the "Across Intents" note and the touch set of E are extended. The pattern to reuse exists (`CliTagAdminRunner.ranToExit`). |
| 2 (message command form) | resolved | LS-7 records `msgsend` in a session and the other three commands in script mode after it. L-35 has a fallback. T102, T102a, D-20 and D-33 agree. |
| 3 (refusal or unreadable answer) | resolved | `InubitRefusal` in D-29, T068, T078 and the refusal rule in tasks.md. See finding 3 for a detail. |
| 4 (`ExecuteQueuedProcesses`) | resolved | Listed in D-30. All 20 names of D-30 exist in the recorded 8.1 and 9.0 `admin-configurations.json`. |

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
- US6 AS5, AS7, AS11, AS18, AS19, AS21 → T089
- US6 AS13 → T087a, T088, T089
- US6 AS6 → T090
- US7 AS1 → T096, T098
- US7 AS2, AS3 → T098
- US7 AS4 → T094, T096, T098
- US7 AS5, AS14 → T097
- US7 AS6 → T100, T100a
- US7 AS7, AS12, AS13 → T100b
- US7 AS8 → T102a on 8.1; T103d on 9.0 (finding 1)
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
- `read_users` `messages`, `message` ↔ `MessageSummary`, `MessageText`: fields ok; the condition for offering them is out of date (finding 2)
- `file` inputs ↔ `UploadType`; contracts/configuration-delta.md `uploads.*` ↔ `UploadsConfig`: ok
- contracts/configuration-delta.md `administration.*` ↔ `AdministrationConfig`: ok
- `secretEntry` ↔ `SecretEntryName`: ok
- contracts/coverage-list.md states, `waits` (`L-1` to `L-35`) ↔ `CoverageState`, `CoverageEntry`, T068: ok
- error codes: no new code; `InubitRefusal` uses `UNEXPECTED_RESPONSE`: ok
- research.md D-30 names ↔ recorded 8.1 and 9.0 configurations: ok
- research.md "Live checks" ↔ live-checks.md, ids and sets: ok
- live-checks.md LS-7 command forms ↔ T102, T102a: ok
- `sendMessage` preview "names the logged-in users" ↔ coverage row `CLI -who` on 9.0 (`excluded`): mismatch (finding 1)

FINDINGS:
- [major] 1. T102a, T103d, live-checks.md LS-7 and LS-8, contract `administer_users` – On 9.0 the server cannot read the recipients that the preview of `sendMessage` must name.
  - US7 AS8 and the contract require the preview to name the logged-in users. The only source is `--who`.
  - On 9.0 the row `-who` is `excluded`: the recorded listing had no `Toolset` row, so no login can be read. The `logins` view is refused there (owner decision 2026-11-14).
  - research.md also says that nobody recorded whether a Workbench connection appears in the 9.0 listing.
  - No document says what `sendMessage` does on 9.0. LS-8 repeats only L-30, L-31, L-33 and L-35. An implementer could show an empty recipient list, although the message goes to real users.
  - LS-7 may run only while nobody but the tester is logged in, checked with `--who`. On 9.0 this check proves nothing, so the test messages could reach other users.
  - This open point decides whether US7 AS8 can be offered on 9.0.
  - Expected change:
    - Name it as a live check in research.md and LS-8: with a Workbench session open on 9.0, does `--who` list that login? If the check gets a new id, extend the `waits` range in T068 and contracts/coverage-list.md.
    - Give it a fallback. Without readable logins, `sendMessage` is not offered on 9.0 and its rows are excluded with an FR-002 reason. A preview that only says the recipients are unknown would deviate from AS8 and needs a Question card.
    - Give LS-7 on 9.0 another way to make sure that nobody else is logged in, for example the operator's confirmation in the approval.
    - Add the case to T103d with a test, and state the 9.0 behaviour in the contract. Add the application files this needs (`UserMessageService`, and `UserReadService` if the `logins` view changes) and their tests to the touch set of I.
- [minor] 2. contracts/mcp-tools-delta.md, `read_users` and `administer_users` – The contract offers `messages`, `message` and `deleteAllMessages` "once L-17 is recorded". T102, T102a and LS-7 now also require L-35. The case "listed only while another session of the recipient is open" is missing too. Expected change: name L-35 beside L-17, include `deleteMessage`, and add the sentence for the description and the empty page.
- [minor] 3. T068, refusal rule in tasks.md, research D-29 – `SendFailure` decides by the exception type, but the existing StartCLI runners rebuild every error as a plain `ToolErrorException` (`failed(e.error())`, for example in `CliSettingsRunner`, `CliUserRunner` and `CliLibraryRunner`). A runner that follows this pattern loses `InubitRefusal`, and a clear refusal is reported as `UNKNOWN`. `ToolErrorException.withWarnings` also requires such a subclass to override it. Expected change: say in the refusal rule that the type survives adding the node and warnings, and check the type at the port in the "one test per text".
- [minor] 4. plan.md "Why a chain" – The plan allows F before E and then moves T087a to F. The touch set of F does not hold `CliSettingsRunner`, `CliSessionParser`, `CliTagAdminRunner` and `CliSessionParserTest`, which T087a changes. Expected change: say that these files move to F together with T087a.

The constitution check is plausible, and I found no hidden deviation. The planned dependencies point inward: tools use application services, services use ports, and adapters implement the ports. `InubitRefusal` in the domain fits this direction. I found no unnecessary layer or new dependency. Finding 1 is a gap in the plan, not in the spec: FR-002 already allows the exclusion.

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
| I IMC-57 | not complete: the open point of finding 1 is missing in the known unknowns, and the touch set lacks the application files it needs |
| J IMC-58 | complete |

Met by all ten cards: spec IDs at the merged commit; executable success criteria; explicit non-goals that exclude no scenario of the own scope; the live set as first step where one is needed; autonomy level and risk class; `requires` as a chain without a cycle, also as links on the board; accountable human. No Question or Owner action card was open in the project at the time of the review.

Checked by script: every touch set line on the cards, with the shared groups, is in plan.md, and the block of each mandate is identical to the one there. Nothing was built or run.

VERDICT: CHANGES_REQUESTED (0 blocker, 1 major, 3 minor)
