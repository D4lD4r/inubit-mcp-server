# Handoff — IMC-3 · Draft (flagged) · 2026-12-27 01:12 · mandate review, handed over to the amendment run for IMC-69

## Status
T067 to T069 done. The amendment for [IMC-64](https://danieldecker.atlassian.net/browse/IMC-64) is merged (PR #147, 70fccd39) and the mandate is re-pinned to it. [IMC-69](https://danieldecker.atlassian.net/browse/IMC-69) (US5 AS12, export preview) is answered with option A. That answer changes the merged spec again, so M1 was not taken and T070 onward waits for a second amendment.
Branch `claude/022-imc-3-mandate-a`, base `main` bb921c1f, not yet updated to 70fccd39. Spec `specs/022-full-interface-coverage/spec.md` @ 70fccd39 (on `main`).
Plan and tasks: `specs/022-full-interface-coverage/plan.md`, `tasks.md` T067–T074 (incl. T072a), current text on `main`.

## Done since last handoff
- Mandate review: no code, spec, plan or task change. The answer to IMC-69 was read and recorded here; the amendment run is queued.
- Before that: amendment IMC-64 merged, QC5 on IMC-64 and M15 on IMC-3 taken by the amendment review.

## Next step
Amendment run for IMC-69 (decisions/0024): amend `spec.md` on a branch from `main`, adapt `plan.md` and `tasks.md` of the range, and re-pin the mandate.
Affected spec items: US5 AS12 (statement on model data) and US5 AS1 (the preview names whether model data is left out). To adapt with them: T072a (export preview and its tests), the `export` preview in `contracts/mcp-tools-delta.md`, and the known unknowns of the card.
For the re-pin: three globs in the touch set have no reason on the card (decisions/0031): `T/adapter/cli/admin/**`, `T/testing/**`, `T/application/Fake*.java`. Name the files or give the reason, otherwise the next mandate review has a major finding.
The minor findings 2 to 9 in `reviews/amend-IMC-64-r1.md` are logged; only what IMC-69 decides belongs in the amendment.
After the amendment is merged and the mandate is ready again: update this branch from `main`, post the claimed touch set, then T070.

## Open questions
- None open. IMC-69 stays on Answered until the amendment review takes QC5. IMC-64 is Applied, [IMC-63](https://danieldecker.atlassian.net/browse/IMC-63) is Done.

## Decisions received
- 2026-12-26, owner on IMC-69: **A**. The export preview says that INUBIT is asked to leave out model data, that the archive can still hold workflows, tags, user and configuration data of the whole user group, and that it must be treated as confidential. It says this also without `--excludeModel`. The sentence that the target needs the matching diagrams and modules stays. Pending spec amendment; this note does not replace it.
- 2026-12-23, owner on IMC-64: **A**. `validate` and `import` are left out, the operator runs both by hand. The server offers export, `listBlocked`, `resume` and `deleteBlocked`, also for an operation the operator imported by hand. Merged into the spec with PR #147 (70fccd39).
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
