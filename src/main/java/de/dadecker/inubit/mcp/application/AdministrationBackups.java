package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.application.BackupStore.AdministrationScope;
import de.dadecker.inubit.mcp.application.BackupStore.Manifest;
import de.dadecker.inubit.mcp.application.BackupStore.Manifest.ObjectKind;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WorkspacePath;
import de.dadecker.inubit.mcp.domain.port.ArchiveCodecPort;
import de.dadecker.inubit.mcp.domain.port.ArtifactPort;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The backup before every delete, rename or replace of an object INUBIT can export (feature 022,
 * research D-15, FR-018): the export of the object, stored as an
 * {@link Manifest.Kind#ADMINISTRATION} backup under the audit id of the change.
 *
 * <p>A workflow is exported with its diagram group and the version history. The history lists
 * the versions; it holds no content of older ones. A module is exported without history: no
 * history form of a module export is recorded.
 *
 * <p>A caller sends its change only after one of these methods returned. Each throws a
 * {@link ToolErrorException} that says nothing was sent if the export fails, if a workflow or
 * module export does not hold the object, or if the backup cannot be stored.
 */
public final class AdministrationBackups {

    private static final Logger LOG = LoggerFactory.getLogger(AdministrationBackups.class);
    /** The backup name of a metadata import, which may replace any entry of the registry. */
    private static final String WHOLE_REGISTRY = "*";
    /** The entry a history export adds; the archive reader of the imports refuses it. */
    private static final String HISTORY_ENTRY = "versionHistory.xml";
    /** The bound of the archive reader, which this layer cannot reference. */
    static final long MAX_EXPORT_BYTES = 128L << 20;

    private final BackupStore store;
    private final Function<NodeId, ArtifactPort> artifacts;
    private final ArchiveCodecPort codec;
    private final Clock clock;

    public AdministrationBackups(BackupStore store, Function<NodeId, ArtifactPort> artifacts,
        ArchiveCodecPort codec, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.artifacts = Objects.requireNonNull(artifacts, "artifacts");
        this.codec = Objects.requireNonNull(codec, "codec");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Before a workflow changes: the export of its diagram group with the history. */
    public Manifest workflow(UUID auditId, NodeId node, String owner, String diagramGroup,
        String workflow) {
        Manifest pending = Manifest.administration(auditId.toString(),
            new AdministrationScope(node, ObjectKind.WORKFLOW, workflow), owner, clock.instant());
        return backUp(pending, () -> {
            byte[] export = artifacts.apply(node)
                .exportWorkflowGroupWithHistory(owner, diagramGroup);
            requireHeld(pending, export, path -> path.kind() == WorkspacePath.Kind.WORKFLOW
                && path.segments().equals(List.of(diagramGroup, workflow)),
                "the workflow " + workflow + " of diagram group " + diagramGroup);
            return export;
        });
    }

    /** Before a module changes, a keystore deployment to it included. */
    public Manifest module(UUID auditId, NodeId node, String owner, String pluginType,
        String name) {
        Manifest pending = Manifest.administration(auditId.toString(),
            new AdministrationScope(node, ObjectKind.MODULE, name), owner, clock.instant());
        return backUp(pending, () -> {
            byte[] export = artifacts.apply(node).exportModule(owner, pluginType, name);
            requireHeld(pending, export, path -> path.kind() == WorkspacePath.Kind.MODULE_INDEX
                && path.segments().equals(List.of(pluginType, name)), "the module " + name);
            return export;
        });
    }

    /** Before a metadata import: the whole metadata registry. */
    public Manifest metadataRegistry(UUID auditId, NodeId node) {
        return backUp(ownerless(auditId, node, ObjectKind.METADATA, WHOLE_REGISTRY),
            () -> artifacts.apply(node).exportMetadata(List.of()));
    }

    /** Before a metadata entry is renamed. */
    public Manifest metadataEntry(UUID auditId, NodeId node, String name) {
        return backUp(ownerless(auditId, node, ObjectKind.METADATA, name),
            () -> artifacts.apply(node).exportMetadata(List.of(name)));
    }

    /** Before a repository file or directory is deleted, renamed or overwritten. */
    public Manifest repository(UUID auditId, NodeId node, String path) {
        return backUp(ownerless(auditId, node, ObjectKind.REPOSITORY, path),
            () -> artifacts.apply(node).exportRepository(path));
    }

    /**
     * `export` without the version history, as the imports read an archive.
     *
     * @throws ToolErrorException {@code UNEXPECTED_RESPONSE} if it is not a readable ZIP or
     *     what remains is larger than {@link #MAX_EXPORT_BYTES}
     */
    static byte[] withoutHistory(byte[] export) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(export));
            ZipOutputStream out = new ZipOutputStream(bytes)) {
            long remaining = MAX_EXPORT_BYTES;
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                if (!entry.getName().equals(HISTORY_ENTRY)) {
                    out.putNextEntry(new ZipEntry(entry.getName()));
                    remaining -= copy(in, out, remaining);
                    out.closeEntry();
                }
            }
        } catch (IOException e) {
            throw unreadable("The export is not a readable ZIP archive ("
                + e.getClass().getSimpleName() + ")");
        }
        return bytes.toByteArray();
    }

    /** Copies the current entry of `in`; refuses it as soon as it exceeds `limit` bytes. */
    private static long copy(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] buffer = new byte[8192];
        long copied = 0;
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            copied += n;
            if (copied > limit) {
                throw unreadable("The export is too large (more than " + MAX_EXPORT_BYTES
                    + " bytes)");
            }
            out.write(buffer, 0, n);
        }
        return copied;
    }

    private static ToolErrorException unreadable(String message) {
        return new ToolErrorException(ToolError.of(ErrorCode.UNEXPECTED_RESPONSE, message,
            "StartCLI or the export format behaved differently than recorded for INUBIT 8.1",
            "Check the INUBIT client version (cliHome) and retry"));
    }

    private Manifest ownerless(UUID auditId, NodeId node, ObjectKind kind, String name) {
        return Manifest.administration(auditId.toString(),
            new AdministrationScope(node, kind, name), clock.instant());
    }

    /** Refuses an export without the object: the change could not be undone with it. */
    private void requireHeld(Manifest pending, byte[] export, Predicate<WorkspacePath> object,
        String description) {
        boolean held = codec.prepare(pending.node().group(), pending.owner(),
            List.of(withoutHistory(export))).files().keySet().stream()
            .map(ImportService::workspacePath)
            .flatMap(Optional::stream)
            .anyMatch(object);
        if (!held) {
            throw new ToolErrorException(ToolError.of(ErrorCode.NOT_FOUND,
                "The export does not hold " + description,
                "It does not exist under this name, is not technical, or belongs to another"
                    + " diagram group, plugin type or owner",
                "Check its name and where it belongs on the node, then retry"));
        }
    }

    private Manifest backUp(Manifest pending, Supplier<byte[]> export) {
        byte[] exported = exported(pending, export);
        try {
            return store.write(pending, List.of(exported));
        } catch (UncheckedIOException e) {
            throw storageFailure(pending, e, "The backup directory " + store.root()
                + " is not writable or full", "Fix the backup directory, then retry");
        } catch (IllegalStateException e) {
            throw storageFailure(pending, e, "The audit id of this change was used before",
                "Retry, so that the change gets a new audit id");
        }
    }

    private static byte[] exported(Manifest pending, Supplier<byte[]> export) {
        try {
            return export.get();
        } catch (ToolErrorException e) {
            ToolError cause = e.error();
            throw new ToolErrorException(new ToolError(cause.code(),
                nothingSent(pending, cause.message()), cause.likelyCause(), cause.nextStep(),
                Optional.of(pending.node()), cause.excerpt()), e.details().orElse(null))
                .withWarnings(e.warnings());
        } catch (RuntimeException e) {
            LOG.warn("The export for the backup on {} failed", pending.node(), e);
            throw new ToolErrorException(ToolError.of(ErrorCode.INTERNAL,
                nothingSent(pending, e.getMessage()),
                "The export itself failed, for example because the node does not offer it",
                "See the server log for the failure, then retry").withNode(pending.node()));
        }
    }

    private static ToolErrorException storageFailure(Manifest pending, RuntimeException e,
        String likelyCause, String nextStep) {
        LOG.warn("The backup on {} could not be stored", pending.node(), e);
        return new ToolErrorException(ToolError.of(ErrorCode.INTERNAL,
            nothingSent(pending, e.getMessage()), likelyCause, nextStep)
            .withNode(pending.node()));
    }

    private static String nothingSent(Manifest pending, String reason) {
        return "No backup of " + pending.scope() + " could be taken, so nothing was sent: "
            + reason;
    }
}
