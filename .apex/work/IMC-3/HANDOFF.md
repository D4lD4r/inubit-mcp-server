# Handoff — IMC-3 · Verifying · 2026-12-27 06:38 · execution run, T070 to T074 done, PR open

## Status
All tasks of the mandate are done: T067 to T074 (incl. T072a). PR: https://github.com/D4lD4r/inubit-mcp-server/pull/150
Branch `claude/022-imc-3-mandate-a`, updated from `main` 2a9c3f2b. Last code commit faa6f598; later commits change only the handoff.
Spec `specs/022-full-interface-coverage/spec.md` @ 2a9c3f2be3e4de30c613f329e9780f12b1512431.
Plan and tasks: `specs/022-full-interface-coverage/plan.md`, `tasks.md` T067–T074 (incl. T072a).

**Base check (decisions/0029):** neither the mandate nor its Intent IMC-1 has a predecessor (Requires: none). Base: `main` 2a9c3f2b.

## Done since last handoff
- T070 to T074, each approved in review round 1.
- Phase review of the whole mandate (`reviews/mandate-A-phase-r1.md`): 1 major and 4 minors. The major and the three minors in the touch set are fixed (`reviews/A-fixes-r1.md`, approved in round 1).
- Full build, Python tests, PR.

## Next step
Verification of the PR against US5 AS1, AS2, AS5 to AS13 and FR-014 to FR-017, FR-020, FR-023 to FR-026, by the verification agent.

## Open questions
- None. IMC-69 and IMC-64 are Applied, IMC-63 is Done.

## Decisions received
- IMC-69 (A): export preview wording, in the spec since PR #148. IMC-64 (A): no validate and no import, in the spec since PR #147.
- 2026-12-23, owner in the chat: the import of LS-1 is left out.
- CI is waived for the time being (decisions/0028).

## Open minors, not fixed
- `CliRuntimeTransferRunner.changeAnswer`: with a filter of about 1,000 characters or more, INUBIT's excerpt can be cut from an UNKNOWN result, because the message holds the whole command. The fixed text stays complete (A-fixes-r1).
- `ChangeGuard.refused` (from US4, outside the touch set): a refused admission is audited without the cleaned inputs and the client. It concerns all change tools; FR-023 asks for them. Candidate for a follow-up card.
- `contracts/configuration-delta.md:29` still says "two reads" of `runtimeData`; it is one, `listBlocked`. A contract, so not changed here.
- `data-model.md` does not list the internal component `RuntimeExport.unreadAnswer`; it never reaches the output.
- T067-r2 (two layout points); T068-r1 (no test for the connect-timeout branch in `InubitHttpClient.neverOpened`).

## Assumptions, risks, gotchas
- `in (…)` and several conditions with `AND` follow the vendor grammar and were not recorded in LS-1; neither was an export without `--excludeModel`.
- The smoke step 6 of `quickstart.md` was not run (no contact to a server in this run).
- `README.md` does not list the new tool; that is T106 (mandate J).
- PR #149 (IMC-66) also changes `CHANGELOG.md` and `docs/tools.md`. The PR that merges second has to update its branch.
- Full builds take 10 to 15 minutes; never two at the same time.
- An approval counts only when Daniel gives it in the chat.

## Claims for verification
- `mvn -o -B clean verify` at faa6f598 (local, macOS): BUILD SUCCESS, 12220 tests (62 skipped), then 18 and 4, no failure. Python tests: 441, OK.
- Not run: Linux and Windows (CI waived, decisions/0028).
- The files of the PR match touch set r4 (actual) on the card; no widening.
- `operate_server`, `manage_tags` and their schemas are unchanged (SC-009).

## Budget
Not metered in the pilot.
