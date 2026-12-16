package com.aryanmouli.evalharness;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Two offline demo adapters so the harness runs end to end with no network
 * and no API key. They deliberately differ in style so the scorer has
 * something interesting to measure:
 *
 * <ul>
 *   <li>{@link ExactDemoAdapter} answers in short, precise sentences, the
 *       kind that can score an exact match.</li>
 *   <li>{@link KeywordDemoAdapter} answers verbosely, covering the key
 *       terms but never matching the expected text exactly.</li>
 * </ul>
 *
 * Both look answers up by a keyword in the prompt and admit ignorance
 * otherwise, which keeps failures honest instead of hallucinated.
 */
public final class DemoAdapters {

    private DemoAdapters() {}

    private static String lookup(Map<String, String> table, String prompt) {
        String p = prompt.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> e : table.entrySet()) {
            if (p.contains(e.getKey())) return e.getValue();
        }
        return "I don't know.";
    }

    public static final class ExactDemoAdapter implements ModelAdapter {
        private final Map<String, String> table = new LinkedHashMap<>();

        public ExactDemoAdapter() {
            table.put("capital of france", "Paris is the capital of France.");
            table.put("boiling point of water", "Water boils at 100 degrees Celsius at sea level.");
            table.put("wrote romeo and juliet", "William Shakespeare wrote Romeo and Juliet.");
            table.put("chemical symbol for gold", "The chemical symbol for gold is Au.");
            table.put("planets", "There are eight planets in the solar system.");
            table.put("speed of light", "The speed of light is about 300000 kilometres per second.");
            table.put("photosynthesis", "Photosynthesis converts sunlight, water and carbon dioxide into oxygen and glucose.");
            table.put("largest ocean", "The Pacific Ocean is the largest ocean on Earth.");
        }

        @Override public String name() { return "exact-demo"; }
        @Override public String answer(String prompt) { return lookup(table, prompt); }
    }

    public static final class KeywordDemoAdapter implements ModelAdapter {
        private final Map<String, String> table = new LinkedHashMap<>();

        public KeywordDemoAdapter() {
            table.put("capital of france",
                    "Great question. The capital city you are asking about, in France, is Paris, "
                  + "which is also its largest city and a major centre for culture and government.");
            table.put("boiling point of water",
                    "Under standard atmospheric pressure at sea level, water reaches its boiling "
                  + "point at 100 degrees on the Celsius scale, where it turns into steam.");
            table.put("wrote romeo and juliet",
                    "The famous tragedy Romeo and Juliet was written by the English playwright "
                  + "William Shakespeare, and it remains one of his most performed plays.");
            table.put("chemical symbol for gold",
                    "In chemistry, gold is represented by the symbol Au, which comes from the "
                  + "Latin word aurum, meaning glow of sunrise.");
            table.put("planets",
                    "Astronomers count eight planets in our solar system, from Mercury closest "
                  + "to the Sun out to Neptune, after Pluto was reclassified as a dwarf planet.");
            table.put("speed of light",
                    "Light travels through a vacuum at roughly 300000 kilometres per second, "
                  + "a constant usually written as c in physics equations.");
            table.put("photosynthesis",
                    "During photosynthesis, green plants use sunlight energy to convert water "
                  + "and carbon dioxide into glucose for food, releasing oxygen as a byproduct.");
            table.put("largest ocean",
                    "By surface area, the Pacific Ocean is by far the largest ocean on Earth, "
                  + "covering more area than all of the land combined.");
        }

        @Override public String name() { return "keyword-demo"; }
        @Override public String answer(String prompt) { return lookup(table, prompt); }
    }
}
