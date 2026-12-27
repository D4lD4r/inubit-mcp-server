package de.dadecker.inubit.mcp.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * What a run-time data export answered (feature 022, US5, data-model.md "RuntimeTransfer
 * results").
 *
 * @param operationId the id of the export; empty if INUBIT's answer names no readable one, so the
 *                    outcome of the export is unknown (US5 AS13)
 * @param host        the INUBIT host that ran the export, as INUBIT names it
 * @param fileName    the archive name of the call
 * @param archivePath where INUBIT says it wrote the archive, at most
 *                    {@value #MAX_PATH_LENGTH} characters
 * @param unreadAnswer INUBIT's answer, masked and bounded, if it names no readable operation id;
 *                    it goes into the result's answer text and is no part of the reported export
 */
public record RuntimeExport(Optional<String> operationId, Optional<String> host, String fileName,
    Optional<String> archivePath, Optional<String> unreadAnswer) {

    public static final int MAX_PATH_LENGTH = 500;

    public RuntimeExport {
        Objects.requireNonNull(operationId, "operationId");
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(archivePath, "archivePath");
        Objects.requireNonNull(unreadAnswer, "unreadAnswer");
    }

    /** An export as it is reported: without INUBIT's answer. */
    public RuntimeExport(Optional<String> operationId, Optional<String> host, String fileName,
        Optional<String> archivePath) {
        this(operationId, host, fileName, archivePath, Optional.empty());
    }

    public RuntimeExport withoutAnswer() {
        return new RuntimeExport(operationId, host, fileName, archivePath);
    }
}
