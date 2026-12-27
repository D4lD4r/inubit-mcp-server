package de.dadecker.inubit.mcp.adapter.cli.admin;

import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.SecretTextMasker;
import de.dadecker.inubit.mcp.infra.SecretScrubber;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The answer of {@code process export} (feature 022, US5, research D-4).
 *
 * <p>Recorded on 8.1.17 (T069, fixtures {@code admin-runtime-export*}): a success sentence, then
 * {@code cluster:}, {@code node:}, {@code file path:} and {@code Operation ID is: <uuid>}, one per
 * line. The export has run when INUBIT answers at all, so an unknown answer is never an error: it
 * gives a {@link RuntimeExport} without the parts that cannot be read, and with the answer if the
 * operation id is one of them.
 */
public final class RuntimeExportAnswerParser {

    private static final String HOST = "node: ";
    private static final String PATH = "file path: ";
    private static final String OPERATION_ID = "Operation ID is: ";
    private static final Pattern UUID = Pattern.compile(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private RuntimeExportAnswerParser() {
    }

    /**
     * @param fileName the archive name of the call
     * @param block    the answer's lines after the client's preamble
     */
    public static RuntimeExport parse(String fileName, List<String> block) {
        Optional<String> operationId =
            value(block, OPERATION_ID).filter(id -> UUID.matcher(id).matches());
        return new RuntimeExport(operationId, shown(value(block, HOST)), fileName,
            shown(value(block, PATH)),
            operationId.isPresent() ? Optional.empty() : excerpt(block));
    }

    /** Masked and cut like every excerpt of an unknown answer. */
    private static Optional<String> excerpt(List<String> block) {
        return UnknownOutput.of("process export", "the answer of a successful export", block)
            .error().excerpt().filter(text -> !text.isBlank());
    }

    /** The value after {@code label}, if exactly one line has it. */
    private static Optional<String> value(List<String> block, String label) {
        List<String> values = block.stream().map(String::strip)
            .filter(line -> line.startsWith(label))
            .map(line -> line.substring(label.length()).strip())
            .toList();
        return values.size() == 1 ? Optional.of(values.getFirst()) : Optional.empty();
    }

    /** Masked, and left out rather than cut if too long. */
    private static Optional<String> shown(Optional<String> value) {
        return value.map(text -> SecretTextMasker.mask(SecretScrubber.global().scrub(text)))
            .filter(text -> text.length() <= RuntimeExport.MAX_PATH_LENGTH);
    }
}
