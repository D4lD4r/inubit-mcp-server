package de.dadecker.inubit.mcp.adapter.archive.v81;

import de.dadecker.inubit.mcp.adapter.archive.v81.SecretRedactor.Kind;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Element;
import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Node;
import de.dadecker.inubit.mcp.domain.model.KeyMaterial;
import de.dadecker.inubit.mcp.domain.model.SecretPlaceholder;
import de.dadecker.inubit.mcp.domain.model.SecretRules;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * The secret positions of an export archive and their property paths (feature 003 research D-7,
 * feature 004 research D-6): the one walk over workflow and module elements that both the
 * {@link SecretRedactor} (which writes placeholders) and {@link SecretValues} (which reads the
 * values) use, so that the path of a placeholder and the path of the value it stands for are
 * derived identically. What happens at a secret is decided by the {@link Replacer}; the walk
 * counts the kinds and the suspicious names (see {@link SecretRedactor} for the rules).
 */
final class SecretPaths {

    /** The artifact a secret belongs to: a workflow or a module, by name. */
    record Artifact(boolean workflow, String name) {
        Artifact {
            Objects.requireNonNull(name, "name");
        }
    }

    /** What to put where a secret is. */
    @FunctionalInterface
    interface Replacer {

        /**
         * @param path  the property path as a placeholder carries it (already normalized)
         * @param kind  the kind of secret, or {@code null} at a {@link Forced} place
         * @param value the secret value (never logged)
         * @return the text to write instead of {@code value}
         */
        String replace(Artifact artifact, String path, Kind kind, String value);
    }

    /**
     * Places the caller takes as secret whatever the rules of the walk say (feature 029, research
     * D-7). The walk asks for every property, assigned literal and variable default, also for an
     * empty one; a forced place goes to the replacer without a {@link Kind} and is not counted.
     */
    @FunctionalInterface
    interface Forced {

        /**
         * @param path            the property path as a placeholder carries it (already
         *                        normalized)
         * @param value           the value at the place (never logged)
         * @param marked          whether the place is marked as secret, whatever its value is;
         *                        below {@code xslt.sourceVariables} only a place that holds no
         *                        properties is marked by that
         * @param holdsProperties whether properties are nested below the place, each a place of
         *                        its own
         */
        boolean test(String path, String value, boolean marked, boolean holdsProperties);
    }

    static final Set<String> UNTYPED_SECRETS = Set.of("SSLKeyStoreRemoteConnector",
        "SSLKeyStorePasswordRemoteConnector", "smime.keystore.data",
        "smime.keystore.alias.password");
    private static final Set<String> SAVED_TEST_MESSAGES = Set.of("xslt.source", "xslt.target");
    private static final String SOURCE_VARIABLES = "xslt.sourceVariables";
    private static final Pattern SUSPICIOUS =
        Pattern.compile("password|secret|keystore|token", Pattern.CASE_INSENSITIVE);
    private static final Set<String> SCALAR_TYPES = Set.of("Boolean", "Integer");
    /**
     * Demultiplexer per-output settings and structure (feature 034). A demultiplexer names each of
     * its outputs by the target module, so these property names embed a module name — e.g.
     * {@code GetCertificate(693)@@@DeMuxInput} — which makes the certificate name heuristic in
     * {@link #kind} redact the routing condition, the processing order and the branch description
     * as if they were a private key. A demultiplexer output setting is routing configuration,
     * never a secret, and is emitted verbatim.
     */
    private static final Set<String> DEMUX_OUTPUT_SUFFIXES =
        Set.of("@@@DeMuxInput", "@@@ProcessingOrder", "@@@Description");
    /** Demultiplexer structure that is likewise never a secret ({@code namespacesMap} is a Map). */
    private static final Set<String> DEMUX_STRUCTURE_NAMES =
        Set.of("DefaultOutput", "namespacesMap");
    private static final Pattern UNSAFE_PATH_CHARACTERS = Pattern.compile("[{}\\p{Cntrl}]");
    /** The namespace of the variable types ({@code is:password}). */
    static final String VARIABLE_TYPES = "http://inubit.com/variables/types";

    private final Replacer replacer;
    private final Forced forced;
    private final Counts counts = new Counts();
    private Artifact artifact;

    SecretPaths(Replacer replacer) {
        this(replacer, (path, value, marked, holdsProperties) -> false);
    }

    SecretPaths(Replacer replacer, Forced forced) {
        this.replacer = Objects.requireNonNull(replacer, "replacer");
        this.forced = Objects.requireNonNull(forced, "forced");
    }

    /** The {@code Workflow} element {@code element} of workflow {@code name}, walked. */
    Element workflow(String name, Element element) {
        artifact = new Artifact(true, name);
        return workflowElement(element, "", Map.of(), counts);
    }

    /** The {@code Properties} element of module {@code name}, walked. */
    Element module(String name, Element element) {
        artifact = new Artifact(false, name);
        return properties(element, "", counts);
    }

    /** The kinds counted so far. */
    Map<Kind, Integer> kinds() {
        return new EnumMap<>(counts.kinds);
    }

    /** The number of kept values with a secret-like name. */
    int suspicious() {
        return counts.suspicious;
    }

    /** The property path as a placeholder carries it. */
    static String normalize(String path) {
        return UNSAFE_PATH_CHARACTERS.matcher(path.strip()).replaceAll("_");
    }

    // --- module properties ----------------------------------------------------------------------

    /** Redacts the {@code Property} elements below {@code element}; {@code prefix} ends in "/". */
    private Element properties(Element element, String prefix, Counts counts) {
        return element.withChildren(map(element, child -> child.localName().equals("Property")
            ? property(child, prefix, false, counts) : properties(child, prefix, counts)));
    }

    private Element property(Element property, String prefix, boolean inSourceVariables,
        Counts counts) {
        String name = property.attribute("name").orElse("");
        String path = prefix + name;
        String type = property.attribute("type").orElse("");
        if (isForcedProperty(path, property, inSourceVariables)) {
            return forcedReplacement(path, property);
        }
        // A demultiplexer routing/structure property is never a secret; emit it (and, for
        // namespacesMap, its whole subtree) verbatim before any secret heuristic can match the
        // target-module name embedded in its own name. Inside xslt.sourceVariables everything
        // stays a secret (fail-closed), so the exemption does not apply there.
        if (!inSourceVariables && isDemuxStructure(name)) {
            return forcedOnly(property, path + "/", false);
        }
        if (property.hasElements()) {
            boolean variables = inSourceVariables || name.equals(SOURCE_VARIABLES);
            return property.withChildren(map(property, child -> child.localName().equals(
                "Property") ? property(child, path + "/", variables, counts)
                : forcedOnly(child, path + "/", variables)));
        }
        String value = property.text();
        if (value.isBlank()) {
            return property;
        }
        Kind kind = inSourceVariables ? Kind.SOURCE_VARIABLE
            : kind(name, type, isEncrypted(property), value);
        if (kind == null && isKeyMaterial(property, type, value)) {
            kind = Kind.KEY_MATERIAL;
        }
        if (kind == null) {
            if (SUSPICIOUS.matcher(name).find() && !SCALAR_TYPES.contains(type)) {
                counts.suspicious++;
            }
            return property;
        }
        counts.add(kind);
        return property.withText(replace(path, kind, value));
    }

    /**
     * Below an element the rules of the walk leave as it is (a demultiplexer property, another
     * child of a property than a property), only the forced places are replaced.
     */
    private Element forcedOnly(Element element, String prefix, boolean inSourceVariables) {
        return element.withChildren(map(element, child -> {
            if (!child.localName().equals("Property")) {
                return forcedOnly(child, prefix, inSourceVariables);
            }
            String path = prefix + child.attribute("name").orElse("");
            return isForcedProperty(path, child, inSourceVariables)
                ? forcedReplacement(path, child)
                : forcedOnly(child, path + "/", inSourceVariables);
        }));
    }

    /** Whether a property is marked as secret by its type or a mark, whatever its value. */
    private static boolean isMarked(Element property) {
        String type = property.attribute("type").orElse("");
        return type.equals("Password") || type.equals("KeyStore") || isEncrypted(property)
            || type.equals("InternalDocument")
            && KeyMaterial.hasKeyName(property.attribute("documentName").orElse(""));
    }

    private static boolean isEncrypted(Element property) {
        return property.attribute("encrypted").filter("true"::equals).isPresent();
    }

    /** A demultiplexer routing/structure property, which is never a secret (feature 034). */
    private static boolean isDemuxStructure(String name) {
        if (DEMUX_STRUCTURE_NAMES.contains(name)) {
            return true;
        }
        for (String suffix : DEMUX_OUTPUT_SUFFIXES) {
            if (name.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    /** The kind of secret a property holds, or {@code null}. */
    static Kind kind(String name, String type, boolean encrypted, String value) {
        if (type.equals("Password")) {
            return Kind.PASSWORD;
        }
        if (encrypted) {
            return Kind.ENCRYPTED;
        }
        if (type.equals("KeyStore")) {
            return Kind.KEYSTORE;
        }
        if (UNTYPED_SECRETS.contains(name)) {
            return Kind.UNTYPED_SECRET;
        }
        if (SAVED_TEST_MESSAGES.contains(name)) {
            return Kind.SAVED_TEST_MESSAGE;
        }
        boolean certificate = type.equals("X509")
            || name.toLowerCase(Locale.ROOT).contains("certificate");
        if (certificate && !isPlainCertificate(value)) {
            return Kind.PRIVATE_KEY_CERTIFICATE;
        }
        return null;
    }

    /**
     * Key material in a property that is not a secret type (review I3): an
     * {@code InternalDocument} named like a keystore, or a value that
     * {@link SecretRules#isKeyMaterial} flags (the one key-material rule, feature 022 FR-010). A
     * placeholder of an earlier redaction is never key material.
     */
    static boolean isKeyMaterial(Element property, String type, String value) {
        if (SecretPlaceholder.isPlaceholder(value.strip())) {
            return false;
        }
        if (type.equals("InternalDocument")
            && KeyMaterial.hasKeyName(property.attribute("documentName").orElse(""))) {
            return true;
        }
        return SecretRules.isKeyMaterial(Optional.of(type), value);
    }

    /** True if {@code value} is one X.509 certificate (base64 DER or PEM) and nothing else. */
    static boolean isPlainCertificate(String value) {
        if (value.contains("PRIVATE KEY")) {
            return false;
        }
        byte[] bytes;
        String stripped = value.strip();
        try {
            bytes = stripped.startsWith("-----BEGIN") ? stripped.getBytes(
                StandardCharsets.US_ASCII)
                : Base64.getMimeDecoder().decode(stripped);
        } catch (IllegalArgumentException e) {
            return false;
        }
        try {
            CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(bytes));
            return true;
        } catch (CertificateException | RuntimeException e) {
            return false;
        }
    }

    // --- workflows -------------------------------------------------------------------------------

    /**
     * Redacts below a workflow element: node properties (prefixed by the node), password
     * literals of assignments and defaults of password variables.
     */
    private Element workflowElement(Element element, String prefix,
        Map<String, String> inherited, Counts counts) {
        Map<String, String> namespaces = new HashMap<>(inherited);
        element.namespaces().forEach(ns -> namespaces.put(ns.prefix(), ns.uri()));
        String scope = prefix;
        if (element.localName().equals("WorkflowModule")) {
            scope = "WorkflowModule(" + element.child("ModuleId").map(Element::text)
                .orElse("?").strip() + ")/";
        }
        String nodeScope = scope;
        return element.withChildren(map(element, child -> switch (child.localName()) {
            case "Property" -> property(child, nodeScope, false, counts);
            case "copy" -> copy(child, nodeScope, counts);
            case "Variable" -> variable(child, namespaces, counts);
            default -> workflowElement(child, nodeScope, namespaces, counts);
        }));
    }

    private Element copy(Element copy, String scope, Counts counts) {
        String target = copy.child("to").flatMap(to -> to.attribute("variable")
            .or(() -> to.attribute("moduleProperty"))).orElse("?");
        String path = scope + "Assignments/" + target;
        return copy.withChildren(map(copy, child -> child.localName().equals("from")
            ? child.withChildren(map(child, literal -> literal.localName().equals("literal")
                ? assigned(literal, path,
                    literal.attribute("isPassword").filter("true"::equals).isPresent(),
                    Kind.PASSWORD_LITERAL, counts)
                : literal))
            : child));
    }

    /**
     * A variable whose type is {@code password} in the namespace {@value #VARIABLE_TYPES}
     * (usually written {@code is:password}; the prefix is resolved, review M3).
     */
    private Element variable(Element variable, Map<String, String> inherited,
        Counts counts) {
        Map<String, String> namespaces = new HashMap<>(inherited);
        variable.namespaces().forEach(ns -> namespaces.put(ns.prefix(), ns.uri()));
        String type = variable.attribute("type").orElse("").strip();
        int colon = type.indexOf(':');
        String uri = colon < 0 ? null : namespaces.get(type.substring(0, colon));
        // an undeclared prefix cannot be resolved: fail closed (stage-2 review)
        boolean password = colon >= 0 && type.substring(colon + 1).equals("password")
            && (uri == null || VARIABLE_TYPES.equals(uri));
        String path = "Variables/" + variable.attribute("name").orElse("?");
        if (password && variable.child("DefaultValue").isEmpty()) {
            askForAbsent(path);
        }
        return variable.withChildren(map(variable, child -> child.localName()
            .equals("DefaultValue")
            ? assigned(child, path, password, Kind.PASSWORD_DEFAULT, counts) : child));
    }

    /** An assigned literal or a variable default: a secret if it is one of a password. */
    private Element assigned(Element element, String path, boolean password, Kind kind,
        Counts counts) {
        if (isForced(path, element, password, false)) {
            return forcedReplacement(path, element);
        }
        return password && !element.text().isBlank() ? counted(element, kind, path, counts)
            : element;
    }

    private Element counted(Element element, Kind kind, String path, Counts counts) {
        counts.add(kind);
        return element.withText(replace(path, kind, element.text()));
    }

    // --- helpers ---------------------------------------------------------------------------------

    private boolean isForcedProperty(String path, Element property, boolean inSourceVariables) {
        boolean holdsProperties = holdsProperties(property);
        boolean marked = isMarked(property) || inSourceVariables && !holdsProperties;
        return isForced(path, property, marked, holdsProperties);
    }

    /** A marked place without an element: a forced one is reported, nothing is written. */
    private void askForAbsent(String path) {
        if (forced.test(normalize(path), "", true, false)) {
            replace(path, null, "");
        }
    }

    private boolean isForced(String path, Element element, boolean marked,
        boolean holdsProperties) {
        return forced.test(normalize(path), element.text(), marked, holdsProperties);
    }

    private static boolean holdsProperties(Element element) {
        return element.elements().stream().anyMatch(child -> child.localName().equals("Property")
            || holdsProperties(child));
    }

    private Element forcedReplacement(String path, Element element) {
        return element.withText(replace(path, null, element.text()));
    }

    private String replace(String path, Kind kind, String value) {
        return replacer.replace(artifact, normalize(path), kind, value);
    }

    /** The children of {@code element} with every child element mapped by {@code mapper}. */
    private static List<Node> map(Element element,
        UnaryOperator<Element> mapper) {
        List<Node> children = new ArrayList<>(element.children().size());
        for (Node child : element.children()) {
            children.add(child instanceof Element e ? mapper.apply(e) : child);
        }
        return children;
    }

    /** Counts per kind and of suspicious names. */
    private static final class Counts {

        private final Map<Kind, Integer> kinds = new EnumMap<>(Kind.class);
        private int suspicious;

        void add(Kind kind) {
            kinds.merge(kind, 1, Integer::sum);
        }

        RedactionReport report() {
            return new RedactionReport(kinds, suspicious);
        }
    }
}
