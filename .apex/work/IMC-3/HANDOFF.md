# Handoff — IMC-3 · Executing (flagged) · 2026-12-26 23:20 · resume run, handed over to the amendment run

## Status
T067 to T069 done. LS-1 ran on an 8.1.17 development node; both `import` commands were left out by the owner. [IMC-64](https://danieldecker.atlassian.net/browse/IMC-64) (L-10) is answered with option A. The answer changes the merged spec, so T070 onward waits for the spec amendment.
Branch `claude/022-imc-3-mandate-a`, base `main` bb921c1f. Spec `specs/022-full-interface-coverage/spec.md` @ 4b4b97ac.
Plan and tasks: `specs/022-full-interface-coverage/plan.md`, `tasks.md` T067–T074 (incl. T072a).

## Done since last handoff
- No code change. The answer to IMC-64 was read and recorded here; the amendment run is queued.
- Before that, T069: fixtures `admin-runtime-*`, answers in research.md "Live recording T069", recorder `RuntimeDataLiveTest` (on this branch only, not on `main`).

## Next step
Amendment run (decisions/0024): amend `spec.md` on a branch from `main`, then adapt `plan.md` and `tasks.md` T070–T074 and re-pin the mandate.
Affected spec items: US5 introduction and Independent Test, US5 AS3 and AS4 (removed), US5 AS5, AS8 and AS13 (they refer to an import by this server), FR-016, FR-016a, FR-021 (refers to FR-016a), FR-023 and FR-024 (import outcome), the edge case "gets no answer in time", and the Background table, area D (`process validateExport`, `process import`).
After the amendment is merged and the mandate is ready again: update this branch from `main`, post the claimed touch set, then T070.

## Open questions
- None open. [IMC-64](https://danieldecker.atlassian.net/browse/IMC-64) stays on Answered until the amendment review takes QC5. [IMC-63](https://danieldecker.atlassian.net/browse/IMC-63) is Done.

## Decisions received
- 2026-12-23, owner on IMC-64: **A**. `validate` and `import` are left out, the operator runs both by hand. The server offers export, `listBlocked`, `resume` and `deleteBlocked`, also for an operation the operator imported by hand. Pending spec amendment; this note does not replace it.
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
