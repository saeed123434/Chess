package com.takomc.chess.gui;

import com.takomc.chess.ChessPlugin;
import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.MoveGenerator;
import com.takomc.chess.engine.Piece;
import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.engine.PieceType;
import com.takomc.chess.match.BoardMode;
import com.takomc.chess.match.ChessMatch;
import com.takomc.chess.stats.LeaderboardCategory;
import com.takomc.chess.stats.PlayerStats;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ChessMenuManager {

    private static final int[] INNER_28_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final ChessPlugin plugin;

    public ChessMenuManager(ChessPlugin plugin) {
        this.plugin = plugin;
    }

    public void openHub(Player player) {
        MenuHolder holder = new MenuHolder(MenuHolder.MenuType.HUB);
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.mm("<#B45309><bold>♔ Chess Hub</bold></#B45309>"));
        holder.setInventory(inv);
        fillBorder27(inv);

        PlayerStats stats = plugin.getStatsRepository().getCachedOrDefault(player.getUniqueId(), player.getName());
        int activeCount = plugin.getMatchManager().getActiveMatches().size();
        BoardMode mode = plugin.getMatchManager().getPreferredBoardMode(player.getUniqueId());

        inv.setItem(10, PieceRenderer.button(
                Material.DIAMOND_SWORD,
                "<#38BDF8><bold>⚔ Duel a Player</bold></#38BDF8>",
                "<#94A3B8>Challenge an online player to",
                "<#94A3B8>a ranked PvP chess match.",
                "",
                "<#64748B>Or run: <#F8FAFC>/chess duel <player>",
                "<#22C55E>▸ Click to browse players"
        ));

        inv.setItem(11, PieceRenderer.button(
                Material.OBSERVER,
                "<#F59E0B><bold>🤖 Challenge a Bot</bold></#F59E0B>",
                "<#94A3B8>Play against the built-in async",
                "<#94A3B8>Alpha-Beta Chess AI (4 tiers).",
                "",
                "<#22C55E>Easy (600) <#64748B>· <#FACC15>Medium (1000)",
                "<#F97316>Hard (1400) <#64748B>· <#EF4444>Master (1800)",
                "",
                "<#22C55E>▸ Click to select difficulty"
        ));

        inv.setItem(13, PieceRenderer.glowingButton(
                Material.SPYGLASS,
                "<#A78BFA><bold>👁 Spectate Live Matches</bold></#A78BFA>",
                "<#94A3B8>Watch ongoing PvP & Bot games",
                "<#94A3B8>live with perspective flipping.",
                "",
                "<#94A3B8>Live Matches: " + (activeCount > 0 ? "<#22C55E><bold>" + activeCount + "</bold>" : "<#64748B>0"),
                "<#22C55E>▸ Click to browse live games"
        ));

        inv.setItem(15, PieceRenderer.playerHead(
                player.getUniqueId(),
                "<#22C55E><bold>★ Your Chess Stats</bold></#22C55E>",
                "<#94A3B8>Elo Rating: <#F59E0B><bold>" + stats.getElo() + "</bold>",
                "<#94A3B8>Record: <#22C55E>" + stats.getWins() + "W <#64748B>/ <#EF4444>" + stats.getLosses() + "L <#64748B>/ <#CBD5E1>" + stats.getDraws() + "D",
                "<#94A3B8>Win Rate: <#38BDF8>" + String.format("%.1f%%", stats.getWinRatePercent()),
                "<#94A3B8>Bot Wins: <#22C55E>" + stats.getBotWins(),
                "",
                "<#94A3B8>Current Streak: <#FACC15>" + stats.getCurrentStreak(),
                "<#94A3B8>Best Win Streak: <#F59E0B>" + stats.getBestStreak()
        ));

        inv.setItem(16, PieceRenderer.button(
                Material.NETHER_STAR,
                "<#FACC15><bold>🏆 Leaderboards</bold></#FACC15>",
                "<#94A3B8>View top ranked players by:",
                "<#F59E0B>• Top Elo",
                "<#38BDF8>• Top Win Streaks",
                "<#22C55E>• Most Wins",
                "",
                "<#22C55E>▸ Click to open leaderboards"
        ));

        // Slot 21: Board Style Toggle (3D Tabletop vs 2D Chest GUI)
        boolean is3d = mode == BoardMode.TABLETOP_3D;
        inv.setItem(21, PieceRenderer.glowingButton(
                is3d ? Material.ITEM_FRAME : Material.CHEST,
                "<#38BDF8><bold>✦ Board Style: " + (is3d ? "<#22C55E>3D Overhead" : "<#FACC15>2D Chest GUI") + "</bold>",
                is3d ? "<#94A3B8>Overhead 3D chessboard in front of" : "<#94A3B8>Plays inside a 54-slot Chest + Inventory",
                is3d ? "<#94A3B8>you — <#22C55E>zero inventory touched!" : "<#94A3B8>GUI (hotbar stays untouched).",
                "",
                "<#64748B>Switch mid-match anytime with <#F8FAFC>/chess view",
                "<#22C55E>▸ Click to switch to " + mode.toggle().getDisplayName()
        ));

        // Slot 23: Board Theme Selector (Emerald / Walnut / Obsidian)
        BoardTheme theme = plugin.getMatchManager().getPreferredTheme(player.getUniqueId());
        inv.setItem(23, PieceRenderer.button(
                theme.getIcon(),
                theme.getAccentTag() + "<bold>🎨 Theme: " + theme.getDisplayName() + "</bold>",
                "<#94A3B8>Applies to both 3D & 2D boards!",
                "<#94A3B8>Next: " + theme.next().getAccentTag() + theme.next().getDisplayName(),
                "",
                "<#22C55E>▸ Click to cycle board theme"
        ));

        player.openInventory(inv);
    }

    public void openDuelSelector(Player player, int page) {
        List<Player> candidates = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getUniqueId().equals(player.getUniqueId())) continue;
            if (!player.canSee(online)) continue;
            if (plugin.getMatchManager().isInMatch(online.getUniqueId())) continue;
            candidates.add(online);
        }
        candidates.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));

        int perPage = INNER_28_SLOTS.length;
        int totalPages = Math.max(1, (int) Math.ceil(candidates.size() / (double) perPage));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        MenuHolder holder = new MenuHolder(MenuHolder.MenuType.DUEL_SELECTOR, safePage);
        Inventory inv = Bukkit.createInventory(
                holder,
                54,
                TextUtil.mm("<#0369A1><bold>⚔ Select Opponent</bold></#0369A1> <#475569>(" + (safePage + 1) + "/" + totalPages + ")")
        );
        holder.setInventory(inv);
        fillBorder54(inv);

        if (candidates.isEmpty()) {
            inv.setItem(22, PieceRenderer.button(
                    Material.GRAY_DYE,
                    "<#94A3B8><bold>No Available Opponents</bold></#94A3B8>",
                    "<#64748B>No other players are currently",
                    "<#64748B>online and free for a duel.",
                    "",
                    "<#F59E0B>Try challenging a Bot instead!"
            ));
        } else {
            int start = safePage * perPage;
            for (int i = 0; i < perPage && (start + i) < candidates.size(); i++) {
                Player target = candidates.get(start + i);
                int slot = INNER_28_SLOTS[i];
                PlayerStats ts = plugin.getStatsRepository().getCachedOrDefault(target.getUniqueId(), target.getName());
                holder.mapPlayerSlot(slot, target.getUniqueId());
                inv.setItem(slot, PieceRenderer.playerHead(
                        target.getUniqueId(),
                        "<#F8FAFC><bold>" + TextUtil.escapeMiniMessage(target.getName()) + "</bold>",
                        "<#94A3B8>Elo: <#F59E0B>" + ts.getElo(),
                        "<#94A3B8>W/L/D: <#22C55E>" + ts.getWins() + "<#64748B>/<#EF4444>" + ts.getLosses() + "<#64748B>/<#CBD5E1>" + ts.getDraws(),
                        "<#94A3B8>Best Streak: <#FACC15>" + ts.getBestStreak(),
                        "",
                        "<#22C55E>▸ Click to send Duel Invite"
                ));
            }
        }

        inv.setItem(45, PieceRenderer.button(Material.ARROW, "<#94A3B8>← Back to Hub"));
        if (safePage > 0) {
            inv.setItem(48, PieceRenderer.button(Material.SPECTRAL_ARROW, "<#38BDF8>◀ Previous Page"));
        }
        if (safePage + 1 < totalPages) {
            inv.setItem(50, PieceRenderer.button(Material.SPECTRAL_ARROW, "<#38BDF8>Next Page ▶"));
        }
        inv.setItem(53, PieceRenderer.button(Material.BARRIER, "<#EF4444>✕ Close"));

        player.openInventory(inv);
    }

    public void openSpectateSelector(Player player, int page) {
        List<ChessMatch> matches = plugin.getMatchManager().getActiveMatches();
        int perPage = INNER_28_SLOTS.length;
        int totalPages = Math.max(1, (int) Math.ceil(matches.size() / (double) perPage));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        MenuHolder holder = new MenuHolder(MenuHolder.MenuType.SPECTATE_SELECTOR, safePage);
        Inventory inv = Bukkit.createInventory(
                holder,
                54,
                TextUtil.mm("<#6D28D9><bold>👁 Live Chess Matches</bold></#6D28D9> <#475569>(" + matches.size() + " active)")
        );
        holder.setInventory(inv);
        fillBorder54(inv);

        if (matches.isEmpty()) {
            inv.setItem(22, PieceRenderer.button(
                    Material.SPYGLASS,
                    "<#94A3B8><bold>No Live Matches Right Now</bold></#94A3B8>",
                    "<#64748B>Start a PvP duel or Bot match",
                    "<#64748B>and it will appear here live!"
            ));
        } else {
            int start = safePage * perPage;
            for (int i = 0; i < perPage && (start + i) < matches.size(); i++) {
                ChessMatch m = matches.get(start + i);
                int slot = INNER_28_SLOTS[i];
                holder.mapPlayerSlot(slot, m.getMatchId());

                String whiteName = resolveSideName(m, PieceColor.WHITE);
                String blackName = resolveSideName(m, PieceColor.BLACK);
                String lastStr = m.getLastMove() == null ? "Game Start" : m.getLastMove().toDisplay();
                UUID headUuid = m.getWhiteUuid() != null ? m.getWhiteUuid() : m.getBlackUuid();

                ItemStack icon = headUuid != null
                        ? PieceRenderer.playerHead(
                        headUuid,
                        "<#F8FAFC><bold>" + TextUtil.escapeMiniMessage(whiteName) + "</bold> <#F59E0B>vs <#CBD5E1><bold>" + TextUtil.escapeMiniMessage(blackName) + "</bold>",
                        "<#94A3B8>Mode: " + (m.isBotMatch() ? "<#F59E0B>Bot Match" : "<#38BDF8>Ranked PvP"),
                        "<#94A3B8>Turn: <#F8FAFC>" + m.getBoard().getSideToMove().displayName() + " <#64748B>(Move #" + m.getBoard().getFullMoveNumber() + ")",
                        "<#94A3B8>Last Move: <#CBD5E1>" + lastStr,
                        "<#94A3B8>Spectators: <#A78BFA>" + m.getSpectatorCount(),
                        "",
                        "<#22C55E>▸ Click to Spectate Live"
                )
                        : PieceRenderer.button(Material.SPYGLASS, "<#F8FAFC>" + whiteName + " vs " + blackName);
                inv.setItem(slot, icon);
            }
        }

        inv.setItem(45, PieceRenderer.button(Material.ARROW, "<#94A3B8>← Back to Hub"));
        if (safePage > 0) {
            inv.setItem(48, PieceRenderer.button(Material.SPECTRAL_ARROW, "<#38BDF8>◀ Previous Page"));
        }
        if (safePage + 1 < totalPages) {
            inv.setItem(50, PieceRenderer.button(Material.SPECTRAL_ARROW, "<#38BDF8>Next Page ▶"));
        }
        inv.setItem(53, PieceRenderer.button(Material.BARRIER, "<#EF4444>✕ Close"));

        player.openInventory(inv);
    }

    public void openBotDifficulty(Player player) {
        MenuHolder holder = new MenuHolder(MenuHolder.MenuType.BOT_DIFFICULTY);
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.mm("<#B45309><bold>🤖 Select Bot Difficulty</bold></#B45309>"));
        holder.setInventory(inv);
        fillBorder27(inv);

        inv.setItem(10, PieceRenderer.button(
                Material.LIME_CONCRETE,
                "<#22C55E><bold>Easy Bot</bold> <#64748B>(600 Elo)",
                "<#94A3B8>Search Depth: <#F8FAFC>1",
                "<#94A3B8>Style: <#22C55E>Beginner-friendly with blunders",
                "",
                "<#22C55E>▸ Click to start match"
        ));
        inv.setItem(12, PieceRenderer.button(
                Material.YELLOW_CONCRETE,
                "<#FACC15><bold>Medium Bot</bold> <#64748B>(1000 Elo)",
                "<#94A3B8>Search Depth: <#F8FAFC>2",
                "<#94A3B8>Style: <#FACC15>Balanced casual opponent",
                "",
                "<#22C55E>▸ Click to start match"
        ));
        inv.setItem(14, PieceRenderer.button(
                Material.ORANGE_CONCRETE,
                "<#F97316><bold>Hard Bot</bold> <#64748B>(1400 Elo)",
                "<#94A3B8>Search Depth: <#F8FAFC>3 + Quiescence",
                "<#94A3B8>Style: <#F97316>Sharp tactical play",
                "",
                "<#22C55E>▸ Click to start match"
        ));
        inv.setItem(16, PieceRenderer.button(
                Material.RED_CONCRETE,
                "<#EF4444><bold>Master Bot</bold> <#64748B>(1800 Elo)",
                "<#94A3B8>Search Depth: <#F8FAFC>4 + Quiescence",
                "<#94A3B8>Style: <#EF4444>Strong positional & tactical AI",
                "",
                "<#22C55E>▸ Click to start match"
        ));
        inv.setItem(22, PieceRenderer.button(Material.ARROW, "<#94A3B8>← Back to Hub"));

        player.openInventory(inv);
    }

    public void openLeaderboard(Player player, LeaderboardCategory category) {
        plugin.getStatsRepository().fetchTopAsync(category, INNER_28_SLOTS.length).thenAccept(entries ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) return;
                    MenuHolder holder = new MenuHolder(MenuHolder.MenuType.LEADERBOARD, category);
                    Inventory inv = Bukkit.createInventory(
                            holder,
                            54,
                            TextUtil.mm("<#B45309><bold>🏆 " + category.getTitle() + "</bold></#B45309>")
                    );
                    holder.setInventory(inv);
                    fillBorder54(inv);

                    if (entries.isEmpty()) {
                        inv.setItem(22, PieceRenderer.button(
                                Material.PAPER,
                                "<#94A3B8><bold>No Ranked Players Yet</bold></#94A3B8>",
                                "<#64748B>Play a match to appear on",
                                "<#64748B>the Chess leaderboards!"
                        ));
                    } else {
                        for (int i = 0; i < Math.min(entries.size(), INNER_28_SLOTS.length); i++) {
                            PlayerStats s = entries.get(i);
                            int rank = i + 1;
                            String rankColor = switch (rank) {
                                case 1 -> "<#FACC15>";
                                case 2 -> "<#E2E8F0>";
                                case 3 -> "<#F97316>";
                                default -> "<#38BDF8>";
                            };
                            inv.setItem(INNER_28_SLOTS[i], PieceRenderer.playerHead(
                                    s.getUuid(),
                                    rankColor + "<bold>#" + rank + "</bold> <#F8FAFC>" + TextUtil.escapeMiniMessage(s.getUsername()),
                                    "<#94A3B8>Elo Rating: <#F59E0B><bold>" + s.getElo() + "</bold>",
                                    "<#94A3B8>Record: <#22C55E>" + s.getWins() + "W <#64748B>/ <#EF4444>" + s.getLosses() + "L <#64748B>/ <#CBD5E1>" + s.getDraws() + "D",
                                    "<#94A3B8>Best Streak: <#FACC15>" + s.getBestStreak() + " <#64748B>(Current: " + s.getCurrentStreak() + ")",
                                    "<#94A3B8>Bot Wins: <#38BDF8>" + s.getBotWins()
                            ));
                        }
                    }

                    inv.setItem(45, PieceRenderer.button(Material.ARROW, "<#94A3B8>← Back to Hub"));
                    inv.setItem(49, PieceRenderer.glowingButton(
                            Material.COMPARATOR,
                            "<#38BDF8><bold>⇄ Switch Sort Mode</bold></#38BDF8>",
                            "<#94A3B8>Current: <#FACC15>" + category.getTitle(),
                            "<#94A3B8>Next: <#22C55E>" + category.next().getTitle(),
                            "",
                            "<#22C55E>▸ Click to cycle category"
                    ));
                    inv.setItem(53, PieceRenderer.button(Material.BARRIER, "<#EF4444>✕ Close"));

                    player.openInventory(inv);
                })
        );
    }

    public Inventory createBoardTopInventory(ChessMatch match, Player viewer) {
        PieceColor perspective = match.getColorOf(viewer.getUniqueId());
        String opponentLabel = resolveSideName(match, perspective.opposite());
        BoardHolder holder = new BoardHolder(match.getMatchId(), viewer.getUniqueId());
        Inventory top = Bukkit.createInventory(
                holder,
                BoardViewMapper.CHEST_SIZE,
                TextUtil.mm("<#B45309><bold>♔ Chess</bold> <#334155>| <#0F172A>vs " + TextUtil.escapeMiniMessage(opponentLabel)
                        + " <#475569>(" + perspective.displayName() + ")")
        );
        holder.setInventory(top);
        match.setTopInventory(viewer.getUniqueId(), top);
        return top;
    }

    public Inventory createSpectatorTopInventory(ChessMatch match, Player spectator, PieceColor perspective) {
        String whiteName = resolveSideName(match, PieceColor.WHITE);
        String blackName = resolveSideName(match, PieceColor.BLACK);
        BoardHolder holder = new BoardHolder(match.getMatchId(), spectator.getUniqueId(), true, perspective);
        Inventory top = Bukkit.createInventory(
                holder,
                BoardViewMapper.CHEST_SIZE,
                TextUtil.mm("<#6D28D9><bold>👁 Live</bold> <#334155>| <#0F172A>"
                        + TextUtil.escapeMiniMessage(whiteName) + " vs " + TextUtil.escapeMiniMessage(blackName))
        );
        holder.setInventory(top);
        return top;
    }

    public void renderBoard(ChessMatch match, Player viewer) {
        if (viewer == null || !viewer.isOnline()) return;
        Inventory top = match.getTopInventory(viewer.getUniqueId());
        if (top == null) return;
        PlayerInventory pInv = viewer.getInventory();

        PieceColor perspective = match.getColorOf(viewer.getUniqueId());
        ChessBoard board = match.getBoard();
        boolean isMyTurn = !match.isEnded() && board.getSideToMove() == perspective && !match.isBotThinking();
        Integer selectedSq = match.getSelectedSquare(viewer.getUniqueId());

        Map<Integer, Move> legalByDest = new HashMap<>();
        if (selectedSq != null && isMyTurn) {
            for (Move m : MoveGenerator.generateLegalMovesFrom(board, selectedSq)) {
                legalByDest.putIfAbsent(m.to(), m);
            }
        }

        boolean whiteInCheck = MoveGenerator.isInCheck(board, PieceColor.WHITE);
        boolean blackInCheck = MoveGenerator.isInCheck(board, PieceColor.BLACK);
        Move lastMove = match.getLastMove();

        BoardTheme theme = plugin.getMatchManager().getPreferredTheme(viewer.getUniqueId());
        for (int sq = 0; sq < 64; sq++) {
            int rawSlot = BoardViewMapper.toRawSlot(sq, perspective);
            Piece piece = board.get(sq);
            Move legalHere = legalByDest.get(sq);
            boolean isSelected = selectedSq != null && selectedSq == sq;
            boolean isLastOrigin = lastMove != null && lastMove.from() == sq;

            ItemStack item;
            if (piece == null) {
                item = PieceRenderer.renderEmptySquare(sq, isLastOrigin, legalHere, theme);
            } else {
                boolean isCheckedKing = (piece == Piece.WHITE_KING && whiteInCheck)
                        || (piece == Piece.BLACK_KING && blackInCheck);
                boolean isCaptureTarget = legalHere != null && piece.color() != perspective;
                boolean isOwnTurnPiece = isMyTurn && piece.color() == perspective;
                item = PieceRenderer.renderPiece(piece, sq, isSelected, isCaptureTarget, isCheckedKing, isOwnTurnPiece);
            }
            setViewSlot(top, pInv, rawSlot, item);
        }

        renderPlayerControls(match, viewer, top, pInv, perspective, whiteInCheck || blackInCheck);

        // Row 3 (raw slots 72..80 -> player inv 27..35) ONLY — hotbar (81..89 -> inv 0..8) is left UNTOUCHED!
        ItemStack darkFiller = PieceRenderer.glass(Material.BLACK_STAINED_GLASS_PANE, "");
        for (int raw = 72; raw <= 80; raw++) {
            setViewSlot(top, pInv, raw, darkFiller);
        }

        if (match.getPendingPromotion(viewer.getUniqueId()) != null) {
            setViewSlot(top, pInv, 73, PieceRenderer.button(
                    Material.GOLD_BLOCK,
                    "<#FACC15><bold>★ Choose Promotion ▸</bold></#FACC15>",
                    "<#94A3B8>Pick Queen, Rook, Bishop,",
                    "<#94A3B8>or Knight to your right."
            ));
            setViewSlot(top, pInv, BoardViewMapper.PROMO_QUEEN, PieceRenderer.renderPromotionChoice(perspective, PieceType.QUEEN));
            setViewSlot(top, pInv, BoardViewMapper.PROMO_ROOK, PieceRenderer.renderPromotionChoice(perspective, PieceType.ROOK));
            setViewSlot(top, pInv, BoardViewMapper.PROMO_BISHOP, PieceRenderer.renderPromotionChoice(perspective, PieceType.BISHOP));
            setViewSlot(top, pInv, BoardViewMapper.PROMO_KNIGHT, PieceRenderer.renderPromotionChoice(perspective, PieceType.KNIGHT));
        } else {
            int matDiff = computeMaterialBalance(board, perspective);
            String diffStr = matDiff > 0 ? "<#22C55E>+" + matDiff : (matDiff < 0 ? "<#EF4444>" + matDiff : "<#CBD5E1>Even (0)");
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_MATERIAL, PieceRenderer.button(
                    Material.GOLD_NUGGET,
                    "<#F59E0B><bold>⚖ Material Balance</bold></#F59E0B>",
                    "<#94A3B8>Your advantage: " + diffStr,
                    "<#64748B>Hotbar slots stay untouched!"
            ));
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_SPECTATORS, PieceRenderer.button(
                    Material.SPYGLASS,
                    "<#A78BFA><bold>👁 Spectators: " + match.getSpectatorCount() + "</bold></#A78BFA>",
                    "<#94A3B8>Others can watch live via:",
                    "<#F8FAFC>/chess spectate " + TextUtil.escapeMiniMessage(viewer.getName())
            ));
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_SWITCH_3D, PieceRenderer.glowingButton(
                    Material.ITEM_FRAME,
                    "<#38BDF8><bold>✦ Switch to 3D Tabletop</bold></#38BDF8>",
                    "<#94A3B8>Closes this GUI, restores your",
                    "<#94A3B8>inventory, and spawns a live",
                    "<#94A3B8>3D chessboard in front of you!",
                    "",
                    "<#22C55E>▸ Click to switch to 3D"
            ));
        }

        viewer.updateInventory();
    }

    public void renderSpectatorBoard(ChessMatch match, Player spectator) {
        if (spectator == null || !spectator.isOnline()) return;
        Inventory top = match.getSpectatorInventory(spectator.getUniqueId());
        if (top == null) return;
        PlayerInventory pInv = spectator.getInventory();

        PieceColor perspective = match.getSpectatorPerspective(spectator.getUniqueId());
        ChessBoard board = match.getBoard();
        boolean whiteInCheck = MoveGenerator.isInCheck(board, PieceColor.WHITE);
        boolean blackInCheck = MoveGenerator.isInCheck(board, PieceColor.BLACK);
        Move lastMove = match.getLastMove();

        BoardTheme theme = plugin.getMatchManager().getPreferredTheme(spectator.getUniqueId());
        for (int sq = 0; sq < 64; sq++) {
            int rawSlot = BoardViewMapper.toRawSlot(sq, perspective);
            Piece piece = board.get(sq);
            boolean isLastOrigin = lastMove != null && lastMove.from() == sq;

            ItemStack item;
            if (piece == null) {
                item = PieceRenderer.renderEmptySquare(sq, isLastOrigin, null, theme);
            } else {
                boolean isCheckedKing = (piece == Piece.WHITE_KING && whiteInCheck)
                        || (piece == Piece.BLACK_KING && blackInCheck);
                item = PieceRenderer.renderPiece(piece, sq, false, false, isCheckedKing, false);
            }
            setViewSlot(top, pInv, rawSlot, item);
        }

        // Column 8 Spectator controls
        int turnLimit = plugin.getConfig().getInt("match.turn-time-seconds", 60);
        String timerDisplay = turnLimit > 0 ? TextUtil.formatSeconds(match.getTurnTimeRemaining()) : "Unlimited";
        String lastMoveText = lastMove == null ? "Game Start" : lastMove.toDisplay();

        setViewSlot(top, pInv, BoardViewMapper.CONTROL_TURN, PieceRenderer.button(
                board.getSideToMove() == PieceColor.WHITE ? Material.WHITE_CONCRETE : Material.BLACK_CONCRETE,
                "<#A78BFA><bold>👁 SPECTATING</bold></#A78BFA>",
                "<#94A3B8>Turn: <#F8FAFC>" + board.getSideToMove().displayName(),
                "<#94A3B8>Move #: <#F8FAFC>" + board.getFullMoveNumber(),
                (whiteInCheck || blackInCheck) ? "<#EF4444><bold>⚠ CHECK!</bold>" : "<#64748B>Live updates enabled"
        ));
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_TIMER, PieceRenderer.button(
                Material.CLOCK,
                "<#F59E0B><bold>⏱ Move Timer</bold></#F59E0B>",
                "<#94A3B8>Remaining: <#FACC15><bold>" + timerDisplay + "</bold>",
                "<#94A3B8>Spectators: <#A78BFA>" + match.getSpectatorCount()
        ));
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_INFO, PieceRenderer.button(
                Material.BOOK,
                "<#38BDF8><bold>📜 Match Info</bold></#38BDF8>",
                "<#94A3B8>Last Move: <#F8FAFC>" + lastMoveText,
                "<#94A3B8>Viewing: <#F8FAFC>" + perspective.displayName() + " Side"
        ));
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_DRAW, PieceRenderer.glowingButton(
                Material.COMPASS,
                "<#38BDF8><bold>⇄ Flip Board View</bold></#38BDF8>",
                "<#94A3B8>Current: <#FACC15>" + perspective.displayName() + " at bottom",
                "<#22C55E>▸ Click to flip perspective"
        ));
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_RESIGN, PieceRenderer.button(
                Material.BARRIER,
                "<#EF4444><bold>✕ Stop Spectating</bold></#EF4444>",
                "<#94A3B8>Exit spectator view and",
                "<#94A3B8>restore your inventory."
        ));
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_SEPARATOR, PieceRenderer.glass(Material.BLACK_STAINED_GLASS_PANE, ""));

        setViewSlot(top, pInv, BoardViewMapper.CONTROL_OPPONENT, buildSideBadge(match, perspective.opposite()));
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_SELF, buildSideBadge(match, perspective));

        // Row 3 filler (leave hotbar 0..8 untouched)
        ItemStack darkFiller = PieceRenderer.glass(Material.BLACK_STAINED_GLASS_PANE, "");
        for (int raw = 72; raw <= 80; raw++) {
            setViewSlot(top, pInv, raw, darkFiller);
        }
        spectator.updateInventory();
    }

    private void renderPlayerControls(
            ChessMatch match,
            Player viewer,
            Inventory top,
            PlayerInventory pInv,
            PieceColor perspective,
            boolean anyCheck
    ) {
        ChessBoard board = match.getBoard();
        boolean isMyTurn = board.getSideToMove() == perspective;

        Material turnMat = match.isBotThinking() ? Material.LIGHT_BLUE_CONCRETE
                : (isMyTurn ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE);
        String turnTitle = match.isBotThinking()
                ? "<#38BDF8><bold>🤖 Bot Thinking...</bold></#38BDF8>"
                : (isMyTurn ? "<#22C55E><bold>▸ YOUR TURN</bold></#22C55E>" : "<#94A3B8><bold>⏳ Opponent's Turn</bold></#94A3B8>");
        List<String> turnLore = new ArrayList<>();
        turnLore.add("<#94A3B8>Side to move: <#F8FAFC>" + board.getSideToMove().displayName());
        turnLore.add("<#94A3B8>Move #: <#F8FAFC>" + board.getFullMoveNumber());
        if (anyCheck) {
            turnLore.add("<#EF4444><bold>⚠ CHECK!</bold></#EF4444>");
        }
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_TURN, PieceRenderer.button(turnMat, turnTitle, turnLore.toArray(new String[0])));

        int turnLimit = plugin.getConfig().getInt("match.turn-time-seconds", 60);
        String timerDisplay = turnLimit > 0 ? TextUtil.formatSeconds(match.getTurnTimeRemaining()) : "Unlimited";
        String timerColor = (turnLimit > 0 && match.getTurnTimeRemaining() <= 10) ? "<#EF4444>" : "<#FACC15>";
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_TIMER, PieceRenderer.button(
                Material.CLOCK,
                "<#F59E0B><bold>⏱ Move Timer</bold></#F59E0B>",
                "<#94A3B8>Remaining: " + timerColor + "<bold>" + timerDisplay + "</bold>",
                "<#94A3B8>Halfmove Clock: <#CBD5E1>" + board.getHalfMoveClock() + "/100"
        ));

        String lastMoveText = match.getLastMove() == null ? "Game Start" : match.getLastMove().toDisplay();
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_INFO, PieceRenderer.button(
                Material.BOOK,
                "<#38BDF8><bold>📜 Match Info</bold></#38BDF8>",
                "<#94A3B8>Last Move: <#F8FAFC>" + lastMoveText,
                "<#94A3B8>Playing as: <#F8FAFC>" + perspective.displayName(),
                "<#64748B>Try 3D Tabletop mode via the",
                "<#64748B>Item Frame in the bottom-right!"
        ));

        if (match.isBotMatch()) {
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_DRAW, PieceRenderer.button(
                    Material.GRAY_DYE,
                    "<#64748B>Offer Draw (PvP Only)",
                    "<#94A3B8>Stalemate, 50-move, and",
                    "<#94A3B8>3-fold draws apply automatically."
            ));
        } else if (match.getDrawOfferedBy() != null && !match.getDrawOfferedBy().equals(viewer.getUniqueId())) {
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_DRAW, PieceRenderer.glowingButton(
                    Material.LIME_DYE,
                    "<#22C55E><bold>✔ Accept Draw Offer</bold></#22C55E>",
                    "<#94A3B8>Your opponent offered a draw!",
                    "<#22C55E>▸ Click to accept draw"
            ));
        } else if (viewer.getUniqueId().equals(match.getDrawOfferedBy())) {
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_DRAW, PieceRenderer.button(
                    Material.PAPER,
                    "<#FACC15>Draw Offer Sent",
                    "<#94A3B8>Waiting for opponent response..."
            ));
        } else {
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_DRAW, PieceRenderer.button(
                    Material.PAPER,
                    "<#F8FAFC><bold>🤝 Offer Draw</bold></#F8FAFC>",
                    "<#94A3B8>Propose a draw to your opponent.",
                    "<#38BDF8>▸ Click to offer"
            ));
        }

        if (match.isResignConfirmed(viewer.getUniqueId())) {
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_RESIGN, PieceRenderer.glowingButton(
                    Material.RED_CONCRETE,
                    "<#EF4444><bold>⚠ CONFIRM RESIGN</bold></#EF4444>",
                    "<#94A3B8>Click again within 5s to",
                    "<#EF4444>forfeit this match!"
            ));
        } else {
            setViewSlot(top, pInv, BoardViewMapper.CONTROL_RESIGN, PieceRenderer.button(
                    Material.RED_DYE,
                    "<#EF4444><bold>🏳 Resign</bold></#EF4444>",
                    "<#94A3B8>Forfeit the current match.",
                    "<#EF4444>▸ Click twice to confirm"
            ));
        }

        setViewSlot(top, pInv, BoardViewMapper.CONTROL_SEPARATOR, PieceRenderer.glass(Material.BLACK_STAINED_GLASS_PANE, ""));
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_OPPONENT, buildSideBadge(match, perspective.opposite()));

        PlayerStats selfStats = plugin.getStatsRepository().getCachedOrDefault(viewer.getUniqueId(), viewer.getName());
        setViewSlot(top, pInv, BoardViewMapper.CONTROL_SELF,
                PieceRenderer.renderPlayerBadge(selfStats, perspective, true));
    }

    private ItemStack buildSideBadge(ChessMatch match, PieceColor color) {
        if (match.isBotMatch() && match.getBotColor() == color) {
            return PieceRenderer.renderBotBadge(match.getBotDifficulty(), color);
        }
        UUID id = match.getPlayerUuid(color);
        String name = resolveSideName(match, color);
        PlayerStats stats = plugin.getStatsRepository().getCachedOrDefault(id, name);
        return PieceRenderer.renderPlayerBadge(stats, color, false);
    }

    private int computeMaterialBalance(ChessBoard board, PieceColor perspective) {
        int white = 0;
        int black = 0;
        for (int sq = 0; sq < 64; sq++) {
            Piece p = board.get(sq);
            if (p == null || p.type() == PieceType.KING) continue;
            int pts = switch (p.type()) {
                case PAWN -> 1;
                case KNIGHT, BISHOP -> 3;
                case ROOK -> 5;
                case QUEEN -> 9;
                case KING -> 0;
            };
            if (p.color() == PieceColor.WHITE) white += pts;
            else black += pts;
        }
        return perspective == PieceColor.WHITE ? (white - black) : (black - white);
    }

    private void setViewSlot(Inventory top, PlayerInventory pInv, int rawSlot, ItemStack item) {
        if (rawSlot >= 0 && rawSlot < BoardViewMapper.CHEST_SIZE) {
            top.setItem(rawSlot, item);
        } else {
            int invSlot = BoardViewMapper.toPlayerInvSlot(rawSlot);
            if (invSlot >= 0) {
                pInv.setItem(invSlot, item);
            }
        }
    }

    public String resolveSideName(ChessMatch match, PieceColor color) {
        if (match.isBotMatch() && match.getBotColor() == color) {
            return match.getBotDifficulty().getDisplayName() + " Bot";
        }
        UUID id = match.getPlayerUuid(color);
        if (id == null) return "Bot";
        Player online = Bukkit.getPlayer(id);
        if (online != null) return online.getName();
        return plugin.getStatsRepository().getCachedOrDefault(id, color.displayName()).getUsername();
    }

    private void fillBorder27(Inventory inv) {
        ItemStack black = PieceRenderer.glass(Material.BLACK_STAINED_GLASS_PANE, "");
        ItemStack gray = PieceRenderer.glass(Material.GRAY_STAINED_GLASS_PANE, "");
        for (int i = 0; i < 27; i++) {
            boolean isBorder = i < 9 || i >= 18 || i % 9 == 0 || i % 9 == 8;
            inv.setItem(i, isBorder ? black : gray);
        }
    }

    private void fillBorder54(Inventory inv) {
        ItemStack black = PieceRenderer.glass(Material.BLACK_STAINED_GLASS_PANE, "");
        ItemStack gray = PieceRenderer.glass(Material.GRAY_STAINED_GLASS_PANE, "");
        for (int i = 0; i < 54; i++) {
            boolean isBorder = i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8;
            inv.setItem(i, isBorder ? black : gray);
        }
    }
}
