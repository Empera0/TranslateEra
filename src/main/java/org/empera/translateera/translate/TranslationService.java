package org.empera.translateera.translate;

import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Translation orchestration and caching layer.
 * <p>
 * Chat repeats the same phrases a lot, so we keep a Caffeine cache keyed by
 * {@code (text, targetLang)}. Even if several requests for the same pair arrive
 * at once, the provider is called only <b>once</b> (in-flight coalescing). This
 * keeps throughput high and load on the provider low.
 */
public final class TranslationService {

    /** Cache key: the text to translate plus the target language code. */
    private record Key(String text, String targetLang) {}

    private final TranslationProvider provider;
    private final AsyncCache<Key, String> cache;

    public TranslationService(TranslationProvider provider, Executor executor,
                              long maxSize, Duration expireAfterWrite) {
        this.provider = provider;
        this.cache = Caffeine.newBuilder()
                .maximumSize(maxSize)
                .expireAfterWrite(expireAfterWrite)
                .executor(executor)
                .buildAsync();
    }

    /**
     * Translates text into the target language. Returns immediately if cached;
     * otherwise the provider is called asynchronously and the result is cached.
     * The source language is auto-detected ({@code "auto"}).
     */
    public CompletableFuture<String> translate(String text, String targetLang) {
        Key key = new Key(text, targetLang);
        return cache.get(key, (k, exec) -> provider.translate(k.text(), "auto", k.targetLang()));
    }

    public String providerName() {
        return provider.name();
    }
}
