SPEC: specs/022-full-interface-coverage/spec.md  ROUND: 6

The major finding of round 5 is resolved. US5 AS13, the previews in AS1 and AS4, the edge case "gets no answer in time", FR-023 and FR-024 now agree on what happens when the operation id is lost.

The round 5 minor findings are resolved too:
- **Workflows of a deleted user:** US7 AS5 and FR-018.
- **Fields compared around a synchronisation:** FR-017.
- **Refused configuration settings:** FR-019.
- **Message subject:** US7 AS8 and FR-020.
- **Missing scenarios:** US6 AS20 and AS21, US7 AS10.

There are no `[NEEDS CLARIFICATION]` markers, the scope boundaries are clear, and I found no conflict with the constitution. The remaining findings are all minor.

FINDINGS:
- [minor] US7 AS10 vs FR-019 and Out of Scope – It is not stated outright whether the login user may be given an additional group.
  - AS10 refuses only setting its main group and taking groups away, so adding one appears to be allowed. FR-019 refuses "regrouping" the login user, and Out of Scope excludes "granting roles or rights to the login user so that a capability works".
  - If adding is allowed, the server could widen its own rights.
  - Proposed for AS10: "for the login user, every change of its main or additional groups is refused (FR-019)". If adding is intended, say so in FR-019 and have the preview warn about it.
- [minor] US6 AS3 – The upload scenario describes only the result. It does not say what happens when a library with the same name already exists. FR-018 gives libraries no backup, so an overwritten driver would be lost. Proposed: "the preview names the file, its type, size and checksum, and says whether a file with that name already exists, that it would be replaced and that there is no backup; if the library list cannot show this, the preview says so."
- [minor] US6 AS20 vs US6 AS4 and US3 AS3 – AS20 names the file and its type and refuses a file that is not in the list. AS4 and US3 AS3 say the row format of that list is not verified until it has been recorded with libraries present. Question: is deleting one library refused until then? Proposed: "Until the format of the library list is recorded with libraries present, the deletion of one library is refused as not yet verified (FR-025)."
- [minor] US6 AS10 (`POST /isconnector`) – Starting a workflow has business effects, but the scenario does not say what the preview contains. Proposed: "the preview names the workflow, its owner, the connector, and the input file with its size and checksum, and says that the workflow runs at once and cannot be undone."
- [minor] US7 AS8 vs Edge Cases ("confirmed after the state shown in the preview has changed") – The preview names the recipients, who are the logged-in users. On a busy server this set can change before the confirmation, and the edge case would then refuse the message each time. Question: does a changed set of logins invalidate the confirmation? Proposed: "The confirmation is bound to the subject and text, not to the recipients; the preview says that the message goes to everyone logged in when it is sent."

VERDICT: APPROVED
