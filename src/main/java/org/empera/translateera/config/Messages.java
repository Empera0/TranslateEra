package org.empera.translateera.config;

import net.md_5.bungee.api.chat.BaseComponent;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.empera.translateera.chat.Components;

import java.io.File;

/**
 * Loads and renders the plugin's own user-facing messages from messages.yml,
 * so server owners can customise or localise them. Supports '&' colour codes and
 * simple {placeholder} substitution.
 */
public final class Messages {

    private final YamlConfiguration yaml;

    private Messages(YamlConfiguration yaml) {
        this.yaml = yaml;
    }

    /** Loads messages.yml from the data folder, writing the bundled default if missing. */
    public static Messages load(Plugin plugin) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        return new Messages(YamlConfiguration.loadConfiguration(file));
    }

    /** Returns the raw (colour-coded) string for a key, or the key itself if missing. */
    public String raw(String key) {
        return yaml.getString(key, key);
    }

    /** Same as {@link #raw(String)} but with {placeholder} substitution applied. */
    public String rawFormatted(String key, String... placeholders) {
        String text = raw(key);
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            text = text.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
        }
        return text;
    }

    /**
     * Renders a message as chat components. Placeholders are given as alternating
     * key/value pairs, e.g. {@code get("language-set", "code", "tr")}.
     */
    public BaseComponent[] get(String key, String... placeholders) {
        return Components.legacy(rawFormatted(key, placeholders));
    }
}
