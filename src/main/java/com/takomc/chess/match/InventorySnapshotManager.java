package com.takomc.chess.match;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class InventorySnapshotManager {

    private final File backupDir;
    private final Logger logger;
    private final Map<UUID, SavedInventory> snapshots = new HashMap<>();

    public InventorySnapshotManager(File dataFolder, Logger logger) {
        this.backupDir = new File(dataFolder, "inventory-backups");
        this.logger = logger;
        if (!backupDir.exists()) {
            backupDir.mkdirs();
        }
    }

    public boolean isCaptured(UUID uuid) {
        return snapshots.containsKey(uuid);
    }

    public void captureAndClearForBoard(Player player) {
        UUID uuid = player.getUniqueId();
        if (snapshots.containsKey(uuid)) {
            return; // Guard against double-capture overwriting real inventory with board items
        }

        PlayerInventory inv = player.getInventory();
        ItemStack cursor = player.getItemOnCursor();
        ItemStack cursorCopy = (cursor == null || cursor.getType().isAir()) ? null : cursor.clone();
        player.setItemOnCursor(null);

        ItemStack[] storage = cloneArray(inv.getStorageContents());
        ItemStack[] armor = cloneArray(inv.getArmorContents());
        ItemStack offHand = inv.getItemInOffHand() == null ? null : inv.getItemInOffHand().clone();
        int heldSlot = inv.getHeldItemSlot();

        SavedInventory saved = new SavedInventory(storage, armor, offHand, cursorCopy, heldSlot);
        snapshots.put(uuid, saved);
        writeBackupToDisk(uuid, saved);

        // Only clear main storage rows 1-3 (slots 9..35); keep player's real hotbar (0..8) untouched!
        ItemStack[] boardStorage = cloneArray(storage);
        for (int i = 9; i < Math.min(36, boardStorage.length); i++) {
            boardStorage[i] = null;
        }
        inv.setStorageContents(boardStorage);
        player.updateInventory();
    }

    public void restore(Player player) {
        UUID uuid = player.getUniqueId();
        SavedInventory saved = snapshots.remove(uuid);
        if (saved == null) {
            return;
        }
        applySnapshot(player, saved);
        deleteDiskBackup(uuid);
    }

    public void restoreFromDiskIfPresent(Player player) {
        UUID uuid = player.getUniqueId();
        if (snapshots.containsKey(uuid)) {
            return;
        }
        File file = backupFile(uuid);
        if (!file.exists()) {
            return;
        }
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            ItemStack[] storage = readItemArray(yaml, "storage", 36);
            ItemStack[] armor = readItemArray(yaml, "armor", 4);
            ItemStack offHand = yaml.getItemStack("offhand");
            ItemStack cursor = yaml.getItemStack("cursor");
            int heldSlot = yaml.getInt("held-slot", 0);
            SavedInventory recovered = new SavedInventory(storage, armor, offHand, cursor, heldSlot);
            applySnapshot(player, recovered);
            deleteDiskBackup(uuid);
            if (logger != null) {
                logger.info("Recovered crash-backed-up inventory for " + player.getName());
            }
        } catch (Exception e) {
            if (logger != null) {
                logger.log(Level.WARNING, "Failed to recover inventory backup for " + uuid, e);
            }
        }
    }

    public void restoreAllOnline() {
        List<UUID> uuids = new ArrayList<>(snapshots.keySet());
        for (UUID uuid : uuids) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                restore(player);
            }
        }
    }

    private void applySnapshot(Player player, SavedInventory saved) {
        PlayerInventory inv = player.getInventory();
        player.setItemOnCursor(null);
        inv.setStorageContents(cloneArray(saved.storage));
        inv.setArmorContents(cloneArray(saved.armor));
        inv.setItemInOffHand(saved.offHand == null ? null : saved.offHand.clone());
        int slot = Math.max(0, Math.min(8, saved.heldSlot));
        inv.setHeldItemSlot(slot);
        if (saved.cursor != null && !saved.cursor.getType().isAir()) {
            Map<Integer, ItemStack> overflow = inv.addItem(saved.cursor.clone());
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
        player.updateInventory();
    }

    private void writeBackupToDisk(UUID uuid, SavedInventory saved) {
        if (!backupDir.exists()) {
            backupDir.mkdirs();
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("storage", saved.storage);
        yaml.set("armor", saved.armor);
        yaml.set("offhand", saved.offHand);
        yaml.set("cursor", saved.cursor);
        yaml.set("held-slot", saved.heldSlot);
        try {
            yaml.save(backupFile(uuid));
        } catch (IOException e) {
            if (logger != null) {
                logger.log(Level.WARNING, "Failed to write inventory backup for " + uuid, e);
            }
        }
    }

    private void deleteDiskBackup(UUID uuid) {
        File file = backupFile(uuid);
        if (file.exists()) {
            file.delete();
        }
    }

    private File backupFile(UUID uuid) {
        return new File(backupDir, uuid.toString() + ".yml");
    }

    private static ItemStack[] cloneArray(ItemStack[] source) {
        if (source == null) {
            return new ItemStack[0];
        }
        ItemStack[] copy = new ItemStack[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i] == null ? null : source[i].clone();
        }
        return copy;
    }

    private static ItemStack[] readItemArray(YamlConfiguration yaml, String key, int expectedLen) {
        List<?> raw = yaml.getList(key);
        ItemStack[] arr = new ItemStack[expectedLen];
        if (raw != null) {
            for (int i = 0; i < Math.min(raw.size(), expectedLen); i++) {
                if (raw.get(i) instanceof ItemStack item) {
                    arr[i] = item;
                }
            }
        }
        return arr;
    }

    private record SavedInventory(
            ItemStack[] storage,
            ItemStack[] armor,
            ItemStack offHand,
            ItemStack cursor,
            int heldSlot
    ) {
    }
}
