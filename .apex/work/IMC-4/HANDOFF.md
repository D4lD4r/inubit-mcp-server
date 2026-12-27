# Handoff — IMC-4 · Executing · 2026-12-27 · execution run 1

## Status
Claimed. Branch `claude/022-imc-4-mandate-c`, from `main` c0b9450d. No code changed yet.
Spec pin 4b4b97acc67576e5644ba31b5bc16951fbda72bd: US6 AS1, AS2, AS9, AS10, AS12, AS16, AS17; FR-018. Tasks T079–T081c in `specs/022-full-interface-coverage/tasks.md`; plan in `specs/022-full-interface-coverage/plan.md` ("Mandates").
Base: predecessor IMC-52 (spec 4b4b97acc67576e5644ba31b5bc16951fbda72bd, plan e38bdcb6), merged as c0b9450d. Checked 2026-12-27: later amendments (70fccd39, 2a9c3f2b) concern US5 only, no effect on this mandate.

## Running step
T081 (implementer and reviewer, targeted tests), started 2026-12-27, expected 2 hours. Then a full local build, 10 to 15 minutes.

## Done since last handoff
- Claim, plan, base check.

## Next step
T081 `AdministrationBackups` and the restore of administration backups; it needs no answer of LS-2.

## Open questions
- [IMC-70](https://danieldecker.atlassian.net/browse/IMC-70) Owner action: approval of the live set LS-2 (T079), due 2027-01-04. Blocks T079, T080, T081a to T081c and the PR.
- [IMC-71](https://danieldecker.atlassian.net/browse/IMC-71) Question: an upload folder may contain `~/.inubit-mcp`. Options: refuse its files (recommended), refuse the folder, keep it. Blocks `importMetadata` in T081a and T081b.

## Decisions received
- CI is waived for the time being (decisions/0028). The checks run locally.

## Assumptions, risks, gotchas
- T079 needs the owner. It blocks T080, and with it T081a to T081c.
- PR #152 (IMC-67, Awaiting approval) also changes `ImportService.java`, `CHANGELOG.md` and `docs/tools.md`. After its merge update this branch from `main`.
- Full builds take 10 to 15 minutes; never two at the same time. A hook refuses plain `mvn` in Bash; use `ctx_execute`.

## Claims for verification
- None yet.

## Budget
Not metered in the pilot.
