package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.domain.port.ReportMask;
import de.dadecker.inubit.mcp.domain.port.ReportMask.Shown;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/** Feature 029 (research D-6, contracts/verify-report.md §2, §3): the blocks of a verify report. */
class VerifyReportTest {

    private static final String PATH = "dev/o/modules/T/M/module.xml";
    private static final String DOCUMENT = "dev/o/modules/T/M/key.pem";
    private static final String NOT_SUPPORTED =
        "\\ content left out: masking is not supported for this file";

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(VerifyReport.class);

    @BeforeEach
    void captureLog() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void releaseLog() {
        logger.detachAppender(logs);
    }

    private static Optional<byte[]> bytes(String text) {
        return Optional.ofNullable(text).map(t -> t.getBytes(StandardCharsets.UTF_8));
    }

    private static Shown content(String sent, String server, String... notes) {
        return new Shown(bytes(sent), bytes(server), List.of(notes), Optional.empty());
    }

    private static ReportMask mask(Map<String, Shown> files) {
        return new ReportMask() {
            @Override
            public Shown file(String path) {
                return Optional.ofNullable(files.get(path))
                    .orElseThrow(() -> new IllegalStateException("quoted content"));
            }

            @Override
            public Shown other(byte[] sent, byte[] server) {
                throw new AssertionError("not used");
            }
        };
    }

    /** A mask of {@link #PATH} that also names documents as behind a secret position. */
    private static ReportMask withSecretDocuments(SortedMap<String, String> documents) {
        ReportMask files = mask(Map.of(PATH, content("a", "b")));
        return new ReportMask() {
            @Override
            public Shown file(String path) {
                return files.file(path.equals(DOCUMENT) ? PATH : path);
            }

            @Override
            public SortedMap<String, String> secretDocuments() {
                return documents;
            }

            @Override
            public Shown other(byte[] sent, byte[] server) {
                return files.other(sent, server);
            }
        };
    }

    private static List<String> block(Shown shown) {
        return new VerifyReport(() -> mask(Map.of(PATH, shown))).block(PATH, "group G");
    }

    @Test
    void aBlockHasTheShownSizesTheLineDiffAndTheNotes() {
        assertThat(block(content("a\nb\n", "a\ncc\n", "one", "two"))).containsExactly(
            "=== " + PATH,
            "--- intended: 4 bytes",
            "+++ group G on the server: 5 bytes",
            "--- " + PATH + " (intended)",
            "+++ " + PATH + " (server now)",
            "@@ line 2 @@",
            "-b",
            "+cc",
            "\\ one",
            "\\ two");
    }

    @Test
    void aMissingSideIsSaidToBeMissing() {
        assertThat(block(content("a\n", null))).contains("+++ group G on the server: (missing)",
            "-a", "\\ the file is missing (server now)");
        assertThat(block(content(null, "a\n"))).contains("--- intended: (missing)", "+a");
    }

    @Test
    void aRepositoryFileMissingOnTheNodeIsSaidToBeMissing() {
        VerifyReport report = new VerifyReport(() -> new ReportMask() {
            @Override
            public Shown file(String path) {
                throw new AssertionError("not used");
            }

            @Override
            public Shown other(byte[] sent, byte[] server) {
                assertThat(server).isNull();
                return content("a\n", null);
            }
        });

        assertThat(report.repositoryBlock("/r/a.xsd", ImportHarness.DEV,
            bytes("a\n").orElseThrow(), null))
            .contains("+++ on dev/node1: (missing)", "-a", "\\ the file is missing (on dev/node1)");
    }

    @Test
    void equalShownContentHasNoLineDiffAndSaysSoAfterAllNotes() {
        assertThat(block(content("a\n", "a\n", "one", "two"))).containsExactly(
            "=== " + PATH,
            "--- intended: 2 bytes",
            "+++ group G on the server: 2 bytes",
            "\\ one",
            "\\ two",
            "\\ the shown content is equal; the difference is in a masked place");
    }

    @Test
    void contentLeftOutIsOnlyTheHeadingAndTheReason() {
        assertThat(block(Shown.withheld("because"))).containsExactly("=== " + PATH,
            "\\ content left out: because");
    }

    @Test
    void theMaskIsBuiltOnceAndOnlyForABlock() {
        AtomicInteger built = new AtomicInteger();
        VerifyReport report = new VerifyReport(() -> {
            built.incrementAndGet();
            return ReportMask.leavingEverythingOut();
        });
        assertThat(built).hasValue(0);

        report.block(PATH, "group G");
        report.block(PATH, "group G");

        assertThat(built).hasValue(1);
    }

    @Test
    void aMaskThatCannotBeBuiltLeavesAllContentOutAndLogsTheClassOnly() {
        AtomicInteger built = new AtomicInteger();
        VerifyReport report = new VerifyReport(() -> {
            built.incrementAndGet();
            throw new IllegalStateException("quoted content");
        });

        assertThat(report.block(PATH, "group G")).containsExactly("=== " + PATH, NOT_SUPPORTED);
        assertThat(report.block(PATH, "group G")).containsExactly("=== " + PATH, NOT_SUPPORTED);
        assertThat(built).hasValue(1);
        assertLoggedByClassOnly();
    }

    @Test
    void aFileTheMaskCannotShowIsLeftOutAndTheOthersAreShown() {
        VerifyReport report = new VerifyReport(() -> mask(Map.of(PATH, content("a", "b"))));

        assertThat(report.block("broken", "group G")).containsExactly("=== broken",
            NOT_SUPPORTED);
        assertThat(report.block(PATH, "group G")).contains("-a", "+b");
        assertLoggedByClassOnly();
    }

    @Test
    void aSecretDocumentWithoutABlockIsNamedByALine() {
        VerifyReport report = new VerifyReport(() -> withSecretDocuments(new TreeMap<>(Map.of(
            "b.pem", "second", "a.pem", "first"))));
        report.block(PATH, "group G");

        assertThat(report.documentLines()).containsExactly(
            "\\ a.pem: content left out: first",
            "\\ b.pem: content left out: second");
    }

    @Test
    void aSecretDocumentWithABlockGetsNoSecondLine() {
        VerifyReport report = new VerifyReport(() -> withSecretDocuments(new TreeMap<>(Map.of(
            DOCUMENT, "secret"))));
        report.block(DOCUMENT, "group G");

        assertThat(report.documentLines()).isEmpty();
    }

    @Test
    void theDocumentLinesBuildTheMaskOfAReportWithoutABlock() {
        VerifyReport report = new VerifyReport(() -> withSecretDocuments(new TreeMap<>(Map.of(
            DOCUMENT, "secret"))));

        assertThat(report.documentLines())
            .containsExactly("\\ " + DOCUMENT + ": content left out: secret");
    }

    @Test
    void documentsThatCannotBeNamedAddNoLineAndAreLoggedByClassOnly() {
        VerifyReport report = new VerifyReport(() -> new ReportMask() {
            @Override
            public Shown file(String path) {
                throw new AssertionError("not used");
            }

            @Override
            public SortedMap<String, String> secretDocuments() {
                throw new IllegalStateException("quoted content");
            }

            @Override
            public Shown other(byte[] sent, byte[] server) {
                throw new AssertionError("not used");
            }
        });

        assertThat(report.documentLines()).isEmpty();
        assertLoggedByClassOnly();
    }

    private void assertLoggedByClassOnly() {
        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getFormattedMessage())
                .contains(IllegalStateException.class.getName())
                .doesNotContain("quoted content");
            assertThat(event.getThrowableProxy()).isNull();
        });
    }
}
