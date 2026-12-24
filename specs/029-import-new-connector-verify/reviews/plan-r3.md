FEATURE: `specs/029-import-new-connector-verify`  ROUND: 3

COVERAGE:
- FR-001 → T003, T004, T006, T008
- FR-002 → T005, T006, T008
- FR-003 → T005, T006
- FR-004 → T003, T005, T007, T008
- FR-005 → T003, T004, T008
- FR-006 → T002, T004, T006, T007 (US1–US3); T013–T018 (US4)
- FR-007 → T011, T013, T014, T015, T016, T018
- FR-008 → T012, T013, T014, T016
- FR-009 → T013, T015
- FR-010 → T009, T019
- FR-011 → T002 and the general rule in tasks.md
- FR-012 → T004, T006, T007, T008
- FR-013 → T012, T014–T018
- US1 sc. 1–5 → T004 (file level T003)
- US2 sc. 1–6 → T006 (file level T005)
- US3 sc. 1–5 → T007; Edge Cases → T008
- US4 sc. 1, 3, 4, 6 → T013
- US4 sc. 2 → T013, T016 (incomplete, see major finding)
- US4 sc. 5, 7, 8, 9 → T014; sc. 10 → T015; whole calls → T016–T018
- SC-001 → T006
- SC-002 → T007, T008
- SC-003 → T018 (incomplete, see major finding)
- SC-004 → T010, T018, T020
- SC-005 → after the release, stated openly in plan.md
- Tasks without a requirement: none. T001, T010 and T020 are justified baseline and gate tasks.

FINDINGS OF ROUND 2:
- Major (equal shown content suppresses the notes): resolved.
  - Contract §2 and D-6 drop only the line diff and its own notes. All notes of `Shown.notes` stay.
  - The state table has rows for a sent empty value and for a plain value in a harmless-looking property. Contract §3 has the neutral "the server shows a placeholder" line.
  - T014 and T016 test the masked place as the only difference.
- Minor (an equal document raises the file count): resolved. `ReportMask.secretDocuments` and the lines at the end of the report add no `=== ` heading and are not part of the differences. T016 covers three cases: another file differs, only a repository file differs, nothing differs.

CROSS-CHECK:
- contracts/verify-report.md §1 "O1, O2, O3" ↔ data-model.md "Accepted change": ok
- contracts §1 `EXECUTED`, `FAILED`, `VERIFY_MISMATCH`, `IMPORT_FAILED`, `NOT_NEEDED`, `SUCCEEDED`, `createdNotRemoved` ↔ spec FR-012 and `ImportService.java`: ok
- contracts §1 timeout writes no verify report ↔ `ImportService.java`, report written only if `failure == null`: ok
- contracts §2 masked renderings and byte counts ↔ `ReportMask.Shown.sent` / `server`: ok
- contracts §2 repository block ↔ `ReportMask.other`, `RepositoryStep.verify` labels: ok
- contracts §2 equal shown content ↔ `Shown.notes`, D-6, T016: ok
- contracts §2 "a position is also secret if only one side shows a placeholder" ↔ data-model.md "Secret position", D-7: ok
- contracts §2 copies of eight or more characters ↔ `SecretCopies.values`: ok
- contracts §2 "No property is lost behind the mask (SC-003)" ↔ spec US4 sc. 2, SC-003: **mismatch (major)**. The rule covers only properties whose shown value is equal.
- contracts §3 "value differs", "the server shows a placeholder", "`@file:` reference came back as placeholder" ↔ state table: ok
- contracts §3 "masked copy" ↔ data-model.md, paragraph after the state table: ok
- contracts §3 "content left out" lines ↔ `Shown.leftOut`, D-8: ok
- contracts §3 "Report mask not available" ↔ `ImportArchivePort.reportMask` default: ok
- contracts §3 lines at the end of the report ↔ `ReportMask.secretDocuments`, `VerifyReport`: ok
- data-model.md `importedNewAs` ↔ research D-2, T003: ok
- data-model.md `Plan.newModules` ↔ `ChangedArtifact.Kind`, `ChangeSet.identical()`, `ConflictDetector.detect`: ok
- contracts §4 ↔ FR-010, T009, T019: ok

FINDINGS:
- [major] contracts/verify-report.md §2 ("No property is lost behind the mask") and §3, research D-8, T014, T016, T018 – The report does not name a differing plain property if the difference is on a later line of a multi-line value.
  - **Requirement:** US4 sc. 2 wants "the differing lines, including the name of each differing property". SC-003 wants the differing property named in every report, except where FR-009 leaves the content out.
  - **Cause:**
    - `XmlNormalizer` writes a text exactly as read, so a property value keeps its line breaks.
    - `ConflictDetector.LineDiff` cuts the common lines before and after the difference.
    - The `name` attribute stands only on the first line of the property.
  - **Failing case:** a plain property holds a multi-line value (for example an SQL statement or a script that is not extracted to a file), and only its second line differs. The report shows `-<second line>` and `+<second line>` without the property name. No note applies, because the shown values are not equal.
  - **Gap in the plan:** D-8 treats "visible in the line diff" as "named", and the contract rule covers only equal shown values. No task tests a multi-line plain property.
  - **Expected change:**
    - Add a neutral note to contract §3 and D-8, for example `\ <property path>: the lines above are part of its value`. It names each differing property whose start tag is not among the printed lines.
    - Extend the rule in contract §2 to this case.
    - Add the case to T014 (file level) and to T016 or T018 (whole call), once without and once with a masked copy in the same value.
- [minor] research D-7 rule 1, data-model.md "Secret position", T013 – A `type="Password"` property that was sent empty is no secret position by itself, because the `SecretPaths` walk skips a blank value.
  - If the re-export shows it with another `type`, a harmless name and a plain value, no rule of D-7 applies and the report prints the value.
  - The spec defines a secret position by a value that an export replaces, so this case is at its edge.
  - Expected change: treat a property as secret if its type or name makes it secret, also when its value is blank. Add the case to T013. Otherwise name it as an accepted residual risk in D-9.
- [minor] T014, T015 – T014 tests every row of the state table without `@file:`, but T015 does not list all rows with it. Two are missing: a plain or empty value whose re-export shows an `@file:` reference, and an `@file:` reference that comes back as another value or another reference (both "value differs"). Add them to T015.
- [minor] T016 – The task is large for one implement/review round. It has a new application type, the change in `ImportService.verify()`, the lines at the end of the report and more than ten whole calls. Split it, for example into `VerifyReport` with the wiring and the notes first, then the `secretDocuments` lines and the remaining whole calls.

Not checked here: the mandate cards IMC-66 and IMC-67 on the board. In plan.md the task ranges, `requires` and touch sets are consistent with tasks.md. The major finding concerns only mandate B; no finding concerns mandate A (T001–T010).

I checked the major finding by reading `XmlNormalizer.java` and `ConflictDetector.LineDiff`, not by running it. The spec already defines the wanted result, so this is a gap in the plan, not in the spec.

MANDATE CARDS (mandate-ready checklist, P2-15; checked by the review run on 2026-12-24 against plan.md at d028b6b3):

| Check | IMC-66 (A) | IMC-67 (B) |
|---|---|---|
| Merged spec IDs at a fixed commit (bf831710) | ok | ok |
| Success criteria executable | ok | ok, but the tests must gain the case of the major finding |
| Bounded; non-goals name spec IDs and exclude nothing in scope | ok | ok |
| No unresolved Question on the spec IDs | ok | ok |
| Known unknowns listed | ok | ok |
| Autonomy level and risk class (high, not below the Intent) | ok | ok |
| `requires` and touch set; no cycle; shared modules sequenced | ok | ok |
| Accountable human named | ok | ok |

Both cards stay in Draft: M1 needs an approved plan. No finding concerns mandate A.

The review run checked the major finding by reading the code: `XmlNormalizer.escapeText` leaves line breaks in a text as they are, and `LineDiff.append` prints only the lines between the common head and tail, without context lines. US4 scenario 2 and SC-003 define the wanted result, so this is a gap in the plan, not in the spec.

Round 3 is the last allowed round (no extra round granted). The run raises a Question card and takes no transition.

VERDICT: CHANGES_REQUESTED
