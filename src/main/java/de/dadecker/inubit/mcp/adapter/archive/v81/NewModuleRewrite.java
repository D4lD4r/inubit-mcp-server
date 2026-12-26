package de.dadecker.inubit.mcp.adapter.archive.v81;

import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Element;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Node;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Text;
import de.dadecker.inubit.mcp.domain.model.WorkspacePath;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * What an import adds to a module that is new in the workspace (feature 029, research D-1,
 * observed on 8.1.17): a connector module sent without {@code WorkflowName} in its index entry
 * comes back with the name of the workflow that uses it. Only for the verification of an import
 * ({@link V81ImportArchives}); every other difference stays one.
 */
final class NewModuleRewrite {

    private static final String WORKFLOW_NAME = "WorkflowName";

    private NewModuleRewrite() {
    }

    /**
     * {@code server} without the additions that are accepted for a new module: in an
     * {@code index.xml}, the one {@code WorkflowName} that names one of {@code usingWorkflows}
     * while the {@code sent} entry has no such element, not even an empty one. Without such an
     * addition, for any other file, for XML that cannot be read and for a file that is missing
     * on a side ({@code null}), {@code server} itself comes back.
     */
    static byte[] withoutAcceptedAdditions(String path, byte[] sent, byte[] server,
        Set<String> usingWorkflows) {
        if (sent == null || server == null || !isModuleIndex(path)) {
            return server;
        }
        try {
            Element entry = XmlTree.parse(server).root();
            List<Element> names = entry.elements(WORKFLOW_NAME);
            if (!XmlTree.parse(sent).root().elements(WORKFLOW_NAME).isEmpty()
                || names.size() != 1 || !namesOneOf(names.get(0), usingWorkflows)) {
                return server;
            }
            List<Node> others = entry.children().stream()
                .filter(child -> child != names.get(0)).toList();
            return XmlNormalizer.normalize(entry.withChildren(others));
        } catch (RuntimeException e) {
            return server;
        }
    }

    private static boolean isModuleIndex(String path) {
        try {
            return WorkspacePath.parse(Path.of(path)).kind() == WorkspacePath.Kind.MODULE_INDEX;
        } catch (RuntimeException e) {
            return false; // not the path of a workspace artifact file
        }
    }

    /** True if {@code name} is plain text, without attributes, and one of {@code workflows}. */
    private static boolean namesOneOf(Element name, Set<String> workflows) {
        return name.attributes().isEmpty()
            && name.children().stream().allMatch(Text.class::isInstance)
            && workflows.contains(name.text());
    }
}
