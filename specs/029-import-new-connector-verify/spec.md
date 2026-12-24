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

**Why it matters**: someone who authors connector modules as files cannot bring them onto a
development server. Writing `<WorkflowName>` into the file by hand works around O1. There is no
work-around for O2: a new module cannot use a `${secret:…}` placeholder, since the server has no
value for it yet.

**A second problem in the same place**: the verify report prints the sent file as it is. The report
of the observed import therefore holds the sent passwords and keystores in plain text.

**Terms used below**

- **New module**: a module of the change set that does not exist on the target server before the
  import.
- **Secret position**: a place in a workflow or module file whose value an export replaces by a
  `${secret:…}` placeholder today.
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

1. **Given** a new connector module sent without `<WorkflowName>` and a workflow in the same import
   that uses it, **When** the re-export shows `<WorkflowName>` with the name of that workflow,
   **Then** the import verifies and nothing is rolled back.
2. **Given** the same import, **When** the re-export shows the name of a workflow that is not in the
   import, or of one in the import that does not use the module, **Then** the outcome is
   `VERIFY_MISMATCH` and the rollback runs.
3. **Given** a new connector module sent with `<WorkflowName>`, **When** the re-export shows another
   name or none, **Then** the outcome is `VERIFY_MISMATCH` and the rollback runs.
4. **Given** a module that already exists on the server, **When** the re-export shows a
   `<WorkflowName>` that the sent file lacks, **Then** the outcome is `VERIFY_MISMATCH`, as today.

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

---

### User Story 3 - A real difference still fails and rolls back (Priority: P1)

The operator relies on the verification to notice an import that did not land as sent. Accepting
INUBIT's own changes does not hide anything else.

**Why this priority**: the verification is the safety net of a write tool; loosening it further than
needed is the main risk of this feature.

**Independent Test**: start from the accepted import of User Story 2 and change exactly one thing in
the re-export per test; every test ends in `VERIFY_MISMATCH` with a rollback.

**Acceptance Scenarios**:

1. **Given** an import with all accepted changes, **When** the re-export also lacks a property that
   was sent, has a property that was not sent, or shows another plain value, **Then** the outcome is
   `VERIFY_MISMATCH` and the rollback runs.
2. **Given** a sent password or keystore, **When** the re-export lacks that property, shows it empty,
   or shows it with another `type`, **Then** the outcome is `VERIFY_MISMATCH` and the rollback runs.
3. **Given** a sent property that is not of `type="Password"`, or a password that was sent empty,
   **When** the re-export shows an added `encrypted` attribute on it, **Then** the outcome is
   `VERIFY_MISMATCH` and the rollback runs.
4. **Given** a sent password, **When** the re-export shows `encrypted` with a value other than
   `true`, or a further added attribute, **Then** the outcome is `VERIFY_MISMATCH` and the rollback
   runs.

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
3. **Given** a re-export that shows a sent secret value in plain text (for example because the
   property came back with another `type`), **When** the report is written, **Then** the value is not
   in it either.
4. **Given** a sent workflow or module file whose secret positions cannot be determined, **When** the
   report is written, **Then** it names the file and says that its content is left out, and contains
   none of the file's content.

### Edge Cases

- **Several new connector modules in one import**: each is compared with the workflow that uses that
  module.
- **A connector module used by two workflows of the import**: INUBIT refuses it today; this feature
  does not change that. If such an import is reported as landed, `<WorkflowName>` is accepted when it
  names one of the workflows that use the module.
- **Import of a new module alone, without a workflow**: no workflow in the import uses it, so an
  added `<WorkflowName>` is a mismatch.
- **A new module left on the server by an earlier failed import** (listed as "created and not
  removed"): it is no longer new, so the accepted changes O1 and O2 do not apply. The operator exports
  the scope first, as the documentation of the conflict check says today.
- **A wrong secret value on the server**: cannot be noticed, because a re-export never shows the
  value. The documentation says so (FR-010).
- **Import without a readable StartCLI protocol, or after a timeout** (feature 028): decided by the
  same verification, so the accepted changes and the report rule apply there too.
- **Rollback**: it restores only modules that existed before, so O1 and O2 never apply to it. New
  modules stay on the server and are listed, as today.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The verification of an import MUST accept a `<WorkflowName>` in the re-exported
  `index.xml` of a new module when the sent file has none and the name is that of a workflow in the
  same import that uses the module.
- **FR-002**: The verification MUST accept an added `encrypted="true"` on a property of a new
  module's `module.xml` when the property was sent with `type="Password"`, a non-empty plain value
  and no `encrypted` attribute, and the re-export shows its placeholder.
- **FR-003**: The verification MUST accept the placeholder in place of an embedded value of a
  `type="KeyStore"` property of a new module. This is expected to hold already; a test MUST settle it
  before any change is made for it.
- **FR-004**: FR-001 and FR-002 MUST be the only accepted changes this feature adds. Every other
  difference that is a mismatch today MUST stay one, with the same outcome and rollback.
- **FR-005**: The accepted changes of FR-001 and FR-002 MUST apply only to the verification of an
  import and of its rollback. The preview, the confirmation code, the conflict check, the change
  detection, `check_artifacts`, `deploy_release` and the rollback rules MUST behave as before.
- **FR-006**: Each accepted change MUST have a test that is built from the observed re-export
  (Context, O1 to O3), and each mismatch named in User Stories 1 and 3 MUST have a test of its own.
- **FR-007**: A verify report MUST NOT contain, on the sent side or on the server side, any value that
  the sent file holds at a secret position. The report MUST show the placeholder there instead.
- **FR-008**: A verify report MUST still name each differing file and show its differing lines with
  the names of the properties concerned.
- **FR-009**: If the secret positions of a sent workflow or module file cannot be determined, the
  report MUST name the file, state that its content is left out, and contain none of it.
- **FR-010**: The user documentation of `import_artifacts` MUST list the accepted changes, MUST state
  that the verification cannot compare a password or keystore value because a re-export never shows
  it, and MUST state that verify reports show placeholders instead of secrets.
- **FR-011**: Tests and fixtures MUST use only key material and passwords generated for the tests, and
  MUST NOT contain names or values of a real installation.

### Key Entities

- **Accepted change**: one entry of a closed list: where it applies, what was sent, what the
  re-export shows, and the observation that backs it.
- **Verify report**: the file under `.reports/` that shows the differences of a failed verification.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: An import of a workflow with new connector modules that carry new passwords and
  keystores succeeds in one call, without changing the files for INUBIT's sake and without a manual
  step on the server.
- **SC-002**: 100% of the mismatch cases named in User Stories 1 and 3 end in `VERIFY_MISMATCH` and a
  rollback.
- **SC-003**: Verify reports contain 0 of the sent password and keystore values, and in every report
  the differing file and property can be named from the report alone.
- **SC-004**: All existing tests of the import, restore, activation and deployment tools pass
  unchanged, except tests that assert plain secret values in a verify report.
- **SC-005** (in use, after the release): the module set that is blocked today (named on IMC-65)
  imports with the released version, without a work-around in its files and without a manual step for
  its keys.

## Assumptions

- The observations come from INUBIT 8.1.17. No live check on another version is part of this feature;
  on a version that changes a module differently, the import still fails safe with a mismatch.
- INUBIT adds `encrypted="true"` to every plain password of a new module in the same way; it was seen
  on two different password properties.
- `set_active` and `restore_backup` share the verification of `import_artifacts`. The report rule
  (FR-007 to FR-009) therefore covers them as well; no separate behaviour is specified for them.
- SC-005 needs a release, which the owner decides, and an approved import in the other project. It is
  checked when the Intent is observed, not as part of the implementation.

## Non-Goals

- Key material in repository files stays refused.
- Creating diagram groups or new `.properties` repository files.
- A `check_artifacts` finding for a connector used by several workflows.
- The address that INUBIT writes into Web Services Connectors (`ServerName`, `soap:address` in
  `WsdlData.wsdl`) stays a mismatch.
- The accepted changes for modules that already exist on the server: not observed, so not accepted.
- An empty `<Variables>` element of a workflow that is sent with a line break inside and comes back
  self-closed stays a mismatch. The observed report shows it once; writing the element without
  content avoids it.
- Removing secrets from verify reports that older versions wrote.
