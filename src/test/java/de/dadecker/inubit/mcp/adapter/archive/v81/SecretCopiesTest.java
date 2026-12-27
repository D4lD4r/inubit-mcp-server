package de.dadecker.inubit.mcp.adapter.archive.v81;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import de.dadecker.inubit.mcp.domain.model.SecretPlaceholder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T012 (feature 029, research D-9): copies of a secret are found through XML escapes and white
 * space, and replaced everywhere but in the places that keep a report readable. The secrets are
 * generated, and every comparison is a boolean, so that no failure prints one.
 */
class SecretCopiesTest {

    private static final String PLACEHOLDER = placeholder("Mime.Sign.Password");

    private final SecretCopies copies = new SecretCopies();

    private static String placeholder(String path) {
        return new SecretPlaceholder(path).render();
    }

    /** {@code length} random hexadecimal digits. */
    private static String secret(int length) {
        StringBuilder secret = new StringBuilder();
        while (secret.length() < length) {
            secret.append(UUID.randomUUID().toString().replace("-", ""));
        }
        return secret.substring(0, length);
    }

    private void add(String value) {
        add(value, "Mime.Sign.Password");
    }

    private void add(String value, String path) {
        copies.add(value, new SecretPlaceholder(path));
    }

    private String mask(String text) {
        return new String(copies.mask(text.getBytes(StandardCharsets.UTF_8)),
            StandardCharsets.UTF_8);
    }

    private String maskXml(String xml) {
        return new String(copies.maskXml(xml.getBytes(StandardCharsets.UTF_8)),
            StandardCharsets.UTF_8);
    }

    private static void assertSame(String actual, String expected) {
        assertThat(actual.equals(expected)).as("masked text is the expected one").isTrue();
    }

    @Test
    void aValueOfSevenCharactersIsNotCounted() {
        String value = secret(7);
        add(value);

        assertSame(mask("a " + value + " b"), "a " + value + " b");
    }

    @Test
    void aValueOfEightCharactersIsMasked() {
        String value = secret(8);
        add(value);

        assertSame(mask("a " + value + " b " + value), "a " + PLACEHOLDER + " b " + PLACEHOLDER);
    }

    @Test
    void whiteSpaceDoesNotCountTowardsTheEightCharacters() {
        String value = secret(3) + " \n " + secret(4);
        add(value);

        assertSame(mask(value), value);
    }

    @Test
    void escapesDoNotCountTowardsTheEightCharacters() {
        String value = secret(3) + "&amp;&amp;&#x41;";
        add(value);

        assertSame(mask(value), value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"&amp;", "&#38;", "&#x26;", "&amp;amp;", "&amp;#38;",
        "&#38;amp;amp;"})
    void referencesInTheTextStandForTheirCharacter(String reference) {
        String head = secret(4);
        String tail = secret(4);
        add(head + "&" + tail);

        assertSame(mask("(" + head + reference + tail + ")"), "(" + PLACEHOLDER + ")");
    }

    @ParameterizedTest
    @ValueSource(strings = {"&lt;<", "&gt;>", "&quot;\"", "&apos;'"})
    void anEscapedValueIsFoundAsPlainText(String referenceAndCharacter) {
        String reference = referenceAndCharacter.substring(0, referenceAndCharacter.length() - 1);
        char plain = referenceAndCharacter.charAt(referenceAndCharacter.length() - 1);
        String head = secret(4);
        String tail = secret(4);
        add(head + reference + tail);

        assertSame(mask("(" + head + plain + tail + ")"), "(" + PLACEHOLDER + ")");
    }

    @Test
    void lineBreaksAndIndentationInTheTextAreIgnored() {
        String head = secret(6);
        String tail = secret(6);
        add(head + tail);

        assertSame(mask("x\n    " + head + "\r\n\t&#10;  " + tail + "\ny"),
            "x\n    " + PLACEHOLDER + "\ny");
    }

    @Test
    void overlappingMatchesBecomeThePlaceholderOfTheLongerValue() {
        String text = secret(20);
        add(text.substring(0, 10), "short");
        add(text.substring(8, 20), "long");

        assertSame(mask("<" + text + ">"), "<" + placeholder("long") + ">");
    }

    @Test
    void anElementNameAndAnAttributeNameStay() {
        String value = "n" + secret(11);
        add(value);

        assertSame(maskXml("<" + value + " " + value + "=\"" + value + "\">" + value + "</" + value
            + ">"), "<" + value + " " + value + "=\"" + PLACEHOLDER + "\">" + PLACEHOLDER + "</"
            + value + ">");
    }

    @Test
    void theValuesOfNameAndTypeStay() {
        String value = secret(12);
        add(value);

        assertSame(maskXml("<p name=\"" + value + "\" type='" + value + "' other='" + value
            + "'/>"), "<p name=\"" + value + "\" type='" + value + "' other='" + PLACEHOLDER
            + "'/>");
    }

    @Test
    void aPlaceholderAndAFileReferenceStay() {
        String value = secret(12);
        add(value);
        String xml = "<p><a>" + placeholder(value) + "</a><b>@file:" + value + ".xsl</b></p>";

        assertSame(maskXml(xml), xml);
    }

    @Test
    void aFileReferenceInsideOtherTextProtectsNothing() {
        String value = secret(12);
        add(value);

        assertSame(maskXml("<a>see @file:" + value + "</a>"),
            "<a>see @file:" + PLACEHOLDER + "</a>");
    }

    @Test
    void commentsCdataAndInstructionsAreNotProtected() {
        String value = secret(12);
        add(value);

        assertSame(maskXml("<!-- <" + value + "> --><![CDATA[<" + value + ">]]><?pi <" + value
            + ">?>"), "<!-- <" + PLACEHOLDER + "> --><![CDATA[<" + PLACEHOLDER + ">]]><?pi <"
            + PLACEHOLDER + ">?>");
    }

    @Test
    void aMatchThatRunsOverProtectedPlacesKeepsThem() {
        String head = secret(5);
        String tail = secret(5);
        add(head + "<b name=\"k\"/>" + tail);

        assertSame(maskXml("<a>" + head + "<b name=\"k\"/>\n  " + tail + "</a>"),
            "<a>" + PLACEHOLDER + "<b name=\"k\"/>\n  " + PLACEHOLDER + "</a>");
    }

    @Test
    void aMatchThatRunsOverAPlaceholderKeepsIt() {
        String head = secret(5);
        String tail = secret(5);
        String other = placeholder("Other.Password");
        add(head + other + tail);

        assertSame(maskXml("<a>" + head + other + tail + "</a>"),
            "<a>" + PLACEHOLDER + other + PLACEHOLDER + "</a>");
    }

    @Test
    void aMatchThatRunsOverAFileReferenceKeepsIt() {
        String head = secret(5);
        String tail = secret(5);
        String reference = "<b>@file:document.bin</b>";
        add(head + reference + tail);

        assertSame(maskXml("<a>" + head + reference + tail + "</a>"),
            "<a>" + PLACEHOLDER + reference + PLACEHOLDER + "</a>");
    }

    @Test
    void outsideXmlNothingIsProtected() {
        String value = secret(12);
        add(value);

        assertSame(mask("<p name=\"" + value + "\"/>"), "<p name=\"" + PLACEHOLDER + "\"/>");
    }

    @Test
    void aPlaceholderAndAFileReferenceAreNoValues() {
        String text = placeholder("Some.Long.Path") + " @file:document.xsl";
        add(placeholder("Some.Long.Path"));
        add("@file:document.xsl");

        assertSame(mask(text), text);
    }

    @Test
    void contentThatIsNoUtf8IsSearchedAndKeepsItsOtherBytes() {
        String value = secret(12);
        add(value);

        byte[] masked = copies.mask(("äÿ " + value + " ü")
            .getBytes(StandardCharsets.ISO_8859_1));

        assertSame(new String(masked, StandardCharsets.ISO_8859_1), "äÿ " + PLACEHOLDER + " ü");
    }

    @Test
    void contentWithoutACopyComesBackByteForByte() {
        add(secret(12));
        byte[] content = {(byte) 0xef, (byte) 0xbb, (byte) 0xbf, 0, (byte) 0xc3, (byte) 0xff};

        assertThat(copies.mask(content)).isEqualTo(content);
    }

    @Test
    void masksFiveMegabytesWithTwentyValuesInTime() {
        List<String> values = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            values.add(secret(32));
            add(values.get(i));
        }
        String line = "  <Property name=\"p\" type=\"String\">a &amp; b &amp;lt; c</Property>\n";
        String xml = "<r>\n" + line.repeat(5 * 1024 * 1024 / line.length())
            + String.join("\n", values) + "</r>";

        String masked = assertTimeout(Duration.ofSeconds(5), () -> maskXml(xml));

        assertThat(values.stream().noneMatch(masked::contains)).isTrue();
    }
}
