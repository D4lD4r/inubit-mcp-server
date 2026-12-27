package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.WritePolicy;
import de.dadecker.inubit.mcp.domain.model.WriteOutcome;
import de.dadecker.inubit.mcp.domain.port.ImportArchivePort;
import de.dadecker.inubit.mcp.domain.port.ReportMask;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Feature 029 US4 (FR-006, FR-007, FR-013, contracts/verify-report.md): the verify report of a
 * failed import names the differing property and shows no secret value. No assertion message
 * prints a report or a secret.
 */
@Timeout(120)
class ImportVerifyReportTest {

    private static final String MODULE = "Module-0100";
    private static final String NEW_WORKFLOW = "Workflow-0100";
    private static final String URL = "https://partner.example.test/api";

    @TempDir
    Path temp;

    private ImportHarness harness;

    @BeforeEach
    void setUp() throws IOException {
        harness = ImportHarness.grpA(temp);
    }

    /** A new connector module with generated secrets and a new workflow that uses it. */
    private ImportHarness.NewConnector newConnector(boolean keystoreWithLineBreaks) {
        ImportHarness.NewConnector connector = harness.writeNewConnector(MODULE,
            keystoreWithLineBreaks);
        String workflow = harness.workflow(NEW_WORKFLOW);
        harness.write(workflow, harness.read(harness.workflow("Workflow-0001"))
            .replace("Workflow-0001", NEW_WORKFLOW));
        harness.bind(workflow, "Module-0003", MODULE);
        return connector;
    }

    private static String moduleFile(ImportHarness.NewConnector connector) {
        return connector.directory() + "/module.xml";
    }

    private WriteOutcome run() {
        harness.exportGroup().importApplied().exportGroup();
        return importGroup();
    }

    private WriteOutcome importGroup() {
        ImportService.Response response = harness.service().importArtifacts(
            harness.group("New connector"));
        harness.cli.verifyComplete();
        return ((ImportService.Response.Completed) response).outcome();
    }

    /** The report of a verification failure. */
    private String report(WriteOutcome outcome) {
        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.FAILED);
        assertThat(outcome.failure().orElseThrow().code()).isEqualTo(ErrorCode.VERIFY_MISMATCH);
        return harness.read(".reports/verify-" + outcome.auditId() + ".diff");
    }

    private static void assertShowsNone(String report, String... secrets) {
        for (String secret : secrets) {
            secret.lines().filter(line -> !line.startsWith("-----")).forEach(line ->
                assertThat(report.contains(line)).as("a secret is in the report").isFalse());
        }
    }

    private static void assertNames(String report, String line) {
        assertThat(report.contains(line)).as("the report has '%s'", line).isTrue();
    }

    private static String pem() {
        try {
            byte[] key = KeyPairGenerator.getInstance("EC").generateKeyPair().getPrivate()
                .getEncoded();
            return "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder(64,
                "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(key)
                + "\n-----END PRIVATE KEY-----";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String property(String name, String type, String value) {
        return "<Property name=\"" + name + "\"" + type + ">" + value + "</Property>";
    }

    private void addProperty(ImportHarness.NewConnector connector, String property) {
        harness.edit(moduleFile(connector), "</Properties>", property + "</Properties>");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aDifferingPlainPropertyIsNamedAndTheNewSecretsAreNotShown(boolean lineBreaks) {
        harness.inubit.completesModulesOnImport = true;
        ImportHarness.NewConnector connector = newConnector(lineBreaks);
        harness.inubit.tamperNextModuleImport =
            new String[] {"partner.example.test", "other.example.test"};

        String report = report(run());

        assertNames(report, "=== " + moduleFile(connector));
        assertNames(report, "name=\"Url\">https://other.example.test/api");
        // the added encrypted="true" puts the password on a differing line
        assertNames(report, "${secret:Password}");
        assertShowsNone(report, connector.password(), connector.keystore());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aLaterLineOfAPlainValueIsNamed(boolean withCopyOfTheSentPassword) {
        ImportHarness.NewConnector connector = newConnector(false);
        String middle = withCopyOfTheSentPassword ? connector.password() : "line two";
        addProperty(connector, property("Text", "", "line one\n" + middle + "\nline three"));
        harness.inubit.tamperNextModuleImport = new String[] {"line three", "line 3"};

        String report = report(run());

        assertNames(report, "+line 3");
        assertNames(report, "\\ Text: some of the lines above belong to it");
        assertShowsNone(report, connector.password(), connector.keystore());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aLaterLineOfAVariableDefaultIsNamed(boolean withCopyOfTheSentPassword) {
        ImportHarness.NewConnector connector = newConnector(false);
        String middle = withCopyOfTheSentPassword ? connector.password() : "line two";
        harness.edit(harness.workflow(NEW_WORKFLOW), "</Workflow>",
            "<Variable name=\"greeting\" type=\"is:string\"><DefaultValue>line one\n" + middle
                + "\nline three</DefaultValue></Variable></Workflow>");
        harness.inubit.tamperNextImport = new String[] {"line three", "line 3"};

        String report = report(run());

        assertNames(report, "+line 3");
        assertNames(report, "\\ Variables/greeting: some of the lines above belong to it");
        assertShowsNone(report, connector.password(), connector.keystore());
    }

    // --- the masked place is the only difference -------------------------------------------

    private void assertOnlyAMaskedPlaceDiffers(String report, String note) {
        assertNames(report, "\\ " + note);
        assertNames(report, "\\ the shown content is equal; the difference is in a masked place");
        assertThat(report.contains("@@ line")).as("no line diff").isFalse();
    }

    @Test
    void aSentPasswordThatComesBackEmptyIsNamed() {
        ImportHarness.NewConnector connector = newConnector(false);
        harness.inubit.tamperNextModuleImport = new String[] {connector.password(), ""};

        String report = report(run());

        assertOnlyAMaskedPlaceDiffers(report, "the value of Password differs (not shown)");
        assertShowsNone(report, connector.password(), connector.keystore());
    }

    @Test
    void aSentPrivateKeyThatComesBackAsAHarmlessTextIsNamed() {
        ImportHarness.NewConnector connector = newConnector(false);
        String key = pem();
        addProperty(connector, property("Text", "", key));
        harness.inubit.tamperNextModuleImport = new String[] {key, "harmless"};

        String report = report(run());

        assertOnlyAMaskedPlaceDiffers(report, "the value of Text differs (not shown)");
        assertThat(report.contains("harmless")).isFalse();
        assertShowsNone(report, key, connector.password(), connector.keystore());
    }

    @Test
    void aPasswordSentEmptyThatComesBackWithAValueIsNamed() {
        ImportHarness.NewConnector connector = newConnector(false);
        addProperty(connector, property("Second", " type=\"Password\"", ""));
        String value = "generated-" + connector.password().substring(0, 12);
        harness.inubit.tamperNextModuleImport = new String[] {
            "<Property name=\"Second\" type=\"Password\"/>",
            property("Second", " type=\"Password\"", value)};

        String report = report(run());

        assertOnlyAMaskedPlaceDiffers(report,
            "Second: the server shows a placeholder, the values cannot be compared");
        assertShowsNone(report, value, connector.password(), connector.keystore());
    }

    @Test
    void aPlainValueThatComesBackAsAPrivateKeyIsNamed() {
        ImportHarness.NewConnector connector = newConnector(false);
        String key = pem();
        harness.inubit.tamperNextModuleImport = new String[] {URL, key};

        String report = report(run());

        assertOnlyAMaskedPlaceDiffers(report,
            "Url: the server shows a placeholder, the values cannot be compared");
        assertShowsNone(report, key, connector.password(), connector.keystore());
    }

    // --- further whole calls ---------------------------------------------------------------

    /** US4 scenario 8: the position is secret on the sent side only, the value is another one. */
    @Test
    void aSentPasswordThatComesBackAsAnotherPlainValueIsNamed() {
        ImportHarness.NewConnector connector = newConnector(false);
        String other = "other-" + connector.password().substring(0, 12);
        harness.inubit.tamperNextModuleImport = new String[] {
            property("Password", " type=\"Password\"", connector.password()),
            property("Password", "", other)};

        String report = report(run());

        assertNames(report, "\\ the value of Password differs (not shown)");
        assertShowsNone(report, other, connector.password(), connector.keystore());
    }

    /** US4 scenario 9: the placeholder is the expected answer to a sent plain password. */
    @Test
    void aSentPasswordThatComesBackAsPlaceholderIsNotSaidToDiffer() {
        ImportHarness.NewConnector connector = newConnector(false);
        harness.inubit.tamperNextModuleImport =
            new String[] {"partner.example.test", "other.example.test"};

        String report = report(run());

        assertNames(report, "+  <Property name=\"Url\">https://other.example.test/api");
        assertThat(report.contains("value of Password")).isFalse();
        assertThat(report.contains("\\ Password")).isFalse();
        assertShowsNone(report, connector.password(), connector.keystore());
    }

    @Test
    void theSecretOfOneFailingModuleIsMaskedInTheOtherOne() {
        ImportHarness.NewConnector first = newConnector(false);
        ImportHarness.NewConnector second = harness.writeNewConnector("Module-0101", false);
        harness.bind(harness.workflow(NEW_WORKFLOW), "Module-0001", second.name());
        // the tampered host puts the line with the copy on a differing line
        addProperty(second, property("Note", "", "partner.example.test " + first.password()));
        harness.inubit.tamperNextModuleImport =
            new String[] {"partner.example.test", "other.example.test"};

        String report = report(run());

        assertNames(report, "=== " + moduleFile(first));
        assertNames(report, "=== " + moduleFile(second));
        assertNames(report, "name=\"Note\">other.example.test ${secret:Password}");
        assertShowsNone(report, first.password(), first.keystore(), second.password(),
            second.keystore());
    }

    // --- documents behind a secret position ------------------------------------------------

    private static final String REASON = "Key of module.xml refers to it and is secret";

    /**
     * The port of the harness whose mask names `document` as behind a secret position, because an
     * export replaces such a reference by itself.
     */
    private void nameSecretDocument(String document) {
        harness.archives = port -> (ImportArchivePort) Proxy.newProxyInstance(
            ImportArchivePort.class.getClassLoader(), new Class<?>[] {ImportArchivePort.class},
            (proxy, method, arguments) -> {
                Object result = invoke(port, method, arguments);
                if (!method.getName().equals("reportMask")) {
                    return result;
                }
                ReportMask mask = (ReportMask) result;
                return new ReportMask() {
                    @Override
                    public Shown file(String path) {
                        return mask.file(path);
                    }

                    @Override
                    public SortedMap<String, String> secretDocuments() {
                        return new TreeMap<>(Map.of(document, REASON));
                    }

                    @Override
                    public Shown other(byte[] sent, byte[] server) {
                        return mask.other(sent, server);
                    }
                };
            });
    }

    private static String documentLine(String document) {
        return "\\ " + document + ": content left out: " + REASON;
    }

    private static void assertCountsOneFile(WriteOutcome outcome) {
        assertThat(outcome.failure().orElseThrow().message())
            .contains("differs from the intended state in 1 file(s)");
    }

    @Test
    void anEqualSecretDocumentIsNamedAtTheEndAndNotCounted() {
        ImportHarness.NewConnector connector = newConnector(false);
        String document = connector.directory() + "/key.pem";
        nameSecretDocument(document);
        harness.inubit.tamperNextModuleImport =
            new String[] {"partner.example.test", "other.example.test"};

        WriteOutcome outcome = run();
        String report = report(outcome);

        assertThat(report.lines().reduce("", (before, line) -> line))
            .isEqualTo(documentLine(document));
        assertCountsOneFile(outcome);
    }

    @Test
    void anEqualSecretDocumentIsNamedIfOnlyARepositoryFileDiffers() {
        ImportHarness.NewConnector connector = newConnector(false);
        String document = connector.directory() + "/key.pem";
        nameSecretDocument(document);

        WriteOutcome outcome = runWithRepositoryFile(connector, "<a/>\n", "<b/>\n");
        String report = report(outcome);

        assertThat(report.lines().filter(line -> line.startsWith("=== ")))
            .containsExactly("=== " + REPOSITORY_FILE);
        assertThat(report.lines().reduce("", (before, line) -> line))
            .isEqualTo(documentLine(document));
        assertCountsOneFile(outcome);
    }

    @Test
    void anEqualSecretDocumentMakesNoReportWithoutADifference() {
        ImportHarness.NewConnector connector = newConnector(false);
        nameSecretDocument(connector.directory() + "/key.pem");

        WriteOutcome outcome = run();

        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(temp.resolve("workspace/.reports/verify-" + outcome.auditId() + ".diff"))
            .doesNotExist();
    }

    // --- repository files ------------------------------------------------------------------

    private static final String REPOSITORY_FILE = "/Root/jdoe/xsd/new.xsd";

    /**
     * The confirmed import of `connector`, which refers to a new repository file with the content
     * `sent`; the node holds `onNode` for it after the import. The module arrives as sent.
     */
    private WriteOutcome runWithRepositoryFile(ImportHarness.NewConnector connector,
        String sent, String onNode) {
        harness.repositoryFile("xsd/new.xsd", sent, "text/xml");
        addProperty(connector, property("x.schema", "", "inubitrepository:" + REPOSITORY_FILE));
        harness.confirmation = WritePolicy.Confirmation.SERVER;
        harness.repositoryWrite(ImportHarness.DEV, true);
        FakeServer node = new FakeServer();
        harness.exportGroup().exportRepository(node, "/Root/jdoe/xsd");
        ImportService service = harness.service();
        ImportService.Response challenge = service.importArtifacts(
            harness.group("New connector"));
        String code = ((ImportService.Response.Challenge) challenge).preview()
            .confirmationCode();
        harness.exportGroup().exportRepository(node, "/Root/jdoe/xsd")
            .importRepositoryApplied(node).importApplied()
            .exportRepository(node, "/Root/jdoe/xsd");
        harness.cli.then(spec -> node.putRepositoryFile(REPOSITORY_FILE, onNode));
        harness.exportGroup();

        ImportService.Response response = service.importArtifacts(
            ImportHarness.confirmed(harness.group("New connector"), code));
        harness.cli.verifyComplete();
        return ((ImportService.Response.Completed) response).outcome();
    }

    private static int bytes(String content) {
        return content.getBytes(StandardCharsets.UTF_8).length;
    }

    private static String repositoryBlockHead(int sentBytes, int nodeBytes) {
        return "=== " + REPOSITORY_FILE + "\n--- sent: " + sentBytes + " bytes\n+++ on "
            + ImportHarness.DEV + ": " + nodeBytes + " bytes\n--- " + REPOSITORY_FILE
            + " (sent)\n+++ " + REPOSITORY_FILE + " (on " + ImportHarness.DEV + ")\n";
    }

    @Test
    void aCopyOfASentSecretInARepositoryFileIsMasked() {
        ImportHarness.NewConnector connector = newConnector(false);
        String sent = "<key version=\"1\">" + connector.password() + "</key>\n";
        String onNode = sent.replace("\"1\"", "\"2\"");

        String report = report(runWithRepositoryFile(connector, sent, onNode));

        assertShowsNone(report, connector.password(), connector.keystore());
        int shownBytes = bytes(sent.replace(connector.password(), "${secret:Password}"));
        assertNames(report, repositoryBlockHead(shownBytes, shownBytes));
        assertNames(report, "-<key version=\"1\">${secret:Password}</key>");
        assertNames(report, "+<key version=\"2\">${secret:Password}</key>");
    }

    @Test
    void aCopyOverSeveralLinesInARepositoryFileIsMasked() {
        ImportHarness.NewConnector connector = newConnector(false);
        String first = connector.password().substring(0, 8);
        String second = connector.password().substring(8);
        // a change on both lines of the copy, so that the line diff prints both
        String sent = "<key a=\"1\">" + first + "\n    " + second + "</key><!--1-->\n";
        String onNode = sent.replace("\"1\"", "\"2\"").replace("<!--1-->", "<!--2-->");

        String report = report(runWithRepositoryFile(connector, sent, onNode));

        assertShowsNone(report, first, second, connector.keystore());
        assertNames(report, "-<key a=\"1\">${secret:Password}</key><!--1-->");
        assertNames(report, "+<key a=\"2\">${secret:Password}</key><!--2-->");
    }

    @Test
    void aRepositoryFileThatDiffersOnlyInAMaskedCopyHasNoLineDiff() {
        ImportHarness.NewConnector connector = newConnector(false);
        String password = connector.password();
        String sent = "<key>" + password + "</key>\n";
        String onNode = sent.replace(password,
            password.substring(0, 8) + "\n" + password.substring(8));

        String report = report(runWithRepositoryFile(connector, sent, onNode));

        assertShowsNone(report, password, password.substring(0, 8), password.substring(8));
        int shownBytes = bytes(sent.replace(password, "${secret:Password}"));
        assertThat(report.lines()).containsExactly("=== " + REPOSITORY_FILE,
            "--- sent: " + shownBytes + " bytes",
            "+++ on " + ImportHarness.DEV + ": " + shownBytes + " bytes",
            "\\ the shown content is equal; the difference is in a masked place");
    }

    @Test
    void aRepositoryDifferenceWithoutASecretIsShownAsItIs() {
        ImportHarness.NewConnector connector = newConnector(false);

        String report = report(runWithRepositoryFile(connector, "<a/>\n", "<bb/>\n"));

        assertNames(report, repositoryBlockHead(5, 6) + "@@ line 1 @@\n-<a/>\n+<bb/>\n");
    }

    @ParameterizedTest
    @EnumSource
    void aFailingMaskLeavesARepositoryFileOutAndKeepsTheVerdict(Broken broken) {
        AtomicInteger asked = new AtomicInteger();
        breakTheMask(broken, asked);
        ImportHarness.NewConnector connector = newConnector(false);

        WriteOutcome outcome = runWithRepositoryFile(connector, "<a/>\n", "<b/>\n");
        String report = report(outcome);

        assertThat(asked).hasValue(1);
        assertThat(outcome.failure().orElseThrow().step()).isEqualTo("verify");
        assertThat(report.lines()).containsExactly("=== " + REPOSITORY_FILE,
            "\\ content left out: masking is not supported for this file");
    }

    private static Object invoke(Object target, Method method, Object[] arguments)
        throws Throwable {
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    // --- a mask that fails -----------------------------------------------------------------

    private enum Broken { THE_MASK, ITS_METHODS }

    /** The port of the harness with a {@code reportMask} that fails as {@code broken} says. */
    private void breakTheMask(Broken broken, AtomicInteger asked) {
        harness.archives = port -> (ImportArchivePort) Proxy.newProxyInstance(
            ImportArchivePort.class.getClassLoader(), new Class<?>[] {ImportArchivePort.class},
            (proxy, method, arguments) -> {
                if (!method.getName().equals("reportMask")) {
                    return invoke(port, method, arguments);
                }
                asked.incrementAndGet();
                if (broken == Broken.THE_MASK) {
                    throw new IllegalStateException("broken mask");
                }
                return new ReportMask() {
                    @Override
                    public Shown file(String path) {
                        throw new IllegalStateException("broken mask");
                    }

                    @Override
                    public Shown other(byte[] sent, byte[] server) {
                        throw new IllegalStateException("broken mask");
                    }
                };
            });
    }

    @ParameterizedTest
    @EnumSource
    void aFailingMaskLeavesTheContentOutAndKeepsTheVerdict(Broken broken) {
        AtomicInteger asked = new AtomicInteger();
        breakTheMask(broken, asked);
        ImportHarness.NewConnector connector = newConnector(false);
        harness.inubit.tamperNextModuleImport =
            new String[] {"partner.example.test", "other.example.test"};

        WriteOutcome outcome = run();
        String report = report(outcome);

        assertThat(asked).hasValue(1);
        assertThat(outcome.failure().orElseThrow().step()).isEqualTo("verify");
        assertThat(outcome.rollback()).contains(WriteOutcome.Rollback.NOT_NEEDED);
        assertThat(outcome.createdNotRemoved()).contains(MODULE);
        assertThat(report.lines()).containsExactly("=== " + moduleFile(connector),
            "\\ content left out: masking is not supported for this file");
    }

    @ParameterizedTest
    @EnumSource
    void aFailingMaskDoesNotTouchAnImportWithoutADifference(Broken broken) {
        AtomicInteger asked = new AtomicInteger();
        breakTheMask(broken, asked);
        newConnector(false);

        WriteOutcome outcome = run();

        assertThat(outcome.outcome()).isEqualTo(WriteOutcome.Outcome.EXECUTED);
        assertThat(asked).hasValue(0);
    }
}
