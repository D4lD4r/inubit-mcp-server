# Implementation Plan: Windows CI with fewer git process starts in the test harness

**Branch**: `027-windows-ci-git-starts-plan` | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/027-windows-ci-git-starts/spec.md` (approved in spec
review round 3, merged as `c365613e`).

**Status: DRAFT, blocked.** Planning measured where the git starts come from (research D-8): over
90 % are started by the production code under test, not by the test setup, and 56 % are repeats of
reads whose answer cannot have changed. Within FR-004 and FR-008 about 15–17 % of the starts can go,
estimated about 18 min on Windows against the target of 12 min (SC-001). A Question on IMC-15 asks
which way to go (research D-8, options A–C). `tasks.md` and the mandate cut follow the answer.

## Summary

Decided independently of the Question (research D-1 – D-7):

- **Count first** (Story 4): `GitStarts` counts every git start of test code through a counted
  launcher wrapper and a `TestGit` helper; a JUnit extension found by auto-detection attributes the
  starts to the running class and writes `target/git-starts/<run>-<pid>.txt` per test JVM, all
  executed classes included with 0; both CI jobs print the files. Measured on the unchanged suite
  before any conversion (`validation.md`).
- **Template copies** (FR-001, FR-002, FR-009): per-JVM templates below `target/git-templates/`,
  prepared with real git, copied per test into the test's `@TempDir` without file attributes;
  `GitTemplatesTest` proves copy ≡ fresh preparation.
- **Order** (FR-007): decided on the converted suite's Windows run; `runOrder=balanced` with a
  committed statistics file only if a class still ends last.

Open (Question): whether repeated production reads may be answered by a test-side cache (A), the
production `GitCli` may start fewer processes per read (B), or the targets are re-shaped (C).

## Technical Context

**Language/Version**: Java 21 (unchanged).

**Primary Dependencies**: none new; JUnit 6.1.3 (extension auto-detection), AssertJ.

**Storage**: N/A; git repositories in `@TempDir` and `target/git-templates/`, counts in
`target/git-starts/`.

**Testing**: JUnit 5 platform via surefire (unit run, serial run) and failsafe (integration run).

**Target Platform**: GitHub-hosted `ubuntu-latest` and `windows-latest` (three test JVMs).

**Project Type**: single Maven module; changes limited to test sources, test resources, `pom.xml`
test configuration and `.github/workflows/ci.yml` (FR-008).

**Performance Goals**: SC-001 – SC-003 (Windows ≤ 12 min, no class > 3 min, Linux ≤ 10:50 min).

**Constraints**: FR-002 isolation, FR-004 real git for history-asserting classes, FR-005 same test
counts, FR-008 no production change, FR-009 temp locations.

**Scale/Scope**: 51 test classes start git (research D-9); 15 measured classes start 23578 git
processes locally (research D-8).

## Constitution Check

| Principle | Status |
|---|---|
| III Test-First | Pass: no production code; new test support gets its own tests (`GitTemplatesTest`, counter tests) |
| Technology constraints (dependencies pinned, minimal) | Pass: no new dependency |
| Workflow (spec → plan → tasks) | Blocked: plan incomplete until the Question is answered |
| I, II, IV–VII | Not affected (no production change) |

## Project Structure

```text
specs/027-windows-ci-git-starts/
├── plan.md          # this file (draft)
├── research.md      # D-1 – D-9, measurement and options
├── data-model.md
├── quickstart.md
└── tasks.md         # after the Question is answered
```

## Complexity Tracking

None.
