package org.empera.translateera.translate;

import java.util.concurrent.CompletableFuture;

/**
 * Abstraction over a translation engine.
 * <p>
 * This interface lets different engines (LibreTranslate, DeepL, Google, Gemini,
 * Groq, ...) be swapped in from a single place. All calls are asynchronous; no
 * implementation may block the main thread.
 */
public interface TranslationProvider {

    /**
     * Translates text into the target language.
     *
     * @param text       the raw text to translate
     * @param sourceLang source language code (ISO 639-1), or {@code "auto"} to detect it
     * @param targetLang target language code (ISO 639-1, e.g. "tr", "en", "de")
     * @return a future with the translation; on error an implementation may
     *         "fail open" by returning the original text
     */
    CompletableFuture<String> translate(String text, String sourceLang, String targetLang);

    /** Provider name, used for logging/diagnostics. */
    String name();
}
