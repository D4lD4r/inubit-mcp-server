package de.dadecker.inubit.mcp.domain.model;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Declares per INUBIT version range whether each capability is supported, unverified or
 * unsupported (FR-003, research D-3, data-model.md → CapabilityMatrix).
 *
 * <p>A known version is looked up in the first entry whose range contains it; a version outside
 * every range and an unknown version use the declaration for unknown versions. A capability an
 * entry (or the unknown declaration) does not list is {@link SupportState#UNSUPPORTED}.
 * {@link SupportState#UNVERIFIED} is rejected for write capabilities (it means "runs with a
 * warning", which only reads may do); such a read runs with the adapters of the version's entry,
 * the 8.1 adapters for a version without own adapters and the StartCLI adapters on a CLI-only
 * version (feature 025, FR-030).
 *
 * <p>An entry may declare channels per capability that replace the capability's own
 * {@link Capability#channels()}, and may be {@code cliOnly}: the node is reached through StartCLI
 * only (feature 012, research D-3). It may carry a note per capability that the refusal uses,
 * e.g. "not yet verified" (feature 020, research D-6; feature 021: the server-log reads; feature
 * 024: the node tools).
 */
public final class CapabilityMatrix {

    /**
     * The states of one version range; capabilities not listed are unsupported. A capability
     * without declared {@code channels} uses its own channels.
     *
     * @param ownClientOnly StartCLI on this range uses only a client of its own: node or group
     *     {@code cli.home} or the range's {@code defaults.cliClients} entry, never the
     *     version-less {@code defaults.cliHome} (feature 025, FR-029)
     */
    public record Entry(VersionRange range, Map<Capability, SupportState> states,
        Map<Capability, Set<Channel>> channels, boolean cliOnly, Map<Capability, String> notes,
        PatchDepth patchDepth, boolean ownClientOnly) {

        public Entry {
            Objects.requireNonNull(range, "range");
            states = checked(states);
            Map<Capability, Set<Channel>> copy = new EnumMap<>(Capability.class);
            channels.forEach((capability, declared) -> copy.put(capability, Set.copyOf(declared)));
            channels = Map.copyOf(copy);
            notes = Map.copyOf(notes);
            Objects.requireNonNull(patchDepth, "patchDepth");
        }

        /** An entry that may use the version-less {@code defaults.cliHome}. */
        public Entry(VersionRange range, Map<Capability, SupportState> states,
            Map<Capability, Set<Channel>> channels, boolean cliOnly, Map<Capability, String> notes,
            PatchDepth patchDepth) {
            this(range, states, channels, cliOnly, notes, patchDepth, false);
        }

        /** An entry whose patch comparison uses major.minor.patch ({@link PatchDepth#THREE}). */
        public Entry(VersionRange range, Map<Capability, SupportState> states,
            Map<Capability, Set<Channel>> channels, boolean cliOnly, Map<Capability, String> notes) {
            this(range, states, channels, cliOnly, notes, PatchDepth.THREE);
        }

        /** An entry without notes. */
        public Entry(VersionRange range, Map<Capability, SupportState> states,
            Map<Capability, Set<Channel>> channels, boolean cliOnly) {
            this(range, states, channels, cliOnly, Map.of());
        }

        /** An entry without declared channels that is not CLI-only. */
        public Entry(VersionRange range, Map<Capability, SupportState> states) {
            this(range, states, Map.of(), false);
        }
    }

    private static final Map<Capability, SupportState> ALL_SUPPORTED = all(SupportState.SUPPORTED);

    /** Reads run with a warning, writes are refused. */
    private static final Map<Capability, SupportState> READS_UNVERIFIED = readsUnverified();

    /**
     * 6.1: StartCLI only. A capability becomes {@code SUPPORTED} only together with its recorded
     * fixtures (FR-005, research D-15). Feature 025 (FR-036): monitoring and process diagnosis are
     * unverified, backed by the fixtures reconstructed from the 6.1 vendor documentation: they run
     * through StartCLI with the warning; partner management and everything else is refused.
     */
    private static final Entry V6_1 = new Entry(new VersionRange(6, 1, 6, 1),
        Map.of(Capability.MONITORING, SupportState.UNVERIFIED,
            Capability.PROCESS_DIAGNOSIS, SupportState.UNVERIFIED,
            Capability.PARTNER_MANAGEMENT, SupportState.UNSUPPORTED),
        Map.of(Capability.MONITORING, Set.of(Channel.CLI),
            Capability.PROCESS_DIAGNOSIS, Set.of(Channel.CLI)),
        true);

    /**
     * Feature 025: 7.4 is StartCLI only (FR-006, research D-4). Monitoring and process diagnosis
     * are unverified without a note, backed by the reconstructed 7.4 fixtures and the recorded
     * help (FR-030): they run through StartCLI with the warning, never with the 8.1 adapters;
     * every other capability is refused with the note "not yet verified". StartCLI uses only a 7.4
     * client of its own, never the version-less {@code defaults.cliHome} (FR-029). The
     * client/server patch comparison uses the fourth part (FR-003, research D-3).
     */
    private static final Entry V7_4 = new Entry(new VersionRange(7, 4, 7, 4),
        Map.of(Capability.MONITORING, SupportState.UNVERIFIED,
            Capability.PROCESS_DIAGNOSIS, SupportState.UNVERIFIED),
        Map.of(Capability.MONITORING, Set.of(Channel.CLI),
            Capability.PROCESS_DIAGNOSIS, Set.of(Channel.CLI)),
        true, notYetVerified(EnumSet.complementOf(
            EnumSet.of(Capability.MONITORING, Capability.PROCESS_DIAGNOSIS))),
        PatchDepth.FOUR, true);

    /**
     * Feature 024 (FR-005, research D-4, D-27): the node tools refused on 8.1 with the note "not
     * yet verified"; the commit that adds the recording of one removes it here. Feature 022 (D-2,
     * D-26): so is managing tags (US4), whose active-tag actions the recordings of T055 did not
     * verify (research D-18); operating the server left the set with its recordings (T054) and
     * contract tests (T066); the run-time data transfer (US5) left it with its recordings (T069)
     * and contract tests (T074).
     */
    private static final Set<Capability> V8_1_NOT_YET_VERIFIED = Set.of(Capability.IO_LOG_READ,
        Capability.TAG_ADMINISTRATION);

    /**
     * Feature 024: the same for 9.0. Feature 026 (research D-2): checking module management until
     * a 9.0 recording of an {@code sdExtSystem} module detail exists.
     */
    private static final Set<Capability> V9_0_NOT_YET_VERIFIED = Set.of(Capability.IO_LOG_READ,
        Capability.SERVER_OPERATION, Capability.TAG_ADMINISTRATION, Capability.RUNTIME_TRANSFER,
        Capability.MODULE_MANAGEMENT);

    /**
     * 8.1: everything; the server-log reads of feature 021 since their recordings (trace log T033,
     * web service log T046), reading the server settings of feature 022 since its recordings
     * (T014, contract tests T025), reading the users of feature 022 since its recordings (T028,
     * contract tests T037), reading the model details of feature 022 since its recordings (T039,
     * contract tests T046); of the node tools of feature 024 the cluster's node list, the node
     * configuration and the temporary log levels since their recordings (T025, T038, T058), the
     * I/O log not yet verified; operating the server (feature 022, US4) since its recordings
     * (T054, contract tests T066), the run-time data transfer (US5) since its recordings (T069,
     * contract tests T074), managing tags (US4) not yet verified; checking module management
     * (feature 026, research D-2) by owner decision on the recorded 8.1 contracts of its
     * endpoints.
     */
    private static final Entry V8_1 = new Entry(new VersionRange(8, 1, 8, 1),
        unsupported(ALL_SUPPORTED, V8_1_NOT_YET_VERIFIED), Map.of(), false,
        notYetVerified(V8_1_NOT_YET_VERIFIED));

    /**
     * 9.0: everything as on 8.1 except partner management, which runs with a warning until recorded
     * 9.0 responses are under contract test (feature 018, FR-016, research D-7); reading Queue
     * Manager entries included since its recorded 9.0 error entry (feature 020, FR-019, research
     * D-20); the server-log reads of feature 021 since their recordings (trace log T051, web
     * service log T052); reading the server settings, the users and the model details of feature
     * 022 since their recordings (T024, T028b, T039a; contract tests T026, T037a, T046a); of the
     * node tools of feature 024 the cluster's node list, the node configuration and the temporary
     * log levels since their recordings (T062, T064, T065), the I/O log not yet verified;
     * operating the server and managing tags (feature 022, US4), the run-time data transfer (US5)
     * and checking module management (feature 026) not yet verified.
     */
    private static final Entry V9_0 = new Entry(new VersionRange(9, 0, 9, 0),
        unsupported(with(ALL_SUPPORTED, Capability.PARTNER_MANAGEMENT, SupportState.UNVERIFIED),
            V9_0_NOT_YET_VERIFIED),
        Map.of(), false, notYetVerified(V9_0_NOT_YET_VERIFIED));

    /**
     * Unknown versions: reading Queue Manager entries, the server logs, the server settings, the
     * users and the model details (feature 022: the coverage gate knows 8.1 and 9.0 only), the
     * node tools and checking module management (feature 026) is refused, not run with a warning.
     */
    private static final CapabilityMatrix PRODUCTION = new CapabilityMatrix(
        List.of(V6_1, V7_4, V8_1, V9_0),
        unsupported(READS_UNVERIFIED, Set.of(Capability.QUEUE_ENTRY_READ,
            Capability.TRACE_LOG_READ, Capability.WEBSERVICE_LOG_READ,
            Capability.SERVER_SETTINGS, Capability.USER_DIRECTORY, Capability.MODEL_DETAILS,
            Capability.CLUSTER_NODES_READ, Capability.IO_LOG_READ, Capability.NODE_CONFIG_READ,
            Capability.LOG_LEVEL_WRITE, Capability.MODULE_MANAGEMENT)));

    /**
     * The version lines whose stored secret forms are verified as comparable across servers, so
     * that equal fingerprints mean equal values (feature 018, FR-012a, research D-5): 8.1 only.
     */
    public static final Set<MajorMinor> COMPARABLE_SECRET_LINES = Set.of(new MajorMinor(8, 1));

    private final List<Entry> entries;
    private final Map<Capability, SupportState> unknown;

    /**
     * A declaration other than {@link #production()} (e.g. a fictitious range in tests, US3).
     *
     * @param entries ordered; the first entry containing a version decides
     * @param unknown the states for unknown versions and known versions outside every range
     */
    public CapabilityMatrix(List<Entry> entries, Map<Capability, SupportState> unknown) {
        this.entries = List.copyOf(entries);
        this.unknown = checked(unknown);
    }

    /**
     * The production declaration of research D-3: 6.1.x CLI-only with monitoring and process
     * diagnosis unverified (feature 025, FR-036) and every other capability unsupported; 8.1.x
     * and (feature 017, research D-9) 9.0.x all supported, except partner management on 9.0.x,
     * which is unverified (feature 018); any other known version and unknown versions: reads
     * unverified, writes unsupported. Feature 020 (research D-6, D-20): reading Queue Manager
     * entries is supported on 8.1 and 9.0, on any other and on unknown versions
     * unsupported. Feature 021 (research D-6): downloading the trace log and the web service log
     * is supported on 8.1 (T033, T046) and 9.0 (T051, T052), on any other and on unknown versions
     * unsupported. Feature 022 (research D-1): reading the server settings is supported on 8.1
     * and 9.0 since their contract tests (T025, T026), and unsupported on every other and on
     * unknown versions; reading the users (US2) is supported on 8.1 and 9.0 since their contract
     * tests (T037, T037a), and unsupported on every other and on unknown versions; reading the
     * model details (US3) is supported on 8.1 and 9.0 since their contract tests (T046, T046a),
     * and unsupported on every other and on unknown versions. Feature 024 (research D-4): of the
     * node tools, reading the cluster's node list and the node configuration and changing
     * temporary log levels is supported on 8.1 and 9.0 (T025, T062; T038, T064; T058, T065);
     * reading the I/O log on 8.1 and 9.0 is unsupported with the note "not yet verified", as on
     * any other and on unknown versions (without the note). Feature 022 (US4): operating the
     * server, managing tags and (US5) transferring run-time data likewise. Feature 026 (research
     * D-2): checking module management is supported on 8.1, unsupported with the note "not yet
     * verified" on 9.0, and unsupported on every other and on unknown versions. Feature 025
     * (FR-006, FR-030, research D-3, D-4): 7.4.x
     * CLI-only with monitoring and process diagnosis unverified on StartCLI, every other capability
     * unsupported with the note "not yet verified" (as a CLI-only entry no line of
     * {@link #lines}), only its own StartCLI client (FR-029), and the fourth version part in the
     * client/server patch comparison; every other range compares three parts.
     */
    public static CapabilityMatrix production() {
        return PRODUCTION;
    }

    /** The state of {@code capability} on {@code version}; empty means the version is unknown. */
    public SupportState state(Optional<InubitVersion> version, Capability capability) {
        Map<Capability, SupportState> states = entry(version).map(Entry::states).orElse(unknown);
        return states.getOrDefault(Objects.requireNonNull(capability, "capability"),
            SupportState.UNSUPPORTED);
    }

    /**
     * The channels {@code capability} uses on {@code version}: the entry's declaration, else the
     * capability's own channels (also for unknown versions).
     */
    public Set<Channel> channels(Optional<InubitVersion> version, Capability capability) {
        Objects.requireNonNull(capability, "capability");
        return entry(version).map(Entry::channels)
            .map(declared -> declared.get(capability))
            .orElse(capability.channels());
    }

    /**
     * The note of the entry containing {@code version} for {@code capability}, e.g. "not yet
     * verified"; empty for an unknown version and a version outside every range.
     */
    public Optional<String> note(Optional<InubitVersion> version, Capability capability) {
        Objects.requireNonNull(capability, "capability");
        return entry(version).map(e -> e.notes().get(capability));
    }

    /**
     * How many version parts the client/server patch comparison uses on {@code version}
     * (feature 025, FR-003): the entry's depth; {@link PatchDepth#THREE} for an unknown version
     * and a version outside every range.
     */
    public PatchDepth patchDepth(Optional<InubitVersion> version) {
        return entry(version).map(Entry::patchDepth).orElse(PatchDepth.THREE);
    }

    /**
     * {@code client} against {@code server} with the patch depth of {@code server}: the one entry
     * point for client/server patch comparisons (feature 025, research D-3).
     */
    public ClientVersion.Comparison comparePatch(ClientVersion client,
        Optional<InubitVersion> server) {
        return client.compare(server, patchDepth(server));
    }

    /**
     * Whether StartCLI on {@code version} uses only a client of its own, never the version-less
     * {@code defaults.cliHome} (feature 025, FR-029); false for an unknown version and a version
     * outside every range.
     */
    public boolean ownClientOnly(Optional<InubitVersion> version) {
        return entry(version).map(Entry::ownClientOnly).orElse(false);
    }

    /** The version lines reached through StartCLI only, in declaration order: "6.1", "7.4". */
    public List<String> cliOnlyLines() {
        return entries.stream().filter(Entry::cliOnly).map(e -> line(e.range())).toList();
    }

    /**
     * Whether the entry containing {@code version} carries a note on every capability: the line is
     * recognised, but nothing is verified on it yet (feature 025: 7.4 before monitoring and
     * process diagnosis became unverified; no production entry since); false for an unknown
     * version and a version outside every range.
     */
    public boolean allNotYetVerified(Optional<InubitVersion> version) {
        return entry(version).map(CapabilityMatrix::allNoted).orElse(false);
    }

    /**
     * The version lines that declare {@code capability} {@code SUPPORTED} or carry a note for it
     * (supported once verified), in declaration order: "8.1", or "7.8–7.9" for a wider range. The
     * notes of a CLI-only entry do not count: such a line is out of scope for the noted capability
     * (feature 025, research D-4, FR-035: 7.4).
     */
    public List<String> lines(Capability capability) {
        Objects.requireNonNull(capability, "capability");
        return entries.stream()
            .filter(e -> e.states().get(capability) == SupportState.SUPPORTED
                || e.notes().containsKey(capability) && !e.cliOnly())
            .map(e -> line(e.range()))
            .toList();
    }

    /**
     * Whether some version may run {@code capability}: a range or the declaration for unknown
     * versions does not declare it unsupported (feature 021: what a node whose version is not
     * known yet may turn out to run).
     */
    public boolean possiblySupported(Capability capability) {
        Objects.requireNonNull(capability, "capability");
        return Stream.concat(entries.stream().map(Entry::states), Stream.of(unknown))
            .anyMatch(states -> states.getOrDefault(capability, SupportState.UNSUPPORTED)
                != SupportState.UNSUPPORTED);
    }

    /** Whether {@code version} is reached through StartCLI only; an unknown version is not. */
    public boolean isCliOnly(Optional<InubitVersion> version) {
        return entry(version).map(Entry::cliOnly).orElse(false);
    }

    /**
     * The state of {@code capability} on a configured version line ({@code V8_1} = 8 and 1,
     * {@code V9_X} = 9 without minor). A line without minor gives no major.minor and is looked up
     * as an unknown version (FR-014a).
     */
    public SupportState stateOfLine(int major, OptionalInt minor, Capability capability) {
        Optional<InubitVersion> version = minor.isPresent()
            ? Optional.of(new InubitVersion(major, minor.getAsInt(), OptionalInt.empty(),
                major + "." + minor.getAsInt()))
            : Optional.empty();
        return state(version, capability);
    }

    /**
     * Whether an entry's range contains {@code version}; a version that only falls back to the
     * declaration for unknown versions is not declared (feature 017).
     */
    public boolean declares(MajorMinor version) {
        return entry(Optional.of(new InubitVersion(version.major(), version.minor(),
            OptionalInt.empty(), version.text()))).isPresent();
    }

    private Optional<Entry> entry(Optional<InubitVersion> version) {
        return version.flatMap(
            v -> entries.stream().filter(e -> e.range().contains(v)).findFirst());
    }

    private static boolean allNoted(Entry entry) {
        return entry.notes().size() == Capability.values().length;
    }

    private static String line(VersionRange range) {
        String from = range.fromMajor() + "." + range.fromMinor();
        String to = range.toMajor() + "." + range.toMinor();
        return from.equals(to) ? from : from + "–" + to;
    }

    private static Map<Capability, SupportState> with(Map<Capability, SupportState> states,
        Capability capability, SupportState state) {
        Map<Capability, SupportState> copy = new EnumMap<>(states);
        copy.put(capability, state);
        return copy;
    }

    private static Map<Capability, SupportState> unsupported(
        Map<Capability, SupportState> states, Set<Capability> capabilities) {
        Map<Capability, SupportState> copy = new EnumMap<>(states);
        capabilities.forEach(capability -> copy.put(capability, SupportState.UNSUPPORTED));
        return copy;
    }

    private static Map<Capability, String> notYetVerified(Set<Capability> capabilities) {
        Map<Capability, String> notes = new EnumMap<>(Capability.class);
        capabilities.forEach(capability -> notes.put(capability, "not yet verified"));
        return notes;
    }

    private static Map<Capability, SupportState> checked(Map<Capability, SupportState> states) {
        states.forEach((capability, state) -> {
            if (capability.kind() == Capability.Kind.WRITE && state == SupportState.UNVERIFIED) {
                throw new IllegalArgumentException(
                    "UNVERIFIED is only allowed for read capabilities, not " + capability);
            }
        });
        return Map.copyOf(states);
    }

    private static Map<Capability, SupportState> all(SupportState state) {
        Map<Capability, SupportState> states = new EnumMap<>(Capability.class);
        for (Capability capability : Capability.values()) {
            states.put(capability, state);
        }
        return states;
    }

    private static Map<Capability, SupportState> readsUnverified() {
        Map<Capability, SupportState> states = new EnumMap<>(Capability.class);
        for (Capability capability : Capability.values()) {
            states.put(capability, capability.kind() == Capability.Kind.READ
                ? SupportState.UNVERIFIED : SupportState.UNSUPPORTED);
        }
        return states;
    }
}
