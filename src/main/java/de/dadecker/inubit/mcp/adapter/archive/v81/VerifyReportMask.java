package de.dadecker.inubit.mcp.adapter.archive.v81;

import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Element;
import de.dadecker.inubit.mcp.domain.model.SecretPlaceholder;
import de.dadecker.inubit.mcp.domain.model.WorkspacePath;
import de.dadecker.inubit.mcp.domain.port.ReportMask;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.stream.Collectors;

/**
 * The 8.1 {@link ReportMask} (feature 029, research D-6 to D-8): a workflow or module file is
 * shown with a placeholder at every place that is secret on either side. Which places are secret
 * is decided by {@link SecretPaths}, the walk of the export. Every other file, and a file whose
 * secret places cannot be determined, is left out.
 */
final class VerifyReportMask implements ReportMask {

    private static final String UNREADABLE =
        "the secret positions of this file cannot be determined";

    private final SortedMap<String, byte[]> sent;
    private final SortedMap<String, byte[]> server;

    VerifyReportMask(SortedMap<String, byte[]> sent, SortedMap<String, byte[]> server) {
        this.sent = sent;
        this.server = server;
    }

    @Override
    public Shown file(String path) {
        try {
            WorkspacePath.Kind kind = WorkspacePath.parse(Path.of(path)).kind();
            return switch (kind) {
                case WORKFLOW, MODULE, MODULE_INDEX -> masked(kind, sent.get(path),
                    server.get(path));
                case EMBEDDED, REPOSITORY -> Shown.withheld(NOT_SUPPORTED);
            };
        } catch (RuntimeException e) {
            // unknown path or unreadable XML; the message may quote content, so it is dropped
            return Shown.withheld(UNREADABLE);
        }
    }

    @Override
    public Shown other(byte[] sent, byte[] server) {
        return Shown.withheld(NOT_SUPPORTED);
    }

    @Override
    public String toString() {
        return "VerifyReportMask[" + sent.size() + " sent, " + server.size() + " server files]";
    }

    private static Shown masked(WorkspacePath.Kind kind, byte[] sent, byte[] server) {
        Optional<Element> sentRoot = root(sent);
        Optional<Element> serverRoot = root(server);
        Set<String> secret = new HashSet<>();
        sentRoot.ifPresent(root -> secret.addAll(secretPaths(kind, root)));
        serverRoot.ifPresent(root -> secret.addAll(secretPaths(kind, root)));
        return new Shown(sentRoot.map(root -> rendered(kind, root, secret)),
            serverRoot.map(root -> rendered(kind, root, secret)), List.of(),
            Optional.empty());
    }

    private static Optional<Element> root(byte[] file) {
        return Optional.ofNullable(file).map(content -> XmlTree.parse(content).root());
    }

    /**
     * The paths that are secret on this side: what an export replaces, a placeholder, a document
     * reference, and a place that is marked as secret.
     */
    private static Set<String> secretPaths(WorkspacePath.Kind kind, Element root) {
        Set<String> secret = new HashSet<>();
        walk(kind, root, new SecretPaths((artifact, path, secretKind, value) -> {
            secret.add(path);
            return value;
        }, (path, value, marked, holdsProperties) -> marked || isReference(value)));
        return secret;
    }

    /** The file as it may be shown, with the places of {@code secret} replaced. */
    private static byte[] rendered(WorkspacePath.Kind kind, Element root, Set<String> secret) {
        Set<String> documents = documentReferences(kind, root);
        SecretPaths paths = new SecretPaths((artifact, path, secretKind, value) ->
            isPlaceholder(value) || documents.contains(value) ? value
                : new SecretPlaceholder(path).render(),
            (path, value, marked, holdsProperties) -> secret.contains(path)
                || !holdsProperties && isAbove(path, secret));
        return XmlNormalizer.normalize(walk(kind, root, paths));
    }

    private static Element walk(WorkspacePath.Kind kind, Element root, SecretPaths paths) {
        return switch (kind) {
            case WORKFLOW -> paths.workflow("", root);
            case MODULE -> paths.module("", root);
            default -> root; // an index entry has no secret position
        };
    }

    /**
     * A placeholder or a text like a document reference: a sign that the place is secret on the
     * other side, too.
     */
    private static boolean isReference(String value) {
        return isPlaceholder(value) || value.startsWith(EmbeddedDocuments.FILE_REFERENCE);
    }

    private static boolean isPlaceholder(String value) {
        return SecretPlaceholder.isPlaceholder(value.strip());
    }

    /**
     * The document references the import resolves: the text of a property directly below the root
     * of a module file ({@link ImportAssembler}). Anywhere else such a text is an ordinary value.
     */
    private static Set<String> documentReferences(WorkspacePath.Kind kind, Element root) {
        if (kind != WorkspacePath.Kind.MODULE) {
            return Set.of();
        }
        return root.elements().stream()
            .filter(child -> child.localName().equals("Property") && !child.hasElements())
            .map(Element::text)
            .filter(text -> text.startsWith(EmbeddedDocuments.FILE_REFERENCE))
            .collect(Collectors.toSet());
    }

    private static boolean isAbove(String path, Set<String> secret) {
        String prefix = path + "/";
        return secret.stream().anyMatch(below -> below.startsWith(prefix));
    }
}
