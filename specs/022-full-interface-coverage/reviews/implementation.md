# Implementation log: 022-full-interface-coverage

Findings, decisions and checkpoints of the implementation phase (`d4ld4r-speckit-duo:implement`).

## T001 – Baseline (2026-11-12)

### 1. Feature 021 and the base of this branch

Feature 021 is **not merged** into `main` yet; another session is finishing it.

| Ref | Commit |
|---|---|
| `git merge-base HEAD origin/021-server-log-download` | `baaaf5a6` (T042: configuration view for the server-log opt-in, 2026-11-12) |
| `git merge-base HEAD origin/main` | `5ec65996` (chore(release): 0.9.1 (#83)) |
| `origin/021-server-log-download` at T001 | `2ac5775e` (14 commits past the base) |

This branch is based on the 021 branch at `baaaf5a6`, not on `main`.

Owner decision (2026-11-12): 022 starts in parallel on this branch as it is. The merge of 021 and
the rebase of this branch onto `main` are deferred until before the US1 PR is opened.

After the 021 merge and the rebase, the test count and the `ToolAnnouncementTest` lists below are
taken again before the US1 PR opens (021 still changes that test, e.g. it renames the 8.1 trace
announcement test), and the new values replace the references in sections 2 and 3.

### 2. Build and tests

Branch `022-full-interface-coverage` at `704d2ef3`, before any implementation change.
JDK 25.0.5, Maven 3.10.0, Python 3.15.2, macOS 27.2.

| Check | Command | Result |
|---|---|---|
| Java build | `mvn -o -q clean verify -DargLine=-Djava.io.tmpdir=/private/tmp/inubit-022-tmp` | green (exit 0) |
| Python tools | `python3 -I -m unittest discover -s tools/tests` | green, 441 tests OK |

Test count (from `target/surefire-reports` and `target/failsafe-reports`):

| Suite | Classes | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|---|
| surefire | 476 | 7843 | 0 | 0 | 58 |
| failsafe | 3 | 4 | 0 | 0 | 0 |
| **total** | 479 | **7847** | 0 | 0 | 58 |

Later checkpoints ("test count ≥ T001") compare against 7847 tests (surefire + failsafe),
0 failures, 0 errors.

Environment note (as in 021): the full build takes longer than 10 minutes, so run it detached
rather than through a wrapper with a 600 s limit (a first wrapped run was killed at that limit
with no failing test).

### 3. Tool list of `ToolAnnouncementTest` (SC-009 reference)

`src/test/java/de/dadecker/inubit/mcp/ToolAnnouncementTest.java` fixes these lists. The test
wires no write tools, so it announces read tools only.

Exact lists (`containsExactly` / `containsExactlyElementsOf`, announced order):

| Test | Configuration | Tools |
|---|---|---|
| `withoutAnOptInTheToolListIsUnchangedByFeature020` | `AUTO`, client home, no opt-in or `queueEntryRead: false` | `list_nodes`, `get_health`, `read_knowledge`, `record_knowledge`, `find_processes`, `query_logs`, `download_server_log`, `list_inventory`, `get_inventory_item`, `find_partners`, `export_artifacts`, `export_archives`, `check_artifacts` |
| `anOptedInAutoNodeWithAClientHomeAnnouncesTheQueueEntryRead` | `AUTO`, client home, `queueEntryRead: true` | `list_nodes`, `get_health`, `read_knowledge`, `record_knowledge`, `find_processes`, `query_logs`, `read_queue_entry`, `download_server_log`, `list_inventory`, `get_inventory_item`, `find_partners`, `export_artifacts`, `export_archives`, `check_artifacts` |
| `aClientHomeWithoutAnyUnsupportedSettingAnnouncesTheDownload` | `V8_1`, client home, `TraceMatrix.admittingEightOne()` | same 13 tools as the first row |
| `onTheProductionMatrixThe81TraceRecordingAnnouncesTheDownload` | `V8_1` and `AUTO`, client home, production matrix | same 13 tools as the first row |
| `theKnowledgeToolsFollowGetHealthEvenWithoutAnyReadTool` | two `V6_1` groups | first four: `list_nodes`, `get_health`, `read_knowledge`, `record_knowledge` |

Constant sets used by the other tests:
- `ALWAYS`: `list_nodes`, `get_health`, `read_knowledge`, `record_knowledge`, `check_artifacts`
- `READS`: `find_processes`, `query_logs`, `list_inventory`, `get_inventory_item`,
  `export_artifacts`, `export_archives`, `find_partners`

Tool count reference (SC-007): `src/main/java` has 22 tool names before this feature, the 14 above
plus the write tools `tag_artifacts`, `import_artifacts`, `set_active`, `deploy_release`,
`restore_backup`, `restart_process`, `kill_process`, `run_e2e_test`.

### 4. Plan defaults in force

The three open questions of `plan.md` ("Open questions for the owner") stay on their defaults
unless the owner overrides them:

1. US5 as rewritten (run-time data export as a change with write enablement and confirmation;
   archives stay on the INUBIT hosts).
2. `get_server_settings` as its own tool (not an `includeSettings` flag on `get_health`).
3. Version deletions offered within `deleteWorkflow` / `deleteModule`, under the objects opt-in
   and with a backup.

## Rebase onto main (2026-11-12, after T009)

Owner request: rebase onto the current `main`. `main` was at `f69e9b6a` (#85, tests kept out of
the real user home); feature 021 (PR #84) is still open. The whole branch (the 021 commits up to
T042 plus the 022 commits T001–T009) was rebased onto `f69e9b6a` without textual conflicts; the
old head is kept as `backup/022-pre-rebase` (local only). Full build afterwards
(`mvn -o -q clean verify -DargLine=-Djava.io.tmpdir=/private/tmp/inubit-022-tmp`): green, 7948
tests, 0 failures, 0 errors, 58 skipped. When PR #84 is squash-merged, this branch is moved with
`git rebase --onto origin/main <last 021 commit>` so that only the 022 commits are replayed.

## T011 – `server_settings` before its tool (2026-11-12)

T011 adds `SERVER_SETTINGS` in phase 2, before `get_server_settings` exists (T022). Until T025/T026
flip it, every 8.1 and 9.0 node lists `server_settings` under `notUsable` ("not yet verified"), and
a pinned 8.1 node reports `partially_supported`. This is accepted knowingly: phases 1–3 ship in
one PR (US1), so no release from this branch shows the capability without its tool; plan.md's
"capabilities per story" holds per PR. Later stories add their capability in their port task.

## T033 – `user_directory` before its tool (2026-11-13)

As for T011: T033 adds `USER_DIRECTORY` before `read_users` exists (T035). Until T037 flips it,
every 8.1 and 9.0 node lists `user_directory` under `notUsable` ("not yet verified"), and a pinned
8.1 node reports `partially_supported`. Accepted on the same terms: US2 ships as one PR, and T037
flips the capability before that PR is opened.

## Rebase onto main after the 021 merge (2026-11-12, after T021)

PR #84 (feature 021) was squash-merged as `913fdf93`. This branch was moved with
`git rebase --onto origin/main 2af6435e` (the last 021 commit, T042), so only the 33 commits of 022
were replayed; the old head is kept locally as `backup/022-pre-onto`. Conflicts, all resolved:

- `CapabilityMatrix` / `CapabilityMatrixTest` (T011): 021 now declares both server logs supported
  on 8.1 and 9.0; the merged matrix keeps that and adds `SERVER_SETTINGS` unsupported with "not yet
  verified" on 8.1 and 9.0; the test exclusions list only `SERVER_SETTINGS` (and partner
  management where it was excluded before).
- `Wiring.allowed` Javadoc (T011): both feature notes kept.
- `CliRunner` (T012, T019): 021 moved the pre-guard checks into `beforeTheGuard` and a deadline
  overload; the session result masking now uses `guard.acquire()`, `beforeTheGuard` calls the
  public `checkPin` from T019, and the `guarded` Javadoc keeps both notes.

Full build afterwards (`mvn -o clean verify -DargLine=-Djava.io.tmpdir=/private/tmp/inubit-022-tmp`):
BUILD SUCCESS. The T001 references (test count, `ToolAnnouncementTest` lists) are taken again
before the US1 PR opens, as noted in section 1.

## T023 – observation on shared error excerpts (2026-11-12)

While writing `ServerSettingsSecretLeakTest`, the implementer found that two older, shared
`ToolError` excerpts mask only *registered* secrets, not secret-named values such as
`password=…`:

- `InubitHttpClient`'s excerpt for an unexpected status (e.g. HTTP 500) holds the error body as
  received;
- `CliOutputClassifier.unexpected`'s excerpt for a failed session does not apply
  `SecretTextMasker`.

`get_server_settings` never passes these excerpts on (`UnavailablePart.of` keeps code, message,
cause and next step only; the test asserts no `excerpt` field), and the feature's own parsers mask
both kinds (`UnknownOutput`). Other tools that return a `ToolError` with its excerpt may show such
a value. This is outside 022's scope; it is a candidate for a separate fix (both excerpts through
`SecretTextMasker`, as `HelperFailures` and `UnknownOutput` do).

## References retaken before the US1 PR (2026-11-13, after T025)

Feature 021 is merged and this branch sits on `main` (`913fdf93` + #86). New references for the
later checkpoints and SC-007/SC-009:

- Test count: 8346 surefire tests (58 skipped) plus 4 failsafe tests, all green (full suite after
  T025 round 2).
- Tools: 23 (the 22 of `main` plus `get_server_settings`); `ToolAnnouncementTest`'s ordered lists
  now contain `get_server_settings` after `download_server_log` wherever a node may run 8.1.
- SC-007: +1 tool so far (US1), at most 10 in total.

## Paused 2026-11-13 after T024/T028b (branch `022-v90-settings-users`)

- Done: the 9.0 test server's new certificate adopted (owner: legitimate); T024 and T028b recorded,
  reviewed and committed with owner approval of the fixture diff.
- Next: T026 (US1 9.0 contracts and flip; adapt parsers to the 9.0 forms listed in research
  "Live recording T024/T028b", paragraph "For T026 and T037a"), then T037a (US2 9.0; `--who` has
  no `Toolset` row on 9.0, so decide how `logins` behaves there; `Additional user group` row), then
  T038a (docs, CHANGELOG, PR). T026 was started and stopped before any change.
- Outside this branch: the profile's stage `kon` has the placeholder pin `<fingerprint>`, which
  makes the profile unloadable until the real pin is set.

## T074 – delivery of US5 (2026-12-27)

- `transfer_runtime_data` is supported on INUBIT 8.1: the rows of `process listBlocked`, `export`
  (with `--filterExpression` and `--excludeModel`), `resume` and `deleteBlocked` are reachable;
  9.0 waits (`9.0-followup`). `process validateExport` and `process import` are excluded on both
  lines (IMC-64).
- Export without `--excludeModel` was not recorded as a command of its own; it sends the recorded
  `export` and `--filterExpression` forms without the option.
- The `in (...)` form and several conditions joined with `AND` follow the vendor grammar (research
  D-5); LS-1 did not record them.
- New contract test observed failing first: 3 of 7 (rows, exclusions, gate); the 4 replays of the
  recordings passed before the flip.
- Targeted tests afterwards: 1643 run, 0 failures, 5 skipped. No server was contacted.

## Fixes after verification round 1 of mandate A (2026-12-27)

Findings: `verification-IMC-3-r1.md`. Independent review of the fixes, round 1: APPROVED, 3 minor.

- Finding 1 (Windows): `RuntimeTransferSecretLeakTest` reads the command from the StartCLI arguments
  (2fa0ea48). With a joined command line, simulated on macOS, the old version failed in the same four
  tests as the CI; no Windows run was made.
- Finding 2 (FR-023): `ChangeGuard` has a second form of `admit` that records a refusal on the audit of
  the caller, so a refused `export`, `resume` or `deleteBlocked` keeps its inputs, reason and client
  (8fdfa2b1). `operate_server` and `manage_tags` still use the first form and behave as before.
- Finding 3 (minor): the message of an `UNKNOWN` change names only the command, not the filter
  (17bacca8).
- Two of the three minors of the review (a test comment, an import order) are fixed. Open: the audited
  `reason` is cut but not masked. A password typed there before any credentials were read reaches the
  audit file in clear text; this holds for every change tool and is a candidate for a separate fix.
- Findings 4 and 5 (minor, documents) are open; both files are outside the touch set.

## Mandate B – uploads, secret entries, REST writes (T075–T078a, 2026-12-27)

- No tool is announced; no PUT or DELETE endpoint is registered. The first upload tool comes with mandate C.
- The private copy uses the port `PrivateFileSystem` instead of `OwnerOnlyFolders` (D-11), because it is
  owner-only on Windows as well.
- `SecretEntryPort` hands no value to the application layer; the value is read in the adapter layer.
- No real PUT answer is recorded, so the form `ResponseData` expects (JSON object with a text
  `responsedata`) is an assumption for the mandates that record one.
- Open before the first upload tool (docs/backlog.md): an upload folder that contains
  `~/.inubit-mcp`, and a timeout for uploads.
- Reviews: T078 took two rounds, every other task one; phase review of the whole diff APPROVED, its
  minor findings fixed or recorded.
- Full build on macOS after merging main (d4ac465d): 12452 tests, 0 failures, 62 skipped; Python: 441 OK.
  Not run: Windows and Linux builds, live tests. No server was contacted.

## Mandate C – objects (T079–T081c, from 2026-12-27)

- T081 was built before T079 and T080, because it uses only existing exports. Review: round 1
  CHANGES_REQUESTED (2 major), round 2 APPROVED (3 minor). The task stays open until the owner answers
  IMC-72: `restore_backup` refuses an object that no longer exists, while `quickstart.md` (smoke step 7) and
  `live-checks.md` (LS-9 step 4) expect it to bring a deleted workflow back.
- A workflow backup is the export of the diagram group with the history; it is refused if the export does
  not hold the workflow. No history form of a module export is recorded (asked in T079).
- The history holds no content of older versions, so the deletion of one version cannot be undone from the
  backup. D-15 says so now; the preview of T081a has to say it.
- For T081a: after its re-read the service records the state the change left in the manifest
  (`BackupStore.update`, `intendedState` by object name); without it `restore_backup` refuses the backup.
- Open minor of round 2: no direct test of the new method of `V81ArtifactAdapter`.
- Before `importMetadata` is built: IMC-71 (an upload folder that contains `~/.inubit-mcp`).
