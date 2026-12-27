package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * A file that passed the upload checks, held open until the call ends (feature 022, research
 * D-11). Created by {@link UploadFiles#open} only. A REST upload is sent from {@link #channel()},
 * a StartCLI upload, which needs a path, from {@link #privateCopy()}.
 */
public final class UploadFile implements AutoCloseable {

    private final Path path;
    private final UploadType type;
    private final long size;
    private final String sha256;
    private final FileChannel channel;
    private final PrivateFileSystem privateFiles;
    private final Path copyDirectory;

    UploadFile(Path path, UploadType type, long size, String sha256, FileChannel channel,
        PrivateFileSystem privateFiles, Path copyDirectory) {
        this.path = path;
        this.type = type;
        this.size = size;
        this.sha256 = sha256;
        this.channel = channel;
        this.privateFiles = privateFiles;
        this.copyDirectory = copyDirectory;
    }

    /** The real path of the file. */
    public Path path() {
        return path;
    }

    public UploadType type() {
        return type;
    }

    public long size() {
        return size;
    }

    /** The SHA-256 of the {@link #size()} checked bytes, in lower-case hex. */
    public String sha256() {
        return sha256;
    }

    /** The open file that was checked; only its first {@link #size()} bytes belong to it. */
    public SeekableByteChannel channel() {
        return channel;
    }

    /** {@link #channel()} with the file operations the private copy needs. */
    FileChannel fileChannel() {
        return channel;
    }

    /**
     * Copies the checked bytes into a private file for a program that opens a path itself.
     * The caller closes the copy, which deletes it.
     *
     * @throws de.dadecker.inubit.mcp.domain.model.ToolErrorException {@code INVALID_INPUT} if the
     *     file was changed since the check or the copy cannot be written, {@code TIMEOUT} if
     *     interrupted (the call's deadline)
     */
    public PrivateUploadCopy privateCopy() {
        return PrivateUploadCopy.of(this, privateFiles, copyDirectory);
    }

    @Override
    public void close() {
        try {
            channel.close();
        } catch (IOException e) {
            // opened for reading only: nothing is lost
        }
    }

    /** The SHA-256 of the first {@code size} bytes of {@code file}; its position stays. */
    static String sha256(FileChannel file, long size) throws IOException {
        MessageDigest digest = newSha256();
        ByteBuffer buffer = ByteBuffer.allocate(64 * 1024);
        for (long read = 0; read < size; read += buffer.position()) {
            buffer.clear().limit((int) Math.min(buffer.capacity(), size - read));
            if (file.read(buffer, read) < 0) {
                throw new EOFException("the file became shorter");
            }
            digest.update(buffer.array(), 0, buffer.position());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java platform has SHA-256", e);
        }
    }
}
