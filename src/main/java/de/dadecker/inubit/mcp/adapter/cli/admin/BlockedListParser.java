package de.dadecker.inubit.mcp.adapter.cli.admin;

import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.ToolErrorException;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The answer of {@code process listBlocked} (feature 022, US5, research D-4).
 *
 * <p>Recorded on 8.1.17 (T069, fixture {@code admin-runtime-list-blocked}): the line
 * {@code Processes currently blocked:} and one process id per line. An id without blocked
 * processes is answered with a refusal, which the runner reports.
 */
public final class BlockedListParser {

    static final String COMMAND = "process listBlocked";

    private static final String HEADING = "Processes currently blocked:";
    private static final Pattern PROCESS_ID = Pattern.compile("[1-9][0-9]{0,18}");

    private BlockedListParser() {
    }

    /**
     * @param block the answer's lines after the client's preamble
     * @throws ToolErrorException {@code UNEXPECTED_RESPONSE} for any other form
     */
    public static List<BlockedProcess> parse(List<String> block) {
        List<String> lines = block.stream().map(String::strip).toList();
        if (lines.isEmpty() || !lines.getFirst().equals(HEADING)
            || !lines.stream().skip(1).allMatch(line -> PROCESS_ID.matcher(line).matches())) {
            throw UnknownOutput.of(COMMAND,
                "the line '" + HEADING + "' followed by one process id per line", block);
        }
        return lines.stream().skip(1).map(BlockedProcess::of).toList();
    }
}
