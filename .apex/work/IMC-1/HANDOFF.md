# Handoff — IMC-1 · Plan review → Planning (I16) · 2026-12-22 · plan review run

## Status
Plan review round 1 of 3 of the revision for US5 to US7: CHANGES_REQUESTED, 0 blocker, 6 major, 4 minor.
Review file: `specs/022-full-interface-coverage/reviews/plan-r7.md`. Reviewed commit: 7433ea71. Plan, tasks
and the ten Draft mandate cards were not changed by the review. No mandate is `Mandate ready`.

## Next step
Plan run: resolve the major findings in plan, research, data model, contracts, live-checks and tasks, and
update the cards they name (IMC-5, IMC-55, IMC-56, IMC-57, IMC-58). Then I15; the next review is
`plan-r8.md`, round 2 of 3.

## Major findings
1. Reading groups, roles and additional groups is an unnamed assumption (LS-5; F and G).
2. The fallbacks of L-10 and L-11 in research.md contradict D-4, D-23 and live-checks.md; T104 points there.
3. Contract fields without a validation rule; `UploadType` values; results of `validate` and `listBlocked`.
4. Apostrophe in `msgsend`: one rule for both fields, quoting decided or recorded in LS-7.
8. IMC-57 is `critical` by the plan's own rule (user administration on 9.0).
9. IMC-58: live steps without a command set, T046d no longer applicable, touch set incomplete.

## Open questions
- None for a human now. Finding 4 leads to the spec phase only if FR-020 has to be narrowed.

## Assumptions, risks, gotchas
- `plan-r1` to `plan-r6` belong to the plan of November; they do not count for the round limit.
- The Owner actions for the live sets are not raised yet; the command sets are still under review.
- No build, no test and no contact to a real system in this run.
- The repository is public: no customer or artifact names.

## Budget
Not tracked by the pilot setup.
