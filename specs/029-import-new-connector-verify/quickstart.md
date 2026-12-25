# Quickstart: Validating Feature 029

**Feature**: 029-import-new-connector-verify | Contract: [contracts/verify-report.md](contracts/verify-report.md)

All scenarios run offline (Constitution III) with key material generated in the tests. No INUBIT node
and no StartCLI is needed.

## Prerequisites

- JDK 21 or newer, Maven on the `PATH`.
- Branch of the mandate checked out.

## Run

```bash
mvn -B -q test -Dtest='NewModuleRewriteTest,V81ImportArchivesTest,V81ReleaseArchivesTest,ImportNewModuleTest'
```

```bash
mvn -B -q test -Dtest='SecretPathsTest,SecretCopiesTest,VerifyReportMaskTest,VerifyReportTest,ImportVerifyReportTest,ImportSecretLeakTest,ImportVerifyDocsTest'
```

Full gate before a mandate's PR:

```bash
mvn -B clean verify && python3 -I -m unittest discover -s tools/tests -v
```

## Scenarios

| # | Scenario (spec) | Test | Expected |
|---|---|---|---|
| V-1 | Closed list O1 to O3 on file level (FR-001 to FR-004) | `NewModuleRewriteTest`, `V81ImportArchivesTest` | accepted as listed in data-model.md; every neighbour case is a difference |
| V-2 | New connector module without `<WorkflowName>` (US1 sc. 1–4) | `ImportNewModuleTest` | sc. 1 `EXECUTED`; sc. 2–4 `VERIFY_MISMATCH` |
| V-3 | New password and keystore, all three changes at once, write-back (US2 sc. 1–4, SC-001) | `ImportNewModuleTest` | `EXECUTED` in one call; the workspace holds the server's rendering |
| V-4 | Retry without an export, workflow sent or identical (US1 sc. 5, US2 sc. 5) | `ImportNewModuleTest` | `EXECUTED` |
| V-5 | Exported module (US1 sc. 4, US2 sc. 6) | `ImportNewModuleTest` | `VERIFY_MISMATCH`, restored |
| V-6 | One further difference each (US3 sc. 1–5, SC-002) | `ImportNewModuleTest` | FR-012 |
| V-6a | `deploy_release` accepts no more than before (FR-005) | `V81ReleaseArchivesTest` | O1 and O2 are differences |
| V-7 | Missing protocol and timeout (Edge Cases) | `ImportNewModuleTest` | same acceptance; a difference keeps the code of feature 028 |
| V-8 | Report on file level (US4 sc. 1–10) | `SecretPathsTest`, `VerifyReportMaskTest`, `SecretCopiesTest` | contract §2, §3; also with a placeholder on one side only with a masked place as the only difference, and with a difference on a later line of a value |
| V-9 | Report of a failed call (US4, SC-003) | `ImportVerifyReportTest`, `ImportSecretLeakTest` | no secret value in the report, the result or the log; file and property named |
| V-10 | Report of `set_active` and `restore_backup`, repository files (FR-007, FR-013) | `ImportVerifyReportTest` | masked the same way |
| V-11 | Documentation (FR-010) | `ImportVerifyDocsTest` | the four statements of contract §4 |
| V-12 | Existing behaviour (SC-004) | full suite | green; only assertions of plain secrets in a verify report may change |

## After the release (SC-005, not part of a mandate)

The owner decides on the release. The blocked module set named on the Intent is then imported once as
a first import and once as a retry, with the owner's approval.
