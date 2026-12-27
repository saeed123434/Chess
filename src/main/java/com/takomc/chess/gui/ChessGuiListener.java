package com.takomc.chess.gui;

import com.takomc.chess.ChessPlugin;
import com.takomc.chess.ai.BotDifficulty;
import com.takomc.chess.match.BoardMode;
import com.takomc.chess.match.ChessMatch;
import com.takomc.chess.stats.LeaderboardCategory;
import com.takomc.chess.tabletop.TabletopManager;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.spigotmc.event.entity.EntityDismountEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ChessGuiListener implements Listener {

    private final ChessPlugin plugin;
    private final Map<UUID, Long> lastTabletopClickMs = new HashMap<>();

    public ChessGuiListener(ChessPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        InventoryHolder topHolder = event.getView().getTopInventory().getHolder();
        if (topHolder instanceof MenuHolder menuHolder) {
            event.setCancelled(true);
            if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
                return;
            }
            handleMenuClick(player, menuHolder, event.getRawSlot());
            return;
        }

        if (topHolder instanceof BoardHolder boardHolder) {
            event.setCancelled(true);
            if (boardHolder.isSpectator()) {
                plugin.getMatchManager().handleSpectatorBoardClick(player, boardHolder, event.getRawSlot());
                return;
            }
            ChessMatch match = plugin.getMatchManager().getMatchById(boardHolder.getMatchId());
            if (match == null || match.isEnded()) {
                player.closeInventory();
                return;
            }
            plugin.getMatchManager().handleBoardClick(player, match, event.getRawSlot());
            return;
        }

        if (plugin.getMatchManager().getSnapshotManager().isCaptured(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        InventoryHolder topHolder = event.getView().getTopInventory().getHolder();
        if (topHolder instanceof MenuHolder || topHolder instanceof BoardHolder
                || plugin.getMatchManager().getSnapshotManager().isCaptured(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (event.getInventory().getHolder() instanceof BoardHolder holder) {
            plugin.getMatchManager().handleBoardClose(player, holder);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTabletopInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        boolean isLeft = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        boolean isRight = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        if (!isLeft && !isRight) return;
        if (isRight && event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        TabletopManager tabletop = plugin.getMatchManager().getTabletopManager();
        if (!tabletop.hasBoard(player.getUniqueId())) return;

        int sq = tabletop.raycastClickedSquare(player);
        boolean seatedOnChess = player.getVehicle() != null && tabletop.isChessSeatEntity(player.getVehicle().getUniqueId());
        if (sq < 0 && !seatedOnChess) {
            return;
        }

        event.setCancelled(true);
        if (isDebounced(player.getUniqueId())) return;
        plugin.getMatchManager().handleTabletopSquareClick(player, sq);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSeatDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        TabletopManager tabletop = plugin.getMatchManager().getTabletopManager();
        if (!tabletop.isChessSeatEntity(event.getDismounted().getUniqueId())) return;
        if (tabletop.isDismountSuppressed(player.getUniqueId())) return;

        Bukkit.getScheduler().runTask(plugin, () -> tabletop.handleManualDismount(player));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamagedWhileSeated(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        TabletopManager tabletop = plugin.getMatchManager().getTabletopManager();
        if (player.getVehicle() != null && tabletop.isChessSeatEntity(player.getVehicle().getUniqueId())) {
            Bukkit.getScheduler().runTask(plugin, () -> tabletop.handleManualDismount(player));
        }
    }

    private boolean isDebounced(UUID uuid) {
        long now = System.currentTimeMillis();
        Long last = lastTabletopClickMs.get(uuid);
        if (last != null && (now - last) < 120L) {
            return true;
        }
        lastTabletopClickMs.put(uuid, now);
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.getMatchManager().getSnapshotManager().isCaptured(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        if (plugin.getMatchManager().getSnapshotManager().isCaptured(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player
                && plugin.getMatchManager().getSnapshotManager().isCaptured(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (plugin.getMatchManager().getSnapshotManager().isCaptured(player.getUniqueId())
                || plugin.getMatchManager().isInMatch(player.getUniqueId())
                || plugin.getMatchManager().isSpectating(player.getUniqueId())) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            plugin.getMatchManager().handlePlayerDeathInMatch(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getMatchManager().handlePlayerJoin(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastTabletopClickMs.remove(event.getPlayer().getUniqueId());
        plugin.getMatchManager().handlePlayerQuit(event.getPlayer());
    }

    private void handleMenuClick(Player player, MenuHolder holder, int slot) {
        switch (holder.getType()) {
            case HUB -> handleHubClick(player, slot);
            case DUEL_SELECTOR -> handleDuelSelectorClick(player, holder, slot);
            case BOT_DIFFICULTY -> handleBotDifficultyClick(player, slot);
            case LEADERBOARD -> handleLeaderboardClick(player, holder, slot);
            case SPECTATE_SELECTOR -> handleSpectateSelectorClick(player, holder, slot);
        }
    }

    private void handleHubClick(Player player, int slot) {
        switch (slot) {
            case 10 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                plugin.getMenuManager().openDuelSelector(player, 0);
            }
            case 11 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                plugin.getMenuManager().openBotDifficulty(player);
            }
            case 13 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                plugin.getMenuManager().openSpectateSelector(player, 0);
            }
            case 15 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.0f);
                plugin.getMenuManager().openHub(player);
            }
            case 16 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
                plugin.getMenuManager().openLeaderboard(player, LeaderboardCategory.ELO);
            }
            case 21 -> {
                BoardMode next = plugin.getMatchManager().togglePreferredBoardMode(player.getUniqueId());
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1.4f);
                player.sendMessage(TextUtil.prefixed("<#38BDF8>Board Style set to <#22C55E><bold>" + next.getDisplayName() + "</bold></#22C55E>."));
                plugin.getMenuManager().openHub(player);
            }
            case 23 -> {
                BoardTheme nextTheme = plugin.getMatchManager().cyclePreferredTheme(player.getUniqueId());
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.3f);
                player.sendMessage(TextUtil.prefixed("<#94A3B8>Board Theme set to " + nextTheme.getAccentTag() + "<bold>" + nextTheme.getDisplayName() + "</bold>."));
                plugin.getMenuManager().openHub(player);
            }
            default -> {
            }
        }
    }

    private void handleDuelSelectorClick(Player player, MenuHolder holder, int slot) {
        if (slot == 45) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.9f);
            plugin.getMenuManager().openHub(player);
            return;
        }
        if (slot == 48 && holder.getPage() > 0) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.1f);
            plugin.getMenuManager().openDuelSelector(player, holder.getPage() - 1);
            return;
        }
        if (slot == 50) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.1f);
            plugin.getMenuManager().openDuelSelector(player, holder.getPage() + 1);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }

        UUID targetUuid = holder.getMappedPlayer(slot);
        if (targetUuid != null) {
            Player target = Bukkit.getPlayer(targetUuid);
            player.closeInventory();
            if (target == null || !target.isOnline()) {
                player.sendMessage(TextUtil.prefixed("<#EF4444>That player is no longer online.</#EF4444>"));
                return;
            }
            plugin.getMatchManager().sendDuelInvite(player, target);
        }
    }

    private void handleSpectateSelectorClick(Player player, MenuHolder holder, int slot) {
        if (slot == 45) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.9f);
            plugin.getMenuManager().openHub(player);
            return;
        }
        if (slot == 48 && holder.getPage() > 0) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.1f);
            plugin.getMenuManager().openSpectateSelector(player, holder.getPage() - 1);
            return;
        }
        if (slot == 50) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.1f);
            plugin.getMenuManager().openSpectateSelector(player, holder.getPage() + 1);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }

        UUID matchId = holder.getMappedPlayer(slot);
        if (matchId != null) {
            plugin.getMatchManager().startSpectating(player, matchId);
        }
    }

    private void handleBotDifficultyClick(Player player, int slot) {
        BotDifficulty chosen = switch (slot) {
            case 10 -> BotDifficulty.EASY;
            case 12 -> BotDifficulty.MEDIUM;
            case 14 -> BotDifficulty.HARD;
            case 16 -> BotDifficulty.MASTER;
            default -> null;
        };
        if (chosen != null) {
            plugin.getMatchManager().startBotMatch(player, chosen);
            return;
        }
        if (slot == 22) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.9f);
            plugin.getMenuManager().openHub(player);
        }
    }

    private void handleLeaderboardClick(Player player, MenuHolder holder, int slot) {
        if (slot == 45) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.9f);
            plugin.getMenuManager().openHub(player);
        } else if (slot == 49) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
            plugin.getMenuManager().openLeaderboard(player, holder.getLeaderboardCategory().next());
        } else if (slot == 53) {
            player.closeInventory();
        }
    }
}
