package de.dadecker.inubit.mcp.domain.port;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;

/**
 * What a verify report may show of the files of one verification (feature 029, research D-6). The
 * application never puts the content of a file into a report by itself.
 */
public interface ReportMask {

    /**
     * What a report may show of one file.
     *
     * @param sent    the sent side as it may be shown; empty if the file is missing there or
     *                {@code leftOut} is present
     * @param server  the server side, likewise
     * @param notes   what the shown content does not say; names, never values
     * @param leftOut why no content is shown
     */
    record Shown(Optional<byte[]> sent, Optional<byte[]> server, List<String> notes,
        Optional<String> leftOut) {

        public Shown {
            Objects.requireNonNull(sent, "sent");
            Objects.requireNonNull(server, "server");
            notes = List.copyOf(notes);
            Objects.requireNonNull(leftOut, "leftOut");
        }

        /** No content of either side, for {@code reason}. */
        public static Shown withheld(String reason) {
            return new Shown(Optional.empty(), Optional.empty(), List.of(), Optional.of(reason));
        }

        @Override
        public String toString() {
            return "Shown[" + (leftOut.isPresent() ? "left out" : "content") + ", "
                + notes.size() + " notes]";
        }
    }

    /** The reason of a mask that cannot say what of a file is secret. */
    String NOT_SUPPORTED = "masking is not supported for this file";

    /** A mask that shows no content at all. */
    static ReportMask leavingEverythingOut() {
        return new ReportMask() {
            @Override
            public Shown file(String path) {
                return Shown.withheld(NOT_SUPPORTED);
            }

            @Override
            public Shown other(byte[] sent, byte[] server) {
                return Shown.withheld(NOT_SUPPORTED);
            }

            @Override
            public String toString() {
                return "ReportMask[all content left out]";
            }
        };
    }

    /** What a report may show of the workflow, module or document file {@code path}. */
    Shown file(String path);

    /**
     * The documents that a secret position of a sent module refers to: file path to the reason why
     * their content is left out, as {@link Shown#leftOut} holds it (without the
     * "content left out: " prefix of a report line).
     */
    default SortedMap<String, String> secretDocuments() {
        return Collections.emptySortedMap();
    }

    /**
     * What a report may show of any other file, e.g. a repository file; a side that is
     * {@code null} is missing.
     */
    Shown other(byte[] sent, byte[] server);
}
