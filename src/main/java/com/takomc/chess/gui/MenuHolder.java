package com.takomc.chess.gui;

import com.takomc.chess.stats.LeaderboardCategory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class MenuHolder implements InventoryHolder {

    public enum MenuType {
        HUB,
        DUEL_SELECTOR,
        BOT_DIFFICULTY,
        LEADERBOARD,
        SPECTATE_SELECTOR
    }

    private final MenuType type;
    private final int page;
    private final LeaderboardCategory leaderboardCategory;
    private final Map<Integer, UUID> slotPlayerMap = new HashMap<>();
    private Inventory inventory;

    public MenuHolder(MenuType type) {
        this(type, 0, LeaderboardCategory.ELO);
    }

    public MenuHolder(MenuType type, int page) {
        this(type, page, LeaderboardCategory.ELO);
    }

    public MenuHolder(MenuType type, LeaderboardCategory category) {
        this(type, 0, category);
    }

    private MenuHolder(MenuType type, int page, LeaderboardCategory leaderboardCategory) {
        this.type = type;
        this.page = page;
        this.leaderboardCategory = leaderboardCategory;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public MenuType getType() {
        return type;
    }

    public int getPage() {
        return page;
    }

    public LeaderboardCategory getLeaderboardCategory() {
        return leaderboardCategory;
    }

    public void mapPlayerSlot(int slot, UUID targetUuid) {
        slotPlayerMap.put(slot, targetUuid);
    }

    public UUID getMappedPlayer(int slot) {
        return slotPlayerMap.get(slot);
    }
}
