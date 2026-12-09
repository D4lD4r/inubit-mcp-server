# Handoff — IMC-15 · Spec review → Planning · 2026-12-09 · run spec-review-2 (amendment)

## Status
Spec review run (APEX Verifier, started by handover after I12). Round 2 of the amendment:
**APPROVED** (no blocker, no major, 4 minor), `specs/027-windows-ci-git-starts/reviews/spec-r2.md`
(commit `99ba7d37`). PR #124 merged into `main` as `0172ccce` after green CI. I14 taken
(Spec review → Planning). Next: plan run.

## Done since last handoff
- Spec review round 2 by `d4ld4r-speckit-duo:spec-reviewer`, given paths only. All four round-1
  majors resolved; minors of round 1 resolved except the measurable heap bound (FR-012).
- Intent check: no change of business requirements beyond the re-shaped Intent, no change of
  system architecture (interface, callers and writes of `GitCli` unchanged; reuse store in memory).
- PR #124 squash-merged (`0172ccce`).

## Previous run (specify-5)
Attended specify run (APEX Executor, started by Daniel by hand, owner actions IMC-36 / IMC-37).
IMC-15 was back in `Specifying` after spec review round 1 of the amendment (I13, changes
requested, `specs/027-windows-ci-git-starts/reviews/spec-r1.md`: 4 major, 6 minor). Spec revised on
branch `027-windows-ci-git-adapter` (commit `02f3055f`), PR #124 updated; I12 taken (Specifying →
Spec review). Next: spec review round 2 of the amendment →
`specs/027-windows-ci-git-starts/reviews/spec-r2.md`.

### Done in specify-5
- Major 1 (reuse of a `show` answer after its commit was removed): decided by Daniel in session,
  no; FR-011 now requires the same call to confirm the commit still exists before a reused answer
  is returned. Edge case and Story 5 scenario 1 updated.
- Major 4 (may writes change): decided by Daniel in session, no; FR-010 says writes are not
  changed; Out of Scope names them.
- Major 2 (failure wording of a combined git start): FR-010 keeps exception type, and for
  `ToolErrorException` error code, likely cause and next step; the message may name another git
  subcommand; `IllegalArgumentException` messages stay identical.
- Major 3 (FR-013 test-first): start-count tests written first and seen failing; result tests are
  characterization tests that pass before and after.
- Minors: FR-012 (byte limit safe for the default heap, nothing kept on disk, thread-safety limited
  to the reuse store); estimate in Background and Assumptions (re-measurement decides); Story 5
  scenario 4 (what "the same" means, checked by caller tests); scenario 1 ("empty repository"
  merged into "repository without any commit").
- Clarifications: new session for this round; headings of the first-shaping sessions now point to
  `reviews/shaping-1/`. Quality checklist re-validated.

## Next step
Plan run (APEX Executor) on `main` at `0172ccce` or later. It continues from the draft plan,
research D-1 – D-9 and measurements on branch `027-windows-ci-git-starts-plan` (commit `7f2e7e71`;
that branch predates the amendment and needs a rebase or merge of `main`). The plan run should
take the four minor findings of `spec-r2.md` into account:
- FR-011 / edge case: key reuse by the full commit id; abbreviated ids are resolved first.
- FR-011 / FR-012: confirm the commit and the path's object; keep a reuse store only if the
  measurement shows a gain beyond combining the starts of `show` (e.g. `cat-file --batch`).
- FR-012: state the byte limit per instance, the number of `GitCli` instances `Wiring` creates per
  profile (lines 599, 727, 737) and the total.
- Story 4 sc. 3: measure the baseline before any test class is converted and before `GitCli`
  changes.

## Open questions
- None. The Intent card text still says "Risk class: low, test code only"; updating it is the
  Product Lead's (noted on IMC-15).
- Owner actions IMC-36 and IMC-37 (start this specify run) are still Open; closing them (OA2) is
  Daniel's step.

## Decisions received
- 2026-12-09, Daniel, in session (recorded on IMC-15 and in the spec's Clarifications): a reused
  `show` answer only after confirming its commit exists; writes of `GitCli` not changed.
- 2026-12-09, Daniel, in session (earlier run): risk class medium; production change limited to
  the inside of `GitCli` (callers unchanged); review rounds counted afresh, first-shaping reviews in
  `reviews/shaping-1/`.

## Tried and discarded
- Options A (test-side read cache) and C (lower targets) of IMC-31, rejected by Daniel.
- Changing the callers of `GitCli` to avoid repeated reads, rejected in session.
- Returning a reused `show` answer after its commit was removed (exception to FR-010), rejected.
- Changing writes under the same rules as reads, rejected.

## Assumptions, risks, gotchas
- `GitCli.show` runs `cat-file -e`, `-t` and `blob` (lines 362-372); failure messages name the git
  subcommand, exit code and stderr (lines 474-494) — relevant to the FR-010 wording finding.
- `GitCli.show` accepts abbreviated commit ids (7 – 40 hex); any reuse of answers must key on the
  full id or resolve again (spec edge cases, FR-011).
- State-dependent reads (`lastServerState`, `localChanges`, `status`, `changedPaths`) must see
  changes made by anyone, also outside the server (FR-011).
- The branch `027-windows-ci-git-adapter` is checked out in the main checkout; worktrees work on a
  detached HEAD and push with `git push origin HEAD:027-windows-ci-git-adapter`.
- `.specify/feature.json` and `.specify/scripts|templates` are gitignored; a fresh worktree needs
  them copied from the main checkout (feature directory `specs/027-windows-ci-git-starts`).
- Unrelated local changes in `.claude/skills/speckit-git-*` of the main checkout are not part of
  this feature; never commit them here.
- Jira: cloudId `danieldecker.atlassian.net`; link direction for Blocks: `inwardIssue` blocks
  `outwardIssue`.
