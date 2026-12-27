package com.takomc.chess.stats;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class StatsRepository {

    private final File dbFile;
    private final int startingElo;
    private final Logger logger;
    private final ExecutorService dbExecutor;
    private final ConcurrentHashMap<UUID, PlayerStats> cache = new ConcurrentHashMap<>();
    private Connection connection;

    public StatsRepository(File dbFile, int startingElo, Logger logger) throws SQLException {
        this.dbFile = dbFile;
        this.startingElo = startingElo;
        this.logger = logger;
        this.dbExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Chess-SQLite-Worker");
            t.setDaemon(true);
            return t;
        });
        initDatabase();
    }

    private void initDatabase() throws SQLException {
        File parent = dbFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException ignored) {
            // DriverManager service loader fallback
        }
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("PRAGMA journal_mode=WAL;");
            stmt.execute("PRAGMA synchronous=NORMAL;");
            stmt.execute("PRAGMA busy_timeout=5000;");
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS chess_stats (
                        uuid TEXT PRIMARY KEY,
                        username TEXT NOT NULL,
                        elo INTEGER NOT NULL DEFAULT 1000,
                        wins INTEGER NOT NULL DEFAULT 0,
                        losses INTEGER NOT NULL DEFAULT 0,
                        draws INTEGER NOT NULL DEFAULT 0,
                        bot_wins INTEGER NOT NULL DEFAULT 0,
                        current_streak INTEGER NOT NULL DEFAULT 0,
                        best_streak INTEGER NOT NULL DEFAULT 0,
                        updated_at INTEGER NOT NULL
                    );
                    """);
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_chess_elo ON chess_stats(elo DESC);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_chess_best_streak ON chess_stats(best_streak DESC);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_chess_wins ON chess_stats(wins DESC);");
        }
    }

    public PlayerStats getCachedOrDefault(UUID uuid, String username) {
        return cache.compute(uuid, (id, existing) -> {
            if (existing == null) {
                return PlayerStats.fresh(id, username, startingElo);
            }
            if (username != null && !username.isBlank()) {
                existing.setUsername(username);
            }
            return existing;
        });
    }

    public CompletableFuture<PlayerStats> loadOrCreateAsync(UUID uuid, String username) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                PlayerStats loaded = selectOne(uuid);
                if (loaded == null) {
                    loaded = PlayerStats.fresh(uuid, username, startingElo);
                    upsert(loaded);
                } else if (username != null && !username.isBlank() && !username.equals(loaded.getUsername())) {
                    loaded.setUsername(username);
                    upsert(loaded);
                }
                cache.put(uuid, loaded);
                return loaded;
            } catch (SQLException e) {
                if (logger != null) {
                    logger.log(Level.WARNING, "Failed to load chess stats for " + uuid, e);
                }
                return getCachedOrDefault(uuid, username);
            }
        }, dbExecutor);
    }

    public CompletableFuture<Void> saveAsync(PlayerStats stats) {
        PlayerStats snapshot = stats.copy();
        cache.put(snapshot.getUuid(), stats);
        return CompletableFuture.runAsync(() -> {
            try {
                upsert(snapshot);
            } catch (SQLException e) {
                if (logger != null) {
                    logger.log(Level.WARNING, "Failed to save chess stats for " + snapshot.getUuid(), e);
                }
            }
        }, dbExecutor);
    }

    public CompletableFuture<List<PlayerStats>> fetchTopAsync(LeaderboardCategory category, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        return CompletableFuture.supplyAsync(() -> {
            List<PlayerStats> result = new ArrayList<>();
            String sql = "SELECT uuid, username, elo, wins, losses, draws, bot_wins, current_streak, best_streak "
                    + "FROM chess_stats ORDER BY " + category.getOrderBySql() + " LIMIT ?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, safeLimit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(mapRow(rs));
                    }
                }
            } catch (SQLException e) {
                if (logger != null) {
                    logger.log(Level.WARNING, "Failed to fetch chess leaderboard (" + category + ")", e);
                }
            }
            return result;
        }, dbExecutor);
    }

    private PlayerStats selectOne(UUID uuid) throws SQLException {
        String sql = "SELECT uuid, username, elo, wins, losses, draws, bot_wins, current_streak, best_streak "
                + "FROM chess_stats WHERE uuid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    private void upsert(PlayerStats s) throws SQLException {
        String sql = """
                INSERT INTO chess_stats (uuid, username, elo, wins, losses, draws, bot_wins, current_streak, best_streak, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET
                    username = excluded.username,
                    elo = excluded.elo,
                    wins = excluded.wins,
                    losses = excluded.losses,
                    draws = excluded.draws,
                    bot_wins = excluded.bot_wins,
                    current_streak = excluded.current_streak,
                    best_streak = excluded.best_streak,
                    updated_at = excluded.updated_at;
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, s.getUuid().toString());
            ps.setString(2, s.getUsername());
            ps.setInt(3, s.getElo());
            ps.setInt(4, s.getWins());
            ps.setInt(5, s.getLosses());
            ps.setInt(6, s.getDraws());
            ps.setInt(7, s.getBotWins());
            ps.setInt(8, s.getCurrentStreak());
            ps.setInt(9, s.getBestStreak());
            ps.setLong(10, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    private PlayerStats mapRow(ResultSet rs) throws SQLException {
        return new PlayerStats(
                UUID.fromString(rs.getString("uuid")),
                rs.getString("username"),
                rs.getInt("elo"),
                rs.getInt("wins"),
                rs.getInt("losses"),
                rs.getInt("draws"),
                rs.getInt("bot_wins"),
                rs.getInt("current_streak"),
                rs.getInt("best_streak")
        );
    }

    public void shutdown() {
        dbExecutor.shutdown();
        try {
            dbExecutor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException e) {
                if (logger != null) {
                    logger.log(Level.WARNING, "Failed to close Chess SQLite connection", e);
                }
            }
        }
    }
}
