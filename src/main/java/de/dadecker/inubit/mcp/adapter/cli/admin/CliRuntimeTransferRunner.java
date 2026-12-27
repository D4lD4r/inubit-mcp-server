package de.dadecker.inubit.mcp.adapter.cli.admin;

import de.dadecker.inubit.mcp.adapter.CredentialGuard;
import de.dadecker.inubit.mcp.adapter.cli.CliCommand;
import de.dadecker.inubit.mcp.adapter.cli.CliOutcome;
import de.dadecker.inubit.mcp.adapter.cli.CliOutput;
import de.dadecker.inubit.mcp.adapter.cli.CliOutputClassifier;
import de.dadecker.inubit.mcp.adapter.cli.CliResult;
import de.dadecker.inubit.mcp.adapter.cli.CliRunner;
import de.dadecker.inubit.mcp.config.EffectiveNodeConfig;
import de.dadecker.inubit.mcp.config.NodeCredentials;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.Durations;
import de.dadecker.inubit.mcp.domain.model.ErrorCode;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.InubitRefusal;
import de.dadecker.inubit.mcp.domain.model.NotConnectedException;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.SecretTextMasker;
import de.dadecker.inubit.mcp.domain.model.ToolError;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The StartCLI runs of {@code transfer_runtime_data} on an INUBIT 8.1/9.0 node (feature 022, US5,
 * research D-4), each one script-mode run of its {@link CliCommand} form: {@link #export} bounded
 * by the node's {@code cliExportTimeout}, {@link #listBlocked}, {@link #resume} and
 * {@link #deleteBlocked} by its {@code cliTimeout}. Every change takes a {@link WritePermit} and
 * is started by {@link CliRunner} inside {@code WriteLock.handOff}.
 *
 * <p>Failures are thrown with the node set. Those that end before INUBIT was reached (a wait for
 * a login, the pin check, a login that cannot connect) are {@link NotConnectedException}, so the
 * outcome of a change is not reported as unknown (research D-29). The one refusal recorded for
 * these commands, "no blocked processes" of {@code listBlocked} (T069), is an
 * {@link InubitRefusal}. The answers of {@code resume} and {@code deleteBlocked} are the recorded
 * sentences; any other is {@code UNEXPECTED_RESPONSE} with the masked answer as excerpt.
 *
 * <p>A failed run of a change keeps of the shared classifier's findings only those of the login
 * and the connection. Every other text was never recorded for these commands, so it is
 * {@code UNEXPECTED_RESPONSE} too and the outcome stays unknown (research D-29).
 */
public final class CliRuntimeTransferRunner {

    private static final String NO_BLOCKED_PROCESSES_MARKER = "RuntimeDataListErrorNoBlockedPIds";
    private static final String RESUMED = "Resume of processes successful";
    private static final String DELETED =
        "Deleting blocked processes successful for operation id: ";

    private final EffectiveNodeConfig server;
    private final NodeCredentials credentials;
    private final CredentialGuard guard;
    private final CliRunner runner;
    private final CliOutputClassifier classifier;

    public CliRuntimeTransferRunner(EffectiveNodeConfig server, NodeCredentials credentials,
        CredentialGuard guard, CliRunner runner, CliOutputClassifier classifier) {
        this.server = Objects.requireNonNull(server, "server");
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        this.guard = Objects.requireNonNull(guard, "guard");
        this.runner = Objects.requireNonNull(runner, "runner");
        this.classifier = Objects.requireNonNull(classifier, "classifier");
    }

    /**
     * {@code process export}.
     *
     * @throws ToolErrorException see the class comment; an answer without a readable operation id
     *     is returned, not thrown
     */
    public RuntimeExport export(String fileName, boolean excludeModel, ExportFilter filter,
        WritePermit permit) {
        CliCommand command = CliCommand.processExport(fileName, excludeModel, filter);
        CliResult result = run(command, Optional.of(permit), server.cliExportTimeout(),
            "cliExportTimeout");
        return RuntimeExportAnswerParser.parse(fileName,
            changeAnswer(command, "the answer of a successful export", result));
    }

    /**
     * {@code process listBlocked}.
     *
     * @throws InubitRefusal if INUBIT reports no blocked processes for the id
     * @throws ToolErrorException see the class comment
     */
    public List<BlockedProcess> listBlocked(String operationId) {
        CliResult result = run(CliCommand.processListBlocked(operationId), Optional.empty(),
            server.cliTimeout(), "cliTimeout");
        refuseNoBlockedProcesses(result);
        List<String> answer = answer(result);
        try {
            return BlockedListParser.parse(answer);
        } catch (ToolErrorException e) {
            throw located(e);
        }
    }

    /**
     * {@code process resume}.
     *
     * @return INUBIT's answer
     * @throws ToolErrorException see the class comment
     */
    public String resume(String operationId, WritePermit permit) {
        return change(CliCommand.processResume(operationId), permit, RESUMED);
    }

    /**
     * {@code process deleteBlocked}.
     *
     * @return INUBIT's answer
     * @throws ToolErrorException see the class comment
     */
    public String deleteBlocked(String operationId, WritePermit permit) {
        return change(CliCommand.processDeleteBlocked(operationId), permit, DELETED + operationId);
    }

    /** A change whose success INUBIT confirms with the one line {@code confirmation}. */
    private String change(CliCommand command, WritePermit permit, String confirmation) {
        String expected = "the line '" + confirmation + "'";
        List<String> answer = changeAnswer(command, expected,
            run(command, Optional.of(permit), server.cliTimeout(), "cliTimeout"));
        if (answer.size() == 1 && answer.getFirst().strip().equalsIgnoreCase(confirmation)) {
            return answer.getFirst().strip();
        }
        throw located(UnknownOutput.of(commandName(command), expected, answer));
    }

    /** As {@link #answer}, for a change (see the class comment). */
    private List<String> changeAnswer(CliCommand command, String expected, CliResult result) {
        try {
            return answer(result);
        } catch (ToolErrorException e) {
            if (holdsForAChange(e.error().code(), result)) {
                throw e;
            }
            CliOutput output = classifier.parse(result);
            List<String> printed = Stream.concat(output.outputLines().stream(),
                output.logLines().stream()).toList();
            throw located(UnknownOutput.of(commandName(command), expected, printed));
        }
    }

    /**
     * E.g. {@code process export}. The whole command line holds the filter, and a long one would
     * push INUBIT's excerpt out of the result.
     */
    private static String commandName(CliCommand command) {
        String[] words = command.commandLine().split(" ", 3);
        return words[0] + " " + words[1];
    }

    private static boolean holdsForAChange(ErrorCode code, CliResult result) {
        return switch (code) {
            case AUTH_FAILED, UNREACHABLE, TLS_ERROR, UNEXPECTED_RESPONSE -> true;
            case FORBIDDEN -> CliOutputClassifier.isMissingCliRight(result);
            default -> false;
        };
    }

    private CliResult run(CliCommand command, Optional<WritePermit> permit, Duration timeout,
        String timeoutSetting) {
        permit.ifPresent(write -> write.requireFor(server.id()));
        runner.checkAvailable(server);
        if (!credentials.complete()) {
            throw new ToolErrorException(ToolError.of(ErrorCode.AUTH_FAILED,
                "No INUBIT credentials are configured for " + server.id()
                    + ", so StartCLI cannot log in",
                "The username or password variable for " + server.id() + " is not set",
                guard.fixCredentials()).withNode(server.id()));
        }
        checkPinBeforeContact();
        String username = credentials.username().orElseThrow().value();
        try {
            return permit.isPresent()
                ? runner.run(server, username, credentials.password().orElseThrow().value(),
                    command, timeout, timeoutSetting, guard, permit.get())
                : runner.run(server, username, credentials.password().orElseThrow().value(),
                    command, timeout, timeoutSetting, guard);
        } catch (ToolErrorException e) {
            throw located(e);
        }
    }

    /**
     * The pin check {@link CliRunner#run} makes too, on its own first: only here is it certain
     * that its {@code TIMEOUT}, {@code UNREACHABLE} or {@code TLS_ERROR} came before StartCLI.
     */
    private void checkPinBeforeContact() {
        try {
            runner.checkPin(runner.select(server));
        } catch (ToolErrorException e) {
            throw new NotConnectedException(located(e).error());
        }
    }

    /** The answer's lines of a successful run; a failed run is thrown. */
    private List<String> answer(CliResult result) {
        CliOutput output = classifier.parse(result);
        if ((result.exitCode() != 0 || result.truncated()
            || CliOutputClassifier.isLoginFailure(result) || !output.nokMessages().isEmpty())
            && classifier.classify(result) instanceof CliOutcome.Failure failure) {
            throw failed(failure.error());
        }
        return output.outputLines();
    }

    /** The classifier reports these two codes only for a login that could not connect. */
    private ToolErrorException failed(ToolError error) {
        ToolErrorException failure = error.code() == ErrorCode.UNREACHABLE
            || error.code() == ErrorCode.TLS_ERROR
            ? new NotConnectedException(error) : new ToolErrorException(error);
        return located(failure);
    }

    private void refuseNoBlockedProcesses(CliResult result) {
        if (result.exitCode() == 0 || result.truncated()) {
            return;
        }
        classifier.parse(result).markers().stream()
            .filter(marker -> marker.code().equals(NO_BLOCKED_PROCESSES_MARKER))
            .findFirst()
            .ifPresent(marker -> {
                // the marker's text is "<sentence>@@@<operation id>"
                String sentence = marker.text().split("@@@", 2)[0];
                throw new InubitRefusal(ToolError.of(ErrorCode.UNEXPECTED_RESPONSE,
                    "StartCLI: " + SecretTextMasker.mask(SecretScrubber.global().scrub(sentence)),
                    "The operation id is unknown, or its processes were resumed or deleted",
                    "Check the operation id")).withNode(server.id());
            });
    }

    /** {@code failure} with the node set; its type is kept. */
    private ToolErrorException located(ToolErrorException failure) {
        if (failure.error().node().isPresent()) {
            return failure;
        }
        ToolError error = failure.error().withNode(server.id());
        return switch (failure) {
            case InubitRefusal refusal -> refusal.withNode(server.id());
            case NotConnectedException notConnected -> new NotConnectedException(error);
            default -> new ToolErrorException(error);
        };
    }

    @Override
    public String toString() {
        return "CliRuntimeTransferRunner[" + server.id() + ", timeout "
            + Durations.human(server.cliTimeout()) + "]";
    }
}
