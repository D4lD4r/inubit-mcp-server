SPEC: /Users/dadecker/Development/Privat/inubit-mcp-server/.claude/worktrees/029-import-new-connector-verify/specs/029-import-new-connector-verify/spec.md  ROUND: 2

The four major and seven minor findings of round 1 are resolved. The findings below are new. They were checked against `docs/tools.md` and the current import code.

FINDINGS:
- [major] FR-001 / US1 scenarios 1 and 2 / US2 scenario 5 / SC-005 – "a workflow in the same import" is undefined when the workflow is not sent
  - **Problem:** On a retry with the same files, the workflow left by the failed import can be identical on the server. `docs/tools.md` ("New, but on the node already") says such an artifact is not sent and is only listed in `identical`. The new connector modules are still sent, because their files still lack `<WorkflowName>` or hold plain values.
  - **Consequence:** There are two readings.
    - If "in the import" means "sent", FR-001 does not apply. The retry then ends with `VERIFY_MISMATCH`, which contradicts US2 scenario 5, FR-010 and SC-005.
    - If it means "in the scope", the change is accepted, but the spec does not say so. The Context does not back this case either: it says the observed retry imported the workflow that uses the module.
  - **Question:** Does a workflow count as "in the same import" when it belongs to the change set but is identical on the server and therefore not sent?
  - **Proposed wording:** Add to the terms: "**Workflow of the import**: a new or changed workflow of the requested scope, whether it is sent or listed in `identical`." Use this term in FR-001, in US1 scenarios 1 and 2, and in the Edge Cases. Add a scenario: "Given a retry in which the workflow is identical on the server and only its new connector modules are sent, When the re-export shows the name of that workflow, Then the import verifies." Add this case to the tests of FR-006, and state in the Assumptions that it was not observed.

- [minor] FR-007 / US4 scenario 8 vs. FR-010 – when a masked value "differs"
  - **Problem:** A sent plain password and its re-exported placeholder always differ as text, but FR-010 says the verification cannot compare them. It is open whether the report must say "its value differs" for every accepted new password and keystore. That would point the reader to the wrong cause.
  - **Proposed wording:** In FR-007: "A sent value whose re-export shows the placeholder does not count as different. The report says that the value differs only if the re-export shows something other than the placeholder at that position, for example a plain or an empty value."

- [minor] FR-007 / FR-009 / term "Secret position" – content kept in a separate file
  - **Problem:** A property in a workspace file can refer to an extracted document with `@file:` instead of holding the value. The definition covers only places "in a workflow or module file". If a property at a secret position holds such a reference, the value is in the referenced file, and neither FR-007 nor FR-013 clearly covers that file.
  - **Question:** Can a secret position hold an `@file:` reference in a sent file? If yes, add: "The content of a document that a secret position refers to counts as a value at that position." If no, state that such a reference is refused before the import.

- [minor] Key Entities "Verify report" / Assumptions – `deploy_release`
  - **Problem:** The entity is defined as any file under `.reports/` that shows the differences of a failed verification. `deploy_release` also writes a report when its verification fails. The Assumptions name only `set_active` and `restore_backup` as covered by the report rule, and FR-005 mentions `deploy_release` only for the accepted changes.
  - **Question:** Do FR-007 to FR-009 and FR-013 apply to the verify report of `deploy_release`? If not, limit the entity to "`.reports/verify-<auditId>.diff`, written by `import_artifacts`, `set_active` and `restore_backup`", and add the report of `deploy_release` to the Non-Goals with the reason.

- [minor] Assumptions, `set_active` / `restore_backup` – incomplete reference
  - **Problem:** The assumption says the report rule is "FR-007 to FR-009". FR-013 also belongs to it.
  - **Proposed wording:** "The report rule (FR-007 to FR-009 and FR-013) therefore covers them as well".

VERDICT: CHANGES_REQUESTED
