# Verification — IMC-44 (feature 027, Mandate D) · round 1 · 2026-12-13

Verifier: APEX Verifier (independent of the execution run; read the handoff as claims, checked against spec and CI logs).
PR #133, head `6be54d3c`, base `main` `c1af0aca` (= merge base). Spec `spec.md` @ `0172ccce`; plan and tasks @ `4d8a491f`. Task range T027 – T030 (T031, T032 run after the merge).

**Verdict: APPROVED** — 0 blocker, 0 major, 2 minor. Evidence complete for the scope of M4 (T027 – T030).

## Checks

| # | Check | Evidence | Result |
|---|---|---|---|
| 1 | Touch set, FR-008, non-goals | `git diff c1af0aca 6be54d3c -- src pom.xml .github` is empty; 8 changed files: `validation.md` (section D only), `plan.md` (6 table rows), `tasks.md` (T027 – T030 checkboxes), 4 review files, handoff | met |
| 2 | FR-005, FR-007: no test, target or fork count changed | no diff in `src`, `pom.xml`; spec unchanged | met |
| 3 | SC-001 on PR run 49089033236 (head `332be45a`) | own log read: Windows `Total time: 16:50 min` | missed, recorded correctly |
| 4 | SC-002 | own sort of all Windows `Time elapsed` lines: `RepositoryImportTest` 242.4 s, next `WindowsProcessTreeTest` 132.5 s | missed, recorded correctly; only one class above 180 s |
| 5 | SC-003 | Linux `Total time: 10:14 min` ≤ 10:50 | met |
| 6 | SC-004, re-read baseline | `main` `c1af0aca` run 49087342976 and PR run: Linux 11882/18/4 (61), Windows 12044/18/4 (160), 0 failures, 0 errors | met |
| 7 | Story 4 scenario 3, git starts after | own sum of the "Print git starts" step: Windows 14981 class + 315 template = 15296; Linux 15081 + 236 = 15317 | matches section D |
| 8 | SC-005, T027 | `grep -rl InMemoryVersionHistory src/test` finds nothing; test sources added `b6ab8c6b..c1af0aca`: the six git-starting classes are in `plan.md`; the other new classes (`MissingProtocolTest`, `RawOutputReportTest`, `ImportOutcomeTest`, `GitStartsRegistrationTest`, `GitStartsReportTest`) start no git (0 in the report) | met |
| 9 | T029, research D-7 item 1 | largest class 242.4 s ≈ 28 % of the unit phase; Windows unit total line at 09:03:30, consistent with fork ends 09:03:24 – 09:03:29 | "no change" follows D-7 |
| 10 | Missed targets raised, not fixed (spec edge cases, card) | Question IMC-50 (Open, blocks IMC-15) with run link, options A – D, stand-in (D-14) named; comment on IMC-15 | met |
| 11 | Hung or cancelled run | none in either PR run | n/a |
| 12 | Task reviews | `T027-r1` … `T030-r1`: VERDICT APPROVED | met |
| 13 | PR state | open, not draft, mergeable CLEAN; PR head run 49091535502 green (build, windows), CodeQL green | met |

## Findings

- **Minor 1 — measured run.** Quickstart §3 names "the last CI run of the pull request before the merge" as the measured run. Section D records run 49089033236 (head `332be45a`); the later PR run 49091535502 (head `6be54d3c`, same test code) gave Windows 14:02 min, `RepositoryImportTest` 206.2 s, Linux 10:11 min, the same test counts, git starts 14981 + 311 (Windows). Same verdicts (SC-001, SC-002 missed; SC-003, SC-004 met). The last run before the merge is only fixed at the merge (this commit and a branch update start new runs). Suggestion: T031's follow-up records the last PR run before the merge next to the first `main` run, and adds both to IMC-50.
- **Minor 2 — spread on IMC-50.** The same test code now gives 14:02 – 17:29 min on Windows (runs 49085924313, 49087342976, 49089033236, 49091535502). IMC-50 lists three of them; the fourth supports its spread argument. Information for the answerer, no change needed in this PR.

Open minors from the task reviews stay logged (handoff list); none affects a verdict.

## Not done, with reason

- No local `mvn clean verify`: the PR changes no code, test or build file (check 1); the code under test equals `main` `c1af0aca`, built green by CI on both platforms (runs 49087342976, 49089033236, 49091535502).
