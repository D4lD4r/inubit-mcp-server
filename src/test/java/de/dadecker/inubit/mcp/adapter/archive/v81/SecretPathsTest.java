package de.dadecker.inubit.mcp.adapter.archive.v81;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.adapter.archive.v81.XmlTree.Element;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * T011 (feature 029, research D-7): the places a caller forces the walk to treat as secret, and
 * which places the walk calls marked as secret whatever their value is.
 */
class SecretPathsTest {

    private static final String REPLACED = "replaced";

    /** What the walk asked about one place. */
    private record Asked(String value, boolean marked) {
    }

    private final Map<String, Asked> asked = new LinkedHashMap<>();
    private final List<String> replaced = new ArrayList<>();

    private SecretPaths forcing(SecretPaths.Forced forced) {
        return new SecretPaths((artifact, path, kind, value) -> {
            replaced.add(path);
            return REPLACED;
        }, (path, value, marked, holdsProperties) -> {
            asked.put(path, new Asked(value, marked));
            return forced.test(path, value, marked, holdsProperties);
        });
    }

    private SecretPaths forcingPaths(String... paths) {
        Set<String> forced = Set.of(paths);
        return forcing((path, value, marked, holdsProperties) -> forced.contains(path));
    }

    private static Element xml(String xml) {
        return XmlTree.parse(xml.getBytes(StandardCharsets.UTF_8)).root();
    }

    private static String text(Element element) {
        return new String(XmlNormalizer.normalize(element), StandardCharsets.UTF_8);
    }

    /** The texts of the elements below {@code element} that have no child element. */
    private static List<String> leaves(Element element) {
        List<String> leaves = new ArrayList<>();
        element.elements().forEach(child -> {
            if (child.hasElements()) {
                leaves.addAll(leaves(child));
            } else {
                leaves.add(child.text());
            }
        });
        return leaves;
    }

    @Test
    void aForcedPropertyIsReplacedWhateverItsTypeNameOrLength() {
        Element properties = xml("<Properties>"
            + "<Property name='harmless' type='String'>a</Property>"
            + "<Property name='Node(1)@@@DeMuxInput' type='String'>condition</Property>"
            + "<Property name='DefaultOutput'>out</Property>"
            + "<Property name='empty' type='Integer'/>"
            + "</Properties>");

        Element walked = forcingPaths("harmless", "Node(1)@@@DeMuxInput", "DefaultOutput",
            "empty").module("M", properties);

        assertThat(replaced).containsExactly("harmless", "Node(1)@@@DeMuxInput",
            "DefaultOutput", "empty");
        assertThat(leaves(walked)).containsOnly(REPLACED).hasSize(4);
    }

    @Test
    void aForcedPropertyWithChildElementsIsReplacedAsAWhole() {
        Element properties = xml("<Properties><Property name='map' type='Map'>"
            + "<Property name='one'>1</Property><Property name='two'>2</Property>"
            + "</Property></Properties>");

        Element walked = forcingPaths("map").module("M", properties);

        assertThat(replaced).containsExactly("map");
        assertThat(leaves(walked)).containsExactly(REPLACED);
    }

    @Test
    void aForcedPathBelowADemultiplexerStructureIsReplaced() {
        Element properties = xml("<Properties><Property name='namespacesMap' type='Map'>"
            + "<Property name='forced'>a</Property><Property name='xslt.source'>b</Property>"
            + "</Property></Properties>");

        Element walked = forcingPaths("namespacesMap/forced").module("M", properties);

        assertThat(replaced).containsExactly("namespacesMap/forced");
        assertThat(leaves(walked)).containsExactly(REPLACED, "b");
    }

    @Test
    void aPropertyBelowAnotherChildOfAPropertyIsAskedForToo() {
        Element properties = xml("<Properties><Property name='map' type='Map'><entry>"
            + "<Property name='nested' type='Password'>a</Property>"
            + "<Property name='forced'>b</Property>"
            + "</entry></Property></Properties>");

        Element walked = forcingPaths("map/forced").module("M", properties);

        assertThat(asked).containsKeys("map/nested", "map/forced");
        assertThat(replaced).containsExactly("map/forced");
        assertThat(leaves(walked)).containsExactly("a", REPLACED);
    }

    @Test
    void everyOccurrenceOfAForcedPathIsReplaced() {
        Element properties = xml("<Properties><Property name='twice'>a</Property>"
            + "<Property name='twice'/></Properties>");

        Element walked = forcingPaths("twice").module("M", properties);

        assertThat(leaves(walked)).containsExactly(REPLACED, REPLACED);
    }

    @Test
    void forcedLiteralsAndVariableDefaultsAreReplaced() {
        Element workflow = xml("<Workflow><WorkflowModule><ModuleId>7</ModuleId>"
            + "<copy><from><literal>a</literal></from><to variable='target'/></copy>"
            + "</WorkflowModule>"
            + "<Variable name='plain' type='xs:string'><DefaultValue/></Variable></Workflow>");

        Element walked = forcingPaths("WorkflowModule(7)/Assignments/target",
            "Variables/plain").workflow("W", workflow);

        assertThat(replaced).containsExactly("WorkflowModule(7)/Assignments/target",
            "Variables/plain");
        assertThat(text(walked)).contains("<literal>" + REPLACED + "</literal>",
            "<DefaultValue>" + REPLACED + "</DefaultValue>");
    }

    @Test
    void aPredicateOnTheValueFindsAPlaceholderInAHarmlessProperty() {
        String placeholder = "${secret:elsewhere}";
        Element properties = xml("<Properties><Property name='label' type='String'>"
            + placeholder + "</Property></Properties>");

        forcing((path, value, marked, holdsProperties) -> value.equals(placeholder))
            .module("M", properties);

        assertThat(replaced).containsExactly("label");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        true  | p                             | name='p' type='Password'
        true  | p                             | name='p' type='KeyStore'
        true  | p                             | name='p' type='String' encrypted='true'
        true  | p                             | name='p' type='InternalDocument' documentName='a.p12'
        false | p                             | name='p' type='InternalDocument' documentName='a.xml'
        false | p                             | name='p' type='String' encrypted='false'
        false | certificate                   | name='certificate' type='X509'
        false | smime.keystore.data           | name='smime.keystore.data'
        """)
    void aPropertyIsMarkedByItsTypeAndAttributesAlsoWhenEmpty(boolean marked, String path,
        String attributes) {
        for (String value : List.of("", UUID.randomUUID().toString())) {
            forcingPaths().module("M", xml("<Properties><Property " + attributes + ">" + value
                + "</Property></Properties>"));

            assertThat(asked.get(path).marked()).isEqualTo(marked);
            assertThat(asked.get(path).value().equals(value)).isTrue();
        }
    }

    @Test
    void everyPropertyBelowTheSourceVariablesIsMarkedAlsoWhenEmpty() {
        forcingPaths().module("M", xml("<Properties>"
            + "<Property name='xslt.sourceVariables' type='Map'>"
            + "<Property name='empty'/><Property name='DefaultOutput'>a</Property>"
            + "<entry><Property name='wrapped'/></entry>"
            + "</Property></Properties>"));

        assertThat(asked.get("xslt.sourceVariables/empty").marked()).isTrue();
        assertThat(asked.get("xslt.sourceVariables/DefaultOutput").marked()).isTrue();
        assertThat(asked.get("xslt.sourceVariables/wrapped").marked()).isTrue();
        assertThat(asked.get("xslt.sourceVariables").marked()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"true, isPassword='true', is:password", "false, isPassword='false', is:string"})
    void literalsAndVariableDefaultsAreMarkedAsPasswordsAlsoWhenEmpty(boolean marked,
        String literalAttribute, String variableType) {
        for (String value : List.of("", UUID.randomUUID().toString())) {
            forcingPaths().workflow("W", xml(
                "<Workflow xmlns:is='" + SecretPaths.VARIABLE_TYPES + "'>"
                    + "<copy><from><literal " + literalAttribute + ">" + value
                    + "</literal></from><to variable='target'/></copy>"
                    + "<Variable name='v' type='" + variableType + "'><DefaultValue>" + value
                    + "</DefaultValue></Variable></Workflow>"));

            assertThat(asked.get("Assignments/target").marked()).isEqualTo(marked);
            assertThat(asked.get("Variables/v").marked()).isEqualTo(marked);
        }
    }
}
