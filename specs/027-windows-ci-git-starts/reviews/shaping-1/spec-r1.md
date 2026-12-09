# Spec review — 027-windows-ci-git-starts — round 1

- Intent: IMC-15 (status Spec review)
- Spec: `specs/027-windows-ci-git-starts/spec.md` at `5b54ff95`
- Reviewer: `d4ld4r-speckit-duo:spec-reviewer`, started by the APEX review run (account APEX Verifier), independent of the spec run
- Date: 2026-11-30
- Verdict: **CHANGES_REQUESTED** (3 major, 8 minor; no blocker)

## Findings

- [major] FR-003 vs Story 2 scenario 3 / FR-004 – Three problems in one requirement. (a) FR-003 says non-history tests MUST NOT start git, but Story 2 scenario 3 says they "may" use a stand-in. (b) The test "subject is not the version history" overlaps with FR-004's test "assertions concern the git history". Many ExportHarness/import tests have export or import as their subject but still assert on commits, messages or tags. (c) A hard MUST across the whole suite runs into FR-008: tests that get their GitCli through production `Wiring` (e.g. MainTest, TwoProfilesTest, SecretLeakTest paths) cannot swap in a stand-in without a production change. Proposed wording: "A test runs against a real git repository if any of its assertions concerns git history content or the git adapter (FR-004 takes precedence). Other tests that get their VersionHistoryPort from a test harness (ExportHarness, deploy and import harnesses) SHOULD use the version history stand-in. Tests that get it through production wiring are left as they are." Also align Story 2 scenario 3 with whichever of MUST or SHOULD you choose.
- [major] FR-006 / Story 4 – It is unclear what gets counted and where the count shows up. GitCli takes an injectable ProcessLauncher, so test code can count git starts in harness-built GitCli instances. It cannot count git starts from GitCli instances built by production `Wiring` without changing production code (FR-008). "Available" also has no location. Questions: Does the count cover only git starts through harness-created launchers, or every git process in the test JVM? Where does it appear (a file under `target/`, the console summary, the CI log)? Proposed wording: "The harness counts the git processes started through test-created process launchers and writes one line per test class (class name, count) to <location> at the end of each test JVM. Git starts through production wiring are not counted and the report says so."
- [major] FR-007 / Assumptions (three test JVMs) – It is not settled whether the plan may change the number of Windows test JVMs (`-DforkCount=3` in `.github/workflows/ci.yml`). The Intent says the gain should come from fewer git starts, and the Assumptions measure "with the current three test JVMs". But FR-007 only covers order and distribution. Question: May the fork count change? Proposed wording for FR-007: "The number of test JVMs per platform stays as today (Windows 3, Linux default); only the order and distribution of classes over them may change."
- [minor] FR-005 vs SC-004 – SC-004 lets the baseline be re-read when tests are added on `main`, but FR-005 and Story 2 scenario 1 say "the same number" with no such exception. Add the same rule to FR-005, or point FR-005 to SC-004.
- [minor] FR-005 / Story 2 – Nothing forbids weakening assertions or loosening timing thresholds, which is another way a test can silently stop checking something. Proposed addition to FR-005: "No assertion is removed or weakened and no time threshold is raised, except where a stand-in replaces git under FR-003 and the assertion moves to what the stand-in recorded."
- [minor] SC-005 – "the list of such tests" has no owner and no point in time. Proposed wording: "The plan lists, from the base commit of the branch, every test class that asserts on git history, and states for each whether it uses real git or the stand-in afterwards. The review checks that list."
- [minor] Story 4 scenario 2 – A before/after comparison needs before-counts, so the counter has to run on the unchanged tests first. State that the counter is added and measured before any test is converted.
- [minor] FR-009 – A template prepared once per test JVM outlives each test's own temporary directory, so "below the test's temporary directories" is ambiguous for it. Proposed wording: "...below a JUnit-managed temporary directory (per test or per class), or for per-JVM templates below `java.io.tmpdir` or `target/`, removed when the class or JVM ends at the latest."
- [minor] Edge case "serial test group ... keeps its timing assertions meaningful" – This can't be tested as written. Proposed wording: "Tests in the `serial` group whose measured step includes git operations keep using real git for that step, and their time thresholds stay unchanged."
- [minor] SC-001 to SC-003 / Out of Scope – Two open cases: (a) the PR run or the first `main` run hangs, like the 47-min run of `6f46ea68`; (b) the post-merge `main` run misses a target. State what happens in each case, e.g. "a hung run is re-run once and the hang is recorded as a separate finding; a missed target on `main` reopens IMC-15 as a follow-up".
- [minor] Background table – The first count column is called "parallel unit run" for Linux too, but the Linux job runs one default surefire JVM. Rename it to "default unit run".

No `[NEEDS CLARIFICATION]` markers remain. No conflict with the constitution: FR-008 limits the change to test code, and FR-004/FR-005 support Principle III.

## Gate assessment (review run)

- Round 1 of 3; blocker and major findings send the spec back → I13 (Spec review → Specifying).
- The spec stays within the Intent and changes no architecture (FR-008: test code and CI configuration only), so no Question card is needed. The FR-007 question (fork count) is a scope choice within the Intent's direction; the spec run decides it, or raises a Question if it cannot.
- Process note: the Intent text was handed to the reviewer as a file that was written only after the reviewer had started, so the reviewer checked the spec against the Intent text quoted in the spec's "Input" line. That quote matches the IMC-15 description.

VERDICT: CHANGES_REQUESTED
