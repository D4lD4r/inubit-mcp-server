package de.dadecker.inubit.mcp.adapter.cli;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The {@code process} commands of the live set LS-1 (feature 022, T069), as fixed texts outside
 * the allowlist of {@link CliCommand} (which since T070 holds some of these forms, but never
 * {@code import} or {@code validateExport}), with a checked operation id or column name where a
 * step needs one. Steps {@code 3b} (list of the second export) and {@code 4c} (validation of a
 * local copy) were added to the set during the recording. For the opt-in recording only.
 */
public final class UnlistedRuntimeDataCommand {

    private static final String ARCHIVE = "l22a.zip";
    private static final Pattern OPERATION = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9-]{0,79}$");
    private static final Pattern COLUMN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,63}$");
    private static final Pattern PATH =
        Pattern.compile("^/(([A-Za-z0-9_][A-Za-z0-9_.-]*|\\.\\.)/){1,20}l22a\\.zip$");

    private UnlistedRuntimeDataCommand() {
    }

    /** The command of {@code step}; {@code argument} is its id, column or path, if it takes one. */
    public static CliCommand of(String step, Optional<String> argument) {
        return CliCommand.unlisted(switch (step) {
            case "1" -> List.of("process", "--help");
            case "2", "6" -> List.of("process", "export", ARCHIVE, "--excludeModel",
                "--filterExpression", "'" + checked(COLUMN, argument) + "=l22test'");
            case "3", "3b", "8a" -> List.of("process", "listBlocked", checked(OPERATION, argument));
            case "4a" -> List.of("process", "validateExport", ARCHIVE);
            case "4b", "4c" -> List.of("process", "validateExport", checked(PATH, argument));
            case "5" -> List.of("process", "resume", checked(OPERATION, argument));
            case "7" -> List.of("process", "import", ARCHIVE);
            case "8b" -> List.of("process", "import", "l22missing.zip");
            case "9" -> List.of("process", "deleteBlocked", checked(OPERATION, argument));
            default -> throw new IllegalArgumentException("unknown LS-1 step");
        });
    }

    private static String checked(Pattern pattern, Optional<String> argument) {
        return argument.filter(value -> pattern.matcher(value).matches()).orElseThrow(
            () -> new IllegalArgumentException("the argument must match " + pattern));
    }
}
