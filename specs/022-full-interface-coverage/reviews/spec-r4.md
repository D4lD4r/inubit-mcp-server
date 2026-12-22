SPEC: specs/022-full-interface-coverage/spec.md  ROUND: 4

The open scope (User Stories 5 to 7) was reviewed in full. The delivered stories were checked for contradictions only. No `[NEEDS CLARIFICATION]` markers are left, and out-of-scope boundaries are present. I found no direct conflict with the constitution; the FR-025 wording needs tightening (see below).

FINDINGS:
- [major] US5 intro, AS5–AS7 (lines 452–453, 483–491) vs FR-016a, FR-017 and US5 AS1 – The source side of a transfer has no path to completion.
  - AS1 and FR-016a say the export blocks the processes on the source "until they are resumed or deleted". The story intro and AS5–AS7 cover only processes blocked by an *import* ("the operation id of an earlier run-time data import on that server").
  - It is therefore open whether listing, resuming and deleting accept the operation id of an *export*. `docs/backlog.md` line 125 says `listBlocked` needs the id of an earlier export. The existing `contracts/mcp-tools-delta.md` ends the flow with "deleteBlocked (source)". The spec supports neither.
  - The spec also does not mention that resuming on both source and target could run the same business processes twice.
  - Proposed wording:
    - Intro: "lists the processes an export left blocked on the source or an import left blocked on the target, and resumes or deletes them."
    - AS5: "… the operation id of an earlier run-time data export or import on that server …"
    - New scenario: "Given an export whose archive was imported on the target, When the blocked processes on the source are to be deleted, Then the preview names their number and says that they are removed from the source only."
  - Question: what must the `resume` preview say about the other server, given that the tool cannot know whether the same data was already resumed there?
- [major] US5 AS1, FR-017, Background row D (`process export [--excludeModel] [--filterExpression]`) – The export without a filter is undefined, and its extent is not previewed.
  - The table shows the filter as optional, but AS1 covers only an export with a filter. Without one, the command could block every process on the source, which may be production.
  - FR-017 requires a count and a re-read for bulk changes, but its list omits the export. AS1 does not say whether the preview names how many processes will be blocked.
  - `--excludeModel` has no scenario and no explanation.
  - Questions:
    1. Is an export without conditions refused, or allowed with an explicit statement in the preview that all processes are affected?
    2. Does the preview name the number of matching processes, and what does it say if INUBIT cannot report it?
    3. What does `--excludeModel` mean to the operator, and does the preview show it?
  - Proposed wording: "An export without a condition is refused. The preview names the number of matching processes, or says that it is unknown and that every matching process will be blocked."
- [major] US7 AS6–AS7, FR-015, FR-017, FR-018 (`import --importUserGroup|--overwriteUserRoles|--importLDAPDetails|--syncLDAPUsers`, `delete --deleteUserGroup`) – The widest user changes have no usable success scenario.
  - AS6 covers only the refusal of an import file. AS7 says a synchronisation is "previewed and executed as other changes", without saying what the preview contains.
  - One such call can change many users, groups or roles. FR-018 gives users no backup and relies on the preview showing "the current state". FR-017 does not list these calls as bulk changes.
  - Deleting a user group has no scenario, although it is in the story and the table.
  - Questions:
    1. For each file import, does the preview list the users, groups or roles in the file and mark which ones exist and will be overwritten? Does FR-017's re-read apply?
    2. What does the preview of a directory synchronisation say when the affected users cannot be known beforehand?
    3. For a group that still has members, subgroups or owned objects, is deletion refused, or does the preview name them?
  - Proposed: add one success scenario for file imports, one for the synchronisation and one for group deletion, and add imports and synchronisation to the FR-017 list.
- [minor] SC-002 (line 873) and US1 intro vs US1 AS1 and Clarifications (2026-12-22) – SC-002 still promises "configured threads", and the US1 intro still asks for the configured threads and privileged workflows. AS1 reports them as unavailable because only the INUBIT root user can read them, so SC-002 cannot be met as written. Proposed: replace "configured threads" with "licensed threads" in SC-002, and add "as far as INUBIT gives them to the login user" to the intro.
- [minor] FR-025 (line 841) vs Background "Delivery state" (line 235) – FR-025 says every capability "MUST be offered" where documented and is only "declared supported" after a recording. Background says it is *offered* only after its check. The constitution (Principle V) forbids unverified write capabilities. Proposed: "A state-changing capability is offered for a version only after its command output or response has been recorded on a non-production system of that version; until then a call is refused as not yet verified and nothing is sent."
- [minor] FR-016 (run-time data list) vs FR-016a – FR-016 lists "run-time data import, resume, delete" and omits the export, which FR-016a puts under the same opt-in. Proposed: "run-time data export, import, resume, delete".
- [minor] US5 AS3 and AS4 – AS3 does not name the run-time data opt-in that FR-016a requires for validation. AS4 does not say what the import preview contains. Proposed for AS4: "the preview names the file, the target server and that the imported processes stay blocked until they are resumed". Also state what happens when the file is not in the backup folder.
- [minor] US6 AS2 and AS17, Background row E (`DELETE /diagrams/…`, `DELETE /modules/…`) – It is not stated whether a delete removes all versions or can be limited to one. It is also open whether deleting an active workflow, or one with running processes, is allowed. Proposed: "The call names either one version or all versions, with no default; the preview says which are deleted." Add whether an active workflow is refused or only flagged.
- [minor] FR-017 vs US7 AS8 (`msgdel -a`) – FR-017 treats `msgdel -a` as an offered bulk change, while AS8 deletes a message only by id. AS8 also names only "the logged-in users" as recipients. Questions: is `msgdel -a` offered or excluded? Can a message be sent to one named user, or only to all logged-in users?
- [minor] FR-019 vs US6 AS6 (`PUT|POST /configurations`) – FR-019 forbids every change that removes the server's own access, but its list names only user, group and role changes. A configuration value could also affect the REST or StartCLI connection. Question: are such settings refused, or does the preview warn that access may be lost?
- [minor] US6 AS11 and AS13, FR-020 – The allowed ranges for the privileged share and the three tolerance values are not given; AS11 only shows that 120 % is refused. Proposed: name the documented limits (the plan uses 0 to 99 for the share), and say where the tolerance limits come from.
- [minor] Assumptions (line 912) – "Feature 021 is merged before the implementation of this feature starts" is out of date, because User Stories 1 to 4 are already delivered. Reword it as a fact or remove it.

VERDICT: CHANGES_REQUESTED
