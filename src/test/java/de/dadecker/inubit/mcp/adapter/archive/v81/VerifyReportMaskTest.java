package de.dadecker.inubit.mcp.adapter.archive.v81;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.domain.port.ReportMask;
import de.dadecker.inubit.mcp.domain.port.ReportMask.Shown;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T013 and T014 (feature 029, research D-6 to D-9): what a verify report may show of a workflow
 * or module file, and what its notes say. The secrets are generated, and every check for one
 * is a boolean, so that no failure prints it.
 */
class VerifyReportMaskTest {

    private static final String MODULE = "dev/o/modules/AS2 Connector/Module-0100/module.xml";
    private static final String INDEX = "dev/o/modules/AS2 Connector/Module-0100/index.xml";
    private static final String WORKFLOW = "dev/o/workflows/GRP-02/Workflow-0001.xml";
    private static final String UNREADABLE =
        "the secret positions of this file cannot be determined";
    private static final String UNSUPPORTED = "masking is not supported for this file";
    private static final String TYPES = SecretPaths.VARIABLE_TYPES;

    private static final String HARMLESS = "name=\"p\" type=\"String\"";
    private static final String PASSWORD = "name=\"p\" type=\"Password\"";

    private static String differs(String path) {
        return "the value of " + path + " differs (not shown)";
    }

    private static String showsPlaceholder(String path) {
        return path + ": the server shows a placeholder, the values cannot be compared";
    }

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
    void documentsAreLeftOut() {
        String content = secret();
        assertLeftOut(shown("dev/o/modules/AS2 Connector/Module-0100/store.bin", content, content),
            UNSUPPORTED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "pwd"})
    void aShortPasswordIsMaskedAtItsPositionOnlyAndNamed(String password) {
        String plain = property("name=\"pwd-hint\" type=\"String\"", password);
        String sent = module(property("name=\"pwd\" type=\"Password\"", password) + plain);
        String server = module(property("name=\"pwd\" type=\"Password\"", "other") + plain);

        Shown shown = shown(MODULE, sent, server);

        assertContains(shown.sent(), "name=\"pwd\" type=\"Password\">${secret:pwd}<");
        assertContains(shown.server(), "name=\"pwd\" type=\"Password\">${secret:pwd}<");
        assertContains(shown.sent(), "name=\"pwd-hint\" type=\"String\">" + password + "<");
        assertThat(shown.notes()).containsExactly(differs("pwd"));
    }

    @Test
    void aCopyOfAPasswordInAPlainPropertyIsMaskedToo() {
        String start = secret();
        String end = secret();
        String file = module(property(PASSWORD, start + "&amp;" + end)
            + property("name=\"url\" type=\"String\"", "key=" + start + "&#38;" + end + ";x"));

        Shown shown = shown(MODULE, file, file);

        assertHidden(shown, start, end);
        assertContains(shown.sent(), ">key=${secret:p};x<");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anotherPlainOrAnEmptyValueOfTheServerIsNamedAsDifferent(boolean empty) {
        String other = empty ? "" : secret();

        Shown shown = shown(MODULE, module(property(PASSWORD, secret())),
            module(property(HARMLESS, other)));

        assertThat(shown.notes()).containsExactly(differs("p"));
    }

    @Test
    void aSentPasswordThatComesBackAsItsPlaceholderGetsNoNote() {
        Shown shown = shown(MODULE, module(property(PASSWORD, secret())),
            module(property(PASSWORD, "${secret:p}")));

        assertThat(shown.notes()).isEmpty();
    }

    @Test
    void aSentPlaceholderThatComesBackAsAPlainValueIsNamedAsDifferent() {
        Shown shown = shown(MODULE, module(property(HARMLESS, "${secret:p}")),
            module(property(HARMLESS, secret())));

        assertThat(shown.notes()).containsExactly(differs("p"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        Password | value | other       | differs
        Password | value | empty       | differs
        String   | empty | ${secret:p} | placeholder
        String   | value | ${secret:p} | placeholder
        """)
    void theNoteNamesThePropertyIfTheMaskedPlaceIsTheOnlyDifference(String type, String sent,
        String server, String note) {
        String marks = "name=\"p\" type=\"" + type + "\"";

        Shown shown = shown(MODULE, withState(marks, sent, secret()),
            withState(marks, server, secret()));

        assertThat(text(shown.sent()).equals(text(shown.server()))).isTrue();
        assertThat(shown.notes()).isEqualTo(notesOfP(note));
    }

    /**
     * The module with property {@code p} in {@code state}: "value" and "other" hold
     * {@code value}, "children" holds it below, "missing" leaves the property out.
     */
    private static String withState(String marks, String state, String value) {
        return module(switch (state) {
            case "missing" -> "";
            case "value", "other" -> property(marks, value);
            case "children" -> property(marks, property("name=\"c\"", value));
            case "empty" -> property(marks, "");
            default -> property(marks, state);
        });
    }

    private static List<String> notesOfP(String note) {
        return switch (note) {
            case "differs" -> List.of(differs("p"));
            case "placeholder" -> List.of(showsPlaceholder("p"));
            default -> List.of();
        };
    }

    /** Every row of the state table of data-model.md "Secret position" without a document. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        Password | value       | ${secret:p}     | none
        String   | value       | ${secret:p}     | placeholder
        String   | children    | ${secret:p}     | placeholder
        String   | empty       | ${secret:p}     | placeholder
        String   | ${secret:p} | ${secret:p}     | none
        String   | ${secret:p} | ${secret:other} | none
        Password | value       | value           | none
        Password | empty       | empty           | none
        Password | children    | children        | none
        Password | value       | other           | differs
        Password | value       | children        | differs
        Password | value       | empty           | differs
        Password | empty       | value           | differs
        Password | empty       | children        | differs
        String   | ${secret:p} | value           | differs
        String   | ${secret:p} | children        | differs
        String   | ${secret:p} | empty           | differs
        Password | value       | missing         | none
        Password | empty       | missing         | none
        Password | children    | missing         | none
        String   | ${secret:p} | missing         | none
        Password | missing     | value           | differs
        Password | missing     | empty           | differs
        Password | missing     | children        | differs
        String   | missing     | ${secret:p}     | none
        """)
    void theNoteOfASecretPositionFollowsTheStatesOfBothSides(String type, String sent,
        String server, String note) {
        String marks = "name=\"p\" type=\"" + type + "\"";
        String value = secret();
        String other = secret();

        Shown shown = shown(MODULE, withState(marks, sent, value),
            withState(marks, server, server.equals("other") ? other : value));

        assertHidden(shown, value, other);
        assertThat(shown.notes()).isEqualTo(notesOfP(note));
    }

    @Test
    void theOccurrencesOfAPathAreComparedInDocumentOrderAndNamedOnce() {
        String first = property(PASSWORD, secret());
        String second = property(PASSWORD, secret());

        assertThat(shown(MODULE, module(first + first + first), module(first + second + second))
            .notes()).containsExactly(differs("p"));
        assertThat(shown(MODULE, module(first + first), module(first)).notes()).isEmpty();
        assertThat(shown(MODULE, module(first), module(first + first)).notes())
            .containsExactly(differs("p"));
    }

    @Test
    void theAssignmentsAndVariableDefaultsOfAWorkflowAreNamedByTheirPaths() {
        String sent = workflow("isPassword=\"true\"", secret(), "is:password", secret());
        String server = workflow("isPassword=\"true\"", secret(), "is:password", secret());

        assertThat(shown(WORKFLOW, sent, server).notes()).containsExactly(
            differs("WorkflowModule(7)/Assignments/target"), differs("Variables/v"));
    }

    @Test
    void aPropertyThatDiffersOnlyInAMaskedCopyIsNamed() {
        String start = secret();
        String end = secret();
        String password = property(PASSWORD, start + end);
        String host = "name=\"host\" type=\"String\"";

        Shown shown = shown(MODULE,
            module(password + property("name=\"map\"", property(host, "a " + start + end))),
            module(password
                + property("name=\"map\"", property(host, "a " + start + "\n" + end))));

        assertThat(text(shown.sent()).equals(text(shown.server()))).isTrue();
        assertThat(shown.notes())
            .containsExactly("map/host: the difference is in a masked copy of a secret");
    }

    /** The mask of a verification whose module has the password {@code password}. */
    private static ReportMask maskKnowing(String password) {
        String file = module(property(PASSWORD, password));
        return new V81ImportArchives().reportMask(files(MODULE, file), files(MODULE, file));
    }

    private static byte[] bytes(String content) {
        return content.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void aCopyInAnotherFileIsMasked() {
        String password = "a" + secret(); // it names an element too, so it starts with a letter
        String element = "<" + password + ">";

        Shown shown = maskKnowing(password).other(bytes("key=" + password + "\n"),
            bytes(element + password + "</" + password + ">"));

        assertThat(text(shown.sent()).equals("key=${secret:p}\n")).isTrue();
        assertThat(text(shown.server()).equals(element + "${secret:p}</" + password + ">"))
            .isTrue();
        assertThat(shown.notes()).isEmpty();
        assertThat(shown.leftOut()).isEmpty();
    }

    @Test
    void anotherFileWithoutACopyComesBackAsItIsAndAMissingSideStaysMissing() {
        byte[] content = bytes("grüß &amp; <a>\r\n");

        Shown shown = maskKnowing(secret()).other(content, null);

        assertThat(shown.sent().orElseThrow()).isEqualTo(content);
        assertThat(shown.server()).isEmpty();
    }

    @Test
    void theValuesBelowAPropertyHiddenAsAWholeCountAsCopiesInAnotherFileToo() {
        String value = secret();
        String module = module(property(PASSWORD, property("name=\"c\"", value)));
        String index = "<Module><Comment>" + value + "</Comment></Module>";
        SortedMap<String, byte[]> files = files(MODULE, module);
        files.putAll(files(INDEX, index));

        Shown shown = new V81ImportArchives().reportMask(files, files).file(INDEX);

        assertHidden(shown, value);
    }

    @Test
    void aSecretPlaceWithoutANameLeavesOutOnlyItsFile() {
        String other = secret();
        String nameless = module(property("type=\"Password\"", secret())
            + property(PASSWORD, other));

        assertOnlyTheModuleIsLeftOut(nameless, nameless, other);
    }

    @Test
    void anEmptyPasswordWithABlankNameOnOneSideLeavesOutOnlyItsFile() {
        String password = secret();
        String file = module(property(PASSWORD, password));
        String blank = module(property(PASSWORD, password)
            + property("name=\" \" type=\"Password\"", ""));

        assertOnlyTheModuleIsLeftOut(file, blank, password);
    }

    /** The index entry, which repeats {@code password}, is still shown with the copy masked. */
    private static void assertOnlyTheModuleIsLeftOut(String sentModule, String serverModule,
        String password) {
        String index = "<Module><Comment>" + password + "</Comment></Module>";
        SortedMap<String, byte[]> sent = files(MODULE, sentModule);
        SortedMap<String, byte[]> server = files(MODULE, serverModule);
        sent.putAll(files(INDEX, index));
        server.putAll(files(INDEX, index));

        ReportMask mask = new V81ImportArchives().reportMask(sent, server);

        assertLeftOut(mask.file(MODULE), UNREADABLE);
        assertHidden(mask.file(INDEX), password);
    }

    private static String belongs(String path) {
        return path + ": some of the lines above belong to it";
    }

    /** The lines of both sides between the lines they start and end with in common. */
    private static String differingLines(Shown shown) {
        List<String> sent = text(shown.sent()).lines().toList();
        List<String> server = text(shown.server()).lines().toList();
        int shorter = Math.min(sent.size(), server.size());
        int start = 0;
        while (start < shorter && sent.get(start).equals(server.get(start))) {
            start++;
        }
        int end = 0;
        while (end < shorter - start && sent.get(sent.size() - 1 - end)
            .equals(server.get(server.size() - 1 - end))) {
            end++;
        }
        return String.join("\n", sent.subList(start, sent.size() - end)) + "\n"
            + String.join("\n", server.subList(start, server.size() - end));
    }

    /** Only the note names the place: no line that differs holds its name. */
    private static void assertNamedByTheNoteOnly(Shown shown, String name, String path) {
        assertThat(differingLines(shown).isBlank()).as("some lines differ").isFalse();
        assertThat(differingLines(shown).contains(name)).as("a differing line holds " + name)
            .isFalse();
        assertThat(shown.notes()).containsExactly(belongs(path));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aPropertyWhoseLaterLineDiffersIsNamedByANote(boolean withCopy) {
        String copied = secret();
        String first = withCopy ? "key=" + copied : "first";
        String sent = module(property(PASSWORD.replace("\"p\"", "\"pwd\""), copied)
            + property(HARMLESS, first + "\none"));

        Shown shown = shown(MODULE, sent, sent.replace("\none<", "\ntwo<"));

        assertHidden(shown, copied);
        assertNamedByTheNoteOnly(shown, "name=\"p\"", "p");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        map                         | p
        map                         | Module-0100(4)@@@DeMuxInput
        Module-0100(4)@@@DeMuxInput | p
        """)
    void aPropertyBelowAnotherOneWhoseLaterLineDiffersIsNamedByANote(String outer,
        String inner) {
        String sent = module(property("name=\"" + outer + "\"",
            property("name=\"" + inner + "\"", "first\none")));

        Shown shown = shown(MODULE, sent, sent.replace("\none<", "\ntwo<"));

        assertNamedByTheNoteOnly(shown, "name=", outer + "/" + inner);
    }

    @Test
    void aPropertyWithOtherElementsThanPropertiesInItIsNamedByANote() {
        String sent = module(property(HARMLESS, "<v>one</v>"));

        Shown shown = shown(MODULE, sent, sent.replace("one", "two"));

        assertNamedByTheNoteOnly(shown, "name=\"p\"", "p");
    }

    private static String assignment(String from) {
        return "<Workflow><WorkflowModule><ModuleId>7</ModuleId><copy>" + from
            + "<to variable=\"target\"/></copy></WorkflowModule></Workflow>";
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "<from><literal>one</literal></from>",
        "<from><xsl name=\"s\">first\none</xsl></from>",
        "<from variable=\"one\"/>"})
    void anAssignmentWhoseSourceDiffersIsNamedByANote(String from) {
        Shown shown = shown(WORKFLOW, assignment(from), assignment(from.replace("one", "two")));

        assertNamedByTheNoteOnly(shown, "target", "WorkflowModule(7)/Assignments/target");
    }

    private static String variable(String defaultValue) {
        return "<Workflow><Variable name=\"v\" type=\"String\"><Comment>c</Comment>" + defaultValue
            + "</Variable></Workflow>";
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        <DefaultValue>one</DefaultValue> | <DefaultValue>two</DefaultValue>
        <DefaultValue>one</DefaultValue> | ''
        ''                               | <DefaultValue>two</DefaultValue>
        """)
    void aVariableDefaultThatDiffersIsNamedByANote(String sent, String server) {
        Shown shown = shown(WORKFLOW, variable(sent), variable(server));

        assertNamedByTheNoteOnly(shown, "name=\"v\"", "Variables/v");
    }

    @Test
    void noNoteForAValueOnOneLineForAnEqualValueOrForAMapWithADifferenceBelowIt() {
        String sent = module(property(HARMLESS, "one")
            + property("name=\"lines\"", "first\nsecond")
            + property("name=\"map\"", property("name=\"key\"", "below-one")));

        Shown shown = shown(MODULE, sent, sent.replace(">one<", ">two<")
            .replace("below-one", "below-two"));

        assertThat(shown.notes()).isEmpty();
    }

    @Test
    void theValueOfAPasswordWithoutANameIsMaskedInAnotherFile() {
        String password = secret();
        String nameless = module(property("type=\"Password\"", password));

        assertOnlyTheModuleIsLeftOut(nameless, nameless, password);
    }

    @Test
    void anAssignmentAddsOnlyItsLiteralToTheCopies() {
        String literal = secret();
        String harmless = secret();
        SortedMap<String, byte[]> sent = files(WORKFLOW, assignment(
            "<from><literal isPassword=\"true\">" + literal + "</literal></from>"));
        SortedMap<String, byte[]> server = files(WORKFLOW, assignment(
            "<from><expression>" + harmless + "</expression></from>"));

        Shown shown = new V81ImportArchives().reportMask(sent, server)
            .other(bytes(literal + " " + harmless), null);

        assertThat(text(shown.sent())
            .equals("${secret:WorkflowModule(7)/Assignments/target} " + harmless)).isTrue();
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
