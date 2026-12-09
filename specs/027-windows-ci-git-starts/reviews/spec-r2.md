# Spec review: 027-windows-ci-git-starts (amendment for option B), round 2

- Intent: IMC-15, re-shaped after Question IMC-31 (option B)
- Spec: `specs/027-windows-ci-git-starts/spec.md` at `69ed6d83` (branch `027-windows-ci-git-adapter`)
- Previous round: `specs/027-windows-ci-git-starts/reviews/spec-r1.md`
- Reviewer: `d4ld4r-speckit-duo:spec-reviewer`, independent of the spec run, given paths only
- Date: 2026-12-09
- Verdict: **APPROVED** (no blocker, no major, 4 minor)

```
SPEC: specs/027-windows-ci-git-starts/spec.md  ROUND: 2
FINDINGS:
- [minor] FR-011 / Edge Cases ("An answer reused…") – The FR and the edge case read differently. FR-011 allows reuse only for "a commit named by its full id", which can mean "the caller passed a full id". The edge case says an abbreviated id is "resolved again or keyed by its full id", which means abbreviated ids may be reused after resolution. – Proposed wording for FR-011: "Only the content of a path in a commit MAY be answered from an earlier read, keyed by the commit's full id (an abbreviated id is first resolved in the same call), and only after the same call has confirmed that the commit still exists in the workspace."
- [minor] FR-011 / FR-012 – Two gaps in reuse. (1) Gain: every reused `show` still needs one git start to confirm its commit. A combined `show` (for example `cat-file --batch`) also needs one start. So reuse may save no starts over combining, yet it brings the bounded store and the thread-safety rule of FR-012. (2) Same value: the spec confirms only the commit. Today `show` returns empty when `cat-file -t` fails, for example when the blob object is missing in a damaged repository. A reused answer would return the old content instead. – Proposed wording, added to FR-011: "The confirmation covers the commit and the object of the path. Reuse is kept only if the plan's measurement shows it saves git starts or time beyond combining the starts of `show`. Otherwise `GitCli` keeps no reuse store, and FR-012 does not apply."
- [minor] FR-012 – "a fixed byte limit that is safe for the server's default heap" has no measurable criterion. The server sets no `-Xmx` of its own, so the JVM default applies. Production `Wiring` also builds several `GitCli` instances per profile (`Wiring.java` lines 599, 727, 737), and they live as long as the server. A limit per instance therefore multiplies. – Proposed wording: "…bounded by a fixed byte limit per instance; the plan states the limit, the number of instances `Wiring` creates per profile, and the resulting total, and that total stays at most <N> MB." Alternatively state the total as a share of the maximum heap.
- [minor] Story 4, scenario 3 – The counts are measured "before any test class is converted". The scenario does not say they are measured before `GitCli` changes. If `GitCli` changes first, the "before" numbers in `validation.md` already include part of the gain. The comparison then no longer shows the gain of option B, and the plan's check of whether the targets are in reach (Assumptions) gets weaker. – Proposed wording: "Given the counter is added and measured on the unchanged tests and the unchanged `GitCli` first, before any test class is converted and before `GitCli` is changed, …"
VERDICT: APPROVED
```

## Status of round-1 findings

| Round-1 finding | Status |
|---|---|
| [major] Reused `show` after the commit was removed | Resolved: FR-011 confirms the commit in the same call; Story 5 sc. 1 and the edge case include this case. |
| [major] Failure message of a combined start | Resolved: FR-010 states which parts must stay the same (IAE message; error code, likely cause and next step) and which may change (subcommand, excerpt). |
| [major] FR-013 could not be met (result tests do not fail first) | Resolved: start-count tests are written first and fail first; result tests are characterization tests. |
| [major] Whether writes may change | Resolved: writes are not changed (FR-010, Out of Scope). |
| [minor] Bound sized by test fixtures | Partly: the wording was taken over, but "safe" is still not measurable (see the minor above). |
| [minor] Disk writes of the reuse store | Resolved. |
| [minor] Thread safety of the whole class | Resolved. |
| [minor] 50–60 % estimate | Resolved: Background and Assumptions say the plan's re-measurement decides. |
| [minor] Story 5 sc. 4 "same files" | Resolved. |
| [minor] "empty repository" vs "no commit" | Resolved (merged into one case). |

Only blocker and major findings send the spec back. The minor findings are logged, and the plan run may take them into account.

## Reviewer notes

- No `[NEEDS CLARIFICATION]` markers remain.
- Constitution (`.specify/memory/constitution.md`): no conflict. FR-013 now matches Principle III (red before green). Principle V asks for a tested output parser for CLI calls. A batch-style combined start needs one, and FR-013 / SC-006 cover it through tests against real git.
- Scope, Out of Scope, FR-008 and the Clarifications agree. No contradictions between sections found apart from the abbreviated-id wording above.
- Production code checked: `src/main/java/de/dadecker/inubit/mcp/adapter/git/GitCli.java`.
  - `show` runs three starts today (lines 362-372): `cat-file -e` fails into an IAE, and `cat-file -t` tolerates failure and returns empty.
  - `lastServerState` and `localChanges` each run `hasCommits()` and then `log` (lines 268-354).
  - Today `execute` closes stdin at once (line 468). A `--batch` start would write to stdin, and FR-010 does not forbid that.

## Intent check (IMC-15)

- **Business requirements:** not changed beyond the re-shaped Intent. SC-001 to SC-005 stay as approved. SC-006 and FR-010 to FR-013 cover the medium risk inside `GitCli`.
- **System architecture:** not changed. The interface of `GitCli`, its callers and its writes stay as they are, and the reuse store is in memory only.
- Note from round 1 still open (not a finding against the spec): the IMC-15 card text still says "risk class low, test code only".
- No Question card needed.
