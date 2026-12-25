FEATURE: `specs/029-import-new-connector-verify`  ROUND: 2

COVERAGE:
- FR-001 → T003, T004, T006, T008
- FR-002 → T005, T006, T008
- FR-003 → T005, T006
- FR-004 → T003, T005, T007, T008
- FR-005 → T003, T004, T008
- FR-006 → T002, T004, T006, T007 (US1–US3); T013–T018 (US4)
- FR-007 → T011, T013, T014, T015, T016, T018 (contradicted by contract §2, see major finding)
- FR-008 → T012, T013, T014, T016
- FR-009 → T013, T015
- FR-010 → T009, T019
- FR-011 → T002 and the general rule in tasks.md
- FR-012 → T004, T006, T007, T008
- FR-013 → T012, T014, T015, T016, T017, T018
- US1 sc. 1–5 → T004 (file level T003)
- US2 sc. 1–6 → T006 (file level T005)
- US3 sc. 1–5 → T007; Edge Cases → T008
- US4 sc. 1, 3, 4, 6 → T013; sc. 2 → T013, T016; sc. 5, 7, 9 → T014; sc. 8 → T014, T016 (see major finding); sc. 10 → T015; whole calls → T016–T018
- SC-001 → T006; SC-002 → T007, T008; SC-003 → T018 (see major finding); SC-004 → T010, T018, T020; SC-005 → after the release, stated openly
- Tasks without a requirement: none. T001, T010 and T020 are justified baseline and gate tasks.

FINDINGS OF ROUND 1:
- Major (placeholder on one side, document behind `@file:`): resolved in D-7, data-model.md, T011, T013, T014 and T015. Both failing cases have tests.
- Default mask of `other`: resolved. It returns a `Shown`, and T013 tests it.
- Repository layout and the equal-content note: layout resolved. The new rule for equal content causes the major finding below.
- Size of T013: resolved by the split into T013 and T014.
- Missing file (`null`): resolved in D-1, T003 and T007.
- `deploy_release` and `check_artifacts`: resolved in T008. `ArtifactCheckService` has no reference to either archive port, as T008 says.
- Test-first statement and mutation checks: resolved in plan.md, T007 and T008.
- Touch sets with `S/reviews/**`: resolved in plan.md and on both cards (cards checked by the review run).

CROSS-CHECK:
- contracts/verify-report.md §1 "O1, O2, O3" ↔ data-model.md "Accepted change": ok
- contracts §1 `VERIFY_MISMATCH`, `IMPORT_FAILED`, `NOT_NEEDED`, `SUCCEEDED`, `createdNotRemoved` ↔ spec FR-012 and `ImportService.java`: ok
- contracts §1 timeout writes no verify report ↔ `ImportService.java:1443`: ok
- contracts §2 masked renderings and byte counts ↔ `ReportMask.Shown.sent` / `server`: ok
- contracts §2 repository block ↔ `ReportMask.other`, `RepositoryStep.verify`: ok
- contracts §2 "a position is also secret if only one side shows a placeholder" ↔ data-model.md "Secret position": ok
- contracts §2 copies of eight or more characters ↔ `SecretCopies.values`: ok
- contracts §2 "shown content is equal … and nothing else" ↔ `Shown.notes`, state table row "value differs", spec FR-007: **mismatch (major)**
- contracts §3 "value differs" ↔ state table: ok
- contracts §3 "`@file:` reference came back as placeholder" ↔ state table: ok
- contracts §3 "content left out" lines ↔ `Shown.leftOut`, D-8: ok
- contracts §3 "mask not available" ↔ `ImportArchivePort.reportMask` default: ok
- contracts §3 "always names that document, also if equal" ↔ T016 "number of files is the same": mismatch in the file count (minor)
- data-model.md `importedNewAs` ↔ research D-2, T003: ok
- data-model.md `Plan.newModules` ↔ `ChangedArtifact.Kind`, `ChangeSet.identical()`: ok
- contracts §4 ↔ FR-010, T009, T019: ok

FINDINGS:
- [major] contracts/verify-report.md §2 (rule for equal content) and §3, data-model.md state table, research D-6, T014, T016 – The rule for equal shown content removes the information that FR-007 and SC-003 require.
  - **Case 1, contradiction with FR-007 and US4 sc. 8:** a keystore is sent, and the re-export shows another plain value or an empty one at that position. Nothing else differs. Both sides are masked to the same placeholder, so the shown content is equal. Contract §2 then allows the headings and the "shown content is equal" note "and nothing else". That forbids the note "the value of `<property path>` differs", which FR-007, §3 and the state table require in exactly this case.
  - **Case 2, property not named (SC-003, FR-008):**
    - A password is sent empty, and the re-export shows its placeholder. This is a mismatch today, because `SecretPaths` leaves a blank value unchanged. T011 passes an empty value at a forced place to the replacer, so the mask shows the placeholder on both sides. The state table has no row for a sent empty value, so the report does not name the property.
    - The same happens for a plain value in a harmless-looking property that comes back as a placeholder. T013 tests this case, but only the masking. The state table gives it no note.
  - **Expected change:**
    - Contract §2 and D-6: equal content suppresses only the line diff and the `LineDiff` note on bytes. All notes of `Shown.notes` stay.
    - State table and §3: add the sent empty value, with the re-export as placeholder and as plain value. Define a neutral line that names the property when a real mismatch is hidden by the mask, for example "`<property path>`: the server shows a placeholder". It must not claim that the value differs (FR-007, US4 sc. 9).
    - T014 and T016: add tests in which the masked place is the only difference in the file, for a changed value, an emptied value, a sent empty value and the harmless-looking property. Each asserts that the property is named.
- [minor] contracts §3 (last paragraph), T016 – A document at a secret position is always named, also if it is equal on both sides. The "content left out" block starts with `=== <path>`, and `ImportService.java:1451` counts these headings for "differs … in N file(s)". An equal document would raise that number, against T016 and data-model.md `VerifyReport`. Name an equal document in a `\` note of the `module.xml` block, or count the differing files separately, and add the case to T016.

MANDATE CARDS (mandate-ready checklist, P2-15; checked by the review run on 2026-12-24 against plan.md at c50d217a):

| Check | IMC-66 (A) | IMC-67 (B) |
|---|---|---|
| Merged spec IDs at a fixed commit (bf831710) | ok | ok |
| Success criteria executable | ok | ok, but the tests must gain the cases of the major finding |
| Bounded; non-goals name spec IDs and exclude nothing in scope | ok | ok |
| No unresolved Question on the spec IDs | ok | ok |
| Known unknowns listed | ok | ok |
| Autonomy level and risk class (high, not below the Intent) | ok | ok |
| `requires` and touch set; no cycle; shared modules sequenced | ok | ok |
| Accountable human named | ok | ok |

Both cards stay in Draft: M1 needs an approved plan. No finding concerns mandate A.

The review run checked the major finding against contract §2, the state table and the spec. FR-007 and US4 scenario 8 define the wanted result, so this is a gap in the plan, not in the spec.

VERDICT: CHANGES_REQUESTED
