package de.dadecker.inubit.mcp.config;

import de.dadecker.inubit.mcp.application.ActionSpec;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code administration} block of a group (feature 022, research D-9): the opt-ins for the
 * administration areas, built-in {@code false}. It exists only on groups, so
 * {@code administration} on a node or in {@code defaults}, and any other key below it, is an
 * unknown key.
 *
 * @param objects     delete, rename, metadata import, repository delete, IS Connector start
 * @param libraries   libraries, plug-ins, EDI rules, module keys
 * @param settings    threads, privileged share, DB tolerance, configuration, license, backup
 *                    start options
 * @param users       users, groups, roles, imports, messages
 * @param runtimeData run-time data export, import, resume, delete, validate, list blocked
 */
public record AdministrationConfig(boolean objects, boolean libraries, boolean settings,
    boolean users, boolean runtimeData) {

    /** Whether the changes of {@code area} are enabled; some areas need no opt-in (D-12). */
    public boolean enabled(ActionSpec.Area area) {
        return switch (area) {
            case OPERATION, READ -> true;
            case OBJECTS -> objects;
            case LIBRARIES -> libraries;
            case SETTINGS -> settings;
            case USERS -> users;
            case RUNTIME_DATA -> runtimeData;
        };
    }

    /** The YAML keys of the enabled areas, in the order of the block. */
    public List<String> enabledKeys() {
        List<String> keys = new ArrayList<>();
        if (objects) {
            keys.add("objects");
        }
        if (libraries) {
            keys.add("libraries");
        }
        if (settings) {
            keys.add("settings");
        }
        if (users) {
            keys.add("users");
        }
        if (runtimeData) {
            keys.add("runtimeData");
        }
        return List.copyOf(keys);
    }
}
