package de.dadecker.inubit.mcp.mcp.tools;

import static de.dadecker.inubit.mcp.mcp.tools.DiagnosisToolFixture.assertMatchesOutputSchema;
import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.application.FakeServer;
import de.dadecker.inubit.mcp.application.ImportHarness;
import de.dadecker.inubit.mcp.domain.model.WritePolicy;
import de.dadecker.inubit.mcp.domain.port.VersionHistoryPort;
import de.dadecker.inubit.mcp.mcp.McpTestClient;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * T018 (feature 004, contracts/mcp-tools-delta.md): {@code import_artifacts} over MCP —
 * destructive annotations, the contract description and input schema, the challenge and the
 * result as structured content validated against the output schema, refusals as tool errors.
 *
 * <p>T028 (feature 008): {@code repositoryPaths} as the third scope.
 *
 * <p>T017 (feature 028, contracts/protocol-missing.md §6): the description says how an import
 * without a readable StartCLI protocol is judged.
 */
@Timeout(60)
class ImportArtifactsToolTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String DESCRIPTION = "[acme] Import the changed workflows of ONE"
        + " diagram group (with their changed or new modules), or changed single modules, or the"
        + " new and changed repository files at or below paths relative to the owner's"
        + " repository root, from the workspace into ONE development node. Repository files"
        + " that the imported modules reference, also indirectly, go along; sending a"
        + " repository file always needs a preview with a server code. The server checks the"
        + " files, refuses on conflicts (changed on the server or open in the Workbench), backs"
        + " up, imports only what changed, verifies by re-export and rolls back on failure."
        + " Secrets are taken from the node. The preview also lists what the node has already:"
        + " `existing` (new in the workspace, updated as a new version) and `identical` (same"
        + " content, not sent; the workflows are bound to it as it is). If StartCLI prints no"
        + " readable import protocol, the import is judged by the verify re-export and reported"
        + " with a warning that names the raw-output file.";

    /** The repository path pattern of every tool input (contracts/mcp-tools-delta.md). */
    private static final String PATH = "^[A-Za-z0-9_.][A-Za-z0-9_.\\- ]{0,199}"
        + "(/[A-Za-z0-9_.][A-Za-z0-9_.\\- ]{0,199})*$";

    @TempDir
    Path temp;

    private final List<AutoCloseable> closeables = new ArrayList<>();

    @AfterEach
    void close() throws Exception {
        for (AutoCloseable closeable : closeables) {
            closeable.close();
        }
    }

    private McpTestClient client(ImportHarness harness) {
        McpTestClient client = McpTestClient.start(List.of(new ImportArtifactsTool(
            harness.service())));
        closeables.add(client);
        client.initialize();
        return client;
    }

    private ImportHarness edited() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        harness.edit(harness.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
        return harness;
    }

    private static JsonNode tool(McpTestClient client) {
        return client.listTools().path("tools").get(0);
    }

    private static JsonNode structured(JsonNode result) {
        assertThat(result.path("isError").asBoolean()).as(result.toString()).isFalse();
        return result.path("structuredContent");
    }

    private static JsonNode toolError(JsonNode result) {
        assertThat(result.path("isError").asBoolean()).as(result.toString()).isTrue();
        return JSON.readTree(result.path("content").get(0).path("text").asString())
            .path("error");
    }

    @Test
    void theToolIsDestructiveWithTheContractDescriptionAndSchema() throws IOException {
        McpTestClient client = client(edited());

        JsonNode tool = tool(client);
        assertThat(tool.path("name").asString()).isEqualTo("import_artifacts");
        assertThat(tool.path("description").asString()).isEqualTo(DESCRIPTION);
        JsonNode annotations = tool.path("annotations");
        assertThat(annotations.path("destructiveHint").asBoolean()).isTrue();
        assertThat(annotations.path("idempotentHint").asBoolean()).isFalse();
        assertThat(annotations.path("readOnlyHint").asBoolean()).isFalse();
        assertThat(annotations.path("openWorldHint").asBoolean()).isTrue();
        JsonNode schema = tool.path("inputSchema");
        assertThat(schema.path("required")).extracting(JsonNode::asString)
            .containsExactlyInAnyOrder("node", "reason");
        assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();
        JsonNode properties = schema.path("properties");
        assertThat(properties.path("reason").path("maxLength").asInt()).isEqualTo(500);
        assertThat(properties.path("reason").path("pattern").asString())
            .isEqualTo("^[^#@\\u0000-\\u001F\\u007F]{1,500}$");
        assertThat(properties.path("modules").path("maxItems").asInt()).isEqualTo(50);
        assertThat(properties.path("confirmationCode").path("pattern").asString())
            .isEqualTo("^[A-Za-z0-9_-]{22}$");
        // review m3: the names StartCLI quoting can carry, as in export_artifacts
        String value = "^[A-Za-z0-9_.][A-Za-z0-9_.\\- ]{0,199}$";
        assertThat(properties.path("owner").path("pattern").asString()).isEqualTo(value);
        assertThat(properties.path("diagramGroup").path("pattern").asString()).isEqualTo(value);
        JsonNode module = properties.path("modules").path("items").path("properties");
        assertThat(module.path("name").path("pattern").asString()).isEqualTo(value);
        assertThat(module.path("pluginType").path("pattern").asString()).isEqualTo(value);
    }

    @Test
    void theSchemaRejectsBothScopesAndUnknownKeysBeforeTheTool() throws IOException {
        ImportHarness harness = edited();
        McpTestClient client = client(harness);

        for (Map<String, Object> arguments : List.<Map<String, Object>>of(
            Map.of("node", "dev/node1", "reason", "x"),
            Map.of("node", "dev/node1", "reason", "x", "diagramGroup", "GRP-01",
                "modules", List.of(Map.of("name", "Module-0001"))),
            Map.of("node", "dev", "reason", "x", "diagramGroup", "GRP-01"),
            Map.of("node", "dev/node1", "reason", "x", "diagramGroup", "GRP-01", "force", true),
            Map.of("node", "dev/node1", "reason", "a###b", "diagramGroup", "GRP-01"),
            Map.of("node", "dev/node1", "reason", "x", "diagramGroup", "GRP'01"),
            Map.of("node", "dev/node1", "reason", "x", "diagramGroup", "GRP-01", "owner",
                "-jdoe"),
            Map.of("node", "dev/node1", "reason", "x", "modules",
                List.of(Map.of("name", "Module/0001"))))) {
            assertThat(client.callTool("import_artifacts", arguments).path("isError")
                .asBoolean()).as(arguments.toString()).isTrue();
        }
        assertThat(harness.cli.launches()).isEmpty();
    }

    @Test
    void theFirstCallReturnsTheChallengeAndTheSecondTheResult() throws IOException {
        ImportHarness harness = edited();
        harness.confirmation = WritePolicy.Confirmation.SERVER;
        McpTestClient client = client(harness);
        harness.exportGroup();

        JsonNode challenge = structured(client.callTool("import_artifacts", Map.of("node",
            "dev/node1", "diagramGroup", "GRP-01", "reason", "Move it"))).path("challenge");
        harness.exportGroup().importApplied().exportGroup();
        JsonNode result = structured(client.callTool("import_artifacts", Map.of("node",
            "dev/node1", "diagramGroup", "GRP-01", "reason", "Move it", "confirmationCode",
            challenge.path("confirmationCode").asString()))).path("result");

        assertThat(challenge.path("modify")).extracting(JsonNode::asString)
            .containsExactly("Workflow-0001");
        assertThat(challenge.path("scope").asString()).isEqualTo("diagram group GRP-01");
        assertThat(challenge.has("ownerKind")).as("research D-26").isFalse();
        assertThat(challenge.path("expiresAt").asString()).endsWith("Z");
        assertThat(result.path("outcome").asString()).isEqualTo("EXECUTED");
        assertThat(result.path("modified")).extracting(JsonNode::asString)
            .containsExactly("Workflow-0001");
        assertThat(result.path("backupRef").asString()).isEqualTo(
            result.path("auditId").asString());
        assertThat(result.has("failure")).isFalse();
        assertThat(result.has("rollback")).isFalse();
        harness.cli.verifyComplete();
    }

    @Test
    void aFailedImportIsAResultWithFailureAndRollback() throws IOException {
        ImportHarness harness = edited();
        harness.exportGroup().importRefused().exportGroup();
        McpTestClient client = client(harness);

        JsonNode result = structured(client.callTool("import_artifacts", Map.of("node",
            "dev/node1", "diagramGroup", "GRP-01", "reason", "Fails"))).path("result");

        assertThat(result.path("outcome").asString()).isEqualTo("FAILED");
        assertThat(result.path("failure").path("code").asString()).isEqualTo("IMPORT_FAILED");
        assertThat(result.path("failure").path("step").asString()).isEqualTo("import");
        assertThat(result.path("rollback").asString()).isEqualTo("NOT_NEEDED");
    }

    @Test
    void aRefusalIsAToolError() throws IOException {
        ImportHarness harness = edited();
        harness.edit(harness.workflow("Workflow-0001"), "moduleOutId=\"2\"",
            "moduleOutId=\"77\"");
        McpTestClient client = client(harness);

        JsonNode error = toolError(client.callTool("import_artifacts", Map.of("node",
            "dev/node1", "diagramGroup", "GRP-01", "reason", "Refused")));

        assertThat(error.path("code").asString()).isEqualTo("PRECONDITION_FAILED");
        assertThat(harness.cli.launches()).isEmpty();
    }

    @Test
    void theSchemaTakesAnOptionalTagThatStartCliQuotingCanCarry() throws IOException {
        // T030 (research D-26)
        JsonNode properties = tool(client(edited())).path("inputSchema").path("properties");

        assertThat(properties.path("tag").path("pattern").asString())
            .isEqualTo("^[A-Za-z0-9_.][A-Za-z0-9_.\\- ]{0,199}$");
    }

    @Test
    void aDiagramGroupImportWithTagTagsTheGroupInTheSameCall() throws IOException {
        // T030 (research D-26): after the verified import and the write-back, same audit id
        ImportHarness harness = edited();
        harness.exportGroup().importApplied().exportGroup().tagMoved("REL-1", false)
            .historyExport("REL-1");
        McpTestClient client = client(harness);

        JsonNode result = structured(client.callTool("import_artifacts", Map.of("node",
            "dev/node1", "diagramGroup", "GRP-01", "reason", "Release", "tag", "REL-1")))
            .path("result");

        harness.cli.verifyComplete();
        assertThat(result.path("outcome").asString()).isEqualTo("EXECUTED");
        JsonNode tag = result.path("tag");
        assertThat(tag.path("name").asString()).isEqualTo("REL-1");
        assertThat(tag.path("applied").asBoolean()).isTrue();
        assertThat(tag.path("workflows").asInt()).isEqualTo(2);
        assertThat(tag.path("modules").asInt()).isEqualTo(1);
        assertThat(tag.has("failure")).isFalse();
        assertThat(harness.cli.execCommands()).noneMatch(line -> line.contains("--tagDelete"));
        assertThat(harness.audit("import_artifacts")).extracting(record -> record.auditId())
            .containsOnly(java.util.UUID.fromString(result.path("auditId").asString()));
        assertThat(harness.audit("import_artifacts")).allSatisfy(record ->
            assertThat(record.inputs()).containsEntry("tag", "REL-1"));
    }

    @Test
    void aModuleImportWithTagIsInvalidInputBeforeAnythingIsSent() throws IOException {
        // T030 (research D-26): INUBIT tags only whole diagram groups
        ImportHarness harness = edited();
        McpTestClient client = client(harness);

        JsonNode result = client.callTool("import_artifacts", Map.of("node", "dev/node1",
            "modules", List.of(Map.of("name", "Module-0003")), "reason", "Module", "tag",
            "REL-1"));

        assertThat(result.path("isError").asBoolean()).isTrue();
        assertThat(result.path("content").get(0).path("text").asString())
            .contains("INVALID_INPUT", "diagram group");
        assertThat(harness.cli.launches()).isEmpty();
    }

    @Test
    void aModuleImportTakesModulesWithOptionalPluginType() throws IOException {
        ImportHarness harness = ImportHarness.grpA(temp);
        String directory = harness.moduleDirectory("Module-0003");
        String pluginType = directory.split("/")[3];
        harness.write(directory + "/module.xml", harness.read(directory + "/module.xml")
            .replace("</Properties>", "<Property name=\"x.added\">1</Property></Properties>"));
        harness.exportModule(pluginType, "Module-0003")
            .importApplied("--importModule --importUser 'jdoe' --returnProtocol")
            .exportModule(pluginType, "Module-0003");
        McpTestClient client = client(harness);

        JsonNode result = structured(client.callTool("import_artifacts", Map.of("node",
            "dev/node1", "modules", List.of(Map.of("name", "Module-0003")), "reason",
            "Module"))).path("result");

        assertThat(result.path("outcome").asString()).isEqualTo("EXECUTED");
        assertThat(result.path("modified")).extracting(JsonNode::asString)
            .containsExactly("Module-0003");
    }

    @Test
    void theSchemaTakesRepositoryPathsAsTheThirdScope() throws IOException {
        JsonNode schema = tool(client(edited())).path("inputSchema");

        JsonNode paths = schema.path("properties").path("repositoryPaths");
        assertThat(paths.path("type").asString()).isEqualTo("array");
        assertThat(paths.path("minItems").asInt()).isEqualTo(1);
        assertThat(paths.path("maxItems").asInt()).isEqualTo(50);
        assertThat(paths.path("uniqueItems").asBoolean()).isTrue();
        assertThat(paths.path("items").path("pattern").asString()).isEqualTo(PATH);
        assertThat(schema.path("oneOf")).extracting(scope -> scope.path("required").get(0)
            .asString()).containsExactly("diagramGroup", "modules", "repositoryPaths");
    }

    @Test
    void theSchemaRejectsMalformedRepositoryPathsAndASecondScopeBeforeTheTool()
        throws IOException {
        ImportHarness harness = edited();
        McpTestClient client = client(harness);

        for (Map<String, Object> arguments : List.<Map<String, Object>>of(
            Map.of("node", "dev/node1", "reason", "x", "repositoryPaths", List.of()),
            Map.of("node", "dev/node1", "reason", "x", "repositoryPaths", List.of("xsd", "xsd")),
            Map.of("node", "dev/node1", "reason", "x", "repositoryPaths", List.of("/xsd")),
            Map.of("node", "dev/node1", "reason", "x", "repositoryPaths", List.of("xsd//a.xsd")),
            Map.of("node", "dev/node1", "reason", "x", "repositoryPaths", List.of("xsd/")),
            Map.of("node", "dev/node1", "reason", "x", "repositoryPaths", List.of("a%2Fb")),
            Map.of("node", "dev/node1", "reason", "x", "repositoryPaths", List.of("-a.xsd")),
            Map.of("node", "dev/node1", "reason", "x", "diagramGroup", "GRP-01",
                "repositoryPaths", List.of("xsd")),
            Map.of("node", "dev/node1", "reason", "x", "modules",
                List.of(Map.of("name", "Module-0001")), "repositoryPaths", List.of("xsd")))) {
            assertThat(client.callTool("import_artifacts", arguments).path("isError")
                .asBoolean()).as(arguments.toString()).isTrue();
        }
        assertThat(harness.cli.launches()).isEmpty();
    }

    @Test
    void aRepositoryPathOutsideTheOwnersRootIsInvalidInputBeforeAnythingIsSent()
        throws IOException {
        // the schema pattern lets "..", "." and "xsd/../x" pass; the server refuses them (FR-005)
        ImportHarness harness = edited();
        McpTestClient client = client(harness);

        for (String path : List.of("..", ".", "xsd/../../other")) {
            JsonNode error = toolError(client.callTool("import_artifacts", Map.of("node",
                "dev/node1", "repositoryPaths", List.of(path), "reason", "Schemas")));

            assertThat(error.path("code").asString()).as(path).isEqualTo("INVALID_INPUT");
            assertThat(error.path("message").asString()).as(path).contains(path);
        }
        assertThat(harness.cli.launches()).isEmpty();
    }

    @Test
    void aRepositoryPathsImportWithTagIsInvalidInputBeforeAnythingIsSent() throws IOException {
        ImportHarness harness = edited();
        McpTestClient client = client(harness);

        JsonNode error = toolError(client.callTool("import_artifacts", Map.of("node",
            "dev/node1", "repositoryPaths", List.of("xsd"), "reason", "Schemas", "tag",
            "REL-1")));

        assertThat(error.path("code").asString()).isEqualTo("INVALID_INPUT");
        assertThat(error.path("message").asString()).contains("repository paths");
        assertThat(harness.cli.launches()).isEmpty();
        assertThat(harness.audit("import_artifacts")).singleElement().satisfies(record ->
            assertThat(record.inputs()).containsEntry("scope", "repository paths xsd"));
    }

    @Test
    void aTagListingTheImportedRepositoryFilesMatchesTheOutputSchema() throws IOException {
        // T053 (T034-r1): tag.repositoryFiles as serialized over MCP
        String a = "/Root/jdoe/xsd/a.xsd";
        String xsd = "/Root/jdoe/xsd";
        String schema = "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "  <xs:element name=\"a\"/>\n</xs:schema>\n";
        ImportHarness harness = ImportHarness.grpA(temp);
        harness.confirmation = WritePolicy.Confirmation.SERVER;
        String file = harness.repositoryFile("xsd/a.xsd", schema, "application/x-xsd+xml");
        harness.exports.history.commitAll("export dev/jdoe: repository",
            Map.of(VersionHistoryPort.SERVER_STATE, ImportHarness.DEV.group().value()));
        harness.edit(harness.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
        FakeServer node = new FakeServer();
        node.putRepositoryFile(a, schema);
        harness.edit(harness.moduleDirectory("Module-0003") + "/module.xml", "</Properties>",
            "<Property name=\"x.a\">inubitrepository:" + a + "</Property></Properties>");
        harness.edit(file, "</xs:schema>", "  <xs:element name=\"added\"/>\n</xs:schema>");
        McpTestClient client = client(harness.repositoryWrite(ImportHarness.DEV, true));
        Map<String, Object> arguments = Map.of("node", "dev/node1", "diagramGroup", "GRP-01",
            "reason", "Release", "tag", "REL-1");
        harness.exportGroup().exportRepository(node, xsd);
        String code = structured(client.callTool("import_artifacts", arguments))
            .path("challenge").path("confirmationCode").asString();
        harness.exportGroup().exportRepository(node, xsd).importRepositoryApplied(node)
            .importApplied().exportRepository(node, xsd).exportGroup().tagMoved("REL-1", false)
            .historyExport("REL-1");
        Map<String, Object> confirmed = new HashMap<>(arguments);
        confirmed.put("confirmationCode", code);

        JsonNode response = client.callTool("import_artifacts", confirmed);

        harness.cli.verifyComplete();
        assertMatchesOutputSchema("import_artifacts", response);
        JsonNode result = structured(response).path("result");
        assertThat(result.path("outcome").asString()).isEqualTo("EXECUTED");
        assertThat(result.path("tag").path("applied").asBoolean()).isTrue();
        assertThat(result.path("tag").path("repositoryFiles")).extracting(JsonNode::asString)
            .containsExactly(a);
    }
}
