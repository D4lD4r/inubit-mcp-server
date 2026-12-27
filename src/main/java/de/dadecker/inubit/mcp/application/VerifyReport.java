package de.dadecker.inubit.mcp.application;

import de.dadecker.inubit.mcp.domain.port.ReportMask;
import de.dadecker.inubit.mcp.domain.port.ReportMask.Shown;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The blocks and document lines of the verify report of one verification (feature 029, research
 * D-6, contracts/verify-report.md §2, §3). Only what the {@link ReportMask} shows of a file gets
 * into a block. The mask is built for the first block or line, so a verification without a
 * difference never runs it; a mask that fails only leaves content out, the verdict is none of its
 * business.
 */
final class VerifyReport {

    private static final Logger LOG = LoggerFactory.getLogger(VerifyReport.class);

    private final Supplier<ReportMask> builder;
    private final Set<String> blocked = new HashSet<>();
    private ReportMask mask;

    VerifyReport(Supplier<ReportMask> builder) {
        this.builder = builder;
    }

    /**
     * The block of the differing workflow, module or document file {@code path}.
     *
     * @param scope what was exported from the server
     */
    List<String> block(String path, String scope) {
        blocked.add(path);
        Shown shown = shown(path);
        List<String> lines = new ArrayList<>();
        lines.add("=== " + path);
        if (shown.leftOut().isPresent()) {
            lines.add("\\ content left out: " + shown.leftOut().get());
            return lines;
        }
        byte[] sent = shown.sent().orElse(null);
        byte[] server = shown.server().orElse(null);
        lines.add("--- intended: " + size(sent));
        lines.add("+++ " + scope + " on the server: " + size(server));
        // equal renderings: the difference is masked, and a line diff would guess at another one
        boolean equal = Arrays.equals(sent, server);
        if (!equal) {
            StringBuilder diff = new StringBuilder();
            ConflictDetector.LineDiff.append(diff, path, "intended", "server now", sent, server);
            diff.toString().lines().forEach(lines::add);
        }
        shown.notes().forEach(note -> lines.add("\\ " + note));
        if (equal) {
            lines.add("\\ the shown content is equal; the difference is in a masked place");
        }
        return lines;
    }

    /**
     * The lines at the end of a report: the documents behind a secret position that no block
     * names, e.g. because both sides are equal. They are no difference of their own.
     */
    List<String> documentLines() {
        try {
            return mask().secretDocuments().entrySet().stream()
                .filter(document -> !blocked.contains(document.getKey()))
                .map(document -> "\\ " + document.getKey() + ": content left out: "
                    + document.getValue())
                .toList();
        } catch (RuntimeException e) {
            logFailure(e);
            return List.of();
        }
    }

    private static String size(byte[] content) {
        return content == null ? "(missing)" : content.length + " bytes";
    }

    private Shown shown(String path) {
        try {
            return mask().file(path);
        } catch (RuntimeException e) {
            logFailure(e);
            return ReportMask.leavingEverythingOut().file(path);
        }
    }

    private ReportMask mask() {
        if (mask == null) {
            try {
                mask = builder.get();
            } catch (RuntimeException e) {
                logFailure(e);
                mask = ReportMask.leavingEverythingOut();
            }
        }
        return mask;
    }

    /** The class only: the message of the exception may quote content. */
    private static void logFailure(RuntimeException e) {
        LOG.warn("The verify report leaves content out: the report mask failed with {}",
            e.getClass().getName());
    }
}
