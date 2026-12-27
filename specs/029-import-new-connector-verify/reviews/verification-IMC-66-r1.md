# Verification of mandate A (IMC-66), round 1

**Verdict**: APPROVED (0 blocker, 0 major, 2 minor) | **Date**: 2026-12-27 | **By**: APEX verification run, independent of the execution run

**Verified**: PR #149 at 16ae4637, against `spec.md` (pin bf831710): US1 to US3, FR-001 to FR-006 (US1 to US3), FR-010 without the
report sentence, FR-011, FR-012; SC-001, SC-002, SC-004. Merge base 70fccd39.

## Own runs (separate worktree at 16ae4637, macOS, Temurin 21)

| Check | Result |
|---|---|
| `mvn -B -ntp clean verify` | BUILD SUCCESS, 10:41 min; 11973 + 18 + 4 = 11995 tests, 0 failures, 0 errors, 62 skipped |
| `python3 -I -m unittest discover -s tools/tests` | 441, OK |
| `NoCustomerIdentifiersTest` (runs with the local lists, skipped in the CI) | 20, 0 skipped, OK |

The CI of the PR head ran as well and is green: `build`, `windows` (run 52033496723), CodeQL. It is no condition (decisions/0028).

## Own mutations

One at a time, with `NewModuleRewriteTest`, `V81ImportArchivesTest`, `V81ReleaseArchivesTest`, `ImportNewModuleTest`; the source restored after each.

| Mutant | Red |
|---|---|
| added name need not be that of a using workflow | yes |
| sent `WorkflowName` ignored | yes |
| `type="Password"` not required | yes |
| placeholder in the re-export not required | yes |
| value of `encrypted` not checked | yes |
| gate also for exported modules | yes |
| gate only for modules that are not on the server | yes |
| identical workflows ignored | yes |
| `importedNewAs` accepts everything | yes |

## Own probes (temporary test, not committed)

- A workflow name with spaces and an umlaut: `EXECUTED`, so file name encoding does not break FR-001.
- A new module beside a changed exported module of the same name and another plugin type: refused with `PRECONDITION_FAILED`, nothing sent. The map of new modules is keyed by name only; this refusal keeps the exported module out of the rule.
- File level: two new passwords accepted; swapped placeholders, a plain value in the re-export, and names that differ in case or white space or are empty stay differences.

## Checked by reading

- FR-004, FR-005: `importedNewAs` has one caller, `ImportService.verify`. Only `import_artifacts` fills `Plan.newModules`; `set_active` and `restore_backup` pass an empty map. The rollback check, `ArtifactClassifier` and `NodeDeployer` still use `importedAs`, which is unchanged. The map is built from the workspace before anything is sent.
- FR-006, SC-002: each scenario of US1 to US3 and each named mismatch has a test. FR-010: `docs/tools.md` states the accepted changes, the retry and the limit for secret values. FR-011: secrets are generated in the tests.
- SC-004: no line of an existing test class was removed. The removed lines are in `FakeInubit`; its new behaviour is off by default.
- Deviation of T008 (`set_active` with additions ends `EXECUTED`): accepted. The call sends and compares no module, and the spec asks only that it accepts no more than before.
- Touch set: the 13 files of the PR outside the work state equal r2, r1 and the description. No widening. No guardrail-protected path, no new dependency. No other mandate of the project is in Executing.
- Risk class: high, unchanged (security). Human approval (M8) before the merge.
- `main` moved to 2a9c3f2b with spec documents of feature 022 only; the branch merges without a conflict.

## Minor findings (logged, do not block)

1. `ImportService.newModules` is keyed by module name only. This is safe because of the refusal above, but the comment names only the case of two new modules. A key with the plugin type would not depend on that refusal. Can go into mandate B, which changes the same file.
2. Verify reports still show sent secrets until mandate B (IMC-67) is released. Known and accepted in the plan; worth knowing when the release is decided.

## Not checked

An import on a real INUBIT server (SC-005 is no part of the mandate).
