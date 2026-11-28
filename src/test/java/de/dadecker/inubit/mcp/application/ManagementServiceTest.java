package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import de.dadecker.inubit.mcp.application.InventoryCache.Key;
import de.dadecker.inubit.mcp.application.ManagementService.IndexRead;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.InventoryItem;
import de.dadecker.inubit.mcp.domain.model.InventoryKind;
import de.dadecker.inubit.mcp.domain.model.ItemBounds;
import de.dadecker.inubit.mcp.domain.model.LibraryEntry;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail.Property;
import de.dadecker.inubit.mcp.domain.model.ModuleRef;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionRange;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.management.Difference;
import de.dadecker.inubit.mcp.domain.model.management.ElementEntry;
import de.dadecker.inubit.mcp.domain.model.management.ExternalSystem;
import de.dadecker.inubit.mcp.domain.model.management.ManagementIndex;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection.Status;
import de.dadecker.inubit.mcp.domain.model.management.SystemDiagramManagement;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable;
import de.dadecker.inubit.mcp.domain.model.partner.DiagramRef;
import de.dadecker.inubit.mcp.domain.port.Gateway;
import de.dadecker.inubit.mcp.domain.port.GatewayFactory;
import de.dadecker.inubit.mcp.domain.port.InventoryPort;
import de.dadecker.inubit.mcp.domain.port.LogPort;
import de.dadecker.inubit.mcp.domain.port.ModelDetailPort;
import de.dadecker.inubit.mcp.domain.port.MonitoringPort;
import de.dadecker.inubit.mcp.domain.port.ProcessControlPort;
import de.dadecker.inubit.mcp.domain.port.ProcessQueryPort;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.slf4j.LoggerFactory;

/**
 * T008 (feature 026, research D-1, D-4, D-5, D-13): the index load of {@link ManagementService}
 * with fake ports and a {@link MutableClock} — quickstart V-5, V-15, V-16, V-17, V-19, V-21.
 * T009 (research D-6): {@code forModule}, the own properties only for a managed module and within
 * the remaining budget. T018 (research D-8): {@code forSystemDiagram} without an index, and the
 * counts of its elements and linked names.
 */
@Timeout(30)
class ManagementServiceTest {

    /** INUBIT 8.1. */
    private static final NodeId NODE = NodeId.parse("dev/node1");
    /** INUBIT 9.0. */
    private static final NodeId NODE_90 = NodeId.parse("test/node1");
    static final String OWNER = "integration";
    private static final Instant T0 = Instant.parse("2026-11-28T08:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(10);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final Duration BUDGET = TIMEOUT.multipliedBy(4);

    private static final DiagramRef SD_HTTP = new DiagramRef("SD-HTTP", "GRP-CONNECT");
    private static final DiagramRef SD_FTP = new DiagramRef("SD-FTP", "GRP-CONNECT");
    private static final ModuleRef BACKEND = new ModuleRef("Central-Backend", "sdExtSystem", "201");
    private static final ModuleRef IS = new ModuleRef("INUBIT", "sdInubitIS", "205");
    private static final ModuleRef ARCHIVE = new ModuleRef("Central-Archive", "sdExtSystem", "202");
    private static final ModuleRef PARTNER = new ModuleRef("Partner-FTP", "sdExtSystem", "301");
    private static final String SERVER_NAME = "https://central.example.test";
    private static final String EXCERPT_SECRET = "TopSecret-4711";

    private final MutableClock clock = new MutableClock(T0);
    private final InventoryCache cache = new InventoryCache(clock, node -> TTL);
    private final FakeServer server = new FakeServer();
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger serviceLog = (Logger) LoggerFactory.getLogger(ManagementService.class);
    private Level previousLevel;

    @BeforeEach
    void setUp() {
        logs.start();
        serviceLog.addAppender(logs);
        previousLevel = serviceLog.getLevel();
        serviceLog.setLevel(Level.DEBUG);
        server.diagrams.addAll(List.of(
            InventoryItem.diagram(NODE, SD_HTTP.name(), "systemdiagram", SD_HTTP.diagramGroup(),
                OWNER),
            InventoryItem.diagram(NODE, "TW-Out", "technicalworkflow", "GRP-FLOWS", OWNER),
            InventoryItem.diagram(NODE, SD_FTP.name(), "SystemDiagram", SD_FTP.diagramGroup(),
                OWNER)));
        server.elements.put(SD_HTTP.name(), List.of(BACKEND, IS, ARCHIVE));
        server.elements.put(SD_FTP.name(), List.of(PARTNER));
        server.details.put(BACKEND.nodeId(), detail(SD_HTTP, BACKEND, "TW-Backend"));
        server.details.put(ARCHIVE.nodeId(), detail(SD_HTTP, ARCHIVE, "TW-Archive"));
        server.details.put(PARTNER.nodeId(), detail(SD_FTP, PARTNER));
    }

    @AfterEach
    void tearDown() {
        serviceLog.detachAppender(logs);
        serviceLog.setLevel(previousLevel);
    }

    // --- the load ------------------------------------------------------------------------------

    @Test
    void everySystemDiagramAndItsExternalSystemsAreReadWithoutAVersionWarningOn81() {
        IndexRead read = service(FakeVersionDetection.pinned81()).index(NODE, OWNER, false,
            BUDGET);

        assertThat(read.unavailable()).isEmpty();
        assertThat(read.gateWarnings()).as("V-19: no version warning on 8.1").isEmpty();
        ManagementIndex index = read.index().orElseThrow();
        assertThat(index.owner()).isEqualTo(OWNER);
        assertThat(index.systemDiagrams()).containsExactly(SD_HTTP, SD_FTP);
        assertThat(index.externalSystems()).extracting(ExternalSystem::element)
            .containsExactly(BACKEND.name(), ARCHIVE.name(), PARTNER.name());
        assertThat(index.externalSystems().get(0).linkedNames()).containsExactly("TW-Backend");
        assertThat(index.externalSystems().get(0).settings()).extracting(Property::name)
            .containsExactly("ServerName", "Password");
        assertThat(index.elementNodeIds()).containsOnly(
            Map.entry(SD_HTTP, List.of(BACKEND.nodeId(), ARCHIVE.nodeId())),
            Map.entry(SD_FTP, List.of(PARTNER.nodeId())));
        assertThat(index.complete()).isTrue();
        assertThat(index.collectedAt()).isEqualTo(T0);
        assertThat(server.diagramReads).as("only the system diagrams")
            .containsExactlyInAnyOrder(SD_HTTP.name(), SD_FTP.name());
        assertThat(server.moduleReads).as("only the sdExtSystem nodes")
            .containsExactlyInAnyOrder("SD-HTTP/201", "SD-HTTP/202", "SD-FTP/301");
        assertThat(server.listModules).as("never the StartCLI module export").hasValue(0);
    }

    @Test
    void aFailingElementBecomesAnUnreadableWithItsNodeIdAndTheRestIsRead() {
        // V-5: node 202 answers 500
        server.detailFailures.put(ARCHIVE.nodeId(), failure(ErrorCode.UNEXPECTED_RESPONSE,
            "INUBIT answered HTTP 500 for module 202 of diagram 'SD-HTTP'"));

        ManagementIndex index = service(FakeVersionDetection.pinned81())
            .index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(index.externalSystems()).extracting(ExternalSystem::nodeId)
            .containsExactly(BACKEND.nodeId(), PARTNER.nodeId());
        assertThat(index.unreadable()).containsExactly(new Unreadable(Unreadable.Kind.ELEMENT,
            Optional.of(ARCHIVE.name()), Optional.of(SD_HTTP), Optional.of(ARCHIVE.nodeId()),
            ErrorCode.UNEXPECTED_RESPONSE,
            "INUBIT answered HTTP 500 for module 202 of diagram 'SD-HTTP'"));
        assertThat(index.elementNodeIds().get(SD_HTTP))
            .containsExactly(BACKEND.nodeId(), ARCHIVE.nodeId());
        assertThat(index.complete()).isFalse();
        assertThat(index.systemDiagramsNotRead()).isEqualTo(1);
    }

    @Test
    void aFailingSystemDiagramBecomesAnUnreadableAndTheOthersAreRead() {
        server.diagramFailures.put(SD_HTTP.name(), failure(ErrorCode.NOT_FOUND,
            "Diagram 'SD-HTTP' was not found"));

        ManagementIndex index = service(FakeVersionDetection.pinned81())
            .index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(index.systemDiagrams()).containsExactly(SD_HTTP, SD_FTP);
        assertThat(index.externalSystems()).extracting(ExternalSystem::element)
            .containsExactly(PARTNER.name());
        assertThat(index.unreadable()).containsExactly(new Unreadable(
            Unreadable.Kind.SYSTEM_DIAGRAM, Optional.of(SD_HTTP.name()), Optional.empty(),
            Optional.empty(), ErrorCode.NOT_FOUND, "Diagram 'SD-HTTP' was not found"));
        assertThat(index.elementNodeIds()).containsOnlyKeys(SD_FTP);
        assertThat(server.moduleReads).containsExactly("SD-FTP/301");
    }

    @Test
    void aFailedDiagramListGivesAnIndexWithTheSingleDiagramListItem() {
        // V-21
        server.listFailure = failure(ErrorCode.UNREACHABLE, "dev/node1 is not reachable");

        IndexRead read = service(FakeVersionDetection.pinned81()).index(NODE, OWNER, false,
            BUDGET);

        ManagementIndex index = read.index().orElseThrow();
        assertThat(index.systemDiagrams()).isEmpty();
        assertThat(index.externalSystems()).isEmpty();
        assertThat(index.unreadable()).containsExactly(new Unreadable(
            Unreadable.Kind.DIAGRAM_LIST, Optional.empty(), Optional.empty(), Optional.empty(),
            ErrorCode.UNREACHABLE, "dev/node1 is not reachable"));
        assertThat(server.diagramReads).isEmpty();
        assertThat(server.moduleReads).isEmpty();
    }

    @Test
    void anUnexpectedFailureOfAReadBecomesAnInternalUnreadable() {
        server.detailCrashes.put(PARTNER.nodeId(), new IllegalStateException("parser bug"));

        ManagementIndex index = service(FakeVersionDetection.pinned81())
            .index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(index.unreadable()).singleElement().satisfies(item -> {
            assertThat(item.kind()).isEqualTo(Unreadable.Kind.ELEMENT);
            assertThat(item.code()).isEqualTo(ErrorCode.INTERNAL);
            assertThat(item.message()).doesNotContain("parser bug");
        });
        assertThat(index.externalSystems()).hasSize(2);
    }

    @Test
    void anElementWithoutAValidNodeIdIsSkippedWithAWarningAndTheRestIsRead() {
        ModuleRef noId = new ModuleRef("Broken\nBackend", "sdExtSystem", "");
        ModuleRef longId = new ModuleRef("Odd-Backend", "sdExtSystem", "12345678901");
        server.elements.put(SD_HTTP.name(), List.of(BACKEND, noId, IS, longId, ARCHIVE));

        ManagementIndex index = service(FakeVersionDetection.pinned81())
            .index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(index.externalSystems()).extracting(ExternalSystem::nodeId)
            .containsExactly(BACKEND.nodeId(), ARCHIVE.nodeId(), PARTNER.nodeId());
        assertThat(index.unreadable()).isEmpty();
        assertThat(index.elementNodeIds().get(SD_HTTP))
            .containsExactly(BACKEND.nodeId(), ARCHIVE.nodeId());
        assertThat(server.moduleReads)
            .containsExactlyInAnyOrder("SD-HTTP/201", "SD-HTTP/202", "SD-FTP/301");
        assertThat(logs.list).filteredOn(event -> event.getLevel() == Level.WARN)
            .extracting(ILoggingEvent::getFormattedMessage)
            .satisfiesExactly(
                line -> assertThat(line).contains("dev/node1", "SD-HTTP", "Broken?Backend"),
                line -> assertThat(line).contains("dev/node1", "SD-HTTP", "Odd-Backend")
                    .doesNotContain("12345678901"));
    }

    @Test
    void aLongErrorMessageIsCutAndNoExcerptIsTaken() {
        server.detailFailures.put(ARCHIVE.nodeId(), new ToolErrorException(ToolError.of(
                ErrorCode.UNEXPECTED_RESPONSE, "x".repeat(ItemBounds.MAX_MESSAGE_CHARS + 100),
                "cause", "step").withExcerpt("password=" + EXCERPT_SECRET)));

        Unreadable item = service(FakeVersionDetection.pinned81())
            .index(NODE, OWNER, false, BUDGET).index().orElseThrow().unreadable().get(0);

        assertThat(item.message()).hasSize(ItemBounds.MAX_MESSAGE_CHARS)
            .endsWith(ItemBounds.TRUNCATION_MARKER).doesNotContain(EXCERPT_SECRET);
    }

    @Test
    void elementNodeIdsFollowTheElementListNotTheOrderTheReadsFinish() {
        ModuleRef third = new ModuleRef("Central-Mail", "sdExtSystem", "203");
        server.elements.put(SD_HTTP.name(), List.of(BACKEND, ARCHIVE, third));
        server.details.put(third.nodeId(), detail(SD_HTTP, third));
        server.detailFailures.put(ARCHIVE.nodeId(), failure(ErrorCode.UNEXPECTED_RESPONSE,
            "HTTP 500"));
        // the first element finishes only after the last one has finished
        CountDownLatch lastDone = new CountDownLatch(1);
        server.detailWaits.put(BACKEND.nodeId(), lastDone);
        server.afterDetail.put(third.nodeId(), lastDone::countDown);

        ManagementIndex index = service(FakeVersionDetection.pinned81())
            .index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(server.finished).as("the reads finished out of order")
            .containsSubsequence("203", "201");
        assertThat(index.elementNodeIds().get(SD_HTTP)).containsExactly("201", "202", "203");
        assertThat(index.externalSystems()).extracting(ExternalSystem::nodeId)
            .containsExactly("201", "203", "301");
    }

    @Test
    void atMostFourReadsRunAtOnce() {
        server.diagrams.clear();
        server.elements.clear();
        for (int i = 1; i <= 10; i++) {
            DiagramRef sd = new DiagramRef("SD-" + i, "GRP-CONNECT");
            server.diagrams.add(InventoryItem.diagram(NODE, sd.name(), "systemdiagram",
                sd.diagramGroup(), OWNER));
            List<ModuleRef> refs = new ArrayList<>();
            for (int j = 1; j <= 2; j++) {
                ModuleRef ref = new ModuleRef("System-" + i + "-" + j, "sdExtSystem",
                    String.valueOf(i * 10 + j));
                refs.add(ref);
                server.details.put(ref.nodeId(), detail(sd, ref));
            }
            server.elements.put(sd.name(), refs);
        }
        server.latency = Duration.ofMillis(30);

        ManagementIndex index = service(FakeVersionDetection.pinned81())
            .index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(index.externalSystems()).hasSize(20);
        assertThat(server.maxDiagramsInFlight.get()).isBetween(2, ManagementService.CONCURRENCY);
        assertThat(server.maxModulesInFlight.get()).isBetween(2, ManagementService.CONCURRENCY);
    }

    // --- the cache -----------------------------------------------------------------------------

    @Test
    void aSecondLoadWithinTheTtlMakesNoRequest() {
        // V-17
        ManagementService service = service(FakeVersionDetection.pinned81());
        ManagementIndex first = service.index(NODE, OWNER, false, BUDGET).index().orElseThrow();
        clock.advance(TTL.minusSeconds(1));

        ManagementIndex again = service.index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(again).isSameAs(first);
        assertThat(server.listDiagrams).hasValue(1);
        assertThat(server.diagramReads).hasSize(2);
        assertThat(server.moduleReads).hasSize(3);
        assertThat(cache.<ManagementIndex>peek(
            new Key(NODE, InventoryKind.DIAGRAM, "management:" + OWNER)))
            .hasValueSatisfying(snapshot -> assertThat(snapshot.value()).isSameAs(first));

        clock.advance(Duration.ofSeconds(2));
        service.index(NODE, OWNER, false, BUDGET);

        assertThat(server.diagramReads).as("read again after the TTL").hasSize(4);
        assertThat(server.moduleReads).hasSize(6);
    }

    @Test
    void refreshReadsTheDiagramListAndTheIndexAgain() {
        ManagementService service = service(FakeVersionDetection.pinned81());
        service.index(NODE, OWNER, false, BUDGET);

        service.index(NODE, OWNER, true, BUDGET);

        assertThat(server.listDiagrams).hasValue(2);
        assertThat(server.diagramReads).hasSize(4);
        assertThat(server.moduleReads).hasSize(6);
    }

    @Test
    void theDiagramListOfTheInventoryIsShared() {
        cache.get(new Key(NODE, InventoryKind.DIAGRAM, InventoryCache.ALL), false,
            () -> List.copyOf(server.diagrams));

        service(FakeVersionDetection.pinned81()).index(NODE, OWNER, false, BUDGET);

        assertThat(server.listDiagrams).as("the cached inventory diagram list").hasValue(0);
    }

    @Test
    void anIncompleteIndexIsServedOnceAndNotCached() {
        server.detailFailures.put(ARCHIVE.nodeId(), failure(ErrorCode.UNEXPECTED_RESPONSE,
            "HTTP 500"));
        ManagementService service = service(FakeVersionDetection.pinned81());

        ManagementIndex first = service.index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(first.complete()).isFalse();
        assertThat(cache.peek(new Key(NODE, InventoryKind.DIAGRAM, "management:" + OWNER)))
            .isEmpty();

        server.detailFailures.clear();
        ManagementIndex second = service.index(NODE, OWNER, false, BUDGET).index().orElseThrow();

        assertThat(second.complete()).isTrue();
        assertThat(server.diagramReads).hasSize(4);
    }

    // --- gate and budget -----------------------------------------------------------------------

    @Test
    void aNodeOn90IsUnknownWithTheGatesReasonAndNothingIsRead() {
        // V-15
        NodeVersions versions = new NodeVersions(clock,
            Map.of(NODE, VersionSetting.V8_1, NODE_90, VersionSetting.V9_0)::get,
            node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), CapabilityMatrix.production());

        IndexRead read = service(gate).index(NODE_90, OWNER, false, BUDGET);

        assertThat(read.index()).isEmpty();
        assertThat(read.unavailable()).hasValueSatisfying(reason -> {
            assertThat(reason.code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION);
            assertThat(reason.message()).contains("not yet verified");
        });
        ManagementSection section = read.unknown(OWNER);
        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.reason()).isEqualTo(read.unavailable());
        assertThat(section.owner()).contains(OWNER);
        assertThat(section.collectedAt()).isEmpty();
        assertThat(section.firstNotRead()).isEmpty();
        assertThat(section.complete()).isFalse();
        assertThat(server.listDiagrams).hasValue(0);
        assertThat(server.diagramReads).isEmpty();
        assertThat(server.moduleReads).isEmpty();
    }

    @Test
    void theGatesWarningsAreCarriedOn() {
        NodeVersions versions = new NodeVersions(clock, node -> VersionSetting.V9_0,
            node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), unverifiedOn90());

        IndexRead read = service(gate).index(NODE_90, OWNER, false, BUDGET);

        assertThat(read.index()).isPresent();
        assertThat(read.gateWarnings()).isNotEmpty();
    }

    @Test
    void theBudgetIsFourTimesTheTimeout() {
        assertThat(service(FakeVersionDetection.pinned81()).managementBudget(NODE))
            .isEqualTo(Duration.ofSeconds(20));
    }

    @Test
    void aReadBeyondTheBudgetIsUnknownAndGoesOnToFillTheCache() throws Exception {
        // V-16
        CountDownLatch release = new CountDownLatch(1);
        server.detailWaits.put(ARCHIVE.nodeId(), release);
        ManagementService service = service(FakeVersionDetection.pinned81());
        try {
            IndexRead first = service.index(NODE, OWNER, false, Duration.ofMillis(200));

            assertThat(first.index()).isEmpty();
            assertThat(first.unavailable()).hasValueSatisfying(reason -> {
                assertThat(reason.code()).isEqualTo(ErrorCode.TIMEOUT);
                assertThat(reason.message()).contains("dev/node1", "200 ms",
                    "the read goes on and fills the cache");
            });
            ManagementSection section = first.unknown(OWNER);
            assertThat(section.status()).isEqualTo(Status.UNKNOWN);
            assertThat(section.firstNotRead()).isEmpty();
            assertThat(section.collectedAt()).isEmpty();
        } finally {
            release.countDown();
        }

        IndexRead second = service.index(NODE, OWNER, false, BUDGET);

        assertThat(second.index()).hasValueSatisfying(index ->
            assertThat(index.complete()).isTrue());
        assertThat(server.moduleReads).as("served by the read that went on").hasSize(3);
        assertThat(server.diagramReads).hasSize(2);
    }

    @Test
    void anInterruptedCallerIsATimeoutThatNamesTheDeadlineNotTheBudget() {
        CountDownLatch release = new CountDownLatch(1);
        server.detailWaits.put(ARCHIVE.nodeId(), release);
        ManagementService service = service(FakeVersionDetection.pinned81());
        try {
            Thread.currentThread().interrupt();
            IndexRead read = service.index(NODE, OWNER, false, BUDGET);

            assertThat(Thread.interrupted()).as("the interrupt is kept").isTrue();
            assertThat(read.index()).isEmpty();
            assertThat(read.unavailable()).hasValueSatisfying(reason -> {
                assertThat(reason.code()).isEqualTo(ErrorCode.TIMEOUT);
                assertThat(reason.message()).contains("dev/node1", "deadline")
                    .doesNotContain("within");
                assertThat(reason.nextStep()).isEqualTo("Retry in a moment");
            });
        } finally {
            release.countDown();
        }
    }

    // --- log -----------------------------------------------------------------------------------

    @Test
    void oneDebugLinePerLoadAndNoSecretInTheLog() {
        server.detailFailures.put(ARCHIVE.nodeId(), new ToolErrorException(ToolError.of(
            ErrorCode.UNEXPECTED_RESPONSE, "HTTP 500", "cause", "step")
            .withExcerpt("password=" + EXCERPT_SECRET)));
        server.details.put(PARTNER.nodeId(), new ModuleDetail(SD_FTP.name(), PARTNER.nodeId(),
            PARTNER.name(), "sdExtSystem", Optional.empty(), List.of(), List.of(
                Property.entries("ResourcesLinked", "List",
                    List.of(Property.masked("Module", "Password")))), 1));
        ManagementService service = service(FakeVersionDetection.pinned81());

        service.index(NODE, OWNER, false, BUDGET);

        List<ILoggingEvent> debug = logs.list.stream()
            .filter(event -> event.getLevel() == Level.DEBUG).toList();
        assertThat(debug).singleElement().satisfies(event -> assertThat(
            event.getFormattedMessage()).contains("dev/node1", "owner " + OWNER,
                "2 system diagrams", "2 external systems", "1 unreadable"));
        assertThat(logs.list).filteredOn(event -> event.getLevel() == Level.WARN)
            .singleElement().satisfies(event -> assertThat(event.getFormattedMessage())
                .contains("SD-FTP", "Partner-FTP", "ResourcesLinked"));
        assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage)
            .noneMatch(line -> line.contains(EXCERPT_SECRET) || line.contains(SERVER_NAME));
    }

    @Test
    void aCacheHitWritesNoDebugLine() {
        ManagementService service = service(FakeVersionDetection.pinned81());
        service.index(NODE, OWNER, false, BUDGET);
        logs.list.clear();

        service.index(NODE, OWNER, false, BUDGET);

        assertThat(logs.list).isEmpty();
    }

    // --- forModule (T009) ----------------------------------------------------------------------

    @Test
    void aManagedModuleIsComparedWithItsOwnProperties() {
        OwnSupplier own = new OwnSupplier(() -> List.of(
            Property.shown("ServerName", "String", "https://local.example.test", false)));

        ManagementSection section = service(FakeVersionDetection.pinned81())
            .forModule(NODE, OWNER, target("TW-Backend", own), false, BUDGET);

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.elements()).singleElement().satisfies(element -> {
            assertThat(element.element()).isEqualTo(BACKEND.name());
            assertThat(element.differing()).containsExactly(new Difference("ServerName",
                SERVER_NAME, "https://local.example.test"));
            assertThat(element.comparisonUnavailable()).isEmpty();
        });
        assertThat(own.calls).hasValue(1);
    }

    @Test
    void aModuleNotManagedDoesNotReadItsOwnProperties() {
        OwnSupplier own = OwnSupplier.mustNotBeCalled();

        ManagementSection section = service(FakeVersionDetection.pinned81())
            .forModule(NODE, OWNER, target("TW-Elsewhere", own), false, BUDGET);

        assertThat(section.status()).isEqualTo(Status.NOT_MANAGED);
        assertThat(own.calls).hasValue(0);
    }

    @Test
    void anUnknownModuleOfAnIncompleteIndexDoesNotReadItsOwnProperties() {
        server.detailFailures.put(ARCHIVE.nodeId(), failure(ErrorCode.UNEXPECTED_RESPONSE,
            "HTTP 500"));
        OwnSupplier own = OwnSupplier.mustNotBeCalled();

        ManagementSection section = service(FakeVersionDetection.pinned81())
            .forModule(NODE, OWNER, target("TW-Archive", own), false, BUDGET);

        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.firstNotRead()).isPresent();
        assertThat(own.calls).hasValue(0);
    }

    @Test
    void aRefusedGateIsUnknownWithoutReadingTheOwnProperties() {
        NodeVersions versions = new NodeVersions(clock, node -> VersionSetting.V9_0,
            node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), CapabilityMatrix.production());
        OwnSupplier own = OwnSupplier.mustNotBeCalled();

        ManagementSection section = service(gate)
            .forModule(NODE_90, OWNER, target("TW-Backend", own), false, BUDGET);

        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.reason()).hasValueSatisfying(reason ->
            assertThat(reason.code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION));
        assertThat(section.owner()).contains(OWNER);
        assertThat(own.calls).hasValue(0);
    }

    @Test
    void anIndexBeyondTheBudgetIsUnknownWithoutReadingTheOwnProperties() {
        CountDownLatch release = new CountDownLatch(1);
        server.detailWaits.put(ARCHIVE.nodeId(), release);
        OwnSupplier own = OwnSupplier.mustNotBeCalled();
        try {
            ManagementSection section = service(FakeVersionDetection.pinned81())
                .forModule(NODE, OWNER, target("TW-Backend", own), false, Duration.ofMillis(200));

            assertThat(section.status()).isEqualTo(Status.UNKNOWN);
            assertThat(section.reason()).hasValueSatisfying(reason ->
                assertThat(reason.code()).isEqualTo(ErrorCode.TIMEOUT));
            assertThat(section.firstNotRead()).isEmpty();
        } finally {
            release.countDown();
        }
        assertThat(own.calls).hasValue(0);
    }

    @Test
    void aFailedOwnPropertiesReadMakesTheComparisonUnavailableWithoutTheExcerpt() {
        OwnSupplier own = new OwnSupplier(() -> {
            throw new ToolErrorException(ToolError.of(ErrorCode.NOT_FOUND,
                    "y".repeat(ItemBounds.MAX_MESSAGE_CHARS + 50), "cause",
                    "Check the module with get_inventory_item")
                .withExcerpt("password=" + EXCERPT_SECRET));
        });

        ManagementSection section = service(FakeVersionDetection.pinned81())
            .forModule(NODE, OWNER, target("TW-Backend", own), false, BUDGET);

        assertThat(section.status()).as("status and elements are unaffected")
            .isEqualTo(Status.MANAGED);
        assertThat(section.elements()).singleElement().satisfies(element -> {
            assertThat(element.settings()).isNotEmpty();
            assertThat(element.differing()).isEmpty();
            assertThat(element.comparisonUnavailable()).hasValueSatisfying(reason -> {
                assertThat(reason.code()).isEqualTo(ErrorCode.NOT_FOUND);
                assertThat(reason.message()).hasSize(ItemBounds.MAX_MESSAGE_CHARS)
                    .endsWith(ItemBounds.TRUNCATION_MARKER).doesNotContain(EXCERPT_SECRET);
                assertThat(reason.nextStep()).isEqualTo("Check the module with get_inventory_item");
            });
        });
    }

    @Test
    void anUnexpectedFailureOfTheOwnPropertiesReadIsAnInternalReason() {
        OwnSupplier own = new OwnSupplier(() -> {
            throw new IllegalStateException("parser bug");
        });

        ManagementSection section = service(FakeVersionDetection.pinned81())
            .forModule(NODE, OWNER, target("TW-Backend", own), false, BUDGET);

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.elements().get(0).comparisonUnavailable())
            .hasValueSatisfying(reason -> {
                assertThat(reason.code()).isEqualTo(ErrorCode.INTERNAL);
                assertThat(reason.message()).doesNotContain("parser bug");
            });
    }

    @Test
    void anOwnPropertiesReadThatGivesNullIsAnInternalReason() {
        OwnSupplier own = new OwnSupplier(() -> null);

        ManagementSection section = service(FakeVersionDetection.pinned81())
            .forModule(NODE, OWNER, target("TW-Backend", own), false, BUDGET);

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.elements().get(0).comparisonUnavailable())
            .hasValueSatisfying(reason -> assertThat(reason.code()).isEqualTo(ErrorCode.INTERNAL));
    }

    @Test
    void anOwnPropertiesReadBeyondTheRemainingBudgetIsATimeoutAndIsStopped() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        OwnSupplier own = new OwnSupplier(() -> {
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                interrupted.countDown();
            }
            return List.of();
        });
        // the index takes two rounds of 600 ms: a wait of the full budget for the own properties
        // would end after about 3.2 s, the remaining budget ends after about 2 s
        server.latency = Duration.ofMillis(600);
        Duration budget = Duration.ofMillis(2000);
        long started = System.nanoTime();
        try {
            ManagementSection section = service(FakeVersionDetection.pinned81())
                .forModule(NODE, OWNER, target("TW-Backend", own), false, budget);

            assertThat(Duration.ofNanos(System.nanoTime() - started))
                .as("index wait and own properties together take at most the budget")
                .isLessThan(budget.plusMillis(600));
            assertThat(section.status()).isEqualTo(Status.MANAGED);
            assertThat(section.elements().get(0).comparisonUnavailable())
                .hasValueSatisfying(reason -> {
                    assertThat(reason.code()).isEqualTo(ErrorCode.TIMEOUT);
                    assertThat(reason.message()).contains("TW-Backend", "dev/node1");
                });
            assertThat(interrupted.await(5, TimeUnit.SECONDS))
                .as("the read is not cached, so it is stopped").isTrue();
        } finally {
            release.countDown();
        }
    }

    @Test
    void anInterruptedOwnPropertiesWaitIsATimeoutThatNamesTheDeadlineNotTheBudget()
        throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        OwnSupplier own = new OwnSupplier(() -> {
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                interrupted.countDown();
            }
            return List.of();
        });
        ManagementService service = service(FakeVersionDetection.pinned81());
        try {
            Thread.currentThread().interrupt();
            OwnProperties result = service.ownProperties(NODE, target("TW-Backend", own), BUDGET);

            assertThat(Thread.interrupted()).as("the interrupt is kept").isTrue();
            assertThat(result.unavailable()).hasValueSatisfying(reason -> {
                assertThat(reason.code()).isEqualTo(ErrorCode.TIMEOUT);
                assertThat(reason.message()).contains("TW-Backend", "dev/node1", "deadline")
                    .doesNotContain("within", "budget");
                assertThat(reason.nextStep()).isEqualTo("Retry in a moment");
            });
            assertThat(interrupted.await(5, TimeUnit.SECONDS))
                .as("the read is not cached, so it is stopped").isTrue();
        } finally {
            release.countDown();
        }
    }

    @Test
    void noRemainingBudgetIsATimeoutWithoutReadingTheOwnProperties() {
        OwnSupplier own = OwnSupplier.mustNotBeCalled();

        OwnProperties result = service(FakeVersionDetection.pinned81())
            .ownProperties(NODE, target("TW-Backend", own), Duration.ZERO);

        assertThat(result.unavailable()).hasValueSatisfying(reason ->
            assertThat(reason.code()).isEqualTo(ErrorCode.TIMEOUT));
        assertThat(own.calls).hasValue(0);
    }

    // --- forSystemDiagram (T018) ---------------------------------------------------------------

    @Test
    void aRefusedGateMakesTheManagedModulesUnavailableWithoutCollectedAt() {
        NodeVersions versions = new NodeVersions(clock,
            Map.of(NODE, VersionSetting.V8_1, NODE_90, VersionSetting.V9_0)::get,
            node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), CapabilityMatrix.production());

        SystemDiagramManagement managed = service(gate).forSystemDiagram(NODE_90, OWNER, SD_HTTP,
            false, BUDGET);

        assertThat(managed.elements()).isEmpty();
        assertThat(managed.unavailable()).hasValueSatisfying(reason ->
            assertThat(reason.code()).isEqualTo(ErrorCode.UNSUPPORTED_VERSION));
        assertThat(managed.collectedAt()).isEmpty();
        assertThat(managed.moduleListUnavailable()).isEmpty();
        assertThat(server.listDiagrams).hasValue(0);
    }

    @Test
    void theGatesWarningsAreTheManagedModulesWarnings() {
        NodeVersions versions = new NodeVersions(clock, node -> VersionSetting.V9_0,
            node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), unverifiedOn90());

        SystemDiagramManagement managed = service(gate).forSystemDiagram(NODE_90, OWNER, SD_HTTP,
            false, BUDGET);

        assertThat(managed.unavailable()).isEmpty();
        assertThat(managed.warnings()).isNotEmpty();
    }

    @Test
    void anIndexBeyondTheBudgetMakesTheManagedModulesUnavailableWithATimeout() {
        CountDownLatch release = new CountDownLatch(1);
        server.detailWaits.put(ARCHIVE.nodeId(), release);
        try {
            SystemDiagramManagement managed = service(FakeVersionDetection.pinned81())
                .forSystemDiagram(NODE, OWNER, SD_HTTP, false, Duration.ofMillis(200));

            assertThat(managed.elements()).isEmpty();
            assertThat(managed.unavailable()).hasValueSatisfying(reason -> {
                assertThat(reason.code()).isEqualTo(ErrorCode.TIMEOUT);
                assertThat(reason.message()).contains("the read goes on and fills the cache");
            });
            assertThat(managed.collectedAt()).isEmpty();
        } finally {
            release.countDown();
        }
    }

    @Test
    void theElementsAreCutToFiftyAndTheLinkedNamesOfEachToAHundred() {
        List<ModuleRef> elements = new ArrayList<>();
        String[] linked = new String[ElementEntry.MAX_LINKED + 1];
        for (int i = 0; i < linked.length; i++) {
            linked[i] = "Module-" + i;
        }
        for (int i = 0; i <= SystemDiagramManagement.MAX_ELEMENTS; i++) {
            ModuleRef element = new ModuleRef("Backend-" + i, "sdExtSystem",
                String.valueOf(1000 + i));
            elements.add(element);
            server.details.put(element.nodeId(), detail(SD_HTTP, element, linked));
        }
        server.elements.put(SD_HTTP.name(), elements);

        SystemDiagramManagement managed = service(FakeVersionDetection.pinned81())
            .forSystemDiagram(NODE, OWNER, SD_HTTP, false, BUDGET);

        assertThat(managed.truncated()).isTrue();
        assertThat(managed.elements()).hasSize(SystemDiagramManagement.MAX_ELEMENTS)
            .extracting(ElementEntry::element).startsWith("Backend-0", "Backend-1")
            .endsWith("Backend-" + (SystemDiagramManagement.MAX_ELEMENTS - 1));
        assertThat(managed.elements()).allSatisfy(entry ->
            assertThat(entry.linked().orElseThrow()).hasSize(ElementEntry.MAX_LINKED)
                .first().satisfies(module -> assertThat(module.name()).isEqualTo("Module-0")));
    }

    @Test
    void elementsWithinTheCountsAreNotMarkedTruncated() {
        SystemDiagramManagement managed = service(FakeVersionDetection.pinned81())
            .forSystemDiagram(NODE, OWNER, SD_HTTP, false, BUDGET);

        assertThat(managed.truncated()).isFalse();
        assertThat(managed.elements()).extracting(ElementEntry::element)
            .containsExactly(BACKEND.name(), ARCHIVE.name());
    }

    // --- helpers -------------------------------------------------------------------------------

    /** The module list is not at hand: every module of the name is linked (research D-3). */
    private static ModuleTarget target(String name, OwnSupplier own) {
        return new ModuleTarget(name, Optional.empty(), Optional.empty(), own);
    }

    /** Counts the own-properties reads. */
    private static final class OwnSupplier implements Supplier<List<Property>> {

        final AtomicInteger calls = new AtomicInteger();
        private final Supplier<List<Property>> read;

        OwnSupplier(Supplier<List<Property>> read) {
            this.read = read;
        }

        static OwnSupplier mustNotBeCalled() {
            return new OwnSupplier(() -> {
                throw new AssertionError("the own properties must not be read");
            });
        }

        @Override
        public List<Property> get() {
            calls.incrementAndGet();
            return read.get();
        }
    }

    private ManagementService service(VersionGate gate) {
        return new ManagementService(server, cache, gate, node -> TIMEOUT, clock);
    }

    private static CapabilityMatrix unverifiedOn90() {
        Map<Capability, SupportState> all = new EnumMap<>(Capability.class);
        for (Capability capability : Capability.values()) {
            all.put(capability, SupportState.SUPPORTED);
        }
        return new CapabilityMatrix(List.of(
            new CapabilityMatrix.Entry(new VersionRange(9, 0, 9, 0),
                Map.of(Capability.MODULE_MANAGEMENT, SupportState.UNVERIFIED)),
            new CapabilityMatrix.Entry(new VersionRange(8, 1, 8, 1), all)), Map.of());
    }

    private static ToolErrorException failure(ErrorCode code, String message) {
        return new ToolErrorException(ToolError.of(code, message, "cause", "step")
            .withNode(NODE));
    }

    static ModuleDetail detail(DiagramRef sd, ModuleRef element, String... linked) {
        List<Property> modules = new ArrayList<>();
        for (String name : linked) {
            modules.add(Property.shown("Module", "String", name, false));
        }
        return new ModuleDetail(sd.name(), element.nodeId(), element.name(), "sdExtSystem",
            Optional.empty(), List.of(), List.of(
                Property.shown("ResourceType", "String", "HTTP Connector", false),
                Property.entries("ResourceSettings", "Map", List.of(
                    Property.shown("ServerName", "String", SERVER_NAME, false),
                    Property.masked("Password", "Password"))),
                modules.isEmpty() ? Property.shown("ResourcesLinked", "List", "", false)
                    : Property.entries("ResourcesLinked", "List", modules)), 1);
    }

    /**
     * The inventory and model-detail ports of one server; every other port is an error. Also used
     * by {@link ManagementServicePerformanceTest}.
     */
    static final class FakeServer implements GatewayFactory {

        final List<InventoryItem> diagrams = new CopyOnWriteArrayList<>();
        volatile ToolErrorException listFailure;
        final Map<String, List<ModuleRef>> elements = new ConcurrentHashMap<>();
        final Map<String, ToolErrorException> diagramFailures = new ConcurrentHashMap<>();
        final Map<String, ModuleDetail> details = new ConcurrentHashMap<>();
        final Map<String, ToolErrorException> detailFailures = new ConcurrentHashMap<>();
        final Map<String, RuntimeException> detailCrashes = new ConcurrentHashMap<>();
        final Map<String, CountDownLatch> detailWaits = new ConcurrentHashMap<>();
        final Map<String, Runnable> afterDetail = new ConcurrentHashMap<>();
        volatile Duration latency = Duration.ZERO;

        final AtomicInteger listDiagrams = new AtomicInteger();
        final AtomicInteger listModules = new AtomicInteger();
        final List<String> diagramReads = new CopyOnWriteArrayList<>();
        final List<String> moduleReads = new CopyOnWriteArrayList<>();
        final List<String> finished = new CopyOnWriteArrayList<>();
        final AtomicInteger diagramsInFlight = new AtomicInteger();
        final AtomicInteger maxDiagramsInFlight = new AtomicInteger();
        final AtomicInteger modulesInFlight = new AtomicInteger();
        final AtomicInteger maxModulesInFlight = new AtomicInteger();

        @Override
        public InventoryPort inventory(NodeId node) {
            return new InventoryPort() {
                @Override
                public List<InventoryItem> listDiagrams(String owner) {
                    listDiagrams.incrementAndGet();
                    assertThat(owner).isEqualTo(OWNER);
                    if (listFailure != null) {
                        throw listFailure;
                    }
                    return List.copyOf(diagrams);
                }

                @Override
                public DiagramDetail diagramDetail(String owner, String name) {
                    assertThat(owner).isEqualTo(OWNER);
                    diagramReads.add(name);
                    track(diagramsInFlight, maxDiagramsInFlight);
                    try {
                        pause(latency);
                        ToolErrorException failure = diagramFailures.get(name);
                        if (failure != null) {
                            throw failure;
                        }
                        return new DiagramDetail(name, Optional.of("systemdiagram"),
                            Optional.of("head"), elements.getOrDefault(name, List.of()));
                    } finally {
                        diagramsInFlight.decrementAndGet();
                    }
                }

                @Override
                public DiagramMetadata diagramMetadata(String name) {
                    throw new AssertionError("not used");
                }

                @Override
                public VersionHistory versionHistory(String owner, String type, String group) {
                    throw new AssertionError("not used");
                }

                @Override
                public List<ModuleEntry> listModules(String owner) {
                    listModules.incrementAndGet();
                    throw new AssertionError("the check never starts the module export");
                }
            };
        }

        @Override
        public ModelDetailPort modelDetails(NodeId node) {
            return new ModelDetailPort() {
                @Override
                public ModuleDetail module(String diagram, String moduleId) {
                    moduleReads.add(diagram + "/" + moduleId);
                    track(modulesInFlight, maxModulesInFlight);
                    try {
                        pause(latency);
                        CountDownLatch wait = detailWaits.get(moduleId);
                        if (wait != null) {
                            await(wait);
                        }
                        RuntimeException crash = detailCrashes.get(moduleId);
                        if (crash != null) {
                            throw crash;
                        }
                        ToolErrorException failure = detailFailures.get(moduleId);
                        if (failure != null) {
                            throw failure;
                        }
                        return details.get(moduleId);
                    } finally {
                        modulesInFlight.decrementAndGet();
                        finished.add(moduleId);
                        afterDetail.getOrDefault(moduleId, () -> { }).run();
                    }
                }

                @Override
                public LibraryEntry.Listing libraries(String type) {
                    throw new AssertionError("not used");
                }
            };
        }

        private static void track(AtomicInteger inFlight, AtomicInteger max) {
            int now = inFlight.incrementAndGet();
            max.accumulateAndGet(now, Math::max);
        }

        private static void pause(Duration duration) {
            if (!duration.isZero()) {
                try {
                    Thread.sleep(duration);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }

        private static void await(CountDownLatch latch) {
            try {
                assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        @Override
        public Gateway forServer(NodeId node) {
            throw new AssertionError("not used");
        }

        @Override
        public InubitVersion detect(NodeId node) {
            throw new AssertionError("the version gate detects through its own factory");
        }

        @Override
        public MonitoringPort monitoring(NodeId node) {
            throw new AssertionError("not used");
        }

        @Override
        public ProcessQueryPort processes(NodeId node) {
            throw new AssertionError("not used");
        }

        @Override
        public LogPort logs(NodeId node) {
            throw new AssertionError("not used");
        }

        @Override
        public ProcessControlPort processControl(NodeId node) {
            throw new AssertionError("not used");
        }

        @Override
        public Optional<Gateway> knownGateway(NodeId node) {
            return Optional.empty();
        }
    }
}
