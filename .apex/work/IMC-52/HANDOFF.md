# Handoff — IMC-52 · Awaiting approval · 2026-12-27 · verification run 1

## Status
Verification round 1 of 3: APPROVED (0 blocker, 0 major, 3 minor), record `specs/022-full-interface-coverage/reviews/verification-IMC-52-r1.md`. PR https://github.com/D4lD4r/inubit-mcp-server/pull/151 is open. Risk class high: a human decides M8 or M9.
Branch `claude/022-imc-52-mandate-b`, last code commit 3fb91c07, `main` d4ac465d (IMC-66) merged. Later commits hold only the review log and this handoff.
Spec pin 4b4b97acc67576e5644ba31b5bc16951fbda72bd: FR-021, FR-022 (inputs only). Tasks T075–T078a in `specs/022-full-interface-coverage/tasks.md` are done; plan in `specs/022-full-interface-coverage/plan.md` ("Mandates").
Base: predecessor IMC-3 (spec 2a9c3f2be3e4de30c613f329e9780f12b1512431, plan e38bdcb6), merged as 51cc79b1; FR-021 and FR-022 unchanged, no effect on this mandate.

## Done since last handoff
- Own full build, Python tests, 9 probes and 17 mutations at b22f4503; spec, touch set and risk class checked.

## Next step
Accountable human: accept (M8) or reject with a reason (M9). After M8 the integration run merges PR 151.

## Open questions
- None.

## Decisions received
- CI is waived for the time being (decisions/0028). The checks ran locally.

## Tried and discarded
- Adding a PUT or DELETE endpoint for the tests: endpoints belong to the later mandates. The tests use the package-private `write`.

## Assumptions, risks, gotchas
- `UploadFile.channel()` is safe against a replaced file, not against a file rewritten in place after `open`; `privateCopy()` detects that by hash. The REST upload checks size and `sha256` while it sends; a file that does not match is never sent completely.
- `PrivateUploadCopy` uses the port `PrivateFileSystem` (owner-only on POSIX and Windows) instead of `OwnerOnlyFolders` named in D-11 (POSIX only).
- REST uploads use the ordinary request timeout of the node (`timeout`, built-in default 5 s). The spec sets no upload timeout. `docs/setup.md` (T078a) must say that a large upload over a slow link needs a higher `timeout`; whether uploads get a timeout of their own is for the first mandate with an upload tool (C, D) to decide.
- `ResponseData` expects an empty body or a JSON object with a text `responsedata`; no real PUT answer is recorded yet. The mandates that record one may have to widen it. A refusal text is matched exactly.
- `--check-config` prints the `Uploads:` line only when a folder is set.
- Open decisions before the first upload tool, in `docs/backlog.md`: an upload folder that contains `~/.inubit-mcp` is accepted; uploads have no timeout of their own.
- A folder swapped for a link before the open and back before the second check is not noticed (Javadoc of `UploadFiles.open`).
- `ResponseData`, the upload types and the secret entries have no caller yet; that is intended (basis for mandates C to G).
- Full builds take 10 to 15 minutes; never two at the same time. A hook refuses plain `mvn` in Bash; use `ctx_execute`.

## Claims for verification
- All checked in round 1; the number of tests is 12450, not 12452.
- The CI job `windows` at b22f4503 is red through a flaky test this PR does not touch; it is green at fc62fd09 with the same code.
- Full offline build at 3fb91c07 on macOS: 12452 tests, 0 failures, 62 skipped. Python tests: 441, OK. Not run: Windows and Linux builds, live tests.
- The five test classes of the card exist and pass; T078 was sent back once because the streaming test did not detect a buffered file (`reviews/T078-r1.md`, `T078-r2.md`).
- No new tool, no new endpoint, no new dependency. No secret value in messages, logs or `toString`.
- Reviews: `specs/022-full-interface-coverage/reviews/T075-r1.md` to `T078a-r1.md`, `B-fixes-r1.md`, `mandate-B-phase-r1.md`, `B-phase-fixes-r1.md`.

## Budget
Not metered in the pilot.
