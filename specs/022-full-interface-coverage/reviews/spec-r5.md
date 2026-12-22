SPEC: specs/022-full-interface-coverage/spec.md  ROUND: 5

All three major findings of round 4 are resolved:
- **Source side of a transfer:** US5 AS5 to AS10.
- **Export extent and `--excludeModel`:** US5 AS1, AS11, AS12 and FR-017.
- **Imports, synchronisation and group deletion:** US7 AS11 to AS14 and FR-017.

The round 4 minor findings are resolved too, except for a remainder of the one on configuration changes (see the FR-019 finding). There are no `[NEEDS CLARIFICATION]` markers, the scope boundaries are clear, and I found no conflict with the constitution. One new major finding comes from the new edge case on unanswered changes.

FINDINGS:
- [major] Edge Cases (lines 726–729, "gets no answer in time") vs US5 AS1, AS4, AS5–AS10 and FR-024 – After an unanswered run-time data export or import, there is no defined way to find or release the blocked processes.
  - The edge case says the result "names the read that shows the state". For these two changes, the only read the spec offers is `process listBlocked`, and it needs the operation id.
  - The operation id appears only in the answer that was lost. Listing, resuming and deleting (AS5 to AS10) all start from that id.
  - The export may already have blocked processes on a production source. The spec then offers no recovery and does not say so. The planner has to guess, and an operator who repeats an import may load the processes twice.
  - Questions:
    1. Can the operation id be found another way, for example from the archive, the server log or `listBlocked` without an id? If this is not known, make it a check on a test system.
    2. If it cannot be found, what does the result tell the operator to do?
  - Proposed scenario for US5: "Given an export or import whose answer was lost, When the call ends, Then the result says that the outcome and the operation id are unknown, that matching processes may be blocked on this server, and that the call must not be repeated before this is clarified; it names the way to find the operation id that a check on a test system showed, or says that there is none and that the operator must clarify it in INUBIT itself."
  - Proposed change to the edge case: "it names the read that shows the state, or says that there is none (US5 AS13)". Also have the export and import previews mention this risk.
- [minor] US7 AS5 vs FR-018 and US7 AS14 – The effect of deleting a user on the workflows they own is not stated.
  - A group with owned objects is refused (AS14), while a user with owned workflows can be deleted.
  - The two cleanup choices change diagrams and repository entries, but no backup is mentioned. FR-018 covers only "deleted, renamed or replaced".
  - Question: do owned workflows stay without an owner, move or disappear?
  - Proposed: "The preview says what happens to the owned workflows, as a check on a test system showed, and that there is no backup; if they are deleted or changed, they are backed up first (FR-018)."
- [minor] FR-017 (directory synchronisation) vs US7 AS13 – "Compares the user list of the server" does not say which fields count. AS13 reports changes in group or role, so a comparison of logins alone would miss a changed role between preview and execution. Proposed: "compares login, group, additional groups and roles of every user; if these cannot be read for all users, the preview and the result say which part was not compared."
- [minor] FR-019 (last sentence) – "A configuration change that the server recognises as a change of the REST or StartCLI access it uses" cannot be tested without a list. Proposed: "The plan names the configuration settings that are refused (at least the port, protocol and authentication settings of the interfaces the profile uses, where the configuration holds them); a test covers each one."
- [minor] US7 AS8, FR-020 (`msgsend`) – Only the message text is specified. US2 AS6 shows that messages have a subject, and the existing `contracts/mcp-tools-delta.md` takes one. Question: does the caller give a subject? If so, add its maximum length and the control-character rule to FR-020, and show it in the preview.
- [minor] US6 and US7 – Three offered changes have no scenario of their own:
  - Deleting one library (`DELETE /libraries/{name}`). Proposed: "the preview names the file and its type and says that there is no backup; the result re-reads the library list and says whether a restart is needed."
  - Setting a user's main group or replacing all additional groups (`user --setGroup|--setAdditionalGroups`). AS10 covers only adding and removing. Proposed: extend AS10 to "is set, added or removed".
  - The start options `--backupFile` and `--backupRepository`, which appear only in the Assumptions. Proposed: one scenario saying that they are refused as not yet verified until their check, and are then offered with a preview or excluded with the reason found.

VERDICT: CHANGES_REQUESTED
