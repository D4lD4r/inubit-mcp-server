package de.dadecker.inubit.mcp.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import de.dadecker.inubit.mcp.adapter.cli.CliCommand;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.adapter.cli.UnlistedRuntimeDataCommand;
import de.dadecker.inubit.mcp.adapter.os.OsPrivateFileSystem;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.InubitVersion;
import de.dadecker.inubit.mcp.domain.model.NodeId;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.port.PrivateFileSystem;
import de.dadecker.inubit.mcp.live.OperateServerReadsLiveTestSupport.CliRead;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Feature 022 T069, live set LS-1: runs exactly one owner-approved {@code process} command once,
 * on a <b>non-production</b> INUBIT 8.1 node, and records its raw output owner-only in
 * {@code <INUBIT_LIVE_RECORD_DIR>/t069-v81/}.
 *
 * <p>{@code INUBIT_LIVE_T069_STEP} names the step of {@code live-checks.md},
 * {@code INUBIT_LIVE_T069_ARGUMENT} its operation id, column or path, and
 * {@code INUBIT_LIVE_T069_APPROVED} repeats {@code <group>/<node> | <command>} of the approval
 * line; any difference fails before a contact. A step that has a recording is not run again.
 */
@Tag("live")
@Timeout(1800)
class RuntimeDataLiveTest {

    @Test
    void oneApprovedStepIsRecordedOnce() throws IOException {
        Map<String, String> environment = System.getenv();
        String step = environment.get("INUBIT_LIVE_T069_STEP");
        Assumptions.assumeTrue(step != null, "INUBIT_LIVE_T069_STEP is not set");
        LiveTarget live = LiveTarget.resolve();
        NodeId node = live.node();
        CliCommand command = UnlistedRuntimeDataCommand.of(step,
            Optional.ofNullable(environment.get("INUBIT_LIVE_T069_ARGUMENT")));
        assertEquals(node + " | " + command.commandLine(),
            environment.get("INUBIT_LIVE_T069_APPROVED"), "the approval names another command");
        Path directory = OperateServerReadsLiveTestSupport.recordDirectory(environment,
            Path.of("").toAbsolutePath()).resolve("t069-v81");
        CliRead run = new CliRead("S" + step, "process", command);
        PrivateFileSystem files = OsPrivateFileSystem.forHost();
        files.createDirectories(directory);
        for (String suffix : new String[] {".stdout", ".error"}) {
            assertFalse(Files.exists(directory.resolve(run.stem() + suffix)),
                "step " + step + " has a recording; nothing was run");
        }
        EffectiveNodeConfig server = live.loaded().config().effectiveNodes().stream()
            .filter(candidate -> candidate.id().equals(node)).findFirst().orElseThrow();
        try (OperateServerLiveConnection connection =
                OperateServerLiveConnection.open(live, server, environment, files)) {
            InubitVersion version = connection.requireV81();
            CliRunner cli = connection.cli(version);
            Optional<ErrorCode> error = Optional.empty();
            try {
                cli.checkAvailable(server);
                cli.run(server, connection.username, connection.password, command,
                    server.cliTimeout(), connection.guard);
            } catch (ToolErrorException e) {
                error = Optional.of(e.error().code());
            }
            System.err.println(OperateServerReadsLiveTestSupport.recordCli(files, directory, node,
                run, connection.recorder.runs(), error).replace("T054", "T069"));
        }
    }
}
