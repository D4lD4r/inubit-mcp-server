FEATURE: specs/022-full-interface-coverage  AMENDMENT: IMC-69  ROUND: 1

Round 1 of 3. No answer on IMC-3 grants an extra round (decisions/0023).

Reviewed: commit 805a0185 on branch `022-full-interface-coverage-amend-IMC-69` (PR #148), against `main` 70fccd39, the answer on IMC-69 (option A) and the card IMC-3. Part 1 is the result of the independent spec reviewer, which got paths only. Part 2 is the check of the amendment gate (APEX P2-14, P2-15): scope of the answer, plan, tasks, re-pin and mandate-ready checklist.

# Part 1: independent spec review

The major finding of `amend-IMC-64-r1.md` is resolved: the preview no longer says that the archive holds no model data. The Clarifications entry, AS1 and AS12 agree; research D-5, T072a and the `export` preview in the contract match them. AS12 is testable for a missing choice and for both values. No `[NEEDS CLARIFICATION]` marker is open, and there is no conflict with the constitution. The reviewer did not read the card IMC-69 and did not check the LS-1 evidence.

FINDINGS on the amended text:
- [minor] 1. US5 AS12, Clarifications "Amendment IMC-69" – "The whole user group" does not say whose group. The Clarifications entry says "the owner and its user group"; AS12 drops the owner. Proposed: "of the whole user group of the workflows' owner".
- [minor] 2. US5 AS12 – With model data included, the preview uses the same list and does not name the modules, although AS12 defines model data as "the diagrams and modules". Proposed: "Without `--excludeModel`, the preview also says that the archive holds the diagrams and modules of the processes."

FINDINGS on the merged spec, not caused by this amendment (all open since `amend-IMC-64-r1.md`):
- [minor] 3. US5 AS6 and AS7 vs FR-017 – Both say that the execution reports how many processes were resumed or deleted; LS-1 showed that INUBIT reports no number.
- [minor] 4. FR-016a – No acceptance scenario for "MUST NOT offer the validation or the import"; T070 and T073 test it.
- [minor] 5. Background, "Delivery state" – "have not been run against a real system for this feature" is no longer true after LS-1.
- [minor] 6. FR-002 – An owner's decision is not among the permitted exclusion reasons.
- [minor] 7. US5 introduction and AS1 – The flow tells the operator to import by hand; only the Clarifications and the exclusion list say that it is unknown what else an import writes.
- [minor] 8. Clarifications "Amendment IMC-64" and US5 AS5 – That the commands work with the id of an import run by hand is stated as fact, but no import was recorded.

VERDICT of the spec reviewer: APPROVED

# Part 2: amendment gate

| Check | Result |
|---|---|
| Only what IMC-69 decides | yes. Option A: AS1 and AS12 carry each sentence of the option, for both values of `excludeModel`; the sentence on matching diagrams and modules stays. The option itself stays |
| Within the Intent (IMC-1) | yes. Only the preview text changes |
| Agrees with the evidence | yes. research.md "Live recording T069" on the mandate branch, "Also seen": workflow, tag and user files of the owner and of its user group, and configuration, in spite of `--excludeModel` |
| Answer recorded with its key | yes, Clarifications "Amendment IMC-69" |
| Leftovers of the old statement | none in spec, plan, tasks, research, contracts, data model, quickstart, docs and schemas |
| plan.md | matches: revision note, pin, known unknowns, touch set A |
| tasks.md | matches: T072 names the test double, T072a has the texts and a test for both values; the other tasks are unchanged |
| Touch set globs (major finding of the mandate review, 2026-12-27) | resolved. `T/testing/**` is dropped; commit c98bd7e3 confirms that US4 only moved `RecordingAuditPort` there. `T/application/Fake*.java` and `T/adapter/cli/admin/**` are replaced by file names. `admin-runtime-*` stays a glob with a reason |
| Re-pin in the PR description | matches plan.md; block `A` is the same apart from the `without` line, which the list of hotspots in the description applies |

The touch-set change is not part of the answer. It belongs to the re-pin and resolves the finding of the mandate review; it changes no behaviour.

Mandate-ready checklist for IMC-3 after the merge:

| Item | Result |
|---|---|
| Merged spec IDs at a fixed commit | met with the merge commit |
| Executable success criteria | met; one test per scenario, AS12 for both values |
| Bounded, non-goals exclude no scenario in scope | met |
| No unresolved Question on the spec IDs | met with QC5 on IMC-69; IMC-64 is Applied, IMC-63 is Done |
| Known unknowns, live set first | met; LS-1 has run, none is open |
| Autonomy level and risk class | met; high, unchanged. IMC-1 names no preliminary class |
| `requires` and touch set | met; none required. The set covers every file T070 to T074 and their recipes name, and every file changed on the mandate branch, except the work-state files |
| Accountable human | met, Daniel Decker |

No blocker and no major finding. The minor findings are logged.

Run locally: `NoCustomerIdentifiersTest`, `DevelopmentToolsReferenceTest`, `InterfaceCoverageDocsTest`, `InterfaceCoverageResourceTest`, 44 tests, green. Nothing was contacted: no INUBIT system and no StartCLI.

VERDICT: APPROVED (0 blocker, 0 major, 8 minor)
