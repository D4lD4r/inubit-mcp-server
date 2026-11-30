# Data Model: Windows CI with fewer git process starts in the test harness

All types live in test code (`src/test/java`, package `de.dadecker.inubit.mcp.testsupport`
unless stated otherwise); nothing here reaches production code or the JAR (FR-008).

## Template repository (`GitTemplates`, research D-5)

| Field | Meaning | Rule |
|---|---|---|
| `name` | Key of the starting state, e.g. `import-grp-a` | One preparation per name per test JVM |
| `directory` | `target/git-templates/<pid>-<random>/<name>/` | Below `target/` (spec r3 minor 3); deleted by a shutdown hook, at the latest by `mvn clean` |
| `preparation` | Callback that builds the starting state with real `git` through a counted launcher | Runs once, under a per-name lock; its git starts count on `template:<name>` |
| state | `absent` → `prepared` (or `failed`, retried on next request) | Never written after `prepared` |

Operation `copy(name, target)`: copies the tree into `target` (a per-test `@TempDir`) without file
attributes; the copy is the **test workspace** and belongs to that test alone (FR-002).

## Test workspace

The per-test copy of a template, or a fresh repository where a test needs another state (empty
repository, no initial commit, broken or locked repository — spec edge case). Lives below the
test's `@TempDir` and is removed with it (FR-009).

## Version history stand-in (`InMemoryVersionHistory`, research D-9)

A `VersionHistoryPort` for test classes listed with "stand-in" in the plan (FR-003). Starts no
process.

| Kept | Returned by |
|---|---|
| Recorded entries: message, trailers, changed paths, a generated id | `commitAll` returns the entry; tests read `entries()` |
| Snapshot of the workspace files at the last entry | `status` (diff of the files against the snapshot), `restore` (writes the snapshot back) |
| Calls in order | `calls()` for assertions that moved from git to the stand-in (FR-005) |

Methods a class on the stand-in does not use throw `UnsupportedOperationException` naming the
method, so a class that starts to depend on real history semantics fails loudly instead of
passing against a weaker double.

## Git start count (`GitStarts`, research D-1, D-2)

| Field | Meaning |
|---|---|
| `run` | `unit`, `serial` or `integration` (system property `gitStarts.run`) |
| `pid` | Process id of the test JVM |
| `counts` | Map class name → count, every executed class present (0 included) |
| `templates` | Map template name → count |
| `unattributed` | Starts outside a class context |

Written once per test JVM to `target/git-starts/<run>-<pid>.txt` (format in research D-2).

## Class decision (plan, SC-005)

Per test class that starts git: `real git` (as today), `template copy` (real git on a copy,
FR-001), `stand-in` (FR-003) or `Wiring` (production starts unchanged, FR-008); plus FR-004
(asserts on git history or the adapter: yes/no) and the mandate that converts it.
