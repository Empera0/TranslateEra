package org.empera.translateera.translate;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * LibreTranslate-based translation provider.
 * <p>
 * Uses the JDK's built-in async {@link HttpClient}; no network call blocks the
 * main thread. On failure the returned future completes exceptionally so a
 * fallback provider (or the final fail-open in the chat handler) can take over.
 */
public final class LibreTranslateProvider implements TranslationProvider {

    private final HttpClient http;
    private final URI endpoint;
    private final String apiKey;
    private final Logger logger;

    public LibreTranslateProvider(String baseUrl, String apiKey, Executor executor, Logger logger) {
        String normalized = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.endpoint = URI.create(normalized + "/translate");
        this.apiKey = apiKey == null ? "" : apiKey;
        this.logger = logger;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .executor(executor)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    @Override
    public CompletableFuture<String> translate(String text, String sourceLang, String targetLang) {
        JsonObject body = new JsonObject();
        body.addProperty("q", text);
        body.addProperty("source", sourceLang == null ? "auto" : sourceLang);
        body.addProperty("target", targetLang);
        body.addProperty("format", "text");
        if (!apiKey.isEmpty()) {
            body.addProperty("api_key", apiKey);
        }

        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();

        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(this::parse);
    }

    private String parse(HttpResponse<String> response) {
        if (response.statusCode() / 100 != 2) {
            throw new TranslationException("LibreTranslate HTTP " + response.statusCode() + ": " + trim(response.body()));
        }
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        if (json.has("translatedText")) {
            String result = json.get("translatedText").getAsString();
            if (result == null || result.isBlank()) {
                throw new TranslationException("LibreTranslate returned an empty translation");
            }
            return result;
        }
        throw new TranslationException("Unexpected LibreTranslate response: " + trim(response.body()));
    }

    private static String trim(String s) {
        if (s == null) return "";
        return s.length() > 200 ? s.substring(0, 200) + "..." : s;
    }

    @Override
    public String name() {
        return "LibreTranslate";
    }
}
