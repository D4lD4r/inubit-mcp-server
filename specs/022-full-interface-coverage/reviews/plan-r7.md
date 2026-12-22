FEATURE: specs/022-full-interface-coverage  ROUND: 7

Round 1 of 3 for this revision (US5 to US7, IMC-1). `plan-r1.md` to `plan-r6.md` belong to the plan of November 2026.

Reviewed: commit 7433ea71 on branch `022-full-interface-coverage-us5-us7-plan`, spec at `4b4b97acc67576e5644ba31b5bc16951fbda72bd`. The delivered tasks T001 to T066 were not reviewed again, only the open ones. Part 1 is the result of the independent plan reviewer, who had no access to the mandate cards. Part 2 is the check of the ten Draft mandate cards against the mandate-ready checklist (APEX P2-15).

# Part 1: plan and tasks

COVERAGE:
- FR-001, FR-003 → T006, T007 (done); recipes, T104
- FR-002 → T046b, T046c, T046d, T104
- FR-004 → T074, T078a, T081c, T086, T091, T098b, T100c, T102a, T104
- FR-005, FR-006, FR-007 → tool recipe; T073, T081b, T086, T091, T098a, T100c, T102a, T107
- FR-008 → T072, T102
- FR-009, FR-011, FR-012, FR-013 → delivered with US1 to US3; T102 for the message views
- FR-010 → T090, T100, T102, leak checks
- FR-014, FR-015 → tool recipe (`ChangeToolsProductionRefusalTest`, `WriteRaceToolsTest`), T072a and all services
- FR-016 → T067; FR-016a → T072, T072a
- FR-017 → T072a, T084, T100a, T100b, T102
- FR-018 → T081, T081a, T085, T097
- FR-019 → T090, T094; FR-019a → T062 to T064 (done), T104; FR-019b → T100, T100b
- FR-020 → T070, T080, T089, T090, T102; gaps in findings 3 and 4
- FR-021 → T075, T076; FR-022 → T077, T085, T090, T093a, T098
- FR-023, FR-024 → T068, T072a and all services
- FR-025, FR-026 → T069, T079, T082, T087, T092, T099, T101, T103
- FR-027 → delivery recipe, T104, T106
- US2 AS6 → T102
- US3 AS6 (metadata), AS8 → T046b, T046c or T104
- US4 → delivered on 8.1; 9.0 → T054a, T066a, T103
- US5 AS1, AS2, AS4, AS6 to AS9, AS11 to AS13 → T072a; AS3, AS5 → T072; AS10 → T072, T072a
- US6 AS1, AS2, AS9, AS10, AS12, AS16, AS17 → T081a; AS3, AS4, AS20 → T084; AS8, AS14, AS15 → T085; AS5, AS7, AS11, AS13, AS18, AS19, AS21 → T089; AS6 → T090
- US7 AS1 → T096, T098; AS2, AS3 → T098; AS4 → T094, T096, T098; AS5, AS14 → T097; AS6, AS11 → T100, T100a; AS7, AS12, AS13 → T100b; AS8 → T102; AS9, AS10 → T096 (AS9, AS10 and AS14 depend on finding 1)
- SC-001 → T104; SC-003, SC-004 → tool recipe; SC-005 → leak tests; SC-007, SC-009 → T107

No requirement is without a task, and no task is without a requirement.

CROSS-CHECK:
- export filter, export and import results, `UNKNOWN`, `rename.newName`, `changeConfiguration.changes[]`, `secretEntry`, `restartNeeded`, `backup`, `administration.*`, `uploads.*`, coverage states and `waits`, error codes: contracts and data model agree
- `validate`, `listBlocked` result ↔ `ArchiveValidation`, `BlockedProcess`: mismatch (finding 3)
- `sendMessage.subject`, `text` ↔ `MessageRequest`: mismatch (finding 4)
- inputs of users, plug-ins, keys and EDI rules, `importLdapDetails.file` ↔ data-model.md: mismatch (finding 3)
- research.md "Live checks" ↔ live-checks.md: L-10 and L-11 mismatch (finding 2)

FINDINGS:
- [major] 1. T092, T094, T096, T097, T100a / live-checks.md LS-5 – How groups and roles are read is an unnamed assumption that decides the scope.
  - The only recorded group reads are the rows of `user <login>`; roles come only from `finger <login>`. No command in the coverage list lists groups or roles, so an empty group or an unassigned role is not visible.
  - T097 reads members and subgroups before a delete and refuses when one cannot be read, so `deleteGroup` could be refused every time. T096 (AS9) and T100a (names new or existing) need the same lists.
  - On 8.1 it is open whether `user <login>` shows additional groups at all (research, recording T028), and a missing row is read as "none". `OwnAccess` and the preview of AS10 could then report "none" wrongly.
  - LS-5 steps 1 and 4 ask this, but there is no `L-n` entry, no fallback and no known unknown.
  - Expected: named live checks for the group list, the role list and the additional groups on 8.1, each with a fallback per action (for example `deleteGroup` not offered, a create result that says "could not be read back", `OwnAccess` refuses when additional groups cannot be determined); referenced in T092, T094, T096, T097, T100a, T100b and in the known unknowns of the plan and of IMC-5 and IMC-55.
- [major] 2. research.md "Live checks" L-10, L-11 / T104 – The fallbacks contradict the revised decisions.
  - L-10 says "absolute path from the export answer only"; D-4 and live-checks.md say that import and validation are not offered and a Question card is raised.
  - L-11 says "full-document PUT only"; D-23 rejects exactly that, because it damages settings INUBIT prints as object texts. live-checks.md says not offered plus a Question card.
  - T104 takes the fallbacks from research "Live checks", so the harmful version is the one referenced.
  - Expected: correct both rows or let the table point to live-checks.md for the checks of US5 to US7; remove any leftover of the full-document form in D-23; point T104 to live-checks.md.
- [major] 3. contracts/mcp-tools-delta.md ↔ data-model.md "Inputs of US6 and US7", "Validation rules" – Contract fields without a rule.
  - No rule for `email`, `processRole`, `basedOn`, `pluginName`, `pluginGroup`, `serverClass`, `clientClass`, `alias`, `propertyName`, `ruleFileName`. Most reach a StartCLI line, and FR-020 requires validation before any call. `email` needs a rule of its own, because `CliCommand.VALUE` does not admit `@`.
  - `UploadType` has no list of values; the LDAP details file has no type and no size limit.
  - The contract names no result for `validate` and `listBlocked`.
  - Expected: one rule per field, named in T083, T085, T093a and T096; the `UploadType` values with their `maxBytes` key; both read results in the contract.
- [major] 4. T102 / data-model.md `MessageRequest` ↔ contract and FR-020 – The apostrophe is handled inconsistently and its quoting is not decided.
  - The data model refuses `'` in `subject` and allows it in `text`; FR-020 forbids only control characters in both.
  - T102 sends `msgsend -s '<subject>' '<text>'`. An apostrophe ends the quoted argument, so free text could be read as further command input. `CliCommand` has no escaping rule to reuse, and LS-7 does not test one.
  - Expected: one rule for both fields, identical in data model and contract, preferably an escaping form recorded in LS-7. Refusing `'` would narrow FR-020: then name it as a StartCLI limit and state the fallback; if the spec has to change for it, that goes back to the spec phase. Add tests for `'` and a leading `-` to T102.
- [minor] 5. T102 – One task holds sending, single and bulk delete, two `read_users` views and a parser. Split the message reads from the changes, which need those reads for their preview.
- [minor] 6. plan.md Constitution Check, Principle VII – The outcomes end with `EXECUTED`/`FAILED`; add `UNKNOWN` (D-29).
- [minor] 7. research.md D-6 – The `-nwho` row appears twice in "Covered rows".

# Part 2: Draft mandate cards against the mandate-ready checklist

| Mandate | Result |
|---|---|
| A IMC-3 | card complete; waits for findings 2 (L-10) and 3 |
| B IMC-52 | card complete; waits for finding 3 (`UploadType`) |
| C IMC-4 | card complete |
| D IMC-53 | card complete; waits for finding 3 |
| E IMC-54 | card complete; waits for finding 2 (L-11) |
| F IMC-5 | known unknowns incomplete, finding 1 |
| G IMC-55 | known unknowns incomplete, findings 1 and 3 |
| H IMC-56 | known unknowns incomplete, finding 4 |
| I IMC-57 | risk class too low, finding 8 |
| J IMC-58 | live steps, known unknowns and touch set incomplete, finding 9 |

Met by all ten cards: spec IDs at the merged commit; executable success criteria; explicit non-goals that exclude no scenario of the own scope; no open Question card in the project; autonomy level; `requires` as a chain without a cycle; accountable human. The file names in the open tasks were compared with the touch sets by script and the hits checked by hand; only J has files outside its touch set.

FINDINGS:
- [major] 8. IMC-57 (mandate I), plan.md "Risk" – The class is `high`, but by the plan's own rule it is `critical`.
  - Mandate I runs LS-5 and LS-6 on 9.0 and offers the user, group, password and import actions of F and G there. F and G are `critical` because of personal data in user records, and the highest factor wins (P2-22). The class decides who approves the release.
  - Expected: `critical` for I in plan and card, or a cut that moves the 9.0 part of US7 into a mandate of its own.
- [major] 9. IMC-58 (mandate J), T046b to T046d, T105, T107 – Live steps, known unknowns and touch set are incomplete.
  - The card says "no live set" and "known unknowns: none new", but T046b (L-19) and T046c (L-20) are [LIVE] [OWNER], and T104 closes L-4, L-19 and L-20. None of them has a command set in live-checks.md (L-20 appears only as a side question of LS-2).
  - T105 and the smoke steps of T107 change test servers (trace level, delete and restore of a workflow, a password). FR-026 and P2-04 need an approval per command set; no Owner action is planned for them.
  - T046d cannot run any more: T039a found `fetchXSLT1.0` absent on 9.0.10, and its rows are already `excluded`.
  - Outside the touch set: `security/ModelDetailsSecretLeakTest.java` (T046b, T046c), `adapter/cli/CliExportRunner.java` (T046d, if it stays) and the configuration files T046c may need.
  - Expected: a command set for the open checks and the smoke changes, listed as first step or named as fallback only; T046d closed as not applicable; the touch set completed.
- [minor] 10. All cards – They say that the plan review merges the plan, but no PR exists for the branch. Open a plan PR with I15, so that the mandates start from a plan on `main`.

VERDICT: CHANGES_REQUESTED (0 blocker, 6 major, 4 minor)
