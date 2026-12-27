# Research: Imports of New Connector Modules with New Passwords and Keystores Verify

**Feature**: 029-import-new-connector-verify | **Date**: 2026-12-24 | **Spec**: [spec.md](spec.md)

Code references are to `main` at bf831710 (`M/` = `src/main/java/de/dadecker/inubit/mcp`,
`T/` = `src/test/java/de/dadecker/inubit/mcp`). The spec has no `[NEEDS CLARIFICATION]`. The four
minor findings of `reviews/spec-r3.md` are settled in D-12.

## D-1 Accepted changes: undo them on the server side, then compare as today

**Decision**: a new package-private helper `NewModuleRewrite` (`M/adapter/archive/v81`, next to
`ModuleCommentRewrite` and `SaxonFactoryRewrite`) takes the sent and the re-exported file and returns
the re-exported file without the accepted additions. `V81ImportArchives` then runs the comparison that
exists (`importedAs(path, sent, server)`) on the result.

- `index.xml` (kind `MODULE_INDEX`): remove `<WorkflowName>` from the server side only if the sent
  entry has no such element (an empty element counts as sent), the server entry has exactly one, and
  its text is in the set of workflows that use the module (D-3).
- `module.xml` (kind `MODULE`): walk both trees in parallel. Remove the attribute `encrypted` from a
  server `Property` only if the element at the same position in the sent tree is a `Property` with the
  same `name`, has `type="Password"`, has no `encrypted` attribute, and has a non-blank plain value (no
  `${secret:…}`, no `@file:`), and the server property has `encrypted="true"` and exactly the
  placeholder that the redaction gives this property. Children that do not pair up are left alone.
- Any other file, and XML that cannot be read, comes back unchanged. So does a file that is missing on
  one side: `verify()` passes `null` for it, and `null` stays `null`. A missing `module.xml` or `index.xml`
  is therefore a difference as today, not an unexpected failure.

**Rationale**: the helper can only remove what the closed list names; everything else still goes
through today's comparison, so a further difference in the same file stays a mismatch (FR-004). It
composes with the Saxon and comment rewrites without a second copy of them.

**Alternatives considered**: adding the attribute and the name to the sent side – then the sent side
must guess the name if two workflows use the module; ignoring `encrypted` and `WorkflowName` in
`WorkflowComparison.reviewed` – this also loosens the conflict check, change detection and
`deploy_release` (against FR-005).

## D-2 Port method for new modules

**Decision**: `ImportArchivePort` gets
`default boolean importedNewAs(String path, byte[] sent, byte[] server, Set<String> usingWorkflows)`,
which delegates to `importedAs(path, sent, server)`. `V81ImportArchives` overrides it with D-1.

**Rationale**: `importedAs` keeps its three arguments and its meaning; its other caller, the rollback
check `ImportService.sameState`, cannot accept more by accident. `deploy_release` compares through
`ReleaseArchivePort` and is not touched. The default accepts
nothing new, so another implementation fails safe.

## D-3 Which modules, which workflows

**Decision**: `ImportService.Plan` gets a component `newModules`: module name → names of the workflows of
the import that use it (possibly empty). Only `locked()` (`import_artifacts`) fills it, before anything
is sent, from the change set after the conflict check:

- modules: `changes.modules()` with kind `NEW` or `EXISTING` (new in the workspace);
- workflows: `changes.workflows()` and the entries of `changes.identical()` that are workflows. An
  entry of `notImported` is in neither list;
- use: the workspace file of the workflow, read through `d.inspector().workflow(…).nodes()` as in
  `requireReferencedModules` (`ImportService.java:1802`): nodes of type `technical` with the module's
  name.

`set_active`, `restore_backup` and every other `Plan` pass an empty map. `verify()`
(`ImportService.java:1874`) calls `importedNewAs` for a module in the map and `importedAs` otherwise.

**Rationale**: FR-005 holds by construction: there is one place that opens the rule. The set is fixed
before sending, so the server cannot influence it. Scope `modules` has no workflow, so the set is
empty and an added name is a mismatch, while FR-002 still applies (Edge Cases).

**Alternatives considered**: taking the name from the re-exported workflow – the server would confirm
itself; using `ModuleUsage` over the whole workspace – accepts workflows outside the import.

## D-4 Keystores (O3, FR-003)

**Decision**: test first, no production change expected. `V81ImportArchives.redacted` replaces a
`KeyStore` value by its placeholder on the sent side already, and INUBIT adds no attribute. If the test
is red, the finding goes to `reviews/implementation.md`, and the change stays inside
`NewModuleRewrite`.

## D-5 Rollback, protocol and timeout

**Decision**: no change. The rollback compares two server states through `sameState` with the
three-argument `importedAs`. A missing protocol (feature 028) and a timeout reach the same `verify()`,
so they get the accepted changes and the masked report without code of their own; tests prove both.

## D-6 The report is built from masked renderings

**Decision**: a port type decides what a report may show; the application never puts raw bytes of a
workflow, module or repository file into a verify report.

- `ImportArchivePort.reportMask(SortedMap<String, byte[]> sent, SortedMap<String, byte[]> server)`
  returns a `ReportMask` for all files of the sent artifacts, both sides. The **default** leaves the
  content of every file out, for `file` and for `other` (fail closed).
- `ReportMask.file(path)` returns a `Shown` (data-model.md): the masked sent and server renderings,
  notes, or `leftOut` with the reason.
- `ReportMask.other(sent, server)` returns a `Shown` too, for a file that is no workflow or module file
  (repository files): copies of secrets masked (D-9), otherwise byte for byte as it is. Because the
  result is a `Shown` and not bytes, the default can say "left out" here as well.
- The adapter implements it in `VerifyReportMask`; `M/application/VerifyReport.java` (new) turns a
  `Shown` into report lines with `ConflictDetector.LineDiff`, for both kinds of file.

XML files are shown as `XmlNormalizer` renders them, on both sides. Byte counts in the headings are
those of the shown renderings, so they do not give away the length of a secret. If the two shown
renderings are equal, the difference lies in a masked place. The report then has no line diff, because the
diff would add its own note on encoding or serialization, which is wrong here. All notes of the `Shown`
stay: they are the only place that names the property (FR-007, SC-003). The note "the shown content is
equal" comes last.

The mask must not change a verdict. `ImportService` builds it only when the first difference is found, so a
successful import never runs it. If building or asking it throws, the report uses the default mask (content left
out) and the outcome stays the one of the difference; the exception is logged by its class only. This holds for
repository files as well.

**Rationale**: masking after the diff cannot work: a keystore spans lines, and the diff cuts at the
first and last differing line. Masking both sides the same way first keeps the diff meaningful.

**Alternatives considered**: `SecretScrubber`/`SecretTextMasker` on the report text – they know
registered secrets and patterns, not positions; masking the sent side only – misses US4 scenario 3.

## D-7 Secret positions of both sides

**Decision**: `SecretPaths` decides, as for an export; no second list of rules. A path is secret in a file
if at least one of these holds on at least one side:

1. The walk of `SecretPaths` replaces its value.
2. Its value is a `${secret:…}` placeholder, whatever the type and name of the property. The walk alone
   misses this: `isKeyMaterial` finds key material by its value and returns `false` for a placeholder.
3. Its value is an `@file:` reference, and the walk would replace the value if the content of the document
   stood there (as `EmbeddedDocuments.embed` puts it: XML as text, an `InternalDocument` as base64). So a
   document with a private key is found even if the other side lacks the property.
4. Its value is empty, but the place itself is marked as secret, whatever a value there would be:
   `type="Password"`, `type="KeyStore"`, `encrypted="true"`, an `InternalDocument` whose name is that of a key
   file, a property below `xslt.sourceVariables`, a literal with `isPassword="true"`, the default of a variable of
   type password. The walk skips an empty value, so without this rule a password that was sent empty and comes back
   with another type, a harmless name and a plain value would be shown (plan-r3). Marks that need the value
   (certificates) do not count here; marks by name hold on both sides anyway.

The mask walks each side once to collect these paths, forms the union per file, and walks both sides
again with these paths forced:

- A forced `Property`, literal or variable default is replaced by `${secret:<path>}` even if its own type and
  name look harmless; the exemption for demultiplexer properties does not apply to it.
- If it has child elements, its whole content is replaced. The reverse holds too: a property without
  child elements is forced if the other side has a secret path below it.
- A value that is a placeholder or an `@file:` reference already stays as it is; it is no secret.
- A forced path applies to every occurrence of that path in the file.

`SecretPaths` gets a second, package-private constructor with a predicate on path, value and "marked"
(rule 4 holds for the place, whatever its value) that the walk asks for every such place before its own rules,
also for an empty value. The collecting pass asks for rules 2 and 4, the masking pass for the union. The existing
constructor passes a predicate that is always false, so export, import and fingerprints are unchanged.

**Rationale**: the union is the spec's definition of a secret position: a place whose value an export
replaces by a placeholder. A placeholder on one side is the proof that an export did so. Masking all
occurrences of a path can hide a little more than needed, never less.

## D-8 Notes and content left out

**Decision** (texts in [contracts/verify-report.md](contracts/verify-report.md)):

- *Value differs*: if the server shows at a secret position something other than the placeholder (a
  plain or an empty value) and it is not what was sent, one note names the property. No note if the
  server shows the placeholder for a sent plain value.
- *Server shows a placeholder*: masking can make a real mismatch invisible. A blank value is not replaced by
  `SecretPaths`, so a password sent empty whose re-export shows the placeholder is a mismatch today; so is a
  plain value in a harmless-looking property. The mask shows the placeholder on both sides. A neutral note
  names the property and does not say that the value differs. It appears only if `SecretPaths` alone would not
  have replaced the sent value; otherwise the placeholder is the expected answer (US4 scenario 9).
- *Masked copy*: a plain property whose sides differ only inside masked copies (for example another line
  break inside the copy, or the old and the new value of one position) gets a note of its own.
- *Lines belong to it* (plan-r3): a differing line is not enough to name a property. `LineDiff` cuts the common
  lines before and after the difference and prints no context, and `XmlNormalizer` keeps the line breaks of a
  value, so the `name` on the first line of the property can be cut off. In a workflow file the name never
  stands with the value: an assignment has it in `<to …>`, a default value in the `<Variable …>` around it. So
  the mask adds a neutral note for each place whose own shown rendering differs between the sides, or that only
  one side has, and that is one of:
  - a `Property` whose own content has a line break on at least one side. Own content is what stands inside it
    without the `Property` elements directly below it, which are places of their own; indentation does not count;
  - an assignment (`copy`), compared by its `from` with everything in it (literal, stylesheet, variable);
  - the `DefaultValue` of a `Variable`.

  `VerifyReportMask` lists these places itself on the masked trees, because `SecretPaths` skips some of them
  (demultiplexer structure, plain literals); the paths are built and normalized as `SecretPaths` does it. If a
  path occurs more than once, the occurrences are paired in document order. The note needs no knowledge of the
  lines that `LineDiff` prints. So it can also appear when the name is visible, which does no harm. A file that is
  missing on one side needs no note, because all its lines are printed.
- Together these notes give one rule: a property whose value differs is named, either on a line that differs or
  by a note, except for the pair that cannot be compared. The table in data-model.md "Secret position" lists
  every pair of states at a secret position.
- *`@file:`* at a secret position: the reference stays visible, the document it names is left out on both sides and the
  report names its file. If the server shows the placeholder for such a reference, a note names the
  property and the document's file (spec-r3, finding 1).
- *Unreadable*: if a workflow, module or index file of either side cannot be parsed or walked, both
  sides of this file are left out. If it is a `module.xml`, the documents of that module are left out
  too, because it is not known which of them a secret position refers to. The same holds for a document
  that the `module.xml` of neither side refers to: nothing says whether its position is secret.
- A document in a file of its own needs no note for its property: `EmbeddedDocuments` names the file after it.
- *Equal document*: US4 scenario 10 wants the document named whenever the verification fails, also if it is
  equal on both sides. A `=== ` block for it would raise the number of files in the failure message, and a
  line in the list of differences would turn a successful import into a failure. So `ReportMask.secretDocuments`
  lists these documents (an export normally replaces such a reference, so the case is rare), and
  `ImportService` adds their lines only where it writes the report (`:1444`).
- `V81ImportArchives.redacted` returns the plain file when it cannot read it. That is right for a
  comparison and wrong for a report, so the mask does not use it.

**Alternatives considered** for "lines belong to it": context lines in `LineDiff` – the conflict report and
others use it too, and no fixed number of lines reaches the name of a long value; the application looks for the
name in the printed lines – it would need XML knowledge (constitution V).

## D-9 Copies of a secret (FR-013)

**Decision**: `SecretCopies` (`M/adapter/archive/v81`) collects the values at the secret positions of all
files given to `reportMask`, both sides, `@file:` documents at secret positions included. If a property
with child elements is replaced as a whole (D-7), the text of each property below it is a value. Placeholders
and references are no values. A value counts if it has at least eight characters after its XML escapes
are resolved and its white space is removed.

Matching uses a canonical form of value and text: entities and character references are resolved until
nothing changes, then white space is dropped. An index maps each canonical character to its place in
the original text. Every match is replaced in the original by the placeholder of its position; longer
values first, overlapping matches become one. Runtime is linear in the text for each value.

Protected and never replaced, in XML files: element names, attribute names, the values of the
attributes `name` and `type`, placeholders and `@file:` references. If a match runs over a protected
place, only the rest of it is replaced. Report headings (paths) are built outside the masked text.

Text is decoded as UTF-8, and as ISO-8859-1 if it is no valid UTF-8, so a secret in ASCII is found in
other content too.

**Rationale**: FR-013 asks for XML escapes and other white space; a stylesheet inside a property is
escaped twice, hence the repetition.

**Accepted residual risk**: a secret that occurs only in a file that cannot be read is unknown, so a
copy of it in another file cannot be masked; copies in UTF-16 content are not found. Paths are never masked:
if a secret equals a file name, a property name or the target variable of an assignment, that name stays
readable in headings, notes and placeholders, because the report has to name the place (FR-008).

## D-10 Repository files in the same report

**Decision**: `RepositoryStep.verify` (`M/application/RepositoryStep.java:379`), whose lines land in the
same report, gets the mask as a parameter and builds the block with `VerifyReport` from `ReportMask.other`, with
its own labels (`sent`, `on <node>`; layout in contract §2). The byte comparison that decides about a
difference stays on the raw bytes; the byte counts are those of the shown content. A file without a
copy of a secret is shown as it is, so its block looks as today.

## D-11 Documentation

**Decision**: `docs/tools.md` (`import_artifacts`, the shared intro and the paragraph on verify reports) and
`CHANGELOG.md`. The tool descriptions, schemas and error codes stay as they are: the caller needs no
new knowledge to use the tool. A test of its own (`T/mcp/tools/ImportVerifyDocsTest.java`) pins the
sentences of FR-010, so `DevelopmentToolsReferenceTest` is not touched.

## D-12 Minor findings of spec review round 3

| Finding | Settled by |
|---|---|
| 1. `@file:` reference whose re-export shows the placeholder | stays a mismatch; the report names property and document (D-8, T016) |
| 2. US4 scenario 1 has no limit for short values | masked at the secret position whatever the length; copies elsewhere by FR-013 (D-9, T011, T013) |
| 3. SC-003 lacks the `@file:` exception | the document's content is left out as FR-007 says; the property is still named (D-8) |
| 4. how the eight characters are counted | on the unescaped value without white space (D-9, T012) |

## D-13 Mandate cut

**Decision**: two mandates. **A** = accepted changes (US1–US3), **B** = report masking (US4). B requires A.

**Rationale**: risk class high asks for small mandates. A loosens a check, B changes what leaves the
server; a reviewer looks for different things in each. A alone removes the blocker (SC-001), so it
goes first. They share `ImportService`, `ImportArchivePort` and `V81ImportArchives`, so they cannot run
in parallel.

**Alternatives considered**: one mandate – the evidence for a loosened check and for a new masking
does not fit one sitting; B first – delays the blocked imports without lowering the risk of A.

## Observation outside this feature

The conflict report (`.reports/conflict-<auditId>.diff`, `ConflictDetector`) also prints workspace files
as they are. The spec covers verify reports only; it is noted in the handoff.
