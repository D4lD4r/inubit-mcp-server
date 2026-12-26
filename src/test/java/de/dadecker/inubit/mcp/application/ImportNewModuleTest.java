package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.adapter.archive.v81.ArchiveCodec;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree;
import de.dadecker.inubit.mcp.domain.model.ImportScope;
import de.dadecker.inubit.mcp.domain.model.SecretPlaceholder;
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
        String workflow = harness.workflow("Workflow-0100");
        harness.write(workflow, harness.read(harness.workflow("Workflow-0001"))
            .replace("Workflow-0001", "Workflow-0100"));
        harness.bind(workflow, "Module-0003", MODULE);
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

    /** The properties of a module file by name: their further attributes and their value. */
    private static Map<String, String> properties(XmlTree.Element root) {
        return root.elements("Property").stream().collect(Collectors.toMap(
            property -> property.attribute("name").orElseThrow(),
            property -> property.attributes().stream()
                .filter(attribute -> !attribute.localName().equals("name"))
                .map(attribute -> attribute.localName() + "=" + attribute.value())
                .sorted().collect(Collectors.joining(" ")) + " | " + property.text()));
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

        assertThat(harness.read(connector.directory() + "/index.xml"))
            .as("sent index entry").doesNotContain("<WorkflowName");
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
        String sent = new String(de.dadecker.inubit.mcp.adapter.archive.v81.ArtifactFixtures
            .entries(harness.inubit.imported.get(0)).get("module/module-0100.xml"),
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

        harness.service().importArtifacts(new ImportService.ImportRequest("dev/node1",
            Optional.of("jdoe"), Optional.empty(), List.of(new ImportScope.Module(MODULE,
                Optional.of(ImportHarness.CONNECTOR_TYPE))), "New connector", Optional.empty(),
            Optional.empty()));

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
}
