# Contract: Verification of New Modules and the Verify Report

**Feature**: 029-import-new-connector-verify | Decisions: [../research.md](../research.md)

No tool gains or loses a parameter, an output field or an error code; descriptions and schemas are
unchanged. This contract fixes the behaviour and the texts that tests pin.

## 1. Verification of `import_artifacts`

| Case | Result |
|---|---|
| New module; the only differences are O1, O2, O3 (data-model.md) | `EXECUTED`; the workspace gets the server's rendering |
| New module; any other difference, alone or with O1 to O3 | `FAILED`, `VERIFY_MISMATCH` at `verify` |
| The same difference with a missing protocol (feature 028) | `FAILED`, `IMPORT_FAILED` at `import` |
| Exported module; O1 or O2 | `FAILED` as today |
| Failed call that only created artifacts | `rollback: NOT_NEEDED`, artifacts in `createdNotRemoved` |
| Failed call that changed artifacts of the server | restored, `rollback: SUCCEEDED` |

After a timeout the verification decides as today: a mismatch keeps the failure of the timeout
(`IMPORT_FAILED` at `import`) and writes no verify report.

Unchanged: preview, confirmation code, conflict check, change detection, `check_artifacts`,
`deploy_release`, `set_active`, `restore_backup`, rollback.

## 2. Layout of `.reports/verify-<auditId>.diff`

As today, with masked content:

```text
=== <path>
--- intended: <n> bytes            ← size of the shown rendering, or (missing)
+++ <scope> on the server: <n> bytes
--- <path> (intended)
+++ <path> (server now)
@@ line <k> @@
-<masked line>
+<masked line>
\ <note>
```

A repository file has the same block with its own labels, as today:

```text
=== <path>
--- sent: <n> bytes
+++ on <node>: <n> bytes            ← or (missing)
--- <path> (sent)
+++ <path> (on <node>)
@@ line <k> @@
```

- Every byte count is the size of the shown (masked) content, for both kinds of file.
- The notes of §3 follow the line diff, in document order, each property at most once per kind of note.
- If the shown content of both sides is equal, the line diff is left out, with its two `(intended)` /
  `(server now)` lines and its own notes (such as "the files differ in bytes the lines do not show").
  The headings with the byte counts and **all notes of §3 stay**; the note "Shown renderings are equal" is
  the last line of the block. This holds for both kinds of file.
- Every differing property is named (US4 scenario 2, SC-003), in one of two ways:
  - its shown value differs: its name stands on a line of the diff that differs, or the note "lines belong to
    it" of §3 names it. The note is needed if the value has several lines, and for assignments and variable
    defaults, whose name stands on another line than the value;
  - its shown value is the same on both sides: a note of §3 names it. The only exception is a sent plain
    value that an export replaces by itself and whose re-export shows the placeholder: the two cannot be
    compared (FR-007, US4 scenario 9).
- The block for a check-in comment without the reason stays as it is; it shows no content.
- Workflow and module XML files are shown normalized on both sides. Other files are shown as they are.
- A value at a secret position is shown as `${secret:<path>}`, on both sides. A position is also secret if
  only one side shows a placeholder there, or if only one
  side marks it as secret and has no value there. A placeholder or an `@file:` reference stays as it is.
- A copy of a secret value of eight or more characters elsewhere is shown as the placeholder of its
  position, also in extracted documents and repository files.
- Element names, attribute names, the values of `name` and `type`, `@file:` references and the paths in
  the headings are never masked.

If the content is left out, the block is only:

```text
=== <path>
\ content left out: <reason>
```

## 3. Notes

| Situation | Line |
|---|---|
| Value at a secret position differs (FR-007) | `\ the value of <property path> differs (not shown)` |
| `@file:` reference came back as placeholder | `\ <property path>: sent as a reference to <document path>, the server shows a placeholder` |
| The server shows a placeholder for a sent value that an export would not replace: an empty value, a plain value in a property that looks harmless, or child elements | `\ <property path>: the server shows a placeholder, the values cannot be compared` |
| Plain property whose sides differ only inside masked copies of a secret (FR-013) | `\ <property path>: the difference is in a masked copy of a secret` |
| The shown lines of a property differ, and its name need not stand on one of them: its value has several lines, or it is an assignment or a variable default | `\ <property path>: some of the lines above belong to it` |
| Shown renderings are equal | `\ the shown content is equal; the difference is in a masked place` |
| Secret positions unknown (FR-009) | `\ content left out: the secret positions of this file cannot be determined` |
| Document that the `module.xml` of neither side refers to | `\ content left out: no property of <module.xml path> refers to it` |
| Report mask not available for this server version (default of the port) | `\ content left out: masking is not supported for this file` |
| Document of such a module | `\ content left out: the secret positions of <module.xml path> cannot be determined` |
| Document behind a secret position (FR-007) | `\ content left out: <property path> of <module.xml path> refers to it and is secret` |

"Property" in this table includes the assignments (literals among them) and variable defaults of a workflow
file, each with the path that a placeholder carries there: `…/Assignments/<target>` and `Variables/<name>`.
The lines "the server shows a placeholder", "masked copy" and "belong to it" never say that a secret value
differs. A document in a file of its own needs no such line: its file name is the name of its property.

A report names every document that a secret position of a sent module refers to (US4 scenario 10). If the
document differs, it has its own block (§2). If it is equal on both sides, it gets **no `=== ` block**, but
one line at the end of the report, after the blocks of all artifacts and repository files:

```text
\ <document path>: content left out: <property path> of <module.xml path> refers to it and is secret
```

These lines are added only when a report is written. They are no difference: they never make a
verification fail, and they do not count in "differs from the intended state in <n> file(s)", which
counts the `=== ` headings as today.

## 4. Documentation (`docs/tools.md`, FR-010)

The `import_artifacts` section states: the accepted changes O1 to O3 for modules that are new in the
workspace; that they also hold for a retry with the same files without an export in between; that a
password or keystore value cannot be compared, because a re-export never shows it; that verify reports
show placeholders instead of secrets.
