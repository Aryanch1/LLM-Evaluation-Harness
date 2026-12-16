package com.aryanmouli.evalharness;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic scoring for one answer against one golden case. No model
 * judges another model here; every number can be recomputed by hand, which
 * is what makes the report trustworthy in CI.
 *
 * <p>Checks:
 * <ul>
 *   <li><b>exact match</b> - equal after normalising case, whitespace and
 *       trailing punctuation;</li>
 *   <li><b>keyword coverage</b> - fraction of required keywords present
 *       (case-insensitive substring);</li>
 *   <li><b>length/format</b> - answer length inside the case bounds and
 *       non-empty;</li>
 *   <li><b>similarity</b> - token-set Jaccard between answer and expected,
 *       a cheap stand-in for semantic overlap.</li>
 * </ul>
 *
 * <p>A case passes when the format check passes AND either it is an exact
 * match OR keyword coverage meets the threshold (cases with no keywords
 * fall back to similarity meeting its threshold).
 */
public final class Scorer {

    /** Pass thresholds; defaults suit short factual answers. */
    public record Thresholds(double minKeywordCoverage, double minSimilarity) {
        public Thresholds {
            if (minKeywordCoverage < 0 || minKeywordCoverage > 1)
                throw new IllegalArgumentException("minKeywordCoverage must be within [0,1]");
            if (minSimilarity < 0 || minSimilarity > 1)
                throw new IllegalArgumentException("minSimilarity must be within [0,1]");
        }
        public static Thresholds defaults() { return new Thresholds(0.8, 0.3); }
    }

    /** Full score for one case, including which keywords were missed. */
    public record Score(
            boolean exactMatch,
            double keywordCoverage,
            List<String> missingKeywords,
            boolean formatOk,
            double similarity,
            boolean passed) {}

    private final Thresholds thresholds;

    public Scorer(Thresholds thresholds) {
        this.thresholds = thresholds;
    }

    public Scorer() {
        this(Thresholds.defaults());
    }

    public Score score(GoldenCase golden, String answer) {
        String safe = answer == null ? "" : answer;
        boolean exact = !golden.expected().isBlank()
                && normalize(safe).equals(normalize(golden.expected()));

        List<String> missing = new ArrayList<>();
        String haystack = safe.toLowerCase(Locale.ROOT);
        for (String keyword : golden.keywords()) {
            if (!haystack.contains(keyword.toLowerCase(Locale.ROOT))) missing.add(keyword);
        }
        double coverage = golden.keywords().isEmpty()
                ? 1.0
                : (double) (golden.keywords().size() - missing.size()) / golden.keywords().size();

        boolean formatOk = !safe.isBlank()
                && (golden.minLength() == 0 || safe.length() >= golden.minLength())
                && (golden.maxLength() == 0 || safe.length() <= golden.maxLength());

        double similarity = jaccard(tokens(safe), tokens(golden.expected()));

        boolean contentOk = exact
                || (!golden.keywords().isEmpty() && coverage >= thresholds.minKeywordCoverage())
                || (golden.keywords().isEmpty() && similarity >= thresholds.minSimilarity());

        return new Score(exact, coverage, List.copyOf(missing), formatOk, similarity,
                formatOk && contentOk);
    }

    /** Lowercase, collapse whitespace, drop trailing sentence punctuation. */
    static String normalize(String text) {
        String t = text.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        while (!t.isEmpty() && ".!?".indexOf(t.charAt(t.length() - 1)) >= 0) {
            t = t.substring(0, t.length() - 1).trim();
        }
        return t;
    }

    static Set<String> tokens(String text) {
        Set<String> out = new HashSet<>();
        for (String token : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (!token.isEmpty()) out.add(token);
        }
        return out;
    }

    static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) return 1.0;
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        Set<String> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        return (double) intersection.size() / union.size();
    }
}
