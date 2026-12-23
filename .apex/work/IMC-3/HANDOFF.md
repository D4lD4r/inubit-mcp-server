# Handoff — IMC-3 · Executing · 2026-12-23 19:00 · live set LS-1 with the owner

## Status
T067 to T069 done. LS-1 ran on an 8.1.17 development node; both `import` commands were left out by the owner. T070 onward waits for the answer to L-10 ([IMC-64](https://danieldecker.atlassian.net/browse/IMC-64)).
Branch `claude/022-imc-3-mandate-a`, base `main` bb921c1f. Spec `specs/022-full-interface-coverage/spec.md` @ 4b4b97ac.
Plan and tasks: `specs/022-full-interface-coverage/plan.md`, `tasks.md` T067–T074 (incl. T072a).

## Done since last handoff
- T069: fixtures `admin-runtime-*`, answers in research.md "Live recording T069", recorder `RuntimeDataLiveTest`.

## Next step
[IMC-64](https://danieldecker.atlassian.net/browse/IMC-64) must be answered (L-10): `validateExport` reads the archive on the StartCLI computer, not on the INUBIT host; `import` is not recorded. After the answer: T070. Export, `listBlocked`, `resume` and `deleteBlocked` do not depend on it.

## Open questions
- [IMC-64](https://danieldecker.atlassian.net/browse/IMC-64) (Question, L-10): are `validate` and `import` offered, and where does the archive come from?
- [IMC-63](https://danieldecker.atlassian.net/browse/IMC-63) (Owner action): recorded; the owner moves it to Done.

## Decisions received
- 2026-12-23, owner in the chat: the import of LS-1 is left out, because the archive holds model and configuration data of the whole user group even with `--excludeModel`.

## Assumptions, risks, gotchas
- **From LS-1, for T071/T072:** `validateExport` exits 0 with validation errors; `resume`, `deleteBlocked` and `export` report no number; an existing archive is overwritten without a notice; blocked processes look like `Waiting`.
- Full builds take about 15 minutes and are run by the orchestrator, not by subagents; never two at the same time.
- An approval counts only when Daniel gives it in the chat.
- T067: the implementer did not observe the new tests failing before the code existed.
- **For T071/T072a:** `SendFailure` turns a plain TIMEOUT, UNREACHABLE or TLS_ERROR into `UNKNOWN`, also when StartCLI was never contacted (`CliConcurrencyLimiter.take`, `CredentialGuard.timedOut`, the pin check, login failures). D-29 row 1 wants `FAILED`. Mark these places with `NotConnectedException`, and keep the type in the runners (T068-r1, minor 1).
- Open minors: T067-r2 (two layout points); T068-r1 (no test for the connect-timeout branch in `InubitHttpClient.neverOpened`; `NotConnectedException` is not named in D-29).
- Files changed outside the declared touch set A: `NodeSummary`, `NotConnectedException` (new), `docs/migration-001-to-002.md`, and in the tests `TestNodeConfig`, `CliTraceRunnerTest`, `StartCliPinProbeTest`, `ToolErrorExceptionTest`, `live/LiveTarget`, `live/ServerLogLiveTestSupport`. No other mandate is in Executing. The touch set in plan.md is not changed.
- `docs/setup.md` lists the audit outcomes; `unknown` must be added there with the first tool that emits it (T073/T074).

## Claims for verification
- T069 changed no production code. The full build below was run before T069.
- Full build `mvn -o -B clean verify` at 90c8cd83 (local, macOS): BUILD SUCCESS, 11962 tests (62 skipped), then 18 and 4, no failure. Python tests: 441, OK. CI on Linux and Windows has not run; it comes with the PR.
- `operate_server`, `manage_tags` and their schemas are unchanged (SC-009).

## Budget
Not metered in the pilot.
