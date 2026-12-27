# Review A-fixes — round 1

```
TASK: Fixes from the phase review of mandate A (T071, T072a, T074)  ROUND: 1
STAGE1: PASS
STAGE2: PASS
TESTS: One targeted run through `ctx_execute`, because the hook refused plain mvn: `mvn -o -q test -Dtest=CliRuntimeTransferRunnerTest,RuntimeExportAnswerParserTest,RuntimeTransferServiceTest,RuntimeTransferReadTest,RuntimeTransferSecretLeakTest,RuntimeTransferV81ContractTest,TransferRuntimeDataToolTest,SendFailureTest,ChangeAuditTest,ConfigValidatorTest -DargLine=-Djava.io.tmpdir=/private/tmp/inubit-022-tmp`. Exit 0, 379 tests run, 0 failures, 0 errors, 1 skipped (in `ConfigValidatorTest`). I did not run the full build, and I contacted no server.

FINDINGS:
- [minor] /Users/dadecker/Development/Privat/inubit-mcp-server/.claude/worktrees/claude-022-imc-3-mandate-a/src/main/java/de/dadecker/inubit/mcp/adapter/cli/admin/CliRuntimeTransferRunner.java:145 (`changeAnswer`), with `application/RuntimeTransferService.java:576` – For an export with a long filter, the new excerpt can be cut or missing from the result.
  - **Why:** `changeAnswer` passes `command.commandLine()` to `UnknownOutput.of`, so the error message holds the whole `--filterExpression`. `failed` puts that message before the excerpt, and `ChangeResult` cuts `inubitAnswer` at 2,000 characters. The fixed text takes 359 characters. An allowed filter of about 1,000 characters or more (50 values of 20 characters, for example) starts to cut a full 500-character excerpt, and a longer one removes it. This partly defeats item 3 in the case the operator has to clarify. The fixed text stays complete and the cut carries the truncation marker, so nothing is misreported. Found by reading; no test covers it.
  - **Expected fix:** Use a short command name for the export, such as `process export`, as `RuntimeExportAnswerParser.excerpt` already does. Add a service test with 50 long values that expects the excerpt.

Checked without a finding:
- **Item 1:** Export, resume and deleteBlocked keep only `AUTH_FAILED`, the missing CLI right, `UNREACHABLE` and `TLS_ERROR`. The last two are still `NotConnectedException`. Every other classified failure becomes a plain `UNEXPECTED_RESPONSE` with node and masked excerpt, so the outcome is `UNKNOWN` (D-29). A `TIMEOUT` is thrown by the run itself and does not pass this code. `listBlocked` is unchanged. The runner and service tests cover exit 1 for all three actions, and for export also the AS13 text and `runtimeExport`.
- **Item 2:** Long conditions are cut with a marker and the SHA-256 of the full value, within the 500-character limit. The preview, `PENDING` and final records are tested with 50 values. The confirmation fingerprint still uses the uncut fields.
- **Item 3:** The fixed text comes first in the result and in the audit text. A known operation id gives `EXECUTED`, and its text is unchanged. The leak test covers the excerpts of all three changes.
- **Items 4 and 5:** Both Javadoc texts and the delivery note match the task.
- **Scope:** All changed files are in the touch set. `docs/tools.md` and `CHANGELOG.md` did not need a change, because the documented meaning of `FAILED` and `UNKNOWN` still holds.

VERDICT: APPROVED
```
