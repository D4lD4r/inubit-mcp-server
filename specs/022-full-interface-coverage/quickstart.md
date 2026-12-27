# Quickstart: Validating Full Interface Coverage

**Feature**: 022-full-interface-coverage | **Plan**: [plan.md](plan.md)

This guide proves each increment works. It holds no implementation; types are in
[data-model.md](data-model.md), tool shapes in [contracts/mcp-tools-delta.md](contracts/mcp-tools-delta.md).

## Prerequisites

- JDK 21+, Maven, the 0.9.1 baseline suite green (`mvn -o -q clean verify`), feature 021 merged.
- For live checks:
  - an 8.1 and a 9.0 **non-production** server in a profile, with an INUBIT client per version
    (feature 017);
  - a login user with the role "System Administrator" and "CLI login access";
  - the 9.0 server's certificate pin current (feature 021 open point).

## Offline validation per increment

Every increment ends with `mvn -o -q clean verify` green. Its tests were written first and seen
failing (Principle III).

| Increment | Tests that must exist and pass | Proves |
|---|---|---|
| 1 (US1) | `InterfaceCoverageTest` (domain), `InterfaceCoverageResourceTest`, `InterfaceCoverageCheckTest`, `VersionGateActionTest`, `InterfaceCoverageDocsTest`, `RestEndpointRegistryTest`, `CliSessionCommandTest` (8.1 commands), `ServerSettingsServiceTest`, `GetServerSettingsToolTest`, `ConfigurationJsonParserTest`, `JsonLeafMaskerTest`, `SecretRulesTest`, `LicenseXmlParserTest`, settings contract tests 8.1 (9.0 once its recording exists, T024/T026), `ServerSettingsSecretLeakTest` | FR-001–FR-003, US1 AS1–AS7, FR-010, SC-005 for US1 |
| 2 (US2) | `UserListXmlParserTest` (personal fields dropped), `CliUserRunnerTest`, `UserReadServiceTest`, `ReadUsersToolTest`, `ReadUsersSecretLeakTest`, contract tests | US2 AS1–AS6, FR-011 |
| 3 (US3) | `ModuleDetailXmlParserTest` (masking by name and by `type="Password"`, not-found page), `LibraryListParserTest`, `QueueLogRowParserTest` (`userDefined<i>`), `InterfaceCoverageTest` (`servedBy`, `waits` tokens), `VersionGateActionTest` (`admitOption`), `DiagnosisServiceTest` (`userColumn`), `InterfaceCoverageResourceTest` (`ps -u` covered), `CliCommandTest` (US3 forms; no `fetchXSLT1.0`), `ModelDetailServiceTest`, `ReadModelDetailsToolTest`, `FindProcessesToolTest` (`userColumn`), `ModelDetailsSecretLeakTest`, `ExportArchivesContentTest` (two new forms, folder rules unchanged), `ArchiveToolReferenceTest` update, contract tests from the T039 fixtures (8.1; 9.0 in the follow-up PR) | US3 AS1–AS8 (AS6 export part; the planned parts of AS6 and AS8 not offered), FR-012 |
| 4 (US4) | `ChangeGuardTest` (order of refusals, every code), `ChangeLocksTest`, `OperateServerToolTest`, `ManageTagsToolTest` (scope required; `--tagDiagram` never sent), `CliCommandTest` (new `trace`/`tag` options, rejected forms), `WriteRaceToolsTest` (+2 tools), `ChangeToolsProductionRefusalTest` (+2), audit tests | US4 AS1–AS14, FR-014, FR-015, FR-017, FR-019a, SC-003, SC-004 |
| A (US5) | `ConfigLoaderTest`, `ConfigValidatorTest`, `EffectiveNodeConfigTest`, `ConfigSummaryTest`, `SendFailureTest`, `InubitRefusalTest`, `ExportFilterTest`, `RuntimeReadGuardTest`, `RuntimeTransferReadTest`, `RuntimeTransferServiceTest`, `TransferRuntimeDataToolTest`, `RuntimeTransferV81ContractTest`, `RuntimeTransferSecretLeakTest` | US5 AS1, AS2, AS5–AS13, FR-016a, FR-017, FR-020, FR-023, FR-024 |
| B (US6) | `UploadsConfigTest`, `UploadFilesTest`, `SecretEntryNameTest`, `NodeSecretsEntryTest`, `InubitHttpClientWriteTest`, `ResponseDataTest` | FR-021, FR-022 |
| C (US6) | `RenameRequestTest`, `AdministrationBackupsTest`, `RestoreBackupAdministrationTest`, `ObjectAdministrationServiceTest`, `AdministerObjectsToolTest`, `ObjectsV81ContractTest`, `AdministrationSecretLeakTest` | US6 AS1, AS2, AS9, AS10, AS12, AS16, AS17, FR-016, FR-018 |
| D (US6) | `AdministrationInputsTest`, `LibraryAdministrationServiceTest`, `LibraryListParserTest`, `LibrariesV81ContractTest` | US6 AS3, AS4, AS8, AS14, AS15, AS20 |
| E (US6) | `CliSettingsRunnerTest`, `CliUserRunnerTest`, `CliSessionParserTest` (sessions with exit code 1), `DbToleranceChangeTest`, `ConfigurationPatchTest`, `SettingsAdministrationServiceTest`, `ConfigurationChangeTest`, `ProtectedSettingsTest`, `ChangeServerSettingsToolTest`, `SettingsChangeV81ContractTest` | US6 AS5–AS7, AS11, AS13, AS18, AS19, AS21, FR-019, FR-020 |
| F (US7) | `AdministrationInputsTest`, `CliSessionCommandTest`, `CliRunnerSessionTest`, `OwnAccessTest`, `UserAdministrationServiceTest`, `UserDeletionServiceTest`, `UserPasswordServiceTest`, `PasswordNeverOnCommandLineTest`, `AdministerUsersToolTest`, `UserAdminV81ContractTest`, `UserAdminSecretLeakTest` | US7 AS1–AS5, AS9, AS10, AS14, FR-018, FR-019, FR-022, SC-005 |
| G (US7) | `UserImportFileParserTest`, `UserImportCheckTest`, `UserImportServiceTest`, `DirectorySyncServiceTest`, `UserImportV81ContractTest` | US7 AS6, AS7, AS11–AS13, FR-017, FR-019b |
| H (US7) | `UserMessageServiceTest`, `MessageListParserTest`, `CliSessionCommandTest` (quoting), `ReadUsersToolTest`, `MessagesV81ContractTest` | US7 AS8, US2 AS6, FR-020 |
| I (9.0) | `*V90ContractTest` of US4 to US7, `WhoParserTest`, `UserReadServiceTest`, `UserMessageServiceTest`, `AdministerUsersToolTest` (recipients on 9.0, L-36) | FR-025 on 9.0 |
| J (completion) | `InterfaceCoverageCheckTest` with all stories delivered | FR-002, FR-027, SC-001, SC-007 |

Every increment also passes the following:

- `ToolAnnouncementTest`;
- `ToolHintsTest`;
- `NoCustomerIdentifiersTest`;
- `NoSecretLeakTest`;
- `PackageBoundaryTest`;
- `DevelopmentToolsReferenceTest` (every error code documented);
- `MessageTerminologyTest`;
- the existing tool tests unchanged (SC-009).

## Live checks (operator)

The checks are L-1 … L-36 in [research.md](research.md#live-checks). Those of US5 to US7 run as the sets
LS-1 to LS-8 of [live-checks.md](live-checks.md); LS-9 holds L-4, L-19 and the
changing smoke steps 5, 7 and 8 below.

**Steps**:

1. **Approval**: before a check marked (W), the operator names the command and the server in the
   conversation and approves it (FR-026). The approval is noted in the validation record below.
2. **Recording**: `tools/record-fixtures.sh` (`RECORD_INUBIT_LINE=8.1` or `9.0`) with the
   check's case names. Fixtures go to `src/test/resources/fixtures/{v8_1,v9_0}/{cli,rest}/`.
3. **Neutralization**: `tools/neutralize.py`, then `tools/check-identifiers.py`. 9.0 cases get
   `.origin` = `recorded <date> <version> neutralized` (` neutralized` appended after
   `tools/neutralize.py` has run).
4. **Flip**: in the same commit, set the coverage row to `reachable` (or `excluded:<reason>`) and
   add the contract test.

**Expected outcomes**:

- A read check gives the parser its recorded form, and the contract test passes.
- A (W) check also shows the before and after state, re-read by the tool itself on the test
  server.

## End-to-end smoke (per increment, test server)

These steps run through an MCP client (Claude Code) against the test profile.

1. **US1**: `get_server_settings` on the 8.1 test server. Expected:
   - the license expiry, threads and the privileged share;
   - `configuration` lists section names;
   - a second call with one section shows `maskedCount > 0` for a section with passwords.
2. **US2**: `read_users view=users limit=5`. Expected: five users with groups and roles, no
   `email`; `nextOffset` set.
3. **US3**: on the 8.1 test server, `read_model_details action=module` for a Database Connector
   module, `read_model_details action=libraries`, `find_processes userColumn=1`, and
   `export_archives` with `content=ownerWithoutGroups` (one excluded group) and `content=metadata`
   into a test folder. Expected:
   - the module's properties, with the `Password` property masked and `maskedCount > 0`;
   - the library list (empty if none is uploaded) with `rowFormatVerified: false`;
   - a `userColumnValue` for each process whose `userDefined1` is set, as stored in INUBIT;
   - two new archives in the folder: the owner's technical workflows without the excluded group,
     and the metadata registry (`MetadataRegistry.xml`, `MetadataAllocations.xml`).
4. **US4**: `operate_server setTraceLevel` on a stage without write enablement. Expected:
   `WRITE_DISABLED`.
5. **US4**: with write enabled, the same call. Expected: the preview first; with the code, the
   level before and after. Then set the level back.
6. **US5**: `transfer_runtime_data listBlocked` without `administration.runtimeData`. Expected:
   `NOT_CONFIGURED`.
7. **US6**: `administer_objects deleteWorkflow` of a throw-away workflow on the test server.
   Expected:
   - the preview names its versions;
   - after confirmation, a backup path, and the workflow is gone in `list_inventory`;
   - `restore_backup` brings it back on a development node.
8. **US7**: `administer_users setPassword` for the test user `l22smoke` with `secretEntry`. Expected:
   - the result has no password;
   - `ps -ef` during the call shows no entry value;
   - the audit record names the entry.

## Validation record

| Date | Increment | Check / smoke | Server version | Approved by | Outcome |
|---|---|---|---|---|---|
| 2026-12-23 | US5 | LS-1 (T069): the reads, two exports, one `resume`, one `deleteBlocked` | 8.1.17 | owner, one line per change | recorded; both `import` commands left out by the owner (research, "Live recording T069") |
| 2026-12-27 | US5 | delivery (T074), offline only: `RuntimeTransferV81ContractTest` on the LS-1 recordings and the targeted tests of US5 | – (no server) | – | passed; end-to-end smoke step 6 not run |