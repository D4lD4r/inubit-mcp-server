# Implementation Plan: Windows CI with fewer git process starts in the test harness and the git adapter

**Branch**: `027-windows-ci-git-starts-plan` | **Date**: 2026-12-09, revised 2026-12-10 after plan review round 1 (`reviews/plan-r1.md`) | **Spec**: [spec.md](spec.md)

**Input**: Feature specification `specs/027-windows-ci-git-starts/spec.md`, amended for option B
(IMC-31) and approved in spec review round 2 of the amendment (`reviews/spec-r2.md`), merged as
`0172ccce`; plan based on `main` at `b6ab8c6b`. Intent IMC-15, risk class medium. Across Intents:
implemented after feature 028's mandates IMC-45 and IMC-47 (decision on IMC-34, 2026-12-10; see
"Implementation order and mandate cut").

## Summary

The Windows CI job spends most of its time starting `git` processes; over 90 % of them come from
the production git adapter `GitCli` under test, the rest from per-test repository setup (research
D-8). The plan removes about 60 % of the git starts of the slowest classes in four mandates:

1. **Count first** (Story 4, FR-006; research D-1 – D-4): a counted launcher and a `TestGit` helper
   in test code, a JUnit extension that writes `target/git-starts/<run>-<pid>.txt` per test JVM, a
   CI step in both jobs that prints the files. Measured on unchanged tests and unchanged `GitCli`
   ("before" in `validation.md`, spec review r2 minor 4).
2. **`GitCli` starts fewer git processes per read** (Story 5, FR-008, FR-010 – FR-013; research
   D-10 – D-12): `show` in one `cat-file --batch` start instead of three; `lastServerState` and
   `localChanges` in one `log --ignore-missing … HEAD` start instead of two. Same results and
   failures, writes unchanged, no reuse store. Start-count tests first (failing), characterization
   tests passing before and after.
3. **Template repositories** (FR-001, FR-002, FR-009; research D-5, D-6): the common starting
   state of `ImportHarness`, and the class-level seed commit of five `Repository*` classes, is
   prepared once per test JVM below `target/git-templates/` and copied per test into the test's
   `@TempDir`.
4. **Measure and order** (Stories 1 – 3, FR-005, FR-007, SC-001 – SC-005; research D-7, D-13): CI
   runs of the finished branch, fork order only if a class still ends last, `validation.md`
   completed. A missed target is raised as a Question (FR-008), not fixed by changing the targets.

No class uses a version history stand-in (research D-14); every class keeps real git.

## Technical Context

**Language/Version**: Java 21 (unchanged).

**Primary Dependencies**: none new; JUnit 6.1.3 (extension auto-detection), AssertJ; git ≥ 2.32
(unchanged minimum: `cat-file --batch` and `--ignore-missing` exist in it, research D-10, D-11).

**Storage**: N/A. Repositories in `@TempDir` and `target/git-templates/`; counts in
`target/git-starts/`; `GitCli` keeps nothing between calls (D-12).

**Testing**: JUnit 5 platform via surefire (unit run, serial run) and failsafe (integration run),
real git in both CI jobs.

**Target Platform**: GitHub-hosted `ubuntu-latest` and `windows-latest` (three test JVMs on
Windows, unchanged, FR-007); the shipped server on every platform for the `GitCli` change.

**Project Type**: single Maven module.

**Performance Goals**: SC-001 – SC-003 (Windows ≤ 12 min, no class > 3 min, Linux ≤ 10:50 min);
SC-006 (fewer git starts per changed read).

**Constraints**: FR-002 isolation; FR-004 real git for history-asserting classes; FR-005 same test
counts; FR-008 production change only inside `GitCli`; FR-009 temp locations; FR-010 same results
and failures, writes unchanged; FR-011 state-dependent reads see every change; FR-013 test-first.

**Scale/Scope**: 51 test classes start git (class decision table below); the 15
measured classes start 23578 git processes locally (research D-8).

## Constitution Check

*Gate before Phase 0; re-checked after Phase 1 design.*

| Principle | Status |
|---|---|
| I Safe by Default | Pass: every git start keeps the fixed `-c` safety options, empty hooks directory, environment, timeout and stopping (FR-010, D-10); no write changes; nothing touches INUBIT |
| II Secrets out of the conversation | Not affected: no secret handling changes |
| III Test-First | Pass: start-count tests for each changed read written first and seen failing; characterization tests of the results pass before the change (FR-013); new test support has its own tests (`GitTemplatesTest`, counter tests) |
| IV Use-case-oriented tools | Not affected: no tool or contract changes |
| V Adapter isolation & version compatibility | Pass: change stays inside the git adapter; interface (`VersionHistoryPort`) and callers unchanged; minimum git version unchanged (2.32) |
| VI Bounded output | Pass: `show` reads exactly the announced size; nothing kept between calls (D-12) |
| VII Observability | Pass: failure messages keep error code, likely cause and next step; audit records unchanged (Story 5 scenario 4) |
| Technology constraints | Pass: no new dependency |
| Workflow (spec → plan → tasks → review gates) | Pass: spec approved; this plan and `tasks.md` go to plan review |

Post-design re-check: unchanged — D-10 – D-14 add no production type, no dependency and no
interface change.

## Project Structure

### Documentation (this feature)

```text
specs/027-windows-ci-git-starts/
├── spec.md          # approved (amendment, reviews/spec-r2.md)
├── plan.md          # this file
├── research.md      # D-1 – D-14
├── data-model.md    # test-support types and the reads of GitCli
├── quickstart.md    # how each success criterion is checked
├── tasks.md         # /speckit-tasks, cut into mandates A – D
├── validation.md    # created by mandate A, filled by B, C, D
└── reviews/         # spec and plan review rounds
```

No `contracts/`: the feature changes no external interface (FR-008, FR-010).

### Source Code (repository root)

```text
src/main/java/de/dadecker/inubit/mcp/adapter/git/GitCli.java      # mandate B, inside only
src/test/java/de/dadecker/inubit/mcp/testsupport/                 # new package (A, C)
├── GitStarts.java            # counts, counted launcher (A)
├── GitStartsExtension.java   # attribution (A)
├── GitStartsReport.java      # report file, rewritten at every root close (A)
├── TestGit.java              # the one helper that runs git from test code (A)
├── GitTemplates.java         # per-JVM templates, copy per test (C)
└── (tests of the above)
src/test/java/de/dadecker/inubit/mcp/adapter/git/GitCliStartsTest.java   # B: starts per call, characterization
src/test/resources/junit-platform.properties                       # A: extension auto-detection
src/test/resources/META-INF/services/org.junit.jupiter.api.extension.Extension   # A
src/test/java/de/dadecker/inubit/mcp/application/ExportHarness.java   # A: counted launcher, git() via TestGit
src/test/java/de/dadecker/inubit/mcp/application/ImportHarness.java   # C: constructor from template copy; seeded form
src/test/java/de/dadecker/inubit/mcp/application/ImportHarnessTemplateTest.java   # C: template copy ≡ real export
src/test/java/de/dadecker/inubit/mcp/application/Repository{Import,ImportFailure,Restore,Step,ChangeSet}Test.java   # C: @BeforeEach seed from a seeded template
src/test/java/…/{GitCliTest,TwoProfilesTest,…SecretLeakTest,IdentifierScanner}.java   # A: git via TestGit
pom.xml                                                            # A: gitStarts.run per run; D: runOrder if needed
.github/workflows/ci.yml                                           # A: print git starts in both jobs
```

## Class decision table (FR-003, FR-004, SC-005)

Base commit `b6ab8c6b`. "FR-004" = the class asserts on git history or the git adapter. "Decision":
`real git` (unchanged), `template copy` (real git on a per-test copy, FR-001) or `Wiring` (git
through production `Wiring`, no test-side change to its `GitCli`). "Mandate": the mandate that
changes the class's git setup (A = counted launcher only).

| Class | Git through | FR-004 | Decision (mandate) |
|---|---|---|---|
| `ArchiveExportSecretLeakTest` | ProcessBuilder; Wiring (`export_archives`, no git) | yes | real git; counted (A) |
| `ChangeSetBuilderTest` | ExportHarness | yes | real git |
| `ConflictDetectorTest` | ExportHarness | no (results depend on `lastServerState`/`show`) | real git |
| `DeployExecuteTest` | DeployHarness | yes | real git |
| `DeployFailureTest` | DeployHarness | yes | real git |
| `DeployProtocolMissingTest` | DeployHarness | no | real git (added by 028, base `c1af0aca`) |
| `DeployReleaseToolTest` | DeployHarness | yes | real git |
| `DeployRobustnessTest` | DeployHarness | yes | real git |
| `DeploySecretLeakTest` | DeployHarness; ProcessBuilder | yes | real git; counted (A) |
| `DeployServiceVersionTest` | DeployHarness | no | real git |
| `DeployTimingTest` (serial) | DeployHarness | no | real git |
| `DeployTransformerRewriteTest` | DeployHarness | no | real git |
| `DevelopmentAuditTest` | ImportHarness; one test `ExportHarness.large` | no | template copy (C, via `ImportHarness`) |
| `ExportArtifactsToolTest` | ExportHarness; Wiring (1 test) | yes | real git; Wiring |
| `FakeServerTest` | ImportHarness (1 test) | no | template copy (C, via `ImportHarness`) |
| `GitCliStartsTest` | GitCli direct; `TestGit` | yes | real git (added by B, base `c1af0aca`) |
| `GitCliTest` | GitCli direct; ProcessBuilder | yes | real git; counted (A); assertions unchanged (FR-013) |
| `GitStartsTest` | `TestGit` (the counted launcher under test) | yes | real git (added by A, base `c1af0aca`) |
| `GitTemplatesTest` | `TestGit`; `GitTemplates` | yes | real git (added by C, base `c1af0aca`) |
| `ImportArtifactsToolTest` | ImportHarness | no | template copy (C, via `ImportHarness`) |
| `ImportConfirmationTest` | ImportHarness | yes | template copy (C, via `ImportHarness`) |
| `ImportHarnessTemplateTest` | ImportHarness; ExportHarness | yes | real git (copy against a real export, added by C, base `c1af0aca`) |
| `ImportInubitNormalizationTest` | ImportHarness | no | template copy (C, via `ImportHarness`) |
| `ImportPlainSecretPathTest` | ImportHarness.module | no | template copy (C, via `ImportHarness`) |
| `ImportProtocolMissingTest` | ImportHarness | no | template copy (C, via `ImportHarness`; added by 028, base `c1af0aca`) |
| `ImportRecoveryTest` | ImportHarness | yes | template copy (C, via `ImportHarness`) |
| `ImportRollbackTest` | ImportHarness | yes | template copy (C, via `ImportHarness`) |
| `ImportSecretLeakTest` | ImportHarness (grp-b, grp-a, module); ProcessBuilder | yes | template copy (C, via `ImportHarness`); counted (A) |
| `ImportServiceRefusalTest` | ImportHarness | no | template copy (C, via `ImportHarness`) |
| `ImportServiceTest` (serial) | ImportHarness | yes | template copy (C, via `ImportHarness`) |
| `ImportServiceVersionTest` | ImportHarness | no | template copy (C, via `ImportHarness`) |
| `ImportTagTest` | ImportHarness | yes | template copy (C, via `ImportHarness`) |
| `ImportTransformerRewriteTest` | ImportHarness.module | no | template copy (C, via `ImportHarness`) |
| `NoCustomerIdentifiersTest` | IdentifierScanner (`git ls-files` on the project) | no | real git; counted (A) |
| `NodeDeployerWriteLockTest` | DeployHarness; ImportHarness (1 test) | yes | template copy (C, via `ImportHarness`) for the import test; deploy tests real git |
| `OwnStaleMarkTest` | DeployHarness; ImportHarness | no | template copy (C, via `ImportHarness`) for the import tests; deploy tests real git |
| `RepositoryChangeSetTest` | ImportHarness | yes | template copy (C, via `ImportHarness`); class seed from a seeded template, `@BeforeEach` changed (C) |
| `RepositoryImportFailureTest` | ImportHarness | yes | template copy (C, via `ImportHarness`); class seed from a seeded template, `@BeforeEach` changed (C) |
| `RepositoryImportTest` | ImportHarness | yes | template copy (C, via `ImportHarness`); class seed from a seeded template, `@BeforeEach` changed (C) |
| `RepositoryImportTimingTest` (serial) | ImportHarness | no | template copy (C, via `ImportHarness`); the measured step keeps real git, threshold unchanged |
| `RepositoryRestoreTest` | ImportHarness | yes | template copy (C, via `ImportHarness`); class seed from a seeded template, `@BeforeEach` changed (C) |
| `RepositoryStepTest` | ImportHarness | no (classification uses `show`) | template copy (C, via `ImportHarness`); class seed from a seeded template, `@BeforeEach` changed (C) |
| `RestoreBackupToolTest` | ImportHarness | no | template copy (C, via `ImportHarness`) |
| `RestoreDeploymentTest` | DeployHarness | no | real git |
| `RestoreServiceTest` | ImportHarness | yes | template copy (C, via `ImportHarness`) |
| `SecretLeakTest` | GitCli direct; ProcessBuilder | yes | real git; counted (A) |
| `SetActiveTest` | ImportHarness (+ grp-a/grp-b variants) | yes | template copy (C, via `ImportHarness`) |
| `SetActiveToolTest` | ImportHarness | no | template copy (C, via `ImportHarness`) |
| `TwoProfilesTest` | Wiring; ProcessBuilder | yes | Wiring; counted (A) for its own `git` calls |
| `UserGroupOwnerTest` | ImportHarness (grp-b) | no | template copy (C, via `ImportHarness`) |
| `WindowsReadOnlyToolsTest` | Wiring | no | Wiring |
| `WindowsWriteToolsTest` | ImportHarness/DeployHarness through the launch | yes | real git (launch variants keep a real export) |
| `WiringAuditTest` | ImportHarness; Wiring | no | template copy (C, via `ImportHarness`); Wiring for the tool call |
| `WorkspaceExportTest` | ExportHarness | yes | real git (export is the act under test) |
| `WorkspaceLocalChangesTest` | ExportHarness | yes | real git |
| `WorkspaceServiceRepositoryExportTest` | ExportHarness | yes | real git |
| `WriteRaceToolsTest` | DeployHarness; ImportHarness | no | template copy (C, via `ImportHarness`) for the import part; deploy part real git |

51 classes start git; 28 assert on git history or the adapter (FR-004) and all of them keep
real git, as today or on a template copy that real `git` prepared; 29 get a template copy: 24
without a change to the class itself, because the common starting state is built in the
`ImportHarness` constructor (export of the fixture into a new repository: `init`, `status`, `add`,
`diff`, `commit`, `rev-parse`, `status`), and five `Repository*` classes whose `@BeforeEach` also
commits a class-level seed, which change only their `@BeforeEach` ("Template scope (C)"). Inventory by reading the code at `73d53eff` (= `b6ab8c6b` plus this plan's
draft; test sources unchanged since `6f46ea68`). Classes that build a harness or `Wiring` but start
no git (for example `ArchiveRoundTripTest`, `DeployServiceTest`, `PackageOnlyTest`,
`V61RefusalTest`, `V74RefusalTest`) are not listed. No `live`/`live-store` class and no `*IT` class
starts git. The test-side starts of all classes are counted by A through `ExportHarness` and
`TestGit`; "counted (A)" marks classes whose own `git` calls A routes through `TestGit`.

**Template scope (C)**: one template per distinct set of `ImportHarness` constructor arguments
(content hash of the fixture, owner, diagram group or module, plugin type) with the scripted
StartCLI launcher, prepared on first use in the JVM and holding the workspace exactly as the
constructor's export leaves it (`grpA`, `module`, the public constructor used with `grp-b.zip` and
with `ExportHarness.large(…)`). `GitTemplatesTest` proves copy ≡ fresh export per variant (D-6);
a variant whose copy differs keeps the real export. The "through the launch" variants keep the
real export (the launch is under test). `ExportHarness`
classes keep real git: their export is part of the act or setup under test, and they are not among
the slow classes (D-8).

**Class-level seeds (FR-001)**: five classes commit the same seed in every `@BeforeEach` on top of
`ImportHarness.grpA`: repository files through `repositoryFile` (in `RepositoryChangeSetTest` also two
module references), then `exports.history.commitAll("export dev/jdoe: repository", Server-State)` —
`RepositoryImportTest`, `RepositoryImportFailureTest`, `RepositoryRestoreTest`, `RepositoryStepTest`,
`RepositoryChangeSetTest`. That is the same starting state in every test, so FR-001 applies: they
get a **seeded template** (research D-5), keyed by the harness variant plus a seed name, prepared
once per JVM by running the seed callback on a real-export harness and copied per test without
running it again. Only their `@BeforeEach` changes; what follows the commit (uncommitted edits,
`FakeServer` set-up, service construction) stays per test, and `RepositoryChangeSetTest` reads the
seeded commit id with one `rev-parse HEAD`. `ImportHarnessTemplateTest` proves seeded copy ≡ real
export plus seed (D-6). The other `commitAll` calls in test code are no common starting state:
`ChangeSetBuilderTest`, `ConflictDetectorTest` and the later commits inside `RepositoryImportTest`
tests commit a test-specific edit as part of the act; `ImportArtifactsToolTest` (one test method)
and `RepositoryImportTimingTest` (one test, the measured step keeps real git) build their seed once
per class already; `GitCliTest` tests `commitAll` itself; `WorkspaceExportTest` only delegates to
it.

## Implementation order and mandate cut

| Mandate | Spec slice | Research | Requires | Parallel with |
|---|---|---|---|---|
| **A** Git start counter and "before" baseline | Story 4 (sc. 1, 2; sc. 3 "before"), FR-006 | D-1 – D-4, D-13 (1) | IMC-45, IMC-47 (feature 028) | – |
| **B** `GitCli`: fewer git starts per read | Story 5, FR-008, FR-010 – FR-013, SC-006 | D-10 – D-12 | A | C |
| **C** Template repositories for the common starting state | FR-001, FR-002, FR-009, Story 2 sc. 2 – 4, edge cases on templates | D-5, D-6, D-9 | A, IMC-45 (feature 028) | B |
| **D** Measure, order the forks, validate | Stories 1 – 3, Story 4 sc. 3 "after", FR-005, FR-007, SC-001 – SC-005 | D-7, D-13 (3) | B, C | – |

- **Across Intents** (P2-18; Daniel's decision on IMC-34, 2026-12-10, plan of feature 028 "Across
  Intents"): IMC-45 changes `ImportHarness.java` (also changed by C) and `ImportSecretLeakTest.java`
  (A); IMC-47 changes `DeploySecretLeakTest.java` (A). IMC-34 goes first: A starts after IMC-45 and
  IMC-47 are merged, C after IMC-45 and A. Each 027 mandate branch is cut from that `main` or rebased
  onto it before its pull request. A's baseline (T012) and C's inventory of the constructor's
  effects (T022) are therefore taken on `main` after IMC-34's mandates, so "before" and "after"
  measure the same suite. On the board: IMC-41 is blocked by IMC-45 and IMC-47, IMC-43 by IMC-41
  and IMC-45.
- A lands first within this Intent so that the baseline is measured before any class is converted
  and before `GitCli` changes (Story 4 scenario 3, spec review r2 minor 4).
- B and C touch disjoint files except the shared hotspot `validation.md`, where each fills only its
  own section that A creates (P2-18). B does not touch the harnesses or `GitCliTest`; C does not
  touch `GitCli` or `GitCliTest`.
- D measures the pull request run of its own PR (the branch then holds A – C) and the first `main`
  run after its merge (SC-001 – SC-003). A missed target → Question on IMC-15 naming the stand-in
  (D-14) as the next lever inside the spec; no target is changed.
- Every mandate carries the Intent's risk class **medium**; B is the one with production impact
  (every import, export and restore goes through `GitCli`).

Task ranges, `requires` and touch sets per mandate: see `tasks.md`.

## Complexity Tracking

No constitution violations; nothing to justify.
