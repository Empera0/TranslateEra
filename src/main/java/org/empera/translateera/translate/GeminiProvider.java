package org.empera.translateera.translate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.logging.Logger;

/**
 * Google Gemini-based translation provider (Generative Language API).
 * <p>
 * The free tier offers high quality; the default model is {@code gemini-2.0-flash}.
 * Get an API key at https://aistudio.google.com/app/apikey
 * <p>
 * For privacy the key is sent in the {@code x-goog-api-key} header rather than in the URL.
 */
public final class GeminiProvider extends AbstractLlmProvider {

    private final URI endpoint;

    public GeminiProvider(String apiKey, String model, Executor executor, Logger logger) {
        super(apiKey, (model == null || model.isBlank()) ? "gemini-2.0-flash" : model, executor, logger);
        this.endpoint = URI.create(
                "https://generativelanguage.googleapis.com/v1beta/models/" + this.model + ":generateContent");
    }

    @Override
    protected HttpRequest buildRequest(String text, String targetName) {
        JsonObject systemInstruction = new JsonObject();
        systemInstruction.add("parts", partsOf(systemPrompt(targetName)));

        JsonObject userContent = new JsonObject();
        userContent.addProperty("role", "user");
        userContent.add("parts", partsOf(text));
        JsonArray contents = new JsonArray();
        contents.add(userContent);

        JsonObject generationConfig = new JsonObject();
        generationConfig.addProperty("temperature", 0.2);
        generationConfig.addProperty("maxOutputTokens", 512);

        JsonObject body = new JsonObject();
        body.add("system_instruction", systemInstruction);
        body.add("contents", contents);
        body.add("generationConfig", generationConfig);

        return HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
    }

    private static JsonArray partsOf(String text) {
        JsonObject part = new JsonObject();
        part.addProperty("text", text);
        JsonArray parts = new JsonArray();
        parts.add(part);
        return parts;
    }

    @Override
    protected String parseBody(String body) {
        JsonObject json = JsonParser.parseString(body).getAsJsonObject();
        return json.getAsJsonArray("candidates")
                .get(0).getAsJsonObject()
                .getAsJsonObject("content")
                .getAsJsonArray("parts")
                .get(0).getAsJsonObject()
                .get("text").getAsString();
    }

    @Override
    public String name() {
        return "Gemini";
    }
}
