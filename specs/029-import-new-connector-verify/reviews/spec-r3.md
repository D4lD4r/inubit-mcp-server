SPEC: /Users/dadecker/Development/Privat/inubit-mcp-server/.claude/worktrees/029-import-new-connector-verify/specs/029-import-new-connector-verify/spec.md  ROUND: 3

The one major and the four minor findings of round 2 are resolved. The spec was checked against the constitution, `docs/tools.md` and the current import and verification code. The findings below are new and do not block planning.

FINDINGS:
- [minor] FR-007 vs. Edge Case "A secret position that refers to a document in a file of its own" – the report rule contradicts itself for an `@file:` reference
  - **Problem:** By definition, the content of the referenced document counts as a value at the secret position. FR-007 says a sent value whose re-export shows the placeholder MUST NOT be reported as different. The Edge Case says that for `@file:` this same placeholder is a mismatch. Read literally, the report would have to hide the cause of the failure.
  - **Proposed wording:** In FR-007: "A sent plain value whose re-export shows the placeholder MUST NOT be reported as different, because the two cannot be compared. An `@file:` reference whose re-export shows the placeholder is a mismatch; the report names the property and the document's file, without the content."

- [minor] US4 scenario 1 and the US4 introduction vs. US4 scenario 5 / FR-013 – short secret values
  - **Problem:** Scenario 1 says the report "contains none of these values", without a limit. Scenario 5 and FR-013 leave a value of fewer than eight characters readable outside its secret positions. A test of scenario 1 with a short password would contradict scenario 5.
  - **Proposed wording:** In scenario 1: "it shows a placeholder at each secret position it prints and contains none of these values there; for other occurrences FR-013 applies". Limit "it holds no password and no keystore" in the introduction in the same way.

- [minor] SC-003 vs. FR-007 / US4 scenario 10 – missing exception
  - **Problem:** SC-003 requires the differing property to be nameable from every report, "except where FR-009 leaves the content out". For an `@file:` document, FR-007 also leaves the content out. Scenario 10 only requires the name of the document's file.
  - **Proposed wording:** "except where FR-009 or the `@file:` rule of FR-007 leaves the content out".

- [minor] FR-013 – how the eight characters are counted
  - **Problem:** The value must be found with XML escapes and with other white space inside, but the spec does not say which form is counted. A value such as `a&amp;b c` is above or below the limit depending on the form.
  - **Proposed wording:** "eight or more characters, counted on the unescaped value without white space". If another form is meant, name it.

VERDICT: APPROVED
