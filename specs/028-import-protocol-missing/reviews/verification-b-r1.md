# Verification — IMC-47 (feature 028, Mandate B) · round 1

**Verifier**: APEX Verifier (verification run, own worktree, detached at `9456959b`) · 2026-12-11 13:47
**Artifact**: PR #128, branch `claude/028-imc-47-mandate-b`, head `9456959b` (code identical to `0d13372c`; only `.apex/work/IMC-47/HANDOFF.md` differs)
**Pinned spec**: `specs/028-import-protocol-missing/spec.md` at main `294e30d7` (ancestor of the PR's merge base `902eee25` = current main; main has not moved)
**Scope**: US2, US3, US5 sc. 3; FR-006, FR-007, FR-008–FR-012 for the deployment path; SC-001–SC-005 for `deploy_release` and deployment backups
**Verdict**: **APPROVED** — 0 blocker, 0 major, 4 minor (logged). Evidence complete for risk class medium → M6 `Awaiting approval` (M8 by the Product Engineer).

## Own checks

| Check | Result |
|---|---|
| `mvn -B clean verify` (own worktree, macOS) | exit 0, BUILD SUCCESS; 11793 (62 skipped) + 18 + 4 = **11815** tests, 0 failures, 0 errors — equals the T029 claim; baseline after mandate A 11794 |
| `python3 -I -m unittest discover -s tools/tests` | 441 OK |
| CI on `9456959b` | build, windows, CodeQL, Analyze (actions, java-kotlin) green |
| Mutation 1: `NodeDeployer.send` fails a step without protocol (`IMPORT_FAILED`, pre-028 behaviour) | 6 tests fail in `DeployProtocolMissingTest`; reverted |
| Mutation 2: `keepIfMissing` stops the re-import at a missing protocol (`protocolOrFailure`, pre-028 behaviour) | 7 tests fail: `DeployProtocolMissingTest` (3 rollback tests), `RestoreDeploymentTest` (4 restore tests); reverted |
| Mutation 3: every step warning judged `VERIFIED` | 6 tests fail in `DeployProtocolMissingTest` (differs, re-export failed, not judged, several steps, failure manifest/audit); reverted, worktree clean |
| Touch set | every changed source, test and doc file is in the card's touch set; `DeployService` in the set, unchanged; outside it only work state (`.apex/work/IMC-47`) and Spec Kit review files |
| Existing tests | `DeployFailureTest` unchanged (not in the diff); existing tests changed only in `DeployReleaseToolTest` (pinned description), `DevelopmentToolsReferenceTest` (new deployment-path test), `BackupStoreTest`, `RestoreDeploymentTest`, `DeploySecretLeakTest` (additions) |
| Plan artifacts | spec, plan, research, data model, contracts unchanged; `tasks.md` only T019–T029 checkboxes |
| Carried over from the IMC-45 verification | `DeployHarness` now registers the test password with the adapters' scrubber; "until mandate B" lines in `docs/tools.md` and `CHANGELOG.md` replaced; `NodeDeployer` no longer uses `ImportService.protocolOrFailure` |

## Spec items

| Item | Evidence | Status |
|---|---|---|
| US2 sc. 1 / FR-006 (continue) | `NodeDeployer.send`: `ProtocolMissing` → `MissingProtocol.keep`, `continue`; next step sent, verify re-export as usual; `harness.verifyComplete()` asserts every scripted step was consumed | met |
| US2 sc. 2 / FR-006 (success) | `aModuleStepWithoutProtocolAndAnEqualReExportIsASuccessWithOneWarning`: `EXECUTED`, one §1 warning naming step and file, file content, one WARN line, no output in the log | met |
| US2 sc. 3 / FR-006 (failures) | judgement set per exit of `deploy`: `DIFFERS` (`VERIFY_MISMATCH` at `verify`, report, rollback), `REEXPORT_FAILED`, `NOT_JUDGED` for a later failing step; failure codes unchanged | met |
| FR-006 (audit, manifest) | `protocolWarning.<n>` details on the node's final audit record; manifest `warnings` on success and failure (`theWarningOf{ASuccess,AFailure}…`, `BackupStoreTest` round trip, optional key) | met |
| US2 sc. 4 / FR-008 | `aReadableProtocolOfAnotherStepIsStillChecked` → `IMPORT_FAILED` at `protocol`; `DeployFailureTest` unchanged and green; NOK/timeout still `ToolErrorException` → `IMPORT_FAILED` at `import` | met |
| US3 / FR-007 (rollback) | `reimport`: every re-import sent, state by re-export comparison; report line `re-imported without protocol: <label>, raw output: <file>`; `ROLLED_BACK` and `ROLLBACK_FAILED` cases tested | met (see minor 1) |
| US5 sc. 3 / FR-007 (restore) | `RestoreDeploymentTest`: second re-import still sent, `EXECUTED` / incomplete by re-export, report line, manifest and final audit carry the warning, separate from the other restore warnings | met |
| FR-009 | `.reports/cli-output-<auditId>-<group>-<node>-{step,rollback,restore}<k>.txt` (contracts §3); masked (`aSecretEchoedByTheOutput…`, `DeploySecretLeakTest` step + rollback echoing the password) | met |
| FR-010 | `DeployHarness.rawOutputCannotBeKept()`; step, rollback and restore keep their outcome with the FR-010 form | met |
| FR-011 | §6 sentence in `DeployReleaseTool.DESCRIPTION`, mirrored in `docs/tools.md`; pinned in `DeployReleaseToolTest`, `DevelopmentToolsReferenceTest.aMissingImportProtocolOnTheDeploymentPathIsDescribed` | met |
| FR-012 | deployment path uses `import_no_protocol` only; the three fixtures are classified in the adapter (mandate A), so the deployer sees the same `ProtocolMissing` | met (see minor 3) |
| SC-001 – SC-004 | success without rollback; failures still fail and roll back; every re-import sent; one masked, bounded file named in the result; mutation checks show the tests detect the old behaviour | met |
| SC-005 | full suite green, `DeployFailureTest`, `DeployExecuteTest`, `DeployRobustnessTest`, `RepositoryStepTest` unchanged | met |

## Minor findings (logged, not blocking)

1. **Rollback or restore that ends by a later failure**: when a re-import without protocol is followed by a re-import that fails (NOK, timeout) or is refused, `Reimported` still renders its warning with `DECIDED_BY_REEXPORT` ("the rollback was decided by re-export"), although the state `ROLLBACK_FAILED` comes from the failure, not from a re-export; in these paths no rollback report is written, so only the warning names the raw-output file. Untested; contracts §1 has no row for it.
2. **`ImportService.protocolOrFailure`** has no callers left (dead code; ImportService is in the touch set for `restoreDeployment` only). Known, in the handoff.
3. **FR-012 on the deployment path** covered with one constructed fixture; the reasoning (classification in the adapter) is recorded in `reviews/implementation.md`. Acceptable, but literal FR-012 lists three fixtures per tool.
4. **`AuditRecord.details` Javadoc** names `protocolWarning.<n>` only for the import tools (outside the touch set). Known, in the handoff.

## Release coupling

Mandates A (PR #127, merged as `902eee25`) and B ship in one release (decision on IMC-34, contracts §6). Main currently carries A alone; no version may be cut before this PR is merged. No tag or release in this run.
