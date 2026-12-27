package de.dadecker.inubit.mcp.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Feature 022 (T070, research D-5, FR-020): the structured run-time data export filter. */
class ExportFilterTest {

    private static ExportCondition equalTo(String column, String value) {
        return new ExportCondition(column, Optional.ofNullable(value), Optional.empty());
    }

    private static ExportCondition oneOf(String column, List<String> values) {
        return new ExportCondition(column, Optional.empty(), Optional.of(values));
    }

    private static void assertInvalidInput(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ToolErrorException.class,
            e -> assertThat(e.error().code()).isEqualTo(ErrorCode.INVALID_INPUT));
    }

    @Test
    void conditionsAreJoinedWithAndInTheirOrder() {
        ExportFilter filter = new ExportFilter(List.of(equalTo("orderKey", "A1"),
            oneOf("Region_2", List.of("north", "south"))));

        assertThat(filter.render()).isEqualTo("orderKey=A1 AND Region_2 in (north, south)");
    }

    @Test
    void anInListWithOneValueKeepsTheListForm() {
        assertThat(new ExportFilter(List.of(oneOf("c", List.of("a")))).render())
            .isEqualTo("c in (a)");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "1c", "_c", "c-d", "c.d", "c d", "c'", "c=d", "c)", "c\n", "ä"})
    void columnsOutsideTheRuleAreRejected(String column) {
        assertInvalidInput(() -> equalTo(column, "v"));
        assertInvalidInput(() -> oneOf(column, List.of("v")));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "a b", "a-b", "a_b", "a.b", "a'b", "a\"b", "a,b", "a(b",
        "a)b", "a=b", "a$b", "a%b", "a!b", "a^b", "a&b", "a|b", "a<b", "a>b", "a;b", "a*b",
        "a?b", "a/b", "a\\b", "a\n", "a\0", "ä"})
    void valuesOtherThanLettersAndDigitsAreRejected(String value) {
        assertInvalidInput(() -> equalTo("c", value));
        assertInvalidInput(() -> oneOf("c", Arrays.asList("ok", value)));
    }

    @Test
    void aRejectionNeverEchoesTheValue() {
        assertThatThrownBy(() -> equalTo("c", "planted-value"))
            .hasMessageNotContaining("planted");
        assertThatThrownBy(() -> equalTo("planted-column", "v"))
            .hasMessageNotContaining("planted");
    }

    @Test
    void columnsAreAtMost64Characters() {
        assertThat(equalTo("c".repeat(64), "v").column()).hasSize(64);
        assertInvalidInput(() -> equalTo("c".repeat(65), "v"));
    }

    @Test
    void valuesAreAtMost200Characters() {
        assertThat(equalTo("c", "v".repeat(200)).equals()).contains("v".repeat(200));
        assertInvalidInput(() -> equalTo("c", "v".repeat(201)));
        assertInvalidInput(() -> oneOf("c", List.of("v".repeat(201))));
    }

    @Test
    void anInListHoldsOneToFiftyValues() {
        assertThat(oneOf("c", Collections.nCopies(50, "v")).in()).hasValueSatisfying(
            values -> assertThat(values).hasSize(50));
        assertInvalidInput(() -> oneOf("c", List.of()));
        assertInvalidInput(() -> oneOf("c", Collections.nCopies(51, "v")));
    }

    @Test
    void aConditionHasExactlyOneOfEqualsAndIn() {
        assertInvalidInput(() -> new ExportCondition("c", Optional.empty(), Optional.empty()));
        assertInvalidInput(() -> new ExportCondition("c", Optional.of("v"),
            Optional.of(List.of("v"))));
        assertInvalidInput(() -> new ExportCondition("c", null, null));
    }

    @Test
    void aFilterHoldsOneToTenConditions() {
        ExportCondition condition = equalTo("c", "v");

        assertThat(new ExportFilter(Collections.nCopies(10, condition)).conditions()).hasSize(10);
        assertInvalidInput(() -> new ExportFilter(null));
        assertInvalidInput(() -> new ExportFilter(List.of()));
        assertInvalidInput(() -> new ExportFilter(Collections.nCopies(11, condition)));
        assertInvalidInput(() -> new ExportFilter(Arrays.asList(condition, null)));
    }
}
