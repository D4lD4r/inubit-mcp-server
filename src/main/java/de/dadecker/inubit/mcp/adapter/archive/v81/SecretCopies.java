package de.dadecker.inubit.mcp.adapter.archive.v81;

import de.dadecker.inubit.mcp.domain.model.SecretPlaceholder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds copies of secret values in a text and replaces them by the placeholder of their position
 * (feature 029, research D-9). Value and text are compared in a {@link Canonical} form, so a copy
 * that is escaped or wrapped differently is found too.
 */
final class SecretCopies {

    private static final int MINIMUM_LENGTH = 8;
    private static final Map<String, Integer> NAMED_REFERENCES =
        Map.of("amp", (int) '&', "lt", (int) '<', "gt", (int) '>', "quot", (int) '"', "apos",
            (int) '\'');
    /** A tag (group 1); comments, CDATA and instructions are matched so their content is none. */
    private static final Pattern MARKUP = Pattern.compile(
        "<!--.*?-->|<!\\[CDATA\\[.*?]]>|<\\?.*?\\?>"
            + "|(</?[\\p{L}_:](?:\"[^\"]*+\"|'[^']*+'|[^<>\"']++)*+>)",
        Pattern.DOTALL);
    private static final Pattern ATTRIBUTE =
        Pattern.compile("([^\\s=/<>\"']+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')");
    private static final Pattern PLACEHOLDER_OR_REFERENCE = Pattern.compile(
        "\\$\\{secret:[^{}]+}|(?<=>)" + EmbeddedDocuments.FILE_REFERENCE + "[^<\r\n]*+(?=</)");

    /**
     * A stretch {@code [start, end)} of the original text, the length of the value found there and
     * what replaces it.
     */
    private record Match(int start, int end, int length, String placeholder) {

        /** One match over both, named by the longer value; this one starts first. */
        Match with(Match next) {
            return new Match(start, Math.max(end, next.end), Math.max(length, next.length),
                next.length > length ? next.placeholder : placeholder);
        }
    }

    /** Canonical value to placeholder. */
    private final Map<String, String> values = new LinkedHashMap<>();

    /** Takes {@code value} as a secret, unless it is too short or only refers to one. */
    void add(String value, SecretPlaceholder placeholder) {
        String stripped = value.strip();
        if (SecretPlaceholder.isPlaceholder(stripped)
            || stripped.startsWith(EmbeddedDocuments.FILE_REFERENCE)) {
            return;
        }
        String canonical = Canonical.of(value).text();
        if (canonical.codePointCount(0, canonical.length()) >= MINIMUM_LENGTH) {
            values.putIfAbsent(canonical, placeholder.render());
        }
    }

    /** {@code content} with every copy replaced. */
    byte[] mask(byte[] content) {
        return mask(content, false);
    }

    /** As {@link #mask}, but element and attribute names and references of XML stay. */
    byte[] maskXml(byte[] content) {
        return mask(content, true);
    }

    private byte[] mask(byte[] content, boolean xml) {
        Charset charset = StandardCharsets.UTF_8;
        String text;
        try {
            text = charset.newDecoder().decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException e) {
            charset = StandardCharsets.ISO_8859_1;
            text = new String(content, charset);
        }
        List<Match> matches = matches(text);
        if (matches.isEmpty()) {
            return content;
        }
        BitSet kept = xml ? protectedPlaces(text) : new BitSet();
        return replace(text, matches, kept).getBytes(charset);
    }

    /** The copies in {@code text} by position; overlapping ones are one, named by the longest. */
    private List<Match> matches(String text) {
        Canonical canonical = Canonical.of(text);
        List<Match> found = new ArrayList<>();
        values.forEach((value, placeholder) -> canonical.find(value, placeholder, found));
        found.sort(Comparator.comparingInt(Match::start));
        List<Match> merged = new ArrayList<>();
        for (Match next : found) {
            if (merged.isEmpty() || next.start() >= merged.getLast().end()) {
                merged.add(next);
            } else {
                merged.set(merged.size() - 1, merged.getLast().with(next));
            }
        }
        return merged;
    }

    /** Markup apart from attribute values other than {@code name} and {@code type}, and more. */
    private static BitSet protectedPlaces(String text) {
        BitSet kept = new BitSet(text.length());
        Matcher markup = MARKUP.matcher(text);
        while (markup.find()) {
            if (markup.group(1) == null) {
                continue;
            }
            kept.set(markup.start(), markup.end());
            Matcher attribute = ATTRIBUTE.matcher(text).region(markup.start(), markup.end());
            while (attribute.find()) {
                int value = attribute.group(2) != null ? 2 : 3;
                if (!attribute.group(1).equals("name") && !attribute.group(1).equals("type")) {
                    kept.clear(attribute.start(value), attribute.end(value));
                }
            }
        }
        Matcher reference = PLACEHOLDER_OR_REFERENCE.matcher(text);
        while (reference.find()) {
            kept.set(reference.start(), reference.end());
        }
        return kept;
    }

    private static String replace(String text, List<Match> matches, BitSet kept) {
        StringBuilder masked = new StringBuilder(text.length());
        int copied = 0;
        for (Match match : matches) {
            int start = kept.nextClearBit(match.start());
            while (start < match.end()) {
                int nextKept = kept.nextSetBit(start);
                int end = nextKept < 0 ? match.end() : Math.min(nextKept, match.end());
                String piece = text.substring(start, end);
                if (!piece.isBlank()) {
                    int from = start + piece.indexOf(piece.strip());
                    masked.append(text, copied, from).append(match.placeholder());
                    copied = from + piece.strip().length();
                }
                start = kept.nextClearBit(end);
            }
        }
        return masked.append(text, copied, text.length()).toString();
    }

    /**
     * A text with its XML references resolved until nothing changes and without white space;
     * character {@code i} comes from {@code [starts[i], ends[i])} of the original.
     */
    private record Canonical(String text, int[] starts, int[] ends) {

        static Canonical of(String original) {
            StringBuilder resolved = new StringBuilder(original.length());
            int[] starts = new int[original.length()];
            int[] ends = new int[original.length()];
            for (int i = 0; i < original.length(); i++) {
                starts[resolved.length()] = i;
                ends[resolved.length()] = i + 1;
                resolved.append(original.charAt(i));
                resolveTail(resolved, starts, ends);
            }
            return withoutWhiteSpace(resolved, starts, ends);
        }

        /**
         * Resolves a reference that ends the text, and again if its character ends another one
         * (double escaping), so one pass over the original is enough.
         */
        private static void resolveTail(StringBuilder resolved, int[] starts, int[] ends) {
            while (!resolved.isEmpty() && resolved.charAt(resolved.length() - 1) == ';') {
                int ampersand = resolved.length() - 2;
                while (ampersand >= 0 && isReferenceCharacter(resolved.charAt(ampersand))) {
                    ampersand--;
                }
                if (ampersand < 0 || resolved.charAt(ampersand) != '&') {
                    return;
                }
                Optional<String> character =
                    referenced(resolved.substring(ampersand + 1, resolved.length() - 1));
                if (character.isEmpty()) {
                    return;
                }
                int end = ends[resolved.length() - 1];
                resolved.setLength(ampersand);
                resolved.append(character.get());
                for (int i = ampersand; i < resolved.length(); i++) {
                    starts[i] = starts[ampersand];
                    ends[i] = end;
                }
            }
        }

        private static boolean isReferenceCharacter(char c) {
            return c == '#' || c < 128 && Character.isLetterOrDigit(c);
        }

        /** The character the reference {@code &name;} stands for, if it is one. */
        private static Optional<String> referenced(String name) {
            if (!name.startsWith("#")) {
                return Optional.ofNullable(NAMED_REFERENCES.get(name)).map(Character::toString);
            }
            boolean hexadecimal = name.startsWith("#x");
            try {
                return Optional.of(Character.toString(
                    Integer.parseInt(name.substring(hexadecimal ? 2 : 1), hexadecimal ? 16 : 10)));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }

        private static Canonical withoutWhiteSpace(StringBuilder resolved, int[] starts,
            int[] ends) {
            StringBuilder text = new StringBuilder(resolved.length());
            for (int i = 0; i < resolved.length(); i++) {
                if (!Character.isWhitespace(resolved.charAt(i))) {
                    starts[text.length()] = starts[i];
                    ends[text.length()] = ends[i];
                    text.append(resolved.charAt(i));
                }
            }
            return new Canonical(text.toString(), starts, ends);
        }

        /** Adds every occurrence of {@code value} to {@code matches}. */
        void find(String value, String placeholder, List<Match> matches) {
            for (int at = text.indexOf(value); at >= 0; at = text.indexOf(value, at + 1)) {
                matches.add(new Match(starts[at], ends[at + value.length() - 1], value.length(),
                    placeholder));
            }
        }
    }
}
