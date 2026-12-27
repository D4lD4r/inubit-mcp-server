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
