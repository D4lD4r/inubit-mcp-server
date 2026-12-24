# Tasks: Imports of New Connector Modules with New Passwords and Keystores Verify

**Input**: Design documents from `specs/029-import-new-connector-verify/` (spec approved in review round
3, plan, research D-1…D-13, data-model, contracts/verify-report.md, quickstart)

**Tests**: mandatory (constitution Principle III): each implementation task starts with its failing test
in the same task, observed red, and every task ends with a green build. No test contacts INUBIT or a
real StartCLI.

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

**Mandates** (plan.md "Mandates"): **A** (IMC-66) = T001–T010 (phases 1–6), **B** (IMC-67) = T011–T019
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
  XML → today's result; the three-argument `importedAs` still says "different" for O1.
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
  difference: the module is restored to its state before the call. Mutation check, recorded in
  `specs/029-import-new-connector-verify/reviews/implementation.md`: with each condition of
  `NewModuleRewrite` removed once, at least one test turns red.
- [ ] T008 [US3] Tests in `application/ImportNewModuleTest.java` for the limits of the rule: scope
  `modules` with a new module (O2 accepted, an added name fails as FR-012, also if a workflow on the server
  uses the module); two new connector modules used by two workflows, each with the name of its own
  workflow (accepted) and with the names swapped (fails); missing protocol (feature 028) and timeout, each
  with accepted changes only (`EXECUTED` with its warning) and with one more difference (failure code as
  today); `set_active` and `restore_backup` whose re-export shows O1 or O2 additions fail as today;
  rollback check, preview, `existing`/`identical` and the confirmation code are the same with and without
  the additions of the server (FR-005).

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
  `adapter/archive/v81/SecretPaths.java` (research D-7): a package-private constructor with forced paths; a
  forced `Property`, literal or variable default is passed to the replacer whatever its type, name or
  length; one with child elements is replaced as a whole; every occurrence of the path counts. Without
  forced paths the walk gives the same result as before (existing `SecretRedactorTest`,
  `SecretValuesTest` unchanged).
- [ ] T012 [P] [US4] Tests first in new `adapter/archive/v81/SecretCopiesTest.java`, then
  `adapter/archive/v81/SecretCopies.java` per research D-9 and data-model.md `SecretCopies.values`. Cases:
  seven and eight characters; eight only with white space (not counted); escapes that make a short value
  look long; named, decimal and hexadecimal references; double escaping; line breaks and indentation in
  the text; two values that overlap; protected places (element name, attribute name, `name`, `type`,
  placeholder, `@file:`), also when a match runs over one; content that is no UTF-8; 5 MB of text with 20
  values within 5 s.
- [ ] T013 [US4] Tests first in new `adapter/archive/v81/VerifyReportMaskTest.java` and in
  `adapter/archive/v81/V81ImportArchivesTest.java`, then `domain/port/ReportMask.java` (data-model.md
  `ReportMask.Shown.sent`, `ReportMask.Shown.server`, `ReportMask.Shown.notes`,
  `ReportMask.Shown.leftOut`), `domain/port/ImportArchivePort.java` `reportMask` with its default "content
  left out", `adapter/archive/v81/VerifyReportMask.java` and its use in
  `adapter/archive/v81/V81ImportArchives.java` (research D-6 to D-9, contracts §2, §3). One test each: US4
  sc. 1 (plain password and keystore, variable default, literal); sc. 2 on file level; sc. 3 for a sent
  value, another value and a sent placeholder; sc. 4 for `module.xml`, `index.xml` and a workflow file,
  unreadable on the sent side and on the server side; sc. 5 (`true`, the property's own name); sc. 6;
  sc. 7; sc. 8 with another plain value and an empty one; sc. 9; a file missing on one side; the default
  mask of the port; `toString` without values.
- [ ] T014 [US4] Tests first in `adapter/archive/v81/VerifyReportMaskTest.java`, then
  `adapter/archive/v81/VerifyReportMask.java` for documents behind `@file:` (US4 sc. 10, research D-8,
  contracts §3): content left out on both sides with the document's file named; a reference that came back
  as placeholder gives its note (spec-r3, finding 1); a document behind a harmless property stays
  readable; all documents of a module whose `module.xml` is unreadable are left out; the content of a
  secret document counts for `SecretCopies`.
- [ ] T015 [US4] Tests first in new `application/VerifyReportTest.java` and
  `application/ImportVerifyReportTest.java`, then `application/VerifyReport.java` and
  `application/ImportService.java` `verify()` (`:1874`): one mask per verification over all files of the sent
  artifacts, both sides; blocks and notes per contracts §2, §3; the `=== ` headings stay, so the number of
  files in the failure message is the same. Whole calls: US4 sc. 1, 2, 8, 9 and the independent test of the
  story; two failing modules, the secret of one copied into the other. The port double in
  `application/ImportProtocolMissingTest.java` passes `reportMask` on; its assertions stay.
- [ ] T016 [US4] Tests first in `application/ImportVerifyReportTest.java`, then
  `application/RepositoryStep.java` `verify` (`:379`) with the mask (research D-10) and its call in
  `application/ImportService.java` (`:1432`): a repository file that differs and holds a copy of a sent
  secret, on one line and over several lines; a difference without a secret looks as before
  (`RepositoryImportTest`, `RepositoryRestoreTest` unchanged).
- [ ] T017 [US4] `security/ImportSecretLeakTest.java` and `application/ImportVerifyReportTest.java`: for
  `import_artifacts` (also with a missing protocol), `set_active` and `restore_backup` with a failed
  verification, no generated secret, no line of the keystore and no escaped form is in the result, the
  log, the audit or any file under `.reports/`; the differing file and property are named (SC-003).
  Existing assertions of plain secrets in a verify report are changed and listed in
  `specs/029-import-new-connector-verify/reviews/implementation.md` (SC-004).

**Checkpoint**: SC-003 holds.

---

## Phase 8: Documentation and gate (mandate B)

- [ ] T018 [P] Tests first in `mcp/tools/ImportVerifyDocsTest.java`, then `docs/tools.md` (paragraph on
  verify reports `:4143`, `import_artifacts`): placeholders instead of secrets, content left out, notes
  (contracts §2 to §4). `CHANGELOG.md` `[Unreleased]` entry, with the hint that reports written by older
  versions keep their content.
- [ ] T019 Mandate B gate: `mvn -B clean verify` and the Python tests green; quickstart V-8 … V-12 run and
  recorded in `specs/029-import-new-connector-verify/reviews/implementation.md`, with a table FR-001 …
  FR-013 and SC-001 … SC-004 → test; SC-005 is listed as open until the release.

---

## Dependencies & execution order

- Mandate A: T001 → T002 → T003 → T004 → T005 → T006 → T007 → T008; T009 after T006; T010 last.
- **Mandate B requires mandate A released** (shared `ImportService.java`, `ImportArchivePort.java`,
  `V81ImportArchives.java`, test support, docs).
- Mandate B: T011 ∥ T012 → T013 → T014 → T015 → T016 → T017; T018 after T015; T019 last.

## Parallel opportunities

```text
Mandate A:  T009 ∥ T007 / T008
Mandate B:  T011 ∥ T012;  T018 ∥ T016 / T017
```

## Scenario coverage

| Story | Scenarios → tasks |
|---|---|
| US1 | 1–5 → T004 (file level T003) |
| US2 | 1–6 → T006 (file level T005) |
| US3 | 1–5 → T007; Edge Cases → T008 |
| US4 | 1, 3–9 → T013; 2 → T013, T015; 10 → T014; whole calls → T015–T017 |

## Implementation strategy

1. **MVP = mandate A**: removes the blocker for new connector modules, with and without keys.
2. **Mandate B**: the report. It changes no verdict of the verification.
3. Each mandate is one PR; each task is one commit after its review.
