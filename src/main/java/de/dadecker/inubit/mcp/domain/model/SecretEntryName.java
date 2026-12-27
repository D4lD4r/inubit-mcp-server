package de.dadecker.inubit.mcp.domain.model;

import java.util.List;
import java.util.regex.Pattern;

/**
 * The name of a named secret entry (feature 022, research D-10): what a tool call passes instead of
 * a secret value. A login kind, or a name ending in {@code _} plus one, is refused, so that no entry
 * name can stand for a login entry of this server.
 */
public record SecretEntryName(String value) {

    private static final Pattern PATTERN = Pattern.compile("[A-Z][A-Z0-9_]{0,47}");
    private static final List<String> LOGIN_KINDS = List.of("USERNAME", "PASSWORD",
        "TRUSTSTORE_PASSWORD", "E2E_USERNAME", "E2E_PASSWORD");

    /**
     * @throws ToolErrorException {@code INVALID_INPUT}; it never repeats the input, which may be a
     *     secret passed by mistake
     */
    public SecretEntryName {
        if (value == null || !PATTERN.matcher(value).matches()) {
            throw refused("it must match " + PATTERN.pattern());
        }
        for (String kind : LOGIN_KINDS) {
            if (value.equals(kind) || value.endsWith("_" + kind)) {
                throw refused("it must not be or end in the login kind " + kind);
            }
        }
    }

    private static ToolErrorException refused(String rule) {
        return new ToolErrorException(ToolError.of(ErrorCode.INVALID_INPUT,
            "Invalid secretEntry: " + rule,
            "secretEntry names a secret entry of the credential store",
            "Pass the name of the entry, e.g. NEW_USER_PW, never the value"));
    }
}
