package org.empera.translateera.chat;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Keeps a compiled regex of the currently online player names so they can be
 * protected from translation (e.g. "TestAccount" must not become "TestHesabı").
 * <p>
 * The pattern is rebuilt on join/quit (main thread) and read from the async chat
 * thread via a {@code volatile} field. Names are matched case-insensitively with
 * word boundaries; the original text the player typed is preserved on restore.
 */
public final class PlayerNameProtector implements Listener {

    private final boolean enabled;
    private volatile Pattern pattern;

    public PlayerNameProtector(boolean enabled) {
        this.enabled = enabled;
        rebuild();
    }

    /** The current names pattern, or {@code null} if disabled or nobody is online. */
    public Pattern pattern() {
        return enabled ? pattern : null;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        rebuild();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        rebuild();
    }

    private void rebuild() {
        if (!enabled) {
            pattern = null;
            return;
        }
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            String name = player.getName();
            if (name != null && !name.isBlank()) {
                names.add(name);
            }
        }
        if (names.isEmpty()) {
            pattern = null;
            return;
        }
        // Longest names first so a longer name wins over a shorter one it contains.
        names.sort(Comparator.comparingInt(String::length).reversed());
        StringBuilder alternation = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) {
                alternation.append('|');
            }
            alternation.append(Pattern.quote(names.get(i)));
        }
        // Boundaries exclude name characters so we match a whole name, not a fragment.
        this.pattern = Pattern.compile(
                "(?<![A-Za-z0-9_])(" + alternation + ")(?![A-Za-z0-9_])",
                Pattern.CASE_INSENSITIVE);
    }
}
