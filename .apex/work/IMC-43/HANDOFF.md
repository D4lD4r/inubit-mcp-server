# Handoff — IMC-43 · Executing → Verifying · 2026-12-13 · execution run (APEX Executor)

## Status
Mandate C of feature 027 (IMC-15), tasks T020 – T026 all done, each through implementer → independent
task reviewer (`specs/027-windows-ci-git-starts/reviews/T020-r1.md` … `T026-r3.md`).
PR #132 (https://github.com/D4lD4r/inubit-mcp-server/pull/132), branch `claude/027-imc-43-mandate-c`,
base `main` `d8df8380`. M4 (Executing → Verifying) is taken once the checks of this commit are green.
Spec `specs/027-windows-ci-git-starts/spec.md` @ `0172ccce`; plan and tasks on `main`.

## Done since last handoff
- T020 `GitTemplatesTest` (8) → T021 `testsupport/GitTemplates` (once per name per JVM below
  `target/git-templates/<pid>-<random>/`, read-only flag cleared on copies and before the
  shutdown-hook delete, plan review r2 minor 2).
- T022 inventory of the constructor's effects (validation.md section C, effects 1 – 8) and
  `ImportHarnessTemplateTest` (19; copy ≡ real export per variant and ≡ real export plus seed per
  seed, leak tests per effect kind, "through the launch" not templated) — 3 review rounds.
- T023 `ImportHarness` copies templates for `grpA`, `module` and the public constructor; replays
  `exports.artifacts` effects; seeded form `grpA(temp, Seed)`, `Seed.of`, `SeedBody`, shared
  `IMPORT_SEED`, `RESTORE_SEED`, `STEP_SEED`, `CHANGE_SET_SEED`, package-private `byRealExport`;
  `withoutEditMode()` bytes fixed once (zip timestamp changed the template key).
- T024 `@BeforeEach` of the five `Repository*Test` classes (−11 git starts per test).
- T025 local full build: unit 11848 / serial 18 / integration 4, 62 skipped, 13:32 min; nothing
  outside `target/` (`target/git-templates` empty after the run).
- T026 validation.md section C "After the conversion (T026)": git starts 35044 → 32959 locally,
  Linux CI 35043 → 32958, Windows CI 34843 → 32819; CI run 49039849545 green (Linux 10:49,
  Windows 15:56).

## Next step
Verification run (APEX Verifier) checks PR #132 against the spec in its own worktree (M5 / M6).

## Open questions
- None.

## Decisions received
- IMC-34 (2026-12-10, Daniel): feature 028 mandates first; branch cut after IMC-45 merged.
- Risk class medium (Daniel, 2026-12-09) → after verification M8 by the Product Engineer.

## Tried and discarded
- Seed definitions inside `ImportHarnessTemplateTest` (T022 r1): a second callback under the same
  template name would let class order decide the template; replaced by shared seed constants.

## Assumptions, risks, gotchas
- **Linux CI 10:49 vs Mandate A's 08:29 (+2:20)**, larger than the ~1 min Linux spread and 1 s under
  SC-003's 10:50. This run cannot tell the cause; Mandate D (T028, T030) must explain it with the
  per-class `Time elapsed`. Windows 15:56 vs 18:20 is inside the Windows spread (not conclusive).
- Slowest Windows class still `RepositoryImportTest` 319.4 s (> 3 min, SC-002): most starts come
  from test bodies, not from the harness export (section C). Mandate D's concern.
- Docs outside the touch set disagree with the code: `data-model.md` and research D-5 say
  `copy(name, target)`; the code (and tasks.md T021) has `copy(name, preparation, target)`, first
  preparation per name wins. D-5's "copies become writable without COPY_ATTRIBUTES" is wrong on
  Windows. quickstart §2 `-Dtest` lacks `ImportHarnessTemplateTest` (plan review r2 minor 3, T032).
- `ImportProtocolMissingTest` (from IMC-45) gets template copies through T023 without a code change;
  it is not among plan.md's 29 classes.
- Known Windows CI flake (IMC-41 handoff): import tests `PRECONDITION_FAILED … could not be
  restored`; rerun once if it recurs.
- `tools/__pycache__/` appears after a full build in every worktree (Python-based tests, gitignored).

## Claims for verification
- T020 – T026 done as tasks.md states; reviews in `reviews/T02*-r*.md`.
- Tests run equal Mandate A's baseline plus 27 new tests on Linux, Windows and local (SC-004).
- Only test code and validation.md section C changed; `git diff d8df8380 -- src/main` is empty (FR-008).
- No assertion or time threshold changed (FR-005); in the five classes only `@BeforeEach` and the
  imports/constants/helper it left unused.
- Nothing written outside `target/` and JUnit temp directories (FR-009).

## Budget
Not metered in the pilot.
