package org.empera.translateera.translate;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Tries a chain of providers in order: if one fails (completes exceptionally), the
 * next is attempted. Only if <b>all</b> fail does the returned future complete
 * exceptionally — the caching layer then skips caching and the chat handler falls
 * back to the original text. This keeps translation flowing even if a provider
 * (e.g. an external API) is temporarily down or rate-limited.
 */
public final class FallbackTranslationProvider implements TranslationProvider {

    private final List<TranslationProvider> chain;
    private final Logger logger;

    public FallbackTranslationProvider(List<TranslationProvider> chain, Logger logger) {
        if (chain.isEmpty()) {
            throw new IllegalArgumentException("Provider chain must not be empty");
        }
        this.chain = List.copyOf(chain);
        this.logger = logger;
    }

    @Override
    public CompletableFuture<String> translate(String text, String sourceLang, String targetLang) {
        return attempt(0, text, sourceLang, targetLang);
    }

    private CompletableFuture<String> attempt(int index, String text, String sourceLang, String targetLang) {
        TranslationProvider provider = chain.get(index);
        CompletableFuture<String> future = safeCall(provider, text, sourceLang, targetLang);
        if (index == chain.size() - 1) {
            return future; // last link: propagate success or failure
        }
        return future.exceptionallyCompose(ex -> {
            logger.warning("[TranslateEra] Provider " + provider.name() + " failed ("
                    + rootMessage(ex) + "); trying next.");
            return attempt(index + 1, text, sourceLang, targetLang);
        });
    }

    private static CompletableFuture<String> safeCall(TranslationProvider p, String text, String src, String tgt) {
        try {
            return p.translate(text, src, tgt);
        } catch (Exception e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    private static String rootMessage(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getMessage();
    }

    @Override
    public String name() {
        return chain.stream().map(TranslationProvider::name).collect(Collectors.joining(" -> "));
    }
}
