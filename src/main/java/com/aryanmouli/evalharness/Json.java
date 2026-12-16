package com.aryanmouli.evalharness;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal JSON reader/writer covering the subset this project needs:
 * objects, arrays, strings, numbers, booleans and null. Keeping it in-tree
 * means the harness compiles with plain {@code javac} and zero downloads.
 */
public final class Json {

    private Json() {}

    // ---------- parsing ----------

    public static Object parse(String text) {
        Parser p = new Parser(text);
        Object value = p.value();
        p.ws();
        if (!p.atEnd()) throw new IllegalArgumentException("Trailing characters at position " + p.pos);
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        Object v = parse(text);
        if (!(v instanceof Map)) throw new IllegalArgumentException("Expected a JSON object");
        return (Map<String, Object>) v;
    }

    private static final class Parser {
        private final String s;
        private int pos;

        Parser(String s) { this.s = s == null ? "" : s; }

        boolean atEnd() { return pos >= s.length(); }

        void ws() { while (!atEnd() && Character.isWhitespace(s.charAt(pos))) pos++; }

        private char peek() {
            ws();
            if (atEnd()) throw new IllegalArgumentException("Unexpected end of JSON");
            return s.charAt(pos);
        }

        private void expect(char c) {
            if (peek() != c) throw new IllegalArgumentException("Expected '" + c + "' at position " + pos);
            pos++;
        }

        Object value() {
            char c = peek();
            return switch (c) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Object literal(String word, Object value) {
            if (!s.startsWith(word, pos)) throw new IllegalArgumentException("Bad literal at position " + pos);
            pos += word.length();
            return value;
        }

        private Map<String, Object> object() {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            if (peek() == '}') { pos++; return map; }
            while (true) {
                String key = string();
                expect(':');
                map.put(key, value());
                char c = peek();
                if (c == '}') { pos++; return map; }
                expect(',');
            }
        }

        private List<Object> array() {
            expect('[');
            List<Object> list = new ArrayList<>();
            if (peek() == ']') { pos++; return list; }
            while (true) {
                list.add(value());
                char c = peek();
                if (c == ']') { pos++; return list; }
                expect(',');
            }
        }

        private String string() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (atEnd()) throw new IllegalArgumentException("Unterminated string");
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (atEnd()) throw new IllegalArgumentException("Unterminated escape");
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > s.length()) throw new IllegalArgumentException("Bad \\u escape");
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("Bad escape \\" + e);
                    }
                } else {
                    sb.append(c);
                }
            }
        }

        private Number number() {
            int start = pos;
            while (!atEnd() && "-+0123456789.eE".indexOf(s.charAt(pos)) >= 0) pos++;
            if (start == pos) throw new IllegalArgumentException("Bad value at position " + pos);
            String raw = s.substring(start, pos);
            try {
                return (raw.contains(".") || raw.contains("e") || raw.contains("E"))
                        ? (Number) Double.parseDouble(raw)
                        : (Number) Long.parseLong(raw);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Bad number: " + raw);
            }
        }
    }

    // ---------- writing ----------

    public static String escape(String value) {
        if (value == null) return "";
        StringBuilder sb = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.toString();
    }

    public static String quote(String value) {
        return "\"" + escape(value) + "\"";
    }
}
