# Implementation record — feature 029

## Baseline (T001)

- Branch `claude/029-imc-66-mandate-a`, commit f911195d (`main` at 70fccd39 plus the handoff of IMC-66; no source change), 2026-12-26.
- `mvn -B -ntp clean verify` with Temurin 21 on macOS: BUILD SUCCESS, 12:14 min.

| Run | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| surefire default-test | 11899 | 0 | 0 | 62 |
| surefire serial-tests | 18 | 0 | 0 | 0 |
| failsafe integration-test | 4 | 0 | 0 | 0 |
| **Total** | **11921** | 0 | 0 | 62 |

- Python tests (`python3 -I -m unittest discover -s tools/tests`): 441, OK.

## FR-003 (T005)

- Test `V81ImportArchivesTest.aSentKeyStoreAndItsPlaceholderAreEqualForANewModule`, run before any production change of T005.
- Command: `mvn -B -ntp -q test -Dtest='V81ImportArchivesTest' -Dsurefire.failIfNoSpecifiedTests=false` (Temurin 21).
- Commit: 47e046a6 (T004) plus the new test, 2026-12-27.
- Result: green (class: 24 run, 0 failures, 0 errors). FR-003 holds today; no production change for keystores (research D-4).

## Mutation check of NewModuleRewrite (T007)

- Each condition removed on its own, then `mvn -B -ntp -q test -Dtest='ImportNewModuleTest,NewModuleRewriteTest,V81ImportArchivesTest'` (Temurin 21), then the class restored; `git diff --stat -- src/main` is empty afterwards.
- A first pass over T003 to T006 tests plus the T007 import tests left eleven mutants green. Eight of them got a case in `NewModuleRewriteTest`; they were run again and turn red. The other three are redundant.

| Condition removed | Tests that turned red |
|---|---|
| sent file missing (`sent == null`) | none: redundant (1) |
| re-exported file missing (`server == null`) | none: redundant (1) |
| unreadable XML or foreign path is caught | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged; NewModuleRewriteTest.anythingElseComesBackUnchanged |
| workflow name removed in `index.xml` only | NewModuleRewriteTest.anythingElseComesBackUnchanged |
| encryption removed in `module.xml` only | NewModuleRewriteTest.anythingElseComesBackUnchanged (case added in T007) |
| unchanged file comes back as `server` itself | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged; NewModuleRewriteTest.anythingElseComesBackUnchanged |
| no `WorkflowName` sent, not even empty | NewModuleRewriteTest.anythingElseComesBackUnchanged; ImportNewModuleTest.aNewPasswordThatComesBackEncryptedIsVerified; ImportNewModuleTest.aNewKeystoreThatComesBackAsItsPlaceholderIsVerified |
| exactly one `WorkflowName` in the re-export | NewModuleRewriteTest.anythingElseComesBackUnchanged |
| name check as a whole (`namesOneOf`) | NewModuleRewriteTest.anythingElseComesBackUnchanged; ImportNewModuleTest.aNameOfNoWorkflowFails; ImportNewModuleTest.aWorkflowOfTheImportThatDoesNotUseTheModuleFails; ImportNewModuleTest.aWorkflowThatIsNotImportedFails |
| name element is unqualified | NewModuleRewriteTest.anythingElseComesBackUnchanged |
| name element has no attribute | NewModuleRewriteTest.anythingElseComesBackUnchanged |
| name element holds text only | NewModuleRewriteTest.anythingElseComesBackUnchanged |
| name is a using workflow | NewModuleRewriteTest.anythingElseComesBackUnchanged; the three ImportNewModuleTest. tests of the row `namesOneOf` |
| a partner exists at the position | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| partner has the same element name | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged (case added in T007) |
| only `Property` elements are compared, others walked | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged (case added in T007) |
| sent property is unqualified | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged (case added in T007) |
| re-exported property is unqualified | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| same property name on both sides | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| sent `type="Password"` | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged; ImportNewModuleTest.anyOtherDifferenceBesideTheAcceptedChangesFails (encrypted on the keystore) |
| sent without `encrypted` | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| sent property has no child elements | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged (case added in T007) |
| sent value not empty | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| sent value is stripped before that check | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| sent value is no placeholder | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| sent value is no `@file:` reference | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| re-export has `encrypted="true"` | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged; ImportNewModuleTest.anyOtherDifferenceBesideTheAcceptedChangesFails (encrypted with another value) |
| re-export property has no child elements | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged (case added in T007) |
| re-export shows the placeholder of this path | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |
| removed attribute is `encrypted` only | NewModuleRewriteTest.theAttributeThatEncryptsANewPasswordIsRemovedFromTheReExport; NewModuleRewriteTest.theAttributeIsRemovedFromANestedPassword; five verify tests of ImportNewModuleTest |
| removed attribute has no namespace | NewModuleRewriteTest.anAttributeNamedEncryptedInAnotherNamespaceStays (added in T007) |
| element is unqualified: no prefix | none: redundant (2) |
| element is unqualified: no namespace | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged (case added in T007) |
| element is unqualified: no namespace declaration | NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged |

1. Without the `null` guard, `XmlTree.parse(null)` throws, the `catch` returns `server`, so the result is the same. The guard states the case without an exception.
2. XML namespaces allow a prefix only with a non-empty namespace URI, so the namespace check refuses every prefixed element as well.

## Mutation check of the newModules gate (T008)

- One mutant of `application/ImportService.java` at a time, then `mvn -B -ntp -q test -Dtest='ImportNewModuleTest,V81ReleaseArchivesTest'` (Temurin 21), then the class restored; `git diff --stat -- src/main` is empty afterwards.

| Mutant | Tests that turned red |
|---|---|
| map filled for every module (the `MODIFIED` filter removed) | ImportNewModuleTest.anExportedModuleThatComesBackWithAnAddedNameFails; ImportNewModuleTest.anExportedModuleWhosePasswordComesBackEncryptedFails |
| `restore_backup`: map filled for every module of its change set | the two tests of the row above; ImportNewModuleTest.aRestoreWhoseReExportShowsTheAdditionsFails |
| `restore_backup`: `newModules(changes)` passed to the plan | none: equivalent (1) |
| `set_active`: `newModules(changes)` passed to the plan | none: equivalent (2) |
| every workflow of the workspace that uses the module | ImportNewModuleTest.aWorkflowThatIsNotImportedFails; ImportNewModuleTest.anAddedNameOfAModuleSentAloneFails (used on the server) |
| every workflow of the workspace | ImportNewModuleTest.aWorkflowOfTheImportThatDoesNotUseTheModuleFails; ImportNewModuleTest.newConnectorsNamedAfterEachOthersWorkflowFail; ImportNewModuleTest.aWorkflowThatIsNotImportedFails; ImportNewModuleTest.anAddedNameOfAModuleSentAloneFails (both cases) |

1. A restore changes only artifacts that existed before the referenced call, so its change set holds no new module and the map stays empty.
2. The change set of `set_active` holds one workflow and no module, and the map is read for modules only. No test can turn red for this call, with any content of the map.

Deviation from the wording of T008: the task line expects that `set_active` with O1 or O2 additions in the re-export
"fails as today". `set_active` sends and compares no module, so such a call ends `EXECUTED`, before and after this
feature. `setActiveSendsNoModuleWhoseAdditionsItCouldAccept` asserts that. FR-005 (accept no more than before) holds.

## Mandate A gate (T010)

- Commit 9af30c74 (T001 to T009), 2026-12-27. `mvn -B -ntp clean verify` with Temurin 21 on macOS: BUILD SUCCESS, 10:37 min.

| Run | Baseline | Gate | Failures | Errors | Skipped |
|---|---|---|---|---|---|
| surefire default-test | 11899 | 11973 | 0 | 0 | 62 |
| surefire serial-tests | 18 | 18 | 0 | 0 | 0 |
| failsafe integration-test | 4 | 4 | 0 | 0 | 0 |
| **Total** | **11921** | **11995** | 0 | 0 | 62 |

- The 74 more tests are the new ones: `ImportNewModuleTest` 56, `NewModuleRewriteTest` 7, `ImportVerifyDocsTest` 6,
  `V81ImportArchivesTest` 4, `V81ReleaseArchivesTest` 1.
- Python tests (`python3 -I -m unittest discover -s tools/tests`): 441, OK.
- No existing test changed (SC-004): `git diff 70fccd39 9af30c74 -- src/test` removes no line of an existing test class; the
  three removed lines are in the fake `FakeInubit`, whose new behaviour is off by default.
- Not run here: the Windows job of the CI (CI waived, decisions/0028).

### Quickstart

All rows ran in the build above; class results: `ImportNewModuleTest` 56/56, `NewModuleRewriteTest` 7/7,
`V81ImportArchivesTest` 25/25, `V81ReleaseArchivesTest` 23/23, `ImportVerifyDocsTest` 6/6.

| # | Tests | Result |
|---|---|---|
| V-1 | `NewModuleRewriteTest`, `V81ImportArchivesTest` | pass |
| V-2 | `aNewModuleThatComesBackWithTheNameOfItsWorkflowIsVerified` (sc. 1); `aNameOfNoWorkflowFails`, `aWorkflowOfTheImportThatDoesNotUseTheModuleFails`, `aWorkflowThatIsNotImportedFails` (sc. 2); `aSentNameThatComesBackDifferentFails`, `aSentNameThatComesBackMissingFails`, `aSentEmptyNameElementThatComesBackFilledFails` (sc. 3); `anExportedModuleThatComesBackWithAnAddedNameFails` (sc. 4) | pass |
| V-3 | `aNewPasswordThatComesBackEncryptedIsVerified`, `aNewKeystoreThatComesBackAsItsPlaceholderIsVerified`, `aNewConnectorWithAllThreeChangesVerifiesInOneCall`, `afterTheImportTheWorkspaceHoldsTheRenderingOfTheServer` | pass |
| V-4 | `aRetryWithAnIdenticalWorkflowVerifiesTheNameOfThatWorkflow`, `aRetryThatSendsTheWorkflowAgainVerifiesAllThreeChanges`, `aRetryWithAnIdenticalWorkflowVerifiesAllThreeChanges` | pass |
| V-5 | `anExportedModuleThatComesBackWithAnAddedNameFails`, `anExportedModuleWhosePasswordComesBackEncryptedFails` | pass |
| V-6 | `anyOtherDifferenceBesideTheAcceptedChangesFails`, `encryptedAddedToAPasswordThatWasSentEmptyFails`, `aReExportWithoutTheModuleFileOfTheNewModuleFails`, `aReExportWithoutTheIndexEntryOfTheNewModuleFails`, `aRetryWithAFurtherDifferenceRestoresTheModuleThatWasLeftOnTheServer` | pass |
| V-6a | `V81ReleaseArchivesTest.theAdditionsOfAnImportToANewModuleStayDifferencesOfADeployment` | pass |
| V-7 | `anUnconfirmedImportWithAcceptedChangesOnlyIsExecutedWithAWarning`, `anUnconfirmedImportWithAFurtherDifferenceFailsAtImport` | pass |
| V-11 | `ImportVerifyDocsTest`, first three statements of contracts §4 (the one on reports belongs to mandate B) | pass |
| V-12 | full suite, no existing test changed | pass |

### Requirements

Test methods without a class name are in `ImportNewModuleTest`.

| Requirement | Tests |
|---|---|
| FR-001 | V-2 and V-4 rows; `NewModuleRewriteTest.theNameOfAUsingWorkflowIsRemovedFromTheReExport`, `V81ImportArchivesTest.theAddedWorkflowNameOfANewModuleIsAccepted`, `eachNewConnectorIsVerifiedWithTheNameOfItsOwnWorkflow`; negative edge cases: `anAddedNameOfAModuleSentAloneFails`, `newConnectorsNamedAfterEachOthersWorkflowFail` |
| FR-002 | `aNewPasswordThatComesBackEncryptedIsVerified`, `NewModuleRewriteTest.theAttributeThatEncryptsANewPasswordIsRemovedFromTheReExport`, `NewModuleRewriteTest.theAttributeIsRemovedFromANestedPassword` |
| FR-003 | `V81ImportArchivesTest.aSentKeyStoreAndItsPlaceholderAreEqualForANewModule` (green before any change), `aNewKeystoreThatComesBackAsItsPlaceholderIsVerified` |
| FR-004 | V-6 row; `NewModuleRewriteTest.anythingElseComesBackUnchanged`, `NewModuleRewriteTest.anyOtherEncryptedPropertyComesBackUnchanged`, `V81ImportArchivesTest.besideTheAddedWorkflowNameADifferenceStaysOne`; both mutation checks |
| FR-005 | V-5 and V-6a rows; `setActiveSendsNoModuleWhoseAdditionsItCouldAccept`, `aRestoreWhoseReExportShowsTheAdditionsFails`, `theRollbackCheckCountsAnAddedName`, `aModuleOnTheServerIsIdenticalOnlyWithoutTheAdditions`, `aConfirmationCodeHoldsOnlyWhileTheServerAddsNothing`, `V81ImportArchivesTest.theDefaultForNewModulesAcceptsNothingMoreThanImportedAs`. `check_artifacts` needs no test: `importedNewAs` has one call site (`ImportService.verify`), and only `import_artifacts` fills the map of new modules |
| FR-006 (US1 to US3) | new on the server: V-2, V-3; left by a failed import: V-4, `aRetryWithAFurtherDifferenceRestoresTheModuleThatWasLeftOnTheServer` |
| FR-010 (without reports) | `ImportVerifyDocsTest` |
| FR-011 | values generated in `ImportHarness.writeNewConnector` and in the tests; `NoCustomerIdentifiersTest` |
| FR-012 | every test of V-2 (sc. 2 to 4), V-5 and V-6; with the code of feature 028: V-7 |

# Mandate B (IMC-67)

## Details that differ from the wording of the research

- D-7: the predicate of `SecretPaths` has a fourth argument, `holdsProperties`. A property that is marked only by its place below
  `xslt.sourceVariables` and holds properties itself is not replaced as a whole: the properties below it are marked themselves,
  and their names stay readable (FR-008). A password variable without a `DefaultValue` element counts as marked and empty.
- D-7: an `@file:` text is a reference only where an import resolves it (a property without child elements directly below the root
  of a `module.xml`). Elsewhere it is an ordinary value and is masked.
- D-9, further residual risk: a secret that begins or ends with a part of an XML reference which the neighbouring text completes is
  not found as a copy (T012, round 1).

## Leak found by the leak tests (T020)

The shown sides of an exported artifact hold placeholders, so the mask did not know the values behind them: a copy of such a secret
in a plain place was shown (FR-013). `aFailedActivationShowsNoSecret` and `aFailedRestoreShowsNoSecret` were red for this.

Fix. This widens the signature and D-9 ("all files given to `reportMask`"); `data-model.md` and `research.md` still show the old form.

- The port has one method, `ImportArchivePort.reportMask(SortedMap<String, byte[]> sent, SortedMap<String, byte[]> server,
  List<byte[]> archives)`. The two-argument method is gone. The default leaves every content out (D-6).
- `archives` are the unredacted export ZIPs: the re-exports and, if one was built, the archive sent. `VerifyReportMask` reads
  values from them and shows nothing of them. An unreadable archive fails the mask.
- From each archive the mask takes the values at (a) the places that are secret by the plain `SecretPaths` rules and (b) the
  places that are secret in the shown files (both sides) of the same artifact, matched by artifact kind, artifact name and
  property path (D-7). (b) covers a place that is secret only because the shown file holds a placeholder or a mark there
  (review round 1): `VerifyReportMaskTest.aValueAtAPlaceThatOnlyTheShown{Workflow,Module}MarksAsSecretIsMaskedInItsCopies`.

Residual risk: a value that only an archive holds is not found if it is the decoded content of a secret `InternalDocument`, or
if it stands at an artifact or property path that neither the plain rules nor the shown files of that artifact mark as secret
(for example an archive artifact whose name differs from that of its shown files).

## Mutation check of the leak tests (T020)

Run: `ImportSecretLeakTest`, for the archive mutants also `VerifyReportMaskTest`; one mutant at a time, restored afterwards.

| Mutant | Tests that turned red |
|---|---|
| report built from the raw bytes (`VerifyReportMask.file` returns both files as they are) | ImportSecretLeakTest.aFailedImportOfANewConnectorShowsNoSecret; aFailedActivationShowsNoSecret; aFailedRestoreShowsNoSecret |
| `SecretCopies` switched off (no match is replaced) | the same three |
| the archives not read for secret values | ImportSecretLeakTest.aFailedActivationShowsNoSecret; aFailedRestoreShowsNoSecret; VerifyReportMaskTest: the three archive copy tests and anUnreadableArchiveFailsTheMaskSoThatNothingIsShown |
| no walk of the modules of an archive by the plain rules | VerifyReportMaskTest.aSecretOfAModuleArchiveIsMaskedWhereItIsCopiedIntoAPlainProperty |
| the places of the shown files not collected from the archives | VerifyReportMaskTest.aValueAtAPlaceThatOnlyTheShownModuleMarksAsSecretIsMaskedInItsCopies; aValueAtAPlaceThatOnlyTheShownWorkflowMarksAsSecretIsMaskedInItsCopies |

## Changed existing assertions (SC-004)

None. The calls of `reportMask` in existing tests got the third argument; no expected value changed.
