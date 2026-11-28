package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.model.ModuleDetail;
import de.dadecker.inubit.mcp.domain.model.management.Reason;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The module's own properties for the comparison, or why they could not be read (data-model.md →
 * ManagementMatcher); exactly one of both is present.
 *
 * @param properties  the module's own top-level properties
 * @param unavailable why the properties could not be read
 */
public record OwnProperties(Optional<List<ModuleDetail.Property>> properties,
    Optional<Reason> unavailable) {

    public OwnProperties {
        properties = Objects.requireNonNull(properties, "properties").map(List::copyOf);
        Objects.requireNonNull(unavailable, "unavailable");
        if (properties.isPresent() == unavailable.isPresent()) {
            throw new IllegalArgumentException(
                "exactly one of properties and unavailable is present");
        }
    }

    public static OwnProperties of(List<ModuleDetail.Property> properties) {
        return new OwnProperties(Optional.of(properties), Optional.empty());
    }

    public static OwnProperties unavailable(Reason reason) {
        return new OwnProperties(Optional.empty(), Optional.of(reason));
    }
}
