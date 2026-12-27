package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.dadecker.inubit.mcp.adapter.os.OsPrivateFileSystem;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Feature 022 (research D-11, FR-021): the checks on a file before it is uploaded to INUBIT. */
class UploadFilesTest {

    private static final String NO_LINKS = "creating a symbolic link needs a privilege on Windows";
    private static final String NO_REPLACE = "Windows does not replace a file that is open";
    /** A different limit per key, so that a type reading another type's key is noticed. */
    private static final Map<String, Long> LIMITS = Map.of("license", 1_001L, "keystore", 1_002L,
        "userImport", 1_003L, "ediRules", 1_004L, "metadataImport", 1_005L,
        "isConnectorInput", 1_006L, "library", 1_007L);
    private static final byte[] CONTENT =
        TestSecrets.FREE_TEXT_SECRETS.getBytes(StandardCharsets.UTF_8);

    private Path root;
    private Path folder;
    private Path copies;
    private UploadFiles uploads;

    @BeforeEach
    void setUp(@TempDir Path temporary) throws IOException {
        root = temporary.toRealPath();
        folder = Files.createDirectory(root.resolve("uploads"));
        copies = root.resolve("copies");
        uploads = uploadsFrom(List.of(folder));
    }

    @Test
    void theEightTypesNameTheirLimitKeys() {
        assertThat(Arrays.stream(UploadType.values())
            .collect(Collectors.toMap(Enum::name, UploadType::limitKey)))
            .containsExactlyInAnyOrderEntriesOf(Map.of("LICENSE", "license", "KEYSTORE",
                "keystore", "USER_IMPORT", "userImport", "LDAP_DETAILS", "userImport",
                "EDI_RULES", "ediRules", "METADATA_IMPORT", "metadataImport",
                "IS_CONNECTOR_INPUT", "isConnectorInput", "LIBRARY", "library"));
    }

    @Test
    void anAcceptedFileCarriesItsSizeHashAndContent() throws IOException {
        Path file = file("license.lic", CONTENT);

        try (UploadFile upload = uploads.open(file, UploadType.LICENSE)) {
            assertThat(upload.path()).isEqualTo(file);
            assertThat(upload.type()).isEqualTo(UploadType.LICENSE);
            assertThat(upload.size()).isEqualTo(CONTENT.length);
            assertThat(upload.sha256()).isEqualTo(sha256(CONTENT));
            assertThat(read(upload)).isEqualTo(CONTENT);
        }
    }

    @Test
    void closingTheUploadClosesItsChannel() throws IOException {
        UploadFile upload = uploads.open(file("license.lic", CONTENT), UploadType.LICENSE);

        upload.close();

        assertThat(upload.channel().isOpen()).isFalse();
    }

    @Test
    void withoutUploadFoldersNothingCanBeUploaded() throws IOException {
        Path file = file("license.lic", CONTENT);

        ToolError error = refusal(() -> uploadsFrom(List.of()).open(file, UploadType.LICENSE));

        assertThat(error.code()).isEqualTo(ErrorCode.NOT_CONFIGURED);
        assertThat(error.nextStep()).contains("uploads.folders");
    }

    @Test
    void aRelativePathIsRefused() {
        assertRefused(Path.of("license.lic"), "absolute");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = NO_LINKS)
    void aLinkIsRefused() throws IOException {
        Path link = Files.createSymbolicLink(folder.resolve("link.lic"),
            file("license.lic", CONTENT));

        assertRefused(link, "symbolic link");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = NO_LINKS)
    void aPathThroughALinkedFolderIsRefused() throws IOException {
        file("license.lic", CONTENT);
        Path linked = Files.createSymbolicLink(root.resolve("linked"), folder);

        assertRefused(linked.resolve("license.lic"), "symbolic link");
    }

    @Test
    void aDirectoryIsRefused() throws IOException {
        assertRefused(Files.createDirectory(folder.resolve("directory")), "regular file");
    }

    @Test
    void aMissingFileIsRefused() {
        assertRefused(folder.resolve("missing.lic"), "regular file");
    }

    @Test
    void aFileOutsideTheFoldersIsRefused() throws IOException {
        Path outside = Files.write(root.resolve("outside.lic"), CONTENT);

        assertRefused(outside, "uploads.folders");
        assertRefused(folder.resolve("..").resolve("outside.lic"), "uploads.folders");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = NO_LINKS)
    void aFolderSwappedForALinkBeforeTheFileIsOpenedIsRefused() throws IOException {
        Path file = fileInSubfolder("license.lic");
        Path outside = Files.createDirectory(root.resolve("outside"));
        Files.write(outside.resolve("license.lic"), CONTENT);

        ToolError error = refusal(() -> openingAfter(() -> {
            Files.move(file.getParent(), root.resolve("moved"));
            Files.createSymbolicLink(file.getParent(), outside);
        }).open(file, UploadType.LICENSE));

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(error.message()).contains("symbolic link");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "no file key on Windows")
    void anotherFilePutAtThePathBeforeItIsOpenedIsRefused() throws IOException {
        Path file = fileInSubfolder("license.lic");
        Path other = Files.createDirectory(root.resolve("other"));
        Files.write(other.resolve("license.lic"), CONTENT);

        ToolError error = refusal(() -> openingAfter(() -> {
            Files.move(file.getParent(), root.resolve("moved"));
            Files.move(other, file.getParent());
        }).open(file, UploadType.LICENSE));

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(error.message()).contains("replaced");
    }

    @Test
    void anInterruptionWhileTheFileIsReadIsATimeout() throws IOException {
        Path file = file("license.lic", CONTENT);

        assertCancelled(() -> uploads.open(file, UploadType.LICENSE));
    }

    @Test
    void anInterruptionWhileTheCopyIsWrittenIsATimeoutAndLeavesNoCopy() throws IOException {
        try (UploadFile upload = uploads.open(file("users.zip", CONTENT), UploadType.USER_IMPORT)) {
            assertCancelled(upload::privateCopy);
        }
        assertThat(filesBelow(copies)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(UploadType.class)
    void theLimitsMustCoverEveryType(UploadType type) {
        Map<String, Long> incomplete = new HashMap<>(LIMITS);
        incomplete.remove(type.limitKey());

        assertThatThrownBy(() -> new UploadFiles(List.of(folder), incomplete,
            OsPrivateFileSystem.forHost(), copies))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(type.limitKey());
    }

    @ParameterizedTest
    @EnumSource(UploadType.class)
    void aFileMayBeAsLargeAsTheLimitOfItsTypeAndNoLarger(UploadType type) throws IOException {
        int limit = Math.toIntExact(LIMITS.get(type.limitKey()));
        Path largest = file("largest", new byte[limit]);
        Path tooLarge = file("too-large", new byte[limit + 1]);

        try (UploadFile upload = uploads.open(largest, type)) {
            assertThat(upload.size()).isEqualTo(limit);
        }
        ToolError error = refusal(() -> uploads.open(tooLarge, type));

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(error.message()).contains("uploads.maxBytes." + type.limitKey(),
            String.valueOf(limit));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = NO_REPLACE)
    void aFileReplacedAfterOpenIsNotWhatIsSent() throws IOException {
        Path file = file("users.zip", CONTENT);
        Path other = file("other.zip", "other content".getBytes(StandardCharsets.UTF_8));

        try (UploadFile upload = uploads.open(file, UploadType.USER_IMPORT)) {
            Files.move(other, file, StandardCopyOption.REPLACE_EXISTING);

            assertThat(read(upload)).isEqualTo(CONTENT);
            try (PrivateUploadCopy copy = upload.privateCopy()) {
                assertThat(copy.path()).hasBinaryContent(CONTENT);
            }
        }
    }

    @Test
    void aFileRewrittenAfterOpenGivesNoPrivateCopy() throws IOException {
        Path file = file("users.zip", CONTENT);
        byte[] rewritten = CONTENT.clone();
        rewritten[0] ^= 1;

        try (UploadFile upload = uploads.open(file, UploadType.USER_IMPORT)) {
            Files.write(file, rewritten);

            assertThat(refusal(upload::privateCopy).message()).contains("changed");
        }
        assertThat(filesBelow(copies)).isEmpty();
    }

    @Test
    void theCopyHoldsTheCheckedBytesUnderTheFileName() throws IOException {
        try (UploadFile upload = uploads.open(file("users.zip", CONTENT), UploadType.USER_IMPORT);
            PrivateUploadCopy copy = upload.privateCopy()) {
            assertThat(copy.path()).startsWith(copies).hasFileName("users.zip")
                .hasBinaryContent(CONTENT);
            assertThat(copy.sha256()).isEqualTo(upload.sha256());
        }
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "POSIX permissions")
    void theCopyAndItsDirectoryAreForTheOwnerOnly() throws IOException {
        try (UploadFile upload = uploads.open(file("users.zip", CONTENT), UploadType.USER_IMPORT);
            PrivateUploadCopy copy = upload.privateCopy()) {
            assertThat(permissions(copy.path())).isEqualTo("rw-------");
            assertThat(permissions(copy.path().getParent())).isEqualTo("rwx------");
        }
    }

    @Test
    void theCopyIsDeletedAfterSuccess() throws IOException {
        Path copied;
        try (UploadFile upload = uploads.open(file("users.zip", CONTENT), UploadType.USER_IMPORT);
            PrivateUploadCopy copy = upload.privateCopy()) {
            copied = copy.path();
        }

        assertThat(copied).doesNotExist();
        assertThat(copied.getParent()).doesNotExist();
    }

    @Test
    void theCopyIsDeletedAfterAFailureAndAnException() throws IOException {
        Path file = file("users.zip", CONTENT);
        for (Throwable thrown : List.of(new IllegalStateException("StartCLI failed"),
            new AssertionError("an error"))) {
            assertThatThrownBy(() -> {
                try (UploadFile upload = uploads.open(file, UploadType.USER_IMPORT);
                    PrivateUploadCopy copy = upload.privateCopy()) {
                    throw thrown;
                }
            }).isSameAs(thrown);
        }

        assertThat(filesBelow(copies)).isEmpty();
    }

    @Test
    void aFileSystemWithoutPrivateFilesGivesNoCopy() throws IOException {
        ToolError error = refusedCopy(failingOn("createDirectories",
            new UnsupportedOperationException("posix:permissions")));

        assertCopyFailure(error, "UnsupportedOperationException");
    }

    @Test
    void aCopyThatCannotBeCreatedLeavesNoDirectory() throws IOException {
        ToolError error = refusedCopy(failingOn("createFile", new IOException("disk full")));

        assertCopyFailure(error, "IOException");
        assertThat(filesBelow(copies)).isEmpty();
    }

    @Test
    void theCopyIsDeletedOnShutdown() throws IOException, InterruptedException {
        Path file = file("users.zip", CONTENT);
        Process process = new ProcessBuilder(
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-cp", System.getProperty("java.class.path"), ExitWithoutClosing.class.getName(),
            folder.toString(), copies.toString(), file.toString())
            .inheritIO().start();

        assertThat(process.waitFor(30, TimeUnit.SECONDS)).isTrue();

        assertThat(process.exitValue()).isZero();
        assertThat(copies).isEmptyDirectory();
    }

    /** A process that ends while a private copy is still open. */
    static final class ExitWithoutClosing {

        public static void main(String[] args) {
            UploadFiles uploads = new UploadFiles(List.of(Path.of(args[0])), LIMITS,
                OsPrivateFileSystem.forHost(), Path.of(args[1]));
            PrivateUploadCopy copy =
                uploads.open(Path.of(args[2]), UploadType.USER_IMPORT).privateCopy();
            System.exit(Files.exists(copy.path()) ? 0 : 1);
        }
    }

    private UploadFiles uploadsFrom(List<Path> folders) {
        return new UploadFiles(folders, LIMITS, OsPrivateFileSystem.forHost(), copies);
    }

    /** A change of the file system, made between the checks and the open. */
    private interface Change {
        void run() throws IOException;
    }

    private UploadFiles openingAfter(Change change) {
        return new UploadFiles(List.of(folder), LIMITS, OsPrivateFileSystem.forHost(), copies,
            realPath -> {
                change.run();
                return FileChannel.open(realPath, StandardOpenOption.READ,
                    LinkOption.NOFOLLOW_LINKS);
            });
    }

    private Path fileInSubfolder(String name) throws IOException {
        return Files.write(Files.createDirectory(folder.resolve("sub")).resolve(name), CONTENT);
    }

    /** Runs {@code call} on an interrupted thread, as after the deadline of a request. */
    private static void assertCancelled(ThrowingCallable call) {
        ToolError error;
        boolean stillInterrupted;
        Thread.currentThread().interrupt();
        try {
            error = refusal(call);
        } finally {
            stillInterrupted = Thread.interrupted(); // cleared for the clean-up of the test
        }

        assertThat(error.code()).isEqualTo(ErrorCode.TIMEOUT);
        assertThat(error.message()).contains("cancelled");
        assertThat(stillInterrupted).isTrue();
    }

    private ToolError refusedCopy(PrivateFileSystem privateFiles) throws IOException {
        Path file = file("users.zip", CONTENT);
        try (UploadFile upload = new UploadFiles(List.of(folder), LIMITS, privateFiles, copies)
            .open(file, UploadType.USER_IMPORT)) {
            return refusal(upload::privateCopy);
        }
    }

    private void assertCopyFailure(ToolError error, String failure) {
        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(error.message()).contains("private file", failure);
        assertThat(error.likelyCause()).contains("private copy");
        assertThat(error.nextStep()).contains(copies.toString());
    }

    /** The host's private file system, except that {@code method} throws {@code failure}. */
    private static PrivateFileSystem failingOn(String method, Exception failure) {
        PrivateFileSystem host = OsPrivateFileSystem.forHost();
        return (PrivateFileSystem) Proxy.newProxyInstance(PrivateFileSystem.class.getClassLoader(),
            new Class<?>[] {PrivateFileSystem.class}, (proxy, called, arguments) -> {
                if (called.getName().equals(method)) {
                    throw failure;
                }
                return called.invoke(host, arguments);
            });
    }

    private Path file(String name, byte[] content) throws IOException {
        return Files.write(folder.resolve(name), content);
    }

    private void assertRefused(Path file, String rule) {
        ToolError error = refusal(() -> uploads.open(file, UploadType.LICENSE));

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(error.message()).contains(rule);
    }

    /** The error of a call that is refused; none of it shows the content of a file. */
    private static ToolError refusal(ThrowingCallable call) {
        try {
            call.call();
        } catch (ToolErrorException e) {
            ToolError error = e.error();
            TestSecrets.assertNoLeak(error.toString());
            return error;
        } catch (Throwable e) {
            throw new AssertionError("not a ToolErrorException", e);
        }
        throw new AssertionError("not refused");
    }

    private static byte[] read(UploadFile upload) throws IOException {
        ByteBuffer bytes = ByteBuffer.allocate(Math.toIntExact(upload.size()));
        upload.channel().position(0);
        while (bytes.hasRemaining() && upload.channel().read(bytes) >= 0) {
            // until the buffer holds the checked size
        }
        return bytes.array();
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of()
                .formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static List<Path> filesBelow(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return List.of();
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            return paths.filter(path -> !path.equals(directory)).toList();
        }
    }

    private static String permissions(Path path) throws IOException {
        return PosixFilePermissions.toString(Files.getPosixFilePermissions(path));
    }
}
