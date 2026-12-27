# Handoff — IMC-3 · Verifying · 2026-12-27 · resume run after verification round 1

## Status
The two majors and minor 3 of verification round 1 are fixed and reviewed (approved, round 1). PR https://github.com/D4lD4r/inubit-mcp-server/pull/150 goes to verification round 2 (M4). Not blocked, no flag, not merged.
Branch `claude/022-imc-3-mandate-a`; last code commit 9fc0315c, later commits hold only this handoff and the review log. Spec pin 2a9c3f2be3e4de30c613f329e9780f12b1512431. Tasks T067–T074 (incl. T072a) in `specs/022-full-interface-coverage/tasks.md` are done.
Base: no predecessor (Requires: none); `main` 2a9c3f2b.

## Done since last handoff
- 2fa0ea48: `RuntimeTransferSecretLeakTest` reads the command from the StartCLI arguments (finding 1).
- 8fdfa2b1: a change refused at the admission is audited with inputs, reason and client (finding 2, FR-023). New `ChangeGuard.admit` with the caller's `ChangeAudit.Call`; the old forms are unchanged for `operate_server` and `manage_tags`.
- 17bacca8: INUBIT's excerpt survives a long filter (finding 3). 9fc0315c: test comment and import order.
- Record: `specs/022-full-interface-coverage/reviews/implementation.md`, last section.

## Next step
Verification round 2 of at most 3: check the diff c8e115c4..9fc0315c, then the evidence package.

## Open questions
- None. IMC-69 and IMC-64 are Applied, IMC-63 is Done.

## Decisions received
- IMC-69 (A): export preview wording. IMC-64 (A): no validate and no import. Both are in the spec.
- 2026-12-23, owner in the chat: the import of LS-1 is left out.
- CI is waived for the time being (decisions/0028). A check that ran and shows a defect in the code still counts.

## Assumptions, risks, gotchas
- The Windows fix has no local Windows run; the failure was only simulated on macOS by joining the command line.
- The audited `reason` is cut but not masked: a password typed there before any credentials were read is stored in clear text. The same holds for the other change tools; not fixed here.
- `operate_server` and `manage_tags` still audit a refused admission without inputs (US4, outside this card).
- Open minors of round 1: `contracts/configuration-delta.md:29` ("two reads") and `data-model.md` (`unreadAnswer`), both outside the touch set.
- `in (…)`, several conditions with `AND` and an export without `--excludeModel` were not recorded in LS-1. Smoke step 6 of `quickstart.md` was not run.
- PR #149 (IMC-66) also changes `CHANGELOG.md` and `docs/tools.md`; the second one to merge has to update its branch.
- `README.md` does not list the new tool; that is T106 (mandate J).
- Full builds take 10 to 15 minutes; never two at the same time. An approval counts only when Daniel gives it in the chat.

## Claims for verification
- Full build at 17bacca8 on macOS: `mvn -o -B clean verify`, 12229 tests (62 skipped), then 18 and 4, no failure. At 9fc0315c: 153 targeted tests and the 441 Python tests, no failure.
- Every admission refusal of `export`, `resume` and `deleteBlocked` leaves one `REFUSED` record with inputs, reason, client and, for a configured server, the account.

## Budget
Not metered in the pilot.
