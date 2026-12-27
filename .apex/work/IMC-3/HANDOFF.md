# Handoff — IMC-3 · Executing · 2026-12-27 · verification run 1

## Status
Verification round 1: CHANGES_REQUESTED (0 blocker, 2 major, 3 minor), PR https://github.com/D4lD4r/inubit-mcp-server/pull/150 verified at e539880e. The card goes back to Executing (M5). Not blocked, no flag, not merged.
Record: `specs/022-full-interface-coverage/reviews/verification-IMC-3-r1.md`. The commit after e539880e holds only this handoff and the record.
Branch `claude/022-imc-3-mandate-a`; last code commit faa6f598. Spec pin 2a9c3f2be3e4de30c613f329e9780f12b1512431. Tasks T067–T074 (incl. T072a) in `specs/022-full-interface-coverage/tasks.md`, plan in `plan.md` there.
Base: no predecessor (Requires: none); `main` 2a9c3f2b.

## Done since last handoff
- Own full build and Python tests (green on macOS), eight own mutations (all red), an own probe for FR-023, touch-set check, reading of the CI log.

## Next step
Update the local worktree of the branch (`git pull --ff-only`), then fix the two majors, each through the implementer and reviewer loop:
1. `RuntimeTransferSecretLeakTest.launcher()`: read the command with `spec.startCliArguments()` and `ScriptedProcessLauncher.execCommand(spec)`, as `OperationSecretLeakTest` does. Four tests fail on Windows today.
2. FR-023: the audit record of a refused admission must hold the cleaned inputs, the caller's reason and the client. First post `Touch set r5 (widened)` with `ChangeGuard.java` and `ChangeGuardTest.java`, then change them. Test: AS2 in `RuntimeTransferServiceTest`.
Then full build, Python tests, push, M4 again. The minors are optional.

## Open questions
- None. IMC-69 and IMC-64 are Applied, IMC-63 is Done.

## Decisions received
- IMC-69 (A): export preview wording. IMC-64 (A): no validate and no import. Both are in the spec.
- 2026-12-23, owner in the chat: the import of LS-1 is left out.
- CI is waived for the time being (decisions/0028). A check that ran and shows a defect in the code still counts.

## Assumptions, risks, gotchas
- The macOS and Linux builds do not show finding 1. On Windows the StartCLI arguments are inside one command line, so a test must use `startCliArguments()`, never `command()`.
- `ChangeGuardTest.neitherTheRefusalNorItsRecordRepeatAnInputValue` pins today's behaviour for US4. A separate `admit` for US5 leaves it valid.
- `in (…)`, several conditions with `AND` and an export without `--excludeModel` were not recorded in LS-1. Smoke step 6 of `quickstart.md` was not run.
- PR #149 (IMC-66) also changes `CHANGELOG.md` and `docs/tools.md`; the second one to merge has to update its branch.
- `README.md` does not list the new tool; that is T106 (mandate J).
- Full builds take 10 to 15 minutes; never two at the same time. An approval counts only when Daniel gives it in the chat.

## Claims for verification
- Only the two majors are open for round 2 (of at most 3); everything else of round 1 held at e539880e.

## Budget
Not metered in the pilot.
