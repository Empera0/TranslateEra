package org.empera.translateera.chat;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;

/**
 * Small helpers around the BungeeCord Chat API (net.md_5.bungee.api.chat), which is
 * bundled with every server in the Bukkit/Spigot family (Bukkit, Spigot, Paper,
 * Purpur, Folia). Using it keeps TranslateEra a single, dependency-light jar that
 * runs everywhere without shading Adventure.
 */
public final class Components {

    private Components() {}

    /** Converts a string with '&' colour codes into chat components. */
    public static BaseComponent[] legacy(String ampersandText) {
        String translated = ChatColor.translateAlternateColorCodes('&', ampersandText == null ? "" : ampersandText);
        return TextComponent.fromLegacyText(translated);
    }

    /** Wraps components into a single container so a hover/parent style can be applied. */
    public static TextComponent container(BaseComponent[] parts) {
        TextComponent container = new TextComponent();
        for (BaseComponent part : parts) {
            container.addExtra(part);
        }
        return container;
    }

    /** Adds a "show text" hover (built from a '&'-coded string) to a component. */
    public static void applyHover(TextComponent component, String hoverAmpersandText) {
        component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(legacy(hoverAmpersandText))));
    }
}
