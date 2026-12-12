# Plan review: 027-windows-ci-git-starts (option B), round 2

- Intent: IMC-15 (status Plan review)
- Plan and tasks: `specs/027-windows-ci-git-starts/plan.md`, `tasks.md`, `research.md`, `data-model.md`, `quickstart.md` at `4d8a491f` (branch `027-windows-ci-git-starts-plan`)
- Spec: `specs/027-windows-ci-git-starts/spec.md` at `0172ccce` (main)
- Previous round: `reviews/plan-r1.md` (CHANGES_REQUESTED, 2 major, 9 minor)
- Mandate cards: IMC-41 (A), IMC-42 (B), IMC-43 (C), IMC-44 (D), all `Draft`
- Reviewer: `d4ld4r-speckit-duo:plan-reviewer`, independent of the plan run, given paths only; mandate-ready check of the cards by the APEX review agent (APEX Verifier)
- Date: 2026-12-10
- Verdict: **APPROVED** (no blocker, no major, 3 minor) → M1 for IMC-41 – IMC-44, then I7 Plan review → In execution

## Plan reviewer output

```
FEATURE: /Users/dadecker/Development/Privat/inubit-mcp-server-027p/specs/027-windows-ci-git-starts  ROUND: 2

COVERAGE:
- FR-001 → T020, T021, T022, T023, T024 (class-level seeds now get seeded templates; round-1 major fixed)
- FR-002 → T020, T021
- FR-003 → plan.md class decision table, T027 (no stand-in, D-14)
- FR-004 → plan.md class decision table (28 "yes", all real git or template copy), T020, T022, T027
- FR-005 → T012, T024, T025, T028, T031
- FR-006 → T002 – T011
- FR-007 → T008 (fork count untouched), T029
- FR-008 → T018 (git diff main -- src/main only GitCli.java), T031 (miss → Question)
- FR-009 → T021, T025
- FR-010 → T014 (values, IAE messages, error code/cause/next step, hanging and failing launcher), T016, T017, T018
- FR-011 → T014 (commit outside GitCli; removed commit), D-12
- FR-012 → D-12 (no reuse store, limit 0), T018
- FR-013 → T014 (characterization, pass first), T015 (start counts, fail first), T018
- SC-001 / SC-002 → T028, T031
- SC-003 → T030, T031
- SC-004 → T012, T025, T028, T031
- SC-005 → plan.md class table, T027
- SC-006 → T015, T019
- US1 sc.1–2 → T028, T029, T031
- US2 sc.1 → T025, T028; sc.2 → T020, T022, T027; sc.3 → plan table / D-14; sc.4 → T018, plan table (Wiring rows unchanged)
- US3 sc.1 → T030, T031
- US4 sc.1 → T005 – T008; sc.2 → T011; sc.3 → T012 (before), T026, T028 (after)
- US5 sc.1 → T014; sc.2 → T015, T019; sc.3 → T014; sc.4 → T018
- Edge cases: parallel JVMs / unchanged template / independent copies → T020, T021; Windows copy deletion → T020 (see minor 2); own repository states → T014 builds its own; identity/config → D-5, T020, T022; serial timing → T025; hung CI run → T028; reuse edge cases → D-12 (no reuse); combined start keeps distinctions, spaces/non-ASCII → T014, T016; failure/timeout inside a combined start → T014; main run misses after a green PR run → T031
- Infrastructure: T001 (validation.md sections), T013 (git 2.32 settling check before T016/T017), T032 (quickstart walk-through). All three are justified.

CROSS-CHECK (no contracts/; data model against research, tasks, quickstart and code):
- data-model GitStarts run, pid, counts (0 included), templates, unattributed ↔ T002, research D-2 report lines: ok
- data-model "rewritten whole at every root close" ↔ D-2, T005, T006: ok
- data-model GitTemplates name, directory, preparation, state ↔ T020, T021, D-5: ok
- data-model seeded template "<variant>+<seed>" ↔ D-5 "Seeded templates", T023 (key = variant key plus seed name): ok
- data-model read show 3 → 1 ↔ D-10, T015, T016, GitCli.show (cat-file -e, -t, blob): ok
- data-model lastServerState / localChanges "2; 1 on unborn or no repository" → "1; 2 only when log fails" ↔ D-11, T015 (unborn 1→1, non-repository 1→2 accepted), GitCli.hasCommits: ok
- data-model status, changedPaths 1 → 1; writes unchanged ↔ T015, T017: ok
- data-model "unknown/removed/ambiguous commit → IAE with today's message" ↔ D-10, GitCli.show "The commit is not in the workspace history": ok
- data-model "git failing → ToolErrorException with today's error code …" ↔ D-10 failure mapping: ok as written, but one exit-stage case differs from today (minor 1)
- data-model class decision values real git / template copy / Wiring ↔ plan table: ok
- plan table 51 / 28 FR-004 / 29 template copy ↔ research D-9 (28), tasks T025 (29 = 24 + 5): ok (counted from the table rows)
- plan Source Code tree ↔ tasks (GitStartsReport, ImportHarnessTemplateTest, GitCliStartsTest now listed): ok
- plan "Template scope (C)" "GitTemplatesTest proves copy ≡ fresh export per variant" ↔ T020 (generic) / T022 (ImportHarnessTemplateTest per variant): mismatch (minor 3)
- quickstart §2 `-Dtest=GitTemplatesTest` ↔ tasks Phase 4 Independent Test `GitTemplatesTest,ImportHarnessTemplateTest`: mismatch (minor 3)
- tasks line references ↔ code: ExportHarness 71–74, 207–226; ImportHarness 149–187; pom 433–477; GitCliTest 73/87; TwoProfilesTest 377; ArchiveExportSecretLeakTest 411; ImportSecretLeakTest 241; DeploySecretLeakTest 343; SecretLeakTest 138/272; IdentifierScanner 155; leftover literals GitCliTest 233/327/350/361, DocsWindowsStatementsTest 71, TargetFolderRulesTest 249: ok
- plan "Class-level seeds" ↔ @BeforeEach of RepositoryImportTest 109–124, RepositoryImportFailureTest 60–81, RepositoryRestoreTest 78–89, RepositoryStepTest 64–77, RepositoryChangeSetTest 54–65/87–91 (already `git rev-parse HEAD`, full id): ok

FINDINGS:
- [minor] research D-10 / T016 – Today `show` tolerates a failure of `cat-file -t` and returns `Optional.empty()`. Only a failure of `cat-file blob` becomes a ToolErrorException. D-10 maps every non-zero exit "after line 1 was answered as a commit" to ToolErrorException. So a git that dies after line 1 but before the header of line 2 now fails where today it returns empty; FR-010 has no exception for this. Also, the stdout of the batch start includes the commit object, so the 64 MiB Drain bound now trips slightly below today's limit. – Map the exit stage to today's starts: exit before the line-2 header → `Optional.empty()`; exit or short content after a `blob` header → ToolErrorException. Or fall back to today's three starts on any unexpected non-zero exit, as D-11 does. Name the 64 MiB edge in D-10 as accepted, or skip the commit body when counting against the limit.
- [minor] research D-5 / T020 / T021 – The rationale "Files.copy without COPY_ATTRIBUTES, so git's read-only object files become ordinary writable files" does not hold. On Windows the JDK copies with CopyFileEx, which keeps FILE_ATTRIBUTE_READONLY. On Linux the target is created with the source mode. So T020's "no read-only files" check would fail in the Windows CI job. The shutdown hook's plain delete would also leave the per-JVM template behind on Windows, against FR-009 ("removed when the JVM ends at the latest"). – In D-5 and T021, clear the read-only flag explicitly: after each copied file, and before the shutdown-hook delete. Add a T020 case that the JVM's template directory can be deleted on Windows.
- [minor] plan.md "Template scope (C)" / quickstart.md §2 – The plan says `GitTemplatesTest` proves copy ≡ fresh export per variant. In tasks that check is `ImportHarnessTemplateTest` (T022); `GitTemplatesTest` (T020) is generic. Quickstart §2 runs only `GitTemplatesTest`. – Name `ImportHarnessTemplateTest` in the plan sentence, and add it to the quickstart command.

Round-1 findings: both majors are fixed. The FR-001 class seeds now get seeded templates (D-5, T022 – T024, D-13 estimate updated). The requires on IMC-45 / IMC-47 are in plan.md and tasks.md (M-1, plan side; the cards themselves are left to the APEX agent's checklist). All 9 minors are fixed: T015 unborn/non-repository counts, D-2 reuseForks rewrite plus T005 case, T014 timeout/failure cases, T004 test-first, T010 grep and line numbers, D-7 split removed, D-9 count 28 with base aligned, T019/T026 early time readings.

Constitution check: honest. The only production change is inside GitCli with interface and minimum git version unchanged; T013 settles 2.32 before the reads change. Test-first ordering holds in A, B and C. Complexity Tracking is empty, correctly.

VERDICT: APPROVED
```

## Mandate-ready check of the cards (P2-15, APEX review agent)

Cards read on 2026-12-10 with the APEX Verifier account; touch sets compared with every path the tasks of each range name (tasks.md at `4d8a491f`), and with the touch sets of IMC-45 and IMC-47 (feature 028).

| Checklist item | IMC-41 (A) | IMC-42 (B) | IMC-43 (C) | IMC-44 (D) |
|---|---|---|---|---|
| Merged spec IDs at a fixed commit (`spec.md` at `0172ccce`, ancestor of `origin/main`); plan pinned at `4d8a491f` (branch head) | ok | ok | ok | ok |
| Success criteria executable (named tests, build, CI readings) | ok | ok | ok | ok |
| Bounded: modules / contracts listed; non-goals name the FRs and mandates they exclude, none excludes a scenario in the mandate's own scope | ok | ok | ok | ok |
| No unresolved Question card on the referenced spec IDs (no open Question in IMC; IMC-31 Applied) | ok | ok | ok | ok |
| Known unknowns listed, settling checks first (B: T013 git 2.32; C: T022 constructor effects) | ok (none) | ok | ok | ok (measurement is the mandate) |
| Autonomy level and risk class set; risk class medium, not below the Intent (medium, in-session decision of 2026-12-09) | ok | ok | ok | ok |
| Touch set covers every file the tasks name (A: T001 – T012 incl. T010's seven test files and `TestGit`; B: `GitCli.java`, `GitCliStartsTest`, `research.md`, `validation.md`; C: `GitTemplates*`, `ImportHarness*`, five `Repository*Test`; D: `pom.xml`, `surefire-run-order.txt`, `plan.md`, `validation.md`, `quickstart.md`); shared hotspot `validation.md` listed with its section | ok | ok | ok | ok |
| `requires` matches the "is blocked by" links; no cycle (IMC-45 / IMC-47 → IMC-41 → IMC-42, IMC-43 → IMC-44; IMC-45 → IMC-43) | ok | ok | ok | ok |
| No parallel mandate on the same module without sequencing: B ∥ C disjoint files; `ImportSecretLeakTest`, `DeploySecretLeakTest` (A) and `ImportHarness` (C) sequenced after IMC-45 / IMC-47; `GitCli.java` in no 028 mandate | ok | ok | ok | ok |
| Accountable human named (Daniel Decker) | ok | ok | ok | ok |

FINDINGS (mandate cards): none. Round-1 card findings M-1 (cross-Intent requires) and M-2 (pin) are fixed: IMC-41 requires IMC-45 and IMC-47, IMC-43 requires IMC-41 and IMC-45, all four cards pinned at `4d8a491f`.

Not a finding: the Intent card text still says "Risk class: low, test code only"; the cards carry medium per Daniel's in-session decision of 2026-12-09 (noted since spec review r2; the card text is the Product Lead's).

## Result

Plan and tasks cover every FR, SC, story and edge case of the spec; both round-1 majors and all nine minors are resolved. No blocker or major finding, so the plan is approved (round 2 of 3). The three minor findings are logged for the execution runs:

1. D-10 / T016 (Mandate B, IMC-42): map the exit stage of the `cat-file --batch` start to today's behaviour (or fall back to three starts on an unexpected exit); name the 64 MiB edge.
2. D-5 / T020 / T021 (Mandate C, IMC-43): clear the read-only flag on copied files and before the shutdown-hook delete; add a Windows deletion case to T020.
3. plan.md "Template scope (C)" / quickstart §2 (Mandate C, IMC-43): name `ImportHarnessTemplateTest` as the per-variant equivalence test and add it to the quickstart command.

No gap in the spec (no I17); no decision for a human, no Question card. Moves: M1 Draft → Mandate ready for IMC-41, IMC-42, IMC-43, IMC-44, then I7 Plan review → In execution for IMC-15.
