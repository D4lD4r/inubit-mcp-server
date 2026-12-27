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

None. The calls of `reportMask` in tests that were added earlier in this mandate got the third argument; no expected value changed.
See also "Existing tests" in the gate section.

## Mandate B gate (T022)

- Commit c0b5b77a (T011 to T021), 2026-12-27. `mvn -B -ntp clean verify` with Temurin 21 on macOS: BUILD SUCCESS, 11:07 min.

| Run | Mandate A gate | Gate | Failures | Errors | Skipped |
|---|---|---|---|---|---|
| surefire default-test | 11973 | 12525 | 0 | 0 | 62 |
| surefire serial-tests | 18 | 18 | 0 | 0 | 0 |
| failsafe integration-test | 4 | 4 | 0 | 0 | 0 |
| **Total** | **11995** | **12547** | 0 | 0 | 62 |

- Python tests (`python3 -I -m unittest discover -s tools/tests`): 441, OK.
- Of the 552 more tests, 222 are in the classes this mandate added or extended. The base of this branch (d4ac465d) also
  holds changes of `main` that the gate of mandate A did not (among them feature 022, #150). The other 330 were not
  counted per source; no build of d4ac465d ran here.

| Class | New | In the class |
|---|---|---|
| `VerifyReportMaskTest` (new) | 124 | 124 |
| `SecretCopiesTest` (new) | 29 | 29 |
| `ImportVerifyReportTest` (new) | 26 | 26 |
| `SecretPathsTest` (new) | 18 | 18 |
| `VerifyReportTest` (new) | 12 | 12 |
| `ImportVerifyDocsTest` | 8 | 14 |
| `ImportSecretLeakTest` | 4 | 9 |
| `V81ImportArchivesTest` | 1 | 26 |

- Existing tests (SC-004, `git diff d4ac465d -- src/test`): no expected value changed and no test was removed. The only
  removed lines are in `ImportVerifyDocsTest`: `theChangelogNamesTheFix` now reads the CHANGELOG section through the
  helper `unreleasedChanges()`, with the same assertion. The fake port in `ImportProtocolMissingTest` delegates the new
  `reportMask`. `V81ImportArchivesTest` and `ImportSecretLeakTest` only gained lines.

### Quickstart

All rows ran in the build above.

| # | Tests | Result |
|---|---|---|
| V-8 | `SecretPathsTest`, `VerifyReportMaskTest`, `SecretCopiesTest` (per scenario below). Placeholder on one side only, with the masked place as the only difference: `VerifyReportMaskTest.theNoteNamesThePropertyIfTheMaskedPlaceIsTheOnlyDifference`. Difference on a later line of a value: `VerifyReportMaskTest.aPropertyWhoseLaterLineDiffersIsNamedByANote`, `VerifyReportMaskTest.aVariableDefaultThatDiffersIsNamedByANote` | pass |
| V-9 | `ImportVerifyReportTest`; `ImportSecretLeakTest.aFailedImportOfANewConnectorShowsNoSecret` (with and without protocol; report, result, log and audit) | pass |
| V-10 | `set_active` and `restore_backup`: `ImportSecretLeakTest.aFailedActivationShowsNoSecret`, `ImportSecretLeakTest.aFailedRestoreShowsNoSecret` (the quickstart names `ImportVerifyReportTest` for this row; these two calls are tested in `ImportSecretLeakTest`). Repository files: `ImportVerifyReportTest.aCopyOfASentSecretInARepositoryFileIsMasked`, `aCopyOverSeveralLinesInARepositoryFileIsMasked`, `aRepositoryFileThatDiffersOnlyInAMaskedCopyHasNoLineDiff`, `aRepositoryDifferenceWithoutASecretIsShownAsItIs`, `aFailingMaskLeavesARepositoryFileOutAndKeepsTheVerdict` | pass |
| V-11 | `ImportVerifyDocsTest`: the four statements of contracts §4, and what contracts §2 and §3 show | pass |
| V-12 | full suite; see "Existing tests" above | pass |

### User Story 4

| Scenario | On file level | Whole call |
|---|---|---|
| 1 plain secrets are placeholders | `VerifyReportMaskTest.aPlainPasswordAndKeyStoreOfBothSidesAreShownAsPlaceholders`, `aPasswordLiteralAndVariableDefaultAreShownAsPlaceholders` | `ImportVerifyReportTest.aDifferingPlainPropertyIsNamedAndTheNewSecretsAreNotShown` |
| 2 file, lines and property stay named | `VerifyReportMaskTest.theDifferingPlainPropertyStaysReadableWithItsName`, `VerifyReportTest.aBlockHasTheShownSizesTheLineDiffAndTheNotes` | `ImportVerifyReportTest.aDifferingPlainPropertyIsNamedAndTheNewSecretsAreNotShown`, `aLaterLineOfAPlainValueIsNamed`, `aLaterLineOfAVariableDefaultIsNamed` |
| 3 plain value of the re-export at a secret position | `VerifyReportMaskTest.aPlainValueOfTheServerAtASecretPositionIsNotShown` | `ImportVerifyReportTest.aSentPasswordThatComesBackAsAnotherPlainValueIsNamed` |
| 4 secret positions unknown | `VerifyReportMaskTest.aFileThatCannotBeReadOnOneSideIsLeftOutOnBoth`, `VerifyReportTest.contentLeftOutIsOnlyTheHeadingAndTheReason` | none with an unreadable file (gap 2) |
| 5 short or common password | `VerifyReportMaskTest.aShortPasswordIsMaskedAtItsPositionOnlyAndNamed` | none |
| 6 keystore over several lines | `VerifyReportMaskTest.noLineOfAKeyStoreOfSeveralLinesIsShown` | `ImportVerifyReportTest.aDifferingPlainPropertyIsNamedAndTheNewSecretsAreNotShown` (case with line breaks) |
| 7 copy with XML escapes in a plain property | `VerifyReportMaskTest.aCopyOfAPasswordInAPlainPropertyIsMaskedToo`, `SecretCopiesTest.anEscapedValueIsFoundAsPlainText`, `SecretCopiesTest.referencesInTheTextStandForTheirCharacter` | `ImportVerifyReportTest.theSecretOfOneFailingModuleIsMaskedInTheOtherOne` (copy without escapes) |
| 8 other or empty value is named | `VerifyReportMaskTest.anotherPlainOrAnEmptyValueOfTheServerIsNamedAsDifferent`, `theNoteOfASecretPositionFollowsTheStatesOfBothSides` | `ImportVerifyReportTest.aSentPasswordThatComesBackEmptyIsNamed`, `aSentPasswordThatComesBackAsAnotherPlainValueIsNamed` |
| 9 placeholder is not reported as different | `VerifyReportMaskTest.aSentPasswordThatComesBackAsItsPlaceholderGetsNoNote` | `ImportVerifyReportTest.aSentPasswordThatComesBackAsPlaceholderIsNotSaidToDiffer` |
| 10 document behind a secret `@file:` | `VerifyReportMaskTest.aDocumentWithAPrivateKeyIsLeftOutWhateverTheReExportShows`, `anInternalDocumentWithAKeyStoreIsLeftOutWhateverTheReExportShows`, `eachDocumentBehindASecretPositionIsNamedAlsoIfItIsEqual`, `everyStateWithADocumentReferenceAtASecretPosition` | only with a wrapped mask (gap 1): `ImportVerifyReportTest.anEqualSecretDocumentIsNamedAtTheEndAndNotCounted`, `anEqualSecretDocumentIsNamedIfOnlyARepositoryFileDiffers`, `anEqualSecretDocumentMakesNoReportWithoutADifference` |

### Requirements and success criteria

| ID | Tests |
|---|---|
| FR-001 to FR-005 | unchanged by this mandate: table "Requirements" of the Mandate A gate; the classes named there ran green again |
| FR-006 | mandate A part as in that table; a test per scenario of User Story 4: table above |
| FR-007 | User Story 4 scenarios 1, 3, 8, 9 and 10; `SecretPathsTest`; V-10 |
| FR-008 | User Story 4 scenario 2; `SecretCopiesTest.anElementNameAndAnAttributeNameStay`, `SecretCopiesTest.theValuesOfNameAndTypeStay`, `VerifyReportMaskTest.aMapBelowTheSourceVariablesKeepsTheNamesBelowIt` |
| FR-009 | User Story 4 scenario 4; `VerifyReportMaskTest.allDocumentsOfAModuleThatCannotBeReadAreLeftOut`, `VerifyReportTest.aFileTheMaskCannotShowIsLeftOutAndTheOthersAreShown`, `VerifyReportTest.aMaskThatCannotBeBuiltLeavesAllContentOutAndLogsTheClassOnly`, `V81ImportArchivesTest.theMaskOfThePortByDefaultLeavesEveryContentOut` |
| FR-010 | `ImportVerifyDocsTest` |
| FR-011 | secrets and keys generated in the tests; `NoCustomerIdentifiersTest` |
| FR-012 | mandate A tests; the report changes no verdict: `ImportVerifyReportTest.aFailingMaskLeavesTheContentOutAndKeepsTheVerdict`, `aFailingMaskDoesNotTouchAnImportWithoutADifference` |
| FR-013 | `SecretCopiesTest`; `VerifyReportMaskTest.aCopyInAnotherFileIsMasked`, `theContentOfASecretDocumentIsMaskedWhereItIsCopied`, `aSecretOfAModuleArchiveIsMaskedWhereItIsCopiedIntoAPlainProperty`; `ImportSecretLeakTest` |
| SC-001 | `ImportNewModuleTest.aNewConnectorWithAllThreeChangesVerifiesInOneCall` (V-3, V-4 of mandate A) |
| SC-002 | `ImportNewModuleTest` (V-2, V-5, V-6 of mandate A) |
| SC-003 | User Story 4 table; `ImportSecretLeakTest`; limits under "Residual risk" above |
| SC-004 | full suite green; see "Existing tests" above |
| SC-005 | **open until the release**: the owner decides on it, then the blocked module set is imported once as a first import and once as a retry |

A method without a class name belongs to the class named before it in the same cell.

### Gaps

1. User Story 4 scenario 10 has no whole-call test with the real mask. The three `ImportVerifyReportTest` cases replace
   `secretDocuments()` of the mask, and all three use an equal document. No whole call shows the block of a differing
   secret document. The real mask is tested on file level only (`VerifyReportMaskTest`).
2. Scenario 4 has no whole call with a file that cannot be parsed; whole calls cover a failing mask only
   (`ImportVerifyReportTest.aFailingMaskLeavesTheContentOutAndKeepsTheVerdict`).

No requirement is open because of them: FR-006 and quickstart V-8 ask for tests on file level here, T013 and T016 prescribe
them, and T018 prescribes the port double (review T022, round 1, which also ran scenario 10 as a whole call in a probe).

### Not run

- The Windows and Linux jobs of the CI (CI waived, decisions/0028).
- No import on a real server and no real StartCLI; SC-005 is open.
