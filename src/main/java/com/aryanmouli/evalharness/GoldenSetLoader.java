package com.aryanmouli.evalharness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Loads a golden set from JSONL (one JSON object per line) or CSV.
 *
 * <p>JSONL row: {@code {"id":"q1","prompt":"...","expected":"...",
 * "keywords":["a","b"],"minLength":1,"maxLength":200}}
 * (keywords and length bounds are optional).
 *
 * <p>CSV header: {@code id,prompt,expected,keywords,minLength,maxLength}
 * where keywords are separated by {@code ;} inside one cell. Quoted cells
 * with commas and doubled quotes are supported.
 */
public final class GoldenSetLoader {

    private GoldenSetLoader() {}

    public static List<GoldenCase> load(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (name.endsWith(".csv")) return parseCsv(lines);
        return parseJsonLines(lines);
    }

    public static List<GoldenCase> parseJsonLines(List<String> lines) {
        List<GoldenCase> cases = new ArrayList<>();
        int lineNo = 0;
        for (String line : lines) {
            lineNo++;
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            try {
                Map<String, Object> row = Json.parseObject(trimmed);
                cases.add(new GoldenCase(
                        str(row, "id"),
                        str(row, "prompt"),
                        str(row, "expected"),
                        strList(row.get("keywords")),
                        intVal(row.get("minLength")),
                        intVal(row.get("maxLength"))));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Bad golden-set line " + lineNo + ": " + e.getMessage(), e);
            }
        }
        if (cases.isEmpty()) throw new IllegalArgumentException("Golden set is empty");
        return cases;
    }

    public static List<GoldenCase> parseCsv(List<String> lines) {
        List<GoldenCase> cases = new ArrayList<>();
        boolean headerSeen = false;
        int lineNo = 0;
        for (String line : lines) {
            lineNo++;
            if (line.isBlank()) continue;
            List<String> cells = splitCsv(line);
            if (!headerSeen) {
                headerSeen = true;
                if (cells.get(0).trim().equalsIgnoreCase("id")) continue;
            }
            try {
                String keywordsCell = cells.size() > 3 ? cells.get(3) : "";
                List<String> keywords = new ArrayList<>();
                for (String k : keywordsCell.split(";")) {
                    if (!k.isBlank()) keywords.add(k.trim());
                }
                cases.add(new GoldenCase(
                        cell(cells, 0), cell(cells, 1), cell(cells, 2), keywords,
                        parseIntOrZero(cell(cells, 4)), parseIntOrZero(cell(cells, 5))));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Bad CSV line " + lineNo + ": " + e.getMessage(), e);
            }
        }
        if (cases.isEmpty()) throw new IllegalArgumentException("Golden set is empty");
        return cases;
    }

    /** Splits one CSV record, honouring double-quoted cells. */
    static List<String> splitCsv(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                    else inQuotes = false;
                } else cur.append(c);
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                cells.add(cur.toString());
                cur.setLength(0);
            } else cur.append(c);
        }
        cells.add(cur.toString());
        return cells;
    }

    private static String cell(List<String> cells, int i) {
        return i < cells.size() ? cells.get(i).trim() : "";
    }

    private static int parseIntOrZero(String s) {
        return s == null || s.isBlank() ? 0 : Integer.parseInt(s.trim());
    }

    private static String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? "" : v.toString();
    }

    private static List<String> strList(Object v) {
        if (v == null) return List.of();
        if (v instanceof List<?> list) {
            List<String> out = new ArrayList<>();
            for (Object o : list) if (o != null) out.add(o.toString());
            return out;
        }
        // Tolerate a single string: "a;b" or "a".
        List<String> out = new ArrayList<>();
        for (String k : v.toString().split(";")) if (!k.isBlank()) out.add(k.trim());
        return out;
    }

    private static int intVal(Object v) {
        return v instanceof Number n ? n.intValue() : 0;
    }
}
