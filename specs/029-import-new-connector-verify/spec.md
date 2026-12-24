# Feature Specification: Imports of New Connector Modules with New Passwords and Keystores Verify

**Feature Branch**: `029-import-new-connector-verify`

**Created**: 2026-12-24

**Status**: Draft

**Input**: APEX Intent IMC-65 (Jira): "import_artifacts verifies new connector modules with new
passwords and keystores", raised from IMC-51. Preliminary risk class: high (handling of secrets, and
a loosened check that protects a write tool).

## Context

**What was observed** (2026-12-22, release 0.11.2, INUBIT 8.1.17, development server): an import of
hand-authored workflows with new connector modules landed on the server, but `import_artifacts`
answered `VERIFY_MISMATCH` and rolled back. INUBIT itself had changed the new modules while it
imported them. The verify report shows, for the new modules:

| # | File | Sent | Re-exported | Verifies today |
|---|---|---|---|---|
| O1 | `index.xml` of a connector module | no `<WorkflowName>` | `<WorkflowName>` with the name of the workflow in the same import that uses the module | no |
| O2 | `module.xml` | `<Property name="N" type="Password">` with a plain value | the same property with the placeholder `${secret:N}` and an added `encrypted="true"` | no, because of the added attribute |
| O3 | `module.xml` | `<Property name="N" type="KeyStore">` with an embedded keystore | the same property with the placeholder `${secret:N}`, no added attribute | yes |

O1 was also seen on 2026-12-16 with a connector of another type. The last column was checked on
2026-12-24 by running the comparison of release 0.11.2 on minimal files. Every observed module with
a keystore also had a password, so O2 made all of them fail.

**The observed import was a retry.** An import four minutes earlier had failed and had left most of
the new modules on the server. The backup taken before the observed import (read on 2026-12-24)
settles which case each observation covers:

| Case | O1 | O2 and O3 |
|---|---|---|
| Module not on the server before the import | seen in the observed import (two connector modules) and on 2026-12-16 | seen in the backup: the modules that the earlier import had created already carry the placeholder and `encrypted="true"` |
| Module left on the server by the earlier failed import, workspace file unchanged | seen in the observed import | seen in the observed import (all modules with key material) |

So both cases are backed. In the second one the server already has `<WorkflowName>` and
`encrypted="true"`, and the hand-authored file still lacks them. One of these modules came back with
the name of another workflow than before the import: the one that used it in the observed import.

In the observed import the workflow was sent together with its modules. A retry in which the workflow
is identical on the server, so that only the modules are sent, was not observed (see Assumptions).

**Why it matters**: someone who authors connector modules as files cannot bring them onto a
development server. Writing `<WorkflowName>` into the file by hand works around O1. There is no
work-around for O2: a new module cannot use a `${secret:…}` placeholder, since the server has no
value for it yet.

**A second problem in the same place**: the verify report prints the sent file as it is. The report
of the observed import therefore holds the sent passwords and keystores in plain text.

**Terms used below**

- **New module**: a module of the change set that is new in the workspace: the workspace has no
  exported state of it. It may be on the target server already, for example because a failed import
  left it there; `docs/tools.md` calls this "new, but on the node already".
- **Exported module**: a module of the change set whose exported state the workspace has.
- **Workflow of the import**: a new or changed workflow of the requested scope, whether it is sent or
  listed in `identical` because the server has it with the same content already. A workflow listed in
  `notImported` is none.
- **Secret position**: a place in a workflow or module file whose value an export replaces by a
  `${secret:…}` placeholder today. A property counts as a secret position on both sides of the
  comparison if it is one on either side. If the property refers to a document in a file of its own
  (`@file:`), the content of that document counts as a value at this position.
- **Accepted change**: a difference between the sent and the re-exported file that INUBIT causes and
  that the verification does not count.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - A new connector module without its workflow name verifies (Priority: P1)

A developer writes a workflow and its connector modules as files and imports them with
`import_artifacts`. The files do not name the workflow in the modules' `index.xml`. INUBIT adds the
name. The import verifies.

**Why this priority**: it affects every new connector module, with or without key material.

**Independent Test**: import a workflow with one new connector module sent without
`<WorkflowName>`; the re-export shows the name of that workflow. The outcome is `EXECUTED`.

**Acceptance Scenarios**:

1. **Given** a new connector module sent without `<WorkflowName>` and a workflow of the import that
   uses it, **When** the re-export shows `<WorkflowName>` with the name of that workflow,
   **Then** the import verifies and nothing is rolled back.
2. **Given** the same import, **When** the re-export shows a name that is not that of a workflow of the
   import, or that of a workflow of the import that does not use the module, **Then** the import
   fails as described in FR-012.
3. **Given** a new connector module sent with `<WorkflowName>`, also with an empty one, **When** the
   re-export shows another name or none, **Then** the import fails as described in FR-012.
4. **Given** an exported module, **When** the re-export shows a `<WorkflowName>` that the sent file
   lacks, **Then** the import fails as described in FR-012, as today.
5. **Given** a retry in which the workflow is identical on the server and therefore not sent, while
   its new connector modules are sent without `<WorkflowName>`, **When** the re-export shows the name
   of that workflow, **Then** the import verifies.

---

### User Story 2 - A new module with new passwords and keystores verifies (Priority: P1)

A developer imports a new connector module whose file carries demo passwords and an embedded demo
keystore. INUBIT stores them encrypted, and the re-export shows placeholders. The import verifies in
one call.

**Why this priority**: there is no work-around for it, and it blocks the import of modules with key
material.

**Independent Test**: import a new module with one plain password and one embedded keystore, both
generated for the test; the re-export shows both placeholders and `encrypted="true"` on the password.
The outcome is `EXECUTED`.

**Acceptance Scenarios**:

1. **Given** a new module with a plain `type="Password"` value and no `encrypted` attribute, **When**
   the re-export shows that property with its placeholder and `encrypted="true"`, **Then** the import
   verifies.
2. **Given** a new module with an embedded `type="KeyStore"` value, **When** the re-export shows that
   property with its placeholder, **Then** the import verifies.
3. **Given** a new connector module that has all three changes O1, O2 and O3, **When** it is imported
   together with its workflow, **Then** the import verifies in one call.
4. **Given** a successful import of such a module, **When** the call ends, **Then** the workspace
   files hold the server's rendering (placeholders, `encrypted="true"`, `<WorkflowName>`), as after
   every import today.
5. **Given** a failed import that left the new modules on the server, **When** the developer corrects
   the cause and imports the same hand-authored files again, without an export in between, **Then**
   the changes O1, O2 and O3 are accepted for these modules too and the import verifies, whether the
   workflow is sent again or is identical on the server and not sent.
6. **Given** an exported module, **When** its password is sent in plain text without `encrypted` and
   the re-export shows the placeholder and an added `encrypted="true"`, **Then** the import fails as
   described in FR-012, as today.

---

### User Story 3 - A real difference still fails and rolls back (Priority: P1)

The operator relies on the verification to notice an import that did not land as sent. Accepting
INUBIT's own changes does not hide anything else.

**Why this priority**: the verification is the safety net of a write tool; loosening it further than
needed is the main risk of this feature.

**Independent Test**: start from the accepted import of User Story 2 and change exactly one thing in
the re-export per test; every test ends as described in FR-012.

**Acceptance Scenarios**:

1. **Given** an import with all accepted changes, **When** the re-export also lacks a property that
   was sent, has a property that was not sent, or shows another plain value, **Then** the import
   fails as described in FR-012.
2. **Given** a sent password or keystore, **When** the re-export lacks that property, shows it empty,
   or shows it with another `type`, **Then** the import fails as described in FR-012.
3. **Given** a sent property that is not of `type="Password"`, or a password that was sent empty,
   **When** the re-export shows an added `encrypted` attribute on it, **Then** the import fails as
   described in FR-012.
4. **Given** a sent password, **When** the re-export shows `encrypted` with a value other than
   `true`, or a further added attribute, **Then** the import fails as described in FR-012.
5. **Given** a module left on the server by a failed import and imported again (User Story 2,
   scenario 5), **When** the re-export differs in anything else, **Then** the import fails as
   described in FR-012 and the module is restored to its state before the call.

---

### User Story 4 - A verify report shows no secrets (Priority: P2)

The verification fails for a module with new key material. The operator opens the verify report, sees
where the files differ, and can pass the report on: it holds no password and no keystore.

**Why this priority**: reports are read by people and by the model. It is not needed for a successful
import, but the leak exists today.

**Independent Test**: import a new module with a password and a keystore and let a plain property
differ; search the report for both secret values and for the name of the differing property.

**Acceptance Scenarios**:

1. **Given** a failed verification of a file with plain secret values, **When** the report is
   written, **Then** it contains none of these values and shows a placeholder at each secret position
   it prints.
2. **Given** the same report, **Then** it still names the file and shows the differing lines,
   including the name of each differing property.
3. **Given** a re-export that shows a value in plain text at a position that is secret in the sent
   file (for example because the property came back with another `type`), **When** the report is
   written, **Then** the value is not in it, whether the file sent that value, another one or a
   `${secret:…}` placeholder.
4. **Given** a sent or re-exported workflow or module file whose secret positions cannot be
   determined, **When** the report is written, **Then** it names the file and says that its content
   is left out, and contains none of the file's content, from neither side.
5. **Given** a password whose value is a short or common text, such as `true` or the name of its own
   property, **When** the report is written, **Then** the value is masked at its secret position, and
   element names, property names and equal plain values elsewhere stay readable.
6. **Given** an embedded keystore that spans several lines, **When** the report is written, **Then**
   none of its lines is in the report.
7. **Given** a password of eight or more characters that also stands inside a plain property of the
   same file, there with XML escapes, **When** the report is written, **Then** it is masked there too.
8. **Given** a sent secret value and a re-export that shows another plain value or an empty one at
   that position, **When** the report is written, **Then** it names the property and says that its
   value differs, without showing either value.
9. **Given** a sent plain password whose re-export shows the placeholder, and another difference in
   the same file, **When** the report is written, **Then** it does not say that the value of the
   password differs.
10. **Given** a sent module file whose secret position refers to a document in a file of its own
    (`@file:`), **When** the verification fails, **Then** the report names the document's file, says
    that its content is left out, and contains none of its content.

### Edge Cases

- **Several new connector modules in one import**: each is compared with the workflow that uses that
  module.
- **A connector module used by two workflows of the import**: INUBIT refuses it today; this feature
  does not change that. If such an import is reported as landed, `<WorkflowName>` is accepted when it
  names one of the workflows that use the module.
- **Import of a new module alone, without a workflow** (scope `modules`): there is no workflow of the
  import, so an added `<WorkflowName>` is a mismatch, also when a workflow on the server uses the
  module.
- **A retry in which the workflow and some of its modules are identical on the server**: what is
  identical is not sent and not verified, as today. The modules that are sent are compared with the
  workflow of the import that uses them (User Story 1, scenario 5).
- **A secret position that refers to a document in a file of its own** (`@file:`): an import accepts
  such a file today. The reference is no plain value, so a placeholder in the re-export stays a
  mismatch, as today; the report leaves the document's content out.
- **A new module left on the server by an earlier failed import** (listed in `createdNotRemoved`):
  the accepted changes apply, because the module is still new in the workspace (User Story 2,
  scenario 5). No export is needed before the retry, as `docs/tools.md` says today.
- **The scope is exported after a failed import**: the modules then have an exported state, and their
  files hold the server's rendering. The accepted changes no longer apply and are not needed.
- **A sent empty `<WorkflowName/>`**: it counts as a sent value, so a name in the re-export is a
  mismatch, as today.
- **A wrong secret value on the server**: cannot be noticed, because a re-export never shows the
  value. The documentation says so (FR-010).
- **Import without a readable StartCLI protocol, or after a timeout** (feature 028): decided by the
  same verification, so the accepted changes and the report rule apply there too. A difference is
  reported there with the failure code of feature 028 (`IMPORT_FAILED`), as today.
- **Rollback**: it compares two states of the server with each other, so there is nothing to accept.
  Modules that were on the server before the call are restored, also those left by an earlier failed
  import; modules the call created stay and are listed, as today.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The verification of an import MUST accept a `<WorkflowName>` in the re-exported
  `index.xml` of a new module when the sent file has none and the name is that of a workflow of the
  import that uses the module, whether that workflow is sent or listed in `identical`.
- **FR-002**: The verification MUST accept an added `encrypted="true"` on a property of a new
  module's `module.xml` when the property was sent with `type="Password"`, a non-empty plain value
  and no `encrypted` attribute, and the re-export shows its placeholder.
- **FR-003**: The verification MUST accept the placeholder in place of an embedded value of a
  `type="KeyStore"` property of a new module. This is expected to hold already; a test MUST settle it
  before any change is made for it.
- **FR-004**: FR-001, FR-002 and, only if its test fails today, FR-003 MUST be the only accepted
  changes this feature adds. Every other difference that is a mismatch today MUST stay one, with the
  same outcome and rollback.
- **FR-005**: The accepted changes MUST apply only to new modules and only to the verification of an
  import. The preview, the confirmation code, the conflict check, the change detection,
  `check_artifacts`, `deploy_release`, `set_active`, `restore_backup`, the rollback rules and the
  verification of a rollback MUST accept no more than before.
- **FR-006**: Each accepted change MUST have a test that is built from the observed re-export
  (Context, O1 to O3), once for a module that is not on the server and once for a module that a
  failed import left there. The retry with a workflow that is identical and not sent (User Story 1,
  scenario 5) MUST have a test as well. Each mismatch named in User Stories 1 to 3 and each scenario
  of User Story 4 MUST have a test of its own.
- **FR-007**: A verify report MUST NOT show the value at any secret position, on the sent side or on
  the server side, whether or not the value was sent. It MUST show a placeholder there instead. If
  the re-export shows something other than the placeholder at such a position (a plain or an empty
  value) and it is not what was sent, the report MUST name the property and say that its value
  differs. A sent value whose re-export shows the placeholder MUST NOT be reported as different,
  because the two cannot be compared. The content of a document that a secret position refers to
  (`@file:`) MUST be left out; the report names the document's file and says so.
- **FR-008**: A verify report MUST still name each differing file and show its differing lines.
  Element names, attribute names and the values of the attributes `name` and `type` MUST stay
  readable, also when they equal a secret value.
- **FR-009**: If the secret positions of a sent or re-exported workflow or module file cannot be
  determined, the report MUST name the file, state that its content is left out, and contain nothing
  of its content from either side.
- **FR-010**: The user documentation of `import_artifacts` MUST list the accepted changes and say that
  they also hold for a retry with the same files, without an export in between. It MUST state that
  the verification cannot compare a password or keystore value because a re-export never shows it,
  and that verify reports show placeholders instead of secrets.
- **FR-011**: Tests and fixtures MUST use only key material and passwords generated for the tests, and
  MUST NOT contain names or values of a real installation.
- **FR-012**: An import whose verification finds a difference MUST end as today: `outcome` `FAILED`
  with the failure `VERIFY_MISMATCH` at step `verify` (with the failure code of feature 028 when the
  protocol is missing or the call timed out). Artifacts that were on the server before the call are
  restored. Artifacts the call created stay and are listed in `createdNotRemoved`; when the call
  only created artifacts, `rollback` is `NOT_NEEDED`.
- **FR-013**: A secret value of eight or more characters from a secret position of either side MUST
  also be masked wherever else it occurs in the report, outside the places that FR-008 keeps
  readable. It MUST be found with XML escapes and with other line breaks or white space inside. A
  shorter value is masked at its secret positions only, since short texts occur elsewhere by chance
  and masking them there would point to the secret.

### Key Entities

- **Accepted change**: one entry of a closed list: where it applies, what was sent, what the
  re-export shows, and the observation that backs it.
- **Verify report**: the file `.reports/verify-<auditId>.diff` that shows the differences of a failed
  verification of `import_artifacts`, `set_active` or `restore_backup`.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: An import of a workflow with new connector modules that carry new passwords and
  keystores succeeds in one call, without a change to the files for the differences O1 to O3 and
  without a manual step on the server. The differences listed under Non-Goals are excluded.
- **SC-002**: 100% of the mismatch cases named in User Stories 1 to 3 end as described in FR-012.
- **SC-003**: Verify reports show 0 values at secret positions of either side, sent or not, and 0
  copies that FR-013 covers. In every report the differing file can be named from the report alone,
  and the differing property too, except where FR-009 leaves the content out.
- **SC-004**: All existing tests of the import, restore, activation and deployment tools pass
  unchanged, except tests that assert plain secret values in a verify report.
- **SC-005** (in use, after the release): the module set that is blocked today (named on IMC-65)
  imports with the released version, without a work-around for O1 to O3 in its files and without a
  manual step for its keys. This holds for a first import and for a retry after a failed one.

## Assumptions

- The observations come from INUBIT 8.1.17. No live check on another version is part of this feature;
  on a version that changes a module differently, the import still fails safe with a mismatch.
- INUBIT adds `encrypted="true"` to every plain password of a new module in the same way; it was seen
  on two different password properties.
- The module set of SC-005 has neither of the two differences that the Non-Goals keep as a mismatch:
  its authored files, read on 2026-12-24, contain no Web Services Connector and no empty
  `<Variables>` with a line break.
- The limit of eight characters in FR-013 is a choice of this spec, not an observation. If
  planning shows that another limit is needed, the spec is changed first.
- `set_active` and `restore_backup` share the verification of `import_artifacts`. The report rule
  (FR-007 to FR-009 and FR-013) therefore covers them as well; no separate behaviour is specified for
  them.
- A retry in which the workflow is identical on the server and not sent was not observed. It follows
  from the documented rule for artifacts that are "new, but on the node already". The accepted change
  is the observed one (O1) with the same check of the name. If INUBIT behaves differently there, for
  example names another workflow, the import still fails safe with a mismatch.
- SC-005 needs a release, which the owner decides, and an approved import in the other project. It is
  checked when the Intent is observed, not as part of the implementation.

## Non-Goals

- Key material in repository files stays refused.
- Creating diagram groups or new `.properties` repository files.
- A `check_artifacts` finding for a connector used by several workflows.
- The address that INUBIT writes into Web Services Connectors (`ServerName`, `soap:address` in
  `WsdlData.wsdl`) stays a mismatch.
- The accepted changes for exported modules: not observed, so not accepted.
- An empty `<Variables>` element of a workflow that is sent with a line break inside and comes back
  self-closed stays a mismatch. The observed report shows it once; writing the element without
  content avoids it.
- The verify report of `deploy_release`: it compares the release, which is itself read from an export
  with placeholders, with an export of the target. No hand-authored file with plain secrets is
  involved.
- Removing secrets from verify reports that older versions wrote.
