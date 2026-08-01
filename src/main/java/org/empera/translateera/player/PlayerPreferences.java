package org.empera.translateera.player;

/**
 * Translation preferences for a single player.
 *
 * @param enabled  whether translation is on for this player (when off, messages
 *                 are delivered in their original language)
 * @param override an ISO 639-1 language code to use instead of the client
 *                 language, without changing the Minecraft language; {@code null}
 *                 means "use the player's client locale"
 */
public record PlayerPreferences(boolean enabled, String override) {

    public static final PlayerPreferences DEFAULT_ON = new PlayerPreferences(true, null);
    public static final PlayerPreferences DEFAULT_OFF = new PlayerPreferences(false, null);

    public PlayerPreferences withEnabled(boolean value) {
        return new PlayerPreferences(value, override);
    }

    public PlayerPreferences withOverride(String value) {
        return new PlayerPreferences(enabled, value);
    }
}
