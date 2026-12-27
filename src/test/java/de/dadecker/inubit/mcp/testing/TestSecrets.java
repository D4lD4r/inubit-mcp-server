package de.dadecker.inubit.mcp.testing;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.adapter.NodeSecrets;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Credentials for tests (feature 011): the entry names of the credential store are the variable
 * names of earlier versions, so a map of names to values becomes a {@link FakeCredentialStore}.
 */
public final class TestSecrets {

    /** Feature 020 (SC-003): a password as configured for a node. */
    public static final String CONFIGURED_PASSWORD = "configured-password-0001";
    /** Feature 020 (SC-003): the one-time password of a temporary trust store. */
    public static final String TRUST_STORE_PASSWORD = "trust-store-password-0001";
    /** Feature 020 (SC-003): a payload value under a credential-like name. */
    public static final String CREDENTIAL_PAYLOAD_VALUE = "credential-payload-value-0001";
    /** Feature 022 (SC-005): the value of a named secret entry. */
    public static final String SECRET_ENTRY_VALUE = "secret-entry-value-0001";
    /** Free-text secret of an INUBIT answer, printed as {@code password=<value>}. */
    public static final String FREE_TEXT_PASSWORD = "free-text-password-0001";
    /** Free-text secret of an INUBIT answer, printed as {@code pwd=<value>}. */
    public static final String FREE_TEXT_PWD = "free-text-pwd-0001";
    /** Free-text secret of an INUBIT answer, printed as a {@code Bearer} token. */
    public static final String FREE_TEXT_BEARER = "free-text-bearer-token-0001";
    /** Free-text secret of an INUBIT answer, printed as the password of a JDBC URL. */
    public static final String FREE_TEXT_JDBC_PASSWORD = "free-text-jdbc-password-0001";
    /** Free-text secret of an INUBIT answer, printed as the password of a URL's user-info. */
    public static final String FREE_TEXT_URL_PASSWORD = "free-text-url-password-0001";
    /**
     * One line with each free-text secret in the form a server prints it; none of them is known
     * to the {@code SecretScrubber}.
     */
    public static final String FREE_TEXT_SECRETS = "password=" + FREE_TEXT_PASSWORD + " pwd="
        + FREE_TEXT_PWD + " sent Bearer " + FREE_TEXT_BEARER
        + " url jdbc:sqlserver://db.example.test:1433;user=app;password="
        + FREE_TEXT_JDBC_PASSWORD + " db jdbc:postgresql://app:" + FREE_TEXT_URL_PASSWORD
        + "@db.example.test:5432/app";

    private TestSecrets() {
    }

    /**
     * Feature 020 (SC-003, "leak check"): {@code text} (a message, warning, log line, excerpt,
     * frame or request) contains none of the secrets above.
     */
    public static void assertNoLeak(String text) {
        assertThat(text).doesNotContain(CONFIGURED_PASSWORD, TRUST_STORE_PASSWORD,
            CREDENTIAL_PAYLOAD_VALUE, SECRET_ENTRY_VALUE, FREE_TEXT_PASSWORD, FREE_TEXT_PWD,
            FREE_TEXT_BEARER, FREE_TEXT_JDBC_PASSWORD, FREE_TEXT_URL_PASSWORD);
    }

    /** A credential store double holding {@code entries} (account → value). */
    public static FakeCredentialStore store(Map<String, String> entries) {
        FakeCredentialStore store = new FakeCredentialStore();
        entries.forEach(store::put);
        return store;
    }

    /** One credential store {@link NodeSecrets} per node, reading {@code entries} on first use. */
    public static Map<NodeId, NodeSecrets> credentialStore(List<EffectiveNodeConfig> servers,
        Map<String, String> entries, SecretScrubber scrubber) {
        FakeCredentialStore store = store(entries);
        Map<NodeId, NodeSecrets> secrets = new HashMap<>();
        for (EffectiveNodeConfig server : servers) {
            secrets.put(server.id(), NodeSecrets.credentialStore(server, store, scrubber,
                Clock.systemUTC()));
        }
        return secrets;
    }
}
