# Handoff — IMC-52 · Executing · 2026-12-27 · execution run 1

## Status
T075 to T077 done (review round 1 APPROVED each). T078 in progress; expected duration 45 to 90 minutes.
Branch `claude/022-imc-52-mandate-b` from `main` 51cc79b1. Spec pin 4b4b97acc67576e5644ba31b5bc16951fbda72bd: FR-021, FR-022 (inputs only).
Plan, tasks: `specs/022-full-interface-coverage/plan.md` ("Mandates"), `specs/022-full-interface-coverage/tasks.md` T075–T078a. Reviews: `specs/022-full-interface-coverage/reviews/T075-r1.md` and following.
Base: predecessor IMC-3 (spec 2a9c3f2be3e4de30c613f329e9780f12b1512431, plan e38bdcb6), merged as 51cc79b1; FR-021 and FR-022 unchanged, no effect on this mandate.

## Done since last handoff
- T077: named secret entries from the credential store, wired with the login names of the whole profile.

## Next step
T078: REST PUT, DELETE, multipart and `ResponseData`.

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
- `UploadFile.channel()` is safe against a replaced file, not against a file rewritten in place after `open`; `privateCopy()` detects that by hash. The REST upload of T078 must send exactly `size()` bytes and must not complete a request whose bytes do not match `sha256`.
- `PrivateUploadCopy` uses the port `PrivateFileSystem` (owner-only on POSIX and Windows) instead of `OwnerOnlyFolders` named in D-11 (POSIX only).
- Open minor findings, to be fixed in one cleanup before the PR:
  - T075 r1: LiveTarget.java:331 line wrap of config.uploads()
  - T075 r1: ConfigValidatorTest.java:26 import order DisabledOnOs
  - T076 r1: PrivateUploadCopy.java:54 map UnsupportedOperationException, with a test
  - T076 r1: PrivateUploadCopy.java:48 delete the directory when createFile fails
  - T076 r1: PrivateUploadCopy.java:55 own cause and next step for a failed local copy
  - T076 r1: PrivateUploadCopy.java:78 no cast to FileChannel
  - T077 r1: NodeSecrets.unreadable next step by failure kind, with a test

## Claims for verification
- See the reviews per task; nothing claimed beyond them yet.

## Budget
Not metered in the pilot.
