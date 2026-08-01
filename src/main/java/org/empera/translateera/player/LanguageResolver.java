package org.empera.translateera.player;

import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Optional;

/**
 * Answers the question: which language should a given player's incoming messages
 * be translated into?
 * <p>
 * Priority:
 * <ol>
 *   <li>If translation is off for the player -> {@link Optional#empty()} (they see the original)</li>
 *   <li>If a language was picked manually (override) -> use it</li>
 *   <li>Otherwise derive it from the Minecraft client locale</li>
 * </ol>
 */
public final class LanguageResolver {

    private final PreferenceStore store;

    public LanguageResolver(PreferenceStore store) {
        this.store = store;
    }

    /**
     * @return the player's target language code (ISO 639-1), or empty if they
     *         don't want translation
     */
    public Optional<String> resolveTargetLanguage(Player player) {
        PlayerPreferences prefs = store.get(player.getUniqueId());
        if (!prefs.enabled()) {
            return Optional.empty();
        }
        if (prefs.override() != null && !prefs.override().isBlank()) {
            return Optional.of(prefs.override().toLowerCase(Locale.ROOT));
        }
        return Optional.of(localeToCode(player.getLocale()));
    }

    /** The player's raw client language (ignoring any override). Used to compare against the source language. */
    public String clientLanguage(Player player) {
        return localeToCode(player.getLocale());
    }

    /**
     * Converts a Minecraft locale string (e.g. {@code "en_us"}, {@code "tr_tr"}) into
     * the ISO 639-1 code (e.g. {@code "en"}, {@code "tr"}) that providers expect.
     */
    public static String localeToCode(String locale) {
        if (locale == null || locale.isBlank()) {
            return "en";
        }
        String lang = locale;
        int sep = indexOfSeparator(lang);
        if (sep > 0) {
            lang = lang.substring(0, sep);
        }
        return lang.toLowerCase(Locale.ROOT);
    }

    private static int indexOfSeparator(String s) {
        int underscore = s.indexOf('_');
        int dash = s.indexOf('-');
        if (underscore < 0) return dash;
        if (dash < 0) return underscore;
        return Math.min(underscore, dash);
    }
}
