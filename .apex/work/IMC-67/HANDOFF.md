# Handoff — IMC-67 · Verifying · 2026-12-27 · execution run 1

## Status
T011 to T022 done and reviewed, gate green on c0b5b77a (later commits change only review files, tasks.md and this handoff). PR: https://github.com/D4lD4r/inubit-mcp-server/pull/152. The card goes to Verifying (M4).
Branch `claude/029-imc-67-mandate-b` (worktree `.claude/worktrees/claude-029-imc-67-mandate-b`). Tasks T011–T022 in
`specs/029-import-new-connector-verify/tasks.md`, plan in `plan.md` there, spec pin bf83171030665af11f017346071c34763fd6add1.
Base (decisions/0029): requires IMC-66, Released, merged as d4ac465d (spec IDs FR-001 to FR-006 at bf831710, plan at ee912097).
The spec is unchanged since the pin; `main` was at d4ac465d at the claim.

## Done since last handoff
- T011 (round 1), T012 (round 1), T013 (round 2), T014 (round 2; round 1 found a random test and a nameless property that broke the whole mask).
- T015 (round 1, 1 minor).
- T016 (round 2; round 1 found a nameless reference that broke the whole mask).
- T017 (round 1, no finding): the report of artifact files comes from the mask.
- T018 (round 2; round 1 found a test that could not fail).
- T019 (round 1, 2 minor): repository files go through the same mask.
- T020 (round 2): the leak tests found a leak for exported artifacts (copies of a secret that only the archives know); fixed, the port method now takes the archives.
- T021 (round 2): documentation and changelog, limits of the masking included.
- T022 (round 1): gate, quickstart V-8 to V-12 and the table requirement → tests.

## Next step
Verification run (round 1) on the PR: check the claims below against the spec, own tests, evidence package, then M6 (risk class high: Awaiting approval) or M5.

## Open questions
- None.

## Decisions received
- CI waived (decisions/0028): the checks of the CI run locally.

## Tried and discarded
- A mask that knows only the files given to it (research D-9): misses secrets that only the archives hold (T020).
- A second port method with a default that ignores the archives: fails open, replaced by one method (T020, round 1).

## Assumptions, risks, gotchas
- `.specify/` is git-ignored: copied into the worktree, `feature.json` points to feature 029.
- Full builds are run by the orchestrator (about 15 minutes), subagents run targeted tests only. JDK: Temurin 21 as in CI.
- Repo is public: no customer or artifact names in code, tests, docs or commits.
- Line numbers in tasks.md refer to bf831710; in `ImportService.java` `verify()` is now at 1910, the report is written at 1449.
- PR #151 (IMC-52, Verifying) also changes `CHANGELOG.md`: whoever comes second rebases.
- Details that differ from research D-7 and D-9: `reviews/implementation.md`, "Mandate B".
- `data-model.md` and `research.md` (D-6, D-9) still name `reportMask(sent, server)`. They are outside the touch set; the final signature and the residual risk are in `reviews/implementation.md` (T020).
- The line diff of a report prints no context lines: a masking test proves something only if the line with the copy differs itself.
- Accepted residual risks of the search for copies: `reviews/implementation.md`, "Mandate B", and the limits in `docs/tools.md`.
- The conflict report (`.reports/conflict-<auditId>.diff`) still prints workspace files as they are; no spec ID covers it (research, last section).
- Not run: any import on a real server; SC-005 stays open until the release.

## Claims for verification
- US4 sc. 1 to 10, FR-006 (US4), FR-007 to FR-011, FR-013, SC-003 and SC-004 hold; tables in `specs/029-import-new-connector-verify/reviews/implementation.md`, "Mandate B gate (T022)".
- Gate: `mvn -B -ntp clean verify` 12547 tests, 0 failures, 62 skipped; Python tests 441, OK. macOS, Temurin 21.
- The verdict of the verification is unchanged (FR-004): the mask is built only after the first difference, and a mask that throws only leaves content out.
- No expected value of an existing test changed. The mutation checks of the leak tests turn red.
- The leak tests found a leak in T020 (copies of a secret of an exported artifact); fixed in the same task.
- The actual touch set equals the planned one without `FakeInubit` and `ImportHarness` (18 files), no widening; risk class stays high.
