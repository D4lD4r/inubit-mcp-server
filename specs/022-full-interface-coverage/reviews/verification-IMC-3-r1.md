# Verification of mandate A (IMC-3), round 1

**Verdict**: CHANGES_REQUESTED (0 blocker, 2 major, 3 minor) | **Date**: 2026-12-27 | **By**: APEX verification run, independent of the execution run

**Verified**: PR #150 at e539880e (last code commit faa6f598), against `spec.md` (pin 2a9c3f2b): US5 AS1, AS2, AS5 to AS13, FR-016a, and
FR-014 to FR-017, FR-020, FR-023 to FR-026 for US5. Merge base 2a9c3f2b.

## Findings

1. **[major] The Windows build is red: four tests of the new `RuntimeTransferSecretLeakTest` fail.**
   - **Evidence:** CI run 52063911757, job `windows`, at e539880e: 12382 tests, 4 failures, all in this class:
     `aGroupWithoutWriteAccessListsItsBlockedProcessesButCannotResumeThem`, `answersWithSecretsLeakNone`,
     `failedRunsWithSecretsOnBothStreamsLeakNone`, `theAnswersOfUnknownOutcomesAreShownWithoutSecrets`.
   - **Cause:** `launcher()` of the test looks for `--execCommand` in `spec.command()`. On Windows the arguments are inside one command
     line, so it is not found, and every run gets the replayed answer of the version probe ("CLI 8.1.17 …"). The defect is in the
     test, not in the product code. `OperationSecretLeakTest` uses `spec.startCliArguments()` and `ScriptedProcessLauncher.execCommand(spec)`.
   - **Consequence:** The success criterion of the card (green on Linux and Windows) fails, and on Windows nothing shows SC-005 for this tool.
     The waiver of decisions/0028 does not cover it: the check ran and shows a defect in the code of the PR.
   - **Fix:** Use the same two calls as `OperationSecretLeakTest`. The file is in the touch set.

2. **[major] A change refused at the admission is audited without its parameters, the caller's reason and the client (FR-023, SC-008).**
   - **Evidence:** own probe in `as2AProductionServerWithoutTheOptInRefusesTheExport`: the record of the refused production export holds
     `inputs={action=export}` and `mcpClient=Optional.empty`. File name, conditions, `excludeModel` and the caller's reason are missing.
     The `reason` field holds the refusal text.
   - **Cause:** `ChangeGuard.refused` keeps only the action and the confirmation code, although `RuntimeTransferService` passes all inputs.
   - **Consequence:** FR-023 asks for the cleaned parameters and the reason for every call, "executed or refused", and it is in the spec range of
     this mandate. For AS2 the audit does not show who wanted to export what, and why. This covers every admission refusal of `export`, `resume` and
     `deleteBlocked`: production, write off, opt-in missing, version, client. Refusals by the input check, the lock or the code are complete.
   - **Known:** the execution run logged it as an open minor. `ChangeGuard` comes from US4 and its test
     `neitherTheRefusalNorItsRecordRepeatAnInputValue` pins the behaviour. No decision that exempts US5 from FR-023 was found in the spec, plan or research.
   - **Fix:** For example an `admit` that takes the `ChangeAudit.Call` of the service, as `RuntimeReadGuard.admit` does, so `operate_server` and
     `manage_tags` stay as they are. Assert the inputs, the reason and the client in the test of AS2. `ChangeGuard.java` and `ChangeGuardTest.java`
     are not in the touch set: post `Touch set r5 (widened)` first.

3. [minor] `CliRuntimeTransferRunner.changeAnswer`: with a long filter INUBIT's excerpt can be cut from an `UNKNOWN` result, because the message
   holds the whole command line (known, A-fixes-r1). A short command name, as in `RuntimeExportAnswerParser.excerpt`, solves it.
4. [minor] `contracts/configuration-delta.md:29` still says "two reads" of `runtimeData`; it is one (known, a contract).
5. [minor] `data-model.md` does not list the internal component `RuntimeExport.unreadAnswer` (known; it never reaches the output).

## Own runs (separate worktree at e539880e, macOS)

| Check | Result |
|---|---|
| `mvn -o -B clean verify` | BUILD SUCCESS, 10:09 min; 12220 (62 skipped) + 18 + 4 tests, no failure |
| `python3 -I -m unittest discover -s tools/tests` | 441, OK |

CI of e539880e, no condition (decisions/0028): `build` (Linux) and CodeQL green, `windows` red (finding 1). Windows was not run locally.

## Own mutations

One at a time, with 458 targeted tests (green without a mutation); the source restored after each.

| Mutant | Red |
|---|---|
| the preview does not call the archive confidential | yes, 2 |
| a lost or unreadable answer is `FAILED` | yes, 13 |
| texts of other commands keep their code for a change | yes, 7 |
| a changed blocked set is not compared | yes, 1 |
| `listBlocked` without the opt-in | yes, 2 |
| `--excludeModel` not sent | yes, 10 |
| an export without a condition accepted | yes, 1 |
| the warning "run twice" missing | yes, 1 |

## Checked by reading, without a finding

- AS1, AS2 (the refusal itself), AS5 to AS13 each have a test, and the code does what they say. AS6 and AS7 give no number of resumed or deleted
  processes, because INUBIT reports none; the result has the answer and the set before and after, as FR-017 asks.
- FR-014 to FR-016a: opt-in per group and off by default, write access and production opt-in for changes, always a server code, one server.
- FR-020: file name, columns, values and ids are matched in full; no quote or shell character gets through. `import`, `validateExport`, `inFile` and
  `--filterProcessIds` cannot be built.
- FR-024, FR-025: the state is read again after each change; only 8.1 is reachable, 9.0 stays refused.
- **Touch set:** the 166 changed files match `Touch set r4 (actual)`, apart from work state. All are in the list of the card, so there is no widening. No other mandate is in
  Executing. No workflow file, `pom.xml` or threshold changed. Risk class stays high.
- Not verified against a server: `in (…)`, several conditions with `AND`, an export without `--excludeModel`.
