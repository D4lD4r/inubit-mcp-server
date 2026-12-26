FEATURE: specs/022-full-interface-coverage  AMENDMENT: IMC-64  ROUND: 1

Round 1 of 3. No answer on IMC-3 grants an extra round (decisions/0023).

Reviewed: commit d30da3d8 on branch `022-full-interface-coverage-amend-IMC-64` (PR #147), against `main`, the answer on IMC-64 (option A) and the card IMC-3. Part 1 is the result of the independent spec reviewer, which got paths only. Part 2 is the check of the amendment gate (APEX P2-14, P2-15): scope of the answer, plan, tasks, re-pin and mandate-ready checklist. Part 3 is the verdict of the gate and says why it differs from the verdict of part 1.

# Part 1: independent spec review

The core of the amendment is consistent. The Clarifications entry, Background table and exclusion list, US5 intro, AS3/AS4, AS5 to AS9, FR-016, FR-016a, FR-017 and FR-023 all agree that validation and import are not offered. No `[NEEDS CLARIFICATION]` marker is open, and there is no conflict with the constitution. The reviewer did not read the card IMC-64.

FINDINGS:
- [major] 1. US5 AS12 (also AS1) – AS12 lets the preview say that an archive written with `--excludeModel` holds no model data. LS-1 (T069) disproves it: the archive still held `workflow.xml`, `usertags.xml`, `user.xml` of the owner and its user group, and configuration files. T072a would build and test a false statement. Proposed: the preview says that INUBIT is asked to leave model data out, that on 8.1.17 the archive still held workflows, tags, user records and configuration, that it is confidential, and that the target must already have the matching diagrams and modules. The reviewer asks whether this needs a Question of its own.
- [minor] 2. US5 intro and AS1 – The flow tells the operator to import by hand, but only the Clarifications and the exclusion list say that it is unknown what else an import writes. Proposed: the tool description and the export result say so.
- [minor] 3. FR-016a – "MUST NOT offer the validation or the import" has no scenario. Proposed: a new AS14, a call with the action `validate` or `import` is refused as an unknown action and nothing is sent.
- [minor] 4. Clarifications "Amendment IMC-64" and US5 AS5 – That the last three commands also work with the id of an import is stated as fact, but no import was recorded. Proposed: say that it follows the vendor documentation and is not recorded.
- [minor] 5. US5 AS6 and AS7 vs FR-017 – Both say that the execution reports how many processes were resumed or deleted. LS-1 showed that INUBIT reports no number. Proposed: the result names INUBIT's answer, a number only if INUBIT reports one, and the re-read list.
- [minor] 6. FR-002 – An exclusion reason comes from the documentation or from a check. `process import` was not checked, and `validateExport` was not checked on 9.0. Proposed addition: "or from an owner's decision recorded in Clarifications".
- [minor] 7. Background, "Delivery state" – "The commands of User Stories 5 to 7 have not been run against a real system for this feature" is no longer true after LS-1.

Notes on the accompanying files (not counted by the reviewer): the evidence of T069 is only on the mandate branch `claude/022-imc-3-mandate-a`; `docs/backlog.md` lines 85 and 126 still list both commands; research.md line 294 still says "its two reads".

VERDICT of the spec reviewer: CHANGES_REQUESTED

# Part 2: amendment gate

| Check | Result |
|---|---|
| Only what IMC-64 decides | yes. Option A: AS3 and AS4 removed, FR-016a changed, the import and validation gone from every text that names them; export, `listBlocked`, `resume`, `deleteBlocked` stay, also for an operation imported by hand |
| Within the Intent (IMC-1) | yes. The entries are excluded with a reason, as FR-002 allows for others |
| Answer recorded with its key | yes, Clarifications "Amendment IMC-64" |
| plan.md | matches: revision note, mandate table, known unknowns, touch set A |
| tasks.md | matches: T070 to T074 changed, T067 to T069 unchanged. AS1, AS2, AS5 to AS13 each have a task; both commands have a refusal test (T070, T073) and their coverage rows (T074) |
| data-model.md, contracts, research D-4, live-checks, quickstart | match |
| Re-pin in the PR description | matches plan.md; the block `A` is identical. Risk class high, unchanged; IMC-1 names no preliminary class |

Mandate-ready checklist for IMC-3 after the merge:

| Item | Result |
|---|---|
| Merged spec IDs at a fixed commit | met with the merge commit |
| Executable success criteria | met |
| Bounded, non-goals exclude no scenario in scope | met |
| No unresolved Question on the spec IDs | **not met**: IMC-69 (US5 AS12) is open |
| Known unknowns, live set first | met; LS-1 has run, L-10 is settled by IMC-64 |
| Autonomy level, risk class, `requires`, accountable human | met |
| Touch set | covers every file the tasks name and every file changed on the mandate branch, except the work-state files; see finding 8 |

FINDINGS:
- [minor] 8. plan.md touch set A, T071 – `CredentialGuard`, `CliConcurrencyLimiter` and their tests are added, but only the PR description gives the reason (D-29, first row: a call that never reached INUBIT is `FAILED`). T071 does not name this work. The glob `T/adapter/cli/admin/**` has no reason in the plan.
- [minor] 9. Leftovers – plan.md "Decided questions" 1 still says that the archives stay on the INUBIT hosts; T104 still names L-10 as an open fallback; research.md line 294 says "its two reads". `docs/backlog.md` is covered by the delivery recipe (T074).

# Part 3: verdict

Finding 1 is correct and stays major, but it is a finding on the merged spec, not on this amendment. This PR does not change AS12, and the answer on IMC-64 does not decide its text. An amendment may change only what the answer decides (P2-14, decisions/0024), so the amendment run could not resolve the finding in another round. What the answer does not decide becomes a Question: IMC-69 asks exactly this, is open and blocks IMC-3. T072a cannot start before it is answered, because M1 is not taken while IMC-69 is open. The finding is therefore passed on to IMC-69 and does not send this amendment back.

The amendment itself has no blocker and no major finding. Minor findings 2 to 9 are logged; the amendment for IMC-69 can take them up.

Nothing was contacted: no INUBIT system and no StartCLI.

VERDICT: APPROVED (amendment: 0 blocker, 0 major, 8 minor; 1 major finding on the merged spec, tracked in IMC-69)
