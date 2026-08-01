package org.empera.translateera.config;

import org.bukkit.configuration.file.FileConfiguration;

import java.time.Duration;
import java.util.List;

/**
 * A type-safe view of config.yml.
 */
public final class PluginConfig {

    private final String provider;
    private final String libreUrl;
    private final String libreApiKey;
    private final String geminiApiKey;
    private final String geminiModel;
    private final String groqApiKey;
    private final String groqModel;
    private final List<String> fallbackOrder;
    private final boolean enabledByDefault;
    private final long cacheMaxSize;
    private final Duration cacheExpireAfterWrite;
    private final int maxMessageLength;
    private final long cooldownMs;
    private final String chatFormat;
    private final String translatedTag;
    private final boolean protectUrls;
    private final boolean protectCoordinates;
    private final boolean protectMentions;
    private final boolean protectPlayerNames;
    private final boolean metricsEnabled;

    private PluginConfig(FileConfiguration c) {
        this.provider = c.getString("provider", "libretranslate");
        this.libreUrl = c.getString("libretranslate.url", "http://localhost:5000");
        this.libreApiKey = c.getString("libretranslate.api-key", "");
        this.geminiApiKey = c.getString("gemini.api-key", "");
        this.geminiModel = c.getString("gemini.model", "gemini-2.0-flash");
        this.groqApiKey = c.getString("groq.api-key", "");
        this.groqModel = c.getString("groq.model", "llama-3.1-8b-instant");
        this.fallbackOrder = c.getStringList("fallback.order");
        this.enabledByDefault = c.getBoolean("translation.enabled-by-default", true);
        this.cacheMaxSize = c.getLong("translation.cache.max-size", 50_000L);
        this.cacheExpireAfterWrite = Duration.ofMinutes(c.getLong("translation.cache.expire-after-write-minutes", 360L));
        this.maxMessageLength = c.getInt("translation.max-message-length", 256);
        this.cooldownMs = c.getLong("translation.cooldown-ms", 0L);
        this.chatFormat = c.getString("format.chat", "{player}: {message}");
        this.translatedTag = c.getString("format.translated-tag", "");
        this.protectUrls = c.getBoolean("protect.urls", true);
        this.protectCoordinates = c.getBoolean("protect.coordinates", true);
        this.protectMentions = c.getBoolean("protect.mentions", true);
        this.protectPlayerNames = c.getBoolean("protect.player-names", true);
        this.metricsEnabled = c.getBoolean("metrics", true);
    }

    public static PluginConfig from(FileConfiguration c) {
        return new PluginConfig(c);
    }

    public String provider() { return provider; }
    public String libreUrl() { return libreUrl; }
    public String libreApiKey() { return libreApiKey; }
    public String geminiApiKey() { return geminiApiKey; }
    public String geminiModel() { return geminiModel; }
    public String groqApiKey() { return groqApiKey; }
    public String groqModel() { return groqModel; }
    public List<String> fallbackOrder() { return fallbackOrder; }
    public boolean enabledByDefault() { return enabledByDefault; }
    public long cacheMaxSize() { return cacheMaxSize; }
    public Duration cacheExpireAfterWrite() { return cacheExpireAfterWrite; }
    public int maxMessageLength() { return maxMessageLength; }
    public long cooldownMs() { return cooldownMs; }
    public String chatFormat() { return chatFormat; }
    public String translatedTag() { return translatedTag; }
    public boolean protectUrls() { return protectUrls; }
    public boolean protectCoordinates() { return protectCoordinates; }
    public boolean protectMentions() { return protectMentions; }
    public boolean protectPlayerNames() { return protectPlayerNames; }
    public boolean metricsEnabled() { return metricsEnabled; }
}
