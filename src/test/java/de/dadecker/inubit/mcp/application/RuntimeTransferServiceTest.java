package de.dadecker.inubit.mcp.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.dadecker.inubit.mcp.adapter.CredentialGuard;
import de.dadecker.inubit.mcp.adapter.TestNodeConfig;
import de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifier;
import de.dadecker.inubit.mcp.adapter.cli.CliResources;
import de.dadecker.inubit.mcp.adapter.cli.ScriptedProcessLauncher;
import de.dadecker.inubit.mcp.adapter.cli.admin.CliRuntimeTransferRunner;
import de.dadecker.inubit.mcp.application.RuntimeTransferService.Request;
import de.dadecker.inubit.mcp.application.RuntimeTransferService.Response;
import de.dadecker.inubit.mcp.domain.model.AuditOutcome;
import de.dadecker.inubit.mcp.domain.model.AuditRecord;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.Capability;
import de.dadecker.inubit.mcp.domain.model.CapabilityMatrix;
import de.dadecker.inubit.mcp.domain.model.ChangeOutcome;
import de.dadecker.inubit.mcp.domain.model.ChangePreview;
import de.dadecker.inubit.mcp.domain.model.ChangeResult;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InterfaceCoverage;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.NotConnectedException;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.SupportState;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.VersionSetting;
import de.dadecker.inubit.mcp.domain.model.WritePolicy;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.config.SourcedValue;
import de.dadecker.inubit.mcp.infra.Secret;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import de.dadecker.inubit.mcp.testing.FakeStartCli;
import de.dadecker.inubit.mcp.testing.FakeVersionDetection;
import de.dadecker.inubit.mcp.testing.MutableClock;
import de.dadecker.inubit.mcp.testing.Platform;
import de.dadecker.inubit.mcp.testing.PrivateFiles;
import de.dadecker.inubit.mcp.testing.TestCliRunners;
import de.dadecker.inubit.mcp.testing.RecordingAuditPort;
import de.dadecker.inubit.mcp.testing.TestSecrets;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Feature 022 (T072a, US5 AS1, AS2 and AS6–AS13): the changes of
 * {@code transfer_runtime_data}: export, resume and delete of the blocked processes.
 */
class RuntimeTransferServiceTest {

    private static final NodeId DEV = NodeId.parse("dev/node1");
    private static final NodeId PROD = NodeId.parse("prod/node1");
    private static final String ID = "7f3a2c10-1111-2222-3333-444455556666";
    private static final String FILE = "move.zip";
    private static final String REASON = "migration";
    private static final String NOTHING_BLOCKED =
        "this server reports no blocked processes for that id";
    private static final String CONFIDENTIAL = "The archive can hold workflows, tags, user and"
        + " configuration data of the whole user group and must be treated as confidential.";

    private static final String LIST = """
        # delivered-stories:
        channel\tentry\tkind\tarea\tstory\tv8_1\tv9_0\twaits
        CLI\tprocess listBlocked\tREAD\tD\tUS5\treachable:transfer_runtime_data/listBlocked\tplanned\t-
        CLI\tprocess export\tWRITE\tD\tUS5\treachable:transfer_runtime_data/export\tplanned\t-
        CLI\tprocess export --excludeModel\tWRITE\tD\tUS5\treachable:transfer_runtime_data/export\tplanned\t-
        CLI\tprocess export --filterExpression\tWRITE\tD\tUS5\treachable:transfer_runtime_data/export\tplanned\t-
        CLI\tprocess resume\tWRITE\tD\tUS5\treachable:transfer_runtime_data/resume\tplanned\t-
        CLI\tprocess deleteBlocked\tWRITE\tD\tUS5\treachable:transfer_runtime_data/deleteBlocked\tplanned\t-
        """;

    private final FakeRuntimeTransfer server = new FakeRuntimeTransfer();
    private final RecordingAuditPort records = new RecordingAuditPort();
    private final RuntimeTransferService service = service();

    private RuntimeTransferService service() {
        NodeVersions versions = new NodeVersions(Clock.systemUTC(), node -> VersionSetting.V8_1,
            node -> Duration.ofMinutes(10));
        VersionGate gate = FakeVersionDetection.gateWithoutClients(versions,
            new FakeVersionDetection(versions), new CapabilityMatrix(List.of(),
                Map.of(Capability.RUNTIME_TRANSFER, SupportState.SUPPORTED)),
            InterfaceCoverage.load(new StringReader(LIST)));
        Map<NodeId, WritePolicy> policies = Map.of(
            DEV, policy(DEV, false), PROD, policy(PROD, true));
        TargetResolver targets = new TargetResolver(List.of(DEV, PROD));
        ChangeAudit audit = new ChangeAudit(records, Clock.systemUTC(), "acme", UUID::randomUUID);
        RuntimeReadGuard reads = new RuntimeReadGuard(targets, node -> Optional.of("jdoe"),
            (node, area) -> true, server, gate);
        ChangeGuard changes = new ChangeGuard(targets, policies::get,
            (node, area) -> area == ActionSpec.Area.RUNTIME_DATA, server, gate, audit);
        return new RuntimeTransferService(reads, changes, new ChangeLocks(),
            new ChangeChallenges(new WriteChallengeRegistry(Clock.systemUTC())), audit, server);
    }

    /** Writes enabled with {@code confirmation: CLIENT} off production, no production opt-in. */
    private static WritePolicy policy(NodeId node, boolean production) {
        return new WritePolicy(node, production, true, false,
            production ? WritePolicy.Confirmation.SERVER : WritePolicy.Confirmation.CLIENT,
            Duration.ofMinutes(5), Optional.of("jdoe"));
    }

    @TempDir
    Path cliHome;

    /** A real runner whose one StartCLI run of a change answers {@code answer}. */
    private CliRuntimeTransferRunner startCli(String answer, int exitCode) throws IOException {
        FakeStartCli.install(cliHome);
        ScriptedProcessLauncher cli = new ScriptedProcessLauncher();
        cli.expect(Pattern.compile("process (export|resume|deleteBlocked) .*"))
            .replying("JAVA_HOME is set\nPassword: \n" + answer + "\n", "", exitCode);
        NodeCredentials credentials = new NodeCredentials(DEV,
            Optional.of(new SourcedValue<>("jdoe", "INUBIT_DEV_USERNAME")),
            Optional.of(new SourcedValue<>(Secret.of(TestSecrets.CONFIGURED_PASSWORD),
                "INUBIT_DEV_PASSWORD")),
            Optional.empty(), Optional.empty());
        return new CliRuntimeTransferRunner(
            TestNodeConfig.node().baseUrl("https://inubit-dev-1.example.test:8443")
                .cliHome(cliHome).cliJavaHome(Path.of("/opt/jdk-17")).build(),
            credentials, new CredentialGuard(TestNodeConfig.storeLabels("INUBIT", DEV),
                new MutableClock(Instant.parse("2026-12-27T08:00:00Z"))),
            TestCliRunners.forHost(cli, Map.of("PATH", Platform.searchPath()),
                new CliResources("acme", PrivateFiles.forHost())),
            new CliOutputClassifier(new SecretScrubber(),
                TestNodeConfig.storeLabels("INUBIT", DEV), false));
    }

    private static Map<String, Object> export(boolean excludeModel) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("fileName", FILE);
        fields.put("excludeModel", excludeModel);
        fields.put("conditions", List.of(Map.of("column", "orderKey", "equals", "4711"),
            Map.of("column", "region", "in", List.of("north", "south"))));
        return fields;
    }

    private static Map<String, Object> operation() {
        return Map.of("operationId", ID);
    }

    private Response call(NodeId node, String action, Map<String, Object> fields,
        Optional<String> code) {
        return service.execute(new Request(node.value(), action, fields, REASON, code,
            Optional.of("client/1.0")));
    }

    private ChangePreview preview(String action, Map<String, Object> fields) {
        Response response = call(DEV, action, fields, Optional.empty());
        assertThat(response).isInstanceOf(Response.Preview.class);
        return ((Response.Preview) response).preview();
    }

    private Response.Completed confirm(ChangePreview preview, Map<String, Object> fields) {
        Response response = call(DEV, preview.action(), fields,
            Optional.of(preview.confirmation().orElseThrow().code()));
        assertThat(response).isInstanceOf(Response.Completed.class);
        return (Response.Completed) response;
    }

    private Response.Completed previewAndConfirm(String action, Map<String, Object> fields) {
        return confirm(preview(action, fields), fields);
    }

    private static ToolError refusal(Runnable call) {
        ToolErrorException exception = catchThrowableOfType(ToolErrorException.class, call::run);
        assertThat(exception).as("expected a refusal").isNotNull();
        return exception.error();
    }

    private void blocked(int count) {
        server.blocked.put(ID, processes(count));
    }

    private static List<BlockedProcess> processes(int count) {
        return IntStream.range(0, count)
            .mapToObj(i -> BlockedProcess.of("process-%05d".formatted(i))).toList();
    }

    private List<AuditOutcome> outcomes() {
        return records.records.stream().map(AuditRecord::outcome).toList();
    }

    private String lastAuditText() {
        return records.records.getLast().reason().orElseThrow();
    }

    private List<String> changesSent() {
        return server.calls.stream().filter(call -> !call.startsWith("check ")
            && !call.startsWith("listBlocked ")).toList();
    }

    private static ToolErrorException error(ErrorCode code) {
        return new ToolErrorException(ToolError.of(code, "StartCLI failed", "c", "s"));
    }

    // --- export -------------------------------------------------------------------------------

    @Test
    void as1AnExportIsPreviewedAndItsResultNamesPathHostAndOperationId() {
        ChangePreview preview = preview("export", export(false));

        assertThat(changesSent()).isEmpty();
        assertThat(preview.area()).isEqualTo("runtime_data");
        assertThat(preview.target()).contains(FILE);
        assertThat(preview.before())
            .contains("number of matching processes: unknown", "does not report it");
        assertThat(preview.requested())
            .contains("orderKey=4711 AND region in (north, south)", FILE);
        assertThat(String.join(" ", preview.effects()))
            .contains("blocked on this server until it is resumed or deleted")
            .contains("same name", "overwritten without a notice")
            .contains("Do not repeat the call");
        assertThat(preview.confirmation()).isPresent();

        server.blocked.put(ID, processes(2));
        Response.Completed completed = confirm(preview, export(false));

        assertThat(changesSent()).containsExactly(
            "export move.zip orderKey=4711 AND region in (north, south)");
        assertThat(server.permits).hasSize(1);
        assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.EXECUTED);
        assertThat(completed.result().inubitAnswer())
            .contains(ID, "inubit.example.test", "/opt/inubit/backup/move.zip");
        assertThat(completed.result().after())
            .hasValueSatisfying(after -> assertThat(after).contains("2 blocked processes"));
        assertThat(completed.runtimeExport()).contains(new RuntimeExport(Optional.of(ID),
            Optional.of("inubit.example.test"), FILE,
            Optional.of("/opt/inubit/backup/move.zip")));
        assertThat(outcomes()).containsExactly(AuditOutcome.CHALLENGE_ISSUED,
            AuditOutcome.PENDING, AuditOutcome.EXECUTED);
        assertThat(lastAuditText()).contains(ID);
    }

    @Test
    void as2AProductionServerWithoutTheOptInRefusesTheExport() {
        ToolError error = refusal(() -> call(PROD, "export", export(true), Optional.empty()));

        assertThat(error.code()).isEqualTo(ErrorCode.PRODUCTION_PROTECTED);
        assertThat(server.calls).isEmpty();
        AuditRecord record = onlyRefusal();
        assertThat(record.step()).isEqualTo(AuditRecord.Step.PREVIEW);
        assertThat(record.node()).isEqualTo(PROD.value());
        assertThat(record.inputs()).containsExactly(Map.entry("action", "export"),
            Map.entry("fileName", FILE), Map.entry("excludeModel", "true"),
            Map.entry("conditions", String.valueOf(export(true).get("conditions"))),
            Map.entry("reason", REASON));
    }

    /** FR-023: a change refused at the admission is audited like every other refusal. */
    @ParameterizedTest
    @ValueSource(strings = {"resume", "deleteBlocked"})
    void aChangeRefusedAtTheAdmissionIsAuditedWithItsInputs(String action) {
        refusal(() -> call(PROD, action, operation(), Optional.empty()));

        assertThat(onlyRefusal().inputs()).containsExactly(Map.entry("action", action),
            Map.entry("operationId", ID), Map.entry("reason", REASON));
    }

    @Test
    void aRefusedCallWithACodeIsAuditedInTheExecuteStep() {
        refusal(() -> call(PROD, "resume", operation(), Optional.of("ABC123")));

        AuditRecord record = onlyRefusal();
        assertThat(record.step()).isEqualTo(AuditRecord.Step.EXECUTE);
        assertThat(record.inputs())
            .containsEntry(AuditRecord.CONFIRMATION_CODE, "ABC123")
            .containsEntry("reason", REASON);
    }

    /** The one record of a refused call, with the caller's client and the server's account. */
    private AuditRecord onlyRefusal() {
        assertThat(outcomes()).containsExactly(AuditOutcome.REFUSED);
        AuditRecord record = records.records.getFirst();
        assertThat(record.mcpClient()).contains("client/1.0");
        assertThat(record.account()).contains("jdoe");
        return record;
    }

    @Test
    void as11AnExportWithoutAConditionIsRefusedBeforeAnyCall() {
        Map<String, Object> missing = export(true);
        missing.remove("conditions");
        Map<String, Object> empty = export(true);
        empty.put("conditions", List.of());

        for (Map<String, Object> fields : List.of(missing, empty)) {
            ToolError error = refusal(() -> call(DEV, "export", fields, Optional.empty()));

            assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
            assertThat(error.message()).contains("would block every process of the server");
        }
        assertThat(server.calls).isEmpty();
        assertThat(outcomes()).containsExactly(AuditOutcome.REFUSED, AuditOutcome.REFUSED);
    }

    @Test
    void as12AnExportThatDoesNotSayWhetherModelDataGoesInIsIncomplete() {
        Map<String, Object> fields = export(true);
        fields.remove("excludeModel");

        ToolError error = refusal(() -> call(DEV, "export", fields, Optional.empty()));

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(error.message()).contains("incomplete", "excludeModel");
        assertThat(server.calls).isEmpty();
    }

    @Test
    void as12ThePreviewWithModelDataCallsTheArchiveConfidential() {
        ChangePreview preview = preview("export", export(false));

        assertThat(preview.effects()).contains(CONFIDENTIAL);
        assertThat(preview.requested()).contains("INUBIT is not asked to leave out model data");
        assertThat(preview.effects()).noneMatch(effect -> effect.contains("--excludeModel"));
    }

    @Test
    void as12ThePreviewWithoutModelDataSaysWhatTheArchiveCanHoldAllTheSame() {
        ChangePreview preview = preview("export", export(true));

        assertThat(preview.requested())
            .contains("INUBIT is asked to leave out model data (--excludeModel)");
        assertThat(preview.effects()).contains(CONFIDENTIAL,
            "INUBIT is asked to leave model data out; the archive can hold the data named above"
                + " all the same, and the target must already have the matching diagrams and"
                + " modules.");
    }

    @Test
    void theConfirmationOfAnExportIsBoundToFileNameConditionsAndExcludeModel() {
        Map<String, Object> otherFile = export(true);
        otherFile.put("fileName", "other.zip");
        Map<String, Object> otherCondition = export(true);
        otherCondition.put("conditions", List.of(Map.of("column", "orderKey", "equals", "1")));

        for (Map<String, Object> changed : List.of(otherFile, otherCondition, export(false))) {
            String code = preview("export", export(true)).confirmation().orElseThrow().code();

            assertThat(refusal(() -> call(DEV, "export", changed, Optional.of(code))).code())
                .isEqualTo(ErrorCode.CONFIRMATION_INVALID);
        }
        assertThat(changesSent()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"../move.zip", "move.tar", ""})
    void aFileNameThatIsNoArchiveNameIsRefused(String fileName) {
        Map<String, Object> fields = export(true);
        fields.put("fileName", fileName);

        assertThat(refusal(() -> call(DEV, "export", fields, Optional.empty())).code())
            .isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(server.calls).isEmpty();
    }

    @Test
    void aValueThatIsNotLettersOrDigitsIsRefused() {
        Map<String, Object> fields = export(true);
        fields.put("conditions", List.of(Map.of("column", "orderKey", "equals", "4' OR '1")));

        assertThat(refusal(() -> call(DEV, "export", fields, Optional.empty())).code())
            .isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(server.calls).isEmpty();
    }

    // --- resume and delete --------------------------------------------------------------------

    @Test
    void as6ResumingNamesTheNumberAndWarnsAboutTheOtherSystem() {
        blocked(3);

        ChangePreview preview = preview("resume", operation());

        assertThat(preview.before()).isEqualTo("3 blocked processes on dev/node1");
        assertThat(preview.affected()).contains(ChangePreview.Affected.of(
            processes(3).stream().map(BlockedProcess::processId).toList()));
        assertThat(String.join(" ", preview.effects())).contains(
            "run twice if they are also resumed on the other system", "cannot check");

        Response.Completed completed = confirm(preview, operation());

        assertThat(changesSent()).containsExactly("resume " + ID);
        assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.EXECUTED);
        assertThat(completed.result().inubitAnswer()).isEqualTo("resume done");
        assertThat(completed.result().affectedCount()).isEmpty();
        assertThat(completed.result().after()).contains("0 blocked processes on dev/node1");
        assertThat(completed.runtimeExport()).isEmpty();
        assertThat(server.calls.getLast()).isEqualTo("listBlocked " + ID);
    }

    @Test
    void as7DeletingSaysThatThisServerOnlyLosesThemWithoutABackup() {
        blocked(60);

        ChangePreview preview = preview("deleteBlocked", operation());

        assertThat(preview.before()).isEqualTo("60 blocked processes on dev/node1");
        assertThat(preview.affected()).hasValueSatisfying(affected -> {
            assertThat(affected.count()).isEqualTo(60);
            assertThat(affected.ids()).hasSize(50);
        });
        assertThat(String.join(" ", preview.effects())).contains("removed from this server only");
        assertThat(preview.backup()).startsWith("none").contains("without a backup");

        Response.Completed completed = confirm(preview, operation());

        assertThat(changesSent()).containsExactly("deleteBlocked " + ID);
        assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.EXECUTED);
        assertThat(completed.result().after()).contains("0 blocked processes on dev/node1");
    }

    @Test
    void as8TheDeletionPreviewSaysThatTheImportOnTheTargetCannotBeChecked() {
        blocked(1);

        assertThat(String.join(" ", preview("deleteBlocked", operation()).effects()))
            .contains("cannot check whether an import of the archive on the target succeeded");
    }

    @Test
    void as9AGivenUpTransferIsResumedOnTheSource() {
        previewAndConfirm("export", export(true));
        blocked(2);

        Response.Completed completed = previewAndConfirm("resume", operation());

        assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.EXECUTED);
        assertThat(completed.result().before()).isEqualTo("2 blocked processes on dev/node1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"resume", "deleteBlocked"})
    void as10WithoutBlockedProcessesNothingIsChanged(String action) {
        Response response = call(DEV, action, operation(), Optional.empty());

        ChangeResult result = ((Response.Completed) response).result();
        assertThat(result.outcome()).isEqualTo(ChangeOutcome.NOTHING_TO_DO);
        assertThat(result.inubitAnswer()).contains(NOTHING_BLOCKED);
        assertThat(changesSent()).isEmpty();
        assertThat(outcomes()).containsExactly(AuditOutcome.EXECUTED);
    }

    @Test
    void as10ProcessesGoneSinceThePreviewGiveNothingToDo() {
        blocked(1);
        ChangePreview preview = preview("resume", operation());
        server.blocked.clear();

        assertThat(confirm(preview, operation()).result().outcome())
            .isEqualTo(ChangeOutcome.NOTHING_TO_DO);
        assertThat(changesSent()).isEmpty();
    }

    @Test
    void aChangedBlockedSetIsAConflictWithANewPreview() {
        blocked(2);
        ChangePreview preview = preview("deleteBlocked", operation());
        blocked(3);

        ChangeChallenges.Conflict conflict = catchThrowableOfType(
            ChangeChallenges.Conflict.class, () -> confirm(preview, operation()));

        assertThat(conflict).as("the conflict of the new blocked set").isNotNull();
        assertThat(conflict.error().code()).isEqualTo(ErrorCode.CONFLICT);
        assertThat(conflict.preview().before()).isEqualTo("3 blocked processes on dev/node1");
        assertThat(conflict.preview().confirmation()).hasValueSatisfying(fresh ->
            assertThat(fresh.code()).isNotEqualTo(preview.confirmation().orElseThrow().code()));
        assertThat(changesSent()).isEmpty();
        assertThat(outcomes()).containsExactly(AuditOutcome.CHALLENGE_ISSUED, AuditOutcome.REFUSED);
    }

    @Test
    void aboveTenThousandOnlyTheCountIsShownAndCompared() {
        blocked(10_001);

        ChangePreview preview = preview("resume", operation());

        assertThat(preview.affected())
            .contains(new ChangePreview.Affected(10_001, List.of(), true));
        assertThat(String.join(" ", preview.effects())).contains("no process ids are listed");

        List<BlockedProcess> others = new ArrayList<>(processes(10_000));
        others.add(BlockedProcess.of("another"));
        server.blocked.put(ID, others);

        assertThat(confirm(preview, operation()).result().outcome())
            .isEqualTo(ChangeOutcome.EXECUTED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"resume", "deleteBlocked"})
    void anOperationIdThatIsNoUuidIsRefusedBeforeAnyRecordOfASend(String action) {
        ToolError error = refusal(() -> call(DEV, action, Map.of("operationId", "1234; drop"),
            Optional.empty()));

        assertThat(error.code()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(server.calls).isEmpty();
        assertThat(outcomes()).containsExactly(AuditOutcome.REFUSED);
    }

    @Test
    void anUnknownActionOrAnInputOfAnotherActionIsRefused() {
        assertThat(refusal(() -> call(DEV, "import", Map.of(), Optional.empty())).code())
            .isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(refusal(() -> call(DEV, "resume",
            Map.of("operationId", ID, "fileName", FILE), Optional.empty())).code())
            .isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(server.calls).isEmpty();
    }

    @Test
    void aSecondChangeOfTheSameObjectIsRefusedWhileTheFirstRuns() {
        blocked(1);
        ChangePreview first = preview("resume", operation());
        ChangePreview second = preview("deleteBlocked", operation());
        List<ToolError> refused = new ArrayList<>();
        server.duringChange = () -> refused.add(refusal(() -> confirm(second, operation())));

        confirm(first, operation());

        assertThat(refused).singleElement().extracting(ToolError::code)
            .isEqualTo(ErrorCode.PRECONDITION_FAILED);
        assertThat(changesSent()).containsExactly("resume " + ID);
    }

    @Test
    void anOperationIdInAnotherCaseIsTheSameObjectForTheLock() {
        String upperCase = ID.toUpperCase(Locale.ROOT);
        blocked(1);
        server.blocked.put(upperCase, processes(1));
        Map<String, Object> asUpperCase = Map.of("operationId", upperCase);
        ChangePreview first = preview("resume", operation());
        ChangePreview second = preview("deleteBlocked", asUpperCase);
        List<ToolError> refused = new ArrayList<>();
        server.duringChange = () -> {
            server.duringChange = () -> { };
            refused.add(refusal(() -> confirm(second, asUpperCase)));
        };

        confirm(first, operation());

        assertThat(refused).singleElement().extracting(ToolError::code)
            .isEqualTo(ErrorCode.PRECONDITION_FAILED);
        assertThat(changesSent()).containsExactly("resume " + ID);
    }

    @Test
    void aSecondExportIntoTheSameFileIsRefusedWhileTheFirstRuns() {
        ChangePreview first = preview("export", export(true));
        ChangePreview second = preview("export", export(true));
        List<ToolError> refused = new ArrayList<>();
        server.duringChange = () -> refused.add(refusal(() -> confirm(second, export(true))));

        confirm(first, export(true));

        assertThat(refused).singleElement().extracting(ToolError::code)
            .isEqualTo(ErrorCode.PRECONDITION_FAILED);
    }

    // --- outcomes (AS13, FR-023) --------------------------------------------------------------

    private static void assertSaysThatTheExportIsUnclear(String text) {
        assertThat(text).contains("Outcome and operation id are unknown",
            "processes may be blocked on this server", "missing or incomplete",
            "Do not repeat the call", "Starting export of runtime data. Operation ID:",
            "archive.properties", "listBlocked, resume or deleteBlocked");
    }

    @Test
    void as13ALostAnswerIsUnknownAndNotSentAgain() {
        server.changeFailure = error(ErrorCode.TIMEOUT);

        Response.Completed completed = previewAndConfirm("export", export(true));

        assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.UNKNOWN);
        assertSaysThatTheExportIsUnclear(completed.result().inubitAnswer());
        assertThat(completed.result().reReadFailed()).isPresent();
        assertThat(completed.runtimeExport()).contains(new RuntimeExport(Optional.empty(),
            Optional.empty(), FILE, Optional.empty()));
        assertThat(outcomes()).containsExactly(AuditOutcome.CHALLENGE_ISSUED,
            AuditOutcome.PENDING, AuditOutcome.UNKNOWN);
        assertSaysThatTheExportIsUnclear(lastAuditText());
        assertThat(changesSent()).hasSize(1);
    }

    @Test
    void as13AnAnswerWithoutAReadableOperationIdIsUnknown() {
        server.exportedId = Optional.empty();

        Response.Completed completed = previewAndConfirm("export", export(true));

        assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.UNKNOWN);
        assertSaysThatTheExportIsUnclear(completed.result().inubitAnswer());
        assertThat(completed.runtimeExport()).hasValueSatisfying(export -> {
            assertThat(export.operationId()).isEmpty();
            assertThat(export.host()).contains("inubit.example.test");
        });
        assertSaysThatTheExportIsUnclear(lastAuditText());
    }

    @Test
    void thePreviewOfAnExportStatesTheRiskAndTheWayToTheOperationId() {
        assertSaysThatTheExportIsUnclear(
            String.join(" ", preview("export", export(true)).effects()));
    }

    @Test
    void aFailedExportHasNoRuntimeExport() {
        for (RuntimeException failure : List.of(
            new NotConnectedException(error(ErrorCode.UNREACHABLE).error()),
            new InubitRefusal(error(ErrorCode.UNEXPECTED_RESPONSE).error()))) {
            server.changeFailure = failure;

            Response.Completed completed = previewAndConfirm("export", export(true));

            assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.FAILED);
            assertThat(completed.runtimeExport()).isEmpty();
            assertThat(records.records.getLast().outcome()).isEqualTo(AuditOutcome.FAILED);
        }
    }

    @Test
    void aLostAnswerOfAResumeIsUnknownAndTheListIsReadAgain() {
        blocked(2);
        server.changeFailure = error(ErrorCode.TIMEOUT);

        Response.Completed completed = previewAndConfirm("resume", operation());

        assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.UNKNOWN);
        assertThat(completed.result().inubitAnswer())
            .contains("outcome is unknown", "not sent again", "TIMEOUT");
        assertThat(completed.result().after()).contains("2 blocked processes on dev/node1");
        assertThat(records.records.getLast().inputs()).containsEntry("operationId", ID);
        assertThat(changesSent()).hasSize(1);
    }

    @Test
    void anUnexpectedFailureOfAChangeIsUnknown() {
        blocked(1);
        server.changeFailure = new IllegalStateException("boom");

        assertThat(previewAndConfirm("resume", operation()).result().outcome())
            .isEqualTo(ChangeOutcome.UNKNOWN);
        assertThat(records.records.getLast().outcome()).isEqualTo(AuditOutcome.UNKNOWN);
    }

    @Test
    void aFailedReadBeforeAChangeIsRefusedAndNothingIsSent() {
        server.failure = error(ErrorCode.TIMEOUT);

        assertThat(refusal(() -> call(DEV, "resume", operation(), Optional.empty())).code())
            .isEqualTo(ErrorCode.TIMEOUT);
        assertThat(outcomes()).containsExactly(AuditOutcome.REFUSED);
    }

    @Test
    void withoutAnAuditRecordNothingIsSent() {
        ChangePreview preview = preview("export", export(true));
        records.failing.add(AuditOutcome.PENDING);

        assertThat(refusal(() -> confirm(preview, export(true))).code())
            .isEqualTo(ErrorCode.INTERNAL);
        assertThat(changesSent()).isEmpty();
    }

    @Test
    void aTextOfAnotherCommandWithExitOneLeavesAResumeAndADeletionUnknown() throws IOException {
        for (String action : List.of("resume", "deleteBlocked")) {
            blocked(2);
            server.startCli = startCli("No process found with id 100000001", 1);

            Response.Completed completed = previewAndConfirm(action, operation());

            assertThat(completed.result().outcome()).as(action).isEqualTo(ChangeOutcome.UNKNOWN);
            assertThat(completed.result().inubitAnswer())
                .startsWith("The outcome is unknown")
                .contains("UNEXPECTED_RESPONSE", "Excerpt: No process found with id 100000001");
            assertThat(records.records.getLast().outcome()).isEqualTo(AuditOutcome.UNKNOWN);
        }
    }

    @Test
    void as13ATextOfAnotherCommandWithExitOneLeavesAnExportUnknown() throws IOException {
        server.startCli = startCli("No process found with id 100000001", 1);

        Response.Completed completed = previewAndConfirm("export", export(true));

        assertThat(completed.result().outcome()).isEqualTo(ChangeOutcome.UNKNOWN);
        assertSaysThatTheExportIsUnclear(completed.result().inubitAnswer());
        assertThat(completed.result().inubitAnswer())
            .contains("Excerpt: No process found with id 100000001");
        assertThat(completed.runtimeExport()).contains(new RuntimeExport(Optional.empty(),
            Optional.empty(), FILE, Optional.empty()));
        assertSaysThatTheExportIsUnclear(lastAuditText());
    }

    @Test
    void anExportAnswerWithoutAnOperationIdIsShownAfterTheFixedText() throws IOException {
        server.startCli = startCli("Runtime data export was queued as job 17", 0);

        Response.Completed completed = previewAndConfirm("export", export(true));

        assertThat(completed.result().inubitAnswer())
            .startsWith("Outcome and operation id are unknown")
            .endsWith("Excerpt: Runtime data export was queued as job 17");
        assertThat(completed.runtimeExport()).contains(new RuntimeExport(Optional.empty(),
            Optional.empty(), FILE, Optional.empty()));
        assertSaysThatTheExportIsUnclear(lastAuditText());
    }

    @Test
    void aFilterTooLongForTheAuditIsMarkedAndNamedByItsHash() throws Exception {
        List<String> values = IntStream.range(0, 50)
            .mapToObj(i -> "order%010d".formatted(i)).toList();
        Map<String, Object> fields = export(true);
        fields.put("conditions", List.of(Map.of("column", "orderKey", "in", values)));
        String full = String.valueOf(fields.get("conditions"));
        String sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
            .digest(full.getBytes(StandardCharsets.UTF_8)));

        previewAndConfirm("export", fields);

        assertThat(records.records).hasSize(3).allSatisfy(record ->
            assertThat(record.inputs().get("conditions")).hasSize(500)
                .startsWith(full.substring(0, 100))
                .endsWith(" [cut, sha256 of the full value: " + sha256 + "]"));
    }

    @Test
    void theErrorOfASendLeaksNoSecret() {
        server.changeFailure = new ToolErrorException(ToolError.of(ErrorCode.TIMEOUT,
            "StartCLI: " + TestSecrets.FREE_TEXT_SECRETS, "c", "s"));

        Response.Completed completed = previewAndConfirm("export", export(true));

        TestSecrets.assertNoLeak(completed.toString());
        TestSecrets.assertNoLeak(records.records.toString());
    }
}
