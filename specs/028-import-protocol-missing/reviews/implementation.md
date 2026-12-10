# Implementation log: 028-import-protocol-missing

Findings, decisions and checkpoints of the implementation phase (`d4ld4r-speckit-duo:implement`).

## T001 – Baseline (2026-12-10)

Mandate A (IMC-45). Branch `claude/028-imc-45-mandate-a` at `892a49d1`, before any implementation
change. The branch is based on `main` (`c365613e`, #120); it only adds spec, plan, review and
handoff commits. JDK 25.0.5.1 (Homebrew), Maven 3.10.2, Python 3.15.3, macOS.

| Check | Command | Result |
|---|---|---|
| Java build | `mvn -B verify` | green (exit 0, BUILD SUCCESS, 14:45 min) |
| Python tools | `python3 -I -m unittest discover -s tools/tests` | green, 441 tests OK |

Test count (from the Maven summary line of each execution):

| Execution | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| surefire `default-test` | 11719 | 0 | 0 | 62 |
| surefire `serial-tests` | 18 | 0 | 0 | 0 |
| failsafe `default` | 4 | 0 | 0 | 0 |
| **total** | **11741** | 0 | 0 | 62 |

The count comes from the Maven log, not from `target/surefire-reports`: `serial-tests` writes the
report of a class that also runs in `default-test` (for example `ImportServiceTest`) to the same
file, so the XML files undercount (11717 surefire tests there).

Later checkpoints ("test count ≥ T001", T018) compare against 11741 tests (both surefire executions
plus failsafe), 0 failures, 0 errors.

Environment note: the full build takes about 15 minutes, so run it detached and wait for its exit
code. A run cut off by a tool timeout ends with "The forked VM terminated without properly saying
goodbye" and exit code 143 (SIGTERM); that is not a test failure, rerun the build.
