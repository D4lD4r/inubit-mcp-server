FEATURE: `specs/029-import-new-connector-verify`  ROUND: 4

COVERAGE:
- FR-001 → T003, T004, T006, T008
- FR-002 → T005, T006, T008
- FR-003 → T005, T006
- FR-004 → T003, T005, T007, T008
- FR-005 → T003, T004, T008
- FR-006 → T002, T004, T006, T007 (US1–US3); T013–T020 (US4)
- FR-007 → T011, T013, T014, T016, T017, T018, T020
- FR-008 → T012, T013, T014, T015, T017
- FR-009 → T013, T016, T017
- FR-010 → T009, T021
- FR-011 → T002, T020 and the general rule in tasks.md
- FR-012 → T004, T006, T007, T008
- FR-013 → T012, T014, T016, T018, T019, T020
- US1 sc. 1–5 → T004 (file level T003)
- US2 sc. 1–6 → T006 (file level T005)
- US3 sc. 1–5 → T007; Edge Cases → T008
- US4 sc. 1, 3, 4, 6 → T013
- US4 sc. 2 → T013, T015, T017
- US4 sc. 5, 7, 8, 9 → T014; whole calls for sc. 8 and 9 → T018
- US4 sc. 10 → T016, T018
- SC-001 → T006
- SC-002 → T007, T008
- SC-003 → T015, T017, T018, T020
- SC-004 → T010, T020, T022
- SC-005 → after the release; plan.md and T022 say so
- Tasks without a requirement: none. T001, T010 and T022 are justified baseline and gate tasks.

FINDINGS OF ROUND 3:
- Major (a differing property is not named if only a later line of its value differs): resolved.
  - D-8 and contract §3 add the note "some of the lines above belong to it".
  - The note covers multi-line properties, assignments and variable defaults.
  - Contract §2 now requires every differing property to be named, whether its shown values differ or not. The one exception is the pair that FR-007 calls not comparable.
  - T015 tests this at file level, T017 in whole calls, both with and without a masked copy.
  - The rule fits the code: `XmlNormalizer` keeps the line breaks of a text, and `LineDiff` prints no context lines.
- Minor (password sent empty): resolved by D-7 rule 4. T011 and T013 have one case for each mark.
- Minor (state-table rows with `@file:`): resolved. T016 has a parameterized test over all of these rows.
- Minor (old T016 too large): resolved by the split into T017 and T018.

CROSS-CHECK:
- contracts/verify-report.md §1 O1, O2, O3 ↔ data-model.md "Accepted change": ok
- contracts §1 `EXECUTED`, `FAILED`, `VERIFY_MISMATCH`, `IMPORT_FAILED`, `NOT_NEEDED`, `SUCCEEDED`, `createdNotRemoved` ↔ spec FR-012: ok
- contracts §1 no verify report after a timeout ↔ `ImportService.java` (report written only if `failure == null`): ok
- contracts §2 masked renderings and byte counts ↔ `ReportMask.Shown.sent` / `server`: ok
- contracts §2 repository block ↔ `ReportMask.other`, labels in `RepositoryStep.verify`: ok
- contracts §2 equal shown content ↔ `Shown.notes`, D-6, T017: ok
- contracts §2 position secret through one side only (placeholder, or marked and empty) ↔ data-model.md "Secret position", D-7 rules 2 and 4: ok
- contracts §2 "Every differing property is named" ↔ spec US4 sc. 2, SC-003, D-8: ok
- contracts §2 copies of eight or more characters ↔ `SecretCopies.values`, FR-013: ok
- contracts §3 "value differs", "the server shows a placeholder", "`@file:` reference came back as placeholder" ↔ state table: ok
- contracts §3 "masked copy" ↔ data-model.md, first paragraph after the state table: ok
- contracts §3 "belong to it" ↔ data-model.md, second paragraph after the state table, D-8, T015: ok
- contracts §3 "content left out" lines ↔ `Shown.leftOut`, D-8: ok
- contracts §3 "Report mask not available" ↔ `ImportArchivePort.reportMask` default: ok
- contracts §3 lines at the end of the report ↔ `ReportMask.secretDocuments`, `VerifyReport`: ok
- data-model.md `importedNewAs` ↔ D-2, T003: ok
- data-model.md `Plan.newModules` ↔ D-3, T004: ok
- data-model.md secret marks ↔ `SecretPaths.kind`, `isKeyMaterial`, `copy`, `variable`: ok
- contracts §4 ↔ FR-010, T009, T021: ok

OTHER CHECKS:
- **Constitution:** the check is honest. The loosened check and today's leak are both named as pre-research risks, and the residual risks are listed in D-9.
- **Architecture:** dependencies point inward. XML rules stay in `adapter/archive/v81`, the port belongs to the domain, and the application decides when the rules apply. No new dependency or needless layer.
- **Known unknowns:** the retry with an identical, unsent workflow is named as open. It fails safe, so it does not decide the scope and needs no earlier live check.
- **Order and mandates:** task order and [P] marks are consistent. Task ranges, `requires` and touch sets in plan.md match tasks.md.

FINDINGS:
- [minor] research D-8 "Lines belong to it", T015 – The rule does not say what happens to a `Property` with child elements other than `Property`.
  - `XmlNormalizer` puts such children on lines of their own. D-8 says indentation does not count as a line break, so a reader can conclude that no note is needed. The property name would then be missing from the report.
  - My search of the sources and fixtures found this shape only in repository metadata and REST or queue answers, not in a module or workflow file. It is therefore an edge case.
  - Expected change: state that such a child element also triggers the note, and add one case to T015.
- [minor] quickstart.md V-8 – The expected result is hard to read: "also with a placeholder on one side only with a masked place as the only difference, and with …". Expected change: separate the three cases with commas.

I checked by reading the documents and the code; I ran no build or test. I did not check the mandate cards IMC-66 and IMC-67 on the board.

MANDATE CARDS (mandate-ready checklist, P2-15; checked by the review run on 2026-12-25 against plan.md and tasks.md at ee912097):

| Check | IMC-66 (A) | IMC-67 (B) |
|---|---|---|
| Merged spec IDs at a fixed commit (bf831710) | ok | ok |
| Success criteria executable | ok | ok; they now contain the case of the major finding of round 3 |
| Bounded; non-goals name spec IDs and exclude nothing in scope | ok | ok |
| No unresolved Question on the spec IDs (IMC-68 is Applied) | ok | ok |
| Known unknowns listed | ok | ok (none) |
| Autonomy level and risk class (high, not below the Intent) | ok | ok |
| `requires` declared, no cycle | ok (none) | ok (IMC-66, also as a link) |
| Touch set covers every file the tasks name; no glob; hotspots listed one by one | ok | ok |
| Overlaps named and sequenced (B requires A; module lease with feature 022) | ok | ok |
| Accountable human named | ok | ok |

Findings on the cards:

- [minor] IMC-67, touch set – `T/application/FakeInubit.java` and `T/application/ImportHarness.java` are listed, but no task of mandate B (T011–T022) names them. The claimed touch set (r1) should drop them if the work does not need them.
- [minor] IMC-67, success criteria – "also with a placeholder on one side only with a private key in a document behind `@file:`" lacks a comma between two cases. Same wording problem as in quickstart.md V-8.

Base check: IMC-65 has no predecessor. The spec pin bf831710 is the head of `main`.

Round 4 is the last granted round (three, plus one extra round granted by IMC-68, decisions/0023).

VERDICT: APPROVED
