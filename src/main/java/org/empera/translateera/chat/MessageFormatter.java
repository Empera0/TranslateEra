package org.empera.translateera.chat;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Builds the chat line from a configurable format so TranslateEra plays nicely with
 * chat-formatting setups. The format may contain {@code {player}}, {@code {message}}
 * and — if PlaceholderAPI is installed — any {@code %papi%} placeholders (e.g.
 * {@code %luckperms_prefix%}).
 * <p>
 * Because we cancel the original chat event, other chat plugins' formatting no longer
 * applies; server owners reproduce their format here instead.
 */
public final class MessageFormatter {

    private static final String MESSAGE_PLACEHOLDER = "{message}";

    private final String format;
    private final String translatedTag;
    private final boolean placeholderApi;

    public MessageFormatter(String format, String translatedTag) {
        this.format = format == null ? "{player}: {message}" : format;
        this.translatedTag = translatedTag == null ? "" : translatedTag;
        this.placeholderApi = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    /**
     * Resolves {@code {player}} and any PlaceholderAPI placeholders for a sender once,
     * leaving {@code {message}} in place. The result is reused across every target
     * language for this chat event (so PlaceholderAPI is not called repeatedly).
     */
    public String resolvePrefix(Player sender) {
        String raw = format.replace("{player}", sender.getName());
        if (placeholderApi) {
            raw = applyPlaceholders(sender, raw);
        }
        return raw;
    }

    /**
     * Inserts the message into a prefix produced by {@link #resolvePrefix(Player)}.
     *
     * @param translated whether to prepend the configured "translated" tag
     */
    public TextComponent render(String resolvedPrefix, BaseComponent[] message, boolean translated) {
        int idx = resolvedPrefix.indexOf(MESSAGE_PLACEHOLDER);
        String before = idx >= 0 ? resolvedPrefix.substring(0, idx) : resolvedPrefix;
        String after = idx >= 0 ? resolvedPrefix.substring(idx + MESSAGE_PLACEHOLDER.length()) : "";

        TextComponent line = new TextComponent();
        for (BaseComponent part : Components.legacy(before)) {
            line.addExtra(part);
        }
        if (translated && !translatedTag.isBlank()) {
            for (BaseComponent part : Components.legacy(translatedTag)) {
                line.addExtra(part);
            }
        }
        for (BaseComponent part : message) {
            line.addExtra(part);
        }
        for (BaseComponent part : Components.legacy(after)) {
            line.addExtra(part);
        }
        return line;
    }

    private String applyPlaceholders(Player sender, String text) {
        try {
            return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(sender, text);
        } catch (Throwable ignored) {
            return text; // PlaceholderAPI missing at runtime or an expansion threw
        }
    }
}
