# Handoff — IMC-15 · Plan review → In execution · 2026-12-10 · plan review round 2 (option B)

## Status
Plan review run (APEX Verifier, queued by the plan run after I15, unattended). Independent
reviewer `d4ld4r-speckit-duo:plan-reviewer` (paths only) on plan and tasks at `4d8a491f`: verdict
**APPROVED**, round 2 of 3, no blocker, no major, 3 minor. Mandate cards IMC-41 – IMC-44 checked
against the mandate-ready checklist (P2-15): all items met. Review file
`specs/027-windows-ci-git-starts/reviews/plan-r2.md`. Moves: M1 Draft → Mandate ready for IMC-41,
IMC-42, IMC-43, IMC-44, then I7 Plan review → In execution for IMC-15.

## Done in this run
- Plan review round 2: all findings of round 1 confirmed fixed (2 major, 9 minor).
- Mandate-ready check of the four cards: spec pinned at `0172ccce` (main), plan at `4d8a491f`;
  touch sets cover every path named by the tasks of each range; requires match the "is blocked by"
  links (IMC-41 ← IMC-45, IMC-47; IMC-42 ← IMC-41; IMC-43 ← IMC-41, IMC-45; IMC-44 ← IMC-42,
  IMC-43); no cycle; no open Question in IMC.

## Next step
No run handed over (M1 and I7 are not handover moves, P2-14 rule 7). The board sweep claims the
mandates (M3) when their requires are `Released`: first IMC-45 and IMC-47 (feature 028, IMC-34),
then IMC-41 (Mandate A), then IMC-42 and IMC-43 in parallel, then IMC-44.

Minor findings for the execution runs (logged in `reviews/plan-r2.md`):
1. IMC-42 (B), D-10 / T016: map the exit stage of the `cat-file --batch` start to today's
   behaviour (exit before the line-2 header → `Optional.empty()`), or fall back to three starts on an
   unexpected exit; name the 64 MiB Drain edge.
2. IMC-43 (C), D-5 / T020 / T021: `Files.copy` keeps the read-only flag on Windows; clear it on
   copied files and before the shutdown-hook delete; add a Windows deletion case to T020.
3. IMC-43 (C), plan "Template scope (C)" / quickstart §2: the per-variant equivalence test is
   `ImportHarnessTemplateTest` (T022); name it there and add it to the quickstart command.

## Open questions
- None. No finding needed a human decision.

## Decisions received
- Earlier runs (see spec Clarifications): option B, risk class medium, `GitCli` inside only, writes
  unchanged, a reused `show` answer only after confirming its commit.
- IMC-34 (2026-12-10, in session, Daniel): IMC-34 first; IMC-41 blocked by IMC-45 and IMC-47,
  IMC-43 by IMC-45; IMC-15 rebases its test changes afterwards.

## Assumptions, risks, gotchas
- The plan branch `027-windows-ci-git-starts-plan` is not merged to `main`; the cards pin plan and
  tasks at `4d8a491f` on that branch. Each mandate's branch is cut from `main` (after its requires
  are merged) and reads plan and tasks from the pinned commit.
- The Intent card text still says "Risk class: low, test code only"; the cards carry medium
  (Daniel's in-session decision of 2026-12-09). Updating the card text is the Product Lead's.
- The worktree `/Users/dadecker/Development/Privat/inubit-mcp-server-027p` holds the plan branch.
- Unrelated local changes in `.claude/skills/speckit-git-*` of the main checkout are not part of
  this feature.
- Jira: cloudId `danieldecker.atlassian.net`.
