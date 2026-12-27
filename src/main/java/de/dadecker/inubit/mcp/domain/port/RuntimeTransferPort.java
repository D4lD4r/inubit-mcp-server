package de.dadecker.inubit.mcp.domain.port;

import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import java.util.List;

/**
 * The run-time data of one INUBIT server for `transfer_runtime_data` (feature 022, US5, research
 * D-4), over StartCLI. The archive is neither moved, validated nor imported (IMC-64). Failures are
 * thrown as {@link de.dadecker.inubit.mcp.domain.model.ToolErrorException} with the server id; a
 * {@link de.dadecker.inubit.mcp.domain.model.NotConnectedException} means that INUBIT was not
 * reached.
 *
 * <p>Every change takes the {@link WritePermit} of the call's admission for this port's node and
 * is handed off under the node's {@link WriteLock}; after a version change since the admission it
 * is refused with {@code UNSUPPORTED_VERSION} and nothing is sent. A permit for another node is an
 * {@link IllegalArgumentException}; nothing is sent.
 */
public interface RuntimeTransferPort {

    /**
     * Exports the run-time data of the matching processes into an archive on the INUBIT host and
     * blocks them ({@code process export}). An answer without a readable operation id is returned,
     * not thrown.
     */
    RuntimeExport export(String fileName, boolean excludeModel, ExportFilter filter,
        WritePermit permit);

    /**
     * The processes the operation keeps blocked ({@code process listBlocked}).
     *
     * @throws de.dadecker.inubit.mcp.domain.model.InubitRefusal if INUBIT answers that there are
     *     none, which it does for an unknown operation id too
     */
    List<BlockedProcess> listBlocked(String operationId);

    /**
     * Lets the blocked processes go on ({@code process resume}).
     *
     * @return INUBIT's answer, which names no number of processes
     */
    String resume(String operationId, WritePermit permit);

    /**
     * Deletes the blocked processes ({@code process deleteBlocked}).
     *
     * @return INUBIT's answer, which names no number of processes
     */
    String deleteBlocked(String operationId, WritePermit permit);
}
