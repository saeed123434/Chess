package com.takomc.chess.match;

import com.takomc.chess.ChessPlugin;
import com.takomc.chess.ai.BotDifficulty;
import com.takomc.chess.ai.ChessBotEngine;
import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.GameStatus;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.MoveGenerator;
import com.takomc.chess.engine.Piece;
import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.engine.PieceType;
import com.takomc.chess.gui.BoardHolder;
import com.takomc.chess.gui.BoardTheme;
import com.takomc.chess.gui.BoardViewMapper;
import com.takomc.chess.gui.TextUtil;
import com.takomc.chess.stats.EloCalculator;
import com.takomc.chess.stats.PlayerStats;
import com.takomc.chess.tabletop.TabletopManager;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;

public final class MatchManager {

    public record DuelInvite(UUID challengerUuid, String challengerName, UUID targetUuid, long expiresAtMs) {
        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAtMs;
        }
    }

    private final ChessPlugin plugin;
    private final InventorySnapshotManager snapshotManager;
    private final TabletopManager tabletopManager;
    private final ExecutorService botExecutor;
    private final Map<UUID, ChessMatch> matchesById = new HashMap<>();
    private final Map<UUID, ChessMatch> activeMatchByPlayer = new HashMap<>();
    private final Map<UUID, UUID> spectatingMatchByPlayer = new HashMap<>();
    private final Map<UUID, BoardMode> preferredBoardMode = new HashMap<>();
    private final Map<UUID, BoardTheme> preferredThemes = new HashMap<>();
    private final Map<UUID, Map<UUID, DuelInvite>> pendingInvitesByTarget = new HashMap<>();
    private final Set<UUID> suppressedCloseEvents = new HashSet<>();
    private BukkitTask secondTickerTask;
    private BukkitTask hoverTickerTask;

    public MatchManager(ChessPlugin plugin, InventorySnapshotManager snapshotManager, TabletopManager tabletopManager) {
        this.plugin = plugin;
        this.snapshotManager = snapshotManager;
        this.tabletopManager = tabletopManager;
        this.botExecutor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "Chess-Bot-AI");
            t.setDaemon(true);
            return t;
        });
        startSecondTicker();
        startHoverTicker();
    }

    private void startSecondTicker() {
        this.secondTickerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickMatchesPerSecond, 20L, 20L);
    }

    private void startHoverTicker() {
        this.hoverTickerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int turnLimit = plugin.getConfig().getInt("match.turn-time-seconds", 60);
            tabletopManager.tickHoverAll(this, turnLimit);
        }, 2L, 2L);
    }

    public String buildBoardHeaderTitle(ChessMatch match) {
        String whiteName = plugin.getMenuManager().resolveSideName(match, PieceColor.WHITE);
        String blackName = plugin.getMenuManager().resolveSideName(match, PieceColor.BLACK);
        return whiteName + " vs " + blackName;
    }

    private void tickMatchesPerSecond() {
        pruneExpiredInvites();
        int turnLimit = plugin.getConfig().getInt("match.turn-time-seconds", 60);
        List<ChessMatch> current = new ArrayList<>(matchesById.values());
        for (ChessMatch match : current) {
            if (match.isEnded()) continue;
            if (turnLimit > 0 && !match.isBotThinking()) {
                int remaining = match.getTurnTimeRemaining() - 1;
                match.setTurnTimeRemaining(Math.max(0, remaining));
                refreshAllViews(match);
                if (remaining <= 0) {
                    PieceColor timedOutSide = match.getBoard().getSideToMove();
                    PieceColor winner = timedOutSide.opposite();
                    endMatch(match, winner, false, "Time Expired (" + timedOutSide.displayName() + " ran out of time)");
                }
            } else {
                refreshTabletopViews(match);
            }
        }
    }

    public boolean isInMatch(UUID uuid) {
        return activeMatchByPlayer.containsKey(uuid);
    }

    public boolean isSpectating(UUID uuid) {
        return spectatingMatchByPlayer.containsKey(uuid);
    }

    public ChessMatch getMatch(UUID playerUuid) {
        return activeMatchByPlayer.get(playerUuid);
    }

    public ChessMatch getMatchById(UUID matchId) {
        return matchesById.get(matchId);
    }

    public List<ChessMatch> getActiveMatches() {
        List<ChessMatch> list = new ArrayList<>();
        for (ChessMatch m : matchesById.values()) {
            if (!m.isEnded()) list.add(m);
        }
        return list;
    }

    public List<String> getActivePlayerNames() {
        List<String> names = new ArrayList<>();
        for (UUID uuid : activeMatchByPlayer.keySet()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) {
                names.add(p.getName());
            }
        }
        return names;
    }

    public InventorySnapshotManager getSnapshotManager() {
        return snapshotManager;
    }

    public TabletopManager getTabletopManager() {
        return tabletopManager;
    }

    public BoardMode getPreferredBoardMode(UUID uuid) {
        BoardMode def = BoardMode.fromConfig(plugin.getConfig().getString("match.default-board-mode", "3d"));
        return preferredBoardMode.getOrDefault(uuid, def);
    }

    public BoardMode togglePreferredBoardMode(UUID uuid) {
        BoardMode next = getPreferredBoardMode(uuid).toggle();
        preferredBoardMode.put(uuid, next);
        return next;
    }

    public BoardTheme getPreferredTheme(UUID uuid) {
        return preferredThemes.getOrDefault(uuid, BoardTheme.EMERALD);
    }

    public BoardTheme cyclePreferredTheme(UUID uuid) {
        BoardTheme next = getPreferredTheme(uuid).next();
        preferredThemes.put(uuid, next);
        return next;
    }

    public List<String> getPendingChallengerNames(UUID targetUuid) {
        pruneExpiredInvites();
        Map<UUID, DuelInvite> map = pendingInvitesByTarget.get(targetUuid);
        if (map == null || map.isEmpty()) return List.of();
        List<String> names = new ArrayList<>();
        for (DuelInvite inv : map.values()) {
            names.add(inv.challengerName());
        }
        return names;
    }

    public void sendDuelInvite(Player challenger, Player target) {
        if (challenger.getUniqueId().equals(target.getUniqueId())) {
            challenger.sendMessage(TextUtil.prefixed("<#EF4444>You cannot duel yourself.</#EF4444>"));
            return;
        }
        if (isInMatch(challenger.getUniqueId())) {
            challenger.sendMessage(TextUtil.prefixed("<#EF4444>You are already in an active chess match.</#EF4444>"));
            return;
        }
        if (isInMatch(target.getUniqueId())) {
            challenger.sendMessage(TextUtil.prefixed("<#EF4444>" + TextUtil.escapeMiniMessage(target.getName()) + " is already in a chess match.</#EF4444>"));
            return;
        }

        int expireSec = Math.max(10, plugin.getConfig().getInt("match.duel-invite-expire-seconds", 60));
        DuelInvite invite = new DuelInvite(
                challenger.getUniqueId(),
                challenger.getName(),
                target.getUniqueId(),
                System.currentTimeMillis() + expireSec * 1000L
        );
        pendingInvitesByTarget
                .computeIfAbsent(target.getUniqueId(), k -> new HashMap<>())
                .put(challenger.getUniqueId(), invite);

        PlayerStats cStats = plugin.getStatsRepository().getCachedOrDefault(challenger.getUniqueId(), challenger.getName());
        challenger.sendMessage(TextUtil.prefixed(
                "<#94A3B8>Sent a Chess duel invite to <#F8FAFC>" + TextUtil.escapeMiniMessage(target.getName())
                        + "<#94A3B8> (expires in <#F59E0B>" + expireSec + "s<#94A3B8>)."
        ));

        String escName = TextUtil.escapeMiniMessage(challenger.getName());
        target.sendMessage(TextUtil.prefixed(
                "<#F8FAFC><bold>" + escName + "</bold> <#64748B>(" + cStats.getElo() + " Elo) "
                        + "<#94A3B8>challenged you to Chess! "
                        + "<click:run_command:'/chess accept " + challenger.getName() + "'>"
                        + "<hover:show_text:'<#22C55E>Click to accept duel'>"
                        + "<#22C55E><bold>[Accept]</bold></#22C55E></hover></click> "
                        + "<click:run_command:'/chess deny " + challenger.getName() + "'>"
                        + "<hover:show_text:'<#EF4444>Click to deny duel'>"
                        + "<#EF4444><bold>[Deny]</bold></#EF4444></hover></click>"
        ));
        target.playSound(target.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
    }

    public void acceptDuel(Player target, String challengerName) {
        pruneExpiredInvites();
        DuelInvite invite = findInvite(target.getUniqueId(), challengerName);
        if (invite == null) {
            target.sendMessage(TextUtil.prefixed("<#EF4444>No pending duel invite from that player (or it expired).</#EF4444>"));
            return;
        }
        removeInvite(target.getUniqueId(), invite.challengerUuid());

        Player challenger = Bukkit.getPlayer(invite.challengerUuid());
        if (challenger == null || !challenger.isOnline()) {
            target.sendMessage(TextUtil.prefixed("<#EF4444>That player is no longer online.</#EF4444>"));
            return;
        }
        if (isInMatch(target.getUniqueId()) || isInMatch(challenger.getUniqueId())) {
            target.sendMessage(TextUtil.prefixed("<#EF4444>One of you is already in an active match.</#EF4444>"));
            return;
        }

        stopSpectating(target);
        stopSpectating(challenger);

        boolean challengerIsWhite = ThreadLocalRandom.current().nextBoolean();
        Player white = challengerIsWhite ? challenger : target;
        Player black = challengerIsWhite ? target : challenger;
        startPvpMatch(white, black);
    }

    public void denyDuel(Player target, String challengerName) {
        pruneExpiredInvites();
        DuelInvite invite = findInvite(target.getUniqueId(), challengerName);
        if (invite == null) {
            target.sendMessage(TextUtil.prefixed("<#EF4444>No pending duel invite from that player.</#EF4444>"));
            return;
        }
        removeInvite(target.getUniqueId(), invite.challengerUuid());
        target.sendMessage(TextUtil.prefixed("<#94A3B8>Declined Chess duel from <#F8FAFC>" + TextUtil.escapeMiniMessage(invite.challengerName()) + "<#94A3B8>."));
        Player challenger = Bukkit.getPlayer(invite.challengerUuid());
        if (challenger != null && challenger.isOnline()) {
            challenger.sendMessage(TextUtil.prefixed("<#EF4444>" + TextUtil.escapeMiniMessage(target.getName()) + " declined your Chess duel.</#EF4444>"));
        }
    }

    public void startPvpMatch(Player white, Player black) {
        int turnTime = plugin.getConfig().getInt("match.turn-time-seconds", 60);
        ChessMatch match = ChessMatch.pvp(white.getUniqueId(), black.getUniqueId(), turnTime);
        matchesById.put(match.getMatchId(), match);
        activeMatchByPlayer.put(white.getUniqueId(), match);
        activeMatchByPlayer.put(black.getUniqueId(), match);

        white.sendMessage(TextUtil.prefixed("<#22C55E>Match started! <#94A3B8>You play <#F8FAFC><bold>White</bold> <#94A3B8>vs <#38BDF8>" + TextUtil.escapeMiniMessage(black.getName()) + "<#94A3B8>."));
        black.sendMessage(TextUtil.prefixed("<#22C55E>Match started! <#94A3B8>You play <#CBD5E1><bold>Black</bold> <#94A3B8>vs <#38BDF8>" + TextUtil.escapeMiniMessage(white.getName()) + "<#94A3B8>."));

        boolean both3d = getPreferredBoardMode(white.getUniqueId()) == BoardMode.TABLETOP_3D
                && getPreferredBoardMode(black.getUniqueId()) == BoardMode.TABLETOP_3D;
        if (both3d && tabletopManager.canShareBoard(white, black)) {
            openShared3dBoard(match, white, black);
        } else {
            presentBoardToPlayer(match, white);
            presentBoardToPlayer(match, black);
        }
        white.playSound(white.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.1f);
        black.playSound(black.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.1f);
    }

    public void startBotMatch(Player human, BotDifficulty difficulty) {
        if (isInMatch(human.getUniqueId())) {
            human.sendMessage(TextUtil.prefixed("<#EF4444>You are already in an active chess match.</#EF4444>"));
            return;
        }
        stopSpectating(human);
        int turnTime = plugin.getConfig().getInt("match.turn-time-seconds", 60);
        ChessMatch match = ChessMatch.vsBot(human.getUniqueId(), PieceColor.WHITE, difficulty, turnTime);
        matchesById.put(match.getMatchId(), match);
        activeMatchByPlayer.put(human.getUniqueId(), match);

        human.sendMessage(TextUtil.prefixed(
                "<#22C55E>Bot Match started! <#94A3B8>You play <#F8FAFC><bold>White</bold> <#94A3B8>vs "
                        + difficulty.getColorTag() + "<bold>" + difficulty.getDisplayName() + " Bot</bold> <#64748B>(" + difficulty.getElo() + " Elo)"
        ));

        presentBoardToPlayer(match, human);
        human.playSound(human.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.1f);
    }

    public void presentBoardToPlayer(ChessMatch match, Player player) {
        if (getPreferredBoardMode(player.getUniqueId()) == BoardMode.TABLETOP_3D) {
            open3dBoardForPlayer(match, player);
        } else {
            open2dBoardForPlayer(match, player);
        }
    }

    private void openShared3dBoard(ChessMatch match, Player white, Player black) {
        for (Player p : new Player[]{white, black}) {
            UUID uid = p.getUniqueId();
            match.cancelCloseGraceTask(uid);
            match.cancelDisconnectTask(uid);
            suppressedCloseEvents.add(uid);
            try {
                p.closeInventory();
                snapshotManager.restore(p);
            } finally {
                suppressedCloseEvents.remove(uid);
            }
        }
        int turnLimit = plugin.getConfig().getInt("match.turn-time-seconds", 60);
        BoardTheme theme = getPreferredTheme(white.getUniqueId());
        tabletopManager.spawnSharedBoard(match, white, black, theme, buildBoardHeaderTitle(match), turnLimit);
        sendTabletopControlBar(white, match);
        sendTabletopControlBar(black, match);
    }

    public void open3dBoardForPlayer(ChessMatch match, Player player) {
        if (match == null || match.isEnded() || player == null || !player.isOnline()) return;
        UUID uuid = player.getUniqueId();
        match.cancelCloseGraceTask(uuid);
        match.cancelDisconnectTask(uuid);

        suppressedCloseEvents.add(uuid);
        try {
            player.closeInventory();
            snapshotManager.restore(player);
        } finally {
            suppressedCloseEvents.remove(uuid);
        }

        int turnLimit = plugin.getConfig().getInt("match.turn-time-seconds", 60);
        BoardTheme theme = getPreferredTheme(uuid);
        tabletopManager.spawnSoloBoard(match, player, theme, buildBoardHeaderTitle(match), turnLimit);
        sendTabletopControlBar(player, match);
    }

    public void open2dBoardForPlayer(ChessMatch match, Player player) {
        if (match == null || match.isEnded() || player == null || !player.isOnline()) return;
        UUID uuid = player.getUniqueId();
        match.cancelCloseGraceTask(uuid);
        match.cancelDisconnectTask(uuid);
        tabletopManager.despawnForPlayer(uuid, true);

        suppressedCloseEvents.add(uuid);
        try {
            snapshotManager.captureAndClearForBoard(player);
            Inventory top = match.getTopInventory(uuid);
            if (top == null) {
                top = plugin.getMenuManager().createBoardTopInventory(match, player);
            }
            player.openInventory(top);
            plugin.getMenuManager().renderBoard(match, player);
        } finally {
            suppressedCloseEvents.remove(uuid);
        }
    }

    public void switchBoardModeMidMatch(Player player) {
        ChessMatch match = getMatch(player.getUniqueId());
        BoardMode next = togglePreferredBoardMode(player.getUniqueId());
        if (match == null || match.isEnded()) {
            player.sendMessage(TextUtil.prefixed("<#38BDF8>Board style set to <#22C55E><bold>" + next.getDisplayName() + "</bold></#22C55E>."));
            return;
        }
        presentBoardToPlayer(match, player);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
    }

    public boolean recenter3dBoard(Player player) {
        ChessMatch match = getMatch(player.getUniqueId());
        if (match == null || match.isEnded()) {
            return false;
        }
        preferredBoardMode.put(player.getUniqueId(), BoardMode.TABLETOP_3D);
        open3dBoardForPlayer(match, player);
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.4f);
        return true;
    }

    public boolean resumeMatch(Player player) {
        ChessMatch match = getMatch(player.getUniqueId());
        if (match == null || match.isEnded()) {
            return false;
        }
        presentBoardToPlayer(match, player);
        return true;
    }

    // =========================================================================
    // Spectating
    // =========================================================================

    public void startSpectating(Player spectator, UUID matchId) {
        ChessMatch match = matchesById.get(matchId);
        if (match == null || match.isEnded()) {
            spectator.sendMessage(TextUtil.prefixed("<#EF4444>That match is no longer active.</#EF4444>"));
            return;
        }
        if (isInMatch(spectator.getUniqueId())) {
            spectator.sendMessage(TextUtil.prefixed("<#EF4444>You cannot spectate while playing in a match.</#EF4444>"));
            return;
        }
        stopSpectating(spectator);

        UUID specId = spectator.getUniqueId();
        suppressedCloseEvents.add(specId);
        try {
            snapshotManager.captureAndClearForBoard(spectator);
            Inventory top = plugin.getMenuManager().createSpectatorTopInventory(match, spectator, PieceColor.WHITE);
            match.addSpectator(specId, top, PieceColor.WHITE);
            spectatingMatchByPlayer.put(specId, match.getMatchId());
            spectator.openInventory(top);
            plugin.getMenuManager().renderSpectatorBoard(match, spectator);
        } finally {
            suppressedCloseEvents.remove(specId);
        }
        refreshAllViews(match);
        spectator.playSound(spectator.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
    }

    public void startSpectatingPlayer(Player spectator, Player target) {
        ChessMatch match = getMatch(target.getUniqueId());
        if (match == null || match.isEnded()) {
            spectator.sendMessage(TextUtil.prefixed("<#EF4444>" + TextUtil.escapeMiniMessage(target.getName()) + " is not currently in a Chess match.</#EF4444>"));
            return;
        }
        startSpectating(spectator, match.getMatchId());
    }

    public void stopSpectating(Player spectator) {
        if (spectator == null) return;
        UUID specId = spectator.getUniqueId();
        UUID matchId = spectatingMatchByPlayer.remove(specId);
        if (matchId == null) return;

        ChessMatch match = matchesById.get(matchId);
        if (match != null) {
            match.removeSpectator(specId);
            refreshAllViews(match);
        }

        suppressedCloseEvents.add(specId);
        try {
            if (spectator.isOnline()
                    && spectator.getOpenInventory().getTopInventory().getHolder() instanceof BoardHolder bh
                    && bh.isSpectator()) {
                spectator.closeInventory();
            }
            snapshotManager.restore(spectator);
        } finally {
            suppressedCloseEvents.remove(specId);
        }
    }

    public void handleSpectatorBoardClick(Player spectator, BoardHolder holder, int rawSlot) {
        ChessMatch match = matchesById.get(holder.getMatchId());
        if (match == null || match.isEnded()) {
            stopSpectating(spectator);
            return;
        }
        if (rawSlot == BoardViewMapper.CONTROL_DRAW) { // Flip perspective
            match.flipSpectatorPerspective(spectator.getUniqueId());
            holder.flipSpectatorPerspective();
            spectator.playSound(spectator.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
            plugin.getMenuManager().renderSpectatorBoard(match, spectator);
        } else if (rawSlot == BoardViewMapper.CONTROL_RESIGN) { // Stop spectating
            spectator.playSound(spectator.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.9f);
            stopSpectating(spectator);
        }
    }

    // =========================================================================
    // Board Clicks (2D GUI + 3D Tabletop share the exact same square logic!)
    // =========================================================================

    public void handleBoardClick(Player player, ChessMatch match, int rawSlot) {
        if (match == null || match.isEnded()) return;
        UUID uuid = player.getUniqueId();
        PieceColor myColor = match.getColorOf(uuid);
        if (myColor == null) return;

        if (rawSlot == BoardViewMapper.CONTROL_RESIGN) {
            handleResignClick(player, match);
            return;
        }
        if (rawSlot == BoardViewMapper.CONTROL_DRAW) {
            handleDrawClick(player, match);
            return;
        }
        if (rawSlot == BoardViewMapper.CONTROL_SWITCH_3D && match.getPendingPromotion(uuid) == null) {
            preferredBoardMode.put(uuid, BoardMode.TABLETOP_3D);
            open3dBoardForPlayer(match, player);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
            return;
        }

        if (match.isResignConfirmed(uuid)) {
            match.clearResignConfirm(uuid);
        }

        if (match.getBoard().getSideToMove() != myColor || match.isBotThinking()) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.7f);
            return;
        }

        // Inline 2D Pawn Promotion selection (Row 3: raw slots 74..77)
        ChessMatch.PendingPromotion pending = match.getPendingPromotion(uuid);
        if (pending != null) {
            PieceType chosen = BoardViewMapper.promotionTypeForRawSlot(rawSlot);
            if (chosen != null) {
                completePromotion(player, match, chosen);
                return;
            }
            match.setPendingPromotion(uuid, null);
        }

        int boardSq = BoardViewMapper.toBoardSquare(rawSlot, myColor);
        if (boardSq < 0) return;
        handleSquareClick(player, match, boardSq, false);
    }

    public void handleTabletopSquareClick(Player player, int boardSq) {
        ChessMatch match = getMatch(player.getUniqueId());
        if (match == null || match.isEnded()) {
            tabletopManager.despawnForPlayer(player.getUniqueId(), true);
            return;
        }
        if (boardSq < 0) {
            if (match.getSelectedSquare(player.getUniqueId()) != null) {
                match.setSelectedSquare(player.getUniqueId(), null);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.9f);
                refreshAllViews(match);
            }
            return;
        }
        handleSquareClick(player, match, boardSq, true);
    }

    public boolean handlePromotionCommand(Player player, String pieceArg) {
        ChessMatch match = getMatch(player.getUniqueId());
        if (match == null || match.isEnded() || match.getPendingPromotion(player.getUniqueId()) == null) {
            player.sendMessage(TextUtil.prefixed("<#EF4444>You do not have a pending pawn promotion.</#EF4444>"));
            return true;
        }
        PieceType chosen = switch (pieceArg.toLowerCase(Locale.ROOT)) {
            case "q", "queen" -> PieceType.QUEEN;
            case "r", "rook" -> PieceType.ROOK;
            case "b", "bishop" -> PieceType.BISHOP;
            case "n", "k", "knight" -> PieceType.KNIGHT;
            default -> null;
        };
        if (chosen == null) {
            player.sendMessage(TextUtil.prefixed("<#EF4444>Choose: queen, rook, bishop, or knight.</#EF4444>"));
            return true;
        }
        completePromotion(player, match, chosen);
        return true;
    }

    private void completePromotion(Player player, ChessMatch match, PieceType chosen) {
        UUID uuid = player.getUniqueId();
        ChessMatch.PendingPromotion pending = match.getPendingPromotion(uuid);
        if (pending == null) return;
        Move promoMove = findMatchingLegalMove(match.getBoard(), pending.from(), pending.to(), chosen);
        match.setPendingPromotion(uuid, null);
        if (promoMove != null) {
            executeMove(match, promoMove);
        } else {
            refreshAllViews(match);
        }
    }

    private void handleSquareClick(Player player, ChessMatch match, int boardSq, boolean is3dMode) {
        UUID uuid = player.getUniqueId();
        PieceColor myColor = match.getColorOf(uuid);
        if (myColor == null) return;

        if (match.getBoard().getSideToMove() != myColor || match.isBotThinking()) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.7f);
            return;
        }

        ChessBoard board = match.getBoard();
        Integer selected = match.getSelectedSquare(uuid);

        if (selected != null) {
            if (selected == boardSq) {
                match.setSelectedSquare(uuid, null);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.9f);
                refreshPlayerView(match, player);
                return;
            }

            List<Move> matching = new ArrayList<>();
            for (Move m : MoveGenerator.generateLegalMovesFrom(board, selected)) {
                if (m.to() == boardSq) {
                    matching.add(m);
                }
            }
            if (!matching.isEmpty()) {
                if (matching.size() > 1 && matching.get(0).isPromotion()) {
                    boolean autoQueen = plugin.getConfig().getBoolean("match.auto-queen-promotion", false);
                    if (autoQueen) {
                        Move qMove = findMatchingLegalMove(board, selected, boardSq, PieceType.QUEEN);
                        executeMove(match, qMove != null ? qMove : matching.get(0));
                    } else {
                        match.setPendingPromotion(uuid, new ChessMatch.PendingPromotion(selected, boardSq));
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1.4f);
                        if (is3dMode) {
                            player.sendMessage(TextUtil.prefixed(
                                    "<#FACC15><bold>Pawn Promotion!</bold> <#94A3B8>Click one: "
                                            + "<click:run_command:'/chess promote queen'><#22C55E><bold>[♕ Queen]</bold></#22C55E></click> "
                                            + "<click:run_command:'/chess promote rook'><#38BDF8><bold>[♖ Rook]</bold></#38BDF8></click> "
                                            + "<click:run_command:'/chess promote bishop'><#F59E0B><bold>[♗ Bishop]</bold></#F59E0B></click> "
                                            + "<click:run_command:'/chess promote knight'><#A78BFA><bold>[♘ Knight]</bold></#A78BFA></click>"
                            ));
                        } else {
                            player.sendMessage(TextUtil.prefixed("<#FACC15>Choose a promotion piece in the bottom row (Queen, Rook, Bishop, or Knight)!</#FACC15>"));
                        }
                        refreshPlayerView(match, player);
                    }
                } else {
                    executeMove(match, matching.get(0));
                }
                return;
            }
        }

        Piece clickedPiece = board.get(boardSq);
        if (clickedPiece != null && clickedPiece.color() == myColor) {
            List<Move> moves = MoveGenerator.generateLegalMovesFrom(board, boardSq);
            if (moves.isEmpty()) {
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.5f, 1.1f);
                return;
            }
            match.setSelectedSquare(uuid, boardSq);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.3f);
            refreshPlayerView(match, player);
        }
    }

    private void executeMove(ChessMatch match, Move move) {
        if (match.isEnded()) return;
        ChessBoard before = match.getBoard();
        Move prevMove = match.getLastMove();
        boolean isCapture = before.get(move.to()) != null || move.enPassant();

        match.pushHistory(before, prevMove);
        ChessBoard after = before.applyMove(move);
        match.setBoard(after);
        match.setLastMove(move);
        match.incrementMoveCounter();
        match.clearSelectionState();
        match.setDrawOfferedBy(null);
        match.setTurnTimeRemaining(plugin.getConfig().getInt("match.turn-time-seconds", 60));

        GameStatus status = MoveGenerator.evaluateStatus(after);
        refreshAllViews(match);
        tabletopManager.playMoveParticlesForMatch(match, move, isCapture, status == GameStatus.CHECK);

        if (status == GameStatus.CHECK) {
            playMatchSound(match, Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, 1.6f);
            UUID checkedUuid = match.getPlayerUuid(after.getSideToMove());
            if (checkedUuid != null) {
                Player checkedPlayer = Bukkit.getPlayer(checkedUuid);
                if (checkedPlayer != null && checkedPlayer.isOnline()) {
                    checkedPlayer.showTitle(Title.title(
                            TextUtil.mm("<#EF4444><bold>⚠ CHECK!</bold></#EF4444>"),
                            TextUtil.mm("<#FACC15>Protect your King!"),
                            Title.Times.times(Duration.ofMillis(120), Duration.ofMillis(850), Duration.ofMillis(250))
                    ));
                }
            }
        } else if (isCapture) {
            playMatchSound(match, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 1.1f);
        } else {
            playMatchSound(match, Sound.BLOCK_WOOD_PLACE, 0.8f, 1.2f);
        }

        if (status.isGameOver()) {
            if (!status.isDraw()) {
                tabletopManager.playVictoryParticlesForMatch(match);
            }
            endMatch(match, status.getWinner(), status.isDraw(), status.getLabel());
            return;
        }

        if (match.isBotMatch() && after.getSideToMove() == match.getBotColor()) {
            scheduleBotTurn(match);
        }
    }

    public boolean undoBotMove(Player player) {
        ChessMatch match = getMatch(player.getUniqueId());
        if (match == null || match.isEnded()) {
            player.sendMessage(TextUtil.prefixed("<#EF4444>You are not in an active Chess match.</#EF4444>"));
            return true;
        }
        if (!match.isBotMatch()) {
            player.sendMessage(TextUtil.prefixed("<#EF4444>Undo is only available in unranked Bot matches.</#EF4444>"));
            return true;
        }
        if (plugin.getConfig().getBoolean("elo.bots-affect-elo", false)) {
            player.sendMessage(TextUtil.prefixed("<#EF4444>Undo is disabled while ranked Bot Elo is enabled.</#EF4444>"));
            return true;
        }
        if (match.isBotThinking()) {
            player.sendMessage(TextUtil.prefixed("<#FACC15>Wait for the Bot to finish its move first.</#FACC15>"));
            return true;
        }
        int pliesToUndo = match.getBoard().getSideToMove() == match.getBotColor() ? 1 : 2;
        if (!match.canUndoPlies(pliesToUndo)) {
            player.sendMessage(TextUtil.prefixed("<#94A3B8>No moves to undo yet.</#94A3B8>"));
            return true;
        }
        match.undoPlies(pliesToUndo);
        match.setTurnTimeRemaining(plugin.getConfig().getInt("match.turn-time-seconds", 60));
        refreshAllViews(match);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 0.8f);
        player.sendMessage(TextUtil.prefixed("<#38BDF8>↩ Undid your last move.</#38BDF8>"));
        return true;
    }

    private void scheduleBotTurn(ChessMatch match) {
        match.setBotThinking(true);
        refreshAllViews(match);

        final ChessBoard snapshotBoard = match.getBoard();
        final BotDifficulty diff = match.getBotDifficulty();
        final int expectedMoveCounter = match.getMoveCounter();
        final long startMs = System.currentTimeMillis();

        int minDelay = Math.max(0, plugin.getConfig().getInt("match.bot-delay-min-ms", 500));
        int maxDelay = Math.max(minDelay, plugin.getConfig().getInt("match.bot-delay-max-ms", 1000));
        final long targetDelayMs = minDelay == maxDelay
                ? minDelay
                : ThreadLocalRandom.current().nextLong(minDelay, maxDelay + 1L);

        botExecutor.submit(() -> {
            Move chosen;
            try {
                chosen = ChessBotEngine.chooseMove(snapshotBoard, diff, new Random());
            } catch (Exception e) {
                plugin.getLogger().warning("Chess bot calculation error: " + e.getMessage());
                List<Move> fallback = MoveGenerator.generateLegalMoves(snapshotBoard);
                chosen = fallback.isEmpty() ? null : fallback.get(0);
            }

            long elapsed = System.currentTimeMillis() - startMs;
            long remainingMs = Math.max(0L, targetDelayMs - elapsed);
            long delayTicks = Math.max(1L, (remainingMs + 49L) / 50L);
            final Move finalMove = chosen;

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (match.isEnded() || match.getMoveCounter() != expectedMoveCounter) {
                    return;
                }
                match.setBotThinking(false);
                if (finalMove == null) {
                    GameStatus st = MoveGenerator.evaluateStatus(match.getBoard());
                    endMatch(match, st.getWinner(), st.isDraw(), st.getLabel());
                    return;
                }
                executeMove(match, finalMove);
            }, delayTicks);
        });
    }

    public boolean offerOrAcceptDrawCommand(Player player) {
        ChessMatch match = getMatch(player.getUniqueId());
        if (match == null || match.isEnded()) {
            player.sendMessage(TextUtil.prefixed("<#EF4444>You are not in a Chess match.</#EF4444>"));
            return true;
        }
        handleDrawClick(player, match);
        return true;
    }

    private void handleDrawClick(Player player, ChessMatch match) {
        if (match.isBotMatch()) {
            player.sendMessage(TextUtil.prefixed("<#94A3B8>Draw offers are for PvP matches (stalemate/50-move/repetition apply automatically).</#94A3B8>"));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.7f);
            return;
        }
        UUID uuid = player.getUniqueId();
        UUID currentOffer = match.getDrawOfferedBy();
        if (currentOffer == null) {
            match.setDrawOfferedBy(uuid);
            player.sendMessage(TextUtil.prefixed("<#FACC15>You offered a draw to your opponent.</#FACC15>"));
            Player opp = Bukkit.getPlayer(match.getOpponentUuid(uuid));
            if (opp != null && opp.isOnline()) {
                opp.sendMessage(TextUtil.prefixed(
                        "<#22C55E>" + TextUtil.escapeMiniMessage(player.getName()) + " offered a draw! "
                                + "<click:run_command:'/chess draw'><#22C55E><bold>[Accept Draw]</bold></#22C55E></click>"
                ));
                opp.playSound(opp.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
            }
            refreshAllViews(match);
        } else if (!currentOffer.equals(uuid)) {
            endMatch(match, null, true, "Draw by Mutual Agreement");
        }
    }

    private void handleResignClick(Player player, ChessMatch match) {
        UUID uuid = player.getUniqueId();
        if (!match.isResignConfirmed(uuid)) {
            match.armResignConfirm(uuid, 5_000L);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.9f);
            plugin.getMenuManager().renderBoard(match, player);
            return;
        }
        resignMatch(player);
    }

    public boolean resignMatch(Player player) {
        ChessMatch match = getMatch(player.getUniqueId());
        if (match == null || match.isEnded()) {
            return false;
        }
        PieceColor loser = match.getColorOf(player.getUniqueId());
        endMatch(match, loser.opposite(), false, TextUtil.escapeMiniMessage(player.getName()) + " resigned");
        return true;
    }

    public void handleBoardClose(Player player, BoardHolder holder) {
        UUID uuid = player.getUniqueId();
        // Always restore real inventory immediately so GUI items can NEVER exist outside the board
        snapshotManager.restore(player);

        if (holder.isSpectator()) {
            if (!suppressedCloseEvents.contains(uuid)) {
                UUID matchId = spectatingMatchByPlayer.remove(uuid);
                if (matchId != null) {
                    ChessMatch m = matchesById.get(matchId);
                    if (m != null) {
                        m.removeSpectator(uuid);
                        refreshAllViews(m);
                    }
                }
            }
            return;
        }

        if (suppressedCloseEvents.contains(uuid)) {
            return;
        }

        ChessMatch match = getMatch(uuid);
        if (match == null || match.isEnded() || tabletopManager.hasBoard(uuid)) {
            return;
        }

        int graceSec = plugin.getConfig().getInt("match.gui-close-forfeit-seconds", 15);
        if (graceSec <= 0) {
            PieceColor loser = match.getColorOf(uuid);
            endMatch(match, loser.opposite(), false, TextUtil.escapeMiniMessage(player.getName()) + " closed the board");
            return;
        }

        player.sendMessage(TextUtil.prefixed(
                "<#FACC15>Board minimized! <#94A3B8>Your inventory was safely restored. "
                        + "<click:run_command:'/chess resume'><#22C55E><bold>[Reopen]</bold></#22C55E></click> "
                        + "<click:run_command:'/chess view'><#38BDF8><bold>[Switch to 3D]</bold></#38BDF8></click> "
                        + "<#94A3B8>within <#F59E0B>" + graceSec + "s<#94A3B8>."
        ));

        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (match.isEnded() || tabletopManager.hasBoard(uuid)) return;
            Player online = Bukkit.getPlayer(uuid);
            boolean viewingBoard = online != null && online.isOnline()
                    && online.getOpenInventory().getTopInventory().getHolder() instanceof BoardHolder bh
                    && !bh.isSpectator()
                    && bh.getMatchId().equals(match.getMatchId());
            if (!viewingBoard) {
                PieceColor loser = match.getColorOf(uuid);
                String name = online != null ? online.getName() : "Player";
                endMatch(match, loser.opposite(), false, TextUtil.escapeMiniMessage(name) + " abandoned the board");
            }
        }, graceSec * 20L);
        match.setCloseGraceTask(uuid, task);
    }

    public void handlePlayerQuit(Player player) {
        UUID uuid = player.getUniqueId();
        stopSpectating(player);
        tabletopManager.despawnForPlayer(uuid, true);
        snapshotManager.restore(player);

        ChessMatch match = getMatch(uuid);
        if (match == null || match.isEnded()) {
            return;
        }
        match.cancelCloseGraceTask(uuid);

        int disconnectSec = plugin.getConfig().getInt("match.disconnect-forfeit-seconds", 15);
        if (disconnectSec <= 0) {
            PieceColor loser = match.getColorOf(uuid);
            endMatch(match, loser.opposite(), false, TextUtil.escapeMiniMessage(player.getName()) + " disconnected");
            return;
        }

        UUID oppUuid = match.getOpponentUuid(uuid);
        if (oppUuid != null) {
            Player opp = Bukkit.getPlayer(oppUuid);
            if (opp != null && opp.isOnline()) {
                opp.sendMessage(TextUtil.prefixed(
                        "<#FACC15>" + TextUtil.escapeMiniMessage(player.getName())
                                + " disconnected! They will forfeit in <#F59E0B>" + disconnectSec + "s<#FACC15> unless they return."
                ));
            }
        }

        final String quitterName = player.getName();
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (match.isEnded()) return;
            Player rejoined = Bukkit.getPlayer(uuid);
            if (rejoined == null || !rejoined.isOnline()) {
                PieceColor loser = match.getColorOf(uuid);
                endMatch(match, loser.opposite(), false, TextUtil.escapeMiniMessage(quitterName) + " disconnected (forfeit)");
            }
        }, disconnectSec * 20L);
        match.setDisconnectTask(uuid, task);
    }

    public void handlePlayerJoin(Player player) {
        UUID uuid = player.getUniqueId();
        snapshotManager.restoreFromDiskIfPresent(player);
        plugin.getStatsRepository().loadOrCreateAsync(uuid, player.getName());

        ChessMatch match = getMatch(uuid);
        if (match != null && !match.isEnded()) {
            match.cancelDisconnectTask(uuid);
            player.sendMessage(TextUtil.prefixed(
                    "<#22C55E>Your Chess match is still active! "
                            + "<click:run_command:'/chess resume'><#FACC15><bold>[Click to Resume]</bold></#FACC15></click>"
            ));
        }
    }

    public void handlePlayerDeathInMatch(Player player) {
        UUID uuid = player.getUniqueId();
        if (isSpectating(uuid)) {
            stopSpectating(player);
            return;
        }
        ChessMatch match = getMatch(uuid);
        if (match != null && !match.isEnded()) {
            PieceColor loser = match.getColorOf(uuid);
            endMatch(match, loser.opposite(), false, TextUtil.escapeMiniMessage(player.getName()) + " died during the match");
        } else {
            snapshotManager.restore(player);
        }
    }

    public void endMatch(ChessMatch match, PieceColor winnerColor, boolean isDraw, String reason) {
        if (match.isEnded()) return;
        match.markEnded();
        match.cancelAllTimers();

        matchesById.remove(match.getMatchId());
        if (match.getWhiteUuid() != null) activeMatchByPlayer.remove(match.getWhiteUuid());
        if (match.getBlackUuid() != null) activeMatchByPlayer.remove(match.getBlackUuid());

        // Notify and cleanly close all spectators
        String whiteName = plugin.getMenuManager().resolveSideName(match, PieceColor.WHITE);
        String blackName = plugin.getMenuManager().resolveSideName(match, PieceColor.BLACK);
        String specSummary = isDraw
                ? "<#FACC15>Match Draw: <#F8FAFC>" + TextUtil.escapeMiniMessage(whiteName) + " vs " + TextUtil.escapeMiniMessage(blackName) + " <#94A3B8>(" + reason + ")"
                : "<#22C55E>" + TextUtil.escapeMiniMessage(winnerColor == PieceColor.WHITE ? whiteName : blackName) + " won! <#94A3B8>(" + reason + ")";
        for (UUID specId : new ArrayList<>(match.getSpectators())) {
            Player spec = Bukkit.getPlayer(specId);
            spectatingMatchByPlayer.remove(specId);
            match.removeSpectator(specId);
            if (spec != null) {
                restoreAndClose(specId, match.getMatchId());
                if (spec.isOnline()) {
                    spec.sendMessage(TextUtil.prefixed(specSummary));
                }
            }
        }

        // Cleanup 3D tabletop boards & 2D GUIs + restore inventories & ground locations
        tabletopManager.despawnMatch(match);
        restoreAndClose(match.getWhiteUuid(), match.getMatchId());
        restoreAndClose(match.getBlackUuid(), match.getMatchId());

        if (match.isBotMatch()) {
            finalizeBotStats(match, winnerColor, isDraw, reason);
        } else {
            finalizePvpStats(match, winnerColor, isDraw, reason);
        }
    }

    private void finalizePvpStats(ChessMatch match, PieceColor winnerColor, boolean isDraw, String reason) {
        int kFactor = plugin.getConfig().getInt("elo.k-factor", 32);
        int minElo = plugin.getConfig().getInt("elo.min-elo", 100);

        UUID wId = match.getWhiteUuid();
        UUID bId = match.getBlackUuid();
        Player wPlayer = Bukkit.getPlayer(wId);
        Player bPlayer = Bukkit.getPlayer(bId);

        PlayerStats wStats = plugin.getStatsRepository().getCachedOrDefault(wId, wPlayer != null ? wPlayer.getName() : "White");
        PlayerStats bStats = plugin.getStatsRepository().getCachedOrDefault(bId, bPlayer != null ? bPlayer.getName() : "Black");

        double wScore = isDraw ? 0.5 : (winnerColor == PieceColor.WHITE ? 1.0 : 0.0);
        double bScore = 1.0 - wScore;

        int wDelta = EloCalculator.calculateDelta(wStats.getElo(), bStats.getElo(), wScore, kFactor);
        int bDelta = EloCalculator.calculateDelta(bStats.getElo(), wStats.getElo(), bScore, kFactor);

        int wNew = EloCalculator.applyDelta(wStats.getElo(), wDelta, minElo);
        int bNew = EloCalculator.applyDelta(bStats.getElo(), bDelta, minElo);

        if (isDraw) {
            wStats.recordDraw(wNew);
            bStats.recordDraw(bNew);
        } else if (winnerColor == PieceColor.WHITE) {
            wStats.recordWin(wNew);
            bStats.recordLoss(bNew);
        } else {
            bStats.recordWin(bNew);
            wStats.recordLoss(wNew);
        }

        plugin.getStatsRepository().saveAsync(wStats);
        plugin.getStatsRepository().saveAsync(bStats);

        notifyOutcome(wPlayer, isDraw, winnerColor == PieceColor.WHITE, reason, wStats, wDelta, true,
                bPlayer != null ? bPlayer.getName() : null, null);
        notifyOutcome(bPlayer, isDraw, winnerColor == PieceColor.BLACK, reason, bStats, bDelta, true,
                wPlayer != null ? wPlayer.getName() : null, null);
    }

    private void finalizeBotStats(ChessMatch match, PieceColor winnerColor, boolean isDraw, String reason) {
        PieceColor humanColor = match.getBotColor().opposite();
        UUID humanId = match.getPlayerUuid(humanColor);
        Player human = Bukkit.getPlayer(humanId);
        PlayerStats stats = plugin.getStatsRepository().getCachedOrDefault(humanId, human != null ? human.getName() : "Player");

        boolean humanWon = !isDraw && winnerColor == humanColor;
        boolean botsAffectElo = plugin.getConfig().getBoolean("elo.bots-affect-elo", false);
        int kFactor = plugin.getConfig().getInt("elo.k-factor", 32);
        int minElo = plugin.getConfig().getInt("elo.min-elo", 100);

        if (humanWon) {
            stats.incrementBotWins();
        }

        int delta = 0;
        if (botsAffectElo) {
            double score = isDraw ? 0.5 : (humanWon ? 1.0 : 0.0);
            delta = EloCalculator.calculateDelta(stats.getElo(), match.getBotDifficulty().getElo(), score, kFactor);
            int newElo = EloCalculator.applyDelta(stats.getElo(), delta, minElo);
            if (isDraw) {
                stats.recordDraw(newElo);
            } else if (humanWon) {
                stats.recordWin(newElo);
            } else {
                stats.recordLoss(newElo);
            }
        }

        plugin.getStatsRepository().saveAsync(stats);
        notifyOutcome(human, isDraw, humanWon, reason, stats, delta, botsAffectElo, null, match.getBotDifficulty());
    }

    private void notifyOutcome(
            Player player,
            boolean isDraw,
            boolean won,
            String reason,
            PlayerStats stats,
            int eloDelta,
            boolean eloChanged,
            String pvpOpponentName,
            BotDifficulty botDifficulty
    ) {
        if (player == null || !player.isOnline()) return;

        String headline = isDraw
                ? "<#FACC15><bold>🤝 MATCH DRAW!</bold></#FACC15>"
                : (won ? "<#22C55E><bold>♔ VICTORY!</bold></#22C55E>" : "<#EF4444><bold>☠ DEFEAT!</bold></#EF4444>");

        String deltaStr = eloChanged
                ? " <#64748B>(" + (eloDelta >= 0 ? "<#22C55E>+" + eloDelta : "<#EF4444>" + eloDelta) + "<#64748B>)"
                : " <#64748B>(Bot Match — PvP Elo unchanged)";

        String titleSub = eloChanged
                ? "<#F59E0B>Elo: " + stats.getElo() + " (" + (eloDelta >= 0 ? "+" : "") + eloDelta + ") <#475569>| <#FACC15>Streak: " + stats.getCurrentStreak()
                : "<#94A3B8>" + reason;
        player.showTitle(Title.title(
                TextUtil.mm(headline),
                TextUtil.mm(titleSub),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1800), Duration.ofMillis(450))
        ));

        player.sendMessage(TextUtil.prefixed(headline + " <#94A3B8>— " + reason));
        player.sendMessage(TextUtil.prefixed(
                "<#94A3B8>Elo: <#F59E0B><bold>" + stats.getElo() + "</bold>" + deltaStr
                        + " <#475569>| <#94A3B8>Streak: <#FACC15>" + stats.getCurrentStreak()
                        + " <#64748B>(Best: " + stats.getBestStreak() + ")"
        ));

        // 1-click Rematch / Play Again prompt
        if (pvpOpponentName != null) {
            player.sendMessage(TextUtil.prefixed(
                    "<click:run_command:'/chess duel " + pvpOpponentName + "'><#22C55E><bold>[⚔ Rematch "
                            + TextUtil.escapeMiniMessage(pvpOpponentName) + "]</bold></#22C55E></click> "
                            + "<click:run_command:'/chess'><#38BDF8><bold>[♔ Chess Hub]</bold></#38BDF8></click>"
            ));
        } else if (botDifficulty != null) {
            player.sendMessage(TextUtil.prefixed(
                    "<click:run_command:'/chess bot " + botDifficulty.name().toLowerCase(Locale.ROOT) + "'><#F59E0B><bold>[🤖 Play Again ("
                            + botDifficulty.getDisplayName() + ")]</bold></#F59E0B></click> "
                            + "<click:run_command:'/chess'><#38BDF8><bold>[♔ Chess Hub]</bold></#38BDF8></click>"
            ));
        }

        if (isDraw) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.0f);
        } else if (won) {
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.0f);
        } else {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 0.85f);
        }
    }

    private void sendTabletopControlBar(Player player, ChessMatch match) {
        String extraBtn;
        if (match.isBotMatch()) {
            extraBtn = plugin.getConfig().getBoolean("elo.bots-affect-elo", false)
                    ? ""
                    : "<click:run_command:'/chess undo'><#F59E0B><bold>[↩ Undo]</bold></#F59E0B></click> ";
        } else {
            extraBtn = "<click:run_command:'/chess draw'><#FACC15><bold>[Offer Draw]</bold></#FACC15></click> ";
        }
        player.sendMessage(TextUtil.prefixed(
                "<#94A3B8>Overhead 3D Chess — aim & left/right-click any square! "
                        + "<click:run_command:'/chess recenter'><#38BDF8><bold>[Sit Overhead]</bold></#38BDF8></click> "
                        + "<click:run_command:'/chess view'><#A78BFA><bold>[2D GUI]</bold></#A78BFA></click> "
                        + extraBtn
                        + "<click:run_command:'/chess resign'><#EF4444><bold>[Resign]</bold></#EF4444></click>"
        ));
    }

    private void restoreAndClose(UUID uuid, UUID matchId) {
        if (uuid == null) return;
        Player player = Bukkit.getPlayer(uuid);
        if (player == null) return;
        suppressedCloseEvents.add(uuid);
        try {
            if (player.isOnline()
                    && player.getOpenInventory().getTopInventory().getHolder() instanceof BoardHolder bh
                    && bh.getMatchId().equals(matchId)) {
                player.closeInventory();
            }
            snapshotManager.restore(player);
        } finally {
            suppressedCloseEvents.remove(uuid);
        }
    }

    private void refreshAllViews(ChessMatch match) {
        refreshPlayerById(match, match.getWhiteUuid());
        refreshPlayerById(match, match.getBlackUuid());
        for (UUID specId : match.getSpectators()) {
            Player spec = Bukkit.getPlayer(specId);
            if (spec != null && spec.isOnline()
                    && spec.getOpenInventory().getTopInventory().getHolder() instanceof BoardHolder bh
                    && bh.isSpectator()
                    && bh.getMatchId().equals(match.getMatchId())) {
                plugin.getMenuManager().renderSpectatorBoard(match, spec);
            }
        }
    }

    private void refreshTabletopViews(ChessMatch match) {
        int turnLimit = plugin.getConfig().getInt("match.turn-time-seconds", 60);
        tabletopManager.refreshForMatch(match, buildBoardHeaderTitle(match), turnLimit);
    }

    private void refreshPlayerById(ChessMatch match, UUID uuid) {
        if (uuid == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p == null || !p.isOnline()) return;
        refreshPlayerView(match, p);
    }

    private void refreshPlayerView(ChessMatch match, Player p) {
        UUID uuid = p.getUniqueId();
        if (tabletopManager.hasBoard(uuid)) {
            int turnLimit = plugin.getConfig().getInt("match.turn-time-seconds", 60);
            tabletopManager.refreshForMatch(match, buildBoardHeaderTitle(match), turnLimit);
        } else if (p.getOpenInventory().getTopInventory().getHolder() instanceof BoardHolder bh
                && !bh.isSpectator()
                && bh.getMatchId().equals(match.getMatchId())) {
            plugin.getMenuManager().renderBoard(match, p);
        }
    }

    private void playMatchSound(ChessMatch match, Sound sound, float vol, float pitch) {
        for (UUID id : new UUID[]{match.getWhiteUuid(), match.getBlackUuid()}) {
            if (id == null) continue;
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) {
                p.playSound(p.getLocation(), sound, vol, pitch);
            }
        }
        for (UUID specId : match.getSpectators()) {
            Player spec = Bukkit.getPlayer(specId);
            if (spec != null && spec.isOnline()) {
                spec.playSound(spec.getLocation(), sound, vol * 0.6f, pitch);
            }
        }
    }

    private Move findMatchingLegalMove(ChessBoard board, int from, int to, PieceType promo) {
        for (Move m : MoveGenerator.generateLegalMovesFrom(board, from)) {
            if (m.to() == to && m.promotion() == promo) {
                return m;
            }
        }
        return null;
    }

    private DuelInvite findInvite(UUID targetUuid, String challengerName) {
        Map<UUID, DuelInvite> map = pendingInvitesByTarget.get(targetUuid);
        if (map == null || map.isEmpty()) return null;
        for (DuelInvite inv : map.values()) {
            if (!inv.isExpired() && inv.challengerName().equalsIgnoreCase(challengerName)) {
                return inv;
            }
        }
        return null;
    }

    private void removeInvite(UUID targetUuid, UUID challengerUuid) {
        Map<UUID, DuelInvite> map = pendingInvitesByTarget.get(targetUuid);
        if (map != null) {
            map.remove(challengerUuid);
            if (map.isEmpty()) {
                pendingInvitesByTarget.remove(targetUuid);
            }
        }
    }

    private void pruneExpiredInvites() {
        Iterator<Map.Entry<UUID, Map<UUID, DuelInvite>>> outer = pendingInvitesByTarget.entrySet().iterator();
        while (outer.hasNext()) {
            Map<UUID, DuelInvite> inner = outer.next().getValue();
            inner.values().removeIf(DuelInvite::isExpired);
            if (inner.isEmpty()) {
                outer.remove();
            }
        }
    }

    public void shutdown() {
        if (secondTickerTask != null) {
            secondTickerTask.cancel();
        }
        if (hoverTickerTask != null) {
            hoverTickerTask.cancel();
        }
        botExecutor.shutdownNow();
        tabletopManager.despawnAll();
        for (ChessMatch match : new ArrayList<>(matchesById.values())) {
            match.markEnded();
            match.cancelAllTimers();
            for (UUID specId : new ArrayList<>(match.getSpectators())) {
                restoreAndClose(specId, match.getMatchId());
            }
            restoreAndClose(match.getWhiteUuid(), match.getMatchId());
            restoreAndClose(match.getBlackUuid(), match.getMatchId());
        }
        matchesById.clear();
        activeMatchByPlayer.clear();
        spectatingMatchByPlayer.clear();
        snapshotManager.restoreAllOnline();
    }
}
