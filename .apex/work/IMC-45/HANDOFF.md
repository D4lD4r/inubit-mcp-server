# Handoff — IMC-45 · Verifying → Awaiting approval (M6) · 2026-12-10 · verification run 1

## Status
Mandate A of feature 028 verified: PR #127 (https://github.com/D4lD4r/inubit-mcp-server/pull/127),
branch `claude/028-imc-45-mandate-a`, code at `d1697728` (head `9c56e118` before this commit).
Verdict APPROVED, 0 blocker, 0 major, 4 minor:
`specs/028-import-protocol-missing/reviews/verification-r1.md`. Spec `spec.md` at main `294e30d7`.
Risk class medium → `Awaiting approval`; the Product Engineer decides M8 (accept) or M9 (reject).

## Done since last handoff
- Own worktree at `9c56e118`: `mvn -B clean verify` green (11794 tests, 0 failures), Python 441 OK.
- Mutation check: pre-028 mapping in `CliImportRunner` makes 23 tests fail in 5 classes.
- Touch set, plan artifacts, pinned spec, deploy-path parity checked; spec items mapped in the
  verification record.

## Next step
Daniel (Product Engineer) reviews the evidence package on IMC-45 and PR #127 and decides M8 or M9.
Do not merge before then. After M8 the integration step merges; no version may be cut until
Mandate B (IMC-47) is merged too.

## Open questions
- None.

## Decisions received
- None in this run. Earlier: A and B ship in one release (T017 r2, contracts §6).

## Tried and discarded
- Nothing.

## Assumptions, risks, gotchas
- Windows CI for `9c56e118` was still running at verdict time; the same code was green on Windows
  at `d1697728` (run 48543809420).
- Release coupling with IMC-47 (minor 3 of the verification record).
- For IMC-47: `DeployHarness` scrubber gap; "until mandate B" lines in docs/CHANGELOG;
  `ImportService.protocolOrFailure` still used by `NodeDeployer`.
- Full `mvn -B clean verify` takes ~15 min; run it from a detached script.
- Repo is public: no customer or artifact names.

## Claims for verification
- Evidence package: `reviews/verification-r1.md`, `reviews/implementation.md`, task reviews
  `reviews/T0xx-r<n>.md`, `reviews/CI-WIN-r1.md`.

## Budget
Verification run 12:41–14:09; 1 full local build, 1 targeted mutation build, Python tests.
