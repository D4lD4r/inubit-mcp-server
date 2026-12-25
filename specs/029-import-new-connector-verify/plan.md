# Implementation Plan: Imports of New Connector Modules with New Passwords and Keystores Verify

**Branch**: `029-import-new-connector-verify-plan` | **Date**: 2026-12-24 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/029-import-new-connector-verify/spec.md` (approved in spec
review round 3, merged at bf83171030665af11f017346071c34763fd6add1). Intent IMC-65, risk class high.

## Summary

`import_artifacts` accepts a closed list of three changes that INUBIT makes to new modules, and verify
reports no longer show secrets. No new tool, parameter, output field or error code.

- **Accepted changes** (research D-1, D-2, D-4): a new `NewModuleRewrite` takes the added
  `<WorkflowName>` and the added `encrypted="true"` off the re-exported file if they match the closed
  list; then today's comparison runs. The keystore case is expected to hold already.
- **Only new modules, only `import_artifacts`** (D-3): `ImportService.Plan` carries the new modules and
  the workflows of the import that use them. Only `import_artifacts` fills it, before sending. Preview,
  conflict check, rollback, `set_active`, `restore_backup` and `deploy_release` do not see it (D-5).
- **Masked report** (D-6 to D-8): the report is built from masked renderings of both sides. Secret
  positions are the union of both sides; a placeholder on one side makes a position secret, and so does
  key material in a document behind `@file:`; content whose positions are unknown is left out. A
  property whose difference the mask hides is always named by a note, also if the shown content is equal.
  So is a property whose name does not stand on the lines that differ, such as one with a value of several
  lines.
- **Copies** (D-9, D-10): secret values of eight or more characters are masked elsewhere in the report
  too, with XML escapes or other white space, also in documents and repository files.
- **Docs** (D-11): `docs/tools.md`, `CHANGELOG.md`.

## Technical Context

**Language/Version**: Java 21 (unchanged).

**Primary Dependencies**: unchanged. No new dependency.

**Storage**: none new; the report file `.reports/verify-<auditId>.diff` keeps its name and place.

**Testing**:
- JUnit 5, AssertJ; `ImportHarness` with `FakeInubit` for whole calls; adapter tests on small XML files;
- `FakeInubit` learns the observed behaviour O1 and O2 and how to change module files on import (T002);
  O3 is what its export does already;
- key material is generated in the tests (FR-011); `NoCustomerIdentifiersTest` runs over all files;
- `ImportSecretLeakTest` searches result, log and every report file.

**Target Platform**: macOS, Linux, Windows.

**Project Type**: single Maven module, shaded JAR.

**Performance Goals**: none new. The masking runs only for a failed verification and is linear in the
size of the files for each secret value.

**Constraints**:
- every difference that is a mismatch today and is not O1 to O3 stays one (FR-004, SC-002);
- a report shows no content if the secret positions are unknown (FR-009);
- existing tests pass unchanged, except assertions of plain secrets in a verify report (SC-004);
- no customer or artifact names in code, tests, docs or commits (public repository).

**Scale/Scope**:
- New: `NewModuleRewrite`, `SecretCopies`, `VerifyReportMask` (adapter), `ReportMask` (port),
  `VerifyReport` (application).
- Changed: `ImportArchivePort`, `V81ImportArchives`, `SecretPaths`, `ImportService`, `RepositoryStep`,
  `docs/tools.md`, `CHANGELOG.md`.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Pre-research | Post-design |
|---|---|---|
| I. Safe by Default | ⚠️ the check that protects a write tool is loosened | ✅ <ul><li>Closed list of three observed changes, only for modules that are new in the workspace, only in `import_artifacts` (D-1, D-3).</li><li>Everything else still goes through today's comparison and rolls back; each neighbour case has a test (T007, SC-002).</li><li>The new port methods default to today's behaviour or to "content left out", for repository files too.</li></ul> |
| II. Secrets Stay Out | ⚠️ verify reports show plain secrets today | ✅ <ul><li>The application never puts raw bytes into the report (D-6).</li><li>Unknown positions: no content (D-8).</li><li>Leak tests over result, log and report files (T020).</li><li>Accepted residual risk: copies of a secret that occurs only in an unreadable file, copies in UTF-16 content, and a secret that equals a name in a path (D-9).</li></ul> |
| III. Test-First | ✅ | ✅ Every task that changes production code starts with its failing test. T006 to T008 mostly add tests for behaviour that T003 to T005 built and are green from the start; the mutation checks of `NewModuleRewrite` (T007) and of the `newModules` gate in `ImportService` (T008) prove that they can fail; T020 checks its leak tests the same way. Tests are built from the observed re-export; no INUBIT node and no StartCLI is contacted. FR-003 is settled by a test before any change. |
| IV. Use-Case-Oriented Tools | ✅ no new tool | ✅ Tool descriptions unchanged; the behaviour is documented in `docs/tools.md`. |
| V. Adapter Isolation & Version Compatibility | ✅ | ✅ XML knowledge stays in `adapter/archive/v81`; the application sees a set of names and a mask. No version branch; another version that changes a module differently fails safe. |
| VI. Bounded, Structured Output | ✅ | ✅ Report stays a file; the result keeps its shape. |
| VII. Observability & Auditability | ✅ | ✅ Audit unchanged. The report still names file and property (FR-008). |
| Tech constraints | ✅ | ✅ No new dependency; English artifacts. |

No violation; Complexity Tracking stays empty.

## Project Structure

### Documentation (this feature)

```text
specs/029-import-new-connector-verify/
├── spec.md
├── plan.md                         # this file
├── research.md                     # D-1 … D-13
├── data-model.md                   # accepted changes, port and application types
├── quickstart.md                   # validation scenarios V-1 … V-12
├── contracts/verify-report.md      # verification cases, report layout, notes, documentation
├── checklists/requirements.md
├── reviews/                        # spec-r1 … spec-r3; plan-r<n>; implementation.md; T<nnn>-r<n>.md
└── tasks.md                        # /speckit-tasks
```

### Source Code (repository root)

```text
src/main/java/de/dadecker/inubit/mcp/
├── domain/port/
│   ├── ImportArchivePort.java             # importedNewAs (A), reportMask (B)
│   └── ReportMask.java                    # new (B)
├── adapter/archive/v81/
│   ├── NewModuleRewrite.java              # new (A)
│   ├── V81ImportArchives.java             # overrides both port methods
│   ├── SecretPaths.java                   # forced paths (B)
│   ├── SecretCopies.java                  # new (B)
│   └── VerifyReportMask.java              # new (B)
└── application/
    ├── ImportService.java                 # Plan.newModules, verify (A); report from the mask (B)
    ├── VerifyReport.java                  # new (B)
    └── RepositoryStep.java                # verify with the mask (B)
src/test/java/de/dadecker/inubit/mcp/
├── adapter/archive/v81/NewModuleRewriteTest.java, SecretPathsTest.java, SecretCopiesTest.java, VerifyReportMaskTest.java  # new
├── adapter/archive/v81/V81ImportArchivesTest.java, V81ReleaseArchivesTest.java
├── application/FakeInubit.java, ImportHarness.java
├── application/ImportNewModuleTest.java, VerifyReportTest.java, ImportVerifyReportTest.java  # new
├── application/ImportProtocolMissingTest.java   # its port double passes reportMask on
├── mcp/tools/ImportVerifyDocsTest.java    # new
└── security/ImportSecretLeakTest.java
docs/tools.md, CHANGELOG.md
```

**Structure Decision**: single project, as all earlier features. The rewrite and the mask sit next to
the other INUBIT 8.1 file rules; the application decides when they apply.

## Implementation order

1. **Test support** (A): `FakeInubit` shows O1 and O2 and can change module files.
2. **US1** (A): `<WorkflowName>` in the adapter, then the gate in `ImportService`.
3. **US2** (A): `encrypted="true"`; the keystore test first (FR-003); write-back and retry.
4. **US3** (A): one test per mismatch; the paths that must not accept more.
5. **Docs** (A).
6. **US4** (B): forced secret paths, copies, mask with positions, notes and copies in the mask,
   documents; then the report, the documents at its end, and the repository step; leak tests; docs.

## Mandates

Cut as task ranges of tasks.md (research D-13). Both: risk class **high** (the Intent's class; security
is the highest factor, P2-22), so a human approves before the merge (M8). Autonomy: **autonomous within
the touch set, offline tests only, no INUBIT or StartCLI contact**; not night-ready. Accountable human:
Daniel Decker (Product Engineer).

| Mandate | Tasks | Stories / FR | Requires |
|---|---|---|---|
| **A – accepted changes of new modules** (IMC-66) | T001–T010 (phases 1–6) | US1, US2, US3; FR-001–FR-006, FR-011, FR-012; FR-010 without the report sentence; SC-001, SC-002, SC-004 | – |
| **B – verify report without secrets** (IMC-67) | T011–T022 (phases 7–8) | US4; FR-006 for US4, FR-007–FR-009, FR-011, FR-013; FR-010 report sentence; SC-003, SC-004 | A (IMC-66) released |

SC-005 belongs to neither: it needs a release and an approved import (spec Assumptions).

Until B is released, a failed import of a module with new keys still writes the sent values into the
local report, as today. A makes this rarer, not worse.

Touch sets (P2-18; `M` = `src/main/java/de/dadecker/inubit/mcp`, `T` =
`src/test/java/de/dadecker/inubit/mcp`, `S` = `specs/029-import-new-connector-verify`):

```yaml
A:
  modules:
    - M/adapter/archive/v81/NewModuleRewrite.java
    - M/adapter/archive/v81/V81ImportArchives.java
    - M/application/ImportService.java
    - T/adapter/archive/v81/NewModuleRewriteTest.java
    - T/adapter/archive/v81/V81ImportArchivesTest.java
    - T/adapter/archive/v81/V81ReleaseArchivesTest.java
    - T/application/FakeInubit.java
    - T/application/ImportHarness.java
    - T/application/ImportNewModuleTest.java
    - T/mcp/tools/ImportVerifyDocsTest.java
  contracts:
    - M/domain/port/ImportArchivePort.java
    - docs/tools.md
  data: []
  other:
    - CHANGELOG.md
  environments: []
B:
  modules:
    - M/adapter/archive/v81/SecretPaths.java
    - M/adapter/archive/v81/SecretCopies.java
    - M/adapter/archive/v81/VerifyReportMask.java
    - M/adapter/archive/v81/V81ImportArchives.java
    - M/application/ImportService.java
    - M/application/VerifyReport.java
    - M/application/RepositoryStep.java
    - T/adapter/archive/v81/SecretPathsTest.java
    - T/adapter/archive/v81/SecretCopiesTest.java
    - T/adapter/archive/v81/VerifyReportMaskTest.java
    - T/adapter/archive/v81/V81ImportArchivesTest.java
    - T/application/FakeInubit.java
    - T/application/ImportHarness.java
    - T/application/VerifyReportTest.java
    - T/application/ImportVerifyReportTest.java
    - T/application/ImportProtocolMissingTest.java
    - T/security/ImportSecretLeakTest.java
    - T/mcp/tools/ImportVerifyDocsTest.java
  contracts:
    - M/domain/port/ImportArchivePort.java
    - M/domain/port/ReportMask.java
    - docs/tools.md
  data: []
  other:
    - CHANGELOG.md
  environments: []
```

No entry is a glob (`decisions/0031`). `tasks.md`, handoffs and the files under `S/reviews/` are work state and
need no entry.

Shared hotspots of A and B, listed one by one: `M/application/ImportService.java`,
`M/domain/port/ImportArchivePort.java`, `M/adapter/archive/v81/V81ImportArchives.java`,
`T/adapter/archive/v81/V81ImportArchivesTest.java`, `T/application/FakeInubit.java`,
`T/application/ImportHarness.java`, `T/mcp/tools/ImportVerifyDocsTest.java`, `docs/tools.md`,
`CHANGELOG.md`. All are sequenced by "B requires A"; no cycle.

Across Intents (board read on 2026-12-25): the mandates of feature 022 (IMC-3 in `Executing`; IMC-4, IMC-5
and IMC-52 to IMC-58 in `Mandate ready`) also change `docs/tools.md` and `CHANGELOG.md`, IMC-4 also
`M/application/ImportService.java`, and some name the glob `T/application/Fake*.java`, which covers
`FakeInubit.java`. There is no logical dependency in either direction, so no `requires` is set. Two mandates
whose current touch sets overlap never run in parallel (module lease, P2-18). The order follows the board rank;
whichever comes second rebases. The overlap in the docs is in different sections.

Known unknowns: how INUBIT names the workflow in a retry whose workflow is identical and not sent (spec
Assumptions). It does not decide the scope: another name fails safe. So no live check comes first.

## Complexity Tracking

No constitution violations; nothing to justify.
