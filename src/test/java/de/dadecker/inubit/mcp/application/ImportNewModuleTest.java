package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec;
import de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ImportScope;
import de.dadecker.inubit.mcp.domain.model.SecretPlaceholder;
import de.dadecker.inubit.mcp.domain.model.WriteOutcome;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Feature 029: imports of new connector modules with new passwords and keystores. The fake
 * server changes them as INUBIT 8.1.17 does (O1 to O3, data-model.md "Accepted change"); the
 * re-export is read as the server rendering of an export, with placeholders for the secrets.
 */
@Timeout(120)
class ImportNewModuleTest {

    private static final String MODULE = "Module-0100";

    @TempDir
    Path temp;

    private ImportHarness harness;

    @BeforeEach
    void setUp() throws IOException {
        harness = ImportHarness.grpA(temp);
        harness.inubit.completesModulesOnImport = true;
    }

    /** A new workflow that uses the new module, so that a failed import has nothing to undo. */
    private ImportHarness.NewConnector importWithNewWorkflow(boolean keystoreWithLineBreaks) {
        ImportHarness.NewConnector connector = harness.writeNewConnector(MODULE,
            keystoreWithLineBreaks);
        addNewWorkflowUsingTheModule();
        assertThat(harness.read(connector.directory() + "/index.xml"))
            .as("index entry to send").doesNotContain("<WorkflowName");
        harness.exportGroup().importApplied().exportGroup();

        harness.service().importArtifacts(harness.group("New connector"));

        harness.cli.verifyComplete();
        return connector;
    }

    private SortedMap<String, byte[]> rendered(byte[] export) {
        return new ArchiveCodec().prepare(ImportHarness.DEV.group(), harness.owner,
            List.of(export)).files();
    }

    private static XmlTree.Element root(SortedMap<String, byte[]> files, String path) {
        return XmlTree.parse(files.get(path)).root();
    }

    /**
     * The properties of a module file by name: their further attributes and their value. A
     * password or keystore that is no placeholder is shown as a marker, so that no assertion
     * message can print it.
     */
    private static Map<String, String> properties(XmlTree.Element root) {
        return root.elements("Property").stream().collect(Collectors.toMap(
            property -> property.attribute("name").orElseThrow(),
            property -> property.attributes().stream()
                .filter(attribute -> !attribute.localName().equals("name"))
                .map(attribute -> attribute.localName() + "=" + attribute.value())
                .sorted().collect(Collectors.joining(" ")) + " | " + shownValue(property)));
    }

    private static String shownValue(XmlTree.Element property) {
        boolean secret = property.attribute("type")
            .filter(type -> type.equals("Password") || type.equals("KeyStore")).isPresent();
        String name = property.attribute("name").orElseThrow();
        return secret && !property.text().equals(placeholder(name))
            ? "(not the placeholder)" : property.text();
    }

    private static List<String> workflowNames(XmlTree.Element indexEntry) {
        return indexEntry.elements("WorkflowName").stream().map(XmlTree.Element::text).toList();
    }

    private static String placeholder(String property) {
        return new SecretPlaceholder(property).render();
    }

    @Test
    void theReExportNamesTheWorkflowAndShowsPlaceholdersForTheNewSecrets() {
        ImportHarness.NewConnector connector = importWithNewWorkflow(false);

        SortedMap<String, byte[]> server = rendered(harness.inubit.exportWorkflowGroup());

        assertThat(workflowNames(root(server, connector.directory() + "/index.xml")))
            .containsExactly("Workflow-0100");
        assertThat(properties(root(server, connector.directory() + "/module.xml")))
            .containsOnly(
                Map.entry("Url", " | https://partner.example.test/api"),
                Map.entry("Password", "encrypted=true type=Password | "
                    + placeholder("Password")),
                Map.entry("KeyStore", "type=KeyStore | " + placeholder("KeyStore")));
    }

    @Test
    void aKeystoreOfSeveralLinesIsSentAsWrittenAndComesBackAsItsPlaceholder() {
        ImportHarness.NewConnector connector = importWithNewWorkflow(true);

        assertThat(connector.keystore().lines().count()).isGreaterThan(1);
        String sent = new String(ArtifactFixtures.entries(harness.inubit.imported.get(0)).get("module/module-0100.xml"),
            StandardCharsets.UTF_8);
        assertThat(sent.contains(connector.keystore())).isTrue();
        assertThat(properties(root(rendered(harness.inubit.exportWorkflowGroup()),
            connector.directory() + "/module.xml")))
            .containsEntry("KeyStore", "type=KeyStore | " + placeholder("KeyStore"));
    }

    @Test
    void aModuleSentAloneIsNamedAfterAWorkflowOfTheServerThatUsesIt() {
        ImportHarness.NewConnector connector = harness.writeNewConnector(MODULE, false);
        harness.inubit.changeWorkflows(xml -> xml.replace(">Module-0003<", ">" + MODULE + "<"));
        harness.importApplied("--importModule --importUser 'jdoe' --returnProtocol")
            .exportModule(ImportHarness.CONNECTOR_TYPE, MODULE);

        harness.service().importArtifacts(moduleAlone());

        harness.cli.verifyComplete();
        SortedMap<String, byte[]> server = rendered(harness.inubit.exportModule(
            ImportHarness.CONNECTOR_TYPE, MODULE));
        assertThat(workflowNames(root(server, connector.directory() + "/index.xml")))
            .containsExactly("Workflow-0001");
    }

    @Test
    void theNextImportCanChangeItsModuleFilesAndIndexEntries() {
        harness.inubit.tamperNextModuleImport = new String[] {"partner.example.test",
            "other.example.test"};

        ImportHarness.NewConnector connector = importWithNewWorkflow(false);

        assertThat(properties(root(rendered(harness.inubit.exportWorkflowGroup()),
            connector.directory() + "/module.xml")))
            .containsEntry("Url", " | https://other.example.test/api");
        assertThat(harness.inubit.tamperNextModuleImport).isNull();
    }

    @Test
    void theNextImportCanChangeItsIndexEntries() {
        harness.inubit.tamperNextModuleImport = new String[] {nameElement("Workflow-0100"),
            nameElement("Workflow-9999")};

        ImportHarness.NewConnector connector = importWithNewWorkflow(false);

        assertThat(workflowNames(root(rendered(harness.inubit.exportWorkflowGroup()),
            connector.directory() + "/index.xml"))).containsExactly("Workflow-9999");
    }

    // --- US1: the added workflow name (modules without key material) --------------------------

    @Test
    void aNewModuleThatComesBackWithTheNameOfItsWorkflowIsVerified() {
        writePlainConnector();
        addNewWorkflowUsingTheModule();
        harness.exportGroup().importApplied().exportGroup();

        WriteOutcome outcome = run(harness.group("New connector"));

        assertThat(outcome.failure()).isEmpty();
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.rollback()).isEmpty();
    }

    @Test
    void aNameOfNoWorkflowFails() {
        ImportHarness.NewConnector connector = writePlainConnector();
        addNewWorkflowUsingTheModule();
        harness.inubit.tamperNextModuleImport = new String[] {nameElement("Workflow-0100"),
            nameElement("Workflow-9999")};
        harness.exportGroup().importApplied().exportGroup();

        assertOnlyNewArtifactsFail(run(harness.group("New connector")), connector);
    }

    @Test
    void aWorkflowOfTheImportThatDoesNotUseTheModuleFails() {
        ImportHarness.NewConnector connector = writePlainConnector();
        addNewWorkflowUsingTheModule();
        harness.edit(harness.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
        harness.inubit.tamperNextModuleImport = new String[] {nameElement("Workflow-0100"),
            nameElement("Workflow-0001")};
        harness.exportGroup().importApplied().exportGroup().importApplied().exportGroup();

        assertExistingArtifactsRestored(run(harness.group("New connector")), connector,
            "Workflow-0100", MODULE);
    }

    @Test
    void aWorkflowThatIsNotImportedFails() {
        ImportHarness.NewConnector connector = writePlainConnector();
        harness.inubit.changeWorkflows(xml -> xml.replace(">Module-0003<", ">" + MODULE + "<"));
        harness.bind(harness.workflow("Workflow-0001"), "Module-0003", MODULE);
        harness.importApplied("--importModule --importUser 'jdoe' --returnProtocol")
            .exportModule(ImportHarness.CONNECTOR_TYPE, MODULE);

        WriteOutcome outcome = run(moduleAlone());

        assertThat(outcome.notImported()).contains(harness.workflow("Workflow-0001"));
        assertOnlyNewArtifactsFail(outcome, connector);
    }

    @Test
    void aSentNameThatComesBackDifferentFails() {
        ImportHarness.NewConnector connector = writePlainConnector();
        sendWorkflowName(connector, nameElement("Workflow-9999"));
        addNewWorkflowUsingTheModule();
        harness.inubit.tamperNextModuleImport = new String[] {nameElement("Workflow-9999"),
            nameElement("Workflow-0100")};
        harness.exportGroup().importApplied().exportGroup();

        assertOnlyNewArtifactsFail(run(harness.group("New connector")), connector);
    }

    @Test
    void aSentNameThatComesBackMissingFails() {
        ImportHarness.NewConnector connector = writePlainConnector();
        sendWorkflowName(connector, nameElement("Workflow-0100"));
        addNewWorkflowUsingTheModule();
        harness.inubit.tamperNextModuleImport = new String[] {nameElement("Workflow-0100"), ""};
        harness.exportGroup().importApplied().exportGroup();

        assertOnlyNewArtifactsFail(run(harness.group("New connector")), connector);
    }

    @Test
    void aSentEmptyNameElementThatComesBackFilledFails() {
        ImportHarness.NewConnector connector = writePlainConnector();
        sendWorkflowName(connector, "<WorkflowName/>");
        addNewWorkflowUsingTheModule();
        harness.inubit.tamperNextModuleImport = new String[] {"<WorkflowName/>",
            nameElement("Workflow-0100")};
        harness.exportGroup().importApplied().exportGroup();

        assertOnlyNewArtifactsFail(run(harness.group("New connector")), connector);
    }

    @Test
    void anExportedModuleThatComesBackWithAnAddedNameFails() {
        String directory = harness.moduleDirectory("Module-0003");
        harness.edit(directory + "/module.xml", "</Properties>",
            "<Property name=\"Added\">value</Property></Properties>");
        harness.edit(harness.workflow("Workflow-0001"), "xPos=\"120\"", "xPos=\"140\"");
        String moduleName = "<ModuleName>Module-0003</ModuleName>";
        harness.inubit.tamperNextModuleImport = new String[] {moduleName,
            moduleName + nameElement("Workflow-0001")};
        harness.exportGroup().importApplied().exportGroup().importApplied().exportGroup();

        WriteOutcome outcome = run(harness.group("Changed module"));

        assertVerifyMismatch(outcome, directory + "/index.xml");
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        assertThat(outcome.createdNotRemoved()).isEmpty();
    }

    @Test
    void aRetryWithAnIdenticalWorkflowVerifiesTheNameOfThatWorkflow() {
        ImportHarness.NewConnector connector = writePlainConnector();
        addNewWorkflowUsingTheModule();
        harness.inubit.tamperNextModuleImport = new String[] {"partner.example.test",
            "other.example.test"};
        harness.exportGroup().importApplied().exportGroup();
        assertOnlyNewArtifactsFail(run(harness.group("New connector")), connector.directory()
            + "/module.xml");
        harness.targetModules.add(MODULE);
        harness.exportGroup().importApplied().exportGroup();

        WriteOutcome outcome = run(harness.group("New connector"));

        assertThat(outcome.failure()).isEmpty();
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(outcome.identical()).hasValue(List.of("Workflow-0100"));
        assertThat(workflowNames(root(rendered(harness.inubit.exportWorkflowGroup()),
            connector.directory() + "/index.xml"))).containsExactly("Workflow-0100");
    }

    private ImportHarness.NewConnector writePlainConnector() {
        ImportHarness.NewConnector connector = harness.writeNewConnector(MODULE, false);
        harness.write(connector.directory() + "/module.xml",
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<Properties version=\"4.1\">\n"
                + "  <Property name=\"Url\">https://partner.example.test/api</Property>\n"
                + "</Properties>\n");
        return connector;
    }

    private void sendWorkflowName(ImportHarness.NewConnector connector, String element) {
        harness.edit(connector.directory() + "/index.xml", "</ModuleName>",
            "</ModuleName>" + element);
    }

    private static String nameElement(String workflow) {
        return "<WorkflowName>" + workflow + "</WorkflowName>";
    }

    private ImportService.ImportRequest moduleAlone() {
        return new ImportService.ImportRequest("dev/node1", Optional.of("jdoe"),
            Optional.empty(), List.of(new ImportScope.Module(MODULE,
                Optional.of(ImportHarness.CONNECTOR_TYPE))), "New connector", Optional.empty(),
            Optional.empty());
    }

    private WriteOutcome run(ImportService.ImportRequest request) {
        ImportService.Response response = harness.service().importArtifacts(request);
        harness.cli.verifyComplete();
        assertThat(response).isInstanceOf(ImportService.Response.Completed.class);
        return ((ImportService.Response.Completed) response).outcome();
    }

    /** A verification failure whose only difference is in the file {@code differing}. */
    private void assertVerifyMismatch(WriteOutcome outcome, String differing) {
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.FAILED);
        WriteOutcome.Failure failure = outcome.failure().orElseThrow();
        assertThat(failure.code()).isEqualTo(ErrorCode.VERIFY_MISMATCH);
        assertThat(failure.step()).isEqualTo("verify");
        assertThat(harness.read(outcome.reports().get(0)).lines()
            .filter(line -> line.startsWith("=== "))).containsExactly("=== " + differing);
    }

    /** FR-012 for a call that only created artifacts: nothing to restore. */
    private void assertOnlyNewArtifactsFail(WriteOutcome outcome, String differing) {
        assertVerifyMismatch(outcome, differing);
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.NOT_NEEDED);
        assertThat(outcome.createdNotRemoved()).contains(MODULE);
    }

    private void assertOnlyNewArtifactsFail(WriteOutcome outcome,
        ImportHarness.NewConnector connector) {
        assertOnlyNewArtifactsFail(outcome, connector.directory() + "/index.xml");
    }

    /** FR-012 with an artifact that was on the server before: it is restored. */
    private void assertExistingArtifactsRestored(WriteOutcome outcome,
        ImportHarness.NewConnector connector, String... createdNotRemoved) {
        assertVerifyMismatch(outcome, connector.directory() + "/index.xml");
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.SUCCEEDED);
        assertThat(outcome.createdNotRemoved()).containsExactlyInAnyOrder(createdNotRemoved);
    }

    private void addNewWorkflowUsingTheModule() {
        String workflow = harness.workflow("Workflow-0100");
        harness.write(workflow, harness.read(harness.workflow("Workflow-0001"))
            .replace("Workflow-0001", "Workflow-0100"));
        harness.bind(workflow, "Module-0003", MODULE);
    }
}
