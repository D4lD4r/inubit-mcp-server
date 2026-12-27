# Verification of mandate B (IMC-52), round 1

**Verdict**: APPROVED (0 blocker, 0 major, 3 minor) | **Date**: 2026-12-27 | **By**: APEX verification run, independent of the execution run

**Verified**: PR #151 at b22f4503 (last code commit 3fb91c07, `main` d4ac465d merged), against `spec.md` FR-021 and FR-022
(pin 4b4b97ac; both unchanged since), research D-8 to D-11, `contracts/configuration-delta.md` and `data-model.md`.

## Requirements

| Item | Evidence | Result |
|---|---|---|
| FR-021: absolute path, regular file, no link in the path, inside `uploads.folders`, size limit per type | `UploadFilesTest`, own probes (sibling folder with the same prefix, dangling link, named pipe, limit inclusive), mutants 1 to 4 | met |
| FR-021: off by default, limits and defaults, 1 KiB to 4 GiB | `UploadsConfigTest`, `ConfigLoaderTest`, `ConfigValidatorTest`, mutants 16 and 17 | met |
| FR-021, D-11: what was checked is what is sent | own probes: file replaced by rename (the checked bytes go out), rewritten in place (never complete), grown (only the checked bytes), body sent twice (equal) | met |
| D-11: private copy owner-only, hash verified, deleted at the end and on shutdown | `UploadFilesTest`, mutants 5 to 7 | met |
| FR-022: secret only by entry name, own namespace, never a login entry, missing or unreadable refused, none on AWS nodes | `SecretEntryNameTest`, `NodeSecretsEntryTest`, mutants 10 to 12 | met |
| D-8: PUT, DELETE, multipart, verb check, permit, streaming, `responsedata` | `InubitHttpClientWriteTest`, `ResponseDataTest`, mutants 8, 9, 13 to 15 | met |
| Non-goals: no tool, no new endpoint, no dependency | diff: no schema, no `pom.xml`; `RestEndpoint` gains only the two method names | met |

## Findings

1. [minor] `docs/backlog.md`, "Open decisions before the first upload tool": an upload folder that contains `~/.inubit-mcp` (for example
   `~`) is accepted, so files of the server data directory could be uploaded. The contract refuses only a folder inside it, so this is no
   deviation, and no tool uploads yet. To decide before the first upload tool (mandate C or D).
2. [minor] Uploads use the node's `timeout` (default 5 s), which is short for a library of up to 200 MiB. Documented in `docs/setup.md`
   and in the backlog. To decide in the same place.
3. [minor] Handoff and PR name 12452 tests; the own build counts 12450 in the main run. The reports of both worktrees agree class by class
   (687 classes), so no test is missing; only the number is wrong.

## Own runs (separate worktree at b22f4503, macOS)

| Check | Result |
|---|---|
| `mvn -o -B clean verify` | BUILD SUCCESS, 11:09 min; 12450 (62 skipped) + 18 + 4 tests, no failure |
| `python3 -I -m unittest discover -s tools/tests` | 441, OK |
| own probes (not committed) | 9, no failure |

## CI (no condition, decisions/0028; it ran all the same)

- b22f4503, run 52086531883: `build` (Linux) and CodeQL green, `windows` **red**: 12612 tests, 1 error,
  `WindowsProcessTreeTest.afterTheTimeoutNoProcessOfTheTreeIsAlive` repetition 10, "Failed to delete temp directory".
- Not counted as a finding of this PR: run 52086475548 at fc62fd09 has the same code (only `HANDOFF.md` differs) and its `windows` job is
  green; the PR changes neither the test nor `adapter/cli`. The `windows` job of the IMC-66 branch (run 52079865959) failed the same way in
  `SystemProcessLauncherTest`. The flaky clean-up of temp folders on Windows is a candidate for a card of its own.
- The new test classes ran on Windows without a failure (6 of 39 cases of `UploadFilesTest` skipped there).

## Own mutations

One at a time, with 750 targeted tests (green without a mutation); the classes restored after each. All 17 were found.

| # | Mutant | Red |
|---|---|---|
| 1 | link check of the path elements removed | 3 |
| 2 | folder check removed | 1 |
| 3 | size limit removed | 8 |
| 4 | checks after the open removed | 2 |
| 5 | hash of the private copy not compared | 1 |
| 6 | private copy not deleted on close | 2 |
| 7 | private copy not deleted on shutdown | 1 |
| 8 | hash not compared while a REST upload is sent | 1 |
| 9 | `Multipart.toString` shows field values | 1 |
| 10 | secret entry not registered with the scrubber | 2 |
| 11 | login names of the profile not checked | 1 |
| 12 | suffix rule of the entry name removed | 6 |
| 13 | every `responsedata` text counts as a refusal | 2 |
| 14 | permit of another node accepted | 1 |
| 15 | verb of the endpoint not checked | 1 |
| 16 | upload folder may be a link | 1 |
| 17 | upper limit of `maxBytes` not checked | 7 |

## Touch set and risk

- 48 changed files: 36 match `Touch set r5 (actual)` exactly, the other 12 are work state (`tasks.md`, `HANDOFF.md`, review files).
- Widened against the card by `LiveTarget.java` and `ServerLogLiveTestSupport.java` (r2). The conditions of decisions/0031 hold: the test
  sources do not compile without the new constructor argument, no other mandate was in Executing, no contract, no protected path, no new
  dependency, behaviour unchanged.
- No workflow file, `pom.xml` or threshold changed. Risk class stays high.

## Not verified

- Nothing was sent to an INUBIT server. No real answer of a PUT is recorded yet, so the form `ResponseData` expects is an assumption.
- The credential stores of Windows and Linux were not read for a secret entry; the tests use a fake store.
