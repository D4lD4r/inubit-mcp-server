# Handoff — IMC-41 · Executing · 2026-12-12 · execution run (APEX Executor)

## Status
Execution done, M4 next. T001 – T012 all `[X]` in `specs/027-windows-ci-git-starts/tasks.md`, each approved by an independent task reviewer (`specs/027-windows-ci-git-starts/reviews/T0xx-r<n>.md`; T002 and T004 in round 2, the rest in round 1). PR #129 (https://github.com/D4lD4r/inubit-mcp-server/pull/129) from `claude/027-imc-41-mandate-a`.
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce`; plan/tasks @ `4d8a491f`.

## Done since last handoff
- T001 – T011 as in the commits (`GitStarts`, `TestGit`, `GitStartsReport`, `GitStartsExtension`, registration, pom `gitStarts.run`, `ExportHarness`, remaining git calls, CI step).
- T012 baseline in `validation.md` "Baseline before any change (A)": Linux CI 11821/18/4 (skipped 61), 08:29; Windows CI 11983/18/4 (skipped 160), 18:20; local macOS 13:45; git starts total Linux 35043, Windows 34843, local 35044; ten slowest Windows classes (top: `RepositoryImportTest` 412.4 s).

## Next step
Verification run (APEX Verifier, P2-14 rule 5): check PR #129 against the spec in a separate worktree.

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
- SC-004 text no longer matches `main`: re-read from main CI run 48981189194 (7e037078): Linux 11793/18/4, Windows 11955/18/4 (skipped 160, was 157 in the SC text, cause not analysed). The branch adds 28 unit tests (GitStartsTest 20, GitStartsReportTest 7, GitStartsRegistrationTest 1); Mandate D compares against re-read + 28.
- Windows Maven time varies by minutes between runs of the same code (main 22:12, branch 18:20).
- Minor findings worth a look: `unattributed` stays at the previous class after the first class (no afterAll, T006-r1); Linux `tail` prints no header with a single report file (T011-r1); `SecretLeakTest.gitObjects` now runs with GIT_CONFIG_NOSYSTEM/GLOBAL (T010-r1); T010's acceptance grep also hits two fake `LaunchSpec` literals in `GitStartsTest` (T010-r1); validation.md SC-003 column shows only 9:28 (T012-r1).

## Claims for verification
- FR-006, Story 4 scenarios 1–2: every test JVM writes `target/git-starts/<run>-<pid>.txt` (local: 3 files; Windows CI: 7 files), both CI jobs print them (step "Print git starts", CI run 48987180651).
- Story 4 scenario 3 "before": baseline recorded on unchanged tests and unchanged `GitCli` (`git diff origin/main -- src/main` empty).
- FR-005: no assertion changed; FR-007: forks, groups, run order unchanged; FR-008: no production change.
- Local `mvn -B -ntp clean verify` EXIT=0 at `4439471f` (13:45); CI run 48987180651 green (build, windows) at `4439471f`. Later commits touch only validation.md, tasks.md, reviews and this handoff.

## Budget
Not metered in the pilot.
