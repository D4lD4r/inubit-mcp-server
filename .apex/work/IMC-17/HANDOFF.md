# Handoff — IMC-17 · Verifying → Awaiting approval (M6) · 2026-11-28 · run verifier-1

## Status
Verification of 025 Mandate B (INUBIT 6.1 and 7.4 `get_health` / `find_processes` as
`UNVERIFIED` on pinned nodes) at main `bdeb447d` is complete: PR
https://github.com/D4lD4r/inubit-mcp-server/pull/114 (`299441f3`, base `812212c4`) plus the
test-only PR https://github.com/D4lD4r/inubit-mcp-server/pull/115 (`bdeb447d`). The evidence is
complete; no blocker, no major. The card goes to `Awaiting approval` (M6) so the Product Engineer
decides (M8). The code is already on main (merged by the executor before verification, see m1).
Mandate: card description, re-pinned by comment 10067 to spec 025 at `3e0bde00` with constitution
2.1.0 (US6, US7, US9; FR-024 – FR-031, FR-034 – FR-037; SC-005, SC-009, SC-010; T030 – T046,
T034 withdrawn). spec.md is unchanged since the pin.

## Done since last handoff
- Assigned IMC-17 to the APEX Verifier account (read back).
- Built and tested `bdeb447d` in this worktree: `mvn -B clean verify` exit 0 in 14:08 min,
  11,470 tests, 0 failures, 0 errors, 62 skipped (macOS), plus ITs 17 + 4.
- Mutation check (sources restored): CliRunner never marking contact, and the 7.4 client check
  accepting any client, each make tests fail (CliRunnerTest, V61UnverifiedReadsTest;
  VersionGateTest, HealthServiceTest).
- GitHub CI on main `bdeb447d` green (CI run 46158369396 build + windows, Push on main
  46158369270). Counts vs base `812212c4` (CI run 46022798484): Linux 11,275 → 11,470 (skipped
  61 → 61), ITs 16 + 4 → 17 + 4; Windows 11,437 → 11,632 (skipped 157 → 157). PR #114's own
  Windows job was red (ConfigSummaryTest path literal), fixed by #115.
- Traced every Mandate B FR and SC to code and tests (matrix and guards, write guard, contact
  marker and warning attachment, fail-closed 7.4 client check, 7.4 contracts incl. CRLF/German,
  `lines()`, docs, fixtures); details in the evidence comment on IMC-17.
- Docs: README, docs/setup.md, docs/tools.md, CHANGELOG and the research notes mark both tools
  untested on 6.1 and 7.4.
- Hygiene: NoCustomerIdentifiersTest with the local lists ran (not skipped) and is green; PR
  texts, commit messages and the full diff scanned with the local lists: 0 matches.
- Evidence comment 10071 on IMC-17, then M6.

## Next step
M8 by the Product Engineer: read the evidence comment 10071 and decide on its m1 – m3 (merge
before verification, card text without the 6.1 scope, touch set). Accept → Integrating /
Released (the code is already on main; no merge step left); reject → Executing with the reason
(a revert PR).

## Open questions
- For the Product Engineer: accept the 6.1 behaviour change (US9: `get_health` and
  `find_processes` now run on 6.1 with the warning instead of being refused) as part of this
  mandate, although the card text names only 7.4 (m2)?

## Decisions received
- Owner decisions of 2026-11-26 (replan, 6.1 included, constitution 2.1.0 ratified, IMC-25), as
  recorded in the spec and the executor handoff. Verification order by the coordinator session
  (verify at `bdeb447d`, offline only).

## Tried and discarded
- None in verification.

## Assumptions, risks, gotchas
- 6.1 and 7.4 fixtures are reconstructed; the only real 7.4 output is `help`. First real use may
  show format differences (accepted at the unverified level).
- "AUTO never selects 7.4" rests on detection being REST-only and 7.4 answering 404 (m4); no
  code guard or test for an AUTO node that observes 7.4.
- Jira: the verifier service account cannot read `/myself` (401); its accountId comes from its
  own comments (`712020:26445287-…`). `editJiraIssue` needs `{"assignee": {"accountId": …}}`; a
  bare accountId string cleared the assignee. A comment sent with a transition is dropped, so
  post it separately.
- context-mode intercepts long tool output, also of `ctx_execute` run outside the worktree: its
  shell starts in the main checkout, so `cd` into the worktree first.

## Claims for verification
- Verified by the verifier, not claimed: see the evidence comment on IMC-17.

## Budget
Not tracked by the pilot setup.
