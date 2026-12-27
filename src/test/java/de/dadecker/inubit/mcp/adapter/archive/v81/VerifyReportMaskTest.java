package de.dadecker.inubit.mcp.adapter.archive.v81;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.domain.port.ReportMask;
import de.dadecker.inubit.mcp.domain.port.ReportMask.Shown;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T013 (feature 029, research D-6, D-7, D-8 "Unreadable"): what a verify report may show of a
 * workflow or module file. The secrets are generated, and every check for one is a boolean, so
 * that no failure prints it.
 */
class VerifyReportMaskTest {

    private static final String MODULE = "dev/o/modules/AS2 Connector/Module-0100/module.xml";
    private static final String INDEX = "dev/o/modules/AS2 Connector/Module-0100/index.xml";
    private static final String WORKFLOW = "dev/o/workflows/GRP-02/Workflow-0001.xml";
    private static final String UNREADABLE =
        "the secret positions of this file cannot be determined";
    private static final String UNSUPPORTED = "masking is not supported for this file";
    private static final String TYPES = SecretPaths.VARIABLE_TYPES;

    private static String secret() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String module(String properties) {
        return "<Properties version=\"4.1\">" + properties + "</Properties>";
    }

    private static String property(String attributes, String value) {
        return "<Property " + attributes + ">" + value + "</Property>";
    }

    private static String workflow(String literalAttribute, String literal, String variableType,
        String defaultValue) {
        return "<Workflow xmlns:is=\"" + TYPES + "\"><WorkflowModule><ModuleId>7</ModuleId>"
            + "<copy><from><literal " + literalAttribute + ">" + literal + "</literal></from>"
            + "<to variable=\"target\"/></copy></WorkflowModule>"
            + "<Variable name=\"v\" type=\"" + variableType + "\"><DefaultValue>" + defaultValue
            + "</DefaultValue></Variable></Workflow>";
    }

    private static SortedMap<String, byte[]> files(String path, String content) {
        SortedMap<String, byte[]> files = new TreeMap<>();
        if (content != null) {
            files.put(path, content.getBytes(StandardCharsets.UTF_8));
        }
        return files;
    }

    /** The mask of one file; a side that is {@code null} is missing. */
    private static Shown shown(String path, String sent, String server) {
        return new V81ImportArchives().reportMask(files(path, sent), files(path, server))
            .file(path);
    }

    private static String text(Optional<byte[]> side) {
        return new String(side.orElseThrow(), StandardCharsets.UTF_8);
    }

    private static void assertHidden(Shown shown, String... secrets) {
        String both = text(shown.sent()) + text(shown.server());
        for (String secret : secrets) {
            assertThat(both.contains(secret)).as("a secret value is shown").isFalse();
        }
    }

    private static void assertContains(Optional<byte[]> side, String expected) {
        assertThat(text(side).contains(expected)).as("shown content holds " + expected).isTrue();
    }

    private static void assertLeftOut(Shown shown, String reason) {
        assertThat(shown.leftOut()).contains(reason);
        assertThat(shown.sent()).isEmpty();
        assertThat(shown.server()).isEmpty();
    }

    @Test
    void aPlainPasswordAndKeyStoreOfBothSidesAreShownAsPlaceholders() {
        String password = secret();
        String keyStore = secret();
        String serverPassword = secret();
        String sent = module(property("name=\"pwd\" type=\"Password\"", password)
            + property("name=\"store\" type=\"KeyStore\"", keyStore));

        Shown shown = shown(MODULE, sent, sent.replace(password, serverPassword));

        assertHidden(shown, password, keyStore, serverPassword);
        assertContains(shown.sent(), "${secret:pwd}");
        assertContains(shown.sent(), "${secret:store}");
        assertContains(shown.server(), "${secret:pwd}");
    }

    @Test
    void aPasswordLiteralAndVariableDefaultAreShownAsPlaceholders() {
        String literal = secret();
        String defaultValue = secret();
        String sent = workflow("isPassword=\"true\"", literal, "is:password", defaultValue);

        Shown shown = shown(WORKFLOW, sent, sent);

        assertHidden(shown, literal, defaultValue);
        assertContains(shown.sent(), "${secret:WorkflowModule(7)/Assignments/target}");
        assertContains(shown.server(), "${secret:Variables/v}");
    }

    @Test
    void theDifferingPlainPropertyStaysReadableWithItsName() {
        String password = secret();
        String sent = module(property("name=\"pwd\" type=\"Password\"", password)
            + property("name=\"host\" type=\"String\"", "one.example.test"));

        Shown shown = shown(MODULE, sent, sent.replace("one.example", "two.example"));

        assertHidden(shown, password);
        assertContains(shown.sent(), "name=\"host\" type=\"String\">one.example.test<");
        assertContains(shown.server(), "name=\"host\" type=\"String\">two.example.test<");
        assertThat(shown.leftOut()).isEmpty();
    }

    @Test
    void noLineOfAKeyStoreOfSeveralLinesIsShown() {
        String first = secret();
        String second = secret();
        String sent = module(property("name=\"store\" type=\"KeyStore\"",
            first + "\n" + second));

        Shown shown = shown(MODULE, sent, sent);

        assertHidden(shown, first, second);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sent value", "other value", "sent placeholder"})
    void aPlainValueOfTheServerAtASecretPositionIsNotShown(String situation) {
        String value = secret();
        String other = secret();
        String sentValue = situation.equals("sent placeholder") ? "${secret:label}" : value;
        String type = situation.equals("sent placeholder") ? "String" : "Password";
        String serverValue = situation.equals("sent value") ? value : other;

        Shown shown = shown(MODULE,
            module(property("name=\"label\" type=\"" + type + "\"", sentValue)),
            module(property("name=\"label\" type=\"String\"", serverValue)));

        assertHidden(shown, value, other);
        assertContains(shown.server(), ">${secret:label}<");
    }

    @Test
    void aSentPlainValueIsNotShownIfTheServerShowsItsPlaceholder() {
        String value = secret();

        Shown shown = shown(MODULE, module(property("name=\"label\" type=\"String\"", value)),
            module(property("name=\"label\" type=\"String\"", "${secret:label}")));

        assertHidden(shown, value);
        assertContains(shown.sent(), ">${secret:label}<");
    }

    @Test
    void aPropertyWithChildrenOnOneSideHidesTheOtherSide() {
        String below = secret();
        String flat = secret();
        String nested = module(property("name=\"map\" type=\"Map\"",
            property("name=\"key\" type=\"Password\"", below)));

        Shown shown = shown(MODULE, nested,
            module(property("name=\"map\" type=\"String\"", flat)));

        assertHidden(shown, below, flat);
        assertContains(shown.sent(), "name=\"key\"");
        assertContains(shown.server(), ">${secret:map}<");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        name="p" type="Password"
        name="p" type="KeyStore"
        name="p" type="String" encrypted="true"
        name="p" type="InternalDocument" documentName="a.p12"
        """)
    void anEmptyMarkedPropertyHidesThePlainValueOfTheOtherSide(String marks) {
        String value = secret();

        Shown shown = shown(MODULE, module(property(marks, "")),
            module(property("name=\"p\" type=\"String\"", value)));

        assertHidden(shown, value);
        assertContains(shown.server(), ">${secret:p}<");
    }

    @Test
    void anEmptyPropertyBelowTheSourceVariablesHidesThePlainValueOfTheOtherSide() {
        String value = secret();

        Shown shown = shown(MODULE,
            module(property("name=\"xslt.sourceVariables\" type=\"Map\"",
                property("name=\"p\"", ""))),
            module(property("name=\"xslt.sourceVariables\" type=\"Map\"",
                property("name=\"p\"", value))));

        assertHidden(shown, value);
    }

    @Test
    void aMapBelowTheSourceVariablesKeepsTheNamesBelowIt() {
        String value = secret();
        String sent = module(property("name=\"xslt.sourceVariables\" type=\"Map\"",
            property("name=\"inner\" type=\"Map\"", property("name=\"key\"", value))));

        Shown shown = shown(MODULE, sent, sent);

        assertHidden(shown, value);
        assertContains(shown.sent(), "name=\"key\"");
    }

    @Test
    void anEmptyPasswordLiteralAndDefaultHideThePlainValuesOfTheOtherSide() {
        String literal = secret();
        String defaultValue = secret();

        Shown shown = shown(WORKFLOW, workflow("isPassword=\"true\"", "", "is:password", ""),
            workflow("isPassword=\"false\"", literal, "is:string", defaultValue));

        assertHidden(shown, literal, defaultValue);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aPasswordVariableWithoutADefaultHidesThePlainDefaultOfTheOtherSide(boolean swapped) {
        String value = secret();
        String without = "<Workflow xmlns:is=\"" + TYPES + "\">"
            + "<Variable name=\"v\" type=\"is:password\"/></Workflow>";
        String plain = without.replace("is:password\"/>",
            "is:string\"><DefaultValue>" + value + "</DefaultValue></Variable>");

        Shown shown = shown(WORKFLOW, swapped ? plain : without, swapped ? without : plain);

        assertHidden(shown, value);
        assertContains(swapped ? shown.sent() : shown.server(), ">${secret:Variables/v}<");
        assertThat(text(swapped ? shown.server() : shown.sent()).contains("DefaultValue"))
            .isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "name=\"p\" type=\"Password\"",
        "name=\"p\" type=\"KeyStore\"",
        "name=\"p\" type=\"Map\" encrypted=\"true\""})
    void aMarkedPropertyWithPropertiesBelowItIsHiddenAsAWhole(String marks) {
        String value = secret();
        String sent = module(property(marks, property("name=\"c\"", value)));

        Shown shown = shown(MODULE, sent, sent);

        assertHidden(shown, value);
        assertContains(shown.sent(), ">${secret:p}<");
    }

    @Test
    void aTextLikeAFileReferenceWhereTheImportResolvesNoneIsHidden() {
        String literal = secret();
        String defaultValue = secret();
        String nested = secret();
        String file = workflow("isPassword=\"true\"", "@file:" + literal, "is:password",
            "@file:" + defaultValue);
        String properties = module(property("name=\"map\" type=\"Map\"",
            property("name=\"key\"", "@file:" + nested)));

        assertHidden(shown(WORKFLOW, file, file), literal, defaultValue);
        assertHidden(shown(MODULE, properties, properties), nested);
    }

    @Test
    void anEmptyMarkOfTheServerHidesThePlainValueThatWasSent() {
        String value = secret();

        Shown shown = shown(MODULE, module(property("name=\"p\" type=\"String\"", value)),
            module(property("name=\"p\" type=\"Password\"", "")));

        assertHidden(shown, value);
    }

    @Test
    void aMarkedValueWithElementsInsideIsHidden() {
        String value = secret();
        String sent = module(property("name=\"p\" type=\"Password\"", "<v>" + value + "</v>"));

        Shown shown = shown(MODULE, sent, sent);

        assertHidden(shown, value);
    }

    @Test
    void aFileReferenceStaysAndHidesThePlainValueOfTheOtherSide() {
        String value = secret();

        Shown shown = shown(MODULE, module(property("name=\"doc\"", "@file:doc.xml")),
            module(property("name=\"doc\"", value)));

        assertHidden(shown, value);
        assertContains(shown.sent(), ">@file:doc.xml<");
    }

    @Test
    void anIndexEntryIsShownNormalized() {
        String index = "<Module><ModuleName>Module-0100</ModuleName></Module>";

        Shown shown = shown(INDEX, index, index);

        assertContains(shown.sent(), "\n  <ModuleName>Module-0100</ModuleName>\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {MODULE, INDEX, WORKFLOW})
    void aFileThatCannotBeReadOnOneSideIsLeftOutOnBoth(String path) {
        String readable = "<Properties/>";
        String broken = "<Properties>" + secret();

        assertLeftOut(shown(path, broken, readable), UNREADABLE);
        assertLeftOut(shown(path, readable, broken), UNREADABLE);
    }

    @Test
    void aFileMissingOnOneSideIsMaskedOnTheOther() {
        String password = secret();
        String file = module(property("name=\"pwd\" type=\"Password\"", password));

        Shown unsent = shown(MODULE, null, file);
        Shown missing = shown(MODULE, file, null);

        assertThat(unsent.sent()).isEmpty();
        assertThat(missing.server()).isEmpty();
        assertThat(text(unsent.server()).contains(password)).isFalse();
        assertThat(text(missing.sent()).contains(password)).isFalse();
    }

    @Test
    void documentsAndOtherFilesAreLeftOut() {
        String content = secret();
        ReportMask mask = new V81ImportArchives().reportMask(new TreeMap<>(), new TreeMap<>());

        assertLeftOut(shown("dev/o/modules/AS2 Connector/Module-0100/store.bin", content, content),
            UNSUPPORTED);
        assertLeftOut(mask.other(content.getBytes(StandardCharsets.UTF_8), null), UNSUPPORTED);
    }

    @Test
    void theTextOfAMaskAndOfWhatItShowsHoldsNoContent() {
        String value = secret();
        String file = module(property("name=\"host\" type=\"String\"", value));
        ReportMask mask = new V81ImportArchives().reportMask(files(MODULE, file),
            files(MODULE, file));

        assertThat(mask.toString()).isEqualTo("VerifyReportMask[1 sent, 1 server files]");
        assertThat(mask.file(MODULE).toString().contains(value)).isFalse();
    }
}
