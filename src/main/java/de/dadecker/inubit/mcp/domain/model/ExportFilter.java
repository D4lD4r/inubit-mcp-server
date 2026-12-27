package de.dadecker.inubit.mcp.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The structured filter of a run-time data export (data-model.md → ExportFilter, research D-5,
 * FR-020). It is never empty, because an export without a condition would block every process of
 * the server (US5 AS11). A violation is {@code INVALID_INPUT}.
 *
 * @param conditions 1–{@value #MAX_CONDITIONS} conditions, all of which a process must meet
 */
public record ExportFilter(List<ExportCondition> conditions) {

    public static final int MAX_CONDITIONS = 10;

    public ExportFilter {
        if (conditions == null || conditions.isEmpty() || conditions.size() > MAX_CONDITIONS
            || conditions.stream().anyMatch(Objects::isNull)) {
            throw invalid("An export needs 1 to " + MAX_CONDITIONS + " conditions");
        }
        conditions = List.copyOf(conditions);
    }

    /** The filter expression, e.g. {@code c=v AND d in (a, b)}, without surrounding quotes. */
    public String render() {
        return conditions.stream().map(ExportCondition::render)
            .collect(Collectors.joining(" AND "));
    }

    static ToolErrorException invalid(String message) {
        return new ToolErrorException(ToolError.of(ErrorCode.INVALID_INPUT, message,
            "The export filter takes structured conditions only",
            "Use a value that matches the documented pattern"));
    }
}
