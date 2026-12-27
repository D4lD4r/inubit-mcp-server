package de.dadecker.inubit.mcp.adapter.archive.v81;

import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Element;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Node;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Text;
import de.dadecker.inubit.mcp.domain.model.SecretPlaceholder;
import de.dadecker.inubit.mcp.domain.model.WorkspacePath;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What an import adds to a module that is new in the workspace (feature 029, research D-1,
 * observed on 8.1.17): a connector module sent without {@code WorkflowName} in its index entry
 * comes back with the name of the workflow that uses it, and a password sent in plain text comes
 * back encrypted, as its placeholder with {@code encrypted="true"}. Only for the verification of an
 * import ({@link V81ImportArchives}); every other difference stays one.
 */
final class NewModuleRewrite {

    private static final String WORKFLOW_NAME = "WorkflowName";
    private static final String PROPERTY = "Property";
    private static final String ENCRYPTED = "encrypted";

    private NewModuleRewrite() {
    }

    /**
     * {@code server} without the additions that are accepted for a new module: in an
     * {@code index.xml}, the one {@code WorkflowName} that names one of {@code usingWorkflows}
     * while the {@code sent} entry has no such element, not even an empty one; in a
     * {@code module.xml}, {@code encrypted="true"} of each property that was sent as a password
     * in plain text and that shows its placeholder, at the same position in both files. Without
     * such an addition, for any other file, for XML that cannot be read and for a file that is
     * missing on a side ({@code null}), {@code server} itself comes back.
     */
    static byte[] withoutAcceptedAdditions(String path, byte[] sent, byte[] server,
        Set<String> usingWorkflows) {
        if (sent == null || server == null) {
            return server;
        }
        try {
            WorkspacePath.Kind kind = WorkspacePath.parse(Path.of(path)).kind();
            Element sentRoot = XmlTree.parse(sent).root();
            Element serverRoot = XmlTree.parse(server).root();
            Element accepted = switch (kind) {
                case MODULE_INDEX ->
                    withoutAddedWorkflowName(sentRoot, serverRoot, usingWorkflows);
                case MODULE -> withoutAddedEncryption(sentRoot, serverRoot, "");
                default -> serverRoot;
            };
            return accepted == serverRoot ? server : XmlNormalizer.normalize(accepted);
        } catch (RuntimeException e) {
            return server; // not the path of a workspace artifact file, or unreadable XML
        }
    }

    private static Element withoutAddedWorkflowName(Element sent, Element server,
        Set<String> usingWorkflows) {
        List<Element> names = server.elements(WORKFLOW_NAME);
        if (!sent.elements(WORKFLOW_NAME).isEmpty()
            || names.size() != 1 || !namesOneOf(names.get(0), usingWorkflows)) {
            return server;
        }
        List<Node> others = server.children().stream()
            .filter(child -> child != names.get(0)).toList();
        return server.withChildren(others);
    }

    /** True if {@code name} is INUBIT's own element, plain text and one of {@code workflows}. */
    private static boolean namesOneOf(Element name, Set<String> workflows) {
        return isUnqualified(name)
            && name.attributes().isEmpty()
            && name.children().stream().allMatch(Text.class::isInstance)
            && workflows.contains(name.text());
    }

    /**
     * {@code server} without the added encryption of the properties below it, each compared with
     * the child element of {@code sent} at the same position; {@code prefix} is the property path
     * of {@code server}, empty or ending in "/". Without one, {@code server} itself.
     */
    private static Element withoutAddedEncryption(Element sent, Element server, String prefix) {
        List<Element> partners = sent.elements();
        List<Node> children = new ArrayList<>(server.children().size());
        boolean changed = false;
        int position = 0;
        for (Node child : server.children()) {
            Node kept = child;
            if (child instanceof Element element && position < partners.size()) {
                kept = withoutAddedEncryptionOfPair(partners.get(position++), element, prefix);
                changed |= kept != child;
            }
            children.add(kept);
        }
        return changed ? server.withChildren(children) : server;
    }

    private static Element withoutAddedEncryptionOfPair(Element sent, Element server,
        String prefix) {
        if (!sent.localName().equals(server.localName())) {
            return server;
        }
        if (!server.localName().equals(PROPERTY)) {
            return withoutAddedEncryption(sent, server, prefix);
        }
        String name = server.attribute("name").orElse("");
        if (!isUnqualified(sent) || !isUnqualified(server)
            || !sent.attribute("name").orElse("").equals(name)) {
            return server;
        }
        String path = prefix + name;
        return isNewPasswordEncrypted(sent, server, path) ? withoutEncrypted(server)
            : withoutAddedEncryption(sent, server, path + "/");
    }

    /** True if {@code server} shows the encrypted form of the password {@code sent} in plain. */
    private static boolean isNewPasswordEncrypted(Element sent, Element server, String path) {
        String value = sent.text().strip();
        return sent.attribute("type").orElse("").equals("Password")
            && sent.attribute(ENCRYPTED).isEmpty()
            && !sent.hasElements()
            && !value.isEmpty()
            && !SecretPlaceholder.isPlaceholder(value)
            && !value.startsWith(EmbeddedDocuments.FILE_REFERENCE)
            && server.attribute(ENCRYPTED).filter("true"::equals).isPresent()
            && !server.hasElements()
            && server.text().equals(
                new SecretPlaceholder(SecretPaths.normalize(path)).render());
    }

    private static Element withoutEncrypted(Element property) {
        return property.withAttributes(property.attributes().stream()
            .filter(attribute -> !(attribute.namespaceUri().isEmpty()
                && attribute.localName().equals(ENCRYPTED)))
            .toList());
    }

    /** True if {@code element} has no prefix, no namespace and no namespace declaration. */
    private static boolean isUnqualified(Element element) {
        return element.prefix().isEmpty() && element.namespaceUri().isEmpty()
            && element.namespaces().isEmpty();
    }
}
