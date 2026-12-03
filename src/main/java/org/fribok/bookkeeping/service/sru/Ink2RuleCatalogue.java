package org.fribok.bookkeeping.service.sru;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Versioned factual BAS mappings, not approval of a declaration year or filing. */
public final class Ink2RuleCatalogue {
    public static final String VERSION = "bas-ink2-2024-11-19";
    public static final String SOURCE_URL =
            "https://www.bas.se/wp-content/uploads/2024/11/INK2_P1_intervall-241119.xlsx";
    public static final String SOURCE_SHA256 = "59bc463c3e5f75457cd16917c9e9b3fcc25418ea232d9c0c5955d0a72a8638ee";
    private static final Pattern CONDITION = Pattern.compile("\\(Om netto ([+-])\\)");
    private final Map<String, Field> fields;
    private final List<Segment> segments;

    /** The source row and original expression remain available for review. */
    public record Field(int sourceRow, String code, String declarationRow, String description, String expression) {
        /** Converts a debit-positive accounting balance to this declaration field's orientation. */
        public java.math.BigDecimal amount(java.math.BigDecimal debitNet) {
            int number = Integer.parseInt(code);
            if (code.equals("7450")) {
                return debitNet; // Closing entry: debit 899x represents profit.
            }
            if (code.equals("7550")) {
                return debitNet.negate();
            }
            return number < 7300 || number >= 7500 ? debitNet : debitNet.negate();
        }
    }

    /** A sign condition applies to this entire source-defined account set, not to individual accounts. */
    public record Segment(String fieldCode, int sign, Set<Integer> accounts) {
        public Segment {
            accounts = Collections.unmodifiableSet(new TreeSet<>(accounts));
        }
    }

    private Ink2RuleCatalogue(Map<String, Field> fields, List<Segment> segments) {
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        this.segments = List.copyOf(segments);
    }

    /** Loads the pinned source transcription; absent or malformed data is an error, never an empty rule set. */
    public static Ink2RuleCatalogue load() {
        var fields = new LinkedHashMap<String, Field>();
        var segments = new ArrayList<Segment>();
        var stream = Ink2RuleCatalogue.class.getResourceAsStream("/sru/ink2-bas-2024-11-19.tsv");
        if (stream == null) {
            throw new IllegalStateException("Missing pinned INK2 rules");
        }
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.startsWith("#") || line.isBlank()) {
                    continue;
                }
                String[] columns = line.split("\t", -1);
                if (columns.length != 5) {
                    throw new IllegalStateException("Invalid INK2 rule row");
                }
                var field = new Field(Integer.parseInt(columns[0]), columns[1], columns[2], columns[3], columns[4]);
                if (fields.put(field.code(), field) != null) {
                    throw new IllegalStateException("Duplicate INK2 field");
                }
                parseSegments(field, segments);
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read pinned INK2 rules", failure);
        }
        if (fields.size() != 84) {
            throw new IllegalStateException("Incomplete pinned INK2 rule set");
        }
        return new Ink2RuleCatalogue(fields, segments);
    }

    private static void parseSegments(Field field, List<Segment> target) {
        String remainder = field.expression();
        // BAS writes the 899x result pair using leading + / minus, rather than 'Om netto'.
        if (field.code().equals("7450") || field.code().equals("7550")) {
            target.add(new Segment(
                    field.code(), field.code().equals("7450") ? 1 : -1, accounts(remainder.substring(1).strip())));
            return;
        }
        var matcher = CONDITION.matcher(remainder);
        int offset = 0;
        while (matcher.find()) {
            String expression = remainder.substring(offset, matcher.start()).replaceAll("^\\s*,", "").strip();
            target.add(new Segment(field.code(), matcher.group(1).equals("+") ? 1 : -1, accounts(expression)));
            offset = matcher.end();
        }
        String fixed = remainder.substring(offset).replaceAll("^\\s*,", "").strip();
        if (!fixed.isEmpty()) {
            target.add(new Segment(field.code(), 0, accounts(fixed)));
        }
    }

    private static Set<Integer> accounts(String expression) {
        var accounts = new TreeSet<Integer>();
        for (String term : expression.replace('–', '-').replaceAll("\\s", "").split(",")) {
            String[] range = term.split("-", -1);
            if (range.length > 2 || !range[0].matches("[0-9x]{4}")) {
                throw new IllegalStateException("Unrecognized BAS account expression: " + expression);
            }
            int from = Integer.parseInt(range[0].replace('x', '0'));
            String end = range[range.length - 1];
            if (!end.matches("[0-9x]{4}")) {
                throw new IllegalStateException("Invalid BAS range end");
            }
            int to = Integer.parseInt(end.replace('x', '9'));
            if (from > to) {
                throw new IllegalStateException("Reversed BAS range");
            }
            for (int account = from; account <= to; account++) {
                accounts.add(account);
            }
        }
        return accounts;
    }

    /** Ordered declaration fields, including both members of sign-dependent pairs. */
    public Map<String, Field> fields() {
        return fields;
    }

    /** Source-defined segments; partly conditional fields retain separate fixed segments. */
    public List<Segment> segments() {
        return segments;
    }
}
