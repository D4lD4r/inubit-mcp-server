package de.dadecker.inubit.mcp.adapter.archive.v81;

import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Element;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Text;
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
    private static final String NAMELESS = "?";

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
     * placeholder, so its copies get a neutral one; {@link #file} still leaves out a file that
     * would have to show a placeholder there.
     */
    private void addCopies(WorkspacePath.Kind kind, Element root, Set<String> secret) {
        places(kind, root, secret).forEach((path, places) -> places.stream()
            .filter(place -> isMasked(path, place.value(), secret))
            .forEach(place -> place.copied().ifPresent(element -> addValues(element,
                new SecretPlaceholder(path.isBlank() ? NAMELESS : path)))));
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
        Optional<Element> sentShown = sentRoot.map(root -> hidden(kind, root, secret));
        Optional<Element> serverShown = serverRoot.map(root -> hidden(kind, root, secret));
        List<String> notes = sentRoot.isPresent() && serverRoot.isPresent()
            ? notes(kind, new Side(sentRoot.get(), sentShown.get()),
                new Side(serverRoot.get(), serverShown.get()), secret)
            : List.of();
        return new Shown(sentShown.map(this::rendered), serverShown.map(this::rendered), notes,
            Optional.empty());
    }

    /** An element as it is shown. */
    private byte[] rendered(Element element) {
        return copies.maskXml(XmlNormalizer.normalize(element));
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

    /** The tree of one side as it was read and with its secret places replaced. */
    private record Side(Element read, Element shown) {
    }

    /**
     * What the shown content does not say (contracts/verify-report.md §3): the occurrences of a
     * path are compared in document order.
     */
    private List<String> notes(WorkspacePath.Kind kind, Side sent, Side server,
        Set<String> secret) {
        Map<String, List<Place>> sentPlaces = places(kind, sent.read(), secret);
        Map<String, List<Place>> serverPlaces = places(kind, server.read(), secret);
        Map<String, List<Place>> exportedPlaces =
            places(kind, asExported(kind, sent.read()), secret);
        Map<String, List<Place>> sentShown = places(kind, sent.shown(), secret);
        Map<String, List<Place>> serverShown = places(kind, server.shown(), secret);
        Set<String> documents = documentReferences(kind, sent.read());
        Set<String> paths = new LinkedHashSet<>(sentPlaces.keySet());
        paths.addAll(serverPlaces.keySet());
        Set<String> notes = new LinkedHashSet<>();
        for (String path : paths) {
            List<Place> before = sentPlaces.getOrDefault(path, List.of());
            List<Place> after = serverPlaces.getOrDefault(path, List.of());
            for (int i = 0; i < after.size(); i++) {
                Element old = i < before.size() ? before.get(i).value() : null;
                Element now = after.get(i).value();
                if (isMasked(path, now, secret)
                    || old != null && isMasked(path, old, secret)) {
                    boolean placeholderUnexpected = old != null && !isPlaceholderValue(old)
                        && !documents.contains(old.text())
                        && !isPlaceholderValue(exportedPlaces.get(path).get(i).value());
                    secretNote(path, old, now, placeholderUnexpected).ifPresent(notes::add);
                } else if (old != null && differsOnlyInCopies(old, now)) {
                    notes.add(path + ": the difference is in a masked copy of a secret");
                }
            }
            if (linesNeedTheirName(sentShown.getOrDefault(path, List.of()),
                serverShown.getOrDefault(path, List.of()))) {
                notes.add(path + ": some of the lines above belong to it");
            }
        }
        return List.copyOf(notes);
    }

    /**
     * Whether an occurrence, shown differently or on one side only, has differing lines that its
     * name need not stand on.
     */
    private boolean linesNeedTheirName(List<Place> sent, List<Place> server) {
        for (int i = 0; i < Math.max(sent.size(), server.size()); i++) {
            Optional<Place> old = i < sent.size() ? Optional.of(sent.get(i)) : Optional.empty();
            Optional<Place> now =
                i < server.size() ? Optional.of(server.get(i)) : Optional.empty();
            boolean nameApart = Stream.concat(old.stream(), now.stream())
                .anyMatch(Place::nameMayStandApart);
            if (nameApart && !Arrays.equals(shownLines(old), shownLines(now))) {
                return true;
            }
        }
        return false;
    }

    /** The lines of a place as they are shown; none if it is missing. */
    private byte[] shownLines(Optional<Place> place) {
        return place.map(present -> rendered(present.own())).orElse(new byte[0]);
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

    private enum PlaceType { PROPERTY, ASSIGNMENT, VARIABLE_DEFAULT }

    /**
     * One occurrence of a property path.
     *
     * @param element the {@code Property}, the {@code from} of an assignment or the
     *                {@code DefaultValue} of a variable
     */
    private record Place(PlaceType type, Element element) {

        /** What holds the value: of an assignment its literal, without one its whole source. */
        Element value() {
            return type == PlaceType.ASSIGNMENT ? element.child("literal").orElse(element)
                : element;
        }

        /**
         * What counts for copies if the place is secret: of an assignment only a literal, so
         * that the harmless text of an expression stays readable.
         */
        Optional<Element> copied() {
            return type == PlaceType.ASSIGNMENT ? element.child("literal") : Optional.of(element);
        }

        /** The element without the properties directly below it, which are places of their own. */
        Element own() {
            if (type != PlaceType.PROPERTY || !element.hasElements()) {
                return element;
            }
            return element.withChildren(element.children().stream()
                .filter(child -> child instanceof Element below
                    ? !below.localName().equals("Property")
                    : !(child instanceof Text text && text.value().isBlank()))
                .toList());
        }

        /**
         * Whether a line of the place can differ without holding its name: always for an
         * assignment or a variable default, for a property if it is shown on several lines.
         */
        boolean nameMayStandApart() {
            Element own = own();
            return type != PlaceType.PROPERTY || own.hasElements() || own.text().contains("\n");
        }
    }

    /**
     * The properties, assignments and variable defaults of a file by property path, built as
     * {@link SecretPaths} builds it, each path with its occurrences in document order. Nothing is
     * listed below a path of {@code secret}, which is hidden as a whole.
     */
    private static Map<String, List<Place>> places(WorkspacePath.Kind kind, Element root,
        Set<String> secret) {
        Map<String, List<Place>> places = new LinkedHashMap<>();
        BiConsumer<String, Place> add = (path, place) -> places
            .computeIfAbsent(SecretPaths.normalize(path), key -> new ArrayList<>()).add(place);
        switch (kind) {
            case WORKFLOW -> workflowPlaces(root, "", secret, add);
            case MODULE -> propertyPlaces(root, "", secret, add);
            default -> { // an index entry has none
            }
        }
        return places;
    }

    private static void propertyPlaces(Element element, String prefix, Set<String> secret,
        BiConsumer<String, Place> add) {
        for (Element child : element.elements()) {
            if (child.localName().equals("Property")) {
                propertyPlace(child, prefix, secret, add);
            } else {
                propertyPlaces(child, prefix, secret, add);
            }
        }
    }

    private static void propertyPlace(Element property, String prefix, Set<String> secret,
        BiConsumer<String, Place> add) {
        String path = prefix + property.attribute("name").orElse("");
        add.accept(path, new Place(PlaceType.PROPERTY, property));
        if (!secret.contains(SecretPaths.normalize(path))) {
            propertyPlaces(property, path + "/", secret, add);
        }
    }

    private static void workflowPlaces(Element element, String prefix, Set<String> secret,
        BiConsumer<String, Place> add) {
        String scope = element.localName().equals("WorkflowModule")
            ? "WorkflowModule(" + element.child("ModuleId").map(Element::text).orElse("?").strip()
                + ")/"
            : prefix;
        for (Element child : element.elements()) {
            switch (child.localName()) {
                case "Property" -> propertyPlace(child, scope, secret, add);
                case "copy" -> assignmentPlace(child, scope, add);
                case "Variable" -> child.child("DefaultValue").ifPresent(value -> add.accept(
                    "Variables/" + child.attribute("name").orElse(NAMELESS),
                    new Place(PlaceType.VARIABLE_DEFAULT, value)));
                default -> workflowPlaces(child, scope, secret, add);
            }
        }
    }

    private static void assignmentPlace(Element copy, String scope,
        BiConsumer<String, Place> add) {
        String target = copy.child("to").flatMap(to -> to.attribute("variable")
            .or(() -> to.attribute("moduleProperty"))).orElse(NAMELESS);
        copy.child("from").ifPresent(from -> add.accept(scope + "Assignments/" + target,
            new Place(PlaceType.ASSIGNMENT, from)));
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
    private static Element hidden(WorkspacePath.Kind kind, Element root, Set<String> secret) {
        Set<String> documents = documentReferences(kind, root);
        SecretPaths paths = new SecretPaths((artifact, path, secretKind, value) ->
            isPlaceholder(value) || documents.contains(value) ? value
                : new SecretPlaceholder(path).render(),
            (path, value, marked, holdsProperties) ->
                isMasked(path, holdsProperties, secret));
        return walk(kind, root, paths);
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
