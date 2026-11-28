package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.application.InventoryBounds.Texts;
import de.dadecker.inubit.mcp.domain.model.ItemBounds;
import de.dadecker.inubit.mcp.domain.model.ModuleDetail.Property;
import de.dadecker.inubit.mcp.domain.model.management.Difference;
import de.dadecker.inubit.mcp.domain.model.management.ElementEntry;
import de.dadecker.inubit.mcp.domain.model.management.LinkedModule;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import de.dadecker.inubit.mcp.domain.model.management.ManagingElement;
import de.dadecker.inubit.mcp.domain.model.management.SystemDiagramManagement;
import de.dadecker.inubit.mcp.domain.model.management.Unreadable;
import de.dadecker.inubit.mcp.domain.model.partner.DiagramRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Size bounds of a {@code management} section (research D-10, contracts/management-section.md §1),
 * measured escape-aware with the serialized size ({@code sizeOf}). The matcher already cut the
 * elements to {@link ManagementSection#MAX_ELEMENTS}.
 *
 * <ul>
 *   <li>{@link #cutTexts}: the names (owner, system diagram and diagram group, element, connector
 *       type, the names and types of the settings and their entries, the names of the differing
 *       settings, the name of {@code firstNotRead}) are cut to {@link ItemBounds#MAX_FIELD_CHARS},
 *       the warnings to {@link ItemBounds#MAX_MESSAGE_CHARS} and the values of the differing
 *       settings to {@link ItemBounds#MAX_ITEM_CHARS}, as the setting values already are
 *       ({@link Property}); reasons and messages are bounded by their records.
 *   <li>{@link #within}: while the section exceeds its {@code max}, the settings of the managing
 *       elements are cut, the last element first, then their differing settings the same way,
 *       then the last elements are dropped; the first element always stays, so a
 *       {@code MANAGED} section keeps at least one. Warnings, reasons and {@code firstNotRead}
 *       are never shortened here, so in a pathological case this floor (one element without
 *       settings and differing settings) can exceed {@code max}, e.g. the section's share of the
 *       minimum result budget; it stays bounded by the fixed maxima of the records and
 *       {@link #cutTexts}.
 *   <li>Every cut sets the section's {@code truncated}.
 * </ul>
 *
 * <p>The same for a system diagram's {@code managedModules} (T018, contracts/management-section.md
 * §2): {@link Counts} cuts its elements to {@link SystemDiagramManagement#MAX_ELEMENTS} and the
 * linked names of each to {@link ElementEntry#MAX_LINKED} while the detail is built;
 * {@link #cutTexts(SystemDiagramManagement)} cuts the names (element, connector type, settings,
 * linked names) and warnings as above (a node id is 1–10 digits); {@link #within(SystemDiagramManagement, int,
 * ToIntFunction)} cuts the settings of the elements, the last element first, then their linked
 * names the same way, then drops the last elements; the first element always stays. Every cut
 * sets its {@code truncated}.
 */
final class ManagementBounds {

    private ManagementBounds() {
    }

    /** {@code section} with its texts cut; the same instance when nothing was cut. */
    static ManagementSection cutTexts(ManagementSection section) {
        Texts texts = new Texts();
        int max = ItemBounds.MAX_FIELD_CHARS;
        List<ManagingElement> elements = section.elements().stream()
            .map(element -> new ManagingElement(diagram(element.systemDiagram(), texts),
                texts.cut(element.element(), max), texts.cut(element.connectorType(), max),
                element.settings().stream().map(setting -> names(setting, texts)).toList(),
                element.differing().stream().map(difference -> new Difference(
                    texts.cut(difference.name(), max),
                    texts.cut(difference.central(), ItemBounds.MAX_ITEM_CHARS),
                    texts.cut(difference.module(), ItemBounds.MAX_ITEM_CHARS))).toList(),
                element.comparisonUnavailable()))
            .toList();
        ManagementSection cut = new ManagementSection(section.status(), section.complete(),
            texts.cut(section.owner(), max), section.collectedAt(),
            section.systemDiagramsChecked(), section.systemDiagramsNotRead(),
            section.firstNotRead().map(item -> new Unreadable(item.kind(),
                texts.cut(item.name(), max), item.systemDiagram().map(ref -> diagram(ref, texts)),
                item.nodeId(), item.code(), item.message())),
            elements, texts.cutAll(section.warnings(), ItemBounds.MAX_MESSAGE_CHARS),
            section.reason(), section.truncated() || texts.cut);
        return texts.cut ? cut : section;
    }

    /** {@code section} within {@code max} chars as far as the steps above go. */
    static ManagementSection within(ManagementSection section, int max,
        ToIntFunction<Object> sizeOf) {
        Predicate<List<ManagingElement>> fits = list ->
            sizeOf.applyAsInt(with(section, list)) <= max;
        List<ManagingElement> elements = new ArrayList<>(section.elements());
        for (int i = elements.size() - 1; i >= 0 && !fits.test(elements); i--) {
            ManagingElement element = elements.get(i);
            int index = i;
            elements.set(i, settings(element, longestPrefix(element.settings(), 0, prefix ->
                fits.test(replaced(elements, index, settings(element, prefix))))));
        }
        for (int i = elements.size() - 1; i >= 0 && !fits.test(elements); i--) {
            ManagingElement element = elements.get(i);
            int index = i;
            elements.set(i, differing(element, longestPrefix(element.differing(), 0, prefix ->
                fits.test(replaced(elements, index, differing(element, prefix))))));
        }
        List<ManagingElement> kept = longestPrefix(elements, Math.min(1, elements.size()), fits);
        return kept.equals(section.elements()) ? section : with(section, kept);
    }

    /**
     * The longest prefix of {@code list}, at least {@code min} long, that {@code fits} (a prefix
     * fits if a longer one does).
     */
    private static <T> List<T> longestPrefix(List<T> list, int min, Predicate<List<T>> fits) {
        if (fits.test(list)) {
            return list;
        }
        int low = min;
        int high = list.size() - 1; // the full list does not fit
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (fits.test(list.subList(0, middle))) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return List.copyOf(list.subList(0, low));
    }

    private static Property names(Property property, Texts texts) {
        int max = ItemBounds.MAX_FIELD_CHARS;
        return new Property(texts.cut(property.name(), max), texts.cut(property.type(), max),
            property.value(), property.truncated(),
            property.entries().stream().map(entry -> names(entry, texts)).toList());
    }

    private static DiagramRef diagram(DiagramRef ref, Texts texts) {
        return new DiagramRef(texts.cut(ref.name(), ItemBounds.MAX_FIELD_CHARS),
            texts.cut(ref.diagramGroup(), ItemBounds.MAX_FIELD_CHARS));
    }

    private static <T> List<T> replaced(List<T> elements, int index, T element) {
        List<T> copy = new ArrayList<>(elements);
        copy.set(index, element);
        return copy;
    }

    private static ManagingElement settings(ManagingElement element, List<Property> settings) {
        return new ManagingElement(element.systemDiagram(), element.element(),
            element.connectorType(), settings, element.differing(),
            element.comparisonUnavailable());
    }

    private static ManagingElement differing(ManagingElement element,
        List<Difference> differing) {
        return new ManagingElement(element.systemDiagram(), element.element(),
            element.connectorType(), element.settings(), differing,
            element.comparisonUnavailable());
    }

    /** {@code section} with {@code elements}, marked as cut. */
    private static ManagementSection with(ManagementSection section,
        List<ManagingElement> elements) {
        return new ManagementSection(section.status(), section.complete(), section.owner(),
            section.collectedAt(), section.systemDiagramsChecked(),
            section.systemDiagramsNotRead(), section.firstNotRead(), elements,
            section.warnings(), section.reason(), true);
    }

    // --- managedModules of a system diagram (T018) ---------------------------------------------

    /**
     * Cuts lists to the counts of data-model.md → SystemDiagramManagement and ElementEntry and
     * remembers whether any was cut.
     */
    static final class Counts {
        boolean cut;

        /** The first {@code max} items of {@code list}. */
        <T> List<T> first(List<T> list, int max) {
            if (list.size() <= max) {
                return list;
            }
            cut = true;
            return List.copyOf(list.subList(0, max));
        }
    }

    /** {@code detail} with its texts cut; the same instance when nothing was cut. */
    static SystemDiagramManagement cutTexts(SystemDiagramManagement detail) {
        Texts texts = new Texts();
        int max = ItemBounds.MAX_FIELD_CHARS;
        List<ElementEntry> elements = detail.elements().stream()
            .map(entry -> new ElementEntry(texts.cut(entry.element(), max),
                entry.nodeId(), texts.cut(entry.connectorType(), max),
                entry.settings().map(list -> list.stream()
                    .map(setting -> names(setting, texts)).toList()),
                entry.linked().map(list -> list.stream()
                    .map(module -> new LinkedModule(texts.cut(module.name(), max),
                        module.found())).toList()),
                entry.error()))
            .toList();
        SystemDiagramManagement cut = new SystemDiagramManagement(elements,
            detail.moduleListUnavailable(), detail.unavailable(), detail.collectedAt(),
            texts.cutAll(detail.warnings(), ItemBounds.MAX_MESSAGE_CHARS),
            detail.truncated() || texts.cut);
        return texts.cut ? cut : detail;
    }

    /** {@code detail} within {@code max} chars as far as the steps above go. */
    static SystemDiagramManagement within(SystemDiagramManagement detail, int max,
        ToIntFunction<Object> sizeOf) {
        Predicate<List<ElementEntry>> fits = list ->
            sizeOf.applyAsInt(with(detail, list)) <= max;
        List<ElementEntry> entries = new ArrayList<>(detail.elements());
        for (int i = entries.size() - 1; i >= 0 && !fits.test(entries); i--) {
            ElementEntry entry = entries.get(i);
            int index = i;
            entry.settings().ifPresent(list -> entries.set(index, settings(entry,
                longestPrefix(list, 0, prefix ->
                    fits.test(replaced(entries, index, settings(entry, prefix)))))));
        }
        for (int i = entries.size() - 1; i >= 0 && !fits.test(entries); i--) {
            ElementEntry entry = entries.get(i);
            int index = i;
            entry.linked().ifPresent(list -> entries.set(index, linked(entry,
                longestPrefix(list, 0, prefix ->
                    fits.test(replaced(entries, index, linked(entry, prefix)))))));
        }
        List<ElementEntry> kept = longestPrefix(entries, Math.min(1, entries.size()), fits);
        return kept.equals(detail.elements()) ? detail : with(detail, kept);
    }

    private static ElementEntry settings(ElementEntry entry, List<Property> settings) {
        return new ElementEntry(entry.element(), entry.nodeId(), entry.connectorType(),
            Optional.of(settings), entry.linked(), entry.error());
    }

    private static ElementEntry linked(ElementEntry entry, List<LinkedModule> linked) {
        return new ElementEntry(entry.element(), entry.nodeId(), entry.connectorType(),
            entry.settings(), Optional.of(linked), entry.error());
    }

    /** {@code detail} with {@code elements}, marked as cut. */
    private static SystemDiagramManagement with(SystemDiagramManagement detail,
        List<ElementEntry> elements) {
        return new SystemDiagramManagement(elements, detail.moduleListUnavailable(),
            detail.unavailable(), detail.collectedAt(), detail.warnings(), true);
    }
}
