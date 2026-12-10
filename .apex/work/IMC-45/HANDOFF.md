# Handoff — IMC-45 · Executing → Verifying (M4) · 2026-12-10 · execution run 1

## Status
Mandate A of feature 028 (T001–T018, T016 removed) implemented on branch `claude/028-imc-45-mandate-a`, PR #127
(https://github.com/D4lD4r/inubit-mcp-server/pull/127). Every task approved by an independent task
reviewer (`specs/028-import-protocol-missing/reviews/T0xx-r<n>.md`). Spec
`specs/028-import-protocol-missing/spec.md` at main `294e30d7`; plan and tasks from
`028-import-protocol-missing-plan` (`ea47ed43`/`50edf89c`), carried in this PR.
Gate (T018) at `1e35a7e5`: `mvn -B clean verify` exit 0, 11794 tests (baseline 11741, +53 new),
0 failures; Python 441 OK (`reviews/implementation.md`). PR CI green at `d1697728` (build,
windows, CodeQL) after the Windows test fix (`reviews/CI-WIN-r1.md`).

## Done since last handoff
- Claim, plan comment, M3. Tasks T001–T018 through `d4ld4r-speckit-duo:implement`; all approved in
  round 1 except T017 (round 2). Full build green after phases 2, 3 and at the gate.
- Import path: `ImportPort` returns `ImportOutcome`; `CliImportRunner` classifies an unreadable
  protocol as `ProtocolMissing` with masked `RawOutput`; `ImportService.send` and
  `rollbackArtifacts` keep the raw output (`RawOutputReport`, `MissingProtocol`) and judge by the
  verify re-export; descriptions, docs/tools.md, CHANGELOG updated.
- PR #127 opened; Windows CI fixed in the tests (host-decoded expected stdout).

## Next step
Verification run (APEX Verifier): check PR #127 against spec US1, US4, US5 sc. 1–2, FR-001–FR-005,
FR-008–FR-012 (import path), SC-001, SC-002, SC-004, SC-005, in its own worktree.

## Open questions
- None.

## Decisions received
- Plan run (in session, Daniel): IMC-34's mandates before IMC-15's on the shared test files.
- T017 (review round 1 → 2): contracts §6 wins over plan-r2 minor 6's narrower wording; the
  `restore_backup` description uses the §6 sentence for both backup kinds, so mandates A and B
  must ship in the same release (minor 6 option "A and B in one [Unreleased] release").

## Tried and discarded
- A `restore_backup` sentence limited to development backups (T017 r1): contradicted contracts §6.
- Comparing the missing-protocol raw stdout with the raw CRLF fixture bytes: on Windows
  `OutputDecoder` turns CRLF into LF (feature 013); the tests now expect the host-decoded text.

## Assumptions, risks, gotchas
- Release: do not release mandate A alone; the `restore_backup` description claims re-export
  judging for deployment backups too, which only Mandate B (IMC-47) delivers.
- For Mandate B (IMC-47): DeployHarness does not register the test password with its SecretScrubber (T015 notes); Mandate B (IMC-47) leak checks need the same fix ImportHarness got in T015. docs/tools.md (restore_backup section, failure model) and CHANGELOG [Unreleased] say deploy_release and deployment-backup restores still treat a missing protocol as IMPORT_FAILED "until mandate B"; Mandate B (IMC-47) must update those lines. The restore_backup DESCRIPTION already uses the contracts §6 sentence for both backup kinds (minor 6 option: A and B ship in one release). `ImportService.protocolOrFailure` is still used by
  `NodeDeployer` (T004 mechanical mapping) until B replaces it.
- Known gap (minor, T006/T018 reviews): no runner-level test that a truncated import stays
  `IMPORT_FAILED` (the code checks `truncated()` first; covered at classifier level).
- Full `mvn -B verify` takes ~15 min; the context-mode hook refuses plain `mvn` in agent sessions
  and kills its wrapper after 600 s. Run full builds from a detached script and wait for the exit code.
- Repo is public: no customer or artifact names; fixtures use `SPIKE_*`, `jdoe` only.

## Claims for verification
- Task reviews: `specs/028-import-protocol-missing/reviews/T001-r1.md` … `T018-r1.md` (`T017-r2.md`),
  `CI-WIN-r1.md`.
- Gate record and quickstart table V-1–V-6, V-12 (import part), V-13, V-14: `reviews/implementation.md`.
- Changed-test evidence for SC-005 (OwnStaleMarkTest trigger): `reviews/implementation.md`, T005.

## Budget
Run 08:42–13:40; 38 subagent runs (implementer and reviewer), 3 full local builds, 2 CI runs.
