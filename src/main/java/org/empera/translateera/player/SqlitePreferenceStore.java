package org.empera.translateera.player;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * SQLite-backed preference store.
 * <p>
 * All rows are loaded into an in-memory {@link ConcurrentHashMap} on startup, so
 * reads on the chat hot path are lock-free and never touch disk. Each change is
 * a single-row {@code UPSERT} executed asynchronously on the shared worker pool —
 * unlike a YAML file, we never rewrite the whole dataset, so it scales to large
 * player counts.
 */
public final class SqlitePreferenceStore implements PreferenceStore {

    private final boolean defaultEnabled;
    private final Executor ioExecutor;
    private final Logger logger;
    private final Map<UUID, PlayerPreferences> cache = new ConcurrentHashMap<>();

    private final Connection connection;
    private final Object dbLock = new Object();

    public SqlitePreferenceStore(File dbFile, boolean defaultEnabled, Executor ioExecutor, Logger logger)
            throws SQLException {
        this.defaultEnabled = defaultEnabled;
        this.ioExecutor = ioExecutor;
        this.logger = logger;

        File parent = dbFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        // Explicitly register the driver so it works regardless of shading/service files.
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite JDBC driver not found", e);
        }

        this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        initSchema();
        loadAll();
    }

    private void initSchema() throws SQLException {
        synchronized (dbLock) {
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA busy_timeout=3000");
                st.execute("""
                        CREATE TABLE IF NOT EXISTS player_prefs (
                            uuid      TEXT PRIMARY KEY,
                            enabled   INTEGER NOT NULL,
                            override  TEXT
                        )
                        """);
            }
        }
    }

    private void loadAll() {
        synchronized (dbLock) {
            try (Statement st = connection.createStatement();
                 ResultSet rs = st.executeQuery("SELECT uuid, enabled, override FROM player_prefs")) {
                while (rs.next()) {
                    try {
                        UUID uuid = UUID.fromString(rs.getString("uuid"));
                        boolean enabled = rs.getInt("enabled") != 0;
                        String override = rs.getString("override");
                        if (override != null && override.isBlank()) {
                            override = null;
                        }
                        cache.put(uuid, new PlayerPreferences(enabled, override));
                    } catch (IllegalArgumentException ex) {
                        logger.warning("[TranslateEra] Skipping row with invalid UUID.");
                    }
                }
            } catch (SQLException ex) {
                logger.log(Level.SEVERE, "[TranslateEra] Failed to load player preferences", ex);
            }
        }
        logger.info("[TranslateEra] Loaded " + cache.size() + " player preference(s).");
    }

    @Override
    public PlayerPreferences get(UUID uuid) {
        return cache.getOrDefault(uuid,
                defaultEnabled ? PlayerPreferences.DEFAULT_ON : PlayerPreferences.DEFAULT_OFF);
    }

    @Override
    public void put(UUID uuid, PlayerPreferences preferences) {
        cache.put(uuid, preferences);
        ioExecutor.execute(() -> upsert(uuid, preferences));
    }

    private void upsert(UUID uuid, PlayerPreferences prefs) {
        synchronized (dbLock) {
            try (PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO player_prefs(uuid, enabled, override) VALUES(?, ?, ?)
                    ON CONFLICT(uuid) DO UPDATE SET enabled = excluded.enabled, override = excluded.override
                    """)) {
                ps.setString(1, uuid.toString());
                ps.setInt(2, prefs.enabled() ? 1 : 0);
                ps.setString(3, prefs.override());
                ps.executeUpdate();
            } catch (SQLException ex) {
                logger.log(Level.SEVERE, "[TranslateEra] Failed to save preference for " + uuid, ex);
            }
        }
    }

    @Override
    public void close() {
        synchronized (dbLock) {
            try {
                if (!connection.isClosed()) {
                    connection.close();
                }
            } catch (SQLException ex) {
                logger.log(Level.WARNING, "[TranslateEra] Error closing SQLite connection", ex);
            }
        }
    }
}
