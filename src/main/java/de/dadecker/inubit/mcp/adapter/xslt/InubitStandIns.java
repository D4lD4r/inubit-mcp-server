package de.dadecker.inubit.mcp.adapter.xslt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.SortedSet;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPOutputStream;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import net.sf.saxon.expr.XPathContext;
import net.sf.saxon.lib.ExtensionFunctionCall;
import net.sf.saxon.lib.ExtensionFunctionDefinition;
import net.sf.saxon.om.Item;
import net.sf.saxon.om.NodeInfo;
import net.sf.saxon.om.Sequence;
import net.sf.saxon.om.StructuredQName;
import net.sf.saxon.query.QueryResult;
import net.sf.saxon.s9api.Processor;
import net.sf.saxon.trans.XPathException;
import net.sf.saxon.value.BooleanValue;
import net.sf.saxon.value.EmptySequence;
import net.sf.saxon.value.SequenceType;
import net.sf.saxon.value.StringValue;

/**
 * Deterministic stand-ins for the INUBIT XSLT extension functions (research D-11,
 * clarification 4), registered as Saxon <em>integrated extension functions</em> under the
 * namespace URIs real stylesheets use, with the arities found in the spike corpus. One instance
 * serves one run: it records which stand-ins were called ({@link #used()}) and holds the
 * variables of {@code Misc:setVariable}.
 *
 * <p>Fixed values: identifiers are {@value #GUID}; "now" is the run's {@code now} or
 * {@code 2000-01-01T00:00:00Z}; date patterns are {@link SimpleDateFormat} patterns and dates are
 * read and written in UTC unless a time zone is passed; {@code sleep} returns at once. Arguments
 * and results follow the Javadoc of {@code com.inubit.ibis.xsltext} in the INUBIT 7.4 plugin API
 * documentation. Where it does not say what a function does, the stand-in's Javadoc states the
 * assumed behaviour; a run that used a stand-in is reported as such, one that used an assumed
 * stand-in ({@link #ASSUMED}, or a call {@link #assume(String) marked} as assumed) or took a
 * fallback ({@link #fallbacks()}) also gets a warning.
 * {@code Formatter:calculateDateDifference} has no stand-in: its parameters are documented, but
 * not the form of its result (sign, rounding, number format), so a stylesheet that calls it is
 * not testable locally.
 */
public final class InubitStandIns {

    /** The identifier every GUID/UUID stand-in returns. */
    public static final String GUID = "00000000-0000-0000-0000-000000000000";
    /** The instant of the date/time stand-ins without a {@code now} of the run. */
    public static final Instant FIXED_NOW = Instant.parse("2000-01-01T00:00:00Z");

    /**
     * The stand-ins whose behaviour is assumed because the INUBIT documentation does not say
     * it; a run that uses one gets the warning {@code XSLT_STANDIN_ASSUMED} (review I2).
     */
    static final Set<String> ASSUMED = Set.of("Formatter.parseSchemaDateToSQLTimestamp");

    /** Fraction digits of the datatype {@code double} in {@code Formatter:formatNumber}. */
    private static final int DOUBLE_FRACTION_DIGITS = 5;
    private static final int MILLIS_PER_HOUR = 3_600_000;
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    /** The default countries INUBIT documents for a locale given as a language alone. */
    private static final Map<String, String> DEFAULT_COUNTRIES = Map.of("de", "DE", "en", "US");

    static final String MISC = "java:com.inubit.ibis.xsltext.Misc";
    static final String FORMATTER = "java:com.inubit.ibis.xsltext.Formatter";
    static final String IS_FUNCTIONS = "java:com.inubit.ibis.xsltext.ISFunctions";
    static final String UUID = "java:java.util.UUID";
    static final String THREAD = "java:java.lang.Thread";
    static final String XALAN_THREAD = "http://xml.apache.org/xalan/java/java.lang.Thread";
    static final String URL_DECODER = "java:java.net.URLDecoder";

    private final Instant now;
    private final SortedSet<String> used = new TreeSet<>();
    private final SortedSet<String> assumed = new TreeSet<>();
    private final SortedSet<String> fallbacks = new TreeSet<>();
    private final Set<String> storages = ConcurrentHashMap.newKeySet();
    private final Map<String, String> variables = new ConcurrentHashMap<>();

    /** @param now the instant of the date/time stand-ins; {@link #FIXED_NOW} if empty */
    public InubitStandIns(Optional<Instant> now) {
        this.now = now.orElse(FIXED_NOW);
    }

    /** The stand-ins called so far, e.g. {@code Misc.guid}, sorted. */
    public SortedSet<String> used() {
        synchronized (used) {
            return new TreeSet<>(used);
        }
    }

    /**
     * The stand-ins called so far whose behaviour is assumed, not documented (review I2), e.g.
     * {@code Misc.encode}, sorted.
     */
    public SortedSet<String> assumed() {
        synchronized (used) {
            return new TreeSet<>(assumed);
        }
    }

    /**
     * The fallbacks taken so far, e.g. a date that could not be read and was kept; each starts
     * with the stand-in's name (review I2).
     */
    public SortedSet<String> fallbacks() {
        synchronized (used) {
            return new TreeSet<>(fallbacks);
        }
    }

    private void fallback(String standIn, String what) {
        synchronized (used) {
            fallbacks.add(standIn + ": " + what);
        }
    }

    /** Marks one call of {@code standIn} as resting on assumed behaviour. */
    private void assume(String standIn) {
        synchronized (used) {
            assumed.add(standIn);
        }
    }

    /** True if extension calls in {@code namespace} are served by stand-ins. */
    public static boolean serves(String namespace) {
        return namespace.equals(MISC) || namespace.equals(FORMATTER)
            || namespace.equals(IS_FUNCTIONS) || namespace.equals(UUID)
            || namespace.equals(THREAD) || namespace.equals(XALAN_THREAD)
            || namespace.equals(URL_DECODER);
    }

    /** Registers every stand-in with {@code processor}. */
    public void register(Processor processor) {
        // --- Misc --------------------------------------------------------------------------
        /* guid(): a fixed identifier instead of a random one. */
        define(processor, MISC, "Misc", "guid", 0, 0, false, (c, a) -> string(GUID));
        /* encode(text[, charset]): base64 of the text in the charset (default UTF-8). */
        define(processor, MISC, "Misc", "encode", 1, 2, false, (c, a) -> string(
            Base64.getEncoder().encodeToString(text(a, 0).getBytes(charset(a, 1)))));
        /* decode(base64[, charset]): the decoded bytes read in the charset (default UTF-8). */
        define(processor, MISC, "Misc", "decode", 1, 2, false, (c, a) -> string(new String(
            Base64.getMimeDecoder().decode(text(a, 0).strip()), charset(a, 1))));
        /* encodeWithCompression(text[, charset]): base64 of the gzip-compressed text. */
        define(processor, MISC, "Misc", "encodeWithCompression", 1, 2, false,
            (c, a) -> string(Base64.getEncoder().encodeToString(gzip(text(a, 0),
                charset(a, 1)))));
        /* stringToBranch(xml): the text parsed into a document node. */
        define(processor, MISC, "Misc", "stringToBranch", 1, 1, false,
            (c, a) -> parse(c, text(a, 0), "Misc.stringToBranch"));
        /*
         * setVariableStorage(storage): creates the storage for this run (INUBIT keeps it in the
         * server until removeVariableStorage); returns the storage name.
         */
        define(processor, MISC, "Misc", "setVariableStorage", 1, 1, true, (c, a) -> {
            storages.add(text(a, 0));
            return string(text(a, 0));
        });
        /*
         * setVariable(storage, name, value): returns the value; "" (INUBIT's answer to an error)
         * with a fallback if the storage was not created in this run.
         */
        define(processor, MISC, "Misc", "setVariable", 3, 3, true, (c, a) -> {
            String storage = text(a, 0);
            if (!storages.contains(storage)) {
                fallback("Misc.setVariable", "storage '" + storage
                    + "' was not created in this run; nothing set");
                return string("");
            }
            variables.put(variable(storage, text(a, 1)), text(a, 2));
            return string(text(a, 2));
        });
        /*
         * getVariable(storage, name): the value set in this run; "null" (INUBIT's answer to an
         * error) with a fallback otherwise.
         */
        define(processor, MISC, "Misc", "getVariable", 2, 2, true, (c, a) -> {
            String value = variables.get(variable(text(a, 0), text(a, 1)));
            if (value == null) {
                fallback("Misc.getVariable", "variable '" + text(a, 1)
                    + "' was not set in storage '" + text(a, 0) + "' in this run; 'null'"
                    + " returned");
                return string("null");
            }
            return string(value);
        });

        // --- Formatter ---------------------------------------------------------------------
        /* changeDateFormat(date, 'in|out'): an unparseable date is returned unchanged. */
        define(processor, FORMATTER, "Formatter", "changeDateFormat", 2, 2, false, (c, a) -> {
            String patterns = text(a, 1);
            int bar = patterns.indexOf('|');
            if (bar < 0) {
                fallback("Formatter.changeDateFormat", "the format has no 'input|output'"
                    + " separator; the date was kept");
                return string(text(a, 0));
            }
            return string(convert(
                "Formatter.changeDateFormat", text(a, 0),
                patterns.substring(0, bar), Locale.ROOT, UTC, patterns.substring(bar + 1),
                Locale.ROOT, UTC));
        });
        /*
         * convertDateString: (date, inFormat, outFormat, locale) with four arguments, (date,
         * inFormat, outFormat, inLocale, outLocale) with five and (date, inFormat, inZone,
         * inOffsetHours, inLocale, outFormat, outZone, outOffsetHours, outLocale) with nine.
         * A locale is "language_COUNTRY" or a language with its default country; without a time
         * zone both sides are UTC. How a non-zero offset combines with the zone is not
         * documented: assumed added to the zone's own offset (the call is marked assumed). An
         * unparseable date is returned unchanged.
         */
        define(processor, FORMATTER, "Formatter", "convertDateString", 4, 9, false,
            this::convertDateString);
        /* trim(text): leading and trailing white space removed. */
        define(processor, FORMATTER, "Formatter", "trim", 1, 1, false,
            (c, a) -> string(text(a, 0).strip()));
        /*
         * formatNumber(number, source, target): source and target are each a locale ("de",
         * "en_GB") or one of the datatypes int, long and double. int and long cut the fraction
         * off, double prints five fraction digits, a locale groups thousands. Beyond the
         * documented examples (a negative fraction cut off, rounding beyond five fraction
         * digits for double or three for a locale) the call is marked assumed; an unreadable
         * number is returned unchanged.
         */
        define(processor, FORMATTER, "Formatter", "formatNumber", 3, 3, false,
            (c, a) -> string(formatNumber(text(a, 0), text(a, 1), text(a, 2))));
        define(processor, FORMATTER, "Formatter", "cr", 0, 0, false, (c, a) -> string("\r"));
        define(processor, FORMATTER, "Formatter", "crlf", 0, 0, false, (c, a) -> string("\r\n"));
        define(processor, FORMATTER, "Formatter", "lf", 0, 0, false, (c, a) -> string("\n"));
        /* getDateTime(pattern[, locale[, timeZone]]): "now" in the pattern, UTC by default. */
        define(processor, FORMATTER, "Formatter", "getDateTime", 1, 3, false,
            (c, a) -> string(format(Date.from(now), text(a, 0),
                a.length > 1 ? inubitLocale(text(a, 1)) : Locale.ROOT,
                a.length > 2 ? zone(text(a, 2)) : UTC)));
        /*
         * getDateAsString(milliseconds): the instant in the format ddMMyyyy_HHmmss; the time
         * zone is not documented, assumed UTC.
         */
        define(processor, FORMATTER, "Formatter", "getDateAsString", 1, 1, false, (c, a) -> {
            assume("Formatter.getDateAsString");
            try {
                return string(format(new Date(new BigDecimal(text(a, 0).strip()).longValue()),
                    "ddMMyyyy_HHmmss", Locale.ROOT, UTC));
            } catch (NumberFormatException e) {
                fallback("Formatter.getDateAsString", "the milliseconds could not be read; the"
                    + " text was kept");
                return string(text(a, 0));
            }
        });
        /* isNumber(text): true if the trimmed text is a decimal number. */
        define(processor, FORMATTER, "Formatter", "isNumber", 1, 1, false,
            (c, a) -> BooleanValue.get(isNumber(text(a, 0))));
        /*
         * parseSchemaDateToSQLTimestamp(date): assumed the java.sql.Timestamp text
         * ({@code yyyy-MM-dd HH:mm:ss.f}) of an xs:date or xs:dateTime, its time-zone offset
         * dropped (the documentation names a time zone but not what happens to it); else
         * unchanged.
         */
        define(processor, FORMATTER, "Formatter", "parseSchemaDateToSQLTimestamp", 1, 1, false,
            (c, a) -> string(sqlTimestamp(text(a, 0))));
        // --- ISFunctions -------------------------------------------------------------------
        /* serialize(node): the node as XML text without declaration. */
        define(processor, IS_FUNCTIONS, "ISFunctions", "serialize", 1, 1, false, (c, a) -> {
            Item item = a[0].head();
            return string(item instanceof NodeInfo node ? serialize(node)
                : item == null ? "" : item.getStringValue());
        });
        /* deserialize(xml): the text parsed into a document node. */
        define(processor, IS_FUNCTIONS, "ISFunctions", "deserialize", 1, 1, false,
            (c, a) -> parse(c, text(a, 0), "ISFunctions.deserialize"));
        /* encode(text[, charset]): base64 of the text in the charset (default UTF-8). */
        define(processor, IS_FUNCTIONS, "ISFunctions", "encode", 1, 2, false, (c, a) -> string(
            Base64.getEncoder().encodeToString(text(a, 0).getBytes(charset(a, 1)))));

        // --- Java classes ------------------------------------------------------------------
        define(processor, UUID, "UUID", "randomUUID", 0, 0, false, (c, a) -> string(GUID));
        /* sleep(millis): returns at once (no waiting in a check). */
        define(processor, THREAD, "Thread", "sleep", 1, 1, true,
            (c, a) -> EmptySequence.getInstance());
        define(processor, XALAN_THREAD, "Thread", "sleep", 1, 1, true,
            (c, a) -> EmptySequence.getInstance());
        /* decode(text[, charset]): URL decoding (UTF-8 unless a charset is given). */
        define(processor, URL_DECODER, "URLDecoder", "decode", 1, 2, false, (c, a) -> string(
            URLDecoder.decode(text(a, 0), charset(a, 1))));
    }

    /** One stand-in. */
    @FunctionalInterface
    private interface Body {

        Sequence call(XPathContext context, Sequence[] arguments) throws XPathException;
    }

    private void define(Processor processor, String namespace, String className, String local,
        int min, int max, boolean sideEffects, Body body) {
        String name = className + "." + local;
        processor.registerExtensionFunction(new ExtensionFunctionDefinition() {
            @Override
            public StructuredQName getFunctionQName() {
                return new StructuredQName("", namespace, local);
            }

            @Override
            public int getMinimumNumberOfArguments() {
                return min;
            }

            @Override
            public int getMaximumNumberOfArguments() {
                return max;
            }

            @Override
            public SequenceType[] getArgumentTypes() {
                SequenceType[] types = new SequenceType[max];
                Arrays.fill(types, SequenceType.ANY_SEQUENCE);
                return types;
            }

            @Override
            public SequenceType getResultType(SequenceType[] suppliedArgumentTypes) {
                return SequenceType.ANY_SEQUENCE;
            }

            @Override
            public boolean hasSideEffects() {
                return sideEffects;
            }

            @Override
            public ExtensionFunctionCall makeCallExpression() {
                return new ExtensionFunctionCall() {
                    @Override
                    public Sequence call(XPathContext context, Sequence[] arguments)
                        throws XPathException {
                        synchronized (used) {
                            used.add(name);
                            if (ASSUMED.contains(name)) {
                                assumed.add(name);
                            }
                        }
                        return body.call(context, arguments);
                    }
                };
            }
        });
    }

    // --- helpers ---------------------------------------------------------------------------

    private static StringValue string(String value) {
        return new StringValue(value);
    }

    /** The string value of argument {@code index}; empty for an empty sequence. */
    private static String text(Sequence[] arguments, int index) throws XPathException {
        Item item = arguments[index].head();
        return item == null ? "" : item.getStringValue();
    }

    private static Charset charset(Sequence[] arguments, int index) throws XPathException {
        if (arguments.length <= index || text(arguments, index).isBlank()) {
            return StandardCharsets.UTF_8;
        }
        try {
            return Charset.forName(text(arguments, index).strip());
        } catch (IllegalArgumentException e) {
            return StandardCharsets.UTF_8;
        }
    }

    /** The key of variable {@code name} in {@code storage}. */
    private static String variable(String storage, String name) {
        return storage + '\u0000' + name;
    }

    /**
     * An INUBIT locale: "language_COUNTRY" (also with "-"), or a language alone with its
     * default country (de: Germany, en: US); the root locale if blank.
     */
    private static Locale inubitLocale(String text) {
        String[] parts = text.strip().split("[_-]", 3);
        if (parts[0].isEmpty()) {
            return Locale.ROOT;
        }
        if (parts.length > 1) {
            return new Locale(parts[0], parts[1]);
        }
        String country = DEFAULT_COUNTRIES.get(parts[0].toLowerCase(Locale.ROOT));
        return country == null ? new Locale(parts[0]) : new Locale(parts[0], country);
    }

    /** Time zone {@code id}; UTC if blank. */
    private static TimeZone zone(String id) {
        return TimeZone.getTimeZone(id.isBlank() ? "UTC" : id.strip());
    }

    /**
     * {@code zone} moved by {@code hours}, its daylight saving time kept: the assumed meaning of
     * a time zone with an offset in hours in {@code Formatter:convertDateString}.
     */
    private static TimeZone shifted(TimeZone zone, int hours) {
        if (hours == 0) {
            return zone;
        }
        int shift = hours * MILLIS_PER_HOUR;
        return new TimeZone() {
            {
                setID(zone.getID() + (hours > 0 ? "+" : "") + hours + "h");
            }

            @Override
            public int getOffset(int era, int year, int month, int day, int dayOfWeek,
                int milliseconds) {
                return zone.getOffset(era, year, month, day, dayOfWeek, milliseconds) + shift;
            }

            @Override
            public int getOffset(long date) {
                return zone.getOffset(date) + shift;
            }

            @Override
            public void setRawOffset(int offsetMillis) {
                throw new UnsupportedOperationException("a shifted time zone is fixed");
            }

            @Override
            public int getRawOffset() {
                return zone.getRawOffset() + shift;
            }

            @Override
            public boolean useDaylightTime() {
                return zone.useDaylightTime();
            }

            @Override
            public boolean inDaylightTime(Date date) {
                return zone.inDaylightTime(date);
            }

            @Override
            public int getDSTSavings() {
                return zone.getDSTSavings();
            }
        };
    }

    private Sequence convertDateString(XPathContext context, Sequence[] a)
        throws XPathException {
        String name = "Formatter.convertDateString";
        switch (a.length) {
            case 4:
                return string(convert(name, text(a, 0), text(a, 1), inubitLocale(text(a, 3)),
                    UTC, text(a, 2), inubitLocale(text(a, 3)), UTC));
            case 5:
                return string(convert(name, text(a, 0), text(a, 1), inubitLocale(text(a, 3)),
                    UTC, text(a, 2), inubitLocale(text(a, 4)), UTC));
            case 9:
                int inOffset;
                int outOffset;
                try {
                    inOffset = Integer.parseInt(text(a, 3).strip());
                    outOffset = Integer.parseInt(text(a, 7).strip());
                } catch (NumberFormatException e) {
                    fallback(name, "a time zone offset is not a whole number of hours; the"
                        + " date was kept");
                    return string(text(a, 0));
                }
                if (inOffset != 0 || outOffset != 0) {
                    assume(name);
                }
                return string(convert(name, text(a, 0), text(a, 1), inubitLocale(text(a, 4)),
                    shifted(zone(text(a, 2)), inOffset), text(a, 5), inubitLocale(text(a, 8)),
                    shifted(zone(text(a, 6)), outOffset)));
            default:
                throw new XPathException("Formatter:convertDateString takes 4, 5 or 9"
                    + " arguments, not " + a.length);
        }
    }

    /** {@code Formatter:formatNumber}; see {@link #register(Processor)}. */
    private String formatNumber(String number, String source, String target) {
        String name = "Formatter.formatNumber";
        BigDecimal value = readNumber(number.strip(), source.strip());
        if (value == null) {
            fallback(name, "the number could not be read and was kept");
            return number;
        }
        switch (target.strip().toLowerCase(Locale.ROOT)) {
            case "int", "long" -> {
                if (value.signum() < 0 && value.stripTrailingZeros().scale() > 0) {
                    assume(name);
                }
                return value.setScale(0, RoundingMode.DOWN).toPlainString();
            }
            case "double" -> {
                if (value.stripTrailingZeros().scale() > DOUBLE_FRACTION_DIGITS) {
                    assume(name);
                }
                return value.setScale(DOUBLE_FRACTION_DIGITS, RoundingMode.HALF_UP)
                    .toPlainString();
            }
            default -> {
                NumberFormat format = NumberFormat.getNumberInstance(inubitLocale(target));
                if (value.stripTrailingZeros().scale() > format.getMaximumFractionDigits()) {
                    assume(name);
                }
                return format.format(value);
            }
        }
    }

    /** {@code text} read as datatype int, long or double or in a locale; null if unreadable. */
    private static BigDecimal readNumber(String text, String source) {
        switch (source.toLowerCase(Locale.ROOT)) {
            case "int", "long", "double" -> {
                try {
                    return new BigDecimal(text);
                } catch (NumberFormatException e) {
                    return null;
                }
            }
            default -> {
                NumberFormat format = NumberFormat.getNumberInstance(inubitLocale(source));
                if (format instanceof DecimalFormat decimal) {
                    decimal.setParseBigDecimal(true);
                }
                ParsePosition position = new ParsePosition(0);
                Number parsed = format.parse(text, position);
                if (parsed == null || text.isEmpty() || position.getIndex() != text.length()) {
                    return null;
                }
                if (parsed instanceof BigDecimal big) {
                    return big;
                }
                try {
                    return new BigDecimal(parsed.toString());
                } catch (NumberFormatException e) {
                    return null; // NaN or infinity
                }
            }
        }
    }

    /**
     * The document node of {@code xml}; an empty sequence for a text with a document type
     * declaration (no entities or external documents are ever resolved) or one that is not
     * well-formed.
     */
    private Sequence parse(XPathContext context, String xml, String standIn) {
        if (xml.toUpperCase(Locale.ROOT).contains("<!DOCTYPE")) {
            fallback(standIn, "the text has a document type declaration (not read); empty"
                + " result");
            return EmptySequence.getInstance();
        }
        try {
            return context.getConfiguration().buildDocumentTree(new StreamSource(
                new StringReader(xml))).getRootNode();
        } catch (XPathException e) {
            fallback(standIn, "the text is not well-formed XML; empty result");
            return EmptySequence.getInstance();
        }
    }

    private String convert(String standIn, String value, String inPattern, Locale inLocale,
        TimeZone inZone, String outPattern, Locale outLocale, TimeZone outZone) {
        try {
            SimpleDateFormat in = new SimpleDateFormat(inPattern, inLocale);
            in.setLenient(false);
            in.setTimeZone(inZone);
            String text = value.strip();
            ParsePosition position = new ParsePosition(0);
            Date date = in.parse(text, position);
            if (date == null || position.getIndex() != text.length()) {
                throw new ParseException(text, position.getErrorIndex());
            }
            return format(date, outPattern, outLocale, outZone);
        } catch (ParseException | IllegalArgumentException e) {
            fallback(standIn, "the date could not be read and was kept");
            return value;
        }
    }

    private static String format(Date date, String pattern, Locale locale, TimeZone zone) {
        try {
            SimpleDateFormat out = new SimpleDateFormat(pattern, locale);
            out.setTimeZone(zone);
            return out.format(date);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /** The node as XML text: no declaration, no indentation. */
    private static String serialize(NodeInfo node) throws XPathException {
        Properties properties = new Properties();
        properties.setProperty("method", "xml");
        properties.setProperty("omit-xml-declaration", "yes");
        properties.setProperty("indent", "no");
        StringWriter out = new StringWriter();
        QueryResult.serialize(node, new StreamResult(out), properties);
        return out.toString();
    }

    private static boolean isNumber(String text) {
        try {
            new BigDecimal(text.strip());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String sqlTimestamp(String value) {
        String text = value.strip();
        LocalDateTime time;
        try {
            time = OffsetDateTime.parse(text).toLocalDateTime();
        } catch (DateTimeParseException e) {
            try {
                time = LocalDateTime.parse(text);
            } catch (DateTimeParseException f) {
                try {
                    time = LocalDate.parse(text).atStartOfDay();
                } catch (DateTimeParseException g) {
                    return value;
                }
            }
        }
        String nanos = String.format("%09d", time.getNano()).replaceAll("0+$", "");
        return String.format("%04d-%02d-%02d %02d:%02d:%02d.%s", time.getYear(),
            time.getMonthValue(), time.getDayOfMonth(), time.getHour(), time.getMinute(),
            time.getSecond(), nanos.isEmpty() ? "0" : nanos);
    }

    private static byte[] gzip(String text, Charset charset) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(text.getBytes(charset));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }
}
