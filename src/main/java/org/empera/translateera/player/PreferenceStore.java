package org.empera.translateera.player;

import java.util.UUID;

/**
 * Persistent store for per-player translation preferences.
 * <p>
 * Reads are served from an in-memory cache so the chat hot path never blocks on
 * I/O; writes are flushed to the backing database asynchronously.
 */
public interface PreferenceStore {

    /** Returns the player's preferences, or the default if none is stored. */
    PlayerPreferences get(UUID uuid);

    /** Updates the preference in memory and persists it asynchronously. */
    void put(UUID uuid, PlayerPreferences preferences);

    /** Flushes pending writes and releases resources (called on shutdown). */
    void close();
}
