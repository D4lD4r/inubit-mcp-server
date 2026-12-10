# Verification — IMC-45 (feature 028, Mandate A) · round 1

**Verifier**: APEX Verifier (verification run, own worktree, detached at `9c56e118`) · 2026-12-10 14:09
**Artifact**: PR #127, branch `claude/028-imc-45-mandate-a`, head `9c56e118` (code identical to `d1697728`; only `.apex/work/IMC-45/HANDOFF.md` differs)
**Pinned spec**: `specs/028-import-protocol-missing/spec.md` at main `294e30d7` (ancestor of the PR's merge base `b6ab8c6b`; main has not moved since)
**Scope**: US1, US4, US5 sc. 1–2; FR-001–FR-005, FR-008–FR-012 (import path); SC-001, SC-002, SC-004, SC-005
**Verdict**: **APPROVED** — 0 blocker, 0 major, 4 minor (logged). Evidence complete for risk class medium → M6 `Awaiting approval` (M8 by the Product Engineer).

## Own checks

| Check | Result |
|---|---|
| `mvn -B clean verify` (own worktree, macOS, JDK 25) | exit 0, BUILD SUCCESS; 11772 (62 skipped) + 18 + 4 = **11794** tests, 0 failures, 0 errors — equals the T018 claim; baseline T001 11741 |
| `python3 -I -m unittest discover -s tools/tests` | 441 OK |
| CI | `d1697728` (same code): build, windows green (run 48543809420); `9c56e118`: build, CodeQL, Analyze green, windows still running at verdict time |
| Mutation: `CliImportRunner` reverted to the pre-028 mapping (unreadable protocol → `IMPORT_FAILED`) | 23 tests fail in `CliImportRunnerTest` (5), `ImportProtocolMissingTest` (11), `SetActiveTest` (3), `RestoreServiceTest` (3), `ImportSecretLeakTest` (1); reverted, worktree clean |
| Touch set | every changed source, test, fixture and doc file is in the card's touch set; outside it only work state (`.apex/work/IMC-34`, `IMC-45`) and Spec Kit artifacts carried from the plan branch |
| Plan artifacts | unchanged since `50edf89c` except `tasks.md` checkboxes T001–T018 (T016 removed) |
| Spec | `spec.md` not changed by the PR |
| Deploy path (Mandate B non-goal) | `NodeDeployer` maps a missing protocol through `ImportService.protocolOrFailure` to the same `IMPORT_FAILED` message, hints and node as the pre-028 adapter; deploy tests unchanged and green |

## Spec items

| Item | Evidence | Status |
|---|---|---|
| FR-001 | `CliImportRunner.protocol`: exit ≠ 0, NOK or `truncated()` → `IMPORT_FAILED` before parsing; parser failure → `ImportOutcome.ProtocolMissing`; `CliImportRunnerTest` (3 fixtures, empty output) | met (see minor 1) |
| FR-002 | `ImportOutcome` sealed (`Read`, `ProtocolMissing` with reason + masked `RawOutput`); timeout and failure stay exceptions; `ImportOutcomeTest` | met |
| FR-003 | `ImportService`: `ProtocolMissing` leaves `failure` null, the verify re-export runs; shared by `set_active` and import-backup `restore_backup` (`SetActiveTest`, `RestoreServiceTest`) | met |
| FR-004 | equal re-export → `EXECUTED`, contracts §1 warning, no rollback, audit `EXECUTED` with `protocolWarning.1` (`ImportProtocolMissingTest` [1]–[3]) | met |
| FR-005 | differs/failed → `IMPORT_FAILED` at `import`, contracts §2 message, `verify-<auditId>.diff` in `reports`, rollback runs | met |
| FR-008 | readable protocol still checked (`protocolMismatch`); NOK, timeout, truncated unchanged; existing tests green | met |
| FR-009 | `.reports/cli-output-<auditId>-{import,rollback}.txt`; masked in the adapter (`classifier.mask`); ≤ 65 536 bytes with marker, UTF-8 safe cut (`RawOutputReportTest`); `RawOutput.toString` sizes only; log line names the file; leak test with stdout and stderr beyond 64 KiB | met |
| FR-010 | `RawOutputReport.write` never throws → `NotKept`; warning and WARN log say why; outcome unchanged (`aWriteIntoAReadOnlyFolder…`, `anImportWhoseRawOutputCannotBeKept…`) | met |
| FR-011 | §6 sentence in the descriptions of `import_artifacts`, `set_active`, `restore_backup` and in `docs/tools.md`; `deploy_release` is Mandate B | met for this mandate (see minor 3) |
| FR-012 | constructed fixtures `import_no_protocol`, `import_no_total`, `import_total_differs` with `-constructed.README`; import-path cases of all three tools | met (deploy cases: Mandate B) |
| SC-001, SC-002 | import path: equal → success + warning, 0 rollbacks; differs/failed → failure + rollback; mutation check shows the tests detect the old behaviour | met |
| SC-004 | one file named in the warning, ≤ 64 KiB + marker, 0 clear-text secrets (`ImportSecretLeakTest`, `ImportProtocolMissingTest` leak checks) | met |
| SC-005 | existing tests for failed imports, timeouts, readable protocols green; changes to existing tests: port type unwrap, pinned descriptions, fixture list, `OwnStaleMarkTest` trigger (research D-8, assertions on the stale mark unchanged) | met (see minor 2) |

## Minor findings (logged, not blocking)

1. **No runner-level test for a truncated import** staying `IMPORT_FAILED`. The code checks `truncated()` before parsing; covered at classifier level only. Known gap, already in the handoff.
2. **Evidence claim slightly incomplete**: `reviews/implementation.md` V-14 lists the changed existing tests but omits `CliImportRunnerTest.anUnreadableProtocolIsAnImportFailure`, which was replaced by `emptyOutputWithExitCodeZeroIsAMissingProtocol`. The change is intended (FR-001 reverses exactly that behaviour; SC-005 does not cover unreadable protocols), but the handoff claimed more than it showed — a Loop Review item (P2-21).
3. **Release coupling**: the `restore_backup` description (and its quote in `docs/tools.md`) claims re-export judging for every backup, while deployment-backup restores keep failing until IMC-47; the `docs/tools.md` bullet says so. Recorded decision (T017 r2, contracts §6): A and B ship in one release. No version may be cut between merging this PR and IMC-47.
4. **Unexpected failure after a verified import** (`ImportService` catch path) reports the missing protocol as "not verified" although the re-export had passed; documented in code, consistent with contracts §1 (a FAILED result is not verified).

## Notes for IMC-47 (Mandate B)

`DeployHarness` does not register the test password with its scrubber; `docs/tools.md`/CHANGELOG "until mandate B" lines; `ImportService.protocolOrFailure` still used by `NodeDeployer`.
