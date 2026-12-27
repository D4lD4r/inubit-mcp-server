package de.dadecker.inubit.mcp.domain.model;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * One condition of a run-time data export filter (data-model.md → ExportCondition, research D-5,
 * FR-020): {@code column=value} or {@code column in (v1, v2)}. A violation is {@code INVALID_INPUT}
 * and never echoes the column or a value.
 *
 * @param column the name of a user-defined Queue Manager column
 * @param equals the one value; given exactly when {@code in} is empty
 * @param in     the values, 1–{@value #MAX_IN_VALUES}
 */
public record ExportCondition(String column, Optional<String> equals, Optional<List<String>> in) {

    public static final int MAX_IN_VALUES = 50;

    private static final Pattern COLUMN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,63}$");

    /** The vendor allows only letters and digits in a filter value. */
    private static final Pattern VALUE = Pattern.compile("^[A-Za-z0-9]{1,200}$");

    public ExportCondition {
        if (column == null || !COLUMN.matcher(column).matches()) {
            throw ExportFilter.invalid("The column of a condition is not a letter followed by up"
                + " to 63 letters, digits or '_'");
        }
        equals = equals == null ? Optional.empty() : equals;
        in = in == null ? Optional.empty() : in;
        if (equals.isPresent() == in.isPresent()) {
            throw ExportFilter.invalid("A condition has exactly one of equals and in");
        }
        if (in.isPresent() && (in.get().isEmpty() || in.get().size() > MAX_IN_VALUES)) {
            throw ExportFilter.invalid("in takes 1 to " + MAX_IN_VALUES + " values");
        }
        equals.ifPresent(ExportCondition::checkValue);
        in.ifPresent(values -> values.forEach(ExportCondition::checkValue));
        in = in.map(List::copyOf);
    }

    private static void checkValue(String value) {
        if (value == null || !VALUE.matcher(value).matches()) {
            throw ExportFilter.invalid("A filter value is not 1 to 200 letters or digits");
        }
    }

    /** The condition in the vendor's filter grammar. */
    String render() {
        return equals.map(value -> column + "=" + value)
            .orElseGet(() -> column + " in (" + String.join(", ", in.orElseThrow()) + ")");
    }
}
