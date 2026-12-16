package com.aryanmouli.evalharness;

import java.nio.file.Path;
import java.util.List;

/**
 * Command line entry point.
 *
 * <pre>
 *   java -cp out com.aryanmouli.evalharness.Main \
 *       --golden data/golden.jsonl --adapter exact --out results.json
 * </pre>
 *
 * Adapters: {@code exact} and {@code keyword} are offline demos;
 * {@code http} calls a real endpoint configured through the
 * LLM_ENDPOINT / LLM_MODEL / LLM_API_KEY environment variables.
 *
 * <p>Exit code is 0 when every case passes, 1 when any case fails, and 2
 * for usage or setup errors, so the harness can gate a CI pipeline.
 */
public final class Main {

    private Main() {}

    public static void main(String[] args) throws Exception {
        String goldenPath = "data/golden.jsonl";
        String adapterName = "exact";
        String outPath = "results.json";
        double minCoverage = Scorer.Thresholds.defaults().minKeywordCoverage();
        double minSimilarity = Scorer.Thresholds.defaults().minSimilarity();

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--golden" -> goldenPath = next(args, ++i, "--golden");
                case "--adapter" -> adapterName = next(args, ++i, "--adapter");
                case "--out" -> outPath = next(args, ++i, "--out");
                case "--min-coverage" -> minCoverage = Double.parseDouble(next(args, ++i, "--min-coverage"));
                case "--min-similarity" -> minSimilarity = Double.parseDouble(next(args, ++i, "--min-similarity"));
                case "--help", "-h" -> { printUsage(); return; }
                default -> {
                    System.err.println("Unknown argument: " + args[i]);
                    printUsage();
                    System.exit(2);
                }
            }
        }

        ModelAdapter adapter;
        try {
            adapter = switch (adapterName) {
                case "exact" -> new DemoAdapters.ExactDemoAdapter();
                case "keyword" -> new DemoAdapters.KeywordDemoAdapter();
                case "http" -> HttpModelAdapter.fromEnv();
                default -> throw new IllegalArgumentException(
                        "Unknown adapter '" + adapterName + "' (use exact, keyword or http)");
            };
        } catch (IllegalArgumentException e) {
            System.err.println("Setup error: " + e.getMessage());
            System.exit(2);
            return;
        }

        List<GoldenCase> goldenSet;
        try {
            goldenSet = GoldenSetLoader.load(Path.of(goldenPath));
        } catch (Exception e) {
            System.err.println("Could not load golden set " + goldenPath + ": " + e.getMessage());
            System.exit(2);
            return;
        }

        Scorer scorer = new Scorer(new Scorer.Thresholds(minCoverage, minSimilarity));
        EvalRunner.RunResult run = new EvalRunner(scorer).run(adapter, goldenSet);

        System.out.print(ReportWriter.toText(run));
        if (outPath != null && !outPath.isBlank() && !"none".equalsIgnoreCase(outPath)) {
            ReportWriter.writeJson(run, Path.of(outPath));
            System.out.println("JSON results written to " + outPath);
        }

        System.exit(run.summary().passed() == run.summary().total() ? 0 : 1);
    }

    private static String next(String[] args, int i, String flag) {
        if (i >= args.length) {
            System.err.println("Missing value for " + flag);
            printUsage();
            System.exit(2);
        }
        return args[i];
    }

    private static void printUsage() {
        System.out.println("""
                Usage: Main [--golden <file.jsonl|file.csv>] [--adapter exact|keyword|http]
                            [--out <results.json|none>] [--min-coverage 0.8] [--min-similarity 0.3]

                The http adapter reads LLM_ENDPOINT, LLM_MODEL and LLM_API_KEY from the environment.""");
    }
}
