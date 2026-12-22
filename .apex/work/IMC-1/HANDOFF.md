# Handoff — IMC-1 · Specifying → Spec review (I12) · 2026-12-22 · specify run 1

## Status
Spec `specs/022-full-interface-coverage/spec.md` revised on branch `022-full-interface-coverage-us5-us7` (base: main
`63bceda4`). The feature was specified in November; US1–US4 are delivered, US5–US7 are the open
scope. This run amends the existing spec, it does not create a new feature.

## Done since last handoff
- Compared the spec with the coverage list, the live recordings (T014–T055), the released tools and
  the cards IMC-2 to IMC-5, IMC-7, IMC-12.
- Spec changes, all listed in Clarifications "Resumption with User Stories 5 to 7": delivery state;
  root-only thread and privileged-workflow reads (US1 AS1, US6 AS5, AS18, AS19, FR-018, FR-024);
  completion rule for entries no test system can check (FR-002); `passwd --encryptedPassword`
  excluded (FR-022); count comparison above 10,000 processes and `msgdel -a` (FR-017); unknown
  outcome of a change and existing export file (Edge Cases); imports without a readable protocol
  (FR-024); INUBIT 7.4 out of scope.
- `docs/backlog.md` and `checklists/requirements.md` updated.

## Next step
Spec review round 1 of this revision. The older `reviews/spec-r1.md` to `spec-r3.md` belong to the
first specification of November 2026; do not overwrite them.

## Open questions
- None.

## Decisions received
- None in this run.

## Tried and discarded
- A new feature directory for US5–US7: the spec, plan, tasks and mandate cards all point to 022.

## Assumptions, risks, gotchas
- `plan.md`, `research.md`, `tasks.md` and `contracts/` are unchanged and lag behind the spec: at
  least T079, T088 (threads and privileged share), T093, T100, T102 and the coverage rows
  `passwd --encryptedPassword`, `msgsend -f`, `msgdel -a`, `create -o` need work in the plan phase.
- IMC-1 names no preliminary risk class. M1 needs one for IMC-3, IMC-4 and IMC-5; IMC-2 was high.
- The mandate cards IMC-3 to IMC-5 are pinned to `915f2aef` and need a new pin after the merge.
- The live checks T069, T079 and T092 need the owner's approval per command set (FR-026).
- `.specify/feature.json` is local; set it to `specs/022-full-interface-coverage`.
- The repository is public: no customer or artifact names.

## Claims for verification
- Every decision in the new Clarifications section rests on a recording, an earlier owner decision
  or the merged plan (research D-7, D-14, D-18, "Live recording T014", L-4).

## Budget
Not tracked by the pilot setup.
