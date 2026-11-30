# Handoff — IMC-15 · Specifying → Spec review (I12) · 2026-11-30 · run spec-1

## Status
The spec for IMC-15 (Windows CI: fewer git process starts in the test harness) is written as
feature 027 on branch `027-windows-ci-git-starts`: `specs/027-windows-ci-git-starts/spec.md`
plus its quality checklist. Spec PR https://github.com/D4lD4r/inubit-mcp-server/pull/120 is open.
No open clarification, so the card goes to `Spec review` (I12). The independent review agent
takes the spec review gate (round 1 → `specs/027-windows-ci-git-starts/reviews/spec-r1.md`).

## Done since last handoff
- I6: IMC-15 Intent ready → Specifying, run started by Daniel through owner action IMC-26;
  assignee APEX Executor (read back), accountable Product Engineer Daniel Decker (comment 10077).
- Baseline read from GitHub CI on main: run 46195849831 (`b4585783`) Windows Maven 20:12 min,
  Linux 9:51 min; run 46241532539 (`6f46ea68`) Linux 9:28 min. Test counts: Linux 11719 / 18 / 4
  (skipped 61), Windows 11881 / 18 / 4 (skipped 157). Slowest Windows classes:
  RepositoryImportTest 401 s, ImportServiceTest 141 s, ImportServiceVersionTest 132 s,
  WindowsProcessTreeTest 129 s, RepositoryImportFailureTest 126 s.
- Spec written with /speckit-specify: 4 user stories, FR-001 – FR-009, SC-001 – SC-005, no
  clarification markers; checklist all pass.

## Next step
Spec review (review agent, independent): approve → I14 (merge PR #120, plan run); blocker or
major → I13 back to Specifying, findings in `reviews/spec-r<n>.md`.

## Open questions
- None. No Question card was raised.

## Decisions received
- None in this run. The Intent's success criteria (marked "proposal" in the card) are taken as
  approved with I2; the spec records this as an assumption.

## Tried and discarded
- None.

## Assumptions, risks, gotchas
- Defaults set by the spec, for the reviewer to check: Linux limit 10:50 min (slower baseline
  plus 10 % noise); measured runs are the PR run and the first main run after the merge; build and
  CI test configuration may change, production code may not (FR-008).
- The Windows run of `6f46ea68` (job 141279209347) never finished its build step; the job ended
  after 47 min and its log is gone (BlobNotFound). Out of scope for 027; a separate finding if it
  recurs.
- Test class count: 41 in the Intent; a source search finds 43 test sources referring to git
  (harnesses and helpers included). The plan pins the exact list.
- Jira: `getAccessibleAtlassianResources` is not permitted for the executor (403); use the site
  hostname `danieldecker.atlassian.net` as cloudId. `editJiraIssue` needs
  `{"assignee": {"accountId": …}}`; a bare accountId string is ignored.
- Unrelated local edits in `.claude/skills/speckit-git-*/SKILL.md` on the main checkout are not
  part of this branch and stay uncommitted.
