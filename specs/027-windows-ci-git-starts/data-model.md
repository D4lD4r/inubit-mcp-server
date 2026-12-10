# Data Model: Windows CI with fewer git process starts in the test harness and the git adapter

All types below live in test code (`src/test/java`, package `de.dadecker.inubit.mcp.testsupport`
unless stated otherwise), except the reads of the git adapter: the only production change is the
inside of `GitCli` (FR-008, FR-010), with no new production type and no change to its interface.

## Template repository (`GitTemplates`, research D-5)

| Field | Meaning | Rule |
|---|---|---|
| `name` | Key of the starting state, e.g. `import-grp-a` | One preparation per name per test JVM |
| `directory` | `target/git-templates/<pid>-<random>/<name>/` | Below `target/` (spec r3 minor 3); deleted by a shutdown hook, at the latest by `mvn clean` |
| `preparation` | Callback that builds the starting state with real `git` through a counted launcher | Runs once, under a per-name lock; its git starts count on `template:<name>` |
| state | `absent` → `prepared` (or `failed`, retried on next request) | Never written after `prepared` |

A **seeded template** (plan "Template scope (C)") has the name `<variant>+<seed>`; its preparation
runs the seed callback once on top of the variant's starting state; copies do not run it again.

Operation `copy(name, target)`: copies the tree into `target` (a per-test `@TempDir`) without file
attributes; the copy is the **test workspace** and belongs to that test alone (FR-002).

## Test workspace

The per-test copy of a template, or a fresh repository where a test needs another state (empty
repository, no initial commit, broken or locked repository — spec edge case). Lives below the
test's `@TempDir` and is removed with it (FR-009).

## Read of the git adapter (`GitCli`, production, research D-10 – D-12)

| Read | Git starts today | After | How | Kept between calls |
|---|---|---|---|---|
| `show(commit, path)` | 3 (`cat-file -e`, `-t`, `blob`) | 1 | `cat-file --batch`, lines `<commit>^{commit}` and `<commit>:<path>` (D-10); a path with a line feed or carriage return keeps 3 | nothing |
| `lastServerState(group, path)` | 2 (`rev-parse --verify -q HEAD`, `log`); 1 on an unborn `HEAD` or no repository | 1; 2 only when `log` fails (no repository, broken `HEAD`) | `log --ignore-missing … HEAD -- <path>`, fallback `rev-parse` on a non-zero exit (D-11) | nothing |
| `localChanges(group, subtree)` | as `lastServerState` | 1; 2 only when `log` fails | as `lastServerState` (D-11) | nothing |
| `status()`, `changedPaths(…)` | 1 | 1 | unchanged | nothing |
| writes `init`, `commitAll`, `restore` | – | unchanged | not changed (FR-010) | – |

Results and failures per read are those of today for every repository state (FR-010):
unknown, removed or ambiguous commit → `IllegalArgumentException` with today's message; path
missing or a directory → empty; git failing → `ToolErrorException` with today's error code, likely
cause and next step. No reuse store (D-12): FR-011's only reusable answer would still need one git
start per call to confirm the commit, which D-10 already is.

## Git start count (`GitStarts`, research D-1, D-2)

| Field | Meaning |
|---|---|
| `run` | `unit`, `serial` or `integration` (system property `gitStarts.run`) |
| `pid` | Process id of the test JVM |
| `counts` | Map class name → count, every executed class present (0 included) |
| `templates` | Map template name → count |
| `unattributed` | Starts outside a class context |

Rewritten whole at every close of the JUnit root context in the test JVM (after every class with
`reuseForks`) to `target/git-starts/<run>-<pid>.txt` (format in research D-2).

## Class decision (plan, SC-005)

Per test class that starts git: `real git` (as today), `template copy` (real git on a copy,
FR-001) or `Wiring` (git through production `Wiring`, no test-side change to its `GitCli`); no
class uses a stand-in (research D-14). Plus FR-004 (asserts on git history or the adapter: yes/no)
and the mandate that changes it.
