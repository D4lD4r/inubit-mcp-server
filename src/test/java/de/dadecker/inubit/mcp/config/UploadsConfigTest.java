package de.dadecker.inubit.mcp.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Feature 022 (research D-9, data-model.md UploadsConfig): the profile's {@code uploads} block. */
class UploadsConfigTest {

    private static final long KIB = 1024;
    private static final long MIB = 1024 * KIB;

    @Test
    void uploadsAreOffWithTheDefaultLimits() {
        UploadsConfig uploads = new UploadsConfig(null, null);

        assertThat(uploads).isEqualTo(UploadsConfig.EMPTY);
        assertThat(uploads.folders()).isEmpty();
        assertThat(uploads.maxBytes()).isEqualTo(new UploadsConfig.MaxBytes(MIB, MIB, 10 * MIB,
            50 * MIB, 50 * MIB, 50 * MIB, 200 * MIB));
    }

    @Test
    void theFoldersAreCopied() {
        List<Path> folders = new ArrayList<>(List.of(Path.of("uploads")));

        UploadsConfig uploads = new UploadsConfig(folders, null);
        folders.clear();

        assertThat(uploads.folders()).containsExactly(Path.of("uploads"));
    }

    @ParameterizedTest
    @CsvSource({"1024, 1KiB", "1536, 1536", "1048576, 1MiB", "1049600, 1025KiB",
        "4294967296, 4GiB"})
    void aSizeIsWrittenInTheLargestUnitThatDividesIt(long bytes, String text) {
        assertThat(UploadsConfig.ByteSize.text(bytes)).isEqualTo(text);
    }
}
