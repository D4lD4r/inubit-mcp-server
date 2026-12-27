package de.dadecker.inubit.mcp.adapter.archive.v81;

import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Element;
import de.dadecker.inubit.mcp.domain.model.SecretPlaceholder;
import de.dadecker.inubit.mcp.domain.model.WorkspacePath;
import de.dadecker.inubit.mcp.domain.port.ReportMask;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The 8.1 {@link ReportMask} (feature 029, research D-6 to D-9): a workflow or module file is
 * shown with a placeholder at every place that is secret on either side and at every copy of a
 * secret, with notes on what the shown content does not say. Which places are secret is decided by
 * {@link SecretPaths}, the walk of the export. A document, and a file whose secret places cannot
 * be determined, is left out.
 */
final class VerifyReportMask implements ReportMask {

    private static final String UNREADABLE =
        "the secret positions of this file cannot be determined";

    private final SortedMap<String, byte[]> sent;
    private final SortedMap<String, byte[]> server;
    /** The secrets of all files, so that a copy in any of them is masked. */
    private final SecretCopies copies = new SecretCopies();

    VerifyReportMask(SortedMap<String, byte[]> sent, SortedMap<String, byte[]> server) {
        this.sent = sent;
        this.server = server;
        Stream.concat(sent.keySet().stream(), server.keySet().stream()).distinct()
            .forEach(this::collectSecrets);
    }

    @Override
    public Shown file(String path) {
        try {
            WorkspacePath.Kind kind = kind(path);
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
        return new Shown(Optional.ofNullable(sent).map(this::withoutCopies),
            Optional.ofNullable(server).map(this::withoutCopies), List.of(), Optional.empty());
    }

    @Override
    public String toString() {
        return "VerifyReportMask[" + sent.size() + " sent, " + server.size() + " server files]";
    }

    private static WorkspacePath.Kind kind(String path) {
        return WorkspacePath.parse(Path.of(path)).kind();
    }

    /**
     * Takes the values at the secret places of {@code path} as copies to look for. A side that
     * cannot be read adds none; {@link #file} then leaves the file out.
     */
    private void collectSecrets(String path) {
        List<Element> roots = new ArrayList<>();
        Set<String> secret = new HashSet<>();
        for (byte[] file : Arrays.asList(sent.get(path), server.get(path))) {
            try {
                WorkspacePath.Kind kind = kind(path);
                root(file).ifPresent(root -> {
                    secret.addAll(secretPaths(kind, root));
                    roots.add(root);
                });
            } catch (RuntimeException e) {
                // the accepted residual risk of research D-9
            }
        }
        roots.forEach(root -> addCopies(kind(path), root, secret));
    }

    /**
     * Adds the values at the secret places of {@code root}. A place without a name has no
     * placeholder, so its value is no copy; {@link #file} then leaves out a file that would have to
     * show one there.
     */
    private void addCopies(WorkspacePath.Kind kind, Element root, Set<String> secret) {
        places(kind, root, secret).forEach((place, elements) -> elements.stream()
            .filter(element -> !place.isBlank() && isMasked(place, element, secret))
            .forEach(element -> addValues(element, new SecretPlaceholder(place))));
    }

    /** The text of {@code element} and of everything below it. */
    private void addValues(Element element, SecretPlaceholder placeholder) {
        copies.add(element.text(), placeholder);
        element.elements().forEach(child -> addValues(child, placeholder));
    }

    private Shown masked(WorkspacePath.Kind kind, byte[] sent, byte[] server) {
        Optional<Element> sentRoot = root(sent);
        Optional<Element> serverRoot = root(server);
        Set<String> secret = new HashSet<>();
        sentRoot.ifPresent(root -> secret.addAll(secretPaths(kind, root)));
        serverRoot.ifPresent(root -> secret.addAll(secretPaths(kind, root)));
        List<String> notes = sentRoot.isPresent() && serverRoot.isPresent()
            ? notes(kind, sentRoot.get(), serverRoot.get(), secret) : List.of();
        return new Shown(
            sentRoot.map(root -> copies.maskXml(rendered(kind, root, secret))),
            serverRoot.map(root -> copies.maskXml(rendered(kind, root, secret))), notes,
            Optional.empty());
    }

    private static Optional<Element> root(byte[] file) {
        return Optional.ofNullable(file).map(content -> XmlTree.parse(content).root());
    }

    /** A repository file; only in XML are there names that have to stay. */
    private byte[] withoutCopies(byte[] content) {
        try {
            XmlTree.parse(content);
        } catch (IllegalArgumentException e) {
            return copies.mask(content);
        }
        return copies.maskXml(content);
    }

    // --- notes ----------------------------------------------------------------------------------

    /**
     * What the shown content does not say (contracts/verify-report.md §3): the occurrences of a
     * path are compared in document order.
     */
    private List<String> notes(WorkspacePath.Kind kind, Element sent, Element server,
        Set<String> secret) {
        Map<String, List<Element>> sentPlaces = places(kind, sent, secret);
        Map<String, List<Element>> serverPlaces = places(kind, server, secret);
        Map<String, List<Element>> exportedPlaces = places(kind, asExported(kind, sent), secret);
        Set<String> documents = documentReferences(kind, sent);
        Set<String> paths = new LinkedHashSet<>(sentPlaces.keySet());
        paths.addAll(serverPlaces.keySet());
        Set<String> notes = new LinkedHashSet<>();
        for (String path : paths) {
            List<Element> before = sentPlaces.getOrDefault(path, List.of());
            List<Element> after = serverPlaces.getOrDefault(path, List.of());
            for (int i = 0; i < after.size(); i++) {
                Element old = i < before.size() ? before.get(i) : null;
                Element now = after.get(i);
                if (isMasked(path, now, secret)
                    || old != null && isMasked(path, old, secret)) {
                    boolean placeholderUnexpected = old != null && !isPlaceholderValue(old)
                        && !documents.contains(old.text())
                        && !isPlaceholderValue(exportedPlaces.get(path).get(i));
                    secretNote(path, old, now, placeholderUnexpected).ifPresent(notes::add);
                } else if (old != null && differsOnlyInCopies(old, now)) {
                    notes.add(path + ": the difference is in a masked copy of a secret");
                }
            }
        }
        return List.copyOf(notes);
    }

    /**
     * The note of a secret place that the server has.
     *
     * @param old                   the sent place; {@code null} if it is missing
     * @param placeholderUnexpected whether a placeholder of the server leaves a sent value
     *                              unaccounted for: the value is one that an export would not have
     *                              replaced
     */
    private static Optional<String> secretNote(String path, Element old, Element now,
        boolean placeholderUnexpected) {
        if (isPlaceholderValue(now)) {
            return placeholderUnexpected
                ? Optional.of(path
                    + ": the server shows a placeholder, the values cannot be compared")
                : Optional.empty();
        }
        return old != null && Arrays.equals(content(old), content(now)) ? Optional.empty()
            : Optional.of("the value of " + path + " differs (not shown)");
    }

    private boolean differsOnlyInCopies(Element old, Element now) {
        if (holdsProperties(old) || holdsProperties(now)) {
            return false; // the properties below are places of their own
        }
        byte[] before = content(old);
        byte[] after = content(now);
        return !Arrays.equals(before, after)
            && Arrays.equals(copies.maskXml(before), copies.maskXml(after));
    }

    /** What stands inside {@code element}, without the element's own attributes. */
    private static byte[] content(Element element) {
        return XmlNormalizer.normalize(
            element.withAttributes(List.of()).withNamespaces(List.of()));
    }

    /** The file with the values replaced that an export replaces by itself. */
    private static Element asExported(WorkspacePath.Kind kind, Element root) {
        return walk(kind, root, new SecretPaths((artifact, path, secretKind, value) ->
            new SecretPlaceholder(path).render()));
    }

    private static boolean isPlaceholderValue(Element element) {
        return !element.hasElements() && isPlaceholder(element.text());
    }

    // --- places ---------------------------------------------------------------------------------

    /**
     * The properties, assignments and variable defaults of a file by property path, built as
     * {@link SecretPaths} builds it, each path with its occurrences in document order. Nothing is
     * listed below a path of {@code secret}, which is hidden as a whole.
     */
    private static Map<String, List<Element>> places(WorkspacePath.Kind kind, Element root,
        Set<String> secret) {
        Map<String, List<Element>> places = new LinkedHashMap<>();
        BiConsumer<String, Element> add = (path, element) -> places
            .computeIfAbsent(SecretPaths.normalize(path), key -> new ArrayList<>()).add(element);
        switch (kind) {
            case WORKFLOW -> workflowPlaces(root, "", secret, add);
            case MODULE -> propertyPlaces(root, "", secret, add);
            default -> { // an index entry has none
            }
        }
        return places;
    }

    private static void propertyPlaces(Element element, String prefix, Set<String> secret,
        BiConsumer<String, Element> add) {
        for (Element child : element.elements()) {
            if (child.localName().equals("Property")) {
                propertyPlace(child, prefix, secret, add);
            } else {
                propertyPlaces(child, prefix, secret, add);
            }
        }
    }

    private static void propertyPlace(Element property, String prefix, Set<String> secret,
        BiConsumer<String, Element> add) {
        String path = prefix + property.attribute("name").orElse("");
        add.accept(path, property);
        if (!secret.contains(SecretPaths.normalize(path))) {
            propertyPlaces(property, path + "/", secret, add);
        }
    }

    private static void workflowPlaces(Element element, String prefix, Set<String> secret,
        BiConsumer<String, Element> add) {
        String scope = element.localName().equals("WorkflowModule")
            ? "WorkflowModule(" + element.child("ModuleId").map(Element::text).orElse("?").strip()
                + ")/"
            : prefix;
        for (Element child : element.elements()) {
            switch (child.localName()) {
                case "Property" -> propertyPlace(child, scope, secret, add);
                case "copy" -> assignmentPlace(child, scope, add);
                case "Variable" -> child.child("DefaultValue").ifPresent(value -> add.accept(
                    "Variables/" + child.attribute("name").orElse("?"), value));
                default -> workflowPlaces(child, scope, secret, add);
            }
        }
    }

    /** An assignment stands for its literal; without one, for its whole source. */
    private static void assignmentPlace(Element copy, String scope,
        BiConsumer<String, Element> add) {
        String target = copy.child("to").flatMap(to -> to.attribute("variable")
            .or(() -> to.attribute("moduleProperty"))).orElse("?");
        copy.child("from").ifPresent(from -> add.accept(scope + "Assignments/" + target,
            from.child("literal").orElse(from)));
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
            (path, value, marked, holdsProperties) ->
                isMasked(path, holdsProperties, secret));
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

    private static boolean holdsProperties(Element element) {
        return element.elements().stream().anyMatch(child -> child.localName().equals("Property")
            || holdsProperties(child));
    }

    private static boolean isMasked(String path, Element element, Set<String> secret) {
        return isMasked(path, holdsProperties(element), secret);
    }

    /** Whether the place is shown as a placeholder. */
    private static boolean isMasked(String path, boolean holdsProperties, Set<String> secret) {
        return secret.contains(path) || !holdsProperties && isAbove(path, secret);
    }

    private static boolean isAbove(String path, Set<String> secret) {
        String prefix = path + "/";
        return secret.stream().anyMatch(below -> below.startsWith(prefix));
    }
}
