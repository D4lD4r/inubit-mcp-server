# Handoff — IMC-3 · Executing · 2026-12-27 05:15 · execution run from T070

## Status
T067 to T069 done, T070 to T074 (incl. T072a) open. Execution runs since 2026-12-27 05:13 (M3). Touch set r1 (claimed) is a comment on the card.
Branch `claude/022-imc-3-mandate-a`, updated from `main` 2a9c3f2b. Spec `specs/022-full-interface-coverage/spec.md` @ 2a9c3f2be3e4de30c613f329e9780f12b1512431.
Plan and tasks: `specs/022-full-interface-coverage/plan.md`, `tasks.md` T067–T074 (incl. T072a).

**Base check (decisions/0029):** neither the mandate nor its Intent IMC-1 has a predecessor (Requires: none). Base: `main` 2a9c3f2b.

**Running step:** full build `mvn -o -B clean verify` and Python tests (local, macOS), started 2026-12-27 06:24, expected duration 15 to 25 minutes; then the PR and M4.

## Done since last handoff
- Phase review of mandate A (`reviews/mandate-A-phase-r1.md`): 1 major and 4 minors fixed, fixes approved in round 1 (`reviews/A-fixes-r1.md`, 1 minor open).
- T074 contract test, coverage rows, capability on 8.1, documents, approved in round 1, 3 minors.
- T073 tool `transfer_runtime_data`, approved in round 1, 3 documentation minors (handed to T074).
- T072a export, resume and deleteBlocked with preview and confirmation, approved in round 1, 2 minors (case of the id in the lock key, assertion on the new preview; handed to T073).
- T072 read guard and listing of blocked processes, approved in round 1, 4 minors: id form checked only after the PENDING record and fixed area in the guard text (handed to T072a), test with write off and runtimeData on (handed to T073), layout commit (done separately).
- T071 runner, parsers, port, adapter, capability `RUNTIME_TRANSFER` ("not yet verified"), approved in round 1, 3 layout minors (handed to T072).
- T070 export filter and `process` command forms, approved in round 1, 1 minor (D-5 names `CliCommand.Builder` instead of the factory method; corrected with T074).
- Claim, plan comment, M3, touch set r1, merge of `main`.

## Next step
The first open task in `tasks.md` (T070 to T074), through `d4ld4r-speckit-duo:implement`.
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
- Files changed at first outside the declared touch set A: `NodeSummary`, `NotConnectedException` (new), `docs/migration-001-to-002.md`, and in the tests `TestNodeConfig`, `CliTraceRunnerTest`, `StartCliPinProbeTest`, `ToolErrorExceptionTest`, `live/LiveTarget`, `live/ServerLogLiveTestSupport`. They are in touch set A since the amendments.
- `docs/setup.md` lists the audit outcomes; `unknown` must be added there with the first tool that emits it (T073/T074).

## Claims for verification
- T069 changed no production code. The full build below was run before T069.
- Full build `mvn -o -B clean verify` at 90c8cd83 (local, macOS): BUILD SUCCESS, 11962 tests (62 skipped), then 18 and 4, no failure. Python tests: 441, OK. CI on Linux and Windows has not run; it comes with the PR.
- `operate_server`, `manage_tags` and their schemas are unchanged (SC-009).

## Budget
Not metered in the pilot.
