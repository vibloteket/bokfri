package org.fribok.bookkeeping.service.sru;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Pure, review-first allocation of already calculated debit-positive account balances. No database or export writes.
 */
public final class SruMappingReview {
    private final SruRuleCatalogue catalogue;

    /** Input balances must already have the correct balance/result period and opening-balance treatment. */
    public record Account(int number, String name, BigDecimal debitNet, String storedSruCode) {
        public Account {
            if (number < 1000 || number > 9999) {
                throw new IllegalArgumentException("Expected four-digit account number");
            }
            Objects.requireNonNull(debitNet, "debitNet");
        }
    }

    /** Allocation provenance, including explicit review and unresolved/zero-net outcomes. */
    public enum Status { BAS_RULE, EXISTING_CHOICE, REVIEWED_CHOICE, REVIEWED_BAS_RULE, ZERO_GROUP, NEEDS_REVIEW }

    /** Stable reason identifiers for localized review/audit views. */
    public enum Reason {
        FIXED_SOURCE,
        MATCHING_STORED,
        EXPLICIT_FIELD,
        EXPLICIT_BAS_FIXED,
        GROUP_NET,
        REVIEWED_GROUP_NET,
        ZERO_GROUP,
        UNMAPPED,
        COMPANY_CHOICE,
        STORED_CONFLICT,
        GROUP_STORED_CONFLICT,
        SOURCE_OVERLAP,
        ACCOUNT_SIGN,
        ZERO_ACCOUNT_SIGN,
        SOURCE_CONDITION_AMBIGUOUS
    }

    /** Original account data and candidate fields remain available even when no allocation can be made. */
    public record Assignment(Account account, Status status, String fieldCode, Set<String> candidates, Reason reason) {
        public Assignment {
            candidates = Collections.unmodifiableSet(new LinkedHashSet<>(candidates));
        }
    }

    /** Closing-result accounts use debit-positive profit; operating/financial net pairs use credit-positive income. */
    public enum Basis { CREDIT_MINUS_DEBIT, DEBIT_MINUS_CREDIT }

    /** Source group and explicit net basis remain visible for audit. */
    public record Group(Set<Integer> sourceAccounts, List<Integer> includedAccounts, List<Integer> excludedByReview,
        BigDecimal net, Basis basis, String fieldCode, boolean blocked) {
        public Group {
            sourceAccounts = Collections.unmodifiableSet(new java.util.TreeSet<>(sourceAccounts));
            includedAccounts = List.copyOf(includedAccounts);
            excludedByReview = List.copyOf(excludedByReview);
        }
    }

    /** A review result is not certification of a return, declaration year or filing. */
    public record Result(String version, List<Assignment> assignments, Map<String, BigDecimal> fieldAmounts,
        List<Group> groups, Map<Integer, String> reviewedFields, Set<Integer> reviewedBasRules) {
        public Result {
            assignments = List.copyOf(assignments);
            fieldAmounts = Collections.unmodifiableMap(new LinkedHashMap<>(fieldAmounts));
            groups = List.copyOf(groups);
            reviewedFields = Collections.unmodifiableMap(new java.util.TreeMap<>(reviewedFields));
            reviewedBasRules = Collections.unmodifiableSet(new java.util.TreeSet<>(reviewedBasRules));
        }

        public boolean requiresReview() {
            return assignments.stream().anyMatch(row -> row.status() == Status.NEEDS_REVIEW);
        }
    }

    public SruMappingReview(SruRuleCatalogue catalogue) {
        this.catalogue = Objects.requireNonNull(catalogue);
    }

    /**
     * Explicit choices apply only to this calculation. A future caller must version and review persisted choices.
     * Unreviewed conflicting stored mappings block automatic group netting; they are never overwritten or ignored.
     */
    public Result calculate(List<Account> input, Map<Integer, String> reviewedChoices) {
        return calculate(input, reviewedChoices, Set.of());
    }

    /** Explicitly using BAS instead of a stored mapping is a review decision, never an update to that mapping. */
    public Result calculate(List<Account> input, Map<Integer, String> reviewedChoices, Set<Integer> reviewedBasRules) {
        Set<Integer> useBas = Set.copyOf(reviewedBasRules);
        var accounts = new LinkedHashMap<Integer, Account>();
        for (Account account : List.copyOf(input)) {
            if (accounts.put(account.number(), account) != null) {
                throw new IllegalArgumentException("Duplicate account");
            }
        }
        Map<Integer, String> choices = Map.copyOf(reviewedChoices);
        for (var entry : choices.entrySet()) {
            if (!accounts.containsKey(entry.getKey()) || !catalogue.isAssignable(entry.getValue())) {
                throw new IllegalArgumentException(
                    "Review choice must reference an input account and known declaration field");
            }
        }
        if (!accounts.keySet().containsAll(useBas) || useBas.stream().anyMatch(choices::containsKey)) {
            throw new IllegalArgumentException("BAS review decisions must reference distinct input accounts");
        }
        var assignments = new LinkedHashMap<Integer, Assignment>();
        var totals = new LinkedHashMap<String, BigDecimal>();
        catalogue.fields().keySet().stream().filter(catalogue::isAssignable)
            .forEach(code -> totals.put(code, BigDecimal.ZERO));
        var pendingGroups = new LinkedHashMap<Set<Integer>, List<Account>>();
        var pairs = new LinkedHashMap<Set<Integer>, List<SruRuleCatalogue.Segment>>();
        catalogue.segments()
            .stream()
            .filter(segment -> segment.sign() != 0)
            .forEach(segment -> pairs.computeIfAbsent(segment.accounts(), key -> new ArrayList<>()).add(segment));
        for (Account account : accounts.values()) {
            var segments =
                catalogue.segments().stream().filter(segment -> segment.accounts().contains(account.number())).toList();
            var candidates = new LinkedHashSet<String>();
            segments.forEach(segment -> candidates.add(segment.fieldCode()));
            var sourceCandidates = new LinkedHashSet<>(candidates);
            var companyAlternatives = catalogue.additionalChoices(sourceCandidates);
            candidates.addAll(companyAlternatives);
            if (choices.containsKey(account.number())) {
                allocate(assignments, totals, account, choices.get(account.number()), Status.REVIEWED_CHOICE,
                    candidates, Reason.EXPLICIT_FIELD);
                continue;
            }
            var conditional = segments.stream().filter(segment -> segment.sign() != 0).toList();
            if (catalogue.usesAccountSign() && !conditional.isEmpty()) {
                allocateAccountSign(assignments, totals, account, segments, candidates,
                    useBas.contains(account.number()));
                continue;
            }
            if (!conditional.isEmpty()) {
                var sets = conditional.stream().map(SruRuleCatalogue.Segment::accounts).distinct().toList();
                var pair = sets.size() == 1 ? pairs.get(sets.getFirst()) : List.<SruRuleCatalogue.Segment>of();
                // The source's 886x-889x / 884x asymmetry needs policy verification. Never manufacture a symmetric
                // pair.
                boolean exactPair =
                    pair.size() == 2 && pair.stream().mapToInt(SruRuleCatalogue.Segment::sign).sum() == 0;
                if (!exactPair || conditional.size() != segments.size()) {
                    pending(assignments, account, candidates, Reason.SOURCE_CONDITION_AMBIGUOUS);
                } else {
                    pendingGroups.computeIfAbsent(sets.getFirst(), key -> new ArrayList<>()).add(account);
                }
                continue;
            }
            String stored = useBas.contains(account.number()) ? null : account.storedSruCode();
            if (!companyAlternatives.isEmpty() && !useBas.contains(account.number())
                && (stored == null || stored.isBlank())) {
                pending(assignments, account, candidates, Reason.COMPANY_CHOICE);
                continue;
            }
            // A fixed source overlap has no sign condition. A matching stored choice or explicit field can resolve it.
            if (stored != null && !stored.isBlank()) {
                if (candidates.contains(stored)) {
                    allocate(assignments, totals, account, stored, Status.EXISTING_CHOICE, candidates,
                        Reason.MATCHING_STORED);
                } else {
                    pending(assignments, account, candidates, Reason.STORED_CONFLICT);
                }
            } else if (sourceCandidates.size() == 1) {
                allocate(assignments, totals, account, sourceCandidates.iterator().next(),
                    useBas.contains(account.number()) ? Status.REVIEWED_BAS_RULE : Status.BAS_RULE, candidates,
                    useBas.contains(account.number()) ? Reason.EXPLICIT_BAS_FIXED : Reason.FIXED_SOURCE);
            } else {
                pending(assignments, account, candidates,
                    candidates.isEmpty()                               ? Reason.UNMAPPED
                        : catalogue.hasSourceOverlap(sourceCandidates) ? Reason.SOURCE_OVERLAP
                                                                       : Reason.COMPANY_CHOICE);
            }
        }
        var groups = new ArrayList<Group>();
        for (var entry : pendingGroups.entrySet()) {
            var groupAccounts = entry.getValue();
            var pair = pairs.get(entry.getKey());
            var candidates = new LinkedHashSet<String>();
            pair.forEach(segment -> candidates.add(segment.fieldCode()));
            boolean blocked = groupAccounts.stream().anyMatch(account
                -> !useBas.contains(account.number()) && account.storedSruCode() != null
                    && !account.storedSruCode().isBlank());
            Basis basis = catalogue.closingPair(candidates) ? Basis.DEBIT_MINUS_CREDIT : Basis.CREDIT_MINUS_DEBIT;
            BigDecimal debitNet =
                groupAccounts.stream().map(Account::debitNet).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal net = basis == Basis.DEBIT_MINUS_CREDIT ? debitNet : debitNet.negate();
            String selected = blocked || net.signum() == 0
                ? null
                : pair.stream().filter(segment -> segment.sign() == net.signum()).findFirst().orElseThrow().fieldCode();
            groups.add(new Group(entry.getKey(), groupAccounts.stream().map(Account::number).toList(),
                accounts.keySet()
                    .stream()
                    .filter(number -> entry.getKey().contains(number) && choices.containsKey(number))
                    .toList(),
                net, basis, selected, blocked));
            for (Account account : groupAccounts) {
                if (blocked) {
                    pending(assignments, account, candidates, Reason.GROUP_STORED_CONFLICT);
                } else if (selected == null) {
                    assignments.put(account.number(),
                        new Assignment(account, Status.ZERO_GROUP, null, candidates, Reason.ZERO_GROUP));
                } else {
                    allocate(assignments, totals, account, selected,
                        useBas.contains(account.number()) ? Status.REVIEWED_BAS_RULE : Status.BAS_RULE, candidates,
                        useBas.contains(account.number()) ? Reason.REVIEWED_GROUP_NET : Reason.GROUP_NET);
                }
            }
        }
        return new Result(catalogue.version(), accounts.keySet().stream().map(assignments::get).toList(), totals,
            groups, choices, useBas);
    }

    private void allocateAccountSign(Map<Integer, Assignment> assignments, Map<String, BigDecimal> totals,
        Account account, List<SruRuleCatalogue.Segment> segments, Set<String> candidates, boolean useBas) {
        int sign = -account.debitNet().signum();
        var eligible = new LinkedHashSet<String>();
        for (var segment : segments) {
            if (segment.sign() == 0 || segment.sign() == sign) {
                eligible.add(segment.fieldCode());
            }
        }
        String stored = account.storedSruCode();
        if (eligible.isEmpty() && sign == 0) {
            assignments.put(account.number(),
                new Assignment(account, Status.ZERO_GROUP, null, candidates, Reason.ZERO_ACCOUNT_SIGN));
        } else if (!useBas && stored != null && !stored.isBlank() && !eligible.contains(stored)) {
            pending(assignments, account, candidates, Reason.STORED_CONFLICT);
        } else if (eligible.size() == 1) {
            allocate(assignments, totals, account, eligible.iterator().next(),
                useBas ? Status.REVIEWED_BAS_RULE : Status.BAS_RULE, candidates, Reason.ACCOUNT_SIGN);
        } else {
            pending(assignments, account, candidates, Reason.SOURCE_CONDITION_AMBIGUOUS);
        }
    }

    private static void pending(
        Map<Integer, Assignment> assignments, Account account, Set<String> candidates, Reason reason) {
        assignments.put(account.number(), new Assignment(account, Status.NEEDS_REVIEW, null, candidates, reason));
    }

    private void allocate(Map<Integer, Assignment> assignments, Map<String, BigDecimal> totals, Account account,
        String code, Status status, Set<String> candidates, Reason reason) {
        assignments.put(account.number(), new Assignment(account, status, code, candidates, reason));
        totals.merge(code, catalogue.fields().get(code).amount(account.debitNet()), BigDecimal::add);
    }
}
