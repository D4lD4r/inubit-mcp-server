package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.port.InventoryPort.ModuleEntry;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The module the management check answers for (data-model.md → ModuleTarget).
 *
 * @param name          the module name
 * @param pluginType    the module's plugin type from the module list, when known
 * @param sameName      all modules of the owner with this name; empty when no module list is at
 *                      hand (research D-13)
 * @param ownProperties the module's own properties, read only after a link was found (research
 *                      D-6); a {@code ToolErrorException} it throws makes the comparison
 *                      unavailable
 */
public record ModuleTarget(String name, Optional<String> pluginType,
    Optional<List<ModuleEntry>> sameName, Supplier<List<ModuleDetail.Property>> ownProperties) {

    public ModuleTarget {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(pluginType, "pluginType");
        sameName = Objects.requireNonNull(sameName, "sameName").map(List::copyOf);
        Objects.requireNonNull(ownProperties, "ownProperties");
    }
}
