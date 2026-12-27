package de.dadecker.inubit.mcp.domain.port;

import java.util.List;

/**
 * Read-only exports of artifacts from one INUBIT server (feature 003, research D-8; 8.1:
 * StartCLI {@code export}). Only technical workflows are exported (clarification 2). The archive
 * is returned in memory; the raw export file lives only in a private temporary directory that
 * is deleted on every exit path (FR-026). Feature 005 adds the release export (by tag) and the
 * repository export. Failures are thrown as
 * {@link de.dadecker.inubit.mcp.domain.model.ToolErrorException} with the server id.
 */
public interface ArtifactPort {

    /** The most diagram groups {@link #exportOwnerWithoutGroups} leaves out (research D-21). */
    int MAX_EXCLUDED_GROUPS = 20;
    /** The most registry entries {@link #exportMetadata} names (research D-21). */
    int MAX_METADATA_NAMES = 50;

    /**
     * The export archive of the technical workflows of diagram group {@code diagramGroup} owned
     * by {@code owner}, with the modules they use and the owner's repository.
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException {@code INVALID_INPUT} for a
     *     blank diagram group (StartCLI treats an empty group as "all") or a name StartCLI quoting
     *     cannot carry, {@code NOT_FOUND}, {@code CLI_UNAVAILABLE}, {@code AUTH_FAILED},
     *     {@code TIMEOUT}, {@code UNEXPECTED_RESPONSE}
     */
    byte[] exportWorkflowGroup(String owner, String diagramGroup);

    /**
     * As {@link #exportWorkflowGroup}, with the version history of the workflows and their
     * modules ({@code versionHistory.xml}) as one more entry of the archive (feature 022,
     * research D-15). The history lists the versions; it holds no content of older ones.
     *
     * <p>The default refuses, as {@link #exportOwnerWithoutGroups}.
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException as
     *     {@link #exportWorkflowGroup}
     */
    default byte[] exportWorkflowGroupWithHistory(String owner, String diagramGroup) {
        throw new UnsupportedOperationException("exportWorkflowGroupWithHistory");
    }

    /**
     * The module-only export archive of module {@code name} of plugin type {@code pluginType}
     * owned by {@code owner}.
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException as
     *     {@link #exportWorkflowGroup}
     */
    byte[] exportModule(String owner, String pluginType, String name);

    /**
     * The release export of feature 005 (research D-1, D-4): every diagram group of the technical
     * workflows of {@code owner} that carries {@code tag}, in its tagged version, with the tagged
     * versions of its modules and of the repository files they reference.
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException {@code INVALID_INPUT} for a
     *     blank tag, a wildcard or a value StartCLI quoting cannot carry; {@code NOT_FOUND} if no
     *     diagram group carries the tag; otherwise as {@link #exportWorkflowGroup}
     */
    byte[] exportRelease(String owner, String tag);

    /**
     * The export of the repository file or folder {@code path} ({@code /Root/<owner>/…},
     * feature 005, research D-1): per file its metadata and content.
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException {@code INVALID_INPUT} for a
     *     path outside the repository path rule; {@code NOT_FOUND} if the path does not exist;
     *     otherwise as {@link #exportWorkflowGroup}
     */
    byte[] exportRepository(String path);

    /**
     * The export archive of the technical workflows of {@code owner} without the diagram groups
     * {@code excludeGroups} (1–{@value #MAX_EXCLUDED_GROUPS}; feature 022, research D-21, owner
     * decision 2026-11-14).
     *
     * <p>The default refuses: an adapter that offers the form overrides it (the test doubles of
     * feature 015 do not).
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException {@code INVALID_INPUT} for a
     *     group list StartCLI cannot take or a name its quoting cannot carry; otherwise as
     *     {@link #exportWorkflowGroup}
     */
    default byte[] exportOwnerWithoutGroups(String owner, List<String> excludeGroups) {
        throw new UnsupportedOperationException("exportOwnerWithoutGroups");
    }

    /**
     * The export archive of the metadata registry (feature 022, research D-21): the whole
     * registry for an empty {@code metadataNames}, otherwise only these entries (at most
     * {@value #MAX_METADATA_NAMES}; INUBIT accepts names that do not exist).
     *
     * <p>The default refuses, as {@link #exportOwnerWithoutGroups}.
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException as
     *     {@link #exportOwnerWithoutGroups}
     */
    default byte[] exportMetadata(List<String> metadataNames) {
        throw new UnsupportedOperationException("exportMetadata");
    }
}
