# Handoff — IMC-4 · Executing, Blocked · 2026-12-27 · execution run 1

## Status
Only blocked work is left. The card is in Executing with the flag. No PR yet.
Branch `claude/022-imc-4-mandate-c`, last code commit ac46c38c, from `main` c0b9450d.
Spec pin 4b4b97acc67576e5644ba31b5bc16951fbda72bd: US6 AS1, AS2, AS9, AS10, AS12, AS16, AS17; FR-018. Tasks T079–T081c in `specs/022-full-interface-coverage/tasks.md`; plan in `specs/022-full-interface-coverage/plan.md` ("Mandates").
Base: predecessor IMC-52 (spec 4b4b97acc67576e5644ba31b5bc16951fbda72bd, plan e38bdcb6), merged as c0b9450d. Checked 2026-12-27: later amendments (70fccd39, 2a9c3f2b) concern US5 only, no effect on this mandate.

## Done since last handoff
- T081 except the point of IMC-72: `AdministrationBackups` (workflow, module, metadata, repository) and the restore of an object that still exists. T081 is unchecked in `tasks.md` until IMC-72 is answered.
- Research D-15 corrected: which export has the history, and what a backup does not hold.

## Next step
Read the answers on the three cards below. The approval of LS-2 counts only in the chat. Then: apply IMC-72 (option A: correct `quickstart.md` smoke step 7 and `live-checks.md` LS-9 step 4, check off T081; option B or C: spec amendment), run or read the recordings of T079, then T080, T081a, T081b, T081c, PR.

## Open questions
- [IMC-70](https://danieldecker.atlassian.net/browse/IMC-70) Owner action: approval of the live set LS-2 (T079), due 2027-01-04. Blocks T079, T080, T081a to T081c and the PR.
- [IMC-71](https://danieldecker.atlassian.net/browse/IMC-71) Question: an upload folder may contain `~/.inubit-mcp`. Options: refuse its files (recommended), refuse the folder, keep it. Blocks `importMetadata` in T081a and T081b.
- [IMC-72](https://danieldecker.atlassian.net/browse/IMC-72) Question: shall `restore_backup` recreate a workflow or module that no longer exists? Options: no, import by hand (recommended); yes, inactive; yes, active again. Blocks the completion of T081.

## Decisions received
- CI is waived for the time being (decisions/0028). The checks run locally.

## Tried and discarded
- Restoring a deleted object through the existing import path: it needs the object on the target for the conflict check and for secret values, so it refuses.
- Reading an export with `versionHistory.xml` directly: `ArchiveReader` refuses the entry. `AdministrationBackups.withoutHistory` removes it before reading; the stored ZIP keeps it.

## Assumptions, risks, gotchas
- T081a has to record the state the change left in the manifest (`BackupStore.update`, `intendedState` by object name) and to construct `AdministrationBackups` in `Wiring`. Without the recorded state `restore_backup` refuses.
- A backup holds the current content and the list of versions, not the content of older versions. The preview of a version deletion (T081a) has to say it.
- Not verified on a server: whether a group export with `--includeHistory` has further entries (then the backup is refused and nothing is sent), and whether a module export takes the option (step 0 of LS-2).
- Open minor: `V81ArtifactAdapter.exportWorkflowGroupWithHistory` has no direct test; `V81ArtifactAdapterTest` is not in the touch set.
- PR #152 (IMC-67, Awaiting approval) also changes `ImportService.java`, `CHANGELOG.md` and `docs/tools.md`. After its merge update this branch from `main`.
- Full builds take 10 to 15 minutes; never two at the same time. A hook refuses plain `mvn` in Bash; use `ctx_execute`.

## Claims for verification
- Full offline build at ac46c38c on macOS: 12479 tests, 0 failures, 62 skipped, then 18 and 4. Python tests: 441, OK. Not run: Windows and Linux builds, live tests.
- Reviews: `specs/022-full-interface-coverage/reviews/T081-r1.md` (changes requested), `T081-r2.md` (approved), `C-fixes-r1.md` (approved).
- No tool, no endpoint, no dependency added. No contact to an INUBIT server.

## Budget
Not metered in the pilot.
