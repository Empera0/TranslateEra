package org.empera.translateera.translate;

/**
 * Thrown by a {@link TranslationProvider} when a translation attempt fails.
 * Signals the fallback chain to try the next provider.
 */
public class TranslationException extends RuntimeException {

    public TranslationException(String message) {
        super(message);
    }

    public TranslationException(String message, Throwable cause) {
        super(message, cause);
    }
}
