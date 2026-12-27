# Handoff — IMC-3 · Awaiting approval · 2026-12-27 · verification run, round 2

## Status
Verification round 2: APPROVED (0 blocker, 0 major, 4 open minor). PR https://github.com/D4lD4r/inubit-mcp-server/pull/150 waits for the human approval (M8), risk class high. Not blocked, no flag, not merged.
Branch `claude/022-imc-3-mandate-a`; verified at d04e637a (last code commit 9fc0315c), later commits hold only this handoff and the verification record. Spec pin 2a9c3f2be3e4de30c613f329e9780f12b1512431. Tasks T067–T074 (incl. T072a) in `specs/022-full-interface-coverage/tasks.md` are done.
Base: no predecessor (Requires: none); `main` 2a9c3f2b.

## Done since last handoff
- Fixes of round 1 checked, full build, Python tests and six own mutations: `specs/022-full-interface-coverage/reviews/verification-IMC-3-r2.md`.

## Next step
Daniel Decker decides M8 (accept) or M9 (reject with reason). After M8 the integration run checks the base, merges PR #150 and takes M10.

## Open questions
- None. IMC-69 and IMC-64 are Applied, IMC-63 is Done.

## Decisions received
- IMC-69 (A): export preview wording. IMC-64 (A): no validate and no import. Both are in the spec.
- 2026-12-23, owner in the chat: the import of LS-1 is left out.
- CI is waived for the time being (decisions/0028). A check that ran and shows a defect in the code still counts.

## Assumptions, risks, gotchas
- PR #149 (IMC-66) also changes `CHANGELOG.md` and `docs/tools.md`; the second one to merge has to update its branch. A trial merge had no text conflict.
- The audited `reason` is cut but not masked: a password typed there before any credentials were read is stored in clear text. The same holds for the other change tools; candidate for a separate card.
- `operate_server` and `manage_tags` still audit a refused admission without inputs (US4, outside this card).
- Open minors of round 1: `contracts/configuration-delta.md:29` ("two reads") and `data-model.md` (`unreadAnswer`), both outside the touch set.
- `in (…)`, several conditions with `AND` and an export without `--excludeModel` were not recorded in LS-1. Smoke step 6 of `quickstart.md` was not run.
- `README.md` does not list the new tool; that is T106 (mandate J).
- Full builds take 10 to 15 minutes; never two at the same time.

## Claims for verification
- None open.

## Budget
Not metered in the pilot.
