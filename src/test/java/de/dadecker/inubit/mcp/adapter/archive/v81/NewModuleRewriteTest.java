package de.dadecker.inubit.mcp.adapter.archive.v81;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Feature 029, research D-1: the additions that an import of a new module makes are removed from
 * the re-exported file, and nothing else.
 */
class NewModuleRewriteTest {

    private static final String INDEX = "dev/o/modules/AS2 Connector/Module-0100/index.xml";
    private static final String MODULE = "dev/o/modules/AS2 Connector/Module-0100/module.xml";
    private static final String WORKFLOW = "dev/o/workflows/Group/Workflow-0001.xml";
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
        cases.put("a prefixed element", new Files(INDEX, SENT, NAMED
            .replace("<WorkflowName>", "<x:WorkflowName xmlns:x=\"urn:x\">")
            .replace("</WorkflowName>", "</x:WorkflowName>"), USING));
        cases.put("an element in another namespace", new Files(INDEX, SENT,
            NAMED.replace("<WorkflowName>", "<WorkflowName xmlns=\"urn:x\">"), USING));
        cases.put("a password in index.xml",
            new Files(INDEX, password(SENT_VALUE), encryptedPlaceholder("Password"), USING));
        cases.put("an element below the element", new Files(INDEX, SENT,
            NAMED.replace("</WorkflowName>", "<Other/></WorkflowName>"), USING));
        cases.put("the element in module.xml", new Files(MODULE, SENT, NAMED, USING));
        cases.put("a password in a workflow file", new Files(WORKFLOW, password(SENT_VALUE),
            encryptedPlaceholder("Password"), USING));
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

    private static final String SENT_VALUE = UUID.randomUUID().toString();

    private static String properties(String content) {
        return "<Properties version=\"4.1\">" + content + "</Properties>";
    }

    private static String property(String attributes, String value) {
        return "<Property " + attributes + ">" + value + "</Property>";
    }

    private static String password(String value) {
        return properties(property("name=\"Password\" type=\"Password\"", value));
    }

    /** The re-export of a new password: the placeholder of {@code path} and the attribute. */
    private static String encryptedPlaceholder(String path) {
        return password("${secret:" + path + "}")
            .replace("type=\"Password\"", "type=\"Password\" encrypted=\"true\"");
    }

    @Test
    void theAttributeThatEncryptsANewPasswordIsRemovedFromTheReExport() {
        assertThat(rewritten(MODULE, password(SENT_VALUE),
            bytes(encryptedPlaceholder("Password")), Set.of()))
            .isEqualTo(normalized(password("${secret:Password}")));
    }

    @Test
    void theAttributeIsRemovedFromANestedPassword() {
        String map = "name=\"Accounts\" type=\"Map\"";
        String sent = properties(property(map,
            property("name=\"Password\" type=\"Password\"", SENT_VALUE)));
        String stored = sent.replace(SENT_VALUE, "${secret:Accounts/Password}");
        String server = stored.replace("type=\"Password\"",
            "type=\"Password\" encrypted=\"true\"");

        assertThat(rewritten(MODULE, sent, bytes(server), Set.of()))
            .isEqualTo(normalized(stored));
    }

    @Test
    void anyOtherEncryptedPropertyComesBackUnchanged() {
        record Files(String sent, String server) {
        }
        String sent = password(SENT_VALUE);
        String server = encryptedPlaceholder("Password");
        Map<String, Files> cases = new LinkedHashMap<>();
        cases.put("sent empty", new Files(password(""), server));
        cases.put("sent blank", new Files(password("  "), server));
        cases.put("sent placeholder", new Files(password("${secret:Password}"), server));
        cases.put("sent file reference", new Files(password("@file:Password.bin"), server));
        cases.put("sent encrypted=false", new Files(
            sent.replace("type=", "encrypted=\"false\" type="), server));
        cases.put("another type", new Files(sent.replace("type=\"Password\"", "type=\"String\""),
            server.replace("type=\"Password\"", "type=\"String\"")));
        cases.put("encrypted=false in the re-export",
            new Files(sent, server.replace("encrypted=\"true\"", "encrypted=\"false\"")));
        cases.put("encrypted=TRUE in the re-export",
            new Files(sent, server.replace("encrypted=\"true\"", "encrypted=\"TRUE\"")));
        cases.put("the placeholder of another property",
            new Files(sent, encryptedPlaceholder("Other")));
        cases.put("the value as sent", new Files(sent,
            server.replace("${secret:Password}", SENT_VALUE)));
        cases.put("another name", new Files(sent.replace("\"Password\" type", "\"Other\" type"),
            server));
        cases.put("a shifted position", new Files(sent, server.replace("<Property ",
            property("name=\"Url\"", "u") + "<Property ")));
        cases.put("an element in another namespace", new Files(sent,
            server.replace("<Property ", "<Property xmlns=\"urn:x\" ")));
        cases.put("a namespace declaration", new Files(sent,
            server.replace("<Property ", "<Property xmlns:x=\"urn:x\" ")));
        cases.put("unreadable sent XML", new Files("<Properties>", server));
        cases.put("another element sent", new Files(sent.replace("<Property ", "<Value ")
            .replace("</Property>", "</Value>"), server));
        cases.put("an element that is no property", new Files(
            sent.replace("<Property ", "<Entry ").replace("</Property>", "</Entry>"),
            server.replace("<Property ", "<Entry ").replace("</Property>", "</Entry>")));
        cases.put("a sent element in another namespace", new Files(
            sent.replace("<Property ", "<Property xmlns=\"urn:x\" "), server));
        cases.put("a default namespace on the root", new Files(
            sent.replace("<Properties ", "<Properties xmlns=\"urn:x\" "),
            server.replace("<Properties ", "<Properties xmlns=\"urn:x\" ")));
        cases.put("an element below the sent password",
            new Files(password(SENT_VALUE + "<Other/>"), server));
        cases.put("an element below the placeholder",
            new Files(sent, server.replace("</Property>", "<Other/></Property>")));

        cases.forEach((name, files) -> {
            byte[] reExport = bytes(files.server());
            assertThat(rewritten(MODULE, files.sent(), reExport, USING)).as(name)
                .isSameAs(reExport);
        });
    }

    @Test
    void anAttributeNamedEncryptedInAnotherNamespaceStays() {
        String root = "<Properties xmlns:x=\"urn:x\" ";
        String sent = password(SENT_VALUE).replace("<Properties ", root);
        String server = encryptedPlaceholder("Password").replace("<Properties ", root)
            .replace("encrypted=\"true\"", "encrypted=\"true\" x:encrypted=\"true\"");

        assertThat(rewritten(MODULE, sent, bytes(server), Set.of()))
            .isEqualTo(normalized(server.replace(" encrypted=\"true\"", "")));
    }

    @Test
    void besideTheRemovedAttributeAFurtherOneStaysADifference() {
        String server = encryptedPlaceholder("Password")
            .replace("encrypted=\"true\"", "encrypted=\"true\" other=\"x\"");

        assertThat(new V81ImportArchives().importedNewAs(MODULE, bytes(password(SENT_VALUE)),
            bytes(server), USING)).isFalse();
    }
}
