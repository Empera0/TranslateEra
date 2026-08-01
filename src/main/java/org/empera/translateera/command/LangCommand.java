package org.empera.translateera.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.empera.translateera.config.Messages;
import org.empera.translateera.player.LanguageResolver;
import org.empera.translateera.player.PlayerPreferences;
import org.empera.translateera.player.PreferenceStore;
import org.empera.translateera.translate.LanguageNames;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The /lang command lets a player toggle translation on/off and pick a target
 * language without changing their Minecraft client language.
 * <ul>
 *   <li>{@code /lang on|off} - enable/disable translation</li>
 *   <li>{@code /lang set <code>} - pick a language manually</li>
 *   <li>{@code /lang reset} - go back to the client language</li>
 *   <li>{@code /lang status} - show the current settings</li>
 *   <li>{@code /lang list} - list supported languages</li>
 *   <li>{@code /lang reload} - (admin) reload the configuration</li>
 * </ul>
 */
public final class LangCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of("on", "off", "set", "reset", "status", "list");
    private static final List<String> COMMON_CODES =
            List.of("tr", "en", "de", "fr", "es", "it", "ru", "pt", "nl", "pl", "ar", "zh", "ja", "ko");

    private final PreferenceStore store;
    private final Messages messages;
    private final Runnable reloadCallback;

    public LangCommand(PreferenceStore store, Messages messages, Runnable reloadCallback) {
        this.store = store;
        this.messages = messages;
        this.reloadCallback = reloadCallback;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("translateera.admin")) {
                send(sender, "no-permission");
                return true;
            }
            reloadCallback.run();
            send(sender, "reloaded");
            return true;
        }

        if (args.length >= 1 && args[0].equalsIgnoreCase("list")) {
            sendLanguageList(sender);
            return true;
        }

        if (!(sender instanceof Player player)) {
            send(sender, "players-only");
            return true;
        }

        if (args.length == 0) {
            sendUsage(player);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "on" -> {
                update(player, store.get(player.getUniqueId()).withEnabled(true));
                send(player, "translation-enabled");
            }
            case "off" -> {
                update(player, store.get(player.getUniqueId()).withEnabled(false));
                send(player, "translation-disabled");
            }
            case "set" -> {
                if (args.length < 2) {
                    send(player, "set-usage");
                    return true;
                }
                String code = args[1].toLowerCase(Locale.ROOT);
                update(player, new PlayerPreferences(true, code));
                player.spigot().sendMessage(messages.get("language-set", "code", code));
            }
            case "reset" -> {
                update(player, store.get(player.getUniqueId()).withOverride(null));
                player.spigot().sendMessage(messages.get("language-reset",
                        "code", LanguageResolver.localeToCode(player.getLocale())));
            }
            case "status" -> sendStatus(player);
            default -> sendUsage(player);
        }
        return true;
    }

    private void update(Player player, PlayerPreferences prefs) {
        store.put(player.getUniqueId(), prefs);
    }

    private void sendStatus(Player player) {
        PlayerPreferences prefs = store.get(player.getUniqueId());
        String effective = prefs.override() != null
                ? prefs.override()
                : LanguageResolver.localeToCode(player.getLocale());
        String state = messages.raw(prefs.enabled() ? "state-on" : "state-off");
        String source = messages.raw(prefs.override() != null ? "source-manual" : "source-client");
        player.spigot().sendMessage(messages.get("status-translation", "state", state));
        player.spigot().sendMessage(messages.get("status-language", "code", effective, "source", source));
    }

    private void sendUsage(CommandSender sender) {
        send(sender, "usage-header");
        send(sender, "usage-onoff");
        send(sender, "usage-set");
        send(sender, "usage-reset");
        send(sender, "usage-status");
        send(sender, "usage-list");
    }

    private void sendLanguageList(CommandSender sender) {
        send(sender, "list-header");
        for (Map.Entry<String, String> entry : LanguageNames.all().entrySet()) {
            sender.spigot().sendMessage(messages.get("list-entry", "code", entry.getKey(), "name", entry.getValue()));
        }
    }

    private void send(CommandSender sender, String key) {
        sender.spigot().sendMessage(messages.get(key));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            Stream<String> options = SUBCOMMANDS.stream();
            if (sender.hasPermission("translateera.admin")) {
                options = Stream.concat(options, Stream.of("reload"));
            }
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return options.filter(s -> s.startsWith(prefix)).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return COMMON_CODES.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
