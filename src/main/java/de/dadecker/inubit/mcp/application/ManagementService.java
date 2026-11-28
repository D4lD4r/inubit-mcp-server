package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.application.InventoryCache.Key;
import de.dadecker.inubit.mcp.application.InventoryCache.Snapshot;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.Channel;
import de.dadecker.inubit.mcp.domain.model.Durations;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InventoryItem;
import de.dadecker.inubit.mcp.domain.model.InventoryKind;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.ModuleRef;
import de.dadecker.inubit.mcp.domain.model.Names;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.management.ElementEntry;
import de.dadecker.inubit.mcp.domain.model.management.ExternalSystem;
import de.dadecker.inubit.mcp.domain.model.management.ExternalSystems;
import de.dadecker.inubit.mcp.domain.model.management.LinkedModule;
import de.dadecker.inubit.mcp.domain.model.management.ManagementIndex;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import de.dadecker.inubit.mcp.domain.model.management.Reason;
import de.dadecker.inubit.mcp.domain.model.management.SystemDiagramManagement;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable;
import de.dadecker.inubit.mcp.domain.model.partner.DiagramRef;
import de.dadecker.inubit.mcp.domain.port.GatewayFactory;
import de.dadecker.inubit.mcp.domain.port.InventoryPort.DiagramDetail;
import de.dadecker.inubit.mcp.domain.port.InventoryPort.ModuleEntry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether a system diagram manages a module (feature 026, data-model.md → ManagementService).
 * T008: the index load; T009: the section of one module ({@link #forModule}); T018: the modules
 * one system diagram manages ({@link #forSystemDiagram}).
 *
 * <ul>
 *   <li>Gate {@code MODULE_MANAGEMENT} (READ, REST): a refusal is no index, but an
 *       {@code UNKNOWN} section with the gate's reason (FR-015); the gate's warnings are carried
 *       on.
 *   <li>The system diagrams come from the inventory diagram list {@code (server, DIAGRAM, "all")}
 *       of the shared {@link InventoryCache}, filtered to {@code systemdiagram}; a failed list is
 *       an index with the single {@code DIAGRAM_LIST} item (research D-13).
 *   <li>Per system diagram its element list ({@code diagramDetail}), then per {@code sdExtSystem}
 *       element its module detail ({@code ModelDetailPort.module}), each round at most
 *       {@value #CONCURRENCY} reads at a time on virtual threads (research D-1, D-5). Every
 *       failure is an {@link Unreadable} and the rest is still read; an element whose node id is
 *       not 1–10 digits is skipped with a warning.
 *   <li>Cached under {@code (server, DIAGRAM, "management:<owner>")}; an incomplete index is
 *       served to the callers of its load and then discarded (research D-4).
 *   <li>The load runs on its own virtual thread; the caller waits at most its budget, then gets
 *       {@code TIMEOUT} while the load goes on and fills the cache (research D-5).
 *   <li>Never calls {@code listModules} (research D-13).
 * </ul>
 */
public final class ManagementService {

    /** How many reads of one round run at once per load. */
    static final int CONCURRENCY = 4;

    private static final Logger LOG = LoggerFactory.getLogger(ManagementService.class);
    private static final String SYSTEM_DIAGRAM = "systemdiagram";
    /** The node type of an external system element. */
    static final String EXTERNAL_SYSTEM = "sdExtSystem";
    private static final String SCOPE = "management:";

    /**
     * What an index load gives: the index, or the reason there is none (gate refused, budget
     * reached); exactly one of them is present.
     *
     * @param gateWarnings the version gate's warnings; empty when the gate refused
     */
    record IndexRead(Optional<ManagementIndex> index, Optional<Reason> unavailable,
        List<String> gateWarnings) {

        IndexRead {
            Objects.requireNonNull(index, "index");
            Objects.requireNonNull(unavailable, "unavailable");
            gateWarnings = List.copyOf(gateWarnings);
            if (index.isPresent() == unavailable.isPresent()) {
                throw new IllegalArgumentException("exactly one of index and unavailable");
            }
        }

        /**
         * The {@code UNKNOWN} section of a read without index (data-model.md → ManagementSection,
         * state rules): the reason, no {@code collectedAt}, no {@code firstNotRead}.
         *
         * @throws IllegalStateException if there is an index
         */
        ManagementSection unknown(String owner) {
            Reason reason = unavailable.orElseThrow(() ->
                new IllegalStateException("the read has an index"));
            return new ManagementSection(ManagementSection.Status.UNKNOWN, false,
                Optional.of(owner), Optional.empty(), 0, 0, Optional.empty(), List.of(),
                gateWarnings, Optional.of(reason), false);
        }
    }

    /** An {@code sdExtSystem} node of a system diagram. */
    private record Element(DiagramRef systemDiagram, ModuleRef node) {
    }

    private final GatewayFactory gateways;
    private final InventoryCache cache;
    private final VersionGate gate;
    private final Function<NodeId, Duration> timeouts;
    private final Clock clock;

    /**
     * @param cache    the inventory cache shared with {@code InventoryService}
     * @param timeouts the REST timeout of each server
     * @param clock    the cache's clock, for {@link ManagementIndex#collectedAt()}
     */
    public ManagementService(GatewayFactory gateways, InventoryCache cache, VersionGate gate,
        Function<NodeId, Duration> timeouts, Clock clock) {
        this.gateways = Objects.requireNonNull(gateways, "gateways");
        this.cache = Objects.requireNonNull(cache, "cache");
        this.gate = Objects.requireNonNull(gate, "gate");
        this.timeouts = Objects.requireNonNull(timeouts, "timeouts");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * {@code managementBudget = 4 × timeout} (research D-5): the diagram list, the element lists,
     * the element details and the module's own properties, one round each.
     */
    public Duration managementBudget(NodeId server) {
        return timeouts.apply(server).multipliedBy(4);
    }

    /**
     * The management section of {@code target} (data-model.md → ManagementMatcher): the index,
     * {@link ManagementMatcher#match}, and only for a {@code MANAGED} module its own properties
     * and {@link ManagementMatcher#compare}. Index wait and own-properties read together take at
     * most {@code budget} (research D-5); a failed or late own-properties read only makes the
     * comparison unavailable (research D-6).
     *
     * @param refresh bypass the cached diagram list and index
     */
    public ManagementSection forModule(NodeId server, String owner, ModuleTarget target,
        boolean refresh, Duration budget) {
        long started = System.nanoTime();
        IndexRead read = index(server, owner, refresh, budget);
        if (read.index().isEmpty()) {
            return read.unknown(owner);
        }
        ManagementSection section = ManagementMatcher.match(read.index().get(), target,
            read.gateWarnings());
        if (section.status() != ManagementSection.Status.MANAGED) {
            return section;
        }
        Duration remaining = budget.minusNanos(System.nanoTime() - started);
        return ManagementMatcher.compare(section, ownProperties(server, target, remaining));
    }

    /**
     * The modules the external systems of {@code diagram} manage (FR-010, research D-8, D-13):
     * its entries of the index, waited for at most {@code budget}, readable and unreadable in
     * the order of {@link ManagementIndex#elementNodeIds()}, within the counts of
     * {@link ManagementBounds.Counts}. A linked name is marked {@code found} only from an already
     * cached module list of the owner; without one no name is marked and
     * {@code moduleListUnavailable} says why. Without a usable index for the diagram the detail
     * is {@code unavailable}: the gate's refusal or the budget's {@code TIMEOUT} (no
     * {@code collectedAt}), the index's {@code DIAGRAM_LIST} item, the diagram's
     * {@code SYSTEM_DIAGRAM} item, or {@code NOT_FOUND} when the index has no external system
     * element of the diagram (it was collected before the diagram or its elements were
     * created). A diagram whose external system elements all have invalid node ids is missing
     * from the index too, since those elements are skipped, and is reported {@code NOT_FOUND} as
     * well. The caller asks only for a diagram whose element list has an external system
     * element. The gate's warnings are the detail's warnings.
     *
     * @param refresh bypass the cached diagram list and index
     */
    public SystemDiagramManagement forSystemDiagram(NodeId server, String owner,
        DiagramRef diagram, boolean refresh, Duration budget) {
        IndexRead read = index(server, owner, refresh, budget);
        if (read.index().isEmpty()) {
            return new SystemDiagramManagement(List.of(), Optional.empty(), read.unavailable(),
                Optional.empty(), read.gateWarnings(), false);
        }
        ManagementIndex index = read.index().get();
        Optional<Instant> collectedAt = Optional.of(index.collectedAt());
        Optional<Reason> unavailable = index.unreadable().stream()
            .filter(item -> item.kind() == Unreadable.Kind.DIAGRAM_LIST
                || item.kind() == Unreadable.Kind.SYSTEM_DIAGRAM
                    && item.name().equals(Optional.of(diagram.name())))
            .findFirst()
            .map(ManagementMatcher::reasonOf);
        List<String> nodeIds = index.elementNodeIds().get(diagram);
        if (unavailable.isEmpty() && nodeIds == null) {
            unavailable = Optional.of(new Reason(ErrorCode.NOT_FOUND,
                ResultLimiter.truncateMessage("The system diagram " + Names.quote(diagram.name())
                    + " has no external system element in the index of " + server
                    + " collected at " + index.collectedAt()),
                "call again with refresh: true"));
        }
        if (unavailable.isPresent()) {
            return new SystemDiagramManagement(List.of(), Optional.empty(), unavailable,
                collectedAt, read.gateWarnings(), false);
        }
        Optional<Set<String>> moduleNames = cache.<List<ModuleEntry>>peek(
                new Key(server, InventoryKind.MODULE, InventoryCache.ALL))
            .map(modules -> modules.value().stream()
                .map(module -> module.item().name())
                .collect(Collectors.toSet()));
        Map<String, ExternalSystem> readable = index.externalSystems().stream()
            .filter(system -> system.systemDiagram().equals(diagram))
            .collect(Collectors.toMap(ExternalSystem::nodeId, Function.identity()));
        Map<String, Unreadable> failed = index.unreadable().stream()
            .filter(item -> item.systemDiagram().equals(Optional.of(diagram)))
            .collect(Collectors.toMap(item -> item.nodeId().orElseThrow(),
                Function.identity()));
        ManagementBounds.Counts counts = new ManagementBounds.Counts();
        List<ElementEntry> entries = counts.first(nodeIds, SystemDiagramManagement.MAX_ELEMENTS)
            .stream()
            .map(nodeId -> readable.containsKey(nodeId)
                ? entry(readable.get(nodeId), moduleNames, counts)
                : failedEntry(failed.get(nodeId)))
            .toList();
        return new SystemDiagramManagement(entries,
            moduleNames.isPresent() ? Optional.empty() : Optional.of(moduleListUnavailable(
                server, owner)), Optional.empty(), collectedAt, read.gateWarnings(), counts.cut);
    }

    /** A readable element with its first linked names, marked when the module list is known. */
    private static ElementEntry entry(ExternalSystem system, Optional<Set<String>> moduleNames,
        ManagementBounds.Counts counts) {
        List<LinkedModule> linked = counts.first(system.linkedNames(), ElementEntry.MAX_LINKED)
            .stream()
            .map(name -> new LinkedModule(name, moduleNames.map(names -> names.contains(name))))
            .toList();
        return new ElementEntry(system.element(), system.nodeId(), system.connectorType(),
            Optional.of(system.settings()), Optional.of(linked), Optional.empty());
    }

    /** An unreadable element: its name, node id and error (research D-13 next step). */
    private static ElementEntry failedEntry(Unreadable item) {
        return new ElementEntry(item.name().orElseThrow(), item.nodeId().orElseThrow(),
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.of(ManagementMatcher.reasonOf(item)));
    }

    /** Research D-13: the check never starts the module export. */
    private static Reason moduleListUnavailable(NodeId server, String owner) {
        return new Reason(ErrorCode.PRECONDITION_FAILED, ResultLimiter.truncateMessage(
            "The module list of " + owner + " on " + server + " is not loaded, so the linked"
                + " names are not checked against it"),
            "a get_inventory_item or list_inventory call with kind: MODULE loads it; then call"
                + " again");
    }

    /**
     * The module's own properties, read on a virtual thread and waited for at most
     * {@code remaining}; nothing is read when nothing remains. A late read is interrupted, since
     * its result is not cached. A {@code ToolErrorException} becomes its reason, an unexpected
     * failure or a {@code null} result {@code INTERNAL} (its message is not taken), a late read
     * or an interrupted caller {@code TIMEOUT}.
     */
    OwnProperties ownProperties(NodeId server, ModuleTarget target, Duration remaining) {
        if (!remaining.isPositive()) {
            return OwnProperties.unavailable(ownPropertiesTimeout(server, target, Duration.ZERO));
        }
        CompletableFuture<List<ModuleDetail.Property>> read = new CompletableFuture<>();
        Thread thread = Thread.ofVirtual().name("management-own " + server).start(() -> {
            try {
                read.complete(target.ownProperties().get());
            } catch (RuntimeException | Error e) {
                read.completeExceptionally(e);
            }
        });
        try {
            List<ModuleDetail.Property> properties = read.get(remaining.toNanos(),
                TimeUnit.NANOSECONDS);
            if (properties == null) {
                return OwnProperties.unavailable(internal("no result"));
            }
            return OwnProperties.of(properties);
        } catch (TimeoutException e) {
            thread.interrupt();
            return OwnProperties.unavailable(ownPropertiesTimeout(server, target, remaining));
        } catch (InterruptedException e) {
            thread.interrupt();
            Thread.currentThread().interrupt();
            return OwnProperties.unavailable(ownPropertiesStopped(server, target));
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ToolErrorException tool) {
                return OwnProperties.unavailable(reason(tool.error()));
            }
            if (e.getCause() instanceof RuntimeException) {
                return OwnProperties.unavailable(
                    internal(e.getCause().getClass().getSimpleName()));
            }
            throw (Error) e.getCause();
        }
    }

    private static Reason internal(String failure) {
        return new Reason(ErrorCode.INTERNAL, "The module's own properties could not be read ("
            + failure + ")", "Retry with refresh: true");
    }

    /**
     * The management index of {@code owner} on {@code server}, from the cache or loaded on a
     * virtual thread, waiting at most {@code budget}.
     *
     * @param refresh bypass the cached diagram list and index
     */
    IndexRead index(NodeId server, String owner, boolean refresh, Duration budget) {
        List<String> gateWarnings;
        try {
            gateWarnings = admit(server);
        } catch (ToolErrorException e) {
            return new IndexRead(Optional.empty(), Optional.of(reason(e.error())), List.of());
        }
        CompletableFuture<ManagementIndex> load = new CompletableFuture<>();
        Thread.ofVirtual().name("management-index " + server).start(() -> {
            try {
                load.complete(cached(server, owner, refresh));
            } catch (RuntimeException | Error e) {
                load.completeExceptionally(e);
            }
        });
        try {
            return new IndexRead(Optional.of(load.get(budget.toNanos(), TimeUnit.NANOSECONDS)),
                Optional.empty(), gateWarnings);
        } catch (TimeoutException e) {
            return new IndexRead(Optional.empty(), Optional.of(timeout(server, budget)),
                gateWarnings);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new IndexRead(Optional.empty(), Optional.of(stopped(server)), gateWarnings);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ToolErrorException tool) {
                return new IndexRead(Optional.empty(), Optional.of(reason(tool.error())),
                    gateWarnings);
            }
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw (Error) e.getCause();
        }
    }

    /**
     * Admits the check of {@code server} through the gate ({@code MODULE_MANAGEMENT}, READ, REST).
     *
     * @return the gate's warnings
     * @throws ToolErrorException the gate's refusal; {@link #reason} makes it the section's reason
     */
    List<String> admit(NodeId server) {
        return gate.admit(server, Capability.MODULE_MANAGEMENT, Capability.Kind.READ,
            Set.of(Channel.REST)).warnings();
    }

    private ManagementIndex cached(NodeId server, String owner, boolean refresh) {
        Key key = new Key(server, InventoryKind.DIAGRAM, SCOPE + owner);
        Snapshot<ManagementIndex> snapshot = cache.get(key, refresh,
            () -> load(server, owner, refresh));
        if (!snapshot.value().complete()) {
            cache.discard(key, snapshot);
        }
        return snapshot.value();
    }

    private ManagementIndex load(NodeId server, String owner, boolean refresh) {
        long started = System.nanoTime();
        List<DiagramRef> systemDiagrams;
        try {
            systemDiagrams = cache.<List<InventoryItem>>get(
                    new Key(server, InventoryKind.DIAGRAM, InventoryCache.ALL), refresh,
                    () -> gateways.inventory(server).listDiagrams(owner))
                .value().stream()
                .filter(item -> item.type().equalsIgnoreCase(SYSTEM_DIAGRAM))
                .map(item -> new DiagramRef(item.name(), item.group()))
                .toList();
        } catch (ToolErrorException e) {
            return logged(server, started, new ManagementIndex(owner, List.of(), List.of(),
                List.of(new Unreadable(Unreadable.Kind.DIAGRAM_LIST, Optional.empty(),
                    Optional.empty(), Optional.empty(), e.error().code(),
                    message(e.error()))), Map.of(), clock.instant()));
        }
        List<ExternalSystem> externalSystems = new ArrayList<>();
        List<Unreadable> unreadable = new ArrayList<>();
        Map<DiagramRef, List<String>> elementNodeIds = new LinkedHashMap<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<DiagramDetail>> details = readAll(executor, systemDiagrams,
                sd -> gateways.inventory(server).diagramDetail(owner, sd.name()));
            List<Element> elements = new ArrayList<>();
            for (int i = 0; i < systemDiagrams.size(); i++) {
                DiagramRef sd = systemDiagrams.get(i);
                try {
                    // the element list's order, whatever order the reads finish in
                    List<ModuleRef> ext = await(details.get(i)).modules().stream()
                        .filter(node -> node.type().equals(EXTERNAL_SYSTEM))
                        .filter(node -> hasNodeId(server, sd, node))
                        .toList();
                    if (!ext.isEmpty()) {
                        elementNodeIds.put(sd, ext.stream().map(ModuleRef::nodeId).toList());
                    }
                    ext.forEach(node -> elements.add(new Element(sd, node)));
                } catch (ToolErrorException e) {
                    unreadable.add(new Unreadable(Unreadable.Kind.SYSTEM_DIAGRAM,
                        Optional.of(sd.name()), Optional.empty(), Optional.empty(),
                        e.error().code(), message(e.error())));
                }
            }
            List<Future<ModuleDetail>> modules = readAll(executor, elements,
                element -> gateways.modelDetails(server).module(element.systemDiagram().name(),
                    element.node().nodeId()));
            for (int i = 0; i < elements.size(); i++) {
                Element element = elements.get(i);
                try {
                    ExternalSystems.Result result = ExternalSystems.from(element.systemDiagram(),
                        element.node(), await(modules.get(i)));
                    result.warnings().forEach(warning -> LOG.warn("Management index of {}: {}",
                        server, LogText.loggable(warning)));
                    externalSystems.add(result.system());
                } catch (ToolErrorException e) {
                    unreadable.add(new Unreadable(Unreadable.Kind.ELEMENT,
                        Optional.of(element.node().name()), Optional.of(element.systemDiagram()),
                        Optional.of(element.node().nodeId()), e.error().code(),
                        message(e.error())));
                }
            }
        }
        return logged(server, started, new ManagementIndex(owner, systemDiagrams,
            externalSystems, unreadable, elementNodeIds, clock.instant()));
    }

    /**
     * Whether the element's node id is 1–10 digits; an element without one can be neither read
     * nor named in the index, so it is skipped with a warning that does not show the id.
     */
    private static boolean hasNodeId(NodeId server, DiagramRef systemDiagram, ModuleRef node) {
        if (ExternalSystem.NODE_ID.matcher(node.nodeId()).matches()) {
            return true;
        }
        LOG.warn("Management index of {}: element '{}' of system diagram '{}' has no valid node id"
            + " and was skipped", server, LogText.loggable(node.name()),
            LogText.loggable(systemDiagram.name()));
        return false;
    }

    /** Starts one read per item, at most {@value #CONCURRENCY} running at once. */
    private static <T, R> List<Future<R>> readAll(ExecutorService executor, List<T> items,
        Function<T, R> read) {
        Semaphore permits = new Semaphore(CONCURRENCY);
        return items.stream().map(item -> executor.submit(() -> {
            permits.acquire();
            try {
                return read.apply(item);
            } finally {
                permits.release();
            }
        })).toList();
    }

    /**
     * The read's value.
     *
     * @throws ToolErrorException its failure; {@code INTERNAL} for an unexpected one (its message
     *     is not taken), {@code TIMEOUT} if the load was interrupted
     */
    private static <R> R await(Future<R> read) {
        try {
            return read.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ToolErrorException tool) {
                throw tool;
            }
            throw new ToolErrorException(ToolError.of(ErrorCode.INTERNAL, "The read failed ("
                    + e.getCause().getClass().getSimpleName() + ")",
                "An unexpected error in the MCP server", "Retry with refresh: true"));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ToolErrorException(ToolError.of(ErrorCode.TIMEOUT,
                "The read was interrupted", "The load was stopped", "Retry in a moment"));
        }
    }

    private ManagementIndex logged(NodeId server, long started, ManagementIndex index) {
        LOG.debug("Management index of {} for owner {}: {} system diagrams, {} external systems,"
                + " {} unreadable, {} ms", server, LogText.loggable(index.owner()),
            index.systemDiagrams().size(), index.externalSystems().size(),
            index.unreadable().size(),
            Duration.ofNanos(System.nanoTime() - started).toMillis());
        return index;
    }

    private static Reason timeout(NodeId server, Duration budget) {
        return new Reason(ErrorCode.TIMEOUT, "The system diagrams of " + server
            + " were not read within " + Durations.human(budget)
            + "; the read goes on and fills the cache", "Retry in a moment");
    }

    /** The caller was interrupted: the call reached its deadline (as in PartnerService). */
    private static Reason stopped(NodeId server) {
        return new Reason(ErrorCode.TIMEOUT, "The wait for the system diagrams of " + server
            + " was stopped because the call reached its deadline; the read goes on and fills the"
            + " cache", "Retry in a moment");
    }

    private static Reason ownPropertiesTimeout(NodeId server, ModuleTarget target,
        Duration remaining) {
        return new Reason(ErrorCode.TIMEOUT, ResultLimiter.truncateMessage("The own properties of '"
            + target.name() + "' on " + server + " were not read within the remaining "
            + Durations.human(remaining) + " of the budget"), "Retry in a moment");
    }

    /** The caller was interrupted: the call reached its deadline (as {@link #stopped}). */
    private static Reason ownPropertiesStopped(NodeId server, ModuleTarget target) {
        return new Reason(ErrorCode.TIMEOUT, ResultLimiter.truncateMessage("The read of the own"
            + " properties of '" + target.name() + "' on " + server + " was stopped because the"
            + " call reached its deadline"), "Retry in a moment");
    }

    /** The error's code, message and next step; never its excerpt. */
    static Reason reason(ToolError error) {
        return new Reason(error.code(), message(error),
            ResultLimiter.truncateMessage(error.nextStep()));
    }

    private static String message(ToolError error) {
        return ResultLimiter.truncateMessage(error.message());
    }
}
