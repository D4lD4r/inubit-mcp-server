# Tasks: Imports of New Connector Modules with New Passwords and Keystores Verify

**Input**: Design documents from `specs/029-import-new-connector-verify/` (spec approved in review round
3, plan, research D-1…D-13, data-model, contracts/verify-report.md, quickstart)

**Tests**: mandatory (constitution Principle III): each task that changes production code starts with its
failing test in the same task, observed red, and every task ends with a green build. T006, T007 and T008
mostly add tests for behaviour that T003 to T005 built, so these tests are green from the start; the
mutation check in T007 and T008 proves that they can fail. T020 adds leak tests only and has a mutation
check of its own. No test contacts INUBIT or a real StartCLI.

**Build**: `mvn -B -q verify` (never two builds in parallel). Paths are relative to
`src/main/java/de/dadecker/inubit/mcp/` (main) and `src/test/java/de/dadecker/inubit/mcp/` (test) unless
they start with `src/`, `docs/`, `specs/` or `CHANGELOG.md`. Line numbers refer to `main` at bf831710.

**Secrets and names**: passwords and keystores are generated in the tests (FR-011); names follow the
fixtures (`Module-0100`, `Workflow-0001`, `jdoe`). No assertion message prints a secret value.

**"Fails as FR-012"** below means: `outcome` `FAILED`, `VERIFY_MISMATCH` at `verify`; artifacts that were on
the server are restored (`rollback` `SUCCEEDED`); created ones are in `createdNotRemoved`, and
`rollback` is `NOT_NEEDED` if the call only created artifacts.

**Reviews**: each task goes through the duo implementer → task-reviewer loop
(`/d4ld4r-speckit-duo:implement`); decisions go to `specs/029-import-new-connector-verify/reviews/`.

**Mandates** (plan.md "Mandates"): **A** (IMC-66) = T001–T010 (phases 1–6), **B** (IMC-67) = T011–T022
(phases 7–8), B requires A released. Each mandate is one PR.

## Format: `[ID] [P?] [Story] Description`

---

## Phase 1: Setup (mandate A)

- [ ] T001 Baseline: the build is green on the mandate branch; note commit and test count in
  `specs/029-import-new-connector-verify/reviews/implementation.md` ("Baseline").

## Phase 2: Foundational test support (mandate A, blocks every story)

- [ ] T002 `application/FakeInubit.java`: on import, in the way the spec's Context observed it, (a) add
  `<WorkflowName>` to the index entry of a connector module that has none, naming the workflow of the
  group that uses it (sent, or on the server already), and (b) add `encrypted="true"` to a
  `type="Password"` property with a value. Both are switched on by a new field and off by default, so
  every existing test stays unchanged. A second new field changes module and index entries of the next
  import (find and replace, like `tamperNextImport`, which reaches the workflow file only).
  `application/ImportHarness.java`: a helper that writes a new connector module (index without
  `<WorkflowName>`, `module.xml` with one plain property, one `type="Password"` and one
  `type="KeyStore"` property with generated values, optionally with line breaks in the keystore) and
  binds it to a workflow. Tests first: new `application/ImportNewModuleTest.java` asserts that the
  re-export of the fake shows O1, O2 and O3 exactly as in data-model.md "Accepted change".

---

## Phase 3: User Story 1 — a new connector module without its workflow name verifies (P1, mandate A)

**Goal**: O1 is accepted for new modules (FR-001). **Independent test**: quickstart V-2.

- [ ] T003 [US1] Tests first in new `adapter/archive/v81/NewModuleRewriteTest.java` and in
  `adapter/archive/v81/V81ImportArchivesTest.java`, then `adapter/archive/v81/NewModuleRewrite.java` for
  `index.xml` (research D-1) and `domain/port/ImportArchivePort.java` `importedNewAs` with its default,
  overridden in `adapter/archive/v81/V81ImportArchives.java` (data-model.md "`ImportArchivePort`").
  Cases: name of a using workflow → accepted; one of two using workflows → accepted; empty set, unknown
  name, sent name, sent empty element, two elements in the re-export, element in `module.xml`, unreadable
  XML, a file missing on the sent or on the server side (`null`) → today's result; the three-argument
  `importedAs` still says "different" for O1.
- [ ] T004 [US1] Tests first in `application/ImportNewModuleTest.java`, then
  `application/ImportService.java`: `Plan.newModules` (data-model.md `ImportService.Plan.newModules`),
  filled in `locked()` (`:515`) before sending per research D-3, empty in `activateLocked` and
  `restoreLocked`; `verify()` (`:1874`) uses `importedNewAs` for the files of a module in the map. Module
  without key material in all tests of this task. One test each: US1 sc. 1 (`EXECUTED`, no rollback);
  sc. 2 with a name of no workflow, with a workflow of the import that does not use the module, and with
  a workflow listed in `notImported`; sc. 3 with a sent name that comes back different, with a sent name
  that comes back missing, and with a sent empty element; sc. 4 (exported module); sc. 5 (failed first
  import as in `ImportRecoveryTest`, then a retry whose workflow is in `identical`). Sc. 2 to 4 fail as
  FR-012.

**Checkpoint**: connector modules without key material import in one call.

---

## Phase 4: User Story 2 — a new module with new passwords and keystores verifies (P1, mandate A)

**Goal**: O2 is accepted, O3 is proven (FR-002, FR-003). **Independent test**: quickstart V-3, V-4.

- [ ] T005 [US2] FR-003 first: a test in `adapter/archive/v81/V81ImportArchivesTest.java` that a sent
  `KeyStore` value and its placeholder are equal for `importedNewAs`, run before any other change of this
  task; note the result in `specs/029-import-new-connector-verify/reviews/implementation.md`. Then tests
  first in `adapter/archive/v81/NewModuleRewriteTest.java` and `adapter/archive/v81/NewModuleRewrite.java`
  for `module.xml` (research D-1). Cases: top-level and nested password → accepted; sent empty, sent
  placeholder, sent `@file:`, sent `encrypted="false"`, another `type`, `encrypted="false"` or `"TRUE"` in
  the re-export, a further attribute, the placeholder of another property → today's result; a password at
  a shifted position is not accepted; O1 rules do not apply to `module.xml` and the reverse.
- [ ] T006 [US2] Tests in `application/ImportNewModuleTest.java` for US2, one each: sc. 1; sc. 2; sc. 3
  (O1, O2 and O3 in one call, SC-001); sc. 4 (workspace files hold placeholders, `encrypted="true"` and
  `<WorkflowName>`; the history has no open change); sc. 5 with the workflow sent again and with the
  workflow identical and not sent, each for O1, O2 and O3 and without an export in between (FR-006);
  sc. 6 (exported module, fails as FR-012). Production change in `application/ImportService.java` only if a
  test shows the need; name it in the task review.

**Checkpoint**: SC-001 holds.

---

## Phase 5: User Story 3 — a real difference still fails and rolls back (P1, mandate A)

**Goal**: nothing but O1 to O3 is accepted (FR-004, FR-005, SC-002). **Independent test**: quickstart V-6.

- [ ] T007 [US3] Tests in `application/ImportNewModuleTest.java`: start from the accepted import of US2
  sc. 3 and change one thing in the re-export per test; each fails as FR-012. Sc. 1: a sent property is
  missing, a property was added, another plain value. Sc. 2: password missing, password empty, password
  with another `type`, and the same three for the keystore. Sc. 3: added `encrypted` on a plain property,
  on the keystore, and on a password that was sent empty. Sc. 4: `encrypted` with another value, a further
  added attribute. Sc. 5: retry of a module that a failed import left on the server, with one further
  difference: the module is restored to its state before the call. Also: the re-export lacks the
  `module.xml` or the `index.xml` of the new module (fails as FR-012, no unexpected failure). Mutation
  check, recorded in `specs/029-import-new-connector-verify/reviews/implementation.md`: with each condition
  of `NewModuleRewrite` removed once, at least one test turns red.
- [ ] T008 [US3] Tests in `application/ImportNewModuleTest.java` for the limits of the rule: scope
  `modules` with a new module (O2 accepted, an added name fails as FR-012, also if a workflow on the server
  uses the module); two new connector modules used by two workflows, each with the name of its own
  workflow (accepted) and with the names swapped (fails); missing protocol (feature 028) and timeout, each
  with accepted changes only (`EXECUTED` with its warning) and with one more difference (failure code as
  today); `set_active` and `restore_backup` whose re-export shows O1 or O2 additions fail as today;
  rollback check, preview, `existing`/`identical` and the confirmation code are the same with and without
  the additions of the server (FR-005). `deploy_release`: a test in
  `adapter/archive/v81/V81ReleaseArchivesTest.java` that `importedAs` of the release port still reports O1
  and O2 as differences. `check_artifacts` needs no test: `ArtifactCheckService` uses neither the
  import nor the release archive port and compares no file with a re-export. Mutation check of the `newModules` gate in `application/ImportService.java`,
  recorded like that of T007: with the map filled for every module, for `set_active` and `restore_backup`,
  or with every workflow of the workspace, at least one test turns red each time.

**Checkpoint**: SC-002 holds.

---

## Phase 6: Documentation and gate (mandate A)

- [ ] T009 [P] Tests first in new `mcp/tools/ImportVerifyDocsTest.java`, then `docs/tools.md`
  (`import_artifacts`, "New, but on the node already" `:4202`; verification step 9 `:4035`): contracts §4
  without the sentence on reports. `CHANGELOG.md` `[Unreleased]` Fixed entry. Tool descriptions stay
  unchanged (research D-11).
- [ ] T010 Mandate A gate: `mvn -B clean verify` and the Python tests green; test count ≥ baseline plus
  the new tests; no existing test changed (SC-004); quickstart V-1 … V-7, V-11 (first three statements),
  V-12 run and recorded in `specs/029-import-new-connector-verify/reviews/implementation.md`, with a table
  FR-001 … FR-006, FR-010 … FR-012 → test.

**Checkpoint (end of mandate A)**: the blocked import works; reports are as before.

---

## Phase 7: User Story 4 — a verify report shows no secrets (P2, mandate B)

**Goal**: FR-007, FR-008, FR-009, FR-013. **Independent test**: quickstart V-8, V-9.

- [ ] T011 [US4] Tests first in new `adapter/archive/v81/SecretPathsTest.java`, then
  `adapter/archive/v81/SecretPaths.java` (research D-7): a package-private constructor with a predicate on
  path, value and "marked". The walk asks it before its own rules for every `Property`, literal and variable
  default. Cases: a forced place is passed to the replacer whatever its type, name or length, also a demultiplexer
  property and an empty value; one with child elements is replaced as a whole; every occurrence of the
  path counts; a predicate on the value finds a placeholder in a property of a harmless type and name;
  "marked" is true for each mark of D-7 rule 4 and false for a harmless place, each also with an empty value.
  With the existing constructor the walk gives the same result as before (existing `SecretRedactorTest`,
  `SecretValuesTest` unchanged).
- [ ] T012 [P] [US4] Tests first in new `adapter/archive/v81/SecretCopiesTest.java`, then
  `adapter/archive/v81/SecretCopies.java` per research D-9 and data-model.md `SecretCopies.values`. Cases:
  seven and eight characters; eight only with white space (not counted); escapes that make a short value
  look long; named, decimal and hexadecimal references; double escaping; line breaks and indentation in
  the text; two values that overlap; protected places (element name, attribute name, `name`, `type`,
  placeholder, `@file:`), also when a match runs over one; content that is no UTF-8; 5 MB of text with 20
  values within 5 s.
- [ ] T013 [US4] The mask with its secret positions. Tests first in new
  `adapter/archive/v81/VerifyReportMaskTest.java` and in `adapter/archive/v81/V81ImportArchivesTest.java`,
  then `domain/port/ReportMask.java` (data-model.md `ReportMask`, `ReportMask.Shown`),
  `domain/port/ImportArchivePort.java` `reportMask` with its default,
  `adapter/archive/v81/VerifyReportMask.java` and its use in `adapter/archive/v81/V81ImportArchives.java`
  (research D-6, D-7, D-8 "Unreadable"; contracts §2). One test each:
  - US4 sc. 1: plain password and keystore, variable default, literal; sc. 2 on file level; sc. 6;
  - sc. 3 for a sent value, another value and a sent placeholder; among them a sent `${secret:N}` in a
    property whose type and name look harmless, while the re-export shows a plain value there: the value
    is not shown (plan-r1, major finding, case 2);
  - the reverse: a plain value sent, a placeholder in the re-export, type and name harmless;
  - a property with child elements on one side only, with a secret below it on the other side;
  - a marked place sent empty whose re-export shows a plain value without the mark (plan-r3, first minor
    finding): the value is not shown. One case for each mark of D-7 rule 4 (`type="Password"`,
    `type="KeyStore"`, `encrypted="true"`, `InternalDocument` named like a keystore, a property below
    `xslt.sourceVariables`, a password literal, the default of a password variable), and the reverse side once;
  - sc. 4 for `module.xml`, `index.xml` and a workflow file, unreadable on the sent side and on the server
    side; a file missing on one side;
  - the default mask of the port: `file` and `other` give `leftOut` and no content; `toString` without values.
- [ ] T014 [US4] Notes and copies in the mask. Tests first in
  `adapter/archive/v81/VerifyReportMaskTest.java`, then `adapter/archive/v81/VerifyReportMask.java`
  (research D-8 "Value differs", "Server shows a placeholder", "Masked copy", D-9; contracts §3). One test
  each:
  - US4 sc. 5 (`true`, the property's own name); sc. 7; sc. 8 with another plain value and with an empty
    one; sc. 9; a sent placeholder whose re-export shows a plain value gives the note "value differs"
    (plan-r1, case 2);
  - the masked place is the **only** difference of the file (plan-r2, major finding): value changed, value
    emptied → "value differs"; sent empty and placeholder in the re-export, plain value in a
    harmless-looking property and placeholder in the re-export → "the server shows a placeholder", and not
    "differs". Each asserts that the shown renderings are equal and that the note names the property;
  - a parameterized test over every row of the table in data-model.md "Secret position" that has no
    `@file:`, also with child elements on one side and with a path that occurs twice;
  - a plain property that differs only inside a masked copy gives the note "masked copy";
  - `other`: a copy is masked, content without a copy comes back byte for byte, a missing side stays
    missing.
- [ ] T015 [US4] The note "lines belong to it". Tests first in `adapter/archive/v81/VerifyReportMaskTest.java`,
  then `adapter/archive/v81/VerifyReportMask.java` (research D-8 "Lines belong to it", contracts §3). One test
  each:
  - the name of a differing place does not stand on the lines that differ (plan-r3, major finding): a plain
    property with a value of several lines of which only a later one differs, once without a masked copy and
    once with a masked copy on an equal line of the same value; the same for a property below a map and for a
    demultiplexer property; an assignment whose `literal`, embedded stylesheet or source variable differs;
    the default value of a variable that differs, or that only one side has. Each gives the note "lines
    belong to it" with the path, and each asserts that no line that differs holds the name;
  - no such note: a value on one line that differs, a value of several lines that is equal, and a map of
    which only a property below it differs (that property is named, the map is not).
- [ ] T016 [US4] Tests first in `adapter/archive/v81/VerifyReportMaskTest.java`, then
  `adapter/archive/v81/VerifyReportMask.java` for documents behind `@file:` (US4 sc. 10, research D-8,
  contracts §3): content left out on both sides with the document's file named; a reference that came back
  as placeholder gives its note (spec-r3, finding 1); a document behind a harmless property stays
  readable; all documents of a module whose `module.xml` is unreadable are left out; the content of a
  secret document counts for `SecretCopies`. Further cases: an `XmlDocument` property with a harmless name
  refers to a document that holds a PEM private key (generated), and the re-export shows the placeholder,
  or lacks the property: the document is left out both times (plan-r1, major finding, case 1); the same
  for an `InternalDocument` with a keystore; a document that neither `module.xml` refers to is left out;
  `secretDocuments` names each document behind a secret position with its reason, also if it is equal on both
  sides, and no document behind a harmless property. A parameterized test over every row of the state table in
  data-model.md with `@file:` (plan-r3, second minor finding): plain value, empty value or placeholder sent and
  a reference in the re-export; the same reference; a reference that comes back as placeholder, as another
  reference, as a plain value, as an empty value or with child elements; a reference on one side only.
- [ ] T017 [US4] The report from the mask. Tests first in new `application/VerifyReportTest.java` and
  `application/ImportVerifyReportTest.java`, then `application/VerifyReport.java` and
  `application/ImportService.java` `verify()` (`:1874`): one mask per verification over all files of the sent
  artifacts, both sides, built only when the first difference is found (research D-6); blocks
  and notes per contracts §2, §3; equal shown renderings give no line diff, all notes of the `Shown`, and the
  note "equal" last; the `=== ` headings stay, so the number of files in the failure message is the same. The
  port double in `application/ImportProtocolMissingTest.java` passes `reportMask` on; its assertions stay. Whole
  calls, each with `VERIFY_MISMATCH`, the property named in the report and no secret value in it:
  - US4 sc. 1 and 2, and the independent test of the story;
  - a port double whose `reportMask`, or the `file` of its mask, throws: with a difference the verdict and the
    rollback are the same and the content is left out; without a difference the import is `EXECUTED`;
  - only a later line of a plain value of several lines differs (plan-r3, major finding), once without and
    once with a masked copy of a sent secret in the same value; the same for the default value of a variable in
    the workflow file;
  - the masked place is the only difference (plan-r2, major finding), with differences that the redaction of
    the export lets through: a sent password comes back empty; a sent PEM private key (generated) in a
    harmless-looking property comes back as another harmless text; a password sent empty comes back with a
    value (placeholder in the re-export); a plain value in a harmless-looking property comes back as a private
    key (placeholder in the re-export).
- [ ] T018 [US4] Documents at the end of the report, and the remaining whole calls. Tests first in
  `application/VerifyReportTest.java` and `application/ImportVerifyReportTest.java`, then
  `application/VerifyReport.java` and the place in `application/ImportService.java` that writes the report
  (`:1444`; research D-8 "Equal document", contracts §3).
  A document behind a secret position that is equal on both sides (plan-r2, minor finding), with a port double
  whose `secretDocuments` names it, because an export normally replaces such a reference: another file
  differs → the document is named by the line at the end, and the failure message counts only the differing
  files; only a repository file differs → the same; nothing differs → `EXECUTED` and no report. A document
  that has a block of its own gets no second line.
  Further whole calls: US4 sc. 8 and 9; two failing modules, the secret of one copied into the other.
- [ ] T019 [US4] Tests first in `application/ImportVerifyReportTest.java`, then
  `application/RepositoryStep.java` `verify` (`:379`) with `ReportMask.other` and `VerifyReport`
  (research D-10, contracts §2 "A repository file") and its call in `application/ImportService.java`
  (`:1432`): a repository file that differs and holds a copy of a sent secret, on one line and over
  several lines; a file whose sides differ only in the masked copy (note of §3, no line diff); a
  mask whose `other` throws leaves the content out and keeps the verdict; a difference without a secret looks as
  before (`RepositoryImportTest`, `RepositoryRestoreTest` unchanged).
- [ ] T020 [US4] `security/ImportSecretLeakTest.java` and `application/ImportVerifyReportTest.java`: for
  `import_artifacts` (also with a missing protocol), `set_active` and `restore_backup` with a failed
  verification, no generated secret, no line of the keystore and no escaped form is in the result, the
  log, the audit or any file under `.reports/`; the differing file and property are named (SC-003).
  Existing assertions of plain secrets in a verify report are changed and listed in
  `specs/029-import-new-connector-verify/reviews/implementation.md` (SC-004). Mutation check, recorded there
  too: with the report built from the raw bytes, and with `SecretCopies` switched off, the leak tests turn red.

**Checkpoint**: SC-003 holds.

---

## Phase 8: Documentation and gate (mandate B)

- [ ] T021 [P] Tests first in `mcp/tools/ImportVerifyDocsTest.java`, then `docs/tools.md` (paragraph on
  verify reports `:4143`, `import_artifacts`): placeholders instead of secrets, content left out, notes
  (contracts §2 to §4). `CHANGELOG.md` `[Unreleased]` entry, with the hint that reports written by older
  versions keep their content.
- [ ] T022 Mandate B gate: `mvn -B clean verify` and the Python tests green; quickstart V-8 … V-12 run and
  recorded in `specs/029-import-new-connector-verify/reviews/implementation.md`, with a table FR-001 …
  FR-013 and SC-001 … SC-004 → test; SC-005 is listed as open until the release.

---

## Dependencies & execution order

- Mandate A: T001 → T002 → T003 → T004 → T005 → T006 → T007 → T008; T009 after T006; T010 last.
- **Mandate B requires mandate A released** (shared `ImportService.java`, `ImportArchivePort.java`,
  `V81ImportArchives.java`, test support, docs).
- Mandate B: T011 ∥ T012 → T013 → T014 → T015 → T016 → T017 → T018 → T019 → T020; T021 after T018; T022 last.

## Parallel opportunities

```text
Mandate A:  T009 ∥ T007 / T008
Mandate B:  T011 ∥ T012;  T021 ∥ T019 / T020
```

## Scenario coverage

| Story | Scenarios → tasks |
|---|---|
| US1 | 1–5 → T004 (file level T003) |
| US2 | 1–6 → T006 (file level T005) |
| US3 | 1–5 → T007; Edge Cases → T008 |
| US4 | 1, 3, 4, 6 → T013; 5, 7, 8, 9 → T014; 2 → T013, T015, T017; 10 → T016, T018; whole calls → T017–T020 |

## Implementation strategy

1. **MVP = mandate A**: removes the blocker for new connector modules, with and without keys.
2. **Mandate B**: the report. It changes no verdict of the verification.
3. Each mandate is one PR; each task is one commit after its review.
