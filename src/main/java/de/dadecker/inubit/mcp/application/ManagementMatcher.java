package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.ModuleDetail.Property;
import de.dadecker.inubit.mcp.domain.model.management.Difference;
import de.dadecker.inubit.mcp.domain.model.management.ExternalSystem;
import de.dadecker.inubit.mcp.domain.model.management.ManagementIndex;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection.Status;
import de.dadecker.inubit.mcp.domain.model.management.ManagingElement;
import de.dadecker.inubit.mcp.domain.model.management.Reason;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable;
import de.dadecker.inubit.mcp.domain.port.InventoryPort.ModuleEntry;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The two pure steps of the management check (data-model.md → ManagementMatcher): {@link #match}
 * finds the elements that manage a module (research D-3, D-13, state rules of
 * {@link ManagementSection}); {@link #compare} adds the differing settings (research D-6).
 */
public final class ManagementMatcher {

    private static final String MANAGED_MORE_THAN_ONCE = "managed more than once";
    private static final String NOT_ATTRIBUTED = "cannot be attributed to a single module";
    private static final String TYPE_MISMATCH = "type does not match";
    private static final String MODULE_LIST_NOT_LOADED = "module list not loaded; names are not "
        + "checked for duplicates (a get_inventory_item or list_inventory call with kind: MODULE "
        + "loads it)";
    private static final String INCOMPLETE =
        "incomplete: further management cannot be ruled out";
    private static final String DIAGRAM_LIST_NEXT_STEP =
        "check get_health and list_inventory with type: systemdiagram, then retry";
    private static final String SYSTEM_DIAGRAM_NEXT_STEP =
        "check the system diagram with get_inventory_item, then retry with refresh: true";
    private static final String SECRET_PLACEHOLDER = "${secret:";

    /** How one linking element relates to the target module. */
    private enum Link {
        NONE,
        LINKED,
        NOT_ATTRIBUTED,
        TYPE_MISMATCH,
        MODULE_LIST_NOT_LOADED
    }

    private ManagementMatcher() {
    }

    /**
     * The section for {@code target} from {@code index}: the elements that link it, cut to
     * {@link ManagementSection#MAX_ELEMENTS}, the check's warnings followed by
     * {@code gateWarnings}, and the status by the state rules. The own properties are not read.
     */
    public static ManagementSection match(ManagementIndex index, ModuleTarget target,
        List<String> gateWarnings) {
        List<ExternalSystem> linked = new ArrayList<>();
        Set<Link> links = EnumSet.noneOf(Link.class);
        for (ExternalSystem element : index.linking(target.name())) {
            Link link = attribute(element, target);
            if (link != Link.NONE) {
                linked.add(element);
                links.add(link);
            }
        }
        Optional<Unreadable> firstNotRead = index.unreadable().stream().findFirst();
        List<String> warnings = new ArrayList<>();
        Status status;
        Optional<Reason> reason = Optional.empty();
        if (!linked.isEmpty()) {
            status = Status.MANAGED;
            if (linked.size() > 1) {
                warnings.add(MANAGED_MORE_THAN_ONCE);
            }
            if (links.contains(Link.NOT_ATTRIBUTED)) {
                warnings.add(NOT_ATTRIBUTED);
            }
            if (links.contains(Link.TYPE_MISMATCH)) {
                warnings.add(TYPE_MISMATCH);
            }
            if (links.contains(Link.MODULE_LIST_NOT_LOADED)) {
                warnings.add(MODULE_LIST_NOT_LOADED);
            }
            if (!index.complete()) {
                warnings.add(INCOMPLETE);
            }
        } else if (index.complete()) {
            status = Status.NOT_MANAGED;
        } else {
            status = Status.UNKNOWN;
            reason = firstNotRead.map(ManagementMatcher::reasonOf);
        }
        warnings.addAll(gateWarnings);
        List<ManagingElement> elements = linked.stream()
            .limit(ManagementSection.MAX_ELEMENTS)
            .map(element -> new ManagingElement(element.systemDiagram(), element.element(),
                element.connectorType(), element.settings(), List.of(), Optional.empty()))
            .toList();
        int notRead = index.systemDiagramsNotRead();
        return new ManagementSection(status, index.complete(), Optional.of(index.owner()),
            Optional.of(index.collectedAt()), index.systemDiagrams().size() - notRead, notRead,
            firstNotRead, elements, warnings, reason,
            linked.size() > ManagementSection.MAX_ELEMENTS);
    }

    /**
     * {@code section} with each managing element's differing settings, or with
     * {@code comparisonUnavailable} when the own properties could not be read.
     */
    public static ManagementSection compare(ManagementSection section, OwnProperties own) {
        List<ManagingElement> elements = section.elements().stream()
            .map(element -> new ManagingElement(element.systemDiagram(), element.element(),
                element.connectorType(), element.settings(),
                own.properties().map(properties -> differing(element.settings(), properties))
                    .orElse(List.of()),
                own.unavailable()))
            .toList();
        return new ManagementSection(section.status(), section.complete(), section.owner(),
            section.collectedAt(), section.systemDiagramsChecked(),
            section.systemDiagramsNotRead(), section.firstNotRead(), elements,
            section.warnings(), section.reason(), section.truncated());
    }

    /**
     * Research D-3: with no module list every module of the name is linked; a single module of
     * a known other type is linked with a mismatch; among several modules of the name only the
     * one whose plugin type equals the element's type (ignoring case) is linked, else all are.
     */
    private static Link attribute(ExternalSystem element, ModuleTarget target) {
        if (target.sameName().isEmpty()) {
            return Link.MODULE_LIST_NOT_LOADED;
        }
        List<ModuleEntry> sameName = target.sameName().get();
        Optional<String> elementType = element.connectorType();
        if (sameName.size() <= 1) {
            boolean differs = elementType.isPresent() && target.pluginType()
                .filter(type -> !type.equalsIgnoreCase(elementType.get())).isPresent();
            return differs ? Link.TYPE_MISMATCH : Link.LINKED;
        }
        if (elementType.isEmpty() || target.pluginType().isEmpty()) {
            return Link.NOT_ATTRIBUTED;
        }
        long matching = sameName.stream()
            .filter(module -> module.item().type().equalsIgnoreCase(elementType.get()))
            .count();
        if (matching != 1) {
            return Link.NOT_ATTRIBUTED;
        }
        return target.pluginType().get().equalsIgnoreCase(elementType.get())
            ? Link.LINKED : Link.NONE;
    }

    /**
     * Research D-13: an unreadable item's code and message, the next step per kind (also the
     * reason of a system diagram's {@code managedModules}, T018).
     */
    static Reason reasonOf(Unreadable item) {
        String nextStep = item.kind() == Unreadable.Kind.DIAGRAM_LIST
            ? DIAGRAM_LIST_NEXT_STEP : SYSTEM_DIAGRAM_NEXT_STEP;
        return new Reason(item.code(), item.message(), nextStep);
    }

    /**
     * Research D-6: the central top-level settings that are shown, not cut and hold no secret
     * placeholder, whose module property of the same name is shown and not cut too and has another
     * value.
     */
    private static List<Difference> differing(List<Property> central, List<Property> module) {
        List<Difference> differing = new ArrayList<>();
        for (Property setting : central) {
            Optional<String> centralValue = comparable(setting);
            Optional<String> moduleValue = module.stream()
                .filter(property -> property.name().equals(setting.name()))
                .findFirst()
                .flatMap(ManagementMatcher::comparable);
            if (centralValue.isPresent() && moduleValue.isPresent()
                && !centralValue.get().equals(moduleValue.get())) {
                differing.add(new Difference(setting.name(), centralValue.get(),
                    moduleValue.get()));
            }
        }
        return differing;
    }

    /** The value of a shown, uncut, non-container property without a secret placeholder. */
    private static Optional<String> comparable(Property property) {
        if (property.truncated()) {
            return Optional.empty();
        }
        return property.value().filter(value -> !value.contains(SECRET_PLACEHOLDER));
    }
}
