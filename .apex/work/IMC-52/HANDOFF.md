# Handoff — IMC-52 · Executing · 2026-12-27 · execution run 1

## Status
All tasks and fixes are done and reviewed; main (d4ac465d) is merged. Running now: full offline build (expected 10 to 15 minutes), then the Python tests.
Branch `claude/022-imc-52-mandate-b` from `main` 51cc79b1. Spec pin 4b4b97acc67576e5644ba31b5bc16951fbda72bd: FR-021, FR-022 (inputs only).
Plan, tasks: `specs/022-full-interface-coverage/plan.md` ("Mandates"), `specs/022-full-interface-coverage/tasks.md` T075–T078a. Reviews: `specs/022-full-interface-coverage/reviews/T075-r1.md` and following.
Base: predecessor IMC-3 (spec 2a9c3f2be3e4de30c613f329e9780f12b1512431, plan e38bdcb6), merged as 51cc79b1; FR-021 and FR-022 unchanged, no effect on this mandate.

## Done since last handoff
- Fixes of the phase review (`reviews/B-phase-fixes-r1.md`, APPROVED).

## Next step
Read the build result, open the PR, M4.

## Open questions
- None.

## Decisions received
- CI is waived for the time being (decisions/0028). The checks run locally.

## Assumptions, risks, gotchas
- `domain` and `application` may not use `infra.Secret` or `config` types (PackageBoundaryTest). `SecretEntryPort` never hands a value to the application layer; the value is read in the adapter layer through `NodeSecrets.entry`.
- No PUT or DELETE endpoint is registered or added to `RestEndpoint` constants: endpoints belong to the later mandates. The write methods are tested without a new production endpoint.
- A `NodeSecrets` built without the login names of the whole profile refuses every secret entry (fail closed).
- The current touch set is the newest comment `Touch set r<n>` on IMC-52.
- Full builds take 10 to 15 minutes; never two at the same time.
- `UploadFile.channel()` is safe against a replaced file, not against a file rewritten in place after `open`; `privateCopy()` detects that by hash. The REST upload checks size and `sha256` while it sends; a file that does not match is never sent completely.
- `PrivateUploadCopy` uses the port `PrivateFileSystem` (owner-only on POSIX and Windows) instead of `OwnerOnlyFolders` named in D-11 (POSIX only).
- REST uploads use the ordinary request timeout of the node (`timeout`, built-in default 5 s). The spec sets no upload timeout. `docs/setup.md` (T078a) must say that a large upload over a slow link needs a higher `timeout`; whether uploads get a timeout of their own is for the first mandate with an upload tool (C, D) to decide.
- `ResponseData` expects an empty body or a JSON object with a text `responsedata`; no real PUT answer is recorded yet. The mandates that record one may have to widen it. A refusal text is matched exactly.
- `--check-config` prints the `Uploads:` line only when a folder is set.
- Open decisions before the first upload tool, in `docs/backlog.md`: an upload folder that contains `~/.inubit-mcp` is accepted; uploads have no timeout of their own.
- A folder swapped for a link before the open and back before the second check is not noticed (Javadoc of `UploadFiles.open`).

## Claims for verification
- See the reviews per task; nothing claimed beyond them yet.

## Budget
Not metered in the pilot.
