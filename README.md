# LLM Evaluation Harness

A small, dependency-free Java harness for evaluating LLM answers against a
golden set. It loads prompts with expected answers, runs them through a
pluggable model adapter, scores every answer deterministically, and reports
pass rate, exact-match rate, keyword coverage, similarity and latency, both
on the console and as JSON.

No model judges another model here. Every number can be recomputed by hand,
which is what makes the report trustworthy as a CI gate: the process exits
`0` when every case passes, `1` when any case fails, and `2` on setup errors.

## Why this exists

Prompt and model changes are easy to ship and hard to verify. A golden set
plus deterministic scoring turns "the answers feel better" into a number you
can diff between runs: did pass rate move, did exact matches drop, did
latency grow? This harness is that loop in plain Java, with zero downloads,
so it drops into any repo or pipeline as-is.

## Features

- **Golden sets in JSONL or CSV** - one case per line: `id`, `prompt`,
  `expected`, required `keywords`, and optional `minLength` / `maxLength`
  format bounds. Quoted CSV cells and escaped JSON strings are handled.
- **Pluggable model adapters** - one interface, three implementations:
  - `exact` - an offline demo adapter that answers precisely (exact-match
    style) and admits ignorance instead of guessing;
  - `keyword` - an offline demo adapter that answers verbosely, covering the
    key terms without matching the expected text;
  - `http` - a real adapter for any OpenAI-compatible chat-completions
    endpoint, configured only through environment variables.
- **Deterministic scoring per case**
  - exact match after normalising case, whitespace and trailing punctuation;
  - keyword coverage (fraction of required keywords present), with the
    missing keywords named in the report;
  - length/format checks against the case bounds;
  - token-set Jaccard similarity between answer and expected answer.
  - A case passes when the format check passes **and** it is either an exact
    match, or keyword coverage meets the threshold (default `0.8`), or, for
    cases without keywords, similarity meets its threshold (default `0.3`).
- **Aggregation** - pass rate, exact-match rate, mean keyword coverage, mean
  similarity, mean/max latency, and error count. Adapter exceptions are
  recorded per case and never counted as passes.
- **JSON results file** with the summary and every case, ready to diff or
  feed into a dashboard.

## Architecture

```
data/golden.jsonl ──► GoldenSetLoader ──► List<GoldenCase>
                                                │
ModelAdapter ──► EvalRunner (timing, errors) ──► Scorer (exact / keywords /
   exact demo                                   format / similarity)
   keyword demo                                       │
   http (env-configured)                              ▼
                                          ReportWriter ──► console table
                                                        └─► results.json
```

| File | Responsibility |
| --- | --- |
| `GoldenCase.java` | One golden-set row, validated on construction |
| `GoldenSetLoader.java` | JSONL and CSV parsing into golden cases |
| `Json.java` | Minimal in-tree JSON reader/writer (keeps the build dependency-free) |
| `ModelAdapter.java` | The one-method interface for a model under test |
| `DemoAdapters.java` | Offline exact-match and keyword demo adapters |
| `HttpModelAdapter.java` | Real endpoint adapter, key from the environment only |
| `Scorer.java` | Exact match, keyword coverage, format and similarity scoring |
| `EvalRunner.java` | Runs cases, measures latency, aggregates the summary |
| `ReportWriter.java` | Console report and JSON results |
| `Main.java` | Command line entry point and exit codes |

To evaluate your own model, implement `ModelAdapter` (one method:
`answer(prompt)`) and hand it to `EvalRunner`. Nothing else changes.

## How to run

Requires Java 17 or newer. No build tool, no dependencies.

```bash
# Run the test suite (61 checks)
./test.sh

# Evaluate the exact-match demo adapter on the bundled golden set
./run.sh --golden data/golden.jsonl --adapter exact --out results.json

# Same golden set, verbose keyword adapter
./run.sh --golden data/golden.jsonl --adapter keyword --out results.json

# CSV golden sets work too
./run.sh --golden data/golden.csv --adapter exact --out none
```

Or compile and run by hand:

```bash
mkdir -p out
find src/main/java -name '*.java' > out/sources.txt
javac -d out @out/sources.txt
java -cp out com.aryanmouli.evalharness.Main --golden data/golden.jsonl --adapter exact
```

### Evaluating a real model

The `http` adapter talks to any OpenAI-compatible chat-completions endpoint.
Configuration comes from the environment only, so a key never lands in code,
arguments, or reports:

```bash
export LLM_ENDPOINT="https://your-provider.example/v1/chat/completions"
export LLM_MODEL="your-model-name"
export LLM_API_KEY="..."   # your key, from your secret store
./run.sh --golden data/golden.jsonl --adapter http --out results.json
```

### Options

```
--golden <file>        JSONL or CSV golden set (default data/golden.jsonl)
--adapter <name>       exact | keyword | http (default exact)
--out <file|none>      JSON results path (default results.json)
--min-coverage <0..1>  keyword coverage needed to pass (default 0.8)
--min-similarity <0..1> similarity needed when a case has no keywords (default 0.3)
```

### Golden set format

JSONL, one object per line (`keywords` and length bounds optional):

```json
{"id":"q1","prompt":"What is the capital of France?","expected":"Paris is the capital of France.","keywords":["Paris","France"],"minLength":5,"maxLength":300}
```

CSV with the same columns; keywords are `;`-separated inside one cell:

```csv
id,prompt,expected,keywords,minLength,maxLength
q1,What is the capital of France?,"Paris is the capital of France.",Paris;France,5,300
```

## Real output

Test suite (`./test.sh`), covering scoring, JSONL/CSV/JSON parsing, the
adapters, aggregation, error handling and reporting:

```
61 checks, 0 failure(s)
ALL TESTS PASSED
```

Exact-match demo adapter on the bundled 8-case golden set:

```
LLM Evaluation Harness
======================
Adapter : exact-demo
Cases   : 8

ID     RESULT EXACT    KEYWORDS  SIMILAR   LATENCY
q1     PASS   yes      1.00      1.00      0 ms
q2     PASS   yes      1.00      1.00      0 ms
q3     PASS   yes      1.00      1.00      0 ms
q4     PASS   yes      1.00      1.00      0 ms
q5     PASS   yes      1.00      1.00      0 ms
q6     PASS   yes      1.00      1.00      0 ms
q7     PASS   yes      1.00      1.00      0 ms
q8     PASS   yes      1.00      1.00      0 ms

Passed            : 8/8 (100.0%)
Exact match rate  : 100.0%
Mean keyword cover: 1.00
Mean similarity   : 1.00
Mean latency      : 0.0 ms (max 0 ms)
Errors            : 0
JSON results written to results.json
```

Keyword demo adapter on the same set: still 8/8 passed, but the exact-match
rate drops to 0.0% and mean similarity to 0.27, which is exactly the kind of
style drift this harness exists to surface:

```
Passed            : 8/8 (100.0%)
Exact match rate  : 0.0%
Mean keyword cover: 1.00
Mean similarity   : 0.27
Mean latency      : 0.0 ms (max 0 ms)
Errors            : 0
```

A failing case names what is missing and exits `1`:

```
x1     FAIL   no       0.00      0.00      0 ms
       missing keywords: Atlantis
```

## Tech stack

- Java 17+ (records, switch expressions, `java.net.http`), standard library only
- Plain-Java test harness with assertions, no test framework download
- JSONL/CSV golden sets, JSON results

## License

MIT License. Copyright (c) 2026 Aryanmouli Cherupalli. See [LICENSE](LICENSE).
