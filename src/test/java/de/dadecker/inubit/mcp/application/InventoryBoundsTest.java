package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.application.InventoryBounds.Bounded;
import de.dadecker.inubit.mcp.domain.model.ConnectorFlags;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InventoryDetail;
import de.dadecker.inubit.mcp.domain.model.InventoryItem;
import de.dadecker.inubit.mcp.domain.model.InventoryKind;
import de.dadecker.inubit.mcp.domain.model.ItemBounds;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail.Property;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.VersionEntry;
import de.dadecker.inubit.mcp.domain.model.management.Difference;
import de.dadecker.inubit.mcp.domain.model.management.ElementEntry;
import de.dadecker.inubit.mcp.domain.model.management.LinkedModule;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection.Status;
import de.dadecker.inubit.mcp.domain.model.management.ManagingElement;
import de.dadecker.inubit.mcp.domain.model.management.Reason;
import de.dadecker.inubit.mcp.domain.model.management.SystemDiagramManagement;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable;
import de.dadecker.inubit.mcp.domain.model.partner.DiagramRef;
import de.dadecker.inubit.mcp.domain.model.partner.PartnerUsage;
import de.dadecker.inubit.mcp.domain.model.partner.PartnerUsage.CloudUse;
import de.dadecker.inubit.mcp.infra.ResultJson;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout.ThreadMode;
import org.junit.jupiter.api.Timeout;

/**
 * Follow-up N2/N3: the size bounds of module usage lists ({@code workflows}) in list items and
 * details (T126); feature 018 (T029): the bounds of a technical workflow's {@code partnerUsage};
 * feature 026 (T011): the bounds of a module's {@code management} section; (T018) the bounds of a
 * system diagram's {@code managedModules}.
 */
@Timeout(value = 20, threadMode = ThreadMode.SEPARATE_THREAD)
class InventoryBoundsTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final int BUDGET = 20_000;

    private static List<String> workflows(int count, String suffix) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            names.add(String.format("Workflow-%04d-%s", i, suffix));
        }
        return names;
    }

    private static InventoryDetail moduleDetail(List<String> workflows,
        Optional<List<VersionEntry>> versions) {
        return new InventoryDetail(DEV, InventoryKind.MODULE, "Mapping", Optional.of("XSLT"),
            Optional.of("XSLT"), "OWNERS", Optional.of(true), Optional.empty(),
            Optional.of(workflows), Optional.of(workflows.size()), Optional.of(true),
            Optional.of("comment"), Optional.empty(), versions, Optional.empty(),
            Optional.of(new ConnectorFlags(false, false, false)), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty(), List.of(), false);
    }

    private static InventoryDetail moduleDetail(ManagementSection management,
        Optional<List<VersionEntry>> versions) {
        return new InventoryDetail(DEV, InventoryKind.MODULE, "Demo-HTTP-Out-A",
            Optional.of("GRP-CONNECT"), Optional.of("Connector"), "OWNERS", Optional.of(true), Optional.empty(),
            Optional.of(List.of()), Optional.of(0), Optional.of(true), Optional.empty(),
            Optional.empty(), versions, Optional.empty(),
            Optional.of(new ConnectorFlags(false, false, false)), Optional.empty(),
            Optional.empty(), Optional.of(management), Optional.empty(), List.of(), false);
    }

    private static ManagementSection managed(List<ManagingElement> elements,
        boolean truncated) {
        return new ManagementSection(Status.MANAGED, true, Optional.of("OWNERS"),
            Optional.of(Instant.parse("2026-11-28T08:00:00Z")), 3, 0, Optional.empty(), elements,
            List.of(), Optional.empty(), truncated);
    }

    private static ManagingElement element(int i, List<Property> settings,
        List<Difference> differing) {
        return new ManagingElement(new DiagramRef("SD-" + i, "GRP-CONNECT"), "Backend-" + i,
            Optional.of("HTTP Connector"), settings, differing, Optional.empty());
    }

    private static List<Property> settings(int count, int valueChars) {
        List<Property> settings = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            settings.add(Property.shown(String.format("Setting%03d", i), "String",
                "v".repeat(valueChars), false));
        }
        return settings;
    }

    private static List<Difference> differing(int count, int valueChars) {
        List<Difference> differing = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            differing.add(new Difference(String.format("Setting%03d", i),
                "c".repeat(valueChars), "m".repeat(valueChars)));
        }
        return differing;
    }

    private static InventoryDetail workflowDetail(PartnerUsage usage,
        Optional<List<VersionEntry>> versions) {
        return new InventoryDetail(DEV, InventoryKind.DIAGRAM, "Workflow-0101",
            Optional.of("technical"), Optional.of("GRP-41"), "OWNERS", Optional.of(true),
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.of("comment"), Optional.empty(), versions, Optional.of(List.of()),
            Optional.empty(), Optional.empty(), Optional.of(usage), Optional.empty(),
            Optional.empty(), List.of(), false);
    }

    private static List<VersionEntry> versions(int count) {
        List<VersionEntry> versions = new ArrayList<>();
        for (int i = count; i >= 1; i--) {
            versions.add(new VersionEntry(i, Optional.of("user1"),
                Optional.of(Instant.parse("2026-01-01T00:00:00Z").minusSeconds(i)),
                Optional.of("c".repeat(150)), Optional.empty(), List.of("T-" + i)));
        }
        return versions;
    }

    @Test
    void aListItemDropsListedWorkflowsButKeepsItsNameAndTheCount() {
        // N3 (a): escape-heavy names: 5 × 200 chars × 6 per escaped char exceed MAX_ITEM_CHARS
        List<String> heavy = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            heavy.add(i + "\u0001".repeat(250));
        }
        InventoryItem item = InventoryItem.module(DEV, "short", "XSLT", "XSLT", "OWNERS",
            Optional.of(true), Optional.empty()).withUsage(heavy, 5);

        Bounded<InventoryItem> bounded = InventoryBounds.item(item, ResultJson::size);

        assertThat(ResultJson.size(bounded.value())).isLessThanOrEqualTo(
            ItemBounds.MAX_ITEM_CHARS);
        assertThat(bounded.cut()).isTrue();
        assertThat(bounded.value().name()).isEqualTo("short");
        assertThat(bounded.value().workflowCount()).contains(5);
        assertThat(bounded.value().workflows().orElseThrow()).isNotEmpty().hasSizeLessThan(5);
    }

    @Test
    void aDetailWithTooManyWorkflowsKeepsAPrefixWithinTheBudgetAndTheFullCount() {
        // N3 (b)
        InventoryDetail detail = moduleDetail(workflows(2_000, "x".repeat(10)),
            Optional.empty());

        InventoryDetail bounded = InventoryBounds.detail(detail, BUDGET, ResultJson::size);

        assertThat(ResultJson.size(bounded)).isLessThanOrEqualTo(BUDGET);
        assertThat(bounded.truncated()).isTrue();
        assertThat(bounded.workflowCount()).contains(2_000);
        assertThat(bounded.workflows().orElseThrow()).isNotEmpty().hasSizeLessThan(2_000)
            .startsWith("Workflow-0000-xxxxxxxxxx");
        assertThat(bounded.name()).isEqualTo("Mapping");
    }

    @Test
    void workflowsAreCutBeforeAnyVersionIsDropped() {
        // N2: 500 workflows (~30,000 chars) and 30 versions (~9,000 chars), budget 20,000
        InventoryDetail detail = moduleDetail(workflows(500, "y".repeat(40)),
            Optional.of(versions(30)));

        InventoryDetail bounded = InventoryBounds.detail(detail, BUDGET, ResultJson::size);

        assertThat(ResultJson.size(bounded)).isLessThanOrEqualTo(BUDGET);
        assertThat(bounded.versions().orElseThrow()).as("every version is kept").hasSize(30);
        assertThat(bounded.workflows().orElseThrow()).isNotEmpty().hasSizeLessThan(500);
        assertThat(bounded.workflowCount()).contains(500);
        assertThat(bounded.truncated()).isTrue();
    }

    @Test
    void aPartnerUsageIsKeptAndItsTextsAreCut() {
        // feature 018 (T029): every name to MAX_FIELD_CHARS, the reason to the excerpt length
        String longName = "ISPartnerProtocol." + "v".repeat(300);
        PartnerUsage usage = new PartnerUsage(List.of("ISPartnerProtocol.ServerName", longName),
            true, Optional.of(List.of(new CloudUse(new DiagramRef("d".repeat(300),
                "g".repeat(300)), "m".repeat(300)))),
            Optional.of(new PartnerUsage.Unavailable(ErrorCode.UNEXPECTED_RESPONSE,
                "x".repeat(1_000), "y".repeat(1_000))));

        InventoryDetail bounded = InventoryBounds.detail(workflowDetail(usage, Optional.empty()),
            BUDGET, ResultJson::size);

        PartnerUsage kept = bounded.partnerUsage().orElseThrow();
        assertThat(bounded.truncated()).isTrue();
        assertThat(kept.partnerManagementNode()).isTrue();
        assertThat(kept.variables()).hasSize(2).first().isEqualTo("ISPartnerProtocol.ServerName");
        assertThat(kept.variables().get(1)).hasSize(ItemBounds.MAX_FIELD_CHARS)
            .endsWith(ItemBounds.TRUNCATION_MARKER);
        CloudUse use = kept.systemDiagrams().orElseThrow().get(0);
        assertThat(List.of(use.systemDiagram().name(), use.systemDiagram().diagramGroup(),
            use.cloud())).allSatisfy(text -> assertThat(text)
                .hasSize(ItemBounds.MAX_FIELD_CHARS).endsWith(ItemBounds.TRUNCATION_MARKER));
        PartnerUsage.Unavailable unavailable = kept.unavailable().orElseThrow();
        assertThat(unavailable.code()).isEqualTo(ErrorCode.UNEXPECTED_RESPONSE);
        assertThat(List.of(unavailable.message(), unavailable.nextStep())).allSatisfy(text ->
            assertThat(text).hasSize(ToolError.MAX_EXCERPT_LENGTH));
    }

    @Test
    void aPartnerUsageTooLargeForTheBudgetKeepsPrefixesOfItsListsAndEveryVersion() {
        // its lists are capped to PARTNER_SHARE of the budget, like the workflows of a module
        List<String> variables = new ArrayList<>();
        List<CloudUse> uses = new ArrayList<>();
        for (int i = 0; i < 2_000; i++) {
            variables.add(String.format("ISPartnerProtocol.Field_%04d_%s", i, "v".repeat(40)));
            uses.add(new CloudUse(new DiagramRef(String.format("System-%04d", i), "GRP-PM"),
                "Module-" + "c".repeat(40)));
        }
        PartnerUsage usage = new PartnerUsage(variables, false, Optional.of(uses),
            Optional.empty());

        InventoryDetail bounded = InventoryBounds.detail(workflowDetail(usage,
            Optional.of(versions(30))), BUDGET, ResultJson::size);

        assertThat(ResultJson.size(bounded)).isLessThanOrEqualTo(BUDGET);
        assertThat(bounded.truncated()).isTrue();
        assertThat(bounded.versions().orElseThrow()).as("every version is kept").hasSize(30);
        PartnerUsage kept = bounded.partnerUsage().orElseThrow();
        assertThat(kept.variables()).isNotEmpty().hasSizeLessThan(2_000)
            .startsWith(variables.get(0));
        assertThat(kept.systemDiagrams().orElseThrow()).isNotEmpty().hasSizeLessThan(2_000)
            .startsWith(uses.get(0));
        assertThat(ResultJson.size(kept)).as("within its share")
            .isLessThanOrEqualTo((int) (BUDGET * InventoryBounds.PARTNER_SHARE) + 100);
    }

    @Test
    void aManagementSectionIsKeptAndItsTextsAreCut() {
        // names to MAX_FIELD_CHARS, also inside settings and differing settings
        String longName = "n".repeat(300);
        Property container = Property.entries(longName, "Map",
            List.of(Property.shown(longName, "t".repeat(300), "value", false)));
        ManagingElement element = new ManagingElement(new DiagramRef(longName, longName),
            longName, Optional.of(longName), List.of(container),
            List.of(new Difference(longName, "central", "module")), Optional.empty());
        ManagementSection section = new ManagementSection(Status.MANAGED, false,
            Optional.of(longName), Optional.of(Instant.parse("2026-11-28T08:00:00Z")), 1, 1,
            Optional.of(new Unreadable(Unreadable.Kind.SYSTEM_DIAGRAM, Optional.of(longName),
                Optional.empty(), Optional.empty(), ErrorCode.UNEXPECTED_RESPONSE, "failed")),
            List.of(element), List.of("w".repeat(3_000)), Optional.empty(), false);

        InventoryDetail bounded = InventoryBounds.detail(moduleDetail(section, Optional.empty()),
            BUDGET, ResultJson::size);

        ManagementSection kept = bounded.management().orElseThrow();
        assertThat(bounded.truncated()).isTrue();
        assertThat(kept.truncated()).isTrue();
        assertThat(kept.status()).isEqualTo(Status.MANAGED);
        assertThat(kept.systemDiagramsChecked()).isEqualTo(1);
        assertThat(kept.systemDiagramsNotRead()).isEqualTo(1);
        ManagingElement cut = kept.elements().get(0);
        Property entry = cut.settings().get(0).entries().get(0);
        assertThat(List.of(kept.owner().orElseThrow(), kept.firstNotRead().orElseThrow().name()
                .orElseThrow(), cut.systemDiagram().name(), cut.systemDiagram().diagramGroup(),
            cut.element(), cut.connectorType().orElseThrow(), cut.settings().get(0).name(),
            entry.name(), entry.type(), cut.differing().get(0).name()))
            .allSatisfy(text -> assertThat(text).hasSize(ItemBounds.MAX_FIELD_CHARS)
                .endsWith(ItemBounds.TRUNCATION_MARKER));
        assertThat(entry.value()).contains("value");
        assertThat(kept.warnings()).singleElement().satisfies(text -> assertThat(text)
            .hasSize(ItemBounds.MAX_MESSAGE_CHARS).endsWith(ItemBounds.TRUNCATION_MARKER));
    }

    @Test
    void aManagementSectionWithinItsBoundsIsUnchanged() {
        ManagementSection section = managed(List.of(element(1, settings(3, 20),
            differing(1, 20))), false);

        InventoryDetail bounded = InventoryBounds.detail(moduleDetail(section, Optional.empty()),
            BUDGET, ResultJson::size);

        assertThat(bounded.management()).contains(section);
        assertThat(bounded.truncated()).isFalse();
    }

    @Test
    void elementsCutByTheMatcherMarkTheDetailTruncated() {
        ManagementSection section = managed(List.of(element(1, settings(1, 20), List.of())),
            true);

        InventoryDetail bounded = InventoryBounds.detail(moduleDetail(section, Optional.empty()),
            BUDGET, ResultJson::size);

        assertThat(bounded.management()).contains(section);
        assertThat(bounded.truncated()).isTrue();
    }

    @Test
    void largeSettingsAreCutLastElementFirstAndEveryElementAndVersionIsKept() {
        // 10 elements × 20 settings × 1,000 chars exceed the budget by far
        List<ManagingElement> elements = new ArrayList<>();
        for (int i = 0; i < ManagementSection.MAX_ELEMENTS; i++) {
            elements.add(element(i, settings(20, 1_000), List.of()));
        }

        InventoryDetail bounded = InventoryBounds.detail(moduleDetail(managed(elements, false),
            Optional.of(versions(30))), BUDGET, ResultJson::size);

        assertThat(ResultJson.size(bounded)).isLessThanOrEqualTo(BUDGET);
        assertThat(bounded.truncated()).isTrue();
        assertThat(bounded.versions().orElseThrow()).as("every version is kept").hasSize(30);
        ManagementSection kept = bounded.management().orElseThrow();
        assertThat(kept.truncated()).isTrue();
        assertThat(ResultJson.size(kept)).as("within its share")
            .isLessThanOrEqualTo((int) (BUDGET * InventoryBounds.MANAGEMENT_SHARE));
        assertThat(kept.elements()).hasSize(ManagementSection.MAX_ELEMENTS);
        assertThat(kept.elements().get(0).settings()).isNotEmpty().hasSizeLessThan(20)
            .startsWith(elements.get(0).settings().get(0));
        assertThat(kept.elements().get(ManagementSection.MAX_ELEMENTS - 1).settings()).isEmpty();
    }

    @Test
    void differingSettingsAreCutAfterTheSettings() {
        ManagementSection section = managed(List.of(element(1, settings(10, 1_000),
            differing(10, 1_000))), false);

        InventoryDetail bounded = InventoryBounds.detail(moduleDetail(section, Optional.empty()),
            BUDGET, ResultJson::size);

        ManagingElement kept = bounded.management().orElseThrow().elements().get(0);
        assertThat(ResultJson.size(bounded)).isLessThanOrEqualTo(BUDGET);
        assertThat(kept.settings()).isEmpty();
        assertThat(kept.differing()).isNotEmpty().hasSizeLessThan(10)
            .startsWith(section.elements().get(0).differing().get(0));
    }

    @Test
    void theLastElementsAreDroppedButOneAlwaysStays() {
        // each element alone carries a long comparison reason; the share holds about one
        Reason unavailable = new Reason(ErrorCode.UNEXPECTED_RESPONSE, "r".repeat(2_000),
            "s".repeat(2_000));
        List<ManagingElement> elements = new ArrayList<>();
        for (int i = 0; i < ManagementSection.MAX_ELEMENTS; i++) {
            elements.add(new ManagingElement(new DiagramRef("SD-" + i, "GRP-CONNECT"),
                "Backend-" + i, Optional.empty(), settings(2, 100), List.of(),
                Optional.of(unavailable)));
        }

        InventoryDetail small = InventoryBounds.detail(moduleDetail(managed(elements, false),
            Optional.empty()), BUDGET, ResultJson::size);
        InventoryDetail tiny = InventoryBounds.detail(moduleDetail(managed(elements, false),
            Optional.empty()), ItemBounds.MAX_ITEM_CHARS, ResultJson::size);

        ManagementSection kept = small.management().orElseThrow();
        assertThat(kept.truncated()).isTrue();
        assertThat(kept.elements()).isNotEmpty().hasSizeLessThan(ManagementSection.MAX_ELEMENTS);
        assertThat(kept.elements().get(0).element()).isEqualTo("Backend-0");
        assertThat(ResultJson.size(kept)).isLessThanOrEqualTo(
            (int) (BUDGET * InventoryBounds.MANAGEMENT_SHARE));
        ManagementSection floor = tiny.management().orElseThrow();
        assertThat(floor.status()).isEqualTo(Status.MANAGED);
        assertThat(floor.elements()).singleElement().satisfies(element ->
            assertThat(element.settings()).isEmpty());
    }

    // --- managedModules (T018) -----------------------------------------------------------------

    private static InventoryDetail systemDiagramDetail(SystemDiagramManagement managed) {
        return new InventoryDetail(DEV, InventoryKind.DIAGRAM, "SD-HTTP",
            Optional.of("systemdiagram"), Optional.of("GRP-CONNECT"), "OWNERS", Optional.of(true),
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.of(List.of()),
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.of(managed), List.of(), false);
    }

    private static SystemDiagramManagement managedModules(List<ElementEntry> elements) {
        return new SystemDiagramManagement(elements, Optional.empty(), Optional.empty(),
            Optional.of(Instant.parse("2026-11-28T08:00:00Z")), List.of(), false);
    }

    private static ElementEntry entry(int i, List<Property> settings, int linked) {
        List<LinkedModule> names = new ArrayList<>();
        for (int n = 0; n < linked; n++) {
            names.add(new LinkedModule(String.format("Demo-HTTP-Out-%03d", n), Optional.of(true)));
        }
        return new ElementEntry("Backend-" + i, String.valueOf(200 + i),
            Optional.of("HTTP Connector"), Optional.of(settings), Optional.of(names),
            Optional.empty());
    }

    @Test
    void managedModulesWithinTheirBoundsAreUnchanged() {
        SystemDiagramManagement managed = managedModules(List.of(entry(1, settings(3, 20), 3)));

        InventoryDetail bounded = InventoryBounds.detail(systemDiagramDetail(managed), BUDGET,
            ResultJson::size);

        assertThat(bounded.managedModules()).contains(managed);
        assertThat(bounded.truncated()).isFalse();
    }

    @Test
    void theTextsOfManagedModulesAreCut() {
        String longName = "n".repeat(300);
        ElementEntry entry = new ElementEntry(longName, "201", Optional.of(longName),
            Optional.of(List.of(Property.shown(longName, "t".repeat(300), "value", false))),
            Optional.of(List.of(new LinkedModule(longName, Optional.of(false)))),
            Optional.empty());
        SystemDiagramManagement managed = new SystemDiagramManagement(List.of(entry),
            Optional.empty(), Optional.empty(), Optional.of(Instant.parse("2026-11-28T08:00:00Z")),
            List.of("w".repeat(3_000)), false);

        InventoryDetail bounded = InventoryBounds.detail(systemDiagramDetail(managed), BUDGET,
            ResultJson::size);

        SystemDiagramManagement kept = bounded.managedModules().orElseThrow();
        assertThat(bounded.truncated()).isTrue();
        assertThat(kept.truncated()).isTrue();
        ElementEntry cut = kept.elements().get(0);
        Property setting = cut.settings().orElseThrow().get(0);
        LinkedModule linked = cut.linked().orElseThrow().get(0);
        assertThat(List.of(cut.element(), cut.connectorType().orElseThrow(), setting.name(),
            setting.type(), linked.name())).allSatisfy(text -> assertThat(text)
                .hasSize(ItemBounds.MAX_FIELD_CHARS).endsWith(ItemBounds.TRUNCATION_MARKER));
        assertThat(linked.found()).contains(false);
        assertThat(cut.nodeId()).isEqualTo("201");
        assertThat(kept.warnings()).singleElement().satisfies(text -> assertThat(text)
            .hasSize(ItemBounds.MAX_MESSAGE_CHARS).endsWith(ItemBounds.TRUNCATION_MARKER));
    }

    @Test
    void largeManagedModulesAreCutSettingsThenLinkedNamesThenElementsWithinTheirShare() {
        List<ElementEntry> elements = new ArrayList<>();
        for (int i = 0; i < SystemDiagramManagement.MAX_ELEMENTS; i++) {
            elements.add(entry(i, settings(10, 500), ElementEntry.MAX_LINKED));
        }

        InventoryDetail bounded = InventoryBounds.detail(systemDiagramDetail(
            managedModules(elements)), BUDGET, ResultJson::size);

        assertThat(ResultJson.size(bounded)).isLessThanOrEqualTo(BUDGET);
        assertThat(bounded.truncated()).isTrue();
        SystemDiagramManagement kept = bounded.managedModules().orElseThrow();
        assertThat(kept.truncated()).isTrue();
        assertThat(ResultJson.size(kept)).as("within its share")
            .isLessThanOrEqualTo((int) (BUDGET * InventoryBounds.MANAGEMENT_SHARE));
        assertThat(kept.elements()).isNotEmpty()
            .hasSizeLessThan(SystemDiagramManagement.MAX_ELEMENTS);
        assertThat(kept.elements().get(0).element()).isEqualTo("Backend-0");
        assertThat(kept.elements()).allSatisfy(entry ->
            assertThat(entry.settings().orElseThrow()).isEmpty());
    }

    @Test
    void anUnreadableElementSurvivesTheCutOfTheOthersSettings() {
        Reason error = new Reason(ErrorCode.UNEXPECTED_RESPONSE, "HTTP 500", "retry");
        ElementEntry failed = new ElementEntry("Second-Backend", "202", Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.of(error));
        SystemDiagramManagement managed = managedModules(List.of(
            entry(1, settings(20, 1_000), 3), failed));

        SystemDiagramManagement kept = InventoryBounds.detail(systemDiagramDetail(managed),
            BUDGET, ResultJson::size).managedModules().orElseThrow();

        assertThat(kept.truncated()).isTrue();
        assertThat(kept.elements()).hasSize(2);
        assertThat(kept.elements().get(0).settings().orElseThrow()).isNotEmpty()
            .hasSizeLessThan(20);
        assertThat(kept.elements().get(0).linked().orElseThrow()).hasSize(3);
        assertThat(kept.elements().get(1)).isEqualTo(failed);
    }
}
