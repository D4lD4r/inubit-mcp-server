# Verification — IMC-43 (feature 027, Mandate C) · round 1

**Verifier**: APEX Verifier (verification run, own worktree, detached at `170783c9`) · 2026-12-13 01:26
**Artifact**: PR #132, branch `claude/027-imc-43-mandate-c`, head `170783c9` (code identical to `f184820d`; later commits touch only `validation.md`, `tasks.md`, `reviews/T026-r*.md` and the handoff)
**Pinned spec**: `specs/027-windows-ci-git-starts/spec.md` at main `0172ccce` (not changed by the PR); plan, research D-5, D-6, D-9, data-model and tasks at `4d8a491f` (approved in `reviews/plan-r2.md`)
**Scope**: FR-001, FR-002, FR-004, FR-005, FR-009; Story 2 scenarios 2 – 4; edge cases on templates; tasks T020 – T026
**Verdict**: **APPROVED**: 0 blockers, 0 majors, 6 minors (logged). Evidence is complete for risk class medium, so the card moves by M6 to `Awaiting approval` (M8 by the Product Engineer).

## Own checks

| Check | Result |
|---|---|
| Base | merge base = `origin/main` = `d8df8380` (IMC-41 and IMC-45 merged); no rebase needed; PR `MERGEABLE`, not a draft |
| `mvn -B -ntp clean verify` (own worktree, macOS) | exit 0, BUILD SUCCESS, 13:38; 11848 (62 skipped) / 18 / 4, 0 failures, 0 errors (equals the claim; Mandate A's local baseline 11821 (62) / 18 / 4 plus the 27 new tests) |
| Own git-start reports | unit 31075 + 215 template, serial 1655 + 14 template, integration 0 = 32959; `RepositoryImportTest` 7118, `RepositoryChangeSetTest` 1709, `FakeServerTest` 0, `WiringAuditTest` 0, `ImportHarnessTemplateTest` 259, `GitTemplatesTest` 18 (all equal `validation.md` section C) |
| FR-009 after the build | `target/git-templates` empty (shutdown hook ran); worktree clean (`git status --porcelain` empty) |
| Test-first | `53c14664` (T020) adds `GitTemplatesTest` without `GitTemplates`; `7ec739d9` (T022) adds `ImportHarnessTemplateTest` while `ImportHarness` has no `Seed` (both fail to compile, so red first) |
| Mutation 1: copy without the artifact call entry (effect 3) | 4 variant and 4 seed cases of `ImportHarnessTemplateTest` fail; reverted |
| Mutation 2: template name ignores the seed | variant, seed and `seedNamesThatCleaningWouldEqualKeepTheirOwnTemplates` fail; reverted |
| Mutation 3: copy keeps the read-only flag | `GitTemplatesTest.copyHasNoReadOnlyFilesAndCanBeDeleted` fails; reverted |
| Mutation 4: template prepared on every call | `preparesOncePerNameAndCopiesEveryTime`, `twoThreadsAskingAtOncePrepareOnce`, `preparationStartsCountOnTheTemplateLine` fail; reverted |
| Mutation 5: seed body not run | `aSeededGrpAEqualsTheRealExportPlusTheSeed` and all 7 leak tests fail; reverted; worktree clean |
| CI `170783c9` (run 49041926043) | build, windows, CodeQL green. Linux 11848/18/4 (61 skipped), Total time 09:49. Windows 12010/18/4 (160 skipped), Total time 21:46 |
| CI baseline `d8df8380` (main push, run 49021667213) | Linux 11821/18/4 (61 skipped), 09:39. Windows 11983 (160 skipped): 1 failure `LeaseSchedulerTest.startRunsTheFirstTickAtOnceWithoutBlocking:605`, a timing test this PR does not touch (minor 5) |
| Touch set | `src/main`, `pom.xml`, `.github` unchanged (FR-008). `src/test`: `GitTemplates`, `GitTemplatesTest`, `ImportHarness`, `ImportHarnessTemplateTest` and the five `Repository*Test` only. `validation.md` changes section C only; `tasks.md` T020 – T026 only (checkboxes, T021 and T023 wording to the code); rest is work state and review files |

## Code review (against FR-001, FR-002, FR-004, FR-005, FR-009)

- `GitTemplates`: one directory per JVM, `target/git-templates/<pid>-<uuid>/`, so parallel JVMs never share a template (FR-002); per-name lock plus `PREPARED` map, a failed preparation is deleted and retried; preparation starts count on `template:<name>`; copies by `Files.walk`/`Files.copy` into the test's `@TempDir` with the write flag set; shutdown hook clears the read-only flag and deletes (FR-009).
- `ImportHarness`: scripted variants (`grpA`, `module`, public constructor) copy a template named by SHA-256 of fixture, owner, group, module, plugin type and seed name, then re-add effects 3 and 4 in memory; `grpAThroughTheLaunch` keeps the real export. Seeded templates run the seed once on a real-export harness in a scratch directory and move its workspace in. `withoutEditMode()` bytes built once and cloned per call, so the key is stable and callers cannot change the shared bytes.
- Seeds equal the removed `@BeforeEach` code byte for byte: same files, same `schema` helpers (`schemaWith` for `RepositoryChangeSetTest`), same module references in the same order, same commit `export dev/jdoe: repository` with `Server-State: dev`.
- Five `Repository*Test` classes: only `@BeforeEach` and the imports, constants and helper it left unused; no test method, assertion or threshold changed (FR-005). `RepositoryChangeSetTest` reads the seeded commit with one `rev-parse HEAD`.
- Equivalence (`ImportHarnessTemplateTest.assertSame`): workspace files outside `.git`, `git log` with author, committer, subject, body and trailers, `git status`, `HEAD^{tree}`, artifact calls, fixture digests, detection requests, version state, audit size, launches, write-lock permits, clock, version lines, targets, confirmation, files outside the workspace.

## Spec items

| Item | Evidence | Status |
|---|---|---|
| FR-001 | constructor export and the five class seeds prepared once per JVM and name, copied per test; git starts −2085 locally, −2591 over the 30 classes | met |
| FR-002 | per-JVM directory with pid and UUID; per-test copy in `@TempDir`; `twoCopiesAreIndependent`, `templateIsUnchangedAfterATestCommitsInItsCopy`, `theSecondHarnessOfASeedGetsAnUntouchedTemplate` | met |
| FR-004 / Story 2 sc. 2 | every converted class runs on a copy of a template prepared by real `git`; equivalence includes log, trailers, tree and status; mutations 1, 2, 5 caught | met |
| Story 2 sc. 3 | no stand-in used (FR-003 is a MAY, research D-14) | n/a |
| Story 2 sc. 4 | no `Wiring` class changed | met |
| FR-005 | tests run equal baseline plus 27 new on Linux, Windows and local; skipped equal (61 / 160 / 62); five classes `@BeforeEach` only | met |
| FR-009 | templates below `target/`, removed at JVM end (directory empty after own build); copies below JUnit temp | met |
| Edge cases | parallel JVMs (per-JVM directory); test changes workspace (untouched template tests); state the template lacks (other harness paths and `grpAThroughTheLaunch` keep the real export); Windows copy (read-only cleared, mutation 3, Windows CI green); identity and configuration (template made by the same `ExportHarness`, log compares author and committer); serial group (`RepositoryImportTimingTest` unchanged, measured step keeps real git) | met |

## Minor findings (logged)

1. `validation.md` section C "Reading" rests on run 49039849545 (Linux 10:49, Windows 15:56). The PR head run 49041926043 on the same code shows Linux 09:49 (main `d8df8380`: 09:39) and Windows 21:46. The Linux rise looks like runner noise, and the Windows drop is not reproduced. Mandate D decides from its own runs (T028, T030).
2. `data-model.md` and research D-5 still say `copy(name, target)` and "copies become writable without COPY_ATTRIBUTES"; code and tasks.md T021 have `copy(name, preparation, target)` with explicit write flag. Outside this touch set; disclosed by the executor.
3. quickstart §2 `-Dtest` lacks `ImportHarnessTemplateTest` (plan review r2 minor 3, owned by Mandate D, T032).
4. The seeded commit is made once per JVM, so tests of one JVM share its commit id and author date (before: one commit per test). No test depends on it (own full build and CI green); worth knowing when a future test compares commit dates with the harness clock.
5. Windows CI on main `d8df8380` failed once in `LeaseSchedulerTest.startRunsTheFirstTickAtOnceWithoutBlocking:605` (timing test, not touched here; green in this PR's runs). Candidate Loop finding if it recurs.
6. Time targets: Windows 21:46 / 15:56 (> 12 min, SC-001) and `RepositoryImportTest` 319.4 s (> 180 s, SC-002) are not reached by Mandate C alone; Mandate D's success criteria. PR #131 (Mandate B) also edits `validation.md` (section B): whichever PR merges second needs a branch update.

## Claims of the handoff

All claims held: T020 – T026 done and reviewed (T022 and T026 three rounds, last verdicts APPROVED), test counts, `src/main` unchanged, five classes `@BeforeEach` only, nothing outside `target/`, git-start figures. The open minors were disclosed by the executor.
