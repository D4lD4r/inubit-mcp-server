package de.dadecker.inubit.mcp.mcp.tools;

import static de.dadecker.inubit.mcp.mcp.tools.DiagnosisToolFixture.assertMatchesOutputSchema;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.dadecker.inubit.mcp.application.ChangeChallenges;
import de.dadecker.inubit.mcp.application.RuntimeTransferService.BlockedList;
import de.dadecker.inubit.mcp.application.RuntimeTransferService.Request;
import de.dadecker.inubit.mcp.application.RuntimeTransferService.Response;
import de.dadecker.inubit.mcp.application.WriteChallengeRegistry;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.ChangeOutcome;
import de.dadecker.inubit.mcp.domain.model.ChangePreview;
import de.dadecker.inubit.mcp.domain.model.ChangeResult;
import de.dadecker.inubit.mcp.domain.model.Channel;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.Page;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import de.dadecker.inubit.mcp.mcp.ToolHints;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Feature 022 T073: {@code transfer_runtime_data} over MCP (contracts/mcp-tools-delta.md
 * "transfer_runtime_data", spec US5) — the description, the input schema, the arguments that reach
 * the service and the output schema of a preview, a change result and a page.
 */
@Timeout(60)
class TransferRuntimeDataToolTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String TOOL = "transfer_runtime_data";
    private static final NodeId TEST = NodeId.parse("test/node1");
    private static final String ID = "7f3a2c10-1111-2222-3333-444455556666";
    private static final String FILE = "move.zip";
    private static final String REASON = "migration";
    private static final String CODE = "abcdefghij0123456789_-";
    private static final Instant EXPIRES = Instant.parse("2026-11-18T08:10:00Z");
    private static final UUID AUDIT = UUID.fromString("00000000-0000-4000-8000-000000000001");

    private static final String DESCRIPTION = "Move the run-time data of running processes and"
        + " repair what that leaves blocked, on ONE INUBIT {node} (`node`: `<{group}>/<{node}>`),"
        + " with one `action`: export (`fileName`, `conditions`, `excludeModel`, all three"
        + " required) writes the run-time data of the processes that meet all conditions into a"
        + " .zip archive in the backup folder of the INUBIT host and blocks those processes;"
        + " listBlocked (`operationId`, `offset`, `limit`) lists the blocked processes; resume"
        + " and deleteBlocked (`operationId`) resume or delete them. `operationId` is the id of an"
        + " export here, or of an import the operator ran here by hand. Order of steps: export on"
        + " the source {node}; the operator moves the archive and imports it by hand on the target;"
        + " resume on the target; deleteBlocked on the source. If the transfer is given up, resume"
        + " on the source instead. The MCP server does not move, validate or import the archive;"
        + " the operator does that by hand (`process validateExport`, `process import`). The MCP"
        + " server sees only the {node} a call names. An archive of the same name in the backup"
        + " folder is overwritten without a notice. The archive can hold workflows, tags, user and"
        + " configuration data and must be treated as confidential. If the answer to an export is"
        + " lost, do not repeat the call before it is clarified; the operation id is in INUBIT's"
        + " trace log (INFO, 'Starting export of runtime data. Operation ID: ...') and in"
        + " `archive.properties` in the archive. export, resume and deleteBlocked need a `reason`"
        + " (stored in the audit log), write access (production only with write.productionOptIn)"
        + " and two calls, also with `confirmationMode` `CLIENT`: the first only returns a preview"
        + " and a confirmation code; call again with the same inputs and `confirmationCode` to"
        + " execute. If the blocked processes changed meanwhile, the CONFLICT error carries a new"
        + " preview in its details. listBlocked is a read without reason or code and needs no"
        + " write access. Every action needs `administration.runtimeData` on the {group}.";

    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final List<String> reads = new CopyOnWriteArrayList<>();
    private volatile Supplier<Response> response = () -> new Response.Preview(exportPreview());
    private volatile Supplier<BlockedList> page = () -> blockedList(2);
    private McpTestClient client;

    @BeforeEach
    void setUp() {
        client = McpTestClient.start(List.of(tool()), new SecretScrubber());
        client.initialize();
    }

    @AfterEach
    void tearDown() {
        client.close();
    }

    private TransferRuntimeDataTool tool() {
        return new TransferRuntimeDataTool(request -> {
            requests.add(request);
            return response.get();
        }, (node, operationId, offset, limit, mcpClient) -> {
            reads.add(String.join(" ", node, operationId, String.valueOf(offset), limit.toString(),
                mcpClient.orElse("-")));
            return page.get();
        });
    }

    // --- description and annotations ----------------------------------------------------------

    @Test
    void theToolIsDestructiveAndDescribedInFull() {
        TransferRuntimeDataTool tool = tool();

        assertThat(tool.name()).isEqualTo(TOOL);
        assertThat(tool.annotations()).isEqualTo(
            ToolHints.destructive("Transfer run-time data of an INUBIT {node}"));
        assertThat(tool.descriptionText()).isEqualTo(DESCRIPTION);
    }

    // --- input schema -------------------------------------------------------------------------

    @Test
    void theSchemaRefusesBadInputsBeforeTheService() {
        List<Map<String, Object>> calls = new ArrayList<>(List.of(
            with(export(), "node", "test"),
            // IMC-64: neither the validation nor the import of an archive is an action
            with(export(), "action", "validate"),
            with(export(), "action", "import"),
            call("validate", Map.of("fileName", FILE)),
            call("import", Map.of("fileName", FILE)),
            with(export(), "fileName", "/tmp/move.zip"),
            with(export(), "fileName", "move.tar"),
            with(export(), "conditions", List.of(Map.of("column", "orderKey"))),
            with(export(), "conditions", List.of(Map.of("column", "orderKey", "equals", "a",
                "in", List.of("b")))),
            with(export(), "conditions", List.of(Map.of("column", "orderKey", "equals", "a b"))),
            with(export(), "conditions", List.of(Map.of("column", "orderKey", "in", List.of()))),
            with(export(), "excludeModel", "no"),
            with(export(), "operationId", ID),
            with(export(), "filterExpression", "1=1"),
            with(export(), "reason", "first line\nsecond line"),
            with(export(), "confirmationCode", "short"),
            without(export(), "reason"),
            without(export(), "action"),
            without(export(), "node"),
            call("resume", Map.of()),
            call("resume", Map.of("operationId", "1234; drop")),
            without(call("deleteBlocked", Map.of("operationId", ID)), "reason"),
            call("resume", Map.of("operationId", ID, "fileName", FILE)),
            call("resume", Map.of("operationId", ID, "limit", 5)),
            list(Map.of("reason", REASON)),
            list(Map.of("confirmationCode", CODE)),
            list(Map.of("limit", 101)),
            list(Map.of("limit", 0)),
            list(Map.of("offset", -1))));

        for (Map<String, Object> arguments : calls) {
            JsonNode result = client.callTool(TOOL, arguments);
            assertThat(result.path("isError").asBoolean()).as(arguments.toString()).isTrue();
            assertThat(result.path("content").get(0).path("text").asString())
                .as("the schema, not the service's ToolError: %s", arguments)
                .doesNotContain("\"code\"");
        }
        assertThat(requests).as("the changes were not called").isEmpty();
        assertThat(reads).as("the read was not called").isEmpty();
    }

    /** US5 AS11, AS12: the service refuses these with their reason, and audits the refusal. */
    @Test
    void anExportWithoutConditionsOrExcludeModelReachesTheService() {
        client.callTool(TOOL, without(export(), "conditions"));
        client.callTool(TOOL, with(export(), "conditions", List.of()));
        client.callTool(TOOL, without(export(), "excludeModel"));

        assertThat(requests).hasSize(3);
    }

    // --- arguments ----------------------------------------------------------------------------

    @Test
    void theActionFieldsTheReasonTheCodeAndTheMcpClientReachTheService() {
        client.callTool(TOOL, export());
        client.callTool(TOOL, with(call("resume", Map.of("operationId", ID)),
            "confirmationCode", CODE));
        client.callTool(TOOL, call("deleteBlocked", Map.of("operationId", ID)));

        assertThat(requests).containsExactly(
            new Request("test/node1", "export", Map.of("fileName", FILE, "excludeModel", false,
                "conditions", List.of(Map.of("column", "orderKey", "equals", "4711"))), REASON,
                Optional.empty(), Optional.of("mcp-test-client/1.0")),
            new Request("test/node1", "resume", Map.of("operationId", ID), REASON,
                Optional.of(CODE), Optional.of("mcp-test-client/1.0")),
            new Request("test/node1", "deleteBlocked", Map.of("operationId", ID), REASON,
                Optional.empty(), Optional.of("mcp-test-client/1.0")));
        assertThat(reads).isEmpty();
    }

    @Test
    void listBlockedGoesToTheReadWithItsPage() {
        client.callTool(TOOL, list(Map.of()));
        client.callTool(TOOL, list(Map.of("offset", 100, "limit", 20)));

        assertThat(reads).containsExactly(
            "test/node1 " + ID + " 0 OptionalInt.empty mcp-test-client/1.0",
            "test/node1 " + ID + " 100 OptionalInt[20] mcp-test-client/1.0");
        assertThat(requests).isEmpty();
    }

    // --- output -------------------------------------------------------------------------------

    @Test
    void anExportPreviewHasTheChangePreviewShape() {
        JsonNode preview = structured(client.callTool(TOOL, export())).path("preview");

        assertThat(preview.path("area").asString()).isEqualTo("runtime_data");
        assertThat(preview.has("affected")).isFalse();
        assertThat(preview.path("confirmation").path("code").asString()).isEqualTo(CODE);
    }

    @Test
    void aResumePreviewNamesTheAffectedProcesses() {
        response = () -> new Response.Preview(resumePreview(3));

        JsonNode preview = structured(client.callTool(TOOL,
            call("resume", Map.of("operationId", ID)))).path("preview");

        assertThat(preview.path("affected").path("count").asInt()).isEqualTo(3);
    }

    @Test
    void anExportResultStandsBesideItsRuntimeExport() {
        response = () -> completed("export", ChangeOutcome.EXECUTED, Optional.of(
            new RuntimeExport(Optional.of(ID), Optional.of("inubit.example.test"), FILE,
                Optional.of("/opt/inubit/backup/move.zip"))));

        JsonNode content = structured(client.callTool(TOOL, export()));

        assertThat(content.path("result").path("outcome").asString()).isEqualTo("EXECUTED");
        assertThat(content.path("runtimeExport").path("operationId").asString()).isEqualTo(ID);
        assertThat(content.path("runtimeExport").path("archivePath").asString()).endsWith(FILE);
    }

    @Test
    void anUnknownExportHasARuntimeExportWithoutAnOperationId() {
        response = () -> completed("export", ChangeOutcome.UNKNOWN, Optional.of(
            new RuntimeExport(Optional.empty(), Optional.empty(), FILE, Optional.empty())));

        JsonNode content = structured(client.callTool(TOOL, export()));

        assertThat(content.path("result").path("outcome").asString()).isEqualTo("UNKNOWN");
        assertThat(content.path("runtimeExport").path("fileName").asString()).isEqualTo(FILE);
        assertThat(content.path("runtimeExport").has("operationId")).isFalse();
    }

    @Test
    void aResultWithoutARuntimeExportLeavesItOut() {
        for (ChangeOutcome outcome : List.of(ChangeOutcome.EXECUTED, ChangeOutcome.FAILED,
            ChangeOutcome.NOTHING_TO_DO, ChangeOutcome.UNKNOWN)) {
            response = () -> completed("resume", outcome, Optional.empty());

            JsonNode content = structured(client.callTool(TOOL,
                call("resume", Map.of("operationId", ID))));

            assertThat(content.has("runtimeExport")).isFalse();
            assertThat(content.path("result").path("outcome").asString())
                .isEqualTo(outcome.name());
        }
    }

    @Test
    void aPageOfBlockedProcessesHasThePageShape() {
        page = () -> blockedList(120);

        JsonNode content = structured(client.callTool(TOOL, list(Map.of("limit", 100))));

        assertThat(content.path("node").asString()).isEqualTo("test/node1");
        assertThat(content.path("operationId").asString()).isEqualTo(ID);
        assertThat(content.path("source").asString()).isEqualTo("CLI");
        assertThat(content.path("page").path("items")).hasSize(100);
        assertThat(content.path("page").path("items").get(0).path("processId").asString())
            .isEqualTo("1000");
        assertThat(content.path("page").path("total").asInt()).isEqualTo(120);
        assertThat(content.path("page").path("nextOffset").asInt()).isEqualTo(100);
    }

    /** A {@code CONFLICT} carries its fresh preview without a catch in the tool. */
    @Test
    void aConflictCarriesTheFreshPreviewInTheErrorDetails() {
        ChangeChallenges challenges = new ChangeChallenges(new WriteChallengeRegistry(
            Clock.fixed(Instant.parse("2026-11-18T08:10:30Z"), ZoneOffset.UTC)));
        ChangeChallenges.Conflict conflict = catchThrowableOfType(ChangeChallenges.Conflict.class,
            () -> challenges.confirmOrConflict("before", "after", "fingerprint",
                resumePreview(2), Duration.ofMinutes(10)));
        response = () -> {
            throw conflict;
        };

        JsonNode result = client.callTool(TOOL, with(call("resume", Map.of("operationId", ID)),
            "confirmationCode", CODE));

        JsonNode error = JSON.readTree(result.path("content").get(0).path("text").asString())
            .path("error");
        assertThat(error.path("code").asString()).isEqualTo("CONFLICT");
        @SuppressWarnings("unchecked")
        Map<String, Object> asOutput = Map.of("preview",
            JSON.treeToValue(error.path("details").path("preview"), Map.class));
        assertThat(DiagnosisToolFixture.validateOutputSchema(TOOL, JSON.valueToTree(asOutput))
            .valid()).isTrue();
    }

    // --- helpers ------------------------------------------------------------------------------

    /** The structured content of {@code result}, validated against the output schema. */
    private static JsonNode structured(JsonNode result) {
        assertMatchesOutputSchema(TOOL, result);
        return result.path("structuredContent");
    }

    private static ChangePreview exportPreview() {
        return preview("export", "run-time data export " + FILE, Optional.empty());
    }

    private static ChangePreview resumePreview(int blocked) {
        return preview("resume", "blocked processes of " + ID, Optional.of(
            ChangePreview.Affected.of(java.util.stream.IntStream.range(0, blocked)
                .mapToObj(String::valueOf).toList())));
    }

    private static ChangePreview preview(String action, String target,
        Optional<ChangePreview.Affected> affected) {
        return new ChangePreview(TEST, TOOL, action, "runtime_data", target, "before",
            "requested", affected, List.of("effect"), "none",
            Optional.of(new ChangePreview.Confirmation(CODE, EXPIRES)), List.of());
    }

    private static Response completed(String action, ChangeOutcome outcome,
        Optional<RuntimeExport> runtimeExport) {
        return new Response.Completed(new ChangeResult(TEST, TOOL, action, "target", outcome,
            "before", "answer", Optional.of("after"), Optional.empty(), OptionalInt.empty(),
            Optional.empty(), ChangeResult.RestartNeeded.FALSE, AUDIT), runtimeExport,
            List.of());
    }

    /** The first page of 100 of {@code total} blocked processes. */
    private static BlockedList blockedList(int total) {
        List<BlockedProcess> items = java.util.stream.IntStream.range(0, Math.min(total, 100))
            .mapToObj(i -> BlockedProcess.of(String.valueOf(1000 + i))).toList();
        return new BlockedList(TEST, ID, new Page<>(items, 0, 100, OptionalLong.of(total), false,
            false, total > 100 ? OptionalInt.of(100) : OptionalInt.empty()), Channel.CLI,
            List.of("a warning"));
    }

    private static Map<String, Object> export() {
        return call("export", Map.of("fileName", FILE, "excludeModel", false, "conditions",
            List.of(Map.of("column", "orderKey", "equals", "4711"))));
    }

    private static Map<String, Object> list(Map<String, Object> more) {
        Map<String, Object> arguments = without(call("listBlocked", Map.of("operationId", ID)),
            "reason");
        arguments.putAll(more);
        return arguments;
    }

    private static Map<String, Object> call(String action, Map<String, Object> fields) {
        Map<String, Object> arguments = new HashMap<>(fields);
        arguments.put("node", "test/node1");
        arguments.put("action", action);
        arguments.put("reason", REASON);
        return arguments;
    }

    private static Map<String, Object> with(Map<String, Object> arguments, String key,
        Object value) {
        Map<String, Object> changed = new HashMap<>(arguments);
        changed.put(key, value);
        return changed;
    }

    private static Map<String, Object> without(Map<String, Object> arguments, String key) {
        Map<String, Object> changed = new HashMap<>(arguments);
        changed.remove(key);
        return changed;
    }
}
