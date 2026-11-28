package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import de.dadecker.inubit.mcp.domain.model.ConnectorFlags;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InventoryItem;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail.Property;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.management.Difference;
import de.dadecker.inubit.mcp.domain.model.management.ExternalSystem;
import de.dadecker.inubit.mcp.domain.model.management.ManagementIndex;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection.Status;
import de.dadecker.inubit.mcp.domain.model.management.ManagingElement;
import de.dadecker.inubit.mcp.domain.model.management.Reason;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable.Kind;
import de.dadecker.inubit.mcp.domain.model.partner.DiagramRef;
import de.dadecker.inubit.mcp.domain.port.InventoryPort.ModuleEntry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * T007: the pure matching of a module against the management index (research D-3, D-13) and the
 * comparison of its own properties with the central settings (research D-6).
 */
class ManagementMatcherTest {

    private static final Instant AT = Instant.parse("2026-11-28T08:00:00Z");
    private static final NodeId NODE = NodeId.of("test", "node1");
    private static final DiagramRef SD_A = new DiagramRef("SD-HTTP", "GRP-CONNECT");
    private static final DiagramRef SD_B = new DiagramRef("SD-FTP", "GRP-CONNECT");
    private static final String MODULE = "Demo-HTTP-Out-A";
    private static final String HTTP = "HTTP Connector";
    private static final String NOT_ATTRIBUTED = "cannot be attributed to a single module";
    private static final String MORE_THAN_ONCE = "managed more than once";
    private static final String TYPE_MISMATCH = "type does not match";
    private static final String INCOMPLETE = "incomplete: further management cannot be ruled out";
    private static final String NO_MODULE_LIST = "module list not loaded; names are not checked "
        + "for duplicates (a get_inventory_item or list_inventory call with kind: MODULE loads it)";
    private static final String DIAGRAM_NEXT_STEP =
        "check the system diagram with get_inventory_item, then retry with refresh: true";
    private static final String DIAGRAM_LIST_NEXT_STEP =
        "check get_health and list_inventory with type: systemdiagram, then retry";

    private static final List<Property> CENTRAL_SETTINGS = List.of(
        Property.shown("ServerName", "String", "https://central.example.test", false),
        Property.shown("Login", "String", "", false),
        Property.masked("Password", "Password"));

    private static ExternalSystem system(DiagramRef sd, String element, String nodeId,
        Optional<String> type, List<Property> settings, String... linked) {
        return new ExternalSystem(sd, element, nodeId, type, settings, List.of(linked));
    }

    private static ExternalSystem central(DiagramRef sd, String nodeId, String... linked) {
        return system(sd, "Central-Backend", nodeId, Optional.of(HTTP), CENTRAL_SETTINGS, linked);
    }

    private static ManagementIndex index(List<DiagramRef> diagrams, List<ExternalSystem> systems,
        List<Unreadable> unreadable) {
        Map<DiagramRef, List<String>> order = new LinkedHashMap<>();
        systems.forEach(system -> order.computeIfAbsent(system.systemDiagram(),
            sd -> new ArrayList<>()).add(system.nodeId()));
        unreadable.stream().filter(item -> item.kind() == Kind.ELEMENT)
            .forEach(item -> order.computeIfAbsent(item.systemDiagram().orElseThrow(),
                sd -> new ArrayList<>()).add(item.nodeId().orElseThrow()));
        return new ManagementIndex("OWNERS", diagrams, systems, unreadable, order, AT);
    }

    private static ModuleEntry entry(String name, String pluginType) {
        return new ModuleEntry(InventoryItem.module(NODE, name, pluginType, pluginType, "OWNERS",
            Optional.empty(), Optional.empty()), Optional.empty(), Optional.empty(),
            new ConnectorFlags(false, true, false), Optional.empty());
    }

    /** A target whose own properties must not be read by the matcher. */
    private static ModuleTarget target(String pluginType, List<ModuleEntry> sameName) {
        return new ModuleTarget(MODULE, Optional.ofNullable(pluginType), Optional.of(sameName),
            () -> {
                throw new AssertionError("the matcher must not read the own properties");
            });
    }

    private static ModuleTarget single(String pluginType) {
        return target(pluginType, List.of(entry(MODULE, pluginType == null ? HTTP : pluginType)));
    }

    private static Unreadable unreadableDiagram(DiagramRef sd) {
        return new Unreadable(Kind.SYSTEM_DIAGRAM, Optional.of(sd.name()), Optional.empty(),
            Optional.empty(), ErrorCode.TIMEOUT, "read timed out");
    }

    private static Unreadable unreadableElement(DiagramRef sd, String nodeId) {
        return new Unreadable(Kind.ELEMENT, Optional.of("Broken-Backend"), Optional.of(sd),
            Optional.of(nodeId), ErrorCode.UNEXPECTED_RESPONSE, "no node");
    }

    private static Unreadable unreadableDiagramList() {
        return new Unreadable(Kind.DIAGRAM_LIST, Optional.empty(), Optional.empty(),
            Optional.empty(), ErrorCode.UNREACHABLE, "connection refused");
    }

    @Test
    void aModuleLinkedByOneElementIsManagedWithTheElementAndItsSettingsInOrder() {
        ManagementSection section = ManagementMatcher.match(
            index(List.of(SD_A), List.of(central(SD_A, "201", "Other", MODULE)), List.of()),
            single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.complete()).isTrue();
        assertThat(section.owner()).contains("OWNERS");
        assertThat(section.collectedAt()).contains(AT);
        assertThat(section.systemDiagramsChecked()).isEqualTo(1);
        assertThat(section.systemDiagramsNotRead()).isZero();
        assertThat(section.firstNotRead()).isEmpty();
        assertThat(section.reason()).isEmpty();
        assertThat(section.warnings()).isEmpty();
        assertThat(section.truncated()).isFalse();
        assertThat(section.elements()).containsExactly(new ManagingElement(SD_A,
            "Central-Backend", Optional.of(HTTP), CENTRAL_SETTINGS, List.of(), Optional.empty()));
    }

    @Test
    void theNameMatchIsExactCaseSensitiveAndNotTrimmed() {
        ManagementIndex index = index(List.of(SD_A),
            List.of(central(SD_A, "201", "demo-http-out-a", MODULE + " ")), List.of());

        assertThat(ManagementMatcher.match(index, single(HTTP), List.of()).status())
            .isEqualTo(Status.NOT_MANAGED);
    }

    @Test
    void aDifferingNonSecretSettingIsListedWithBothValues() {
        ManagementSection matched = ManagementMatcher.match(
            index(List.of(SD_A), List.of(central(SD_A, "201", MODULE)), List.of()),
            single(HTTP), List.of());

        ManagementSection compared = ManagementMatcher.compare(matched, OwnProperties.of(List.of(
            Property.shown("ServerName", "String", "http://localhost:8000/dummy", false),
            Property.shown("Login", "String", "", false),
            Property.masked("Password", "Password"),
            Property.shown("Timeout", "String", "30", false))));

        assertThat(compared.elements()).singleElement().satisfies(element -> {
            assertThat(element.differing()).containsExactly(new Difference("ServerName",
                "https://central.example.test", "http://localhost:8000/dummy"));
            assertThat(element.comparisonUnavailable()).isEmpty();
            assertThat(element.settings()).isEqualTo(CENTRAL_SETTINGS);
        });
        assertThat(compared.status()).isEqualTo(Status.MANAGED);
        assertThat(compared.warnings()).isEqualTo(matched.warnings());
    }

    @Test
    void aModuleThatNoElementLinksIsNotManagedAndNamesTheDiagramsChecked() {
        ManagementSection section = ManagementMatcher.match(index(List.of(SD_A, SD_B),
            List.of(central(SD_A, "201", "Other"), central(SD_B, "301", "Another")), List.of()),
            single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.NOT_MANAGED);
        assertThat(section.complete()).isTrue();
        assertThat(section.systemDiagramsChecked()).isEqualTo(2);
        assertThat(section.elements()).isEmpty();
        assertThat(section.reason()).isEmpty();
        assertThat(section.firstNotRead()).isEmpty();
        assertThat(section.warnings()).isEmpty();
    }

    @Test
    void anOwnerWithoutSystemDiagramsGivesNotManagedWithZeroChecked() {
        ManagementSection section = ManagementMatcher.match(
            index(List.of(), List.of(), List.of()), single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.NOT_MANAGED);
        assertThat(section.complete()).isTrue();
        assertThat(section.systemDiagramsChecked()).isZero();
    }

    @Test
    void anElementWithoutResourcesLinkedManagesNoModule() {
        ExternalSystem noLinks = system(SD_A, "Central-Backend", "201", Optional.of(HTTP),
            CENTRAL_SETTINGS);

        ManagementSection section = ManagementMatcher.match(
            index(List.of(SD_A), List.of(noLinks), List.of()), single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.NOT_MANAGED);
    }

    @Test
    void aModuleLinkedByTwoElementsListsBothAndWarnsManagedMoreThanOnce() {
        ManagementSection section = ManagementMatcher.match(index(List.of(SD_A, SD_B),
            List.of(central(SD_A, "201", MODULE), central(SD_B, "301", MODULE)), List.of()),
            single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.elements()).extracting(ManagingElement::systemDiagram)
            .containsExactly(SD_A, SD_B);
        assertThat(section.warnings()).containsExactly(MORE_THAN_ONCE);
    }

    @Test
    void aLinkFoundInAnIncompleteIndexIsManagedButIncomplete() {
        Unreadable notRead = unreadableDiagram(SD_B);
        ManagementSection section = ManagementMatcher.match(index(List.of(SD_A, SD_B),
            List.of(central(SD_A, "201", MODULE)), List.of(notRead)), single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.complete()).isFalse();
        assertThat(section.collectedAt()).contains(AT);
        assertThat(section.firstNotRead()).contains(notRead);
        assertThat(section.systemDiagramsNotRead()).isEqualTo(1);
        assertThat(section.systemDiagramsChecked()).isEqualTo(1);
        assertThat(section.warnings()).containsExactly(INCOMPLETE);
        assertThat(section.reason()).isEmpty();
    }

    @Test
    void noLinkInAnIncompleteIndexIsUnknownWithTheFirstNotReadItem() {
        Unreadable notRead = unreadableDiagram(SD_B);
        ManagementSection section = ManagementMatcher.match(index(List.of(SD_A, SD_B),
            List.of(central(SD_A, "201", "Other")), List.of(notRead)), single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.complete()).isFalse();
        assertThat(section.owner()).contains("OWNERS");
        assertThat(section.collectedAt()).contains(AT);
        assertThat(section.firstNotRead()).contains(notRead);
        assertThat(section.systemDiagramsChecked()).isEqualTo(1);
        assertThat(section.systemDiagramsNotRead()).isEqualTo(1);
        assertThat(section.elements()).isEmpty();
        assertThat(section.warnings()).isEmpty();
        assertThat(section.reason()).contains(
            new Reason(ErrorCode.TIMEOUT, "read timed out", DIAGRAM_NEXT_STEP));
    }

    @Test
    void anUnreadableElementGivesTheSystemDiagramNextStep() {
        Unreadable notRead = unreadableElement(SD_A, "202");
        ManagementSection section = ManagementMatcher.match(index(List.of(SD_A),
            List.of(central(SD_A, "201", "Other")), List.of(notRead)), single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.firstNotRead()).contains(notRead);
        assertThat(section.systemDiagramsChecked()).isZero();
        assertThat(section.systemDiagramsNotRead()).isEqualTo(1);
        assertThat(section.reason()).contains(
            new Reason(ErrorCode.UNEXPECTED_RESPONSE, "no node", DIAGRAM_NEXT_STEP));
    }

    @Test
    void aFailedDiagramListIsUnknownWithZeroCheckedAndTheDiagramListNextStep() {
        Unreadable notRead = unreadableDiagramList();
        ManagementSection section = ManagementMatcher.match(
            index(List.of(), List.of(), List.of(notRead)), single(HTTP), List.of());

        assertThat(section.status()).isEqualTo(Status.UNKNOWN);
        assertThat(section.complete()).isFalse();
        assertThat(section.systemDiagramsChecked()).isZero();
        assertThat(section.systemDiagramsNotRead()).isZero();
        assertThat(section.firstNotRead()).contains(notRead);
        assertThat(section.reason()).contains(
            new Reason(ErrorCode.UNREACHABLE, "connection refused", DIAGRAM_LIST_NEXT_STEP));
    }

    @Test
    void sharedNameWithOneModuleOfTheElementTypeLinksOnlyThatModule() {
        List<ModuleEntry> sameName = List.of(entry(MODULE, "http connector"),
            entry(MODULE, "FTP Connector"));
        ManagementIndex index = index(List.of(SD_A), List.of(central(SD_A, "201", MODULE)),
            List.of());

        ManagementSection matching = ManagementMatcher.match(index,
            target("http connector", sameName), List.of());
        ManagementSection other = ManagementMatcher.match(index,
            target("FTP Connector", sameName), List.of());

        assertThat(matching.status()).isEqualTo(Status.MANAGED);
        assertThat(matching.warnings()).isEmpty();
        assertThat(other.status()).isEqualTo(Status.NOT_MANAGED);
        assertThat(other.warnings()).isEmpty();
    }

    @Test
    void sharedNameWithBothModulesOfTheElementTypeLinksBothWithAWarning() {
        List<ModuleEntry> sameName = List.of(entry(MODULE, HTTP), entry(MODULE, HTTP));
        ManagementIndex index = index(List.of(SD_A), List.of(central(SD_A, "201", MODULE)),
            List.of());

        ManagementSection section = ManagementMatcher.match(index, target(HTTP, sameName),
            List.of());

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.warnings()).containsExactly(NOT_ATTRIBUTED);
    }

    @Test
    void sharedNameWithNoModuleOfTheElementTypeLinksEveryModuleWithAWarning() {
        List<ModuleEntry> sameName = List.of(entry(MODULE, "FTP Connector"),
            entry(MODULE, "Mail Connector"));
        ManagementIndex index = index(List.of(SD_A), List.of(central(SD_A, "201", MODULE)),
            List.of());

        for (ModuleTarget target : List.of(target("FTP Connector", sameName),
            target("Mail Connector", sameName))) {
            ManagementSection section = ManagementMatcher.match(index, target, List.of());
            assertThat(section.status()).isEqualTo(Status.MANAGED);
            assertThat(section.warnings()).containsExactly(NOT_ATTRIBUTED);
        }
    }

    @Test
    void sharedNameWithAnElementWithoutTypeLinksEveryModuleWithAWarning() {
        List<ModuleEntry> sameName = List.of(entry(MODULE, HTTP), entry(MODULE, "FTP Connector"));
        ExternalSystem untyped = system(SD_A, "Central-Backend", "201", Optional.empty(),
            CENTRAL_SETTINGS, MODULE);

        ManagementSection section = ManagementMatcher.match(
            index(List.of(SD_A), List.of(untyped), List.of()), target("FTP Connector", sameName),
            List.of());

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.warnings()).containsExactly(NOT_ATTRIBUTED);
    }

    @Test
    void aSingleModuleOfAnotherKnownTypeIsManagedWithATypeMismatchWarning() {
        ManagementIndex index = index(List.of(SD_A), List.of(central(SD_A, "201", MODULE)),
            List.of());

        ManagementSection mismatch = ManagementMatcher.match(index, single("FTP Connector"),
            List.of());
        ManagementSection unknownType = ManagementMatcher.match(index, single(null), List.of());
        ManagementSection otherCase = ManagementMatcher.match(index, single("HTTP CONNECTOR"),
            List.of());

        assertThat(mismatch.status()).isEqualTo(Status.MANAGED);
        assertThat(mismatch.warnings()).containsExactly(TYPE_MISMATCH);
        assertThat(unknownType.warnings()).isEmpty();
        assertThat(otherCase.warnings()).isEmpty();
    }

    @Test
    void withoutAModuleListEveryModuleOfTheNameIsLinkedWithTheModuleListWarning() {
        ModuleTarget noList = new ModuleTarget(MODULE, Optional.empty(), Optional.empty(),
            () -> {
                throw new AssertionError("the matcher must not read the own properties");
            });

        ManagementSection section = ManagementMatcher.match(
            index(List.of(SD_A), List.of(central(SD_A, "201", MODULE)), List.of()), noList,
            List.of());

        assertThat(section.status()).isEqualTo(Status.MANAGED);
        assertThat(section.warnings()).containsExactly(NO_MODULE_LIST);
    }

    @Test
    void theGateWarningsComeAfterTheWarningsOfTheCheck() {
        List<String> gate = List.of("gate warning");

        ManagementSection managed = ManagementMatcher.match(index(List.of(SD_A, SD_B),
            List.of(central(SD_A, "201", MODULE), central(SD_B, "301", MODULE)), List.of()),
            single(HTTP), gate);
        ManagementSection notManaged = ManagementMatcher.match(
            index(List.of(), List.of(), List.of()), single(HTTP), gate);
        ManagementSection unknown = ManagementMatcher.match(
            index(List.of(), List.of(), List.of(unreadableDiagramList())), single(HTTP), gate);

        assertThat(managed.warnings()).containsExactly(MORE_THAN_ONCE, "gate warning");
        assertThat(notManaged.warnings()).containsExactly("gate warning");
        assertThat(unknown.warnings()).containsExactly("gate warning");
    }

    @Test
    void moreThanTenElementsAreCutAndMarkedTruncated() {
        List<ExternalSystem> systems = new ArrayList<>();
        for (int i = 0; i < ManagementSection.MAX_ELEMENTS + 2; i++) {
            systems.add(system(SD_A, "Backend-" + i, String.valueOf(200 + i), Optional.of(HTTP),
                List.of(), MODULE));
        }

        ManagementSection section = ManagementMatcher.match(
            index(List.of(SD_A), systems, List.of()), single(HTTP), List.of());

        assertThat(section.elements()).hasSize(ManagementSection.MAX_ELEMENTS);
        assertThat(section.elements().getFirst().element()).isEqualTo("Backend-0");
        assertThat(section.truncated()).isTrue();
        assertThat(section.warnings()).containsExactly(MORE_THAN_ONCE);
    }

    @Test
    void aMaskedSettingsContainerIsShownMaskedAndNotCompared() {
        List<Property> masked = List.of(Property.masked("ResourceSettings", "Map"));
        ExternalSystem element = system(SD_A, "Central-Backend", "201", Optional.of(HTTP), masked,
            MODULE);

        ManagementSection matched = ManagementMatcher.match(
            index(List.of(SD_A), List.of(element), List.of()), single(HTTP), List.of());
        ManagementSection compared = ManagementMatcher.compare(matched, OwnProperties.of(
            List.of(Property.shown("ResourceSettings", "String", "plain", false))));

        assertThat(compared.status()).isEqualTo(Status.MANAGED);
        assertThat(compared.elements()).singleElement().satisfies(managing -> {
            assertThat(managing.settings()).isEqualTo(masked);
            assertThat(managing.differing()).isEmpty();
        });
    }

    @Test
    void secretSettingsThatDifferAreNotCompared() {
        List<Property> settings = List.of(
            Property.masked("Password", "Password"),
            Property.shown("Url", "String", "https://${secret:url}@central.example.test", false),
            Property.shown("ServerName", "String", "https://central.example.test", false),
            Property.entries("Headers", "Map",
                List.of(Property.shown("Accept", "String", "text/xml", false))));
        ExternalSystem element = system(SD_A, "Central-Backend", "201", Optional.of(HTTP),
            settings, MODULE);

        ManagementSection matched = ManagementMatcher.match(
            index(List.of(SD_A), List.of(element), List.of()), single(HTTP), List.of());
        ManagementSection compared = ManagementMatcher.compare(matched, OwnProperties.of(List.of(
            Property.shown("Password", "String", "other", false),
            Property.shown("Url", "String", "https://module.example.test", false),
            Property.shown("ServerName", "String", "https://${secret:host}", false),
            Property.shown("Headers", "String", "application/json", false),
            Property.shown("Accept", "String", "application/json", false))));

        assertThat(compared.elements()).singleElement()
            .satisfies(managing -> assertThat(managing.differing()).isEmpty());
    }

    @Test
    void aSettingCutOnEitherSideIsNotCompared() {
        List<Property> settings = List.of(
            Property.shown("ServerName", "String", "https://central.example.test/a…", true),
            Property.shown("Login", "String", "central-user", false));
        ExternalSystem element = system(SD_A, "Central-Backend", "201", Optional.of(HTTP),
            settings, MODULE);

        ManagementSection matched = ManagementMatcher.match(
            index(List.of(SD_A), List.of(element), List.of()), single(HTTP), List.of());
        ManagementSection compared = ManagementMatcher.compare(matched, OwnProperties.of(List.of(
            Property.shown("ServerName", "String", "https://central.example.test/b", false),
            Property.shown("Login", "String", "module-user-…", true))));

        assertThat(compared.elements()).singleElement()
            .satisfies(managing -> assertThat(managing.differing()).isEmpty());
    }

    @Test
    void aMaskedModulePropertyIsNotCompared() {
        ManagementSection matched = ManagementMatcher.match(
            index(List.of(SD_A), List.of(central(SD_A, "201", MODULE)), List.of()),
            single(HTTP), List.of());

        ManagementSection compared = ManagementMatcher.compare(matched,
            OwnProperties.of(List.of(Property.masked("ServerName", "Password"))));

        assertThat(compared.elements().getFirst().differing()).isEmpty();
    }

    @Test
    void unreadableOwnPropertiesMarkEveryElementWithoutChangingTheSection() {
        Reason failed = new Reason(ErrorCode.NOT_FOUND, "no technical workflow uses the module",
            "read the module with read_model_details");
        ManagementSection matched = ManagementMatcher.match(index(List.of(SD_A, SD_B),
            List.of(central(SD_A, "201", MODULE), central(SD_B, "301", MODULE)), List.of()),
            single(HTTP), List.of());

        ManagementSection compared = ManagementMatcher.compare(matched,
            OwnProperties.unavailable(failed));

        assertThat(compared.elements()).hasSize(2).allSatisfy(element -> {
            assertThat(element.comparisonUnavailable()).contains(failed);
            assertThat(element.differing()).isEmpty();
            assertThat(element.settings()).isEqualTo(CENTRAL_SETTINGS);
        });
        assertThat(compared.status()).isEqualTo(Status.MANAGED);
        assertThat(compared.warnings()).isEqualTo(matched.warnings());
        assertThat(compared.complete()).isEqualTo(matched.complete());
    }

    @Test
    void compareLeavesASectionWithoutElementsAsItIs() {
        ManagementSection notManaged = ManagementMatcher.match(
            index(List.of(), List.of(), List.of()), single(HTTP), List.of());

        assertThat(ManagementMatcher.compare(notManaged, OwnProperties.of(List.of())))
            .isEqualTo(notManaged);
    }

    @Test
    void ownPropertiesCarryExactlyOneOfPropertiesAndReason() {
        Reason failed = new Reason(ErrorCode.TIMEOUT, "timed out", "retry");

        assertThatIllegalArgumentException().isThrownBy(
            () -> new OwnProperties(Optional.of(List.of()), Optional.of(failed)));
        assertThatIllegalArgumentException().isThrownBy(
            () -> new OwnProperties(Optional.empty(), Optional.empty()));
    }
}
