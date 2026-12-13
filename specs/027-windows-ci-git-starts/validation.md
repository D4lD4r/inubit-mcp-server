# Validation: Windows CI and git starts (feature 027)

Each section is owned by one mandate and written only by it (shared hotspot, P2-18).
Mandate A writes A, B writes B, C writes C, D writes D.

## Baseline before any change (A)

Owner: Mandate A (T001 – T012).

Measured on unchanged tests and unchanged `GitCli` (Mandate A adds only counting; no production code, assertion, fork, group or run-order change). Head of branch `claude/027-imc-41-mandate-a`: `4439471f`, based on `main` `7e037078` (IMC-45 #127 and IMC-47 #128 merged). Three runs: local `mvn -B -ntp clean verify` (macOS, exit 0), CI run 48987180651 of draft PR #129 (conclusion success), jobs `build` (Linux) and `windows`.

### Tests run and skipped (SC-004)

SC-004 names the baseline 11719 / 18 / 4 (Linux, skipped 61) and 11881 / 18 / 4 (Windows, skipped 157) "unless tests added on `main` in the meantime change the baseline, in which case the baseline is re-read from the `main` commit the branch is based on". IMC-45 and IMC-47 added tests, so the baseline is re-read from CI run 48981189194 (push of `main` at `7e037078`, success).

| Run (unit / serial unit / integration) | SC-004 text | Re-read, main at 7e037078 | Branch 4439471f (CI) | Difference to re-read |
|---|---|---|---|---|
| Linux tests run | 11719 / 18 / 4 | 11793 / 18 / 4 | 11821 / 18 / 4 | +28 / 0 / 0 |
| Linux skipped | 61 | 61 | 61 | 0 |
| Windows tests run | 11881 / 18 / 4 | 11955 / 18 / 4 | 11983 / 18 / 4 | +28 / 0 / 0 |
| Windows skipped | 157 | 160 | 160 | 0 |
| Local macOS tests run | – | – | 11821 / 18 / 4 | – |
| Local macOS skipped | – | – | 62 (0 / 0 in serial and integration) | – |

Reading:
- The SC-004 text no longer matches: `main` gained +74 tests on both platforms (Linux 11719 to 11793, Windows 11881 to 11955) and Windows skips rose 157 to 160 between the SC-004 measurement and `7e037078` (cause not analysed). The re-read baseline is the one that counts.
- The +28 unit tests on the branch are the new Mandate A tests: `GitStartsTest` 20, `GitStartsReportTest` 7, `GitStartsRegistrationTest` 1 (local surefire reports). They are not a change to existing tests. Serial and integration counts equal the baseline. Skipped does not rise. **Match**, with the +28 explained; Mandate D must compare against the re-read baseline plus these 28.
- Local macOS: 62 skipped, one more than Linux CI; it is not part of SC-004 (local run only).

### Maven time

| Run | Maven `Total time` (branch 4439471f) | main at 7e037078 (CI) | SC text baseline |
|---|---|---|---|
| Linux CI | 08:29 min | 09:22 min | 9:28 |
| Windows CI | 18:20 min | 22:12 min | 20:12 |
| Local macOS | 13:45 min | – | – |

Note: the CI figures vary by several minutes between runs of the same code (Windows 18:20 against 22:12 against 20:12), more than the 10 % noise margin in the spec. Mandate D has to weigh its "after" run against this spread.

### Ten slowest Windows classes (CI run 48987180651, `windows` job, "Time elapsed")

| # | Class (`de.dadecker.inubit.mcp.`) | Time (s) | Tests |
|---|---|---|---|
| 1 | application.RepositoryImportTest | 412.4 | 47 |
| 2 | application.RepositoryImportFailureTest | 153 | 12 |
| 3 | application.RepositoryChangeSetTest | 143.2 | 24 |
| 4 | adapter.cli.WindowsProcessTreeTest | 128.1 | 40 |
| 5 | application.ImportRecoveryTest | 97.79 | 10 |
| 6 | application.RepositoryRestoreTest | 84.65 | 16 |
| 7 | application.RestoreServiceTest | 82.01 | 17 |
| 8 | application.ImportRollbackTest | 70.73 | 14 |
| 9 | application.DevelopmentAuditTest | 65.4 | 6 |
| 10 | domain.model.SecretTextMaskerTest | 54.58 | 126 |

The slowest class, `RepositoryImportTest` at 412.4 s, exceeds the 3 min limit of SC-002.

### Git starts per test JVM

Report files from `target/git-starts/`. Totals count git starts through launchers created in test code only (FR-006; the header line of each file says so; `GitCli` built by production `Wiring` is not counted). **No file contains a per-template line**: no per-JVM or per-class template exists yet, the template lines start with Mandate C.

| Run | JVM report file | Classes | Git starts |
|---|---|---|---|
| Linux CI | integration-52853.txt | 3 | 0 |
| Linux CI | serial-50836.txt | 11 | 1669 |
| Linux CI | unit-2399.txt | 687 | 33374 |
| Windows CI | integration-21996.txt | 1 | 0 |
| Windows CI | integration-6216.txt | 1 | 0 |
| Windows CI | integration-6436.txt | 1 | 0 |
| Windows CI | serial-16056.txt | 11 | 1669 |
| Windows CI | unit-1804.txt | 177 | 14153 |
| Windows CI | unit-6172.txt | 286 | 8792 |
| Windows CI | unit-7284.txt | 223 | 10229 |
| Local macOS | unit-32928.txt | 687 | 33375 |
| Local macOS | serial-79948.txt | 11 | 1669 |
| Local macOS | integration-81845.txt | 3 | 0 |
| **Linux CI total** | 3 JVM files | | **35043** |
| **Windows CI total** | 7 JVM files (3 unit, 1 serial, 3 integration) | | **34843** |
| **Local macOS total** | 3 JVM files | | **35044** |

Reading:
- Windows runs three unit JVMs (`-DforkCount=3`), Linux and macOS one; the integration run starts one JVM per IT class on Windows. The distribution of the unit work over the three Windows JVMs is 14153 / 10229 / 8792 git starts.
- The unit run dominates on every platform (serial run 1669 starts, integration run none).
- Class sets differ by platform (OS-specific tests run on one platform only), so Linux and Windows totals differ for that reason too. Counts equal between Linux and macOS except `NoCustomerIdentifiersTest` (0 on Linux CI, 1 locally).

Classes with at least one git start, summed over the JVMs of the run:

Linux CI

| Class | Git starts |
|---|---|
| application.RepositoryImportTest | 7635 |
| application.RepositoryImportFailureTest | 2864 |
| application.ImportServiceTest | 2454 |
| application.ImportRecoveryTest | 2212 |
| application.RepositoryChangeSetTest | 1973 |
| application.DevelopmentAuditTest | 1544 |
| application.RestoreServiceTest | 1538 |
| application.ImportRollbackTest | 1446 |
| application.RepositoryRestoreTest | 1398 |
| application.ImportConfirmationTest | 1282 |
| application.ImportProtocolMissingTest | 1193 |
| application.ConflictDetectorTest | 998 |
| application.ImportServiceRefusalTest | 845 |
| mcp.tools.ImportArtifactsToolTest | 772 |
| security.ImportSecretLeakTest | 761 |
| application.ImportTagTest | 687 |
| application.ImportServiceVersionTest | 643 |
| application.RepositoryStepTest | 639 |
| application.UserGroupOwnerTest | 483 |
| mcp.tools.WindowsWriteToolsTest | 366 |
| application.SetActiveTest | 357 |
| application.ImportInubitNormalizationTest | 329 |
| application.OwnStaleMarkTest | 321 |
| application.ChangeSetBuilderTest | 254 |
| adapter.git.GitCliTest | 248 |
| application.WriteRaceToolsTest | 242 |
| application.RepositoryImportTimingTest | 217 |
| application.WorkspaceExportTest | 216 |
| mcp.tools.RestoreBackupToolTest | 131 |
| security.DeploySecretLeakTest | 113 |
| application.NodeDeployerWriteLockTest | 111 |
| application.WorkspaceServiceRepositoryExportTest | 107 |
| application.RestoreDeploymentTest | 102 |
| WiringAuditTest | 77 |
| application.DeployExecuteTest | 72 |
| application.ImportPlainSecretPathTest | 68 |
| application.ImportTransformerRewriteTest | 68 |
| application.WorkspaceLocalChangesTest | 48 |
| mcp.tools.SetActiveToolTest | 36 |
| application.DeployRobustnessTest | 33 |
| mcp.tools.ExportArtifactsToolTest | 32 |
| application.DeployProtocolMissingTest | 24 |
| security.SecretLeakTest | 20 |
| application.DeployServiceVersionTest | 18 |
| testsupport.GitStartsTest | 16 |
| application.DeployTransformerRewriteTest | 15 |
| application.FakeServerTest | 7 |
| security.ArchiveExportSecretLeakTest | 7 |
| application.DeployTimingTest | 6 |
| application.DeployFailureTest | 6 |
| mcp.tools.DeployReleaseToolTest | 6 |
| isolation.TwoProfilesTest | 3 |

Windows CI

| Class | Git starts |
|---|---|
| application.RepositoryImportTest | 7635 |
| application.RepositoryImportFailureTest | 2864 |
| application.ImportServiceTest | 2454 |
| application.ImportRecoveryTest | 2212 |
| application.RepositoryChangeSetTest | 1973 |
| application.DevelopmentAuditTest | 1544 |
| application.RestoreServiceTest | 1538 |
| application.ImportRollbackTest | 1446 |
| application.RepositoryRestoreTest | 1398 |
| application.ImportConfirmationTest | 1282 |
| application.ConflictDetectorTest | 998 |
| application.ImportProtocolMissingTest | 989 |
| application.ImportServiceRefusalTest | 845 |
| mcp.tools.ImportArtifactsToolTest | 772 |
| security.ImportSecretLeakTest | 761 |
| application.ImportTagTest | 687 |
| application.ImportServiceVersionTest | 643 |
| application.RepositoryStepTest | 639 |
| application.UserGroupOwnerTest | 483 |
| mcp.tools.WindowsWriteToolsTest | 366 |
| application.SetActiveTest | 357 |
| application.ImportInubitNormalizationTest | 329 |
| application.OwnStaleMarkTest | 321 |
| application.ChangeSetBuilderTest | 254 |
| adapter.git.GitCliTest | 249 |
| application.WriteRaceToolsTest | 242 |
| application.RepositoryImportTimingTest | 217 |
| application.WorkspaceExportTest | 216 |
| mcp.tools.RestoreBackupToolTest | 131 |
| security.DeploySecretLeakTest | 113 |
| application.NodeDeployerWriteLockTest | 111 |
| application.WorkspaceServiceRepositoryExportTest | 107 |
| application.RestoreDeploymentTest | 102 |
| WiringAuditTest | 77 |
| application.DeployExecuteTest | 72 |
| application.ImportPlainSecretPathTest | 68 |
| application.ImportTransformerRewriteTest | 68 |
| application.WorkspaceLocalChangesTest | 48 |
| mcp.tools.SetActiveToolTest | 36 |
| application.DeployRobustnessTest | 33 |
| mcp.tools.ExportArtifactsToolTest | 32 |
| application.DeployProtocolMissingTest | 24 |
| security.SecretLeakTest | 23 |
| application.DeployServiceVersionTest | 18 |
| testsupport.GitStartsTest | 16 |
| application.DeployTransformerRewriteTest | 15 |
| application.FakeServerTest | 7 |
| security.ArchiveExportSecretLeakTest | 7 |
| application.DeployTimingTest | 6 |
| mcp.tools.DeployReleaseToolTest | 6 |
| application.DeployFailureTest | 6 |
| isolation.TwoProfilesTest | 3 |

Local macOS

| Class | Git starts |
|---|---|
| application.RepositoryImportTest | 7635 |
| application.RepositoryImportFailureTest | 2864 |
| application.ImportServiceTest | 2454 |
| application.ImportRecoveryTest | 2212 |
| application.RepositoryChangeSetTest | 1973 |
| application.DevelopmentAuditTest | 1544 |
| application.RestoreServiceTest | 1538 |
| application.ImportRollbackTest | 1446 |
| application.RepositoryRestoreTest | 1398 |
| application.ImportConfirmationTest | 1282 |
| application.ImportProtocolMissingTest | 1193 |
| application.ConflictDetectorTest | 998 |
| application.ImportServiceRefusalTest | 845 |
| mcp.tools.ImportArtifactsToolTest | 772 |
| security.ImportSecretLeakTest | 761 |
| application.ImportTagTest | 687 |
| application.ImportServiceVersionTest | 643 |
| application.RepositoryStepTest | 639 |
| application.UserGroupOwnerTest | 483 |
| mcp.tools.WindowsWriteToolsTest | 366 |
| application.SetActiveTest | 357 |
| application.ImportInubitNormalizationTest | 329 |
| application.OwnStaleMarkTest | 321 |
| application.ChangeSetBuilderTest | 254 |
| adapter.git.GitCliTest | 248 |
| application.WriteRaceToolsTest | 242 |
| application.RepositoryImportTimingTest | 217 |
| application.WorkspaceExportTest | 216 |
| mcp.tools.RestoreBackupToolTest | 131 |
| security.DeploySecretLeakTest | 113 |
| application.NodeDeployerWriteLockTest | 111 |
| application.WorkspaceServiceRepositoryExportTest | 107 |
| application.RestoreDeploymentTest | 102 |
| WiringAuditTest | 77 |
| application.DeployExecuteTest | 72 |
| application.ImportPlainSecretPathTest | 68 |
| application.ImportTransformerRewriteTest | 68 |
| application.WorkspaceLocalChangesTest | 48 |
| mcp.tools.SetActiveToolTest | 36 |
| application.DeployRobustnessTest | 33 |
| mcp.tools.ExportArtifactsToolTest | 32 |
| application.DeployProtocolMissingTest | 24 |
| security.SecretLeakTest | 20 |
| application.DeployServiceVersionTest | 18 |
| testsupport.GitStartsTest | 16 |
| application.DeployTransformerRewriteTest | 15 |
| application.FakeServerTest | 7 |
| security.ArchiveExportSecretLeakTest | 7 |
| application.DeployFailureTest | 6 |
| mcp.tools.DeployReleaseToolTest | 6 |
| application.DeployTimingTest | 6 |
| isolation.TwoProfilesTest | 3 |
| security.NoCustomerIdentifiersTest | 1 |

### Every class line of every test JVM file

Complete content of the report files, one line per test class ("class count"; there are no template lines, see above). Sources: Linux and Windows from the "Print git starts" step of CI run 48987180651, local from `target/git-starts/`.

<details><summary>Linux CI <code>integration-52853.txt</code>: 3 classes, 0 git starts</summary>

```
de.dadecker.inubit.mcp.JarVersionIT 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperPackagingIT 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeCrossProcessIT 0
```

</details>

<details><summary>Linux CI <code>serial-50836.txt</code>: 11 classes, 1669 git starts</summary>

```
de.dadecker.inubit.mcp.application.ArchiveExportPerformanceTest 0
de.dadecker.inubit.mcp.application.DeployTimingTest 6
de.dadecker.inubit.mcp.application.ImportServiceTest 1446
de.dadecker.inubit.mcp.application.LogExcerptPerformanceTest 0
de.dadecker.inubit.mcp.application.ManagementServicePerformanceTest 0
de.dadecker.inubit.mcp.application.PartnerServicePerformanceTest 0
de.dadecker.inubit.mcp.application.RepositoryImportTimingTest 217
de.dadecker.inubit.mcp.application.SecretTimingTest 0
de.dadecker.inubit.mcp.application.V61HealthTimingTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeBoundsTest 0
de.dadecker.inubit.mcp.performance.HealthOverviewPerformanceTest 0
```

</details>

<details><summary>Linux CI <code>unit-2399.txt</code>: 687 classes, 33374 git starts</summary>

```
de.dadecker.inubit.mcp.DevelopmentWiringTest 0
de.dadecker.inubit.mcp.DownloadServerLogWiringTest 0
de.dadecker.inubit.mcp.ExportArchivesWiringTest 0
de.dadecker.inubit.mcp.ExportArtifactsWiringTest 0
de.dadecker.inubit.mcp.ExportShutdownProcessTest 0
de.dadecker.inubit.mcp.GetNodeConfigWiringTest 0
de.dadecker.inubit.mcp.KnowledgeProfilesTest 0
de.dadecker.inubit.mcp.KnowledgeToolsWiringTest 0
de.dadecker.inubit.mcp.LeaseShutdownWiringTest 0
de.dadecker.inubit.mcp.ListClusterNodesWiringTest 0
de.dadecker.inubit.mcp.LogLevelWiringTest 0
de.dadecker.inubit.mcp.MainProcessTest 0
de.dadecker.inubit.mcp.MainTest 0
de.dadecker.inubit.mcp.MessageTerminologyTest 0
de.dadecker.inubit.mcp.PrivateObjectCheckTest 0
de.dadecker.inubit.mcp.ReadIoLogWiringTest 0
de.dadecker.inubit.mcp.ReadQueueEntryWiringTest 0
de.dadecker.inubit.mcp.RotationInsideAFanOutTest 0
de.dadecker.inubit.mcp.StartCliClientWiringTest 0
de.dadecker.inubit.mcp.ToolAnnouncementTest 0
de.dadecker.inubit.mcp.WiringAuditTest 77
de.dadecker.inubit.mcp.WiringE2eTest 0
de.dadecker.inubit.mcp.WiringHomeLocationsTest 0
de.dadecker.inubit.mcp.adapter.AdapterGatewayFactoryTest 0
de.dadecker.inubit.mcp.adapter.CredentialGuardTest 0
de.dadecker.inubit.mcp.adapter.ModelDetailsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.NodeSecretsCredentialStoreTest 0
de.dadecker.inubit.mcp.adapter.NodeSecretsTest 0
de.dadecker.inubit.mcp.adapter.OperateV81ContractTest 0
de.dadecker.inubit.mcp.adapter.PortSetRegistryTest 0
de.dadecker.inubit.mcp.adapter.ProfileSecretsTest 0
de.dadecker.inubit.mcp.adapter.RefusingPortsTest 0
de.dadecker.inubit.mcp.adapter.SettingsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.StaleReportingPortsTest 0
de.dadecker.inubit.mcp.adapter.TagAdminV81ContractTest 0
de.dadecker.inubit.mcp.adapter.UsersV90ContractTest 0
de.dadecker.inubit.mcp.adapter.V81InventoryAdapterTest 0
de.dadecker.inubit.mcp.adapter.V81ServerOperationAdapterTest 0
de.dadecker.inubit.mcp.adapter.V81TagAdministrationAdapterTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodecTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCorpusTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReaderTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReferencesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveRoundTripTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.DerivedFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.EmbeddedDocumentsTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ImportAssemblerTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.LayoutDiffTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.MetaStoreTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerChannelDecisionTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerManagementReaderTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerSecretRulesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RawZipTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RedactionGateTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryArchiveTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryMetadataTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryReferencesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretFingerprinterTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretRedactorTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretValuesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81WorkflowArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.WorkflowComparisonTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceWriterTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.XmlEqualityTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.XmlNormalizerTest 0
de.dadecker.inubit.mcp.adapter.aws.SsmParameterStoreTest 0
de.dadecker.inubit.mcp.adapter.cli.CliClientProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.CliClientSelectorTest 0
de.dadecker.inubit.mcp.adapter.cli.CliCommandTest 0
de.dadecker.inubit.mcp.adapter.cli.CliConcurrencyLimiterTest 0
de.dadecker.inubit.mcp.adapter.cli.CliDatesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliDeployExportsTest 0
de.dadecker.inubit.mcp.adapter.cli.CliExportRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliImportRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRepositoryImportTest 0
de.dadecker.inubit.mcp.adapter.cli.CliResourcesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerLaunchGuardTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerMessagesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerSelectTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerSessionTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerWindowsSelectTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerWriteLockTest 0
de.dadecker.inubit.mcp.adapter.cli.CliSessionCommandTest 0
de.dadecker.inubit.mcp.adapter.cli.CliSessionParserTest 0
de.dadecker.inubit.mcp.adapter.cli.CliTagRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliTraceRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliVersionProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.DeployFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.ExportContentV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.ExportContentV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.ImportFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.ImportProtocolParserTest 0
de.dadecker.inubit.mcp.adapter.cli.OutputDecoderTest 0
de.dadecker.inubit.mcp.adapter.cli.PosixSecretInspectionTest 0
de.dadecker.inubit.mcp.adapter.cli.ProcessRunTest 0
de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.StartCliEnvironmentTest 0
de.dadecker.inubit.mcp.adapter.cli.StartCliPinProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.TlsPeerTest 0
de.dadecker.inubit.mcp.adapter.cli.V61FixturesShapeTest 0
de.dadecker.inubit.mcp.adapter.cli.V61RecordedFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.V74FixturesShapeTest 0
de.dadecker.inubit.mcp.adapter.cli.V74RecordedFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.V81ArtifactAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.V90CliContractTest 0
de.dadecker.inubit.mcp.adapter.cli.WindowsCommandLineTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ActiveTagParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliLibraryRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliOperationRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliSettingsRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliTagAdminRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliUserRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.DbToleranceParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.FingerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.LibraryListParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.MaintenanceStateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.MidnightTaskAnswerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.PrivilegedWorkflowsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ProcessDeleteAnswerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ServerDateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.SettingsCliV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ThreadsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.TraceStateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UnknownOutputTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UserGroupsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UsersCliV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.WhoParserTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperPackagingTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperProcessTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.FakeVendorClassesTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperFailuresTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperFramesTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperInstallationTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperRequestTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperTrustStoreTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperVariantTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.NodeConfigAllowlistTest 0
de.dadecker.inubit.mcp.adapter.cli.log.CliServerLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.log.CliWebServiceLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogVersionSelectionTest 0
de.dadecker.inubit.mcp.adapter.cli.log.WebServiceLogClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliClusterNodeAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliIoLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliLogLevelAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliNodeConfigAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeFramesClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeHelperRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeToolsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeToolsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.CliQueueEntryAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryHelperClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryVersionSelectionTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.WfspParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ConnectionTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ConnectionWindowsTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61HealthAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61HealthParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61LaunchGuardTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ProcessQueryAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61PsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61QueryRulesTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61SessionParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74HealthContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74HelpContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74PortSetTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74ProcessQueryContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.ModuleIndexParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81ImportAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81ProcessControlAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81TagAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.VersionHistoryParserTest 0
de.dadecker.inubit.mcp.adapter.git.GitCliTest 248
de.dadecker.inubit.mcp.adapter.github.GitHubReleaseSourceTest 0
de.dadecker.inubit.mcp.adapter.os.CredentialStoresTest 0
de.dadecker.inubit.mcp.adapter.os.KeychainStoreTest 0
de.dadecker.inubit.mcp.adapter.os.NoJobTest 0
de.dadecker.inubit.mcp.adapter.os.OsPrivateFileSystemTest 0
de.dadecker.inubit.mcp.adapter.os.PosixSystemTest 0
de.dadecker.inubit.mcp.adapter.os.SecretServiceStoreTest 0
de.dadecker.inubit.mcp.adapter.os.StoreGateTest 0
de.dadecker.inubit.mcp.adapter.os.ToolRunTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsCredentialStoreTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsJobTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsNetworkPathsTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsSystemTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientAcceptTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientJsonErrorTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientWriteLockTest 0
de.dadecker.inubit.mcp.adapter.rest.PinningTrustManagerTest 0
de.dadecker.inubit.mcp.adapter.rest.RestEndpointTest 0
de.dadecker.inubit.mcp.adapter.rest.SslContextsTest 0
de.dadecker.inubit.mcp.adapter.rest.TlsHandshakeCheckTest 0
de.dadecker.inubit.mcp.adapter.rest.V90RestContractTest 0
de.dadecker.inubit.mcp.adapter.rest.XmlSupportTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ConfigurationJsonParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.DiagramExportParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ExternalSystemsFixtureTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.JsonLeafMaskerTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.LicenseXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.LogRequestBuilderTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ManagementFixturesTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelDetailParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelDetailsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelListParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModuleDetailXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ProcessUserColumnV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ProcessUserColumnV90ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueEntryRowParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueEntryRowsContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueLogRowParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.SettingsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.SystemInfoXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.UserListXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.UsersV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81LogAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81MaintenanceProbeTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81ModelDetailAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81MonitoringAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81PartnerManagementAdapterContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81ProcessQueryAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81SettingsAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81UserAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81VersionDetectorTest 0
de.dadecker.inubit.mcp.adapter.soap.SoapE2eClientTest 0
de.dadecker.inubit.mcp.adapter.soap.SoapE2eClientWriteLockTest 0
de.dadecker.inubit.mcp.adapter.xslt.GuardedOutputTest 0
de.dadecker.inubit.mcp.adapter.xslt.IntegratedFunctionNamespaceTest 0
de.dadecker.inubit.mcp.adapter.xslt.InubitStandInsTest 0
de.dadecker.inubit.mcp.adapter.xslt.SaxonDependencyTest 0
de.dadecker.inubit.mcp.adapter.xslt.XmlValidationTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltCorpusTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltCoverageTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltRunnerTest 0
de.dadecker.inubit.mcp.application.ActionCatalogTest 0
de.dadecker.inubit.mcp.application.ArchiveExportAuditTest 0
de.dadecker.inubit.mcp.application.ArchiveExportConcurrencyTest 0
de.dadecker.inubit.mcp.application.ArchiveExportServiceTest 0
de.dadecker.inubit.mcp.application.ArchiveFolderWriterTest 0
de.dadecker.inubit.mcp.application.ArtifactCheckServiceTest 0
de.dadecker.inubit.mcp.application.BackupStoreAdministrationTest 0
de.dadecker.inubit.mcp.application.BackupStoreTest 0
de.dadecker.inubit.mcp.application.CapabilityExtensionTest 0
de.dadecker.inubit.mcp.application.ChangeAuditTest 0
de.dadecker.inubit.mcp.application.ChangeChallengesTest 0
de.dadecker.inubit.mcp.application.ChangeGuardTest 0
de.dadecker.inubit.mcp.application.ChangeLocksTest 0
de.dadecker.inubit.mcp.application.ChangeSetBuilderTest 254
de.dadecker.inubit.mcp.application.ChangeToolsProductionRefusalTest 0
de.dadecker.inubit.mcp.application.CheckinCommentReasonTest 0
de.dadecker.inubit.mcp.application.ConfirmationRegistryTest 0
de.dadecker.inubit.mcp.application.ConflictDetectorTest 998
de.dadecker.inubit.mcp.application.DeployExecuteTest 72
de.dadecker.inubit.mcp.application.DeployFailureTest 6
de.dadecker.inubit.mcp.application.DeployGuardTest 0
de.dadecker.inubit.mcp.application.DeployHarnessTest 0
de.dadecker.inubit.mcp.application.DeployLockTest 0
de.dadecker.inubit.mcp.application.DeployProtocolMissingTest 24
de.dadecker.inubit.mcp.application.DeployRobustnessTest 33
de.dadecker.inubit.mcp.application.DeployServiceTest 0
de.dadecker.inubit.mcp.application.DeployServiceVersionTest 18
de.dadecker.inubit.mcp.application.DeployTransformerRewriteTest 15
de.dadecker.inubit.mcp.application.DeploymentLedgerTest 0
de.dadecker.inubit.mcp.application.DevelopmentAuditTest 1544
de.dadecker.inubit.mcp.application.DevelopmentGuardTest 0
de.dadecker.inubit.mcp.application.DiagnosisServiceTest 0
de.dadecker.inubit.mcp.application.E2eTestServiceTest 0
de.dadecker.inubit.mcp.application.EntryTextTest 0
de.dadecker.inubit.mcp.application.ExcerptPermitTest 0
de.dadecker.inubit.mcp.application.FakeServerTest 7
de.dadecker.inubit.mcp.application.FanOutTest 0
de.dadecker.inubit.mcp.application.HealthServiceClientKeyTest 0
de.dadecker.inubit.mcp.application.HealthServiceTest 0
de.dadecker.inubit.mcp.application.ImportConfirmationTest 1282
de.dadecker.inubit.mcp.application.ImportInubitNormalizationTest 329
de.dadecker.inubit.mcp.application.ImportPlainSecretPathTest 68
de.dadecker.inubit.mcp.application.ImportProtocolMissingTest 1193
de.dadecker.inubit.mcp.application.ImportRecoveryTest 2212
de.dadecker.inubit.mcp.application.ImportRollbackTest 1446
de.dadecker.inubit.mcp.application.ImportServiceRefusalTest 845
de.dadecker.inubit.mcp.application.ImportServiceTest 1008
de.dadecker.inubit.mcp.application.ImportServiceVersionTest 643
de.dadecker.inubit.mcp.application.ImportTagTest 687
de.dadecker.inubit.mcp.application.ImportTransformerRewriteTest 68
de.dadecker.inubit.mcp.application.InventoryBoundsTest 0
de.dadecker.inubit.mcp.application.InventoryCachePeekTest 0
de.dadecker.inubit.mcp.application.InventoryCacheTest 0
de.dadecker.inubit.mcp.application.InventoryOwnerTest 0
de.dadecker.inubit.mcp.application.InventoryServiceManagementTest 0
de.dadecker.inubit.mcp.application.InventoryServiceTest 0
de.dadecker.inubit.mcp.application.LogFileWriterTest 0
de.dadecker.inubit.mcp.application.LogTextTest 0
de.dadecker.inubit.mcp.application.LogWindowReaderTest 0
de.dadecker.inubit.mcp.application.ManagementMatcherTest 0
de.dadecker.inubit.mcp.application.ManagementServiceTest 0
de.dadecker.inubit.mcp.application.MiniJsonTest 0
de.dadecker.inubit.mcp.application.MissingProtocolTest 0
de.dadecker.inubit.mcp.application.ModelDetailServiceManagementTest 0
de.dadecker.inubit.mcp.application.ModelDetailServiceTest 0
de.dadecker.inubit.mcp.application.ModuleUsageTest 0
de.dadecker.inubit.mcp.application.NodeDeployerWriteLockTest 111
de.dadecker.inubit.mcp.application.NodeOverviewClientKeyTest 0
de.dadecker.inubit.mcp.application.NodeOverviewTest 0
de.dadecker.inubit.mcp.application.NodeVersionsTest 0
de.dadecker.inubit.mcp.application.OwnStaleMarkTest 321
de.dadecker.inubit.mcp.application.OwnerOnlyFileLockTest 0
de.dadecker.inubit.mcp.application.OwnerOnlyFoldersTest 0
de.dadecker.inubit.mcp.application.PackageOnlyTest 0
de.dadecker.inubit.mcp.application.PackageWriterTest 0
de.dadecker.inubit.mcp.application.PartnerAuditTest 0
de.dadecker.inubit.mcp.application.PartnerBoundsTest 0
de.dadecker.inubit.mcp.application.PartnerComparisonTest 0
de.dadecker.inubit.mcp.application.PartnerServiceAuditTest 0
de.dadecker.inubit.mcp.application.PartnerServiceBoundsTest 0
de.dadecker.inubit.mcp.application.PartnerServiceCompareTest 0
de.dadecker.inubit.mcp.application.PartnerServiceListTest 0
de.dadecker.inubit.mcp.application.PartnerServiceReadTest 0
de.dadecker.inubit.mcp.application.PartnerServiceSearchTest 0
de.dadecker.inubit.mcp.application.ProcessControlServiceTest 0
de.dadecker.inubit.mcp.application.QueueEntryLoggingTest 0
de.dadecker.inubit.mcp.application.QueueEntryServiceTest 0
de.dadecker.inubit.mcp.application.QueueEntryServiceVersionTest 0
de.dadecker.inubit.mcp.application.RawOutputReportTest 0
de.dadecker.inubit.mcp.application.ReleaseDiscoveryTest 0
de.dadecker.inubit.mcp.application.ReleasePlannerTest 0
de.dadecker.inubit.mcp.application.RepositoryChangeSetTest 1973
de.dadecker.inubit.mcp.application.RepositoryImportFailureTest 2864
de.dadecker.inubit.mcp.application.RepositoryImportTest 7635
de.dadecker.inubit.mcp.application.RepositoryRestoreTest 1398
de.dadecker.inubit.mcp.application.RepositoryStepTest 639
de.dadecker.inubit.mcp.application.RestoreDeploymentTest 102
de.dadecker.inubit.mcp.application.RestoreServiceTest 1538
de.dadecker.inubit.mcp.application.ResultLimiterTest 0
de.dadecker.inubit.mcp.application.ServerLogAuditTest 0
de.dadecker.inubit.mcp.application.ServerLogLoggingTest 0
de.dadecker.inubit.mcp.application.ServerLogServiceTest 0
de.dadecker.inubit.mcp.application.ServerOperationDeleteErrorsTest 0
de.dadecker.inubit.mcp.application.ServerOperationServiceTest 0
de.dadecker.inubit.mcp.application.ServerSettingsServiceTest 0
de.dadecker.inubit.mcp.application.SetActiveTest 357
de.dadecker.inubit.mcp.application.SimilarNamesTest 0
de.dadecker.inubit.mcp.application.StageValueHeuristicsTest 0
de.dadecker.inubit.mcp.application.StructureCorpusTest 0
de.dadecker.inubit.mcp.application.TagAdministrationServiceTest 0
de.dadecker.inubit.mcp.application.TagServiceTest 0
de.dadecker.inubit.mcp.application.TargetFolderRulesTest 0
de.dadecker.inubit.mcp.application.TargetResolverTest 0
de.dadecker.inubit.mcp.application.UpdateCheckTest 0
de.dadecker.inubit.mcp.application.UserGroupOwnerTest 483
de.dadecker.inubit.mcp.application.UserReadServiceTest 0
de.dadecker.inubit.mcp.application.V61RefusalTest 0
de.dadecker.inubit.mcp.application.V74RefusalTest 0
de.dadecker.inubit.mcp.application.V90AdmissionTest 0
de.dadecker.inubit.mcp.application.VersionGateActionTest 0
de.dadecker.inubit.mcp.application.VersionGateTest 0
de.dadecker.inubit.mcp.application.VersionLineRegressionTest 0
de.dadecker.inubit.mcp.application.WorkspaceExportTest 216
de.dadecker.inubit.mcp.application.WorkspaceLocalChangesTest 48
de.dadecker.inubit.mcp.application.WorkspaceLockTest 0
de.dadecker.inubit.mcp.application.WorkspaceServiceRepositoryExportTest 107
de.dadecker.inubit.mcp.application.WriteChallengeRegistryTest 0
de.dadecker.inubit.mcp.application.WriteGuardTest 0
de.dadecker.inubit.mcp.application.WriteLockTest 0
de.dadecker.inubit.mcp.application.WriteRaceToolsTest 242
de.dadecker.inubit.mcp.application.knowledge.KnowledgeAnnouncementTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeAuditTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeBoundsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeDirectoryTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeHistoryTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeLimitsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeLockTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceCredentialsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceReadTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceRecordTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceSearchTest 0
de.dadecker.inubit.mcp.application.knowledge.NoteMetadataTest 0
de.dadecker.inubit.mcp.application.knowledge.NoteRefsTest 0
de.dadecker.inubit.mcp.application.knowledge.SecretFinderTest 0
de.dadecker.inubit.mcp.application.knowledge.SimilarNamesAccessTest 0
de.dadecker.inubit.mcp.application.knowledge.VersionTokenTest 0
de.dadecker.inubit.mcp.application.nodetools.ClusterNodeServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.IoLogServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseSchedulerTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseStoreTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseTwoInstanceTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelAuditTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceCleanupTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceResetTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceSetTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeConfigServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeLogLevelLocksTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeTextMaskingTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeToolsVersionSelectionTest 0
de.dadecker.inubit.mcp.application.nodetools.ProcessLivenessTest 0
de.dadecker.inubit.mcp.architecture.AwsSdkDependencyTest 0
de.dadecker.inubit.mcp.architecture.InterfaceCoverageCheckTest 0
de.dadecker.inubit.mcp.architecture.JnaDependencyTest 0
de.dadecker.inubit.mcp.architecture.PackageBoundaryTest 0
de.dadecker.inubit.mcp.architecture.PartnerNoWriteTest 0
de.dadecker.inubit.mcp.architecture.RestEndpointRegistryTest 0
de.dadecker.inubit.mcp.architecture.TemplateGrammarTest 0
de.dadecker.inubit.mcp.architecture.UserHomeReadGuardTest 0
de.dadecker.inubit.mcp.config.CliClientsConfigTest 0
de.dadecker.inubit.mcp.config.CliCompatibilityTest 0
de.dadecker.inubit.mcp.config.CliPathsTest 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Archives 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$CredentialsSections 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Deploy 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Development 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Knowledge 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Location 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Parsing 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$PinPerServer 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Unsupported 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$UpdateCheck 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$VersionLineValues 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Workspace 0
de.dadecker.inubit.mcp.config.ConfigLocationTest 0
de.dadecker.inubit.mcp.config.ConfigSummaryTest 0
de.dadecker.inubit.mcp.config.ConfigSummaryTest$ClientChoice 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$ClientRange 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$Entries 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$Lines 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$OnWindows 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$PinnedNodes 0
de.dadecker.inubit.mcp.config.ConfigValidatorKnowledgeTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Archives 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Chain 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$DeployConfirmationTtl 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Development 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Errors 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$NodeToolOptIn 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$OnWindows 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$OtherProfileFiles 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$PinPerServer 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$QueueEntryRead 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$RepositorySwitch 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$SecretSources 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$ServerLogRead 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Warnings 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Workspace 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$WorkspaceOnDisk 0
de.dadecker.inubit.mcp.config.CredentialRulesTest 0
de.dadecker.inubit.mcp.config.CredentialStoreTest 0
de.dadecker.inubit.mcp.config.EffectiveNodeConfigCliForTest 0
de.dadecker.inubit.mcp.config.EffectiveNodeConfigTest 0
de.dadecker.inubit.mcp.config.EntryCheckTest 0
de.dadecker.inubit.mcp.config.FetchedTest 0
de.dadecker.inubit.mcp.config.Format001DetectorTest 0
de.dadecker.inubit.mcp.config.JdkReleaseTest 0
de.dadecker.inubit.mcp.config.KnowledgeStatusTest 0
de.dadecker.inubit.mcp.config.LeftoverVariablesTest 0
de.dadecker.inubit.mcp.config.MigrationGuideExampleTest 0
de.dadecker.inubit.mcp.config.NodeToolsDocsTest 0
de.dadecker.inubit.mcp.config.ParameterNamesTest 0
de.dadecker.inubit.mcp.config.ProfileSectionTest 0
de.dadecker.inubit.mcp.config.ProfileSectionTest$Loading 0
de.dadecker.inubit.mcp.config.ProfileSectionTest$Validation 0
de.dadecker.inubit.mcp.config.QueueEntryDocsTest 0
de.dadecker.inubit.mcp.config.SecretLabelsTest 0
de.dadecker.inubit.mcp.config.SecretPlanTest 0
de.dadecker.inubit.mcp.config.SecretSourceConfigTest 0
de.dadecker.inubit.mcp.config.ServerLogDocsTest 0
de.dadecker.inubit.mcp.config.UpdateCheckSettingTest 0
de.dadecker.inubit.mcp.config.WindowsArgumentsTest 0
de.dadecker.inubit.mcp.domain.model.ArchiveFileNamesTest 0
de.dadecker.inubit.mcp.domain.model.ArtifactRefTest 0
de.dadecker.inubit.mcp.domain.model.CapabilityMatrixTest 0
de.dadecker.inubit.mcp.domain.model.ChangeRecordsTest 0
de.dadecker.inubit.mcp.domain.model.ChangeSetTest 0
de.dadecker.inubit.mcp.domain.model.CheckFindingTest 0
de.dadecker.inubit.mcp.domain.model.CliHealthSnapshotTest 0
de.dadecker.inubit.mcp.domain.model.ClientKeyTest 0
de.dadecker.inubit.mcp.domain.model.ClientVersionTest 0
de.dadecker.inubit.mcp.domain.model.DurationsTest 0
de.dadecker.inubit.mcp.domain.model.EntryContentClassifierTest 0
de.dadecker.inubit.mcp.domain.model.ExcerptLineTest 0
de.dadecker.inubit.mcp.domain.model.HealthReportTest 0
de.dadecker.inubit.mcp.domain.model.HistoryEntryTest 0
de.dadecker.inubit.mcp.domain.model.ImportOutcomeTest 0
de.dadecker.inubit.mcp.domain.model.ImportScopeTest 0
de.dadecker.inubit.mcp.domain.model.InterfaceCoverageResourceTest 0
de.dadecker.inubit.mcp.domain.model.InterfaceCoverageTest 0
de.dadecker.inubit.mcp.domain.model.InubitVersionTest 0
de.dadecker.inubit.mcp.domain.model.KeyMaterialTest 0
de.dadecker.inubit.mcp.domain.model.LogExcerptTest 0
de.dadecker.inubit.mcp.domain.model.LogWindowTest 0
de.dadecker.inubit.mcp.domain.model.MajorMinorTest 0
de.dadecker.inubit.mcp.domain.model.MaskedTest 0
de.dadecker.inubit.mcp.domain.model.NameCodecTest 0
de.dadecker.inubit.mcp.domain.model.NodeIdTest 0
de.dadecker.inubit.mcp.domain.model.NodeResultTest 0
de.dadecker.inubit.mcp.domain.model.NodeSummaryStartCliTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateClientsTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateStaleMarkTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateTest 0
de.dadecker.inubit.mcp.domain.model.NoteNameTest 0
de.dadecker.inubit.mcp.domain.model.PageTest 0
de.dadecker.inubit.mcp.domain.model.ProcessQueryTest 0
de.dadecker.inubit.mcp.domain.model.QueueEntriesTest 0
de.dadecker.inubit.mcp.domain.model.QueueEntryRowTest 0
de.dadecker.inubit.mcp.domain.model.RepositoryClosureTest 0
de.dadecker.inubit.mcp.domain.model.RepositoryPathsTest 0
de.dadecker.inubit.mcp.domain.model.SecretPlaceholderTest 0
de.dadecker.inubit.mcp.domain.model.SecretRulesTest 0
de.dadecker.inubit.mcp.domain.model.SecretTextMaskerLinesTest 0
de.dadecker.inubit.mcp.domain.model.SecretTextMaskerTest 0
de.dadecker.inubit.mcp.domain.model.SemVerTest 0
de.dadecker.inubit.mcp.domain.model.ServerLogKindTest 0
de.dadecker.inubit.mcp.domain.model.ServerSettingsTest 0
de.dadecker.inubit.mcp.domain.model.ServerUpdateTest 0
de.dadecker.inubit.mcp.domain.model.StageChainTest 0
de.dadecker.inubit.mcp.domain.model.SystemVariablesTest 0
de.dadecker.inubit.mcp.domain.model.TargetTest 0
de.dadecker.inubit.mcp.domain.model.TerminologyTest 0
de.dadecker.inubit.mcp.domain.model.ToolErrorExceptionTest 0
de.dadecker.inubit.mcp.domain.model.ToolErrorTest 0
de.dadecker.inubit.mcp.domain.model.TruncationTest 0
de.dadecker.inubit.mcp.domain.model.UnavailablePartTest 0
de.dadecker.inubit.mcp.domain.model.UserRecordsTest 0
de.dadecker.inubit.mcp.domain.model.VersionSettingTest 0
de.dadecker.inubit.mcp.domain.model.WorkspacePathTest 0
de.dadecker.inubit.mcp.domain.model.WritePermitTest 0
de.dadecker.inubit.mcp.domain.model.WriteRefusedExceptionTest 0
de.dadecker.inubit.mcp.domain.model.XsltRunTest 0
de.dadecker.inubit.mcp.domain.model.management.DifferenceTest 0
de.dadecker.inubit.mcp.domain.model.management.ElementEntryTest 0
de.dadecker.inubit.mcp.domain.model.management.ExternalSystemTest 0
de.dadecker.inubit.mcp.domain.model.management.ExternalSystemsTest 0
de.dadecker.inubit.mcp.domain.model.management.LinkedModuleTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagementIndexTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagementSectionTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagingElementTest 0
de.dadecker.inubit.mcp.domain.model.management.ReasonTest 0
de.dadecker.inubit.mcp.domain.model.management.SystemDiagramManagementTest 0
de.dadecker.inubit.mcp.domain.model.management.UnreadableTest 0
de.dadecker.inubit.mcp.domain.model.node.ClusterNodeTest 0
de.dadecker.inubit.mcp.domain.model.node.ClusterNodesTest 0
de.dadecker.inubit.mcp.domain.model.node.IoLogEntryTest 0
de.dadecker.inubit.mcp.domain.model.node.IoLogListingTest 0
de.dadecker.inubit.mcp.domain.model.node.IoMessageRefTest 0
de.dadecker.inubit.mcp.domain.model.node.LeaseSummaryTest 0
de.dadecker.inubit.mcp.domain.model.node.LeaseTest 0
de.dadecker.inubit.mcp.domain.model.node.LoggerNameTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigNameTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigValueTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigValuesTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeStatusTest 0
de.dadecker.inubit.mcp.domain.model.partner.CommunicationCloudTest 0
de.dadecker.inubit.mcp.domain.model.partner.DiagramRefTest 0
de.dadecker.inubit.mcp.domain.model.partner.PartnerQueryTest 0
de.dadecker.inubit.mcp.domain.model.partner.SecretFingerprintTest 0
de.dadecker.inubit.mcp.domain.model.partner.SettingValueTest 0
de.dadecker.inubit.mcp.domain.port.ConfiguredSecretsTest 0
de.dadecker.inubit.mcp.domain.port.IoLogReadTest 0
de.dadecker.inubit.mcp.domain.port.PortsTest 0
de.dadecker.inubit.mcp.domain.port.ProcessQueryPortTest 0
de.dadecker.inubit.mcp.infra.AuditLogTest 0
de.dadecker.inubit.mcp.infra.BuildInfoTest 0
de.dadecker.inubit.mcp.infra.FileUpdateCacheTest 0
de.dadecker.inubit.mcp.infra.ResultJsonTest 0
de.dadecker.inubit.mcp.infra.ScrubbingJsonEncoderTest 0
de.dadecker.inubit.mcp.infra.SecretScrubberTest 0
de.dadecker.inubit.mcp.infra.StderrStatusListenerTest 0
de.dadecker.inubit.mcp.infra.StdoutGuardTest 0
de.dadecker.inubit.mcp.isolation.TwoProfilesTest 3
de.dadecker.inubit.mcp.live.CredentialStoreLiveOptInTest 0
de.dadecker.inubit.mcp.live.LiveTargetTest 0
de.dadecker.inubit.mcp.live.ManageTagsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.NodeToolsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerDebugSessionLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerReadsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerWritesLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.QueueEntryLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.ServerLogLiveTestSupportTest 0
de.dadecker.inubit.mcp.mcp.InboundLineFilterTest 0
de.dadecker.inubit.mcp.mcp.InterfaceCoverageDocsTest 0
de.dadecker.inubit.mcp.mcp.McpServerSmokeTest 0
de.dadecker.inubit.mcp.mcp.ProcessControlToolsTest 0
de.dadecker.inubit.mcp.mcp.ResultMapperTest 0
de.dadecker.inubit.mcp.mcp.SchemaRendererTest 0
de.dadecker.inubit.mcp.mcp.SchemaResourcesTest 0
de.dadecker.inubit.mcp.mcp.SerializingTransportProviderTest 0
de.dadecker.inubit.mcp.mcp.ServerIdentityTest 0
de.dadecker.inubit.mcp.mcp.TerminologyRenderingTest 0
de.dadecker.inubit.mcp.mcp.ToolHintsTest 0
de.dadecker.inubit.mcp.mcp.UpdateNoticeServerTest 0
de.dadecker.inubit.mcp.mcp.UpdateNoticeTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveChangelogTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveSetupSecurityDocsTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveToolReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.ArtifactToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.CheckArtifactsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.DeployReleaseToolTest 6
de.dadecker.inubit.mcp.mcp.tools.DeploymentReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.DevelopmentToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.DocsWindowsStatementsTest 0
de.dadecker.inubit.mcp.mcp.tools.DownloadServerLogToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArchivesContentTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArchivesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArtifactsToolTest 32
de.dadecker.inubit.mcp.mcp.tools.FindPartnersToolTest 0
de.dadecker.inubit.mcp.mcp.tools.FindProcessesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetHealthOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.GetHealthToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetInventoryItemToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetNodeConfigToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetServerSettingsOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.GetServerSettingsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ImportArtifactsToolTest 772
de.dadecker.inubit.mcp.mcp.tools.KnowledgeToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.ListClusterNodesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ListInventoryToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ListNodesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ManageTagsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.NodePagesTest 0
de.dadecker.inubit.mcp.mcp.tools.OperateServerToolTest 0
de.dadecker.inubit.mcp.mcp.tools.QueryLogsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadIoLogToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadKnowledgeToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadModelDetailsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadQueueEntryToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadUsersOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadUsersToolTest 0
de.dadecker.inubit.mcp.mcp.tools.RecordKnowledgeToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ResetTemporaryLogLevelToolTest 0
de.dadecker.inubit.mcp.mcp.tools.RestoreBackupToolTest 131
de.dadecker.inubit.mcp.mcp.tools.RunE2eTestToolTest 0
de.dadecker.inubit.mcp.mcp.tools.SetActiveToolTest 36
de.dadecker.inubit.mcp.mcp.tools.SetTemporaryLogLevelToolTest 0
de.dadecker.inubit.mcp.mcp.tools.TagArtifactsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ToolArgumentsTest 0
de.dadecker.inubit.mcp.mcp.tools.V61UnverifiedReadsTest 0
de.dadecker.inubit.mcp.mcp.tools.WindowsReadOnlyToolsTest 0
de.dadecker.inubit.mcp.mcp.tools.WindowsWriteToolsTest 366
de.dadecker.inubit.mcp.release.CiWorkflowTest 0
de.dadecker.inubit.mcp.security.ArchiveExportSecretLeakTest 7
de.dadecker.inubit.mcp.security.DeploySecretLeakTest 113
de.dadecker.inubit.mcp.security.ErrorExcerptSecretLeakTest 0
de.dadecker.inubit.mcp.security.IdentifierListsTest 0
de.dadecker.inubit.mcp.security.ImportSecretLeakTest 761
de.dadecker.inubit.mcp.security.KnowledgeSecretLeakTest 0
de.dadecker.inubit.mcp.security.LiteralIndexTest 0
de.dadecker.inubit.mcp.security.ManagementSecretLeakTest 0
de.dadecker.inubit.mcp.security.ModelDetailsSecretLeakTest 0
de.dadecker.inubit.mcp.security.NoCustomerIdentifiersTest 0
de.dadecker.inubit.mcp.security.NoEnvironmentCredentialsTest 0
de.dadecker.inubit.mcp.security.NoSecretLeakTest 0
de.dadecker.inubit.mcp.security.OperationSecretLeakTest 0
de.dadecker.inubit.mcp.security.PartnerSecretLeakTest 0
de.dadecker.inubit.mcp.security.PythonRegexTest 0
de.dadecker.inubit.mcp.security.ReadUsersSecretLeakTest 0
de.dadecker.inubit.mcp.security.SecretLeakTest 20
de.dadecker.inubit.mcp.security.ServerSettingsSecretLeakTest 0
de.dadecker.inubit.mcp.testing.FakeCredentialStoreTest 0
de.dadecker.inubit.mcp.testing.FakeInubitClientTest 0
de.dadecker.inubit.mcp.testing.FakeParameterStoreTest 0
de.dadecker.inubit.mcp.testing.FakeStartCliTest 0
de.dadecker.inubit.mcp.testing.PlatformTest 0
de.dadecker.inubit.mcp.testing.V90CasesTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsRegistrationTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsReportTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsTest 16
de.dadecker.inubit.mcp.tools.NodeToolsFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.QueueEntryFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.RecordFixturesCatalogueTest 0
de.dadecker.inubit.mcp.tools.RecordFixturesCatalogueTest$Recording 0
de.dadecker.inubit.mcp.tools.RecordFixturesPs1Test 0
de.dadecker.inubit.mcp.tools.ServerLogFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.V90FixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.V90RecordedFixturesTest 0
```

</details>

<details><summary>Windows CI <code>integration-21996.txt</code>: 1 classes, 0 git starts</summary>

```
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperPackagingIT 0
```

</details>

<details><summary>Windows CI <code>integration-6216.txt</code>: 1 classes, 0 git starts</summary>

```
de.dadecker.inubit.mcp.application.knowledge.KnowledgeCrossProcessIT 0
```

</details>

<details><summary>Windows CI <code>integration-6436.txt</code>: 1 classes, 0 git starts</summary>

```
de.dadecker.inubit.mcp.JarVersionIT 0
```

</details>

<details><summary>Windows CI <code>serial-16056.txt</code>: 11 classes, 1669 git starts</summary>

```
de.dadecker.inubit.mcp.application.ArchiveExportPerformanceTest 0
de.dadecker.inubit.mcp.application.DeployTimingTest 6
de.dadecker.inubit.mcp.application.ImportServiceTest 1446
de.dadecker.inubit.mcp.application.LogExcerptPerformanceTest 0
de.dadecker.inubit.mcp.application.ManagementServicePerformanceTest 0
de.dadecker.inubit.mcp.application.PartnerServicePerformanceTest 0
de.dadecker.inubit.mcp.application.RepositoryImportTimingTest 217
de.dadecker.inubit.mcp.application.SecretTimingTest 0
de.dadecker.inubit.mcp.application.V61HealthTimingTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeBoundsTest 0
de.dadecker.inubit.mcp.performance.HealthOverviewPerformanceTest 0
```

</details>

<details><summary>Windows CI <code>unit-1804.txt</code>: 177 classes, 14153 git starts</summary>

```
de.dadecker.inubit.mcp.ToolAnnouncementTest 0
de.dadecker.inubit.mcp.WiringAuditTest 77
de.dadecker.inubit.mcp.adapter.ModelDetailsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.NodeSecretsCredentialStoreTest 0
de.dadecker.inubit.mcp.adapter.NodeSecretsTest 0
de.dadecker.inubit.mcp.adapter.RefusingPortsTest 0
de.dadecker.inubit.mcp.adapter.SettingsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCorpusTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReaderTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReferencesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.DerivedFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.EmbeddedDocumentsTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ImportAssemblerTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.LayoutDiffTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerChannelDecisionTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerSecretRulesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RawZipTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryMetadataTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryReferencesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretFingerprinterTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretRedactorTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretValuesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81WorkflowArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.WorkflowComparisonTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceWriterTest 0
de.dadecker.inubit.mcp.adapter.cli.CliClientProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.CliConcurrencyLimiterTest 0
de.dadecker.inubit.mcp.adapter.cli.CliImportRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerMessagesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerSessionTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.StartCliEnvironmentTest 0
de.dadecker.inubit.mcp.adapter.cli.StartCliPinProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.V81ArtifactAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.V90CliContractTest 0
de.dadecker.inubit.mcp.adapter.cli.WindowsCommandLineInjectionTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ActiveTagParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliLibraryRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliOperationRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliSettingsRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliTagAdminRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliUserRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.DbToleranceParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.FingerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.MaintenanceStateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.PrivilegedWorkflowsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ProcessDeleteAnswerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.SettingsCliV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.WhoParserTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogVersionSelectionTest 0
de.dadecker.inubit.mcp.adapter.cli.log.WebServiceLogClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliClusterNodeAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliLogLevelAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliNodeConfigAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeFramesClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeHelperRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryHelperClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryVersionSelectionTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.WfspParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ConnectionWindowsTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74HelpContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74PortSetTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74ProcessQueryContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81TagAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.VersionHistoryParserTest 0
de.dadecker.inubit.mcp.adapter.github.GitHubReleaseSourceTest 0
de.dadecker.inubit.mcp.adapter.os.OsPrivateFileSystemTest 0
de.dadecker.inubit.mcp.adapter.os.PosixSystemTest 0
de.dadecker.inubit.mcp.adapter.os.SecretServiceStoreTest 0
de.dadecker.inubit.mcp.adapter.os.StoreGateTest 0
de.dadecker.inubit.mcp.adapter.os.ToolRunTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsNetworkPathsTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientAcceptTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientJsonErrorTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientTest 0
de.dadecker.inubit.mcp.adapter.rest.PinningTrustManagerTest 0
de.dadecker.inubit.mcp.adapter.rest.RestEndpointTest 0
de.dadecker.inubit.mcp.adapter.rest.SslContextsTest 0
de.dadecker.inubit.mcp.adapter.rest.TlsHandshakeCheckTest 0
de.dadecker.inubit.mcp.adapter.rest.V90RestContractTest 0
de.dadecker.inubit.mcp.adapter.rest.XmlSupportTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ConfigurationJsonParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.DiagramExportParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ExternalSystemsFixtureTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.JsonLeafMaskerTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.LicenseXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.LogRequestBuilderTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ManagementFixturesTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelDetailParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelDetailsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelListParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModuleDetailXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ProcessUserColumnV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ProcessUserColumnV90ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueEntryRowParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueEntryRowsContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueLogRowParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.SettingsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.SystemInfoXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.UserListXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.UsersV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81LogAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81MaintenanceProbeTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81PartnerManagementAdapterContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81SettingsAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81UserAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81VersionDetectorTest 0
de.dadecker.inubit.mcp.adapter.soap.SoapE2eClientTest 0
de.dadecker.inubit.mcp.adapter.soap.SoapE2eClientWriteLockTest 0
de.dadecker.inubit.mcp.application.ActionCatalogTest 0
de.dadecker.inubit.mcp.application.ArchiveExportAuditTest 0
de.dadecker.inubit.mcp.application.ArchiveExportConcurrencyTest 0
de.dadecker.inubit.mcp.application.ArchiveExportServiceTest 0
de.dadecker.inubit.mcp.application.ArchiveFolderWriterTest 0
de.dadecker.inubit.mcp.application.ArtifactCheckServiceTest 0
de.dadecker.inubit.mcp.application.ChangeToolsProductionRefusalTest 0
de.dadecker.inubit.mcp.application.CheckinCommentReasonTest 0
de.dadecker.inubit.mcp.application.ConfirmationRegistryTest 0
de.dadecker.inubit.mcp.application.ConflictDetectorTest 998
de.dadecker.inubit.mcp.application.DeployGuardTest 0
de.dadecker.inubit.mcp.application.DeployHarnessTest 0
de.dadecker.inubit.mcp.application.DeployLockTest 0
de.dadecker.inubit.mcp.application.DeployProtocolMissingTest 24
de.dadecker.inubit.mcp.application.DeployServiceVersionTest 18
de.dadecker.inubit.mcp.application.DeploymentLedgerTest 0
de.dadecker.inubit.mcp.application.DevelopmentAuditTest 1544
de.dadecker.inubit.mcp.application.ImportRecoveryTest 2212
de.dadecker.inubit.mcp.application.ImportTagTest 687
de.dadecker.inubit.mcp.application.LogFileWriterTest 0
de.dadecker.inubit.mcp.application.NodeDeployerWriteLockTest 111
de.dadecker.inubit.mcp.application.OwnStaleMarkTest 321
de.dadecker.inubit.mcp.application.OwnerOnlyFoldersTest 0
de.dadecker.inubit.mcp.application.RepositoryImportTest 7635
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceSearchTest 0
de.dadecker.inubit.mcp.application.knowledge.SimilarNamesAccessTest 0
de.dadecker.inubit.mcp.application.knowledge.VersionTokenTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceSetTest 0
de.dadecker.inubit.mcp.mcp.InboundLineFilterTest 0
de.dadecker.inubit.mcp.mcp.InterfaceCoverageDocsTest 0
de.dadecker.inubit.mcp.mcp.McpServerSmokeTest 0
de.dadecker.inubit.mcp.mcp.tools.DeployReleaseToolTest 6
de.dadecker.inubit.mcp.mcp.tools.DeploymentReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.FindPartnersToolTest 0
de.dadecker.inubit.mcp.mcp.tools.FindProcessesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetHealthOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.GetHealthToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ListNodesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadQueueEntryToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadUsersOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.RecordKnowledgeToolTest 0
de.dadecker.inubit.mcp.mcp.tools.RestoreBackupToolTest 131
de.dadecker.inubit.mcp.mcp.tools.WindowsWriteToolsTest 366
de.dadecker.inubit.mcp.security.KnowledgeSecretLeakTest 0
de.dadecker.inubit.mcp.security.LiteralIndexTest 0
de.dadecker.inubit.mcp.security.ManagementSecretLeakTest 0
de.dadecker.inubit.mcp.security.ModelDetailsSecretLeakTest 0
de.dadecker.inubit.mcp.security.NoCustomerIdentifiersTest 0
de.dadecker.inubit.mcp.security.NoEnvironmentCredentialsTest 0
de.dadecker.inubit.mcp.security.NoSecretLeakTest 0
de.dadecker.inubit.mcp.security.SecretLeakTest 23
de.dadecker.inubit.mcp.testing.FakeStartCliTest 0
de.dadecker.inubit.mcp.tools.QueueEntryFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.ServerLogFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.V90FixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.V90RecordedFixturesTest 0
```

</details>

<details><summary>Windows CI <code>unit-6172.txt</code>: 286 classes, 8792 git starts</summary>

```
de.dadecker.inubit.mcp.DownloadServerLogWiringTest 0
de.dadecker.inubit.mcp.ExportArchivesWiringTest 0
de.dadecker.inubit.mcp.ExportArtifactsWiringTest 0
de.dadecker.inubit.mcp.ExportShutdownProcessTest 0
de.dadecker.inubit.mcp.GetNodeConfigWiringTest 0
de.dadecker.inubit.mcp.KnowledgeProfilesTest 0
de.dadecker.inubit.mcp.KnowledgeToolsWiringTest 0
de.dadecker.inubit.mcp.LeaseShutdownWiringTest 0
de.dadecker.inubit.mcp.ListClusterNodesWiringTest 0
de.dadecker.inubit.mcp.LogLevelWiringTest 0
de.dadecker.inubit.mcp.MainProcessTest 0
de.dadecker.inubit.mcp.MainTest 0
de.dadecker.inubit.mcp.MessageTerminologyTest 0
de.dadecker.inubit.mcp.PrivateObjectCheckTest 0
de.dadecker.inubit.mcp.ReadIoLogWiringTest 0
de.dadecker.inubit.mcp.ReadQueueEntryWiringTest 0
de.dadecker.inubit.mcp.RotationInsideAFanOutTest 0
de.dadecker.inubit.mcp.StartCliClientWiringTest 0
de.dadecker.inubit.mcp.WiringHomeLocationsTest 0
de.dadecker.inubit.mcp.adapter.AdapterGatewayFactoryTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerWindowsSelectTest 0
de.dadecker.inubit.mcp.adapter.cli.CliSessionCommandTest 0
de.dadecker.inubit.mcp.adapter.cli.CliSessionParserTest 0
de.dadecker.inubit.mcp.adapter.cli.CliTagRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliTraceRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.OutputDecoderTest 0
de.dadecker.inubit.mcp.adapter.cli.ProcessRunTest 0
de.dadecker.inubit.mcp.adapter.cli.TlsPeerTest 0
de.dadecker.inubit.mcp.adapter.cli.V61FixturesShapeTest 0
de.dadecker.inubit.mcp.adapter.cli.V61RecordedFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.V74FixturesShapeTest 0
de.dadecker.inubit.mcp.adapter.cli.V74RecordedFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.WindowsCommandLineTest 0
de.dadecker.inubit.mcp.adapter.cli.WindowsProcessTreeTest 0
de.dadecker.inubit.mcp.adapter.cli.log.CliWebServiceLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliIoLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeToolsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ConnectionTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61HealthAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61PsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61QueryRulesTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61SessionParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74HealthContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.ModuleIndexParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81ImportAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81ProcessControlAdapterTest 0
de.dadecker.inubit.mcp.application.E2eTestServiceTest 0
de.dadecker.inubit.mcp.application.EntryTextTest 0
de.dadecker.inubit.mcp.application.ExcerptPermitTest 0
de.dadecker.inubit.mcp.application.FakeServerTest 7
de.dadecker.inubit.mcp.application.FanOutTest 0
de.dadecker.inubit.mcp.application.ImportConfirmationTest 1282
de.dadecker.inubit.mcp.application.ImportRollbackTest 1446
de.dadecker.inubit.mcp.application.ImportServiceTest 1008
de.dadecker.inubit.mcp.application.InventoryBoundsTest 0
de.dadecker.inubit.mcp.application.InventoryServiceTest 0
de.dadecker.inubit.mcp.application.LogTextTest 0
de.dadecker.inubit.mcp.application.LogWindowReaderTest 0
de.dadecker.inubit.mcp.application.MiniJsonTest 0
de.dadecker.inubit.mcp.application.MissingProtocolTest 0
de.dadecker.inubit.mcp.application.ModelDetailServiceManagementTest 0
de.dadecker.inubit.mcp.application.ModelDetailServiceTest 0
de.dadecker.inubit.mcp.application.ModuleUsageTest 0
de.dadecker.inubit.mcp.application.NodeOverviewClientKeyTest 0
de.dadecker.inubit.mcp.application.NodeOverviewTest 0
de.dadecker.inubit.mcp.application.NodeVersionsTest 0
de.dadecker.inubit.mcp.application.OwnerOnlyFileLockTest 0
de.dadecker.inubit.mcp.application.PackageWriterTest 0
de.dadecker.inubit.mcp.application.PartnerServiceListTest 0
de.dadecker.inubit.mcp.application.PartnerServiceReadTest 0
de.dadecker.inubit.mcp.application.PartnerServiceSearchTest 0
de.dadecker.inubit.mcp.application.ProcessControlServiceTest 0
de.dadecker.inubit.mcp.application.QueueEntryLoggingTest 0
de.dadecker.inubit.mcp.application.QueueEntryServiceTest 0
de.dadecker.inubit.mcp.application.QueueEntryServiceVersionTest 0
de.dadecker.inubit.mcp.application.RawOutputReportTest 0
de.dadecker.inubit.mcp.application.ReleaseDiscoveryTest 0
de.dadecker.inubit.mcp.application.ReleasePlannerTest 0
de.dadecker.inubit.mcp.application.RepositoryImportFailureTest 2864
de.dadecker.inubit.mcp.application.RepositoryStepTest 639
de.dadecker.inubit.mcp.application.RestoreDeploymentTest 102
de.dadecker.inubit.mcp.application.ResultLimiterTest 0
de.dadecker.inubit.mcp.application.ServerLogAuditTest 0
de.dadecker.inubit.mcp.application.ServerLogLoggingTest 0
de.dadecker.inubit.mcp.application.ServerLogServiceTest 0
de.dadecker.inubit.mcp.application.ServerOperationDeleteErrorsTest 0
de.dadecker.inubit.mcp.application.ServerOperationServiceTest 0
de.dadecker.inubit.mcp.application.ServerSettingsServiceTest 0
de.dadecker.inubit.mcp.application.SetActiveTest 357
de.dadecker.inubit.mcp.application.SimilarNamesTest 0
de.dadecker.inubit.mcp.application.StageValueHeuristicsTest 0
de.dadecker.inubit.mcp.application.StructureCorpusTest 0
de.dadecker.inubit.mcp.application.TagAdministrationServiceTest 0
de.dadecker.inubit.mcp.application.TagServiceTest 0
de.dadecker.inubit.mcp.application.TargetFolderRulesTest 0
de.dadecker.inubit.mcp.application.TargetResolverTest 0
de.dadecker.inubit.mcp.application.UpdateCheckTest 0
de.dadecker.inubit.mcp.application.UserGroupOwnerTest 483
de.dadecker.inubit.mcp.application.UserReadServiceTest 0
de.dadecker.inubit.mcp.application.V61RefusalTest 0
de.dadecker.inubit.mcp.application.V74RefusalTest 0
de.dadecker.inubit.mcp.application.WorkspaceLocalChangesTest 48
de.dadecker.inubit.mcp.application.WorkspaceLockTest 0
de.dadecker.inubit.mcp.application.WorkspaceServiceRepositoryExportTest 107
de.dadecker.inubit.mcp.application.WriteChallengeRegistryTest 0
de.dadecker.inubit.mcp.application.WriteGuardTest 0
de.dadecker.inubit.mcp.application.WriteLockTest 0
de.dadecker.inubit.mcp.application.WriteRaceToolsTest 242
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceCredentialsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceReadTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceRecordTest 0
de.dadecker.inubit.mcp.application.nodetools.ClusterNodeServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.IoLogServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseStoreTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseTwoInstanceTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelAuditTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceCleanupTest 0
de.dadecker.inubit.mcp.application.nodetools.ProcessLivenessTest 0
de.dadecker.inubit.mcp.config.CredentialRulesTest 0
de.dadecker.inubit.mcp.config.CredentialStoreTest 0
de.dadecker.inubit.mcp.config.EffectiveNodeConfigCliForTest 0
de.dadecker.inubit.mcp.config.EffectiveNodeConfigTest 0
de.dadecker.inubit.mcp.config.EntryCheckTest 0
de.dadecker.inubit.mcp.config.FetchedTest 0
de.dadecker.inubit.mcp.config.Format001DetectorTest 0
de.dadecker.inubit.mcp.config.JdkReleaseTest 0
de.dadecker.inubit.mcp.config.KnowledgeStatusTest 0
de.dadecker.inubit.mcp.config.LeftoverVariablesTest 0
de.dadecker.inubit.mcp.config.MigrationGuideExampleTest 0
de.dadecker.inubit.mcp.config.NodeToolsDocsTest 0
de.dadecker.inubit.mcp.config.ParameterNamesTest 0
de.dadecker.inubit.mcp.config.ProfileSectionTest 0
de.dadecker.inubit.mcp.config.ProfileSectionTest$Loading 0
de.dadecker.inubit.mcp.config.ProfileSectionTest$Validation 0
de.dadecker.inubit.mcp.config.QueueEntryDocsTest 0
de.dadecker.inubit.mcp.config.SecretPlanTest 0
de.dadecker.inubit.mcp.config.ServerLogDocsTest 0
de.dadecker.inubit.mcp.domain.model.ArchiveFileNamesTest 0
de.dadecker.inubit.mcp.domain.model.ArtifactRefTest 0
de.dadecker.inubit.mcp.domain.model.CapabilityMatrixTest 0
de.dadecker.inubit.mcp.domain.model.ChangeRecordsTest 0
de.dadecker.inubit.mcp.domain.model.ChangeSetTest 0
de.dadecker.inubit.mcp.domain.model.CheckFindingTest 0
de.dadecker.inubit.mcp.domain.model.CliHealthSnapshotTest 0
de.dadecker.inubit.mcp.domain.model.ClientKeyTest 0
de.dadecker.inubit.mcp.domain.model.ClientVersionTest 0
de.dadecker.inubit.mcp.domain.model.DurationsTest 0
de.dadecker.inubit.mcp.domain.model.EntryContentClassifierTest 0
de.dadecker.inubit.mcp.domain.model.ExcerptLineTest 0
de.dadecker.inubit.mcp.domain.model.HealthReportTest 0
de.dadecker.inubit.mcp.domain.model.HistoryEntryTest 0
de.dadecker.inubit.mcp.domain.model.ImportOutcomeTest 0
de.dadecker.inubit.mcp.domain.model.ImportScopeTest 0
de.dadecker.inubit.mcp.domain.model.InterfaceCoverageResourceTest 0
de.dadecker.inubit.mcp.domain.model.InterfaceCoverageTest 0
de.dadecker.inubit.mcp.domain.model.InubitVersionTest 0
de.dadecker.inubit.mcp.domain.model.KeyMaterialTest 0
de.dadecker.inubit.mcp.domain.model.LogExcerptTest 0
de.dadecker.inubit.mcp.domain.model.LogWindowTest 0
de.dadecker.inubit.mcp.domain.model.MajorMinorTest 0
de.dadecker.inubit.mcp.domain.model.MaskedTest 0
de.dadecker.inubit.mcp.domain.model.NameCodecTest 0
de.dadecker.inubit.mcp.domain.model.NodeIdTest 0
de.dadecker.inubit.mcp.domain.model.NodeSummaryStartCliTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateStaleMarkTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateTest 0
de.dadecker.inubit.mcp.domain.model.NoteNameTest 0
de.dadecker.inubit.mcp.domain.model.ProcessQueryTest 0
de.dadecker.inubit.mcp.domain.model.QueueEntryRowTest 0
de.dadecker.inubit.mcp.domain.model.RepositoryPathsTest 0
de.dadecker.inubit.mcp.domain.model.SemVerTest 0
de.dadecker.inubit.mcp.domain.model.ServerLogKindTest 0
de.dadecker.inubit.mcp.domain.model.ServerSettingsTest 0
de.dadecker.inubit.mcp.domain.model.ServerUpdateTest 0
de.dadecker.inubit.mcp.domain.model.StageChainTest 0
de.dadecker.inubit.mcp.domain.model.SystemVariablesTest 0
de.dadecker.inubit.mcp.domain.model.TargetTest 0
de.dadecker.inubit.mcp.domain.model.TerminologyTest 0
de.dadecker.inubit.mcp.domain.model.ToolErrorExceptionTest 0
de.dadecker.inubit.mcp.domain.model.ToolErrorTest 0
de.dadecker.inubit.mcp.domain.model.TruncationTest 0
de.dadecker.inubit.mcp.domain.model.UnavailablePartTest 0
de.dadecker.inubit.mcp.domain.model.UserRecordsTest 0
de.dadecker.inubit.mcp.domain.model.VersionSettingTest 0
de.dadecker.inubit.mcp.domain.model.WorkspacePathTest 0
de.dadecker.inubit.mcp.domain.model.WritePermitTest 0
de.dadecker.inubit.mcp.domain.model.WriteRefusedExceptionTest 0
de.dadecker.inubit.mcp.domain.model.XsltRunTest 0
de.dadecker.inubit.mcp.domain.model.management.DifferenceTest 0
de.dadecker.inubit.mcp.domain.model.management.ElementEntryTest 0
de.dadecker.inubit.mcp.domain.model.management.ExternalSystemTest 0
de.dadecker.inubit.mcp.domain.model.management.ExternalSystemsTest 0
de.dadecker.inubit.mcp.domain.model.management.LinkedModuleTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagementIndexTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagementSectionTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagingElementTest 0
de.dadecker.inubit.mcp.domain.model.management.ReasonTest 0
de.dadecker.inubit.mcp.domain.model.management.SystemDiagramManagementTest 0
de.dadecker.inubit.mcp.domain.model.node.LeaseSummaryTest 0
de.dadecker.inubit.mcp.domain.model.node.LoggerNameTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigNameTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigValueTest 0
de.dadecker.inubit.mcp.domain.model.partner.SecretFingerprintTest 0
de.dadecker.inubit.mcp.domain.model.partner.SettingValueTest 0
de.dadecker.inubit.mcp.domain.port.ConfiguredSecretsTest 0
de.dadecker.inubit.mcp.domain.port.IoLogReadTest 0
de.dadecker.inubit.mcp.domain.port.PortsTest 0
de.dadecker.inubit.mcp.domain.port.ProcessQueryPortTest 0
de.dadecker.inubit.mcp.infra.AuditLogTest 0
de.dadecker.inubit.mcp.infra.BuildInfoTest 0
de.dadecker.inubit.mcp.infra.FileUpdateCacheTest 0
de.dadecker.inubit.mcp.infra.ResultJsonTest 0
de.dadecker.inubit.mcp.infra.ScrubbingJsonEncoderTest 0
de.dadecker.inubit.mcp.infra.SecretScrubberTest 0
de.dadecker.inubit.mcp.infra.StderrStatusListenerTest 0
de.dadecker.inubit.mcp.infra.StdoutGuardTest 0
de.dadecker.inubit.mcp.isolation.TwoProfilesTest 3
de.dadecker.inubit.mcp.live.CredentialStoreLiveOptInTest 0
de.dadecker.inubit.mcp.live.LiveTargetTest 0
de.dadecker.inubit.mcp.live.ManageTagsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.NodeToolsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerDebugSessionLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerReadsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerWritesLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.QueueEntryLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.ServerLogLiveTestSupportTest 0
de.dadecker.inubit.mcp.mcp.ProcessControlToolsTest 0
de.dadecker.inubit.mcp.mcp.ResultMapperTest 0
de.dadecker.inubit.mcp.mcp.SchemaRendererTest 0
de.dadecker.inubit.mcp.mcp.SchemaResourcesTest 0
de.dadecker.inubit.mcp.mcp.SerializingTransportProviderTest 0
de.dadecker.inubit.mcp.mcp.ServerIdentityTest 0
de.dadecker.inubit.mcp.mcp.TerminologyRenderingTest 0
de.dadecker.inubit.mcp.mcp.ToolHintsTest 0
de.dadecker.inubit.mcp.mcp.UpdateNoticeServerTest 0
de.dadecker.inubit.mcp.mcp.UpdateNoticeTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveChangelogTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveSetupSecurityDocsTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveToolReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.ArtifactToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.CheckArtifactsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.DevelopmentToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.DocsWindowsStatementsTest 0
de.dadecker.inubit.mcp.mcp.tools.DownloadServerLogToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArchivesContentTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArchivesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArtifactsToolTest 32
de.dadecker.inubit.mcp.mcp.tools.GetInventoryItemToolTest 0
de.dadecker.inubit.mcp.mcp.tools.KnowledgeToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.ListClusterNodesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ListInventoryToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ManageTagsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.NodePagesTest 0
de.dadecker.inubit.mcp.mcp.tools.OperateServerToolTest 0
de.dadecker.inubit.mcp.mcp.tools.QueryLogsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadIoLogToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadKnowledgeToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadModelDetailsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadUsersToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ResetTemporaryLogLevelToolTest 0
de.dadecker.inubit.mcp.mcp.tools.RunE2eTestToolTest 0
de.dadecker.inubit.mcp.mcp.tools.SetActiveToolTest 36
de.dadecker.inubit.mcp.mcp.tools.SetTemporaryLogLevelToolTest 0
de.dadecker.inubit.mcp.mcp.tools.TagArtifactsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ToolArgumentsTest 0
de.dadecker.inubit.mcp.mcp.tools.V61UnverifiedReadsTest 0
de.dadecker.inubit.mcp.mcp.tools.WindowsReadOnlyToolsTest 0
de.dadecker.inubit.mcp.release.CiWorkflowTest 0
de.dadecker.inubit.mcp.security.ArchiveExportSecretLeakTest 7
de.dadecker.inubit.mcp.security.DeploySecretLeakTest 113
de.dadecker.inubit.mcp.security.OperationSecretLeakTest 0
de.dadecker.inubit.mcp.security.PartnerSecretLeakTest 0
de.dadecker.inubit.mcp.security.PythonRegexTest 0
de.dadecker.inubit.mcp.security.ReadUsersSecretLeakTest 0
de.dadecker.inubit.mcp.security.ServerSettingsSecretLeakTest 0
de.dadecker.inubit.mcp.testing.FakeCredentialStoreTest 0
de.dadecker.inubit.mcp.testing.FakeInubitClientTest 0
de.dadecker.inubit.mcp.testing.FakeParameterStoreTest 0
de.dadecker.inubit.mcp.testing.PlatformTest 0
de.dadecker.inubit.mcp.testing.V90CasesTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsRegistrationTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsReportTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsTest 16
de.dadecker.inubit.mcp.tools.NodeToolsFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.RecordFixturesCatalogueTest 0
de.dadecker.inubit.mcp.tools.RecordFixturesPs1Test 0
```

</details>

<details><summary>Windows CI <code>unit-7284.txt</code>: 223 classes, 10229 git starts</summary>

```
de.dadecker.inubit.mcp.DevelopmentWiringTest 0
de.dadecker.inubit.mcp.WiringE2eTest 0
de.dadecker.inubit.mcp.adapter.CredentialGuardTest 0
de.dadecker.inubit.mcp.adapter.OperateV81ContractTest 0
de.dadecker.inubit.mcp.adapter.PortSetRegistryTest 0
de.dadecker.inubit.mcp.adapter.ProfileSecretsTest 0
de.dadecker.inubit.mcp.adapter.StaleReportingPortsTest 0
de.dadecker.inubit.mcp.adapter.TagAdminV81ContractTest 0
de.dadecker.inubit.mcp.adapter.UsersV90ContractTest 0
de.dadecker.inubit.mcp.adapter.V81InventoryAdapterTest 0
de.dadecker.inubit.mcp.adapter.V81ServerOperationAdapterTest 0
de.dadecker.inubit.mcp.adapter.V81TagAdministrationAdapterTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodecTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveRoundTripTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.MetaStoreTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerManagementReaderTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RedactionGateTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryArchiveTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.XmlEqualityTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.XmlNormalizerTest 0
de.dadecker.inubit.mcp.adapter.aws.SsmParameterStoreTest 0
de.dadecker.inubit.mcp.adapter.cli.CliClientSelectorTest 0
de.dadecker.inubit.mcp.adapter.cli.CliCommandTest 0
de.dadecker.inubit.mcp.adapter.cli.CliDatesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliDeployExportsTest 0
de.dadecker.inubit.mcp.adapter.cli.CliExportRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRepositoryImportTest 0
de.dadecker.inubit.mcp.adapter.cli.CliResourcesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliVersionProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.DeployFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.ExportContentV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.ExportContentV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.ImportFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.ImportProtocolParserTest 0
de.dadecker.inubit.mcp.adapter.cli.WindowsSecretInspectionTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.LibraryListParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.MidnightTaskAnswerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ServerDateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ThreadsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.TraceStateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UnknownOutputTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UserGroupsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UsersCliV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperPackagingTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperProcessTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.FakeVendorClassesTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperFailuresTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperFramesTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperInstallationTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperRequestTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperTrustStoreTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperVariantTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.NodeConfigAllowlistTest 0
de.dadecker.inubit.mcp.adapter.cli.log.CliServerLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeToolsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.CliQueueEntryAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61HealthParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61LaunchGuardTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ProcessQueryAdapterTest 0
de.dadecker.inubit.mcp.adapter.git.GitCliTest 249
de.dadecker.inubit.mcp.adapter.os.CredentialStoresTest 0
de.dadecker.inubit.mcp.adapter.os.KeychainStoreTest 0
de.dadecker.inubit.mcp.adapter.os.NoJobTest 0
de.dadecker.inubit.mcp.adapter.os.OsPrivateFileSystemAclTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsCredentialStoreTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsJobTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsSystemTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientWriteLockTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81ModelDetailAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81MonitoringAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81ProcessQueryAdapterTest 0
de.dadecker.inubit.mcp.adapter.xslt.GuardedOutputTest 0
de.dadecker.inubit.mcp.adapter.xslt.IntegratedFunctionNamespaceTest 0
de.dadecker.inubit.mcp.adapter.xslt.InubitStandInsTest 0
de.dadecker.inubit.mcp.adapter.xslt.SaxonDependencyTest 0
de.dadecker.inubit.mcp.adapter.xslt.XmlValidationTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltCorpusTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltCoverageTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltRunnerTest 0
de.dadecker.inubit.mcp.application.BackupStoreAdministrationTest 0
de.dadecker.inubit.mcp.application.BackupStoreTest 0
de.dadecker.inubit.mcp.application.CapabilityExtensionTest 0
de.dadecker.inubit.mcp.application.ChangeAuditTest 0
de.dadecker.inubit.mcp.application.ChangeChallengesTest 0
de.dadecker.inubit.mcp.application.ChangeGuardTest 0
de.dadecker.inubit.mcp.application.ChangeLocksTest 0
de.dadecker.inubit.mcp.application.ChangeSetBuilderTest 254
de.dadecker.inubit.mcp.application.DeployExecuteTest 72
de.dadecker.inubit.mcp.application.DeployFailureTest 6
de.dadecker.inubit.mcp.application.DeployRobustnessTest 33
de.dadecker.inubit.mcp.application.DeployServiceTest 0
de.dadecker.inubit.mcp.application.DeployTransformerRewriteTest 15
de.dadecker.inubit.mcp.application.DevelopmentGuardTest 0
de.dadecker.inubit.mcp.application.DiagnosisServiceTest 0
de.dadecker.inubit.mcp.application.HealthServiceClientKeyTest 0
de.dadecker.inubit.mcp.application.HealthServiceTest 0
de.dadecker.inubit.mcp.application.ImportInubitNormalizationTest 329
de.dadecker.inubit.mcp.application.ImportPlainSecretPathTest 68
de.dadecker.inubit.mcp.application.ImportProtocolMissingTest 989
de.dadecker.inubit.mcp.application.ImportServiceRefusalTest 845
de.dadecker.inubit.mcp.application.ImportServiceVersionTest 643
de.dadecker.inubit.mcp.application.ImportTransformerRewriteTest 68
de.dadecker.inubit.mcp.application.InventoryCachePeekTest 0
de.dadecker.inubit.mcp.application.InventoryCacheTest 0
de.dadecker.inubit.mcp.application.InventoryOwnerTest 0
de.dadecker.inubit.mcp.application.InventoryServiceManagementTest 0
de.dadecker.inubit.mcp.application.ManagementMatcherTest 0
de.dadecker.inubit.mcp.application.ManagementServiceTest 0
de.dadecker.inubit.mcp.application.PackageOnlyTest 0
de.dadecker.inubit.mcp.application.PartnerAuditTest 0
de.dadecker.inubit.mcp.application.PartnerBoundsTest 0
de.dadecker.inubit.mcp.application.PartnerComparisonTest 0
de.dadecker.inubit.mcp.application.PartnerServiceAuditTest 0
de.dadecker.inubit.mcp.application.PartnerServiceBoundsTest 0
de.dadecker.inubit.mcp.application.PartnerServiceCompareTest 0
de.dadecker.inubit.mcp.application.RepositoryChangeSetTest 1973
de.dadecker.inubit.mcp.application.RepositoryRestoreTest 1398
de.dadecker.inubit.mcp.application.RestoreServiceTest 1538
de.dadecker.inubit.mcp.application.V90AdmissionTest 0
de.dadecker.inubit.mcp.application.VersionGateActionTest 0
de.dadecker.inubit.mcp.application.VersionGateTest 0
de.dadecker.inubit.mcp.application.VersionLineRegressionTest 0
de.dadecker.inubit.mcp.application.WorkspaceExportTest 216
de.dadecker.inubit.mcp.application.knowledge.KnowledgeAnnouncementTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeAuditTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeBoundsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeDirectoryTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeHistoryTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeLimitsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeLockTest 0
de.dadecker.inubit.mcp.application.knowledge.NoteMetadataTest 0
de.dadecker.inubit.mcp.application.knowledge.NoteRefsTest 0
de.dadecker.inubit.mcp.application.knowledge.SecretFinderTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseSchedulerTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceResetTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeConfigServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeLogLevelLocksTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeTextMaskingTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeToolsVersionSelectionTest 0
de.dadecker.inubit.mcp.architecture.AwsSdkDependencyTest 0
de.dadecker.inubit.mcp.architecture.InterfaceCoverageCheckTest 0
de.dadecker.inubit.mcp.architecture.JnaDependencyTest 0
de.dadecker.inubit.mcp.architecture.PackageBoundaryTest 0
de.dadecker.inubit.mcp.architecture.PartnerNoWriteTest 0
de.dadecker.inubit.mcp.architecture.RestEndpointRegistryTest 0
de.dadecker.inubit.mcp.architecture.TemplateGrammarTest 0
de.dadecker.inubit.mcp.architecture.UserHomeReadGuardTest 0
de.dadecker.inubit.mcp.config.CliClientsConfigTest 0
de.dadecker.inubit.mcp.config.CliCompatibilityTest 0
de.dadecker.inubit.mcp.config.CliPathsTest 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Archives 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$CredentialsSections 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Deploy 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Development 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Knowledge 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Location 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Parsing 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$PinPerServer 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Unsupported 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$UpdateCheck 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$VersionLineValues 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Workspace 0
de.dadecker.inubit.mcp.config.ConfigLocationTest 0
de.dadecker.inubit.mcp.config.ConfigSummaryTest 0
de.dadecker.inubit.mcp.config.ConfigSummaryTest$ClientChoice 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$ClientRange 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$Entries 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$Lines 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$OnWindows 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$PinnedNodes 0
de.dadecker.inubit.mcp.config.ConfigValidatorKnowledgeTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Archives 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Chain 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$DeployConfirmationTtl 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Development 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Errors 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$NodeToolOptIn 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$OnWindows 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$OtherProfileFiles 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$PinPerServer 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$QueueEntryRead 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$RepositorySwitch 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$SecretSources 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$ServerLogRead 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Warnings 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Workspace 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$WorkspaceOnDisk 0
de.dadecker.inubit.mcp.config.SecretLabelsTest 0
de.dadecker.inubit.mcp.config.SecretSourceConfigTest 0
de.dadecker.inubit.mcp.config.UpdateCheckSettingTest 0
de.dadecker.inubit.mcp.config.WindowsArgumentsTest 0
de.dadecker.inubit.mcp.domain.model.NodeResultTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateClientsTest 0
de.dadecker.inubit.mcp.domain.model.PageTest 0
de.dadecker.inubit.mcp.domain.model.QueueEntriesTest 0
de.dadecker.inubit.mcp.domain.model.RepositoryClosureTest 0
de.dadecker.inubit.mcp.domain.model.SecretPlaceholderTest 0
de.dadecker.inubit.mcp.domain.model.SecretRulesTest 0
de.dadecker.inubit.mcp.domain.model.SecretTextMaskerLinesTest 0
de.dadecker.inubit.mcp.domain.model.SecretTextMaskerTest 0
de.dadecker.inubit.mcp.domain.model.management.UnreadableTest 0
de.dadecker.inubit.mcp.domain.model.node.ClusterNodeTest 0
de.dadecker.inubit.mcp.domain.model.node.ClusterNodesTest 0
de.dadecker.inubit.mcp.domain.model.node.IoLogEntryTest 0
de.dadecker.inubit.mcp.domain.model.node.IoLogListingTest 0
de.dadecker.inubit.mcp.domain.model.node.IoMessageRefTest 0
de.dadecker.inubit.mcp.domain.model.node.LeaseTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigValuesTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeStatusTest 0
de.dadecker.inubit.mcp.domain.model.partner.CommunicationCloudTest 0
de.dadecker.inubit.mcp.domain.model.partner.DiagramRefTest 0
de.dadecker.inubit.mcp.domain.model.partner.PartnerQueryTest 0
de.dadecker.inubit.mcp.mcp.tools.GetNodeConfigToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetServerSettingsOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.GetServerSettingsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ImportArtifactsToolTest 772
de.dadecker.inubit.mcp.security.ErrorExcerptSecretLeakTest 0
de.dadecker.inubit.mcp.security.IdentifierListsTest 0
de.dadecker.inubit.mcp.security.ImportSecretLeakTest 761
```

</details>

<details><summary>Local macOS <code>unit-32928.txt</code>: 687 classes, 33375 git starts</summary>

```
de.dadecker.inubit.mcp.DevelopmentWiringTest 0
de.dadecker.inubit.mcp.DownloadServerLogWiringTest 0
de.dadecker.inubit.mcp.ExportArchivesWiringTest 0
de.dadecker.inubit.mcp.ExportArtifactsWiringTest 0
de.dadecker.inubit.mcp.ExportShutdownProcessTest 0
de.dadecker.inubit.mcp.GetNodeConfigWiringTest 0
de.dadecker.inubit.mcp.KnowledgeProfilesTest 0
de.dadecker.inubit.mcp.KnowledgeToolsWiringTest 0
de.dadecker.inubit.mcp.LeaseShutdownWiringTest 0
de.dadecker.inubit.mcp.ListClusterNodesWiringTest 0
de.dadecker.inubit.mcp.LogLevelWiringTest 0
de.dadecker.inubit.mcp.MainProcessTest 0
de.dadecker.inubit.mcp.MainTest 0
de.dadecker.inubit.mcp.MessageTerminologyTest 0
de.dadecker.inubit.mcp.PrivateObjectCheckTest 0
de.dadecker.inubit.mcp.ReadIoLogWiringTest 0
de.dadecker.inubit.mcp.ReadQueueEntryWiringTest 0
de.dadecker.inubit.mcp.RotationInsideAFanOutTest 0
de.dadecker.inubit.mcp.StartCliClientWiringTest 0
de.dadecker.inubit.mcp.ToolAnnouncementTest 0
de.dadecker.inubit.mcp.WiringAuditTest 77
de.dadecker.inubit.mcp.WiringE2eTest 0
de.dadecker.inubit.mcp.WiringHomeLocationsTest 0
de.dadecker.inubit.mcp.adapter.AdapterGatewayFactoryTest 0
de.dadecker.inubit.mcp.adapter.CredentialGuardTest 0
de.dadecker.inubit.mcp.adapter.ModelDetailsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.NodeSecretsCredentialStoreTest 0
de.dadecker.inubit.mcp.adapter.NodeSecretsTest 0
de.dadecker.inubit.mcp.adapter.OperateV81ContractTest 0
de.dadecker.inubit.mcp.adapter.PortSetRegistryTest 0
de.dadecker.inubit.mcp.adapter.ProfileSecretsTest 0
de.dadecker.inubit.mcp.adapter.RefusingPortsTest 0
de.dadecker.inubit.mcp.adapter.SettingsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.StaleReportingPortsTest 0
de.dadecker.inubit.mcp.adapter.TagAdminV81ContractTest 0
de.dadecker.inubit.mcp.adapter.UsersV90ContractTest 0
de.dadecker.inubit.mcp.adapter.V81InventoryAdapterTest 0
de.dadecker.inubit.mcp.adapter.V81ServerOperationAdapterTest 0
de.dadecker.inubit.mcp.adapter.V81TagAdministrationAdapterTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodecTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCorpusTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReaderTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveReferencesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveRoundTripTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.DerivedFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.EmbeddedDocumentsTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.ImportAssemblerTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.LayoutDiffTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.MetaStoreTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerChannelDecisionTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerFixturesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerManagementReaderTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.PartnerSecretRulesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RawZipTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RedactionGateTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryArchiveTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryMetadataTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.RepositoryReferencesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretFingerprinterTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretRedactorTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.SecretValuesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81ImportArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81ReleaseArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.V81WorkflowArchivesTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.WorkflowComparisonTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.WorkspaceWriterTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.XmlEqualityTest 0
de.dadecker.inubit.mcp.adapter.archive.v81.XmlNormalizerTest 0
de.dadecker.inubit.mcp.adapter.aws.SsmParameterStoreTest 0
de.dadecker.inubit.mcp.adapter.cli.CliClientProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.CliClientSelectorTest 0
de.dadecker.inubit.mcp.adapter.cli.CliCommandTest 0
de.dadecker.inubit.mcp.adapter.cli.CliConcurrencyLimiterTest 0
de.dadecker.inubit.mcp.adapter.cli.CliDatesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliDeployExportsTest 0
de.dadecker.inubit.mcp.adapter.cli.CliExportRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliImportRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRepositoryImportTest 0
de.dadecker.inubit.mcp.adapter.cli.CliResourcesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerLaunchGuardTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerMessagesTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerSelectTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerSessionTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerWindowsSelectTest 0
de.dadecker.inubit.mcp.adapter.cli.CliRunnerWriteLockTest 0
de.dadecker.inubit.mcp.adapter.cli.CliSessionCommandTest 0
de.dadecker.inubit.mcp.adapter.cli.CliSessionParserTest 0
de.dadecker.inubit.mcp.adapter.cli.CliTagRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliTraceRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.CliVersionProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.DeployFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.ExportContentV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.ExportContentV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.FakeProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.ImportFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.ImportProtocolParserTest 0
de.dadecker.inubit.mcp.adapter.cli.OutputDecoderTest 0
de.dadecker.inubit.mcp.adapter.cli.PosixSecretInspectionTest 0
de.dadecker.inubit.mcp.adapter.cli.ProcessRunTest 0
de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.StartCliEnvironmentTest 0
de.dadecker.inubit.mcp.adapter.cli.StartCliPinProbeTest 0
de.dadecker.inubit.mcp.adapter.cli.SystemProcessLauncherTest 0
de.dadecker.inubit.mcp.adapter.cli.TlsPeerTest 0
de.dadecker.inubit.mcp.adapter.cli.V61FixturesShapeTest 0
de.dadecker.inubit.mcp.adapter.cli.V61RecordedFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.V74FixturesShapeTest 0
de.dadecker.inubit.mcp.adapter.cli.V74RecordedFixturesTest 0
de.dadecker.inubit.mcp.adapter.cli.V81ArtifactAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.V90CliContractTest 0
de.dadecker.inubit.mcp.adapter.cli.WindowsCommandLineTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ActiveTagParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliLibraryRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliOperationRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliSettingsRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliTagAdminRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.CliUserRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.DbToleranceParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.FingerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.LibraryListParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.MaintenanceStateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.MidnightTaskAnswerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.PrivilegedWorkflowsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ProcessDeleteAnswerParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ServerDateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.SettingsCliV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.ThreadsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.TraceStateParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UnknownOutputTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UserGroupsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.UsersCliV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.admin.WhoParserTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperPackagingTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperProcessTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.FakeVendorClassesTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperFailuresTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperFramesTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperInstallationTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperRequestTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperTrustStoreTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.HelperVariantTest 0
de.dadecker.inubit.mcp.adapter.cli.helper.NodeConfigAllowlistTest 0
de.dadecker.inubit.mcp.adapter.cli.log.CliServerLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.log.CliWebServiceLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.log.ServerLogVersionSelectionTest 0
de.dadecker.inubit.mcp.adapter.cli.log.WebServiceLogClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliClusterNodeAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliIoLogAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliLogLevelAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.CliNodeConfigAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeFramesClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeHelperRunnerTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeToolsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.node.NodeToolsV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.CliQueueEntryAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryHelperClassifierTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryV81ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryV90ContractTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.QueueEntryVersionSelectionTest 0
de.dadecker.inubit.mcp.adapter.cli.queue.WfspParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ConnectionTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ConnectionWindowsTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61HealthAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61HealthParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61LaunchGuardTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61ProcessQueryAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61PsParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61QueryRulesTest 0
de.dadecker.inubit.mcp.adapter.cli.v61.V61SessionParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74HealthContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74HelpContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74PortSetTest 0
de.dadecker.inubit.mcp.adapter.cli.v74.V74ProcessQueryContractTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.ModuleIndexParserTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81ImportAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81ProcessControlAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.V81TagAdapterTest 0
de.dadecker.inubit.mcp.adapter.cli.v81.VersionHistoryParserTest 0
de.dadecker.inubit.mcp.adapter.git.GitCliTest 248
de.dadecker.inubit.mcp.adapter.github.GitHubReleaseSourceTest 0
de.dadecker.inubit.mcp.adapter.os.CredentialStoresTest 0
de.dadecker.inubit.mcp.adapter.os.KeychainStoreTest 0
de.dadecker.inubit.mcp.adapter.os.NoJobTest 0
de.dadecker.inubit.mcp.adapter.os.OsPrivateFileSystemTest 0
de.dadecker.inubit.mcp.adapter.os.PosixSystemTest 0
de.dadecker.inubit.mcp.adapter.os.SecretServiceStoreTest 0
de.dadecker.inubit.mcp.adapter.os.StoreGateTest 0
de.dadecker.inubit.mcp.adapter.os.ToolRunTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsCredentialStoreTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsJobTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsNetworkPathsTest 0
de.dadecker.inubit.mcp.adapter.os.WindowsSystemTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientAcceptTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientJsonErrorTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientTest 0
de.dadecker.inubit.mcp.adapter.rest.InubitHttpClientWriteLockTest 0
de.dadecker.inubit.mcp.adapter.rest.PinningTrustManagerTest 0
de.dadecker.inubit.mcp.adapter.rest.RestEndpointTest 0
de.dadecker.inubit.mcp.adapter.rest.SslContextsTest 0
de.dadecker.inubit.mcp.adapter.rest.TlsHandshakeCheckTest 0
de.dadecker.inubit.mcp.adapter.rest.V90RestContractTest 0
de.dadecker.inubit.mcp.adapter.rest.XmlSupportTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ConfigurationJsonParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.DiagramExportParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ExternalSystemsFixtureTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.JsonLeafMaskerTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.LicenseXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.LogRequestBuilderTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ManagementFixturesTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelDetailParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelDetailsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModelListParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ModuleDetailXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ProcessUserColumnV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.ProcessUserColumnV90ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueEntryRowParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueEntryRowsContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.QueueLogRowParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.SettingsV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.SystemInfoXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.UserListXmlParserTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.UsersV81ContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81LogAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81MaintenanceProbeTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81ModelDetailAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81MonitoringAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81PartnerManagementAdapterContractTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81ProcessQueryAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81SettingsAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81UserAdapterTest 0
de.dadecker.inubit.mcp.adapter.rest.v81.V81VersionDetectorTest 0
de.dadecker.inubit.mcp.adapter.soap.SoapE2eClientTest 0
de.dadecker.inubit.mcp.adapter.soap.SoapE2eClientWriteLockTest 0
de.dadecker.inubit.mcp.adapter.xslt.GuardedOutputTest 0
de.dadecker.inubit.mcp.adapter.xslt.IntegratedFunctionNamespaceTest 0
de.dadecker.inubit.mcp.adapter.xslt.InubitStandInsTest 0
de.dadecker.inubit.mcp.adapter.xslt.SaxonDependencyTest 0
de.dadecker.inubit.mcp.adapter.xslt.XmlValidationTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltCorpusTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltCoverageTest 0
de.dadecker.inubit.mcp.adapter.xslt.XsltRunnerTest 0
de.dadecker.inubit.mcp.application.ActionCatalogTest 0
de.dadecker.inubit.mcp.application.ArchiveExportAuditTest 0
de.dadecker.inubit.mcp.application.ArchiveExportConcurrencyTest 0
de.dadecker.inubit.mcp.application.ArchiveExportServiceTest 0
de.dadecker.inubit.mcp.application.ArchiveFolderWriterTest 0
de.dadecker.inubit.mcp.application.ArtifactCheckServiceTest 0
de.dadecker.inubit.mcp.application.BackupStoreAdministrationTest 0
de.dadecker.inubit.mcp.application.BackupStoreTest 0
de.dadecker.inubit.mcp.application.CapabilityExtensionTest 0
de.dadecker.inubit.mcp.application.ChangeAuditTest 0
de.dadecker.inubit.mcp.application.ChangeChallengesTest 0
de.dadecker.inubit.mcp.application.ChangeGuardTest 0
de.dadecker.inubit.mcp.application.ChangeLocksTest 0
de.dadecker.inubit.mcp.application.ChangeSetBuilderTest 254
de.dadecker.inubit.mcp.application.ChangeToolsProductionRefusalTest 0
de.dadecker.inubit.mcp.application.CheckinCommentReasonTest 0
de.dadecker.inubit.mcp.application.ConfirmationRegistryTest 0
de.dadecker.inubit.mcp.application.ConflictDetectorTest 998
de.dadecker.inubit.mcp.application.DeployExecuteTest 72
de.dadecker.inubit.mcp.application.DeployFailureTest 6
de.dadecker.inubit.mcp.application.DeployGuardTest 0
de.dadecker.inubit.mcp.application.DeployHarnessTest 0
de.dadecker.inubit.mcp.application.DeployLockTest 0
de.dadecker.inubit.mcp.application.DeployProtocolMissingTest 24
de.dadecker.inubit.mcp.application.DeployRobustnessTest 33
de.dadecker.inubit.mcp.application.DeployServiceTest 0
de.dadecker.inubit.mcp.application.DeployServiceVersionTest 18
de.dadecker.inubit.mcp.application.DeployTransformerRewriteTest 15
de.dadecker.inubit.mcp.application.DeploymentLedgerTest 0
de.dadecker.inubit.mcp.application.DevelopmentAuditTest 1544
de.dadecker.inubit.mcp.application.DevelopmentGuardTest 0
de.dadecker.inubit.mcp.application.DiagnosisServiceTest 0
de.dadecker.inubit.mcp.application.E2eTestServiceTest 0
de.dadecker.inubit.mcp.application.EntryTextTest 0
de.dadecker.inubit.mcp.application.ExcerptPermitTest 0
de.dadecker.inubit.mcp.application.FakeServerTest 7
de.dadecker.inubit.mcp.application.FanOutTest 0
de.dadecker.inubit.mcp.application.HealthServiceClientKeyTest 0
de.dadecker.inubit.mcp.application.HealthServiceTest 0
de.dadecker.inubit.mcp.application.ImportConfirmationTest 1282
de.dadecker.inubit.mcp.application.ImportInubitNormalizationTest 329
de.dadecker.inubit.mcp.application.ImportPlainSecretPathTest 68
de.dadecker.inubit.mcp.application.ImportProtocolMissingTest 1193
de.dadecker.inubit.mcp.application.ImportRecoveryTest 2212
de.dadecker.inubit.mcp.application.ImportRollbackTest 1446
de.dadecker.inubit.mcp.application.ImportServiceRefusalTest 845
de.dadecker.inubit.mcp.application.ImportServiceTest 1008
de.dadecker.inubit.mcp.application.ImportServiceVersionTest 643
de.dadecker.inubit.mcp.application.ImportTagTest 687
de.dadecker.inubit.mcp.application.ImportTransformerRewriteTest 68
de.dadecker.inubit.mcp.application.InventoryBoundsTest 0
de.dadecker.inubit.mcp.application.InventoryCachePeekTest 0
de.dadecker.inubit.mcp.application.InventoryCacheTest 0
de.dadecker.inubit.mcp.application.InventoryOwnerTest 0
de.dadecker.inubit.mcp.application.InventoryServiceManagementTest 0
de.dadecker.inubit.mcp.application.InventoryServiceTest 0
de.dadecker.inubit.mcp.application.LogFileWriterTest 0
de.dadecker.inubit.mcp.application.LogTextTest 0
de.dadecker.inubit.mcp.application.LogWindowReaderTest 0
de.dadecker.inubit.mcp.application.ManagementMatcherTest 0
de.dadecker.inubit.mcp.application.ManagementServiceTest 0
de.dadecker.inubit.mcp.application.MiniJsonTest 0
de.dadecker.inubit.mcp.application.MissingProtocolTest 0
de.dadecker.inubit.mcp.application.ModelDetailServiceManagementTest 0
de.dadecker.inubit.mcp.application.ModelDetailServiceTest 0
de.dadecker.inubit.mcp.application.ModuleUsageTest 0
de.dadecker.inubit.mcp.application.NodeDeployerWriteLockTest 111
de.dadecker.inubit.mcp.application.NodeOverviewClientKeyTest 0
de.dadecker.inubit.mcp.application.NodeOverviewTest 0
de.dadecker.inubit.mcp.application.NodeVersionsTest 0
de.dadecker.inubit.mcp.application.OwnStaleMarkTest 321
de.dadecker.inubit.mcp.application.OwnerOnlyFileLockTest 0
de.dadecker.inubit.mcp.application.OwnerOnlyFoldersTest 0
de.dadecker.inubit.mcp.application.PackageOnlyTest 0
de.dadecker.inubit.mcp.application.PackageWriterTest 0
de.dadecker.inubit.mcp.application.PartnerAuditTest 0
de.dadecker.inubit.mcp.application.PartnerBoundsTest 0
de.dadecker.inubit.mcp.application.PartnerComparisonTest 0
de.dadecker.inubit.mcp.application.PartnerServiceAuditTest 0
de.dadecker.inubit.mcp.application.PartnerServiceBoundsTest 0
de.dadecker.inubit.mcp.application.PartnerServiceCompareTest 0
de.dadecker.inubit.mcp.application.PartnerServiceListTest 0
de.dadecker.inubit.mcp.application.PartnerServiceReadTest 0
de.dadecker.inubit.mcp.application.PartnerServiceSearchTest 0
de.dadecker.inubit.mcp.application.ProcessControlServiceTest 0
de.dadecker.inubit.mcp.application.QueueEntryLoggingTest 0
de.dadecker.inubit.mcp.application.QueueEntryServiceTest 0
de.dadecker.inubit.mcp.application.QueueEntryServiceVersionTest 0
de.dadecker.inubit.mcp.application.RawOutputReportTest 0
de.dadecker.inubit.mcp.application.ReleaseDiscoveryTest 0
de.dadecker.inubit.mcp.application.ReleasePlannerTest 0
de.dadecker.inubit.mcp.application.RepositoryChangeSetTest 1973
de.dadecker.inubit.mcp.application.RepositoryImportFailureTest 2864
de.dadecker.inubit.mcp.application.RepositoryImportTest 7635
de.dadecker.inubit.mcp.application.RepositoryRestoreTest 1398
de.dadecker.inubit.mcp.application.RepositoryStepTest 639
de.dadecker.inubit.mcp.application.RestoreDeploymentTest 102
de.dadecker.inubit.mcp.application.RestoreServiceTest 1538
de.dadecker.inubit.mcp.application.ResultLimiterTest 0
de.dadecker.inubit.mcp.application.ServerLogAuditTest 0
de.dadecker.inubit.mcp.application.ServerLogLoggingTest 0
de.dadecker.inubit.mcp.application.ServerLogServiceTest 0
de.dadecker.inubit.mcp.application.ServerOperationDeleteErrorsTest 0
de.dadecker.inubit.mcp.application.ServerOperationServiceTest 0
de.dadecker.inubit.mcp.application.ServerSettingsServiceTest 0
de.dadecker.inubit.mcp.application.SetActiveTest 357
de.dadecker.inubit.mcp.application.SimilarNamesTest 0
de.dadecker.inubit.mcp.application.StageValueHeuristicsTest 0
de.dadecker.inubit.mcp.application.StructureCorpusTest 0
de.dadecker.inubit.mcp.application.TagAdministrationServiceTest 0
de.dadecker.inubit.mcp.application.TagServiceTest 0
de.dadecker.inubit.mcp.application.TargetFolderRulesTest 0
de.dadecker.inubit.mcp.application.TargetResolverTest 0
de.dadecker.inubit.mcp.application.UpdateCheckTest 0
de.dadecker.inubit.mcp.application.UserGroupOwnerTest 483
de.dadecker.inubit.mcp.application.UserReadServiceTest 0
de.dadecker.inubit.mcp.application.V61RefusalTest 0
de.dadecker.inubit.mcp.application.V74RefusalTest 0
de.dadecker.inubit.mcp.application.V90AdmissionTest 0
de.dadecker.inubit.mcp.application.VersionGateActionTest 0
de.dadecker.inubit.mcp.application.VersionGateTest 0
de.dadecker.inubit.mcp.application.VersionLineRegressionTest 0
de.dadecker.inubit.mcp.application.WorkspaceExportTest 216
de.dadecker.inubit.mcp.application.WorkspaceLocalChangesTest 48
de.dadecker.inubit.mcp.application.WorkspaceLockTest 0
de.dadecker.inubit.mcp.application.WorkspaceServiceRepositoryExportTest 107
de.dadecker.inubit.mcp.application.WriteChallengeRegistryTest 0
de.dadecker.inubit.mcp.application.WriteGuardTest 0
de.dadecker.inubit.mcp.application.WriteLockTest 0
de.dadecker.inubit.mcp.application.WriteRaceToolsTest 242
de.dadecker.inubit.mcp.application.knowledge.KnowledgeAnnouncementTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeAuditTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeBoundsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeDirectoryTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeHistoryTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeLimitsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeLockTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceCredentialsTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceReadTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceRecordTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeServiceSearchTest 0
de.dadecker.inubit.mcp.application.knowledge.NoteMetadataTest 0
de.dadecker.inubit.mcp.application.knowledge.NoteRefsTest 0
de.dadecker.inubit.mcp.application.knowledge.SecretFinderTest 0
de.dadecker.inubit.mcp.application.knowledge.SimilarNamesAccessTest 0
de.dadecker.inubit.mcp.application.knowledge.VersionTokenTest 0
de.dadecker.inubit.mcp.application.nodetools.ClusterNodeServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.IoLogServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseSchedulerTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseStoreTest 0
de.dadecker.inubit.mcp.application.nodetools.LeaseTwoInstanceTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelAuditTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceCleanupTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceResetTest 0
de.dadecker.inubit.mcp.application.nodetools.LogLevelServiceSetTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeConfigServiceTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeLogLevelLocksTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeTextMaskingTest 0
de.dadecker.inubit.mcp.application.nodetools.NodeToolsVersionSelectionTest 0
de.dadecker.inubit.mcp.application.nodetools.ProcessLivenessTest 0
de.dadecker.inubit.mcp.architecture.AwsSdkDependencyTest 0
de.dadecker.inubit.mcp.architecture.InterfaceCoverageCheckTest 0
de.dadecker.inubit.mcp.architecture.JnaDependencyTest 0
de.dadecker.inubit.mcp.architecture.PackageBoundaryTest 0
de.dadecker.inubit.mcp.architecture.PartnerNoWriteTest 0
de.dadecker.inubit.mcp.architecture.RestEndpointRegistryTest 0
de.dadecker.inubit.mcp.architecture.TemplateGrammarTest 0
de.dadecker.inubit.mcp.architecture.UserHomeReadGuardTest 0
de.dadecker.inubit.mcp.config.CliClientsConfigTest 0
de.dadecker.inubit.mcp.config.CliCompatibilityTest 0
de.dadecker.inubit.mcp.config.CliPathsTest 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Archives 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$CredentialsSections 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Deploy 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Development 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Knowledge 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Location 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Parsing 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$PinPerServer 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Unsupported 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$UpdateCheck 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$VersionLineValues 0
de.dadecker.inubit.mcp.config.ConfigLoaderTest$Workspace 0
de.dadecker.inubit.mcp.config.ConfigLocationTest 0
de.dadecker.inubit.mcp.config.ConfigSummaryTest 0
de.dadecker.inubit.mcp.config.ConfigSummaryTest$ClientChoice 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$ClientRange 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$Entries 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$Lines 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$OnWindows 0
de.dadecker.inubit.mcp.config.ConfigValidatorCliClientsTest$PinnedNodes 0
de.dadecker.inubit.mcp.config.ConfigValidatorKnowledgeTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Archives 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Chain 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$DeployConfirmationTtl 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Development 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Errors 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$NodeToolOptIn 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$OnWindows 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$OtherProfileFiles 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$PinPerServer 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$QueueEntryRead 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$RepositorySwitch 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$SecretSources 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$ServerLogRead 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Warnings 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$Workspace 0
de.dadecker.inubit.mcp.config.ConfigValidatorTest$WorkspaceOnDisk 0
de.dadecker.inubit.mcp.config.CredentialRulesTest 0
de.dadecker.inubit.mcp.config.CredentialStoreTest 0
de.dadecker.inubit.mcp.config.EffectiveNodeConfigCliForTest 0
de.dadecker.inubit.mcp.config.EffectiveNodeConfigTest 0
de.dadecker.inubit.mcp.config.EntryCheckTest 0
de.dadecker.inubit.mcp.config.FetchedTest 0
de.dadecker.inubit.mcp.config.Format001DetectorTest 0
de.dadecker.inubit.mcp.config.JdkReleaseTest 0
de.dadecker.inubit.mcp.config.KnowledgeStatusTest 0
de.dadecker.inubit.mcp.config.LeftoverVariablesTest 0
de.dadecker.inubit.mcp.config.MigrationGuideExampleTest 0
de.dadecker.inubit.mcp.config.NodeToolsDocsTest 0
de.dadecker.inubit.mcp.config.ParameterNamesTest 0
de.dadecker.inubit.mcp.config.ProfileSectionTest 0
de.dadecker.inubit.mcp.config.ProfileSectionTest$Loading 0
de.dadecker.inubit.mcp.config.ProfileSectionTest$Validation 0
de.dadecker.inubit.mcp.config.QueueEntryDocsTest 0
de.dadecker.inubit.mcp.config.SecretLabelsTest 0
de.dadecker.inubit.mcp.config.SecretPlanTest 0
de.dadecker.inubit.mcp.config.SecretSourceConfigTest 0
de.dadecker.inubit.mcp.config.ServerLogDocsTest 0
de.dadecker.inubit.mcp.config.UpdateCheckSettingTest 0
de.dadecker.inubit.mcp.config.WindowsArgumentsTest 0
de.dadecker.inubit.mcp.domain.model.ArchiveFileNamesTest 0
de.dadecker.inubit.mcp.domain.model.ArtifactRefTest 0
de.dadecker.inubit.mcp.domain.model.CapabilityMatrixTest 0
de.dadecker.inubit.mcp.domain.model.ChangeRecordsTest 0
de.dadecker.inubit.mcp.domain.model.ChangeSetTest 0
de.dadecker.inubit.mcp.domain.model.CheckFindingTest 0
de.dadecker.inubit.mcp.domain.model.CliHealthSnapshotTest 0
de.dadecker.inubit.mcp.domain.model.ClientKeyTest 0
de.dadecker.inubit.mcp.domain.model.ClientVersionTest 0
de.dadecker.inubit.mcp.domain.model.DurationsTest 0
de.dadecker.inubit.mcp.domain.model.EntryContentClassifierTest 0
de.dadecker.inubit.mcp.domain.model.ExcerptLineTest 0
de.dadecker.inubit.mcp.domain.model.HealthReportTest 0
de.dadecker.inubit.mcp.domain.model.HistoryEntryTest 0
de.dadecker.inubit.mcp.domain.model.ImportOutcomeTest 0
de.dadecker.inubit.mcp.domain.model.ImportScopeTest 0
de.dadecker.inubit.mcp.domain.model.InterfaceCoverageResourceTest 0
de.dadecker.inubit.mcp.domain.model.InterfaceCoverageTest 0
de.dadecker.inubit.mcp.domain.model.InubitVersionTest 0
de.dadecker.inubit.mcp.domain.model.KeyMaterialTest 0
de.dadecker.inubit.mcp.domain.model.LogExcerptTest 0
de.dadecker.inubit.mcp.domain.model.LogWindowTest 0
de.dadecker.inubit.mcp.domain.model.MajorMinorTest 0
de.dadecker.inubit.mcp.domain.model.MaskedTest 0
de.dadecker.inubit.mcp.domain.model.NameCodecTest 0
de.dadecker.inubit.mcp.domain.model.NodeIdTest 0
de.dadecker.inubit.mcp.domain.model.NodeResultTest 0
de.dadecker.inubit.mcp.domain.model.NodeSummaryStartCliTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateClientsTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateStaleMarkTest 0
de.dadecker.inubit.mcp.domain.model.NodeVersionStateTest 0
de.dadecker.inubit.mcp.domain.model.NoteNameTest 0
de.dadecker.inubit.mcp.domain.model.PageTest 0
de.dadecker.inubit.mcp.domain.model.ProcessQueryTest 0
de.dadecker.inubit.mcp.domain.model.QueueEntriesTest 0
de.dadecker.inubit.mcp.domain.model.QueueEntryRowTest 0
de.dadecker.inubit.mcp.domain.model.RepositoryClosureTest 0
de.dadecker.inubit.mcp.domain.model.RepositoryPathsTest 0
de.dadecker.inubit.mcp.domain.model.SecretPlaceholderTest 0
de.dadecker.inubit.mcp.domain.model.SecretRulesTest 0
de.dadecker.inubit.mcp.domain.model.SecretTextMaskerLinesTest 0
de.dadecker.inubit.mcp.domain.model.SecretTextMaskerTest 0
de.dadecker.inubit.mcp.domain.model.SemVerTest 0
de.dadecker.inubit.mcp.domain.model.ServerLogKindTest 0
de.dadecker.inubit.mcp.domain.model.ServerSettingsTest 0
de.dadecker.inubit.mcp.domain.model.ServerUpdateTest 0
de.dadecker.inubit.mcp.domain.model.StageChainTest 0
de.dadecker.inubit.mcp.domain.model.SystemVariablesTest 0
de.dadecker.inubit.mcp.domain.model.TargetTest 0
de.dadecker.inubit.mcp.domain.model.TerminologyTest 0
de.dadecker.inubit.mcp.domain.model.ToolErrorExceptionTest 0
de.dadecker.inubit.mcp.domain.model.ToolErrorTest 0
de.dadecker.inubit.mcp.domain.model.TruncationTest 0
de.dadecker.inubit.mcp.domain.model.UnavailablePartTest 0
de.dadecker.inubit.mcp.domain.model.UserRecordsTest 0
de.dadecker.inubit.mcp.domain.model.VersionSettingTest 0
de.dadecker.inubit.mcp.domain.model.WorkspacePathTest 0
de.dadecker.inubit.mcp.domain.model.WritePermitTest 0
de.dadecker.inubit.mcp.domain.model.WriteRefusedExceptionTest 0
de.dadecker.inubit.mcp.domain.model.XsltRunTest 0
de.dadecker.inubit.mcp.domain.model.management.DifferenceTest 0
de.dadecker.inubit.mcp.domain.model.management.ElementEntryTest 0
de.dadecker.inubit.mcp.domain.model.management.ExternalSystemTest 0
de.dadecker.inubit.mcp.domain.model.management.ExternalSystemsTest 0
de.dadecker.inubit.mcp.domain.model.management.LinkedModuleTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagementIndexTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagementSectionTest 0
de.dadecker.inubit.mcp.domain.model.management.ManagingElementTest 0
de.dadecker.inubit.mcp.domain.model.management.ReasonTest 0
de.dadecker.inubit.mcp.domain.model.management.SystemDiagramManagementTest 0
de.dadecker.inubit.mcp.domain.model.management.UnreadableTest 0
de.dadecker.inubit.mcp.domain.model.node.ClusterNodeTest 0
de.dadecker.inubit.mcp.domain.model.node.ClusterNodesTest 0
de.dadecker.inubit.mcp.domain.model.node.IoLogEntryTest 0
de.dadecker.inubit.mcp.domain.model.node.IoLogListingTest 0
de.dadecker.inubit.mcp.domain.model.node.IoMessageRefTest 0
de.dadecker.inubit.mcp.domain.model.node.LeaseSummaryTest 0
de.dadecker.inubit.mcp.domain.model.node.LeaseTest 0
de.dadecker.inubit.mcp.domain.model.node.LoggerNameTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigNameTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigValueTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeConfigValuesTest 0
de.dadecker.inubit.mcp.domain.model.node.NodeStatusTest 0
de.dadecker.inubit.mcp.domain.model.partner.CommunicationCloudTest 0
de.dadecker.inubit.mcp.domain.model.partner.DiagramRefTest 0
de.dadecker.inubit.mcp.domain.model.partner.PartnerQueryTest 0
de.dadecker.inubit.mcp.domain.model.partner.SecretFingerprintTest 0
de.dadecker.inubit.mcp.domain.model.partner.SettingValueTest 0
de.dadecker.inubit.mcp.domain.port.ConfiguredSecretsTest 0
de.dadecker.inubit.mcp.domain.port.IoLogReadTest 0
de.dadecker.inubit.mcp.domain.port.PortsTest 0
de.dadecker.inubit.mcp.domain.port.ProcessQueryPortTest 0
de.dadecker.inubit.mcp.infra.AuditLogTest 0
de.dadecker.inubit.mcp.infra.BuildInfoTest 0
de.dadecker.inubit.mcp.infra.FileUpdateCacheTest 0
de.dadecker.inubit.mcp.infra.ResultJsonTest 0
de.dadecker.inubit.mcp.infra.ScrubbingJsonEncoderTest 0
de.dadecker.inubit.mcp.infra.SecretScrubberTest 0
de.dadecker.inubit.mcp.infra.StderrStatusListenerTest 0
de.dadecker.inubit.mcp.infra.StdoutGuardTest 0
de.dadecker.inubit.mcp.isolation.TwoProfilesTest 3
de.dadecker.inubit.mcp.live.CredentialStoreLiveOptInTest 0
de.dadecker.inubit.mcp.live.LiveTargetTest 0
de.dadecker.inubit.mcp.live.ManageTagsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.NodeToolsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerDebugSessionLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerReadsLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.OperateServerWritesLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.QueueEntryLiveTestSupportTest 0
de.dadecker.inubit.mcp.live.ServerLogLiveTestSupportTest 0
de.dadecker.inubit.mcp.mcp.InboundLineFilterTest 0
de.dadecker.inubit.mcp.mcp.InterfaceCoverageDocsTest 0
de.dadecker.inubit.mcp.mcp.McpServerSmokeTest 0
de.dadecker.inubit.mcp.mcp.ProcessControlToolsTest 0
de.dadecker.inubit.mcp.mcp.ResultMapperTest 0
de.dadecker.inubit.mcp.mcp.SchemaRendererTest 0
de.dadecker.inubit.mcp.mcp.SchemaResourcesTest 0
de.dadecker.inubit.mcp.mcp.SerializingTransportProviderTest 0
de.dadecker.inubit.mcp.mcp.ServerIdentityTest 0
de.dadecker.inubit.mcp.mcp.TerminologyRenderingTest 0
de.dadecker.inubit.mcp.mcp.ToolHintsTest 0
de.dadecker.inubit.mcp.mcp.UpdateNoticeServerTest 0
de.dadecker.inubit.mcp.mcp.UpdateNoticeTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveChangelogTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveSetupSecurityDocsTest 0
de.dadecker.inubit.mcp.mcp.tools.ArchiveToolReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.ArtifactToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.CheckArtifactsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.DeployReleaseToolTest 6
de.dadecker.inubit.mcp.mcp.tools.DeploymentReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.DevelopmentToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.DocsWindowsStatementsTest 0
de.dadecker.inubit.mcp.mcp.tools.DownloadServerLogToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArchivesContentTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArchivesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ExportArtifactsToolTest 32
de.dadecker.inubit.mcp.mcp.tools.FindPartnersToolTest 0
de.dadecker.inubit.mcp.mcp.tools.FindProcessesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetHealthOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.GetHealthToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetInventoryItemToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetNodeConfigToolTest 0
de.dadecker.inubit.mcp.mcp.tools.GetServerSettingsOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.GetServerSettingsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ImportArtifactsToolTest 772
de.dadecker.inubit.mcp.mcp.tools.KnowledgeToolsReferenceTest 0
de.dadecker.inubit.mcp.mcp.tools.ListClusterNodesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ListInventoryToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ListNodesToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ManageTagsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.NodePagesTest 0
de.dadecker.inubit.mcp.mcp.tools.OperateServerToolTest 0
de.dadecker.inubit.mcp.mcp.tools.QueryLogsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadIoLogToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadKnowledgeToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadModelDetailsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadQueueEntryToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadUsersOutputSchemaTest 0
de.dadecker.inubit.mcp.mcp.tools.ReadUsersToolTest 0
de.dadecker.inubit.mcp.mcp.tools.RecordKnowledgeToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ResetTemporaryLogLevelToolTest 0
de.dadecker.inubit.mcp.mcp.tools.RestoreBackupToolTest 131
de.dadecker.inubit.mcp.mcp.tools.RunE2eTestToolTest 0
de.dadecker.inubit.mcp.mcp.tools.SetActiveToolTest 36
de.dadecker.inubit.mcp.mcp.tools.SetTemporaryLogLevelToolTest 0
de.dadecker.inubit.mcp.mcp.tools.TagArtifactsToolTest 0
de.dadecker.inubit.mcp.mcp.tools.ToolArgumentsTest 0
de.dadecker.inubit.mcp.mcp.tools.V61UnverifiedReadsTest 0
de.dadecker.inubit.mcp.mcp.tools.WindowsReadOnlyToolsTest 0
de.dadecker.inubit.mcp.mcp.tools.WindowsWriteToolsTest 366
de.dadecker.inubit.mcp.release.CiWorkflowTest 0
de.dadecker.inubit.mcp.security.ArchiveExportSecretLeakTest 7
de.dadecker.inubit.mcp.security.DeploySecretLeakTest 113
de.dadecker.inubit.mcp.security.ErrorExcerptSecretLeakTest 0
de.dadecker.inubit.mcp.security.IdentifierListsTest 0
de.dadecker.inubit.mcp.security.ImportSecretLeakTest 761
de.dadecker.inubit.mcp.security.KnowledgeSecretLeakTest 0
de.dadecker.inubit.mcp.security.LiteralIndexTest 0
de.dadecker.inubit.mcp.security.ManagementSecretLeakTest 0
de.dadecker.inubit.mcp.security.ModelDetailsSecretLeakTest 0
de.dadecker.inubit.mcp.security.NoCustomerIdentifiersTest 1
de.dadecker.inubit.mcp.security.NoEnvironmentCredentialsTest 0
de.dadecker.inubit.mcp.security.NoSecretLeakTest 0
de.dadecker.inubit.mcp.security.OperationSecretLeakTest 0
de.dadecker.inubit.mcp.security.PartnerSecretLeakTest 0
de.dadecker.inubit.mcp.security.PythonRegexTest 0
de.dadecker.inubit.mcp.security.ReadUsersSecretLeakTest 0
de.dadecker.inubit.mcp.security.SecretLeakTest 20
de.dadecker.inubit.mcp.security.ServerSettingsSecretLeakTest 0
de.dadecker.inubit.mcp.testing.FakeCredentialStoreTest 0
de.dadecker.inubit.mcp.testing.FakeInubitClientTest 0
de.dadecker.inubit.mcp.testing.FakeParameterStoreTest 0
de.dadecker.inubit.mcp.testing.FakeStartCliTest 0
de.dadecker.inubit.mcp.testing.PlatformTest 0
de.dadecker.inubit.mcp.testing.V90CasesTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsRegistrationTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsReportTest 0
de.dadecker.inubit.mcp.testsupport.GitStartsTest 16
de.dadecker.inubit.mcp.tools.NodeToolsFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.QueueEntryFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.RecordFixturesCatalogueTest 0
de.dadecker.inubit.mcp.tools.RecordFixturesCatalogueTest$Recording 0
de.dadecker.inubit.mcp.tools.RecordFixturesPs1Test 0
de.dadecker.inubit.mcp.tools.ServerLogFixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.V90FixtureCatalogueTest 0
de.dadecker.inubit.mcp.tools.V90RecordedFixturesTest 0
```

</details>

<details><summary>Local macOS <code>serial-79948.txt</code>: 11 classes, 1669 git starts</summary>

```
de.dadecker.inubit.mcp.application.ArchiveExportPerformanceTest 0
de.dadecker.inubit.mcp.application.DeployTimingTest 6
de.dadecker.inubit.mcp.application.ImportServiceTest 1446
de.dadecker.inubit.mcp.application.LogExcerptPerformanceTest 0
de.dadecker.inubit.mcp.application.ManagementServicePerformanceTest 0
de.dadecker.inubit.mcp.application.PartnerServicePerformanceTest 0
de.dadecker.inubit.mcp.application.RepositoryImportTimingTest 217
de.dadecker.inubit.mcp.application.SecretTimingTest 0
de.dadecker.inubit.mcp.application.V61HealthTimingTest 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeBoundsTest 0
de.dadecker.inubit.mcp.performance.HealthOverviewPerformanceTest 0
```

</details>

<details><summary>Local macOS <code>integration-81845.txt</code>: 3 classes, 0 git starts</summary>

```
de.dadecker.inubit.mcp.JarVersionIT 0
de.dadecker.inubit.mcp.adapter.cli.helper.ClientHelperPackagingIT 0
de.dadecker.inubit.mcp.application.knowledge.KnowledgeCrossProcessIT 0
```

</details>


## Git adapter reads (B, Story 5, SC-006)

Owner: Mandate B.

### Before (T015, unchanged `GitCli`)

Git starts per call, counted by a launcher around `SystemProcessLauncher` in
`GitCliStartsTest` (git on the local machine). "Target" is what the start-count tests pin after
T016 and T017.

| Call | Case | Before | Target | Test on unchanged code |
| --- | --- | --- | --- | --- |
| `show` | known commit and file | 3 | 1 | fails (`showTakesOneGitStart`, was 3) |
| `lastServerState` | repository with commits | 2 | 1 | fails (`lastServerStateAndLocalChangesTakeOneGitStartInARepositoryWithCommits`, was 2) |
| `localChanges` | repository with commits | 2 | 1 | same test, same failure |
| `lastServerState`, `localChanges` | unborn `HEAD` | 1 | 1 | passes |
| `lastServerState`, `localChanges` | directory that is no repository | 1 | 2 | fails (`lastServerStateAndLocalChangesTakeTwoGitStartsInADirectoryThatIsNoRepository`, was 1); accepted increase 1 -> 2 (research D-11) |
| `status`, `changedPaths` | repository with commits | 1 | 1 | passes |
| `init` | new directory | 1 | 1 | passes (`theWritesKeepTheirGitStarts`) |
| `commitAll` | with changes / nothing to commit | 4 / 2 | 4 / 2 | passes |
| `restore` | tracked / untracked subtree | 4 / 4 | 4 / 4 | passes |

After T016: `showTakesOneGitStart` passes (3 -> 1); a path with a line feed or carriage return keeps 3 starts (`aPathWithALineFeedOrCarriageReturnKeepsTheThreeStarts`). The two `lastServerState`/`localChanges` rows still fail until T017.

After T017: `lastServerState` and `localChanges` take 1 start in a repository with commits (2 -> 1) and on an unborn `HEAD` (1), and 2 on a directory that is no repository (accepted, D-11); `GitCliStartsTest` and `GitCliTest` pass.

### After (T019, CI of pull request #131, head `f3ed7e4e`)

CI run 49029450026 of PR #131 (head `f3ed7e4e`): jobs `build` (Linux) and `windows`, both success, all checks passed. Earlier Windows run 49027582219 was red: test-only `AccessDenied` in `GitCliStartsTest` on read-only git objects, fixed in `f3ed7e4e` (T014); its Linux job was green.

Git starts per call (same local test as "Before", now passing, also green on Linux and Windows CI via `GitCliStartsTest`, 34 tests, 6.7 s on Windows):

| Call | Case | Before | After |
| --- | --- | --- | --- |
| `show` | known commit and file | 3 | 1 |
| `lastServerState`, `localChanges` | repository with commits | 2 | 1 |
| `lastServerState`, `localChanges` | unborn `HEAD` | 1 | 1 |
| `lastServerState`, `localChanges` | directory that is no repository | 1 | 2 (accepted, D-11) |
| `status`, `changedPaths`, `init`, `commitAll`, `restore` | as in "Before" | unchanged | unchanged |

Run totals, Mandate B head against Mandate A baseline (branch `4439471f`, run 48987180651; `GitCliTest` and all callers unchanged):

| | Mandate A (CI) | Mandate B (CI run 49029450026) |
| --- | --- | --- |
| Linux tests run (unit / serial / integration), skipped | 11821 / 18 / 4, 61 | 11855 / 18 / 4, 61 |
| Windows tests run, skipped | 11983 / 18 / 4, 160 | 12017 / 18 / 4, 160 |
| Linux git starts (test launchers) | 35043 | 17395 (-50.4 %) |
| Windows git starts (test launchers) | 34843 | 17295 (-50.4 %) |
| Linux Maven `Total time` | 08:29 min | 09:42 min |
| Windows Maven `Total time` | 18:20 min | 14:13 min |
| Slowest Windows class | RepositoryImportTest 412.4 s | RepositoryImportTest 261.4 s |

- Tests run: +34 on both platforms are the new `GitCliStartsTest` tests; skipped does not rise (SC-004 match against the Mandate A numbers).
- Windows git starts per JVM: unit 5106 / 6916 / 4606, serial 667, integration 0.
- Time baselines for comparison: Windows `main` at `7e037078` 22:12 min, SC text 20:12 min; Linux `main` 09:22 min, SC text 9:28 min. The CI time varies by several minutes between runs of the same code (see Mandate A), so one run is only an indication.

Per class, Windows CI, the ten slowest of Mandate A (starts: Mandate A / Mandate B; time: Mandate A / Mandate B):

| Class (`de.dadecker.inubit.mcp.`) | Starts A | Starts B | Time A (s) | Time B (s) |
| --- | --- | --- | --- | --- |
| application.RepositoryImportTest | 7635 | 3478 | 412.4 | 261.4 |
| application.RepositoryImportFailureTest | 2864 | 1232 | 153 | 63.48 |
| application.RepositoryChangeSetTest | 1973 | 1102 | 143.2 | 77.7 |
| adapter.cli.WindowsProcessTreeTest | 0 | 0 | 128.1 | 128.2 |
| application.ImportRecoveryTest | 2212 | 987 | 97.79 | 50.66 |
| application.RepositoryRestoreTest | 1398 | 788 | 84.65 | 63.69 |
| application.RestoreServiceTest | 1538 | 765 | 82.01 | 102.1 |
| application.ImportRollbackTest | 1446 | 665 | 70.73 | 39.92 |
| application.DevelopmentAuditTest | 1544 | 632 | 65.4 | 26.02 |
| domain.model.SecretTextMaskerTest | 0 | 0 | 54.58 | 54.73 |

Reading against research D-13:
- Starts: D-13 estimates ~37 % (D-10) plus ~14 % (D-11) for the two `GitCli` changes, about 51 %, and ~54 % (3120 + 1000 of 7635) in `RepositoryImportTest`. Measured: -50.4 % in total and -54.4 % in `RepositoryImportTest` (7635 to 3478). The estimate of the starts **holds**.
- Windows time: **the estimate of the effect on the SC targets is missed by Mandate B alone.** The Windows Maven run took 14:13 min, above the 12 min of SC-001, and `RepositoryImportTest` took 261.4 s, above the 3 min of SC-002 (SC-002 also still sees RepositoryImportTest only; `WindowsProcessTreeTest` at 128 s is below the limit and unchanged). The Windows time fell by 22.5 % against the Mandate A run (18:20) and 36 % against `main` (22:12), less than the ~50 % fewer starts; `RestoreServiceTest` got slower (82.01 s to 102.1 s) with 50 % fewer starts, so start count is not the only cost there. D-13 expects the rest from the template copies of Mandate C (~9 % of starts, seed commits of the `Repository*` classes and the `ImportHarness` export); Mandate D has to decide from its own run whether C is enough or the Question of D-13 is needed.
- Linux: 09:42 min is within SC-003 (10:50 min), but 1:13 min above the Mandate A run (08:29) and in the spread of 08:29 to 09:42 seen on unchanged code; no Linux gain is claimed.

## Template copies (C)

Owner: Mandate C.

### Effects of the `ImportHarness` constructor's export (T022)

Taken on `main` at `d8df8380` (after IMC-45, which changed the constructor; `ImportHarness` unchanged since). The constructor builds an `ExportHarness` on `<temp>/workspace` and calls `exports.service().export(...)` once: group form for `grpA`, the public constructor (`grp-b.zip`, `ExportHarness.large(...)`) and `grpAThroughTheLaunch`, module form for `module(...)`. `WorkspaceService.export` and its collaborators cause the effects below. Everything else the constructor sets up (`FakeStartCli.install` in `<temp>/client`, the `ScriptedProcessLauncher`, `FakeInubit`, `BackupStore`, credentials) does not depend on the export and stays as it is.

| # | Effect of the export | Where it lives | Tests that observe it |
|---|---|---|---|
| 1 | Workspace files of the export: `.gitignore` (written by `GitCli.init`), the rendered diagram group or module files with `.meta` records, the empty `.lock` file left by `WorkspaceLock` | `<temp>/workspace` | every test that reads or edits the workspace (`harness.read`, `edit`, `write`, `moduleDirectory`, `exports.snapshot()`, the import and check services) |
| 2 | Git repository `.git` (`git init -b main`, one commit `export dev/node1: diagram group GRP-01 (<n> files)` or `module <name> (<n> files)` with body empty and trailer `Server-State: dev`); author and committer identity `INUBIT MCP (acme)`; no `core.hooksPath` or other path in the repository configuration (it is passed per call with `-c`) | `<temp>/workspace/.git` | `exports.log()`, `exports.git(...)`, `history.status()` and `SERVER_STATE` lookups of the import base in `ImportService`, `ChangeSetBuilder`, `RepositoryStep`, restore and recovery tests |
| 3 | `exports.artifacts.calls` gets one entry (`group jdoe GRP-01`, `module <owner> <type> <name>`) | in memory, `ExportHarness.FakeArtifacts` | none reads it on an `ImportHarness` (`WorkspaceExportTest` reads it on a plain `ExportHarness`, which this mandate does not change) |
| 4 | `exports.artifacts.exports` holds the fixture under the group or module name (put by the constructor before the export, and used again by a second `exports.service().export(...)`) | in memory | `ImportRecoveryTest`, `SetActiveTest` put it again themselves; a later re-export of the harness would need it |
| 5 | Version gate of the export: `exports.versions` and `exports.detection` (`gate.admit` of `WORKSPACE_EXPORT` on the pinned node `dev/node1`); no detection is requested, the version state is not written | in memory, `ExportHarness` | none (the service of the harness uses its own `harness.versions` and `harness.detection`) |
| 6 | Git starts of test code counted for the running test class (`GitStarts.counting`): the real export starts git `init`, `status`, `add`, `commit` and related calls | `GitStarts` counters | `GitStartsTest`/report and the baseline of section A only; a template copy lowers it on purpose (that is the aim of this mandate) |
| 7 | Private empty hooks directory `inubit-mcp-git-hooks-*` below `java.io.tmpdir`, created on the first git call of the `GitCli` instance, removed on JVM exit | outside the workspace, per `GitCli` instance | none; a harness from a template creates it again on its first git call |
| 8 | Audit records, the scripted launcher's call log, `harness.clock`, `harness.versions`, `harness.detection`, `harness.writeLock`, `harness.staleReporting`, `harness.unexpectedImportResponse`, `harness.matrix`, `harness.tagPorts`, `harness.archives`, `harness.inubit`, `harness.backups`, files in `<temp>/client` and `<temp>/backups`, other files outside the workspace | `ImportHarness` fields | not changed by the export: the export runs on `ExportHarness` with its own clock, versions and fake artifacts and never calls `audit`, `cli` or `backups`; `ImportHarnessTemplateTest` compares the audit count, the launcher's launch count, pending or unexpected scripted launches, the permits of `harness.writeLock`, the instant of `harness.clock`, `harness.versionLines`, `harness.exports.detection` requests, `harness.detection` requests, `harness.versions.state(...)` of `dev/node1` and `test/node1`, `staleReporting`, `unexpectedImportResponse`, `targetModules`, `targetDiagrams`, `confirmation` and the files outside the workspace between a template copy and the real export, for every variant and every seed. Not compared; a seed must not set them: the private `repositoryWrite` switch and the public `matrix`, `tagPorts`, `archives` and `inubit` (test wiring, not state of the export) and `harness.backups` contents (it writes files below `<temp>/backups`, which the files-outside comparison covers) |

Consequences for the template (T023): the template carries effects 1 and 2 (the copy has the same files, `git log` subjects, bodies and trailers, and `git status`). The copy has to give the harness effects 3 and 4 again in memory (calls entry, fixture under its name); effects 5, 7 and 8 need nothing; effect 6 is the saving. A seed callback may change effects 1 and 2 only and ends at the commit `export dev/jdoe: repository` (uncommitted edits stay in the tests); one shared constant per seed (`ImportHarness.IMPORT_SEED`, `RESTORE_SEED`, `STEP_SEED`, `CHANGE_SET_SEED`, added by T023) is used by this test and the T024 `@BeforeEach`, so one template name never holds two callbacks; the seed runs once into the template, so any effect of a seed beyond the workspace and its history would be missing from the copies and fails `ImportHarnessTemplateTest` (it has a test per kind of leak). `grpAThroughTheLaunch` is not templated; the test checks that each call still starts git.

### After the conversion (T026)

Measured on Mandate C's pull request #132. Local: the orchestrator's `mvn -B -ntp clean verify` at `f184820d` (T025, exit 0). CI: run 49039849545 at head `5b3f0622`, conclusion success. `git diff f184820d 5b3f0622 --stat` shows only `.apex/work/IMC-43/HANDOFF.md`, so CI ran the code of `f184820d`. Both jobs green: Linux `build` (job 150843371435, 13m44s) and `windows` (job 150843371165, 16m21s). "Before" is section A (branch `4439471f`). Git starts below are per test class as in section A (launchers created in test code only, FR-006); template preparation is reported on separate `template:<name>` lines and added to the totals.

#### Tests run and skipped (SC-004)

| Run (unit / serial unit / integration) | Before (A, 4439471f) | After (f184820d / 5b3f0622) | Difference |
|---|---|---|---|
| Linux CI tests run | 11821 / 18 / 4 | 11848 / 18 / 4 | +27 / 0 / 0 |
| Linux CI skipped | 61 | 61 | 0 |
| Windows CI tests run | 11983 / 18 / 4 | 12010 / 18 / 4 | +27 / 0 / 0 |
| Windows CI skipped | 160 | 160 | 0 |
| Local macOS tests run | 11821 / 18 / 4 | 11848 / 18 / 4 | +27 / 0 / 0 |
| Local macOS skipped | 62 | 62 | 0 |

The +27 unit tests are the new Mandate C classes `GitTemplatesTest` and `ImportHarnessTemplateTest` (the latter shows 19 tests in the Windows surefire line). No existing test was removed or skipped. Failures and errors: 0 in every run.

#### Maven time and slowest Windows class

| Run | Before (A, 4439471f) | After (5b3f0622 / f184820d) | main at 7e037078 (CI, A) |
|---|---|---|---|
| Windows CI Maven `Total time` | 18:20 min | 15:56 min | 22:12 min |
| Linux CI Maven `Total time` | 08:29 min | 10:49 min | 09:22 min |
| Local macOS `Total time` | 13:45 min | 13:32 min | – |
| Windows CI slowest class | application.RepositoryImportTest 412.4 s | application.RepositoryImportTest 319.4 s | – |

Reading (early sign, research D-13): Windows `Total time` is 2:24 min below Mandate A's 18:20 (branch 4439471f); a drop smaller than the 3:52 min spread of unchanged code in section A (18:20, 20:12, 22:12), so not conclusive. The Linux run (10:49) is 2:20 min above Mandate A's 08:29. That is larger than the roughly 1 min Linux spread in section A (08:29 to 09:28), and it is 1 s under the 10:50 limit of SC-003. This mandate's own CI run cannot tell the cause, because the Windows-only drop and the Linux rise point in opposite directions. Mandate D (T028, T030) must explain it with the per-class `Time elapsed`. The slowest Windows class is still `RepositoryImportTest` at 319.4 s, above the 3 min limit of SC-002. **The time goal is not reached by this mandate alone**; the ordering of forks and groups belongs to Mandate D.

Windows classes of section A's ten slowest list (CI "Time elapsed", seconds):

| Class (`de.dadecker.inubit.mcp.`) | Before (A) | After |
|---|---|---|
| application.RepositoryImportTest | 412.4 | 319.4 |
| application.RepositoryImportFailureTest | 153 | 97.12 |
| application.RepositoryChangeSetTest | 143.2 | 71.19 |
| adapter.cli.WindowsProcessTreeTest | 128.1 | 127.8 |
| application.ImportRecoveryTest | 97.79 | 83.13 |
| application.RepositoryRestoreTest | 84.65 | 76.17 |
| application.RestoreServiceTest | 82.01 | 85.91 |
| application.ImportRollbackTest | 70.73 | 54.59 |
| application.DevelopmentAuditTest | 65.4 | 49.04 |
| domain.model.SecretTextMaskerTest | 54.58 | 55.3 |

New in the Windows top ten after: `application.ImportHarnessTemplateTest` 57.58 s (19 tests) and `application.RestoreDeploymentTest` 84.32 s (17 tests, not in A's list; not converted by this mandate).

#### Git starts per class, local macOS (before from A, after from T025)

The 29 classes marked "template copy" in plan.md plus `ImportProtocolMissingTest` (not in that list; converted through `ImportHarness` by T023 with no code change of its own, like the 24 classes). Counts per class are identical on Linux CI, Windows CI and local, except `ImportProtocolMissingTest` which has 1193 before on Linux and local and 989 on Windows (912 after on Windows, 1116 on the other two). Every other class not in the table has the same count before and after.

| Class (`de.dadecker.inubit.mcp.`) | Before | After | Difference |
|---|---|---|---|
| application.DevelopmentAuditTest | 1544 | 1502 | -42 |
| application.FakeServerTest | 7 | 0 | -7 |
| mcp.tools.ImportArtifactsToolTest | 772 | 674 | -98 |
| application.ImportConfirmationTest | 1282 | 1226 | -56 |
| application.ImportInubitNormalizationTest | 329 | 308 | -21 |
| application.ImportPlainSecretPathTest | 68 | 54 | -14 |
| application.ImportRecoveryTest | 2212 | 2135 | -77 |
| application.ImportRollbackTest | 1446 | 1348 | -98 |
| security.ImportSecretLeakTest | 761 | 719 | -42 |
| application.ImportServiceRefusalTest | 845 | 747 | -98 |
| application.ImportServiceTest | 2454 | 2363 | -91 |
| application.ImportServiceVersionTest | 643 | 538 | -105 |
| application.ImportTagTest | 687 | 631 | -56 |
| application.ImportTransformerRewriteTest | 68 | 54 | -14 |
| application.NodeDeployerWriteLockTest | 111 | 104 | -7 |
| application.OwnStaleMarkTest | 321 | 300 | -21 |
| application.RepositoryChangeSetTest | 1973 | 1709 | -264 |
| application.RepositoryImportFailureTest | 2864 | 2732 | -132 |
| application.RepositoryImportTest | 7635 | 7118 | -517 |
| application.RepositoryImportTimingTest | 217 | 210 | -7 |
| application.RepositoryRestoreTest | 1398 | 1222 | -176 |
| application.RepositoryStepTest | 639 | 474 | -165 |
| mcp.tools.RestoreBackupToolTest | 131 | 110 | -21 |
| application.RestoreServiceTest | 1538 | 1419 | -119 |
| application.SetActiveTest | 357 | 231 | -126 |
| mcp.tools.SetActiveToolTest | 36 | 22 | -14 |
| application.UserGroupOwnerTest | 483 | 462 | -21 |
| WiringAuditTest | 77 | 0 | -77 |
| application.WriteRaceToolsTest | 242 | 214 | -28 |
| application.ImportProtocolMissingTest | 1193 | 1116 | -77 |
| **Sum of these 30 classes** | **32333** | **29742** | **-2591** |

`FakeServerTest` and `WiringAuditTest` drop to 0: all their git work was the export in the harness constructor. The other classes keep most of their starts, because those come from the test bodies and from the repository setup of the tests themselves, not from the constructor's export.

#### Git starts per run, totals

Class starts plus `template:` starts. The two new classes `GitTemplatesTest` (18) and `ImportHarnessTemplateTest` (259) are included in the after totals (277 starts, not present before).

| Run | Before (A) | After: class starts | After: template starts | After: total | Difference |
|---|---|---|---|---|---|
| Local macOS | 35044 | 32730 | 229 | 32959 | -2085 |
| Linux CI | 35043 | 32729 | 229 | 32958 | -2085 |
| Windows CI | 34843 | 32529 | 290 | 32819 | -2024 |

Per JVM, after (class starts / template starts):

| Run | JVM report file | Classes | Class starts | Templates | Template starts |
|---|---|---|---|---|---|
| Local macOS | unit-17110.txt | 689 | 31075 | 29 | 215 |
| Local macOS | serial-60619.txt | 11 | 1655 | 2 | 14 |
| Local macOS | integration-62540.txt | 3 | 0 | 0 | 0 |
| Linux CI | unit-2618.txt | 689 | 31074 | 29 | 215 |
| Linux CI | serial-48682.txt | 11 | 1655 | 2 | 14 |
| Linux CI | integration-50699.txt | 3 | 0 | 0 | 0 |
| Windows CI | unit-3404.txt | 111 | 12532 | 2 | 18 |
| Windows CI | unit-4288.txt | 363 | 10790 | 16 | 88 |
| Windows CI | unit-7024.txt | 214 | 7552 | 18 | 170 |
| Windows CI | serial-2768.txt | 11 | 1655 | 2 | 14 |
| Windows CI | integration-11356 / 15676 / 16324.txt | 1 each | 0 | 0 | 0 |

#### Templates prepared per JVM

Each `import-*` template costs 7 git starts (unseeded: group or module export) or 11 (seeded: the export plus the seed callback's git calls); each `test-<uuid>` template costs 3; a template is prepared once per JVM and name (`template:import-<hash>[-<seed or test label>]`). Each Windows unit JVM prepares its own copies, so the Windows total is higher than on Linux and macOS.

Production templates (names used by the converted classes; plain = unseeded, seeded = `-repository-import`, `-repository-step`, `-repository-change-set`, `-repository-restore`):

| Run | JVM | Unseeded (count / starts) | Seeded (count / starts) |
|---|---|---|---|
| Linux CI, local macOS | unit | 8 / 56 | 4 / 44 |
| Linux CI, local macOS | serial | 2 / 14 | 0 |
| Windows CI | unit-3404 | 1 / 7 | 1 / 11 |
| Windows CI | unit-4288 | 6 / 42 | 2 / 22 |
| Windows CI | unit-7024 | 5 / 35 | 4 / 44 |
| Windows CI | serial-2768 | 2 / 14 | 0 |

Test-only templates (T020 review minor 5), only in the unit JVM that runs the test classes `ImportHarnessTemplateTest` and `GitTemplatesTest`:

| Source | Names | Count | Starts | In JVM |
|---|---|---|---|---|
| `ImportHarnessTemplateTest` | `import-<hash>-Leak-*` (confirmation, stray-file, clock, version-lines, stale-switches, scripted-launch, detected-version) and `import-<hash>-a_b` (two) | 9 | 91 | Linux, macOS unit; Windows unit-7024 |
| `GitTemplatesTest` | `test-<uuid>` | 8 | 24 | Linux, macOS unit; Windows unit-4288 |

Production templates therefore cost 114 starts on Linux and macOS (12 unit + 2 serial templates, 100 + 14); the test-only templates add 115 (229 in all). Windows prepares 19 production templates in its unit JVMs (161 starts, 12 unseeded and 7 seeded) and 2 in the serial JVM (14), 175 in all, plus the same 115 test-only starts (290 in all).

## After, success criteria and fork order (D)

Owner: Mandate D.

### Class decision table against the code (T027, SC-005)

Base commit `c1af0aca` (main with Mandates A, B and C). The table in `plan.md` has base `b6ab8c6b`.

**Method.** (1) `git diff --name-status b6ab8c6b c1af0aca -- src/test` lists the test files that changed.
(2) Every test source that names `ImportHarness`, `ExportHarness`, `DeployHarness`, `TestGit`, `GitCli`,
`GitTemplates`, `ProcessBuilder` or `Wiring` was compared with the class names of the table. (3) Classes outside the
table that use a git-starting harness were checked against the per-class start counts of section A, whose list has a
count for every class. (4) `grep -rn byRealExport src/test/java` outside `ImportHarness` and `ImportHarnessTemplateTest`
finds nothing: no converted class builds a real export itself.

**Result.** All 51 classes of the table still exist at `c1af0aca`; `NoCustomerIdentifiersTest` reaches git through
`IdentifierScanner` (`TestGit`). Every class with FR-004 "yes" runs real git or a copy made from a template that real
git prepared (`GitTemplates`; `ImportHarnessTemplateTest` compares copy and real export). Six classes added since
`b6ab8c6b` start git and are now in the table (57 rows):

| Class | Added by | Git through | FR-004 | Decision |
|---|---|---|---|---|
| `GitStartsTest` (16 starts) | A | `TestGit` | yes | real git |
| `GitCliStartsTest` | B | `GitCli`, `TestGit` | yes | real git |
| `GitTemplatesTest` (18 starts) | C | `TestGit`, `GitTemplates` | yes | real git |
| `ImportHarnessTemplateTest` (259 starts) | C | `ImportHarness`, `ExportHarness` | yes | real git |
| `ImportProtocolMissingTest` (1193 before, 1116 after) | 028 A | `ImportHarness` | no | template copy (C) |
| `DeployProtocolMissingTest` (24 starts) | 028 B | `DeployHarness` | no | real git |

Other classes added since `b6ab8c6b` start no git: `GitStartsReportTest`, `GitStartsRegistrationTest` (0 starts),
`MissingProtocolTest`, `RawOutputReportTest` (0 starts), `ImportOutcomeTest` (no harness). Classes that only use a
harness without a start (`ArchiveRoundTripTest`, `DeployServiceTest`, `PackageOnlyTest`, `DeployGuardTest`,
`DeployHarnessTest`, `ReleaseDiscoveryTest`, `ReleasePlannerTest`) have 0 starts in section A and stay out.
The summary sentence under the table in `plan.md` ("51 classes start git; 28 ...; 29 get a template copy") was not
changed (only the table is in scope); with the six rows the table has 57 rows and 30 template copies.

**InMemoryVersionHistory (D-14).** `grep -rl InMemoryVersionHistory src/test` prints nothing (exit 1): no test class
uses it.

### CI run of the Mandate D pull request (T028, quickstart section 3)

Run 49089033236 of pull request #133 (branch `claude/027-imc-44-mandate-d`), head `332be45a`, event pull request, conclusion success; jobs `build` (Linux, 08:47:57 to 09:01:12) and `windows` (08:47:57 to 09:05:16), both success. The test code at this head equals `main` `c1af0aca` (Mandates A, B and C merged; only documents differ). **No hang, no cancellation, no re-run was needed**, so nothing is noted on IMC-15. Source: `gh run view 49089033236 --log` (lines "Tests run: ... Time elapsed ... -- in <class>", the Maven summary and the "Print git starts" step) and `gh api repos/D4lD4r/inubit-mcp-server/actions/runs/49089033236/jobs` for job and step times. The run is the CI run of head `332be45a` (test code equal to `main` `c1af0aca`); later runs on pull request #133 change documents only, so the numbers stay valid. The first run on `main` after the merge is read in a later task.

#### Maven time

| Run | Maven `Total time` | Surefire unit phase (start to "Results") | Serial phase | Failsafe | Build and test step |
|---|---|---|---|---|---|
| Windows CI, PR #133 | 16:50 min | 14:24 min (08:49:06 to 09:03:30) | 1:30 min | 6 s | 16:57 min |
| Linux CI, PR #133 | 10:14 min | 8:49 min (08:48:49 to 08:57:38) | 0:40 min | 3 s | 10:19 min |

Against the limits and earlier runs of the same test code:

| Run | SC limit | A (4439471f) | B (#131) | C (#132) | main c1af0aca (CI 49087342976) | D (#133, this run) | Result |
|---|---|---|---|---|---|---|---|
| Windows Maven `Total time` | 12:00 min (SC-001) | 18:20 | 14:13 | 15:56 | 17:29 | 16:50 | **miss**, 4:50 min over |
| Linux Maven `Total time` | 10:50 min (SC-003) | 08:29 | 09:42 | 10:49 | 08:39 | 10:14 | within, 36 s under |

The Windows time of the same test code is 17:29 on `main` and 16:50 here: a spread of 39 s for unchanged tests, and 1:30 min below the Mandate A run, which is smaller than the 3:52 min spread of section A. Linux 08:39 to 10:14 for the same code is a spread of 1:35 min. The Windows target (SC-001) is missed by this run; the time goal is not reached by Mandates A, B and C together (this is a reading, T030 and the questions of T031 decide what follows).

#### Windows classes, time and slowest class (SC-002)

`Time elapsed` of the Windows run, ten slowest classes of section A, with Mandate C's value (T026) for comparison; "Fork" is the report file of the JVM that ran the class (see "Fork end times").

| Class (`de.dadecker.inubit.mcp.`) | Before (A, s) | C (s) | After (D, s) | Fork |
|---|---|---|---|---|
| application.RepositoryImportTest | 412.4 | 319.4 | 242.4 | unit-5156 |
| application.RepositoryImportFailureTest | 153 | 97.12 | 90.34 | unit-3680 |
| application.RepositoryChangeSetTest | 143.2 | 71.19 | 86.81 | unit-3824 |
| adapter.cli.WindowsProcessTreeTest | 128.1 | 127.8 | 132.5 | unit-3680 |
| application.ImportRecoveryTest | 97.79 | 83.13 | 58.45 | unit-3680 |
| application.RepositoryRestoreTest | 84.65 | 76.17 | 75.26 | unit-3824 |
| application.RestoreServiceTest | 82.01 | 85.91 | 50.79 | unit-3824 |
| application.ImportRollbackTest | 70.73 | 54.59 | 39.8 | unit-3824 |
| application.DevelopmentAuditTest | 65.4 | 49.04 | 34.18 | unit-5156 |
| domain.model.SecretTextMaskerTest | 54.58 | 55.3 | 103.8 | unit-5156 |

Other classes in the Windows top twelve of this run:

| Class (`de.dadecker.inubit.mcp.`) | Time (s) | Tests | Fork |
|---|---|---|---|
| application.ImportHarnessTemplateTest | 76.97 | 19 | unit-5156 |
| mcp.tools.WindowsWriteToolsTest | 66.39 | 10 | unit-3824 |
| security.DeploySecretLeakTest | 62.68 | 29 | unit-5156 |
| application.WorkspaceExportTest | 60.83 | 21 | unit-3680 |
| application.RestoreDeploymentTest | 51.66 | 17 | unit-3680 |

- Slowest Windows class: `application.RepositoryImportTest` at **242.4 s** (47 tests, fork unit-5156). It is the only class above 180 s, so SC-002 is **missed** by this one class (A 412.4 s, B 261.4 s, C 319.4 s). The next class is `adapter.cli.WindowsProcessTreeTest` at 132.5 s (A 128.1 s), below the limit.
- Slowest Linux class: `domain.model.SecretTextMaskerTest` at 47.43 s; `RepositoryImportTest` takes 12.23 s on Linux. The sum of all class times is 2637 s on Windows and 562 s on Linux.
- Class times move between runs by more than the changes that Mandates B and C made (for example `SecretTextMaskerTest` 54.58 s in A and 103.8 s here, with 0 git starts), so a single class time is an indication only.

#### Fork end times (Windows)

The surefire unit execution runs three forks at the same time on the Windows runner; each fork writes `target/git-starts/unit-<pid>.txt`. Derivation: the "Print git starts" step prints each report file with the classes of that JVM; each class has a line "Tests run: ... Time elapsed ... -- in <class>" with a time stamp in the Maven log. The end time of a fork is the latest time stamp of such a line for a class in its file, inside the time window of the surefire execution (`default-test`, `serial-tests`, failsafe), because `ImportServiceTest` and `RepositoryImportTimingTest` appear in a unit file and in the serial file. The 37 nested-class entries in the unit report files (36 names like `ConfigLoaderTest$Archives`, plus `V61ConnectionWindowsTest`, a display-name case whose log line reads "V61ConnectionTest (Windows)") appear in the report files but have no "-- in <class>" log line, so they are not used. Separately, 4 classes have a log line but no report line on Windows (`CliRunnerLaunchGuardTest`, `CliRunnerSelectTest`, `CliRunnerWriteLockTest`, `PosixSecretInspectionTest`). The time is relative to the start of `surefire:test (default-test)` at 08:49:06 (Linux: 08:48:49). The last class is the class with the latest line.

| Run | Report file | Classes | End (UTC) | After unit start | Last class | Git starts (classes) | Git starts (templates) |
|---|---|---|---|---|---|---|---|
| Windows | integration-10580.txt | 1 | 09:05:09 | 16:03 | JarVersionIT | 0 | 0 |
| Windows | integration-2324.txt | 1 | 09:05:10 | 16:05 | KnowledgeCrossProcessIT | 0 | 0 |
| Windows | integration-7804.txt | 1 | 09:05:07 | 16:01 | ClientHelperPackagingIT | 0 | 0 |
| Windows | serial-11832.txt | 11 | 09:04:59 | 15:53 | HealthOverviewPerformanceTest | 653 | 14 |
| Windows | unit-3680.txt | 144 | 09:03:24 | 14:19 | WiringHomeLocationsTest | 4347 | 57 |
| Windows | unit-3824.txt | 305 | 09:03:28 | 14:22 | WiringAuditTest | 4887 | 74 |
| Windows | unit-5156.txt | 240 | 09:03:29 | 14:23 | WiringE2eTest | 5094 | 170 |
| Linux | integration-32847.txt | 3 | 08:58:24 | 9:35 | JarVersionIT | 0 | 0 |
| Linux | serial-31821.txt | 11 | 08:58:17 | 9:29 | HealthOverviewPerformanceTest | 653 | 14 |
| Linux | unit-2612.txt | 690 | 08:57:36 | 8:48 | FakeStartCliTest | 14428 | 222 |

- The three Windows unit forks end at 09:03:24, 09:03:28 and 09:03:29: **within 5 s of each other** (14:19 to 14:23 after the start). The sum of the class times per fork is 846 s, 850 s and 851 s (top-level classes only), so the classes are already split evenly. A different order of classes or forks could gain only seconds, because no fork ends earlier than the others; the Windows unit phase can be shortened only by a lower sum of class times (the fork count is fixed by FR-007). Maven then runs the serial phase (1:30 min) and the integration tests (6 s) one after the other, about 1:40 min in all (09:03:31 to 09:05:11).
- Linux has a single unit fork, ending at 08:57:36 (8:48 after the start of the unit phase); then the serial phase ends at 08:58:17 and the integration test at 08:58:24.
- `RepositoryImportTest` (242.4 s) runs in unit-5156 together with `ImportHarnessTemplateTest` (76.97 s), `SecretTextMaskerTest` (103.8 s) and `DeploySecretLeakTest` (62.68 s); that fork ends 1 s after the other two forks (09:03:29 against 09:03:28), so the class order is not what holds the time back.

#### Tests run and skipped (SC-004)

The baseline per quickstart section 2 is re-read from the `main` commit this branch is based on: `main` at `c1af0aca`, CI run 49087342976 (push, success). Chain from section A to this run: A re-read (7e037078, Linux 11793, Windows 11955) + 28 (Mandate A) + 34 (`GitCliStartsTest`, Mandate B) + 27 (Mandate C) = Linux 11882, Windows 12044.

| Run (unit / serial unit / integration) | SC-004 text | Re-read, main c1af0aca (CI) | PR #133 (D, CI) | Difference |
|---|---|---|---|---|
| Linux tests run | 11719 / 18 / 4 | 11882 / 18 / 4 | 11882 / 18 / 4 | 0 / 0 / 0 |
| Linux skipped | 61 | 61 | 61 | 0 |
| Windows tests run | 11881 / 18 / 4 | 12044 / 18 / 4 | 12044 / 18 / 4 | 0 / 0 / 0 |
| Windows skipped | 157 | 160 | 160 | 0 |

Failures and errors: 0 in every execution of both jobs. **Match** (SC-004): the run reports the same number of tests as the baseline and no more skipped tests. Mandate D changed no test (the test code is that of `main`). The Windows skipped count of 160 is the one of the re-read baseline (the SC-004 text has 157; section A records the rise to 160 before Mandate A).

#### Git starts per class (Story 4 scenario 3)

"After" is the report of this run (the "Print git starts" step of each job), "before" is the report of Mandate A (CI run 48987180651, section A, "Every class line of every test JVM file"). Counts of a class that appears in two JVM files (a unit file and the serial file) are added. All 55 classes with a non-zero count before or after are listed; every class not listed has 0 starts before and after. The three classes added since A (`GitCliStartsTest`, `GitTemplatesTest`, `ImportHarnessTemplateTest`) have no "before".

| Class (`de.dadecker.inubit.mcp.`) | Windows before | Windows after | Linux before | Linux after |
|---|---|---|---|---|
| application.RepositoryImportTest | 7635 | 2961 | 7635 | 2961 |
| application.RepositoryImportFailureTest | 2864 | 1100 | 2864 | 1100 |
| application.ImportServiceTest | 2454 | 976 | 2454 | 976 |
| application.ImportRecoveryTest | 2212 | 910 | 2212 | 910 |
| application.RepositoryChangeSetTest | 1973 | 838 | 1973 | 838 |
| application.DevelopmentAuditTest | 1544 | 590 | 1544 | 590 |
| application.RestoreServiceTest | 1538 | 646 | 1538 | 646 |
| application.ImportRollbackTest | 1446 | 567 | 1446 | 567 |
| application.RepositoryRestoreTest | 1398 | 612 | 1398 | 612 |
| application.ImportConfirmationTest | 1282 | 503 | 1282 | 503 |
| application.ConflictDetectorTest | 998 | 429 | 998 | 429 |
| application.ImportProtocolMissingTest | 989 | 381 | 1193 | 467 |
| application.ImportServiceRefusalTest | 845 | 318 | 845 | 318 |
| mcp.tools.ImportArtifactsToolTest | 772 | 289 | 772 | 289 |
| security.ImportSecretLeakTest | 761 | 303 | 761 | 303 |
| application.ImportTagTest | 687 | 270 | 687 | 270 |
| application.ImportServiceVersionTest | 643 | 238 | 643 | 238 |
| application.RepositoryStepTest | 639 | 254 | 639 | 254 |
| application.UserGroupOwnerTest | 483 | 187 | 483 | 187 |
| mcp.tools.WindowsWriteToolsTest | 366 | 179 | 366 | 179 |
| application.SetActiveTest | 357 | 132 | 357 | 132 |
| application.ImportInubitNormalizationTest | 329 | 131 | 329 | 131 |
| application.OwnStaleMarkTest | 321 | 123 | 321 | 123 |
| application.ChangeSetBuilderTest | 254 | 192 | 254 | 192 |
| adapter.git.GitCliTest | 249 | 230 | 248 | 229 |
| application.WriteRaceToolsTest | 242 | 91 | 242 | 91 |
| application.RepositoryImportTimingTest | 217 | 94 | 217 | 94 |
| application.WorkspaceExportTest | 216 | 214 | 216 | 214 |
| mcp.tools.RestoreBackupToolTest | 131 | 51 | 131 | 51 |
| security.DeploySecretLeakTest | 113 | 113 | 113 | 113 |
| application.NodeDeployerWriteLockTest | 111 | 45 | 111 | 45 |
| application.WorkspaceServiceRepositoryExportTest | 107 | 107 | 107 | 107 |
| application.RestoreDeploymentTest | 102 | 102 | 102 | 102 |
| WiringAuditTest | 77 | 0 | 77 | 0 |
| application.DeployExecuteTest | 72 | 72 | 72 | 72 |
| application.ImportPlainSecretPathTest | 68 | 30 | 68 | 30 |
| application.ImportTransformerRewriteTest | 68 | 30 | 68 | 30 |
| application.WorkspaceLocalChangesTest | 48 | 48 | 48 | 48 |
| mcp.tools.SetActiveToolTest | 36 | 12 | 36 | 12 |
| application.DeployRobustnessTest | 33 | 33 | 33 | 33 |
| mcp.tools.ExportArtifactsToolTest | 32 | 32 | 32 | 32 |
| application.DeployProtocolMissingTest | 24 | 24 | 24 | 24 |
| security.SecretLeakTest | 23 | 23 | 20 | 20 |
| application.DeployServiceVersionTest | 18 | 18 | 18 | 18 |
| testsupport.GitStartsTest | 16 | 16 | 16 | 16 |
| application.DeployTransformerRewriteTest | 15 | 15 | 15 | 15 |
| security.ArchiveExportSecretLeakTest | 7 | 7 | 7 | 7 |
| application.FakeServerTest | 7 | 0 | 7 | 0 |
| application.DeployTimingTest | 6 | 6 | 6 | 6 |
| mcp.tools.DeployReleaseToolTest | 6 | 6 | 6 | 6 |
| application.DeployFailureTest | 6 | 6 | 6 | 6 |
| isolation.TwoProfilesTest | 3 | 3 | 3 | 3 |
| application.ImportHarnessTemplateTest | 0 | 259 | 0 | 259 |
| adapter.git.GitCliStartsTest | 0 | 147 | 0 | 165 |
| testsupport.GitTemplatesTest | 0 | 18 | 0 | 18 |

Totals (starts through launchers created in test code, FR-006; class lines and `template:` lines):

| Run | Before (A) | After: class starts | After: template starts | After: total | Difference |
|---|---|---|---|---|---|
| Windows CI | 34843 | 14981 | 315 | 15296 | -19547 (-56.1 %) |
| Linux CI | 35043 | 15081 | 236 | 15317 | -19726 (-56.3 %) |

- Mandates B and C each lowered the totals when measured separately (B: Windows 17295, Linux 17395; C: Windows 32819, Linux 32958); together they bring both platforms 56 % below A. Windows, the D-8 classes: RepositoryImportTest 7635 to 2961 (-61.2 %); RepositoryImportFailureTest 2864 to 1100 (-61.6 %); ImportServiceTest 2454 to 976 (-60.2 %); ImportRecoveryTest 2212 to 910 (-58.9 %); RepositoryChangeSetTest 1973 to 838 (-57.5 %); DevelopmentAuditTest 1544 to 590 (-61.8 %); RestoreServiceTest 1538 to 646 (-58.0 %); ImportRollbackTest 1446 to 567 (-60.8 %).
- `ImportProtocolMissingTest`, `SecretLeakTest`, `GitCliTest` and `GitCliStartsTest` differ between Windows and Linux by a few starts, as already recorded in A, B and C (platform-dependent test cases).
- No test was removed, disabled or moved to another group: the tests run (SC-004 above) and the 57 class rows of T027 are unchanged.

### Fork order decision (T029, research D-7)

Numbers are those of the T028 subsection (CI run 49089033236, head `332be45a`).

| Criterion (research D-7, item 1) | Measured | Result |
|---|---|---|
| No class takes more than about a third of the run | Largest class `RepositoryImportTest` 242.4 s of a unit phase of about 14:20 (860 s): 28 %; of the Windows Maven time of 16:50 (1010 s): 24 % | met (below 33 %) |
| The forks end within a few minutes of each other | Fork end times 09:03:24 (unit-3680), 09:03:28 (unit-3824), 09:03:29 (unit-5156); spread 5 s. Fork class-time sums 846, 850 and 851 s | met (5 s against a few minutes) |

Per-fork end times (Windows, 14:19 to 14:23 after the start of `default-test` at 08:49:06): unit-3680 at 09:03:24 (last class `WiringHomeLocationsTest`), unit-3824 at 09:03:28 (`WiringAuditTest`), unit-5156 at 09:03:29 (`WiringE2eTest`).

**Decision: no change.** Both criteria of D-7 item 1 are met, so item 2 (`runOrder` `balanced` with a committed statistics file) does not apply. The fork count stays as it is (FR-007). `pom.xml` and `src/test/resources/` are untouched, no `surefire-run-order.txt` is added, and no further pull request run is needed (T029 asks for one only if the order changed, read as in T028).


### SC-003 and success criteria on the pull request run (T030)

Run: CI run 49089033236 of pull request #133 (head `332be45a`), job `build` (Linux), same run as the T028 subsection. No further pull request run was read (T029: order unchanged).

| Item | Value |
|---|---|
| SC-003 limit | 10:50 min |
| Baseline (spec) | 9:28 min and 9:51 min |
| Linux Maven `Total time`, run 49089033236 | 10:14 min |
| Margin | 36 s under the limit; 46 s above the 9:28 baseline, 23 s above 9:51 |
| Verdict | **met** |

Reading: the Linux time is within the limit. It is inside the 08:29 to 10:49 spread seen on Linux for the same or unchanged test code (A 08:29, B 09:42, C 10:49, `main` 08:39), so the 10:14 is no sign of a trend either way; no Linux gain or loss is claimed.

#### Success criteria on the pull request run

| Criterion | Result | Value | Limit | Source |
|---|---|---|---|---|
| SC-001 Windows Maven time | **missed** | 16:50 min | 12:00 min | T028, Windows job `windows` |
| SC-002 slowest Windows class | **missed** | `RepositoryImportTest` 242.4 s | 180 s | T028, "Windows classes" |
| SC-003 Linux Maven time | **met** | 10:14 min | 10:50 min | this subsection |
| SC-004 tests run and skipped | **met** | same count as re-read baseline, no more skipped, 0 failures | equal to baseline | T028, "Tests run and skipped" |
| SC-005 class decision table | **met** | 57 rows, all decisions checked against the code | table lists every class | T027 |

SC-001 to SC-004 are read again on the first `main` run after the merge (T031).
