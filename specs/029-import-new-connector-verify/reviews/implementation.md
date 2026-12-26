# Implementation record — feature 029

## Baseline (T001)

- Branch `claude/029-imc-66-mandate-a`, commit f911195d (`main` at 70fccd39 plus the handoff of IMC-66; no source change), 2026-12-26.
- `mvn -B -ntp clean verify` with Temurin 21 on macOS: BUILD SUCCESS, 12:14 min.

| Run | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| surefire default-test | 11899 | 0 | 0 | 62 |
| surefire serial-tests | 18 | 0 | 0 | 0 |
| failsafe integration-test | 4 | 0 | 0 | 0 |
| **Total** | **11921** | 0 | 0 | 62 |

- Python tests (`python3 -I -m unittest discover -s tools/tests`): 441, OK.

## FR-003 (T005)

- Test `V81ImportArchivesTest.aSentKeyStoreAndItsPlaceholderAreEqualForANewModule`, run before any production change of T005.
- Command: `mvn -B -ntp -q test -Dtest='V81ImportArchivesTest' -Dsurefire.failIfNoSpecifiedTests=false` (Temurin 21).
- Commit: 47e046a6 (T004) plus the new test, 2026-12-27.
- Result: green (class: 24 run, 0 failures, 0 errors). FR-003 holds today; no production change for keystores (research D-4).
