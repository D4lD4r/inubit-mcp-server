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

- XML files are shown normalized on both sides.
- A value at a secret position is shown as `${secret:<path>}`, on both sides.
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
| Shown renderings are equal | `\ the shown content is equal; the difference is in a masked place` |
| Secret positions unknown (FR-009) | `\ content left out: the secret positions of this file cannot be determined` |
| Document of such a module | `\ content left out: the secret positions of <module.xml path> cannot be determined` |
| Document behind a secret position (FR-007) | `\ content left out: <property path> of <module.xml path> refers to it and is secret` |

A report whose module file refers to a document at a secret position always names that document, also
if the document itself is equal on both sides.

## 4. Documentation (`docs/tools.md`, FR-010)

The `import_artifacts` section states: the accepted changes O1 to O3 for modules that are new in the
workspace; that they also hold for a retry with the same files without an export in between; that a
password or keystore value cannot be compared, because a re-export never shows it; that verify reports
show placeholders instead of secrets.
