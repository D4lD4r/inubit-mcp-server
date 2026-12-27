# Tasks: Full Coverage of the StartCLI and REST Interfaces

**Input**: Design documents from `specs/022-full-interface-coverage/`: spec, plan, research
D-1…D-34 and L-1…L-36, `live-checks.md`, data-model, `contracts/mcp-tools-delta.md`,
`contracts/configuration-delta.md`, `contracts/coverage-list.md`, quickstart, reviews/.

## Conventions

**Tests**: mandatory (constitution Principle III, TDD). Each implementation task starts with the
failing tests it names, observed to fail, and is done when they pass and the build is green.

- No offline test contacts INUBIT. StartCLI runs are replayed by `ScriptedProcessLauncher` /
  `FakeProcessLauncher`; session runs use scripted stdin/stdout pairs; REST runs use WireMock
  (`RestFixtures`).
- Contract tests run against recorded, neutralized fixtures under
  `src/test/resources/fixtures/{v8_1,v9_0}/{cli,rest}/admin-*`. Every 9.0 case has a `.origin`
  and is listed in the `V90Cases` catalogue.

**Build**:
- `mvn -o -q clean verify -DargLine=-Djava.io.tmpdir=/private/tmp/inubit-022-tmp`: tmpdir outside
  the checkout; never two builds in parallel.
- Python: `python3 -I -m unittest discover -s tools/tests`.
- Paths are relative to `src/main/java/de/dadecker/inubit/mcp/` (main) and
  `src/test/java/de/dadecker/inubit/mcp/` (test), unless they start with `src/`, `docs/`,
  `specs/`, `tools/`, `pom.xml`, `README.md`, `SECURITY.md` or `CHANGELOG.md`.

**Secrets (SC-005, Principle II)**: every task that adds a message, warning, result field, log
line, audit record, argv or session line runs a "leak check" with `testing/TestSecrets`. The
check asserts that none of these appears there:
- a configured password;
- a secret-entry value;
- a planted secret value in the INUBIT answer (configuration leaf, module property, `encrypted`
  value, key material, user e-mail in a listing);
- upload content.

**Customer-neutral**: only fictitious names (`acme`, `globex`, `test`, `prod`, `node1`, `node2`,
`*.example.test`) in code, tests, fixtures and docs. No customer or host name in commits or PR
texts. The pre-commit hook blocks customer identifiers; never commit with `--no-verify`.

**Version state** (D-2, D-26): every new coverage row starts `planned` for 8.1 and 9.0, or
`undocumented` where the vendor does not document it. Every new capability is `UNSUPPORTED` with
the note "not yet verified" in `CapabilityMatrix.production()`.
- A row flips to `reachable` only in the commit that adds its neutralized recording, together with
  its contract test.
- Offline tests that need an admitted node use a test coverage file and the non-production
  `CapabilityMatrix` constructor, never the production declarations.

**Gates**:
- **[OWNER]**: needs the owner's decision or review (for example of a neutralized fixture diff)
  before it is done.
- **[LIVE]**: runs against a real INUBIT server.
  - Only non-production test servers.
  - Executed by the operator, or by the agent only after the operator approved that concrete
    action in the chat: server, command, private output folder.
  - **[LIVE-W]** changes the server and needs an approval per command (FR-026).
  - Raw outputs stay in a private directory outside every repository; only neutralized fixtures
    enter the repository.
- **[BLOCKED: Tnnn]**: cannot start before task Tnnn is done.

The implementer stops at a gate and reports what is needed.

**Increments and PRs** (D-27, FR-004): each story phase ends with a PR from this branch to `main`.
- The PR text is short, in English, with no customer name and no AI hint.
- The PR is merged after green CI, then this branch is rebased onto `main` before the next phase.
- Phases 1 and 2 ship with the US1 PR.
- Feature 021 must be merged first.

**Mandates** (plan.md "Mandates"): from Phase 7 on, a PR is one mandate, not one story. A = T067–T074,
B = T075–T078a, C = T079–T081c, D = T082–T086, E = T087–T091 (with T087a, the former T093), F = T092–T098b, G = T099–T100c,
H = T101–T102b, I = T054a, T066a, T103, T103b–T103d, J = T103a, T046b, T046c, T104–T107. The tasks T067–T102 were
rewritten and renumbered on 2026-12-22 for the revised spec of US5 to US7; earlier reviews use the old
numbers.

**Recipes** (from Phase 7 on; a task that names a recipe changes all its files):
- **Port recipe**: the port in `domain/port/`, `domain/port/Gateway.java`, `adapter/PortSet.java` (with a
  refusing default for port sets without the adapter), `domain/port/GatewayFactory.java`,
  `adapter/AdapterGatewayFactory.java`, `adapter/V81PortSet.java`, `adapter/V81Gateway.java`,
  `adapter/RefusingPorts.java`, `adapter/StaleReportingPorts.java`, `adapter/cli/v61/V61PortSet.java`,
  `adapter/cli/v74/V74PortSet.java`, `Wiring.java`; tests `WiringAuditTest`, `StaleReportingPortsTest`,
  `RefusingPortsTest`, `AdapterGatewayFactoryTest`, `domain/port/PortsTest`. INUBIT 6.1 and 7.4 get the refusing
  default.
- **Capability recipe**: `domain/model/Capability.java`, `domain/model/CapabilityMatrix.java` ("not yet
  verified"), `application/NodeOverview.java`, `application/VersionGate.java` (the way out in a refusal),
  `config/ConfigSummary.java`, `list_nodes.output.json`; tests `CapabilityMatrixTest`, `ListNodesToolTest`,
  `domain/model/WritePermitTest` (the exact list of write capabilities), `CapabilityExtensionTest`,
  `VersionGateTest`, `VersionLineRegressionTest`, `V74RefusalTest`, `ConfigSummaryTest`, `MainTest`. A capability
  whose state changes later (delivery, 9.0) changes the same tests.
- **Tool recipe**: `src/main/resources/schemas/<tool>.{input,output}.json`, `ToolHints.destructive`,
  `application/ActionCatalog.java`, `Wiring.java`; tests `ToolHintsTest`, `ToolAnnouncementTest`,
  `SchemaResourcesTest`, `InterfaceCoverageCheckTest`, `application/WriteRaceToolsTest`,
  `application/ChangeToolsProductionRefusalTest` (write off, production, area off per action: FR-014,
  FR-015, SC-003, SC-004); a new tool also changes the fixed counts and lists: `architecture/TemplateGrammarTest`
  (number of schema files), `MainTest`, `mcp/ProcessControlToolsTest`, `mcp/TerminologyRenderingTest`, and the
  number of tools in `docs/tools.md` with its seven tests `config/ServerLogDocsTest`, `config/QueueEntryDocsTest`,
  `config/NodeToolsDocsTest`, `mcp/tools/ArchiveToolReferenceTest`, `mcp/tools/DevelopmentToolsReferenceTest`,
  `mcp/tools/KnowledgeToolsReferenceTest`, `mcp/tools/ArtifactToolsReferenceTest`; test doubles go to
  `application/Fake*.java`; description, typed input and result shape as in `contracts/` (FR-007).
- **Refusal rule** (D-29; T071, T080, T083, T088, T095, T100, T102a): the adapter or runner turns the refusal texts its live
  set recorded into `InubitRefusal`; any other error text stays `UNEXPECTED_RESPONSE`. A runner that adds the node to an
  error (`failed(e.error())`) keeps the type: it uses `InubitRefusal.withNode`, never a new `ToolErrorException`. One test
  per text calls the port method and checks the type `InubitRefusal`, the node and the masked text.
- **Delivery recipe**: the contract test on the recorded fixtures; their description in
  `src/test/resources/fixtures/v8_1/cli/README.md` (9.0: `fixtures/v9_0/README.md` and `NOT_RECORDABLE.txt`); the rows of
  `src/main/resources/coverage/interface-coverage.tsv` to `reachable` (FR-025), `covered` or `excluded`, with
  `waits` where a row stays `planned`; `docs/interface-coverage.md` (generated); `CapabilityMatrix`;
  `docs/tools.md`, `docs/setup.md`, `docs/research/inubit-interfaces.md`, `docs/backlog.md` (feature 022
  entry), `CHANGELOG.md`; the validation record of `quickstart.md`; `reviews/implementation.md`.

**Reviews**: each task goes through the implementer → reviewer loop
(`d4ld4r-speckit-duo:implement`). After each phase there is a code review of the phase diff.
Findings and decisions go to `specs/022-full-interface-coverage/reviews/implementation.md`.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [X] T001 Baseline and record, in this order:
  1. Confirm feature 021 is merged into `main` and this branch is rebased onto it.
  2. Run `mvn -o -q clean verify` with the tmpdir above, plus the Python tests: green.
  3. Create `specs/022-full-interface-coverage/reviews/implementation.md`.
  4. Note there the test count, the exact tool list of `ToolAnnouncementTest` (SC-009 reference)
     and the three plan defaults in force unless the owner overrides them:
     - US5 as rewritten;
     - `get_server_settings` as its own tool;
     - version deletions offered.
- [X] T002 [P] Fixture layout (D-26): add an "Administration cases (feature 022)" section to
  `src/test/resources/fixtures/v8_1/cli/README.md` and `src/test/resources/fixtures/v9_0/README.md`.
  - Case names: `admin-<entry-slug>[-<variant>]`.
  - CLI cases: `.stdout`/`.stderr`/`.exit`; session cases also `.stdin` (with the password line
    replaced by `<password>`).
  - REST cases: `.http` + body.
  - 9.0 `.origin` formats: `recorded <date> <version> neutralized` / `reconstructed <source>`.
  - Rule: every user, workflow, host and value is fictitious, and every secret is replaced by a
    planted test secret.
  - No case files yet.
- [X] T003 [P] Private raw-output folder rule: document in `docs/live-tests.md` (new section
  "Recording administration commands") where raw outputs of [LIVE] tasks go
  (`~/inubit-mcp-recordings/022/`, outside every repository). Also document the approval line
  format the operator writes in the chat for a [LIVE-W] command: server, command, expected
  change, how to undo it.

## Phase 2: Foundational — coverage list, REST registry, session, secret rules (blocks every story; ships with the US1 PR)

- [X] T004 `RestEndpoint` registry (D-8):
  - Create `adapter/rest/RestEndpoint.java`, an enum of method + path template for every endpoint
    the server sends today:
    - `GET /healthcheck`, `GET /ready`, `GET /system/info`, `GET /metrics`;
    - `POST /log/{name}`;
    - `GET /model/models`, `GET /model/modelByName/{name}`, `GET /model/export/{name}`;
    - plus any other found by searching for `/ibis/rest` under `adapter/`.
  - It has `path(String... params)`, which encodes each parameter with
    `InubitHttpClient.encodePathSegment`.
  - Failing test first: `adapter/rest/RestEndpointTest.java` (template filling, encoding, wrong
    parameter count throws).
- [X] T005 Move every REST adapter to `RestEndpoint` (after T004; no behaviour change):
  - Files: `adapter/rest/v81/*Adapter.java`, `V81MaintenanceProbe.java`,
    `V81VersionDetector.java`, `LogEndpoint.java`, `adapter/V81InventoryAdapter.java`.
  - `InubitHttpClient.get/post` accept a `RestEndpoint` plus parameters (the old string overloads
    are removed).
  - Failing test first: `architecture/RestEndpointRegistryTest.java` scans the compiled classes
    and fails when a class other than `RestEndpoint` holds the constant `/ibis/rest`.
  - Done when all existing REST tests are green unchanged.
- [X] T006 Coverage domain (D-2, data-model "Coverage"):
  - `domain/model/CoverageEntry.java`;
  - `domain/model/CoverageState.java`: sealed, with `Reachable(tool, action)`, `Covered(tool)`,
    `Planned`, `Undocumented`, `Excluded(reason)`;
  - `domain/model/InterfaceCoverage.java` with `entries()`, `state(channel, entry, line)` and
    `offered(Set<CoverageKey>, line)` (true only when every given entry is `Reachable` for that
    line; callers pass the entries of a concrete call or part, D-2);
  - a loader that parses the TSV format of `contracts/coverage-list.md`: comment lines,
    `delivered-stories`, the header `channel entry kind area story v8_1 v9_0 waits`.
  - Loading fails on a duplicate (`channel`, `entry`), a missing version state, an unknown state
    word, a reason over 120 characters, `planned` without `story`, an unknown `waits` value, a
    `waits` value other than `-` on a row not `planned` or on a row of a story not yet delivered,
    and a `planned` row of a delivered story with `waits` = `-`; `waits` items are joined by `+`
    (`L-1+9.0-pin`) (data-model `CoverageEntry`).
  - Failing tests first: `domain/model/InterfaceCoverageTest.java`, one test per failure rule and
    for `offered`.
- [X] T007 Initial coverage list (after T006): `src/main/resources/coverage/interface-coverage.tsv`
  with every entry of the vendor pages "Command Line Interface" (with subpages) and "REST API"
  (every endpoint page) for 8.1 and 9.0.
  - **Source**: re-download the pages named in `docs/research/inubit-interfaces.md` §6 with curl
    into a private folder, and parse them with `python3 -I` from a script kept outside that
    folder.
  - **Granularity**: per `contracts/coverage-list.md`.
  - **Rows**:
    - Entries the server sends today: `reachable:<tool>/default`. Every existing tool uses the
      action key `default` (research D-2), including `export_archives` until T044.
    - The rows of D-6: `covered:<tool>` where the tool exists today; rows whose covering tool
      belongs to a later story stay `planned` with that story (research D-6, "Covered rows before
      their tool exists").
    - The portal entries: `excluded:portal function`.
    - The exclusions of the spec Background: `lls`, cache mode, `validateMigrationBackup`,
      `--encryptString`, `processLog`, `--tagDiagram`, `--tagWorkflowGroupExclude`, `inFile`,
      `--filterProcessIds`. Each gets its reason.
    - `GET /model/nodeByName/…` on 9.0: `undocumented`.
    - Every other entry: `planned` with its story from the spec Background table.
  - Header: `delivered-stories:` empty; every row `waits` = `-`.
  - Also add `domain/model/InterfaceCoverage.production()`, which loads this resource.
  - From the T006 review: each `delivered-stories` token is checked against `US[1-7]` (failure
    with the line number, one test), and `failsOnAnUnknownChannelKindAreaStoryOrAnEmptyEntry` in
    `InterfaceCoverageTest` asserts the expected message part per case (`channel`, `kind`,
    `area`, `story`, `entry`).
  - Failing test first: `InterfaceCoverageResourceTest` asserts that the file loads, has at least
    one row per area A–E, has no `planned` row without a story, and that `lls` is excluded.
- [X] T008 Coverage checks (FR-003; after T005, T007): `architecture/InterfaceCoverageCheckTest.java`
  implements checks 1–5 of `contracts/coverage-list.md`. Check 6 is added in T010.
  - Checks 1–3 read `CliCommand.OPTIONS`, the `CliSessionCommand` constants, `RestEndpoint.values()`
    and `TestWiring` tool handlers.
  - Check 3 applies the action-key rule: the value of `action`, `view` or `content` in the
    tool's input schema, or `default` when the schema has none of them.
  - Failing first by adding one temporary unlisted `RestEndpoint` value in the test's own fixture
    enum.
- [X] T009 Generated docs page (after T007): `domain/model/CoverageDocs.java` renders
  `docs/interface-coverage.md`:
  - a source line;
  - counts per state and version;
  - one table per area with columns entry, kind, story, 8.1, 9.0.
  - Test `mcp/InterfaceCoverageDocsTest.java` compares the file with the rendering. With
    `-Dcoverage.write=true` it rewrites the file. The failure message names that command.
  - Generate and commit the page.
- [X] T010 `ActionSpec` and the coverage gate (D-2, D-12 step 5; after T006, T008):
  - `application/ActionSpec.java`: `tool`, `action`, `Area` (`OPERATION`, `OBJECTS`, `LIBRARIES`,
    `SETTINGS`, `USERS`, `RUNTIME_DATA`, `READ`), `capability` (the tool's `Capability`, passed to
    the existing capability admission), `entries(input)` (the entries a concrete call
    sends, by variant), `parts` (per part: entries and channel, for multi-part reads),
    `declaredEntries()` (the union), `kind` (`READ`, `CHANGE`, `RUNTIME_READ`), `bulk`, `backup`,
    `restartNotice` (research D-2, "gate per call").
  - `domain/model/InterfaceCoverage.java` gains `refusal(Set<CoverageKey>, line)`, the first
    entry that is not `Reachable` with its state, for the error text.
  - `application/ActionCatalog.java`: registry by (tool, action).
  - `application/VersionGate.java`:
    - new `admitCall(String tool, NodeId, ActionSpec, Set<CoverageKey> callEntries)`: runs the
      existing capability admission, then `InterfaceCoverage.offered(callEntries)`; when not
      offered, `UNSUPPORTED_VERSION` naming the variant and "not yet verified", "not documented
      for this version" or the exclusion reason;
    - new `admitParts(String tool, NodeId, ActionSpec, Set<Part>)`: returns the admitted parts and,
      for each other part, an `UnavailablePart` with that reason or `CLI_UNAVAILABLE` (no client
      for a CLI part). It refuses only when no requested part is admitted.
  - Failing tests first: `application/VersionGateActionTest.java`:
    - `reachable`, `planned`, `excluded`, `undocumented` on 9.0; 6.1 always refused;
    - a variant refused while its sibling variant is admitted (`moduleName` vs `moduleId` on
      9.0);
    - a part not reachable → `unavailable` with "not yet verified" while the others are admitted;
    - a node without a StartCLI client → CLI parts `unavailable` with `CLI_UNAVAILABLE`, REST parts
      admitted;
    - no part admitted → refused.
  - Also add check 6 of `contracts/coverage-list.md` to `architecture/InterfaceCoverageCheckTest.java`:
    every registered `ActionSpec` declares at least one row, and every declared row exists. It
    passes with the empty catalogue and gains entries with each story. From the T008 review:
    derive the test's `ALL_STORIES` from one shared source with `CoverageEntry`'s story pattern
    (e.g. a public `CoverageEntry.STORIES`).
- [X] T011 Capability for US1 and the pattern for later stories (D-1; after T010):
  - In `domain/model/Capability.java` add `SERVER_SETTINGS` (READ, REST+CLI) with its `label()`.
  - In `CapabilityMatrix.production()`: 8.1 and 9.0 `UNSUPPORTED` + "not yet verified"; 6.1
    unsupported.
  - Add its name to `application/NodeOverview.java` and to the `CapabilityName` enum in
    `src/main/resources/schemas/list_nodes.output.json`.
  - Each later story adds its own capability the same way, in its port task (T033, T042, T058,
    T063, T071, T081, T087, T096): `USER_DIRECTORY`, `MODEL_DETAILS`, `SERVER_OPERATION`,
    `TAG_ADMINISTRATION`, `RUNTIME_TRANSFER`, `OBJECT_ADMINISTRATION` (objects and libraries),
    `SETTINGS_ADMINISTRATION`, `USER_ADMINISTRATION`. This way `list_nodes` never names a
    capability whose tool is not delivered.
  - From the T010 review (cleanup): `TestWiring` imports `ActionCatalog` instead of the fully
    qualified name; the `admitCall` refusal for a node without a known version names the action
    key as given (not capitalized), with a test for the AUTO-undetected case.
  - Failing tests first: `domain/model/CapabilityMatrixTest.java` and
    `mcp/tools/ListNodesToolTest.java` (`server_settings` in `notUsable` with "not yet verified").
- [X] T012 Version-neutral StartCLI session (D-7):
  - `adapter/cli/CliSessionCommand.java`: the 6.1 constants are kept; a builder adds commands
    with the quoting and value rules of `CliCommand` (`VALUE`, `REPOSITORY_PATH`); an allowlist
    map `SESSION_OPTIONS`, empty for 8.1/9.0 until the stories add commands.
  - `adapter/cli/CliSessionParser.java`, extracted from `adapter/cli/v61/V61SessionParser.java`:
    splits blocks by the prompt echo pattern `CLI\|[^@\s]+@\S+>`.
  - `adapter/cli/CliRunner.runSession`: usable for any version, taking a `Set<Secret>` to
    register with `SecretScrubber` before start.
  - Failing tests first:
    - `adapter/cli/CliSessionCommandTest.java`: a rejected option; quoting;
    - `adapter/cli/CliSessionParserTest.java`: blocks, missing prompt → `UNEXPECTED_RESPONSE`;
    - `adapter/cli/CliRunnerSessionTest.java`: the secret is on stdin only, never in `LaunchSpec`
      argv/env, and an echo in stdout is masked; leak check.
  - All 6.1 tests stay green; `fixtures/v6_1` unchanged.
- [X] T013 `SecretRules` extraction (D-19):
  - `domain/model/SecretRules.java` (public): `isSecretName(String)`, `isSecretPath(String)`,
    `masks(String name, Optional<String> type, boolean encrypted, String value)`. It uses the
    patterns of `adapter/archive/v81/PartnerSecretRules.java` (`SECRET_TYPE`, `SECRET_NAME`) and
    `KeyMaterial`.
  - `PartnerSecretRules` delegates to it.
  - `adapter/rest/v81/JsonLeafMasker.java` (package-private; `domain` may not use Jackson,
    `PackageBoundaryTest`) walks a Jackson tree and masks leaves by `SecretRules`,
    returning a masked copy and `maskedCount`.
  - Failing tests first: `domain/model/SecretRulesTest.java` and
    `adapter/rest/v81/JsonLeafMaskerTest.java` (nested objects, arrays, `encrypted` sibling flag, key
    material value).
  - All 018 tests stay green unchanged.

## Phase 3: User Story 1 – Read the server's state and settings (P1) 🎯 MVP

**Goal**: `get_server_settings` returns license, threads, privileged workflows, DB connection
tolerance, configuration (by section) and server time per server (US1).

**Independent test**: with recorded StartCLI outputs and REST responses, one call gives each fact
as a typed field with its source, and missing parts with their reason (US1 AS1–AS7).

- [X] T014 [LIVE] [OWNER] [US1] Read recordings for US1 and the session check (L-1, L-5, the read part
  of L-11) on the 8.1 test server:
  - a stdin session running `threads showNumberOfWorkflowThreads`,
    `privilegedWorkflows showThreadsPercentage`, `privilegedWorkflows showWorkflowList`,
    `dbconnectiontolerance show`, `date`, `license -td`, `license -ts`, `exit`;
  - the same commands each once in script mode;
  - `GET /license`;
  - `GET /configurations`.

  Record:
  - prompt and echo format;
  - whether the session needs `exit`;
  - the root key of `/configurations`.

  Neutralize into `fixtures/v8_1/cli/admin-settings-*` and `fixtures/v8_1/rest/admin-license*`,
  `admin-configurations*`, with planted secrets in at least two configuration leaves. The owner
  reviews the fixture diff. Repeat for 9.0 as T024.
- [X] T015 [P] [US1] Domain records (data-model "ServerSettings"): `domain/model/ServerSettings.java`,
  `ConfigurationView.java`, `LicenseFacts.java`, `DbConnectionTolerance.java`,
  `PrivilegedWorkflows.java` (≤ 200 names, `truncated`).
  - New `UnavailablePart` parts: `license`, `threads`, `privilegedWorkflows`,
    `dbConnectionTolerance`, `configuration`, `serverTime`.
  - The new part names (`license`, `threads`, `privilegedWorkflows`, `dbConnectionTolerance`,
    `configuration`, `serverTime`) are added to `UnavailablePart.PARTS`, which `Part` requires
    (T010 review).
  - Failing tests first: `domain/model/ServerSettingsTest.java` (bounds, parts).
- [X] T016 [US1] `adapter/rest/v81/LicenseXmlParser.java` (after T015):
  - uses `XmlSupport` hardening;
  - reads the expiry date, licensed threads and licensee (the licensed threads are used only when
    `/metrics` is not licensed; data-model `ServerSettings`);
  - the licensee is masked by `SecretRules`, and any element matching `SecretRules` is masked.
  - From the T015 review (cleanup): `UnavailablePart`'s error message says "unknown part"
    (adjust `UnavailablePartTest`), and `ServerSettings`' Javadoc gets the missing `@param` lines
    for `node`, `privilegedWorkflows` and `dbConnectionTolerance`.
  - Failing tests first: `LicenseXmlParserTest.java` with a reconstructed fixture (the real one
    after T014): DTD refused, unknown elements ignored, missing expiry → part unavailable.
- [X] T017 [US1] `adapter/rest/v81/ConfigurationJsonParser.java` (after T015):
  - accepts the root key `SeverConfiguration` and `ServerConfiguration`;
  - the section names are the top-level keys below the root;
  - a section's leaves are flattened to `{path, value | masked}` through `JsonLeafMasker`, with
    `maskedCount`;
  - output is bounded by `ResultLimiter` with `truncated`.
  - From the T013 review: one key-material rule only (FR-010): `SecretPaths.isKeyMaterial` keeps
    only its placeholder and `documentName` checks and calls `SecretRules` for the value, so
    partner masking and configuration masking cannot diverge (018 tests unchanged). Check the
    recorded configuration JSON (T014) for sibling type fields; if it has them, `JsonLeafMasker`
    passes them as the `type` argument of `SecretRules.masks`.
  - From the T015 review: `ConfigurationView.Leaf.masked()` means "value empty", so a JSON
    `null` or absent value is shown as a value (e.g. `""` or `"null"`), never as
    `Optional.empty()`; say so in the `Leaf` Javadoc and test it.
  - Failing tests first: `ConfigurationJsonParserTest.java` (both root keys, sections only, one
    section, unknown section → `NOT_FOUND` naming the listing, masking; leak check).
- [X] T018 [US1] StartCLI settings parsers in the new package `adapter/cli/admin/`
  (`package-info.java`; after T015):
  - `ThreadsParser`;
  - `PrivilegedWorkflowsParser` (percentage and list);
  - `DbToleranceParser` (fault threshold, drop rate %, drop interval s; the vendor example shows
    `Drop rate: 1%` / `Drop interval (s): 180 seconds`);
  - `ServerDateParser`.
  - Each takes one session block; an unknown text gives `UNEXPECTED_RESPONSE` with a masked
    excerpt ≤ 500 characters, never a guess.
  - Failing tests first: one test class per parser with reconstructed cases (recorded after
    T014).
- [X] T019 [US1] StartCLI commands for settings reads (after T012, T018):
  - `CliSessionCommand.SESSION_OPTIONS` admits `threads showNumberOfWorkflowThreads`,
    `privilegedWorkflows showThreadsPercentage|showWorkflowList`, `dbconnectiontolerance show`,
    `date`;
  - `adapter/cli/admin/CliSettingsRunner.java` runs them in one session bounded by `cliTimeout`
    and maps each block to its parser; a failed block marks only its part unavailable (FR-013).
  - From T012: `InterfaceCoverageCheckTest` check 1 also reads `CliSessionCommand.SESSION_OPTIONS`
    (every admitted command/option has a row), now that it gets entries.
  - Failing tests first:
    - `adapter/cli/CliSessionCommandTest` (allowed forms; `threads setNumberOfWorkflowThreads`
      rejected);
    - `adapter/cli/admin/CliSettingsRunnerTest.java` (scripted session; one block missing → that
      part unavailable; the StartCLI refusal for a missing "CLI login access" right gives
      `FORBIDDEN` naming the right, not `AUTH_FAILED` (edge case)).
- [X] T020 [US1] Port and wiring:
  - `domain/port/ServerSettingsPort.java` (`license()`, `configuration(Optional<String> section)`,
    `cliSettings(Set<Part>)`);
  - `adapter/rest/v81/V81SettingsAdapter.java` (REST parts);
  - `RestEndpoint` + `GET /license`, `GET /configurations`;
  - added to `domain/port/Gateway.java`, `GatewayFactory.java` (default method),
    `adapter/PortSet.java`, `adapter/RefusingPorts.java`, `adapter/StaleReportingPorts.java`,
    `adapter/V81Gateway.java`, `adapter/AdapterGatewayFactory.java`, `V81PortSet.java`
    (9.0 reuses it).
  - From the T017 review: `ConfigurationJsonParser.parse` takes `maxValues`/`maxChars`; the port
    passes the `ResultLimiter` limits of the call (e.g. `configuration(section, limits)`), and the
    parser rejects `maxValues < 1` like `ResultLimiter.validate` and cuts a `Leaf.path` longer than
    `ItemBounds.MAX_FIELD_CHARS` with the truncation marker.
  - Failing tests first: `adapter/rest/v81/V81SettingsAdapterTest.java` (WireMock: 200; 403 →
    `FORBIDDEN` naming "System Administrator"; 503 → `MAINTENANCE_MODE`) and `WiringAuditTest`.
- [X] T021 [US1] `application/ServerSettingsService.java`:
  - `read(target, parts, section)`;
  - a stage gives one entry per server (AS5);
  - default parts are all but `configuration`; a section implies `configuration`;
  - version, memory share, blocking queue size and maintenance come from the same `MonitoringPort`
    calls `HealthService` uses, with no StartCLI call for them (AS7, FR-002);
  - each part has its source in `sources`;
  - admitted through `VersionGate.admitParts` with `ActionSpec(get_server_settings, default, READ)`
    and one part per fact group, each with its entries and channel; a part that is not reachable,
    or a CLI part on a node without a client, goes to `unavailable` (FR-013); the call is refused
    only when no part is admitted;
  - `licensedThreads` comes from `/metrics`, and from `GET /license` only when `/metrics` is not
    licensed; `sources` names which.
  - From the T010 review: decide and test what happens when the node's StartCLI client is
    incompatible with the server version (`checkClient` → INCOMPATIBLE): the CLI parts go to
    `unavailable` with that reason and the REST parts are returned (FR-013), instead of
    `admitParts` refusing the whole call.
  - From the T020 review: two configuration keys longer than `ItemBounds.MAX_FIELD_CHARS` with a
    common prefix are cut to the same `Leaf.path`; state this in the `Leaf` Javadoc (the value
    order stays the document order).
  - Failing tests first: `application/ServerSettingsServiceTest.java`:
    - AS1, AS3, AS4 (role missing for license → the other parts returned), AS5, AS7;
    - one part `excluded` in a test coverage file → the other parts returned;
    - node without a StartCLI client → the REST parts returned, the CLI parts `unavailable`;
    - no `-sv`/`-pctmem`/`getBlockingQueueSize` ever sent (`ScriptedProcessLauncher` records
      argv and stdin).
- [X] T022 [US1] Tool `mcp/tools/GetServerSettingsTool.java`:
  - schemas `src/main/resources/schemas/get_server_settings.{input,output}.json` per
    `contracts/mcp-tools-delta.md`;
  - `ToolHints.readOnly(title, true)`;
  - registered in `Wiring.toolHandlers()` when `anyPossiblyCapable(SERVER_SETTINGS)`.
  - From the T021 review (comments only): the `ServerSettingsService` class Javadoc says the three
    monitoring reads run on every call (the result always carries version, memory share, blocking
    queue size and maintenance mode); the `VersionGate.admitParts` comment says "a refusal that only
    the StartCLI channel adds" instead of naming only the incompatible client.
  - Failing tests first:
    - `mcp/tools/GetServerSettingsToolTest.java` (full description text, annotations, validation
      errors);
    - `GetServerSettingsOutputSchemaTest.java`;
    - `ToolAnnouncementTest` (new ordered lists).
- [X] T023 [US1] `security/ServerSettingsSecretLeakTest.java`: planted secrets in license XML,
  configuration leaves, StartCLI output and errors never appear in results, errors, logs (logback
  test appender) or audit; leak check.
- [X] T024 [LIVE] [OWNER] [US1] The same recordings as T014 on the 9.0 test server, into
  `fixtures/v9_0/{cli,rest}/admin-settings-*` with `.origin`. Blocked until the 9.0 server's
  certificate pin is renewed (feature 021 open point); record that state in `implementation.md`
  while waiting.
  - Unblocked 2026-11-13: the owner confirmed the new certificate of the 9.0 test server as
    legitimate; its pin was renewed with `inubit-cert-check` and every dependent 9.0 step was
    approved (owner, 2026-11-13).
- [X] T025 [US1] Contracts and flip for 8.1 [BLOCKED: T014]:
  - `license -td` and `license -ts` change from `planned` to `covered:get_server_settings` for
    `v8_1` (research D-6), never to `reachable`;
  - `adapter/rest/v81/SettingsV81ContractTest.java` and
    `adapter/cli/admin/SettingsCliV81ContractTest.java` against the recorded fixtures;
  - flip the US1 rows for `v8_1` to `reachable:get_server_settings/default` (a row's `waits` goes
    back to `-` once no version is `planned`), the `SERVER_SETTINGS`
    matrix entry for 8.1 to `SUPPORTED`;
  - regenerate the docs page.
  - Same commit as the fixtures.
  - If L-1 showed no session on 8.1, switch `CliSettingsRunner` to one script call per command
    first and record the D-7 fallback in `research.md`.
  - From the T012 review: align `CliSessionParser` with the recorded L-1 form. If the client
    echoes each command after the prompt, drop the echoed command line from each block and accept
    the echoed `exit`; otherwise remove the echo from `CliRunnerSessionTest`'s client model. Note
    the recorded behaviour in the parser Javadoc.
  - From the T016 review: with the recorded license format, align `LicenseXmlParser`'s element
    names; a `licensedThreads` value that is not a positive whole number leaves only the threads
    empty instead of failing the whole `license` part (the threads are only the `/metrics`
    fallback); rename or drop the `doesNotContain` assertion on `facts.toString()` in
    `LicenseXmlParserTest`.
  - From the T013/T017 reviews: check the recorded `/configurations` answer for sibling type
    fields or `encrypted` flags; if there are any, `JsonLeafMasker` passes the type to
    `SecretRules.masks`; replace the SYNTHETIC `admin-configurations-reconstructed` and
    `admin-license-reconstructed` cases by the recordings.
  - From the T018 review: replace the five `admin-settings-*-reconstructed` CLI cases with the
    recordings and align the forms of `ThreadsParser`, `PrivilegedWorkflowsParser`,
    `DbToleranceParser` and `ServerDateParser` (check whether StartCLI output is localized).
  - From the T019 review: anchor `CliOutputClassifier.MISSING_CLI_RIGHT` to the recorded refusal
    code or text for a missing "CLI login access" right (L-1), and add classifier tests for that
    text and for the recorded wrong-credentials text (the guard must still pause on the latter).
- [X] T026 [US1] 9.0 contracts and flip: `SettingsV90ContractTest.java`, rows
  and matrix for `v9_0`, catalogue entries.
  - the same for the `v9_0` column of `license -td` / `license -ts` (`covered:get_server_settings`);
- [X] T027 [US1] Docs and release notes (FR-027):
  - `docs/tools.md`: section `get_server_settings`, the capability list, the error codes used;
  - `docs/setup.md`: the role "System Administrator" for license and configuration;
  - `docs/research/inubit-interfaces.md`: §1.3 and §2.2 now point to the coverage page;
  - `docs/interface-coverage.md` regenerated;
  - `CHANGELOG.md` `[Unreleased]`;
  - `delivered-stories: US1` in the TSV; every US1 row still `planned` gets its `waits` value,
    one item per reason joined by `+` (`9.0-pin` for 9.0 until T026, `L-n` for a live check,
    e.g. `L-1+9.0-pin`).
  - Failing first: `ArtifactToolsReferenceTest` / `DevelopmentToolsReferenceTest` extended for
    the new tool section.
  - Then open the US1 PR (phases 1–3).

## Phase 4: User Story 2 – Read users, groups and logins (P1)

**Goal**: `read_users` lists users without personal fields, reads one user, the logins and the
messages (US2).

**Independent test**: with recorded outputs, a page of users with groups and roles, one user with
e-mail, the logins and a message, each bounded (US2 AS1–AS6).

- [X] T028 [LIVE] [OWNER] [US2] L-6, L-17 on 8.1 (and 9.0 when possible):
  - `GET /user/users?type=processEngineUser`;
  - a session with `user <login>` and `finger <login>` for three fictitious-named test users;
  - `-who`, `-nwho`;
  - `msglist`, then `msgread <id>`, then `msglist` again (does the state change?).

  Neutralize into `fixtures/v8_1/{rest,cli}/admin-users-*` (personal fields replaced by
  `*.example.test` values). Record whether `msgread` marks the message as read.
- [X] T028a [LIVE] [OWNER] [US2] L-6 logins on 8.1 (added 2026-11-13 after T028: `-who`/`-nwho`
  are StartCLI client options, not session commands):
  - record `startcli.sh … --who <url>` and `startcli.sh … --nwho <url>` once each, read-only, on
    the T028 server (owner approval 2026-11-13);
  - neutralized fixtures `fixtures/v8_1/cli/admin-users-who.*` and `admin-users-nwho.*`, README
    rows, research section "Live recording T028a";
  - D-20 "Logins" and T032 changed to one client run per form (not in the session,
    `SESSION_OPTIONS` without `-who`/`-nwho`); the coverage entries keep their keys `-who`/`-nwho`.
  - L-17 stays open by owner decision (2026-11-13): the message reads stay `planned`, no
    `msgread` parser before a recording.
- [X] T029 [P] [US2] Domain records: `domain/model/UserSummary.java` (no personal field by
  construction), `UserDetail.java`, `LoginEntry.java`, `MessageSummary.java`, `MessageText.java`
  (`ItemBounds.MAX_ITEM_CHARS`, `truncated`).
  - Failing tests first: `domain/model/UserRecordsTest.java`.
  - Replaced in T035: `UserSummary` and `UserDetail` were removed; the tool maps `UserFacts` to the
    flat user of data-model.md, and `PersonalField` has its own file.
- [X] T030 [US2] `adapter/rest/v81/UserListXmlParser.java` (after T029): reads only `id` and `type`.
  `email`, `firstName`, `lastName` and unknown attributes are never read into any object. XML is
  hardened.
  - Failing tests first: `UserListXmlParserTest.java` (fixture with planted e-mails: parsed
    objects and `toString` contain none).
- [X] T031 [US2] StartCLI parsers (after T029) `adapter/cli/admin/UserGroupsParser.java` (`user <name>`),
  `FingerParser.java` (login, e-mail, roles, account state if shown), `WhoParser.java`.
  - `MessageListParser.java` and `MessageReadParser.java` wait for an L-17 recording (owner
    decision 2026-11-13: `msglist` was empty in T028, so its row layout and the form of `msgread`
    are not recorded).
  - Failing tests first: one test class each, with reconstructed cases (recorded after T028).
  - `WhoParser` reads the system table of `--who` (research "Live recording T028a"): only
    `Toolset` rows become a `LoginEntry`, `since` stays empty on 8.1; `--nwho` counts all rows.
- [X] T032 [US2] `adapter/cli/admin/CliUserRunner.java` (after T012, T031):
  - one session per page with `user <login>` + `finger <login>` for ≤ 25 logins;
  - logins: one client run per form, `startcli.sh … --who <url>` and `startcli.sh … --nwho <url>`
    (T028a), not in the session and not with `--execCommand`;
  - `msglist`, `msgread <id>` (id pattern `^[0-9]{1,10}$`): wait for an L-17 recording (owner
    decision 2026-11-13), not built in this task.
  - `SESSION_OPTIONS` admits exactly the session read forms above (`user`, `finger`; `msglist`,
    `msgread` only after L-17), without `-who`/`-nwho`; the coverage entries keep their keys
    `-who`/`-nwho`.
  - Failing tests first: `CliUserRunnerTest.java` (scripted session of 25 users; login names
    quoted; a block missing → that user's groups `unavailable`) and `CliSessionCommandTest`.
- [X] T033 [US2] Port and wiring:
  - `domain/port/UserDirectoryPort.java`;
  - `adapter/rest/v81/V81UserAdapter.java`, `RestEndpoint` + `GET /user/users`;
  - the full `Gateway`/`PortSet` wiring set as in T020.
  - adds the capability `USER_DIRECTORY` the way T011 added `SERVER_SETTINGS` (label, matrix "not yet
    verified", `NodeOverview`, `list_nodes` enum), with `CapabilityMatrixTest` and `ListNodesToolTest`;
  - From the T020 review: `V81PortSet.create` builds the full `PortSet` in one step (or through a
    small copy method on `PortSet`) instead of copying an 8-port set, before the user-directory
    port is added.
  - Failing tests first: `V81UserAdapterTest.java` and `WiringAuditTest`.
- [X] T034 [US2] `application/UserReadService.java`:
  - views `users`, `user`, `logins`; `messages`, `message` wait for an L-17 recording (owner
    decision 2026-11-13);
  - logins sorted, `offset` 0–9999, `limit` 1–25 (default 25), `nextOffset`;
  - an unknown login gives `NOT_FOUND` with the next step "list the users" (AS3);
  - personal fields appear only in `user` (FR-011);
  - `ActionSpec`s per view.
  - `loggedIn` lists the `Toolset` rows of `--who` (research "Live recording T028a"), without a
    login time on 8.1; the `--nwho` count of all systems is not reported as a user count.
  - `sources` per fact (FR-009): `logins` REST; `groups`, `roles`, `accountState`, `email`,
    `loggedIn` CLI (`messages` CLI after L-17); asserted per view;
  - Failing tests first: `application/UserReadServiceTest.java` (AS1–AS6; a 500-user list gives
    pages; AS5 no e-mail in a listing).
- [X] T035 [US2] Tool `mcp/tools/ReadUsersTool.java`:
  - schemas `read_users.{input,output}.json`;
  - read-only, idempotent;
  - the description names the `msgread` side effect (FR-008) once an L-17 recording shows it;
    until then the tool offers no message view;
  - announcement when `anyPossiblyCapable(USER_DIRECTORY)`.
  - From the T029 review: `UserDetail` nests its `UserSummary`; the output schema shows a user
    flat (`user.login`, not `user.summary.login`), mapped in the tool layer.
  - From the T029 notes: if a user's groups can be `unavailable` (missing session block), decide
    whether `UserSummary.group` becomes optional or the user is listed with its groups unavailable.
  - From the T034 review: the `user` view reports the source `personal` (CLI); add it to
    `read_users.output.json` and to the contract's `sources` list. Register `UserReadService.SPECS`
    in the Wiring `ActionCatalog` with the tool.
  - Failing tests first: `ReadUsersToolTest.java`, the output schema test,
    `ToolAnnouncementTest`.
- [X] T036 [US2] `security/ReadUsersSecretLeakTest.java`: planted e-mails never appear in `users`,
  and planted secrets in finger output are masked (message text after L-17); leak check.
  - From the T034 review: plant e-mails in a failing `finger` block and in a whole-session failure
    and check end to end that no listing shows them.
- [X] T037 [US2] Contracts and flips [BLOCKED: T028]: `UsersV81ContractTest.java` (and
  `UsersV90ContractTest.java` when 9.0 is recorded); rows, matrix and docs page.
  - From the T034 review: `logins` does not read `--nwho` (it counts every connected system), so
    the `CLI -nwho` row cannot become `reachable:read_users/logins`. Owner decision 2026-11-13:
    `covered:read_users` (the `logins` page `total` is the number of logged-in users); remove
    `connectedSystems()` from the port, the adapter and the runner.
- [X] T038 [US2] Docs and PR:
  - `docs/tools.md` section `read_users`;
  - `docs/research/inubit-interfaces.md` (from the T037 review: `-who`/`-nwho` are client options
    `--who`/`--nwho`; `--who` is read by `read_users` `logins`, `--nwho` is covered; also
    `docs/backlog.md`);
  - `CHANGELOG.md`;
  - `delivered-stories: US1, US2`, with `waits` set on every US2 row still `planned`.

  Then open the US2 PR.

- [X] T028b [LIVE] [OWNER] [US2] The T028/T028a recordings on the 9.0 test server (added
  2026-11-13 after the pin renewal, owner approval): `GET /user/users?type=processEngineUser`,
  a session with `user`/`finger` for three logins, `--who`, `--nwho`, `msglist` (and `msgread`
  for one message if the account has one, L-17), into `fixtures/v9_0/{cli,rest}/admin-users-*`
  with `.origin`.
- [X] T037a [US2] 9.0 contracts and flip (after T028b): `UsersV90ContractTest` (REST and CLI), the
  `v9_0` column of the US2 rows (`-nwho` `covered:read_users`), `USER_DIRECTORY` on 9.0, catalogue
  entries, `waits`.
- [X] T038a [US1] [US2] Docs and PR for 9.0 (after T026, T037a): `docs/tools.md`, `CHANGELOG.md`,
  coverage page; then open the PR.

## Phase 5: User Story 3 – Processes, run-time data and model details (P2)

**Goal**: `read_model_details` (module, libraries). `export_archives` gains `ownerWithoutGroups`
(technical workflows only) and `metadata` (the metadata registry). `find_processes` gains
`userColumn` from the REST `queueLog` rows (`ps -u` covered). `ps -f` and the counts are
confirmed `covered`. Process metadata and the IS Connector check stay `planned` (L-19, L-20);
`xslt10Report` is not offered (L-7). Research D-21 and "Decided after T039" (owner, 2026-11-14).
The US3 PR delivers 8.1; 9.0 stays "not yet verified" and follows in a separate PR (T039a,
T046a, T047a), as for US1 and US2.

**Independent test**: each action returns the shape recorded in T039; the new export forms write
files under the unchanged folder rules (US3 AS1–AS8; the planned parts of AS6 and AS8 are not
offered).

- [X] T039 [LIVE] [OWNER] [US3] L-7, L-8 and read recordings on 8.1:
  - `GET /model/nodeByModel/{d}/{id}`, `GET /model/nodeByName/{d}/{m}`;
  - `GET /process/metadata/{wf}`;
  - `GET /isconnector?…type=validateWorkflow`;
  - `library --list --type driver|plugin`;
  - `export --exportWorkflowGroupExclude`, `--exportMetadata`, `--exportMetadataNames`;
  - `fetchXSLT1.0 -ef` (where is the file written?);
  - `ps -u` (output form).

  Neutralize into `fixtures/v8_1/{rest,cli}/admin-model-*` with planted secrets in module
  properties and metadata.
- [X] T040 [P] [US3] Parsers (research D-21, "Live recording T039"):
  - `adapter/rest/v81/ModuleDetailXmlParser.java`: `ns4:Node` (`name`, `type`, `id`,
    `parentId`), `ns4:Connection` (`id`, `targetId`), `ns2:Properties/ns2:Property name= type=`
    with the value as text, hardened through `XmlSupport`. A property is masked through
    `SecretRules` by its name, by `type="Password"` (also when empty) and by key-material values
    (D-19); `maskedCount`; values ≤ `ItemBounds.MAX_ITEM_CHARS`. The `500` `text/html` page
    with `@Start@The module with the id '<id>' … could not be found!@…@End@` (HTML-escaped
    quotes) is `NOT_FOUND`; any other body `UNEXPECTED_RESPONSE` with a masked excerpt.
  - `adapter/cli/admin/LibraryListParser.java`: the answer after the preamble; blank and
    `\r`-only lines are skipped, every other line is one file name; a line over 255 characters
    or with a control character is `UNEXPECTED_RESPONSE`. The parsed list carries
    `rowFormatVerified = false` (L-21).
  - Domain records `ModuleDetail`, `LibraryEntry` (data-model). No `ProcessMetadata` or
    `IsConnectorCheck` (parked until L-19, L-20).
  - Failing tests first: `ModuleDetailXmlParserTest.java` (the recorded Database Connector and
    IS Connector modules, the planted clear-text password and the secret found only by its
    name, the not-found page, an Accept-JSON request answered with XML), `LibraryListParserTest`
    (the recorded empty answers in script and session form; reconstructed non-empty lines),
    each with a leak check.
- [X] T040a [P] [US3] The user column in the process rows (research D-21; files apart from T040
  and T041):
  - `domain/model/ProcessQuery.java` gains the optional `userColumn` (1–5),
    `domain/model/ProcessInstance.java` the optional `userColumnValue`;
  - `adapter/rest/v81/QueueLogRowParser.java`: with a requested user column `i`, also reads
    `userDefined<i>` of the row (blank → absent) into `ProcessInstance`, as one more optional
    text under the existing bounds (200 characters with the truncation marker, then the row size
    bound) and the existing masking; without a requested column the row is parsed as today.
    `QueueEntryRowParser` (`read_queue_entry`, `userDefined1..5`) is the model and stays
    unchanged.
  - Failing tests first: `QueueLogRowParserTest` (`userDefined1` of
    `fixtures/v8_1/rest/log_queueLog.json`, a blank value absent, a long value cut, the row bound
    kept; without a column the rows unchanged), `ProcessQuery` validation (0 and 6 refused), with
    a leak check.
- [X] T041 [US3] `CliCommand` read forms (only the forms recorded in T039):
  - `library --list --type driver|plugin`;
  - `export --exportWorkflowUser <owner> --exportWorkflowType 'technical' --exportWorkflowGroup ''
    --exportWorkflowGroupExclude <g1,…> --exportFile <zip>` (each group name per `VALUE`, 1–20,
    joined with commas into one argument);
  - `export --exportMetadata --exportFile <zip>`, optionally with `--exportMetadataNames
    <n1,…>` (1–50 names per `VALUE`, joined with commas);
  - no `fetchXSLT1.0` form (not found on 8.1.17, L-7).
  - Failing tests first in `adapter/cli/CliCommandTest.java`: the allowed forms;
    `--exportWorkflowGroupExclude` without `--exportWorkflowType` and `--exportWorkflowGroup`
    rejected; `ps` (no `ps` form: `userColumn` comes from REST), `fetchXSLT1.0`, `library
    --delete` and `library --deleteAll` still rejected.
- [X] T042 [US3] Port and wiring:
  - `domain/port/ModelDetailPort.java` (`module`, `libraries`);
  - `adapter/rest/v81/V81ModelDetailAdapter.java` (REST, `Accept: application/xml`) plus
    `adapter/cli/admin/CliLibraryRunner.java` (list: one script-mode run per type, or one stdin
    session for both types);
  - `RestEndpoint` + `GET /model/nodeByModel/{d}/{id}` only (no `nodeByName`,
    `/process/metadata`, `/isconnector`);
  - the `Gateway`/`PortSet` set.
  - adds the capability `MODEL_DETAILS` the way T011 added `SERVER_SETTINGS` (label, matrix "not yet
    verified", `NodeOverview`, `list_nodes` enum), with `CapabilityMatrixTest` and `ListNodesToolTest`;
  - Failing tests first: adapter tests with WireMock (the T039 bodies and media types) and
    scripted StartCLI (the T039 outputs).
- [X] T043 [US3] `application/ModelDetailService.java` and tool `mcp/tools/ReadModelDetailsTool.java`:
  - schemas `read_model_details.{input,output}.json`;
  - actions `module` (`diagram` + `moduleId`) and `libraries` (`libraryType` optional, paged);
    no `moduleName`, `metadata` or `checkIsConnector` (owner decision 2026-11-14); each call is
    admitted with `VersionGate.admitCall` and its own entries (`module` on 9.0 refused "not yet
    verified" until T046a);
  - `libraries` returns `rowFormatVerified: false`, and the description says that each line is
    read as one file name until a listed library is recorded (L-21);
  - read-only, idempotent;
  - announcement on `MODEL_DETAILS`.
  - Failing tests first: `ModelDetailServiceTest.java` (AS2, AS3; an unknown module id gives
    `NOT_FOUND`), `ReadModelDetailsToolTest.java` (the action enum has exactly `module` and
    `libraries`), `ToolAnnouncementTest`.
  - Also `security/ModelDetailsSecretLeakTest.java`: planted secrets in module properties (by
    name and by `type="Password"`) never appear in results, errors, logs or audit. The new
    `export_archives` forms are added to it in T044, the user column in T045b.
- [X] T044 [US3] `export_archives` `content` forms (D-21):
  - `src/main/resources/schemas/export_archives.input.json`:
    - `content` enum `workflows` | `ownerWithoutGroups` | `metadata`, default `workflows`;
    - `if/then`: `diagramGroup` required only for `workflows`;
    - `excludeGroups[1..20]` required for `ownerWithoutGroups`, allowed only there;
    - `metadataNames[1..50]` optional for `metadata`, allowed only there;
    - `acknowledgeClearTextSecrets` required for `workflows` and `ownerWithoutGroups`.
  - The export archives service (`application/ArchiveExportService.java`):
    - the two forms through `adapter/cli/CliExportRunner.java` (new methods
      `exportOwnerWithoutGroups` with `--exportWorkflowType 'technical'` and
      `--exportWorkflowGroup ''`, and `exportMetadata` with optional names);
    - the same `TargetFolderRules`, `ArchiveFolderWriter`, `archives.productionOptIn` and audit;
    - the description names the check-in comment trace (FR-008), that `ownerWithoutGroups`
      exports the owner's technical workflows only (owner decision 2026-11-14), and that
      `metadata` exports registry entries and accepts names that do not exist;
    - the output carries `source: "CLI"` (FR-009).
  - In the coverage list, the existing `export_archives` rows change from `default` to
    `workflows`, and the new rows are named `ownerWithoutGroups` and `metadata` (research D-2,
    action key); `fetchXSLT1.0` and `fetchXSLT1.0 --exportFilename` become
    `excluded:command not found on INUBIT 8.1.17` on 8.1 (L-7 fallback); their 9.0 states stay
    `planned` until T046a.
  - Failing tests first:
    - `ExportArchivesContentTest.java` (each form with the T039 answers `1-OK: Workflow group
      exported successfully.`, `1-OK: Metadata exported successfully.`, `1-OK: Metadata Names
      exported successfully.`, and `2-NOK: Missing export option.`; folder rules unchanged;
      production opt-in);
    - `ExportArchivesToolTest` description;
    - `ArchiveToolReferenceTest`;
    - every existing `export_archives` test unchanged (SC-009);
    - `ModelDetailsSecretLeakTest` extended with the two forms (errors, logs, audit).
- [X] T045 [P] [US3] The `userColumn` gate (research D-21; owner decisions 2026-11-14):
  - `domain/model/InterfaceCoverage.servedBy(CoverageKey, MajorMinor, String tool)`: true when
    the row is `Covered(tool)` or `Reachable(tool, …)` for that line;
  - `application/VersionGate.admitOption(String tool, NodeId, CoverageKey)`: admits `userColumn`
    when the row `CLI ps -u` is `Covered("find_processes")` or `Reachable` for the node's line. A
    missing line (6.1) or a `planned` row gives `UNSUPPORTED_VERSION` "not yet verified";
    `excluded` gives its reason. `admitCall`/`refusal` stay as they are (they treat `Covered` as
    "not sent by this server"). No version check in `DiagnosisService` (Principle V); T046a's row
    flip is enough to admit 9.0.
  - Failing tests first: `InterfaceCoverageTest` (`servedBy`: covered by the named tool,
    reachable, covered by another tool, planned, missing line); `VersionGateActionTest`
    (`admitOption` with a test coverage file: 8.1 admitted, 9.0 `planned` refused "not yet
    verified", 6.1 refused, and the 9.0 row flipped to `covered:find_processes` admits 9.0).
- [X] T045a [US3] `waits` tokens (FR-004): `domain/model/CoverageEntry.WAITS_ITEM` admits
  `L-1` … `L-21`, `9.0-pin` and the new `9.0-followup` (`contracts/coverage-list.md`).
  - Failing test first in `InterfaceCoverageTest`: `L-21` and `9.0-followup` accepted, `L-22`
    and an unknown token refused.
- [X] T045b [US3] `ps -u` through `find_processes` `userColumn` (after T040a and T045; owner
  decisions 2026-11-14: the values come from the REST `queueLog` field `userDefined<i>`, no
  StartCLI run) and the coverage decisions for D:
  - `src/main/resources/schemas/find_processes.{input,output}.json`: `userColumn` (integer 1–5);
    output `userColumn: {index}` and `userColumnValue` per process;
  - `application/DiagnosisService.java` and `adapter/rest/v81/V81ProcessQueryAdapter.java`: per
    server, `admitOption` (T045) first; an admitted server's requested column goes with the
    `ProcessQuery` to the `queueLog` read the search already makes (T040a): no extra call, no
    StartCLI run, no join. A server that is not admitted gets `userColumn` reported unavailable
    in the warnings with that error (a call for that server alone is refused);
  - `FindProcessesTool` description names the column and its REST source; every other input and
    the annotation unchanged (SC-009);
  - `ps -f` (`covered:find_processes`) and `-ne/-nx/-nw/-nq` (`covered:get_health`) are already
    set by T007; add assertions for them to `InterfaceCoverageResourceTest`;
  - set `ps -u` to `covered:find_processes` on 8.1 (the same data comes through REST; the T039
    `ps -u` fixtures are the recording behind this state); 9.0 stays `planned` until T046a.
  - Failing tests first: the `ps -u` assertion in `InterfaceCoverageResourceTest` (red while the
    row is `planned`); `FindProcessesToolTest` / `DiagnosisServiceTest` (`userColumn` shown from
    the recorded `queueLog` rows; a stage with an 8.1 and a 9.0 server (and one with a 6.1
    server): the 8.1 processes carry the column, the other server's `userColumn` is in the
    warnings with `UNSUPPORTED_VERSION`, and its processes are still listed; 9.0 or 6.1 alone
    refused; without `userColumn` unchanged); `ModelDetailsSecretLeakTest` with planted values in
    `userDefined<i>`.
- [X] T046 [US3] Contracts and flips: `ModelDetailsV81ContractTest.java`,
  `ExportContentV81ContractTest.java`, only from the T039 fixtures (`admin-model-node-by-model*`,
  `admin-model-library-*`, `admin-model-session`, `admin-model-export-*`), and a `userColumn`
  case on the recorded `fixtures/v8_1/rest/log_queueLog.json` (beside `QueueEntryRowsContractTest`);
  rows, matrix, docs page (8.1 only; 9.0 in the follow-up):
  - 8.1 `reachable:read_model_details/module` (`GET /model/nodeByModel/{model}/{node}`),
    `reachable:read_model_details/libraries` (`library --list`, `library --type`),
    `reachable:export_archives/ownerWithoutGroups` (`export --exportWorkflowGroupExclude`),
    `reachable:export_archives/metadata` (`export --exportMetadata`,
    `export --exportMetadataNames`);
  - 8.1 `GET /model/nodeByName/{diagram}/{module}`: `excluded:absent on INUBIT 8.1.17 (404)`; 9.0
    stays `undocumented`;
  - `GET /process/metadata/{name}` and `GET /isconnector` stay `planned` (story US3).
- [X] T047 [US3] Docs and PR (after T045a, T045b and T046; not after T039a or T046a):
  - `docs/tools.md` sections `read_model_details`, `export_archives` (new forms) and
    `find_processes` (`userColumn`);
  - `docs/research/inubit-interfaces.md` (`nodeByName` and `fetchXSLT1.0` absent on 8.1.17, the
    metadata registry export, `/isconnector` refusing the REST login, `ps -u` covered through the
    `queueLog` field `userDefined<i>`);
  - `CHANGELOG.md`;
  - `delivered-stories` + US3, with `waits` set on every US3 row still `planned`:
    `GET /process/metadata/{name}` `L-19`, `GET /isconnector` `L-20`, and `9.0-followup` on
    every 9.0 state still `planned` (joined with `+`, e.g. `L-19+9.0-followup`).
  - L-19 and L-20: a working form is built in T046b/T046c; if they are not settled before
    Phase 10, their fallbacks apply in T104 (rows `excluded:` with the FR-002 reasons named
    there), so that no row stays `planned` (SC-001).

  Then open the US3 PR.

### US3 9.0 follow-up (separate PR after the US3 PR, as for US1 and US2)

- [X] T039a [LIVE] [OWNER] [US3] The T039 reads on the 9.0 test server, after the US3 PR (owner
  approval; the pin is current since T028b), into `fixtures/v9_0/{rest,cli}/admin-model-*` with
  `.origin` and `V90Cases` entries:
  - `GET /model/nodeByModel/{d}/{id}` (a module with a password property, and an unknown id);
  - `library --list --type driver|plugin`;
  - no new `queueLog` recording for L-8 on 9.0: the recorded 9.0 row with `userDefined1` set
    (`fixtures/queue-entry/v9_0/error_entry.rows.json`, with `.origin`) serves the `userColumn`
    case;
  - `export --exportMetadata` (with and without `--exportMetadataNames`) and
    `export --exportWorkflowUser … --exportWorkflowType 'technical' --exportWorkflowGroup ''
    --exportWorkflowGroupExclude …` (the archive stays private: clear-text secrets);
  - `fetchXSLT1.0 -h` (L-7 on 9.0: does the command exist?);
  - if a workflow with metadata or another `/isconnector` login is at hand: L-19, L-20.

  Research section "Live recording T039a". If `fetchXSLT1.0` exists on 9.0, the owner decides
  whether `xslt10Report` comes back for 9.0 (T046d). The 9.0 rows of `fetchXSLT1.0` and
  `fetchXSLT1.0 --exportFilename` otherwise get, in T046a:
  - command absent: `excluded:command not found on INUBIT <recorded 9.0 version>`;
  - command present but writing on the INUBIT host: `excluded:file written on the INUBIT host`;
  - command usable but the owner declines: `excluded:` with the owner's reason (for example
    `not offered by owner decision <date>`).
- [X] T046a [US3] 9.0 contracts and flips (after T039a): `ModelDetailsV90ContractTest`,
  `ExportContentV90ContractTest` from the 9.0 fixtures and the `userColumn` case on
  `fixtures/queue-entry/v9_0/error_entry.rows.json`; the `v9_0` column of the US3 rows (`ps -u`
  `covered:find_processes`, which admits `userColumn` on 9.0 through T045's `admitOption`
  without a code change; `fetchXSLT1.0` per T039a and T046d), `MODEL_DETAILS` on 9.0,
  catalogue entries, and `9.0-followup` removed from every US3 `waits` value.
- [ ] T046b [US3] `metadata` (`GET /process/metadata/{name}`) [BLOCKED: T103a], only if L-19
  records a working form in LS-9; otherwise the fallback in `live-checks.md` applies:
  - neutralized fixtures `fixtures/{v8_1,v9_0}/rest/admin-model-metadata*` with planted secrets;
  - `adapter/rest/v81/ProcessMetadataParser.java` and the record `ProcessMetadata` per the
    recorded shape (masked by D-19); `RestEndpoint` + `GET /process/metadata/{name}`;
    `ModelDetailPort.metadata`; the action `metadata` (`workflow`) in
    `read_model_details.{input,output}.json` and `ModelDetailService`;
  - the row flipped to `reachable:read_model_details/metadata` with its `waits` cleared.
  - Failing tests first: `ProcessMetadataParserTest`, `ModelDetailServiceTest`,
    `ReadModelDetailsToolTest` (enum), `ModelDetailsSecretLeakTest` (planted metadata values),
    the contract test of the version recorded.
- [ ] T046c [US3] `checkIsConnector` (`GET /isconnector?…type=validateWorkflow`) [BLOCKED: T079],
  only if L-20 records a working authentication and answer in LS-2; otherwise the fallback in
  `live-checks.md` applies:
  - neutralized fixtures `fixtures/{v8_1,v9_0}/rest/admin-model-isconnector*`;
  - the login L-20 found, one the profile already holds (no new configuration key),
    `adapter/rest/v81/IsConnectorCheckParser.java` and the record `IsConnectorCheck` (message
    masked, ≤ 2,000 characters); `RestEndpoint` + `GET /isconnector`;
    `ModelDetailPort.checkIsConnector`; the action `checkIsConnector` (`workflow`, `module`) in
    the schemas and `ModelDetailService`;
  - the row flipped to `reachable:read_model_details/checkIsConnector` with its `waits` cleared.
  - Failing tests first: `IsConnectorCheckParserTest`, adapter test (the authentication sent),
    `ModelDetailServiceTest`, `ReadModelDetailsToolTest` (enum), `ModelDetailsSecretLeakTest`
    (planted message and credential), the contract test.
- [X] T046d [US3] `xslt10Report` on 9.0: closed as not applicable (2026-12-22). T039a found that
  `fetchXSLT1.0` does not exist on 9.0.10; its rows are `excluded:command not found` on both versions.
- [X] T047a [US3] Docs and PR for 9.0 (after T046a and, where it applies, T046d):
  - `docs/tools.md`, `CHANGELOG.md`, coverage page;
  - `docs/research/inubit-interfaces.md`: the 9.0 facts of T039a (module detail form, library
    list, the metadata registry export, `fetchXSLT1.0` on 9.0 and its row state);
  - T046b / T046c are part of this PR only if their recording exists when T046a is done.
    Otherwise each ships later in its own PR with its own `docs/tools.md` and `CHANGELOG.md`
    step, or its row falls back in T104.

  Then open the PR.

## Phase 6: User Story 4 – Operate a server (P2)

**Goal**: `operate_server` (maintenance, readiness, trace, trace level, midnight task, deleting
processes in error) and `manage_tags` (active tag of a user; tag removal limited to a
group or path if INUBIT allows it), each previewed, confirmed, audited (US4).

**Independent test**: with fakes, each change is refused by default, shows a preview when
enabled, executes only with the code and leaves audit records (US4 AS1–AS14).

### Shared change infrastructure (first used here; reused by US5–US7)

- [X] T048 [P] [US4] Domain `domain/model/ChangePreview.java`, `ChangeResult.java` and
  `ChangeOutcome` (`EXECUTED`, `NOTHING_TO_DO`, `FAILED`), per data-model "Changes".
  - `affected` holds ≤ 50 ids with `truncated`; `inubitAnswer` is masked, ≤ 2,000 characters;
    `reReadFailed` holds a reason.
  - Failing tests first: `domain/model/ChangeRecordsTest.java`.
- [X] T049 [US4] `application/ChangeGuard.java` (D-12):
  - `admit(tool, nodeId, ActionSpec, input)` in exactly this order:
    1. group id → `INVALID_INPUT`, unknown → `TARGET_UNKNOWN`;
    2. production without opt-in, or production with `CLIENT` → `PRODUCTION_PROTECTED`;
    3. write off → `WRITE_DISABLED`;
    4. area opt-in missing → `NOT_CONFIGURED` with next step `administration.<area>` (skipped for
       `OPERATION`);
    5. `VersionGate.admitCall` with the entries of this call (`ActionSpec.entries(input)`) →
       `UNSUPPORTED_VERSION` naming the variant;
    6. availability → `CLI_UNAVAILABLE` / `AUTH_FAILED`.
  - The area check reads `EffectiveNodeConfig.administration()`, which does not exist yet: add a
    stub `enabled(Area)` that is true only for `OPERATION` and `READ` until T067.
  - Every refusal is audited `REFUSED`.
  - Failing tests first: `application/ChangeGuardTest.java`, one test per step and per code, plus
    the order (production refusal wins over write off).
- [X] T050 [P] [US4] `application/ChangeLocks.java` (D-17): `try (var lock =
  locks.acquire(node, area, object))`; a key already held gives `PRECONDITION_FAILED`; released in
  `finally`.
  - Failing tests first: `ChangeLocksTest.java` (parallel threads; release after exception).
- [X] T051 [US4] Confirmation with preview state (D-13, D-14):
  - `application/ChangeChallenges.java` wraps `WriteChallengeRegistry`:
    - `issue(tool, NodeId, fingerprint, previewState, ttl)`, where `fingerprint` is SHA-256 of the
      canonical inputs without `confirmationCode` and `reason`;
    - `redeem(...)`;
    - `confirmOrConflict(redeemedState, rereadState)`: `CONFLICT` with a fresh preview and code in
      the error details.
  - `WriteChallengeRegistry` gets a new overload `issue(String tool, NodeId, …)` / `redeem(String
    tool, NodeId, …)` next to `issue(Operation, NodeId, …)` and the group form. No `Operation`
    values are added (research D-13).
  - `CLIENT` mode is honoured only for `Area.OPERATION`.
  - Failing tests first: `ChangeChallengesTest.java` (wrong tool, node or input →
    `CONFIRMATION_INVALID`; changed state → `CONFLICT`; administration areas ignore `CLIENT`).
- [X] T052 [US4] `application/ChangeAudit.java`:
  - the records `REFUSED`, `CHALLENGE_ISSUED`, `PENDING` (forced to disk before sending; a
    failure gives `INTERNAL` and sends nothing), `EXECUTED`/`FAILED` with the same audit id;
  - inputs bounded (500 characters), `secretEntry` by name, uploads by path, size and SHA-256,
    message text ≤ 200 characters;
  - `NOTHING_TO_DO` audited as `EXECUTED` with details `nothing-to-do`.
  - Failing tests first: `ChangeAuditTest.java` with `RecordingAuditPort`; leak check.
- [X] T053 [US4] Backup kind (D-15): `application/BackupStore.java` gains `Manifest.Kind.ADMINISTRATION`:
  - scope node, object kind (`WORKFLOW`, `MODULE`, `METADATA`, `REPOSITORY`, `TAG_LIST`), name
    (`TAG_LIST` removed after T055);
  - `auditId`, `contents`;
  - `writeTagList(scope, List<TaggedVersion>)` as JSON (removed after T055, owner decision IMC-7:
    tag removal is excluded, research D-15, D-18);
  - the sweep is unchanged.
  - Failing tests first: `BackupStoreAdministrationTest.java` (manifest round trip, private
    files, retention keeps the newest per scope).

### Live checks for US4

- [X] T054 [LIVE-W] [OWNER] [US4] L-2 and L-3 on the 8.1 test server, each command approved:
  - `maintenance` / `maintenance -s`;
  - `maintenance on -eq false`, `maintenance off`;
  - `GET /ready` and `POST /ready/off`, `POST /ready/on`, including once while maintenance is on;
  - `trace on`, `trace off`, `trace -l <level>` (record the level list from `trace --help`);
  - `debug on`, `debug off` (recorded: no observable server effect; excluded, owner decision
    2026-11-18);
  - `triggerMidnightTask` (only if the owner approves running the midnight task);
  - `processdelete error` on the whole ERROR set the owner approved after a
    `find_processes` preview (owner decision 2026-11-18, IMC-10; no prepared test process).

  Neutralize into `fixtures/v8_1/{cli,rest}/admin-operate-*`.
  - Folded in (2026-11-18, no live run): the recorded `admin-operate-*` cases replace the
    `*-reconstructed` ones (`rest/admin-operate-ready-off-reconstructed` keeps the reconstructed
    JSON envelope); the parsers read the recorded forms; `POST /ready/off` answered 503
    `No Service.` counts as done (`InubitHttpClient.post(…, acceptedStatuses)`); the trace level
    before and after is `TracingLevel` of `/system/info` (`ServerOperationPort.traceLevel()`
    removed); `deleteErrorProcesses` reports INUBIT's answer without a count (`affectedCount`
    absent); research D-22, spec AS4, AS11, FR-017 and Clarifications updated.
- [X] T055 [LIVE-W] [OWNER] [US4] L-4 on the 8.1 test server, with approval:
  - tag two fictitious test diagram groups with the same test tag (`tag_artifacts` on a
    development stage);
  - run `tag --tagRemove <tag> --tagWorkflowGroup <g1> --tagWorkflowType <t>` and check whether
    `g2` keeps the tag;
  - the same with `--tagDelete`, and with `--tagRepositoryPath`;
  - `tag --tagSetActive <tag> --tagUser <user>` and `--tagRemoveActive`.

  Record the outcome in `research.md` D-18 and the fixtures `admin-tags-*`.

### operate_server

- [X] T056 [US4] `CliCommand` operation forms:
  - `maintenance` (no option, `-s`, `on`, `off`, `on -eq true|false`; `-eq` only with `on`);
  - `trace on|off`, `trace -l <level>` (level enum from T054; until then the vendor list
    `error|warn|info|debug` reconstructed and marked in `research.md`), with `trace --download`
    (021) as a separate path and never combined;
  - `debug on|off` (removed after T054);
  - `triggerMidnightTask`;
  - `processdelete error`.
  - Failing tests first in `CliCommandTest.java`: allowed forms; `-eq` with `off` rejected;
    `trace --download` combined with `on` rejected; `processdelete` with any other argument
    rejected.
- [X] T057 [US4] `adapter/cli/admin/CliOperationRunner.java` and parsers
  `MaintenanceStateParser.java`, `TraceStateParser.java`, `DebugStateParser.java` (removed after
  T054),
  `MidnightTaskAnswerParser.java`, `ProcessDeleteAnswerParser.java` (the count INUBIT reports);
  `RestEndpoint` + `POST /ready/{state}`.
  - Failing tests first: runner test with scripted runs; parser tests with reconstructed cases;
    leak check.
- [X] T058 [US4] Port and wiring: `domain/port/ServerOperationPort.java`, adapters, the
  `Gateway`/`PortSet` set. The `processdelete error` preview set comes from
  `ProcessQueryPort` (REST `POST /log/queueLog`, states `ERROR`, all pages up to 10,000 ids; more →
  count only, D-14).
  - adds the capability `SERVER_OPERATION` the way T011 added `SERVER_SETTINGS` (label, matrix "not yet
    verified", `NodeOverview`, `list_nodes` enum), with `CapabilityMatrixTest` and `ListNodesToolTest`;
  - Failing tests first: adapter tests, `WiringAuditTest`.
- [X] T059 [US4] `application/ServerOperationService.java`, switch actions:
  - `setMaintenance`, `setReadiness`, `setTrace`, `setTraceLevel`, `setDebug` (removed after
    T054), `triggerMidnightTask`, per `contracts/mcp-tools-delta.md`;
  - the before state read first (`MAINTENANCE_MODE` from REST counts as "on");
  - `effects` sentences per action, with the fixed texts from the contract;
  - the after state re-read (FR-024);
  - lock key `node|OPERATION|<action>`;
  - `ChangeGuard`, `ChangeLocks`, `ChangeChallenges`, `ChangeAudit`, `WriteLock.handOff`.
  - Failing tests first: `application/ServerOperationServiceTest.java`:
    - AS1–AS3 and AS5–AS11 one test each;
    - `CLIENT` mode on non-production executes on the first call;
    - maintenance off while REST answers 503;
    - a second call on the same key → `PRECONDITION_FAILED`.
- [X] T060 [US4] `application/ServerOperationService.java`, `deleteErrorProcesses` (after T059):
  - the preview lists the count, ≤ 50 ids and the workflows concerned (AS4);
  - an empty set gives `NOTHING_TO_DO` (audited);
  - the set is re-read right before sending, and a different set gives `CONFLICT` with a new
    preview (FR-017);
  - the result names the count INUBIT reports;
  - lock key `node|OPERATION|deleteErrorProcesses`.
  - Failing tests first: `application/ServerOperationDeleteErrorsTest.java` (AS4, empty set,
    changed set, more than 10,000 ids → count only).
- [X] T061 [US4] Tool `mcp/tools/OperateServerTool.java`:
  - schemas `operate_server.{input,output}.json`;
  - `ToolHints.destructive(title)`;
  - announced when `anyWriteEnabled`;
  - the description per the contract (midnight task: its effect not documented by the vendor).
  - Failing tests first: `OperateServerToolTest.java`, `ToolHintsTest`, `ToolAnnouncementTest`.

### manage_tags

- [X] T062 [US4] `CliCommand` tag forms (D-18):
  - `tag` admits `--tagSetActive`, `--tagRemoveActive`, `--tagDelete`, `--tagRemove`,
    `--tagRepositoryPath` (the last three removed after T055);
  - builder methods `tagSetActive(tag, user)`, `tagRemoveActive(user)`, and
    `tagRemoval(kind, tag, Scope)` where `Scope` = group + type | repository path, required
    (removed after T055; the live test builds these forms in `UnlistedTagCommand`);
  - `--tagDiagram` and `--tagWorkflowGroupExclude` are never admitted;
  - `--tagMove` (existing) unchanged.
  - Failing tests first in `CliCommandTest.java`: removal without scope rejected; both forbidden
    options rejected; existing `tag_artifacts` forms unchanged.
- [X] T063 [US4] `adapter/cli/admin/CliTagAdminRunner.java` and `domain/port/TagAdministrationPort.java`:
  - the active tag of a user is read (from `user <name>` or the form found in T055);
  - the objects and versions carrying a tag in a scope come from the version history read the way
    `tag_artifacts` does (`VersionHistoryParser`), together with the count outside the scope;
  - the `Gateway`/`PortSet` set.
  - adds the capability `TAG_ADMINISTRATION` the way T011 added `SERVER_SETTINGS` (label, matrix "not yet
    verified", `NodeOverview`, `list_nodes` enum), with `CapabilityMatrixTest` and `ListNodesToolTest`;
  - Failing tests first: runner and port tests with scripted runs.
- [X] T064 [US4] `application/TagAdministrationService.java` and tool `mcp/tools/ManageTagsTool.java`:
  - schemas `manage_tags.{input,output}.json`;
  - a missing scope gives `INVALID_INPUT` before any read (AS13);
  - before a removal the backup is the tag list (T053), and nothing is sent if it fails (removed
    after T055);
  - the result re-reads inside and outside the scope (AS14);
  - `removeTag`/`deleteTag` are offered only when their rows are `reachable`; the description
    says so (both removed after T055, owner decision IMC-7: unknown actions);
  - destructive; announced when `anyWriteEnabled`.
  - lock key `node|OPERATION|tag:<tag>@<scope>` or `node|OPERATION|activeTag:<user>`; a second
    call on the same key gives `PRECONDITION_FAILED` (test);
  - Failing tests first: `TagAdministrationServiceTest.java` (AS12–AS14, backup failure → nothing
    sent), `ManageTagsToolTest.java`.
- [X] T065 [US4] Cross-cutting safety tests for the two tools:
  - `application/WriteRaceToolsTest.java` +2 (version change → refused, nothing sent);
  - new `application/ChangeToolsProductionRefusalTest.java`: a production refusal test for every
    action of every change tool, parameterized over `ActionCatalog` (SC-004); later stories add
    their tools to it;
  - a "write off" refusal test for every action, in the same class (SC-003);
  - `security/OperationSecretLeakTest.java`.
- [X] T066 [US4] Contracts, flips, docs and PR [BLOCKED: T054, T055]:
  - `OperateV81ContractTest.java`, `TagAdminV81ContractTest.java`;
  - rows flipped, or `--tagRemove`/`--tagDelete` set to `excluded:acts on the whole owner` per
    T055; `debug on|off` is already excluded (T054), no `setDebug` row is flipped;
    `tag --tagDelete`, `tag --tagRemove` and `tag --tagRepositoryPath` are already excluded
    (T055, owner decision IMC-7, research D-18), no `removeTag`/`deleteTag` row is flipped, and
    `tag --tagSetActive`/`--tagRemoveActive` stay `planned` (not verified on the test node);
  - matrix, docs page;
  - `docs/tools.md` sections `operate_server`, `manage_tags`;
  - `docs/setup.md`: write enablement, `CLIENT` mode;
  - `docs/research/inubit-interfaces.md`;
  - `CHANGELOG.md`;
  - `delivered-stories` + US4, with `waits` set on every US4 row still `planned`.

  Then open the US4 PR.

### US4 9.0 follow-up (separate PR after the US4 PR, as for US1–US3)

- [ ] T054a [LIVE-W] [OWNER] [US4] The approved T054 operate forms on the 9.0 test server, each
  command approved:
  - `maintenance -s`, `maintenance on -eq false`, `maintenance off`;
  - `POST /ready/off`, `POST /ready/on`;
  - `trace on`, `trace off`, `trace -l <level>`;
  - `triggerMidnightTask`;
  - `processdelete error` after a `find_processes` preview.

  Into `fixtures/v9_0/{cli,rest}/admin-operate-*` with `.origin` and `V90Cases` entries.
- [ ] T066a [US4] 9.0 contracts and flips (after T054a):
  - `OperateV90ContractTest`;
  - the `v9_0` column of the operate rows flipped to `reachable:operate_server/<action>`;
  - `SERVER_OPERATION` removed from `V9_0_NOT_YET_VERIFIED`;
  - the Versions line of `docs/tools.md` `operate_server`;
  - `9.0-followup` removed from the `waits` of the operate rows.

## Phase 7: User Story 5 – Transfer and repair run-time data (P3) — mandate A

**Goal**: `transfer_runtime_data` exports (a change) and lists, resumes and deletes blocked processes,
also those of an import the operator ran by hand. It does not validate or import an archive (US5, FR-016a,
IMC-64).

**Independent test**: with a fake StartCLI, an export names the archive and returns the operation id
and the host; the blocked processes of an operation id are listed, resumed and deleted; every change
needs the confirmation (US5 AS1, AS2, AS5–AS13).

- [X] T067 [US5] `administration` configuration (D-9, `contracts/configuration-delta.md`):
  - `config/AdministrationConfig.java` with the five areas, on `config/GroupConfig.java` only;
    `config/Defaults.java`, strict booleans in `config/ConfigLoader.java`, warnings and errors in
    `config/ConfigValidator.java`, the line in `config/ConfigSummary.java`;
  - `EffectiveNodeConfig.administration()` replaces the T049 stub;
  - `mcp/tools/ListNodesTool.java`, `application/NodeOverview.java` and `list_nodes.output.json`
    show `administration` per node.
  - An area whose tool is not delivered yet is accepted and has no effect; `docs/setup.md` names
    the delivered ones.
  - Failing tests first: `ConfigLoaderTest`, `ConfigValidatorTest`, `EffectiveNodeConfigTest`,
    `ConfigSummaryTest`, `ListNodesToolTest` (a node-level key is an error; `"yes"` is an error).
- [X] T068 [US5] Unknown outcome (D-29; edge case "gets no answer in time", FR-023, FR-024):
  - `UNKNOWN` in `domain/model/ChangeOutcome.java` and `domain/model/AuditOutcome.java`;
    `ChangeAudit.Call.unknown(text)` closes a `PENDING` record;
  - `domain/model/InubitRefusal.java`: a recorded refusal by INUBIT, a `ToolErrorException` of its own type (D-29);
    `withNode` and `withWarnings` return an `InubitRefusal` again;
  - `application/SendFailure.java` decides `FAILED` or `UNKNOWN` from the type of the error, then from its code (table in
    D-29);
  - `adapter/rest/InubitHttpClient.java` marks a connection that was never opened, so it is
    `FAILED`, not `UNKNOWN`;
  - `operate_server`, `manage_tags` and their schemas stay unchanged (SC-009);
  - `WAITS_ITEM` in `domain/model/CoverageEntry.java` admits `L-1` … `L-36`.
  - Failing tests first: `SendFailureTest` (every `ErrorCode` has a decision; `UNEXPECTED_RESPONSE` as
    `InubitRefusal` → `FAILED`, plain → `UNKNOWN`), `domain/model/InubitRefusalTest` (type, details and code after
    `withNode` and `withWarnings`), `ChangeAuditTest`,
    `ChangeRecordsTest` (data-model.md `ChangeResult.outcome`), `InterfaceCoverageTest`,
    `InubitHttpClientTest` (refused connection against timeout after sending).
- [X] T069 [LIVE-W] [OWNER] [US5] Live set LS-1 (`live-checks.md`): L-9, L-10, L-22, L-23. Neutralize
  into `src/test/resources/fixtures/v8_1/cli/admin-runtime-*`; write the answers into `research.md`.
- [X] T070 [US5] Export filter and `process` forms (D-4, D-5, FR-020) [BLOCKED: T069]:
  - `domain/model/ExportCondition.java` and `ExportFilter.java` per data-model.md
    `ExportCondition.column`, `ExportCondition.equals`, `ExportCondition.in` and
    `ExportFilter.conditions`; `render()` gives `c=v AND c in (a, b)`;
  - `adapter/cli/CliCommand.java`: `process export <fileName> [--excludeModel] --filterExpression
    '<rendered>'`, `listBlocked|resume|deleteBlocked <uuid>`; an export without `--filterExpression`
    cannot be built; `import`, `validateExport`, `--filterProcessIds` and `inFile` are never admitted.
  - Failing tests first: `ExportFilterTest` (each rejected character, limits, rendering),
    `CliCommandTest` (also `process import` and `process validateExport` → refused).
- [X] T071 [US5] Adapter and port:
  - `adapter/cli/admin/CliRuntimeTransferRunner.java` (export bounded by
    `cliExportTimeout`) with `RuntimeExportAnswerParser` and `BlockedListParser` per data-model.md
    `RuntimeExport.operationId` and `RuntimeExport.archivePath`; an export answer
    without a readable operation id is a result of its own, not a parse error;
  - `domain/port/RuntimeTransferPort.java`, `adapter/V81RuntimeTransferAdapter.java`, port recipe;
    capability recipe with
    `RUNTIME_TRANSFER`.
  - Failing tests first: parser and runner tests on the T069 fixtures, `CapabilityMatrixTest`; leak
    check.
- [X] T072 [US5] Reads: `application/RuntimeReadGuard.java` and the read half of
  `application/RuntimeTransferService.java`:
  - `listBlocked` needs the `runtimeData` opt-in, not the write enablement, and is audited (FR-016a); it
    takes the id of an export or of an import run by hand (AS5);
  - an unknown id or an empty list gives "this server reports no blocked processes for that id"
    (AS10).
  - Test double of the port for T072 and T072a: `application/FakeRuntimeTransfer.java`.
  - Failing tests first: `RuntimeReadGuardTest`, `RuntimeTransferReadTest` (AS5, AS10; without
    the opt-in refused; without write enablement allowed).
- [X] T072a [US5] Changes: the change half of `application/RuntimeTransferService.java`, through
  `ChangeGuard` with `Area.RUNTIME_DATA`, always with a server code:
  - `export`: `conditions` missing or empty → refused with the reason of AS11; `excludeModel`
    missing → refused as incomplete (AS12); both before any call to INUBIT;
  - the export preview: conditions, count or "unknown" (L-9), blocking sentence, existing
    archive name (L-23), lost-answer text (AS1, AS13), and for both values of `excludeModel` the sentence that the
    archive can hold workflows, tags, user and configuration data of the whole user group and must be treated as
    confidential; with `excludeModel` also that INUBIT is asked to leave model data out, that the archive can hold the
    data named above all the same, and that the target needs the matching diagrams and modules (AS12, IMC-69). No text
    says that the archive holds no model data; the confirmation is bound to file name,
    conditions and `excludeModel`, and to the count where it is known (FR-017);
  - `resume` and `deleteBlocked`: number and up to 50 ids, re-read before sending, more than 10,000
    → count only; the warnings about the other system (AS6–AS9); nothing blocked →
    `NOTHING_TO_DO` (AS10);
  - the answer `Response.Completed` with `runtimeExport` beside `result` for `export` (data-model.md
    "RuntimeTransfer results"); `ChangeResult` is not changed;
  - a lost answer or an unreadable id → `UNKNOWN` with the text of AS13 in result and audit; never
    sent again; a known operation id is in the audit record (FR-023);
  - lock keys `node|RUNTIME_DATA|<operationId>`, `…|export:<fileName>`.
  - Failing tests first: `RuntimeTransferServiceTest` (one test per scenario AS1, AS2,
    AS6–AS13; for AS12 the preview texts with and without `excludeModel`; `runtimeExport` for `EXECUTED`, `UNKNOWN` and `FAILED`; changed blocked set → `CONFLICT`; second call on the same key →
    `PRECONDITION_FAILED`).
- [X] T073 [US5] Tool `mcp/tools/TransferRuntimeDataTool.java`, tool recipe; announced when some group
  has `administration.runtimeData`. The description names the order of steps, that this server does not
  move, validate or import the archive and the operator does it by hand, the behaviour for an existing archive name and the way to find a lost id.
  - Failing tests first: `TransferRuntimeDataToolTest` (also the output schema: preview, change result with and without
    `runtimeExport`, `page`; the actions `validate` and `import` do not exist), the tests of the tool recipe,
    `security/RuntimeTransferSecretLeakTest`.
- [X] T074 [US5] Delivery recipe for US5: `adapter/RuntimeTransferV81ContractTest.java`; `docs/setup.md`
  (`administration.runtimeData`: without the import and the validation, one read); the coverage rows
  `process validateExport` and `process import` → `excluded` on 8.1 and 9.0, each with its reason (spec
  Background, IMC-64); `delivered-stories` + US5. Then open the PR.

## Phase 8: User Story 6 – Administer objects, libraries and settings (P3) — mandates B to E

**Goal**: `administer_objects` (areas objects and libraries) and `change_server_settings` (area
settings), with uploads from configured folders, named secret entries and a backup before every
delete, rename or replace of an object INUBIT can export (US6).

**Independent test**: with fakes, each change is refused without its area, previews what it
changes, and where INUBIT can export the object a backup exists before the change (US6 AS1–AS21).

### Mandate B – shared inputs from outside the conversation (no tool)

- [X] T075 [US6] `config/UploadsConfig.java` on `config/ProfileConfig.java` (D-9,
  `contracts/configuration-delta.md`): `folders` and `maxBytes` with `Defaults`, `ConfigLoader`,
  `ConfigValidator`, `ConfigSummary`.
  - Failing tests first: `UploadsConfigTest`, `ConfigLoaderTest`, `ConfigValidatorTest`,
    `ConfigSummaryTest`.
- [ ] T076 [US6] `application/UploadFiles.java`, `UploadFile.java`, `UploadType.java`,
  `PrivateUploadCopy.java` (D-11, FR-021):
  - `UploadType` with the eight values and limit keys of data-model.md "UploadType";
  - `open(Path, UploadType)` with the four checks in the order of D-11 and SHA-256 from the same
    open channel; REST uploads stream from this channel;
  - `privateCopy()` for StartCLI uploads: owner-only, hash verified, deleted when the call ends and
    on shutdown;
  - folders empty → `NOT_CONFIGURED`; every other failure → `INVALID_INPUT` naming the rule.
  - Failing tests first: `UploadFilesTest`: link, linked parent, directory, outside the folder, too
    large (one case per type and limit key), empty folders; a file swapped after `open` never reaches INUBIT (POSIX; skipped on
    Windows with a reason); the copy is deleted after success, failure and exception.
- [ ] T077 [US6] Named secret entries (D-10):
  - `domain/model/SecretEntryName.java` (reserved names and suffixes refused);
  - `config/CredentialNames.java`: the `ENTRY` namespace and `allLoginCandidates(ProfileConfig)`;
  - `adapter/NodeSecrets.java` `entry(SecretEntryName, Duration)` behind
    `domain/port/SecretEntryPort.java`: credential store only, value registered with
    `SecretScrubber` first; missing, unreadable or AWS node → `NOT_CONFIGURED` naming entry and
    source, never a value.
  - Failing tests first: `SecretEntryNameTest`; `NodeSecretsEntryTest` (group `test` + node
    `entry-node1` and group `test-entry` + node `node1` never reach a login entry; AWS node; missing
    entry; leak check).
- [ ] T078 [US6] `adapter/rest/InubitHttpClient.java` PUT, DELETE and multipart (D-8):
  - `put`, `delete`, `post` with a body; each verb method asserts `endpoint.method()` (T005
    review; the tests that send GET to `RestEndpoint.LOG` use `MODEL_EXPORT`);
  - `adapter/rest/Multipart.java` streams file parts from an open channel and adds field parts; a
    secret field is never logged;
  - `adapter/rest/ResponseData.java` reads a 200 answer with an error text in `responsedata` for the adapters: a text in the
    recorded refusals the adapter passes → `InubitRefusal` (T068), any other error text → `UNEXPECTED_RESPONSE` (D-8,
    D-29). The lists are filled by the mandates that record them.
  - Failing tests first: `ResponseDataTest` (no error text; a listed refusal; an unknown error text; an empty list),
    `InubitHttpClientWriteTest` (WireMock multipart matching; a generated 50 MiB
    file streamed without loading it; 401/403/404/503; secret field not in the log).
- [ ] T078a [US6] `docs/setup.md` (`uploads`, secret entries, none on AWS nodes), `SECURITY.md`,
  `docs/backlog.md` ("Secret entries for nodes with an AWS Parameter Store source"), `CHANGELOG.md`; the
  texts say that the first tool using them comes with the next mandate. Then open the PR.

### Mandate C – objects

- [ ] T079 [LIVE-W] [OWNER] [US6] Live set LS-2 (`live-checks.md`): L-11 (deletes), L-14, L-20, L-24, into
  `src/test/resources/fixtures/v8_1/{cli,rest}/admin-objects-*`, `…/rest/admin-model-isconnector*` and
  `research.md`.
- [ ] T080 [US6] Forms, adapter and port [BLOCKED: T079]:
  - `domain/model/RenameRequest.java` with the rule per `kind` (data-model.md `RenameRequest.name`,
    `RenameRequest.newName`); `CliCommand`: `rename --rename<Kind> <old> --renameTo <new>` (for files and
    directories the old value is the full path, the new one a name without a path), `import --importMetadata --importFile <path>` with a `PrivateUploadCopy`
    path only;
  - `adapter/rest/RestEndpoint.java` and `adapter/rest/v81/V81ObjectAdministrationAdapter.java` for the
    deletes and, if L-14 succeeded, `POST /isconnector`;
  - `adapter/cli/admin/CliObjectRunner.java`; `domain/port/ObjectAdministrationPort.java`, port
    recipe; capability recipe with `OBJECT_ADMINISTRATION`.
  - Failing tests first: `RenameRequestTest` (each kind: accepted and rejected `name`; a path for a workflow, a
    name for a file; `newName` with `/`, `.`, `..`, a leading `-`), `CliCommandTest`, `RestEndpointTest`, adapter
    and runner tests.
- [ ] T081 [US6] `application/AdministrationBackups.java` (D-15): the backup before every delete,
  rename or replace; on failure nothing is sent. `application/ImportService.java` `restore` accepts an
  `ADMINISTRATION` manifest only on development nodes and only for `WORKFLOW` and `MODULE`.
  - Failing tests first: `AdministrationBackupsTest` (each object kind; failure → nothing sent),
    `RestoreBackupAdministrationTest`.
- [ ] T081a [US6] `application/ObjectAdministrationService.java`, `Area.OBJECTS` (D-24):
  - `deleteWorkflow`, `deleteModule` with exactly one of `version` or `allVersions: true`; neither or
    both → `INVALID_INPUT` (AS2, AS17). The first, the latest and an active version are refused before
    any call, as the vendor documents; a server older than 8.1.6 → `UNSUPPORTED_VERSION`;
  - the delete preview: owner, versions, tags, active flag; for an active workflow the stop sentence and
    the number of running processes from `ProcessQueryPort`, or why it cannot be read (AS2); for a
    module the workflows that use it (AS17);
  - `deleteRepositoryPath` with the file count of a directory (AS16); `rename` with old and new name
    and the referencing objects (AS9); `importMetadata` with the metadata it replaces (AS12);
  - `startIsConnector` only if its row is `reachable`; the preview names workflow, owner, connector,
    file, size and checksum, and says that the workflow runs at once and cannot be undone (AS10);
  - each call admitted with the entries of its variant; lock key `node|OBJECTS|<kind>:<name>`; re-read
    after each change; a metadata import without readable protocol is judged by the re-read, reusing
    `RawOutputReport` (FR-024).
  - Failing tests first: `ObjectAdministrationServiceTest` (AS1, AS2, AS9, AS10, AS12, AS16, AS17;
    backup failure; unknown outcome; second call on the same object).
- [ ] T081b [US6] Tool `mcp/tools/AdministerObjectsTool.java` with the objects actions, tool recipe;
  announced when some group has `objects` or `libraries` (until T086 only `objects`).
  - Failing tests first: `AdministerObjectsToolTest`, the tests of the tool recipe,
    `security/AdministrationSecretLeakTest`.
- [ ] T081c [US6] Delivery recipe for the objects area: `adapter/ObjectsV81ContractTest.java`; the rows
  `delete --deleteWorkflow|--deleteModule` and `DELETE /modules/{id}` → `covered:administer_objects`;
  `docs/setup.md` (`administration.objects`). Then open the PR.

### Mandate D – libraries

- [ ] T082 [LIVE-W] [OWNER] [US6] Live set LS-3: L-21, L-25, into
  `src/test/resources/fixtures/v8_1/{cli,rest}/admin-libraries-*` and `research.md`.
- [ ] T083 [US6] Forms, adapter and port [BLOCKED: T082]:
  - `domain/model/AdministrationInputs.java`: the rules of data-model.md "Inputs of US6 and US7" for the
    fields of the libraries area (`name` for `deleteLibrary`, `pluginName`, `pluginGroup`, `serverClass`,
    `clientClass`, `ruleFileName`, `alias`, `propertyName`, `module`, `owner`);
  - `CliCommand`: `library --deleteAll --type driver|plugin`, `plugin --register|--deregister` with the
    recorded options; `--icon` is not offered (a path on the INUBIT or StartCLI host; row
    `excluded`);
  - `adapter/rest/v81/V81LibraryAdministrationAdapter.java`: `PUT /libraries`,
    `DELETE /libraries/{name}`, `PUT /edirules`, `PUT /keys`; `RestEndpoint` values;
  - `adapter/cli/admin/CliLibraryRunner.java` change methods;
    `domain/port/LibraryAdministrationPort.java`, port recipe; the capability is
    `OBJECT_ADMINISTRATION`;
  - `adapter/cli/admin/LibraryListParser.java` follows the recorded rows; `rowFormatVerified` becomes
    `true` if L-21 was answered.
  - Failing tests first: `AdministrationInputsTest` (each field: accepted, rejected, limit),
    `CliCommandTest`, adapter tests, `CliLibraryRunnerTest`, `LibraryListParserTest`; leak check (key
    password).
- [ ] T084 [US6] `application/LibraryAdministrationService.java`, `Area.LIBRARIES`, libraries:
  - `uploadLibrary`: name, type, size, SHA-256, whether a file of that name exists, that it is replaced
    without a backup, or that the list cannot show it (AS3);
  - `deleteLibrary`: file, type, no backup; a file not in the list is refused; not offered while L-21
    is open (AS20);
  - `deleteAllLibraries`: every file, the confirmation bound to that list; while L-21 is open the
    count only, with the sentence of AS4;
  - `restartNeeded` per T082; lock keys `node|LIBRARIES|<name>`, `…|*:<type>`.
  - Failing tests first: `LibraryAdministrationServiceTest` (AS3, AS4 in both forms, AS20; the
    objects opt-in alone does not admit it; changed list → `CONFLICT`; unknown outcome).
- [ ] T085 [US6] The same service, plug-ins, EDI rules and keys:
  - every field checked by `AdministrationInputs` before the preview and before any call (FR-020);
  - `registerPlugin`, `deregisterPlugin` with the re-read list (AS14);
  - `deployEdiRules`: repository path, existing file backed up first (AS15);
  - `deployKeys`: module, owner, alias, module backed up first, key password from `secretEntry`
    (AS8, FR-022).
  - Failing tests first: `LibraryAdministrationServiceTest` (AS8, AS14, AS15; backup failure →
    nothing sent); leak check (key password, keystore content).
- [ ] T086 [US6] `AdministerObjectsTool` gains the libraries actions (schemas, description, tests of the
  tool recipe); delivery recipe: `adapter/LibrariesV81ContractTest.java`; the rows
  `library --upload|--delete` and `POST /edirules` → `covered:administer_objects`; `docs/setup.md`
  (`administration.libraries`); `docs/tools.md` `read_model_details` if L-21 was answered. Then open
  the PR.

### Mandate E – settings

- [ ] T087 [LIVE-W] [OWNER] [US6] Live set LS-4: L-11 (configuration), L-16, L-26, L-34, into
  `src/test/resources/fixtures/v8_1/{cli,rest}/admin-settings-change-*` and `research.md`.
- [ ] T087a [US6] Complete sessions that end with exit code 1 (IMC-12, D-31; the former T093, needs no recording):
  `CliSettingsRunner.session` and `CliUserRunner.session` judge a session as `CliTagAdminRunner` does; its `ranToExit`
  moves to `adapter/cli/CliSessionParser.java`. `CHANGELOG.md` names the fix for `get_server_settings` and `read_users`.
  Skipped if IMC-12 was released before.
  - Failing tests first: `CliSettingsRunnerTest` (a session with only `dbconnectiontolerance show` and exit code 1 → the
    values are read), `CliUserRunnerTest` (only `user` and `finger`, exit code 1 → read), both with an incomplete session
    → error as today; `CliSessionParserTest`.
- [ ] T088 [US6] Forms, adapter and port (after T087a) [BLOCKED: T087]:
  - `CliCommand`: `threads setNumberOfWorkflowThreads <n>`, `privilegedWorkflows
    setThreadsPercentage <p>`, `dbconnectiontolerance set …` from `domain/model/DbToleranceChange.java` (data-model.md,
    with the limits L-34 recorded); the backup start option only if L-16 found
    a usable form;
  - `RestEndpoint` and `adapter/rest/v81/V81SettingsAdministrationAdapter.java` for
    `PUT /configurations` (changed settings only, never the document read before, D-23) and
    `PUT /license`; `CliSettingsRunner` change methods;
  - `adapter/rest/v81/ConfigurationPatch.java` (D-23): resolves each path of the form the read shows, with `~0` and
    `~1`, against the document just read; builds the partial document with the original keys and the JSON type of
    the current value; refuses what data-model.md "Type of a configuration value" refuses;
    `domain/model/ConfigurationLeaf.java` gives the service path, type and masked value;
  - `domain/port/SettingsAdministrationPort.java`, port recipe; capability recipe with
    `SETTINGS_ADMINISTRATION`.
  - Failing tests first: `DbToleranceChangeTest` (each value: below, at and above its limits), `CliCommandTest`,
    `ConfigurationPatchTest` on the recorded 8.1 and 9.0 answers (a number, a boolean, a text with digits; a key with `/`
    and `+`; two changes in one section; refused: a value of another type, `null`, a list element, a top-level
    list, an object, an unknown path), adapter tests (the sent document holds only the changed settings),
    `CliSettingsRunnerTest`.
- [ ] T089 [US6] `application/SettingsAdministrationService.java`, `Area.SETTINGS`:
  - `setWorkflowThreads`: 1 … licensed threads; above it, or when the licensed number cannot be read,
    refused with that reason (AS5); `setPrivilegedShare`: 0 … 99 (AS11);
  - a login other than root: the preview names the new value and why the current one cannot be read,
    the confirmation is bound to the new value, the result says that it could not be read back and that
    a restart is needed (AS18); if L-26 showed a refusal, the rows are `excluded` and the call is
    refused with that reason (AS19);
  - `setDbConnectionTolerance`: `DbToleranceChange` checked before any call (FR-020); current and new values and the
    shut-down sentence (AS13);
  - `uploadLicense`: current expiry and threads, file, size, checksum; both re-read (AS7);
  - `setBackupStartOption`: in the schema only if L-16 succeeded; otherwise an `excluded` row (AS21);
  - lock key `node|SETTINGS|<action>`.
  - Failing tests first: `SettingsAdministrationServiceTest` (AS5 both reasons, AS7, AS11, AS13 with a value outside the limits, AS18,
    AS19, AS21; unknown outcome).
- [ ] T090 [US6] `changeConfiguration` (D-23, D-30; after T089):
  - 1–20 changes per data-model.md `ConfigurationChange.path`, each path once; `ConfigurationPatch` (T088) checks path
    and type for the preview and again before sending; a masked
    path needs a `secretEntry`, a plain value for it is refused (FR-022);
  - `domain/model/ProtectedSettings.java` lists the refused settings of D-30; a change of one is refused
    before any call; for a setting with an action of its own the error names it: `setPrivilegedShare`,
    `setWorkflowThreads` (with the text LS-4 step 2a decides) or `operate_server` (FR-019, FR-020);
  - preview: current and new value masked on both sides, and the warning of AS6; a value that changed
    since the preview → `CONFLICT`; all changed settings re-read, the others compared by checksum with
    the state before, a difference reported as a warning.
  - Failing tests first: `ConfigurationChangeTest` (AS6; the path form with `~0`, `~1` and `+`, a single `~`, 1 and 20 changes accepted, 0 and 21 and a repeated path refused;
    unknown path, list element and a value of another type → refused, nothing sent; a type that changed since the
    preview → `CONFLICT`), `ProtectedSettingsTest` (one case per listed setting with the action its error names, among them a privileged share of
    120 and a thread number above the license; every name exists in the recorded
    8.1 and 9.0 `admin-configurations.json`); leak check (also the error for a `secretEntry` of the wrong type).
- [ ] T091 [US6] Tool `mcp/tools/ChangeServerSettingsTool.java`, tool recipe, announced when some group
  has `settings`; delivery recipe: `adapter/SettingsChangeV81ContractTest.java`; the row
  `POST /configurations` → `covered:change_server_settings`; `docs/setup.md`
  (`administration.settings`); `SECURITY.md` (refused settings); `delivered-stories` + US6. Then open
  the PR.
  - Failing tests first: `ChangeServerSettingsToolTest`, the tests of the tool recipe,
    `AdministrationSecretLeakTest`.

## Phase 9: User Story 7 – Administer users and groups (P4) — mandates F to H

**Goal**: `administer_users` creates, changes and deletes users, groups and roles, sets passwords
from named entries, imports from files and the directory service, sends and deletes messages, and
never touches the server's own access (US7).

**Independent test**: with fakes, a user is created and deleted with preview and code; no call
takes or returns a password; the login user cannot be changed (US7 AS1–AS14).

### Mandate F – users, groups, roles and passwords

- [ ] T092 [LIVE-W] [OWNER] [US7] Live set LS-5: L-15, L-18, L-27, L-28, L-30, L-31, L-32, into
  `src/test/resources/fixtures/v8_1/{cli,rest}/admin-users-change-*` (session `.stdin` with the password
  replaced) and `research.md`.
- [ ] T093a [US7] Command and session forms (D-7, D-25) [BLOCKED: T092]:
  - `adapter/cli/CliSessionCommand.java` admits `create -cu` with and without `--password` (one form, D-25) and
    `passwd --password <value> <login>`, the password with a value form that takes a `Secret`, so `text()` and `toString()` never hold
    it; the Windows non-ASCII refusal covers every such secret; a truncated session that carries a
    secret returns no output text;
  - `domain/model/AdministrationInputs.java` gains the fields of `administer_users` (`login`, `email`, `group`,
    `role`, `processRole`, `parentGroup`, `basedOn` and the group lists, data-model.md); `email` has its own
    value form in `CliSessionCommand`, because the name pattern has no `@` and no `+`;
  - `CliCommand` never admits `create -cu`; it admits `create -cug`, `-cur`, `user --set…|--add…|--remove…`,
    `delete --deleteUserGroup`, and rejects `--password` and `--encryptedPassword` in every form.
  - Failing tests first: `AdministrationInputsTest`, `CliCommandTest`, `CliSessionCommandTest`,
    `CliRunnerSessionTest`,
    `security/PasswordNeverOnCommandLineTest` (argv and environment of every recorded `LaunchSpec`).
- [ ] T095 [US7] Adapter and port: `adapter/rest/v81/V81UserAdministrationAdapter.java`
  (`DELETE /user/users/{name}` with both reference parameters always sent),
  `adapter/cli/admin/CliUserAdministrationRunner.java`, `domain/port/UserAdministrationPort.java`, port
  recipe; capability recipe with `USER_ADMINISTRATION`. The port offers `additionalGroupsShown()` (L-32), the
  members of a group from the records of all users, and, where LS-5 found the commands, the group list with
  parents (L-30) and the role list (L-31).
  - Failing tests first: adapter and runner tests, `RestEndpointTest`; leak check.
- [ ] T094 [US7] `application/OwnAccess.java` (D-16; after T095, whose port it uses): reads the login user's groups and roles at the
  preview and again before sending; refuses every change of the login user, of its password and of its
  main or additional groups (adding one included), and the deletion of one of its groups; the rule for
  roles per L-15. Not readable → refused. If the server does not show additional groups
  (`UserAdministrationPort.additionalGroupsShown()`, T095; L-32), they are unknown, never "none", and every
  change that depends on them is refused (research D-32). A new group or role with the name of a known group or role
  of the login user is refused; the creation itself does not depend on the additional groups (D-32).
  - Failing tests first: `OwnAccessTest` (each refusal; additional groups unknown; a change between preview
    and send).
- [ ] T096 [US7] `application/UserAdministrationService.java`, `Area.USERS`, create and regroup:
  - `createUser` (without a password: what L-18 found), `createGroup`, `createRole`, `setGroups`,
    `addGroups`, `removeGroups`; the preview names login, group and roles, the parent group or base
    role, the groups before and after; the result re-reads them (AS1, AS9, AS10); without a group or role
    list the result of `createGroup` or `createRole` says "could not be read back" with the reason (L-30,
    L-31, FR-024);
  - `createUser` for a login in `GET /user/users`, compared without regard to case, is refused at the preview
    (`PRECONDITION_FAILED`), and before sending if it appeared since (`CONFLICT`);
  - `createGroup` and `createRole` only if INUBIT refuses an existing name (LS-5 step 1) or the list of L-30 or L-31
    shows that the name is free; otherwise their rows are excluded (D-32);
  - `setGroups`, `addGroups` and `removeGroups` only where additional groups are shown (L-32);
  - `OwnAccess` before every send (AS4); lock keys `node|USERS|user:<login>`, `group:<name>`,
    `role:<name>`.
  - Failing tests first: `UserAdministrationServiceTest` (AS1, AS4, AS9 with and without a
    list, AS10; existing login at the preview and before sending; existing group and role name; additional groups not shown; unknown outcome; second call on the same key).
- [ ] T097 [US7] The same service, deletions:
  - `deleteUser`: both reference choices required; the preview names the numbers of owned workflows and
    repository entries, what is cleaned up, what happens to the owned workflows (L-27), and that the user
    record has no backup; the owned objects are backed up first through `AdministrationBackups` (exports
    by owner); a cleanup whose affected objects cannot be listed is refused; the result comes from
    re-reading the list (AS5, FR-018);
  - `deleteGroup`: refused with the numbers if the group has members, subgroups, workflows or repository
    entries, or if one cannot be read; preview with the parent group; re-read (AS14). Offered only if L-30 and
    L-32 were answered with yes; otherwise the row is excluded (fallbacks in LS-5).
  - Failing tests first: `UserDeletionServiceTest` (AS5, AS14; backup failure → nothing sent).
- [ ] T098 [US7] Passwords from named entries: `setPassword` and `createUser` with `secretEntry` through
  the session form; a missing entry is refused before any call (AS3); the audit names the entry (AS2);
  the login user is refused (AS4). If L-28 showed a visible value: not built, rows `excluded:secret only
  on a visible command line`.
  - Failing tests first: `UserPasswordServiceTest` (AS1 with entry, AS2, AS3, AS4),
    `PasswordNeverOnCommandLineTest`; leak check.
- [ ] T098a [US7] Tool `mcp/tools/AdministerUsersTool.java`, tool recipe, announced when some group has
  `users`; no password field in either schema.
  - Failing tests first: `AdministerUsersToolTest`, the tests of the tool recipe,
    `security/UserAdminSecretLeakTest`.
- [ ] T098b [US7] Delivery recipe: `adapter/UserAdminV81ContractTest.java`; `delete --deleteUser` →
  `covered:administer_users`; `passwd --encryptedPassword` → `excluded` (FR-022); `create -o` →
  `excluded:interactive only`; `passwd` without an option → `excluded:interactive only`;
  `docs/setup.md` (`administration.users`), `SECURITY.md`. Then open the PR.

### Mandate G – imports and directory synchronisation

- [ ] T099 [LIVE-W] [OWNER] [US7] Live set LS-6: L-12, L-13, into
  `src/test/resources/fixtures/v8_1/cli/admin-users-import-*` and `research.md`.
- [ ] T100 [US7] Reading an import file [BLOCKED: T099]:
  - `domain/port/UserImportFilePort.java` with `adapter/archive/v81/UserImportFileParser.java`: logins,
    groups and roles of a user or group file, the servers of an LDAP details file with masked secrets;
    hardened XML; a file it cannot read completely → `INVALID_INPUT`;
  - `application/UserImportCheck.java` reads only the `PrivateUploadCopy` and refuses a file with the
    login user, its group or one of its roles, naming which (AS6, FR-019b);
  - `CliCommand`: `import --importUser|--importUserGroup <parent> --importFile <path>
    --overwriteUserRoles true|false`, `--importLDAPDetails --importFile <path>`, `--syncLDAPUsers`.
  - `UserAdministrationPort` gains `importUsers`, `importGroups`, `importLdapDetails` and `syncLdapUsers`;
    `adapter/cli/admin/CliUserAdministrationRunner.java` sends them, bounded by `cliExportTimeout` like the existing
    imports; `adapter/cli/admin/UserImportAnswerParser.java` reads the answers T099 recorded and uses the existing
    `ImportProtocolParser` if they hold its table. An answer it cannot read goes masked to
    `application/RawOutputReport.java`, as in T081a, and T100a judges the import by the re-read. The user and group
    imports are built under the condition of T100a.
  - Failing tests first: `UserImportFileParserTest`, `UserImportCheckTest` (each of the three; swap
    after the check → the checked copy is sent), `CliCommandTest`, `UserImportAnswerParserTest`,
    `CliUserAdministrationRunnerTest` (each command on the T099 fixtures; no answer in time).
- [ ] T100a [US7] `application/UserImportService.java`, `importUsers` and `importGroups`; built only if L-30,
  L-31 and L-32 were answered with yes, otherwise the rows are excluded (fallbacks in LS-5) and T100 builds
  only the part for `importLdapDetails`:
  - `parentGroup` and `overwriteRoles` required, no default (AS11);
  - the preview: parent group, choice, numbers and names, each new or existing, the changed ones first;
    bounded, with the number left out;
  - the confirmation is bound to the checksum and to which names exist (FR-017); the result re-reads the
    names; no readable protocol → judged by the re-read with a warning, else `UNKNOWN` (FR-024);
  - lock key `node|USERS|*`.
  - Failing tests first: `UserImportServiceTest` (AS6, AS11; changed set → `CONFLICT`; missing
    protocol).
- [ ] T100b [US7] The same service, `importLdapDetails` and `syncLdapUsers`:
  - both refused unless the login user is shown as internal (AS7, AS12);
  - details preview: directory servers masked, details present already or not readable (AS12);
  - synchronisation preview: number of users, how many the directory manages if readable, affected users
    unknown, no backup; login, group, additional groups and roles of every user read before and after;
    a part that cannot be read for all users is named, for example the additional groups on 8.1 (L-32; AS13,
    FR-017).
  - Failing tests first: `DirectorySyncServiceTest` (AS7 both ways and undeterminable, AS12, AS13).
- [ ] T100c [US7] `AdministerUsersTool` gains the actions (schemas, description, tests of the tool recipe);
  delivery recipe: `adapter/UserImportV81ContractTest.java`; the action of `import --importUser` for
  users is noted in the row's comment. Then open the PR.

### Mandate H – messages

- [ ] T101 [LIVE-W] [OWNER] [US7] Live set LS-7: L-17, L-29, L-33, L-35, L-36, into
  `src/test/resources/fixtures/v8_1/cli/admin-messages-*` and `research.md`.
- [ ] T102 [US7] Message reads (US2 AS6) [BLOCKED: T101]:
  - `CliCommand`: `msglist`, `msgread <id>`, sent in script mode, the form of LS-7 step 2 (D-20; the session form named in
    T032 is not used); the id per data-model.md `messageId`;
  - built only if L-35 shows a message in a later client run; if only while another session of the recipient is open, the
    description and an empty page say so; otherwise the rows are excluded (LS-7) and this task ends there;
  - `adapter/cli/admin/MessageListParser.java` and `CliUserRunner`; `UserDirectoryPort`;
    `application/UserReadService.java`; the views `messages` and `message` of `read_users` with `messageId`
    in its schemas, once L-17 is recorded; the text is masked and bounded, and the description names the
    read mark if `msgread` sets one (FR-008);
  - the description of the view `logins` follows L-36 (D-34): it says so if Workbench logins are not listed, or if the
    name is not the INUBIT login; `adapter/cli/admin/WhoParser.java` follows the form of the Workbench row recorded in LS-7
    step 0, where it differs from the row of StartCLI's own connection.
  - Failing tests first: `MessageListParserTest`, `CliUserRunnerTest`, `UserReadServiceTest`,
    `ReadUsersToolTest`, `ReadUsersOutputSchemaTest`, `CliCommandTest`, `WhoParserTest` (LS-7 step 0); leak check (message text) in
    `security/ReadUsersSecretLeakTest`.
- [ ] T102a [US7] Message changes (after T102, whose list the deletions show in their preview):
  - `adapter/cli/CliSessionCommand.java` admits `msgsend -s <subject> <text>` through one method of its own that
    quotes both values with the form L-33 recorded (research D-33); `CliCommand` never admits `msgsend`;
    `msgsend -f` is never admitted (row `excluded:reads a file on the StartCLI client`);
  - `CliCommand`: `msgdel <id>`, `msgdel -a`, in script mode as recorded in LS-7 step 4; not built, rows excluded, if L-17 or
    L-35 ended in its fallback without a message list;
  - `UserAdministrationPort` gains `sendMessage`, `deleteMessage` and `deleteAllMessages`;
    `adapter/cli/admin/CliUserAdministrationRunner.java` sends the first through the session and the other two as commands;
  - `sendMessage` is built only if L-36 showed on 8.1 that `--who` lists a Workbench login by its INUBIT login; otherwise
    it is not offered and the row `msgsend -s` is excluded (fallback L-36 of LS-7, D-34);
  - its `ActionSpec` declares the entries `msgsend -s` and `-who`, so the gate refuses it before any call where the
    logins are not readable (9.0 until T103d);
  - `domain/model/MessageRequest.java` and `application/UserMessageService.java` through
    `UserAdministrationPort`: `sendMessage` per data-model.md `MessageRequest.subject` and
    `MessageRequest.text`; the preview names the logged-in users (`UserDirectoryPort.loggedIn()`), subject and
    text, and says that the message goes to everyone logged in when it is sent; the confirmation is bound to subject and text (AS8);
    if the logins cannot be read, there is no preview and no code, and nothing is sent; an empty list is named as empty;
    `recipients` only if L-29 needs it, with the rule of data-model.md; on Windows a non-ASCII character in subject or
    text is refused as not yet verified, unless L-33 was recorded with a Windows client (D-33); not offered if L-33 ended in its fallback (LS-7);
  - `deleteMessage`; `deleteAllMessages` as a bulk change over the listed ids (FR-017); the audit holds at
    most 200 characters of the text.
  - Failing tests first: `CliSessionCommandTest` (`'`, `"`, `\` and a leading `-` in subject and in text stay
    one argument; a line break is refused), `UserMessageServiceTest` (AS8, each limit, `recipients` where L-29
    needs it, a non-ASCII text on Windows and on Linux, changed message list →
    `CONFLICT`, logins not readable → error without a code, no login listed → the preview says so),
    `AdministerUsersToolTest` (9.0 with the row `-who` excluded → `UNSUPPORTED_VERSION`, nothing sent),
    `CliCommandTest`, `CliUserAdministrationRunnerTest` (each command on the T101 fixtures).
- [ ] T102b [US7] `AdministerUsersTool` gains the actions; delivery recipe:
  `adapter/MessagesV81ContractTest.java`. US7 joins `delivered-stories` in T104 (from then on no `planned`
  row is allowed). Then open the PR.

## Phase 10: Polish & cross-cutting concerns

- [ ] T103 [LIVE-W] [OWNER] 9.0 for US4 to US7 (mandate I): the live set LS-8 (`live-checks.md`), with
  T054a and T066a:
  - run the approved sets, neutralize, fixtures with `.origin`, catalogue entries;
  - research.md "Live recording T103 (9.0, <date>)": the answers per set, and every difference from the 8.1 form with
    the parser or adapter it concerns; T103b to T103d take their failing tests from this list;
  - a difference the caller must know goes into the description of the tool, with its test (T066a, T103b to T103d). A
    difference that changes a schema or an action needs a Question card. Excepted are only the results of L-36 that D-34
    decides, and `sendMessage` only if mandate H built it (T103d);
  - **not built on 8.1, possible on 9.0** (D-34): an action or a view that A to H did not build, because its 8.1 check
    ended in the fallback, is not built here, even if the same check is answered with yes on 9.0. A Question card decides
    first, with the 9.0 recording as evidence; until the answer its 9.0 rows stay `planned` with the check in `waits`, and
    the gate refuses it. The card blocks mandate J, because T104 allows no `planned` row; the rest of mandate I goes on.
- [ ] T103b [US5] 9.0 for run-time data [BLOCKED: T103]: parser and adapter differences; the `v9_0` rows of US5 flipped,
  or excluded with the reason found; `RUNTIME_TRANSFER` on 9.0 (capability recipe); the version lines of
  `docs/tools.md` and the delivery recipe.
  - Failing tests first: `adapter/RuntimeTransferV90ContractTest`; one parser or runner test per difference.
- [ ] T103c [US6] 9.0 for objects, libraries and settings [BLOCKED: T103]: the same for the rows of US6,
  `OBJECT_ADMINISTRATION` and `SETTINGS_ADMINISTRATION`.
  - Failing tests first: `adapter/ObjectsV90ContractTest`, `adapter/LibrariesV90ContractTest`,
    `adapter/SettingsChangeV90ContractTest`; one test per difference.
- [ ] T103d [US7] 9.0 for users, imports and messages [BLOCKED: T103]: the same for the rows of US7 and
  `USER_ADMINISTRATION`; the fallbacks of LS-5 to LS-7 decided for 9.0 on their own.
  - Recipients of `sendMessage` on 9.0 (L-36, D-34), one of two results:
    - Workbench login listed by its INUBIT login, for the view: the 9.0 row `-who` becomes `reachable:read_users/logins`;
      `adapter/cli/admin/WhoParser.java` takes the column widths from the header line (64 on 8.1, 65 on 9.0); `application/UserReadService.java` and
      `mcp/tools/ReadUsersTool.java` offer the view `logins` on 9.0 and say that StartCLI's own connection is not listed.
      For the action, if mandate H built `sendMessage`: it is offered, and the preview of
      `application/UserMessageService.java` says that the login of this call is not in the list. If H did not build it
      (L-36 or L-33 ended in its fallback on 8.1): Question card by the rule "not built on 8.1" of T103, no work on it before;
    - otherwise: `sendMessage` is not offered on 9.0, the 9.0 row `msgsend -s` is excluded with the reason of D-34, the
      view `logins` stays refused, and the description of `administer_users` names the missing action on 9.0.
  - `importUsers` and `importGroups` are built in T100a only if L-30, L-31 and L-32 were answered with yes on 8.1. L-32 is
    already yes on 9.0 (T024). If they were not built and all three are yes on 9.0, the same rule of T103 applies.
  - Another quoting form on 9.0 (L-33) changes `adapter/cli/CliSessionCommand.java` (the form per version, the 8.1 form
    unchanged), another session answer `adapter/cli/CliSessionParser.java`, another format of the import file (L-12)
    `adapter/archive/v81/UserImportFileParser.java`. A difference that needs a file outside touch set I needs a Question card.
  - Failing tests first: `adapter/UserAdminV90ContractTest`, `adapter/UserImportV90ContractTest`,
    `adapter/MessagesV90ContractTest`; one test per difference (`CliSessionCommandTest`,
    `CliSessionParserTest` and `UserImportFileParserTest` where their class changes). For L-36 on the 9.0 recording: listed →
    `WhoParserTest`, `UsersV90ContractTest`, `UserReadServiceTest`, `UserMessageServiceTest` (the preview names the login
    and the missing own connection; only if H built the action); not listed → `AdministerUsersToolTest` (`sendMessage` on 9.0 →
    `UNSUPPORTED_VERSION` with the reason, nothing sent) and `UsersV90ContractTest` as today. Then open the PR.
- [ ] T103a [LIVE-W] [OWNER] Live set LS-9 (`live-checks.md`, mandate J), steps 1 and 2: L-4 and L-19. The
  smoke steps 3 to 5 follow in T107. Recordings into `src/test/resources/fixtures/{v8_1,v9_0}/{cli,rest}/` under the prefixes named
  there and into `research.md`; a recorded active-tag pair flips its rows for `manage_tags` (with
  `ActiveTagParser` following the recorded row) with a case in
  `adapter/TagAdminV81ContractTest.java`.
- [ ] T104 Coverage completion (SC-001, FR-027): `delivered-stories` + US7, so
  `InterfaceCoverageCheckTest` runs with all seven stories delivered. No `planned` row and no `waits` value other than `-` are left: every row is
  `reachable`, `covered`, `undocumented` or `excluded`. A live check still open here gets its
  fallback from `live-checks.md` (L-4 and L-19: LS-9, L-20: LS-2, the others in the set of their story). A fallback that raises
  a Question card (L-10, L-11, L-33, and the rule "not built on 8.1" of T103) is applied only after the answer. Remove the
  backlog entry "Further read access to INUBIT" from `docs/backlog.md`.
- [ ] T105 [P] `live/AdministrationLiveTest.java` (`@Tag("live")`, opt-in, refused for production
  groups):
  - reads of US1–US3;
  - the one reversible change of LS-9 step 3 (trace level set and back); the test is built here and run in T107;
  - `docs/live-tests.md`.
- [ ] T106 [P] `README.md` tool list and capability overview; `SECURITY.md` summary of the new
  protections (areas, uploads, secret entries, own-access rule).
- [ ] T107 [LIVE-W: LS-9 steps 3 to 5] [BLOCKED: T105] Final validation:
  - all quickstart tests green;
  - the smoke steps 1–8 of `quickstart.md` run once on the test servers (step 5 through `AdministrationLiveTest`, LS-9
    step 3) and noted in its validation
    record;
  - the SC-001…SC-009 checklist written into `reviews/implementation.md`;
  - the tool count compared with the T001 reference (+9, SC-007).

## Dependencies

- **Phase 1 → Phase 2 → Phase 3 (US1)**: Phase 2 blocks every story.
- **Stories**: in priority order, one PR each (FR-004). The code dependencies are:
  - US2 needs T012 (session);
  - US3 needs T011;
  - US4 introduces the change infrastructure T048–T053, used by US5, US6 and US7;
  - US5 introduces the `administration` config (T067) and the unknown outcome (T068), used by US6
    and US7;
  - mandate B introduces uploads (T075, T076), secret entries (T077) and the REST write methods
    (T078), used by US6 and US7;
  - US7 needs `CliUserRunner` (T032) from US2 and `AdministrationBackups` (T081) from US6.
- **Live tasks**: a live set of US5 to US7 comes first in its mandate and blocks it (plan.md
  "Mandates"): T069, T079, T082, T087, T092, T099, T101, T103, T103a. T054a runs with LS-8; T046b
  follows T103a, T046c uses the answer of T079.
- **Mandates**: A → B → C → D → E → F → G → H → I → J, one at a time. Real needs: C needs B (uploads, REST
  DELETE) and A (opt-in, unknown outcome); D needs C (tool, backups); E needs B; F needs B (secret
  entries), C (backups) and T087a of E (sessions); G and H need F. The rest of the order avoids parallel work on the shared
  files named in plan.md.
- **PR merges**: a PR may merge with rows still `planned` while its live check is open (the
  action is then not offered). Phase 10 needs all of them.

## Parallel opportunities

- **Phase 2**: T004→T005 and T006→T007→T008/T009 run in parallel; T012 and T013 are independent
  of both.
- **US1**: T015 first; then T016, T017 and T018 side by side (different files, all use T015's
  records); T014 (live) at any time.
- **US2**: T029 first; then T030 and T031 side by side.
- **US3**: T040, T040a and T045 [P] beside T041 (separate files: the module and library parsers;
  `ProcessQuery`, `ProcessInstance`, `QueueLogRowParser`; `InterfaceCoverage`, `VersionGate`;
  `CliCommand`). T045a not beside T045 (both change `InterfaceCoverageTest`). T045b after T040a
  and T045.
- **US4**: T048, T050 [P]. Then `operate_server` (T056–T061) and `manage_tags` (T062–T064)
  after T049–T053, with serial points: T062 after T056 (`CliCommand.java`, `CliCommandTest.java`)
  and T063 after T058 (the `Gateway`/`PortSet` set).
- **US5 to US7**: no `[P]` task. Every mandate changes the same shared files, and the tasks inside a
  mandate build on each other. The live sets can be recorded early and beside other mandates.

Never run two Maven builds at the same time in the same checkout.

## Implementation strategy

- **MVP**: Phases 1–3 (US1). The coverage list and its tests, the REST registry, the session, the
  secret rules and `get_server_settings` on 8.1. This is the first PR; it already shows every
  open entry on `docs/interface-coverage.md`.
- **Next increments**: US2 and US3 (reads, no risk), then US4 (first changes, introduces the
  shared change infrastructure), then the mandates A to J. Each ends with its PR, is merged after green CI and
  can be released on its own.
- **Live checks** run early and in parallel. An increment does not wait for its 9.0 recordings:
  9.0 rows flip in T026, T066a and T103b to T103d.
- **Stop points**: after each phase, a code review of the phase diff and an update of
  `reviews/implementation.md`. Push after each finished task.
