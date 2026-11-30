# Handoff — IMC-15 · Spec review → Specifying (I13) · 2026-11-30 · run spec-review-1

## Status
The independent spec review, round 1, of feature 027 (`specs/027-windows-ci-git-starts/spec.md`
at `5b54ff95`) returned **CHANGES_REQUESTED**: 3 major, 8 minor, no blocker. Review file:
`specs/027-windows-ci-git-starts/reviews/spec-r1.md`. The card goes back to `Specifying` (I13);
the spec run resolves the blocker and major findings. Spec PR
https://github.com/D4lD4r/inubit-mcp-server/pull/120 stays open, not merged.

## Done since last handoff
- Spec review round 1 by `d4ld4r-speckit-duo:spec-reviewer`, started by the review run
  (account APEX Verifier), given paths only.
- Review file committed and pushed on branch `027-windows-ci-git-starts`.
- I13: IMC-15 Spec review → Specifying, comment with verdict, round, review file and majors.

## Next step
Specify run (rework, APEX Executor): resolve the three major findings in spec-r1.md, ideally the
minor ones as well, commit, push to PR #120, take I12 again. Then spec review round 2
(`reviews/spec-r2.md`).

Major findings to resolve:
1. FR-003 vs Story 2 scenario 3 / FR-004 / FR-008: MUST vs "may" for the stand-in, overlap of
   "subject is not the version history" with "assertions concern the git history", and tests that
   get GitCli through production `Wiring` cannot use a stand-in without production changes.
2. FR-006 / Story 4: what the git-start counter counts (harness-created launchers only, or every
   git process) and where the count appears.
3. FR-007 / Assumptions: whether the number of Windows test JVMs (`-DforkCount=3`) may change.

## Open questions
- None for a human. The three majors are spec choices within the Intent; the spec run decides
  them, or raises a Question card if one turns out to be a scope decision only a human can make.

## Decisions received
- None in this run.

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- The review found no change of business requirements beyond the Intent and no architecture
  change (FR-008 keeps production code out of scope), so no Question card was raised.
- The Intent text was handed to the reviewer as a scratch file that was written after the
  reviewer started; the reviewer checked against the Intent quote in the spec's Input line, which
  matches the IMC-15 description.
- From the previous handoff, still valid: Linux limit 10:50 min default; measured runs = PR run
  and first main run after merge; the Windows run of `6f46ea68` never finished its build step
  (47 min, log gone), out of scope; test class count 41 (Intent) vs 43 git-referring test sources,
  the plan pins the list.
- Jira: use the site hostname `danieldecker.atlassian.net` as cloudId.
- Unrelated local edits in `.claude/skills/speckit-git-*/SKILL.md` on the main checkout are not
  part of this branch and stay uncommitted.
