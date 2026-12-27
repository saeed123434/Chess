package com.takomc.chess;

import com.takomc.chess.gui.ChessGuiListener;
import com.takomc.chess.gui.ChessMenuManager;
import com.takomc.chess.match.InventorySnapshotManager;
import com.takomc.chess.match.MatchManager;
import com.takomc.chess.stats.StatsRepository;
import com.takomc.chess.tabletop.TabletopManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.util.logging.Level;

public final class ChessPlugin extends JavaPlugin {

    private StatsRepository statsRepository;
    private InventorySnapshotManager snapshotManager;
    private TabletopManager tabletopManager;
    private ChessMenuManager menuManager;
    private MatchManager matchManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        File dbFile = new File(getDataFolder(), "data.db");
        int startingElo = getConfig().getInt("elo.starting-elo", 1000);
        try {
            this.statsRepository = new StatsRepository(dbFile, startingElo, getLogger());
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Failed to initialize SQLite database at " + dbFile.getAbsolutePath(), e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        this.snapshotManager = new InventorySnapshotManager(getDataFolder(), getLogger());
        this.tabletopManager = new TabletopManager();
        this.menuManager = new ChessMenuManager(this);
        this.matchManager = new MatchManager(this, snapshotManager, tabletopManager);

        for (Player online : Bukkit.getOnlinePlayers()) {
            snapshotManager.restoreFromDiskIfPresent(online);
            statsRepository.loadOrCreateAsync(online.getUniqueId(), online.getName());
        }

        ChessCommand cmdExecutor = new ChessCommand(this);
        PluginCommand chessCmd = getCommand("chess");
        if (chessCmd != null) {
            chessCmd.setExecutor(cmdExecutor);
            chessCmd.setTabCompleter(cmdExecutor);
        }

        Bukkit.getPluginManager().registerEvents(new ChessGuiListener(this), this);
        getLogger().info("Chess v" + getDescription().getVersion() + " enabled (3D Tabletop + 2D GUI + Live Spectate, SQLite: " + dbFile.getName() + ").");
    }

    @Override
    public void onDisable() {
        if (matchManager != null) {
            matchManager.shutdown();
        } else {
            if (tabletopManager != null) tabletopManager.despawnAll();
            if (snapshotManager != null) snapshotManager.restoreAllOnline();
        }
        if (statsRepository != null) {
            statsRepository.shutdown();
        }
        getLogger().info("Chess disabled cleanly — 3D boards removed, inventories restored, and database flushed.");
    }

    public StatsRepository getStatsRepository() {
        return statsRepository;
    }

    public ChessMenuManager getMenuManager() {
        return menuManager;
    }

    public MatchManager getMatchManager() {
        return matchManager;
    }
}
