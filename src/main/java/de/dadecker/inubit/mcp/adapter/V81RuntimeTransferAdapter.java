package de.dadecker.inubit.mcp.adapter;

import de.dadecker.inubit.mcp.adapter.cli.admin.CliRuntimeTransferRunner;
import de.dadecker.inubit.mcp.domain.model.BlockedProcess;
import de.dadecker.inubit.mcp.domain.model.ExportFilter;
import de.dadecker.inubit.mcp.domain.model.RuntimeExport;
import de.dadecker.inubit.mcp.domain.model.WritePermit;
import de.dadecker.inubit.mcp.domain.port.RuntimeTransferPort;
import java.util.List;
import java.util.Objects;

/**
 * The 8.1 {@link RuntimeTransferPort} (feature 022, US5, research D-4); 9.0 uses it too. Every
 * action is one run of the node's {@link CliRuntimeTransferRunner}.
 */
final class V81RuntimeTransferAdapter implements RuntimeTransferPort {

    private final CliRuntimeTransferRunner transfer;

    V81RuntimeTransferAdapter(CliRuntimeTransferRunner transfer) {
        this.transfer = Objects.requireNonNull(transfer, "transfer");
    }

    @Override
    public RuntimeExport export(String fileName, boolean excludeModel, ExportFilter filter,
        WritePermit permit) {
        return transfer.export(fileName, excludeModel, filter, permit);
    }

    @Override
    public List<BlockedProcess> listBlocked(String operationId) {
        return transfer.listBlocked(operationId);
    }

    @Override
    public String resume(String operationId, WritePermit permit) {
        return transfer.resume(operationId, permit);
    }

    @Override
    public String deleteBlocked(String operationId, WritePermit permit) {
        return transfer.deleteBlocked(operationId, permit);
    }

    @Override
    public String toString() {
        return "V81RuntimeTransferAdapter[" + transfer + "]";
    }
}
