package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import java.io.IOException;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Opens the local files a caller names for an upload, after the checks of feature 022
 * (research D-11, FR-021). Every refusal happens before any call to INUBIT; its message names the
 * rule and never anything of the content.
 */
public final class UploadFiles {

    private final List<Path> folders;
    private final Map<String, Long> maxBytes;
    private final PrivateFileSystem privateFiles;
    private final Path copyDirectory;
    private final Opener opener;

    /** Opens the checked file; a test changes the file system between check and open. */
    interface Opener {
        FileChannel open(Path realPath) throws IOException;
    }

    /**
     * @param folders       the folders an uploaded file must lie in; empty: uploads are off
     * @param maxBytes      the size limit for every {@link UploadType#limitKey()}
     * @param copyDirectory where the private copies for StartCLI are made; created when needed
     * @throws IllegalArgumentException if a type has no limit in {@code maxBytes}
     */
    public UploadFiles(List<Path> folders, Map<String, Long> maxBytes,
        PrivateFileSystem privateFiles, Path copyDirectory) {
        this(folders, maxBytes, privateFiles, copyDirectory, realPath -> FileChannel.open(
            realPath, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS));
    }

    UploadFiles(List<Path> folders, Map<String, Long> maxBytes, PrivateFileSystem privateFiles,
        Path copyDirectory, Opener opener) {
        this.folders = List.copyOf(folders);
        this.maxBytes = completeLimits(maxBytes);
        this.privateFiles = Objects.requireNonNull(privateFiles, "privateFiles");
        this.copyDirectory = Objects.requireNonNull(copyDirectory, "copyDirectory");
        this.opener = Objects.requireNonNull(opener, "opener");
    }

    private static Map<String, Long> completeLimits(Map<String, Long> maxBytes) {
        for (UploadType type : UploadType.values()) {
            if (!maxBytes.containsKey(type.limitKey())) {
                throw new IllegalArgumentException("maxBytes has no limit for " + type.limitKey());
            }
        }
        return Map.copyOf(maxBytes);
    }

    /**
     * Checks {@code file} and opens it once: size, hash and every later read come from that one
     * open file, so a file put in its place afterwards is never sent. The caller closes the
     * result. The checks of the path are repeated after the open. Java cannot ask an open file
     * for its identity, so a folder swapped for a link and back within these steps is not noticed.
     *
     * @throws ToolErrorException {@code NOT_CONFIGURED} without upload folders, {@code TIMEOUT}
     *     if interrupted (the call's deadline), else {@code INVALID_INPUT}
     */
    public UploadFile open(Path file, UploadType type) {
        requireUploadFolders();
        if (!file.isAbsolute()) {
            throw refused(file, "is not an absolute path");
        }
        try {
            requireRegularFileWithoutLinks(file);
            Path realPath = file.toRealPath();
            requireInsideAFolder(realPath);
            return openChecked(realPath, type);
        } catch (ClosedByInterruptException e) {
            throw cancelled(file);
        } catch (IOException e) {
            throw refused(file, "cannot be read (" + e.getClass().getSimpleName() + ")");
        }
    }

    private void requireUploadFolders() {
        if (folders.isEmpty()) {
            throw new ToolErrorException(ToolError.of(ErrorCode.NOT_CONFIGURED,
                "Uploads are off: no upload folder is configured",
                "The setting uploads.folders of the profile is empty",
                "Add the folder of the files to upload to uploads.folders and restart the"
                    + " server"));
        }
    }

    private static void requireRegularFileWithoutLinks(Path file) {
        for (Path element = file; element != null; element = element.getParent()) {
            if (Files.isSymbolicLink(element)) {
                throw refused(file, "is, or lies below, a symbolic link");
            }
        }
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw refused(file, "is not an existing regular file");
        }
    }

    private void requireInsideAFolder(Path realPath) {
        if (folders.stream().noneMatch(folder -> isInside(realPath, folder))) {
            throw refused(realPath, "is outside the folders of uploads.folders");
        }
    }

    private static boolean isInside(Path realPath, Path folder) {
        try {
            return realPath.startsWith(folder.toRealPath());
        } catch (IOException e) {
            return false; // a folder that is gone since the start holds no file
        }
    }

    private UploadFile openChecked(Path realPath, UploadType type) throws IOException {
        Object checkedKey = fileKey(realPath);
        FileChannel channel = opener.open(realPath);
        boolean opened = false;
        try {
            requireStillTheCheckedFile(realPath, checkedKey);
            long size = channel.size();
            requireWithinLimit(realPath, type, size);
            UploadFile upload = new UploadFile(realPath, type, size,
                UploadFile.sha256(channel, size), channel, privateFiles, copyDirectory);
            opened = true;
            return upload;
        } finally {
            if (!opened) {
                channel.close();
            }
        }
    }

    private void requireStillTheCheckedFile(Path realPath, Object checkedKey)
        throws IOException {
        requireRegularFileWithoutLinks(realPath);
        requireInsideAFolder(realPath.toRealPath());
        if (!Objects.equals(checkedKey, fileKey(realPath))) {
            throw refused(realPath, "was replaced while it was opened");
        }
    }

    /** The identity of the file at {@code path}; {@code null} where the system has none. */
    private static Object fileKey(Path path) throws IOException {
        return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS)
            .fileKey();
    }

    private void requireWithinLimit(Path realPath, UploadType type, long size) {
        long limit = maxBytes.get(type.limitKey());
        if (size > limit) {
            throw refused(realPath, "has " + size + " bytes, more than the " + limit
                + " of uploads.maxBytes." + type.limitKey());
        }
    }

    /** The read was interrupted; the interrupt flag of the thread stays set. */
    static ToolErrorException cancelled(Path file) {
        return new ToolErrorException(ToolError.of(ErrorCode.TIMEOUT,
            "Reading the upload file " + file + " was cancelled",
            "The overall deadline of the request expired",
            "Retry, or raise the timeout in the configuration"));
    }

    static ToolErrorException refused(Path file, String rule) {
        return new ToolErrorException(ToolError.of(ErrorCode.INVALID_INPUT,
            "The upload file " + file + " " + rule,
            "An uploaded file must be a regular file without symbolic links in its path, inside"
                + " a folder of uploads.folders, within the size limit of its type, and unchanged"
                + " while the call runs",
            "Name such a file by its real absolute path and retry"));
    }
}
