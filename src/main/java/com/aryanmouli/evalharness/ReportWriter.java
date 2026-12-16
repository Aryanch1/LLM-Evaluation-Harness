package com.aryanmouli.evalharness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Renders a run as a human-readable console report and as JSON. */
public final class ReportWriter {

    private ReportWriter() {}

    public static String toText(EvalRunner.RunResult run) {
        EvalRunner.Summary s = run.summary();
        StringBuilder sb = new StringBuilder();
        sb.append("LLM Evaluation Harness\n");
        sb.append("======================\n");
        sb.append(String.format(Locale.ROOT, "Adapter : %s%n", s.adapterName()));
        sb.append(String.format(Locale.ROOT, "Cases   : %d%n%n", s.total()));

        sb.append(String.format(Locale.ROOT, "%-6s %-6s %-8s %-9s %-9s %s%n",
                "ID", "RESULT", "EXACT", "KEYWORDS", "SIMILAR", "LATENCY"));
        for (EvalRunner.CaseResult r : run.cases()) {
            if (r.error() != null) {
                sb.append(String.format(Locale.ROOT, "%-6s %-6s %s%n",
                        r.golden().id(), "ERROR", r.error()));
            } else {
                sb.append(String.format(Locale.ROOT, "%-6s %-6s %-8s %-9.2f %-9.2f %d ms%n",
                        r.golden().id(),
                        r.passed() ? "PASS" : "FAIL",
                        r.score().exactMatch() ? "yes" : "no",
                        r.score().keywordCoverage(),
                        r.score().similarity(),
                        r.latencyMillis()));
                if (!r.passed() && !r.score().missingKeywords().isEmpty()) {
                    sb.append("       missing keywords: ")
                      .append(String.join(", ", r.score().missingKeywords())).append('\n');
                }
                if (!r.passed() && !r.score().formatOk()) {
                    sb.append("       format check failed (answer length ")
                      .append(r.answer().length()).append(")\n");
                }
            }
        }

        sb.append('\n');
        sb.append(String.format(Locale.ROOT, "Passed            : %d/%d (%.1f%%)%n",
                s.passed(), s.total(), s.passRate() * 100));
        sb.append(String.format(Locale.ROOT, "Exact match rate  : %.1f%%%n", s.exactMatchRate() * 100));
        sb.append(String.format(Locale.ROOT, "Mean keyword cover: %.2f%n", s.meanKeywordCoverage()));
        sb.append(String.format(Locale.ROOT, "Mean similarity   : %.2f%n", s.meanSimilarity()));
        sb.append(String.format(Locale.ROOT, "Mean latency      : %.1f ms (max %d ms)%n",
                s.meanLatencyMillis(), s.maxLatencyMillis()));
        sb.append(String.format(Locale.ROOT, "Errors            : %d%n", s.errors()));
        return sb.toString();
    }

    public static String toJson(EvalRunner.RunResult run) {
        EvalRunner.Summary s = run.summary();
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"adapter\": ").append(Json.quote(s.adapterName())).append(",\n");
        sb.append("  \"summary\": {\n");
        sb.append(String.format(Locale.ROOT,
                "    \"total\": %d,%n    \"passed\": %d,%n    \"passRate\": %.4f,%n"
              + "    \"exactMatchRate\": %.4f,%n    \"meanKeywordCoverage\": %.4f,%n"
              + "    \"meanSimilarity\": %.4f,%n    \"meanLatencyMillis\": %.2f,%n"
              + "    \"maxLatencyMillis\": %d,%n    \"errors\": %d%n",
                s.total(), s.passed(), s.passRate(), s.exactMatchRate(),
                s.meanKeywordCoverage(), s.meanSimilarity(), s.meanLatencyMillis(),
                s.maxLatencyMillis(), s.errors()));
        sb.append("  },\n  \"cases\": [\n");
        for (int i = 0; i < run.cases().size(); i++) {
            EvalRunner.CaseResult r = run.cases().get(i);
            sb.append("    {\n");
            sb.append("      \"id\": ").append(Json.quote(r.golden().id())).append(",\n");
            sb.append("      \"prompt\": ").append(Json.quote(r.golden().prompt())).append(",\n");
            sb.append("      \"expected\": ").append(Json.quote(r.golden().expected())).append(",\n");
            sb.append("      \"answer\": ").append(Json.quote(r.answer())).append(",\n");
            sb.append("      \"passed\": ").append(r.passed()).append(",\n");
            if (r.score() != null) {
                sb.append("      \"exactMatch\": ").append(r.score().exactMatch()).append(",\n");
                sb.append(String.format(Locale.ROOT,
                        "      \"keywordCoverage\": %.4f,%n      \"similarity\": %.4f,%n      \"formatOk\": %s,%n",
                        r.score().keywordCoverage(), r.score().similarity(), r.score().formatOk()));
                sb.append("      \"missingKeywords\": [");
                for (int k = 0; k < r.score().missingKeywords().size(); k++) {
                    if (k > 0) sb.append(", ");
                    sb.append(Json.quote(r.score().missingKeywords().get(k)));
                }
                sb.append("],\n");
            }
            sb.append("      \"latencyMillis\": ").append(r.latencyMillis()).append(",\n");
            sb.append("      \"error\": ")
              .append(r.error() == null ? "null" : Json.quote(r.error())).append('\n');
            sb.append("    }").append(i + 1 < run.cases().size() ? "," : "").append('\n');
        }
        sb.append("  ]\n}\n");
        return sb.toString();
    }

    public static void writeJson(EvalRunner.RunResult run, Path out) throws IOException {
        if (out.getParent() != null) Files.createDirectories(out.getParent());
        Files.writeString(out, toJson(run), StandardCharsets.UTF_8);
    }
}
