# Handoff — IMC-41 · Executing · 2026-12-12 · execution run (APEX Executor)

## Status
Executing. T001 – T011 done (each approved by an independent task reviewer, `specs/027-windows-ci-git-starts/reviews/T0xx-r<n>.md`), pushed.
**Now running (started 2026-12-12 15:44):** local full build `mvn -B -ntp clean verify` for the T012 baseline, expected ~15–20 min; and the CI run of the draft PR on Linux and Windows, expected ~30 min.
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce`; plan/tasks @ `4d8a491f`.

## Done since last handoff
- T001 validation.md skeleton; T002–T003 `GitStarts` (per-instance `Counts`, JVM-wide facade); T004 `TestGit` (`run`, `runBytes`, `runIfPossible`); T005–T006 `GitStartsReport`, `GitStartsExtension`; T007 auto-detected registration (+ `GitStartsRegistrationTest`); T008 `gitStarts.run` = unit/serial/integration in pom.xml; T009 `ExportHarness`; T010 remaining direct git calls; T011 "Print git starts" in both CI jobs.

## Next step
T012: read `target/git-starts/*.txt`, tests run/skipped and `Total time` of the local build (log in the orchestrator scratchpad) and of the PR CI run (both jobs), record them in `validation.md` "Baseline before any change"; then mark the PR ready and take M4.

## Open questions
- None.

## Decisions received
- IMC-34 (2026-12-10, in session, Daniel): feature 028's mandates first; IMC-41 cut from `main`
  after IMC-45 and IMC-47 (both merged: `902eee25`, `7e037078`).
- Risk class medium (Daniel, in session, 2026-12-09).

## Tried and discarded
- None yet.

## Assumptions, risks, gotchas
- Plan and tasks come from `027-windows-ci-git-starts-plan` at `8cc3a40d`, merged into this branch
  (merge commit `28a66f8b`); the PR carries them to `main`.
- Worktree: `/Users/dadecker/Development/Privat/inubit-mcp-server-027a`.
- Full `mvn -B -ntp clean verify` takes ~15 min; run by the orchestrator, not inside subagents.
- T010 line numbers: `ImportSecretLeakTest` line 324, `DeploySecretLeakTest` line 412 on `7e037078`.
- Unrelated local changes in `.claude/skills/speckit-git-*` of the main checkout are not part of this mandate.
- Jira: cloudId `danieldecker.atlassian.net`; board moves only with `atlassian-apex-executor`.
- Minor findings worth a look by the verifier: `unattributed` only after the first class (extension has no afterAll, T006-r1); report header absent with a single file in Linux tail (T011-r1); `SecretLeakTest.gitObjects` now runs with GIT_CONFIG_NOSYSTEM/GLOBAL (T010-r1); acceptance grep of T010 also hits two fake `LaunchSpec` literals in `GitStartsTest` (T010-r1).

## Claims for verification
- None yet.

## Budget
Not metered in the pilot.
