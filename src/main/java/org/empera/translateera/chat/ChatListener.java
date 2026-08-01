package org.empera.translateera.chat;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.empera.translateera.config.Messages;
import org.empera.translateera.config.PluginConfig;
import org.empera.translateera.player.LanguageResolver;
import org.empera.translateera.translate.ContentProtector;
import org.empera.translateera.translate.TranslationService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Intercepts chat and delivers each recipient the message in their own language.
 * <p>
 * We use {@link AsyncPlayerChatEvent}, which exists across the whole Bukkit/Spigot
 * family (Bukkit, Spigot, Paper, Purpur, Folia). The original event is cancelled and
 * each recipient is sent the translation themselves, using the BungeeCord Chat API so
 * no extra libraries are shaded. Recipients that share a target language are grouped,
 * and each language is translated <b>only once</b>.
 * <p>
 * The event fires asynchronously and the provider call is async as well, so the main
 * server thread is never blocked.
 */
public final class ChatListener implements Listener {

    private final TranslationService translationService;
    private final LanguageResolver languageResolver;
    private final PluginConfig config;
    private final Messages messages;
    private final MessageFormatter formatter;
    private final ContentProtector protector;
    private final PlayerNameProtector nameProtector;
    private final Logger logger;

    private final Map<UUID, Long> lastChatAt = new ConcurrentHashMap<>();

    public ChatListener(TranslationService translationService, LanguageResolver languageResolver,
                        PluginConfig config, Messages messages, MessageFormatter formatter,
                        ContentProtector protector, PlayerNameProtector nameProtector, Logger logger) {
        this.translationService = translationService;
        this.languageResolver = languageResolver;
        this.config = config;
        this.messages = messages;
        this.formatter = formatter;
        this.protector = protector;
        this.nameProtector = nameProtector;
        this.logger = logger;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player sender = event.getPlayer();
        String plain = event.getMessage();

        // Build the prefix once (resolves {player} and any PlaceholderAPI).
        String prefix = formatter.resolvePrefix(sender);
        TextComponent original = formatter.render(prefix, new BaseComponent[]{new TextComponent(plain)}, false);

        // Snapshot the recipient list; we cancel the event and deliver it ourselves.
        Set<Player> recipients = new HashSet<>(event.getRecipients());
        event.setCancelled(true);

        // The console no longer sees the (cancelled) message, so echo the original to it.
        Bukkit.getConsoleSender().spigot().sendMessage(original);

        // Skip translation for empty / very long messages, or when the sender is on cooldown.
        if (plain.isBlank() || plain.length() > config.maxMessageLength() || onCooldown(sender)) {
            recipients.forEach(p -> p.spigot().sendMessage(original));
            return;
        }

        String senderLang = languageResolver.clientLanguage(sender);
        // Carve out protected spans (names/urls/coords/mentions). They are kept verbatim
        // and never sent to the translator, so they cannot be corrupted.
        List<ContentProtector.Part> parts = protector.split(plain, nameProtector.pattern());

        // If nothing translatable remains (e.g. the message is only a player name or a
        // URL), deliver the original to everyone without calling the provider.
        if (!protector.hasTranslatable(parts)) {
            recipients.forEach(p -> p.spigot().sendMessage(original));
            return;
        }

        List<Player> passthrough = new ArrayList<>();
        Map<String, List<Player>> byLanguage = new HashMap<>();

        for (Player viewer : recipients) {
            if (viewer.equals(sender)) {
                passthrough.add(viewer);            // the sender sees what they typed
                continue;
            }
            Optional<String> target = languageResolver.resolveTargetLanguage(viewer);
            if (target.isEmpty() || target.get().equals(senderLang)) {
                passthrough.add(viewer);            // translation off, or same language
            } else {
                byLanguage.computeIfAbsent(target.get(), k -> new ArrayList<>()).add(viewer);
            }
        }

        passthrough.forEach(p -> p.spigot().sendMessage(original));

        byLanguage.forEach((lang, players) ->
                translateParts(parts, lang)
                        .thenAccept(restored -> {
                            TextComponent line = formatter.render(prefix, translatedBody(restored, plain), true);
                            for (Player p : players) {
                                p.spigot().sendMessage(line);
                            }
                        })
                        .exceptionally(ex -> {
                            logger.log(Level.WARNING, "[TranslateEra] Failed to deliver translation (" + lang + ")", ex);
                            for (Player p : players) {
                                p.spigot().sendMessage(original); // fail-open
                            }
                            return null;
                        }));
    }

    /**
     * Translates the translatable parts into {@code lang} and reassembles the message,
     * keeping protected parts verbatim. Leading/trailing whitespace around each
     * translatable part is preserved even if the provider trims it.
     */
    private CompletableFuture<String> translateParts(List<ContentProtector.Part> parts, String lang) {
        List<CompletableFuture<String>> pieces = new ArrayList<>(parts.size());
        for (ContentProtector.Part part : parts) {
            String raw = part.text();
            if (!part.translatable() || raw.isBlank()) {
                pieces.add(CompletableFuture.completedFuture(raw));
                continue;
            }
            int start = 0;
            while (start < raw.length() && Character.isWhitespace(raw.charAt(start))) start++;
            int end = raw.length();
            while (end > start && Character.isWhitespace(raw.charAt(end - 1))) end--;
            String leadWs = raw.substring(0, start);
            String trailWs = raw.substring(end);
            String core = raw.substring(start, end);
            pieces.add(translationService.translate(core, lang).thenApply(t -> leadWs + t + trailWs));
        }
        return CompletableFuture.allOf(pieces.toArray(new CompletableFuture[0]))
                .thenApply(v -> {
                    StringBuilder sb = new StringBuilder();
                    for (CompletableFuture<String> piece : pieces) {
                        sb.append(piece.join());
                    }
                    return sb.toString();
                });
    }

    /** The translated text as a component, with a hover tooltip showing the original. */
    private BaseComponent[] translatedBody(String translated, String originalText) {
        TextComponent body = new TextComponent(translated);
        Components.applyHover(body, messages.rawFormatted("hover-original", "text", originalText));
        return new BaseComponent[]{body};
    }

    private boolean onCooldown(Player sender) {
        long cooldown = config.cooldownMs();
        if (cooldown <= 0) {
            return false;
        }
        long now = System.currentTimeMillis();
        Long previous = lastChatAt.put(sender.getUniqueId(), now);
        return previous != null && (now - previous) < cooldown;
    }
}
