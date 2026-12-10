# Plan review: 027-windows-ci-git-starts (option B), round 1

- Intent: IMC-15 (status Plan review)
- Plan and tasks: `specs/027-windows-ci-git-starts/plan.md`, `tasks.md`, `research.md`, `data-model.md`, `quickstart.md` at `da6039fc` (branch `027-windows-ci-git-starts-plan`)
- Spec: `specs/027-windows-ci-git-starts/spec.md` at `0172ccce` (main)
- Mandate cards: IMC-41 (A), IMC-42 (B), IMC-43 (C), IMC-44 (D), all `Draft`
- Reviewer: `d4ld4r-speckit-duo:plan-reviewer`, independent of the plan run, given paths only; mandate-ready check of the cards by the APEX review agent (APEX Verifier)
- Date: 2026-12-10
- Verdict: **CHANGES_REQUESTED** (no blocker, 2 major, 9 minor) → I16 Plan review → Planning

## Plan reviewer output

```
FEATURE: /Users/dadecker/Development/Privat/inubit-mcp-server-027p/specs/027-windows-ci-git-starts  ROUND: 1
COVERAGE:
- FR-001 → T020, T021, T022, T023. Only partly covered: the per-test seed commits on top of the template stay per test (see the major finding).
- FR-002 → T020, T021
- FR-003 → plan.md class decision table, T026
- FR-004 → plan.md class decision table, T020, T022, T026
- FR-005 → T012, T024, T027, T030
- FR-006 → T002, T003, T004, T005, T006, T007, T008, T009, T010, T011
- FR-007 → T008, T028
- FR-008 → T018
- FR-009 → T021, T024
- FR-010 → T014, T016, T017, T018
- FR-011 → T014 (commit made outside `GitCli`), research D-12
- FR-012 → research D-12 (nothing is kept between calls); T018 checks that `src/main` only changes in `GitCli.java`
- FR-013 → T014, T015
- SC-001 / SC-002 → T027, T030
- SC-003 → T029, T030
- SC-004 → T012, T024, T027, T030
- SC-005 → plan.md class table, T026
- SC-006 → T015, T019
- US1 sc.1–2 → T027, T028, T030
- US2 sc.1 → T024, T027, T030; sc.2 → T020, T022, T026; sc.3 → T026 (no stand-in); sc.4 → T018, T024 (Wiring classes not changed)
- US3 sc.1 → T029, T030
- US4 sc.1 → T005, T006, T007, T008; sc.2 → T011; sc.3 → T012, T025, T027
- US5 sc.1 → T014; sc.2 → T015, T019; sc.3 → T014; sc.4 → T018
- Edge cases: parallel JVMs / template unchanged / Windows read-only copy / same identity → T020, T021; serial timing → T024; hung run → T027; abbreviated id, removed commit, spaces and non-ASCII → T014; memory bound → D-12; failure or timeout inside a combined start → no explicit test (see the minor finding)
- Infrastructure: T001 (validation.md sections), T013 (git 2.32 check), T031 (quickstart walk-through). All three are justified.

CROSS-CHECK (there is no contracts/; the pairs below are data model against tasks, research and code):
- data-model "Git start count" run, pid, counts, templates, unattributed ↔ T002 GitStarts.* and research D-2 report lines: ok
- data-model "Template repository" name, directory, preparation, state ↔ T020, T021, D-5: ok
- data-model read show 3→1 ↔ D-10, T015, T016, GitCli.show (cat-file -e, -t, blob): ok
- data-model reads lastServerState / localChanges "today 2" ↔ GitCli.hasCommits(): ok for a repository with commits. It is wrong in T015 for an unborn HEAD, which starts git once today, not twice.
- data-model status, changedPaths 1→1 ↔ T015, T017: ok
- data-model "unknown/removed/ambiguous commit → IAE with today's message" ↔ D-10 mapping and GitCli.show message "The commit is not in the workspace history": ok
- plan class table (51 classes / 28 FR-004 / 29 template copy) ↔ research D-9 "29 of them assert on git history": mismatch (28 against 29)
- plan Source Code tree ↔ tasks: GitStartsReport.java (T006) and ImportHarnessTemplateTest.java (T022) are not in the tree. Minor.
- tasks line references ↔ code: ExportHarness 71–74 and 207–226 ok; ImportHarness 149–187 ok; pom 433–477 ok. GitCliTest is at 87 (task says 89), TwoProfilesTest 377 (379), ArchiveExportSecretLeakTest 411 (413), IdentifierScanner 155 (154). Minor.
- D-1 "DeployHarness inherits the counted launcher" ↔ DeployHarness line 182–183 (history = workspace.history from ExportHarness): ok

FINDINGS:
- [major] plan.md "Template scope (C)", research D-8/D-13, T022–T024 – The plan keeps class seeds with real git per test: "Classes that seed their own state on top (commitAll in @BeforeEach, for example RepositoryImportTest) keep doing so with real git". Those seeds are the same starting state in every test, for example RepositoryImportTest.setUp lines 113–115 (repositoryFile plus history.commitAll(...)), and FR-001 says such a state MUST be created at most once per class or JVM. No justification is recorded. Research D-8 even counts these as template-able ("plus 5 for the extra repository-export commit of the Repository* classes"), and D-13 adds them to the ~9 % / ~2050 starts it expects to remove, so the estimate is too high. history.commitAll appears in 10 test classes. – Do one of two things. (a) Extend GitTemplates to class-level seeds, for example a template keyed by harness variant plus seed callback, used from the @BeforeEach of the Repository* classes. Add a failing equivalence test and a conversion task to mandate C, and update the class table. (b) Show in plan.md why these seeds fall outside FR-001, and take their starts out of the D-13 estimate.
- [minor] T015 / research D-11 – T015 says lastServerState and localChanges start git twice today "on an unborn HEAD". hasCommits() fails there and the read returns after one start, so that start-count test passes before the change, and the "observe them fail" step is wrong for that case. D-11's "in every other case … the number of starts stay as today" is also wrong for a directory that is no repository: today 1 start, afterwards 2 (log fails, then rev-parse). – Correct T015 to "unborn HEAD: 1 before, 1 after". Correct the D-11 sentence, or add the non-repository case to T015 with 1→2 and state that this is acceptable.
- [minor] research D-2 / T005–T006 – The report design assumes the root ExtensionContext closes once "at the end of the JVM's run". With -DforkCount=3 and reuseForks, Surefire streams classes to the fork and runs one launcher execution per class, so the root store closes after every class on Windows. – Name this in D-2. Require that every close rewrites the whole file from the JVM-wide GitStarts state, never appends or resets. Add a T005 case where two consecutive closes give one complete file.
- [minor] T014 – FR-010 and the edge case "fails or times out inside a combined … read" need the same timeout, the process stopped and the same error. T014 covers no timeout and no start-failure case for the new stdin-writing execute variant (show) or for the log --ignore-missing path. – Add hanging-launcher and failing-launcher cases for show, lastServerState and localChanges to T014, as GitCliTest lines 325–376 already do for the other reads.
- [minor] T004 – It implements TestGit first and adds its test afterwards, which goes against Principle III (test first). – Write the TestGit test first and observe it fail, then implement.
- [minor] T010 – The done criterion "grep -rn '"git"' src/test/java shows no other test-side start outside TestGit" still matches lines that start no git (GitCliTest 233/327/350/361, DocsWindowsStatementsTest, TargetFolderRulesTest). Several line numbers are off by 1–2. – List the expected remaining hits, or grep for ProcessBuilder("git" and List.of("git". Correct the line numbers.
- [minor] research D-7 ↔ tasks – D-7 names splitting a class as a last resort for SC-002, but no task covers it, and T030 only raises a Question. – Remove the split from D-7, or add a conditional task in mandate D.
- [minor] research D-9 – It says 29 classes assert on git history; the plan table has 28. Its base c365613e also differs from the plan's b6ab8c6b/73d53eff. – Align the count and the base.
- [minor] T019 / T025 – The time estimate (~60 % fewer starts is enough for 12 min) is checked only in mandate D. – Have T019 and T025 also record the Windows Total time and the slowest class from B's and C's PR runs, so a miss shows up early.

VERDICT: CHANGES_REQUESTED

The single major finding is FR-001: the per-test seed commits on top of the template (commitAll in @BeforeEach of the Repository* classes) stay per test. Everything else is minor.

Files read for this review:
- specs/027-windows-ci-git-starts/plan.md, tasks.md, research.md
- src/main/java/de/dadecker/inubit/mcp/adapter/git/GitCli.java
- src/test/java/de/dadecker/inubit/mcp/application/RepositoryImportTest.java (lines 109–124)
```

## Mandate-ready checklist (P2-15), checked by the APEX review agent

Cards read 2026-12-10 08:13 with the `atlassian-apex-verifier` connector.

| Checklist item | IMC-41 (A) | IMC-42 (B) | IMC-43 (C) | IMC-44 (D) |
|---|---|---|---|---|
| Merged spec IDs at a fixed commit (`0172ccce` is on `main`) | ok | ok | ok | ok |
| Success criteria executable | ok | ok | ok | ok |
| Bounded: touch set covers every file its tasks name; non-goals name spec IDs and exclude nothing in scope | ok | ok | ok (the touch set changes with the plan major finding) | ok |
| No unresolved Question on the referenced spec IDs (IMC-31 is Applied) | ok | ok | ok | ok |
| Known unknowns listed, settling task first | ok (none) | ok (T013) | ok (T022) | ok |
| Autonomy level and risk class set, not below the Intent (medium, in-session decision of 2026-12-09) | ok | ok | ok | ok |
| `requires` and touch set declared; sequencing with parallel mandates on the same files (P2-18) | **finding M-1** | ok | **finding M-1** | ok |
| Accountable human named (Daniel Decker) | ok | ok | ok | ok |

FINDINGS (mandate cards):
- [major] M-1 IMC-41, IMC-43, plan.md "Implementation order and mandate cut", tasks.md mandate table – The cross-Intent sequencing that Daniel decided in session on IMC-34 (2026-12-10, plan of feature 028 lines 239–243: IMC-34 first; IMC-41 is blocked by IMC-45 and IMC-47, IMC-43 by IMC-45; IMC-15 rebases its test changes afterwards) is on the board as "is blocked by" links, but not in the 027 artifacts: IMC-41 says "Requires: none", IMC-43 says "Requires: IMC-41", and plan.md and tasks.md give A "–". The shared files are `ImportHarness.java` (IMC-43, T020 – T025) and `ImportSecretLeakTest.java`, `DeploySecretLeakTest.java` (IMC-41, T010). The order also changes what Mandate A's baseline and Mandate C's known unknown (T022, effects of the `ImportHarness` constructor) are measured on: `main` after IMC-45 and IMC-47 are merged. – Add the cross-Intent requires to the mandate table of plan.md and tasks.md and to the Requires lines of IMC-41 (IMC-45, IMC-47) and IMC-43 (IMC-41, IMC-45); state in plan.md that A's baseline and T022 are taken on `main` after IMC-34's mandates, and that the 027 branches rebase onto it.
- [minor] M-2 IMC-41 – IMC-44 – The cards pin plan and tasks at `6d8a9f4e`; the branch head is `da6039fc` (`b43d6a11` added only the card keys to tasks.md). – Re-pin to the commit of the revised plan.
- Not a finding: the Intent card text still says "Risk class: low, test code only"; the cards carry medium per Daniel's in-session decision of 2026-12-09. Updating the card text is the Product Lead's (noted by spec review r2).

## Result

The plan covers every FR, SC and story except one part of FR-001 (per-test seed commits of the `Repository*` classes). Two major findings send plan and tasks back (I16, round 1 of 3):

1. FR-001: class seeds on top of the template stay per test, unjustified; the D-13 estimate counts them as removed.
2. M-1: the cross-Intent requires on IMC-45 and IMC-47 are missing in plan, tasks and the IMC-41 and IMC-43 cards.

No gap in the spec (FR-001 is clear; the plan does not meet it), so no I17. No decision needs a human: both majors have a fix inside the spec and the owner's decision of 2026-12-10.
