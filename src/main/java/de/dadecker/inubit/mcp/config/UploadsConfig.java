package de.dadecker.inubit.mcp.config;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code uploads} block of a profile (feature 022, research D-9): the local files the server may
 * send to INUBIT. Validity is checked by {@link ConfigValidator}.
 *
 * @param folders  the folders an uploaded file must lie in; empty (the default) turns uploads off
 * @param maxBytes the size limit of each file type
 */
public record UploadsConfig(List<Path> folders, MaxBytes maxBytes) {

    public static final UploadsConfig EMPTY = new UploadsConfig(null, null);

    public UploadsConfig {
        folders = Optionals.copyOrEmpty(folders);
        maxBytes = Optionals.orDefault(maxBytes, Defaults.BUILTIN_UPLOAD_MAX_BYTES);
    }

    /** The limits in bytes, one per key of {@code uploads.maxBytes}. */
    public record MaxBytes(long license, long keystore, long userImport, long ediRules,
        long metadataImport, long isConnectorInput, long library) {

        @JsonCreator
        static MaxBytes fromYaml(
            @JsonProperty("license") ByteSize license,
            @JsonProperty("keystore") ByteSize keystore,
            @JsonProperty("userImport") ByteSize userImport,
            @JsonProperty("ediRules") ByteSize ediRules,
            @JsonProperty("metadataImport") ByteSize metadataImport,
            @JsonProperty("isConnectorInput") ByteSize isConnectorInput,
            @JsonProperty("library") ByteSize library) {
            MaxBytes defaults = Defaults.BUILTIN_UPLOAD_MAX_BYTES;
            return new MaxBytes(
                bytesOr(license, defaults.license()),
                bytesOr(keystore, defaults.keystore()),
                bytesOr(userImport, defaults.userImport()),
                bytesOr(ediRules, defaults.ediRules()),
                bytesOr(metadataImport, defaults.metadataImport()),
                bytesOr(isConnectorInput, defaults.isConnectorInput()),
                bytesOr(library, defaults.library()));
        }

        private static long bytesOr(ByteSize size, long fallback) {
            return size == null ? fallback : size.bytes();
        }
    }

    /**
     * A size as written in the YAML: {@code <n>KiB}, {@code <n>MiB}, {@code <n>GiB} or plain
     * bytes.
     */
    record ByteSize(long bytes) {

        private static final Pattern WRITTEN = Pattern.compile("(\\d+)(KiB|MiB|GiB)?");
        /** The units from the smallest to the largest, each 1024 times the one before. */
        private static final List<String> UNITS = List.of("KiB", "MiB", "GiB");

        /** Empty for any other text and for a size beyond {@code long}. */
        static Optional<ByteSize> parse(String written) {
            Matcher matcher = WRITTEN.matcher(written);
            if (!matcher.matches()) {
                return Optional.empty();
            }
            long factor = matcher.group(2) == null ? 1 : factor(matcher.group(2));
            try {
                return Optional.of(new ByteSize(
                    Math.multiplyExact(Long.parseLong(matcher.group(1)), factor)));
            } catch (NumberFormatException | ArithmeticException e) {
                return Optional.empty();
            }
        }

        /** {@code bytes} in the largest unit that divides it, else as plain bytes. */
        static String text(long bytes) {
            for (int i = UNITS.size() - 1; i >= 0; i--) {
                long factor = factor(UNITS.get(i));
                if (bytes % factor == 0) {
                    return bytes / factor + UNITS.get(i);
                }
            }
            return String.valueOf(bytes);
        }

        private static long factor(String unit) {
            return 1L << 10 * (UNITS.indexOf(unit) + 1);
        }
    }
}
