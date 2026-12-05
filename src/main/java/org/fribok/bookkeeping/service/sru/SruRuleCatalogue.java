package org.fribok.bookkeeping.service.sru;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Immutable declaration-specific BAS source; calculation/review code is shared, not the declaration rules. */
public abstract class SruRuleCatalogue {
    private static final Pattern CONDITION = Pattern.compile("\\(Om netto ([+-])\\)");
    private final String declaration;
    private final String version;
    private final String sourceUrl;
    private final String sourceHash;
    private final String publishedFor;
    private final String resultRows;
    private final String profitField;
    private final String lossField;
    private final Set<String> companyDefinedFields;
    private final Map<String, Set<String>> businessAlternatives;
    private final Map<String, Field> fields;
    private final List<Segment> segments;

    /** Source facts plus an explicit accounting orientation supplied by the declaration profile. */
    public record Field(int sourceRow, String code, String declarationRow, String description, String expression,
        boolean debitPositive) {
        public BigDecimal amount(BigDecimal debitNet) {
            return debitPositive ? debitNet : debitNet.negate();
        }
    }

    public record Segment(String fieldCode, int sign, Set<Integer> accounts) {
        public Segment {
            accounts = Collections.unmodifiableSet(new TreeSet<>(accounts));
        }
    }

    protected SruRuleCatalogue(String declaration, String version, String sourceUrl, String sourceHash,
        String publishedFor, String resource, int expectedFields, String resultRows, String profitField,
        String lossField, Set<String> companyDefinedFields, Map<String, Set<String>> businessAlternatives,
        Predicate<String> debitPositive) {
        this.declaration = declaration;
        this.version = version;
        this.sourceUrl = sourceUrl;
        this.sourceHash = sourceHash;
        this.publishedFor = publishedFor;
        this.resultRows = resultRows;
        this.profitField = profitField;
        this.lossField = lossField;
        this.companyDefinedFields = Set.copyOf(companyDefinedFields);
        var alternatives = new LinkedHashMap<String, Set<String>>();
        businessAlternatives.forEach((code, values) -> alternatives.put(code, Set.copyOf(values)));
        this.businessAlternatives = Collections.unmodifiableMap(alternatives);
        var readFields = new LinkedHashMap<String, Field>();
        var readSegments = new ArrayList<Segment>();
        var stream = SruRuleCatalogue.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new IllegalStateException("Missing pinned SRU rules: " + resource);
        }
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.startsWith("#") || line.isBlank()) {
                    continue;
                }
                String[] columns = line.split("\t", -1);
                if (columns.length != 5 && columns.length != 4) {
                    throw new IllegalStateException("Invalid SRU rule row");
                }
                var field = new Field(Integer.parseInt(columns[0]), columns[1], columns[2], columns[3],
                    columns.length == 5 ? columns[4] : "",
                    debitPositive.test(columns[1]));
                if (readFields.put(field.code(), field) != null) {
                    throw new IllegalStateException("Duplicate SRU field");
                }
                if (companyDefinedFields.contains(field.code())) {
                    if (!field.expression().equals("(1)")) {
                        throw new IllegalStateException("Changed company-defined source note");
                    }
                } else if (!handledSeparately(field)) {
                    parseSegments(field, readSegments);
                }
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read pinned SRU rules", failure);
        }
        if (readFields.size() != expectedFields || !readFields.containsKey(profitField)
            || (lossField != null && !readFields.containsKey(lossField))) {
            throw new IllegalStateException("Incomplete pinned SRU rule set");
        }
        fields = Collections.unmodifiableMap(readFields);
        addDerivedSegments(fields, readSegments);
        segments = List.copyOf(readSegments);
    }

    /** A profile may handle a source note instead of treating its text as an account expression. */
    boolean handledSeparately(Field field) {
        return false;
    }

    /** Adds allocations specified by relationships between source rows. */
    void addDerivedSegments(Map<String, Field> source, List<Segment> target) {
    }

    /** Whether the declaration field can take an account allocation. */
    public boolean isAssignable(String code) {
        return fields.containsKey(code);
    }

    /** Additional declaration-specific checks on the reviewed result. */
    boolean additionalResultReconciles(List<SruMappingReview.Account> accounts,
        Map<String, BigDecimal> amounts, BigDecimal closing) {
        return true;
    }

    private void parseSegments(Field field, List<Segment> target) {
        String expression = field.expression();
        if (lossField != null && (field.code().equals(profitField) || field.code().equals(lossField))) {
            int sign = field.code().equals(profitField) ? 1 : -1;
            if (!expression.replace('–', '-').startsWith(sign > 0 ? "+" : "-")) {
                throw new IllegalStateException("Invalid split closing-result expression: " + expression);
            }
            target.add(new Segment(field.code(), sign, accounts(expression.substring(1).strip())));
            return;
        }
        String signed = expression.replace('–', '-');
        if (signed.startsWith("+ ") || signed.startsWith("- ")) {
            target.add(new Segment(field.code(), signed.startsWith("+") ? 1 : -1,
                accounts(expression.substring(1).strip())));
            return;
        }
        var matcher = CONDITION.matcher(expression);
        int offset = 0;
        while (matcher.find()) {
            String term = expression.substring(offset, matcher.start()).replaceAll("^\\s*,", "").strip();
            target.add(new Segment(field.code(), matcher.group(1).equals("+") ? 1 : -1, accounts(term)));
            offset = matcher.end();
        }
        String fixed = expression.substring(offset).replaceAll("^\\s*,", "").strip();
        if (!fixed.isEmpty()) {
            target.add(new Segment(field.code(), 0, accounts(fixed)));
        }
    }

    static Set<Integer> accounts(String expression) {
        var result = new TreeSet<Integer>();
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
                result.add(account);
            }
        }
        return result;
    }

    public String declaration() {
        return declaration;
    }
    public String displayName() {
        return declaration.toUpperCase(java.util.Locale.ROOT);
    }
    public String version() {
        return version;
    }
    public String sourceUrl() {
        return sourceUrl;
    }
    public String sourceHash() {
        return sourceHash;
    }
    public String publishedFor() {
        return publishedFor;
    }
    public Map<String, Field> fields() {
        return fields;
    }
    public List<Segment> segments() {
        return segments;
    }

    /** Multiple fixed INK3 candidates are not a sign rule; INK2 instead has its existing business choice. */
    boolean hasSourceOverlap(Set<String> codes) {
        return !companyDefinedFields.isEmpty() && codes.size() > 1;
    }

    /** Whether source sign conditions apply to individual account balances. */
    boolean usesAccountSign() {
        return false;
    }

    public boolean closingPair(Set<String> codes) {
        return codes.contains(profitField);
    }

    public Set<String> additionalChoices(Set<String> sourceCodes) {
        var choices = new TreeSet<String>();
        sourceCodes.forEach(code -> choices.addAll(businessAlternatives.getOrDefault(code, Set.of())));
        return Collections.unmodifiableSet(choices);
    }

    public BigDecimal mappedOperatingProfit(Map<String, BigDecimal> amounts) {
        BigDecimal profit = BigDecimal.ZERO;
        for (var field : fields.values()) {
            if (!field.declarationRow().startsWith(resultRows) || field.code().equals(profitField)
                || field.code().equals(lossField)) {
                continue;
            }
            BigDecimal amount = amounts.get(field.code());
            profit = profit.add(field.debitPositive() ? amount.negate() : amount);
        }
        return profit;
    }

    public BigDecimal declaredResult(Map<String, BigDecimal> amounts) {
        BigDecimal profit = amounts.get(profitField);
        return lossField == null ? profit : profit.subtract(amounts.get(lossField));
    }

    public static Optional<SruRuleCatalogue> forDeclaration(String declaration) {
        if ("ink2".equals(declaration)) {
            return Optional.of(Ink2RuleCatalogue.load());
        }
        if ("ink3".equals(declaration)) {
            return Optional.of(Ink3RuleCatalogue.load());
        }
        if ("ink4".equals(declaration)) {
            return Optional.of(Ink4RuleCatalogue.load());
        }
        return Optional.empty();
    }

    public static SruRuleCatalogue forVersion(String version) {
        if (Ink2RuleCatalogue.VERSION.equals(version)) {
            return Ink2RuleCatalogue.load();
        }
        if (Ink3RuleCatalogue.VERSION.equals(version)) {
            return Ink3RuleCatalogue.load();
        }
        if (Ink4RuleCatalogue.VERSION.equals(version)) {
            return Ink4RuleCatalogue.load();
        }
        if (NeRuleCatalogue.K1_VERSION.equals(version) || NeRuleCatalogue.ORDINARY_VERSION.equals(version)) {
            return NeRuleCatalogue.load(NeRuleCatalogue.K1_VERSION.equals(version));
        }
        throw new IllegalArgumentException("Unknown reviewed SRU source version");
    }
}
