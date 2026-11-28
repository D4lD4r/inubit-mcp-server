package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.application.ManagementService.IndexRead;
import de.dadecker.inubit.mcp.application.ManagementServiceTest.FakeServer;
import de.dadecker.inubit.mcp.domain.model.InventoryItem;
import de.dadecker.inubit.mcp.domain.model.ModuleRef;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.management.ManagementIndex;
import de.dadecker.inubit.mcp.domain.model.partner.DiagramRef;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * T008 (SC-005, quickstart V-22): an owner with ten system diagrams and 20 external system
 * elements is loaded within {@code managementBudget} on a responsive node. Every request of the
 * fake takes {@link #LATENCY}, well below the REST timeout, so the load is three waves of element
 * lists and five waves of element details at a concurrency of four; a repeated call within the
 * cache TTL makes no request.
 */
@Timeout(60)
@Tag("serial")
class ManagementServicePerformanceTest {

    private static final NodeId NODE = NodeId.parse("dev/node1");
    private static final Instant T0 = Instant.parse("2026-11-28T08:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(10);
    private static final Duration TIMEOUT = Duration.ofSeconds(1);
    private static final Duration LATENCY = Duration.ofMillis(50);

    private final MutableClock clock = new MutableClock(T0);
    private final FakeServer server = new FakeServer();
    private final ManagementService service = new ManagementService(server,
        new InventoryCache(clock, node -> TTL), FakeVersionDetection.pinned81(),
        node -> TIMEOUT, clock);

    @Test
    void tenSystemDiagramsWithTwentyElementsAreLoadedWithinTheBudget() {
        for (int i = 1; i <= 10; i++) {
            DiagramRef sd = new DiagramRef("SD-" + i, "GRP-CONNECT");
            server.diagrams.add(InventoryItem.diagram(NODE, sd.name(), "systemdiagram",
                sd.diagramGroup(), ManagementServiceTest.OWNER));
            List<ModuleRef> refs = new ArrayList<>();
            refs.add(new ModuleRef("INUBIT", "sdInubitIS", String.valueOf(i * 10)));
            for (int j = 1; j <= 2; j++) {
                ModuleRef ref = new ModuleRef("System-" + i + "-" + j, "sdExtSystem",
                    String.valueOf(i * 10 + j));
                refs.add(ref);
                server.details.put(ref.nodeId(),
                    ManagementServiceTest.detail(sd, ref, "TW-" + i + "-" + j));
            }
            server.elements.put(sd.name(), refs);
        }
        server.latency = LATENCY;
        Duration budget = service.managementBudget(NODE);

        long start = System.nanoTime();
        IndexRead read = service.index(NODE, ManagementServiceTest.OWNER, false, budget);
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        assertThat(read.unavailable()).as("not TIMEOUT").isEmpty();
        ManagementIndex index = read.index().orElseThrow();
        assertThat(index.complete()).isTrue();
        assertThat(index.systemDiagrams()).hasSize(10);
        assertThat(index.externalSystems()).hasSize(20);
        assertThat(elapsed).isLessThanOrEqualTo(budget);

        clock.advance(TTL.minusSeconds(1));
        IndexRead again = service.index(NODE, ManagementServiceTest.OWNER, false, budget);

        assertThat(again.index()).containsSame(index);
        assertThat(server.diagramReads).as("no second element list read").hasSize(10);
        assertThat(server.moduleReads).as("no second element detail read").hasSize(20);
    }
}
