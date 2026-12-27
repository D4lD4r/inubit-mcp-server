# Handoff — IMC-3 · Mandate ready · 2026-12-27 01:32 · amendment review for IMC-69, approved and merged

## Status
T067 to T069 done, T070 to T074 (incl. T072a) open. The amendments for [IMC-64](https://danieldecker.atlassian.net/browse/IMC-64) (PR #147) and [IMC-69](https://danieldecker.atlassian.net/browse/IMC-69) (PR #148) are merged; the mandate is re-pinned to the merge commit of PR #148.
Branch `claude/022-imc-3-mandate-a`, base `main` bb921c1f, not yet updated to 2a9c3f2b. Spec `specs/022-full-interface-coverage/spec.md` @ 2a9c3f2be3e4de30c613f329e9780f12b1512431 (on `main`).
Plan and tasks: `specs/022-full-interface-coverage/plan.md`, `tasks.md` T067–T074 (incl. T072a), current text on `main`.

## Done since last handoff
- Amendment IMC-69: US5 AS1 and AS12, T072, T072a, the `export` preview in the contract, research D-5 and touch set A. Review r1 approved, 0 blocker, 0 major, 8 minor: `reviews/amend-IMC-69-r1.md` on `main`.
- No code change.

## Next step
Update this branch from `main` (2a9c3f2b), post the claimed touch set (the list on the card), then T070.
The minor findings of `reviews/amend-IMC-64-r1.md` and `reviews/amend-IMC-69-r1.md` are logged, not decided; they are no part of the mandate's scope.

## Open questions
- None. IMC-69 and IMC-64 are Applied, [IMC-63](https://danieldecker.atlassian.net/browse/IMC-63) is Done.

## Decisions received
- 2026-12-26, owner on IMC-69: **A**. The export preview says that INUBIT is asked to leave out model data, that the archive can still hold workflows, tags, user and configuration data of the whole user group, and that it must be treated as confidential. It says this also without `--excludeModel`. The sentence that the target needs the matching diagrams and modules stays. Merged into the spec with PR #148 (2a9c3f2b).
- 2026-12-23, owner on IMC-64: **A**. `validate` and `import` are left out, the operator runs both by hand. The server offers export, `listBlocked`, `resume` and `deleteBlocked`, also for an operation the operator imported by hand. Merged into the spec with PR #147 (70fccd39).
- 2026-12-23, owner in the chat: the import of LS-1 is left out, because the archive holds model and configuration data of the whole user group even with `--excludeModel`.

## Assumptions, risks, gotchas
- **From LS-1, for T071/T072:** `validateExport` exits 0 with validation errors; `resume`, `deleteBlocked` and `export` report no number; an existing archive is overwritten without a notice; blocked processes look like `Waiting`.
- Full builds take about 15 minutes and are run by the orchestrator, not by subagents; never two at the same time.
- An approval counts only when Daniel gives it in the chat.
- T067: the implementer did not observe the new tests failing before the code existed.
- **For T071/T072a:** `SendFailure` turns a plain TIMEOUT, UNREACHABLE or TLS_ERROR into `UNKNOWN`, also when StartCLI was never contacted (`CliConcurrencyLimiter.take`, `CredentialGuard.timedOut`, the pin check, login failures). D-29 row 1 wants `FAILED`. Mark these places with `NotConnectedException`, and keep the type in the runners (T068-r1, minor 1).
- Open minors: T067-r2 (two layout points); T068-r1 (no test for the connect-timeout branch in `InubitHttpClient.neverOpened`; `NotConnectedException` is not named in D-29).
- Files changed outside the declared touch set A: `NodeSummary`, `NotConnectedException` (new), `docs/migration-001-to-002.md`, and in the tests `TestNodeConfig`, `CliTraceRunnerTest`, `StartCliPinProbeTest`, `ToolErrorExceptionTest`, `live/LiveTarget`, `live/ServerLogLiveTestSupport`. They are in touch set A since the amendments.
- `docs/setup.md` lists the audit outcomes; `unknown` must be added there with the first tool that emits it (T073/T074).

## Claims for verification
- T069 changed no production code. The full build below was run before T069.
- Full build `mvn -o -B clean verify` at 90c8cd83 (local, macOS): BUILD SUCCESS, 11962 tests (62 skipped), then 18 and 4, no failure. Python tests: 441, OK. CI on Linux and Windows has not run; it comes with the PR.
- `operate_server`, `manage_tags` and their schemas are unchanged (SC-009).

## Budget
Not metered in the pilot.
