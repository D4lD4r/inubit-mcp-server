# Handoff — IMC-1 · Planning → Plan review (I15) · 2026-12-22 · plan run

## Status
`plan.md`, `research.md`, `data-model.md`, `contracts/`, `quickstart.md` and `tasks.md` are revised for
US5 to US7 against the merged spec `4b4b97ac`. New: `live-checks.md` with the command sets LS-1 to LS-8.
The work is cut into ten mandates A to J (plan.md "Mandates"), each a Draft card linked to IMC-1
(A IMC-3, B IMC-52, C IMC-4, D IMC-53, E IMC-54, F IMC-5, G IMC-55, H IMC-56, I IMC-57, J IMC-58). No code
was changed; no build and no test was run. No review of this revision exists yet.

## Next step
Plan review, first round of this revision: write `reviews/plan-r7.md` (`plan-r1` to `plan-r6` belong to the
plan of November). Then I16 or I17.

## What the reviewer should look at first
- The mandate cut: a chain of ten, because every mandate extends the same registries (plan.md "Why a chain").
- Risk: `high`, and `critical` for F and G (personal data). IMC-1 names no preliminary class.
- D-23: a configuration change sends only the changed settings. D-30: the refused settings.
- D-25: the import actions were corrected after the StartCLI help.
- D-29: the new outcome `UNKNOWN`.

## Open questions
- None for a human now. L-10 (where an import reads the archive from) and L-11 (whether a partial
  configuration changes other settings) can lead to a Question card after their live set.

## Assumptions, risks, gotchas
- The tasks T067 to T102 were rewritten and renumbered; earlier reviews use the old numbers.
- Every mandate with a live set waits for an Owner action (approval per set, FR-026). No Owner
  action card exists yet, on purpose: the command sets are not reviewed. After I17 they are raised from
  `live-checks.md`, at the latest by the run that claims the mandate (M13).
- US7 joins `delivered-stories` only in T104: the coverage check allows no `planned` row once all stories
  are delivered.
- The five minor findings of `spec-r6` are planned in their stricter reading; the spec is unchanged.
- IMC-12 is fixed in T093 unless it is released before.
- The vendor facts used (help output of StartCLI, vendor pages of 8.1) were read on 2026-12-22; nothing was
  checked on a real system.
- The repository is public: no customer or artifact names.

## Budget
Not tracked by the pilot setup.
