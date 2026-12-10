package de.dadecker.inubit.mcp.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The outcome of an import call that INUBIT did not refuse (feature 028, research D-1, D-3). */
class ImportOutcomeTest {

    private static final RawOutput OUTPUT = new RawOutput("out", "err");

    @Test
    void readCarriesTheProtocol() {
        ImportProtocol protocol = new ImportProtocol(List.of(), 0);

        ImportOutcome outcome = new ImportOutcome.Read(protocol);

        assertThat(outcome).isInstanceOfSatisfying(ImportOutcome.Read.class,
            read -> assertThat(read.protocol()).isSameAs(protocol));
        assertThatThrownBy(() -> new ImportOutcome.Read(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void protocolMissingCarriesReasonAndOutput() {
        ImportOutcome outcome = new ImportOutcome.ProtocolMissing("StartCLI printed no import protocol", OUTPUT);

        assertThat(outcome).isInstanceOfSatisfying(ImportOutcome.ProtocolMissing.class, missing -> {
            assertThat(missing.reason()).isEqualTo("StartCLI printed no import protocol");
            assertThat(missing.output()).isSameAs(OUTPUT);
        });
    }

    @Test
    void protocolMissingNeedsANonBlankReasonAndAnOutput() {
        assertThatThrownBy(() -> new ImportOutcome.ProtocolMissing(null, OUTPUT))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ImportOutcome.ProtocolMissing("", OUTPUT))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ImportOutcome.ProtocolMissing(" \t\n", OUTPUT))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ImportOutcome.ProtocolMissing("reason", null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void rawOutputKeepsBothStreams() {
        assertThat(OUTPUT.stdout()).isEqualTo("out");
        assertThat(OUTPUT.stderr()).isEqualTo("err");
        assertThat(new RawOutput("", "").stdout()).isEmpty();
        assertThatThrownBy(() -> new RawOutput(null, "")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RawOutput("", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void rawOutputToStringGivesSizesOnlyNeverContent() {
        RawOutput output = new RawOutput("stdout-content-xyz", "stderr-ä");

        assertThat(output.toString())
            .isEqualTo("RawOutput[stdout=18 chars, stderr=8 chars]")
            .doesNotContain("stdout-content").doesNotContain("stderr-");
        assertThat(new ImportOutcome.ProtocolMissing("The import protocol has no Total line", output).toString())
            .doesNotContain("stdout-content").doesNotContain("stderr-ä");
    }
}
