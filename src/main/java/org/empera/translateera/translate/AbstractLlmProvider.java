package org.empera.translateera.translate;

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
 * Shared base for LLM-based translation providers (Gemini, Groq, ...).
 * <p>
 * The common HttpClient, prompt building and output cleanup (stripping quotes and
 * stray explanations) all live here. On failure the returned future completes
 * exceptionally so the fallback chain can try the next provider. Subclasses only
 * build the request and extract the response.
 */
public abstract class AbstractLlmProvider implements TranslationProvider {

    protected final HttpClient http;
    protected final String apiKey;
    protected final String model;
    protected final Logger logger;

    protected AbstractLlmProvider(String apiKey, String model, Executor executor, Logger logger) {
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model;
        this.logger = logger;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .executor(executor)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    @Override
    public CompletableFuture<String> translate(String text, String sourceLang, String targetLang) {
        if (apiKey.isBlank()) {
            return CompletableFuture.failedFuture(new TranslationException(name() + " API key is empty"));
        }
        String targetName = LanguageNames.displayName(targetLang);
        HttpRequest request;
        try {
            request = buildRequest(text, targetName);
        } catch (Exception e) {
            return CompletableFuture.failedFuture(new TranslationException("Could not build " + name() + " request", e));
        }
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(this::handle);
    }

    private String handle(HttpResponse<String> response) {
        if (response.statusCode() / 100 != 2) {
            throw new TranslationException(name() + " HTTP " + response.statusCode() + ": " + trim(response.body()));
        }
        String result;
        try {
            result = parseBody(response.body());
        } catch (Exception e) {
            throw new TranslationException("Could not parse " + name() + " response: " + trim(response.body()), e);
        }
        if (result == null || result.isBlank()) {
            throw new TranslationException(name() + " returned an empty translation");
        }
        return clean(result);
    }

    /** System instruction telling the LLM to return only the translation. */
    protected String systemPrompt(String targetName) {
        return "You are a professional translation engine for a Minecraft server chat. "
                + "Translate the user's message into " + targetName + ". "
                + "Keep it natural and preserve tone, slang, and emotes. "
                + "Output ONLY the translated text: no quotes, no notes, no explanations, no language labels. "
                + "If the message is already in " + targetName + ", return it unchanged.";
    }

    /** Strips surrounding quotes that an LLM sometimes adds. */
    protected static String clean(String s) {
        String t = s.strip();
        if (t.length() >= 2
                && ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'")))) {
            t = t.substring(1, t.length() - 1).strip();
        }
        return t;
    }

    protected static String trim(String s) {
        if (s == null) return "";
        return s.length() > 300 ? s.substring(0, 300) + "..." : s;
    }

    /** Builds the provider-specific HTTP request. */
    protected abstract HttpRequest buildRequest(String text, String targetName);

    /** Extracts the translated text from a successful response body. */
    protected abstract String parseBody(String body);
}
