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
| `ReportMask reportMask(SortedMap<String, byte[]> sent, SortedMap<String, byte[]> server)` | a mask that leaves the content of every file out (`file` and `other` return a `Shown` with `leftOut`) |

## `ReportMask` (new, `M/domain/port`) – D-6

| Method | Meaning |
|---|---|
| `Shown file(String path)` | what a report may show of a workflow, module or document file |
| `SortedMap<String, String> secretDocuments()` | the documents that a secret position of a sent module refers to: file path → "content left out" text of contracts §3; default: empty |
| `Shown other(byte[] sent, byte[] server)` | what a report may show of any other file (repository files): copies of secrets masked, otherwise unchanged; a missing side is `null` and gives an empty `Optional` |

`toString` gives counts only, never values.

### `ReportMask.Shown` (record)

| Field | Type | Rule |
|---|---|---|
| `sent`, `server` | `Optional<byte[]>` | masked rendering (for `other` the content itself, copies masked); empty if the file is missing on that side, or if `leftOut` is present |
| `notes` | `List<String>` | texts of contracts/verify-report.md §3; names, never values |
| `leftOut` | `Optional<String>` | reason why no content is shown; then `sent` and `server` are empty |

## Secret position

A property path of a workflow or module file for which at least one side (D-7)

- has a value that `SecretPaths` replaces, or
- shows a `${secret:…}` placeholder, whatever the type and name of the property, or
- has an `@file:` reference to a document whose content `SecretPaths` would replace at that place, or
- is empty, but marked as secret by its type or another mark (list in D-7 rule 4).

A property without child elements is a secret position too if the other side has one below its path.
States of the two sides at such a position, for the notes. "Replaced by itself" means that rule 1 of D-7
holds for the sent value: `SecretPaths` alone replaces it. Child elements count as a value. If a path occurs
more than once, the occurrences are paired in document order; one without a partner counts as missing.

| Sent | Re-export | Note |
|---|---|---|
| plain value, replaced by itself | placeholder | none (not comparable) |
| plain value, not replaced by itself (harmless type and name), or child elements | placeholder | server shows a placeholder |
| empty value | placeholder | server shows a placeholder |
| placeholder | placeholder | none; another placeholder text is visible in the line diff |
| plain or empty value | the same value | none; if the verification fails here, an attribute or a parent differs, which the line diff shows |
| plain value, empty value, placeholder | another plain value, child elements, or empty | value differs |
| plain value, empty value, placeholder | `@file:` reference | value differs; the document is left out |
| `@file:` reference | the same reference | none; the document is left out, or named at the end of the report if it is equal |
| `@file:` reference | placeholder | reference came back as placeholder, with the document's file |
| `@file:` reference | anything else that is not the reference | value differs |
| any | property is missing | none; the line diff shows the missing property |
| property is missing | plain or empty value, child elements, or `@file:` reference | value differs; the line diff shows the added property |
| property is missing | placeholder | none; the line diff shows the added property |

A property that is **not** at a secret position can hold masked copies (D-9). If its value differs between
the sides and its shown value does not, it gets the note "masked copy".

If the shown value of a property, an assignment or a variable default differs, and its name need not stand on a
line that differs, it gets the note "lines belong to it" (D-8, contracts §3). This rule looks at the shown
content only, so it holds at a secret position and elsewhere, with and without a masked copy in the value.

## `SecretCopies` (new, adapter) – D-9

| Field | Rule |
|---|---|
| `values` | canonical value (escapes resolved, white space removed) → placeholder; at least 8 characters; no placeholder, no `@file:` reference |

## `VerifyReport` (new, application) – D-6

Builds the lines of one file from a `Shown` and the labels of the two sides, for artifact files and for
repository files, and keeps the `=== <path>` heading that the failure message counts. When the report is
written, it adds one line for each entry of `secretDocuments` that has no block of its own (contracts §3);
these lines are not part of the list of differences that decides about the verification. No state.
