package com.aryanmouli.evalharness;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Adapter for a real LLM endpoint that speaks the OpenAI-compatible
 * chat-completions shape (the same shape most hosted providers expose).
 *
 * <p>Configuration comes from the environment only, never from code or
 * arguments, so a key can never end up in the repo or a report:
 * <ul>
 *   <li>{@code LLM_API_KEY}   - bearer key (required)</li>
 *   <li>{@code LLM_ENDPOINT}  - full chat-completions URL (required)</li>
 *   <li>{@code LLM_MODEL}     - model name (required)</li>
 * </ul>
 */
public final class HttpModelAdapter implements ModelAdapter {

    private final String endpoint;
    private final String model;
    private final String apiKey;
    private final HttpClient client;

    public HttpModelAdapter(String endpoint, String model, String apiKey) {
        if (endpoint == null || endpoint.isBlank())
            throw new IllegalArgumentException("LLM_ENDPOINT is not set");
        if (model == null || model.isBlank())
            throw new IllegalArgumentException("LLM_MODEL is not set");
        if (apiKey == null || apiKey.isBlank())
            throw new IllegalArgumentException("LLM_API_KEY is not set");
        this.endpoint = endpoint;
        this.model = model;
        this.apiKey = apiKey;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    /** Builds the adapter from environment variables. */
    public static HttpModelAdapter fromEnv() {
        return new HttpModelAdapter(
                System.getenv("LLM_ENDPOINT"),
                System.getenv("LLM_MODEL"),
                System.getenv("LLM_API_KEY"));
    }

    @Override public String name() { return "http:" + model; }

    @Override
    public String answer(String prompt) throws Exception {
        String body = "{"
                + "\"model\":" + Json.quote(model) + ","
                + "\"temperature\":0,"
                + "\"messages\":[{\"role\":\"user\",\"content\":" + Json.quote(prompt) + "}]"
                + "}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException(
                    "LLM endpoint returned HTTP " + response.statusCode() + ": " + truncate(response.body()));
        }
        return extractContent(response.body());
    }

    /** Pulls choices[0].message.content out of a chat-completions response. */
    static String extractContent(String responseJson) {
        Map<String, Object> root = Json.parseObject(responseJson);
        Object choices = root.get("choices");
        if (choices instanceof List<?> list && !list.isEmpty()
                && list.get(0) instanceof Map<?, ?> first
                && first.get("message") instanceof Map<?, ?> message
                && message.get("content") instanceof String content) {
            return content;
        }
        throw new IllegalStateException("Unexpected LLM response shape: " + truncate(responseJson));
    }

    private static String truncate(String s) {
        if (s == null) return "";
        return s.length() <= 200 ? s : s.substring(0, 200) + "...";
    }
}
