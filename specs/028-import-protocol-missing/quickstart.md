# Quickstart: Validating Feature 028

**Feature**: 028-import-protocol-missing | Contract: [contracts/protocol-missing.md](contracts/protocol-missing.md)

All scenarios run offline (Constitution III); no INUBIT node and no StartCLI 8.1.16 are needed.

## Prerequisites

- JDK 21 or newer, Maven on the `PATH`.
- Branch of the mandate checked out.

## Run

```bash
mvn -B -q test -Dtest='CliImportRunnerTest,RawOutputReportTest,ImportProtocolMissingTest'
```

```bash
mvn -B -q test -Dtest='DeployProtocolMissingTest,RestoreDeploymentTest,DeployFailureTest'
```

```bash
mvn -B -q test -Dtest='OwnStaleMarkTest,ImportSecretLeakTest,DeploySecretLeakTest,DevelopmentToolsReferenceTest'
```

Full gate before a mandate's PR:

```bash
mvn -B clean verify && python3 -I -m unittest discover -s tools/tests -v
```

## Scenarios

| # | Scenario (spec) | Test | Expected |
|---|---|---|---|
| V-1 | Adapter: fixtures `import_no_protocol`, `import_no_total`, `import_total_differs` (FR-001, FR-012) | `CliImportRunnerTest` | `ProtocolMissing` with the parser's reason and masked output; `import_nok`, `import_timeout`, a truncated run stay `IMPORT_FAILED`/`TIMEOUT` |
| V-2 | Raw-output file: secret, > 64 KiB, empty stdout, write failure (US4, FR-009, FR-010) | `RawOutputReportTest` | sections in order, one marker per cut section, ≤ 64 KiB output, `(empty)`, `NotKept` instead of an exception |
| V-3 | `import_artifacts`, equal re-export (US1 sc. 1–2, SC-001) | `ImportProtocolMissingTest` | success, warning of contract §1, no rollback, audit `protocolWarning.1`, file present |
| V-4 | `import_artifacts`, differing / failing re-export (US1 sc. 3–4, SC-002) | `ImportProtocolMissingTest` | `IMPORT_FAILED` at `import`, contract §2 message, verify report for "differs", rollback runs |
| V-5 | `set_active` and `restore_backup` of an import backup (US5 sc. 1–2) | `SetActiveTest`, `RestoreServiceTest` | as V-3 and V-4 |
| V-6 | Rollback re-import without protocol in the import path (m3) | `ImportProtocolMissingTest` | FAILED result names `cli-output-<id>-rollback.txt`; rollback state by re-export |
| V-7 | `deploy_release`, first of two steps without protocol, equal re-export (US2 sc. 1–2, SC-001) | `DeployProtocolMissingTest` | both steps sent, success, one warning naming the step, manifest and audit carry it |
| V-8 | `deploy_release`, differing / failing re-export, later step fails (US2 sc. 3, FR-006) | `DeployProtocolMissingTest` | `VERIFY_MISMATCH` or the later step's failure, warnings with the judgement of contract §1, rollback |
| V-9 | Readable protocol not matching (US2 sc. 4, FR-008) | `DeployFailureTest` (existing) | `IMPORT_FAILED` at `protocol`, unchanged |
| V-10 | Deployment rollback, first re-import without protocol (US3, SC-003) | `DeployProtocolMissingTest` | every re-import sent, `ROLLED_BACK` or `ROLLBACK_FAILED` by re-export, report names the file |
| V-11 | `restore_backup` of a deployment backup (US5 sc. 3, SC-003) | `RestoreDeploymentTest` | every re-import sent, executed or incomplete by re-export, report, manifest and audit name the file |
| V-12 | No secret in result, log, report files (Principle II, SC-004) | `ImportSecretLeakTest`, `DeploySecretLeakTest` | registered password never in clear text |
| V-13 | Descriptions and docs (FR-011) | `DevelopmentToolsReferenceTest`, tool tests | the sentence of contract §6 in four descriptions and in `docs/tools.md` |
| V-14 | Existing behaviour (SC-005) | full suite | every existing test green; `OwnStaleMarkTest` only with its new trigger (research D-8) |

## Manual check (optional, operator)

With a StartCLI client that prints no protocol (the IMC-34 setup), import a new workflow with
`import_artifacts` on a non-production node: the result is success with the warning, and
`.reports/cli-output-<auditId>-import.txt` holds the output. This file is the input for the later
Intent that parses the 8.1.16 format; it is not part of this feature's evidence.
