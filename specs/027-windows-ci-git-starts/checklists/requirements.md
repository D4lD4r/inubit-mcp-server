# Specification Quality Checklist: Windows CI with fewer git process starts in the test harness and the git adapter

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-11-30
**Re-validated**: 2026-12-09 (amendment for IMC-31 option B; again after spec review round 1 of the amendment)
**Feature**: [spec.md](../spec.md)

## Content Quality

- [x] No implementation details (languages, frameworks, APIs)
- [x] Focused on user value and business needs
- [x] Written for non-technical stakeholders
- [x] All mandatory sections completed

## Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain
- [x] Requirements are testable and unambiguous
- [x] Success criteria are measurable
- [x] Success criteria are technology-agnostic (no implementation details)
- [x] All acceptance scenarios are defined
- [x] Edge cases are identified
- [x] Scope is clearly bounded
- [x] Dependencies and assumptions identified

## Feature Readiness

- [x] All functional requirements have clear acceptance criteria
- [x] User scenarios cover primary flows
- [x] Feature meets measurable outcomes defined in Success Criteria
- [x] No implementation details leak into specification

## Notes

- The feature is about the test harness and the CI pipeline, so git processes, test JVMs, test
  classes and the Maven run time are the domain of the outcome, not implementation choices. The spec
  names them because the Intent's success criteria are stated in them. It does not prescribe how the
  template copy or the version history stand-in are built.
- The users are the developers of the project; "non-technical stakeholders" is read as "the Product
  Lead deciding on the Intent".
- No clarification markers: the Intent's success criteria are taken as approved with the Intent
  (Assumptions). The only defaults set by the spec are the 10 % noise allowance on the Linux job and
  the choice of measured runs (pull request run plus first `main` run after the merge).
- Round 1 rework (2026-11-30, `reviews/shaping-1/spec-r1.md`): the three major findings are settled in the
  spec's Clarifications section and in FR-003/FR-004 (real git vs stand-in, FR-004 first), FR-006
  (what the git start counter counts and where) and FR-007 (test JVM count stays). All eight minor
  findings are addressed as well. These are spec choices within the Intent; none needed a Question.
- Round 2 rework (2026-11-30, `reviews/shaping-1/spec-r2.md`): the major finding is settled in FR-003,
  FR-004 and Story 2 scenario 2 (a per-test copy of a template prepared by real `git` counts as a
  real git repository). The three minor findings are addressed in FR-003 and Story 2 scenario 4
  (`Wiring` classes: only the `Wiring` git starts stay unchanged), FR-006 and Story 4 (per-JVM
  template line, all three test runs write counts) and Story 4 scenario 3 (`validation.md`). Spec
  wording within the Intent; none needed a Question.
- Amendment (2026-12-09, Intent re-shaped after Question IMC-31, option B): the scope widens to the
  inside of the production git adapter `GitCli` (FR-008 amended, FR-010 to FR-013, Story 5,
  SC-006); risk class medium. The three decisions of the re-shaping (option B scope, risk class,
  fresh review count) were taken by Daniel in the attended specify run and are recorded in the
  Clarifications section and on IMC-15; no clarification marker remains. The spec names `GitCli`
  and its reads because they are the subject of the change, as the test harness was before; it does
  not prescribe how starts are combined or which answers are reused beyond the safety rule of
  FR-011. The reviews of the first shaping moved to `reviews/shaping-1/`; the review of this
  amendment starts at `reviews/spec-r1.md`.
- Spec review round 1 of the amendment (`reviews/spec-r1.md`, 2026-12-09, changes requested, 4
  major, 6 minor): re-validated after the revision. Two majors needed a human decision and were
  decided by Daniel in the attended specify run (a reused `show` answer only after confirming its
  commit, FR-011; writes not changed, FR-010), recorded in the Clarifications and on IMC-15. The
  other two majors were resolved in the spec's wording (failure of a combined git start, FR-010;
  test-first rule with characterization tests, FR-013). The six minors were taken into account:
  FR-012 (byte limit, nothing kept on disk, thread-safety scope), Background and Assumptions (the
  50–60 % estimate counts more reuse than FR-011 allows; the re-measurement decides), Story 5
  scenario 4 (what "the same" means and how it is checked) and Story 5 scenario 1 ("empty
  repository" merged into "repository without any commit"). No clarification marker remains.
