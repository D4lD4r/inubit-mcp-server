# Spec review — 027-windows-ci-git-starts — round 2

- Intent: IMC-15 (status Spec review)
- Spec: `specs/027-windows-ci-git-starts/spec.md` at `cd136383`
- Reviewer: `d4ld4r-speckit-duo:spec-reviewer`, started by the APEX review run (account APEX Verifier), independent of the spec run, given paths only
- Date: 2026-11-30
- Verdict: **CHANGES_REQUESTED** (1 major, 3 minor; no blocker)

## Findings

- [major] FR-003 / FR-004 / Story 2 scenario 2 / SC-005 – The spec doesn't say whether a test class that asserts on git history may run on a per-test file copy of a template repository. FR-003 sorts each class into one of three options: "keeps real git, uses a template copy (FR-001) or uses the stand-in". That reads as if a template copy is something other than real git. Story 2 scenario 2 also demands "a real git repository created by real `git` commands", and a file copy is not made by git commands. Read strictly, FR-004 bans template copies for exactly the classes the Intent is about (`RepositoryImportTest` 401 s and the other import/history classes at the top of the baseline table). The plan would then have to fall back to `git clone`, or to nothing, and the SC-005 review check could not be decided. Proposed wording for FR-004: "...MUST keep running against real git repositories and real `git` commands. A per-test copy of a template repository that real `git` commands prepared (FR-001) counts as a real git repository." Story 2 scenario 2: "...runs against a real git repository: one created by real `git` commands, or a per-test copy of such a template." FR-003 list: "keeps real git as today, uses real git on a template copy (FR-001), or uses the stand-in".
- [minor] FR-003 ("keeps real git unchanged") vs FR-001 (MUST) – Some `Wiring`-based classes build their workspace with their own test-side `git` calls, e.g. `TwoProfilesTest` (`git -C workspace` helper next to `TestWiring`). "Unchanged" can mean the whole class stays as it is, or only that its production-wired `GitCli` stays. If it means the whole class, FR-001's MUST still applies to that class's setup, so the two requirements conflict. Proposed wording for FR-003: "A test class that gets git through production `Wiring` keeps the git starts of that `Wiring` unchanged (FR-008); the repository setup done by its own test code falls under FR-001 like any other test class."
- [minor] FR-006 / Story 4 – Two counting rules are open. (a) Per-JVM templates (FR-001, FR-009): which test class gets the git starts of preparing them? Proposed: "git starts that prepare a per-JVM template are reported on their own line (e.g. `<template>`), not attributed to a class". (b) "At the end of each test JVM" doesn't say whether the serial unit run and the integration run are covered, or only the main unit run. State which of the three test runs write counts. Then the CI log check in Story 4 scenario 2 has a definite expected set.
- [minor] Story 4 scenario 3 – "the feature's validation evidence" has no location. Earlier features use `validation.md` in the feature directory (e.g. `specs/023-test-home-isolation/validation.md`). Proposed: "...is recorded in `specs/027-windows-ci-git-starts/validation.md`", or say that the plan names the file.

## Round 1 findings

All 3 major and 8 minor findings from `reviews/spec-r1.md` are resolved: FR-003 MAY with FR-004 precedence, FR-006 location and scope, FR-007 fork count, FR-005 → SC-004 plus the no-weakening rule, SC-005 owner and time, counter-first order, FR-009 per-JVM templates, serial-group wording, hung or missed-run rules, Background column name.

## Other checks

- No `[NEEDS CLARIFICATION]` markers.
- No conflict with the constitution: test-only scope (FR-008); Principle III protected by FR-004, FR-005 and SC-005.
- Technology names (`-DforkCount=3`, `target/git-starts/`, `java.io.tmpdir`) come from recorded clarifications of a test-infrastructure feature and are acceptable here.
- No change of business requirements beyond the Intent and no architecture change, so no Question card.
