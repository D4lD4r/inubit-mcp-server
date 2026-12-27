package de.dadecker.inubit.mcp.mcp.tools;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.domain.model.Terminology;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * T025 (feature 004): docs/tools.md describes the five development tools as the code announces
 * them, with the confirmation, the failure model and the rollback semantics, and lists every
 * error code; docs/setup.md documents the development settings, owners, end-to-end tests and
 * backups. T028 (research D-26): no owner kind any more — every owner, user or user group, is
 * imported with {@code --importUser}. Feature 005 (T003, research D-15): the deployment codes
 * {@code CHAIN_VIOLATION}, {@code SOURCE_INCONSISTENT} and {@code DEPLOY_LOCKED} are in the
 * catalogue as well (described in full with {@code deploy_release}, T029). Feature 018 (T032,
 * FR-022): {@code find_partners} is the eighteenth tool, quoted as announced, with its masking,
 * the limits of the equality statement, the name collisions of the REST export and its audit
 * records, and {@code get_inventory_item} documents its {@code partnerUsage}. Feature 022 (T027,
 * FR-027): {@code get_server_settings} is the twenty-third tool, quoted as announced, with its
 * parts, fields and errors, the role it needs and its state per version as the production matrix
 * declares it. T038 (US2): {@code read_users} is the twenty-fourth tool, with its views, fields,
 * errors and state per version in the same way. T047 (US3): {@code read_model_details} is the
 * twenty-fifth tool, with its actions, fields, errors and state per version in the same way, and
 * {@code find_processes} quotes its description with {@code userColumn} and describes the column.
 * T066 (US4): {@code operate_server} and {@code manage_tags} are the thirty-first and thirty-second
 * tools, quoted as announced, with their actions, fields, errors and state per version as the
 * production matrix declares it; docs/setup.md names their write settings and {@code CLIENT}.
 * T073 (US5): {@code transfer_runtime_data} is the thirty-third tool, quoted as announced, with
 * its actions, fields, errors and state per version in the same way; docs/setup.md names the audit
 * outcome {@code UNKNOWN}.
 * Feature 026 (T021, FR-012): {@code get_inventory_item} is quoted with its new description, and
 * docs/tools.md describes the {@code management} section of a module and the
 * {@code managedModules} of a system diagram field by field, with the capability
 * {@code module_management} and its state per version as the production matrix declares it.
 * Feature 028 (T017, FR-011): the descriptions of {@code import_artifacts}, {@code set_active} and
 * {@code restore_backup} are quoted with the missing-protocol sentence, and docs/tools.md says how
 * an import without a readable StartCLI protocol is judged. T027 (FR-011): the same for
 * {@code deploy_release} and the restore of a deployment backup, and the changelog says so.
 */
class DevelopmentToolsReferenceTest {

    private static final Path TOOLS = Path.of("docs/tools.md");
    private static final Path SETUP = Path.of("docs/setup.md");

    /** The text with quote markers and line breaks folded into single spaces. */
    private static String folded(Path file) throws IOException {
        return Files.readString(file).replaceAll("\\n> ?", " ").replaceAll("\\s+", " ");
    }

    /** The folded part of {@code text} from {@code heading} up to the next level-2 heading. */
    private static String section(String text, String heading) {
        int start = text.indexOf(heading);
        assertThat(start).as(heading).isNotNegative();
        int end = text.indexOf(" ## ", start + heading.length());
        return end < 0 ? text.substring(start) : text.substring(start, end);
    }

    @Test
    void theDescriptionsAreQuotedAsRenderedAndListed() throws IOException {
        String reference = folded(TOOLS);

        for (String description : new String[] {ImportArtifactsTool.DESCRIPTION,
            RestoreBackupTool.DESCRIPTION, SetActiveTool.DESCRIPTION,
            TagArtifactsTool.DESCRIPTION, RunE2eTestTool.DESCRIPTION,
            DeployReleaseTool.DESCRIPTION}) {
            assertThat(reference).contains("[acme] " + Terminology.DEFAULT.render(description));
        }
        assertThat(reference).contains("| [`import_artifacts`](#import_artifacts) |",
            "| [`restore_backup`](#restore_backup) |", "| [`set_active`](#set_active) |",
            "| [`tag_artifacts`](#tag_artifacts) |", "| [`run_e2e_test`](#run_e2e_test) |",
            "| [`deploy_release`](#deploy_release) |",
            "All thirty-three tools");
    }

    @Test
    void findPartnersIsQuotedAsRenderedAndDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains(
            "[acme] " + Terminology.DEFAULT.render(FindPartnersTool.DESCRIPTION),
            "| [`find_partners`](#find_partners) |", "## `find_partners`",
            "../specs/018-partner-management-read/contracts/find_partners.md",
            "| `find_partners`, the partner usage of `get_inventory_item` (feature 018) |"
                + " `partner_management` |");
        // masking, the equality statement and its limits, workflows by name, name collisions
        assertThat(reference).contains("**`fieldType`** is not `String`",
            "the same secret stored in different forms",
            "It is made **on INUBIT 8.1 only**", "\"equality\": \"not verified on 9.0.3\"",
            "match technical workflows **by name only**",
            "The REST model export selects a diagram **by name only**");
        // the carry-overs of the reviews
        assertThat(reference).contains("**share one `cliExportTimeout`**",
            "A field **masked on any compared node is not searched**",
            "`onlyOn` means \"compared alone\", **not \"absent on the other nodes\"**",
            "**next to the clouds of the system diagrams that were read**",
            "**An error of a Partner Management export carries no `excerpt`**");
        // get_inventory_item.partnerUsage
        assertThat(reference).contains("| `partnerUsage` |", "`partnerManagementNode`",
            "`3 × timeout + cliExportTimeout`", "**the read goes on and fills the cache**",
            "The partner usage is **not audited**");
    }

    @Test
    void getServerSettingsIsQuotedAsRenderedAndDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains(
            "[acme] " + Terminology.DEFAULT.render(GetServerSettingsTool.DESCRIPTION),
            "| [`get_server_settings`](#get_server_settings) |",
            "`get_server_settings`, `read_users`, `read_model_details`, `operate_server`,"
                + " `manage_tags` and `transfer_runtime_data` of feature 022 [their delta]("
                + "../specs/022-full-interface-coverage/contracts/mcp-tools-delta.md)",
            "| `get_server_settings` | `server_settings` |", "`reading server settings`",
            "`get_server_settings` is **offered only if**");
        String section = section(reference, "## `get_server_settings`");
        // every input and output field
        assertThat(section).contains("`target`", "`parts`", "`configurationSection`", "`node`",
            "`license`", "`expiryDate`", "`licensedThreads`", "`licensee`", "`workflowThreads`",
            "`privilegedWorkflows`", "`percentage`", "`workflows`", "`truncated`",
            "`dbConnectionTolerance`", "`faultThreshold`", "`dropRatePercent`",
            "`dropIntervalSeconds`", "`blockingQueueSize`", "`version`", "`memoryUsedPercent`",
            "`maintenanceMode`", "`serverTime`", "`configuration`", "`sections`", "`section`",
            "`values`", "`path`", "`value`", "`masked`", "`maskedCount`", "`sources`",
            "`unavailable`", "`warnings`", "`error`", "`serverUpdate`");
        // the role, the coverage page and the errors the tool uses
        assertThat(section).contains("\"System Administrator\"", "\"CLI login access\"",
            "[interface-coverage.md](interface-coverage.md)", "`readOnlyHint: true`",
            "| `INVALID_INPUT` |", "| `TARGET_UNKNOWN` |", "| `UNSUPPORTED_VERSION` |",
            "| `CLI_UNAVAILABLE` |", "| `FORBIDDEN` |", "| `NOT_FOUND` |",
            "| `MAINTENANCE_MODE` |", "| `UNEXPECTED_RESPONSE` |",
            "| `AUTH_FAILED`, `TLS_ERROR`, `UNREACHABLE`, `TIMEOUT` |", "**Example prompts**");
        // the state per version follows the production matrix (flipped in T025 / T026)
        CapabilityMatrix matrix = CapabilityMatrix.production();
        for (String line : List.of("8.1", "9.0")) {
            boolean verified = matrix.state(InubitVersion.parse(line + ".0"),
                Capability.SERVER_SETTINGS) == SupportState.SUPPORTED;
            assertThat(section).contains("- INUBIT " + line + ": "
                + (verified ? "supported" : "not yet verified"));
        }

        assertThat(folded(SETUP)).contains("`get_server_settings` reads the license and the"
            + " configuration only with the INUBIT role \"System Administrator\"");
    }

    @Test
    void readUsersIsQuotedAsRenderedAndDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains(
            "[acme] " + Terminology.DEFAULT.render(ReadUsersTool.DESCRIPTION),
            "| [`read_users`](#read_users) |", "| `read_users` | `user_directory` |",
            "`reading users`", "`read_users` is **offered only if**");
        String section = section(reference, "## `read_users`");
        // every input and output field
        assertThat(section).contains("`target`", "`view`", "`users`", "`user`", "`logins`",
            "`login`", "`offset`", "`limit`", "`node`", "`sources`", "`page`", "`items`",
            "`nextOffset`", "`group`", "`superGroup`", "`roles`", "`email`", "`personal`",
            "`name`", "`value`", "`masked`", "`unavailable`", "`part`", "`reason`", "`since`",
            "`warnings`", "`loggedIn`");
        // personal fields only in `user`, the --who rows, the message views, paging and errors
        assertThat(section).contains("only in the view `user`", "`Toolset`", "`--who`",
            "`--nwho`", "L-17", "at most 25", "\"CLI login access\"",
            "[interface-coverage.md](interface-coverage.md)", "`readOnlyHint: true`",
            "| `INVALID_INPUT` |", "| `TARGET_UNKNOWN` |", "| `UNSUPPORTED_VERSION` |",
            "| `CLI_UNAVAILABLE` |", "| `FORBIDDEN` |", "| `NOT_FOUND` |",
            "| `MAINTENANCE_MODE` |", "| `UNEXPECTED_RESPONSE` |",
            "| `AUTH_FAILED`, `TLS_ERROR`, `UNREACHABLE`, `TIMEOUT` |", "**Example prompts**");
        // the state per version follows the production matrix (flipped in T037)
        CapabilityMatrix matrix = CapabilityMatrix.production();
        for (String line : List.of("8.1", "9.0")) {
            boolean verified = matrix.state(InubitVersion.parse(line + ".0"),
                Capability.USER_DIRECTORY) == SupportState.SUPPORTED;
            assertThat(section).contains("- INUBIT " + line + ": "
                + (verified ? "supported" : "not yet verified"));
        }
    }

    @Test
    void readModelDetailsIsQuotedAsRenderedAndDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains(
            "[acme] " + Terminology.DEFAULT.render(ReadModelDetailsTool.DESCRIPTION),
            "| [`read_model_details`](#read_model_details) |",
            "| `read_model_details` | `model_details` |", "`reading model details`",
            "`read_model_details` is **offered only if**");
        String section = section(reference, "## `read_model_details`");
        // every input and output field
        assertThat(section).contains("`target`", "`action`", "`module`", "`libraries`",
            "`diagram`", "`moduleId`", "`libraryType`", "`offset`", "`limit`", "`node`",
            "`source`", "`name`", "`type`", "`parentId`", "`connections`", "`id`", "`targetId`",
            "`properties`", "`value`", "`truncated`", "`masked`", "`maskedCount`", "`page`",
            "`items`", "`file`", "`total`", "`nextOffset`", "`rowFormatVerified`", "`warnings`");
        // the masking, the missing module name, the live checks and the errors
        assertThat(section).contains("`Password`", "`GET /model/nodeByName/{diagram}/{module}`",
            "L-19", "L-20", "L-21", "at most 100", "\"CLI login access\"",
            "[interface-coverage.md](interface-coverage.md)", "`readOnlyHint: true`",
            "| `INVALID_INPUT` |", "| `TARGET_UNKNOWN` |", "| `UNSUPPORTED_VERSION` |",
            "| `CLI_UNAVAILABLE` |", "| `NOT_FOUND` |", "| `FORBIDDEN` |",
            "| `MAINTENANCE_MODE` |", "| `UNEXPECTED_RESPONSE` |",
            "| `AUTH_FAILED`, `TLS_ERROR`, `UNREACHABLE`, `TIMEOUT` |", "**Example prompts**");
        // the state per version follows the production matrix (8.1 flipped in T046)
        CapabilityMatrix matrix = CapabilityMatrix.production();
        for (String line : List.of("8.1", "9.0")) {
            boolean verified = matrix.state(InubitVersion.parse(line + ".0"),
                Capability.MODEL_DETAILS) == SupportState.SUPPORTED;
            assertThat(section).contains("- INUBIT " + line + ": "
                + (verified ? "supported" : "not yet verified"));
        }
    }

    @Test
    void theManagementSectionAndManagedModulesAreQuotedAndDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains(
            "[acme] " + Terminology.DEFAULT.render(GetInventoryItemTool.DESCRIPTION),
            "[acme] " + Terminology.DEFAULT.render(ReadModelDetailsTool.DESCRIPTION),
            "| the management check of `get_inventory_item` and `read_model_details`"
                + " (`management`, `managedModules`; feature 026) | `module_management` |",
            "`checking module management`");
        String item = section(reference, "## `get_inventory_item`");
        assertThat(item).contains("| `management` |", "| `managedModules` |",
            "### Module management (feature 026)");
        // every field of the management section (contracts/management-section.md §1)
        assertThat(item).contains("`status`", "`managed`", "`not_managed`", "`unknown`",
            "`complete`", "`owner`", "`collectedAt`", "`systemDiagramsChecked`",
            "`systemDiagramsNotRead`", "`firstNotRead`", "`elements`", "`systemDiagram`",
            "`element`", "`connectorType`", "`settings`", "`differing`", "`central`", "`module`",
            "`comparisonUnavailable`", "`warnings`", "`reason`", "`truncated`");
        // every field of managedModules (§2)
        assertThat(item).contains("`nodeId`", "`linked`", "`found`", "`error`",
            "`moduleListUnavailable`", "`unavailable`", "`sdExtSystem`");
        // the warnings, the budget, the cache, the module list and the audit
        assertThat(item).contains("`managed more than once`",
            "`cannot be attributed to a single module`", "`type does not match`",
            "`incomplete: further management cannot be ruled out`", "`4 × timeout`",
            "`management:<owner>`", "**never starts the StartCLI module export**",
            "The management check is **not audited**");
        assertVersionStates(item, Capability.MODULE_MANAGEMENT);
        // read_model_details points to the same section
        assertThat(section(reference, "## `read_model_details`")).contains("`management`",
            "[the management section](#module-management-feature-026)");
    }

    @Test
    void findProcessesQuotesItsDescriptionAndDescribesTheUserColumn() throws IOException {
        String section = section(folded(TOOLS), "## `find_processes`");

        assertThat(section).contains(
            "[acme] " + Terminology.DEFAULT.render(FindProcessesTool.DESCRIPTION),
            "| `userColumn` | integer 1–5 |", "| `userColumnValue` |", "`userDefined<i>`",
            "`ps -u <i>`", "[coverage page](interface-coverage.md)",
            "`userColumn unavailable (UNSUPPORTED_VERSION):");
    }

    @Test
    void operateServerIsQuotedAsRenderedAndDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains(
            "[acme] " + Terminology.DEFAULT.render(OperateServerTool.DESCRIPTION),
            "| [`operate_server`](#operate_server) |",
            "| `operate_server` (feature 022) | `server_operation` |", "`operating the server`");
        String section = section(reference, "## `operate_server`");
        // every action, input and output field
        assertThat(section).contains("`setMaintenance`", "`setReadiness`", "`setTrace`",
            "`setTraceLevel`", "`triggerMidnightTask`", "`deleteErrorProcesses`", "`node`",
            "`action`", "`on`", "`executeQueued`", "`ready`", "`level`", "`reason`",
            "`confirmationCode`", "`preview`", "`result`", "`warnings`", "`target`", "`before`",
            "`requested`", "`affected`", "`ids`", "`truncated`", "`effects`", "`backup`",
            "`confirmation`", "`outcome`", "`inubitAnswer`", "`after`", "`reReadFailed`",
            "`affectedCount`", "`restartNeeded`", "`auditId`");
        // the recorded 8.1.17 forms, debug excluded, the coverage page and the errors
        assertThat(section).contains("503 `No Service.`", "`debug on|off` is not offered",
            "\"and N more\"", "[interface-coverage.md](interface-coverage.md)",
            "`destructiveHint: true`", "| `INVALID_INPUT` |", "| `TARGET_UNKNOWN` |",
            "| `PRODUCTION_PROTECTED` |", "| `WRITE_DISABLED` |", "| `UNSUPPORTED_VERSION` |",
            "| `PRECONDITION_FAILED` |", "| `CONFIRMATION_INVALID` |", "| `CONFLICT` |",
            "| `INTERNAL` |", "**Example prompts**");
        assertVersionStates(section, Capability.SERVER_OPERATION);
    }

    @Test
    void manageTagsIsQuotedAsRenderedAndDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains(
            "[acme] " + Terminology.DEFAULT.render(ManageTagsTool.DESCRIPTION),
            "| [`manage_tags`](#manage_tags) |",
            "| `manage_tags` (feature 022) | `tag_administration` |", "`managing tags`");
        String section = section(reference, "## `manage_tags`");
        assertThat(section).contains("`setActiveTag`", "`removeActiveTag`", "`user`", "`tag`",
            "`removeTag`", "`deleteTag`", "`TagNameWasNotFound`", "L-4", "`NOT_FOUND`",
            "`PRECONDITION_FAILED`");
        assertVersionStates(section, Capability.TAG_ADMINISTRATION);

        assertThat(folded(SETUP)).contains("`operate_server` and `manage_tags` (feature 022,",
            "with `CLIENT` (non-production only) the first call executes without a preview");
    }

    @Test
    void transferRunTimeDataIsQuotedAsRenderedAndDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains(
            "[acme] " + Terminology.DEFAULT.render(TransferRuntimeDataTool.DESCRIPTION),
            "| [`transfer_runtime_data`](#transfer_runtime_data) |",
            "| `transfer_runtime_data` (feature 022) | `runtime_transfer` |");
        String section = section(reference, "## `transfer_runtime_data`");
        assertThat(section).contains("`export`", "`listBlocked`", "`resume`", "`deleteBlocked`",
            "`node`", "`fileName`", "`conditions`", "`column`", "`equals`", "`in`",
            "`excludeModel`", "`operationId`", "`offset`", "`limit`", "`reason`",
            "`confirmationCode`", "`preview`", "`result`", "`runtimeExport`", "`warnings`",
            "`page`", "`processId`", "`host`", "`archivePath`", "`UNKNOWN`", "`NOTHING_TO_DO`",
            "`administration.runtimeData`", "| `NOT_CONFIGURED` |", "| `CONFLICT` |",
            "| `PRECONDITION_FAILED` |", "| `UNSUPPORTED_VERSION` |");
        assertVersionStates(section, Capability.RUNTIME_TRANSFER);

        assertThat(folded(SETUP)).contains("`UNKNOWN` (feature 022,");
    }

    /** The state per version follows the production matrix (US4: 8.1 flipped in T066). */
    private static void assertVersionStates(String section, Capability capability) {
        CapabilityMatrix matrix = CapabilityMatrix.production();
        for (String line : List.of("8.1", "9.0")) {
            boolean verified = matrix.state(InubitVersion.parse(line + ".0"), capability)
                == SupportState.SUPPORTED;
            assertThat(section).contains("- INUBIT " + line + ": "
                + (verified ? "supported" : "not yet verified"));
        }
    }

    @Test
    void theFailureModelRollbackAndConfirmationAreDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(reference).contains("created artifacts are not removed",
            "`failure`", "`rollback`", "`createdNotRemoved`", "`backupRef`",
            "`confirmationCode`", "`development.confirmation`", "`--importUser`",
            "user group", "`TIME_WINDOW_UNCERTAIN`", "`X-Inubit-Mcp-Test-Id`");
        assertThat(reference).doesNotContain("`ownerKind`", "not yet supported",
            "`--importUserGroup '");
        // T029 (research D-26): tags per whole diagram group, reused, never removed
        assertThat(reference).contains("an existing tag name is reused",
            "the same tag in other diagram groups stays", "nothing is removed")
            .doesNotContain("`removedAgain`", "--tagDelete '", "never moving an existing tag");
        // T030: import_artifacts with an optional tag for a diagram group
        assertThat(reference).contains("a module import with `tag` is refused",
            "`tag` `{name, applied, workflows, modules, failure}`", "`applied: false`",
            "the import is not undone");
    }

    @Test
    void aMissingImportProtocolIsDescribed() throws IOException {
        String reference = folded(TOOLS);

        // the development intro: step 9 and the failure model (contracts/protocol-missing.md)
        assertThat(reference).contains("if StartCLI prints **no readable import protocol**",
            "**Missing import protocol (feature 028).**",
            "`StartCLI printed no readable import protocol (<reason>); the import was verified by"
                + " re-export; raw output in <file>`",
            "`StartCLI printed no readable import protocol (<reason>); the import was not"
                + " verified; raw output in <file>`",
            "`The rollback re-import printed no readable StartCLI protocol (<reason>); the"
                + " rollback was decided by re-export; raw output in <file>`",
            "`.reports/cli-output-<auditId>-import.txt`",
            "`.reports/cli-output-<auditId>-rollback.txt`",
            "`[truncated: <size> bytes, <kept> bytes kept]`",
            "`<size>` is the size of the masked stream", "`protocolWarning.<n>`",
            "`the raw StartCLI output could not be kept (<why>)`");
        // each tool section says how its import is judged
        for (String tool : List.of("import_artifacts", "set_active", "restore_backup")) {
            assertThat(section(reference, "## `" + tool + "`")).as(tool)
                .contains("**No readable import protocol** (feature 028)");
        }
    }

    @Test
    void aMissingImportProtocolOnTheDeploymentPathIsDescribed() throws IOException {
        String reference = folded(TOOLS);

        assertThat(section(reference, "## `deploy_release`")).contains(
            "**No readable import protocol** (feature 028)",
            "`.reports/cli-output-<auditId>-<group>-<node>-step<k>.txt`",
            "`.reports/cli-output-<auditId>-<group>-<node>-rollback<k>.txt`",
            "`The <mode> step of <group> printed no readable StartCLI protocol (<reason>); it was"
                + " verified by re-export; raw output in <file>`",
            "it was not judged: the deployment stopped at a later step",
            "`VERIFY_MISMATCH` at `verify`");
        assertThat(section(reference, "## `restore_backup`")).contains(
            "`.reports/cli-output-<auditId>-<group>-<node>-restore<k>.txt`",
            "`The restore re-import <k> (<label>) printed no readable StartCLI protocol (<reason>);"
                + " the restore was decided by re-export; raw output in <file>`");
        assertThat(reference).doesNotContain("still treat an import without a readable protocol",
            "still treats a re-import without a readable protocol");
        assertThat(Files.readString(Path.of("CHANGELOG.md")).replaceAll("\\s+", " "))
            .contains("`deploy_release` and the restore of a deployment backup");
    }

    @Test
    void everyErrorCodeIsDocumented() throws IOException {
        String reference = folded(TOOLS);

        for (ErrorCode code : ErrorCode.values()) {
            assertThat(reference).as(code.name()).contains("`" + code.name() + "`");
        }
        assertThat(reference).contains("| `CHAIN_VIOLATION` |", "| `SOURCE_INCONSISTENT` |",
            "| `DEPLOY_LOCKED` |");
    }

    @Test
    void theSetupDocumentsTheDevelopmentSettings() throws IOException {
        String setup = folded(SETUP);

        assertThat(setup).contains("### Development settings", "`development.enabled`",
            "`development.confirmation`", "`e2eTests`", "`e2e.soap.baseUrl`", "`--importUser`",
            "_E2E_USERNAME", "_E2E_PASSWORD", "~/.inubit-mcp/<profile>/backups", "30 days",
            "development: on (confirmation SERVER)");
        assertThat(setup).doesNotContain("`owners.<name>`", "Owner kinds", "not yet supported");
    }

    @Test
    void theSetupDocumentsTheFindPartnersAuditRecordsAndBudget() throws IOException {
        String setup = folded(SETUP);

        assertThat(setup).contains("`find_partners` (step `EXECUTE`, no `PENDING`) records these"
                + " cases:", "**one record per targeted or compared node**",
            "`callId` (shared by all records of one call)",
            "`details` (`fromCache`, `systemDiagramsRead`, `partnersReturned`, `valuesMasked`)",
            "\"capability\":\"find_partners\"", "**share this one budget**");
    }
}
