# Verification of mandate B (IMC-67), round 1

**Verdict**: APPROVED (0 blocker, 0 major, 3 minor) | **Date**: 2026-12-27 | **By**: APEX verification run, independent of the execution run

**Verified**: PR #152 at 827437cc, against `spec.md` (pin bf831710): US4, FR-006 (US4), FR-007 to FR-011, FR-013; SC-003, SC-004;
FR-004 (no other verdict). Merge base d4ac465d.

## Own runs (separate worktree at 827437cc, macOS, Temurin 21)

| Check | Result |
|---|---|
| `mvn -B -ntp clean verify` | BUILD SUCCESS, 11:23 min; 12525 + 18 + 4 = 12547 tests, 0 failures, 0 errors, 62 skipped |
| `python3 -I -m unittest discover -s tools/tests` | 441, OK |
| `NoCustomerIdentifiersTest` (runs with the local lists, skipped in the CI) | 20, 0 skipped, OK |

CI is no condition (decisions/0028). On 827437cc `build` and CodeQL are green and `windows` is red (run 52106669113): 12687
tests, 0 failures, 1 error, `WindowsProcessTreeTest.afterAnOrderlyStopNoProcessOfTheTreeIsAliveAndTheExportDirectoryIsGone`. JUnit could not delete
the temporary directory after the test; no assertion failed. It is no finding on this PR: the PR changes neither the test nor the process
code, and `windows` was green on da8861da (run 52106610501) and 90ef8cf5 (run 52106623958), which differ from 827437cc only in the handoff.

## Own mutations

One at a time, with `VerifyReportMaskTest`, `SecretCopiesTest`, `SecretPathsTest`, `VerifyReportTest`, `ImportVerifyReportTest`,
`ImportSecretLeakTest` (218 tests); the source restored after each.

| Mutant | Red |
|---|---|
| secret places of the server side ignored | yes |
| marks (type, `encrypted`, password literal) ignored | yes |
| a placeholder is no sign of a secret place | yes |
| secret path below a flat property ignored | yes |
| limit of eight characters set to nine, and to seven | yes, both |
| values of `name` and `type` not protected | yes |
| document behind a secret position shown | yes |
| repository file shown unmasked | yes |
| failure of the mask passed on | yes |
| lines of equal secret documents dropped | yes |
| no archive given to the mask | yes |
| only the re-exports not given to the mask (the sent archive still is) | **no**, minor finding 1 |

## Own probes (temporary test, 14 cases, not committed)

- A password with `& < " ' > ;` copied into a plain property in eight forms (named, decimal and hexadecimal references, CDATA, markup in
  CDATA, double escaping, line breaks and tabs, comment, attribute value): no part of it is shown, the property stays named.
- Copies in `index.xml`, in a workflow name and expression, in an attribute of another module, in a text file and an XML repository file,
  with the secret on the sent side only and on the server side only: none is shown.
- One side unreadable: both sides are left out. A second occurrence of a secret path: masked. The password `true`: an equal plain value stays readable.
- An XML element with 20,000 attributes does not break the mask.

## Checked by reading

- FR-004: `verify` still decides with `importedNewAs`, `importedAs` and, for repository files, the byte comparison. The report is built after the
  decision, the mask only for the first difference; a `RuntimeException` of the mask leaves content out and is logged by its class only.
- FR-007 to FR-009: the only writer of `verify-<auditId>.diff` is `ImportService`; its blocks come from `VerifyReport`. The block for a check-in
  comment shows no content. The failure message holds only a count and the path of the report.
- `SecretPaths`: with the existing constructor the predicate is always false, so export, import and fingerprints are unchanged.
- SC-004: no expected value of an existing test changed. The five removed test lines are a refactoring in `ImportVerifyDocsTest`.
- FR-010: `docs/tools.md` states placeholders, notes and limits. FR-011: secrets are generated in the tests.
- Deviation from research D-9 (`reportMask` also takes the archives): accepted. FR-013 needs it, because the shown files hold placeholders
  where only the archives know the value. The port is internal and in the touch set.
- Gaps 1 and 2 in `implementation.md` (no whole call for scenario 10 with the real mask and for an unreadable file): accepted, both are
  tested on file level.
- Touch set: the 20 files of the PR outside the work state equal r3 and are all in the description. No widening. No guardrail-protected
  path, no new dependency.
- Risk class: high, unchanged (security). Human approval (M8) before the merge.
- `main` moved to c0b9450d (IMC-52, PR #151). The branch merges without a conflict; the merged state was not built here.

## Minor findings (logged, do not block)

1. No test fails if `ImportService.reportMask` leaves out the re-exports. They matter when the server holds another secret than the sent archive
   and a copy of it. The code passes them; only the test is missing.
2. `data-model.md` and `research.md` (D-6, D-9) still show `reportMask(sent, server)`. `implementation.md` names the difference.
3. One line of the new entry in `CHANGELOG.md` and one in `docs/tools.md` are much longer than the rest. Text only.

## Residual risk for the approver

The search for copies is not complete by design: values under eight characters, UTF-16 content, secrets known only from an unreadable file,
and the cases under "Residual risk" in `implementation.md`. `docs/tools.md` says so and asks to check a report before passing it on.
Reports of older versions keep their secrets. The conflict report still prints workspace files as they are; no spec ID covers it.

## Not checked

An import on a real INUBIT server (SC-005, open until the release).
