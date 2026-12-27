package de.dadecker.inubit.mcp.adapter.archive.v81;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.ReportMask;
import de.dadecker.inubit.mcp.domain.port.ReportMask.Shown;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T013 to T016 (feature 029, research D-6 to D-9): what a verify report may show of a workflow,
 * module or document file, and what its notes say. The secrets are generated, and every check
 * for one is a boolean, so that no failure prints it.
 */
class VerifyReportMaskTest {

    private static final String MODULE = "dev/o/modules/AS2 Connector/Module-0100/module.xml";
    private static final String INDEX = "dev/o/modules/AS2 Connector/Module-0100/index.xml";
    private static final String WORKFLOW = "dev/o/workflows/GRP-02/Workflow-0001.xml";
    private static final String UNREADABLE =
        "the secret positions of this file cannot be determined";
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
        return new V81ImportArchives().reportMask(files(path, sent), files(path, server), List.of())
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
        return new V81ImportArchives().reportMask(files(MODULE, file), files(MODULE, file),
            List.of());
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

        Shown shown = new V81ImportArchives().reportMask(files, files, List.of()).file(INDEX);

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

        ReportMask mask = new V81ImportArchives().reportMask(sent, server, List.of());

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

        Shown shown = new V81ImportArchives().reportMask(sent, server, List.of())
            .other(bytes(literal + " " + harmless), null);

        assertThat(text(shown.sent())
            .equals("${secret:WorkflowModule(7)/Assignments/target} " + harmless)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"<!--one-->", "<?one?>",
        "<Property name=\"key\">k</Property><!--one-->"})
    void aCommentOrInstructionInAPropertyThatDiffersIsNamedByANote(String content) {
        String sent = module(property(HARMLESS, content));

        Shown shown = shown(MODULE, sent, sent.replace("one", "two"));

        assertNamedByTheNoteOnly(shown, "name=\"p\"", "p");
    }

    // --- documents behind @file: (T016) ---------------------------------------------------------

    private static final String FOLDER = MODULE.substring(0, MODULE.lastIndexOf('/') + 1);
    private static final String DOCUMENT = FOLDER + "p.xml";
    private static final String OTHER_DOCUMENT = FOLDER + "q.xml";
    private static final String XML_DOCUMENT = "name=\"p\" type=\"XmlDocument\"";

    private static String secretReason(String path) {
        return path + " of " + MODULE + " refers to it and is secret";
    }

    private static String unreferred() {
        return "no property of " + MODULE + " refers to it";
    }

    private static String cameBack(String path, String document) {
        return path + ": sent as a reference to " + document + ", the server shows a placeholder";
    }

    /** A freshly generated PEM private key. */
    private static String pem() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            byte[] key = generator.generateKeyPair().getPrivate().getEncoded();
            return "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder(64,
                "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(key)
                + "\n-----END PRIVATE KEY-----";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A freshly generated, empty PKCS#12 keystore. */
    private static byte[] keyStore() {
        try {
            KeyStore store = KeyStore.getInstance("PKCS12");
            store.load(null, null);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            store.store(bytes, secret().toCharArray());
            return bytes.toByteArray();
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String document(String content) {
        return "<doc>" + content + "</doc>";
    }

    /** The module with {@code properties} and, if given, its document {@code p.xml}. */
    private static SortedMap<String, byte[]> side(String properties, String document) {
        SortedMap<String, byte[]> side = files(MODULE, module(properties));
        side.putAll(files(DOCUMENT, document));
        return side;
    }

    private static ReportMask mask(SortedMap<String, byte[]> sent,
        SortedMap<String, byte[]> server) {
        return new V81ImportArchives().reportMask(sent, server, List.of());
    }

    @Test
    void aDocumentBehindAHarmlessPropertyStaysReadable() {
        String reference = property(XML_DOCUMENT, "@file:p.xml");

        ReportMask mask = mask(side(reference, document("one")), side(reference, document("two")));

        assertContains(mask.file(DOCUMENT).sent(), "<doc>one</doc>");
        assertContains(mask.file(DOCUMENT).server(), "<doc>two</doc>");
        assertThat(mask.file(DOCUMENT).notes()).isEmpty();
        assertContains(mask.file(MODULE).sent(), "@file:p.xml");
        assertThat(mask.secretDocuments()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aDocumentWithAPrivateKeyIsLeftOutWhateverTheReExportShows(boolean lacksTheProperty) {
        String server = lacksTheProperty ? ""
            : property(XML_DOCUMENT, "${secret:p}");

        ReportMask mask = mask(side(property(XML_DOCUMENT, "@file:p.xml"), document(pem())),
            side(server, null));

        assertLeftOut(mask.file(DOCUMENT), secretReason("p"));
        assertThat(mask.secretDocuments()).containsExactly(entry(DOCUMENT, secretReason("p")));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anInternalDocumentWithAKeyStoreIsLeftOutWhateverTheReExportShows(
        boolean lacksTheProperty) {
        String attributes = "name=\"p\" type=\"InternalDocument\" documentName=\"a.bin\"";
        SortedMap<String, byte[]> sent = side(property(attributes, "@file:p.bin"), null);
        sent.put(FOLDER + "p.bin", keyStore());
        String server = lacksTheProperty ? "" : property(attributes, "${secret:p}");

        ReportMask mask = mask(sent, side(server, null));

        assertLeftOut(mask.file(FOLDER + "p.bin"), secretReason("p"));
        assertThat(mask.secretDocuments()).containsOnlyKeys(FOLDER + "p.bin");
    }

    @Test
    void aDocumentThatNoModuleRefersToIsLeftOut() {
        String nested = property("name=\"map\"", property("name=\"p\"", "@file:p.xml"));
        String content = document("one");

        ReportMask mask = mask(side(nested, content), side(nested, content));

        assertLeftOut(mask.file(DOCUMENT), unreferred());
        assertThat(mask.secretDocuments()).isEmpty();
        assertLeftOut(mask(files(DOCUMENT, content), files(DOCUMENT, null)).file(DOCUMENT),
            unreferred());
    }

    @Test
    void allDocumentsOfAModuleThatCannotBeReadAreLeftOut() {
        SortedMap<String, byte[]> sent =
            side(property(XML_DOCUMENT, "@file:p.xml"), document("one"));
        sent.put(OTHER_DOCUMENT, bytes(document("two")));
        SortedMap<String, byte[]> server = files(MODULE, "<Properties");
        String reason = "the secret positions of " + MODULE + " cannot be determined";

        ReportMask mask = mask(sent, server);

        assertLeftOut(mask.file(DOCUMENT), reason);
        assertLeftOut(mask.file(OTHER_DOCUMENT), reason);
        assertThat(mask.secretDocuments()).isEmpty();
    }

    @Test
    void eachDocumentBehindASecretPositionIsNamedAlsoIfItIsEqual() {
        String properties = property(PASSWORD.replace("\"p\"", "\"pwd\""), "@file:q.xml")
            + property(XML_DOCUMENT, "@file:p.xml")
            + property("name=\"harmless\"", "@file:r.xml");
        SortedMap<String, byte[]> sent = side(properties, document(pem()));
        sent.put(OTHER_DOCUMENT, bytes(document("two")));
        sent.put(FOLDER + "r.xml", bytes(document("three")));

        ReportMask mask = mask(sent, new TreeMap<>(sent));

        assertThat(mask.secretDocuments()).containsExactly(entry(DOCUMENT, secretReason("p")),
            entry(OTHER_DOCUMENT, secretReason("pwd")));
        assertLeftOut(mask.file(DOCUMENT), secretReason("p"));
        assertContains(mask.file(FOLDER + "r.xml").sent(), "three");
    }

    @Test
    void aDocumentThatIsMissingOnTheSideThatRefersToItIsTakenAsSecret() {
        String reference = property(XML_DOCUMENT, "@file:p.xml");
        String plain = secret();

        ReportMask mask = mask(side(reference, null),
            side(property(XML_DOCUMENT, plain), null));

        assertHidden(mask.file(MODULE), plain);
    }

    @Test
    void theContentOfASecretDocumentIsMaskedWhereItIsCopied() {
        String content = secret();
        SortedMap<String, byte[]> sent = side(property(
            PASSWORD.replace("\"p\"", "\"pwd\""), "@file:p.xml"), content);
        byte[] binary = bytes(secret());
        sent.put(MODULE, bytes(module(property(PASSWORD, "@file:p.xml") + property(
            "name=\"q\" type=\"InternalDocument\" encrypted=\"true\"", "@file:q.bin"))));
        sent.put(FOLDER + "q.bin", binary);
        String encoded = Base64.getEncoder().encodeToString(binary);

        Shown shown = mask(sent, files(MODULE, null))
            .other(bytes(content + " " + encoded), null);

        assertThat(text(shown.sent()).equals("${secret:p} ${secret:q}")).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        type="Password"
        name="" type="Password"
        name=" " type="Password"
        type="XmlDocument"
        """)
    void aSecretDocumentPropertyWithoutANameStillGivesAMaskOfTheOtherFiles(String marks) {
        String key = pem();

        assertOtherModuleIsStillShown(marks, document(key), key);
    }

    /** A second module, which repeats {@code copy}, is still shown with the copy masked. */
    private static void assertOtherModuleIsStillShown(String marks, String content,
        String copy) {
        String other = "dev/o/modules/AS2 Connector/Module-0200/module.xml";
        SortedMap<String, byte[]> sent = side(property(marks, "@file:p.xml"), content);
        sent.putAll(files(other, module(property("name=\"note\"", content))));

        ReportMask mask = mask(sent, new TreeMap<>(sent));

        assertThat(mask.file(DOCUMENT).leftOut()).isPresent();
        mask.secretDocuments().values()
            .forEach(reason -> assertThat(reason).startsWith("? of "));
        assertHidden(mask.file(other), copy);
        assertContains(mask.file(other).sent(), "${secret:?}");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aLeftoverDocumentWithAKeyIsLeftOutIfTheOtherSideRefersToItsName(boolean swapped) {
        String key = pem();
        SortedMap<String, byte[]> leftover = side("", document(key));
        SortedMap<String, byte[]> referring =
            side(property(XML_DOCUMENT, "@file:p.xml"), document("one"));

        ReportMask mask =
            mask(swapped ? referring : leftover, swapped ? leftover : referring);

        assertLeftOut(mask.file(DOCUMENT), secretReason("p"));
        Shown copy = mask.other(bytes(document(key)), null);
        assertThat(text(copy.sent()).contains(key)).as("the key is shown").isFalse();
        assertThat(mask.secretDocuments().containsKey(DOCUMENT)).isEqualTo(swapped);
    }

    /** What stands in the property {@code p} on one side, and the document it may refer to. */
    private static SortedMap<String, byte[]> state(String state, String plain, String key) {
        String value = switch (state) {
            case "plain" -> plain;
            case "empty" -> "";
            case "placeholder" -> "${secret:p}";
            case "reference" -> "@file:p.xml";
            case "other reference" -> "@file:q.xml";
            case "children" -> property("name=\"key\"", plain);
            case "missing" -> null;
            default -> throw new IllegalArgumentException(state);
        };
        SortedMap<String, byte[]> side = side(
            value == null ? "" : property(XML_DOCUMENT, value),
            state.equals("reference") ? document(key) : null);
        if (state.equals("other reference")) {
            side.put(OTHER_DOCUMENT, bytes(document("harmless")));
        }
        return side;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        plain       | reference       | differs
        empty       | reference       | differs
        placeholder | reference       | differs
        reference   | reference       | none
        reference   | placeholder     | came back
        reference   | other reference | differs
        reference   | plain           | differs
        reference   | empty           | differs
        reference   | children        | differs
        reference   | missing         | none
        missing     | reference       | differs
        """)
    void everyStateWithADocumentReferenceAtASecretPosition(String before, String after,
        String note) {
        String plain = secret();
        String key = pem();
        SortedMap<String, byte[]> sent = state(before, plain, key);
        SortedMap<String, byte[]> server = state(after, plain, key);

        ReportMask mask = mask(sent, server);

        Shown module = mask.file(MODULE);
        assertHidden(module, plain);
        assertThat(module.notes()).isEqualTo(switch (note) {
            case "none" -> List.of();
            case "differs" -> List.of(differs("p"));
            case "came back" -> List.of(cameBack("p", DOCUMENT));
            default -> throw new IllegalArgumentException(note);
        });
        for (String path : List.of(DOCUMENT, OTHER_DOCUMENT)) {
            if (sent.containsKey(path) || server.containsKey(path)) {
                assertLeftOut(mask.file(path), secretReason("p"));
            }
        }
        assertThat(mask.secretDocuments().keySet()).isEqualTo(
            before.equals("reference") ? Set.of(DOCUMENT)
                : before.equals("other reference") ? Set.of(OTHER_DOCUMENT) : Set.of());
    }

    // --- secrets only an archive holds (T020) ----------------------------------------------------

    /** An export ZIP with the workflow and the module of the two test paths. */
    private static byte[] export(String workflow, String module) {
        String workflows = "<IBISWorkflow><Workflows><WorkflowGroup>"
            + "<WorkflowGroupName>GRP-02</WorkflowGroupName>"
            + workflow.replaceFirst(">", "><WorkflowName>Workflow-0001</WorkflowName>")
            + "</WorkflowGroup></Workflows></IBISWorkflow>";
        String index = "<IBISWorkflow><Modules><ModuleGroup>"
            + "<ModuleGroupName>AS2 Connector</ModuleGroupName>"
            + "<Module><ModuleName>Module-0100</ModuleName></Module>"
            + "</ModuleGroup></Modules></IBISWorkflow>";
        return ArtifactFixtures.zip(Map.of(
            "workflow/workflow.xml", workflows.getBytes(StandardCharsets.UTF_8),
            "module/module.xml", index.getBytes(StandardCharsets.UTF_8),
            "module/module-0100.xml", module.getBytes(StandardCharsets.UTF_8)));
    }

    private static String variables(String name, String value, String... copies) {
        StringBuilder workflow = new StringBuilder("<Workflow xmlns:is=\"" + TYPES + "\">")
            .append("<Variable name=\"").append(name)
            .append("\" type=\"is:string\"><DefaultValue>").append(value)
            .append("</DefaultValue></Variable>");
        for (String copy : copies) {
            workflow.append("<Variable name=\"note\" type=\"is:string\"><DefaultValue>")
                .append(copy).append("</DefaultValue></Variable>");
        }
        return workflow.append("</Workflow>").toString();
    }

    @Test
    void aValueAtAPlaceThatOnlyTheShownWorkflowMarksAsSecretIsMaskedInItsCopies() {
        String value = secret();
        String placeholder = "${secret:Variables/account}";
        SortedMap<String, byte[]> sent =
            files(WORKFLOW, variables("account", placeholder, value));
        SortedMap<String, byte[]> server = files(WORKFLOW, variables("renamed", value, value));
        byte[] archive = export(variables("account", value, value), module(""));

        Shown shown = new V81ImportArchives().reportMask(sent, server, List.of(archive))
            .file(WORKFLOW);

        assertHidden(shown, value);
    }

    @Test
    void aValueAtAPlaceThatOnlyTheShownModuleMarksAsSecretIsMaskedInItsCopies() {
        String value = secret();
        String note = property("name=\"note\" type=\"String\"", value);
        SortedMap<String, byte[]> sent =
            files(MODULE, module(property(HARMLESS, "${secret:p}") + note));
        SortedMap<String, byte[]> server = files(MODULE, module(note));
        byte[] archive = export("<Workflow></Workflow>", module(property(HARMLESS, value) + note));

        Shown shown = new V81ImportArchives().reportMask(sent, server, List.of(archive))
            .file(MODULE);

        assertHidden(shown, value);
    }

    @Test
    void aSecretOfAModuleArchiveIsMaskedWhereItIsCopiedIntoAPlainProperty() {
        String password = secret();
        String note = property("name=\"note\" type=\"String\"", password);
        SortedMap<String, byte[]> files = files(MODULE, module(note));
        byte[] archive =
            export("<Workflow></Workflow>", module(property(PASSWORD, password) + note));

        Shown shown = new V81ImportArchives().reportMask(files, files, List.of(archive))
            .file(MODULE);

        assertHidden(shown, password);
    }

    @Test
    void anUnreadableArchiveFailsTheMaskSoThatNothingIsShown() {
        SortedMap<String, byte[]> files = files(MODULE, module(property(HARMLESS, "one")));
        List<byte[]> archives = List.of("no archive".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> new V81ImportArchives().reportMask(files, files, archives))
            .isInstanceOf(ToolErrorException.class);
    }

    @Test
    void theTextOfAMaskAndOfWhatItShowsHoldsNoContent() {
        String value = secret();
        String file = module(property("name=\"host\" type=\"String\"", value));
        ReportMask mask = new V81ImportArchives().reportMask(files(MODULE, file),
            files(MODULE, file), List.of());

        assertThat(mask.toString()).isEqualTo("VerifyReportMask[1 sent, 1 server files]");
        assertThat(mask.file(MODULE).toString().contains(value)).isFalse();
    }
}
