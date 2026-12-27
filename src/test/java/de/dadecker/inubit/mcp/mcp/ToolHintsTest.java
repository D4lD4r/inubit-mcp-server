package de.dadecker.inubit.mcp.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import de.dadecker.inubit.mcp.mcp.tools.OperateServerTool;
import de.dadecker.inubit.mcp.mcp.tools.TransferRuntimeDataTool;
import org.junit.jupiter.api.Test;

/** T023: read-only tools that are not idempotent (export_artifacts records a history entry). */
class ToolHintsTest {

    @Test
    void theTwoArgumentFactoryStaysIdempotent() {
        assertThat(ToolHints.readOnly("Show", true))
            .isEqualTo(new ToolHints("Show", true, false, true, true));
    }

    @Test
    void aReadOnlyToolCanBeNonIdempotent() {
        assertThat(ToolHints.readOnly("Export", true, false))
            .isEqualTo(new ToolHints("Export", true, false, false, true));
        assertThat(ToolHints.readOnly("Check", false, true))
            .isEqualTo(new ToolHints("Check", true, false, true, false));
    }

    /**
     * Feature 018 (T022): find_partners reads only and may be repeated; open world, since it talks
     * to INUBIT.
     */
    @Test
    void findPartnersIsReadOnlyIdempotentAndOpenWorld() {
        ToolHints hints = ToolHints.readOnly("Find partners in the INUBIT Partner Management",
            true, true);

        assertThat(hints).isEqualTo(new ToolHints(
            "Find partners in the INUBIT Partner Management", true, false, true, true));
    }

    /** Feature 015 (research R-1): export_archives writes local files but changes nothing in INUBIT. */
    @Test
    void localWriteIsNeitherReadOnlyNorDestructiveNorIdempotentButOpenWorld() {
        ToolHints hints = ToolHints.localWrite("Export archives");

        assertThat(hints.title()).isEqualTo("Export archives");
        assertThat(hints.readOnly()).isFalse();
        assertThat(hints.destructive()).isFalse();
        assertThat(hints.idempotent()).isFalse();
        assertThat(hints.openWorld()).isTrue();
    }

    /**
     * Feature 022 (T061, contracts/mcp-tools-delta.md "Annotations"): every change tool, e.g.
     * operate_server, is destructive and not idempotent.
     */
    @Test
    void operateServerIsDestructiveNotIdempotentAndOpenWorld() {
        ToolHints hints = new OperateServerTool(request -> {
            throw new AssertionError("not called");
        }).annotations();

        assertThat(hints).isEqualTo(ToolHints.destructive("Operate an INUBIT {node}"));
        assertThat(hints.readOnly()).isFalse();
        assertThat(hints.destructive()).isTrue();
        assertThat(hints.idempotent()).isFalse();
        assertThat(hints.openWorld()).isTrue();
    }

    /** Feature 022 (T073): transfer_runtime_data is a change tool although one action reads. */
    @Test
    void transferRunTimeDataIsDestructiveNotIdempotentAndOpenWorld() {
        ToolHints hints = new TransferRuntimeDataTool(request -> {
            throw new AssertionError("not called");
        }, (node, operationId, offset, limit, mcpClient) -> {
            throw new AssertionError("not called");
        }).annotations();

        assertThat(hints).isEqualTo(
            ToolHints.destructive("Transfer run-time data of an INUBIT {node}"));
    }

    /** Feature 019 (research D-10): record_knowledge writes local notes only, no INUBIT. */
    @Test
    void localOnlyWriteIsLikeLocalWriteButClosedWorld() {
        ToolHints hints = ToolHints.localOnlyWrite("Record a note");

        assertThat(hints.title()).isEqualTo("Record a note");
        assertThat(hints.readOnly()).isFalse();
        assertThat(hints.destructive()).isFalse();
        assertThat(hints.idempotent()).isFalse();
        assertThat(hints.openWorld()).isFalse();
    }
}
