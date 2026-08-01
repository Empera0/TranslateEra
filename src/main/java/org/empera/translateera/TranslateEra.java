package org.empera.translateera;

import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.plugin.java.JavaPlugin;
import org.empera.translateera.chat.ChatListener;
import org.empera.translateera.chat.MessageFormatter;
import org.empera.translateera.chat.PlayerNameProtector;
import org.empera.translateera.command.LangCommand;
import org.empera.translateera.config.Messages;
import org.empera.translateera.config.PluginConfig;
import org.empera.translateera.player.LanguageResolver;
import org.empera.translateera.player.PreferenceStore;
import org.empera.translateera.player.SqlitePreferenceStore;
import org.empera.translateera.translate.ContentProtector;
import org.empera.translateera.translate.FallbackTranslationProvider;
import org.empera.translateera.translate.GeminiProvider;
import org.empera.translateera.translate.GroqProvider;
import org.empera.translateera.translate.LibreTranslateProvider;
import org.empera.translateera.translate.TranslationProvider;
import org.empera.translateera.translate.TranslationService;

import java.io.File;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * TranslateEra - automatic chat translation plugin for Paper.
 * <p>
 * When a player types in chat, the message is translated into each recipient's
 * selected language (their Minecraft client locale, or a language they picked
 * manually) before delivery. All translation and I/O work runs asynchronously on
 * a dedicated worker pool; the main server thread is never blocked.
 */
public final class TranslateEra extends JavaPlugin {

    // TODO: register the plugin at https://bstats.org and put the real id here.
    private static final int BSTATS_PLUGIN_ID = 00000;

    private ExecutorService workerPool;
    private PreferenceStore preferenceStore;
    private volatile String activeProviderLabel = "unknown";

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.workerPool = Executors.newFixedThreadPool(
                Math.max(4, Runtime.getRuntime().availableProcessors()),
                daemonFactory());

        try {
            File dbFile = new File(getDataFolder(), "players.db");
            preferenceStore = new SqlitePreferenceStore(
                    dbFile, getConfig().getBoolean("translation.enabled-by-default", true),
                    workerPool, getLogger());
        } catch (SQLException ex) {
            getLogger().severe("Could not open the SQLite preference database. Disabling plugin.");
            ex.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        reload();
        setupMetrics();

        getLogger().info("TranslateEra enabled.");
    }

    @Override
    public void onDisable() {
        if (preferenceStore != null) {
            preferenceStore.close();
        }
        if (workerPool != null) {
            workerPool.shutdown();
            try {
                if (!workerPool.awaitTermination(5, TimeUnit.SECONDS)) {
                    workerPool.shutdownNow();
                }
            } catch (InterruptedException e) {
                workerPool.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        getLogger().info("TranslateEra disabled.");
    }

    /** Rebuilds the configuration and the services that depend on it. */
    public void reload() {
        reloadConfig();
        PluginConfig config = PluginConfig.from(getConfig());
        Messages messages = Messages.load(this);

        TranslationProvider provider = buildProviderChain(config);
        this.activeProviderLabel = config.provider() == null ? "libretranslate" : config.provider().toLowerCase(Locale.ROOT);

        TranslationService translationService = new TranslationService(
                provider, workerPool, config.cacheMaxSize(), config.cacheExpireAfterWrite());

        LanguageResolver resolver = new LanguageResolver(preferenceStore);
        MessageFormatter formatter = new MessageFormatter(config.chatFormat(), config.translatedTag());
        ContentProtector protector = new ContentProtector(
                config.protectUrls(), config.protectCoordinates(), config.protectMentions());
        PlayerNameProtector nameProtector = new PlayerNameProtector(config.protectPlayerNames());

        // Clear and re-register listeners so a reload does not duplicate them.
        org.bukkit.event.HandlerList.unregisterAll(this);
        getServer().getPluginManager().registerEvents(nameProtector, this);
        getServer().getPluginManager().registerEvents(
                new ChatListener(translationService, resolver, config, messages, formatter, protector, nameProtector, getLogger()), this);

        LangCommand langCommand = new LangCommand(preferenceStore, messages, this::reload);
        if (getCommand("lang") != null) {
            getCommand("lang").setExecutor(langCommand);
            getCommand("lang").setTabCompleter(langCommand);
        }

        getLogger().info("Translation provider: " + translationService.providerName());
    }

    /**
     * Builds the provider chain: the primary {@code provider} followed by the
     * {@code fallback.order} list. Duplicates and providers with an empty API key
     * are skipped; LibreTranslate is always usable.
     */
    private TranslationProvider buildProviderChain(PluginConfig config) {
        Set<String> order = new LinkedHashSet<>();
        if (config.provider() != null) {
            order.add(config.provider().toLowerCase(Locale.ROOT));
        }
        for (String name : config.fallbackOrder()) {
            order.add(name.toLowerCase(Locale.ROOT));
        }

        List<TranslationProvider> chain = new ArrayList<>();
        for (String name : order) {
            TranslationProvider p = providerByName(name, config);
            if (p != null) {
                chain.add(p);
            }
        }
        if (chain.isEmpty()) {
            chain.add(libreProvider(config));
        }
        return new FallbackTranslationProvider(chain, getLogger());
    }

    /** Creates a provider by name, or {@code null} if it is not usable (missing API key). */
    private TranslationProvider providerByName(String name, PluginConfig config) {
        return switch (name) {
            case "gemini" -> {
                if (config.geminiApiKey().isBlank()) {
                    getLogger().warning("Skipping Gemini in the provider chain: gemini.api-key is empty.");
                    yield null;
                }
                yield new GeminiProvider(config.geminiApiKey(), config.geminiModel(), workerPool, getLogger());
            }
            case "groq" -> {
                if (config.groqApiKey().isBlank()) {
                    getLogger().warning("Skipping Groq in the provider chain: groq.api-key is empty.");
                    yield null;
                }
                yield new GroqProvider(config.groqApiKey(), config.groqModel(), workerPool, getLogger());
            }
            case "libretranslate" -> libreProvider(config);
            default -> {
                getLogger().warning("Unknown provider '" + name + "' ignored.");
                yield null;
            }
        };
    }

    private TranslationProvider libreProvider(PluginConfig config) {
        return new LibreTranslateProvider(config.libreUrl(), config.libreApiKey(), workerPool, getLogger());
    }

    private void setupMetrics() {
        if (!getConfig().getBoolean("metrics", true)) {
            return;
        }
        try {
            Metrics metrics = new Metrics(this, BSTATS_PLUGIN_ID);
            metrics.addCustomChart(new SimplePie("translation_provider", () -> activeProviderLabel));
        } catch (Throwable t) {
            getLogger().warning("Could not start bStats metrics: " + t.getMessage());
        }
    }

    private static ThreadFactory daemonFactory() {
        AtomicInteger counter = new AtomicInteger(1);
        return runnable -> {
            Thread thread = new Thread(runnable, "TranslateEra-Worker-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
    }
}
