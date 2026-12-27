package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The private copy of an upload for StartCLI, which opens a file by its path again (feature 022,
 * research D-11): the file and its directory are for the owner only, its SHA-256 equals the one
 * of the check, and both are deleted on {@link #close()}, at the latest when the server shuts
 * down. StartCLI and every check of the content read this copy, never the caller's path.
 */
public final class PrivateUploadCopy implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(PrivateUploadCopy.class);

    private final Path path;
    private final String sha256;

    private PrivateUploadCopy(Path path, String sha256) {
        this.path = path;
        this.sha256 = sha256;
    }

    public Path path() {
        return path;
    }

    public String sha256() {
        return sha256;
    }

    @Override
    public void close() {
        delete(path);
    }

    static PrivateUploadCopy of(UploadFile source, PrivateFileSystem privateFiles,
        Path parent) {
        Path copy = null;
        boolean verified = false;
        try {
            copy = createEmpty(source.path().getFileName(), privateFiles, parent);
            if (!write(source, copy).equals(source.sha256())) {
                throw UploadFiles.refused(source.path(), "was changed after it was checked");
            }
            verified = true;
            return new PrivateUploadCopy(copy, source.sha256());
        } catch (IOException e) {
            throw UploadFiles.refused(source.path(), "could not be copied to a private file ("
                + e.getClass().getSimpleName() + ")");
        } finally {
            if (!verified && copy != null) {
                delete(copy);
            }
        }
    }

    /** An empty private file in a new private directory, both deleted on shutdown at the latest. */
    private static Path createEmpty(Path name, PrivateFileSystem privateFiles, Path parent)
        throws IOException {
        privateFiles.createDirectories(parent);
        Path directory = privateFiles.createTempDirectory(parent, "upload-");
        // the JVM deletes in reverse order of registration: the file before its directory
        directory.toFile().deleteOnExit();
        Path copy = directory.resolve(name);
        copy.toFile().deleteOnExit();
        return privateFiles.createFile(copy);
    }

    /** Writes the checked bytes of {@code source} and returns the SHA-256 of what was written. */
    private static String write(UploadFile source, Path copy) throws IOException {
        FileChannel checked = (FileChannel) source.channel();
        try (FileChannel target = FileChannel.open(copy, StandardOpenOption.READ,
            StandardOpenOption.WRITE)) {
            long written = 0;
            while (written < source.size()) {
                long count = checked.transferTo(written, source.size() - written, target);
                if (count <= 0) {
                    break; // the file became shorter: the hash below differs or fails
                }
                written += count;
            }
            return UploadFile.sha256(target, written);
        }
    }

    private static void delete(Path copy) {
        try {
            Files.deleteIfExists(copy);
            Files.deleteIfExists(copy.getParent());
        } catch (IOException e) {
            LOG.warn("The private upload copy {} could not be deleted ({})", copy,
                e.getClass().getSimpleName());
        }
    }
}
