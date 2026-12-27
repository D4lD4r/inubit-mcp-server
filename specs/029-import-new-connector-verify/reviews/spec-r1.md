SPEC: /Users/dadecker/Development/Privat/inubit-mcp-server/.claude/worktrees/029-import-new-connector-verify/specs/029-import-new-connector-verify/spec.md  ROUND: 1

FINDINGS:
- [major] Edge Cases "A new module left on the server by an earlier failed import" / FR-002 / SC-005
  - **Problem:** The spec says the operator exports the scope first, "as the documentation of the conflict check says today". `docs/tools.md` (section `import_artifacts`, Conflicts and "New, but on the node already") says the opposite. A rolled-back import needs no new export, and a leftover module with other content is updated as a new version.
  - **Consequence:** Nothing is ever deleted, so any failed first attempt leaves the new modules on the server. As the spec stands, the corrected retry with plain passwords fails again with `VERIFY_MISMATCH`, because O1 and O2 no longer apply. The module set behind SC-005 has already had one failed import, so it may be in this state.
  - **Question:** What must happen on a retry with the same hand-authored files?
    - (a) The accepted changes also apply to a module that is new in the workspace (no exported base) but already on the server. In that case, change the "New module" definition, US1 scenario 4 and the Non-Goal on existing modules, and name the observation that backs it.
    - (b) It stays a mismatch. In that case, correct the reference to the documentation and describe the exact recovery steps, including what an export does to the locally authored files. Add a Given/When/Then scenario, put the recovery into FR-010, and state in SC-005 what precondition the server must meet.

- [major] SC-001 and SC-005 vs. Non-Goals (`<Variables>`, `ServerName`/`soap:address`)
  - **Problem:** SC-001 promises success "without changing the files for INUBIT's sake", and SC-005 promises it "without a work-around in its files". The Non-Goals keep two INUBIT-made differences as mismatches. For the `<Variables>` case they recommend a work-around in the file, and they say the observed report contains that case.
  - **Consequence:** Both criteria cannot hold for the observed module set together with these Non-Goals.
  - **Question:** Does the module set of SC-005 still contain the `<Variables>` line break or a Web Services Connector address that INUBIT rewrites? Either accept the `<Variables>` case as a further backed entry of the closed list, or limit both criteria. Proposed wording: "…without a change to the files for the differences O1 to O3; the differences listed under Non-Goals are excluded".

- [major] FR-007 vs. FR-008, US4 scenarios 1 to 3
  - **Problem:** FR-007 forbids any sent secret value anywhere in the report. FR-008 requires the property names and differing lines. A short or common value, such as a demo password equal to `Password`, `true`, `1` or part of a property name, cannot satisfy both.
  - **Also open:** It is not stated whether a value counts as contained when it appears in another form, for example XML-escaped, with other line breaks inside a base64 keystore, or as one line of a multi-line value. The report is a line diff, so this case is realistic.
  - **Question:** Is the rule about positions (the content of a secret position, and of the same property on the server side whatever its `type`) or about every occurrence of the text? Which requirement wins on a collision? Proposed direction: mask by position on both sides; also mask other occurrences of the value, including its escaped and re-wrapped forms; if names can then no longer be shown, apply the FR-009 fallback. Add a scenario for a short value and one for a multi-line keystore.

- [major] FR-007 / SC-003 – server-side secrets that were not sent
  - **Problem:** US4 is titled "A verify report shows no secrets", and the Intent requires a report with no password and no keystore value. FR-007 and SC-003 cover only values that the sent file holds. When an existing module is sent with `${secret:N}` and the property comes back in plain text (the case of US4 scenario 3, "another `type`"), the server's real secret would be printed and FR-007 would still be met.
  - **Question:** Must the report also mask the server-side value of every property that is a secret position in the sent file, including one sent as a placeholder, and every secret position of the re-export itself? If yes, extend FR-007 and SC-003 and add a scenario. If no, state the remaining leak and why it is acceptable.

- [minor] US1 scenarios 2 to 4, US3, SC-002 – "the rollback runs"
  - **Problem:** The Edge Cases say a rollback restores only modules that existed before. For an import of only new artifacts, the tool reports the rollback as `NOT_NEEDED` today and lists the new modules as not removed. The expected test result is therefore unclear.
  - **Proposed wording:** "the call ends as `FAILED`; artifacts that existed before are restored; new ones stay and are listed in `createdNotRemoved`", with the expected `rollback` value for an import of only new artifacts.

- [minor] US1 to US3, SC-002 vs. Edge Case "Import without a readable StartCLI protocol"
  - **Problem:** With a missing protocol or a timeout, a difference is reported today as `IMPORT_FAILED`, not `VERIFY_MISMATCH`. SC-002 demands `VERIFY_MISMATCH` in 100% of cases.
  - **Proposed wording:** Add "for an import with a readable protocol; otherwise the failure code of feature 028 stays".

- [minor] FR-005 vs. Edge Case "Rollback"
  - **Problem:** FR-005 applies the accepted changes to the verification "of an import and of its rollback". The Edge Case says they never apply to a rollback.
  - **Proposed wording:** In FR-005, "apply only to the verification of an import; a rollback restores only modules that existed before, so they have no effect there".

- [minor] FR-003 vs. FR-004
  - **Problem:** FR-003 allows a change if the test shows that the keystore case does not hold. FR-004 allows only the changes of FR-001 and FR-002.
  - **Proposed wording:** In FR-004, "FR-001, FR-002 and, only if its test fails today, FR-003".

- [minor] FR-006 – no test duty for User Story 4
  - **Problem:** FR-006 requires tests for the accepted changes and for the mismatches of User Stories 1 and 3, but not for the masking of reports. The constitution (Principle III) requires dedicated tests for every secret-scrubbing rule.
  - **Proposed wording:** Add "and each scenario of User Story 4 MUST have a test of its own".

- [minor] FR-001 / US1 – empty element
  - **Question:** Does a sent empty `<WorkflowName/>` count as "has none" (accepted) or as a sent value that changed (mismatch)?

- [minor] FR-009 – server side
  - **Problem:** The fallback covers only a sent file whose secret positions cannot be determined.
  - **Question:** Does the same rule apply when the re-exported file cannot be evaluated? Proposed wording: "of a sent or re-exported workflow or module file".

VERDICT: CHANGES_REQUESTED
