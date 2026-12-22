FEATURE: specs/022-full-interface-coverage  ROUND: 8

Round 2 of 3 for this revision (US5 to US7, IMC-1). `plan-r1.md` to `plan-r6.md` belong to the plan of November 2026, `plan-r7.md` is round 1.

Reviewed: commit 9b74e392 on branch `022-full-interface-coverage-us5-us7-plan` (PR #143), spec at `4b4b97acc67576e5644ba31b5bc16951fbda72bd`. Only the open tasks were reviewed. Part 1 is the result of the independent plan reviewer, who had no access to the mandate cards. Part 2 is the check of the ten Draft mandate cards against the mandate-ready checklist (APEX P2-15). Findings 1 and 2 were checked again against the code, the recorded fixtures and the data model before this file was written.

Findings of r7: 1, 2 and 4 to 10 are resolved. Finding 3 is resolved except for the inputs in finding 2 below.

# Part 1: plan and tasks

COVERAGE:
- FR-001, FR-003 → delivered; T104
- FR-002 → T046b, T046c, T089, T098b, T102a, T103a, T104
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
- FR-019b → T100, T100b
- FR-020 → T070, T080, T083, T085, T089, T090, T093a, T102a (gaps in findings 1 and 2)
- FR-021 → T075, T076
- FR-022 → T077, T085, T090, T093a, T098
- FR-023, FR-024 → T068, T072a, all change services
- FR-025, FR-026 → T054a, T066a, T069, T079, T082, T087, T092, T099, T101, T103, T103a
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
- US6 AS5, AS7, AS11, AS13, AS18, AS19, AS21 → T089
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

No requirement is without a task, and no open task is without a requirement or a planned justification.

CROSS-CHECK:
- contracts/mcp-tools-delta.md `transfer_runtime_data` `conditions`, `excludeModel` ↔ data-model.md `ExportCondition`, `ExportFilter`: ok
- `export`, `import` results ↔ `RuntimeExport`, `RuntimeImport`: ok
- `validate` ↔ `ArchiveValidation`; `listBlocked` ↔ `BlockedProcess`: ok
- outcome `UNKNOWN` ↔ `ChangeResult.outcome`, `AuditRecord`: ok
- `administer_objects` fields except `rename` ↔ "Inputs of US6 and US7": ok
- `rename.name` ↔ data-model.md: mismatch (finding 2)
- `rename.newName` ↔ `RenameRequest.newName`: same name and type; rule weaker than `CliCommand.VALUE` (finding 3)
- `changeConfiguration.changes[].path`, `value` ↔ `ConfigurationChange`: mismatch with the paths the read returns (finding 1)
- `setDbConnectionTolerance.*` ↔ "Validation rules": mismatch, no range (finding 2)
- `administer_users` fields ↔ "Inputs of US6 and US7": ok, except the conditional `sendMessage.recipients` (finding 2)
- `sendMessage.subject`, `text` ↔ `MessageRequest`: ok
- `file` inputs ↔ `UploadType`; contracts/configuration-delta.md `uploads.*` ↔ `UploadsConfig`: ok
- contracts/configuration-delta.md `administration.*` ↔ `AdministrationConfig`: ok
- `secretEntry` ↔ `SecretEntryName`: ok
- contracts/coverage-list.md states, `waits` ↔ `CoverageEntry`, `CoverageState`: ok
- research.md D-30 names ↔ recorded 8.1 and 9.0 `admin-configurations.json`: ok, the names exist in both
- research.md "Live checks" ↔ live-checks.md: ok

FINDINGS:
- [major] 1. data-model.md "Validation rules" (configuration path), `ConfigurationChange`; research D-23; T088, T090; live-checks.md LS-4 – It is not defined how a path and a value become the partial document that is sent. The path rule also refuses paths that `get_server_settings` returns.
  - `ConfigurationJsonParser` escapes `/` in a key as `~1`. The recorded answers hold keys such as `MimetypesFileType` → `application/wsdl+xml`, so the read returns `MimetypesFileType/application~1wsdl+xml`. The path rule allows neither `~` nor `+`.
  - The read addresses list elements by index (`JschConfigurationType/PreferredAuthentications/0`), and the path rule admits them. Nothing says whether one element, the whole list or nothing is sent. A one-element list could replace the whole list.
  - The recorded values mix JSON numbers and numeric strings (research, "Live recording T014"). Neither the contract nor the data model says which JSON type is sent.
  - LS-4 steps 4 and 5 test only a top-level and a nested object value, so no live check covers these cases.
  - Expected:
    - Take the path form of the read, including `~0` and `~1`, as the rule, and resolve it against the document just read.
    - State that the JSON type of the current value is kept, and that a value which does not fit is refused.
    - Either refuse list elements, or add a named check to LS-4 with a fallback.
    - Add these cases to the tests of T088 and T090.
- [major] 2. contracts/mcp-tools-delta.md ↔ data-model.md, T080, T088, T089, T102a – Three inputs still have no usable rule, although FR-020 requires validation before any call and plan.md says every input field has a rule.
  - `rename.name`: the data model defines `name` only for workflow and module (and separately for `deleteLibrary`). T080 passes the full path for files and directories, which the name pattern refuses because of `/`. Metadata has no rule either.
  - `setDbConnectionTolerance`: data-model.md and D-23 say "ranges from L-5", but the L-5 recordings hold only the output of `show` and no ranges. LS-4 step 3 asks for them without an `L-n` and without a fallback. T089 names no limits.
  - `sendMessage.recipients`: LS-7 can make it a required field, but it has no type, limit or pattern.
  - Expected:
    - A rule per `kind` for `rename.name`: name pattern for workflow, module and metadata; `REPOSITORY_PATH` for file and directory.
    - Documented limits for the three tolerance values, or a named check in LS-4 with a fallback, referenced in T088 and T089.
    - A conditional rule for `recipients`.
- [minor] 3. data-model.md `RenameRequest.newName`, T080 – The pattern admits a leading `-` and the values `.` and `..`. `CliCommand.VALUE` excludes a leading `-`, and repository paths refuse dot segments. Expected: refuse `.` and `..`, and either refuse a leading `-` or check it in LS-2, with test cases.
- [minor] 4. research D-7, D-25 / T093a / LS-5 step 2 – The form of `createUser` without a password is contradictory. D-25 says session form, T093a admits it in `CliCommand` (script mode), and LS-5 records it only in a session. The quoted e-mail address is therefore not recorded in the form that would be sent. Expected: use the session form for every `create -cu`, or record the script form too.
- [minor] 5. T096, contract `createUser` – Nothing says what happens when the login already exists. LS-5 step 1 asks this only for groups and roles. Expected: refuse a login that is in `GET /user/users`, with a test.
- [minor] 6. research D-16, D-32 / T094, T096 – On 8.1 without L-32, D-16 refuses every change that depends on the unknown additional groups, while D-32 offers `createGroup`. The comparison with the login user's groups is then incomplete. Expected: state which rule applies, for example offered only if INUBIT refuses an existing name (LS-5 step 1).
- [minor] 7. research D-33 / T102a – L-33 does not name the operating system of the client. On Windows, `CliRunner` already refuses non-ASCII passwords because it is not known whether they reach StartCLI unchanged. T093a extends that to secrets, but T102a says nothing about message texts. Expected: state the Windows behaviour for a non-ASCII subject or text.
- [minor] 8. T103, research D-30 – T103 holds seven live sets, all 9.0 contract tests and all flips in one task. It names no failing tests for parser or adapter differences. D-30 assigns the 9.0 comparison of `ProtectedSettings` to "T090 in mandate I", but T090 is in mandate E and T103 does not mention it. Expected: split T103 into recording and contracts per story. Do the comparison in T090, because the 9.0 configuration fixture already exists.
- [minor] 9. T103a, T105, T107 / LS-9 – T103a comes first and includes the smoke steps. Step 3 uses `AdministrationLiveTest`, which T105 builds later, and T107 runs the same steps again. Expected: T103a covers only L-4 and L-19 (steps 1 and 2), and steps 3 to 5 run once, after T105.
- [minor] 10. research.md introduction – It still says "L-1 … L-21". Expected: L-1 … L-33.

# Part 2: Draft mandate cards against the mandate-ready checklist

| Mandate | Result |
|---|---|
| A IMC-3 | touch set incomplete, finding 11 |
| B IMC-52 | complete |
| C IMC-4 | touch set incomplete, finding 11; waits for finding 2 (`rename.name`) |
| D IMC-53 | touch set incomplete for the new port, finding 11 |
| E IMC-54 | touch set incomplete, finding 11; known unknowns wait for findings 1 and 2 |
| F IMC-5 | touch set incomplete, finding 11 |
| G IMC-55 | complete |
| H IMC-56 | card complete; waits for finding 2 (`recipients`) |
| I IMC-57 | complete, now critical |
| J IMC-58 | complete |

Met by all ten cards: spec IDs at the merged commit; executable success criteria; explicit non-goals that exclude no scenario of the own scope; live set as first step where one is needed; autonomy level and risk class; `requires` as a chain without a cycle; accountable human. The class names in the open tasks were compared with the touch sets by script; the existing files found outside a touch set are only used there, not changed. Finding 11 concerns files the tasks do not name.

FINDINGS:
- [major] 11. plan.md "Touch sets", tasks.md "Recipes"; IMC-3, IMC-4, IMC-53, IMC-54, IMC-5 – The recipes and touch sets leave out existing files that a new tool, capability or port has to change. The build cannot get green inside the declared touch set, and an undeclared overlap blocks the mandate in verification (P2-18).
  - New tool (A, C, E, F): `architecture/TemplateGrammarTest` expects exactly 64 schema files. Seven tests expect the sentence "All thirty-two tools" of `docs/tools.md`: `config/{ServerLogDocsTest,QueueEntryDocsTest,NodeToolsDocsTest}` and `mcp/tools/{ArchiveToolReferenceTest,DevelopmentToolsReferenceTest,KnowledgeToolsReferenceTest,ArtifactToolsReferenceTest}`.
  - New change capability (A, C, E, F): `domain/model/WritePermitTest` lists the write capabilities exactly. `application/CapabilityExtensionTest` was changed for the capabilities of US4 as well.
  - New port on the gateway (A, C, D, E, F): the services of US4 get their port from `domain/port/GatewayFactory.java` and `adapter/AdapterGatewayFactory.java`. The port recipe names neither, although plan.md lists both as changed.
  - Evidence: the US4 delivery (commit c98bd7e3) changed all of these files.
  - Expected: add the files to the recipes and to the shared hotspot groups `tool`, `capability` and `port`, in plan.md and on the cards. Compare with the file list of c98bd7e3 for further ones, for example `MainTest`, `mcp/ProcessControlToolsTest`, `mcp/TerminologyRenderingTest`, `adapter/RefusingPortsTest`, `adapter/AdapterGatewayFactoryTest`, `domain/port/PortsTest` and `adapter/cli/v61/V61PortSet.java`.

VERDICT: CHANGES_REQUESTED (0 blocker, 3 major, 8 minor)
