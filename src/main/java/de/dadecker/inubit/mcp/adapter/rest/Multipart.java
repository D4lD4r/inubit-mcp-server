package de.dadecker.inubit.mcp.adapter.rest;

import de.dadecker.inubit.mcp.infra.Secret;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.net.http.HttpRequest;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * A {@code multipart/form-data} body (feature 022, research D-8): field parts and file parts, the
 * latter streamed from an open channel while the request is sent. A file is sent with exactly its
 * given size, and its last bytes only if the SHA-256 of all of them is the given one; otherwise
 * the request stays incomplete. {@link #toString()} names the parts, never their values.
 */
public final class Multipart implements InubitHttpClient.Body {

    /**
     * A local problem of a file while it is sent: it no longer has the checked bytes, or it
     * cannot be read. The message names the file, never its content.
     */
    static final class UploadFileException extends IOException {
        private static final long serialVersionUID = 1L;

        private final String likelyCause;
        private final String nextStep;

        private UploadFileException(String fileName, String how, String likelyCause,
            String nextStep, Throwable cause) {
            super("The file " + fileName + " " + how + " while it was sent", cause);
            this.likelyCause = likelyCause;
            this.nextStep = nextStep;
        }

        static UploadFileException changed(String fileName, String how) {
            return new UploadFileException(fileName, how,
                "The upload file was changed after it was checked",
                "Leave the file unchanged, then retry", null);
        }

        static UploadFileException unreadable(String fileName, IOException cause) {
            return new UploadFileException(fileName, "could not be read",
                "The disk or share of the upload folder failed, or the file is no longer"
                    + " accessible",
                "Check the file and its folder, then retry", cause);
        }

        String likelyCause() {
            return likelyCause;
        }

        String nextStep() {
            return nextStep;
        }
    }

    private record Segment(long length, Supplier<InputStream> open) {
    }

    private final String boundary = "inubit-" + UUID.randomUUID();
    private final List<String> names = new ArrayList<>();
    private final List<Segment> segments = new ArrayList<>();

    public Multipart field(String name, String value) {
        startPart(name, "");
        add(value);
        add("\r\n");
        return this;
    }

    public Multipart field(String name, Secret value) {
        return field(name, value.reveal());
    }

    /**
     * @param channel open for reading; only its first {@code size} bytes are sent. The caller
     *     closes it after the request.
     * @param sha256 of those bytes, in lower-case hex
     */
    public Multipart file(String name, String fileName, SeekableByteChannel channel, long size,
        String sha256, String contentType) {
        startPart(name, "; filename=\"" + quoted(fileName) + "\"\r\nContent-Type: " + contentType);
        segments.add(new Segment(size,
            () -> new CheckedContent(quoted(fileName), channel, size, sha256)));
        add("\r\n");
        return this;
    }

    @Override
    public String contentType() {
        return "multipart/form-data; boundary=" + boundary;
    }

    @Override
    public HttpRequest.BodyPublisher publisher() {
        List<Segment> parts = new ArrayList<>(segments);
        parts.add(text("--" + boundary + "--\r\n"));
        long length = parts.stream().mapToLong(Segment::length).sum();
        return HttpRequest.BodyPublishers.fromPublisher(
            HttpRequest.BodyPublishers.ofInputStream(() -> new SequenceInputStream(
                Collections.enumeration(parts.stream().map(part -> part.open().get()).toList()))),
            length);
    }

    @Override
    public String toString() {
        return "Multipart" + names;
    }

    private void startPart(String name, String attributes) {
        names.add(name);
        add("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + quoted(name) + "\""
            + attributes + "\r\n\r\n");
    }

    private void add(String text) {
        segments.add(text(text));
    }

    private static Segment text(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return new Segment(bytes.length, () -> new ByteArrayInputStream(bytes));
    }

    /** A quoted header value as browsers send it: no quote or line break ends it early. */
    private static String quoted(String value) {
        return value.replace("\"", "%22").replace("\r", "%0D").replace("\n", "%0A");
    }

    /** The first {@code size} bytes of a channel, checked against their SHA-256. */
    private static final class CheckedContent extends InputStream {

        private final String fileName;
        private final SeekableByteChannel channel;
        private final long size;
        private final String sha256;
        private final MessageDigest digest = newSha256();
        private long position;

        CheckedContent(String fileName, SeekableByteChannel channel, long size, String sha256) {
            this.fileName = fileName;
            this.channel = channel;
            this.size = size;
            this.sha256 = sha256;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] target, int offset, int length) throws IOException {
            if (position == size) {
                return -1;
            }
            int count = readChannel(
                ByteBuffer.wrap(target, offset, (int) Math.min(length, size - position)));
            if (count < 0) {
                throw UploadFileException.changed(fileName, "became shorter");
            }
            digest.update(target, offset, count);
            position += count;
            // checked before the last bytes are handed on, so a changed file is never complete
            if (position == size && !HexFormat.of().formatHex(digest.digest()).equals(sha256)) {
                throw UploadFileException.changed(fileName, "was changed");
            }
            return count;
        }

        private int readChannel(ByteBuffer target) throws UploadFileException {
            try {
                channel.position(position);
                return channel.read(target);
            } catch (IOException e) {
                throw UploadFileException.unreadable(fileName, e);
            }
        }

        private static MessageDigest newSha256() {
            try {
                return MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("every Java platform has SHA-256", e);
            }
        }
    }
}
