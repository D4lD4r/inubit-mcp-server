# Handoff — IMC-3 · Executing · 2026-12-23 08:05 · execution run (APEX Executor)

## Status
T067 and T068 done (approved in round 2 and round 1). All remaining work depends on LS-1. The run ended: only blocked work is left, no PR is open.
Branch `claude/022-imc-3-mandate-a`, base `main` bb921c1f. Spec `specs/022-full-interface-coverage/spec.md` @ 4b4b97ac.
Plan and tasks: `specs/022-full-interface-coverage/plan.md`, `tasks.md` T067–T074 (incl. T072a).

## Done since last handoff
- T067 `administration` configuration, reviews T067-r1 and T067-r2.
- T068 unknown outcome (`UNKNOWN`, `InubitRefusal`, `SendFailure`), review T068-r1.

## Next step
After IMC-63 is done or answered: T069 with the approval Daniel gives in the chat (commands on the card), neutralize into `src/test/resources/fixtures/v8_1/cli/admin-runtime-*`, answers into research.md; then T070.

## Open questions
- [IMC-63](https://danieldecker.atlassian.net/browse/IMC-63) (Owner action): approval of the live set LS-1. Blocks T069 and with it T070–T074 and the PR.

## Decisions received
- None.

## Assumptions, risks, gotchas
- T067 and T068 do not use an answer of LS-1, so they are built before it; everything from T070 on waits.
- Full builds take about 15 minutes and are run by the orchestrator, not by subagents; never two at the same time.
- An approval counts only when Daniel gives it in the chat.
- T067: the implementer did not observe the new tests failing before the code existed.
- **For T071/T072a:** `SendFailure` turns a plain TIMEOUT, UNREACHABLE or TLS_ERROR into `UNKNOWN`, also when StartCLI was never contacted (`CliConcurrencyLimiter.take`, `CredentialGuard.timedOut`, the pin check, login failures). D-29 row 1 wants `FAILED`. Mark these places with `NotConnectedException`, and keep the type in the runners (T068-r1, minor 1).
- Open minors: T067-r2 (two layout points); T068-r1 (no test for the connect-timeout branch in `InubitHttpClient.neverOpened`; `NotConnectedException` is not named in D-29).
- Files changed outside the declared touch set A: `NodeSummary`, `NotConnectedException` (new), `docs/migration-001-to-002.md`, and in the tests `TestNodeConfig`, `CliTraceRunnerTest`, `StartCliPinProbeTest`, `ToolErrorExceptionTest`, `live/LiveTarget`, `live/ServerLogLiveTestSupport`. No other mandate is in Executing. The touch set in plan.md is not changed.
- `docs/setup.md` lists the audit outcomes; `unknown` must be added there with the first tool that emits it (T073/T074).

## Claims for verification
- Full build `mvn -o -B clean verify` at 90c8cd83 (local, macOS): BUILD SUCCESS, 11962 tests (62 skipped), then 18 and 4, no failure. Python tests: 441, OK. CI on Linux and Windows has not run; it comes with the PR.
- `operate_server`, `manage_tags` and their schemas are unchanged (SC-009).

## Budget
Not metered in the pilot.
