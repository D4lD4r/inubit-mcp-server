package de.dadecker.inubit.mcp.adapter.xslt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import javax.xml.transform.stream.StreamSource;
import net.sf.saxon.s9api.Processor;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XsltTransformer;
import org.junit.jupiter.api.Test;

/**
 * T029 (research D-11, clarification 4): the deterministic stand-ins of the INUBIT extension
 * functions, with the arities found in real stylesheets.
 */
class InubitStandInsTest {

    private static final String NAMESPACES = """
        xmlns:Misc="java:com.inubit.ibis.xsltext.Misc"
        xmlns:Formatter="java:com.inubit.ibis.xsltext.Formatter"
        xmlns:ISFunctions="java:com.inubit.ibis.xsltext.ISFunctions"
        xmlns:UUID="java:java.util.UUID"
        xmlns:Thread="java:java.lang.Thread"
        xmlns:XThread="http://xml.apache.org/xalan/java/java.lang.Thread"
        xmlns:URLDecoder="java:java.net.URLDecoder"
        """;

    private InubitStandIns standIns;

    /** The text output of {@code select} evaluated on {@code <x><y>1</y></x>}. */
    private String eval(String select, Optional<Instant> now) throws SaxonApiException {
        standIns = new InubitStandIns(now);
        Processor processor = new Processor(false);
        standIns.register(processor);
        String stylesheet = "<xsl:stylesheet version=\"3.0\""
            + " xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\" " + NAMESPACES
            + " exclude-result-prefixes=\"#all\"><xsl:output method=\"text\"/>"
            + "<xsl:template match=\"/\"><xsl:value-of select=\"" + select.replace("&", "&amp;")
                .replace("<", "&lt;").replace("\"", "&quot;")
            + "\" separator=\"|\"/></xsl:template></xsl:stylesheet>";
        XsltTransformer transformer;
        try {
            transformer = processor.newXsltCompiler().compile(new StreamSource(
                new StringReader(stylesheet))).load();
        } catch (SaxonApiException e) {
            return fail("the stand-ins do not serve %s: %s", select, e.getMessage());
        }
        StringWriter out = new StringWriter();
        transformer.setSource(new StreamSource(new StringReader("<x><y>1</y></x>")));
        transformer.setDestination(processor.newSerializer(out));
        transformer.transform();
        return out.toString();
    }

    private String eval(String select) throws SaxonApiException {
        return eval(select, Optional.empty());
    }

    @Test
    void identifiersAreFixed() throws SaxonApiException {
        assertThat(eval("Misc:guid(), string(UUID:randomUUID())"))
            .isEqualTo("00000000-0000-0000-0000-000000000000|"
                + "00000000-0000-0000-0000-000000000000");
        assertThat(standIns.used()).containsExactly("Misc.guid", "UUID.randomUUID");
    }

    @Test
    void timeIsTheFixedInstantOrTheRunsNow() throws SaxonApiException {
        assertThat(eval("Formatter:getDateTime('yyyy-MM-dd HH:mm'),"
            + " Formatter:getDateTime('dd. MMMM yyyy', 'de'),"
            + " Formatter:getDateTime('HH:mm', 'de', 'GMT+2')"))
            .isEqualTo("2000-01-01 00:00|01. Januar 2000|02:00");
        assertThat(eval("Formatter:getDateTime('yyyy-MM-dd')",
            Optional.of(Instant.parse("2026-10-06T12:00:00Z")))).isEqualTo("2026-10-06");
        assertThat(standIns.assumed()).isEmpty();
    }

    @Test
    void getDateAsStringFormatsMilliseconds() throws SaxonApiException {
        // INUBIT 7.4 Javadoc: getDateAsString(milliseconds) in the format ddMMyyyy_HHmmss; the
        // time zone is not documented (assumed UTC)
        assertThat(eval("Formatter:getDateAsString(90061000)")).isEqualTo("02011970_010101");
        assertThat(standIns.assumed()).containsExactly("Formatter.getDateAsString");
    }

    @Test
    void crIsACarriageReturn() throws SaxonApiException {
        assertThat(eval("concat('a', Formatter:cr(), 'b')")).isEqualTo("a\rb");
    }

    @Test
    void datesAreConverted() throws SaxonApiException {
        assertThat(eval("Formatter:changeDateFormat('2026-10-06', 'yyyy-MM-dd|dd.MM.yyyy')"))
            .isEqualTo("06.10.2026");
        assertThat(eval("Formatter:changeDateFormat('not a date', 'yyyy-MM-dd|dd.MM.yyyy')"))
            .as("an unparseable value stays").isEqualTo("not a date");
        assertThat(eval("Formatter:parseSchemaDateToSQLTimestamp('2026-10-06T12:30:00')"))
            .isEqualTo("2026-10-06 12:30:00.0");
    }

    @Test
    void convertDateStringTakesTheDocumentedArguments() throws SaxonApiException {
        // INUBIT 7.4 Javadoc of com.inubit.ibis.xsltext.Formatter: four arguments are (date,
        // input format, output format, locale), five add the output locale, nine are (date,
        // input format, input time zone, input offset in hours, input locale, output format,
        // output time zone, output offset in hours, output locale)
        assertThat(eval("Formatter:convertDateString('06.10.2026', 'dd.MM.yyyy',"
            + " 'yyyy-MM-dd', 'de')")).isEqualTo("2026-10-06");
        assertThat(eval("Formatter:convertDateString('06. Oktober 2026', 'dd. MMMM yyyy',"
            + " 'yyyy-MM-dd', 'de')")).as("the fourth argument is the locale of the input")
            .isEqualTo("2026-10-06");
        assertThat(eval("Formatter:convertDateString('06. Oktober 2026', 'dd. MMMM yyyy',"
            + " 'dd MMMM yyyy', 'de', 'en_GB')")).isEqualTo("06 October 2026");
        assertThat(eval("Formatter:convertDateString('06.10.2026 12:00', 'dd.MM.yyyy HH:mm',"
            + " 'UTC', 0, 'de', 'yyyy-MM-dd HH:mm', 'Europe/Berlin', 0, 'en')"))
            .isEqualTo("2026-10-06 14:00");
        assertThat(standIns.assumed()).isEmpty();
        assertThat(standIns.fallbacks()).isEmpty();
    }

    @Test
    void aTimeZoneOffsetOfConvertDateStringIsAnAssumption() throws SaxonApiException {
        // how INUBIT combines a time zone with an offset in hours is not documented: assumed
        // to be added to the zone's offset, so GMT with offset 1 is GMT+01:00
        assertThat(eval("Formatter:convertDateString('06.10.2026 12:00', 'dd.MM.yyyy HH:mm',"
            + " 'GMT', 1, 'de', 'HH:mm', 'GMT', 0, 'en')")).isEqualTo("11:00");
        assertThat(standIns.assumed()).containsExactly("Formatter.convertDateString");
        assertThat(eval("Formatter:convertDateString('06.10.2026 12:00', 'dd.MM.yyyy HH:mm',"
            + " 'Europe/Berlin', 1, 'de', 'HH:mm', 'UTC', 0, 'en')"))
            .as("the offset adds to the zone's offset at that date, daylight saving included")
            .isEqualTo("09:00");
    }

    @Test
    void aDateWithTrailingTextIsKept() throws SaxonApiException {
        assertThat(eval("Formatter:convertDateString('06.10.2026xyz', 'dd.MM.yyyy',"
            + " 'yyyy-MM-dd', 'de')")).isEqualTo("06.10.2026xyz");
        assertThat(standIns.fallbacks()).containsExactly(
            "Formatter.convertDateString: the date could not be read and was kept");
    }

    @Test
    void formatNumberConvertsBetweenLocalesAndDatatypes() throws SaxonApiException {
        // the examples of the INUBIT 7.4 Javadoc of Formatter.formatNumber
        assertThat(eval("Formatter:formatNumber('1.234,56', 'de', 'en'),"
            + " Formatter:formatNumber('1.234,56', 'de', 'int'),"
            + " Formatter:formatNumber('1.234,56', 'de', 'double'),"
            + " Formatter:formatNumber('1234.56', 'double', 'de'),"
            + " Formatter:formatNumber('1234.56', 'double', 'en'),"
            + " Formatter:formatNumber('1234.56', 'double', 'int'),"
            + " Formatter:formatNumber('1234', 'int', 'double'),"
            + " Formatter:formatNumber('1234', 'int', 'long')"))
            .isEqualTo("1,234.56|1234|1234.56000|1.234,56|1,234.56|1234|1234.00000|1234");
        assertThat(standIns.assumed()).isEmpty();
        assertThat(standIns.fallbacks()).isEmpty();
    }

    @Test
    void anUnreadableNumberIsKept() throws SaxonApiException {
        assertThat(eval("Formatter:formatNumber('x', 'de', 'en')")).isEqualTo("x");
        assertThat(standIns.fallbacks()).containsExactly(
            "Formatter.formatNumber: the number could not be read and was kept");
        assertThat(eval("Formatter:formatNumber('NaN', 'de', 'en')")).isEqualTo("NaN");
        assertThat(standIns.fallbacks()).containsExactly(
            "Formatter.formatNumber: the number could not be read and was kept");
    }

    @Test
    void textAndNumbers() throws SaxonApiException {
        assertThat(eval("Formatter:trim('  a b  '), Formatter:isNumber('12.5'),"
            + " Formatter:isNumber('x')"))
            .isEqualTo("a b|true|false");
        assertThat(eval("concat('a', Formatter:crlf(), 'b', Formatter:lf())"))
            .isEqualTo("a\r\nb\n");
        assertThat(eval("URLDecoder:decode('a%20b%2Fc')")).isEqualTo("a b/c");
    }

    @Test
    void encodingRoundTrips() throws SaxonApiException, IOException {
        assertThat(eval("Misc:encode('abc'), Misc:encode('abc', 'UTF-8'), Misc:decode('YWJj'),"
            + " ISFunctions:encode('abc')")).isEqualTo("YWJj|YWJj|abc|YWJj");
        byte[] compressed = Base64.getDecoder().decode(eval(
            "Misc:encodeWithCompression('abc')"));
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("abc");
        }
        assertThat(standIns.assumed()).isEmpty();
    }

    @Test
    void encodingTakesAnOptionalCharset() throws SaxonApiException, IOException {
        // INUBIT 7.4 Javadoc: encode, decode and encodeWithCompression take the encoding as an
        // optional second argument
        assertThat(eval("ISFunctions:encode('ä', 'ISO-8859-1'),"
            + " Misc:decode('5A==', 'ISO-8859-1')")).isEqualTo("5A==|ä");
        byte[] compressed = Base64.getDecoder().decode(eval(
            "Misc:encodeWithCompression('ä', 'ISO-8859-1')"));
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            assertThat(in.readAllBytes()).containsExactly(0xE4);
        }
    }

    @Test
    void xmlStringsAndNodes() throws SaxonApiException {
        assertThat(eval("count(Misc:stringToBranch('<a><b/><b/></a>')/a/b),"
            + " name(ISFunctions:deserialize('<c/>')/*)")).isEqualTo("2|c");
        assertThat(eval("ISFunctions:serialize(/x/y)")).isEqualTo("<y>1</y>");
        assertThat(eval("Misc:stringToBranch('<!DOCTYPE a [<!ENTITY e SYSTEM \"file:///\">]>"
            + "<a>&e;</a>')")).as("a document type declaration is not parsed: empty")
            .isEmpty();
    }

    @Test
    void variablesLiveForOneRun() throws SaxonApiException {
        // INUBIT 7.4 Javadoc: the storage name comes first; setVariableStorage returns the
        // storage name, setVariable the value
        assertThat(eval("Misc:setVariableStorage('run'), Misc:setVariable('run', 'k', 'v'),"
            + " Misc:getVariable('run', 'k')"))
            .isEqualTo("run|v|v");
        assertThat(standIns.used()).containsExactly("Misc.getVariable", "Misc.setVariable",
            "Misc.setVariableStorage");
        assertThat(standIns.assumed()).isEmpty();
        assertThat(standIns.fallbacks()).isEmpty();
    }

    @Test
    void aMissingVariableOrStorageIsAFallback() throws SaxonApiException {
        // INUBIT returns "null" from getVariable and "" from setVariable on an error; a storage
        // made by an earlier run of the server is unknown to a local run
        assertThat(eval("Misc:setVariableStorage('run'), Misc:getVariable('run', 'other'),"
            + " Misc:setVariable('elsewhere', 'k', 'v')"))
            .isEqualTo("run|null|");
        assertThat(standIns.fallbacks()).containsExactly(
            "Misc.getVariable: variable 'other' was not set in storage 'run' in this run;"
                + " 'null' returned",
            "Misc.setVariable: storage 'elsewhere' was not created in this run; nothing set");
    }

    @Test
    void assumedBehaviourAndFallbacksAreRecorded() throws SaxonApiException {
        // review I2: an OK run must never rest silently on an invented result
        eval("Misc:guid(), Formatter:getDateTime('yyyy')");
        assertThat(standIns.assumed()).isEmpty();
        assertThat(standIns.fallbacks()).isEmpty();

        eval("Misc:encode('abc'), Formatter:parseSchemaDateToSQLTimestamp('2026-10-06')");
        assertThat(standIns.assumed()).containsExactly(
            "Formatter.parseSchemaDateToSQLTimestamp");
        assertThat(standIns.fallbacks()).isEmpty();

        eval("Formatter:changeDateFormat('not a date', 'yyyy-MM-dd|dd.MM.yyyy'),"
            + " count(Misc:stringToBranch('<a')), count(ISFunctions:deserialize('<b'))");
        assertThat(standIns.fallbacks()).containsExactly(
            "Formatter.changeDateFormat: the date could not be read and was kept",
            "ISFunctions.deserialize: the text is not well-formed XML; empty result",
            "Misc.stringToBranch: the text is not well-formed XML; empty result");
    }

    @Test
    void aDateFormatWithoutBarIsAFallback() throws SaxonApiException {
        // stage-3 minor 4
        assertThat(eval("Formatter:changeDateFormat('06.10.2026', 'dd.MM.yyyy')"))
            .isEqualTo("06.10.2026");
        assertThat(standIns.fallbacks()).containsExactly("Formatter.changeDateFormat: the"
            + " format has no 'input|output' separator; the date was kept");
    }

    @Test
    void sleepReturnsAtOnce() throws SaxonApiException {
        long start = System.nanoTime();

        assertThat(eval("Thread:sleep(600000), XThread:sleep(600000), 'done'"))
            .isEqualTo("done");

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(
            30));
        assertThat(standIns.used()).containsExactly("Thread.sleep");
    }

    @Test
    void twoRunsGiveTheSameResult() throws SaxonApiException {
        String select = "Misc:guid(), Formatter:getDateTime('yyyyMMddHHmmssSSS')";

        assertThat(eval(select)).isEqualTo(eval(select));
    }
}
