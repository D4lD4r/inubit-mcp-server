package de.dadecker.inubit.mcp.config;

import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.SecretEntryName;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * The credential store entry names of one node (feature 011, research R-6; until 0.7.0 the names
 * of its credential environment variables, 002 research D-6):
 * {@code <PREFIX>_<GROUP>_<NODE>_<KIND>} (node-specific) and {@code <PREFIX>_<GROUP>_<KIND>}
 * (group-wide), with {@code KIND} one of {@link #USERNAME}, {@link #PASSWORD},
 * {@link #TRUSTSTORE_PASSWORD}. Group and node names are upper-cased and every character other
 * than {@code A-Z0-9} becomes {@code _}. Named secret entries (feature 022, research D-10) use the
 * same two forms with {@code KIND} {@code ENTRY_<NAME>}.
 *
 * @param prefix the effective prefix ({@code prefix} of the node's source, else
 *     {@code credentials.prefix}, else {@code INUBIT_<PROFILE>}); not validated here, so that
 *     messages can name the entries even of a configuration with errors
 */
public record CredentialNames(String prefix, NodeId node) {

    public static final String USERNAME = "USERNAME";
    public static final String PASSWORD = "PASSWORD";
    public static final String TRUSTSTORE_PASSWORD = "TRUSTSTORE_PASSWORD";
    /** Every kind of the node credentials, in this order. */
    public static final List<String> KINDS = List.of(USERNAME, PASSWORD, TRUSTSTORE_PASSWORD);
    /** The optional basic authentication of the SOAP end-to-end tests (feature 004). */
    public static final String E2E_USERNAME = "E2E_USERNAME";
    public static final String E2E_PASSWORD = "E2E_PASSWORD";
    /** The kinds of the end-to-end test credentials. */
    public static final List<String> E2E_KINDS = List.of(E2E_USERNAME, E2E_PASSWORD);
    /** The namespace of the named secret entries. */
    public static final String ENTRY = "ENTRY";

    public CredentialNames {
        Objects.requireNonNull(prefix, "prefix");
        Objects.requireNonNull(node, "node");
    }

    /** The node-specific variable, e.g. {@code INUBIT_ACME_TEST_NODE1_PASSWORD}. */
    public String nodeName(String kind) {
        return groupPart() + "_" + normalize(node.name()) + "_" + kind;
    }

    /** The group-wide variable, e.g. {@code INUBIT_ACME_TEST_PASSWORD}. */
    public String groupName(String kind) {
        return groupPart() + "_" + kind;
    }

    /** Node-specific then group-wide variable; the first non-empty one wins. */
    public List<String> candidates(String kind) {
        return List.of(nodeName(kind), groupName(kind));
    }

    /** Node-specific then group-wide name of a secret entry. */
    public List<String> entryCandidates(SecretEntryName name) {
        return candidates(ENTRY + "_" + name.value());
    }

    /** Every login entry name of any node of the profile; no secret entry may resolve to one. */
    public static Set<String> allLoginCandidates(ProfileConfig profile) {
        return profile.credentialNameSet();
    }

    /** Both variables for a message: {@code <node variable> (or <group variable>)}. */
    public String either(String kind) {
        return nodeName(kind) + " (or " + groupName(kind) + ")";
    }

    private String groupPart() {
        return prefix + "_" + normalize(node.group().value());
    }

    /** Upper case; every character other than {@code A-Z0-9} becomes {@code _}. */
    static String normalize(String name) {
        return name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "_");
    }
}
