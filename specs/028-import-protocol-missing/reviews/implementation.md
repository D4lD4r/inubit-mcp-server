# Implementation log: 028-import-protocol-missing

Findings, decisions and checkpoints of the implementation phase (`d4ld4r-speckit-duo:implement`).

## T001 – Baseline (2026-12-10)

Mandate A (IMC-45). Branch `claude/028-imc-45-mandate-a` at `892a49d1`, before any implementation
change. The branch is based on `main` (`c365613e`, #120); it only adds spec, plan, review and
handoff commits. JDK 25.0.5.1 (Homebrew), Maven 3.10.2, Python 3.15.3, macOS.

| Check | Command | Result |
|---|---|---|
| Java build | `mvn -B verify` | green (exit 0, BUILD SUCCESS, 14:45 min) |
| Python tools | `python3 -I -m unittest discover -s tools/tests` | green, 441 tests OK |

Test count (from the Maven summary line of each execution):

| Execution | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| surefire `default-test` | 11719 | 0 | 0 | 62 |
| surefire `serial-tests` | 18 | 0 | 0 | 0 |
| failsafe `default` | 4 | 0 | 0 | 0 |
| **total** | **11741** | 0 | 0 | 62 |

The count comes from the Maven log, not from `target/surefire-reports`: `serial-tests` writes the
report of a class that also runs in `default-test` (for example `ImportServiceTest`) to the same
file, so the XML files undercount (11717 surefire tests there).

Later checkpoints ("test count ≥ T001", T018) compare against 11741 tests (both surefire executions
plus failsafe), 0 failures, 0 errors.

Environment note: the full build takes about 15 minutes, so run it detached and wait for its exit
code. A run cut off by a tool timeout ends with "The forked VM terminated without properly saying
goodbye" and exit code 143 (SIGTERM); that is not a test failure, rerun the build.

## T005 – Feature 017 stale-mark trigger (SC-005 evidence, 2026-12-10)

`testing/UnreadableProtocolImports` no longer reacts to an `IMPORT_FAILED` whose message names the
missing `Total` line. It takes an `AtomicBoolean` trigger; when the test has set it, the next
`importArchive` runs the delegate (the import lands) and then throws `UNEXPECTED_RESPONSE` with
`UnreadableProtocolImports.UNEXPECTED`. `ImportHarness` and `DeployHarness` own the trigger
(`unexpectedImportResponse`) and pass it to the wrapper. The StartCLI reply now prints the full,
readable protocol and sets the trigger, so the test no longer depends on the protocol's shape and
stays green when T006 turns a missing `Total` into `ProtocolMissing`.

Changed in `application/OwnStaleMarkTest`:

| Item | Change |
|---|---|
| `withoutTotal` | replaced by `answeredUnexpectedly` (readable protocol, arms the trigger) |
| `importAppliedWithoutTotal` | renamed `importAppliedAnsweredUnexpectedly` |
| `unexpectedWorkflowImport` | arms the trigger with a readable protocol |
| `anImportsOwnUnexpectedResponseStillSendsItsRollbackUnderThePermit` | expected message: `UnreadableProtocolImports.UNEXPECTED` |
| `aForeignStaleMarkAfterTheOwnOneRefusesTheRollback` | trigger only |
| `aDeploymentsOwnUnexpectedResponseStillRollsTheNodeBack` | trigger; expected message: `UnreadableProtocolImports.UNEXPECTED` |
| `aForeignStaleMarkBeforeTheRollbackRefusesItAndNothingOfItWasSent` | trigger only |
| `aRollbackRefusedPartwayNamesWhatItReImported` | trigger only |

`aForeignStaleMarkAfterTheAdmissionRefusesTheFirstWrite` is unchanged (it sends no import). The
stale-mark assertions are unchanged. `OwnStaleMarkTest` and `StaleReportingPortsTest` are green
(16 tests). With the trigger disabled, 5 of the 6 tests fail, so the trigger carries the
stale mark.

## T018 – Mandate A gate (2026-12-10)

Mandate A (IMC-45), HEAD `1e35a7e5`, clean working tree. The orchestrator ran the gate build; this
section records it and maps the quickstart scenarios to the tests that ran in it. Everything ran
offline: no INUBIT node and no StartCLI was contacted (Constitution III).

| Check | Command | Result |
|---|---|---|
| Java build | `mvn -B clean verify` | green (exit 0, BUILD SUCCESS, 14:57 min, finished 12:40:12) |
| Python tools | `python3 -I -m unittest discover -s tools/tests` | green (exit 0), 441 tests OK |

Test count (Maven summary line of each execution):

| Execution | T001 baseline | T018 | Difference |
|---|---|---|---|
| surefire `default-test` | 11719 (62 skipped) | 11772 (62 skipped) | +53 |
| surefire `serial-tests` | 18 | 18 | 0 |
| failsafe `default` | 4 | 4 | 0 |
| **total** | **11741** | **11794** | **+53**, 0 failures, 0 errors |

The +53 are exactly the new tests of mandate A: `git diff 892a49d1..HEAD -- src/test` adds 48
`@Test`/`@ParameterizedTest` annotations and removes none; the new parameterized test in
`ImportProtocolMissingTest` runs 3 cases (+2 beyond its annotation), and
`ImportFixturesTest.everyCaseHasStdoutStderrAndExitCode` gained the 3 constructed fixtures (+3).
48 + 2 + 3 = 53. The Python suite is unchanged (441 at T001 and T018; mandate A does not touch
`tools/`).

### Quickstart scenarios

Every class below ran in the gate build; the counts come from its log and
`target/surefire-reports` (0 failures, 0 errors, 0 skipped in each).

| # | Tests (class: tests) | Evidence | Status |
|---|---|---|---|
| V-1 | `CliImportRunnerTest`: 14, `ImportFixturesTest`: 28, `ImportOutcomeTest`: 5, `CliOutputClassifierTest`: 125 | `aPreambleWithoutAProtocolTableIsAMissingProtocolWithTheRawOutput`, `aProtocolWithoutTotalIsAMissingProtocolWithTheRawOutput`, `aTotalThatDiffersFromTheRowsIsAMissingProtocolWithTheRawOutput`, `emptyOutputWithExitCodeZeroIsAMissingProtocol`, `theRawOutputOfAMissingProtocolHasTheRegisteredPasswordMasked`; `import_nok` stays `IMPORT_FAILED` (`anNokResultIsAnImportFailureAndTheDirectoryIsGone`), `import_timeout` stays `TIMEOUT` (`aTimeoutNamesCliExportTimeoutAndTheDirectoryIsGone`) | pass, with one gap (below) |
| V-2 | `RawOutputReportTest`: 9, `MissingProtocolTest`: 12 | section order, one marker per cut section, ≤ 64 KiB, multi-byte cut, `(empty)`, `NotKept` without exception (`aWriteIntoAReadOnlyFolderReturnsNotKeptAndDoesNotThrow`); the secret part runs through the masked `RawOutput` (V-1) and `ImportSecretLeakTest` (V-12) | pass |
| V-3 | `ImportProtocolMissingTest`: 11 | `anImportWithoutReadableProtocolAndAnEqualReExportIsASuccessWithAWarning` [1]–[3] (one per constructed fixture): success, §1 warning, no rollback, audit `protocolWarning.1`, `.reports/cli-output-<auditId>-import.txt` present | pass |
| V-4 | `ImportProtocolMissingTest` | `anImportWithoutProtocolAndADifferingReExportFailsAtImportWithAVerifyReport`, `anImportWithoutProtocolAndAFailedReExportFailsAtImport`: `IMPORT_FAILED` at `import`, §2 message, `verify-<auditId>.diff` for "differs", rollback runs; `ImportRollbackTest.aTimeoutIsDecidedByTheReExport` unchanged and green | pass |
| V-5 | `SetActiveTest`: 18, `RestoreServiceTest`: 17 | `anActivationWithoutProtocolAnd{AnEqual,ADiffering,AFailed}ReExport…`, `aRestoreWithoutProtocolAnd{AnEqual,ADiffering,AFailed}ReExport…` | pass |
| V-6 | `ImportProtocolMissingTest` | `aRollbackReImportWithoutProtocolAfterAProtocolMismatchIsDecidedByTheReExport`, `aRollbackReImportWithoutProtocolThatRestoredNothingFailed`, `anImportAndItsRollbackWithoutProtocolCarryBothWarnings`: FAILED result names `cli-output-<auditId>-rollback.txt`, rollback state by re-export | pass |
| V-12 (import part) | `ImportSecretLeakTest`: 5 | `anImportAndItsRollbackWithoutProtocolEchoingThePasswordKeepItMaskedAndCut`: stdout and stderr beyond 64 KiB echo the password; none in result, audit, log, `.reports/cli-output-*`, `.reports/verify-*`; markers present | pass |
| V-13 (three tools) | `DevelopmentToolsReferenceTest`: 14, `ImportArtifactsToolTest`: 14, `SetActiveToolTest`: 2, `RestoreBackupToolTest`: 3 | `aMissingImportProtocolIsDescribed`; `theToolIsDestructiveWithTheContractDescriptionAndSchema` pins the §6 sentence in each of the three descriptions; `docs/tools.md` quotes it (`:4176`) | pass |
| V-14 | full suite | every existing test green; no `@Test` removed since `892a49d1`; existing tests changed only for the port type (`V81ImportAdapterTest`, `SecretInspectionCases`: unwrap `ImportOutcome.Read`), the pinned descriptions (three tool tests) and the new fixture cases (`ImportFixturesTest`); `OwnStaleMarkTest` (6 tests) only with its new trigger (T005 above, research D-8) | pass |

Gap in V-1: the quickstart expects "a truncated run" to stay `IMPORT_FAILED`. The code does so:
`CliImportRunner.protocol` checks `result.truncated()` before it parses, together with exit code
and NOK, and `CliOutputClassifierTest.truncatedOutputIsNeverASuccess` covers cut output at the
classifier. `CliImportRunnerTest` has no truncated import case, though, at `892a49d1` or now
(reviews/T006-r1.md, minor finding). The branch is not tested at runner level.

Not run: the optional manual check of quickstart.md ("Manual check (optional, operator)") needs a
StartCLI client and a live non-production node; it is not part of this feature's evidence and was
not run.

## T029 – Mandate B gate (IMC-47, T019–T029)

Mandate B (IMC-47) adds the deployment path on top of mandate A: `deploy_release` steps, the
`deploy_release` rollback and `restore_backup` of a deployment backup. Everything ran offline: no
INUBIT node and no StartCLI was contacted (Constitution III). The full gate build ran on this tree.

| Check | Command | Result |
|---|---|---|
| Java build | `mvn -B clean verify` | exit 0, BUILD SUCCESS: 11815 tests (surefire default-test 11793 (62 skipped) + serial-tests 18, failsafe 4), 0 failures, 0 errors; baseline after mandate A 11794 (IMC-45 verification); log of the orchestrator run 2026-12-11 12:38–12:58 CET |
| Python tools | `python3 -I -m unittest discover -s tools/tests` | exit 0, 441 tests OK |
| Targeted run (this task) | `mvn -B -q test -Dtest='DeployProtocolMissingTest,RestoreDeploymentTest,DeployFailureTest,BackupStoreTest,DeploySecretLeakTest,MissingProtocolTest,DeployReleaseToolTest,DevelopmentToolsReferenceTest,RestoreServiceTest,ImportProtocolMissingTest'` | green (exit 0, 0 failures, 0 errors) |

Baseline after mandate A: 11794 tests (T018). Full-build test count of mandate B:
11815 = 11793 + 18 + 4, which is +21 over 11794.

### Quickstart scenarios V-7 … V-14

Counts are from `target/surefire-reports` of the targeted run (0 failures, 0 errors).

| # | Tests (class: tests) | Evidence | Status |
|---|---|---|---|
| V-7 | `DeployProtocolMissingTest`: 13 | `aModuleStepWithoutProtocolAndAnEqualReExportIsASuccessWithOneWarning` (both steps sent, success, one warning naming the step and `cli-output-<auditId>-int-node1-step<k>.txt`, one WARN line, no output text in the log); `theWarningOfASuccessIsInTheManifestAndTheAuditDetailsOfItsNode`; `severalStepsWithoutProtocolGiveOneWarningEachInStepOrder` | targeted run green |
| V-8 | `DeployProtocolMissingTest` | `aDifferingReExportKeepsTheWarningAsDiffers` and `theWarningOfAFailureIsInTheManifestAndTheAuditDetailsOfItsNode` (`VERIFY_MISMATCH` at `verify`, rollback); `aFailedReExportKeepsTheWarningAsReExportFailed`; `aRefusedLaterStepKeepsTheWarningAsNotJudged` | targeted run green |
| V-9 | `DeployProtocolMissingTest`, `DeployFailureTest`: 9 | `aReadableProtocolOfAnotherStepIsStillChecked` (`IMPORT_FAILED` at `protocol` after a step without protocol); `DeployFailureTest` unchanged and green | targeted run green |
| V-10 | `DeployProtocolMissingTest` | `aRollbackModuleReImportWithoutProtocolIsKeptAndTheRollbackIsDecidedByReExport` (every re-import sent, `ROLLED_BACK`, warning, manifest, audit and report line name `cli-output-<auditId>-int-node1-rollback<k>.txt`); `aRollbackThatIsNotBackToItsStateAfterAReImportWithoutProtocolIsRollbackFailed` (`ROLLBACK_FAILED` by re-export) | targeted run green |
| V-11 | `RestoreDeploymentTest`: 17 | `aRestoreReImportWithoutProtocolIsKeptAndTheOtherReImportIsStillSent` (report line `re-imported without protocol: modules, raw output: <file>`); `theWarningOfARestoreReImportWithoutProtocolIsInItsManifestAndItsFinalAuditRecord`; `anIncompleteRestoreKeepsItsOwnWarningOutOfTheManifestAndTheProtocolWarnings` (`FAILED` by re-export) | targeted run green |
| V-12 | `DeploySecretLeakTest`: 29, `DeployProtocolMissingTest` | `aStepAndARollbackReImportWithoutProtocolEchoingThePasswordLeaveItNowhere`; `aSecretEchoedByTheOutputIsMaskedInTheRawOutputFileAndNowhereElse`; the import part is `ImportSecretLeakTest` (mandate A) | targeted run green |
| V-13 | `DevelopmentToolsReferenceTest`: 15, `DeployReleaseToolTest`: 7 | `aMissingImportProtocolOnTheDeploymentPathIsDescribed`; `theToolIsDestructiveWithTheContractDescriptionAndSchema` pins the sentence of contract §6; `docs/tools.md` quotes it | targeted run green |
| V-14 | full suite | every existing test green (the targeted classes above ran green) | full suite green: 11815 tests, 0 failures, 0 errors |

### FR-001 … FR-012 and SC-001 … SC-005

Mandate A rows refer to the mapping of T018 above.

| Item | Tests |
|---|---|
| FR-001, FR-002 | mandate A (V-1, V-2): `CliImportRunnerTest`, `ImportOutcomeTest`, `ImportFixturesTest` |
| FR-003, FR-004, FR-005 | mandate A (V-3 … V-5): `ImportProtocolMissingTest`, `SetActiveTest`, `RestoreServiceTest` |
| FR-006 | `DeployProtocolMissingTest`: `aModuleStepWithoutProtocolAndAnEqualReExportIsASuccessWithOneWarning`, `aDifferingReExportKeepsTheWarningAsDiffers`, `aFailedReExportKeepsTheWarningAsReExportFailed`, `aRefusedLaterStepKeepsTheWarningAsNotJudged`, `severalStepsWithoutProtocolGiveOneWarningEachInStepOrder`, `theWarningOfASuccessIsInTheManifestAndTheAuditDetailsOfItsNode`, `theWarningOfAFailureIsInTheManifestAndTheAuditDetailsOfItsNode`; `BackupStoreTest.theWarningsOfAManifestRoundTripAndAreWrittenOnlyWhenPresent`, `aManifestWithoutTheWarningsKeyReadsEmptyAndUpdateKeepsTheWarnings` |
| FR-007 | `DeployProtocolMissingTest`: `aRollbackModuleReImportWithoutProtocolIsKeptAndTheRollbackIsDecidedByReExport`, `aRollbackThatIsNotBackToItsStateAfterAReImportWithoutProtocolIsRollbackFailed`; `RestoreDeploymentTest`: `aRestoreReImportWithoutProtocolIsKeptAndTheOtherReImportIsStillSent`, `anIncompleteRestoreKeepsItsOwnWarningOutOfTheManifestAndTheProtocolWarnings` |
| FR-008 | `DeployProtocolMissingTest`.`aReadableProtocolOfAnotherStepIsStillChecked`; `DeployFailureTest` (9 tests, unchanged); mandate A tests for the import path |
| FR-009 | `DeployProtocolMissingTest`.`aSecretEchoedByTheOutputIsMaskedInTheRawOutputFileAndNowhereElse`, the rollback test above (file content, one WARN line, no output in the log); `DeploySecretLeakTest`; mandate A: `RawOutputReportTest`, `ImportSecretLeakTest` |
| FR-010 | `DeployProtocolMissingTest`: `aModuleStepWhoseRawOutputCannotBeKeptIsStillASuccessWithTheFr010Warning`, `aRollbackReImportWhoseRawOutputCannotBeKeptIsStillDecidedByReExport` (warning, report line, manifest, audit); `RestoreDeploymentTest`.`aRestoreReImportWhoseRawOutputCannotBeKeptIsStillDecidedByReExport` |
| FR-011 | `DevelopmentToolsReferenceTest`: `aMissingImportProtocolIsDescribed`, `aMissingImportProtocolOnTheDeploymentPathIsDescribed`; `DeployReleaseToolTest.theToolIsDestructiveWithTheContractDescriptionAndSchema`; `docs/tools.md` |
| FR-012 | Import path (`import_artifacts`, `set_active`, `restore_backup` of an import backup, all three fixtures): mandate A, `ImportProtocolMissingTest` and the adapter tests. Deployment path: the deployment tests use the fixture `import_no_protocol` only. The classification of all three fixtures (no table, no `Total`, `Total` mismatch) sits in the adapter (T006, T010), so every tool above it sees the same `ProtocolMissing` (m9); a second and third fixture in the deployment tests would repeat the same input to the deployer. Covered: `DeployProtocolMissingTest` (success, differing and failed re-export, rollback), `RestoreDeploymentTest` (restore), raw-output file (`DeploySecretLeakTest`, mandate A `RawOutputReportTest`). |
| SC-001 | `DeployProtocolMissingTest`.`aModuleStepWithoutProtocolAndAnEqualReExportIsASuccessWithOneWarning` (no rollback); `RestoreDeploymentTest`.`aRestoreReImportWithoutProtocolIsKeptAndTheOtherReImportIsStillSent` (restore executed); mandate A for the import path |
| SC-002 | `DeployProtocolMissingTest`: `aDifferingReExportKeepsTheWarningAsDiffers`, `aFailedReExportKeepsTheWarningAsReExportFailed`, `aReadableProtocolOfAnotherStepIsStillChecked`; mandate A for the import path |
| SC-003 | `DeployProtocolMissingTest`.`aRollbackModuleReImportWithoutProtocolIsKeptAndTheRollbackIsDecidedByReExport`; `RestoreDeploymentTest`.`aRestoreReImportWithoutProtocolIsKeptAndTheOtherReImportIsStillSent` (the re-import after the one without protocol is sent) |
| SC-004 | `DeploySecretLeakTest.aStepAndARollbackReImportWithoutProtocolEchoingThePasswordLeaveItNowhere`, `DeployProtocolMissingTest`.`aSecretEchoedByTheOutputIsMaskedInTheRawOutputFileAndNowhereElse`; mandate A: `ImportSecretLeakTest`, `RawOutputReportTest` |
| SC-005 | `DeployFailureTest`, `DeployExecuteTest`, `DeployRobustnessTest`, `RepositoryStepTest` unchanged and green in the gate build (11, 8 and 15 tests); the full suite is green (11815 tests, 0 failures, 0 errors) |
