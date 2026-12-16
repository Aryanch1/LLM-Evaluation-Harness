package com.aryanmouli.evalharness;

import java.util.ArrayList;
import java.util.List;

/** Runs every golden case through one adapter, scores it, and aggregates. */
public final class EvalRunner {

    /** Outcome for a single case. {@code error} is non-null if the adapter threw. */
    public record CaseResult(
            GoldenCase golden,
            String answer,
            Scorer.Score score,
            long latencyMillis,
            String error) {

        public boolean passed() {
            return error == null && score != null && score.passed();
        }
    }

    /** Aggregates over a whole run. Latencies are wall-clock per case. */
    public record Summary(
            String adapterName,
            int total,
            int passed,
            double passRate,
            double exactMatchRate,
            double meanKeywordCoverage,
            double meanSimilarity,
            double meanLatencyMillis,
            long maxLatencyMillis,
            int errors) {}

    public record RunResult(Summary summary, List<CaseResult> cases) {}

    private final Scorer scorer;

    public EvalRunner(Scorer scorer) {
        this.scorer = scorer;
    }

    public RunResult run(ModelAdapter adapter, List<GoldenCase> goldenSet) {
        List<CaseResult> results = new ArrayList<>();
        for (GoldenCase golden : goldenSet) {
            long start = System.nanoTime();
            try {
                String answer = adapter.answer(golden.prompt());
                long latency = (System.nanoTime() - start) / 1_000_000;
                results.add(new CaseResult(golden, answer, scorer.score(golden, answer), latency, null));
            } catch (Exception e) {
                long latency = (System.nanoTime() - start) / 1_000_000;
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                results.add(new CaseResult(golden, "", null, latency, message));
            }
        }
        return new RunResult(summarize(adapter.name(), results), List.copyOf(results));
    }

    static Summary summarize(String adapterName, List<CaseResult> results) {
        int total = results.size();
        int passed = 0;
        int exact = 0;
        int errors = 0;
        double coverageSum = 0;
        double similaritySum = 0;
        long latencySum = 0;
        long maxLatency = 0;
        for (CaseResult r : results) {
            if (r.passed()) passed++;
            if (r.error() != null) errors++;
            if (r.score() != null) {
                if (r.score().exactMatch()) exact++;
                coverageSum += r.score().keywordCoverage();
                similaritySum += r.score().similarity();
            }
            latencySum += r.latencyMillis();
            maxLatency = Math.max(maxLatency, r.latencyMillis());
        }
        int scored = total - errors;
        return new Summary(
                adapterName,
                total,
                passed,
                total == 0 ? 0 : (double) passed / total,
                total == 0 ? 0 : (double) exact / total,
                scored == 0 ? 0 : coverageSum / scored,
                scored == 0 ? 0 : similaritySum / scored,
                total == 0 ? 0 : (double) latencySum / total,
                maxLatency,
                errors);
    }
}
