package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.management.ManagementSection;
import java.util.Objects;
import java.util.Optional;

/**
 * What {@link ModelDetailService#module} returns (feature 026, data-model.md →
 * ManagedModuleDetail, research D-7).
 *
 * @param module     the module's own properties, as read before feature 026
 * @param management the management section; empty for a module whose type starts with
 *                   {@code sd} (a system diagram element is not a managed module)
 */
public record ManagedModuleDetail(ModuleDetail module, Optional<ManagementSection> management) {

    public ManagedModuleDetail {
        Objects.requireNonNull(module, "module");
        Objects.requireNonNull(management, "management");
    }
}
