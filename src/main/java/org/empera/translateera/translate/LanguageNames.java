package org.empera.translateera.translate;

import java.util.Locale;
import java.util.Map;

/**
 * Maps an ISO 639-1 language code to a human-readable English language name for
 * use in the LLM prompt (e.g. "tr" -> "Turkish"). LLMs are far more accurate with
 * a language name than a code. Unknown codes are returned as-is.
 */
public final class LanguageNames {

    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("tr", "Turkish"),
            Map.entry("en", "English"),
            Map.entry("de", "German"),
            Map.entry("fr", "French"),
            Map.entry("es", "Spanish"),
            Map.entry("it", "Italian"),
            Map.entry("ru", "Russian"),
            Map.entry("pt", "Portuguese"),
            Map.entry("nl", "Dutch"),
            Map.entry("pl", "Polish"),
            Map.entry("ar", "Arabic"),
            Map.entry("zh", "Chinese"),
            Map.entry("ja", "Japanese"),
            Map.entry("ko", "Korean"),
            Map.entry("uk", "Ukrainian"),
            Map.entry("cs", "Czech"),
            Map.entry("sv", "Swedish"),
            Map.entry("fi", "Finnish"),
            Map.entry("hu", "Hungarian"),
            Map.entry("ro", "Romanian"),
            Map.entry("el", "Greek"),
            Map.entry("id", "Indonesian"),
            Map.entry("vi", "Vietnamese"),
            Map.entry("th", "Thai"),
            Map.entry("hi", "Hindi")
    );

    private LanguageNames() {}

    public static String displayName(String code) {
        if (code == null || code.isBlank()) {
            return "English";
        }
        return NAMES.getOrDefault(code.toLowerCase(Locale.ROOT), code);
    }

    /** All known code -> English-name entries, sorted by code, for {@code /lang list}. */
    public static java.util.SortedMap<String, String> all() {
        return new java.util.TreeMap<>(NAMES);
    }
}
