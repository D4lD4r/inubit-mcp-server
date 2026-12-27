# Phase review mandate A (T067 to T074) — round 1

Reviewed: 2a9c3f2b...41bb02c6

- [major] src/main/java/de/dadecker/inubit/mcp/adapter/cli/admin/CliRuntimeTransferRunner.java:218 (`answer`/`failed`), with `adapter/cli/CliOutputClassifier.java:361`, `:419` and `application/SendFailure.java` – A failed `process` change can be reported as `FAILED` although INUBIT may have changed something.
  - **Problem:** `answer()` passes a failed run to the shared classifier. If the output contains "No process found with id", the classifier returns `NOT_FOUND`, and `SendFailure` maps that to `FAILED`. The text was never recorded for `export`, `resume` or `deleteBlocked`. D-29 says any error text not recorded for the command stays `UNEXPECTED_RESPONSE` and gives `UNKNOWN`. The class comment and `theSameTextForAChangeIsNoRecordedRefusal` say the same. The other shared rules reach `FAILED` the same way: "Path not found //ibis:Root", the missing-artifact texts and "Invalid filter expression!".
  - **Consequence:** These actions work on many processes, and `kill` is recorded printing this text once per process id. If one process ends during the action, a partly executed change reads "nothing reached INUBIT, or INUBIT refused". For an export this breaks AS13. There is no `runtimeExport`, no "do not repeat the call" and no way to the operation id, so the caller may export again while processes stay blocked. I verified the code path. Whether INUBIT prints this text for these commands is not recorded.
  - **Fix:** For the changes, keep only the login and connection results (`AUTH_FAILED`, the missing CLI right, `UNREACHABLE`, `TLS_ERROR`). Turn every other classified failure into `UNEXPECTED_RESPONSE`. Add runner and service tests with exit 1 and this text for `export` and `resume`, expecting `UNKNOWN`. If "Invalid filter expression!" should stay `FAILED`, state that exception in D-29.

- [minor] src/main/java/de/dadecker/inubit/mcp/application/ChangeGuard.java:148 (`refused`) – Admission refusals are audited with only the action and the confirmation code.
  - **Consequence:** The record of a refused production export (AS2) lacks `fileName`, `conditions`, `excludeModel`, `reason` and the MCP client. FR-023 requires the cleaned parameters and the reason for refused calls too. `as2…` checks only the outcome, so no test shows the gap. The class comes from US4 and is not in this diff, but US5 inherits it.
  - **Fix:** Pass the cleaned inputs and the client through and assert them in the AS2 test, or record it as a follow-up for all change tools.

- [minor] src/main/java/de/dadecker/inubit/mcp/application/ChangeAudit.java:118, used by `RuntimeTransferService.execute` – The `conditions` input is cut to 500 characters without a marker.
  - **Consequence:** An allowed filter, for example 50 `in` values of 15 characters, is longer. The audit then does not show which processes an export blocked, or that something is missing. The `PENDING` text names only the archive.
  - **Fix:** Audit each condition as its own input, or add a truncation marker and the SHA-256 of the full filter.

- [minor] src/main/java/de/dadecker/inubit/mcp/application/RuntimeTransferService.java, `send` and `exported` – INUBIT's answer is dropped when the outcome is `UNKNOWN`.
  - **Consequence:** `send` uses only the error's code and message, not the masked excerpt that `UnknownOutput` and the classifier attach. An export answer without a readable id is reduced to "names no readable operation id". The schema describes `inubitAnswer` as INUBIT's answer, and this is the case the operator has to clarify.
  - **Fix:** Append the masked excerpt after the fixed text, as `ProcessControlService.java:425` does. Extend the leak test to cover it.

- [minor] src/main/java/de/dadecker/inubit/mcp/config/AdministrationConfig.java:18 – The Javadoc of `runtimeData` still lists "import" and "validate". – This contradicts IMC-64, FR-016a and docs/setup.md. – Change it to "export, resume, delete, list blocked".

**Checked without a finding**
- **Preview and confirmation:**
  - The export preview shows the rendered filter that is sent.
  - The code is bound to node, tool, action and all fields except the reason.
  - The blocked set is read again under the lock before sending. A changed set gives `CONFLICT` with a new preview, and an empty one gives `NOTHING_TO_DO`.
- **Locks and sending:** The key ignores the case of the operation id. The write permit is checked at hand-off. A change is sent once, and a rejected login is not retried.
- **Unknown outcome, other paths:** A timeout after StartCLI starts and an unreadable success answer give `UNKNOWN`. Slot wait, login wait, pin check and failed connection give `FAILED`.
- **Timeouts:** The export uses `cliExportTimeout`, the other actions `cliTimeout`.
- **Audit order:** `PENDING` is written before the send and before `listBlocked`. If that fails, nothing is sent. The operation id comes first in the final text.
- **Acceptance scenarios:** AS1, AS2 and AS5 to AS13 each have a test. The gaps are the ones named above.
- **Injection:** File name, column, values and operation id are checked against full-match patterns in the service or domain and, except for the filter parts, again in `CliCommand`. No quote, space or shell character can get through. `import`, `validateExport`, `inFile` and `--filterProcessIds` cannot be built in production code.
- **Gates:** The opt-in is off by default, group-level only and a strict boolean. Changes also need write access and, on production, the production opt-in. 9.0 is refused.
- **Secrets:** Host, path, answers and excerpts are masked. The leak test covers results, audit and logs through the full wiring.
- **Other tools:** `NotConnectedException` keeps the code and text of the former errors, and only US5 uses `SendFailure`. The `StaleReportingPorts` exception applies only to `InubitRefusal`, which only `listBlocked` throws. The new `Wiring` constructor keeps the production coverage list as default.
- **Documents:** docs/tools.md, docs/setup.md, SECURITY.md, CHANGELOG.md and the coverage list match the code, apart from the `FAILED` meaning in the first finding. The "two reads" text in `configuration-delta.md` and the `ConfigValidator` Javadoc are still open, but already logged in T074-r1.

I ran no tests and contacted no server. This is a review by reading only.

VERDICT: CHANGES_REQUESTED
