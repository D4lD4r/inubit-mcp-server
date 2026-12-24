# Data Model: Imports of New Connector Modules with New Passwords and Keystores Verify

**Feature**: 029-import-new-connector-verify | **Date**: 2026-12-24 | Decisions: [research.md](research.md)

Nothing is stored. All types live for one call.

## Accepted change (closed list, FR-001 to FR-004)

| Id | File of a new module | Sent | Re-export | Observation |
|---|---|---|---|---|
| O1 | `index.xml` | no `<WorkflowName>` element | exactly one, naming a workflow of the import that uses the module | 2026-12-16, 2026-12-22 |
| O2 | `module.xml` | `Property type="Password"`, non-blank plain value, no `encrypted` | placeholder of that property and `encrypted="true"` | 2026-12-22 |
| O3 | `module.xml` | `Property type="KeyStore"`, embedded value | placeholder, no added attribute | 2026-12-22; holds today |

Implemented by `NewModuleRewrite` (adapter, D-1). There is no configuration for it.

## `ImportService.Plan` (extended) – D-3

| Field | Type | Rule |
|---|---|---|
| `newModules` | `Map<String, Set<String>>` | key: name of a module of the change set with kind `NEW` or `EXISTING`; value: workflows of the import (sent or `identical`) that use it, possibly empty. Filled only by `import_artifacts`, before sending; empty for `set_active` and `restore_backup`. Immutable. |

## `ImportArchivePort` (extended) – D-2, D-6

| Method | Default |
|---|---|
| `boolean importedNewAs(String path, byte[] sent, byte[] server, Set<String> usingWorkflows)` | `importedAs(path, sent, server)` |
| `ReportMask reportMask(SortedMap<String, byte[]> sent, SortedMap<String, byte[]> server)` | a mask that leaves the content of every file out |

## `ReportMask` (new, `M/domain/port`) – D-6

| Method | Meaning |
|---|---|
| `Shown file(String path)` | what a report may show of a workflow, module or document file |
| `byte[] text(byte[] content)` | content of another file with copies of secrets masked; `null` stays `null` |

`toString` gives counts only, never values.

### `ReportMask.Shown` (record)

| Field | Type | Rule |
|---|---|---|
| `sent`, `server` | `Optional<byte[]>` | masked rendering; empty if the file is missing on that side, or if `leftOut` is present |
| `notes` | `List<String>` | texts of contracts/verify-report.md §3; names, never values |
| `leftOut` | `Optional<String>` | reason why no content is shown; then `sent` and `server` are empty |

## Secret position

A property path of a workflow or module file that `SecretPaths` treats as secret on at least one side
(D-7). States of the re-export at such a position, for the notes:

| Sent | Re-export | Note |
|---|---|---|
| plain value | placeholder | none (not comparable) |
| plain value | the same plain value | none |
| plain value, placeholder | another plain value, or empty | value differs |
| `@file:` reference | placeholder | reference came back as placeholder, with the document's file |
| `@file:` reference | anything else that is not the reference | value differs |
| any | property is missing | none; the line diff shows the missing property |

## `SecretCopies` (new, adapter) – D-9

| Field | Rule |
|---|---|
| `values` | canonical value (escapes resolved, white space removed) → placeholder; at least 8 characters; no placeholder, no `@file:` reference |

## `VerifyReport` (new, application) – D-6

Builds the lines of one file from a `Shown` and keeps the `=== <path>` heading that the failure message
counts. No state.
