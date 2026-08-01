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
 * Groq-based translation provider (OpenAI-compatible chat completions API).
 * <p>
 * The free tier is fast and has generous limits; the default model is
 * {@code llama-3.1-8b-instant}. Get an API key at https://console.groq.com/keys
 */
public final class GroqProvider extends AbstractLlmProvider {

    private static final URI ENDPOINT = URI.create("https://api.groq.com/openai/v1/chat/completions");

    public GroqProvider(String apiKey, String model, Executor executor, Logger logger) {
        super(apiKey, (model == null || model.isBlank()) ? "llama-3.1-8b-instant" : model, executor, logger);
    }

    @Override
    protected HttpRequest buildRequest(String text, String targetName) {
        JsonArray messages = new JsonArray();
        messages.add(message("system", systemPrompt(targetName)));
        messages.add(message("user", text));

        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.add("messages", messages);
        body.addProperty("temperature", 0.2);
        body.addProperty("max_tokens", 512);

        return HttpRequest.newBuilder(ENDPOINT)
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
    }

    private static JsonObject message(String role, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", content);
        return m;
    }

    @Override
    protected String parseBody(String body) {
        JsonObject json = JsonParser.parseString(body).getAsJsonObject();
        return json.getAsJsonArray("choices")
                .get(0).getAsJsonObject()
                .getAsJsonObject("message")
                .get("content").getAsString();
    }

    @Override
    public String name() {
        return "Groq";
    }
}
