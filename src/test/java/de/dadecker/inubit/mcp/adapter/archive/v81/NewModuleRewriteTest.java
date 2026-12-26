package de.dadecker.inubit.mcp.adapter.archive.v81;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Feature 029, research D-1: the additions that an import of a new module makes are removed from
 * the re-exported file, and nothing else.
 */
class NewModuleRewriteTest {

    private static final String INDEX = "dev/o/modules/AS2 Connector/Module-0100/index.xml";
    private static final String MODULE = "dev/o/modules/AS2 Connector/Module-0100/module.xml";
    private static final Set<String> USING = Set.of("Workflow-0001");

    private static final String SENT = "<Module><ModuleName>Module-0100</ModuleName></Module>";
    private static final String NAMED = named("Workflow-0001");

    private static String named(String workflow) {
        return SENT.replace("</Module>",
            "<WorkflowName>" + workflow + "</WorkflowName></Module>");
    }

    private static byte[] bytes(String text) {
        return text == null ? null : text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] rewritten(String path, String sent, byte[] server, Set<String> using) {
        return NewModuleRewrite.withoutAcceptedAdditions(path, bytes(sent), server, using);
    }

    private static byte[] normalized(String xml) {
        return XmlNormalizer.normalize(XmlTree.parse(bytes(xml)).root());
    }

    @Test
    void theNameOfAUsingWorkflowIsRemovedFromTheReExport() {
        assertThat(rewritten(INDEX, SENT, bytes(NAMED), USING)).isEqualTo(normalized(SENT));
        assertThat(rewritten(INDEX, SENT, bytes(named("Workflow-0002")),
            Set.of("Workflow-0001", "Workflow-0002"))).as("one of two using workflows")
            .isEqualTo(normalized(SENT));
    }

    @Test
    void anythingElseComesBackUnchanged() {
        record Files(String path, String sent, String server, Set<String> using) {
        }
        Map<String, Files> cases = new LinkedHashMap<>();
        cases.put("no using workflow", new Files(INDEX, SENT, NAMED, Set.of()));
        cases.put("the name of no using workflow",
            new Files(INDEX, SENT, named("Workflow-0002"), USING));
        cases.put("a sent name", new Files(INDEX, named("Workflow-0002"), NAMED, USING));
        cases.put("a sent empty element", new Files(INDEX,
            SENT.replace("</Module>", "<WorkflowName/></Module>"), NAMED, USING));
        cases.put("two elements in the re-export", new Files(INDEX, SENT, NAMED.replace(
            "</Module>", "<WorkflowName>Workflow-0001</WorkflowName></Module>"), USING));
        cases.put("an added attribute on the element", new Files(INDEX, SENT,
            NAMED.replace("<WorkflowName>", "<WorkflowName other=\"x\">"), USING));
        cases.put("an element below the element", new Files(INDEX, SENT,
            NAMED.replace("</WorkflowName>", "<Other/></WorkflowName>"), USING));
        cases.put("the element in module.xml", new Files(MODULE, SENT, NAMED, USING));
        cases.put("not a workspace path", new Files("index.xml", SENT, NAMED, USING));
        cases.put("unreadable sent XML", new Files(INDEX, "<Module>", NAMED, USING));
        cases.put("unreadable re-export", new Files(INDEX, SENT, "<Module>", USING));
        cases.put("no sent file", new Files(INDEX, null, NAMED, USING));

        cases.forEach((name, files) -> {
            byte[] server = bytes(files.server());
            assertThat(rewritten(files.path(), files.sent(), server, files.using())).as(name)
                .isSameAs(server);
        });
        assertThat(rewritten(INDEX, SENT, null, USING)).as("no re-exported file").isNull();
    }
}
