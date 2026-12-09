# Spec review — 027-windows-ci-git-starts — round 3

- Intent: IMC-15 (status Spec review)
- Spec: `specs/027-windows-ci-git-starts/spec.md` at `daffa2ee`
- Reviewer: `d4ld4r-speckit-duo:spec-reviewer`, started by the APEX review run (account APEX Verifier), independent of the spec run, given paths only
- Date: 2026-11-30
- Verdict: **APPROVED** (3 minor; no blocker, no major)

## Findings

- [minor] Story 1 scenario 1 / SC-001 to SC-003 – "The pull request run" doesn't say which run counts when a PR gets several pushes. Proposed wording: "...on the last CI run of the pull request before the merge and on the first `main` run after the merge."
- [minor] FR-006 / Story 4 scenario 1 – It is unclear whether test classes that start no git process get a line with count 0 or are left out. This matters for the before/after comparison in `validation.md`, where a class that drops to zero would otherwise disappear. Proposed wording: "...one line per test class that ran in that JVM (class name, count; 0 included)", or say explicitly that zero-count classes are left out.
- [minor] FR-009 – "Removed when the JVM ends at the latest" can't hold if a test JVM crashes or is killed, for example a Windows hang like the run of `6f46ea68`. Proposed addition: "...per-JVM templates below `target/` are also removed by `mvn clean`, so a killed JVM leaves nothing outside the build directory." Or limit per-JVM templates to `target/`.

Minor findings are logged and do not send the spec back (P2-14 review gate); the plan run can take them into account.

## Round 2 findings

All 4 findings from `reviews/spec-r2.md` are resolved:

- Major: a per-test copy of a template repository prepared by real `git` counts as a real git repository (FR-003, FR-004, Story 2 scenario 2, round-2 clarification).
- The `Wiring` wording in FR-003 and Story 2 scenario 4 is fixed.
- Counting rules are settled: a separate line per template, and all three test runs write counts (FR-006, Story 4).
- The validation evidence has a location: `specs/027-windows-ci-git-starts/validation.md`.

## Other checks

- No `[NEEDS CLARIFICATION]` markers left.
- Requirements and acceptance scenarios match. Every FR is covered by a scenario or an SC; FR-007, FR-008 and FR-009 are constraints checked by review and the CI configuration.
- Checked against the codebase: CI runs `mvn -B -ntp clean verify` on Linux and `-DforkCount=3` on Windows (`.github/workflows/ci.yml` lines 29 and 57); `src/test/resources/junit-platform.properties` does not enable parallel execution inside a JVM, so counting per test class (FR-006) is well defined.
- No conflict with the constitution (`.specify/memory/constitution.md` v2.1.0): the change is limited to test code (FR-008), Principle III (Test-First) is protected by FR-004, FR-005 and SC-005.
- Technology names in the spec (`-DforkCount=3`, `target/git-starts/`, `java.io.tmpdir`, JUnit temp directories) come from recorded clarifications and are acceptable for a feature about test infrastructure.

## Intent check (IMC-15)

- **Business requirements:** not changed beyond the Intent. Targets are the Intent's: at most 12 min on Windows, no class over 3 min, Linux not slower (made concrete as at most 10:50 min), same number of tests. The direction is the Intent's: a template copied per test, a stand-in where git is not under test. Additions only make the Intent stricter or checkable: no new skipped tests and no weaker assertions (FR-005), fixed fork count (FR-007), git start counter (Story 4, P3, test code only).
- **System architecture:** not changed. Production code and the shipped JAR are excluded (FR-008); a needed production change stops the work and raises a Question.
- No Question card needed.
