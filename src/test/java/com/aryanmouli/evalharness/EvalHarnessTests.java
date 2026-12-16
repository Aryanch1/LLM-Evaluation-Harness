package com.aryanmouli.evalharness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Plain-Java test harness: no test framework to download, just assertions
 * in a main method. Exits non-zero and prints every failure if anything
 * breaks, so it can gate CI exactly like a framework suite would.
 */
public final class EvalHarnessTests {

    private static int checks = 0;
    private static int failures = 0;

    public static void main(String[] args) throws Exception {
        scoringTests();
        parsingTests();
        adapterTests();
        aggregationTests();
        reportTests();

        System.out.printf("%n%d checks, %d failure(s)%n", checks, failures);
        if (failures > 0) {
            System.out.println("TESTS FAILED");
            System.exit(1);
        }
        System.out.println("ALL TESTS PASSED");
    }

    // ---------- scoring ----------

    private static void scoringTests() {
        Scorer scorer = new Scorer();
        GoldenCase paris = new GoldenCase("q1", "Capital of France?",
                "Paris is the capital of France.", List.of("Paris", "France"), 5, 300);

        Scorer.Score exact = scorer.score(paris, "Paris is the capital of France.");
        check(exact.exactMatch(), "exact match detected");
        check(exact.passed(), "exact match passes");
        checkClose(1.0, exact.keywordCoverage(), "exact match has full keyword coverage");
        checkClose(1.0, exact.similarity(), "exact match has similarity 1");

        Scorer.Score sloppy = scorer.score(paris, "  paris IS the capital of france  ");
        check(sloppy.exactMatch(), "exact match ignores case, whitespace and trailing punctuation");

        Scorer.Score verbose = scorer.score(paris,
                "The capital of France is Paris, a large and historic city.");
        check(!verbose.exactMatch(), "verbose answer is not an exact match");
        check(verbose.passed(), "verbose answer with all keywords still passes");
        check(verbose.similarity() > 0 && verbose.similarity() < 1,
                "verbose similarity is between 0 and 1, was " + verbose.similarity());

        Scorer.Score wrong = scorer.score(paris, "Berlin is the capital of Germany.");
        check(!wrong.passed(), "wrong answer fails");
        check(wrong.missingKeywords().contains("Paris"), "missing keyword reported");

        Scorer.Score empty = scorer.score(paris, "");
        check(!empty.passed() && !empty.formatOk(), "empty answer fails the format check");

        GoldenCase shortOnly = new GoldenCase("q2", "Symbol for gold?",
                "Au", List.of("Au"), 1, 10);
        check(!scorer.score(shortOnly, "The symbol is Au, from Latin aurum.").passed(),
                "over-length answer fails even with the keyword present");

        GoldenCase noKeywords = new GoldenCase("q3", "Largest ocean?",
                "The Pacific Ocean is the largest ocean on Earth.", List.of());
        check(scorer.score(noKeywords, "The Pacific is the largest ocean.").passed(),
                "no-keyword case can pass on similarity");
        check(!scorer.score(noKeywords, "Mount Everest is tall.").passed(),
                "no-keyword case fails on low similarity");

        checkClose(0.0, Scorer.jaccard(Scorer.tokens("a b"), Scorer.tokens("c d")),
                "jaccard of disjoint sets is 0");
        checkClose(1.0 / 3.0, Scorer.jaccard(Scorer.tokens("a b"), Scorer.tokens("b c")),
                "jaccard of {a,b} and {b,c} is 1/3");

        expectThrows(() -> new Scorer.Thresholds(1.5, 0.3), "threshold above 1 rejected");
        expectThrows(() -> new GoldenCase("", "p", "e", List.of()), "blank id rejected");
        expectThrows(() -> new GoldenCase("x", "p", "e", List.of(), 10, 5),
                "minLength above maxLength rejected");
    }

    // ---------- parsing ----------

    private static void parsingTests() {
        List<GoldenCase> jsonl = GoldenSetLoader.parseJsonLines(List.of(
                "{\"id\":\"a\",\"prompt\":\"P1\",\"expected\":\"E1\",\"keywords\":[\"x\",\"y\"],\"minLength\":2,\"maxLength\":50}",
                "",
                "# a comment line is skipped",
                "{\"id\":\"b\",\"prompt\":\"P2 \\\"quoted\\\"\",\"expected\":\"E2\"}"));
        check(jsonl.size() == 2, "JSONL parses 2 cases, skipping blanks and comments");
        check(jsonl.get(0).keywords().equals(List.of("x", "y")), "JSONL keywords parsed");
        check(jsonl.get(0).minLength() == 2 && jsonl.get(0).maxLength() == 50,
                "JSONL length bounds parsed");
        check(jsonl.get(1).prompt().equals("P2 \"quoted\""), "JSONL escaped quotes parsed");
        check(jsonl.get(1).keywords().isEmpty(), "missing keywords default to empty");

        expectThrows(() -> GoldenSetLoader.parseJsonLines(List.of("{\"id\":\"a\"}")),
                "JSONL row without prompt rejected");
        expectThrows(() -> GoldenSetLoader.parseJsonLines(List.of("not json")),
                "malformed JSONL rejected");
        expectThrows(() -> GoldenSetLoader.parseJsonLines(List.of()),
                "empty golden set rejected");

        List<GoldenCase> csv = GoldenSetLoader.parseCsv(List.of(
                "id,prompt,expected,keywords,minLength,maxLength",
                "q1,\"Capital, please?\",\"Paris, France.\",Paris;France,5,300",
                "q2,Symbol?,Au,Au,1,10"));
        check(csv.size() == 2, "CSV parses 2 cases");
        check(csv.get(0).prompt().equals("Capital, please?"), "CSV quoted comma kept in prompt");
        check(csv.get(0).keywords().equals(List.of("Paris", "France")),
                "CSV semicolon keywords split");
        check(csv.get(1).maxLength() == 10, "CSV length bounds parsed");

        Map<String, Object> parsed = Json.parseObject(
                "{\"s\":\"a\\nb\",\"n\":42,\"f\":1.5,\"b\":true,\"z\":null,\"a\":[1,\"two\"]}");
        check("a\nb".equals(parsed.get("s")), "JSON string escapes parsed");
        check(((Number) parsed.get("n")).longValue() == 42, "JSON integer parsed");
        check(((Number) parsed.get("f")).doubleValue() == 1.5, "JSON decimal parsed");
        check(Boolean.TRUE.equals(parsed.get("b")), "JSON boolean parsed");
        check(parsed.containsKey("z") && parsed.get("z") == null, "JSON null parsed");
        check("a\\\"b\\\\c".equals(Json.escape("a\"b\\c")), "JSON escaping round-trips quotes and backslash");
    }

    // ---------- adapters ----------

    private static void adapterTests() throws Exception {
        ModelAdapter exact = new DemoAdapters.ExactDemoAdapter();
        check(exact.answer("What is the capital of France?")
                .equals("Paris is the capital of France."), "exact demo answers the France question");
        check(exact.answer("What is the meaning of life?").equals("I don't know."),
                "exact demo admits ignorance instead of guessing");

        ModelAdapter keyword = new DemoAdapters.KeywordDemoAdapter();
        String verbose = keyword.answer("What is the capital of France?");
        check(verbose.contains("Paris") && verbose.contains("France"),
                "keyword demo covers the key terms");
        check(!verbose.equals("Paris is the capital of France."),
                "keyword demo does not produce an exact match");

        expectThrows(() -> new HttpModelAdapter("", "m", "k"), "http adapter requires endpoint");
        expectThrows(() -> new HttpModelAdapter("https://example.invalid", "", "k"),
                "http adapter requires model");
        expectThrows(() -> new HttpModelAdapter("https://example.invalid", "m", ""),
                "http adapter requires key");

        String content = HttpModelAdapter.extractContent(
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"Hello there\"}}]}");
        check(content.equals("Hello there"), "http adapter extracts chat-completions content");
        expectThrows(() -> HttpModelAdapter.extractContent("{\"choices\":[]}"),
                "http adapter rejects an empty choices response");
    }

    // ---------- aggregation ----------

    private static void aggregationTests() {
        List<GoldenCase> golden = List.of(
                new GoldenCase("q1", "What is the capital of France?",
                        "Paris is the capital of France.", List.of("Paris", "France"), 5, 300),
                new GoldenCase("q2", "What is the largest ocean on Earth?",
                        "The Pacific Ocean is the largest ocean on Earth.", List.of("Pacific"), 5, 300),
                new GoldenCase("q3", "An unanswerable question about nothing?",
                        "Something specific.", List.of("specific"), 5, 300));

        EvalRunner.RunResult run = new EvalRunner(new Scorer())
                .run(new DemoAdapters.ExactDemoAdapter(), golden);
        EvalRunner.Summary s = run.summary();
        check(s.total() == 3, "summary counts all cases");
        check(s.passed() == 2, "summary counts 2 passes, was " + s.passed());
        checkClose(2.0 / 3.0, s.passRate(), "pass rate is 2/3");
        checkClose(2.0 / 3.0, s.exactMatchRate(), "exact match rate is 2/3");
        check(s.errors() == 0, "no errors in a clean run");
        check(s.meanLatencyMillis() >= 0 && s.maxLatencyMillis() >= 0, "latency recorded");

        ModelAdapter broken = new ModelAdapter() {
            @Override public String name() { return "broken"; }
            @Override public String answer(String prompt) { throw new IllegalStateException("boom"); }
        };
        EvalRunner.RunResult failed = new EvalRunner(new Scorer()).run(broken, golden);
        check(failed.summary().errors() == 3, "adapter exceptions counted as errors");
        check(failed.summary().passed() == 0, "errored cases never pass");
        check("boom".equals(failed.cases().get(0).error()), "error message kept per case");
    }

    // ---------- reporting ----------

    private static void reportTests() throws Exception {
        List<GoldenCase> golden = GoldenSetLoader.parseJsonLines(List.of(
                "{\"id\":\"q1\",\"prompt\":\"What is the capital of France?\","
              + "\"expected\":\"Paris is the capital of France.\",\"keywords\":[\"Paris\"]}"));
        EvalRunner.RunResult run = new EvalRunner(new Scorer())
                .run(new DemoAdapters.ExactDemoAdapter(), golden);

        String text = ReportWriter.toText(run);
        check(text.contains("PASS") && text.contains("1/1"), "text report shows the pass");
        check(text.contains("exact-demo"), "text report names the adapter");

        String json = ReportWriter.toJson(run);
        Map<String, Object> root = Json.parseObject(json);
        check("exact-demo".equals(root.get("adapter")), "JSON report names the adapter");
        check(root.get("summary") instanceof Map, "JSON report has a summary object");
        check(root.get("cases") instanceof List, "JSON report has a cases array");

        Path tmp = Files.createTempFile("eval-results", ".json");
        try {
            ReportWriter.writeJson(run, tmp);
            check(Files.readString(tmp).contains("\"passRate\": 1.0000"),
                    "JSON results file written with the pass rate");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    // ---------- tiny assertion helpers ----------

    private static void check(boolean condition, String label) {
        checks++;
        if (!condition) {
            failures++;
            System.out.println("FAIL: " + label);
        }
    }

    private static void checkClose(double expected, double actual, String label) {
        check(Math.abs(expected - actual) < 1e-9,
                label + " (expected " + expected + ", was " + actual + ")");
    }

    private static void expectThrows(Runnable action, String label) {
        checks++;
        try {
            action.run();
            failures++;
            System.out.println("FAIL (no exception): " + label);
        } catch (RuntimeException expected) {
            // pass
        }
    }
}
