FEATURE: `specs/029-import-new-connector-verify`  ROUND: 1

COVERAGE:
- FR-001 → T003, T004, T006, T008
- FR-002 → T005, T006, T008
- FR-003 → T005, T006
- FR-004 → T003, T005, T007, T008
- FR-005 → T003, T004, T008 (`deploy_release` and `check_artifacts` only by construction, see minor finding)
- FR-006 → T002, T004, T006, T007 (US1–US3); T013–T017 (US4)
- FR-007 → T011, T013, T014, T015, T017 (incomplete, see major finding)
- FR-008 → T012, T013, T015
- FR-009 → T013, T014
- FR-010 → T009 (without the report sentence), T018
- FR-011 → T002 and the general rule in tasks.md
- FR-012 → T004, T006, T007, T008
- FR-013 → T012, T013, T014, T016, T017
- US1 sc. 1–5 → T004 (file level T003)
- US2 sc. 1–6 → T006 (file level T005)
- US3 sc. 1–5 → T007; Edge Cases → T008
- US4 sc. 1, 3–9 → T013; sc. 2 → T013, T015; sc. 10 → T014; whole calls → T015–T017
- SC-001 → T006; SC-002 → T007, T008; SC-003 → T017; SC-004 → T010, T017, T019; SC-005 → after the release, stated openly in plan.md
- Tasks without a requirement: none. T001, T010 and T019 are justified baseline and gate tasks.

CROSS-CHECK:
- contracts/verify-report.md §1 "O1, O2, O3" ↔ data-model.md "Accepted change": ok
- contracts §1 `FAILED`, `VERIFY_MISMATCH`, `IMPORT_FAILED`, `NOT_NEEDED`, `SUCCEEDED`, `createdNotRemoved` ↔ spec FR-012 and `ImportService.java`: ok
- contracts §1 timeout writes no verify report ↔ `ImportService.java:1443`: ok
- contracts §2 masked sent and server rendering ↔ `ReportMask.Shown.sent` / `server`: ok
- contracts §2 "content left out" block ↔ `ReportMask.Shown.leftOut`: ok
- contracts §3 "value differs" and "`@file:` reference came back as placeholder" ↔ `Shown.notes` and the state table: ok
- contracts §3 "shown renderings are equal" ↔ `VerifyReport` / `ReportMask.text`: undefined for repository files (minor)
- contracts §2 "placeholder at a secret position" ↔ data-model.md "Secret position": mismatch with spec (major)
- contracts §2 copies of eight or more characters ↔ `SecretCopies.values`: ok
- data-model.md `ImportArchivePort.importedNewAs` ↔ research D-2, T003: ok
- data-model.md `ImportArchivePort.reportMask` default ↔ `ReportMask.text` returning `byte[]`: undefined (minor)
- data-model.md `Plan.newModules` (`NEW`, `EXISTING`) ↔ `ChangedArtifact.Kind`, `ChangeSet.identical()`: ok
- contracts §4 documentation ↔ FR-010, T009, T018: ok

FINDINGS:
- [major] research.md D-7, data-model.md "Secret position", T011, T013, T014 – A position that already shows a placeholder is not always recognised as secret, so key material can still reach the report.
  - **Cause:** D-7 collects secret positions only with the `SecretPaths` walk. That walk finds key material by its value, and `SecretPaths.isKeyMaterial` (`SecretPaths.java:203`) returns `false` for a placeholder. The spec defines a secret position as one whose value an export replaces by a placeholder.
  - **Failing case 1:** a sent `XmlDocument` property holds `@file:x.xsl`, and the document contains a PEM private key. INUBIT's value is redacted, so the re-export shows `${secret:N}`. Neither walk flags the property: one side holds only the reference, the other only the placeholder. The document is therefore printed with the key. This breaks FR-007 and US4 sc. 10.
  - **Failing case 2:** the file sends `${secret:N}` for an ordinary-looking property, and the re-export shows a plain value there. That value is printed and gets no "value differs" note. This breaks US4 sc. 3.
  - **Expected change:** state in D-7 and data-model.md that a position is also secret if either side holds a `${secret:…}` placeholder there. Consider also running the key-material rule on the content behind an `@file:` reference, so the document is left out even if the re-export lacks the property. Add both cases to T013 and T014.
- [minor] data-model.md `ReportMask`, research D-6, T013 – The default mask "leaves the content of every file out", but `text(byte[])` returns only bytes and has no way to say "left out". A default that returns its input would print raw repository content, against the fail-closed claim in the Constitution Check. Define what `text` returns in the default mask and test it.
- [minor] contracts §2/§3, research D-10, T015, T016 – Some report texts are not defined.
  - Repository blocks use other headings (`--- sent:`, `+++ on <node>:`), and it is open whether their byte counts are raw or masked.
  - If two masked renderings are equal, `LineDiff` prints "the files differ in bytes the lines do not show (e.g. encoding, …)". That is misleading, and it would appear next to the contract's own note.
  - Add the repository layout to the contract and say which note replaces the `LineDiff` one, for both kinds of file.
- [minor] T013 – The task is large for one implement/review round: a new port type and port method, the adapter mask, its wiring and about 20 cases. Split it, for example into port, positions and unreadable content first, then notes and copies.
- [minor] research D-1, T003 – A file missing on one side is not covered. `verify()` calls the comparison with `null` when a sent or re-exported file is missing. State that `NewModuleRewrite` leaves `null` unchanged, and add the case, so a missing `module.xml` or `index.xml` stays `VERIFY_MISMATCH` and not an unexpected failure.
- [minor] T008 – FR-005 also names `deploy_release` and `check_artifacts`, but no task proves them. Add a check that `V81ReleaseArchives.importedAs` still reports O1 and O2 as differences, or state in the task why the construction is enough.
- [minor] plan.md Constitution Check III – "Every task starts with its failing test" is not accurate. T006, T007 and T008 mostly add tests for behaviour that T003–T005 already built, so they are green from the start. Say so and name the mutation check of T007 as their proof; extend that check to the `newModules` gate in `ImportService`.
- [minor] IMC-66, IMC-67, plan.md "Touch sets" (review run) – tasks.md sends the decisions of every task review to `reviews/`, and earlier features store them there as `T<nnn>-r<n>.md`. The touch sets list only `S/reviews/implementation.md`, so the touch-set check would report these files as undeclared. Use `S/reviews/**` in the plan and on both cards.

MANDATE CARDS (mandate-ready checklist, P2-15; checked by the review run on 2026-12-24):

| Check | IMC-66 (A) | IMC-67 (B) |
|---|---|---|
| Merged spec IDs at a fixed commit (bf831710) | ok | ok |
| Success criteria executable | ok | ok, but the tests must gain the two cases of the major finding |
| Bounded; non-goals name spec IDs and exclude nothing in scope | ok | ok |
| No unresolved Question on the spec IDs | ok | ok |
| Known unknowns listed | ok | ok |
| Autonomy level and risk class (high, not below the Intent) | ok | ok |
| `requires` and touch set; no cycle; shared modules sequenced | ok, see the last minor finding | ok, see the last minor finding |
| Accountable human named | ok | ok |

Both cards stay in Draft: M1 needs an approved plan.

The review run checked the major finding against the code: `SecretPaths.isKeyMaterial` returns `false` for a placeholder, and research D-7 and data-model.md "Secret position" rely on that walk alone. The definition in the spec covers both cases, so this is a gap in the plan, not in the spec.

VERDICT: CHANGES_REQUESTED
